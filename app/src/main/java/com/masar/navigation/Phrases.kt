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
interface Phrases : VoiceAnswers {
    fun inDistance(distanceMeters: Double, instruction: String): String
    fun rerouting(): String
    fun arrived(side: com.masar.data.routing.Side? = null): String
    fun stopReached(name: String): String
    fun overSpeed(limitKmh: Int): String
    fun noteAhead(type: RoadNoteType): String
    fun dangerZone(lengthMeters: Double, limitKmh: Int? = null): String
    fun dangerZoneEnd(): String
    fun lanes(advice: LaneAdvice): String
    fun incidentAhead(kind: IncidentKind, distanceMeters: Double, road: String?): String
}

/** Réponses aux questions posées à la voix pendant le guidage. */
interface VoiceAnswers {
    /** Réponse à « il reste combien ? » : temps, distance et heure d'arrivée (« 18 h 45 »). */
    fun remaining(seconds: Double, meters: Double, arrival: java.time.LocalTime): String

    /** Réponse à « autres itinéraires » : combien, et l'écart du meilleur en minutes (négatif : plus court). */
    fun routeChoices(count: Int, bestDeltaMinutes: Int?): String
    fun backToMainRoute(): String
    fun alreadyOnMainRoute(): String
    fun newDestination(name: String): String
    fun parkingProposed(name: String?, meters: Double): String
    fun noParkingFound(): String
    fun stopAdded(name: String?, aheadMeters: Double): String
    fun noPlaceAhead(): String

    /** « OK Masar » sans commande : j'écoute la suite. */
    fun listening(): String
}

private const val SECONDS_PER_MINUTE = 60.0
private const val MINUTES_PER_HOUR = 60

