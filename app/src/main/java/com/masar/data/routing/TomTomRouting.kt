package com.masar.data.routing

import com.masar.core.common.Outcome
import com.masar.core.geo.GeoMath
import com.masar.core.geo.GeoPoint
import com.masar.core.geo.Polyline
import com.masar.core.geo.RouteGeometry
import com.masar.core.network.execute
import java.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Itinéraires TomTom (Routing API v1, docs.tomtom.com) avec la clé personnelle de l'utilisateur : cartes
 * commerciales mises à jour en continu, trafic en direct dans les temps de trajet, limitations de vitesse légales
 * (sections « speedLimit »). Toute erreur renvoie null : Masar repasse alors sur Valhalla (OpenStreetMap).
 */
class TomTomRouting(
    private val client: OkHttpClient,
    private val key: () -> String?,
    private val language: () -> String,
    private val baseUrl: HttpUrl = "https://api.tomtom.com/routing/1/calculateRoute/".toHttpUrl(),
) {
    val available: Boolean get() = !key().isNullOrBlank()

    /** Itinéraires en voiture (le premier est le plus rapide avec le trafic actuel) ; null si indisponible. */
    @Suppress("LongParameterList")
    suspend fun routes(
        from: GeoPoint,
        to: GeoPoint,
        options: RouteOptions,
        headingDegrees: Double?,
        alternatives: Int,
        via: List<GeoPoint>,
    ): List<Route>? {
        val apiKey = key()?.takeIf { it.isNotBlank() } ?: return null
        val locations = (listOf(from) + via + to).joinToString(":") { "${it.latitude},${it.longitude}" }
        val url = baseUrl.newBuilder()
            .addPathSegment(locations)
            .addPathSegment("json")
            .addQueryParameter("key", apiKey)
            .commonParameters()
            .addQueryParameter("routeType", "fastest")
            .addQueryParameter("instructionsType", "text")
            .addQueryParameter("language", language())
            .apply {
                if (via.isEmpty() && alternatives > 0) addQueryParameter("maxAlternatives", alternatives.toString())
                headingDegrees?.let { addQueryParameter("vehicleHeading", it.toInt().mod(FULL_CIRCLE).toString()) }
                if (options.avoidTolls) addQueryParameter("avoid", "tollRoads")
                if (options.avoidHighways) addQueryParameter("avoid", "motorways")
                if (options.avoidFerries) addQueryParameter("avoid", "ferries")
                SECTIONS.forEach { addQueryParameter("sectionType", it) }
            }
            .build()
        val body = fetch(Request.Builder().url(url).build()) ?: return null
        return safely { parseRoutes(body) }?.takeIf { it.isNotEmpty() }
    }

    /**
     * Reconstruit le tracé [points] chez TomTom : temps de trajet actuel (trafic en direct) et limitations
     * légales, rapportées aux index de [points]. Null si indisponible.
     */
    suspend fun follow(points: List<GeoPoint>): Followed? {
        val apiKey = key()?.takeIf { it.isNotBlank() } ?: return null
        if (points.size < 2) return null
        val sent = thin(points)
        val url = baseUrl.newBuilder()
            .addPathSegment(listOf(sent.first(), sent.last()).joinToString(":") { "${it.latitude},${it.longitude}" })
            .addPathSegment("json")
            .addQueryParameter("key", apiKey)
            .commonParameters()
            .addQueryParameter("sectionType", "speedLimit")
            .build()
        val payload = buildJsonObject {
            put(
                "supportingPoints",
                buildJsonArray {
                    sent.forEach { p ->
                        add(
                            buildJsonObject {
                                put("latitude", p.latitude)
                                put("longitude", p.longitude)
                            },
                        )
                    }
                },
            )
        }.toString()
        val body = fetch(Request.Builder().url(url).post(payload.toRequestBody(JSON_MEDIA_TYPE)).build()) ?: return null
        return safely { parseFollowed(body, points) }
    }

    data class Followed(val travelSeconds: Double, val speedLimits: List<SpeedLimitSpan>)

    private fun HttpUrl.Builder.commonParameters() = addQueryParameter("traffic", "true")
        .addQueryParameter("travelMode", "car")
        .addQueryParameter("routeRepresentation", "polyline")

    private suspend fun fetch(request: Request): String? = try {
        val response = client.execute(request)
        if (response.isSuccessful) response.body else null
    } catch (ignored: IOException) {
        null
    }

    private inline fun <T> safely(block: () -> T): T? = try {
        block()
    } catch (ignored: SerializationException) {
        null
    } catch (ignored: IllegalArgumentException) {
        null
    } catch (ignored: IllegalStateException) {
        null
    } catch (ignored: IndexOutOfBoundsException) {
        null
    }

    companion object {
        private const val FULL_CIRCLE = 360
        private const val MAX_SUPPORTING_POINTS = 1_500
        private const val MIN_SECTION_SPEED = 5
        private const val MAX_SECTION_SPEED = 150
        private const val MATCH_WINDOW = 400
        private val JSON_MEDIA_TYPE = "application/json".toMediaType()
        private val SECTIONS = listOf("speedLimit", "tunnel", "toll", "motorway", "ferry")
        private val json = Json { ignoreUnknownKeys = true }

        /** Garde au plus 1 500 points (premier et dernier compris) : assez pour suivre le tracé. */
        internal fun thin(points: List<GeoPoint>): List<GeoPoint> {
            if (points.size <= MAX_SUPPORTING_POINTS) return points
            val step = (points.size + MAX_SUPPORTING_POINTS - 1) / MAX_SUPPORTING_POINTS
            return points.filterIndexed { i, _ -> i % step == 0 } + points.last()
        }

        internal fun parseRoutes(body: String): List<Route> =
            json.parseToJsonElement(body).jsonObject.array("routes").mapNotNull { (it as? JsonObject)?.toRoute() }

        internal fun parseFollowed(body: String, points: List<GeoPoint>): Followed? {
            val route = json.parseToJsonElement(body).jsonObject.array("routes").firstOrNull() as? JsonObject
                ?: return null
            val seconds = route.obj("summary")?.number("travelTimeInSeconds") ?: return null
            val theirs = route.points().first
            val toOurs = matchIndices(theirs, points)
            val limits = route.limits(toOurs)
            return Followed(seconds, limits)
        }

        /** Pour chaque point TomTom, l'index du plus proche de notre tracé (en avançant le long de celui-ci). */
        internal fun matchIndices(theirs: List<GeoPoint>, ours: List<GeoPoint>): List<Int> {
            var cursor = 0
            return theirs.map { point ->
                val end = (cursor + MATCH_WINDOW).coerceAtMost(ours.size)
                var best = cursor
                var bestDistance = Double.MAX_VALUE
                for (i in cursor until end) {
                    val d = GeoMath.distanceMeters(ours[i], point)
                    if (d < bestDistance) {
                        bestDistance = d
                        best = i
                    }
                }
                cursor = best
                best
            }
        }

        private fun JsonObject.toRoute(): Route? {
            val (raw, toClean) = points()
            val points = raw.filterIndexed { i, p -> i == 0 || p != raw[i - 1] }
            val summary = obj("summary")
            val length = summary?.number("lengthInMeters")
            val time = summary?.number("travelTimeInSeconds")
            if (points.size < 2 || length == null || time == null) return null
            val instructions = obj("guidance")?.array("instructions").orEmpty().mapNotNull { it as? JsonObject }
            val maneuvers = instructions.mapIndexedNotNull { i, instruction ->
                toClean.getOrNull(instruction.int("pointIndex") ?: -1)
                    ?.let { instruction.toManeuver(instructions.getOrNull(i + 1), it) }
            }
            return Route(
                geometry = RouteGeometry(points),
                maneuvers = maneuvers,
                distanceMeters = length,
                durationSeconds = time,
                hasTolls = spans(toClean, "TOLL_ROAD").isNotEmpty() || spans(toClean, "TOLL").isNotEmpty(),
                hasHighways = spans(toClean, "MOTORWAY").isNotEmpty(),
                hasFerries = spans(toClean, "FERRY").isNotEmpty(),
                encodedShape = Polyline.encode(points),
                speedLimits = limits(toClean),
                tunnels = spans(toClean, "TUNNEL"),
                fromTomTom = true,
            )
        }

        /** Portions d'un type, ramenées aux index de notre tracé par [toOurs]. */
        private fun JsonObject.spans(toOurs: List<Int>, type: String): List<ShapeSpan> =
            sections(type).mapNotNull { it.span(toOurs) }

        private fun JsonObject.limits(toOurs: List<Int>): List<SpeedLimitSpan> = sections("SPEED_LIMIT").mapNotNull {
            val kmh = it.speedLimit() ?: return@mapNotNull null
            it.span(toOurs)?.let { span -> SpeedLimitSpan(span.beginIndex, span.endIndex, kmh) }
        }

        /** Portion couverte par une section, ou null si ses index sont absents ou incohérents. */
        private fun JsonObject.span(toOurs: List<Int>): ShapeSpan? {
            val begin = toOurs.getOrNull(int("startPointIndex") ?: -1) ?: return null
            val end = toOurs.getOrNull(int("endPointIndex") ?: -1) ?: return null
            return if (end > begin) ShapeSpan(begin, end) else null
        }

        /** Points de tous les tronçons bout à bout, et pour chacun son index une fois les doublons retirés. */
        private fun JsonObject.points(): Pair<List<GeoPoint>, List<Int>> {
            val raw = array("legs").flatMap { leg ->
                (leg as? JsonObject)?.array("points").orEmpty().mapNotNull { p ->
                    val o = p as? JsonObject ?: return@mapNotNull null
                    val lat = o.number("latitude") ?: return@mapNotNull null
                    val lon = o.number("longitude") ?: return@mapNotNull null
                    runCatching { GeoPoint(lat, lon) }.getOrNull()
                }
            }
            val toClean = ArrayList<Int>(raw.size)
            var clean = -1
            raw.forEachIndexed { i, p ->
                if (i == 0 || p != raw[i - 1]) clean++
                toClean += clean
            }
            return raw to toClean
        }

        private fun JsonObject.toManeuver(next: JsonObject?, shapeIndex: Int): Maneuver {
            val code = string("maneuver").orEmpty()
            val message = string("message").orEmpty().trim().removeSuffix(".")
            val offset = number("routeOffsetInMeters") ?: 0.0
            val time = number("travelTimeInSeconds") ?: 0.0
            val street = string("street") ?: (array("roadNumbers").firstOrNull() as? JsonPrimitive)?.contentOrNull
            return Maneuver(
                type = maneuverType(code),
                instruction = message,
                verbalAlert = message.ifBlank { null },
                verbalPre = message.ifBlank { null },
                streetName = street?.ifBlank { null },
                lengthMeters = ((next?.number("routeOffsetInMeters") ?: offset) - offset).coerceAtLeast(0.0),
                durationSeconds = ((next?.number("travelTimeInSeconds") ?: time) - time).coerceAtLeast(0.0),
                beginShapeIndex = shapeIndex,
                roundaboutExit = int("roundaboutExitNumber"),
                exitNumber = string("exitNumber")?.ifBlank { null },
                exitToward = listOfNotNull(string("signpostText")?.ifBlank { null }),
                arrivalSide = when (code) {
                    "ARRIVE_LEFT", "WAYPOINT_LEFT" -> Side.LEFT
                    "ARRIVE_RIGHT", "WAYPOINT_RIGHT" -> Side.RIGHT
                    else -> null
                },
            )
        }

        @Suppress("CyclomaticComplexMethod") // Simple table de correspondance.
        internal fun maneuverType(code: String): ManeuverType = when (code) {
            "DEPART" -> ManeuverType.DEPART
            "ARRIVE", "ARRIVE_LEFT", "ARRIVE_RIGHT", "WAYPOINT_LEFT", "WAYPOINT_RIGHT", "WAYPOINT_REACHED" ->
                ManeuverType.DESTINATION
            "KEEP_RIGHT", "BEAR_RIGHT" -> ManeuverType.SLIGHT_RIGHT
            "TURN_RIGHT" -> ManeuverType.RIGHT
            "SHARP_RIGHT" -> ManeuverType.SHARP_RIGHT
            "KEEP_LEFT", "BEAR_LEFT" -> ManeuverType.SLIGHT_LEFT
            "TURN_LEFT" -> ManeuverType.LEFT
            "SHARP_LEFT" -> ManeuverType.SHARP_LEFT
            "MAKE_UTURN", "TRY_MAKE_UTURN" -> ManeuverType.UTURN
            "ENTER_MOTORWAY", "ENTER_FREEWAY", "ENTER_HIGHWAY", "ENTRANCE_RAMP" -> ManeuverType.MERGE
            "TAKE_EXIT", "MOTORWAY_EXIT_RIGHT" -> ManeuverType.EXIT_RIGHT
            "MOTORWAY_EXIT_LEFT" -> ManeuverType.EXIT_LEFT
            "TAKE_FERRY" -> ManeuverType.FERRY
            "ROUNDABOUT_CROSS", "ROUNDABOUT_RIGHT", "ROUNDABOUT_LEFT", "ROUNDABOUT_BACK" -> ManeuverType.ROUNDABOUT
            else -> ManeuverType.STRAIGHT
        }

        private fun JsonObject.sections(type: String): List<JsonObject> = array("sections")
            .mapNotNull { it as? JsonObject }
            .filter { it.string("sectionType").equals(type, ignoreCase = true) }

        private fun JsonObject.speedLimit(): Int? =
            (number("maxSpeedLimitInKmh") ?: obj("speedLimit")?.number("value"))?.toInt()
                ?.takeIf { it in MIN_SECTION_SPEED..MAX_SECTION_SPEED }

        private fun JsonObject.array(name: String): JsonArray = (get(name) as? JsonArray) ?: JsonArray(emptyList())
        private fun JsonObject.obj(name: String): JsonObject? = get(name) as? JsonObject
        private fun JsonObject.string(name: String): String? = (get(name) as? JsonPrimitive)?.contentOrNull
        private fun JsonObject.number(name: String): Double? = (get(name) as? JsonPrimitive)?.doubleOrNull
        private fun JsonObject.int(name: String): Int? = (get(name) as? JsonPrimitive)?.intOrNull
    }
}

