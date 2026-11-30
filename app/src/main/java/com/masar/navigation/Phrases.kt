package com.masar.navigation

import com.masar.data.notes.RoadNoteType
import com.masar.data.traffic.IncidentKind
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Phrases vocales, dans la même langue que les instructions Valhalla
 * (le français sert aussi pour l'interface arabe, Valhalla ne proposant pas l'arabe).
 */
interface Phrases {
    fun inDistance(distanceMeters: Double, instruction: String): String
    fun rerouting(): String
    fun arrived(side: com.masar.data.routing.Side? = null): String
    fun stopReached(name: String): String
    fun overSpeed(limitKmh: Int): String
    fun noteAhead(type: RoadNoteType): String
    fun dangerZone(lengthMeters: Double): String
    fun dangerZoneEnd(): String
    fun lanes(advice: LaneAdvice): String
    fun incidentAhead(kind: IncidentKind, distanceMeters: Double, road: String?): String
}

object InstructionLanguage {
    fun valhallaCode(locale: Locale = Locale.getDefault()): String = if (locale.language == "en") "en-US" else "fr-FR"

    fun locale(locale: Locale = Locale.getDefault()): Locale = if (locale.language == "en") Locale.US else Locale.FRANCE

    fun phrases(locale: Locale = Locale.getDefault()): Phrases =
        if (locale.language == "en") EnglishPhrases else FrenchPhrases
}

internal fun roundedDistance(meters: Double): Double = when {
    meters >= KM -> (meters / HUNDRED).roundToInt() * HUNDRED
    meters >= ROUND_50_FROM -> (meters / FIFTY).roundToInt() * FIFTY
    else -> ((meters / TEN).roundToInt() * TEN).coerceAtLeast(TEN)
}

private const val KM = 1000.0
private const val HUNDRED = 100.0
private const val FIFTY = 50.0
private const val TEN = 10.0
private const val ROUND_50_FROM = 100.0

private fun String.lowercaseFirst(locale: Locale) =
    replaceFirstChar { if (it.isUpperCase()) it.lowercase(locale) else it.toString() }

object FrenchPhrases : Phrases {
    private val format = NumberFormat.getNumberInstance(Locale.FRANCE).apply { maximumFractionDigits = 1 }

    override fun inDistance(distanceMeters: Double, instruction: String): String {
        val rounded = roundedDistance(distanceMeters)
        val distance = if (rounded >= KM) {
            val km = rounded / KM
            "${format.format(km)} ${if (km >= 2) "kilomètres" else "kilomètre"}"
        } else {
            "${rounded.toInt()} mètres"
        }
        return "Dans $distance, ${instruction.lowercaseFirst(Locale.FRANCE)}"
    }

    override fun rerouting() = "Nouvel itinéraire."
    override fun arrived(side: com.masar.data.routing.Side?) = when (side) {
        com.masar.data.routing.Side.RIGHT -> "Vous êtes arrivé. Votre destination est à droite."
        com.masar.data.routing.Side.LEFT -> "Vous êtes arrivé. Votre destination est à gauche."
        null -> "Vous êtes arrivé."
    }
    override fun stopReached(name: String) = if (name.isBlank()) "Étape atteinte." else "Étape atteinte : $name."
    override fun overSpeed(limitKmh: Int) = "Attention, limitation à $limitKmh."
    override fun dangerZone(lengthMeters: Double): String {
        val rounded = roundedDistance(lengthMeters)
        val distance = if (rounded >= KM) {
            val km = rounded / KM
            "${format.format(km)} ${if (km >= 2) "kilomètres" else "kilomètre"}"
        } else {
            "${rounded.toInt()} mètres"
        }
        return "Zone de danger sur $distance."
    }

    override fun dangerZoneEnd() = "Fin de la zone de danger."

    override fun lanes(advice: LaneAdvice): String {
        val side = when (advice.side) {
            LaneSide.LEFT -> "de gauche"
            LaneSide.RIGHT -> "de droite"
            LaneSide.MIDDLE -> "du milieu"
        }
        return if (advice.count == 1) "Prenez la voie $side." else "Prenez les ${advice.count} voies $side."
    }

