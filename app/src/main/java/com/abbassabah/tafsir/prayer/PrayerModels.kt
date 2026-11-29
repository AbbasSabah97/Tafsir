package com.abbassabah.tafsir.prayer

import java.time.ZoneId

enum class PrayerKey(val title: String, val symbol: String) {
    FAJR("الفجر", "sunrise"), DHUHR("الظهر", "sun"), ASR("العصر", "sun-haze"),
    MAGHRIB("المغرب", "sunset"), ISHA("العشاء", "moon")
}
data class CityInfo(val id: String, val name: String, val latitude: Double, val longitude: Double)
object PrayerCities {
    val all = listOf(
        CityInfo("baghdad", "بغداد", 33.3152, 44.3661),
        CityInfo("hilla", "الحلة", 32.4721, 44.4217),
        CityInfo("karbala", "كربلاء", 32.6160, 44.0249),
        CityInfo("najaf", "النجف", 31.9996, 44.3267),
        CityInfo("basra", "البصرة", 30.5085, 47.7804)
    )
    fun byId(id: String) = all.firstOrNull { it.id == id }
}
data class MethodAngles(val fajr: Double, val maghrib: Double, val isha: Double, val ishaIntervalMinutes: Int? = null)
data class PrayerSettings(
    val cityId: String = "hilla",
    val method: String = "jafari",
    val enabled: Map<PrayerKey, Boolean> = emptyMap(),
    val offsets: Map<PrayerKey, Int> = emptyMap(),
    val customFajrAngle: Double? = null,
    val customMaghribAngle: Double? = null,
    val customIshaAngle: Double? = null,
    val asrModeOverride: String? = null
) {
    fun active(prayer: PrayerKey) = enabled[prayer] ?: true
    fun correction(prayer: PrayerKey) = offsets[prayer] ?: 0
    fun baseAngles(): MethodAngles = when (method) {
        "haqiba", "jafari" -> MethodAngles(18.0, 4.0, 14.0)
        "tehran" -> MethodAngles(17.7, 4.5, 14.0)
        "mwl" -> MethodAngles(18.0, 0.0, 17.0)
        "umm" -> MethodAngles(18.5, 0.0, 0.0, 90)
        "karachi" -> MethodAngles(18.0, 0.0, 18.0)
        else -> MethodAngles(16.0, 4.0, 14.0)
    }
    fun fajrAngle() = customFajrAngle ?: baseAngles().fajr
    fun maghribAngle() = customMaghribAngle ?: baseAngles().maghrib
    fun ishaAngle() = customIshaAngle ?: baseAngles().isha
    fun asrMode() = asrModeOverride ?: if (method == "jafari" || method == "tehran") "virtue" else "shadow"
    companion object {
        fun hillaDefaults() = PrayerSettings(cityId = "hilla", method = "haqiba")
    }
}
