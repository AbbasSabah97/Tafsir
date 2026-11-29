package com.abbassabah.tafsir.prayer

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.abbassabah.tafsir.MainActivity
import com.abbassabah.tafsir.R
import java.time.LocalDate
import java.time.ZoneId

object PrayerReminderScheduler {
    const val PREFS = "tafsir_prayer_settings"
    const val CHANNEL_ID = "prayer_times"
    private const val ACTION_REMIND = "com.abbassabah.tafsir.PRAYER_REMINDER"

    fun scheduleAll(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val cityId = prefs.getString("city_id", "hilla") ?: "hilla"
        val city = PrayerCities.byId(cityId) ?: PrayerCities.byId("hilla")!!
        val method = prefs.getString("method", "jafari") ?: "jafari"
        val customLat = prefs.getString("custom_latitude", null)?.toDoubleOrNull()
        val customLon = prefs.getString("custom_longitude", null)?.toDoubleOrNull()
        val useCustomLocation = prefs.getBoolean("use_custom_location", false) && customLat != null && customLon != null && customLat in -90.0..90.0 && customLon in -180.0..180.0
        val latitude = if (useCustomLocation) customLat!! else city.latitude
        val longitude = if (useCustomLocation) customLon!! else city.longitude
        val corrections = PrayerKey.values().associateWith { key ->
            prefs.getInt("offset_${key.name}", 0)
        }
        val enabled = PrayerKey.values().associateWith { key ->
            prefs.getBoolean("enabled_${key.name}", true)
        }
        val settings = PrayerSettings(
            cityId = city.id,
            method = method,
            enabled = enabled,
            offsets = corrections
        )
        val zone = ZoneId.of("Asia/Baghdad")
        val now = java.time.ZonedDateTime.now(zone)
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val schedule = PrayerCalculator.schedule(LocalDate.now(zone), latitude, longitude, zone, settings)
            ?: return
        schedule.prayers.forEach { entry ->
            val requestCode = entry.prayer.ordinal + 100
            val intent = Intent(context, PrayerReminderReceiver::class.java).apply {
                action = ACTION_REMIND
                putExtra("prayer_key", entry.prayer.name)
                putExtra("prayer_title", entry.prayer.title)
            }
            val pending = PendingIntent.getBroadcast(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            if (!settings.active(entry.prayer)) {
                manager.cancel(pending)
                return@forEach
            }
            var trigger = entry.time
            if (!trigger.isAfter(now)) {
                val tomorrow = PrayerCalculator.schedule(LocalDate.now(zone).plusDays(1), latitude, longitude, zone, settings)
                    ?: return@forEach
                trigger = tomorrow.prayers.first { it.prayer == entry.prayer }.time
            }
            val triggerMillis = trigger.toInstant().toEpochMilli()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && manager.canScheduleExactAlarms()) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pending)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pending)
            }
        }
    }

    fun showNotification(context: Context, prayerKey: String, title: String) {
        createChannel(context)
        val launch = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("حان وقت صلاة $title")
            .setContentText("تذكير بوردك اليومي من القرآن الكريم.")
            .setContentIntent(launch)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(prayerKey.hashCode(), notification)
        } catch (_: SecurityException) {
            // Android 13+: notification permission may not have been granted.
        }
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "تذكيرات مواقيت الصلاة", NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "تذكير عند دخول أوقات الصلوات الخمس" }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
}

class PrayerReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "com.abbassabah.tafsir.PRAYER_REMINDER") return
        PrayerReminderScheduler.showNotification(
            context,
            intent.getStringExtra("prayer_key") ?: "prayer",
            intent.getStringExtra("prayer_title") ?: "الصلاة"
        )
        PrayerReminderScheduler.scheduleAll(context)
    }
}

class PrayerRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                    (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
                ) {
                    PrayerReminderScheduler.scheduleAll(context)
                } else {
                    // Inexact fallback is still scheduled by scheduleAll.
                    PrayerReminderScheduler.scheduleAll(context)
                }
            }
        }
    }
}
