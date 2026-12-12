package com.masar.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceFocusTest {
    @Test
    fun `music comes back only after the last queued sentence`() {
        val focus = VoiceFocus()
        val first = focus.begin(flush = true)
        val second = focus.begin(flush = false)
        assertFalse("la 2e phrase suit : la musique reste basse", focus.end(first))
        assertTrue(focus.end(second))
    }

    @Test
    fun `an interrupted sentence does not release the new one`() {
        val focus = VoiceFocus()
        val old = focus.begin(flush = true)
        val new = focus.begin(flush = true)
        assertFalse("l'ancienne, interrompue, finit après la nouvelle", focus.end(old))
        assertTrue(focus.isSpeaking())
        assertTrue(focus.end(new))
        assertFalse(focus.isSpeaking())
    }
}
