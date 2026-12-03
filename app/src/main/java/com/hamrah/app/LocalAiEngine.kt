package com.hamrah.app

import android.content.Context
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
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
        source.use { input -> target.outputStream().use { output -> input.copyTo(output) } }
        target
    }

    suspend fun loadModel(): Boolean = withContext(Dispatchers.IO) {
        close()
        val model = File(modelDirectory, "hamrah-model.litertlm")
        require(model.exists() && model.length() > 0L) { "فایل مدل هنوز انتخاب نشده است." }
        val candidate = Engine(EngineConfig(modelPath = model.absolutePath))
        try {
            candidate.initialize()
            val chat = candidate.createConversation()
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
