package com.masar.data.routing

import com.masar.core.common.AppError
import com.masar.core.common.Outcome
import com.masar.core.geo.GeoMath
import com.masar.core.geo.GeoPoint
import com.masar.core.geo.Polyline
import com.masar.core.geo.RouteGeometry
import com.masar.core.network.execute
import java.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Itinéraires via Valhalla (serveur public FOSSGIS par défaut, gratuit et sans clé, usage raisonnable).
 * L'URL est configurable pour passer plus tard sur un serveur auto-hébergé (SPECIFICATION §7.3).
 */
class ValhallaRoutingRepository(
    private val client: OkHttpClient,
    private val language: () -> String,
    private val baseUrl: HttpUrl = "https://valhalla1.openstreetmap.de/".toHttpUrl(),
) : RoutingRepository {

    override suspend fun routes(
        from: GeoPoint,
        to: GeoPoint,
        options: RouteOptions,
        headingDegrees: Double?,
        alternatives: Int,
        via: List<GeoPoint>,
    ): Outcome<List<Route>> {
        val request = buildRequest(from, to, options, headingDegrees, alternatives, via)
        return try {
            val response = post("route", json.encodeToString(ValhallaRouteRequest.serializer(), request))
            val body = json.decodeFromString(ValhallaRouteResponse.serializer(), response.body)
            when {
                response.isSuccessful -> parseRoutes(body)
                body.errorCode in NO_ROUTE_ERRORS -> Outcome.Failure(AppError.NoRoute)
                else -> Outcome.Failure(AppError.Service(body.errorCode ?: response.code))
            }
        } catch (ignored: IOException) {
            Outcome.Failure(AppError.Network)
        } catch (ignored: SerializationException) {
            Outcome.Failure(AppError.InvalidData)
        } catch (ignored: IllegalArgumentException) {
            Outcome.Failure(AppError.InvalidData)
        }
    }

    @Suppress("LongParameterList")
    private fun buildRequest(
        from: GeoPoint,
        to: GeoPoint,
        options: RouteOptions,
        headingDegrees: Double?,
        alternatives: Int,
        via: List<GeoPoint>,
    ): ValhallaRouteRequest {
        val isCar = options.mode == TravelMode.CAR
        return ValhallaRouteRequest(
            locations = buildList {
                add(
                    ValhallaLocation(
                        lat = from.latitude,
                        lon = from.longitude,
                        heading = headingDegrees?.toInt(),
                        headingTolerance = headingDegrees?.let { HEADING_TOLERANCE },
                    ),
                )
                via.forEach { add(ValhallaLocation(lat = it.latitude, lon = it.longitude, type = "break")) }
                add(ValhallaLocation(lat = to.latitude, lon = to.longitude))
            },
            costing = if (isCar) "auto" else "pedestrian",
            costingOptions = if (isCar) {
                mapOf(
                    "auto" to ValhallaAutoOptions(
                        useTolls = if (options.avoidTolls) AVOID else NEUTRAL,
                        useHighways = if (options.avoidHighways) AVOID else NEUTRAL,
                        useFerry = if (options.avoidFerries) AVOID else NEUTRAL,
                    ),
                )
            } else {
                emptyMap()
            },
            // Valhalla ne calcule pas d'alternatives avec des étapes intermédiaires.
            alternates = if (via.isEmpty()) alternatives else 0,
            language = language(),
            excludePolygons = options.excludeZones.takeIf { it.isNotEmpty() }
                ?.map { ring -> ring.map { listOf(it.longitude, it.latitude) } },
        )
    }

    override suspend fun roadAttributes(route: Route): RoadAttributes = try {
        val response = post(
            "trace_attributes",
            json.encodeToString(ValhallaTraceRequest.serializer(), ValhallaTraceRequest(route.encodedShape)),
        )
        if (response.isSuccessful) {
            parseAttributes(
                json.decodeFromString(ValhallaTraceResponse.serializer(), response.body),
                tunisia = com.masar.data.cost.DefaultPrices.isTunisia(route.geometry.points.first()),
            )
        } else {
            RoadAttributes()
        }
    } catch (ignored: IOException) {
        RoadAttributes()
    } catch (ignored: SerializationException) {
        RoadAttributes()
    } catch (ignored: IllegalArgumentException) {
        RoadAttributes()
    }

    override suspend fun laneGuidance(route: Route, options: RouteOptions, via: List<GeoPoint>): Map<Int, List<Lane>> {
        if (options.mode != TravelMode.CAR) return emptyMap()
        val points = route.geometry.points
        val request = ValhallaOsrmRequest(
            locations = buildList {
                add(ValhallaLocation(points.first().latitude, points.first().longitude))
                via.forEach { add(ValhallaLocation(it.latitude, it.longitude, type = "break")) }
                add(ValhallaLocation(points.last().latitude, points.last().longitude))
            },
            costingOptions = mapOf("auto" to autoOptions(options)),
            language = language(),
        )
        return try {
            val response = post("route", json.encodeToString(ValhallaOsrmRequest.serializer(), request))
            if (!response.isSuccessful) return emptyMap()
            parseLaneGuidance(json.decodeFromString(OsrmResponse.serializer(), response.body), route)
        } catch (ignored: IOException) {
            emptyMap()
        } catch (ignored: SerializationException) {
            emptyMap()
        } catch (ignored: IllegalArgumentException) {
            emptyMap()
        }
    }

    /**
     * Associe les voies de chaque étape OSRM à la manœuvre Valhalla la plus proche (à moins de 40 m).
     * Les voies d'une manœuvre sont celles de son intersection (ou de la dernière intersection avant elle).
     */
    internal fun parseLaneGuidance(response: OsrmResponse, route: Route): Map<Int, List<Lane>> {
        val steps = response.routes.firstOrNull()?.legs?.flatMap { it.steps }.orEmpty()
        val maneuverPoints = route.maneuvers.map { route.geometry.points[it.beginShapeIndex] }
        val result = mutableMapOf<Int, List<Lane>>()
        steps.forEachIndexed { index, step ->
            val lanes = step.intersections.firstOrNull()?.lanes?.takeIf { it.isNotEmpty() }
                ?: steps.getOrNull(index - 1)?.intersections?.lastOrNull()?.lanes?.takeIf { it.isNotEmpty() }
                ?: return@forEachIndexed
            val location = step.maneuver.location.takeIf { it.size >= 2 } ?: return@forEachIndexed
            val point = runCatching { GeoPoint(location[1], location[0]) }.getOrNull() ?: return@forEachIndexed
            val nearest = maneuverPoints.withIndex().minByOrNull { GeoMath.distanceMeters(it.value, point) }
                ?: return@forEachIndexed
            if (GeoMath.distanceMeters(nearest.value, point) <= LANE_MATCH_METERS) {
                result[nearest.index] = lanes.map { lane ->
                    Lane(lane.indications.mapNotNull(::laneDirection).toSet(), lane.valid)
                }
            }
        }
        return result
    }

    private fun autoOptions(options: RouteOptions) = ValhallaAutoOptions(
        useTolls = if (options.avoidTolls) AVOID else NEUTRAL,
        useHighways = if (options.avoidHighways) AVOID else NEUTRAL,
        useFerry = if (options.avoidFerries) AVOID else NEUTRAL,
    )

    private suspend fun post(path: String, body: String) = client.execute(
        Request.Builder()
            .url(baseUrl.resolve(path) ?: throw IOException("URL invalide"))
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .build(),
    )

    internal fun parseRoutes(response: ValhallaRouteResponse): Outcome<List<Route>> {
        val trips = listOfNotNull(response.trip) + response.alternates.mapNotNull { it.trip }
        val routes = trips.mapNotNull { it.toRoute() }
        return if (routes.isEmpty()) Outcome.Failure(AppError.NoRoute) else Outcome.Success(routes)
    }

    internal fun parseAttributes(response: ValhallaTraceResponse, tunisia: Boolean = false): RoadAttributes {
        val edges = response.edges.filter { it.beginShapeIndex != null && it.endShapeIndex != null }
        val known = edges.map { edge ->
            (edge.speedLimit as? JsonPrimitive)?.intOrNull?.takeIf { it in VALID_SPEED_LIMITS }
        }
        return RoadAttributes(
            tollMeters = response.edges.filter { it.toll == true }.sumOf { (it.length ?: 0.0) * METERS_PER_KM },
            speedLimits = edges.mapIndexedNotNull { i, edge ->
                known[i]?.let { SpeedLimitSpan(edge.begin(), edge.end(), it) }
            },
            tunnels = mergeSpans(edges.filter { it.tunnel == true }.map { ShapeSpan(it.begin(), it.end()) }),
            trafficSignals = edges.filter { it.endsAtSignal }.map { it.end() }.distinct(),
            lanes = edges.mapNotNull { edge ->
                edge.laneCount?.takeIf { it in VALID_LANE_COUNTS }?.let { LaneSpan(edge.begin(), edge.end(), it) }
            },
            probableLimits = edges.mapIndexedNotNull { i, edge ->
                val kmh = sameStreetLimit(edges, known, i)
                    ?: ProbableSpeedLimit.of(edge.roadClass, edge.laneCount, tunisia, edge.density)
                kmh?.let { SpeedLimitSpan(edge.begin(), edge.end(), it) }
            },
        )
    }

    /**
     * Portion sans limitation au milieu d'une même rue limitée à la même vitesse avant et après (tronçon mal
     * renseigné dans OpenStreetMap) : très probablement la même limitation.
     */
    private fun sameStreetLimit(edges: List<ValhallaEdge>, known: List<Int?>, index: Int): Int? {
        val names = edges[index].names.takeIf { it.isNotEmpty() } ?: return null
        fun neighbour(step: Int): Int? {
            var i = index + step
            while (i in edges.indices && known[i] == null && edges[i].names == names) i += step
            return if (i in edges.indices && edges[i].names == names) known[i] else null
        }
        val before = neighbour(-1) ?: return null
        return before.takeIf { it == neighbour(1) }
    }

    private fun ValhallaEdge.begin() = checkNotNull(beginShapeIndex)
    private fun ValhallaEdge.end() = checkNotNull(endShapeIndex)

    /** Fusionne les portions contiguës (un tunnel est souvent découpé en plusieurs tronçons). */
    private fun mergeSpans(spans: List<ShapeSpan>): List<ShapeSpan> = spans.sortedBy { it.beginIndex }
        .fold(mutableListOf()) { acc, span ->
            val last = acc.lastOrNull()
            if (last != null && span.beginIndex <= last.endIndex) {
                acc[acc.size - 1] = ShapeSpan(last.beginIndex, maxOf(last.endIndex, span.endIndex))
            } else {
                acc += span
            }
            acc
        }

    /** Assemble les tronçons (« legs ») d'un trajet avec étapes en un seul tracé continu. */
    private fun ValhallaTrip.toRoute(): Route? {
        if (legs.isEmpty()) return null
        val points = mutableListOf<GeoPoint>()
        val maneuvers = mutableListOf<Maneuver>()
        legs.forEach { leg ->
            val legPoints = Polyline.decode(leg.shape)
            if (legPoints.isEmpty()) return@forEach
            // Le premier point d'un tronçon est le dernier du précédent : on ne le duplique pas.
            val offset = if (points.isEmpty()) 0 else points.size - 1
            val newPoints = if (points.isEmpty()) legPoints else legPoints.drop(1)
            points += newPoints
            maneuvers += leg.maneuvers.map { it.toManeuver(legPoints.size, offset) }
        }
        if (points.size < 2) return null
        return Route(
            geometry = RouteGeometry(points),
            maneuvers = maneuvers,
            distanceMeters = summary.length * METERS_PER_KM,
            durationSeconds = summary.time,
            hasTolls = summary.hasToll,
            hasHighways = summary.hasHighway,
            hasFerries = summary.hasFerry,
            encodedShape = Polyline.encode(points),
        )
    }

    private fun ValhallaManeuver.toManeuver(pointCount: Int, offset: Int = 0) = Maneuver(
        type = maneuverType(type),
        instruction = StreetNames.clean(instruction, streetNames).orEmpty(),
        verbalAlert = StreetNames.clean(verbalAlert, streetNames),
        verbalPre = StreetNames.clean(verbalPre, streetNames),
        streetName = StreetNames.preferred(streetNames),
        lengthMeters = length * METERS_PER_KM,
        durationSeconds = time,
        beginShapeIndex = offset + beginShapeIndex.coerceIn(0, pointCount - 1),
        roundaboutExit = roundaboutExitCount,
        arrivalSide = when (type) {
            DESTINATION_RIGHT -> Side.RIGHT
            DESTINATION_LEFT -> Side.LEFT
            else -> null
        },
        exitNumber = sign?.exitNumbers?.firstOrNull()?.text?.takeIf { it.isNotBlank() },
        exitToward = sign?.let { (it.branch + it.toward).map { e -> e.text.trim() } }
            .orEmpty().filter { it.isNotBlank() }.distinct().take(MAX_SIGN_DIRECTIONS),
    )

    companion object {
        private const val AVOID = 0.0
        private const val NEUTRAL = 0.5
        private const val HEADING_TOLERANCE = 45
        private const val METERS_PER_KM = 1000.0
        private const val MAX_SIGN_DIRECTIONS = 3
        private const val DESTINATION_RIGHT = 5
        private const val DESTINATION_LEFT = 6
        private val VALID_SPEED_LIMITS = 5..150
        private val VALID_LANE_COUNTS = 1..8

        /** Codes d'erreur Valhalla « pas d'itinéraire possible » (442 : aucun chemin, 171 : point hors réseau). */
        private val NO_ROUTE_ERRORS = setOf(442, 171, 170)
        private val JSON_MEDIA_TYPE = "application/json".toMediaType()

        internal val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            coerceInputValues = true
            // Indispensable : sans cela, les champs à valeur par défaut (costing = "auto", units…)
            // ne sont pas envoyés et Valhalla refuse la demande.
            encodeDefaults = true
        }

        private const val LANE_MATCH_METERS = 40.0

        fun laneDirection(indication: String): LaneDirection? = when (indication.lowercase()) {
            "sharp left" -> LaneDirection.SHARP_LEFT
            "left" -> LaneDirection.LEFT
            "slight left" -> LaneDirection.SLIGHT_LEFT
            "straight" -> LaneDirection.STRAIGHT
            "slight right" -> LaneDirection.SLIGHT_RIGHT
            "right" -> LaneDirection.RIGHT
            "sharp right" -> LaneDirection.SHARP_RIGHT
            "uturn" -> LaneDirection.UTURN
            else -> null
        }

        /** Correspondance avec l'énumération des manœuvres Valhalla. */
        @Suppress("CyclomaticComplexMethod", "MagicNumber")
        fun maneuverType(valhallaType: Int): ManeuverType = when (valhallaType) {
            1, 2, 3 -> ManeuverType.DEPART
            4, 5, 6 -> ManeuverType.DESTINATION
            9 -> ManeuverType.SLIGHT_RIGHT
            10 -> ManeuverType.RIGHT
            11 -> ManeuverType.SHARP_RIGHT
            12, 13 -> ManeuverType.UTURN
            14 -> ManeuverType.SHARP_LEFT
            15 -> ManeuverType.LEFT
            16 -> ManeuverType.SLIGHT_LEFT
            18, 20, 23 -> ManeuverType.EXIT_RIGHT
            19, 21, 24 -> ManeuverType.EXIT_LEFT
            25, 37, 38 -> ManeuverType.MERGE
            26, 27 -> ManeuverType.ROUNDABOUT
            28, 29 -> ManeuverType.FERRY
            else -> ManeuverType.STRAIGHT
        }
    }
}
