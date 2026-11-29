package com.masar.navigation

import com.masar.core.geo.GeoPoint
import com.masar.data.traffic.IncidentKind
import com.masar.data.traffic.IncidentSource
import com.masar.data.traffic.RouteIncident
import com.masar.data.traffic.TrafficIncident
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IncidentAlertsTest {

    private fun at(id: String, along: Double, delay: Int? = null) = RouteIncident(
        TrafficIncident(
            id, IncidentKind.ACCIDENT,
            listOf(
                GeoPoint(48.0, 2.0),
            ),
            null, "A6", delay, null, null, IncidentSource.TOMTOM,
        ),
        along,
    )

    @Test
    fun `announced at 2 km then 400 m, once each, even after an update`() {
        val alerts = IncidentAlerts()
        alerts.update(listOf(at("a", 10_000.0)))
        assertNull(alerts.toAnnounce(7_000.0))
        assertEquals(2_000.0, alerts.toAnnounce(8_000.0)!!.second, 0.1)
        assertNull(alerts.toAnnounce(8_100.0))
        alerts.update(listOf(at("a", 10_050.0)))
        assertNull(alerts.toAnnounce(9_000.0))
        assertEquals(350.0, alerts.toAnnounce(9_700.0)!!.second, 0.1)
        assertNull(alerts.toAnnounce(9_800.0))
    }

    @Test
    fun `next incident and remaining delay`() {
        val alerts = IncidentAlerts()
        alerts.update(listOf(at("a", 1_000.0, 120), at("b", 5_000.0, 300)))
        assertEquals("a", alerts.next(0.0)?.incident?.id)
        assertEquals(420, alerts.delayAheadSeconds(0.0))
        assertEquals("b", alerts.next(1_200.0)?.incident?.id)
        assertEquals(300, alerts.delayAheadSeconds(1_200.0))
    }

    @Test
    fun `french phrase`() = assertEquals(
        "Attention, accident dans 2 kilomètres sur la A6.",
        FrenchPhrases.incidentAhead(IncidentKind.ACCIDENT, 2_000.0, "A6"),
    )
}
