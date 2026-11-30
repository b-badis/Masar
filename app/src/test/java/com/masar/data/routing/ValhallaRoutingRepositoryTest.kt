package com.masar.data.routing

import com.masar.core.common.AppError
import com.masar.core.common.Outcome
import com.masar.core.geo.GeoPoint
import com.masar.core.geo.Polyline
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ValhallaRoutingRepositoryTest {

    private val server = MockWebServer()
    private lateinit var repository: ValhallaRoutingRepository

    private val shape = Polyline.encode(listOf(GeoPoint(48.8566, 2.3522), GeoPoint(48.86, 2.36), GeoPoint(48.87, 2.37)))

    private fun trip(time: Double, toll: Boolean) = """
        {"legs":[{"shape":"$shape","maneuvers":[
          {"type":1,"instruction":"Roulez vers le nord.","verbal_pre_transition_instruction":"Roulez vers le nord.",
           "time":60.0,"length":0.5,"begin_shape_index":0,"street_names":["Rue A"]},
          {"type":10,"instruction":"Tournez à droite sur Rue B.","verbal_transition_alert_instruction":"Tournez à droite sur Rue B.",
           "time":40.0,"length":1.2,"begin_shape_index":1},
          {"type":26,"instruction":"Prenez le rond-point.","time":10.0,"length":0.1,"begin_shape_index":2,"roundabout_exit_count":2},
          {"type":4,"instruction":"Vous êtes arrivé.","time":0.0,"length":0.0,"begin_shape_index":99}
        ]}],"summary":{"time":$time,"length":1.8,"has_toll":$toll,"has_highway":false,"has_ferry":false}}
    """.trimIndent()

    @Before
    fun setUp() {
        server.start()
        repository = ValhallaRoutingRepository(OkHttpClient(), language = { "fr-FR" }, baseUrl = server.url("/"))
    }

    @After
    fun tearDown() = server.shutdown()

    @Test
    fun `main route and alternative are parsed`() = runTest {
        server.enqueue(
            MockResponse().setBody("""{"trip":${trip(110.0, true)},"alternates":[{"trip":${trip(130.0, false)}}]}"""),
        )
        val result = repository.routes(GeoPoint(48.85, 2.35), GeoPoint(48.87, 2.37), RouteOptions(avoidTolls = true))
        val routes = (result as Outcome.Success).value
        assertEquals(2, routes.size)
        val main = routes[0]
        assertEquals(1800.0, main.distanceMeters, 0.1)
        assertEquals(110.0, main.durationSeconds, 0.1)
        assertTrue(main.hasTolls)
        assertEquals(ManeuverType.RIGHT, main.maneuvers[1].type)
        assertEquals(2, main.maneuvers[2].roundaboutExit)
        assertEquals("Rue A", main.maneuvers[0].streetName)
        // Index hors tracé ramené dans les bornes.
        assertEquals(2, main.maneuvers[3].beginShapeIndex)

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"use_tolls\":0.0"))
        assertTrue(body.contains("\"language\":\"fr-FR\""))
        // Champs à valeur par défaut : ils doivent être envoyés, sinon Valhalla refuse la demande.
        assertTrue(body, body.contains("\"costing\":\"auto\""))
        assertTrue(body, body.contains("\"units\":\"kilometers\""))
        assertTrue(body, body.contains("\"alternates\":2"))
    }

    @Test
    fun `no route error is reported as NoRoute`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(400).setBody("""{"error_code":442,"error":"No path could be found"}"""),
        )
        val result = repository.routes(GeoPoint(48.85, 2.35), GeoPoint(36.8, 10.18), RouteOptions())
        assertEquals(Outcome.Failure(AppError.NoRoute), result)
    }

    @Test
    fun `server error is reported as a service error, not as no connection`() = runTest {
        server.enqueue(MockResponse().setResponseCode(503).setBody("{}"))
        val result = repository.routes(GeoPoint(48.85, 2.35), GeoPoint(48.87, 2.37), RouteOptions())
        assertEquals(Outcome.Failure(AppError.Service(503)), result)
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error_code":124,"error":"No costing"}"""))
        val second = repository.routes(GeoPoint(48.85, 2.35), GeoPoint(48.87, 2.37), RouteOptions())
        assertEquals(Outcome.Failure(AppError.Service(124)), second)
    }

    @Test
    fun `network failure is reported as Network`() = runTest {
        server.shutdown()
        val result = repository.routes(GeoPoint(48.85, 2.35), GeoPoint(48.87, 2.37), RouteOptions())
        assertEquals(Outcome.Failure(AppError.Network), result)
    }

    @Test
    fun `garbage is reported as InvalidData`() = runTest {
        server.enqueue(MockResponse().setBody("<html>oops</html>"))
        val result = repository.routes(GeoPoint(48.85, 2.35), GeoPoint(48.87, 2.37), RouteOptions())
        assertEquals(Outcome.Failure(AppError.InvalidData), result)
    }

    @Test
    fun `road attributes are parsed and invalid values ignored`() = runTest {
        server.enqueue(MockResponse().setBody("{\"trip\":${trip(110.0, false)}}"))
        val route = (repository.routes(GeoPoint(48.85, 2.35), GeoPoint(48.87, 2.37), RouteOptions()) as Outcome.Success)
            .value.first()
        server.takeRequest()
        server.enqueue(
            MockResponse().setBody(
                """{"edges":[{"speed_limit":50,"lane_count":2,"begin_shape_index":0,"end_shape_index":1},
                   {"speed_limit":"unlimited","tunnel":true,"lane_count":3,"begin_shape_index":1,"end_shape_index":2},
                   {"tunnel":true,"begin_shape_index":2,"end_shape_index":3}]}""",
            ),
        )
        val attributes = repository.roadAttributes(route)
        val limits = attributes.speedLimits
        assertEquals(listOf(SpeedLimitSpan(0, 1, 50)), limits)
        // Deux tronçons de tunnel contigus fusionnés ; nombre de voies par tronçon.
        assertEquals(listOf(ShapeSpan(1, 3)), attributes.tunnels)
        assertEquals(listOf(LaneSpan(0, 1, 2), LaneSpan(1, 2, 3)), attributes.lanes)
        val enriched = route.withAttributes(attributes)
        assertTrue(enriched.isTunnelAt(2))
        assertEquals(3, enriched.lanesAt(1))
        val traceBody = server.takeRequest().body.readUtf8()
        assertTrue(traceBody, traceBody.contains("\"shape_match\":\"edge_walk\""))
        assertTrue(traceBody, traceBody.contains("\"costing\":\"auto\""))
        assertTrue(traceBody, traceBody.contains("edge.tunnel"))
        assertEquals(50, route.copy(speedLimits = limits).speedLimitAt(0))
        assertEquals(null, route.copy(speedLimits = limits).speedLimitAt(1))
    }

    @Test
    fun `road attributes failure returns empty attributes`() = runTest {
        server.enqueue(MockResponse().setBody("{\"trip\":${trip(110.0, false)}}"))
        val route = (repository.routes(GeoPoint(48.85, 2.35), GeoPoint(48.87, 2.37), RouteOptions()) as Outcome.Success)
            .value.first()
        server.enqueue(MockResponse().setResponseCode(500))
        assertEquals(RoadAttributes(), repository.roadAttributes(route))
    }

    @Test
    fun `legs of a trip with a stop are joined into one route`() = runTest {
        val leg1 = Polyline.encode(listOf(GeoPoint(48.0, 2.0), GeoPoint(48.01, 2.0)))
        val leg2 = Polyline.encode(listOf(GeoPoint(48.01, 2.0), GeoPoint(48.02, 2.0), GeoPoint(48.03, 2.0)))
        server.enqueue(
            MockResponse().setBody(
                """{"trip":{"legs":[
                  {"shape":"$leg1","maneuvers":[{"type":1,"begin_shape_index":0,"time":10},{"type":4,"begin_shape_index":1}]},
                  {"shape":"$leg2","maneuvers":[{"type":1,"begin_shape_index":0,"time":20},{"type":4,"begin_shape_index":2}]}
                ],"summary":{"time":30,"length":3.3}}}""",
            ),
        )
        val route = (
            repository.routes(
                GeoPoint(48.0, 2.0),
                GeoPoint(48.03, 2.0),
                RouteOptions(),
                via = listOf(GeoPoint(48.01, 2.0)),
            ) as Outcome.Success
            ).value.single()
        assertEquals(4, route.geometry.points.size)
        assertEquals(listOf(0, 1, 1, 3), route.maneuvers.map { it.beginShapeIndex })
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"type\":\"break\""))
        assertTrue(body.contains("\"alternates\":0"))
    }

    @Test
    fun `walking mode uses the pedestrian costing`() = runTest {
        server.enqueue(MockResponse().setBody("{\"trip\":${trip(600.0, false)}}"))
        repository.routes(GeoPoint(48.0, 2.0), GeoPoint(48.01, 2.0), RouteOptions(mode = TravelMode.WALK))
        assertTrue(server.takeRequest().body.readUtf8().contains("\"costing\":\"pedestrian\""))
    }

    @Test
    fun `lane guidance from the OSRM format is matched to maneuvers`() = runTest {
        server.enqueue(MockResponse().setBody("{\"trip\":${trip(110.0, false)}}"))
        val route = (repository.routes(GeoPoint(48.85, 2.35), GeoPoint(48.87, 2.37), RouteOptions()) as Outcome.Success)
            .value.first()
        server.takeRequest()
        // Étape 2 : manœuvre au point 1 du tracé (48.86, 2.36), 3 voies dont les 2 de droite conviennent.
        server.enqueue(
            MockResponse().setBody(
                """{"routes":[{"legs":[{"steps":[
                  {"maneuver":{"location":[2.3522,48.8566]},"intersections":[{"location":[2.3522,48.8566]}]},
                  {"maneuver":{"location":[2.36,48.86]},"intersections":[{"location":[2.36,48.86],"lanes":[
                    {"indications":["left","straight"],"valid":false},
                    {"indications":["straight","right"],"valid":true},
                    {"indications":["right"],"valid":true}]}]},
                  {"maneuver":{"location":[10.0,40.0]},"intersections":[{"location":[10.0,40.0],"lanes":[
                    {"indications":["left"],"valid":true}]}]}
                ]}]}]}""",
            ),
        )
        val lanes = repository.laneGuidance(route, RouteOptions())
        assertEquals(setOf(1), lanes.keys) // l'étape trop éloignée d'une manœuvre est ignorée
        assertEquals(listOf(false, true, true), lanes.getValue(1).map { it.valid })
        assertEquals(setOf(LaneDirection.STRAIGHT, LaneDirection.RIGHT), lanes.getValue(1)[1].directions)
        assertTrue(server.takeRequest().body.readUtf8().contains("\"format\":\"osrm\""))
    }

    @Test
    fun `lane guidance failure is silent`() = runTest {
        server.enqueue(MockResponse().setBody("{\"trip\":${trip(110.0, false)}}"))
        val route = (repository.routes(GeoPoint(48.85, 2.35), GeoPoint(48.87, 2.37), RouteOptions()) as Outcome.Success)
            .value.first()
        server.enqueue(MockResponse().setResponseCode(400).setBody("{}"))
        assertEquals(emptyMap<Int, List<Lane>>(), repository.laneGuidance(route, RouteOptions()))
    }

    @Test
    fun `highway exit signs are read`() = runTest {
        val trip = """
            {"legs":[{"shape":"$shape","maneuvers":[
              {"type":1,"instruction":"Départ.","begin_shape_index":0},
              {"type":20,"instruction":"Prenez la sortie 12.","begin_shape_index":1,
               "sign":{"exit_number_elements":[{"text":"12"}],"exit_branch_elements":[{"text":"A 6"}],
                       "exit_toward_elements":[{"text":"Lyon"},{"text":"Mâcon"},{"text":"Lyon"}]}},
              {"type":4,"instruction":"Arrivée.","begin_shape_index":2}
            ]}],"summary":{"time":60,"length":1.0}}
        """.trimIndent()
        server.enqueue(MockResponse().setBody("""{"trip":$trip}"""))
        val route = (repository.routes(GeoPoint(48.85, 2.35), GeoPoint(48.87, 2.37), RouteOptions()) as Outcome.Success)
            .value.first()
        val exit = route.maneuvers[1]
        assertEquals("12", exit.exitNumber)
        assertEquals(listOf("A 6", "Lyon", "Mâcon"), exit.exitToward)
        assertTrue(exit.hasSign)
    }

    @Test
    fun `destination side and road class are read`() = runTest {
        val trip = """
            {"legs":[{"shape":"$shape","maneuvers":[
              {"type":1,"instruction":"Départ.","begin_shape_index":0},
              {"type":5,"instruction":"Arrivée, à droite.","begin_shape_index":2}
            ]}],"summary":{"time":60,"length":1.0}}
        """.trimIndent()
        server.enqueue(MockResponse().setBody("""{"trip":$trip}"""))
        val route = (repository.routes(GeoPoint(48.85, 2.35), GeoPoint(48.87, 2.37), RouteOptions()) as Outcome.Success)
            .value.first()
        assertEquals(Side.RIGHT, route.maneuvers.last().arrivalSide)
        val attributes = repository.parseAttributes(
            ValhallaRoutingRepository.json.decodeFromString(
                ValhallaTraceResponse.serializer(),
                """{"edges":[{"road_class":"motorway","begin_shape_index":0,"end_shape_index":2,"lane_count":3}]}""",
            ),
        )
        assertEquals(listOf(SpeedLimitSpan(0, 2, 130)), attributes.probableLimits)
    }
}
