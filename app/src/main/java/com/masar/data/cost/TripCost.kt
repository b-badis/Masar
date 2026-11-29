package com.masar.data.cost

import com.masar.core.geo.GeoPoint
import com.masar.data.fuel.FuelType
import com.masar.data.routing.TollEstimate

/** Énergie de la voiture : carburant liquide (litres) ou électricité (kWh). */
enum class Energy { FUEL, ELECTRIC }

/**
 * Types de voiture proposés dans « Mon véhicule » : ils remplissent la consommation habituelle
 * (moyenne mixte, L/100 km ou kWh/100 km), toujours modifiable ensuite.
 */
enum class VehicleType(val consumption: Double, val fuel: FuelType?, val energy: Energy = Energy.FUEL) {
    CITY_PETROL(5.5, FuelType.SP95),
    SEDAN_PETROL(6.5, FuelType.SP95),
    SEDAN_DIESEL(5.2, FuelType.GAZOLE),
    SUV_PETROL(8.0, FuelType.SP95),
    SUV_DIESEL(6.5, FuelType.GAZOLE),
    VAN_DIESEL(8.5, FuelType.GAZOLE),
    LPG(8.5, FuelType.GPLC),
    HYBRID(4.5, FuelType.SP95),
    ELECTRIC(17.0, null, Energy.ELECTRIC),
}

/** Coût estimé d'un trajet en voiture. [currency] : « EUR » ou « TND ». */
data class TripCost(
    /** Litres (ou kWh pour une électrique). */
    val energyAmount: Double,
    val energy: Energy,
    /** Prix au litre (ou au kWh) utilisé. */
    val unitPrice: Double,
    /** Le prix vient des stations proches (sinon : valeur moyenne par défaut). */
    val localPrice: Boolean,
    val fuelCost: Double,
    val toll: TollEstimate?,
    val currency: String,
    /** Émissions de CO₂ estimées (kg), à la combustion ou à la production de l'électricité. */
    val co2Kg: Double = 0.0,
) {
    val tollCost: Double get() = toll?.amount ?: 0.0
    val total: Double get() = fuelCost + tollCost

    /** Aller-retour et partage entre passagers. */
    fun adjusted(roundTrip: Boolean, people: Int): Double = total * (if (roundTrip) 2 else 1) / people.coerceAtLeast(1)
}

/** Voiture et prix utilisés pour le calcul ([currency] : « EUR » ou « TND »). */
data class CostProfile(
    val vehicle: VehicleType,
    val consumptionPer100: Double,
    val unitPrice: Double,
    val localPrice: Boolean,
    val currency: String,
)

/** Calcul pur (testé) du coût d'un trajet. */
object TripCostEstimator {
    private const val METERS_PER_100KM = 100_000.0
    private const val FAST_KMH = 90.0
    private const val SLOW_KMH = 30.0
    private const val FAST_FACTOR = 1.15
    private const val SLOW_FACTOR = 1.15
    private const val SECONDS_PER_HOUR = 3_600.0
    private const val METERS_PER_KM = 1_000.0

    /**
     * Consommation corrigée selon la vitesse moyenne : plus forte sur autoroute (au-dessus de 90 km/h
     * de moyenne) et dans les embouteillages urbains (sous 30 km/h).
     */
    fun estimate(distanceMeters: Double, durationSeconds: Double, profile: CostProfile, toll: TollEstimate?): TripCost {
        val vehicle = profile.vehicle
        val averageKmh = if (durationSeconds >
            0
        ) {
            distanceMeters / METERS_PER_KM / (durationSeconds / SECONDS_PER_HOUR)
        } else {
            0.0
        }
        val factor = when {
            vehicle.energy == Energy.ELECTRIC && averageKmh > FAST_KMH -> FAST_FACTOR
            vehicle.energy == Energy.ELECTRIC -> 1.0 // en ville, la récupération au freinage compense
            averageKmh > FAST_KMH -> FAST_FACTOR
            averageKmh > 0 && averageKmh < SLOW_KMH -> SLOW_FACTOR
            else -> 1.0
        }
        val amount = distanceMeters / METERS_PER_100KM * profile.consumptionPer100 * factor
        return TripCost(
            amount,
            vehicle.energy,
            profile.unitPrice,
            profile.localPrice,
            amount * profile.unitPrice,
            toll,
            toll?.currency ?: profile.currency,
            amount * Co2.perUnit(vehicle, tunisia = profile.currency == "TND"),
        )
    }
}

/**
 * Facteurs d'émission (ADEME, Base Carbone) : kg de CO₂ par litre brûlé, ou par kWh produit
 * (électricité française très décarbonée, tunisienne surtout au gaz).
 */
object Co2 {
    private const val PETROL = 2.31
    private const val DIESEL = 2.68
    private const val LPG = 1.66
    private const val E85 = 1.6
    private const val ELECTRICITY_FR = 0.05
    private const val ELECTRICITY_TN = 0.47

    fun perUnit(vehicle: VehicleType, tunisia: Boolean): Double = when {
        vehicle.energy == Energy.ELECTRIC -> if (tunisia) ELECTRICITY_TN else ELECTRICITY_FR
        vehicle.fuel == FuelType.GAZOLE -> DIESEL
        vehicle.fuel == FuelType.GPLC -> LPG
        vehicle.fuel == FuelType.E85 -> E85
        else -> PETROL
    }
}

/** Prix de repli quand aucune station proche n'est connue (moyennes indicatives), et prix officiels tunisiens. */
@Suppress("MagicNumber") // Table de prix, documentée ci-dessous.
object DefaultPrices {
    private val TN_LAT = 30.0..37.6
    private val TN_LON = 7.5..11.7

    /** Électricité : recharge surtout à domicile (tarif réglementé moyen). */
    const val ELECTRICITY_EUR_KWH = 0.25
    const val ELECTRICITY_TND_KWH = 0.3

    fun isTunisia(point: GeoPoint) = point.latitude in TN_LAT && point.longitude in TN_LON

    fun currency(point: GeoPoint) = if (isTunisia(point)) "TND" else "EUR"

    /** Prix moyen en France (€/L). */
    fun france(type: FuelType): Double = when (type) {
        FuelType.GAZOLE -> 1.68
        FuelType.E10 -> 1.74
        FuelType.SP95 -> 1.80
        FuelType.SP98 -> 1.88
        FuelType.E85 -> 0.85
        FuelType.GPLC -> 1.00
    }

    /** Prix officiels à la pompe en Tunisie (DT/L), identiques dans tout le pays. */
    fun tunisia(type: FuelType): Double = when (type) {
        FuelType.GAZOLE -> 2.205
        FuelType.GPLC -> 1.0
        else -> 2.525
    }
}
