@file:Suppress("MaxLineLength")

package com.masar

import com.masar.core.geo.GeoPoint
import com.masar.core.geo.RouteGeometry
import com.masar.data.location.GpsPacer
import com.masar.data.trips.DepartureAlert
import com.masar.data.zfe.CritAir
import com.masar.data.zfe.LowEmissionZoneCheck
import com.masar.data.zfe.LowEmissionZoneParser
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchEfgTest {

    // Carré 48.80–48.90 / 2.25–2.45 avec un trou 48.84–48.86 / 2.34–2.36 ; deux périodes (V4 puis V3).
    private val geojson = """
        {"type":"FeatureCollection","features":[
          {"type":"Feature","properties":{"id":"Z-1","vp_critair":"V4","vp_horaires":"24/7","date_debut":"2024-01-01","date_fin":"2026-12-31"},
           "geometry":{"type":"Polygon","coordinates":[
             [[2.25,48.80],[2.45,48.80],[2.45,48.90],[2.25,48.90],[2.25,48.80]],
             [[2.34,48.84],[2.36,48.84],[2.36,48.86],[2.34,48.86],[2.34,48.84]]]}},
          {"type":"Feature","properties":{"id":"Z-2","vp_critair":"V3","vp_horaires":"Mo-Fr 08:00-20:00","date_debut":"2027-01-01"},
           "geometry":{"type":"MultiPolygon","coordinates":[[[[2.25,48.80],[2.45,48.80],[2.45,48.90],[2.25,48.90],[2.25,48.80]]]]}},
          {"type":"Feature","properties":{"id":"Z-3","vp_critair":null},"geometry":{"type":"Polygon","coordinates":[[[0,0],[1,0],[1,1],[0,0]]]}}
        ]}
    """.trimIndent()

    @Test
    fun `low emission zones are parsed with periods, holes and Crit'Air rank`() {
        val zones = LowEmissionZoneParser.parse(geojson)
        assertEquals(listOf("Z-1", "Z-2"), zones.map { it.id }) // sans restriction voitures : ignorée
        val z1 = zones[0]
        assertTrue(GeoPoint(48.82, 2.30) in z1)
        assertFalse(GeoPoint(48.85, 2.35) in z1) // dans le trou
        assertFalse(GeoPoint(48.95, 2.30) in z1)
        assertTrue(z1.isAllDay)
        assertFalse(zones[1].isAllDay)
        assertTrue(z1.forbids(CritAir.FOUR))
        assertTrue(z1.forbids(CritAir.UNCLASSIFIED))
        assertFalse(z1.forbids(CritAir.THREE))
        assertEquals(6, LowEmissionZoneParser.rank("NC"))
        assertNull(LowEmissionZoneParser.rank("EL"))
        assertTrue(LowEmissionZoneParser.parse("pas du json").isEmpty())
    }

    @Test
    fun `route crossing a zone is flagged only for a forbidden sticker in force`() {
        val zones = LowEmissionZoneParser.parse(geojson)
        val crossing = RouteGeometry((0..20).map { GeoPoint(48.85, 2.20 + it * 0.015) }) // ouest → est, traverse
        val outside = RouteGeometry(listOf(GeoPoint(48.95, 2.20), GeoPoint(48.95, 2.50)))
        val today = LocalDate.of(2026, 6, 1)
        val warning = LowEmissionZoneCheck.check(zones, crossing, CritAir.FOUR, today)
        assertEquals("Z-1", warning?.zone?.id)
        assertFalse(warning!!.destinationInside)
        assertNull(LowEmissionZoneCheck.check(zones, crossing, CritAir.THREE, today))
        assertNull(LowEmissionZoneCheck.check(zones, outside, CritAir.FIVE, today))
        // En 2027 la zone passe à Crit'Air 3.
        assertEquals(
            "Z-2",
            LowEmissionZoneCheck.check(zones, crossing, CritAir.THREE, LocalDate.of(2027, 3, 1))?.zone?.id,
        )
        val inside = RouteGeometry(listOf(GeoPoint(48.95, 2.30), GeoPoint(48.82, 2.30)))
        assertTrue(LowEmissionZoneCheck.check(zones, inside, CritAir.FIVE, today)!!.destinationInside)
    }

    @Test
    fun `only small zones can be avoided by the route server`() {
        val zones = LowEmissionZoneParser.parse(geojson)
        assertFalse(zones[0].avoidable) // ~50 km de contour
        val small = LowEmissionZoneParser.parse(
            """{"features":[{"properties":{"id":"S","vp_critair":"V3"},"geometry":{"type":"Polygon","coordinates":[[[2.30,48.85],[2.31,48.85],[2.31,48.86],[2.30,48.86],[2.30,48.85]]]}}]}""",
        ).single()
        assertTrue(small.avoidable) // ~3,7 km de contour
    }

    @Test
    fun `gps slows down after twenty seconds stopped and resumes at once`() {
        val pacer = GpsPacer(1_000)
        assertEquals(1_000, pacer.intervalFor(12f, 0))
        assertEquals(1_000, pacer.intervalFor(0.2f, 1_000))
        assertEquals(1_000, pacer.intervalFor(0.1f, 15_000))
        assertEquals(2_000, pacer.intervalFor(0.0f, 21_500))
        assertEquals(1_000, pacer.intervalFor(5f, 23_000))
        assertEquals(1_000, pacer.intervalFor(null, 60_000))
    }

    @Test
    fun `departure alert fires fifteen minutes early on the next weekday`() {
        val paris = ZoneId.of("Europe/Paris")
        // Vendredi 7:00, départ 8:00 → vendredi 7:45.
        val friday = ZonedDateTime.of(2026, 11, 27, 7, 0, 0, 0, paris)
        assertEquals(ZonedDateTime.of(2026, 11, 27, 7, 45, 0, 0, paris), DepartureAlert.nextAlert(friday, 480))
        // Vendredi 9:00 : déjà passé → lundi 7:45.
        val later = ZonedDateTime.of(2026, 11, 27, 9, 0, 0, 0, paris)
        assertEquals(ZonedDateTime.of(2026, 11, 30, 7, 45, 0, 0, paris), DepartureAlert.nextAlert(later, 480))
    }

    @Test
    fun `depart at and arrive by are computed from the trip duration`() {
        val t = com.masar.ui.preview.TripTimes
        assertEquals(LocalTime.of(8, 34), t.other(LocalTime.of(8, 0), 34 * 60.0, arriveBy = false))
        assertEquals(LocalTime.of(8, 26), t.other(LocalTime.of(9, 0), 34 * 60.0, arriveBy = true))
    }
}
