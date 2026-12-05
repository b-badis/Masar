package com.masar.data.parking

import android.content.Context
import com.masar.core.geo.GeoMath
import com.masar.core.geo.GeoPoint
import com.masar.data.places.Poi
import com.masar.data.places.PoiCategory
import com.masar.data.places.RankedPoi
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Un parking où je me suis garé pour aller à une destination, et combien de fois. */
@Serializable
data class ParkingVisit(
    val destinationLat: Double,
    val destinationLon: Double,
    val parkingLat: Double,
    val parkingLon: Double,
    val name: String?,
    val count: Int,
    val lastEpochMs: Long,
) {
    val destination: GeoPoint get() = GeoPoint(destinationLat, destinationLon)
    val parking: GeoPoint get() = GeoPoint(parkingLat, parkingLon)
}

/**
 * Parking habituel (logique pure, testée) : quand je me gare au moins deux fois au même parking pour la même
 * destination, il m'est proposé en premier la fois suivante (FEATURES O1).
 */
object UsualParkings {
    /** Même destination : à moins de 300 m (une entrée différente du même lieu). */
    const val SAME_DESTINATION_M = 300.0

    /** Même parking : à moins de 80 m (pas tout à fait la même place). */
    const val SAME_PARKING_M = 80.0

    /** Un parking à plus de 1 km de la destination n'est pas « pour » cette destination. */
    const val MAX_WALK_M = 1_000.0
    const val MIN_VISITS = 2
    const val MAX_ENTRIES = 100

    fun record(
        visits: List<ParkingVisit>,
        destination: GeoPoint,
        parking: GeoPoint,
        name: String?,
        nowMs: Long,
    ): List<ParkingVisit> {
        if (GeoMath.distanceMeters(destination, parking) > MAX_WALK_M) return visits
        val index = visits.indexOfFirst {
            GeoMath.distanceMeters(it.destination, destination) <= SAME_DESTINATION_M &&
                GeoMath.distanceMeters(it.parking, parking) <= SAME_PARKING_M
        }
        val updated = if (index >= 0) {
            val old = visits[index]
            visits.toMutableList().apply {
                set(index, old.copy(count = old.count + 1, lastEpochMs = nowMs, name = name ?: old.name))
            }
        } else {
            visits + ParkingVisit(
                destination.latitude,
                destination.longitude,
                parking.latitude,
                parking.longitude,
                name,
                count = 1,
                lastEpochMs = nowMs,
            )
        }
        return updated.sortedByDescending { it.lastEpochMs }.take(MAX_ENTRIES)
    }

    /** Mon parking habituel pour [destination] : le plus souvent choisi (au moins 2 fois), ou null. */
    fun usualFor(visits: List<ParkingVisit>, destination: GeoPoint): ParkingVisit? = visits
        .filter { it.count >= MIN_VISITS && GeoMath.distanceMeters(it.destination, destination) <= SAME_DESTINATION_M }
        .maxWithOrNull(compareBy<ParkingVisit> { it.count }.thenBy { it.lastEpochMs })

    /**
     * Parkings proposés près de [destination], mon parking habituel en tête : celui de la liste s'il y est
     * (avec ses tarifs), sinon ajouté d'après mes visites (proposé même sans réseau).
     */
    fun withUsual(ranked: List<RankedPoi>, usual: ParkingVisit?, destination: GeoPoint): List<RankedPoi> {
        if (usual == null) return ranked
        val known = ranked.firstOrNull { GeoMath.distanceMeters(it.poi.location, usual.parking) <= SAME_PARKING_M }
        val first = known?.copy(usual = true) ?: RankedPoi(
            Poi(USUAL_ID, PoiCategory.PARKING, usual.name, usual.parking, emptyMap()),
            distanceMeters = GeoMath.distanceMeters(destination, usual.parking),
            usual = true,
        )
        return listOf(first) + ranked.filter { it !== known }
    }

    /** Identifiant d'un parking habituel qui n'est pas dans les données de carte. */
    private const val USUAL_ID = -1L
}

/** Parkings habituels, dans un fichier privé de l'appli. Jamais envoyés. */
class UsualParkingStore(context: Context, private val clock: () -> Long = System::currentTimeMillis) {
    private val file = File(context.applicationContext.filesDir, FILE_NAME)
    private val json = Json { ignoreUnknownKeys = true }
    private val _visits = MutableStateFlow<List<ParkingVisit>>(emptyList())
    val visits: StateFlow<List<ParkingVisit>> = _visits.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        _visits.value = runCatching { json.decodeFromString<List<ParkingVisit>>(file.readText()) }
            .getOrDefault(emptyList())
    }

    suspend fun record(destination: GeoPoint, parking: GeoPoint, name: String?) = withContext(Dispatchers.IO) {
        val updated = UsualParkings.record(_visits.value, destination, parking, name, clock())
        _visits.value = updated
        runCatching { file.writeText(json.encodeToString(updated)) }
    }

    fun usualFor(destination: GeoPoint): ParkingVisit? = UsualParkings.usualFor(_visits.value, destination)

    suspend fun clear() = withContext(Dispatchers.IO) {
        _visits.value = emptyList()
        file.delete()
    }

    private companion object {
        const val FILE_NAME = "usual-parkings.json"
    }
}
