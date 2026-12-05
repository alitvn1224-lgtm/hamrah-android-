#include <jni.h>
#include <android/log.h>
#include <algorithm>
#include <cstdint>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

#include "llama.h"

#define LOG_TAG "HamrahNative"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {
std::mutex g_mutex;
llama_model * g_model = nullptr;
llama_context * g_context = nullptr;
bool g_backend_initialized = false;

void release_model() {
    if (g_context) {
        llama_free(g_context);
        g_context = nullptr;
    }
    if (g_model) {
        llama_model_free(g_model);
        g_model = nullptr;
    }
}

jstring to_java(JNIEnv * env, const std::string & value) {
    return env->NewStringUTF(value.c_str());
}
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_hamrah_app_NativeLlama_loadModel(JNIEnv * env, jobject /* thiz */,
                                          jstring model_path, jint context_size,
                                          jint thread_count) {
    std::lock_guard<std::mutex> lock(g_mutex);
    const char * path = env->GetStringUTFChars(model_path, nullptr);
    if (!path) return to_java(env, "خطا در خواندن مسیر فایل مدل");
    const std::string path_copy(path);
    env->ReleaseStringUTFChars(model_path, path);

    release_model();
    if (!g_backend_initialized) {
        llama_backend_init();
        g_backend_initialized = true;
    }

    auto model_params = llama_model_default_params();
    model_params.n_gpu_layers = 0; // Compatible CPU path for Android devices.
    g_model = llama_model_load_from_file(path_copy.c_str(), model_params);
    if (!g_model) {
        LOGE("Could not load GGUF model: %s", path_copy.c_str());
        return to_java(env, "مدل بارگذاری نشد. فایل باید GGUF سالم و سازگار باشد.");
    }

    auto context_params = llama_context_default_params();
    context_params.n_ctx = static_cast<uint32_t>(std::clamp(context_size, 512, 4096));
    context_params.n_batch = 512;
    const int available = static_cast<int>(std::thread::hardware_concurrency());
    const int safe_default = std::max(2, available > 1 ? available - 1 : 2);
    context_params.n_threads = std::clamp(thread_count > 0 ? thread_count : safe_default, 1, 8);
    context_params.n_threads_batch = context_params.n_threads;
    g_context = llama_init_from_model(g_model, context_params);
    if (!g_context) {
        release_model();
        return to_java(env, "ساخت موتور پردازش مدل ناموفق بود؛ حافظه دستگاه کافی نیست.");
    }
    return to_java(env, "");
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_hamrah_app_NativeLlama_generate(JNIEnv * env, jobject /* thiz */,
                                         jstring prompt_text, jint max_tokens) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_model || !g_context) {
        return to_java(env, "ابتدا یک مدل GGUF را انتخاب و بارگذاری کن.");
    }

    const char * raw_prompt = env->GetStringUTFChars(prompt_text, nullptr);
    if (!raw_prompt) return to_java(env, "متن پیام قابل خواندن نیست.");
    const std::string prompt(raw_prompt);
    env->ReleaseStringUTFChars(prompt_text, raw_prompt);

    const llama_vocab * vocab = llama_model_get_vocab(g_model);
    const int32_t needed = -llama_tokenize(vocab, prompt.c_str(),
        static_cast<int32_t>(prompt.size()), nullptr, 0, true, false);
    if (needed <= 0) return to_java(env, "تبدیل پیام به توکن ناموفق بود.");

    std::vector<llama_token> tokens(static_cast<size_t>(needed));
    const int32_t token_count = llama_tokenize(vocab, prompt.c_str(),
        static_cast<int32_t>(prompt.size()), tokens.data(), needed, true, false);
    if (token_count <= 0) return to_java(env, "توکن‌سازی پیام ناموفق بود.");
    tokens.resize(static_cast<size_t>(token_count));

    if (tokens.size() + 8 >= llama_n_ctx(g_context)) {
        return to_java(env, "پیام طولانی‌تر از ظرفیت حافظه مدل است.");
    }

    llama_memory_clear(llama_get_memory(g_context), true);
    llama_sampler_chain_params sampler_params = llama_sampler_chain_default_params();
    llama_sampler * sampler = llama_sampler_chain_init(sampler_params);
    llama_sampler_chain_add(sampler, llama_sampler_init_top_k(40));
    llama_sampler_chain_add(sampler, llama_sampler_init_top_p(0.90f, 1));
    llama_sampler_chain_add(sampler, llama_sampler_init_temp(0.75f));
    llama_sampler_chain_add(sampler, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    llama_batch batch = llama_batch_get_one(tokens.data(), static_cast<int32_t>(tokens.size()));
    if (llama_decode(g_context, batch) != 0) {
        llama_sampler_free(sampler);
        return to_java(env, "پردازش ورودی مدل با خطا روبه‌رو شد.");
    }

    std::string output;
    const int limit = std::clamp(max_tokens, 16, 512);
    for (int i = 0; i < limit; ++i) {
        const llama_token token = llama_sampler_sample(sampler, g_context, -1);
        if (llama_vocab_is_eog(vocab, token)) break;

        char piece[256];
        const int piece_size = llama_token_to_piece(vocab, token, piece,
            static_cast<int32_t>(sizeof(piece)), 0, true);
        if (piece_size > 0) output.append(piece, static_cast<size_t>(piece_size));

        batch = llama_batch_get_one(const_cast<llama_token *>(&token), 1);
        if (llama_decode(g_context, batch) != 0) break;
    }
    llama_sampler_free(sampler);
    if (output.empty()) return to_java(env, "مدل پاسخی تولید نکرد؛ قالب مدل را بررسی کن.");
    return to_java(env, output);
}

extern "C" JNIEXPORT void JNICALL
Java_com_hamrah_app_NativeLlama_unloadModel(JNIEnv *, jobject /* thiz */) {
    std::lock_guard<std::mutex> lock(g_mutex);
    release_model();
}
