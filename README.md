# همراه | Hamrah
Android app for Samsung Galaxy M33 (Kotlin + Jetpack Compose).

## Current offline AI integration
The app now integrates Google's LiteRT-LM Android runtime. The model is selected by the user and copied into app-private storage; it is not bundled in the APK.

### Prepare a model
1. Download the Qwen3 0.6B LiteRT-LM model file from [litert-community/Qwen3-0.6B on Hugging Face](https://huggingface.co/litert-community/Qwen3-0.6B).
2. On the phone, open the app and tap **انتخاب فایل مدل آفلاین**.
3. Select the downloaded `.litertlm` file. The app copies it to its private storage and initializes the local engine.
4. Once the status says the offline engine is ready, send a message. The first model load can take several seconds.

The model file is large (hundreds of MB); make sure the phone has enough free storage. The first download requires internet, but inference after the model is installed is on-device.

## Build
GitHub Actions builds a debug APK on pushes and manual runs. The artifact is named `hamrah-debug-apk`.

## Notes
- This is an initial runtime integration, not yet a fully production-tested assistant.
- The selected model's Persian response quality and speed must be tested on the Galaxy M33.
- Chat history persistence, model download progress/resume, model deletion controls, and memory settings remain future work.
