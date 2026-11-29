package com.masar.data.backup

import com.masar.data.prayer.MosqueSchedule
import com.masar.data.search.Place
import com.masar.data.trips.TripRecord
import com.masar.navigation.tunnel.BeaconRecord
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Sauvegarde complète (FEATURES J3) pour changer de téléphone : Maison, Travail, historique, voiture, options
 * d'itinéraire, horaires des mosquées, carnet de trajets, balises des tunnels. Un seul fichier JSON lisible.
 */
@Serializable
data class Backup(
    val version: Int = VERSION,
    val home: Place? = null,
    val work: Place? = null,
    val parkedCar: Place? = null,
    val history: List<Place> = emptyList(),
    val avoidTolls: Boolean = false,
    val avoidHighways: Boolean = false,
    val avoidFerries: Boolean = false,
    val mosques: List<MosqueSchedule> = emptyList(),
    val trips: List<TripRecord> = emptyList(),
    val beacons: List<BeaconRecord> = emptyList(),
    val favorites: List<Place> = emptyList(),
) {
    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        const val VERSION = 2
        private val json = Json {
            ignoreUnknownKeys = true
            prettyPrint = true
            encodeDefaults = true
        }

        /** Lecture d'une sauvegarde ; null si le fichier n'en est pas une. */
        fun decode(text: String): Backup? = try {
            json.decodeFromString(serializer(), text).takeIf { it.version in 1..VERSION }
        } catch (ignored: SerializationException) {
            null
        } catch (ignored: IllegalArgumentException) {
            null
        }
    }
}
