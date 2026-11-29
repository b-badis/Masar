package com.masar.data.traffic

import com.masar.core.geo.GeoPoint
import com.masar.core.geo.RouteGeometry
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrafficParsersTest {

    private fun resource(name: String) = javaClass.getResource("/traffic/$name")!!.readText()

    @Test
    fun `bison fute datex records are read, general management is ignored`() {
        val incidents = BisonFuteParser.parse(resource("bison_fute_sample.xml"))
        assertEquals(
            listOf(IncidentKind.ACCIDENT, IncidentKind.ROADWORKS, IncidentKind.LANE_CLOSED),
            incidents.map { it.kind },
        )
        val accident = incidents.first()
        assertEquals("bf:261129-000224-1", accident.id)
        assertEquals(GeoPoint(48.702934, 2.3070989), accident.points.single())
        assertEquals("A6", accident.road)
        assertEquals(Instant.parse("2026-11-29T05:31:19Z"), accident.start)
        assertNull(accident.end)
        val works = incidents[1]
        assertEquals(2, works.points.size)
        assertEquals("N125", works.road)
        assertEquals("Travaux de maintenance", works.description)
        assertEquals(Instant.parse("2026-12-03T15:30:00Z"), works.end)
    }

    @Test
    fun `paris roadworks with closures`() {
        val works = ParisWorksParser.parse(resource("paris_works_sample.json"))
        assertEquals(listOf(IncidentKind.ROAD_CLOSED, IncidentKind.ROADWORKS), works.map { it.kind })
        assertEquals("rue du Théâtre", works.first().road)
        val bridge = works[1]
        assertEquals("pont Saint Michel", bridge.road)
        assertTrue(bridge.isCurrent(Instant.parse("2026-12-16T20:00:00Z")))
        assertFalse(bridge.isCurrent(Instant.parse("2026-12-17T00:00:00Z")))
    }

    @Test
    fun `tomtom incident details v5`() {
        val json = """
            {"incidents":[
              {"type":"Feature","geometry":{"type":"LineString","coordinates":[[2.30,48.70],[2.31,48.71]]},
               "properties":{"id":"abc","iconCategory":6,"magnitudeOfDelay":2,
                 "events":[{"description":"Bouchon","code":101}],"startTime":"2026-11-29T06:00:00Z",
                 "endTime":null,"from":"Chilly-Mazarin","to":"Wissous","length":1200.5,"delay":480,
                 "roadNumbers":["A6"]}},
              {"type":"Feature","geometry":{"type":"Point","coordinates":[2.35,48.85]},
               "properties":{"id":"def","iconCategory":8,"magnitudeOfDelay":4,"events":[],"roadNumbers":[]}},
              {"type":"Feature","geometry":{"type":"Point","coordinates":[2.35,48.85]},
               "properties":{"id":"ghi","iconCategory":0,"magnitudeOfDelay":0,"events":[],"roadNumbers":[]}}
            ]}
        """.trimIndent()
        val incidents = TomTomIncidents.parse(json)
        assertEquals(listOf(IncidentKind.JAM, IncidentKind.ROAD_CLOSED), incidents.map { it.kind })
        val jam = incidents.first()
        assertEquals(GeoPoint(48.70, 2.30), jam.points.first())
        assertEquals(480, jam.delaySeconds)
        assertEquals("A6", jam.road)
        assertEquals("Bouchon · Chilly-Mazarin → Wissous", jam.description)
    }

    @Test
    fun `tomtom boxes stay under the api area limit`() {
        val line = (0..200).map { GeoPoint(43.0 + it * 0.03, 2.0 + it * 0.01) } // ~670 km vers le nord
        val boxes = TomTomIncidents.boxesAlong(line)
        assertTrue(boxes.size > 1)
        assertTrue(boxes.all { it.areaKm2() <= 10_000 })
    }

    @Test
    fun `only incidents on the route are kept, in order`() {
        val line = listOf(GeoPoint(48.70, 2.30), GeoPoint(48.71, 2.30), GeoPoint(48.72, 2.30))
        val geometry = RouteGeometry(line)
        fun incident(id: String, lat: Double, lon: Double) = TrafficIncident(
            id, IncidentKind.ACCIDENT,
            listOf(
                GeoPoint(lat, lon),
            ),
            null, null, null, null, null, IncidentSource.BISON_FUTE,
        )
        val kept = TrafficRepository.onRoute(
            listOf(incident("far", 48.715, 2.31), incident("second", 48.715, 2.3002), incident("first", 48.705, 2.30)),
            geometry,
            line,
        )
        assertEquals(listOf("first", "second"), kept.map { it.incident.id })
    }
}
