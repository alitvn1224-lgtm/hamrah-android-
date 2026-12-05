package com.hamrah.app

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class ChatMessage(val text: String, val fromUser: Boolean)

class MainActivity : ComponentActivity() {
    private val modelStatus = mutableStateOf("برای شروع، یک فایل مدل GGUF انتخاب کن.")
    private val modelReady = mutableStateOf(false)
    private val busy = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val modelPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            uri?.let { copyAndLoadModel(it) }
        }

        setContent {
            HamrahApp(
                modelStatus = modelStatus.value,
                modelReady = modelReady.value,
                busy = busy.value,
                onPickModel = {
                    modelPicker.launch(arrayOf("application/octet-stream", "application/x-gguf", "*/*"))
                },
                onSend = { messages, userText, onReply ->
                    if (!modelReady.value || busy.value || userText.isBlank()) return@HamrahApp
                    busy.value = true
                    lifecycleScope.launch {
                        val prompt = buildString {
                            append("You are Hamrah, a helpful Persian-speaking assistant. Answer naturally in Persian.\n\n")
                            messages.takeLast(8).forEach { message ->
                                append(if (message.fromUser) "User: " else "Assistant: ")
                                append(message.text)
                                append("\n")
                            }
                            append("User: ")
                            append(userText.trim())
                            append("\nAssistant:")
                        }
                        val answer = withContext(Dispatchers.IO) {
                            runCatching { NativeLlama.generate(prompt, 256) }
                                .getOrElse { "خطا در اجرای مدل: ${it.message ?: "خطای نامشخص"}" }
                        }
                        onReply(answer)
                        busy.value = false
                    }
                }
            )
        }
    }

    private fun copyAndLoadModel(uri: Uri) {
        lifecycleScope.launch {
            busy.value = true
            modelReady.value = false
            modelStatus.value = "در حال کپی مدل به حافظه داخلی برنامه…"
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val modelsDir = File(filesDir, "models").apply { mkdirs() }
                    val modelFile = File(modelsDir, "hamrah-model.gguf")
                    contentResolver.openInputStream(uri)?.use { input ->
                        modelFile.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("فایل انتخاب‌شده قابل خواندن نیست.")
                    val errorText = NativeLlama.loadModel(modelFile.absolutePath, 2048, 4)
                    if (errorText.isNotBlank()) error(errorText)
                    modelFile.absolutePath
                }
            }
            result.onSuccess {
                modelReady.value = true
                modelStatus.value = "مدل روی گوشی بارگذاری شد؛ پاسخ‌گویی به‌صورت محلی انجام می‌شود."
            }.onFailure {
                modelStatus.value = "بارگذاری ناموفق: ${it.message ?: "خطای نامشخص"}"
            }
            busy.value = false
        }
    }
}

@Composable
fun HamrahApp(
    modelStatus: String,
    modelReady: Boolean,
    busy: Boolean,
    onPickModel: () -> Unit,
    onSend: (List<ChatMessage>, String, (String) -> Unit) -> Unit
) {
    var input by remember { mutableStateOf("") }
    var messages by remember {
        mutableStateOf(listOf(ChatMessage("سلام، من همراه هستم. برای فعال شدن هوش مصنوعی، یک مدل GGUF از بخش بالای صفحه انتخاب کن.", false)))
    }

    MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF356859), secondary = Color(0xFF82A895), background = Color(0xFFF5F7F5))) {
        Column(Modifier.fillMaxSize().background(Color(0xFFF5F7F5)).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("همراه", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color(0xFF244D42))
                    Text("دستیار هوشمند روی خود گوشی", style = MaterialTheme.typography.bodyMedium, color = Color.Gray)
                }
                Text(if (modelReady) "●" else "○", color = if (modelReady) Color(0xFF4C9B70) else Color.Gray)
            }
            Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(modelStatus, style = MaterialTheme.typography.bodySmall, color = Color(0xFF34443D))
                    OutlinedButton(onClick = onPickModel, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                        Text(if (modelReady) "انتخاب یا تعویض مدل GGUF" else "انتخاب مدل GGUF از گوشی")
                    }
                    Text("برای گوشی‌های میان‌رده، مدل کم‌حجم ۱ تا ۱٫۵ میلیارد پارامتری با کوانت‌سازی Q4 پیشنهاد می‌شود.", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                }
            }
            HorizontalDivider(Modifier.padding(top = 10.dp))
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(messages) { msg ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (msg.fromUser) Arrangement.End else Arrangement.Start) {
                        Surface(color = if (msg.fromUser) Color(0xFFDCECE4) else Color.White, shape = RoundedCornerShape(18.dp), shadowElevation = 1.dp, modifier = Modifier.widthIn(max = 320.dp)) {
                            Text(msg.text, Modifier.padding(14.dp), color = Color(0xFF24332D))
                        }
                    }
                }
                if (busy && modelReady) {
                    item { Text("همراه در حال فکر کردن است…", color = Color.Gray, style = MaterialTheme.typography.bodySmall) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("پیامت را بنویس…") },
                    shape = RoundedCornerShape(24.dp),
                    maxLines = 4,
                    enabled = modelReady && !busy
                )
                Button(
                    onClick = {
                        val text = input.trim()
                        if (text.isNotEmpty() && modelReady && !busy) {
                            val history = messages
                            messages = messages + ChatMessage(text, true)
                            input = ""
                            onSend(history, text) { reply -> messages = messages + ChatMessage(reply, false) }
                        }
                    },
                    enabled = modelReady && !busy && input.isNotBlank(),
                    shape = RoundedCornerShape(24.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp)
                ) { Text("ارسال") }
            }
            Text("موتور محلی llama.cpp • بدون نیاز به سرور یا API", style = MaterialTheme.typography.labelSmall, color = Color.Gray, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp))
        }
    }
}
