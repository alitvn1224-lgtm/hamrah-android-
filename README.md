# همراه | Hamrah
Android application for Samsung Galaxy M33 (Android/Kotlin + Jetpack Compose).

## Build
GitHub Actions runs on every push to main and can also be started manually from Actions.
The debug APK is uploaded as the artifact `hamrah-debug-apk`.

## Current milestone
This initial commit provides the Android project scaffold and Persian chat interface. It is not yet the complete product: the on-device GGUF/llama.cpp inference engine, Room-backed chat persistence, explicit memory controls, private mode, and data deletion flow still need implementation and device testing.
