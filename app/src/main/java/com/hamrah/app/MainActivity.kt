package com.hamrah.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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

data class ChatMessage(val text: String, val fromUser: Boolean)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { HamrahApp() }
    }
}

@Composable
fun HamrahApp() {
    var input by remember { mutableStateOf("") }
    var messages by remember { mutableStateOf(listOf(ChatMessage("سلام، من همراه هستم. خوشحالم که اینجایی. در نسخه‌های بعدی موتور هوش مصنوعی محلی هم به من متصل می‌شود.", false))) }
    MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF356859), secondary = Color(0xFF82A895), background = Color(0xFFF5F7F5))) {
        Column(Modifier.fillMaxSize().background(Color(0xFFF5F7F5)).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("همراه", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Color(0xFF244D42))
                    Text("همیشه آماده‌ی شنیدن", style = MaterialTheme.typography.bodyMedium, color = Color.Gray)
                }
                Text("●", color = Color(0xFF4C9B70))
            }
            HorizontalDivider()
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(messages) { msg ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (msg.fromUser) Arrangement.End else Arrangement.Start) {
                        Surface(color = if (msg.fromUser) Color(0xFFDCECE4) else Color.White, shape = RoundedCornerShape(18.dp), shadowElevation = 1.dp, modifier = Modifier.widthIn(max = 300.dp)) {
                            Text(msg.text, Modifier.padding(14.dp), color = Color(0xFF24332D))
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f), placeholder = { Text("پیامت را بنویس...") }, shape = RoundedCornerShape(24.dp), maxLines = 4)
                Button(onClick = { if (input.isNotBlank()) { messages = messages + ChatMessage(input.trim(), true) + ChatMessage("پیامت دریافت شد. موتور پاسخ‌گوی هوشمند در مرحله‌ی بعد به برنامه متصل می‌شود.", false); input = "" } }, shape = RoundedCornerShape(24.dp), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp)) { Text("ارسال") }
            }
            Text("نسخه آزمایشی رابط کاربری • پردازش محلی هنوز متصل نشده", style = MaterialTheme.typography.labelSmall, color = Color.Gray, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp))
        }
    }
}
