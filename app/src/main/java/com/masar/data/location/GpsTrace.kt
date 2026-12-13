package com.masar.data.location

import android.content.Context
import android.location.Location
import java.io.BufferedWriter
import java.io.File
import java.io.IOException
import java.util.Locale

/** Une position brute enregistrée : de quoi rejouer un trajet dans les tests. */
data class TracePoint(
    val timeMs: Long,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float?,
    val speed: Float?,
    val bearing: Float?,
)

/**
 * Format des enregistrements GPS (CSV, une position par ligne) : lecture et écriture, logique pure testée.
 * Colonnes : temps (ms), latitude, longitude, précision (m), vitesse (m/s), cap (°), source.
 */
object GpsTrace {
    const val HEADER = "time_ms,lat,lon,accuracy_m,speed_mps,bearing_deg,provider"
    private const val COLUMNS = 6

    fun line(point: TracePoint, provider: String = ""): String = listOf(
        point.timeMs.toString(),
        String.format(Locale.ROOT, "%.7f", point.latitude),
        String.format(Locale.ROOT, "%.7f", point.longitude),
        point.accuracy?.let { String.format(Locale.ROOT, "%.1f", it) }.orEmpty(),
        point.speed?.let { String.format(Locale.ROOT, "%.2f", it) }.orEmpty(),
        point.bearing?.let { String.format(Locale.ROOT, "%.1f", it) }.orEmpty(),
        provider,
    ).joinToString(",")

    fun parse(text: String): List<TracePoint> = text.lineSequence()
        .filter { it.isNotBlank() && !it.startsWith("time_ms") }
        .mapNotNull { row ->
            val c = row.split(",")
            if (c.size < COLUMNS) return@mapNotNull null
            TracePoint(
                timeMs = c[0].toLongOrNull() ?: return@mapNotNull null,
                latitude = c[1].toDoubleOrNull() ?: return@mapNotNull null,
                longitude = c[2].toDoubleOrNull() ?: return@mapNotNull null,
                accuracy = c[3].toFloatOrNull(),
                speed = c[4].toFloatOrNull(),
                bearing = c[5].toFloatOrNull(),
            )
        }
        .toList()

    /** Positions utilisables pour un rejeu : les plus imprécises (antennes, Wi-Fi lointain) sont écartées. */
    fun usable(points: List<TracePoint>): List<TracePoint> =
        points.filter { (it.accuracy ?: 0f) <= REPLAY_MAX_ACCURACY_M }.sortedBy { it.timeMs }

    /** Durée (s) et distance (m) d'un enregistrement. */
    fun summary(points: List<TracePoint>): Pair<Long, Double> {
        val usable = usable(points)
        if (usable.size < 2) return 0L to 0.0
        val seconds = (usable.last().timeMs - usable.first().timeMs) / MS_PER_SECOND
        val meters = usable.zipWithNext().sumOf { (a, b) ->
            com.masar.core.geo.GeoMath.distanceMeters(
                com.masar.core.geo.GeoPoint(a.latitude, a.longitude),
                com.masar.core.geo.GeoPoint(b.latitude, b.longitude),
            )
        }
        return seconds to meters
    }

    fun of(location: Location) = TracePoint(
        timeMs = location.elapsedRealtimeNanos / NANOS_PER_MS,
        latitude = location.latitude,
        longitude = location.longitude,
        accuracy = location.accuracy.takeIf { location.hasAccuracy() },
        speed = location.speed.takeIf { location.hasSpeed() },
        bearing = location.bearing.takeIf { location.hasBearing() },
    )

    private const val NANOS_PER_MS = 1_000_000L
    private const val MS_PER_SECOND = 1_000L
    private const val REPLAY_MAX_ACCURACY_M = 40f
}

/**
 * Enregistre les positions brutes pendant le guidage (réglage, désactivé par défaut) dans le dossier privé
 * de l'appli. L'utilisateur peut partager le dernier trajet pour signaler un problème de suivi ; rien
 * n'est envoyé automatiquement. Les 5 derniers trajets sont gardés.
 */
class GpsTraceRecorder(context: Context) {
    private val dir = File(context.applicationContext.filesDir, DIR)
    private var writer: BufferedWriter? = null
    private var lines = 0

    @Synchronized
    fun record(location: Location) {
        val out = writer ?: open() ?: return
        try {
            out.write(GpsTrace.line(GpsTrace.of(location), location.provider.orEmpty()))
            out.newLine()
            if (++lines % FLUSH_EVERY == 0) out.flush()
        } catch (ignored: IOException) {
            close()
        }
    }

    @Synchronized
    fun close() {
        runCatching { writer?.close() }
        writer = null
    }

    /** Dernier trajet enregistré (fermé avant d'être partagé). */
    fun latest(): File? {
        close()
        return dir.listFiles { f -> f.name.endsWith(".csv") }?.maxByOrNull { it.lastModified() }
    }

    /** Trajets enregistrés, du plus récent au plus ancien. */
    fun all(): List<File> {
        close()
        return dir.listFiles { f -> f.name.endsWith(".csv") }?.sortedByDescending { it.lastModified() }.orEmpty()
    }

    private fun open(): BufferedWriter? = try {
        dir.mkdirs()
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(KEEP - 1)?.forEach { it.delete() }
        val file = File(dir, "trajet-${System.currentTimeMillis()}.csv")
        file.bufferedWriter().also {
            it.write(GpsTrace.HEADER)
            it.newLine()
            writer = it
            lines = 0
        }
    } catch (ignored: IOException) {
        null
    }

    companion object {
        const val DIR = "traces"
        private const val FLUSH_EVERY = 20
        private const val KEEP = 5
    }
}
