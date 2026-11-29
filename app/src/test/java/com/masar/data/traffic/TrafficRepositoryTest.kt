package com.masar.data.traffic

import com.masar.core.geo.GeoPoint
import com.masar.core.geo.RouteGeometry
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class TrafficRepositoryTest {

    private val server = MockWebServer()
    private val bisonFute = javaClass.getResource("/traffic/bison_fute_sample.xml")!!.readText()
    private var tomTomStatus = 200

    /** Trajet sur l'A6 au niveau de l'accident du jeu d'essai (Chilly-Mazarin). */
    private val line = listOf(GeoPoint(48.6950, 2.3060), GeoPoint(48.7029, 2.3071), GeoPoint(48.7100, 2.3080))

    init {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path!!.startsWith("/tomtom") -> if (tomTomStatus == 200) {
                    MockResponse().setBody(TOMTOM_JAM)
                } else {
                    MockResponse().setResponseCode(tomTomStatus)
                }
                request.path!!.startsWith("/bf") -> MockResponse().setBody(bisonFute)
                else -> MockResponse().setBody("[]")
            }
        }
        server.start()
    }

    @After
    fun tearDown() = server.shutdown()

    private fun repository(key: String?) = TrafficRepository(
        OkHttpClient(),
        tomTomKey = { key },
        io = Dispatchers.Unconfined,
        clock = Clock.fixed(Instant.parse("2026-11-29T08:00:00Z"), ZoneOffset.UTC),
        tomTomBase = server.url("/tomtom"),
        bisonFuteFeeds = listOf(server.url("/bf")),
        parisWorks = server.url("/paris"),
    )

    @Test
    fun `tomtom is used when a key is set`() = runTest {
        val report = repository("key").along(RouteGeometry(line), line)
        assertEquals(IncidentSource.TOMTOM, report.source)
        assertEquals(listOf(IncidentKind.JAM), report.incidents.map { it.incident.kind })
        assertEquals(300, report.incidents.single().incident.delaySeconds)
    }

    @Test
    fun `open data takes over when tomtom refuses the key`() = runTest {
        tomTomStatus = 403
        val report = repository("bad").along(RouteGeometry(line), line)
        assertEquals(listOf("bf:261129-000224-1"), report.incidents.map { it.incident.id })
        assertEquals(IncidentSource.BISON_FUTE, report.source)
    }

    @Test
    fun `open data without a key`() = runTest {
        val report = repository(null).along(RouteGeometry(line), line)
        assertEquals(listOf(IncidentKind.ACCIDENT), report.incidents.map { it.incident.kind })
    }

    private companion object {
        const val TOMTOM_JAM = """{"incidents":[{"type":"Feature",""" +
            """"geometry":{"type":"Point","coordinates":[2.3071,48.7029]},""" +
            """"properties":{"id":"t1","iconCategory":6,"delay":300,"events":[],"roadNumbers":["A6"]}}]}"""
    }
}
