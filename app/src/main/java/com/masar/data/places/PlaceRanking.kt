package com.masar.data.places

import com.masar.core.geo.GeoMath
import com.masar.core.geo.GeoPoint
import com.masar.core.geo.RouteGeometry
import com.masar.data.prayer.NextPrayer
import java.time.LocalDateTime

/** Lieu avec les informations calculées pour l'affichage et le tri. */
data class RankedPoi(
    val poi: Poi,
    /** Distance à vol d'oiseau depuis le point de référence (moi, ou la destination), en mètres. */
    val distanceMeters: Double,
    /** Pour une recherche sur le trajet : distance restant à parcourir avant le lieu. */
    val aheadMeters: Double? = null,
    /** Détour estimé (aller-retour depuis le trajet), en secondes. */
    val detourSeconds: Double? = null,
    /** Ouvert au moment où j'y arriverai ; null si les horaires sont inconnus. */
    val openOnArrival: Boolean? = null,
    /** Mon parking habituel pour cette destination (choisi au moins deux fois). */
    val usual: Boolean = false,
)

enum class ParkingSort { RECOMMENDED, CLOSEST, CHEAPEST }

object PlaceRanking {

    private const val STOP_MIN_AHEAD_M = 500.0
    private const val STOP_MAX_DETOUR_S = 300.0

    /**
     * Étape ajoutée à la voix (« ajoute une station ») : un lieu devant moi (au moins 500 m, le temps de
     * changer de file), ouvert, à moins de 5 min de détour. Le plus proche, ou le moins cher si [price] est donné.
     */
    fun bestStop(ranked: List<RankedPoi>, price: ((Poi) -> Double?)? = null): RankedPoi? {
        val candidates = ranked.filter {
            (it.aheadMeters ?: 0.0) >= STOP_MIN_AHEAD_M &&
                it.openOnArrival != false &&
                (it.detourSeconds ?: 0.0) <= STOP_MAX_DETOUR_S
        }
        val priced = price?.let { p -> candidates.filter { p(it.poi) != null } }.orEmpty()
        return if (price != null && priced.isNotEmpty()) {
            priced.minWith(compareBy<RankedPoi> { price(it.poi) }.thenBy { it.aheadMeters })
        } else {
            candidates.minByOrNull { it.aheadMeters ?: Double.MAX_VALUE }
        }
    }

    private const val DETOUR_SPEED_MPS = 8.3 // ~30 km/h pour quitter et rejoindre le trajet
    private const val ROAD_FACTOR = 1.3 // la route est plus longue que la ligne droite
    private const val MIN_AHEAD_METERS = 100.0
    private const val SECONDS_PER_METER_DRIVING = 1 / 15.0 // ~54 km/h pour estimer l'heure d'arrivée

    /** Trie les lieux autour d'un point par distance. */
    fun around(pois: List<Poi>, reference: GeoPoint, now: LocalDateTime): List<RankedPoi> = pois.map { poi ->
        val distance = GeoMath.distanceMeters(reference, poi.location)
        RankedPoi(
            poi = poi,
            distanceMeters = distance,
            openOnArrival = OpeningHours.isOpen(
                poi.openingHours,
                now.plusSeconds((distance * ROAD_FACTOR * SECONDS_PER_METER_DRIVING).toLong()),
            ),
        )
    }.sortedBy { it.distanceMeters }

    /**
     * Lieux le long du trajet, uniquement devant moi, triés par détour puis par distance sur le trajet (FEATURES O2).
     */
    fun alongRoute(
        pois: List<Poi>,
        route: RouteGeometry,
        currentAlongMeters: Double,
        now: LocalDateTime,
    ): List<RankedPoi> = pois.mapNotNull { poi ->
        val projection = route.project(poi.location)
        val ahead = projection.distanceAlongMeters - currentAlongMeters
        if (ahead < MIN_AHEAD_METERS) return@mapNotNull null
        val detour = 2 * projection.offRouteMeters * ROAD_FACTOR / DETOUR_SPEED_MPS
        val arrival = now.plusSeconds((ahead * SECONDS_PER_METER_DRIVING).toLong())
        RankedPoi(
            poi = poi,
            distanceMeters = ahead,
            aheadMeters = ahead,
            detourSeconds = detour,
            openOnArrival = OpeningHours.isOpen(poi.openingHours, arrival),
        )
    }.sortedWith(compareBy<RankedPoi> { detourBucket(it) }.thenBy { it.aheadMeters })

