# همراه | Hamrah

Android application built with Kotlin, Jetpack Compose, and an on-device llama.cpp inference engine.

## Build
GitHub Actions builds the debug APK on pushes to `main` and supports manual runs from Actions.
The workflow checks out the pinned llama.cpp source revision, compiles its CPU backend for Android arm64, and uploads `hamrah-debug-apk`.

## Local GGUF model
1. Install the APK on an Android arm64 device (Android 8.0 / API 26 or newer).
2. Obtain a compatible instruction-tuned GGUF model separately.
3. In Hamrah, tap **انتخاب مدل GGUF از گوشی** and choose the model file.
4. Wait for the model to load, then send a message. Prompt inference runs locally through JNI and llama.cpp; no cloud API or VPS is used.

For mid-range phones, start with a small Q4-quantized model around 1B–1.5B parameters. Larger models may exceed available RAM or storage. The app copies the selected GGUF into its private app storage, so allow enough free space for a second copy of the model.

## Current implementation
- Persian Compose chat screen
- GGUF file picker and private app storage copy
- JNI bridge for loading, generating, and unloading models
- llama.cpp CPU inference linked into the Android app
- Build currently targets `arm64-v8a`; other CPU architectures are not included yet

## Not yet implemented
- Automatic model download and model catalogue
- Streaming token-by-token responses
- Persistent chat history / Room integration
- Offline speech-to-text and text-to-speech
- Model-specific chat-template selection and device-specific performance tuning

A successful CI build confirms packaging, not runtime performance on every phone. Test with a small GGUF model on the target device before choosing a larger model.
