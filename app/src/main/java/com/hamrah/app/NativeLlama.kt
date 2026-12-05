package com.hamrah.app

/**
 * JNI bridge to the bundled llama.cpp CPU inference engine.
 * The selected GGUF model remains in the app's private files directory.
 */
object NativeLlama {
    init {
        System.loadLibrary("hamrah")
    }

    external fun loadModel(modelPath: String, contextSize: Int, threads: Int): String
    external fun generate(prompt: String, maxTokens: Int): String
    external fun unloadModel()
}
