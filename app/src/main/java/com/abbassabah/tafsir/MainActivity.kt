package com.abbassabah.tafsir

import android.os.Bundle
import android.os.Build
import android.Manifest
import android.text.Html
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abbassabah.tafsir.data.local.ContentImporter
import com.abbassabah.tafsir.data.local.ImportResult
import com.abbassabah.tafsir.data.local.provideTafsirDatabase
import com.abbassabah.tafsir.data.local.entity.AyahEntity
import com.abbassabah.tafsir.data.local.entity.SurahEntity
import com.abbassabah.tafsir.data.local.entity.TafsirTextEntity
import com.abbassabah.tafsir.data.local.entity.ReadingProgressEntity
import com.abbassabah.tafsir.data.local.entity.CompletedAyahEntity
import com.abbassabah.tafsir.data.local.entity.FavoriteEntity
import com.abbassabah.tafsir.data.repository.ReadingRepository
import com.abbassabah.tafsir.domain.summary.TabariSummary
import com.abbassabah.tafsir.prayer.PrayerCalculator
import com.abbassabah.tafsir.prayer.PrayerSettings
import com.abbassabah.tafsir.prayer.PrayerCities
import com.abbassabah.tafsir.prayer.PrayerKey
import com.abbassabah.tafsir.prayer.PrayerReminderScheduler
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

private val Forest = Color(0xFF315B4B)
private val Paper = Color(0xFFF7F5EF)
private val Gold = Color(0xFFC3A66B)
private val Ink = Color(0xFF242B27)

