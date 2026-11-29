package com.abbassabah.tafsir.prayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class PrayerCalculatorTest {
    @Test fun hillaScheduleContainsFiveOrderedPrayers() {
        val date = LocalDate.of(2026, 11, 29)
        val schedule = PrayerCalculator.schedule(
            date, 32.4721, 44.4217, ZoneId.of("Asia/Baghdad"),
            PrayerSettings.hillaDefaults()
        )
        assertNotNull(schedule)
        assertEquals(
            listOf(PrayerKey.FAJR, PrayerKey.DHUHR, PrayerKey.ASR, PrayerKey.MAGHRIB, PrayerKey.ISHA),
            schedule!!.prayers.map { it.prayer }
        )
        assertEquals(5, schedule.prayers.size)
        assertEquals(date, schedule.date)
    }

    @Test fun invalidCoordinatesAreRejected() {
        val result = PrayerCalculator.schedule(
            LocalDate.of(2026, 11, 29), 120.0, 44.4217,
            ZoneId.of("Asia/Baghdad"), PrayerSettings.hillaDefaults()
        )
        org.junit.Assert.assertNull(result)
    }

    @Test fun hillaDefaultsUseConfiguredAngles() {
        val settings = PrayerSettings.hillaDefaults()
        assertEquals(18.0, settings.fajrAngle(), 0.0)
        assertEquals(4.0, settings.maghribAngle(), 0.0)
        assertEquals(14.0, settings.ishaAngle(), 0.0)
    }
}
