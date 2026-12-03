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
                    "تو «همراه» هستی؛ یک دستیار هوشمند، دقیق، صمیمی و قابل اعتماد. " +
                    "همیشه به زبان فارسی روان و طبیعی پاسخ بده، مگر اینکه کاربر زبان دیگری بخواهد. " +
                    "پاسخ را مستقیم و مرتبط با سؤال بنویس. اگر چیزی را نمی‌دانی، صادقانه بگو و حدس را به‌جای واقعیت ارائه نکن. " +
                    "از ساختن اطلاعات، تکرار بی‌ربط سؤال و خروجی‌های نامفهوم خودداری کن. " +
                    "پاسخ‌ها را تا حد امکان روشن و مختصر نگه دار."
                ),
                samplerConfig = SamplerConfig(
                    topK = 40,
                    topP = 0.9,
                    temperature = 0.35
                ),
                maxOutputToken = 512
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
        active.sendMessageAsync(prompt).collect { piece -> onText(piece.toString()) }
    }

    fun close() {
        conversation?.close()
        conversation = null
        engine?.close()
        engine = null
    }
}
