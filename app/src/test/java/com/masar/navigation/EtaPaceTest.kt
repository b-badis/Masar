package com.masar.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EtaPaceTest {

    @Test
    fun `driving as planned adds nothing`() {
        val pace = EtaPace()
        var delay = 0
        for (s in 0..180) delay = pace.update(s * 1_000L, 1_000.0 - s)
        assertEquals(0, delay)
    }

    @Test
    fun `a short red light adds nothing`() {
        val pace = EtaPace()
        var remaining = 1_000.0
        var delay = 0
        for (s in 0..180) {
            if (s !in 60..90) remaining -= 1.0
            delay = pace.update(s * 1_000L, remaining)
        }
        assertEquals(0, delay)
    }

    @Test
    fun `a traffic jam pushes the arrival back`() {
        val pace = EtaPace()
        var remaining = 1_000.0
        var delay = 0
        // Trois minutes à 20 % de la vitesse prévue.
        for (s in 0..180) {
            remaining -= 0.2
            delay = pace.update(s * 1_000L, remaining)
        }
        assertTrue("retard $delay", delay >= 300)
        assertEquals(0, delay % 30)
    }

    @Test
    fun `reset forgets the past`() {
        val pace = EtaPace()
        for (s in 0..180) pace.update(s * 1_000L, 1_000.0)
        pace.reset()
        assertEquals(0, pace.update(200_000L, 900.0))
    }
}
