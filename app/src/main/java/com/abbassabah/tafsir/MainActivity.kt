package com.abbassabah.tafsir

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abbassabah.tafsir.prayer.PrayerCalculator
import com.abbassabah.tafsir.prayer.PrayerSettings
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val Forest = Color(0xFF315B4B)
private val Paper = Color(0xFFF7F5EF)
private val Gold = Color(0xFFC3A66B)
private val Ink = Color(0xFF242B27)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { TafsirTheme { TafsirApp() } }
    }
}

@Composable
private fun TafsirTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = lightColorScheme(primary = Forest, secondary = Gold, background = Paper, surface = Color.White, onBackground = Ink, onSurface = Ink), content = content)
}

@Composable
private fun TafsirApp() {
    var selected by remember { mutableStateOf(0) }
    var completed by remember { mutableStateOf(false) }
    val titles = listOf("الرئيسية", "القرآن", "السجل", "الإحصائيات", "الإعدادات")
    Scaffold(containerColor = Paper, bottomBar = {
        NavigationBar(containerColor = Color.White) {
            val icons = listOf(Icons.Default.Home, Icons.Default.MenuBook, Icons.Default.History, Icons.Default.Insights, Icons.Default.Settings)
            titles.forEachIndexed { index, title -> NavigationBarItem(selected = selected == index, onClick = { selected = index }, icon = { Icon(icons[index], contentDescription = title) }, label = { Text(title, fontSize = 10.sp) }) }
        }
    }) { padding ->
        when (selected) {
            0 -> HomeScreen(padding, completed) { completed = true }
            1 -> SimpleScreen(padding, "فهرس القرآن", "سيظهر هنا فهرس السور الـ114 بعد إضافة بيانات المصحف الموثقة.")
            2 -> SimpleScreen(padding, "سجل القراءة", "سيُحفظ سجل الآيات المكتملة محلياً على جهازك.")
            3 -> SimpleScreen(padding, "إحصائيات القراءة", "سيُعرض تقدمك الفعلي بعد بدء القراءة وإكمال الآيات.")
            else -> SimpleScreen(padding, "الإعدادات", "المدينة: الحلة، بابل\nالمظهر: فاتح\nالتشغيل: دون إنترنت")
        }
    }
}

@Composable
private fun HomeScreen(padding: PaddingValues, completed: Boolean, onComplete: () -> Unit) {
    val prayerSchedule = remember { PrayerCalculator.schedule(LocalDate.now(), 32.4721, 44.4217, ZoneId.of("Asia/Baghdad"), PrayerSettings.hillaDefaults()) }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("hh:mm a") }
    Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column { Text("السلام عليكم", color = Forest, fontSize = 14.sp); Text("رحلتك مع القرآن", color = Ink, fontSize = 25.sp, fontWeight = FontWeight.Bold) }
            Surface(color = Forest, shape = MaterialTheme.shapes.large) { Icon(Icons.Default.MenuBook, null, tint = Color.White, modifier = Modifier.padding(12.dp).size(26.dp)) }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Forest), shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("آيتك الحالية", color = Color(0xFFDCE8DF))
                Text("سورة الفاتحة · الآية ١", color = Color.White, fontWeight = FontWeight.SemiBold)
                Text("نص المصحف وتفسير الطبري سيظهران هنا بعد استيراد النسخ الموثقة.", color = Color.White, fontSize = 18.sp, textAlign = TextAlign.Center, lineHeight = 32.sp)
                Text("المحتوى الديني لم يُدمج بعد؛ لن نعرض نصاً غير موثق.", color = Color(0xFFDCE8DF), fontSize = 10.sp, textAlign = TextAlign.Center)
                Button(onClick = { /* Enabled when the verified Tabari text is imported. */ }, enabled = false, colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text("قراءة تفسير الطبري") }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("إنجاز اليوم", fontWeight = FontWeight.Bold); Text(if (completed) "1 / 5" else "0 / 5", color = Forest, fontWeight = FontWeight.Bold) }
                LinearProgressIndicator(progress = { if (completed) 0.2f else 0f }, modifier = Modifier.fillMaxWidth(), color = Forest, trackColor = Color(0xFFE7EAE5))
                Text(if (completed) "أكملت آية تجريبية — هذا المؤشر مؤقت حتى ربط قاعدة البيانات." else "ابدأ بقراءة تفسير آيتك الحالية.", color = Color.Gray, fontSize = 12.sp)
                OutlinedButton(onClick = onComplete, enabled = !completed, modifier = Modifier.fillMaxWidth()) { Text(if (completed) "تم تسجيل نموذج الإكمال" else "تجربة تسجيل الإكمال") }
            }
        }
        Text("مواقيت الصلاة", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("الحلة، بابل", color = Forest, fontWeight = FontWeight.SemiBold)
                if (prayerSchedule == null) {
                    Text("تعذر حساب المواقيت لهذا اليوم.", color = Color.Gray, fontSize = 12.sp)
                } else {
                    prayerSchedule.prayers.forEach { entry ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(entry.prayer.title, color = Ink, fontSize = 13.sp)
                            Text(entry.time.format(timeFormatter), color = Forest, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                    }
                    Text("الحساب الفلكي من محرك My-Prayer · الحلة · Asia/Baghdad", color = Color.Gray, fontSize = 10.sp)
                }
            }
        }
        Text("التذكير القادم", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("سيتم تفعيل التذكيرات الخمسة بعد استكمال محرك الصلاة والصلاحيات.", color = Color.Gray, fontSize = 12.sp)
    }
}

@Composable
private fun SimpleScreen(padding: PaddingValues, title: String, description: String) {
    Column(Modifier.fillMaxSize().padding(padding).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(title, fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Forest)
        Text(description, fontSize = 15.sp, lineHeight = 26.sp, color = Ink)
    }
}
