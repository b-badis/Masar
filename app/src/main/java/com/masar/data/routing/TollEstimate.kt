package com.masar.data.routing

import com.masar.core.geo.GeoPoint

/**
 * Estimation du péage (FEATURES E1) : aucune base ouverte ne donne les tarifs exacts par gare. On multiplie la
 * longueur à péage du trajet (OpenStreetMap, via Valhalla) par un tarif moyen pour une voiture (classe 1) ;
 * l'appli l'affiche comme une estimation.
 */
data class TollEstimate(val amount: Double, val currency: String, val tollMeters: Double)

object TollEstimator {
    /** ~0,13 €/km en France (moyenne des réseaux concédés), ~0,025 DT/km sur les autoroutes tunisiennes. */
    private const val FRANCE_EUR_PER_KM = 0.13
    private const val TUNISIA_TND_PER_KM = 0.025
    private const val METERS_PER_KM = 1_000.0
    private const val MIN_TOLL_M = 1_000.0
    private val TN_LAT = 30.0..37.6
    private val TN_LON = 7.5..11.7

    fun estimate(tollMeters: Double, start: GeoPoint): TollEstimate? {
        if (tollMeters < MIN_TOLL_M) return null
        val km = tollMeters / METERS_PER_KM
        return if (start.latitude in TN_LAT && start.longitude in TN_LON) {
            TollEstimate(km * TUNISIA_TND_PER_KM, "TND", tollMeters)
        } else {
            TollEstimate(km * FRANCE_EUR_PER_KM, "EUR", tollMeters)
        }
    }
}
