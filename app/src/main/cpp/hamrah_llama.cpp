#include <jni.h>
#include <android/log.h>
#include <algorithm>
#include <string>
#include <vector>
#include <thread>
#include "llama.h"

#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "HamrahLlama", __VA_ARGS__)

static llama_model * g_model = nullptr;
static llama_context * g_ctx = nullptr;
static const llama_vocab * g_vocab = nullptr;
static llama_sampler * g_sampler = nullptr;
static llama_batch_ext * g_batch = nullptr;
static int32_t g_position = 0;

static void release_all() {
    if (g_batch) { llama_batch_ext_free(g_batch); g_batch = nullptr; }
    if (g_sampler) { llama_sampler_free(g_sampler); g_sampler = nullptr; }
    if (g_ctx) { llama_free(g_ctx); g_ctx = nullptr; }
    if (g_model) { llama_model_free(g_model); g_model = nullptr; }
    g_vocab = nullptr;
    g_position = 0;
}

static void throw_java(JNIEnv * env, const char * message) {
    jclass cls = env->FindClass("java/lang/IllegalStateException");
    if (cls) env->ThrowNew(cls, message);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_hamrah_app_NativeLlama_loadModel(JNIEnv * env, jobject, jstring path) {
    release_all();
    const char * model_path = env->GetStringUTFChars(path, nullptr);
    llama_backend_init();
    auto params = llama_model_default_params();
    params.n_gpu_layers = 0;
    g_model = llama_model_load_from_file(model_path, params);
    env->ReleaseStringUTFChars(path, model_path);
    if (!g_model) { throw_java(env, "بارگذاری فایل GGUF ناموفق بود یا مدل با این نسخه سازگار نیست."); return JNI_FALSE; }

    auto cp = llama_context_default_params();
    cp.n_ctx = 2048;
    cp.n_batch = 512;
    cp.n_ubatch = 128;
    int threads = (int) std::thread::hardware_concurrency();
    cp.n_threads = std::max(2, std::min(4, threads > 1 ? threads - 1 : 2));
    cp.n_threads_batch = cp.n_threads;
    cp.flash_attn_type = LLAMA_FLASH_ATTN_TYPE_DISABLED;
    g_ctx = llama_init_from_model(g_model, cp);
    if (!g_ctx) { release_all(); throw_java(env, "ساخت موتور اجرای مدل ممکن نشد؛ حافظه آزاد گوشی کافی نیست."); return JNI_FALSE; }

    g_vocab = llama_model_get_vocab(g_model);
    auto sp = llama_sampler_chain_default_params();
    g_sampler = llama_sampler_chain_init(sp);
    llama_sampler_chain_add(g_sampler, llama_sampler_init_top_k(40));
    llama_sampler_chain_add(g_sampler, llama_sampler_init_top_p(0.85f, 1));
    llama_sampler_chain_add(g_sampler, llama_sampler_init_temp(0.25f));
    llama_sampler_chain_add(g_sampler, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
    g_batch = llama_batch_ext_init(g_ctx);
    if (!g_batch) { release_all(); throw_java(env, "ساخت بافر پردازش مدل ناموفق بود."); return JNI_FALSE; }
    return JNI_TRUE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_hamrah_app_NativeLlama_generate(JNIEnv * env, jobject, jstring input) {
    if (!g_model || !g_ctx || !g_vocab || !g_batch || !g_sampler) {
        throw_java(env, "ابتدا یک مدل GGUF بارگذاری کن.");
        return nullptr;
    }
    const char * user = env->GetStringUTFChars(input, nullptr);
    std::string prompt =
        "<|im_start|>system\nتو دستیار فارسی‌زبان «همراه» هستی. پاسخ‌ها را دقیق، طبیعی و مختصر بده. "
        "اطلاعات و هویت ساختگی نساز. از تکرار کلمه و جمله خودداری کن. اگر مطمئن نیستی، صادقانه بگو. <|im_end|>\n"
        "<|im_start|>user\n" + std::string(user) + "<|im_end|>\n<|im_start|>assistant /no_think\n";
    env->ReleaseStringUTFChars(input, user);

    int32_t needed = -llama_tokenize(g_vocab, prompt.c_str(), (int32_t)prompt.size(), nullptr, 0, true, true);
    if (needed <= 0 || needed > 500) { throw_java(env, "متن ورودی بیش از حد طولانی است."); return nullptr; }
    std::vector<llama_token> tokens((size_t)needed);
    int32_t count = llama_tokenize(g_vocab, prompt.c_str(), (int32_t)prompt.size(), tokens.data(), needed, true, true);
    if (count < 0) { throw_java(env, "تبدیل متن به توکن ناموفق بود."); return nullptr; }

    llama_memory_clear(llama_get_memory(g_ctx), true);
    llama_sampler_reset(g_sampler);
    llama_batch_ext_clear(g_batch);
    for (int32_t i = 0; i < count; ++i) {
        int idx = llama_batch_ext_add_token(g_batch, 0, tokens[(size_t)i]);
        if (idx < 0) { throw_java(env, "ظرفیت پردازش ورودی کافی نیست."); return nullptr; }
        llama_pos pos = i;
        llama_batch_ext_set_pos(g_batch, idx, &pos);
    }
    llama_batch_ext_set_output_logits(g_batch, count - 1, true);
    if (llama_process(g_ctx, LLAMA_PROCESS_TYPE_DECODE, g_batch) != 0) {
        throw_java(env, "پردازش متن ورودی توسط مدل ناموفق بود."); return nullptr;
    }

    std::string answer;
    int32_t pos = count;
    for (int step = 0; step < 192; ++step) {
        llama_token token = llama_sampler_sample(g_sampler, g_ctx, -1);
        if (llama_vocab_is_eog(g_vocab, token)) break;
        char piece[512];
        int n = llama_token_to_piece(g_vocab, token, piece, sizeof(piece), 0, true);
        if (n > 0) answer.append(piece, (size_t)n);
        else if (n < 0) {
            std::vector<char> large((size_t)(-n) + 1);
            n = llama_token_to_piece(g_vocab, token, large.data(), (int32_t)large.size(), 0, true);
            if (n > 0) answer.append(large.data(), (size_t)n);
        }
        llama_batch_ext_clear(g_batch);
        int idx = llama_batch_ext_add_token(g_batch, 0, token);
        if (idx < 0) break;
        llama_pos next_pos = pos++;
        llama_batch_ext_set_pos(g_batch, idx, &next_pos);
        llama_batch_ext_set_output_logits(g_batch, idx, true);
        if (llama_process(g_ctx, LLAMA_PROCESS_TYPE_DECODE, g_batch) != 0) break;
    }
    return env->NewStringUTF(answer.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_hamrah_app_NativeLlama_unload(JNIEnv *, jobject) {
    release_all();
}
