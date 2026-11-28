package com.morched.data.prayer

import com.morched.core.geo.GeoPoint
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerTimesTest {

    private val tunis = GeoPoint(36.8065, 10.1815)
    private val paris = GeoPoint(48.8566, 2.3522)
    private val tunisZone = ZoneId.of("Africa/Tunis")
    private val parisZone = ZoneId.of("Europe/Paris")

    private fun minutesOfDay(t: ZonedDateTime) = t.hour * 60 + t.minute

    @Test
    fun `dhuhr follows solar noon in Tunis`() {
        // Midi solaire à Tunis le 20 mars ≈ 12:27 (UTC+1).
        val schedule = PrayerTimesCalculator.compute(LocalDate.of(2026, 3, 20), tunis, tunisZone, PrayerMethod.TUNISIA)
        val dhuhr = minutesOfDay(schedule[Prayer.DHUHR]!!)
        assertTrue("Dhuhr = $dhuhr", abs(dhuhr - (12 * 60 + 27)) <= 3)
    }

    @Test
    fun `dhuhr in Paris at the summer solstice`() {
        // Midi solaire à Paris le 21 juin ≈ 13:52 (heure d'été).
        val schedule = PrayerTimesCalculator.compute(LocalDate.of(2026, 6, 21), paris, parisZone, PrayerMethod.UOIF)
        val dhuhr = minutesOfDay(schedule[Prayer.DHUHR]!!)
        assertTrue("Dhuhr = $dhuhr", abs(dhuhr - (13 * 60 + 52)) <= 3)
    }

    @Test
    fun `prayers are in chronological order`() {
        listOf(
            Triple(LocalDate.of(2026, 1, 15), paris, parisZone),
            Triple(LocalDate.of(2026, 6, 21), paris, parisZone),
            Triple(LocalDate.of(2026, 9, 1), tunis, tunisZone),
        ).forEach { (date, place, zone) ->
            val times = PrayerTimesCalculator.compute(date, place, zone, PrayerMethod.AUTO).times
            assertEquals("Toutes les prières pour $date", Prayer.entries.size, times.size)
            val ordered = Prayer.entries.map { times.getValue(it) }
            assertEquals(ordered.sorted(), ordered)
        }
    }

    @Test
    fun `hanafi asr is later than standard`() {
        val date = LocalDate.of(2026, 3, 20)
        val standard = PrayerTimesCalculator.compute(date, tunis, tunisZone, PrayerMethod.TUNISIA, AsrMadhab.STANDARD)
        val hanafi = PrayerTimesCalculator.compute(date, tunis, tunisZone, PrayerMethod.TUNISIA, AsrMadhab.HANAFI)
        assertTrue(hanafi[Prayer.ASR]!!.isAfter(standard[Prayer.ASR]))
    }

    @Test
    fun `auto method picks Tunisia in Tunis and UOIF in Paris`() {
        assertEquals(PrayerMethod.TUNISIA, PrayerMethod.AUTO.resolve(tunis))
        assertEquals(PrayerMethod.UOIF, PrayerMethod.AUTO.resolve(paris))
    }

    @Test
    fun `next prayer after isha is tomorrow's fajr`() {
        val late = ZonedDateTime.of(2026, 3, 20, 23, 30, 0, 0, tunisZone)
        val next = PrayerTimesCalculator.next(late, tunis, PrayerMethod.TUNISIA)
        assertNotNull(next)
        assertEquals(Prayer.FAJR, next!!.prayer)
        assertEquals(21, next.time.dayOfMonth)
    }

    @Test
    fun `qibla from Paris and Tunis points south-east`() {
        assertTrue(PrayerTimesCalculator.qiblaBearing(paris) in 115.0..125.0)
        assertTrue(PrayerTimesCalculator.qiblaBearing(tunis) in 105.0..120.0)
    }
}
