package com.masar.data.traffic

import com.masar.core.geo.GeoPoint
import com.masar.core.geo.RouteGeometry
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** Sources interrogées pour un trajet, et ce qu'elles ont donné. */
data class TrafficReport(val incidents: List<RouteIncident>, val source: IncidentSource?)

/**
 * Circulation sur l'itinéraire (FEATURES I1–I3) : TomTom quand une clé est enregistrée (trafic en direct,
 * retards, France et Tunisie), sinon — ou si TomTom échoue — Bison Futé (réseau national) et les chantiers de
 * la Ville de Paris, gratuits et sans clé. Ne lève jamais : sans réseau, la liste est simplement vide.
 */
class TrafficRepository(
    client: OkHttpClient,
    private val tomTomKey: () -> String?,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clock: Clock = Clock.systemUTC(),
    private val tomTomBase: HttpUrl = "https://api.tomtom.com/traffic/services/5/incidentDetails".toHttpUrl(),
    private val bisonFuteFeeds: List<HttpUrl> = DEFAULT_BISON_FUTE_FEEDS,
    private val parisWorks: HttpUrl = DEFAULT_PARIS_WORKS,
) {
    private val client = client.newBuilder().callTimeout(CALL_TIMEOUT_S, TimeUnit.SECONDS).build()
    private val mutex = Mutex()
    private var openData: Cached? = null

    private class Cached(val incidents: List<TrafficIncident>, val fetchedAt: Instant)

    suspend fun along(geometry: RouteGeometry, line: List<GeoPoint>): TrafficReport = withContext(io) {
        val now = clock.instant()
        val key = tomTomKey()?.trim().orEmpty()
        val tomTom = if (key.isNotEmpty()) runCatching { fetchTomTom(key, line) }.getOrNull() else null
        val (incidents, source) = if (tomTom != null) {
            tomTom to IncidentSource.TOMTOM
        } else {
            openData(now) to null
        }
        val onRoute = onRoute(incidents.filter { it.isCurrent(now) }, geometry, line)
        TrafficReport(onRoute, source ?: onRoute.firstOrNull()?.incident?.source)
    }

    private fun fetchTomTom(key: String, line: List<GeoPoint>): List<TrafficIncident>? {
        val boxes = TomTomIncidents.boxesAlong(line).take(MAX_TOMTOM_REQUESTS)
        return boxes.flatMap { box ->
            val url = tomTomBase.newBuilder()
                .addQueryParameter("key", key)
                .addQueryParameter("bbox", box.query())
                .addQueryParameter("fields", TomTomIncidents.FIELDS)
                .addQueryParameter("language", if (java.util.Locale.getDefault().language == "en") "en-GB" else "fr-FR")
                .addQueryParameter("timeValidityFilter", "present")
                .build()
            get(url)?.let { runCatching { TomTomIncidents.parse(it) }.getOrNull() } ?: return null
        }.distinctBy { it.id }
    }

    /** Bison Futé et Paris, gardés quelques minutes en mémoire (ils changent peu d'une minute à l'autre). */
    private suspend fun openData(now: Instant): List<TrafficIncident> = mutex.withLock {
        openData?.takeIf { now.epochSecond - it.fetchedAt.epochSecond < OPEN_DATA_TTL_S }?.let { return it.incidents }
        val bisonFute = bisonFuteFeeds.flatMap { url ->
            get(url)?.let { runCatching { BisonFuteParser.parse(it) }.getOrNull() }.orEmpty()
        }
        val paris = get(parisWorks)?.let { runCatching { ParisWorksParser.parse(it) }.getOrNull() }.orEmpty()
        val all = (bisonFute + paris).distinctBy { it.id }
        if (all.isNotEmpty()) openData = Cached(all, now)
        all
    }

    private fun get(url: HttpUrl): String? = try {
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (response.isSuccessful) response.body?.string() else null
        }
    } catch (ignored: IOException) {
        null
    } catch (ignored: SerializationException) {
        null
    }

    companion object {
        private const val CALL_TIMEOUT_S = 25L
        private const val OPEN_DATA_TTL_S = 300L
        private const val MAX_TOMTOM_REQUESTS = 12

        /** Distance maximale entre un événement et le tracé : les points Bison Futé sont parfois sur le bas-côté. */
        private const val MAX_OFF_ROUTE_M = 60.0
        private const val BBOX_MARGIN_DEGREES = 0.002

        private const val BISON_FUTE =
            "https://tipi.bison-fute.gouv.fr/bison-fute-ouvert/publicationsDIR/Evenementiel-DIR/grt"
        val DEFAULT_BISON_FUTE_FEEDS = listOf(
            "$BISON_FUTE/RRN/content.xml".toHttpUrl(),
            "$BISON_FUTE/DIRIF/content.xml".toHttpUrl(),
        )
        val DEFAULT_PARIS_WORKS = (
            "https://opendata.paris.fr/api/explore/v2.1/catalog/datasets/chantiers-perturbants/exports/json" +
                "?select=identifiant,voie,description,date_debut,date_fin,impact_circulation," +
                "impact_circulation_detail,geo_point_2d"
            ).toHttpUrl()

        /** Garde les événements dont un point est à moins de [MAX_OFF_ROUTE_M] du tracé, triés le long du trajet. */
        fun onRoute(
            incidents: List<TrafficIncident>,
            geometry: RouteGeometry,
            line: List<GeoPoint>,
        ): List<RouteIncident> {
            if (line.isEmpty()) return emptyList()
            val minLat = line.minOf { it.latitude } - BBOX_MARGIN_DEGREES
            val maxLat = line.maxOf { it.latitude } + BBOX_MARGIN_DEGREES
            val minLon = line.minOf { it.longitude } - BBOX_MARGIN_DEGREES
            val maxLon = line.maxOf { it.longitude } + BBOX_MARGIN_DEGREES
            return incidents.mapNotNull { incident ->
                incident.points
                    .filter { it.latitude in minLat..maxLat && it.longitude in minLon..maxLon }
                    .map { geometry.project(it) }
                    .filter { it.offRouteMeters <= MAX_OFF_ROUTE_M }
                    .minByOrNull { it.distanceAlongMeters }
                    ?.let { RouteIncident(incident, it.distanceAlongMeters) }
            }.sortedBy { it.alongMeters }
        }
    }
}
