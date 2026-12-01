package com.masar.ui.app

import com.masar.core.common.Outcome
import com.masar.core.geo.GeoMath
import com.masar.data.places.NextPrayerFilter
import com.masar.data.places.PlaceRanking
import com.masar.data.places.PlacesRepository
import com.masar.data.places.PoiCategory
import com.masar.data.places.RankedPoi
import com.masar.data.prayer.NextPrayer
import com.masar.navigation.NavigationState
import com.masar.navigation.remainingSeconds
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZonedDateTime

/**
 * Proposition faite pendant le guidage. Deux cas :
 * - la prière tombe avant l'arrivée : mosquée devant, sur le trajet (« Asr à 16:40 · à 3 min du trajet ») ;
 * - j'arrive avant la prière ([afterArrival]) : mosquée près de la destination, à faire avant ou après.
 */
data class PrayerStopSuggestion(
    val prayer: NextPrayer,
    val mosque: RankedPoi,
    val afterArrival: Boolean = false,
    /** Heure d'arrivée prévue à la destination (cas [afterArrival]). */
    val arrival: ZonedDateTime? = null,
)

/** Réponse à la proposition : non, la mosquée d'abord, ou après la destination. */
enum class PrayerAnswer { NO, FIRST, AFTER_ARRIVAL }

/**
 * Rappel de prière en route (FEATURES O5) : quand la prochaine prière approche (30 min au plus), cherche une
 * mosquée devant, atteignable avant l'heure et à 6 min de détour au plus. Une seule proposition par prière.
 */
class PrayerStopAdvisor(private val places: PlacesRepository) {

    private var handled: ZonedDateTime? = null

    fun reset() {
        handled = null
    }

    suspend fun check(active: NavigationState.Active, next: NextPrayer?, now: ZonedDateTime): PrayerStopSuggestion? {
        val prayer = next?.takeIf { isDue(it, now) } ?: return null
        handled = prayer.time
        val along = active.progress?.distanceAlongMeters ?: return null
        val arrival = now.plusSeconds(active.remainingSeconds().toLong())
        // J'arrive avant la prière (avec 5 min de marge) : la mosquée la plus proche de ma destination.
        if (!arrival.plus(ARRIVAL_MARGIN).isAfter(prayer.time)) {
            return nearDestination(active)?.let { PrayerStopSuggestion(prayer, it, afterArrival = true, arrival) }
        }
        return findMosque(active, along, prayer)?.let { PrayerStopSuggestion(prayer, it) }
    }

    private suspend fun nearDestination(active: NavigationState.Active): RankedPoi? {
        val destination = active.destination.location
        val found = (places.alongLine(PoiCategory.MOSQUE, listOf(destination), NEAR_DESTINATION_M) as? Outcome.Success)
            ?.value ?: return null
        return found
            .map { RankedPoi(it, distanceMeters = GeoMath.distanceMeters(destination, it.location)) }
            .filter { it.distanceMeters <= NEAR_DESTINATION_M }
            .minByOrNull { it.distanceMeters }
    }

    private fun isDue(prayer: NextPrayer, now: ZonedDateTime): Boolean {
        val remaining = Duration.between(now, prayer.time)
        return handled != prayer.time && remaining <= WINDOW && remaining >= MIN_REMAINING
    }

    private suspend fun findMosque(active: NavigationState.Active, along: Double, prayer: NextPrayer): RankedPoi? {
        val geometry = active.route.geometry
        val line = geometry.sample(along, (along + LOOKAHEAD_M).coerceAtMost(geometry.lengthMeters), STEP_M)
        val found = (places.alongLine(PoiCategory.MOSQUE, line, RADIUS_M) as? Outcome.Success)?.value ?: return null
        val localNow = LocalDateTime.now()
        val ranked = PlaceRanking.alongRoute(found, geometry, along, localNow)
            .filter { (it.detourSeconds ?: Double.MAX_VALUE) <= MAX_DETOUR_S }
        return NextPrayerFilter.reachableBefore(ranked, prayer, localNow).firstOrNull()
    }

    private companion object {
        val WINDOW: Duration = Duration.ofMinutes(30)
        val MIN_REMAINING: Duration = Duration.ofMinutes(3)
        const val LOOKAHEAD_M = 30_000.0
        const val STEP_M = 1_500.0
        const val RADIUS_M = 1_500
        const val MAX_DETOUR_S = 360.0
        const val NEAR_DESTINATION_M = 1_500
        val ARRIVAL_MARGIN: Duration = Duration.ofMinutes(5)
    }
}
