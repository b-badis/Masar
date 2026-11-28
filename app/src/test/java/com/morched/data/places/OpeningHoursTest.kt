package com.morched.data.places

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class OpeningHoursTest {

    // Mercredi 2 décembre 2026.
    private fun wed(h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, 2, h, m)
    private fun sun(h: Int) = LocalDateTime.of(2026, 12, 6, h, 0)

    @Test
    fun `24 7 is always open`() = assertEquals(true, OpeningHours.isOpen("24/7", wed(3)))

    @Test
    fun `weekday ranges`() {
        val spec = "Mo-Fr 08:00-12:00,14:00-19:00; Sa 09:00-12:00"
        assertEquals(true, OpeningHours.isOpen(spec, wed(9)))
        assertEquals(false, OpeningHours.isOpen(spec, wed(13)))
        assertEquals(true, OpeningHours.isOpen(spec, wed(18, 59)))
        assertEquals(false, OpeningHours.isOpen(spec, sun(10)))
    }

    @Test
    fun `off rule overrides previous rule`() {
        assertEquals(false, OpeningHours.isOpen("Mo-Su 07:00-20:00; Su off", sun(10)))
    }

    @Test
    fun `range crossing midnight`() {
        assertEquals(true, OpeningHours.isOpen("Mo-Su 18:00-02:00", wed(1)))
        assertEquals(false, OpeningHours.isOpen("Mo-Su 18:00-02:00", wed(12)))
    }

    @Test
    fun `times without days apply every day`() = assertEquals(true, OpeningHours.isOpen("06:00-22:00", sun(10)))

    @Test
    fun `unknown formats return null`() {
        assertEquals(null, OpeningHours.isOpen(null, wed(10)))
        assertEquals(null, OpeningHours.isOpen("sunrise-sunset", wed(10)))
        assertEquals(null, OpeningHours.isOpen("Mo-Fr 08:00-18:00 \"sur RDV\"", wed(10)))
    }
}