    private const val DETOUR_BUCKET_SECONDS = 60.0
    private fun detourBucket(poi: RankedPoi): Int = ((poi.detourSeconds ?: 0.0) / DETOUR_BUCKET_SECONDS).toInt()

    /** Heure d'arrivée estimée au lieu (pour la suggestion « avant la prochaine prière »). */
    fun arrivalAt(ranked: RankedPoi, now: LocalDateTime): LocalDateTime = now.plusSeconds(
        (
            ((ranked.aheadMeters ?: ranked.distanceMeters * ROAD_FACTOR) * SECONDS_PER_METER_DRIVING) +
                (ranked.detourSeconds ?: 0.0) / 2
            ).toLong(),
    )

    /**
     * Classement des parkings (FEATURES O1) : temps de marche 50 %, prix 35 %, fermeture 15 %.
     * Les données de prix d'OpenStreetMap se limitent le plus souvent à « gratuit / payant ».
     */
    fun parkings(ranked: List<RankedPoi>, sort: ParkingSort): List<RankedPoi> {
        val usable = ranked.filter { it.openOnArrival != false }
        return when (sort) {
            ParkingSort.CLOSEST -> usable.sortedBy { it.distanceMeters }
            ParkingSort.CHEAPEST -> usable.sortedWith(compareBy({ priceScore(it.poi) }, { it.distanceMeters }))
            ParkingSort.RECOMMENDED -> {
                val maxDistance = usable.maxOfOrNull { it.distanceMeters }?.coerceAtLeast(1.0) ?: 1.0
                usable.sortedBy { r ->
                    WALK_WEIGHT * (r.distanceMeters / maxDistance) +
                        PRICE_WEIGHT * priceScore(r.poi) +
                        OPEN_WEIGHT * (if (r.openOnArrival == null) UNKNOWN_SCORE else 0.0)
                }
            }
        }
    }

    /** Stations (FEATURES N4) : la moins chère pour mon carburant ; sans prix connu, en fin de liste. */
    fun fuel(ranked: List<RankedPoi>, sort: ParkingSort, price: (Poi) -> Double?): List<RankedPoi> = when (sort) {
        ParkingSort.CHEAPEST -> ranked.sortedWith(
            compareBy({
                price(it.poi) ?: Double.MAX_VALUE
            }, { it.distanceMeters }),
        )
        ParkingSort.CLOSEST -> ranked.sortedBy { it.aheadMeters ?: it.distanceMeters }
        // Meilleur rapport : le plein (40 L) plus le temps perdu en détour (0,30 € la minute).
        ParkingSort.RECOMMENDED -> {
            val known = ranked.mapNotNull { price(it.poi) }.sorted()
            if (known.isEmpty()) {
                ranked
            } else {
                val median = known[known.size / 2]
                ranked.sortedBy {
                    (price(it.poi) ?: median) * FULL_TANK_L +
                        (it.detourSeconds ?: 0.0) / SECONDS_PER_MIN * EUROS_PER_DETOUR_MIN
                }
            }
        }
    }

    private const val FULL_TANK_L = 40.0
    private const val SECONDS_PER_MIN = 60.0
    private const val EUROS_PER_DETOUR_MIN = 0.30

    private const val WALK_WEIGHT = 0.5
    private const val PRICE_WEIGHT = 0.35
    private const val OPEN_WEIGHT = 0.15
    private const val UNKNOWN_SCORE = 0.5
    private const val PAID_SCORE = 1.0
    private const val UNKNOWN_PRICE_SCORE = 0.6
    private const val EXPENSIVE_EUROS_PER_HOUR = 6.0

    /** 0 = gratuit, 1 = payant (ou 6 €/h et plus) ; un tarif horaire connu affine le classement. */
    private fun priceScore(poi: Poi): Double {
        poi.hourlyPrice?.let { return (it / EXPENSIVE_EUROS_PER_HOUR).coerceIn(0.0, PAID_SCORE) }
        return when (poi.isFree) {
            true -> 0.0
            false -> PAID_SCORE
            null -> UNKNOWN_PRICE_SCORE
        }
    }
}

/** Ne garde que les lieux atteignables avant la prochaine prière (FEATURES O5). */
object NextPrayerFilter {
    fun reachableBefore(ranked: List<RankedPoi>, prayer: NextPrayer, now: LocalDateTime): List<RankedPoi> {
        val deadline = prayer.time.toLocalDateTime()
        return ranked.filter { !PlaceRanking.arrivalAt(it, now).isAfter(deadline) }
    }
}
