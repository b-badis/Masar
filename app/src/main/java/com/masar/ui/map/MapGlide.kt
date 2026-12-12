package com.masar.ui.map

import android.location.Location
import androidx.compose.runtime.withFrameNanos
import com.masar.core.geo.GeoMath
import com.masar.core.geo.GeoPoint
import com.masar.core.geo.RouteGeometry
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.geojson.LineString

// Suivi de la flèche pendant le guidage : prédiction, recalage sur la route, caméra synchronisée.

/**
 * Suivi fluide du guidage, comme dans les applis de navigation : entre deux positions GPS, la flèche continue
 * d'avancer à la vitesse et dans la direction mesurées (prédiction), et l'écart avec chaque nouvelle position
 * est rattrapé en douceur. Flèche et caméra bougent ensemble, image par image, sans retard ni saut.
 */
internal suspend fun glide(
    map: MapLibreMap,
    style: Style,
    holder: MapHolder,
    camera: MapCamera.Navigation?,
    measured: Location,
    route: () -> RouteGeometry?,
) {
    val from = holder.shown
    val onRoute = routeAnchor(route(), measured)
    // Hors itinéraire : la flèche se colle à la rue réelle la plus proche (données de la carte), à 20 m au plus.
    val target = if (onRoute == null) snapToRoad(map, measured) ?: measured else measured
    val gap = GlideGap.between(from, target)
    val speed = predictionSpeed(target)
    val start = withFrameNanos { it }
    while (true) {
        val elapsedS = (withFrameNanos { it } - start) / NANOS_PER_SECOND
        val ahead = speed * elapsedS.coerceAtMost(MAX_PREDICT_S)
        val remaining = 1.0 - (elapsedS / BLEND_S).coerceIn(0.0, 1.0)
        val base = onRoute?.let { (geometry, along) -> alongRoute(target, geometry, along + ahead) }
            ?: predicted(target, ahead)
        val shown = base.apply {
            latitude += gap.lat * remaining
            longitude += gap.lon * remaining
            if (base.hasBearing()) {
                bearing = (base.bearing + gap.bearing * remaining.toFloat() + FULL_TURN) % FULL_TURN
            }
        }
        holder.shown = shown
        updateUserLocation(style, shown, navigationMode = true)
        camera?.let { moveNavigationCamera(map, holder, it, shown) }
        // Sans nouvelle position au bout de 1,5 s (signal faible), la flèche s'arrête : pas d'invention.
        if (elapsedS >= MAX_PREDICT_S) break
    }
}

/**
 * Écart entre la flèche affichée et la nouvelle position, rattrapé en douceur ; nul au premier affichage
 * ou après un saut trop grand (nouvel itinéraire) : on se place alors directement.
 */
private data class GlideGap(val lat: Double, val lon: Double, val bearing: Float) {
    companion object {
        fun between(from: Location?, to: Location): GlideGap {
            if (from == null) return GlideGap(0.0, 0.0, 0f)
            val distance = GeoMath.distanceMeters(
                GeoPoint(from.latitude, from.longitude),
                GeoPoint(to.latitude, to.longitude),
            )
            if (distance > MAX_GLIDE_METERS) return GlideGap(0.0, 0.0, 0f)
            return GlideGap(from.latitude - to.latitude, from.longitude - to.longitude, bearingGap(from, to))
        }
    }
}

/** Écart de cap de [from] à [to], par le plus court chemin (de 350° à 10° : 20°, pas 340°). */
private fun bearingGap(from: Location, to: Location): Float = if (from.hasBearing() && to.hasBearing()) {
    ((from.bearing - to.bearing + HALF_TURN + FULL_TURN) % FULL_TURN) - HALF_TURN
} else {
    0f
}

private fun predictionSpeed(target: Location): Double =
    if (target.hasSpeed() && target.speed >= MIN_PREDICT_MPS) target.speed.toDouble() else 0.0

/** Sur le tracé : la prédiction suit la forme de la route (virages, ronds-points) plutôt qu'une ligne droite. */
private fun routeAnchor(geometry: RouteGeometry?, target: Location): Pair<RouteGeometry, Double>? {
    geometry ?: return null
    val projection = geometry.project(GeoPoint(target.latitude, target.longitude))
    return if (projection.offRouteMeters < ON_ROUTE_PREDICT_M) geometry to projection.distanceAlongMeters else null
}

