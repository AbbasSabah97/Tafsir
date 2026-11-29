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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abbassabah.tafsir.data.local.ContentImporter
import com.abbassabah.tafsir.data.local.ImportResult
import com.abbassabah.tafsir.data.local.provideTafsirDatabase
import com.abbassabah.tafsir.data.local.entity.AyahEntity
import com.abbassabah.tafsir.data.local.entity.SurahEntity
import com.abbassabah.tafsir.data.local.entity.TafsirTextEntity
import com.abbassabah.tafsir.data.local.entity.ReadingProgressEntity
import com.abbassabah.tafsir.data.repository.ReadingRepository
import com.abbassabah.tafsir.prayer.PrayerCalculator
import com.abbassabah.tafsir.prayer.PrayerSettings
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val database = remember { provideTafsirDatabase(context) }
    val repository = remember { ReadingRepository(database) }
    var selected by remember { mutableIntStateOf(0) }
    var refresh by remember { mutableIntStateOf(0) }
    var progress by remember { mutableStateOf<ReadingProgressEntity?>(null) }
    var ayah by remember { mutableStateOf<AyahEntity?>(null) }
    var surah by remember { mutableStateOf<SurahEntity?>(null) }
    var tafsir by remember { mutableStateOf<List<TafsirTextEntity>>(emptyList()) }
    var importMessage by remember { mutableStateOf("جارٍ تجهيز المصحف والتفسير لأول تشغيل…") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(refresh) {
        try {
            val result = ContentImporter.importIfNeeded(context, database)
            importMessage = when (result) {
                ImportResult.AlreadyImported -> "المحتوى متاح محلياً"
                is ImportResult.Imported -> "اكتمل استيراد " + result.ayahs + " آية و" + result.tafsirAyahs + " موضعاً من تفسير الطبري"
            }
            progress = repository.getOrCreateProgress()
            val current = progress!!
            ayah = repository.browseAyah(current.currentSurah, current.currentAyah)
            surah = database.tafsirDao().getSurah(current.currentSurah)
            tafsir = repository.tafsir(current.currentSurah, current.currentAyah)
            errorMessage = null
        } catch (error: Exception) {
            errorMessage = error.message ?: "تعذر تحميل المحتوى المحلي"
            importMessage = "لم يكتمل استيراد المحتوى"
        }
    }

    Scaffold(containerColor = Paper, bottomBar = {
        NavigationBar(containerColor = Color.White) {
            val titles = listOf("الرئيسية", "القرآن", "السجل", "الإحصائيات", "الإعدادات")
            val icons = listOf(Icons.Default.Home, Icons.Default.MenuBook, Icons.Default.History, Icons.Default.Insights, Icons.Default.Settings)
            titles.forEachIndexed { index, title ->
                NavigationBarItem(selected = selected == index, onClick = { selected = index }, icon = { Icon(icons[index], contentDescription = title) }, label = { Text(title, fontSize = 10.sp) })
            }
        }
    }) { padding ->
        when (selected) {
            0 -> HomeScreen(padding, ayah, surah, tafsir, progress, importMessage, errorMessage) {
                scope.launch {
                    try { repository.completeCurrent(); refresh++ }
                    catch (error: Exception) { errorMessage = error.message ?: "تعذر تسجيل الإكمال" }
                }
            }
            1 -> QuranIndexScreen(padding, repository) { s, a ->
                scope.launch {
                    ayah = repository.browseAyah(s, a)
                    surah = database.tafsirDao().getSurah(s)
                    tafsir = repository.tafsir(s, a)
                    selected = 0
                }
            }
            2 -> SimpleScreen(padding, "سجل القراءة", "يُحفظ سجل الآيات المكتملة محلياً على جهازك.")
            3 -> SimpleScreen(padding, "إحصائيات القراءة", "إنجاز اليوم: " + (progress?.completedToday ?: 0) + " / 5")
            else -> SimpleScreen(padding, "الإعدادات", "الموقع: الحلة، بابل\nالمحتوى: متاح دون إنترنت")
        }
    }
}

