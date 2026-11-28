package com.morched.ui.map

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.morched.core.geo.GeoPoint
import com.morched.core.geo.RouteGeometry
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.OnCameraTrackingChangedListener
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/** Style de carte gratuit, sans clé (OpenFreeMap, données OpenStreetMap). */
const val OPEN_FREE_MAP_STYLE = "https://tiles.openfreemap.org/styles/liberty"

/** Ce que la caméra doit faire. */
sealed interface MapCamera {
    data class Fixed(val center: GeoPoint, val zoom: Double) : MapCamera

    /** Suit la position de l'utilisateur, nord en haut. */
    data object FollowUser : MapCamera

    /** Cadre l'itinéraire sélectionné. */
    data object FitRoutes : MapCamera

    /** Vue de guidage : suit la position, orientée dans le sens de la marche, inclinée. */
    data object Navigation : MapCamera

    /** L'utilisateur déplace la carte librement. */
    data object Free : MapCamera
}

/**
 * Carte MapLibre dont le cycle de vie suit celui de l'écran.
 * La vue native est libérée (onDestroy) dès que le composable quitte l'écran : pas de fuite mémoire.
 */
@Composable
fun MorchedMap(
    camera: MapCamera,
    modifier: Modifier = Modifier,
    userLocation: Location? = null,
    routes: List<RouteGeometry> = emptyList(),
    selectedRoute: Int = 0,
    destination: GeoPoint? = null,
    contentPadding: PaddingValues = PaddingValues(),
    onUserMovedMap: () -> Unit = {},
    styleUrl: String = OPEN_FREE_MAP_STYLE,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val mapView = remember { MapView(context) }
    val holder = remember { MapHolder() }
    val currentOnUserMovedMap by rememberUpdatedState(onUserMovedMap)

    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_CREATE -> mapView.onCreate(null)
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            holder.clear()
            val state = lifecycle.currentState
            if (state.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
            if (state.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
            mapView.onDestroy()
        }
    }

    AndroidView(
        factory = {
            mapView.apply {
                getMapAsync { map ->
                    map.uiSettings.isAttributionEnabled = false
                    map.uiSettings.isLogoEnabled = false
                    map.setStyle(Style.Builder().fromUri(styleUrl)) { style ->
                        addRouteLayers(style)
                        activateLocation(context, map, style)
                        map.locationComponent.addOnCameraTrackingChangedListener(
                            object : OnCameraTrackingChangedListener {
                                override fun onCameraTrackingDismissed() = currentOnUserMovedMap()
                                override fun onCameraTrackingChanged(currentMode: Int) = Unit
                            },
                        )
                        holder.attach(map, style)
                    }
                }
            }
        },
        modifier = modifier,
    )

    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val paddingPx = with(density) {
        PixelPadding(
            left = contentPadding.calculateLeftPadding(layoutDirection).roundToPx(),
            top = contentPadding.calculateTopPadding().roundToPx(),
            right = contentPadding.calculateRightPadding(layoutDirection).roundToPx(),
            bottom = contentPadding.calculateBottomPadding().roundToPx(),
        )
    }

    LaunchedEffect(holder.ready, routes, selectedRoute, destination) {
        holder.style?.let { updateRoutes(it, routes, selectedRoute, destination) }
    }
    LaunchedEffect(holder.ready, userLocation) {
        val map = holder.map ?: return@LaunchedEffect
        if (userLocation != null && map.locationComponent.isLocationComponentActivated) {
            map.locationComponent.forceLocationUpdate(userLocation)
        }
    }
    LaunchedEffect(holder.ready, camera, routes, selectedRoute, paddingPx) {
        val map = holder.map ?: return@LaunchedEffect
        applyCamera(map, camera, routes.getOrNull(selectedRoute), paddingPx)
    }
}

/** État de la carte native, vidé à la destruction de la vue pour ne rien retenir. */
@Stable
private class MapHolder {
    var map: MapLibreMap? = null
        private set
    var style: Style? = null
        private set
    var ready by mutableStateOf(false)
        private set

    fun attach(map: MapLibreMap, style: Style) {
        this.map = map
        this.style = style
        ready = true
    }

    fun clear() {
        map = null
        style = null
        ready = false
    }
}

private const val ROUTES_SOURCE = "morched-routes"
private const val DESTINATION_SOURCE = "morched-destination"
private const val PROPERTY_SELECTED = "selected"

