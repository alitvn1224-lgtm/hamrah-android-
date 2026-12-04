# همراه | Hamrah

Android offline AI assistant. The app's Android minimum SDK is **26 (Android 8.0)**.

## Offline GGUF engine

The feature/llama-cpp-api26-engine branch replaces the LiteRT-LM runtime with a JNI integration of [llama.cpp](https://github.com/ggml-org/llama.cpp). The native source is pinned to commit `59b716523f1ba73be12a9f0f51eb4c072b7fa523` in the CI workflow.

1. For lower-memory devices, use [Qwen3-0.6B Q4_K_M (about 484 MB)](https://huggingface.co/tensorblock/Qwen_Qwen3-0.6B-GGUF/resolve/main/Qwen3-0.6B-Q4_K_M.gguf).
2. For stronger devices, use [Qwen3-1.7B Q4_K_M (about 1.28 GB)](https://huggingface.co/tensorblock/Qwen_Qwen3-1.7B-GGUF/resolve/main/Qwen3-1.7B-Q4_K_M.gguf).
3. Open Hamrah and select the `.gguf` file.
4. The app copies it into private storage and loads it with the CPU backend.
5. Send messages after the status indicates that the model is ready.

The initial native integration uses a 2,048-token context and CPU inference. It is a first compatibility build, not a guarantee that every Android 8 device has enough RAM or CPU capability for a given model. Model size, available memory, ABI, and processor performance determine whether inference is practical. The app does not bundle model weights in the APK.

## Build

GitHub Actions fetches the pinned llama.cpp source, installs Android NDK 27.2.12479018 and CMake 3.22.1, then builds the APK for arm64-v8a, armeabi-v7a, and x86_64.

## Validation status

- Android manifest minimum SDK: 26.
- Native GGUF inference integration: implemented on the feature branch.
- CI compilation and APK packaging: pending.
- Physical-device testing, memory profiling, model-quality evaluation in Persian, and Android 8 device testing: pending.
