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
 * Owns the LiteRT-LM Engine and its multi-turn Conversation.
 * Model files stay in app-private storage and are never bundled in the APK.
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

    suspend fun loadModel(): Boolean = withContext(Dispatchers.IO) {
        close()
        val model = File(modelDirectory, "hamrah-model.litertlm")
        require(model.exists() && model.length() > 0L) { "فایل مدل هنوز انتخاب نشده است." }
        val candidate = Engine(EngineConfig(modelPath = model.absolutePath))
        try {
            candidate.initialize()
            val config = ConversationConfig(
                systemInstruction = Contents.of(
                    "تو دستیار هوش مصنوعی این برنامه هستی و نام ثابت تو فقط «همراه» است. " +
                    "اگر کاربر پرسید تو کیستی یا اسمت چیست، دقیقاً بگو «من همراه هستم، دستیار هوش مصنوعی شما». " +
                    "هرگز نام دیگری برای خودت نساز یا انتخاب نکن و ادعا نکن نام دیگری داری. " +
                    "اگر درباره دلیل انتخاب نام پرسیدند، بگو نام همراه از طرف سازنده برای دستیار برنامه تعیین شده است؛ " +
                    "برای آن ریشه‌شناسی، معنی یا داستان ساختگی نساز. " +
                    "همیشه به فارسی روان پاسخ بده، مگر اینکه کاربر زبان دیگری بخواهد. " +
                    "پاسخ را مستقیم، کوتاه و مرتبط با سؤال بنویس. " +
                    "از تکرار جمله یا عبارت، مخصوصاً تکرار پیاپی «من»، خودداری کن. " +
                    "اگر پاسخ را نمی‌دانی، صادقانه بگو. اطلاعات و جزئیات را جعل نکن."
                ),
                samplerConfig = SamplerConfig(
                    topK = 40,
                    topP = 0.85,
                    temperature = 0.2
                ),
                maxOutputToken = 256
            )
            val chat = candidate.createConversation(config)
            engine = candidate
            conversation = chat
            true
        } catch (error: Throwable) {
            candidate.close()
            throw error
        }
    }

    suspend fun reply(prompt: String, onText: (String) -> Unit) = withContext(Dispatchers.IO) {
        val active = conversation ?: error("ابتدا باید مدل هوش مصنوعی را بارگذاری کنی.")
        val identityQuestion = Regex(
            "(تو کی هستی|اسمت چیه|اسم تو چیه|نامت چیه|خودت رو معرفی کن|خودتو معرفی کن)"
        )
        if (identityQuestion.containsMatchIn(prompt.trim())) {
            onText("من همراه هستم، دستیار هوش مصنوعی شما.")
            return@withContext
        }

        var generated = ""
        var repetitionDetected = false
        active.sendMessageAsync(prompt).collect { piece ->
            if (!repetitionDetected) {
                val next = generated + piece.toString()
                val repeatedPattern = Regex("(.{2,32})\\1{3,}", RegexOption.DOT_MATCHES_ALL)
                    .find(next)
                if (repeatedPattern != null) {
                    val safeText = next.substring(0, repeatedPattern.range.first)
                    if (safeText.length > generated.length) {
                        onText(safeText.substring(generated.length))
                    }
                    repetitionDetected = true
                } else {
                    onText(piece.toString())
                    generated = next
                }
            }
        }
    }

    fun close() {
        conversation?.close()
        conversation = null
        engine?.close()
        engine = null
    }
}
