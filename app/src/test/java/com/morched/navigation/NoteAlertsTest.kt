package com.morched.navigation

import com.morched.core.geo.GeoPoint
import com.morched.core.geo.RouteGeometry
import com.morched.data.notes.RoadNote
import com.morched.data.notes.RoadNoteType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NoteAlertsTest {

    private val geometry = RouteGeometry((0..20).map { GeoPoint(0.0, it * 0.001) }) // ~2,2 km vers l'est

    private fun note(id: Long, lon: Double, bearing: Float? = 90f, lat: Double = 0.0) =
        RoadNote(id, RoadNoteType.WORKS, lat, lon, bearing, createdAt = 0, expiresAt = Long.MAX_VALUE)

    @Test
    fun `note ahead in my direction is announced once`() {
        val alerts = NoteAlerts(geometry)
        val notes = listOf(note(1, 0.010))
        assertNull(alerts.toAnnounce(notes, alongMeters = 0.0, speedKmh = 30)) // à 1,1 km : trop loin en ville
        assertEquals(1L, alerts.toAnnounce(notes, alongMeters = 900.0, speedKmh = 30)?.id)
        assertNull(alerts.toAnnounce(notes, alongMeters = 950.0, speedKmh = 30))
    }

    @Test
    fun `opposite direction and off-route notes are ignored`() {
        val alerts = NoteAlerts(geometry)
        assertNull(alerts.toAnnounce(listOf(note(1, 0.005, bearing = 270f)), 400.0, 30))
        assertNull(alerts.toAnnounce(listOf(note(2, 0.005, lat = 0.002)), 400.0, 30))
    }

    @Test
    fun `passed note triggers the still-there prompt once`() {
        val alerts = NoteAlerts(geometry)
        val notes = listOf(note(1, 0.005))
        alerts.toAnnounce(notes, 400.0, 30)
        assertNull(alerts.justPassed(notes, 540.0))
        assertEquals(1L, alerts.justPassed(notes, 620.0)?.id)
        assertNull(alerts.justPassed(notes, 700.0))
    }
}
