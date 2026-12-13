package com.masar.ui.app

import com.masar.core.geo.RouteGeometry
import com.masar.data.zfe.ZfeEntry

/**
 * Alerte ZFE pendant le guidage (logique pure, testée) : une seule annonce par zone et par trajet, 3 km avant
 * l'entrée (ou tout de suite si plus près, après un recalcul), et une pastille à l'écran les 5 derniers km.
 */
class ZfeGuard {
    private var checked: RouteGeometry? = null
    private var entry: ZfeEntry? = null
    private val warned = mutableSetOf<String>()

    fun needsCheck(route: RouteGeometry): Boolean = route !== checked

    fun set(route: RouteGeometry, entry: ZfeEntry?) {
        checked = route
        this.entry = entry
    }

    /** Distance restante avant l'entrée dans la zone, ou null (pas de zone, ou déjà dedans). */
    fun ahead(alongMeters: Double): Double? = entry?.let { it.alongMeters - alongMeters }?.takeIf { it > 0 }

    /** Vrai une seule fois par zone et par trajet, quand l'entrée est à moins de 3 km. */
    fun warnOnce(aheadMeters: Double): Boolean {
        val zone = entry?.zone ?: return false
        val key = zone.id.ifEmpty { zone.name.orEmpty() }
        return aheadMeters <= WARN_M && warned.add(key)
    }

    fun reset() {
        checked = null
        entry = null
        warned.clear()
    }

    companion object {
        const val WARN_M = 3_000.0
        const val SHOW_M = 5_000.0
    }
}
