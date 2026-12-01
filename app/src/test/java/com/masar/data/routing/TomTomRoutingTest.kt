package com.masar.data.routing

import com.masar.core.common.Outcome
import com.masar.core.geo.GeoPoint
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TomTomRoutingTest {

    private val server = MockWebServer()
    private lateinit var tomTom: TomTomRouting

    /** Deux tronçons (une étape) : le point de jonction est répété, comme dans les réponses TomTom. */
    private val response = """
        {"routes":[{
          "summary":{"lengthInMeters":1800,"travelTimeInSeconds":420,"trafficDelayInSeconds":60},
          "legs":[
            {"points":[{"latitude":48.85,"longitude":2.35},{"latitude":48.86,"longitude":2.36}]},
            {"points":[{"latitude":48.86,"longitude":2.36},{"latitude":48.87,"longitude":2.37},
                       {"latitude":48.88,"longitude":2.38}]}
          ],
          "sections":[
            {"startPointIndex":0,"endPointIndex":4,"sectionType":"TRAVEL_MODE","travelMode":"car"},
            {"startPointIndex":0,"endPointIndex":3,"sectionType":"SPEED_LIMIT","maxSpeedLimitInKmh":50},
            {"startPointIndex":3,"endPointIndex":4,"sectionType":"SPEED_LIMIT","maxSpeedLimitInKmh":90},
            {"startPointIndex":3,"endPointIndex":4,"sectionType":"TUNNEL"},
            {"startPointIndex":3,"endPointIndex":4,"sectionType":"TOLL"}
          ],
          "guidance":{"instructions":[
            {"routeOffsetInMeters":0,"travelTimeInSeconds":0,"pointIndex":0,"maneuver":"DEPART",
             "message":"Partez vers le nord sur Rue A","street":"Rue A"},
            {"routeOffsetInMeters":600,"travelTimeInSeconds":120,"pointIndex":2,"maneuver":"TURN_RIGHT",
             "message":"Tournez à droite sur Rue B.","street":"Rue B"},
            {"routeOffsetInMeters":1200,"travelTimeInSeconds":300,"pointIndex":3,"maneuver":"MOTORWAY_EXIT_RIGHT",
             "message":"Prenez la sortie","exitNumber":"12","signpostText":"Lyon"},
            {"routeOffsetInMeters":1800,"travelTimeInSeconds":420,"pointIndex":4,"maneuver":"ARRIVE_LEFT",
             "message":"Vous êtes arrivé"}
          ]}
        }]}
    """.trimIndent()

    @Before
    fun setUp() {
        server.start()
        tomTom = TomTomRouting(OkHttpClient(), key = { "cle" }, language = { "fr-FR" }, baseUrl = server.url("/r/"))
    }

    @After
    fun tearDown() = server.shutdown()

    @Test
    fun `route, maneuvers and sections are read with the repeated junction point removed`() {
        val route = TomTomRouting.parseRoutes(response).single()
        assertEquals(4, route.geometry.points.size)
        assertTrue(route.fromTomTom)
        assertEquals(420.0, route.durationSeconds, 0.0)
        // Index TomTom 2 (jonction répétée) et 3 deviennent 1 et 2 une fois le doublon retiré.
        assertEquals(listOf(0, 1, 2, 3), route.maneuvers.map { it.beginShapeIndex })
        assertEquals(
            listOf(ManeuverType.DEPART, ManeuverType.RIGHT, ManeuverType.EXIT_RIGHT, ManeuverType.DESTINATION),
            route.maneuvers.map { it.type },
        )
        assertEquals("Tournez à droite sur Rue B", route.maneuvers[1].instruction)
        assertEquals(180.0, route.maneuvers[1].durationSeconds, 0.0)
        assertEquals("12", route.maneuvers[2].exitNumber)
        assertEquals(listOf("Lyon"), route.maneuvers[2].exitToward)
        assertEquals(Side.LEFT, route.maneuvers[3].arrivalSide)
        assertEquals(listOf(SpeedLimitSpan(0, 2, 50), SpeedLimitSpan(2, 3, 90)), route.speedLimits)
        assertEquals(listOf(ShapeSpan(2, 3)), route.tunnels)
        assertTrue(route.hasTolls)
        assertFalse(route.hasHighways)
    }

    @Test
    fun `followed route gives the live time and limits on our own point indices`() {
        val ours = listOf(
            GeoPoint(48.85, 2.35),
            GeoPoint(48.855, 2.355),
            GeoPoint(48.86, 2.36),
            GeoPoint(48.87, 2.37),
            GeoPoint(48.88, 2.38),
        )
        val followed = TomTomRouting.parseFollowed(response, ours)!!
        assertEquals(420.0, followed.travelSeconds, 0.0)
        assertEquals(listOf(SpeedLimitSpan(0, 3, 50), SpeedLimitSpan(3, 4, 90)), followed.speedLimits)
    }

    @Test
    fun `long tracks are thinned but keep both ends`() {
        val points = (0 until 4_000).map { GeoPoint(48.0 + it * 0.0001, 2.0) }
        val thinned = TomTomRouting.thin(points)
        assertTrue(thinned.size <= 1_501)
        assertEquals(points.first(), thinned.first())
        assertEquals(points.last(), thinned.last())
    }

    @Test
    fun `routes request uses the key and the live traffic options`() = runTest {
        server.enqueue(MockResponse().setBody(response))
        val routes = tomTom.routes(
            GeoPoint(48.85, 2.35),
            GeoPoint(48.88, 2.38),
            RouteOptions(avoidTolls = true),
            headingDegrees = 90.0,
            alternatives = 2,
            via = emptyList(),
        )
        assertEquals(1, routes?.size)
        val url = server.takeRequest().requestUrl!!
        assertEquals("48.85,2.35:48.88,2.38", url.pathSegments[1])
        assertEquals("json", url.pathSegments[2])
        assertEquals("cle", url.queryParameter("key"))
        assertEquals("true", url.queryParameter("traffic"))
        assertEquals("tollRoads", url.queryParameter("avoid"))
        assertTrue("speedLimit" in url.queryParameterValues("sectionType"))
    }

    @Test
    fun `server error or missing key gives nothing`() = runTest {
        server.enqueue(MockResponse().setResponseCode(403))
        assertNull(tomTom.routes(GeoPoint(48.85, 2.35), GeoPoint(48.88, 2.38), RouteOptions(), null, 0, emptyList()))
        val noKey = TomTomRouting(OkHttpClient(), key = { "" }, language = { "fr-FR" }, baseUrl = server.url("/r/"))
        assertNull(noKey.follow(listOf(GeoPoint(48.85, 2.35), GeoPoint(48.88, 2.38))))
    }

    @Test
    fun `hybrid falls back to Valhalla and merges TomTom limits first`() = runTest {
        val valhallaRoute = TomTomRouting.parseRoutes(response).single()
            .copy(fromTomTom = false, speedLimits = emptyList())
        val fake = object : RoutingRepository {
            override suspend fun routes(
                from: GeoPoint,
                to: GeoPoint,
                options: RouteOptions,
                headingDegrees: Double?,
                alternatives: Int,
                via: List<GeoPoint>,
            ): Outcome<List<Route>> = Outcome.Success(listOf(valhallaRoute))

            override suspend fun roadAttributes(route: Route) =
                RoadAttributes(speedLimits = listOf(SpeedLimitSpan(0, 3, 70)))

            override suspend fun laneGuidance(route: Route, options: RouteOptions, via: List<GeoPoint>) =
                emptyMap<Int, List<Lane>>()
        }
        server.enqueue(MockResponse().setResponseCode(500))
        val hybrid = HybridRoutingRepository(fake, tomTom, tomTomEnabled = { true })
        val result = hybrid.routes(GeoPoint(48.85, 2.35), GeoPoint(48.88, 2.38), RouteOptions())
        assertEquals(valhallaRoute, (result as Outcome.Success).value.single())

        val tomTomRoute = TomTomRouting.parseRoutes(response).single()
        val merged = hybrid.roadAttributes(tomTomRoute)
        assertEquals(listOf(SpeedLimitSpan(0, 2, 50), SpeedLimitSpan(2, 3, 90)), merged.speedLimits)
        assertTrue(hybrid.laneGuidance(tomTomRoute, RouteOptions(), emptyList()).isEmpty())
    }

    @Test
    fun `merge keeps the first known limit for each part`() {
        val merged = SpeedLimitMerge.merge(
            6,
            listOf(SpeedLimitSpan(0, 2, 50)),
            listOf(SpeedLimitSpan(0, 4, 30), SpeedLimitSpan(5, 6, 90)),
        )
        assertEquals(listOf(SpeedLimitSpan(0, 2, 50), SpeedLimitSpan(2, 4, 30), SpeedLimitSpan(5, 6, 90)), merged)
    }

    @Test
    fun `probable limit is 50 in town and keeps open road values`() {
        assertEquals(50, ProbableSpeedLimit.of("primary", null, tunisia = false, density = 13))
        assertEquals(80, ProbableSpeedLimit.of("secondary", null, tunisia = false, density = 2))
        assertEquals(70, ProbableSpeedLimit.of("trunk", 2, tunisia = false, density = 12))
        assertEquals(130, ProbableSpeedLimit.of("motorway", 3, tunisia = false, density = 4))
        assertEquals(50, ProbableSpeedLimit.of("tertiary", null, tunisia = true, density = 8))
    }

    @Test
    fun `a gap in a street limited the same on both sides gets that limit as probable`() {
        val repository = ValhallaRoutingRepository(OkHttpClient(), language = { "fr-FR" })
        val attributes = repository.parseAttributes(
            ValhallaRoutingRepository.json.decodeFromString(
                ValhallaTraceResponse.serializer(),
                """{"edges":[
                  {"names":["Rue A"],"road_class":"primary","speed_limit":30,"density":2,"begin_shape_index":0,"end_shape_index":1},
                  {"names":["Rue A"],"road_class":"primary","density":2,"begin_shape_index":1,"end_shape_index":2},
                  {"names":["Rue A"],"road_class":"primary","speed_limit":30,"density":2,"begin_shape_index":2,"end_shape_index":3},
                  {"names":["Rue B"],"road_class":"primary","density":2,"begin_shape_index":3,"end_shape_index":4}
                ]}""",
            ),
        )
        assertEquals(listOf(SpeedLimitSpan(0, 1, 30), SpeedLimitSpan(2, 3, 30)), attributes.speedLimits)
        val probable = attributes.probableLimits.associate { it.beginIndex to it.kmh }
        assertEquals(30, probable[1])
        assertEquals(80, probable[3])
    }
}
