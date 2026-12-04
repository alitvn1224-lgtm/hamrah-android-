package com.hamrah.app

import android.content.Context
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Local LiteRT-LM engine. Model files are stored in app-private storage.
 */
class LocalAiEngine(context: Context) {
    private val modelDirectory = File(context.filesDir, "models").apply { mkdirs() }
    private var engine: Engine? = null
    private var conversation: Conversation? = null

    suspend fun installModel(source: java.io.InputStream) = withContext(Dispatchers.IO) {
        val target = File(modelDirectory, "hamrah-model.litertlm")
        val temporary = File(modelDirectory, "hamrah-model.litertlm.part")
        try {
            source.use { input -> temporary.outputStream().use { output -> input.copyTo(output) } }
            check(temporary.length() > 0L) { "فایل مدل خالی است." }
            if (target.exists()) check(target.delete()) { "جایگزینی فایل مدل قبلی ممکن نشد." }
            check(temporary.renameTo(target)) { "ذخیره نهایی فایل مدل ممکن نشد." }
            target
        } catch (error: Throwable) {
            temporary.delete()
            throw error
        }
    }

    private fun newConversation(activeEngine: Engine): Conversation {
        val config = ConversationConfig(
            systemInstruction = Contents.of(
                "نام تو در تمام شرایط فقط «همراه» است. تو کیانفر، کیان، یا هیچ نام دیگری نیستی. " +
                "اگر کاربر درباره هویت یا نام خودت پرسید، فقط پاسخ بده: «من همراه هستم، دستیار هوش مصنوعی شما.» " +
                "اگر پرسید چرا این نام را داری، فقط بگو: «نام همراه را سازنده برنامه برای من انتخاب کرده است.» " +
                "برای نام خودت یا دلیل آن هیچ معنی، ریشه شناسی یا داستانی اختراع نکن. " +
                "با کاربر فارسی روان و طبیعی صحبت کن. پاسخ کوتاه، دقیق و مرتبط باشد. " +
                "هرگز یک کلمه یا جمله را پشت سر هم تکرار نکن. اگر مطمئن نیستی، صادقانه بگو."
            ),
            samplerConfig = SamplerConfig(topK = 40, topP = 0.8, temperature = 0.15),
            maxOutputToken = 160
        )
        return activeEngine.createConversation(config)
    }

    suspend fun loadModel(): Boolean = withContext(Dispatchers.IO) {
        close()
        val model = File(modelDirectory, "hamrah-model.litertlm")
        require(model.exists() && model.length() > 0L) { "فایل مدل هنوز انتخاب نشده است." }
        val candidate = Engine(EngineConfig(modelPath = model.absolutePath))
        try {
            candidate.initialize()
            val chat = newConversation(candidate)
            engine = candidate
            conversation = chat
            true
        } catch (error: Throwable) {
            candidate.close()
            throw error
        }
    }

    private fun isIdentityQuestion(prompt: String): Boolean {
        val p = prompt.replace('ي', 'ی').replace('ك', 'ک').trim()
        return Regex(
            "(تو\\s*کی\\s*هستی|اسمت\\s*(چیه|چیست)|اسم\\s*تو\\s*(چیه|چیست)|نامت\\s*(چیه|چیست)|خودت\\s*رو\\s*معرفی\\s*کن|خودتو\\s*معرفی\\s*کن|تو\\s*چه\\s*اسمی\\s*داری)"
        ).containsMatchIn(p)
    }

    private fun cleanGeneratedText(raw: String): String {
        var text = raw
            .replace(Regex("<\\|.*?\\|>"), "")
            .replace(Regex("\\n{3,}"), "\\n\\n")
            .trim()

        // If the model claims a different personal name for itself, replace that claim.
        val wrongSelfName = Regex("(?i)من\\s+([\\p{L}‌-]{2,24})\\s+هستم")
        val match = wrongSelfName.find(text)
        if (match != null && match.groupValues[1] !in setOf("همراه", "آماده", "خوشحال", "مطمئن", "متوجه")) {
            text = text.replaceRange(match.range, "من همراه هستم")
        }

        // Remove obvious repeated word/phrase loops from the final answer.
        text = text.replace(Regex("([\\p{L}‌]{1,24})([،, ]+\\1){2,}"), "$1")
        text = text.replace(Regex("(.{3,80}?)(?:\\s*\\1){2,}", RegexOption.DOT_MATCHES_ALL), "$1")
        return text.trim()
    }

    suspend fun reply(prompt: String, onText: (String) -> Unit) = withContext(Dispatchers.IO) {
        var active = conversation ?: error("ابتدا باید مدل هوش مصنوعی را بارگذاری کنی.")
        if (isIdentityQuestion(prompt)) {
            onText("من همراه هستم، دستیار هوش مصنوعی شما.")
            return@withContext
        }

        // Buffer the full answer: never stream unfiltered or repetitive tokens to the UI.
        val raw = StringBuilder()
        active.sendMessageAsync(prompt).collect { piece ->
            raw.append(piece.toString())
        }

        val answer = cleanGeneratedText(raw.toString())
        if (answer.isBlank()) {
            onText("ببخشید، نتوانستم پاسخ قابل اعتمادی تولید کنم. لطفاً سؤال را کوتاه‌تر بپرس.")
        } else {
            onText(answer)
        }
    }

    fun close() {
        conversation?.close()
        conversation = null
        engine?.close()
        engine = null
    }
}
