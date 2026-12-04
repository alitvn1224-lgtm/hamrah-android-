package com.hamrah.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

private data class ChatMessage(val text: String, val fromUser: Boolean)

class MainActivity : ComponentActivity() {
    private lateinit var localAi: LocalAiEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        localAi = LocalAiEngine(applicationContext)
        setContent { HamrahApp() }
    }

    override fun onDestroy() {
        if (::localAi.isInitialized) localAi.close()
        super.onDestroy()
    }

    @Composable
    private fun HamrahApp() {
        var input by remember { mutableStateOf("") }
        var status by remember { mutableStateOf("برای شروع، فایل مدل هوش مصنوعی را انتخاب کن.") }
        var ready by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        val messages = remember {
            mutableStateListOf(ChatMessage("سلام، من همراه هستم. برای پاسخ‌گویی آفلاین ابتدا باید مدل را بارگذاری کنی.", false))
        }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                lifecycleScope.launch {
                    busy = true
                    status = "در حال کپی‌کردن فایل مدل در حافظه برنامه..."
                    try {
                        contentResolver.openInputStream(uri)?.let { localAi.installModel(it) }
                            ?: error("خواندن فایل انتخاب‌شده ممکن نشد.")
                        status = "فایل مدل ذخیره شد؛ در حال راه‌اندازی موتور روی گوشی..."
                        localAi.loadModel()
                        ready = true
                        status = "موتور آفلاین آماده است."
                    } catch (error: Throwable) {
                        ready = false
                        status = "بارگذاری ناموفق: ${error.message ?: "خطای ناشناخته"}"
                    } finally {
                        busy = false
                    }
                }
            }
        }

        MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF356859), secondary = Color(0xFF82A895), background = Color(0xFFF5F7F5))) {
            Column(Modifier.fillMaxSize().background(Color(0xFFF5F7F5)).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("همراه", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color(0xFF244D42))
                        Text("دستیار هوش مصنوعی روی گوشی", style = MaterialTheme.typography.bodyMedium, color = Color.Gray)
                    }
                    Text(if (ready) "●" else "○", color = if (ready) Color(0xFF4C9B70) else Color.Gray)
                }
                HorizontalDivider()
                Text(status, style = MaterialTheme.typography.bodySmall, color = Color(0xFF455A50), modifier = Modifier.padding(vertical = 10.dp))
                OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(if (ready) "انتخاب یا جایگزینی مدل" else "انتخاب فایل مدل آفلاین")
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(messages) { _, msg ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (msg.fromUser) Arrangement.End else Arrangement.Start) {
                            Surface(color = if (msg.fromUser) Color(0xFFDCECE4) else Color.White, shape = RoundedCornerShape(18.dp), shadowElevation = 1.dp, modifier = Modifier.widthIn(max = 300.dp)) {
                                Text(msg.text, Modifier.padding(14.dp), color = Color(0xFF24332D))
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f), placeholder = { Text("پیامت را بنویس...") }, shape = RoundedCornerShape(24.dp), maxLines = 4, enabled = ready && !busy)
                    Button(
                        onClick = {
                            val prompt = input.trim()
                            if (prompt.isNotEmpty() && ready && !busy) {
                                messages.add(ChatMessage(prompt, true))
                                input = ""
                                busy = true
                                messages.add(ChatMessage("", false))
                                val answerIndex = messages.lastIndex
                                lifecycleScope.launch {
                                    try {
                                        localAi.reply(prompt) { piece ->
                                            runOnUiThread {
                                                val current = messages[answerIndex]
                                                messages[answerIndex] = current.copy(text = current.text + piece)
                                            }
                                        }
                                    } catch (error: Throwable) {
                                        messages[answerIndex] = ChatMessage("خطا در پاسخ‌گویی: ${error.message ?: "نامشخص"}", false)
                                    } finally {
                                        busy = false
                                    }
                                }
                            }
                        },
                        enabled = ready && !busy && input.isNotBlank(),
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp)
                    ) { Text("ارسال") }
                }
                Text("پردازش محلی • مدل روی حافظه گوشی", style = MaterialTheme.typography.labelSmall, color = Color.Gray, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp))
            }
        }
    }
}
