package com.hamrah.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** JNI bridge to llama.cpp. GGUF models are selected by the user and kept in app-private storage. */
internal class NativeLlama {
    external fun loadModel(path: String): Boolean
    external fun generate(prompt: String): String
    external fun unload()

    companion object {
        init { System.loadLibrary("hamrah-llama") }
    }
}

class LocalAiEngine(context: Context) {
    private val modelDirectory = File(context.filesDir, "models").apply { mkdirs() }
    private var native: NativeLlama? = null
    private var modelFile: File? = null

    suspend fun installModel(source: java.io.InputStream) = withContext(Dispatchers.IO) {
        val target = File(modelDirectory, "hamrah-model.gguf")
        val temporary = File(modelDirectory, "hamrah-model.gguf.part")
        try {
            source.use { input -> temporary.outputStream().use { output -> input.copyTo(output) } }
            check(temporary.length() > 0L) { "فایل مدل خالی است." }
            if (target.exists()) check(target.delete()) { "جایگزینی مدل قبلی ممکن نشد." }
            check(temporary.renameTo(target)) { "ذخیره فایل مدل ممکن نشد." }
            target
        } catch (error: Throwable) {
            temporary.delete()
            throw error
        }
    }

    suspend fun loadModel(): Boolean = withContext(Dispatchers.IO) {
        close()
        val selected = File(modelDirectory, "hamrah-model.gguf")
        require(selected.exists() && selected.length() > 0L) { "فایل GGUF انتخاب نشده است." }
        val bridge = NativeLlama()
        try {
            check(bridge.loadModel(selected.absolutePath)) { "بارگذاری مدل ناموفق بود." }
            native = bridge
            modelFile = selected
            true
        } catch (error: Throwable) {
            bridge.unload()
            throw error
        }
    }

    suspend fun reply(prompt: String, onText: (String) -> Unit) = withContext(Dispatchers.IO) {
        val bridge = native ?: error("ابتدا مدل GGUF را بارگذاری کن.")
        val normalized = prompt.replace('ي', 'ی').replace('ك', 'ک').trim()
        val identity = Regex("(تو\\s*کی\\s*هستی|اسمت\\s*(چیه|چیست)|اسم\\s*تو\\s*(چیه|چیست)|نامت\\s*(چیه|چیست))")
        val result = if (identity.containsMatchIn(normalized)) {
            "من همراه هستم، دستیار هوش مصنوعی شما."
        } else {
            bridge.generate(normalized).trim()
                .replace(Regex("([\\p{L}‌]{1,24})([،, ]+\\1){2,}"), "$1")
                .ifBlank { "ببخشید، نتوانستم پاسخ قابل اعتمادی تولید کنم." }
        }
        onText(result)
    }

    fun close() {
        native?.unload()
        native = null
        modelFile = null
    }
}
