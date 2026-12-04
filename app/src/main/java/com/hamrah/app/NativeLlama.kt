package com.hamrah.app

/** JNI bridge to the llama.cpp GGUF runtime. */
internal class NativeLlama {
    external fun loadModel(path: String): Boolean
    external fun generate(prompt: String): String
    external fun unload()

    companion object {
        init { System.loadLibrary("hamrah-llama") }
    }
}
