package com.masar.ui.app

import com.masar.core.common.Outcome
import com.masar.data.places.NextPrayerFilter
import com.masar.data.places.PlaceRanking
import com.masar.data.places.PlacesRepository
import com.masar.data.places.PoiCategory
import com.masar.data.places.RankedPoi
import com.masar.data.prayer.NextPrayer
import com.masar.navigation.NavigationState
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZonedDateTime

/** Proposition faite pendant le guidage : « Asr dans 25 min · mosquée à 3 min du trajet ». */
data class PrayerStopSuggestion(val prayer: NextPrayer, val mosque: RankedPoi)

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
        // Arrivée toute proche : pas de détour, on priera une fois arrivé.
        if (active.progress.remainingSeconds < MIN_TRIP_LEFT_S) return null
        return findMosque(active, along, prayer)?.let { PrayerStopSuggestion(prayer, it) }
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
        const val MIN_TRIP_LEFT_S = 600.0
    }
}
