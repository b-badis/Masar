package com.morched.core.geo

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val MAX_LATITUDE = 90.0
private const val MAX_LONGITUDE = 180.0

data class GeoPoint(val latitude: Double, val longitude: Double) {
    init {
        require(latitude in -MAX_LATITUDE..MAX_LATITUDE) { "Latitude invalide : $latitude" }
        require(longitude in -MAX_LONGITUDE..MAX_LONGITUDE) { "Longitude invalide : $longitude" }
    }
}

object GeoMath {

    private const val EARTH_RADIUS_METERS = 6_371_008.8

    /** Distance à vol d'oiseau entre deux points, en mètres (formule de haversine). */
    fun distanceMeters(from: GeoPoint, to: GeoPoint): Double {
        val lat1 = Math.toRadians(from.latitude)
        val lat2 = Math.toRadians(to.latitude)
        val dLat = lat2 - lat1
        val dLon = Math.toRadians(to.longitude - from.longitude)
        val a = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLon / 2).pow(2)
        return 2 * EARTH_RADIUS_METERS * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    /** Cap initial de [from] vers [to], en degrés (0 = nord, 90 = est). */
    fun bearingDegrees(from: GeoPoint, to: GeoPoint): Double {
        val lat1 = Math.toRadians(from.latitude)
        val lat2 = Math.toRadians(to.latitude)
        val dLon = Math.toRadians(to.longitude - from.longitude)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return (Math.toDegrees(atan2(y, x)) + FULL_CIRCLE) % FULL_CIRCLE
    }

    private const val FULL_CIRCLE = 360.0
}
