package com.masar.data.places

import com.masar.core.common.AppError
import com.masar.core.common.Outcome
import com.masar.core.geo.GeoPoint
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class PlacesFailoverTest {

    private val busy = MockWebServer().apply { start() }
    private val healthy = MockWebServer().apply { start() }

    @After
    fun tearDown() {
        busy.shutdown()
        healthy.shutdown()
    }

    @Test
    fun `an overloaded server falls back to the next one`() = runTest {
        busy.enqueue(MockResponse().setResponseCode(502))
        healthy.enqueue(MockResponse().setBody("""{"elements":[{"id":1,"lat":48.0,"lon":2.0,"tags":{"name":"P1"}}]}"""))
        val repository = PlacesRepository(OkHttpClient(), listOf(busy.url("/api"), healthy.url("/api")))
        val result = repository.around(PoiCategory.PARKING, GeoPoint(48.0, 2.0), 500)
        assertEquals(listOf("P1"), (result as Outcome.Success).value.map { it.name })
    }

    @Test
    fun `the last error is reported when every server fails`() = runTest {
        busy.enqueue(MockResponse().setResponseCode(502))
        healthy.enqueue(MockResponse().setResponseCode(504))
        val repository = PlacesRepository(OkHttpClient(), listOf(busy.url("/api"), healthy.url("/api")))
        val result = repository.around(PoiCategory.PARKING, GeoPoint(48.0, 2.0), 500)
        assertEquals(Outcome.Failure(AppError.Service(504)), result)
    }
}

class RetryOnResetTest {
    @org.junit.Test
    fun `a dropped connection is retried`() {
        val server = MockWebServer().apply { start() }
        server.enqueue(MockResponse().setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.DISCONNECT_AT_START))
        server.enqueue(MockResponse().setBody("ok"))
        val client = OkHttpClient.Builder().retryOnConnectionFailure(false)
            .addInterceptor(com.masar.core.network.RetryOnReset(pauseMs = 1)).build()
        val body = client.newCall(okhttp3.Request.Builder().url(server.url("/")).build()).execute().use {
            it.body?.string()
        }
        assertEquals("ok", body)
        server.shutdown()
    }
}
