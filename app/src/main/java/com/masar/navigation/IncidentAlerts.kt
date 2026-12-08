package com.masar.navigation

import com.masar.data.traffic.RouteIncident

/**
 * Événements de circulation sur le trajet (FEATURES I2) : le prochain devant moi, le retard cumulé, et les
 * annonces vocales — à 2 km puis à 400 m, une seule fois chacune par événement, même après une mise à jour.
 */
class IncidentAlerts {

    private var incidents: List<RouteIncident> = emptyList()
    private val announced = mutableMapOf<String, Int>()

    fun update(list: List<RouteIncident>) {
        incidents = list
    }

    /** Prochain événement devant [alongMeters] (un événement juste dépassé reste ignoré). */
    fun next(alongMeters: Double): RouteIncident? = incidents.firstOrNull {
        it.alongMeters >
            alongMeters - PASSED_MARGIN_M
    }

    /**
     * Retard total annoncé par TomTom pour les événements encore devant ; aucun dans les 300 derniers mètres
     * ([remainingMeters]), où un bouchon signalé plus loin ne retarde plus l'arrivée.
     */
    fun delayAheadSeconds(alongMeters: Double, remainingMeters: Double = Double.MAX_VALUE): Int =
        if (remainingMeters <= NO_DELAY_NEAR_END_M) {
            0
        } else {
            incidents.filter { it.alongMeters > alongMeters }.sumOf { it.incident.delaySeconds ?: 0 }
        }

    /** Événement à annoncer maintenant, avec sa distance ; null s'il n'y a rien de nouveau à dire. */
    fun toAnnounce(alongMeters: Double): Pair<RouteIncident, Double>? {
        val incident = next(alongMeters) ?: return null
        val distance = incident.alongMeters - alongMeters
        val stage = when {
            distance <= NEAR_M -> 2
            distance <= FAR_M -> 1
            else -> return null
        }
        val done = announced[incident.incident.id] ?: 0
        if (stage <= done) return null
        announced[incident.incident.id] = stage
        return incident to distance.coerceAtLeast(0.0)
    }

    /** Phrase à dire maintenant pour le prochain événement, s'il y a lieu. */
    fun speech(alongMeters: Double, phrases: Phrases): String? = toAnnounce(alongMeters)?.let { (incident, distance) ->
        phrases.incidentAhead(incident.incident.kind, distance, incident.incident.road)
    }

    fun clear() {
        incidents = emptyList()
        announced.clear()
    }

    private companion object {
        const val NO_DELAY_NEAR_END_M = 300.0
        const val FAR_M = 2_000.0
        const val NEAR_M = 400.0
        const val PASSED_MARGIN_M = 50.0
    }
}
