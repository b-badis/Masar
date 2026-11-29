package com.masar.data.traffic

import com.masar.core.geo.GeoPoint
import java.time.Instant

/** Nature d'un événement de circulation, commune aux trois sources. */
enum class IncidentKind { ACCIDENT, JAM, ROADWORKS, ROAD_CLOSED, LANE_CLOSED, HAZARD, WEATHER, BROKEN_DOWN_VEHICLE }

enum class IncidentSource { TOMTOM, BISON_FUTE, PARIS }

/** Un événement de circulation : accident, bouchon, travaux, fermeture… */
data class TrafficIncident(
    val id: String,
    val kind: IncidentKind,
    /** Point unique ou tracé (début → fin). */
    val points: List<GeoPoint>,
    val description: String?,
    /** Route ou rue concernée (« A6 », « pont Saint-Michel »). */
    val road: String?,
    /** Retard causé, en secondes (TomTom uniquement). */
    val delaySeconds: Int?,
    val start: Instant?,
    val end: Instant?,
    val source: IncidentSource,
) {
    fun isCurrent(now: Instant): Boolean = (start == null || !start.isAfter(now)) && (end == null || end.isAfter(now))
}

/** Événement situé sur l'itinéraire : [alongMeters] depuis le départ du tracé. */
data class RouteIncident(val incident: TrafficIncident, val alongMeters: Double)