/** Decode HTML entities/tags from source dumps before Compose Text renders them. */
private fun readableTafsir(raw: String): String {
    var value = raw
        .replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ")
        .replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</li>"), "\n")
        .replace(Regex("(?i)</?(p|div|span|strong|b|em|i|u|ul|ol|li|h[1-6])[^>]*>"), " ")
    repeat(3) {
        value = Html.fromHtml(value, Html.FROM_HTML_MODE_LEGACY).toString()
    }
    return value
        .replace(Regex("<[^>]{1,200}>"), " ")
        .replace(Regex("&(?:nbsp|amp|quot|lt|gt|#39);", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("[\\t\\u00A0 ]+"), " ")
        .replace(Regex(" *\\n *"), "\n")
        .replace(Regex("\\n{3,}"), "\n\n")
        .trim()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                TafsirTheme { TafsirApp() }
            }
        }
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
    var isFavorite by remember { mutableStateOf(false) }
    var ayah by remember { mutableStateOf<AyahEntity?>(null) }
    var surah by remember { mutableStateOf<SurahEntity?>(null) }
    var tafsir by remember { mutableStateOf<List<TafsirTextEntity>>(emptyList()) }
    var isGuidedAyah by remember { mutableStateOf(true) }
    var importMessage by remember { mutableStateOf("جارٍ تجهيز المصحف والتفسير لأول تشغيل…") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(refresh) {
        try {
            val result = ContentImporter.importIfNeeded(context, database)
            importMessage = when (result) {
                ImportResult.AlreadyImported -> "المحتوى متاح محلياً"
                is ImportResult.Imported -> "اكتمل استيراد ${result.ayahs} آية و${result.tafsirAyahs} موضعاً من تفسير الطبري"
            }
            PrayerReminderScheduler.scheduleAll(context)
            progress = repository.getOrCreateProgress()
            val current = progress!!
            ayah = repository.browseAyah(current.currentSurah, current.currentAyah)
            surah = database.tafsirDao().getSurah(current.currentSurah)
            isGuidedAyah = true
            tafsir = repository.tafsir(current.currentSurah, current.currentAyah)
            isFavorite = repository.isFavorite(current.currentSurah, current.currentAyah)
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
                NavigationBarItem(selected = selected == index, onClick = { selected = index; if (index == 0) refresh++ }, icon = { Icon(icons[index], contentDescription = title) }, label = { Text(title, fontSize = 10.sp) })
            }
        }
    }) { padding ->
        when (selected) {
            0 -> HomeScreen(padding, ayah, surah, tafsir, progress, isGuidedAyah, importMessage, errorMessage, isFavorite, onToggleFavorite = {
                scope.launch {
                    val current = ayah ?: return@launch
                    if (isFavorite) repository.removeFavorite(current.surahNumber, current.ayahNumber)
                    else repository.addFavorite(current.surahNumber, current.ayahNumber)
                    isFavorite = !isFavorite
                }
            }, onRestartJourney = {
                scope.launch { if (repository.restartJourney()) refresh++ }
            }) {
                scope.launch {
                    try {
                        check(isGuidedAyah) { "التصفح الحر لا يغيّر مسار القراءة اليومية." }
                        repository.completeCurrent()
                        refresh++
                    }
                    catch (error: Exception) { errorMessage = error.message ?: "تعذر تسجيل الإكمال" }
                }
            }
            1 -> QuranBrowserScreen(padding, repository, onOpenFavorites = { selected = 5 }) { s, a ->
                scope.launch {
                    ayah = repository.browseAyah(s, a)
                    surah = database.tafsirDao().getSurah(s)
                    tafsir = repository.tafsir(s, a)
                    isFavorite = repository.isFavorite(s, a)
                    isGuidedAyah = progress?.let { it.currentSurah == s && it.currentAyah == a } == true
                    selected = 0
                }
            }
            2 -> HistoryScreen(padding, repository) { refresh++ }
            3 -> StatisticsScreen(padding, repository, progress)
            4 -> SettingsScreen(padding)
            5 -> FavoritesScreen(padding, repository) { s, a ->
                scope.launch {
                    ayah = repository.browseAyah(s, a)
                    surah = database.tafsirDao().getSurah(s)
                    tafsir = repository.tafsir(s, a)
                    isFavorite = repository.isFavorite(s, a)
                    isGuidedAyah = progress?.let { it.currentSurah == s && it.currentAyah == a } == true
                    selected = 0
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(
    padding: PaddingValues, ayah: AyahEntity?, surah: SurahEntity?,
    tafsir: List<TafsirTextEntity>, progress: ReadingProgressEntity?,
    isGuidedAyah: Boolean, importMessage: String, errorMessage: String?, isFavorite: Boolean, onToggleFavorite: () -> Unit, onRestartJourney: () -> Unit, onComplete: () -> Unit
) {
    val context = LocalContext.current
    val prayerPrefs = remember { context.getSharedPreferences(PrayerReminderScheduler.PREFS, android.content.Context.MODE_PRIVATE) }
    val cityId = prayerPrefs.getString("city_id", "hilla") ?: "hilla"
    val city = PrayerCities.byId(cityId) ?: PrayerCities.byId("hilla")!!
    val method = prayerPrefs.getString("method", "jafari") ?: "jafari"
    val customLat = prayerPrefs.getString("custom_latitude", null)?.toDoubleOrNull()
    val customLon = prayerPrefs.getString("custom_longitude", null)?.toDoubleOrNull()
    val useCustomLocation = prayerPrefs.getBoolean("use_custom_location", false) && customLat != null && customLon != null && customLat in -90.0..90.0 && customLon in -180.0..180.0
    val latitude = if (useCustomLocation) customLat!! else city.latitude
    val longitude = if (useCustomLocation) customLon!! else city.longitude
    val prayerSettings = PrayerSettings(
        cityId = city.id,
        method = method,
        enabled = PrayerKey.values().associateWith { prayerPrefs.getBoolean("enabled_${it.name}", true) },
        offsets = PrayerKey.values().associateWith { prayerPrefs.getInt("offset_${it.name}", 0) }
    )
    val prayerSchedule = remember(cityId, method, latitude, longitude, prayerSettings) {
        PrayerCalculator.schedule(LocalDate.now(ZoneId.of("Asia/Baghdad")), latitude, longitude, ZoneId.of("Asia/Baghdad"), prayerSettings)
    }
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
                    Text("سورة " + (surah?.nameArabic ?: "—") + " · الآية " + (ayah?.ayahNumber ?: "—"), color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text(if (isGuidedAyah) "هذه آيتك ضمن مسار القراءة اليومي" else "تصفح حر — لا يؤثر في تقدمك اليومي", color = Color(0xFFDCE8DF), fontSize = 12.sp)
                    Text(ayah.textArabic, color = Color.White, fontSize = 25.sp, textAlign = TextAlign.Center, lineHeight = 44.sp)
                    TextButton(onClick = onToggleFavorite) {
                        Icon(if (isFavorite) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, contentDescription = "المفضلة", tint = Gold)
                        Text(if (isFavorite) "إزالة من المفضلة" else "إضافة إلى المفضلة", color = Color.White)
                    }
                    Text("إنجاز اليوم: " + progress.completedToday + " / 5", color = Color(0xFFDCE8DF))
                    if (progress.journeyCompleted) {
                        Text("أتممت قراءة القرآن الكريم كاملاً. تقبل الله منك.", color = Color(0xFFDCE8DF), textAlign = TextAlign.Center)
                        Button(onClick = onRestartJourney, colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) {
                            Text("بدء رحلة جديدة")
                        }
                    }
                    Button(
                        onClick = onComplete,
                        enabled = isGuidedAyah && progress.completedToday < 5 && !progress.journeyCompleted,
                        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                    ) { Text(if (!isGuidedAyah) "العودة إلى آيتك اليومية لإكمال القراءة" else if (progress.completedToday >= 5) "اكتمل ورد اليوم" else "إكمال القراءة والانتقال للآية التالية") }
                }
            }
        }
        TabariSummaryCard(tafsir, surah)
        Text("مواقيت الصلاة", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${city.name}، العراق", color = Forest, fontWeight = FontWeight.SemiBold)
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
private fun TabariSummaryCard(items: List<TafsirTextEntity>, surah: SurahEntity?) {
    val sourceText = remember(items) { items.joinToString("\n\n") { readableTafsir(it.text) } }
    val summary = remember(sourceText) {
        com.abbassabah.tafsir.domain.summary.TabariSummary.summarize(sourceText)
    }
    val hasExplicitAsbabMarker = remember(sourceText) {
        listOf("سبب نزول هذه الآية", "سبب نزول الآية", "نزلت هذه الآية", "أنزلت هذه الآية")
            .any(sourceText::contains)
    }
    Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("تفسير الآية من جامع البيان للطبري", fontWeight = FontWeight.Bold, fontSize = 19.sp, color = Forest)
            Text(
                "سورة ${surah?.nameArabic ?: "—"} · ${revelationLabel(surah?.revelationType ?: "unknown")} · ${surah?.ayahCount ?: "—"} آية",
                color = Color.Gray, fontSize = 12.sp
            )
            if (surah?.number != 9 && surah?.number != 1 && items.firstOrNull()?.ayahNumber == 1) {
                Text("بسم الله الرحمن الرحيم", color = Gold, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            }
            InfoSection("سبب النزول", if (hasExplicitAsbabMarker)
                "ورد في نص الطبري تصريح بذكر سبب نزول، لكن لم يُتحقق من الرواية هنا بمصدر حديثي مستقل؛ لذلك لا تُعرض بوصفها سبباً ثابتاً."
            else "لم يظهر في المقطع المستورد تصريح واضح بسبب نزول هذه الآية. وهذا لا يثبت عدم وجود سبب نزول في مصادر أخرى.")
            InfoSection("مكان النزول", "تصنيف السورة: ${revelationLabel(surah?.revelationType ?: "unknown")}. هذا تصنيف على مستوى السورة، ولا يثبت وحده مكان نزول هذه الآية بعينها.")
            InfoSection("المعنى والتفسير", if (summary.isBlank())
                "لم يُستخرج نص تفسيري آمن بعد تنقية صيغ النقل؛ راجع نص المصدر قبل اعتماد معنى للآية."
            else summary)
            if (summary.isNotBlank()) {
                Text("عدد كلمات الخلاصة: ${com.abbassabah.tafsir.domain.summary.TabariSummary.wordCount(summary)} / 500",
                    color = Color.Gray, fontSize = 11.sp)
            }
            InfoSection("المقصد والرسالة", "لا تُضاف خلاصة مقاصدية مستقلة ما لم تكن مستندة بوضوح إلى نص الطبري؛ تجنباً لنسبة استنتاج غير موثق إليه.")
            InfoSection("السياق القرآني", "لم يُتحقق آلياً من صلة هذه الآية بما قبلها أو بعدها في هذه النسخة؛ لا تُعرض علاقة سياقية على أنها ثابتة دون مراجعة.")
            Text(
                "المصدر: تفسير الطبري، نسخة Quranpedia book 4. الخلاصة استخراجية محافظة وليست إعادة صياغة علمية مكتملة، وسبب النزول والسياق يحتاجان مراجعة مستقلة.",
                color = Color.Gray, fontSize = 11.sp
            )
        }
    }
}

/** Only report an occasion when the imported Tabari passage explicitly labels it. */
private fun extractAsbabAlNuzul(text: String): String {
    if (text.isBlank()) return "لا تتوفر رواية في النص المستورد لهذه الآية."
    val markers = listOf("سبب نزول هذه الآية", "سبب نزول الآية", "نزلت هذه الآية", "أنزلت هذه الآية")
    val marker = markers.firstOrNull { text.contains(it) }
        ?: return "لم يرد في المقطع المستورد سبب نزول صريح لهذه الآية."
    val index = text.indexOf(marker)
    val sentenceEnd = text.indexOfAny(charArrayOf('.', '。', '؛', '؟'), index)
    val end = if (sentenceEnd in (index + marker.length)..(index + 700)) sentenceEnd else (index + 420).coerceAtMost(text.length)
    return text.substring(index, end).trim().take(420)
}

/** A compact, readable extract from the source; avoids inventing a scholarly summary. */
private fun conciseTabariExcerpt(text: String): String {
    val cleaned = text.replace(Regex("\\s+"), " ").trim()
    val firstMeaningful = cleaned.split(Regex("(?<=[.!؟؛])\\s+"))
        .firstOrNull { it.length > 35 } ?: cleaned
    return firstMeaningful.take(420).let { if (firstMeaningful.length > 420) it.trimEnd() + "…" else it }
}

@Composable
private fun InfoSection(title: String, body: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, color = Forest, fontWeight = FontWeight.Bold, fontSize = 15.sp, textAlign = TextAlign.Right)
        Text(body, color = Ink, fontSize = 14.sp, lineHeight = 25.sp, textAlign = TextAlign.Right)
    }
}

@Composable
private fun QuranBrowserScreen(padding: PaddingValues, repository: ReadingRepository, onOpenFavorites: () -> Unit, onSelect: (Int, Int) -> Unit) {
    var surahs by remember { mutableStateOf<List<SurahEntity>>(emptyList()) }
    var selectedSurah by remember { mutableStateOf<SurahEntity?>(null) }
    var ayahs by remember { mutableStateOf<List<AyahEntity>>(emptyList()) }
    LaunchedEffect(Unit) { surahs = repository.surahs() }
    Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
        if (selectedSurah == null) {
            Text("القرآن الكريم", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Forest)
            Text("اختر السورة التي تريد قراءتها", color = Color.Gray, fontSize = 14.sp)
            TextButton(onClick = onOpenFavorites, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Bookmarks, contentDescription = null, tint = Forest)
                Spacer(Modifier.width(6.dp))
                Text("الآيات المفضلة")
            }
            Spacer(Modifier.height(12.dp))
            if (surahs.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("جارٍ تحميل فهرس السور…", color = Color.Gray) }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    items(surahs, key = { it.number }) { item ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable {
                                selectedSurah = item
                                ayahs = emptyList()
                            },
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text(item.nameArabic, color = Forest, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                    Text("${item.ayahCount} آية · " + revelationLabel(item.revelationType), color = Color.Gray, fontSize = 12.sp)
                                }
                                Text(item.number.toString(), color = Gold, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            }
                        }
                    }
                }
            }
        } else {
            val current = selectedSurah!!
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { selectedSurah = null; ayahs = emptyList() }) { Icon(Icons.Default.ArrowForward, contentDescription = "العودة إلى فهرس السور", tint = Forest) }
                Column {
                    Text("سورة ${current.nameArabic}", fontSize = 23.sp, fontWeight = FontWeight.Bold, color = Forest)
                    Text("${revelationLabel(current.revelationType)} · ${current.ayahCount} آية", color = Color.Gray, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            LaunchedEffect(current.number) { ayahs = repository.ayahs(current.number) }
            if (ayahs.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Forest) }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ayahs, key = { it.ayahNumber }) { verse ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { onSelect(current.number, verse.ayahNumber) },
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("الآية ${verse.ayahNumber}", color = Gold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text(verse.textArabic, color = Ink, fontSize = 22.sp, lineHeight = 39.sp, textAlign = TextAlign.Right, modifier = Modifier.fillMaxWidth())
                                Text("عرض التفسير", color = Forest, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun revelationLabel(value: String): String = when (value.lowercase()) {
    "meccan", "makki", "مكية" -> "مكية"
    "medinan", "madani", "مدنية" -> "مدنية"
    else -> "غير محدد"
}

@Composable
private fun SettingsScreen(padding: PaddingValues) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PrayerReminderScheduler.PREFS, android.content.Context.MODE_PRIVATE) }
    var cityId by remember { mutableStateOf(prefs.getString("city_id", "hilla") ?: "hilla") }
    var method by remember { mutableStateOf(prefs.getString("method", "jafari") ?: "jafari") }
    var enabled by remember { mutableStateOf(PrayerKey.values().associateWith { prefs.getBoolean("enabled_${it.name}", true) }) }
    var offsets by remember { mutableStateOf(PrayerKey.values().associateWith { prefs.getInt("offset_${it.name}", 0).toString() }) }
    var latitude by remember { mutableStateOf(prefs.getString("custom_latitude", "") ?: "") }
    var longitude by remember { mutableStateOf(prefs.getString("custom_longitude", "") ?: "") }
    var useCustomLocation by remember { mutableStateOf(prefs.getBoolean("use_custom_location", false)) }
    var expandedCity by remember { mutableStateOf(false) }
    var expandedMethod by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("تُجدول التذكيرات حسب المواقيت المحسوبة، دون تعويض الإشعارات الفائتة.") }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        status = if (granted) "تم السماح بالإشعارات." else "الإشعارات متوقفة حتى تمنح التطبيق الإذن."
    }
    fun saveAndSchedule() {
        val lat = latitude.toDoubleOrNull()
        val lon = longitude.toDoubleOrNull()
        if (useCustomLocation && (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0)) {
            status = "أدخل خط عرض بين -90 و90 وخط طول بين -180 و180."
            return
        }
        if (offsets.values.any { value -> value.toIntOrNull() == null || value.toInt() !in -180..180 }) {
            status = "أدخل تصحيحاً صحيحاً بين -180 و180 دقيقة لكل صلاة."
            return
        }
        prefs.edit().putString("city_id", cityId).putString("method", method)
            .putString("custom_latitude", latitude.trim()).putString("custom_longitude", longitude.trim())
            .putBoolean("use_custom_location", useCustomLocation).apply {
                PrayerKey.values().forEach { prayer ->
                    putBoolean("enabled_${prayer.name}", enabled[prayer] ?: true)
                    putInt("offset_${prayer.name}", offsets[prayer]?.toIntOrNull() ?: 0)
                }
            }.apply()
        PrayerReminderScheduler.scheduleAll(context)
        status = "تم حفظ الإعدادات وتحديث مواعيد التذكير."
    }
    Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("الإعدادات", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Forest)
        Text("الموقع", color = Forest, fontWeight = FontWeight.Bold)
        Box {
            OutlinedButton(onClick = { expandedCity = true }, modifier = Modifier.fillMaxWidth()) { Text(PrayerCities.byId(cityId)?.name ?: "الحلة") }
            DropdownMenu(expanded = expandedCity, onDismissRequest = { expandedCity = false }) {
                PrayerCities.all.forEach { city -> DropdownMenuItem(text = { Text(city.name) }, onClick = { cityId = city.id; expandedCity = false }) }
            }
        }
        Text("إحداثيات الموقع (اختياري)", color = Forest, fontWeight = FontWeight.Bold)
        Text("يمكنك استخدام مدينة من القائمة أو إدخال إحداثيات موقعك يدوياً.", color = Color.Gray, fontSize = 12.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = useCustomLocation, onCheckedChange = { useCustomLocation = it })
            Text("استخدام الإحداثيات اليدوية")
        }
        OutlinedTextField(value = latitude, onValueChange = { latitude = it }, label = { Text("خط العرض Latitude") }, modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = useCustomLocation)
        OutlinedTextField(value = longitude, onValueChange = { longitude = it }, label = { Text("خط الطول Longitude") }, modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = useCustomLocation)
        Text("طريقة الحساب", color = Forest, fontWeight = FontWeight.Bold)
        Box {
            OutlinedButton(onClick = { expandedMethod = true }, modifier = Modifier.fillMaxWidth()) {
                Text(when (method) { "jafari" -> "جعفري — إعدادات أولية"; "tehran" -> "طهران"; "mwl" -> "رابطة العالم الإسلامي"; "umm" -> "أم القرى"; "karachi" -> "كراتشي"; else -> "جعفري — إعدادات أولية" })
            }
            DropdownMenu(expanded = expandedMethod, onDismissRequest = { expandedMethod = false }) {
                listOf("jafari" to "جعفري — إعدادات أولية", "tehran" to "طهران", "mwl" to "رابطة العالم الإسلامي", "umm" to "أم القرى", "karachi" to "كراتشي").forEach { (id, label) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = { method = id; expandedMethod = false })
                }
            }
        }
        Text("تذكيرات الصلوات", color = Forest, fontWeight = FontWeight.Bold)
        PrayerKey.values().forEach { prayer ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(prayer.title, color = Ink)
                Switch(checked = enabled[prayer] ?: true, onCheckedChange = { enabled = enabled + (prayer to it) })
            }
        }
        Text("تصحيح وقت كل صلاة بالدقائق", color = Forest, fontWeight = FontWeight.Bold)
        Text("القيمة الموجبة تؤخر الوقت، والسالبة تقدمه. اتركها 0 إذا لم تكن بحاجة إلى تصحيح.", color = Color.Gray, fontSize = 12.sp)
        PrayerKey.values().forEach { prayer ->
            OutlinedTextField(
                value = offsets[prayer] ?: "0",
                onValueChange = { value ->
                    if (value.isEmpty() || value == "-" || value.toIntOrNull() != null) {
                        offsets = offsets + (prayer to value)
                    }
                },
                label = { Text("${prayer.title} · دقائق") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }
        Button(onClick = { saveAndSchedule() }, modifier = Modifier.fillMaxWidth()) { Text("حفظ وجدولة التذكيرات") }
        if (Build.VERSION.SDK_INT >= 33) {
            OutlinedButton(onClick = { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }, modifier = Modifier.fillMaxWidth()) { Text("السماح بإشعارات التطبيق") }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            OutlinedButton(onClick = {
                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName))
                runCatching { context.startActivity(intent) }.onFailure { status = "تعذر فتح إعداد المنبهات الدقيقة من الجهاز." }
            }, modifier = Modifier.fillMaxWidth()) { Text("إدارة صلاحية المنبهات الدقيقة") }
        }
        Text(status, color = Color.Gray, fontSize = 12.sp, lineHeight = 20.sp)
        Text("ملاحظة: طريقة الحساب الجعفرية هنا إعداد أولي وليست اعتماداً موثقاً لطريقة السيد السيستاني. ينبغي مطابقة زوايا الفجر والمغرب والعشاء وتصحيحات المواقيت مع المصدر الشرعي المعتمد قبل اعتمادها.", color = Color(0xFF9A6A2D), fontSize = 12.sp, lineHeight = 20.sp)
        Text("المحتوى القرآني والتفسير يُخزّنان محلياً بعد الاستيراد، ويعملان دون اتصال.", color = Color.Gray, fontSize = 12.sp)
    }
}