/**
 * Choisit le moteur d'itinéraire : TomTom quand l'utilisateur a une clé et l'a permis (voiture, sans zone à
 * contourner), Valhalla sinon ou en cas d'échec. Les limitations combinent TomTom, puis OpenStreetMap.
 */
class HybridRoutingRepository(
    private val valhalla: RoutingRepository,
    private val tomTom: TomTomRouting,
    private val tomTomEnabled: () -> Boolean,
) : RoutingRepository {

    private val useTomTom get() = tomTomEnabled() && tomTom.available

    override suspend fun routes(
        from: GeoPoint,
        to: GeoPoint,
        options: RouteOptions,
        headingDegrees: Double?,
        alternatives: Int,
        via: List<GeoPoint>,
    ): Outcome<List<Route>> {
        if (useTomTom && options.mode == TravelMode.CAR && options.excludeZones.isEmpty()) {
            tomTom.routes(from, to, options, headingDegrees, alternatives, via)?.let { return Outcome.Success(it) }
        }
        return valhalla.routes(from, to, options, headingDegrees, alternatives, via)
    }

    override suspend fun roadAttributes(route: Route): RoadAttributes {
        val osm = valhalla.roadAttributes(route)
        val segments = route.geometry.points.size - 1
        val tomTomLimits = when {
            route.fromTomTom -> route.speedLimits
            useTomTom -> tomTom.follow(route.geometry.points)?.speedLimits.orEmpty()
            else -> emptyList()
        }
        return osm.copy(
            speedLimits = SpeedLimitMerge.merge(segments, tomTomLimits, osm.speedLimits),
            tunnels = (osm.tunnels + if (route.fromTomTom) route.tunnels else emptyList()).sortedBy { it.beginIndex },
        )
    }

    override suspend fun laneGuidance(route: Route, options: RouteOptions, via: List<GeoPoint>): Map<Int, List<Lane>> =
        // Les voies Valhalla viennent de son propre calcul : elles ne correspondraient pas au tracé TomTom.
        if (route.fromTomTom) emptyMap() else valhalla.laneGuidance(route, options, via)

    override suspend fun liveDurationSeconds(route: Route, fromShapeIndex: Int): Double? {
        if (!useTomTom) return null
        val rest = route.geometry.points.drop(fromShapeIndex.coerceIn(0, route.geometry.points.size - 2))
        return tomTom.follow(rest)?.travelSeconds
    }
}
