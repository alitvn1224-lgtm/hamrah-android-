# همراه | Hamrah
Android app for Samsung Galaxy M33 (Kotlin + Jetpack Compose).

## Current offline AI integration
The app integrates Google's LiteRT-LM Android runtime. The user selects a compatible `.litertlm` model file and the app copies it into app-private storage; the model is not bundled in the APK.

### Prepare the model
1. Download **Gemma3-1B-IT INT4** in `.litertlm` format from the [LiteRT Community model repository](https://huggingface.co/litert-community/Gemma3-1B-IT).
2. Open Hamrah and tap **انتخاب فایل مدل آفلاین**.
3. Select the downloaded `.litertlm` file. The app copies it to private storage and initializes the local engine.
4. When the status says **موتور آفلاین آماده است**, send a message.

The app configures a Persian-first assistant instruction and conservative sampling settings. These settings guide the model's output but cannot guarantee fluent Persian if the selected model itself has limited Persian capability.

## Build
GitHub Actions builds a debug APK on pushes and manual runs. The artifact is named `hamrah-debug-apk`.

## Notes
- This is an initial LiteRT-LM integration and still needs real-device testing on the Galaxy M33.
- Model load time and response speed depend on device memory, thermals, and runtime backend.
- Chat history persistence, model download progress/resume, model deletion controls, and voice input/output remain future work.