@Composable
private fun HomeScreen(
    padding: PaddingValues, ayah: AyahEntity?, surah: SurahEntity?,
    tafsir: List<TafsirTextEntity>, progress: ReadingProgressEntity?,
    importMessage: String, errorMessage: String?, onComplete: () -> Unit
) {
    val prayerSchedule = remember { PrayerCalculator.schedule(LocalDate.now(), 32.4721, 44.4217, ZoneId.of("Asia/Baghdad"), PrayerSettings.hillaDefaults()) }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("hh:mm a") }
    Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column { Text("السلام عليكم", color = Forest, fontSize = 14.sp); Text("رحلتك مع القرآن", color = Ink, fontSize = 25.sp, fontWeight = FontWeight.Bold) }
            Surface(color = Forest, shape = MaterialTheme.shapes.large) { Icon(Icons.Default.MenuBook, null, tint = Color.White, modifier = Modifier.padding(12.dp).size(26.dp)) }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Forest), shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("آيتك الحالية", color = Color(0xFFDCE8DF))
                if (ayah == null || progress == null) {
                    CircularProgressIndicator(color = Gold)
                    Text(importMessage, color = Color.White, textAlign = TextAlign.Center)
                } else {
                    Text("سورة " + (surah?.nameArabic ?: progress.currentSurah.toString()) + " · الآية " + progress.currentAyah, color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text(ayah.textArabic, color = Color.White, fontSize = 25.sp, textAlign = TextAlign.Center, lineHeight = 44.sp)
                    Text("إنجاز اليوم: " + progress.completedToday + " / 5", color = Color(0xFFDCE8DF))
                    Button(onClick = onComplete, colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text("إكمال القراءة والانتقال للآية التالية") }
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("تفسير الطبري", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Forest)
                if (tafsir.isEmpty()) Text("لا يتوفر نص تفسير مرتبط بهذه الآية في النسخة المستوردة.", color = Color.Gray, fontSize = 13.sp)
                else tafsir.forEach { item -> Text(item.text, color = Ink, fontSize = 15.sp, lineHeight = 29.sp, textAlign = TextAlign.Start) }
                Text("المصدر الوحيد: جامع البيان عن تأويل آي القرآن — الإمام الطبري", color = Color.Gray, fontSize = 10.sp)
            }
        }
        Text("مواقيت الصلاة", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("الحلة، بابل", color = Forest, fontWeight = FontWeight.SemiBold)
                if (prayerSchedule == null) Text("تعذر حساب المواقيت لهذا اليوم.", color = Color.Gray, fontSize = 12.sp)
                else prayerSchedule.prayers.forEach { entry ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(entry.prayer.title, color = Ink, fontSize = 13.sp)
                        Text(entry.time.format(timeFormatter), color = Forest, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
            }
        }
        Text(importMessage, color = Color.Gray, fontSize = 11.sp)
        errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
    }
}

@Composable
private fun QuranIndexScreen(padding: PaddingValues, repository: ReadingRepository, onSelect: (Int, Int) -> Unit) {
    var surahs by remember { mutableStateOf<List<SurahEntity>>(emptyList()) }
    LaunchedEffect(Unit) { surahs = repository.surahs() }
    Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("فهرس القرآن الكريم", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Forest)
        surahs.forEach { item ->
            TextButton(onClick = { onSelect(item.number, 1) }, modifier = Modifier.fillMaxWidth()) {
                Text(item.number.toString() + ". " + item.nameArabic + " · " + item.ayahCount + " آية", color = Ink)
            }
        }
    }
}

@Composable
private fun SimpleScreen(padding: PaddingValues, title: String, description: String) {
    Column(Modifier.fillMaxSize().padding(padding).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(title, fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Forest)
        Text(description, fontSize = 15.sp, lineHeight = 26.sp, color = Ink)
    }
}