/** Minutes restantes, arrondies (au moins 1). */
internal fun roundedMinutes(seconds: Double): Int = (seconds / SECONDS_PER_MINUTE).roundToInt().coerceAtLeast(1)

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
    override fun dangerZone(lengthMeters: Double, limitKmh: Int?): String {
        val rounded = roundedDistance(lengthMeters)
        val distance = if (rounded >= KM) {
            val km = rounded / KM
            "${format.format(km)} ${if (km >= 2) "kilomètres" else "kilomètre"}"
        } else {
            "${rounded.toInt()} mètres"
        }
        return "Zone de vigilance sur $distance" + (limitKmh?.let { ", limitée à $it." } ?: ".")
    }

    override fun dangerZoneEnd() = "Fin de la zone de vigilance."

    override fun remaining(seconds: Double, meters: Double, arrival: java.time.LocalTime): String {
        val minutes = roundedMinutes(seconds)
        val time = if (minutes >= MINUTES_PER_HOUR) {
            val h = minutes / MINUTES_PER_HOUR
            val m = minutes % MINUTES_PER_HOUR
            "${if (h == 1) "1 heure" else "$h heures"}" + if (m > 0) " $m" else ""
        } else {
            if (minutes == 1) "1 minute" else "$minutes minutes"
        }
        val distance = spokenDistance(meters)
        val clock = "${arrival.hour} h ${"%02d".format(arrival.minute)}"
        return "Il reste $time, $distance. Arrivée vers $clock."
    }

    private fun spokenDistance(meters: Double): String {
        val rounded = roundedDistance(meters)
        return if (rounded >= KM) {
            "${format.format(rounded / KM)} ${if (rounded / KM >= 2) "kilomètres" else "kilomètre"}"
        } else {
            "${rounded.toInt()} mètres"
        }
    }

    override fun routeChoices(count: Int, bestDeltaMinutes: Int?): String = when {
        count == 0 -> "Pas d'autre itinéraire pour le moment."
        bestDeltaMinutes == null || bestDeltaMinutes == 0 ->
            if (count == 1) "Un autre itinéraire, à l'écran, aussi rapide." else "$count autres itinéraires, à l'écran."
        else -> {
            val n = kotlin.math.abs(bestDeltaMinutes)
            val more = if (bestDeltaMinutes > 0) "plus" else "moins"
            val delta = "${if (n == 1) "1 minute" else "$n minutes"} de $more"
            (if (count == 1) "Un autre itinéraire" else "$count autres itinéraires") +
                " à l'écran, le meilleur : $delta."
        }
    }

    override fun backToMainRoute() = "Retour vers l'itinéraire principal."
    override fun alreadyOnMainRoute() = "Vous êtes sur l'itinéraire principal."
    override fun newDestination(name: String) = "Nouvelle destination : $name."
    override fun parkingProposed(name: String?, meters: Double) =
        (name?.let { "Parking proposé : $it" } ?: "Parking proposé") + ", à ${spokenDistance(meters)} de l'arrivée."
    override fun noParkingFound() = "Aucun parking trouvé près de l'arrivée."
    override fun stopAdded(name: String?, aheadMeters: Double) =
        (name?.let { "Étape ajoutée : $it" } ?: "Étape ajoutée") + ", dans ${spokenDistance(aheadMeters)}."
    override fun noPlaceAhead() = "Rien trouvé sur votre route pour le moment."
    override fun listening() = "Oui ?"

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
    override fun dangerZone(lengthMeters: Double, limitKmh: Int?): String {
        val rounded = roundedDistance(lengthMeters)
        val distance = if (rounded >= KM) {
            val km = rounded / KM
            "${format.format(km)} ${if (km == 1.0) "kilometer" else "kilometers"}"
        } else {
            "${rounded.toInt()} meters"
        }
        return "Caution zone for $distance" + (limitKmh?.let { ", limit $it." } ?: ".")
    }

    override fun dangerZoneEnd() = "End of caution zone."

    override fun remaining(seconds: Double, meters: Double, arrival: java.time.LocalTime): String {
        val minutes = roundedMinutes(seconds)
        val time = if (minutes >= MINUTES_PER_HOUR) {
            val h = minutes / MINUTES_PER_HOUR
            val m = minutes % MINUTES_PER_HOUR
            "${if (h == 1) "1 hour" else "$h hours"}" + if (m > 0) " $m minutes" else ""
        } else {
            if (minutes == 1) "1 minute" else "$minutes minutes"
        }
        val clock = arrival.format(java.time.format.DateTimeFormatter.ofPattern("h:mm a", Locale.US))
        return "$time left, ${spokenDistance(meters)}. Arriving around $clock."
    }

    private fun spokenDistance(meters: Double): String {
        val rounded = roundedDistance(meters)
        return if (rounded >= KM) {
            "${format.format(rounded / KM)} ${if (rounded / KM >= 2) "kilometers" else "kilometer"}"
        } else {
            "${rounded.toInt()} meters"
        }
    }

    override fun routeChoices(count: Int, bestDeltaMinutes: Int?): String = when {
        count == 0 -> "No other route right now."
        bestDeltaMinutes == null || bestDeltaMinutes == 0 ->
            if (count == 1) "One other route on screen, just as fast." else "$count other routes on screen."
        else -> {
            val n = kotlin.math.abs(bestDeltaMinutes)
            val longer = if (bestDeltaMinutes > 0) "longer" else "shorter"
            val delta = "${if (n == 1) "1 minute" else "$n minutes"} $longer"
            (if (count == 1) "One other route" else "$count other routes") + " on screen, the best is $delta."
        }
    }

    override fun backToMainRoute() = "Heading back to the main route."
    override fun alreadyOnMainRoute() = "You are on the main route."
    override fun newDestination(name: String) = "New destination: $name."
    override fun parkingProposed(name: String?, meters: Double) =
        (name?.let { "Suggested car park: $it" } ?: "Suggested car park") + ", ${spokenDistance(meters)} from arrival."
    override fun noParkingFound() = "No car park found near your destination."
    override fun stopAdded(name: String?, aheadMeters: Double) =
        (name?.let { "Stop added: $it" } ?: "Stop added") + ", in ${spokenDistance(aheadMeters)}."
    override fun noPlaceAhead() = "Nothing found along your route for now."
    override fun listening() = "Yes?"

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