@Suppress("MagicNumber") // Épaisseurs de trait du style de carte.
private fun addRouteLayers(style: Style) {
    style.addSource(GeoJsonSource(ROUTES_SOURCE))
    style.addSource(GeoJsonSource(DESTINATION_SOURCE))
    val notSelected = Expression.eq(Expression.get(PROPERTY_SELECTED), Expression.literal(false))
    val selected = Expression.eq(Expression.get(PROPERTY_SELECTED), Expression.literal(true))
    style.addLayer(
        LineLayer("morched-routes-alternatives", ROUTES_SOURCE).withFilter(notSelected).withProperties(
            PropertyFactory.lineColor("#9AA3B5"),
            PropertyFactory.lineWidth(6f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ),
    )
    style.addLayer(
        LineLayer("morched-routes-casing", ROUTES_SOURCE).withFilter(selected).withProperties(
            PropertyFactory.lineColor("#8A3A1F"),
            PropertyFactory.lineWidth(10f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ),
    )
    style.addLayer(
        LineLayer("morched-routes-selected", ROUTES_SOURCE).withFilter(selected).withProperties(
            PropertyFactory.lineColor("#E06A43"),
            PropertyFactory.lineWidth(7f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ),
    )
    style.addLayer(
        CircleLayer("morched-destination", DESTINATION_SOURCE).withProperties(
            PropertyFactory.circleRadius(9f),
            PropertyFactory.circleColor("#122140"),
            PropertyFactory.circleStrokeColor("#FFFFFF"),
            PropertyFactory.circleStrokeWidth(3f),
        ),
    )
}

private fun updateRoutes(style: Style, routes: List<RouteGeometry>, selectedRoute: Int, destination: GeoPoint?) {
    // L'itinéraire sélectionné en dernier : il est dessiné au-dessus des autres.
    val ordered = routes.withIndex().sortedBy { it.index == selectedRoute }
    val features = ordered.map { (index, geometry) ->
        Feature.fromGeometry(
            LineString.fromLngLats(geometry.points.map { Point.fromLngLat(it.longitude, it.latitude) }),
        ).apply { addBooleanProperty(PROPERTY_SELECTED, index == selectedRoute) }
    }
    style.getSourceAs<GeoJsonSource>(ROUTES_SOURCE)?.setGeoJson(FeatureCollection.fromFeatures(features))
    val destinationFeatures = listOfNotNull(
        destination?.let { Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude)) },
    )
    style.getSourceAs<GeoJsonSource>(DESTINATION_SOURCE)
        ?.setGeoJson(FeatureCollection.fromFeatures(destinationFeatures))
}

@SuppressLint("MissingPermission") // Permission vérifiée juste avant l'activation.
private fun activateLocation(context: Context, map: MapLibreMap, style: Style) {
    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    if (!granted) return
    val component = map.locationComponent
    // Pas de moteur de localisation propre à la carte : une seule source GPS dans l'appli (LocationRepository).
    component.activateLocationComponent(
        LocationComponentActivationOptions.builder(context, style).useDefaultLocationEngine(false).build(),
    )
    component.isLocationComponentEnabled = true
    component.renderMode = RenderMode.COMPASS
}

private const val FOLLOW_ZOOM = 15.0
private const val NAVIGATION_ZOOM = 16.5
private const val NAVIGATION_TILT = 50.0
private const val FIT_ANIMATION_MS = 600

private data class PixelPadding(val left: Int, val top: Int, val right: Int, val bottom: Int)

private fun applyCamera(map: MapLibreMap, camera: MapCamera, selected: RouteGeometry?, padding: PixelPadding) {
    val component = map.locationComponent
    val tracking = component.isLocationComponentActivated && component.isLocationComponentEnabled
    when (camera) {
        is MapCamera.Fixed -> {
            if (tracking) component.cameraMode = CameraMode.NONE
            map.cameraPosition = CameraPosition.Builder()
                .target(LatLng(camera.center.latitude, camera.center.longitude))
                .zoom(camera.zoom)
                .build()
        }
        MapCamera.FollowUser -> if (tracking) {
            component.renderMode = RenderMode.COMPASS
            component.cameraMode = CameraMode.TRACKING
            component.zoomWhileTracking(FOLLOW_ZOOM)
            component.tiltWhileTracking(0.0)
        }
        MapCamera.Navigation -> if (tracking) {
            component.renderMode = RenderMode.GPS
            component.cameraMode = CameraMode.TRACKING_GPS
            component.zoomWhileTracking(NAVIGATION_ZOOM)
            component.tiltWhileTracking(NAVIGATION_TILT)
        }
        MapCamera.FitRoutes -> {
            if (tracking) component.cameraMode = CameraMode.NONE
            val points = selected?.points ?: return
            val bounds = LatLngBounds.Builder()
                .includes(points.map { LatLng(it.latitude, it.longitude) })
                .build()
            // Marges déjà exprimées en gauche/droite physiques (calculateLeftPadding).
            map.animateCamera(
                CameraUpdateFactory.newLatLngBounds(bounds, padding.left, padding.top, padding.right, padding.bottom),
                FIT_ANIMATION_MS,
            )
        }
        MapCamera.Free -> if (tracking) component.cameraMode = CameraMode.NONE
    }
}
