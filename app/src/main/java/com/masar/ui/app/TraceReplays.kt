package com.masar.ui.app

import com.masar.core.common.Outcome
import com.masar.core.geo.GeoPoint
import com.masar.data.location.GpsTrace
import com.masar.data.location.GpsTraceRecorder
import com.masar.data.location.TracePoint
import com.masar.data.routing.Route
import com.masar.data.routing.RouteOptions
import com.masar.data.routing.RoutingRepository
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Un trajet enregistré sur le téléphone, tel que listé dans les outils de test. */
data class TraceSummary(val name: String, val endedEpochMs: Long, val seconds: Long, val meters: Double)

/** Trajet prêt à rejouer : positions enregistrées et itinéraire du premier au dernier point. */
class PreparedReplay(val points: List<TracePoint>, val route: Route) {
    val end: GeoPoint get() = points.last().let { GeoPoint(it.latitude, it.longitude) }
}

/**
 * Rejeu des trajets enregistrés (Réglages › Outils de test) : tout reste sur le téléphone, seuls le départ et
 * l'arrivée servent à calculer l'itinéraire, comme pour n'importe quel trajet.
 */
class TraceReplays(
    private val recorder: GpsTraceRecorder,
    private val routing: RoutingRepository,
    private val io: CoroutineDispatcher,
) {
    suspend fun list(): List<TraceSummary> = withContext(io) {
        recorder.all().mapNotNull { file ->
            val points = read(file) ?: return@mapNotNull null
            val (seconds, meters) = GpsTrace.summary(points)
            TraceSummary(file.name, file.lastModified(), seconds, meters).takeIf { seconds >= MIN_SECONDS }
        }
    }

    suspend fun prepare(name: String, options: RouteOptions): PreparedReplay? {
        val points = withContext(io) {
            recorder.all().firstOrNull { it.name == name }?.let(::read)?.let(GpsTrace::usable)
        }?.takeIf { it.size >= 2 } ?: return null
        val start = points.first().let { GeoPoint(it.latitude, it.longitude) }
        val end = points.last().let { GeoPoint(it.latitude, it.longitude) }
        val route = (routing.routes(start, end, options, alternatives = 0) as? Outcome.Success)?.value?.firstOrNull()
        return route?.let { PreparedReplay(points, it) }
    }

    private fun read(file: java.io.File): List<TracePoint>? = try {
        GpsTrace.parse(file.readText())
    } catch (ignored: IOException) {
        null
    }

    private companion object {
        const val MIN_SECONDS = 60L
    }
}
