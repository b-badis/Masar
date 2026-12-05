package com.masar.data

import com.masar.core.common.Outcome
import com.masar.core.geo.GeoPoint
import com.masar.core.geo.Polyline
import com.masar.data.routing.RouteOptions
import com.masar.data.routing.TomTomRouting
import com.masar.data.routing.ValhallaRoutingRepository
import com.masar.data.search.BanPlaceSource
import com.masar.data.search.PhotonPlaceSource
import com.masar.data.search.ReverseGeocoder
import com.masar.data.search.SearchRepository
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Pannes des services (lenteur, erreur serveur, coupure, réponse abîmée) : l'appli doit continuer, avec un
 * échec propre (pas d'itinéraire, pas de résultat), jamais un plantage. Réponses toutes inventées.
 */
class NetworkRobustnessTest {

    private val server = MockWebServer()
    private val client = OkHttpClient.Builder()
        .readTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .callTimeout(CALL_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .build()
    private val from = GeoPoint(48.85, 2.35)
    private val to = GeoPoint(48.87, 2.37)
    private val shape = Polyline.encode(listOf(from, GeoPoint(48.86, 2.36), to))

    private val valhallaBody = """
        {"trip":{"legs":[{"shape":"$shape","maneuvers":[
          {"type":1,"instruction":"Roulez vers le nord.","time":60.0,"length":0.5,"begin_shape_index":0,"street_names":["Rue A"]},
          {"type":10,"instruction":"Tournez à droite.","time":40.0,"length":1.2,"begin_shape_index":1},
          {"type":4,"instruction":"Vous êtes arrivé.","time":0.0,"length":0.0,"begin_shape_index":2}
        ]}],"summary":{"time":100,"length":1.7,"has_toll":false,"has_highway":false,"has_ferry":false}}}
    """.trimIndent()

    private val tomTomBody = """
        {"routes":[{"summary":{"lengthInMeters":1800,"travelTimeInSeconds":420,"trafficDelayInSeconds":60},
          "legs":[{"points":[{"latitude":48.85,"longitude":2.35},{"latitude":48.86,"longitude":2.36},
            {"latitude":48.87,"longitude":2.37}]}],
          "guidance":{"instructions":[
            {"pointIndex":0,"maneuver":"DEPART","message":"Partez"},
            {"pointIndex":2,"maneuver":"ARRIVE","message":"Arrivée"}]},
          "sections":[{"sectionType":"SPEED_LIMIT","startPointIndex":0,"endPointIndex":2,"maxSpeedLimitInKmh":50}]}]}
    """.trimIndent()

    private val banBody = """
        {"features":[{"geometry":{"coordinates":[2.35,48.85]},"properties":{"label":"1 Rue Test 75001 Paris",
          "name":"1 Rue Test","city":"Paris","postcode":"75001","type":"housenumber","score":0.9}}]}
    """.trimIndent()

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.shutdown()

    /** Réponses en panne, toujours les mêmes, puis [count] variantes abîmées au hasard de [valid]. */
    private fun failures(valid: String, count: Int, seed: Int = 1): List<MockResponse> {
        val random = Random(seed)
        val fixed = listOf(
            MockResponse().setResponseCode(500).setBody("Internal Server Error"),
            MockResponse().setResponseCode(429).setBody("""{"error":"too many requests"}"""),
            MockResponse().setResponseCode(502).setBody("<html><body>Bad gateway</body></html>"),
            MockResponse().setBody(""),
            MockResponse().setBody("null"),
            MockResponse().setBody("[]"),
            MockResponse().setBody("{}"),
            MockResponse().setBody(valid.take(valid.length / 2)),
            MockResponse().setBody(valid.replace("\"", "'")),
            MockResponse().setBodyDelay(SLOW_MS, TimeUnit.MILLISECONDS).setBody(valid),
            MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START),
            MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY).setBody(valid),
        )
        return fixed + (1..count).map { MockResponse().setBody(mutate(valid, random)) }
    }

    /** Une réponse « presque bonne » : quelques caractères supprimés, remplacés ou dupliqués. */
    private fun mutate(text: String, random: Random): String {
        val chars = StringBuilder(text)
        repeat(random.nextInt(1, MAX_MUTATIONS)) {
            if (chars.isEmpty()) return@repeat
            val i = random.nextInt(chars.length)
            when (random.nextInt(4)) {
                0 -> chars.deleteCharAt(i)
                1 -> chars.setCharAt(i, NASTY[random.nextInt(NASTY.length)])
                2 -> chars.insert(i, chars[random.nextInt(chars.length)])
                else -> chars.insert(i, "-1")
            }
        }
        return chars.toString()
    }

    private fun serve(responses: List<MockResponse>) {
        val queue = ArrayDeque(responses)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                synchronized(queue) { queue.removeFirstOrNull() } ?: MockResponse().setResponseCode(503)
        }
    }

    @Test
    fun `valhalla failures end in a clean failure, never a crash`() = runTest {
        val responses = failures(valhallaBody, count = FUZZ_COUNT)
        serve(responses)
        val repository = ValhallaRoutingRepository(client, language = { "fr-FR" }, baseUrl = server.url("/"))
        repeat(responses.size) { i ->
            val result = runCatching { repository.routes(from, to, RouteOptions()) }
            assertTrue("réponse $i : ${result.exceptionOrNull()}", result.isSuccess)
            val routes = (result.getOrNull() as? Outcome.Success)?.value.orEmpty()
            routes.forEach { route ->
                assertTrue("réponse $i : tracé vide", route.geometry.points.isNotEmpty())
                assertTrue(
                    "réponse $i : manœuvre hors tracé",
                    route.maneuvers.all {
                        it.beginShapeIndex in
                            route.geometry.points.indices
                    },
                )
            }
        }
    }

    @Test
    fun `tomtom failures give no route so valhalla takes over`() = runTest {
        val responses = failures(tomTomBody, count = FUZZ_COUNT)
        serve(responses)
        val tomTom = TomTomRouting(client, key = { "cle" }, language = { "fr-FR" }, baseUrl = server.url("/r/"))
        repeat(responses.size) { i ->
            val result = runCatching { tomTom.routes(from, to, RouteOptions(), null, 0, emptyList()) }
            assertTrue("réponse $i : ${result.exceptionOrNull()}", result.isSuccess)
            result.getOrNull()?.forEach { route ->
                assertTrue(
                    "réponse $i : manœuvre hors tracé",
                    route.maneuvers.all {
                        it.beginShapeIndex in
                            route.geometry.points.indices
                    },
                )
            }
        }
    }

    @Test
    fun `address search survives broken answers from both services`() = runTest {
        val responses = failures(banBody, count = FUZZ_COUNT)
        serve(responses)
        val search = SearchRepository(
            listOf(
                BanPlaceSource(client, baseUrl = server.url("/ban")),
                PhotonPlaceSource(client, language = { "fr" }, baseUrl = server.url("/photon")),
            ),
        )
        repeat(responses.size / 2) { i ->
            val result = runCatching { search.search("1 rue test", from) }
            assertTrue("réponse $i : ${result.exceptionOrNull()}", result.isSuccess)
        }
    }

    @Test
    fun `reverse geocoding gives no address rather than crashing`() = runTest {
        val responses = failures(banBody, count = FUZZ_COUNT)
        serve(responses)
        val reverse = ReverseGeocoder(
            client,
            language = { "fr" },
            banUrl = server.url("/reverse"),
            photonUrl = server.url("/photon-reverse"),
        )
        repeat(responses.size / 2) { i ->
            val result = runCatching { reverse.placeAt(from, tunisia = false) }
            assertTrue("réponse $i : ${result.exceptionOrNull()}", result.isSuccess)
        }
    }

    @Test
    fun `random polylines never crash the decoder`() {
        val random = Random(3)
        repeat(FUZZ_COUNT * 10) {
            val text = String(CharArray(random.nextInt(0, 40)) { (random.nextInt(32, 127)).toChar() })
            val result = runCatching { Polyline.decode(text) }
            val error = result.exceptionOrNull()
            assertTrue("« $text » : $error", error == null || error is IllegalArgumentException)
        }
    }

    private companion object {
        const val TIMEOUT_MS = 300L
        const val CALL_TIMEOUT_MS = 1_000L
        const val SLOW_MS = 2_000L
        const val FUZZ_COUNT = 150
        const val MAX_MUTATIONS = 6
        const val NASTY = "{}[]\",:-0e.nNaI\\"
    }
}
