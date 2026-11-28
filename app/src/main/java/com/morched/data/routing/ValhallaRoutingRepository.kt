package com.morched.data.routing

import com.morched.core.common.AppError
import com.morched.core.common.Outcome
import com.morched.core.geo.GeoPoint
import com.morched.core.geo.Polyline
import com.morched.core.geo.RouteGeometry
import com.morched.core.network.execute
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
    ): Outcome<List<Route>> {
        val request = ValhallaRouteRequest(
            locations = listOf(
                ValhallaLocation(
                    lat = from.latitude,
                    lon = from.longitude,
                    heading = headingDegrees?.toInt(),
                    headingTolerance = headingDegrees?.let { HEADING_TOLERANCE },
                ),
                ValhallaLocation(lat = to.latitude, lon = to.longitude),
            ),
            costingOptions = mapOf(
                "auto" to ValhallaAutoOptions(
                    useTolls = if (options.avoidTolls) AVOID else NEUTRAL,
                    useHighways = if (options.avoidHighways) AVOID else NEUTRAL,
                    useFerry = if (options.avoidFerries) AVOID else NEUTRAL,
                ),
            ),
            alternates = alternatives,
            language = language(),
        )
        return try {
            val response = post("route", json.encodeToString(ValhallaRouteRequest.serializer(), request))
            val body = json.decodeFromString(ValhallaRouteResponse.serializer(), response.body)
            when {
                response.isSuccessful -> parseRoutes(body)
                body.errorCode in NO_ROUTE_ERRORS -> Outcome.Failure(AppError.NoRoute)
                else -> Outcome.Failure(AppError.Network)
            }
        } catch (ignored: IOException) {
            Outcome.Failure(AppError.Network)
        } catch (ignored: SerializationException) {
            Outcome.Failure(AppError.InvalidData)
        } catch (ignored: IllegalArgumentException) {
            Outcome.Failure(AppError.InvalidData)
        }
    }

    override suspend fun speedLimits(route: Route): List<SpeedLimitSpan> = try {
        val response = post(
            "trace_attributes",
            json.encodeToString(ValhallaTraceRequest.serializer(), ValhallaTraceRequest(route.encodedShape)),
        )
        if (response.isSuccessful) {
            parseSpeedLimits(json.decodeFromString(ValhallaTraceResponse.serializer(), response.body))
        } else {
            emptyList()
        }
    } catch (ignored: IOException) {
        emptyList()
    } catch (ignored: SerializationException) {
        emptyList()
    } catch (ignored: IllegalArgumentException) {
        emptyList()
    }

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

    internal fun parseSpeedLimits(response: ValhallaTraceResponse): List<SpeedLimitSpan> =
        response.edges.mapNotNull { edge ->
            val begin = edge.beginShapeIndex ?: return@mapNotNull null
            val end = edge.endShapeIndex ?: return@mapNotNull null
            val kmh = (edge.speedLimit as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
            if (kmh in VALID_SPEED_LIMITS) SpeedLimitSpan(begin, end, kmh) else null
        }

    private fun ValhallaTrip.toRoute(): Route? {
        // Itinéraire sans étape intermédiaire : une seule « leg ».
        val leg = legs.firstOrNull() ?: return null
        val points = Polyline.decode(leg.shape)
        if (points.size < 2) return null
        return Route(
            geometry = RouteGeometry(points),
            maneuvers = leg.maneuvers.map { it.toManeuver(points.size) },
            distanceMeters = summary.length * METERS_PER_KM,
            durationSeconds = summary.time,
            hasTolls = summary.hasToll,
            hasHighways = summary.hasHighway,
            hasFerries = summary.hasFerry,
            encodedShape = leg.shape,
        )
    }

    private fun ValhallaManeuver.toManeuver(pointCount: Int) = Maneuver(
        type = maneuverType(type),
        instruction = instruction,
        verbalAlert = verbalAlert,
        verbalPre = verbalPre,
        streetName = streetNames.firstOrNull(),
        lengthMeters = length * METERS_PER_KM,
        durationSeconds = time,
        beginShapeIndex = beginShapeIndex.coerceIn(0, pointCount - 1),
        roundaboutExit = roundaboutExitCount,
    )

    companion object {
        private const val AVOID = 0.0
        private const val NEUTRAL = 0.5
        private const val HEADING_TOLERANCE = 45
        private const val METERS_PER_KM = 1000.0
        private val VALID_SPEED_LIMITS = 5..150

        /** Codes d'erreur Valhalla « pas d'itinéraire possible » (442 : aucun chemin, 171 : point hors réseau). */
        private val NO_ROUTE_ERRORS = setOf(442, 171, 170)
        private val JSON_MEDIA_TYPE = "application/json".toMediaType()

        internal val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            coerceInputValues = true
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
