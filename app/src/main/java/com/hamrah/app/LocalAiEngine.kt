package com.hamrah.app

import android.content.Context
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class LocalAiEngine(context: Context) {
    private val modelDirectory = File(context.filesDir, "models").apply { mkdirs() }
    private var native: NativeLlama? = null

    suspend fun installModel(source: java.io.InputStream) = withContext(Dispatchers.IO) {
        val target = File(modelDirectory, "hamrah-model.gguf")
        val temporary = File(modelDirectory, "hamrah-model.gguf.part")
        try {
            source.use { input -> temporary.outputStream().use { output -> input.copyTo(output) } }
            check(temporary.length() > 0L) { "فایل مدل خالی است." }
            replaceModelFile(temporary, target)
            target
        } catch (error: Throwable) {
            temporary.delete()
            throw error
        }
    }

    suspend fun downloadModel(
        tier: ModelTier,
        onProgress: (downloaded: Long, total: Long) -> Unit
    ) = withContext(Dispatchers.IO) {
        val target = File(modelDirectory, "hamrah-model.gguf")
        val temporary = File(modelDirectory, "hamrah-model.gguf.part")
        val availableBytes = StatFs(modelDirectory.absolutePath).availableBytes
        val requiredBytes = (tier.downloadBytes * 1.10).toLong() + target.length() + 64_000_000L
        check(availableBytes >= requiredBytes) {
            "فضای خالی کافی نیست. حدود ${(requiredBytes / 1_000_000_000.0)} گیگابایت فضای آزاد لازم است."
        }
        val connection = (URL(tier.downloadUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 90_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Hamrah-Android/0.3")
            setRequestProperty("Accept", "application/octet-stream")
        }
        try {
            connection.connect()
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                val responseText = runCatching {
                    (connection.errorStream ?: connection.inputStream)
                        .bufferedReader()
                        .use { it.readText().take(500) }
                }.getOrDefault("بدون توضیح از سرور")
                error(
                    "دریافت مدل ناموفق بود؛ HTTP $responseCode. " +
                        "آدرس نهایی: ${connection.url}. پاسخ سرور: $responseText"
                )
            }
            val total = connection.contentLengthLong
            var downloaded = 0L
            connection.inputStream.use { input ->
                temporary.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        downloaded += count
                        onProgress(downloaded, total)
                    }
                    output.flush()
                }
            }
            check(downloaded > 1_000_000L) { "فایل دریافتی معتبر یا کامل به نظر نمی‌رسد." }
            if (total > 0L) check(downloaded == total) { "دانلود کامل نشد؛ دوباره تلاش کن." }
            replaceModelFile(temporary, target)
            target
        } catch (error: Throwable) {
            temporary.delete()
            throw error
        } finally {
            connection.disconnect()
        }
    }

    private fun replaceModelFile(temporary: File, target: File) {
        close()
        val backup = File(modelDirectory, "hamrah-model.gguf.old")
        if (backup.exists()) backup.delete()
        if (target.exists()) check(target.renameTo(backup)) { "نگهداری مدل قبلی ممکن نشد." }
        if (!temporary.renameTo(target)) {
            if (backup.exists()) backup.renameTo(target)
            error("ذخیره مدل جدید ممکن نشد.")
        }
        backup.delete()
    }

    fun hasInstalledModel(): Boolean = File(modelDirectory, "hamrah-model.gguf").let { it.exists() && it.length() > 0L }

    suspend fun loadModel(): Boolean = withContext(Dispatchers.IO) {
        close()
        val selected = File(modelDirectory, "hamrah-model.gguf")
        require(selected.exists() && selected.length() > 0L) { "فایل GGUF انتخاب نشده است." }
        val bridge = NativeLlama()
        try {
            check(bridge.loadModel(selected.absolutePath)) { "بارگذاری مدل ناموفق بود." }
            native = bridge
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
    }
}