package com.masar.ui.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WakeWordTest {
    @Test
    fun `command after the wake word`() {
        assertEquals("il reste combien", WakeWord.command("OK Masar, il reste combien ?"))
        assertEquals("trouve un parking", WakeWord.command("Dis Masar trouve un parking"))
        assertEquals("how long left", WakeWord.command("Hey Massar how long left"))
        assertEquals("كم بقي", WakeWord.command("يا مسار كم بقي"))
    }

    @Test
    fun `just the name waits for the command`() {
        assertEquals("", WakeWord.command("OK Masar"))
    }

    @Test
    fun `other conversations are ignored`() {
        assertNull(WakeWord.command("on va au restaurant ce soir"))
        assertNull(WakeWord.command("tu connais l'appli masar"))
    }

    @Test
    fun `the name alone needs the sensitive mode`() {
        assertNull(WakeWord.command("Masar trouve un parking"))
        assertNull(WakeWord.command("OK Mesar, il reste combien"))
        assertEquals("trouve un parking", WakeWord.command("Masar trouve un parking", sensitive = true))
        assertEquals("il reste combien", WakeWord.command("OK Mesar, il reste combien", sensitive = true))
    }
}
