package com.morched.data.routing

import com.morched.core.geo.RouteGeometry

enum class TravelMode { CAR, WALK }

data class RouteOptions(
    val avoidTolls: Boolean = false,
    val avoidHighways: Boolean = false,
    val avoidFerries: Boolean = false,
    val mode: TravelMode = TravelMode.CAR,
)

enum class ManeuverType {
    DEPART,
    STRAIGHT,
    SLIGHT_RIGHT,
    RIGHT,
    SHARP_RIGHT,
    UTURN,
    SHARP_LEFT,
    LEFT,
    SLIGHT_LEFT,
    EXIT_RIGHT,
    EXIT_LEFT,
    MERGE,
    ROUNDABOUT,
    FERRY,
    DESTINATION,
}

data class Maneuver(
    val type: ManeuverType,
    val instruction: String,
    /** Annonce anticipée (« Tournez à droite sur la rue X »), sans distance. */
    val verbalAlert: String?,
    /** Annonce au moment de la manœuvre. */
    val verbalPre: String?,
    val streetName: String?,
    val lengthMeters: Double,
    val durationSeconds: Double,
    /** Index du point du tracé où la manœuvre a lieu. */
    val beginShapeIndex: Int,
    val roundaboutExit: Int?,
)

/** Limitation de vitesse sur une portion du tracé [beginIndex, endIndex]. */
data class SpeedLimitSpan(val beginIndex: Int, val endIndex: Int, val kmh: Int)

data class Route(
    val geometry: RouteGeometry,
    val maneuvers: List<Maneuver>,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val hasTolls: Boolean,
    val hasHighways: Boolean,
    val hasFerries: Boolean,
    /** Tracé encodé d'origine (sert à demander les limitations de vitesse). */
    val encodedShape: String,
    val speedLimits: List<SpeedLimitSpan> = emptyList(),
) {
    fun speedLimitAt(shapeIndex: Int): Int? =
        speedLimits.firstOrNull { shapeIndex >= it.beginIndex && shapeIndex < it.endIndex }?.kmh
}