/** Position à [along] mètres du début de [geometry], avec le cap de la route à cet endroit. */
private fun alongRoute(base: Location, geometry: RouteGeometry, along: Double): Location = Location(base).apply {
    val point = geometry.pointAt(along)
    val ahead = geometry.pointAt((along + ROUTE_HEADING_M).coerceAtMost(geometry.lengthMeters))
    latitude = point.latitude
    longitude = point.longitude
    // À l'arrêt, le cap reçu (figé par le guidage) reste : pas de rotation au gré du bruit GPS près d'un virage.
    val moving = base.hasSpeed() && base.speed >= STILL_MPS
    if (point != ahead && (moving || !base.hasBearing())) bearing = GeoMath.bearingDegrees(point, ahead).toFloat()
}

/** Point situé [meters] devant [location], dans sa direction. */
private fun predicted(location: Location, meters: Double): Location = Location(location).apply {
    if (meters <= 0.0 || !location.hasBearing()) return@apply
    val rad = Math.toRadians(location.bearing.toDouble())
    latitude += meters * kotlin.math.cos(rad) / METERS_PER_DEGREE
    longitude += meters * kotlin.math.sin(rad) / (METERS_PER_DEGREE * kotlin.math.cos(Math.toRadians(latitude)))
}

private fun moveNavigationCamera(
    map: MapLibreMap,
    holder: MapHolder,
    camera: MapCamera.Navigation,
    location: Location,
) {
    map.moveCamera(
        CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder()
                .target(location.toLatLng())
                // Le zoom (selon la vitesse) change en douceur, sans à-coup.
                .zoom(map.cameraPosition.zoom + (camera.zoom - map.cameraPosition.zoom) * ZOOM_EASING)
                .tilt(NAVIGATION_TILT)
                .bearing(if (location.hasBearing()) location.bearing.toDouble() else map.cameraPosition.bearing)
                // Haut : la route devant soi ; côtés : la zone libre (bandeau de guidage à gauche en paysage).
                .padding(
                    holder.padding?.left?.toDouble() ?: 0.0,
                    map.height * if (map.width > map.height) LANDSCAPE_TOP_RATIO else NAVIGATION_TOP_PADDING_RATIO,
                    holder.padding?.right?.toDouble() ?: 0.0,
                    if (map.width > map.height) holder.padding?.bottom?.toDouble() ?: 0.0 else 0.0,
                )
                .build(),
        ),
    )
}

private const val ZOOM_EASING = 0.04

private const val MAX_PREDICT_S = 1.5
private const val ON_ROUTE_PREDICT_M = 20.0
private const val ROUTE_HEADING_M = 15.0
private const val BLEND_S = 0.6
private const val MIN_PREDICT_MPS = 1.0f
private const val STILL_MPS = 1.4f
private const val METERS_PER_DEGREE = 111_320.0
private const val MAX_GLIDE_METERS = 150.0
private const val NANOS_PER_SECOND = 1_000_000_000.0
private const val HALF_TURN = 180f
private const val FULL_TURN = 360f

/** Rue la plus proche de [location] parmi les routes dessinées sur la carte, ou null (rien à moins de 20 m). */
private fun snapToRoad(map: MapLibreMap, location: Location): Location? {
    val center = map.projection.toScreenLocation(location.toLatLng())
    val metersPerPixel = map.projection.getMetersPerPixelAtLatitude(location.latitude)
    if (metersPerPixel <= 0.0) return null
    val r = (SNAP_METERS / metersPerPixel).toFloat()
    val box = android.graphics.RectF(center.x - r, center.y - r, center.x + r, center.y + r)
    val here = GeoPoint(location.latitude, location.longitude)
    val best = map.queryRenderedFeatures(box)
        .filter { it.getStringProperty("class") in DRIVABLE_CLASSES }
        .flatMap { roadLines(it.geometry()) }
        .filter { it.size >= 2 }
        .map { RouteGeometry(it).project(here) }
        .minByOrNull { it.offRouteMeters }
        ?.takeIf { it.offRouteMeters < SNAP_METERS }
        ?: return null
    return Location(location).apply {
        latitude = best.point.latitude
        longitude = best.point.longitude
    }
}

private fun roadLines(geometry: org.maplibre.geojson.Geometry?): List<List<GeoPoint>> = when (geometry) {
    is LineString -> listOf(geometry.coordinates().map { GeoPoint(it.latitude(), it.longitude()) })
    is org.maplibre.geojson.MultiLineString -> geometry.coordinates().map { line ->
        line.map { GeoPoint(it.latitude(), it.longitude()) }
    }
    else -> emptyList()
}

/** Classes de routes (schéma OpenMapTiles) où une voiture peut rouler. */
private val DRIVABLE_CLASSES = setOf("motorway", "trunk", "primary", "secondary", "tertiary", "minor", "service")
private const val SNAP_METERS = 20.0

/** Paysage : moins de marge en haut, la rangée de boutons et la barre d'arrivée occupent le bas. */
private const val LANDSCAPE_TOP_RATIO = 0.2
