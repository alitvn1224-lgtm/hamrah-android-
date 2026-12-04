# همراه | Hamrah

Android offline AI assistant. The app's Android minimum SDK is **26 (Android 8.0)**.

## First-run model selection and download

The first-run screen offers three selectable language-model sizes. The user downloads only the selected GGUF model; the APK does not contain multi-gigabyte model weights.

| Profile | Model | Approximate model download |
|---|---|---:|
| Economy | Qwen3-0.6B Q4_K_M | 484 MB |
| Balanced (recommended) | Qwen3-1.7B Q4_K_M | 1.28 GB |
| Powerful | Qwen3-8B Q4_K_M | 5.03 GB |

Downloads are streamed to a temporary file, progress is displayed, and the previous model is retained until the new download completes. The app then loads the selected model through the local llama.cpp JNI engine. A user may also import a GGUF file manually.

**Voice pack:** a separate first-run download provides offline Persian speech recognition (Shenava Rizeh via sherpa-onnx) and Persian speech synthesis (Piper `fa_IR-gyro-medium`). Voice assets are stored in app-private storage and are not bundled in the initial APK. The microphone flow is push-to-talk: record, transcribe locally, generate a Qwen answer locally, then play the answer with the local Persian voice. No cloud speech API is used.

## Offline GGUF engine

The feature/llama-cpp-api26-engine branch replaces the LiteRT-LM runtime with a JNI integration of [llama.cpp](https://github.com/ggml-org/llama.cpp). The native source is pinned to commit `59b716523f1ba73be12a9f0f51eb4c072b7fa523` in the CI workflow.

- Lower-memory devices: [Qwen3-0.6B Q4_K_M](https://huggingface.co/tensorblock/Qwen_Qwen3-0.6B-GGUF)
- Mid-range devices: [Qwen3-1.7B Q4_K_M](https://huggingface.co/tensorblock/Qwen_Qwen3-1.7B-GGUF)
- High-memory devices: [Qwen3-8B Q4_K_M](https://huggingface.co/bartowski/Qwen_Qwen3-8B-GGUF)

The initial native integration uses a 2,048-token context and CPU inference. This is a compatibility prototype, not a guarantee that every Android 8 device has enough RAM or CPU capability for a given model. In particular, the 8B model is unsuitable for many phones, including some devices with 8 GB RAM once Android and other apps are using memory. Model size, available memory, ABI, and processor performance determine whether inference is practical.

## Build

GitHub Actions fetches the pinned llama.cpp source and the Sherpa-ONNX Android AAR, installs Android NDK 27.2.12479018 and CMake 3.22.1, then builds the APK for arm64-v8a, armeabi-v7a, and x86_64.

## Validation status

- Android manifest minimum SDK: 26.
- Native GGUF inference integration: implemented on the feature branch.
- First-run model tier selection and in-app download: implemented on the feature branch; CI and runtime download testing pending.
- Offline Persian speech recognition and text-to-speech: not yet implemented.
- Physical-device testing, memory profiling, model-quality evaluation in Persian, and Android 8 device testing: pending.