    override fun incidentAhead(kind: IncidentKind, distanceMeters: Double, road: String?): String {
        val what = when (kind) {
            IncidentKind.ACCIDENT -> "accident"
            IncidentKind.JAM -> "bouchon"
            IncidentKind.ROADWORKS -> "travaux"
            IncidentKind.ROAD_CLOSED -> "route fermée"
            IncidentKind.LANE_CLOSED -> "voie fermée"
            IncidentKind.HAZARD -> "danger"
            IncidentKind.WEATHER -> "conditions difficiles"
            IncidentKind.BROKEN_DOWN_VEHICLE -> "véhicule en panne"
        }
        val rounded = roundedDistance(distanceMeters)
        val distance = if (rounded >= KM) {
            "${format.format(rounded / KM)} ${if (rounded / KM >= 2) "kilomètres" else "kilomètre"}"
        } else {
            "${rounded.toInt()} mètres"
        }
        return "Attention, $what dans $distance" + (road?.let { " sur la $it" } ?: "") + "."
    }

    override fun noteAhead(type: RoadNoteType) = "Attention, " + when (type) {
        RoadNoteType.ACCIDENT -> "accident signalé."
        RoadNoteType.WORKS -> "travaux signalés."
        RoadNoteType.DANGER -> "danger signalé."
        RoadNoteType.POLICE -> "contrôle signalé."
        RoadNoteType.TRAFFIC_JAM -> "bouchon signalé."
        RoadNoteType.ROAD_CLOSED -> "route fermée signalée."
    }
}

object EnglishPhrases : Phrases {
    private val format = NumberFormat.getNumberInstance(Locale.US).apply { maximumFractionDigits = 1 }

    override fun inDistance(distanceMeters: Double, instruction: String): String {
        val rounded = roundedDistance(distanceMeters)
        val distance = if (rounded >= KM) {
            val km = rounded / KM
            "${format.format(km)} ${if (km == 1.0) "kilometer" else "kilometers"}"
        } else {
            "${rounded.toInt()} meters"
        }
        return "In $distance, ${instruction.lowercaseFirst(Locale.US)}"
    }

    override fun rerouting() = "New route."
    override fun arrived(side: com.masar.data.routing.Side?) = when (side) {
        com.masar.data.routing.Side.RIGHT -> "You have arrived. Your destination is on the right."
        com.masar.data.routing.Side.LEFT -> "You have arrived. Your destination is on the left."
        null -> "You have arrived."
    }
    override fun stopReached(name: String) = if (name.isBlank()) "Stop reached." else "Stop reached: $name."
    override fun overSpeed(limitKmh: Int) = "Caution, speed limit $limitKmh."
    override fun dangerZone(lengthMeters: Double): String {
        val rounded = roundedDistance(lengthMeters)
        val distance = if (rounded >= KM) {
            val km = rounded / KM
            "${format.format(km)} ${if (km == 1.0) "kilometer" else "kilometers"}"
        } else {
            "${rounded.toInt()} meters"
        }
        return "Danger zone for $distance."
    }

    override fun dangerZoneEnd() = "End of danger zone."

    override fun lanes(advice: LaneAdvice): String {
        val side = when (advice.side) {
            LaneSide.LEFT -> "left"
            LaneSide.RIGHT -> "right"
            LaneSide.MIDDLE -> "middle"
        }
        return if (advice.count == 1) "Use the $side lane." else "Use the ${advice.count} $side lanes."
    }

    override fun incidentAhead(kind: IncidentKind, distanceMeters: Double, road: String?): String {
        val what = when (kind) {
            IncidentKind.ACCIDENT -> "accident"
            IncidentKind.JAM -> "traffic jam"
            IncidentKind.ROADWORKS -> "road works"
            IncidentKind.ROAD_CLOSED -> "road closed"
            IncidentKind.LANE_CLOSED -> "lane closed"
            IncidentKind.HAZARD -> "hazard"
            IncidentKind.WEATHER -> "difficult conditions"
            IncidentKind.BROKEN_DOWN_VEHICLE -> "broken-down vehicle"
        }
        val rounded = roundedDistance(distanceMeters)
        val distance = if (rounded >= KM) {
            "${format.format(rounded / KM)} ${if (rounded / KM >= 2) "kilometers" else "kilometer"}"
        } else {
            "${rounded.toInt()} meters"
        }
        return "Caution, $what in $distance" + (road?.let { " on the $it" } ?: "") + "."
    }

    override fun noteAhead(type: RoadNoteType) = "Caution, " + when (type) {
        RoadNoteType.ACCIDENT -> "accident reported."
        RoadNoteType.WORKS -> "road works reported."
        RoadNoteType.DANGER -> "hazard reported."
        RoadNoteType.POLICE -> "police reported."
        RoadNoteType.TRAFFIC_JAM -> "traffic jam reported."
        RoadNoteType.ROAD_CLOSED -> "road closed reported."
    }
}