@Composable
private fun HistoryScreen(padding: PaddingValues, repository: ReadingRepository, onChanged: () -> Unit) {
    val scope = rememberCoroutineScope()
    var records by remember { mutableStateOf(emptyList<CompletedAyahEntity>()) }
    var surahs by remember { mutableStateOf(emptyList<SurahEntity>()) }
    var showUndoDialog by remember { mutableStateOf(false) }
    var undoMessage by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    suspend fun reload() {
        records = repository.history()
        surahs = repository.surahs()
    }
    LaunchedEffect(Unit) { reload() }
    val names = remember(surahs) { surahs.associate { it.number to it.nameArabic } }

    Column(Modifier.fillMaxSize().padding(padding).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("سجل القراءة", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Forest)
        Text("الآيات التي أكملت قراءتها محفوظة على هذا الجهاز.", color = Color.Gray, fontSize = 13.sp)
        if (records.isNotEmpty()) {
            OutlinedButton(
                onClick = { showUndoDialog = true },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            ) { Text("التراجع عن آخر إكمال") }
        }
        undoMessage?.let { Text(it, color = Forest, fontSize = 13.sp) }
        if (records.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("لا توجد قراءات مكتملة حتى الآن.", color = Color.Gray)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(records, key = { it.id }) { item ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("سورة " + (names[item.surahNumber] ?: item.surahNumber.toString()), color = Forest, fontWeight = FontWeight.Bold)
                                Text("الآية ${item.ayahNumber} · الرحلة ${item.journeyNumber}", color = Ink, fontSize = 13.sp)
                            }
                            Text(item.completedDate, color = Color.Gray, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    if (showUndoDialog) {
        AlertDialog(
            onDismissRequest = { if (!busy) showUndoDialog = false },
            title = { Text("تأكيد التراجع") },
            text = { Text("سيتم حذف آخر إكمال من سجل الرحلة وإعادة موضع القراءة إلى الآية التي تم التراجع عنها. هل تريد المتابعة؟") },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        scope.launch {
                            try {
                                val undone = repository.undoLastCompletion()
                                reload()
                                undoMessage = if (undone) "تم التراجع عن آخر إكمال." else "لا يوجد إكمال يمكن التراجع عنه."
                                if (undone) onChanged()
                            } catch (error: Exception) {
                                undoMessage = error.message ?: "تعذر التراجع عن الإكمال."
                            } finally {
                                busy = false
                                showUndoDialog = false
                            }
                        }
                    }
                ) { Text("تأكيد التراجع") }
            },
            dismissButton = {
                TextButton(onClick = { showUndoDialog = false }, enabled = !busy) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun StatisticsScreen(
    padding: PaddingValues,
    repository: ReadingRepository,
    progress: ReadingProgressEntity?
) {
    var total by remember { mutableIntStateOf(0) }
    var today by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        total = repository.totalCompleted()
        today = repository.completedCount()
    }
    Column(Modifier.fillMaxSize().padding(padding).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("إحصائيات القراءة", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Forest)
        StatCard("إنجاز اليوم", "${progress?.completedToday ?: today} / 5")
        StatCard("إجمالي الآيات المكتملة", total.toString())
        StatCard("رقم الرحلة الحالية", (progress?.journeyNumber ?: 1).toString())
        StatCard("موضع القراءة الحالي", "سورة ${progress?.currentSurah ?: 1} · الآية ${progress?.currentAyah ?: 1}")
        StatCard("حالة الرحلة", if (progress?.journeyCompleted == true) "مكتملة" else "مستمرة")
    }
}

@Composable
private fun StatCard(label: String, value: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, color = Color.Gray, fontSize = 13.sp)
            Text(value, color = Forest, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun FavoritesScreen(padding: PaddingValues, repository: ReadingRepository, onSelect: (Int, Int) -> Unit) {
    val scope = rememberCoroutineScope()
    var favorites by remember { mutableStateOf(emptyList<FavoriteEntity>()) }
    var ayahTexts by remember { mutableStateOf<Map<Pair<Int, Int>, String>>(emptyMap()) }
    var surahNames by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    suspend fun reload() {
        favorites = repository.favorites()
        surahNames = repository.surahs().associate { it.number to it.nameArabic }
        ayahTexts = favorites.mapNotNull { item ->
            repository.browseAyah(item.surahNumber, item.ayahNumber)?.let {
                (item.surahNumber to item.ayahNumber) to it.textArabic
            }
        }.toMap()
    }
    LaunchedEffect(Unit) { reload() }
    Column(Modifier.fillMaxSize().padding(padding).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("الآيات المفضلة", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Forest)
        if (favorites.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("لم تضف آيات إلى المفضلة بعد.", color = Color.Gray) }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(favorites, key = { it.surahNumber * 1000 + it.ayahNumber }) { item ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("سورة ${surahNames[item.surahNumber] ?: item.surahNumber} · الآية ${item.ayahNumber}", color = Forest, fontWeight = FontWeight.Bold)
                            Text(ayahTexts[item.surahNumber to item.ayahNumber] ?: "", color = Ink, fontSize = 20.sp, lineHeight = 34.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { onSelect(item.surahNumber, item.ayahNumber) }) { Text("عرض الآية") }
                                TextButton(onClick = {
                                    scope.launch {
                                        repository.removeFavorite(item.surahNumber, item.ayahNumber)
                                        reload()
                                    }
                                }) { Text("إزالة") }
                            }
                        }
                    }
                }
            }
        }
    }
}
