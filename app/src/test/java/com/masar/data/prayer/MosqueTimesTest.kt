package com.masar.data.prayer

import com.masar.core.geo.GeoPoint
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MosqueTimesTest {

    private val paris = ZoneId.of("Europe/Paris")
    private val mosque = GeoPoint(48.8420, 2.3550)

    @Test
    fun `typed times are understood`() {
        assertEquals(MosqueTime(fixed = "13:45"), MosqueTime.parse("13:45"))
        assertEquals(MosqueTime(fixed = "13:45"), MosqueTime.parse("13h45"))
        assertEquals(MosqueTime(fixed = "09:05"), MosqueTime.parse("9.05"))
        assertEquals(MosqueTime(offsetMinutes = 10), MosqueTime.parse("+10"))
        assertNull(MosqueTime.parse("25:00"))
        assertNull(MosqueTime.parse("bientôt"))
        assertEquals("+10", MosqueTime(offsetMinutes = 10).text())
    }

    @Test
    fun `mosque times replace the calculated ones`() {
        val now = ZonedDateTime.of(2026, 11, 29, 12, 0, 0, 0, paris)
        val calculated = PrayerTimesCalculator.compute(
            now.toLocalDate(),
            mosque,
            paris,
            PrayerMethod.UOIF,
            AsrMadhab.STANDARD,
        )
        val schedule = MosqueSchedule(
            "Grande Mosquée",
            mosque.latitude,
            mosque.longitude,
            mapOf(Prayer.DHUHR to MosqueTime(fixed = "13:15"), Prayer.ASR to MosqueTime(offsetMinutes = 10)),
        )
        val times = schedule.apply(calculated, paris)
        assertEquals("13:15", times[Prayer.DHUHR]!!.toLocalTime().toString())
        assertEquals(calculated[Prayer.ASR]!!.plusMinutes(10), times[Prayer.ASR])
        assertEquals(calculated[Prayer.MAGHRIB], times[Prayer.MAGHRIB])

        val next = MosquePrayers.next(now, mosque, PrayerMethod.UOIF, AsrMadhab.STANDARD, schedule)!!
        assertEquals(Prayer.DHUHR, next.prayer)
        assertTrue(next.fromMosque)
        val afterDhuhr = MosquePrayers.next(
            now.withHour(13).withMinute(20),
            mosque,
            PrayerMethod.UOIF,
            AsrMadhab.STANDARD,
            schedule,
        )!!
        assertEquals(Prayer.ASR, afterDhuhr.prayer)
        val calculatedOnly = MosquePrayers.next(now, mosque, PrayerMethod.UOIF, AsrMadhab.STANDARD, null)!!
        assertFalse(calculatedOnly.fromMosque)
    }

    @Test
    fun `same mosque within 60 m`() {
        val schedule = MosqueSchedule("M", mosque.latitude, mosque.longitude)
        assertTrue(schedule.matches(GeoPoint(48.8423, 2.3552)))
        assertFalse(schedule.matches(GeoPoint(48.8440, 2.3550)))
    }
}
