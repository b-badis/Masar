package com.masar.navigation

import com.masar.data.routing.ManeuverType
import com.masar.data.routing.Route

/**
 * Recalculs rapprochés (logique pure, testée). Quand le conducteur ignore un recalcul, il suit son propre chemin
 * (raccourci connu, rue barrée) : on ne répète pas « recalcul » à chaque fois (une annonce toutes les 2 minutes)
 * et le recalcul suivant cherche un itinéraire qui continue dans sa direction.
 */
class RerouteCalm(private val windowMs: Long = WINDOW_MS) {
    private val times = ArrayDeque<Long>()
    private var lastSpokenMs: Long? = null

    fun reset() {
        times.clear()
        lastSpokenMs = null
    }

    /** Un recalcul commence ; renvoie true s'il suit de près un autre (moins de 2 minutes). */
    fun onReroute(nowMs: Long): Boolean {
        while (times.isNotEmpty() && nowMs - times.first() > windowMs) times.removeFirst()
        val insistent = times.isNotEmpty()
        times.addLast(nowMs)
        return insistent
    }

    /** Annonce vocale « recalcul » : une seule toutes les 2 minutes (le bandeau l'affiche à chaque fois). */
    fun shouldSpeak(nowMs: Long): Boolean {
        val last = lastSpokenMs
        if (last != null && nowMs - last < windowMs) return false
        lastSpokenMs = nowMs
        return true
    }

    private companion object {
        const val WINDOW_MS = 120_000L
    }
}

/**
 * Choix après une sortie d'itinéraire (logique pure, testée) : on évite un demi-tour immédiat quand un autre
 * itinéraire continue vers l'avant pour 2 minutes de plus au plus ; sinon le plus rapide. Après des recalculs
 * rapprochés ([pick] avec preferAhead), on préfère aussi un itinéraire sans virage dans les 150 premiers mètres
 * (3 minutes de plus au plus) : le conducteur continue tout droit, inutile de lui redemander de tourner.
 */
object RerouteChoice {
    private const val UTURN_SOON_M = 300.0
    private const val MAX_EXTRA_S = 120.0
    private const val TURN_SOON_M = 150.0
    private const val MAX_EXTRA_AHEAD_S = 180.0

    /** Virage trop proche pour être annoncé juste après un recalcul (il reste affiché). */
    const val TOO_CLOSE_M = 50.0

    private val KEEP_GOING = setOf(
        ManeuverType.DEPART,
        ManeuverType.STRAIGHT,
        ManeuverType.SLIGHT_LEFT,
        ManeuverType.SLIGHT_RIGHT,
        ManeuverType.MERGE,
    )

    fun pick(routes: List<Route>, preferAhead: Boolean = false): Route {
        val fastest = routes.first()
        if (preferAhead) {
            routes.firstOrNull {
                !turnsWithin(it, TURN_SOON_M) && it.durationSeconds - fastest.durationSeconds <= MAX_EXTRA_AHEAD_S
            }?.let { return it }
        }
        if (!startsWithUTurn(fastest)) return fastest
        return routes.drop(1).firstOrNull {
            !startsWithUTurn(it) && it.durationSeconds - fastest.durationSeconds <= MAX_EXTRA_S
        } ?: fastest
    }

    /** Indices des manœuvres (hors départ) à moins de [meters] du début de [route]. */
    fun maneuversWithin(route: Route, meters: Double): List<Int> {
        val cumulative = route.geometry.cumulativeMeters
        return route.maneuvers.indices.filter { i ->
            val m = route.maneuvers[i]
            i > 0 &&
                m.type != ManeuverType.DESTINATION &&
                cumulative[m.beginShapeIndex.coerceIn(0, cumulative.size - 1)] < meters
        }
    }

    private fun turnsWithin(route: Route, meters: Double): Boolean =
        maneuversWithin(route, meters).any { route.maneuvers[it].type !in KEEP_GOING }

    private fun startsWithUTurn(route: Route): Boolean {
        val cumulative = route.geometry.cumulativeMeters
        return route.maneuvers.any {
            it.type == ManeuverType.UTURN &&
                cumulative[it.beginShapeIndex.coerceIn(0, cumulative.size - 1)] < UTURN_SOON_M
        }
    }
}
