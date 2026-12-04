package com.hamrah.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import java.util.concurrent.atomic.AtomicBoolean

private data class ChatMessage(val text: String, val fromUser: Boolean)

class MainActivity : ComponentActivity() {
    private lateinit var localAi: LocalAiEngine
    private lateinit var voiceEngine: VoiceConversationEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        localAi = LocalAiEngine(applicationContext)
        voiceEngine = VoiceConversationEngine(applicationContext)
        setContent { HamrahApp() }
    }

    override fun onDestroy() {
        if (::localAi.isInitialized) localAi.close()
        if (::voiceEngine.isInitialized) voiceEngine.close()
        super.onDestroy()
    }

    @Composable
    private fun HamrahApp() {
        var input by remember { mutableStateOf("") }
        var status by remember { mutableStateOf("برای شروع، یکی از بسته‌های هوش مصنوعی را انتخاب و دانلود کن.") }
        var ready by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        var showModels by remember { mutableStateOf(!localAi.hasInstalledModel()) }
        var voiceReady by remember { mutableStateOf(false) }
        var recording by remember { mutableStateOf(false) }
        val stopRecording = remember { AtomicBoolean(false) }
        val preferences = remember { getSharedPreferences("hamrah_model_settings", MODE_PRIVATE) }
        var selectedTier by remember { mutableStateOf(ModelCatalog.tiers.firstOrNull { it.id == preferences.getString("selected_tier", "balanced") } ?: ModelCatalog.tiers[1]) }
        var downloadedBytes by remember { mutableLongStateOf(0L) }
        var totalBytes by remember { mutableLongStateOf(-1L) }
        val messages = remember {
            mutableStateListOf(ChatMessage("سلام، من همراه هستم. ابتدا بستهٔ هوش مصنوعی موردنظرت را دانلود کن.", false))
        }

        val startRecording: () -> Unit = {
            stopRecording.set(false)
            recording = true
            busy = true
            status = "دارم گوش می‌دهم؛ برای پایان صحبت، دکمه توقف را بزن."
            lifecycleScope.launch {
                try {
                    val audio = voiceEngine.recordUntilStopped { stopRecording.get() }
                    recording = false
                    status = "در حال تبدیل صدای تو به متن..."
                    val transcript = voiceEngine.transcribe(audio)
                    check(transcript.isNotBlank()) { "گفتار واضحی تشخیص داده نشد." }
                    messages.add(ChatMessage(transcript, true))
                    messages.add(ChatMessage("", false))
                    val answerIndex = messages.lastIndex
                    val answer = StringBuilder()
                    status = "همراه در حال فکر کردن است..."
                    localAi.reply(transcript) { piece ->
                        answer.append(piece)
                        runOnUiThread {
                            if (answerIndex < messages.size) {
                                messages[answerIndex] = messages[answerIndex].copy(text = answer.toString())
                            }
                        }
                    }
                    status = "در حال پاسخ صوتی فارسی..."
                    voiceEngine.speak(answer.toString())
                    status = "پاسخ صوتی تمام شد. برای گفت‌وگوی بعدی دکمه میکروفون را بزن."
                } catch (error: Throwable) {
                    status = "مکالمه صوتی ناموفق بود: ${error.message ?: "خطای ناشناخته"}"
                } finally {
                    recording = false
                    busy = false
                }
            }
        }
        val permissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) startRecording()
            else status = "برای مکالمه صوتی باید اجازه استفاده از میکروفون را بدهی."
        }

        LaunchedEffect(Unit) {
            if (localAi.hasInstalledModel()) {
                busy = true
                status = "مدل قبلی پیدا شد؛ در حال آماده‌سازی همراه..."
                try {
                    localAi.loadModel()
                    ready = true
                    showModels = false
                    status = "مدل آفلاین آماده است."
                } catch (error: Throwable) {
                    ready = false
                    showModels = true
                    status = "مدل ذخیره‌شده بارگذاری نشد: ${error.message ?: "خطای ناشناخته"}"
                } finally {
                    busy = false
                }
            }
            if (voiceEngine.hasVoicePack()) {
                busy = true
                try {
                    status = "بسته صوتی قبلی پیدا شد؛ در حال آماده‌سازی موتورهای فارسی..."
                    voiceEngine.load()
                    voiceReady = true
                    status = if (ready) "همراه و مکالمه صوتی آفلاین آماده‌اند." else "موتور صوتی آماده است؛ ابتدا مدل گفت‌وگو را نصب کن."
                } catch (error: Throwable) {
                    voiceReady = false
                    status = "بسته صوتی ذخیره‌شده بارگذاری نشد: ${error.message ?: "خطای ناشناخته"}"
                } finally {
                    busy = false
                }
            }
        }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                lifecycleScope.launch {
                    busy = true
                    status = "در حال کپی‌کردن فایل مدل در حافظه برنامه..."
                    try {
                        contentResolver.openInputStream(uri)?.let { localAi.installModel(it) }
                            ?: error("خواندن فایل انتخاب‌شده ممکن نشد.")
                        status = "فایل ذخیره شد؛ در حال راه‌اندازی موتور روی گوشی..."
                        localAi.loadModel()
                        ready = true
                        showModels = false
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

                if (!ready || showModels) {
                    Text("قدرت هوش مصنوعی را انتخاب کن", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color(0xFF244D42))
                    Text("مدل گفت‌وگو جداگانه دریافت می‌شود. بسته مکالمه صوتی فارسی را هم می‌توانی بعد از نصب مدل دانلود کنی؛ پردازش هر دو کاملاً روی گوشی است.", style = MaterialTheme.typography.bodySmall, color = Color.Gray, modifier = Modifier.padding(top = 5.dp, bottom = 10.dp))
                    ModelCatalog.tiers.forEach { tier ->
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp).clickable(enabled = !busy) { selectedTier = tier },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = if (selectedTier.id == tier.id) Color(0xFFE2F0E8) else Color.White),
                            border = if (selectedTier.id == tier.id) androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF4C8A6C)) else null
                        ) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = selectedTier.id == tier.id, onClick = { selectedTier = tier }, enabled = !busy)
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(tier.title, fontWeight = FontWeight.Bold, color = Color(0xFF244D42))
                                        if (tier.recommended) Text("پیشنهادی", color = Color(0xFF397653), style = MaterialTheme.typography.labelSmall)
                                    }
                                    Text(tier.modelName, style = MaterialTheme.typography.bodySmall)
                                    Text(tier.subtitle, style = MaterialTheme.typography.labelMedium, color = Color(0xFF397653))
                                    Text(tier.description, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                }
                            }
                        }
                    }
                    if (selectedTier.id == "powerful") {
                        Text("توجه: مدل قدرتمند به چند گیگابایت فضای خالی و RAM زیاد نیاز دارد و روی بسیاری از گوشی‌ها ممکن است روان اجرا نشود.", color = Color(0xFF9A5A18), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 6.dp))
                    }
                    if (busy && downloadedBytes > 0L) {
                        if (totalBytes > 0L) {
                            LinearProgressIndicator(progress = (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f), modifier = Modifier.fillMaxWidth())
                            Text("${formatBytes(downloadedBytes)} از ${formatBytes(totalBytes)}", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text("${formatBytes(downloadedBytes)} دریافت شده", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                        }
                    }
                    Button(
                        onClick = {
                            lifecycleScope.launch {
                                busy = true
                                downloadedBytes = 0L
                                totalBytes = -1L
                                status = "در حال دریافت ${selectedTier.modelName}..."
                                try {
                                    localAi.downloadModel(selectedTier) { downloaded, total ->
                                        runOnUiThread {
                                            downloadedBytes = downloaded
                                            totalBytes = total
                                        }
                                    }
                                    status = "دانلود کامل شد؛ در حال بارگذاری مدل روی گوشی..."
                                    localAi.loadModel()
                                    preferences.edit().putString("selected_tier", selectedTier.id).apply()
                                    ready = true
                                    showModels = false
                                    status = "همراه آماده است؛ از این پس مدل بدون اینترنت اجرا می‌شود."
                                    messages.add(ChatMessage("مدل ${selectedTier.title} نصب و آماده شد. حالا می‌توانی آفلاین با من گفتگو کنی.", false))
                                } catch (error: Throwable) {
                                    status = "دانلود یا بارگذاری ناموفق: ${error.message ?: "خطای ناشناخته"}"
                                } finally {
                                    busy = false
                                }
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(if (busy) "لطفاً صبر کن..." else "دانلود نسخهٔ ${selectedTier.title}")
                    }
                    OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                        Text("انتخاب فایل GGUF از گوشی")
                    }
                    if (ready) {
                        TextButton(onClick = { showModels = false }) { Text("بازگشت به گفتگو") }
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showModels = true }) { Text("تغییر یا ارتقای مدل") }
                    }

                    if (!voiceReady) {
                        OutlinedButton(
                            onClick = {
                                lifecycleScope.launch {
                                    busy = true
                                    status = "در حال دریافت موتور شنیدن و صدای فارسی..."
                                    try {
                                        voiceEngine.downloadVoicePack { label, received, total ->
                                            runOnUiThread {
                                                status = if (total > 0L) {
                                                    "$label: ${formatBytes(received)} از ${formatBytes(total)}"
                                                } else "$label: ${formatBytes(received)} دریافت شده"
                                            }
                                        }
                                        status = "بسته صوتی دریافت شد؛ در حال آماده‌سازی موتورهای صوتی..."
                                        voiceEngine.load()
                                        voiceReady = true
                                        status = "مکالمه صوتی فارسی آفلاین آماده است."
                                    } catch (error: Throwable) {
                                        status = "نصب بسته صوتی ناموفق بود: ${error.message ?: "خطای ناشناخته"}"
                                    } finally {
                                        busy = false
                                    }
                                }
                            },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("دانلود و آماده‌سازی مکالمه صوتی فارسی") }
                    } else {
                        Button(
                            onClick = {
                                if (recording) {
                                    stopRecording.set(true)
                                    status = "در حال پایان‌دادن به ضبط..."
                                } else if (!busy) {
                                    if (ContextCompat.checkSelfPermission(
                                            this@MainActivity, Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                    ) startRecording()
                                    else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            enabled = !busy || recording,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (recording) Color(0xFFB54A43) else Color(0xFF356859)
                            )
                        ) {
                            Text(if (recording) "پایان صحبت" else "🎙 شروع مکالمه صوتی")
                        }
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

    private fun formatBytes(bytes: Long): String {
        if (bytes < 1_000_000_000L) return "${"%.0f".format(bytes / 1_000_000.0)} مگابایت"
        return "${"%.2f".format(bytes / 1_000_000_000.0)} گیگابایت"
    }
}
