package com.morched.data.notes

import com.morched.core.geo.GeoPoint
import kotlinx.serialization.Serializable

/** Catégories de notes de route (FEATURES F1) et durée de vie de chacune. */
@Serializable
enum class RoadNoteType(val lifetimeMillis: Long) {
    ACCIDENT(2 * HOUR),
    WORKS(7 * DAY),
    DANGER(DAY),
    POLICE(HOUR),
    TRAFFIC_JAM(HOUR),
    ROAD_CLOSED(DAY),
}

private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR

@Serializable
data class RoadNote(
    val id: Long,
    val type: RoadNoteType,
    val lat: Double,
    val lon: Double,
    /** Sens de circulation concerné (degrés), si connu. */
    val bearing: Float? = null,
    val createdAt: Long,
    val expiresAt: Long,
) {
    val location: GeoPoint get() = GeoPoint(lat, lon)

    fun isExpired(now: Long) = now >= expiresAt
}
