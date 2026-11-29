package com.masar.data.trips

import android.content.Context
import androidx.core.content.edit
import com.masar.core.geo.GeoMath
import com.masar.core.geo.GeoPoint
import com.masar.data.search.Place
import com.masar.data.search.PlaceKind
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Suggestion à l'ouverture (« Travail · 22 min ») : la destination que je prends d'habitude à cette heure-ci,
 * les mêmes jours (semaine ou week-end), d'après le carnet de trajets ; sinon Travail le matin en semaine et
 * Maison en fin de journée. Rien si j'y suis déjà.
 */
object LaunchSuggester {

    private const val HOUR_WINDOW = 1
    private const val MIN_TRIPS = 2
    private const val ALREADY_THERE_M = 500.0
    private const val GRID = 1_000.0 // ~100 m
    private val MORNING = 6..9
    private val EVENING = 16..19

    fun suggest(
        now: ZonedDateTime,
        trips: List<TripRecord>,
        home: Place?,
        work: Place?,
        here: GeoPoint?,
        zone: ZoneId = now.zone,
    ): Place? {
        fun notHere(place: Place?) = place?.takeIf {
            here == null ||
                GeoMath.distanceMeters(here, it.location) > ALREADY_THERE_M
        }
        val weekend = now.dayOfWeek.isWeekend()
        val usual = trips
            .filter { it.lat != null && it.lon != null }
            .filter { trip ->
                val start = trip.start.atZone(zone)
                start.dayOfWeek.isWeekend() == weekend && abs(start.hour - now.hour) <= HOUR_WINDOW
            }
            .groupBy { (kotlin.math.round(it.lat!! * GRID) / GRID) to (kotlin.math.round(it.lon!! * GRID) / GRID) }
            .filterValues { it.size >= MIN_TRIPS }
            .maxByOrNull { it.value.size }
            ?.value?.last()
            ?.let { trip ->
                val point = GeoPoint(trip.lat!!, trip.lon!!)
                listOfNotNull(home, work).firstOrNull { GeoMath.distanceMeters(it.location, point) < ALREADY_THERE_M }
                    ?: Place.of(trip.destination, "", point, PlaceKind.HISTORY)
            }
        notHere(usual)?.let { return it }
        return when {
            !weekend && now.hour in MORNING -> notHere(work)
            now.hour in EVENING -> notHere(home)
            else -> null
        }
    }

    private fun DayOfWeek.isWeekend() = this == DayOfWeek.SATURDAY || this == DayOfWeek.SUNDAY
}

/** Trajet en cours, gardé pour reprendre le guidage si l'appli est fermée en route (appel, redémarrage). */
@Serializable
data class ActiveTrip(
    val destination: Place,
    /** Ancien format (une seule étape), lu pour les trajets enregistrés avant les étapes multiples. */
    val stop: Place? = null,
    val startedEpochMs: Long,
    val stops: List<Place> = emptyList(),
) {
    val allStops: List<Place> get() = stops.ifEmpty { listOfNotNull(stop) }
}

class ActiveTripStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("active_trip", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun save(trip: ActiveTrip) = prefs.edit { putString(KEY, json.encodeToString(ActiveTrip.serializer(), trip)) }

    fun clear() = prefs.edit { remove(KEY) }

    /** Trajet commencé il y a moins de 3 h, sinon rien (on ne reprend pas un vieux trajet). */
    fun recent(nowMs: Long = System.currentTimeMillis()): ActiveTrip? = prefs.getString(KEY, null)
        ?.let { runCatching { json.decodeFromString(ActiveTrip.serializer(), it) }.getOrNull() }
        ?.takeIf { nowMs - it.startedEpochMs < MAX_AGE_MS }

    private companion object {
        const val KEY = "trip"
        const val MAX_AGE_MS = 3 * 60 * 60 * 1_000L
    }
}
