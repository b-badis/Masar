package com.morched.navigation

import com.morched.core.geo.GeoPoint
import com.morched.core.geo.Polyline
import com.morched.core.geo.RouteGeometry
import com.morched.data.routing.Maneuver
import com.morched.data.routing.ManeuverType
import com.morched.data.routing.Route

/** Itinéraire de test : 1 km vers l'est, virage à droite au point 5 (~556 m), arrivée au point 9. */
object TestRoutes {
    val points = (0..9).map { GeoPoint(latitude = 0.0, longitude = it * 0.001) }

    private fun maneuver(type: ManeuverType, index: Int, instruction: String, duration: Double) = Maneuver(
        type = type,
        instruction = instruction,
        verbalAlert = "Tournez à droite sur la rue Test.",
        verbalPre = "$instruction.",
        streetName = "Rue Test",
        lengthMeters = 0.0,
        durationSeconds = duration,
        beginShapeIndex = index,
        roundaboutExit = null,
    )

    val route = Route(
        geometry = RouteGeometry(points),
        maneuvers = listOf(
            maneuver(ManeuverType.DEPART, 0, "Roulez vers l'est", 50.0),
            maneuver(ManeuverType.RIGHT, 5, "Tournez à droite", 40.0),
            maneuver(ManeuverType.DESTINATION, 9, "Vous êtes arrivé", 0.0),
        ),
        distanceMeters = 1001.0,
        durationSeconds = 90.0,
        hasTolls = false,
        hasHighways = false,
        hasFerries = false,
        encodedShape = Polyline.encode(points),
    )

    fun fix(lat: Double, lon: Double, accuracy: Float = 5f, speedKmh: Float = 30f) = NavigationFix(
        position = GeoPoint(lat, lon),
        accuracyMeters = accuracy,
        speedMetersPerSecond = speedKmh / 3.6f,
        bearingDegrees = 90f,
    )
}
