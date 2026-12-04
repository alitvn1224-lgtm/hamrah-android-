package com.hamrah.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.StatFs
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Fully local Persian speech stack. Model files are downloaded once into app-private
 * storage; all inference and audio playback after that happen on-device.
 */
class VoiceConversationEngine(context: Context) {
    private val appContext = context.applicationContext
    private val root = File(appContext.filesDir, "voice").apply { mkdirs() }
    private val asrModel = File(root, "asr/model.onnx")
    private val asrTokens = File(root, "asr/tokens.txt")
    private val ttsModel = File(root, "tts/fa_IR-gyro-medium.onnx")
    private val ttsTokens = File(root, "tts/tokens.txt")
    private val espeakDir = File(root, "tts/espeak-ng-data")

    @Volatile private var recognizer: OfflineRecognizer? = null
    @Volatile private var tts: OfflineTts? = null
    @Volatile private var recorder: AudioRecord? = null

    fun hasVoicePack(): Boolean =
        asrModel.length() > 1_000_000L && asrTokens.length() > 0L &&
            ttsModel.length() > 1_000_000L && ttsTokens.length() > 0L &&
            espeakDir.isDirectory

    suspend fun downloadVoicePack(onProgress: (String, Long, Long) -> Unit) =
        withContext(Dispatchers.IO) {
            val files = listOf(
                Triple("تشخیص گفتار فارسی", "https://huggingface.co/Reza2kn/Shenava-Rizeh-v1.0-sherpa-onnx/resolve/main/model.onnx", asrModel),
                Triple("واژگان تشخیص گفتار", "https://huggingface.co/Reza2kn/Shenava-Rizeh-v1.0-sherpa-onnx/resolve/main/tokens.txt", asrTokens),
                Triple("صدای فارسی", "https://huggingface.co/csukuangfj/vits-piper-fa_IR-gyro-medium/resolve/1ebba162a6721b2b497ed2d80b6b498b0087a79e/fa_IR-gyro-medium.onnx", ttsModel),
                Triple("توکن‌های صدای فارسی", "https://huggingface.co/csukuangfj/vits-piper-fa_IR-gyro-medium/resolve/1ebba162a6721b2b497ed2d80b6b498b0087a79e/tokens.txt", ttsTokens)
            )
            val required = 350_000_000L
            check(StatFs(root.absolutePath).availableBytes > required) {
                "برای بسته صوتی حدود ۳۵۰ مگابایت فضای خالی لازم است."
            }
            files.forEach { (label, url, target) ->
                target.parentFile?.mkdirs()
                downloadFile(url, target, label, onProgress)
            }
            val espeakArchive = File(root, "tts/espeak-ng-data.tar.bz2")
            downloadFile(
                "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/espeak-ng-data.tar.bz2",
                espeakArchive, "داده‌های تلفظ فارسی", onProgress
            )
            extractTarBz2(espeakArchive, File(root, "tts"))
            espeakArchive.delete()
            check(hasVoicePack()) { "بسته صوتی کامل دریافت نشد." }
        }

