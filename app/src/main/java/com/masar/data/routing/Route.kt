package com.masar.data.routing

import com.masar.core.geo.RouteGeometry

enum class TravelMode { CAR, WALK }

data class RouteOptions(
    val avoidTolls: Boolean = false,
    val avoidHighways: Boolean = false,
    val avoidFerries: Boolean = false,
    val mode: TravelMode = TravelMode.CAR,
    /** Zones à contourner (petite ZFE interdite à ma vignette), pour ce calcul seulement. */
    val excludeZones: List<List<com.masar.core.geo.GeoPoint>> = emptyList(),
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
    /** Numéro de sortie sur le panneau (« 12 »), si la route en a un. */
    val exitNumber: String? = null,
    /** Directions du panneau (« Lyon », « Mâcon »), de la route empruntée puis des villes. */
    val exitToward: List<String> = emptyList(),
    /** Arrivée : la destination est à droite ou à gauche de la rue (si Valhalla le sait). */
    val arrivalSide: Side? = null,
) {
    /** Sortie d'autoroute ou bretelle avec un panneau : affichée en grand dans le guidage. */
    val hasSign: Boolean get() = exitNumber != null || exitToward.isNotEmpty()
}

enum class Side { LEFT, RIGHT }

/** Limitation de vitesse sur une portion du tracé [beginIndex, endIndex]. */
data class SpeedLimitSpan(val beginIndex: Int, val endIndex: Int, val kmh: Int)

/** Portion du tracé [beginIndex, endIndex[ (tunnel…). */
data class ShapeSpan(val beginIndex: Int, val endIndex: Int) {
    operator fun contains(shapeIndex: Int) = shapeIndex >= beginIndex && shapeIndex < endIndex
}

/** Nombre de voies (dans le sens de circulation) sur une portion du tracé. */
data class LaneSpan(val beginIndex: Int, val endIndex: Int, val lanes: Int)

/** Direction indiquée par la flèche peinte sur une voie. */
enum class LaneDirection { SHARP_LEFT, LEFT, SLIGHT_LEFT, STRAIGHT, SLIGHT_RIGHT, RIGHT, SHARP_RIGHT, UTURN }

/** Une voie à l'approche d'une manœuvre : ses directions possibles, et si elle convient pour la manœuvre. */
data class Lane(val directions: Set<LaneDirection>, val valid: Boolean)

/** Attributs de la route le long du tracé, issus d'OpenStreetMap via Valhalla. Vides si indisponibles. */
data class RoadAttributes(
    val speedLimits: List<SpeedLimitSpan> = emptyList(),
    val tunnels: List<ShapeSpan> = emptyList(),
    val lanes: List<LaneSpan> = emptyList(),
    /** Longueur des tronçons à péage (FEATURES E1). */
    val tollMeters: Double = 0.0,
    /** Limitations probables (type de route) là où OpenStreetMap n'en donne pas : affichées « ≈ ». */
    val probableLimits: List<SpeedLimitSpan> = emptyList(),
)

/**
 * Limitation habituelle selon le type de route (Code de la route français ; Tunisie : 110 sur autoroute,
 * 90 sur route). Indicative seulement : jamais d'alerte de dépassement sur cette base.
 */
object ProbableSpeedLimit {
    @Suppress("MagicNumber") // Table du Code de la route, documentée ci-dessus.
    fun of(roadClass: String?, lanes: Int?, tunisia: Boolean): Int? = when (roadClass) {
        "motorway" -> if (tunisia) 110 else 130
        "trunk" -> if ((lanes ?: 1) >= 2) (if (tunisia) 90 else 110) else (if (tunisia) 90 else 80)
        "primary", "secondary", "tertiary", "unclassified" -> if (tunisia) 90 else 80
        "residential", "service_other" -> 50
        else -> null
    }
}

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
    val tunnels: List<ShapeSpan> = emptyList(),
    val lanes: List<LaneSpan> = emptyList(),
    /** Voies conseillées par manœuvre (index de la manœuvre → voies, de gauche à droite). */
    val laneGuidance: Map<Int, List<Lane>> = emptyMap(),
    val probableLimits: List<SpeedLimitSpan> = emptyList(),
) {
    fun speedLimitAt(shapeIndex: Int): Int? =
        speedLimits.firstOrNull { shapeIndex >= it.beginIndex && shapeIndex < it.endIndex }?.kmh

    /** Limitation probable (type de route), seulement là où la vraie limitation est inconnue. */
    fun probableLimitAt(shapeIndex: Int): Int? = if (speedLimitAt(shapeIndex) != null) {
        null
    } else {
        probableLimits.firstOrNull { shapeIndex >= it.beginIndex && shapeIndex < it.endIndex }?.kmh
    }

    fun isTunnelAt(shapeIndex: Int): Boolean = tunnels.any { shapeIndex in it }

    fun lanesAt(shapeIndex: Int): Int? =
        lanes.firstOrNull { shapeIndex >= it.beginIndex && shapeIndex < it.endIndex }?.lanes

    fun withAttributes(attributes: RoadAttributes) = copy(
        speedLimits = attributes.speedLimits,
        tunnels = attributes.tunnels,
        lanes = attributes.lanes,
        probableLimits = attributes.probableLimits,
    )
}