    private fun downloadFile(
        address: String,
        target: File,
        label: String,
        onProgress: (String, Long, Long) -> Unit
    ) {
        val part = File(target.parentFile, target.name + ".part")
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 90_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Hamrah-Android")
        }
        try {
            connection.connect()
            check(connection.responseCode in 200..299) { "دریافت $label ناموفق بود: HTTP ${connection.responseCode}" }
            val total = connection.contentLengthLong
            var received = 0L
            connection.inputStream.use { input ->
                FileOutputStream(part).buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        received += n
                        onProgress(label, received, total)
                    }
                }
            }
            check(part.length() > 0L && (total <= 0L || part.length() == total)) {
                "فایل $label ناقص دریافت شد."
            }
            if (target.exists()) target.delete()
            check(part.renameTo(target)) { "ذخیره $label ناموفق بود." }
        } catch (e: Throwable) {
            part.delete()
            throw e
        } finally {
            connection.disconnect()
        }
    }

    private fun extractTarBz2(archive: File, destination: File) {
        destination.mkdirs()
        TarArchiveInputStream(BZip2CompressorInputStream(BufferedInputStream(archive.inputStream()))).use { tar ->
            while (true) {
                val entry = tar.nextTarEntry ?: break
                val output = File(destination, entry.name)
                val canonicalRoot = destination.canonicalPath + File.separator
                check(output.canonicalPath.startsWith(canonicalRoot) || output.canonicalPath == destination.canonicalPath) {
                    "مسیر نامعتبر در بسته تلفظ."
                }
                if (entry.isDirectory) output.mkdirs() else {
                    output.parentFile?.mkdirs()
                    FileOutputStream(output).use { tar.copyTo(it) }
                }
            }
        }
        if (!espeakDir.isDirectory) {
            val candidate = destination.walkTopDown().firstOrNull { it.isDirectory && it.name == "espeak-ng-data" }
            if (candidate != null && candidate.absolutePath != espeakDir.absolutePath) {
                candidate.copyRecursively(espeakDir, overwrite = true)
            }
        }
    }

    suspend fun load() = withContext(Dispatchers.IO) {
        check(hasVoicePack()) { "ابتدا بسته مکالمه صوتی را دانلود کن." }
        close()
        val asrConfig = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = 16_000, featureDim = 80),
            modelConfig = OfflineModelConfig(
                nemo = OfflineNemoEncDecCtcModelConfig(model = asrModel.absolutePath),
                tokens = asrTokens.absolutePath,
                numThreads = 2,
                provider = "cpu"
            )
        )
        recognizer = OfflineRecognizer(config = asrConfig)
        val ttsConfig = OfflineTtsConfig(
            model = OfflineTtsModelConfig(
                vits = OfflineTtsVitsModelConfig(
                    model = ttsModel.absolutePath,
                    tokens = ttsTokens.absolutePath,
                    dataDir = espeakDir.absolutePath,
                    noiseScale = 0.667f,
                    noiseScaleW = 0.8f,
                    lengthScale = 1.0f
                ),
                numThreads = 2,
                provider = "cpu"
            )
        )
        tts = OfflineTts(config = ttsConfig)
    }

    suspend fun recordUntilStopped(shouldStop: () -> Boolean): FloatArray =
        withContext(Dispatchers.IO) {
            val sampleRate = 16_000
            val minBytes = AudioRecord.getMinBufferSize(
                sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            check(minBytes > 0) { "میکروفون این دستگاه در دسترس نیست." }
            val audio = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBytes * 2
            )
            check(audio.state == AudioRecord.STATE_INITIALIZED) { audio.release(); "راه‌اندازی میکروفون ناموفق بود." }
            recorder = audio
            var captured = FloatArray(sampleRate * 8)
            var capturedSize = 0
            val buffer = ShortArray(minBytes / 2)
            try {
                audio.startRecording()
                while (!shouldStop()) {
                    val count = audio.read(buffer, 0, buffer.size)
                    if (count > 0) {
                        check(capturedSize + count <= sampleRate * 120) {
                            "ضبط به سقف دو دقیقه رسید؛ دوباره شروع کن."
                        }
                        if (capturedSize + count > captured.size) {
                            captured = captured.copyOf(
                                minOf(sampleRate * 120, maxOf(captured.size * 2, capturedSize + count))
                            )
                        }
                        for (i in 0 until count) {
                            captured[capturedSize + i] = buffer[i] / 32768.0f
                        }
                        capturedSize += count
                    } else if (count < 0) {
                        error("خواندن میکروفون متوقف شد.")
                    }
                }
            } finally {
                runCatching { audio.stop() }
                audio.release()
                recorder = null
            }
            check(capturedSize > sampleRate / 4) { "صدایی دریافت نشد؛ دوباره تلاش کن." }
            captured.copyOf(capturedSize)
        }

    suspend fun transcribe(samples: FloatArray): String = withContext(Dispatchers.Default) {
        val engine = recognizer ?: error("موتور تشخیص گفتار آماده نیست.")
        val stream = engine.createStream()
        try {
            stream.acceptWaveform(samples, sampleRate = 16_000)
            engine.decode(stream)
            engine.getResult(stream).text
                .replace('ي', 'ی').replace('ك', 'ک').trim()
        } finally {
            stream.release()
        }
    }

    suspend fun speak(text: String) = withContext(Dispatchers.IO) {
        val engine = tts ?: error("موتور صدای فارسی آماده نیست.")
        val clean = text.trim().take(1800)
        if (clean.isBlank()) return@withContext
        val generated = engine.generate(clean, sid = 0, speed = 1.0f)
        val pcm = ShortArray(generated.samples.size) { index ->
            (generated.samples[index].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
        }
        val min = AudioTrack.getMinBufferSize(
            generated.sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(generated.sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(min, pcm.size * 2))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        try {
            track.write(pcm, 0, pcm.size, AudioTrack.WRITE_BLOCKING)
            track.play()
            while (
                track.playState == AudioTrack.PLAYSTATE_PLAYING &&
                track.playbackHeadPosition < pcm.size
            ) {
                Thread.sleep(40)
            }
        } finally {
            runCatching { track.stop() }
            track.release()
        }
    }

    fun close() {
        runCatching { recorder?.stop() }
        recorder = null
        recognizer?.release()
        recognizer = null
        tts?.release()
        tts = null
    }
}
