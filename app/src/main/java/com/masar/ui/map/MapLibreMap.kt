package com.masar.ui.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.location.Location
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.masar.core.geo.GeoMath
import com.masar.core.geo.GeoPoint
import com.masar.core.geo.RouteGeometry
import com.masar.core.geo.RouteLegs
import com.masar.data.offline.ParkingZone
import com.masar.data.places.Poi
import com.masar.data.traffic.TrafficIncident
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

/** Style de carte gratuit, sans clé (OpenFreeMap, données OpenStreetMap). */
const val OPEN_FREE_MAP_STYLE = "https://tiles.openfreemap.org/styles/liberty"

/** Ce que la caméra doit faire. */
sealed interface MapCamera {
    data class Fixed(val center: GeoPoint, val zoom: Double) : MapCamera

    /** Suit la position de l'utilisateur, nord en haut. */
    data object FollowUser : MapCamera

    /** Cadre l'itinéraire sélectionné. */
    data object FitRoutes : MapCamera

    /** Vue de guidage : suit la position, orientée dans le sens de la marche, inclinée ; zoom selon la situation. */
    data class Navigation(val zoom: Double = NAVIGATION_ZOOM) : MapCamera

    /** L'utilisateur déplace la carte librement. */
    data object Free : MapCamera
}

/**
 * Carte MapLibre dont le cycle de vie suit celui de l'écran.
 * La vue native est libérée (onDestroy) dès que le composable quitte l'écran : pas de fuite mémoire.
 *
 * La position de l'utilisateur est dessinée par l'appli elle-même (couche « point bleu ») et la caméra
 * est pilotée directement : cela fonctionne quel que soit le moment où la permission de localisation
 * est accordée, et une seule source GPS existe dans l'appli (LocationRepository).
 */
@Composable
fun MasarMap(
    camera: MapCamera,
    modifier: Modifier = Modifier,
    userLocation: Location? = null,
    routes: List<RouteGeometry> = emptyList(),
    selectedRoute: Int = 0,
    destination: GeoPoint? = null,
    contentPadding: PaddingValues = PaddingValues(),
    onUserMovedMap: () -> Unit = {},
    /** Incrémenté à chaque appui sur « Ma position » : force le recentrage, même déjà en mode suivi. */
    recenterRequest: Int = 0,
    /** Guidage : la position est une flèche orientée dans le sens de la marche. */
    navigationMode: Boolean = false,
    /** Carte de nuit (soir, tunnel) : le fond de carte est assombri, tracé et position restent vifs. */
    night: Boolean = false,
    /** Calques facultatifs : lieux des packs hors ligne et zones de stationnement en rue. */
    poiLayer: List<Poi> = emptyList(),
    parkingZones: List<ParkingZone> = emptyList(),
    styleUrl: String = OPEN_FREE_MAP_STYLE,
    /** Portion du tracé autour de la prochaine manœuvre, dessinée en flèche (vide : aucune). */
    maneuverArrow: List<GeoPoint> = emptyList(),
    /** Événements de circulation sur le trajet : tronçons colorés et icônes. */
    incidents: List<TrafficIncident> = emptyList(),
    /** Texte sous l'icône d'un lieu (prix du parking, de mon carburant). */
    poiLabel: (Poi) -> String? = { null },
    /** Style local (carte hors ligne) ; prioritaire sur [styleUrl] quand il est fourni. */
    styleJson: String? = null,
    /** Étiquette de chaque itinéraire sur la carte (« 34 min · 8 € »), dans l'ordre de [routes]. */
    routeLabels: List<String> = emptyList(),
    /** Toucher une ligne d'itinéraire sur la carte la sélectionne. */
    onRouteClick: ((Int) -> Unit)? = null,
    /** Étapes du trajet, dans l'ordre : pastilles A, B, C… et tronçons en nuances de bleu. */
    stops: List<GeoPoint> = emptyList(),
    /** Étapes déjà atteintes (les lettres ne changent pas en route). */
    stopLetterOffset: Int = 0,
    /** Toucher la carte ailleurs que sur un itinéraire (ferme ou replie le panneau ouvert). */
    onMapClick: (() -> Unit)? = null,
) {
    if (com.masar.NativeMap.unavailable) {
        // Tests sur la JVM (Robolectric) : pas de code natif, la carte est une zone vide.
        androidx.compose.foundation.layout.Box(modifier.fillMaxSize())
        return
    }
    val styleKey = styleJson ?: styleUrl
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val mapView = remember { MapView(context) }
    val holder = remember { MapHolder() }
    val currentOnUserMovedMap by rememberUpdatedState(onUserMovedMap)
    val currentOnRouteClick by rememberUpdatedState(onRouteClick)
    val currentOnMapClick by rememberUpdatedState(onMapClick)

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
                    map.addOnCameraMoveStartedListener { reason ->
                        if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                            currentOnUserMovedMap()
                        }
                    }
                    map.addOnMapClickListener { latLng ->
                        val index = currentOnRouteClick?.let {
                            routeIndexAt(map, latLng, resources.displayMetrics.density)
                        }
                        if (index != null) {
                            currentOnRouteClick?.invoke(index)
                        } else {
                            currentOnMapClick?.invoke()
                        }
                        index != null
                    }
                    holder.loadedStyle = styleKey
                    loadStyle(map, styleKey, resources.displayMetrics.density, holder)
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

    LaunchedEffect(holder.ready, routes, selectedRoute, destination, routeLabels, stops, stopLetterOffset) {
        holder.style?.let {
            updateRoutes(it, RoutesData(routes, selectedRoute, destination, routeLabels, stops, stopLetterOffset))
        }
    }
    // Nuit : vrai fond de carte sombre (les calques de l'appli sont recréés).
    LaunchedEffect(styleKey) {
        val map = holder.map ?: return@LaunchedEffect
        if (holder.loadedStyle == styleKey) return@LaunchedEffect
        holder.loadedStyle = styleKey
        holder.detachStyle()
        loadStyle(map, styleKey, density.density, holder)
    }
    val currentPoiLabel by rememberUpdatedState(poiLabel)
    LaunchedEffect(holder.ready, poiLayer, poiLabel) {
        holder.style?.let { updatePoiIcons(it, poiLayer, currentPoiLabel) }
    }
    LaunchedEffect(holder.ready, maneuverArrow) { holder.style?.let { updateManeuverArrow(it, maneuverArrow) } }
    LaunchedEffect(holder.ready, incidents) { holder.style?.let { updateTraffic(it, incidents) } }
    LaunchedEffect(holder.ready, parkingZones) { holder.style?.let { updateZones(it, parkingZones) } }
    LaunchedEffect(holder.ready, night) {
        holder.style?.getLayer(NIGHT_LAYER)?.setProperties(
            PropertyFactory.visibility(if (night) Property.VISIBLE else Property.NONE),
        )
    }
    // Hors guidage : point bleu à chaque position. En guidage, la flèche glisse (effet ci-dessous).
    LaunchedEffect(holder.ready, userLocation, navigationMode) {
        if (!navigationMode) holder.style?.let { updateUserLocation(it, userLocation, false) }
    }
    LaunchedEffect(holder.ready, camera, routes, selectedRoute, paddingPx) {
        val map = holder.map ?: return@LaunchedEffect
        holder.followInitialized = false
        // En guidage, la caméra suit déjà la flèche image par image : pas d'animation concurrente.
        if (camera is MapCamera.Navigation && holder.shown != null) return@LaunchedEffect
        applyCamera(map, camera, routes.getOrNull(selectedRoute), paddingPx)
    }
    // Suivi de la position : la caméra accompagne chaque nouvelle position en mode suivi ou guidage.
    val currentRoute by rememberUpdatedState(routes.getOrNull(selectedRoute))
    LaunchedEffect(holder.ready, camera, userLocation, navigationMode) {
        val map = holder.map ?: return@LaunchedEffect
        val location = userLocation ?: return@LaunchedEffect
        if (navigationMode) {
            // Guidage : flèche et caméra avancent ensemble, image par image, jusqu'à la nouvelle position.
            val style = holder.style ?: return@LaunchedEffect
            glide(map, style, holder, camera as? MapCamera.Navigation, location) { currentRoute }
        } else {
            holder.shown = null
            follow(map, holder, camera, location)
        }
    }
    // « Ma position » : retour au zoom de suivi, même si la caméra suivait déjà.
    LaunchedEffect(recenterRequest) {
        if (recenterRequest == 0) return@LaunchedEffect
        val map = holder.map ?: return@LaunchedEffect
        val location = userLocation ?: return@LaunchedEffect
        holder.followInitialized = false
        follow(map, holder, if (camera is MapCamera.Navigation) camera else MapCamera.FollowUser, location)
    }
}

/**
 * Suivi fluide du guidage, comme dans les applis de navigation : entre deux positions GPS, la flèche continue
 * d'avancer à la vitesse et dans la direction mesurées (prédiction), et l'écart avec chaque nouvelle position
 * est rattrapé en douceur. Flèche et caméra bougent ensemble, image par image, sans retard ni saut.
 */
private suspend fun glide(
    map: MapLibreMap,
    style: Style,
    holder: MapHolder,
    camera: MapCamera.Navigation?,
    target: Location,
    route: () -> RouteGeometry?,
) {
    val from = holder.shown
    val onRoute = routeAnchor(route(), target)
    // Premier affichage, ou saut trop grand (nouvel itinéraire) : on se place directement.
    val far = from == null ||
        GeoMath.distanceMeters(
            GeoPoint(from.latitude, from.longitude),
            GeoPoint(target.latitude, target.longitude),
        ) > MAX_GLIDE_METERS
    val offsetLat = if (far) 0.0 else checkNotNull(from).latitude - target.latitude
    val offsetLon = if (far) 0.0 else checkNotNull(from).longitude - target.longitude
    val bearingOffset = if (far) 0f else bearingGap(checkNotNull(from), target)
    val speed = predictionSpeed(target)
    val start = withFrameNanos { it }
    while (true) {
        val elapsedS = (withFrameNanos { it } - start) / NANOS_PER_SECOND
        val ahead = speed * elapsedS.coerceAtMost(MAX_PREDICT_S)
        val remaining = 1.0 - (elapsedS / BLEND_S).coerceIn(0.0, 1.0)
        val base = onRoute?.let { (geometry, along) -> alongRoute(target, geometry, along + ahead) }
            ?: predicted(target, ahead)
        val shown = base.apply {
            latitude += offsetLat * remaining
            longitude += offsetLon * remaining
            if (base.hasBearing()) {
                bearing = (base.bearing + bearingOffset * remaining.toFloat() + FULL_TURN) % FULL_TURN
            }
        }
        holder.shown = shown
        updateUserLocation(style, shown, navigationMode = true)
        camera?.let { moveNavigationCamera(map, it, shown) }
        // Sans nouvelle position au bout de 1,5 s (signal faible), la flèche s'arrête : pas d'invention.
        if (elapsedS >= MAX_PREDICT_S) break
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
    if (point != ahead) bearing = GeoMath.bearingDegrees(point, ahead).toFloat()
}

/** Point situé [meters] devant [location], dans sa direction. */
private fun predicted(location: Location, meters: Double): Location = Location(location).apply {
    if (meters <= 0.0 || !location.hasBearing()) return@apply
    val rad = Math.toRadians(location.bearing.toDouble())
    latitude += meters * kotlin.math.cos(rad) / METERS_PER_DEGREE
    longitude += meters * kotlin.math.sin(rad) / (METERS_PER_DEGREE * kotlin.math.cos(Math.toRadians(latitude)))
}

private fun moveNavigationCamera(map: MapLibreMap, camera: MapCamera.Navigation, location: Location) {
    map.moveCamera(
        CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder()
                .target(location.toLatLng())
                // Le zoom (selon la vitesse) change en douceur, sans à-coup.
                .zoom(map.cameraPosition.zoom + (camera.zoom - map.cameraPosition.zoom) * ZOOM_EASING)
                .tilt(NAVIGATION_TILT)
                .bearing(if (location.hasBearing()) location.bearing.toDouble() else map.cameraPosition.bearing)
                .padding(0.0, map.height * NAVIGATION_TOP_PADDING_RATIO, 0.0, 0.0)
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
private const val METERS_PER_DEGREE = 111_320.0
private const val MAX_GLIDE_METERS = 150.0
private const val NANOS_PER_SECOND = 1_000_000_000.0
private const val HALF_TURN = 180f
private const val FULL_TURN = 360f

private fun follow(map: MapLibreMap, holder: MapHolder, camera: MapCamera, location: Location) {
    when (camera) {
        MapCamera.FollowUser -> {
            val zoom = if (holder.followInitialized) map.cameraPosition.zoom else FOLLOW_ZOOM
            holder.followInitialized = true
            map.animateCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder().target(location.toLatLng()).zoom(zoom).bearing(0.0).tilt(0.0).build(),
                ),
                FOLLOW_ANIMATION_MS,
            )
        }
        is MapCamera.Navigation -> map.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(location.toLatLng())
                    .zoom(camera.zoom)
                    .tilt(NAVIGATION_TILT)
                    .bearing(if (location.hasBearing()) location.bearing.toDouble() else map.cameraPosition.bearing)
                    // Position un peu en bas de l'écran : on voit mieux la route devant soi.
                    .padding(0.0, map.height * NAVIGATION_TOP_PADDING_RATIO, 0.0, 0.0)
                    .build(),
            ),
            NAVIGATION_ANIMATION_MS,
        )
        else -> Unit
    }
}

/** État de la carte native, vidé à la destruction de la vue pour ne rien retenir. */
@Stable
private class MapHolder {
    /** Position affichée par la flèche du guidage (prédite et lissée). */
    var shown: Location? = null
    var map: MapLibreMap? = null
        private set
    var style: Style? = null
        private set
    var ready by mutableStateOf(false)
        private set

    /** Le premier recentrage règle le zoom ; ensuite on garde le zoom choisi par l'utilisateur. */
    var followInitialized = false

    fun attach(map: MapLibreMap, style: Style) {
        this.map = map
        this.style = style
        ready = true
    }

    /** Adresse du fond de carte affiché (le changer recrée les calques). */
    var loadedStyle: String? = null

    fun detachStyle() {
        style = null
        ready = false
    }

    fun clear() {
        map = null
        style = null
        ready = false
    }
}

/** [source] : adresse d'un style en ligne, ou style JSON complet (carte hors ligne). */
private fun loadStyle(map: MapLibreMap, source: String, density: Float, holder: MapHolder) {
    val builder = if (source.trimStart().startsWith(
            "{",
        )
    ) {
        Style.Builder().fromJson(source)
    } else {
        Style.Builder().fromUri(source)
    }
    map.setStyle(builder) { style ->
        style.addImage(ARROW_IMAGE, navigationArrow(density))
        addLayers(style, density)
        holder.attach(map, style)
    }
}

/** Fonds de carte OpenFreeMap : clair le jour, sombre la nuit. */
const val OPEN_FREE_MAP_DARK_STYLE = "https://tiles.openfreemap.org/styles/dark"

private const val ROUTES_SOURCE = "masar-routes"
private const val STOPS_SOURCE = "masar-stops"
private const val PROPERTY_LEG = "leg"
private const val PROPERTY_NEXT = "next"
private const val DESTINATION_SOURCE = "masar-destination"
private const val USER_SOURCE = "masar-user"
private const val PROPERTY_SELECTED = "selected"
private const val PROPERTY_INDEX = "index"
private const val ROUTE_LABELS_SOURCE = "masar-route-labels"
private const val ROUTE_TOUCH_DP = 22f
private const val LABEL_START = 0.35
private const val LABEL_STEP = 0.12

/** Itinéraire touché sur la carte (zone de 22 dp autour du doigt), ou null. */
private fun routeIndexAt(map: MapLibreMap, latLng: org.maplibre.android.geometry.LatLng, density: Float): Int? {
    val point = map.projection.toScreenLocation(latLng)
    val r = ROUTE_TOUCH_DP * density
    val box = android.graphics.RectF(point.x - r, point.y - r, point.x + r, point.y + r)
    return map.queryRenderedFeatures(box, "masar-routes-alternatives", "masar-routes-selected")
        .firstNotNullOfOrNull { f -> f.getNumberProperty(PROPERTY_INDEX)?.toInt() }
}
private const val PROPERTY_ACCURACY = "accuracy"
private const val PROPERTY_BEARING = "bearing"
private const val PROPERTY_NAVIGATION = "navigation"
private const val ARROW_IMAGE = "masar-arrow"

@Suppress("MagicNumber", "LongMethod") // Épaisseurs et couleurs du style de carte.
private fun addLayers(style: Style, density: Float) {
    addNightLayer(style)
    addOptionalLayers(style)
    style.addSource(GeoJsonSource(ROUTES_SOURCE))
    style.addSource(GeoJsonSource(DESTINATION_SOURCE))
    style.addSource(GeoJsonSource(USER_SOURCE))
    val notSelected = Expression.eq(Expression.get(PROPERTY_SELECTED), Expression.literal(false))
    val selected = Expression.eq(Expression.get(PROPERTY_SELECTED), Expression.literal(true))
    style.addLayer(
        LineLayer("masar-routes-alternatives", ROUTES_SOURCE).withFilter(notSelected).withProperties(
            PropertyFactory.lineColor("#A9B4C8"),
            PropertyFactory.lineWidth(6f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ),
    )
    style.addLayer(
        LineLayer("masar-routes-casing", ROUTES_SOURCE).withFilter(selected).withProperties(
            PropertyFactory.lineColor(legColor("#1B4F9C", "#3F6FB0", "#6A8FC4")),
            PropertyFactory.lineWidth(12f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ),
    )
    style.addLayer(
        LineLayer("masar-routes-selected", ROUTES_SOURCE).withFilter(selected).withProperties(
            PropertyFactory.lineColor(legColor("#2F80ED", "#6BA3F2", "#A3C6F7")),
            PropertyFactory.lineWidth(8f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ),
    )
    style.addSource(GeoJsonSource(ROUTE_LABELS_SOURCE))
    style.addLayer(
        org.maplibre.android.style.layers.SymbolLayer("masar-route-labels", ROUTE_LABELS_SOURCE).withProperties(
            PropertyFactory.textField(Expression.get(PROPERTY_LABEL)),
            PropertyFactory.textFont(MAP_FONT),
            PropertyFactory.textSize(14f),
            PropertyFactory.textColor(
                Expression.switchCase(
                    selected,
                    Expression.color(android.graphics.Color.WHITE),
                    Expression.color(0xFF122140.toInt()),
                ),
            ),
            PropertyFactory.textHaloColor(
                Expression.switchCase(
                    selected,
                    Expression.color(0xFF2F80ED.toInt()),
                    Expression.color(android.graphics.Color.WHITE),
                ),
            ),
            PropertyFactory.textHaloWidth(4f),
            PropertyFactory.textAllowOverlap(true),
            PropertyFactory.symbolSortKey(
                Expression.switchCase(selected, Expression.literal(1), Expression.literal(0)),
            ),
        ),
    )
    style.addLayer(
        CircleLayer("masar-destination", DESTINATION_SOURCE).withProperties(
            PropertyFactory.circleRadius(9f),
            PropertyFactory.circleColor("#122140"),
            PropertyFactory.circleStrokeColor("#FFFFFF"),
            PropertyFactory.circleStrokeWidth(3f),
        ),
    )
    // Étapes et destination d'un trajet à plusieurs étapes : pastilles A, B, C…, la prochaine en orange.
    style.addSource(GeoJsonSource(STOPS_SOURCE))
    val next = Expression.eq(Expression.get(PROPERTY_NEXT), Expression.literal(true))
    style.addLayer(
        CircleLayer("masar-stops", STOPS_SOURCE).withProperties(
            PropertyFactory.circleRadius(14f),
            PropertyFactory.circleColor(
                Expression.switchCase(next, Expression.color(0xFFB9502B.toInt()), Expression.color(0xFF122140.toInt())),
            ),
            PropertyFactory.circleStrokeColor("#FFFFFF"),
            PropertyFactory.circleStrokeWidth(3f),
        ),
    )
    style.addLayer(
        SymbolLayer("masar-stops-letters", STOPS_SOURCE).withProperties(
            PropertyFactory.textField(Expression.get(PROPERTY_LABEL)),
            PropertyFactory.textFont(MAP_FONT),
            PropertyFactory.textSize(15f),
            PropertyFactory.textColor(android.graphics.Color.WHITE),
            PropertyFactory.textAllowOverlap(true),
            PropertyFactory.textIgnorePlacement(true),
        ),
    )
    // Position de l'utilisateur : halo de précision puis point, au-dessus de tout le reste.
    // Circulation, flèche de manœuvre et lieux : au-dessus du tracé, sous la position.
    addOverlayLayers(style, density)
    style.addLayer(
        CircleLayer("masar-user-accuracy", USER_SOURCE).withProperties(
            PropertyFactory.circleRadius(
                Expression.interpolate(
                    Expression.exponential(2f),
                    Expression.zoom(),
                    Expression.stop(
                        10,
                        Expression.product(Expression.get(PROPERTY_ACCURACY), Expression.literal(0.01f)),
                    ),
                    Expression.stop(20, Expression.product(Expression.get(PROPERTY_ACCURACY), Expression.literal(10f))),
                ),
            ),
            PropertyFactory.circleColor("#2F80ED"),
            PropertyFactory.circleOpacity(0.15f),
        ),
    )
    val navigating = Expression.eq(Expression.get(PROPERTY_NAVIGATION), Expression.literal(true))
    val browsing = Expression.eq(Expression.get(PROPERTY_NAVIGATION), Expression.literal(false))
    style.addLayer(
        CircleLayer("masar-user", USER_SOURCE).withFilter(browsing).withProperties(
            PropertyFactory.circleRadius(9f),
            PropertyFactory.circleColor("#2F80ED"),
            PropertyFactory.circleStrokeColor("#FFFFFF"),
            PropertyFactory.circleStrokeWidth(3f),
        ),
    )
    // Guidage : flèche orientée, posée à plat sur la carte inclinée.
    style.addLayer(
        SymbolLayer("masar-user-arrow", USER_SOURCE).withFilter(navigating).withProperties(
            PropertyFactory.iconImage(ARROW_IMAGE),
            PropertyFactory.iconRotate(Expression.get(PROPERTY_BEARING)),
            PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
            PropertyFactory.iconPitchAlignment(Property.ICON_PITCH_ALIGNMENT_MAP),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
        ),
    )
}

private const val ZONES_SOURCE = "masar-zones"
private const val PROPERTY_PRICE = "price"
private const val PROPERTY_LABEL = "label"

private fun addOptionalLayers(style: Style) {
    addZoneLayers(style)
}

@Suppress("MagicNumber")
private fun addZoneLayers(style: Style) {
    style.addSource(GeoJsonSource(ZONES_SOURCE))
    // Zones de stationnement : vert pour les moins chères, orange pour les plus chères.
    val priceColor = Expression.interpolate(
        Expression.linear(),
        Expression.get(PROPERTY_PRICE),
        Expression.stop(2, Expression.color("#2E7D32".toColorInt())),
        Expression.stop(4, Expression.color("#F9A825".toColorInt())),
        Expression.stop(6, Expression.color("#E65100".toColorInt())),
    )
    style.addLayer(
        FillLayer("masar-zones-fill", ZONES_SOURCE).withProperties(
            PropertyFactory.fillColor(priceColor),
            PropertyFactory.fillOpacity(0.16f),
        ),
    )
    style.addLayer(
        LineLayer("masar-zones-line", ZONES_SOURCE).withProperties(
            PropertyFactory.lineColor(priceColor),
            PropertyFactory.lineWidth(1.5f),
            PropertyFactory.lineOpacity(0.6f),
        ),
    )
    style.addLayer(
        SymbolLayer("masar-zones-label", ZONES_SOURCE).withProperties(
            PropertyFactory.textField(Expression.get(PROPERTY_LABEL)),
            PropertyFactory.textFont(MAP_FONT),
            PropertyFactory.textSize(13f),
            PropertyFactory.textColor("#122140"),
            PropertyFactory.textHaloColor("#FFFFFF"),
            PropertyFactory.textHaloWidth(2f),
        ).withProperties(PropertyFactory.symbolPlacement(Property.SYMBOL_PLACEMENT_POINT)),
    )
}

private fun updateZones(style: Style, zones: List<ParkingZone>) {
    val format = java.text.NumberFormat.getNumberInstance().apply { maximumFractionDigits = 2 }
    val features = zones.map { zone ->
        Feature.fromGeometry(
            Polygon.fromLngLats(listOf(zone.ring.map { Point.fromLngLat(it.longitude, it.latitude) })),
        ).apply {
            addNumberProperty(PROPERTY_PRICE, zone.eurosPerHour)
            addStringProperty(PROPERTY_LABEL, "Zone ${zone.zone} · ${format.format(zone.eurosPerHour)} €/h")
        }
    }
    style.getSourceAs<GeoJsonSource>(ZONES_SOURCE)?.setGeoJson(FeatureCollection.fromFeatures(features))
}

private const val NIGHT_SOURCE = "masar-night"
private const val NIGHT_LAYER = "masar-night"

/** Voile de nuit posé sous les libellés du fond de carte (les noms de rues restent lisibles). */
@Suppress("MagicNumber")
private fun addNightLayer(style: Style) {
    val world = Polygon.fromLngLats(
        listOf(
            listOf(
                Point.fromLngLat(-180.0, -85.0),
                Point.fromLngLat(180.0, -85.0),
                Point.fromLngLat(180.0, 85.0),
                Point.fromLngLat(-180.0, 85.0),
                Point.fromLngLat(-180.0, -85.0),
            ),
        ),
    )
    style.addSource(GeoJsonSource(NIGHT_SOURCE, Feature.fromGeometry(world)))
    val layer = FillLayer(NIGHT_LAYER, NIGHT_SOURCE).withProperties(
        PropertyFactory.fillColor("#0B1530"),
        PropertyFactory.fillOpacity(0.6f),
        PropertyFactory.visibility(Property.NONE),
    )
    val firstLabels = style.layers.firstOrNull { it is SymbolLayer }?.id
    if (firstLabels != null) style.addLayerBelow(layer, firstLabels) else style.addLayer(layer)
}

/** Ce que la carte dessine pour le trajet. */
private data class RoutesData(
    val routes: List<RouteGeometry>,
    val selectedRoute: Int,
    val destination: GeoPoint?,
    val labels: List<String>,
    val stops: List<GeoPoint>,
    val letterOffset: Int,
)

/** Tronçon 0 (vers la prochaine arrivée) bien marqué, les suivants de plus en plus clairs. */
private fun legColor(next: String, after: String, later: String): Expression = Expression.step(
    Expression.get(PROPERTY_LEG),
    Expression.color(next.toColorInt()),
    Expression.stop(1, Expression.color(after.toColorInt())),
    Expression.stop(2, Expression.color(later.toColorInt())),
)

private fun lineFeature(points: List<GeoPoint>): Feature =
    Feature.fromGeometry(LineString.fromLngLats(points.map { Point.fromLngLat(it.longitude, it.latitude) }))

private fun updateRoutes(style: Style, data: RoutesData) {
    val routes = data.routes
    val selectedRoute = data.selectedRoute
    // L'itinéraire sélectionné en dernier : il est dessiné au-dessus des autres ; découpé en tronçons aux étapes.
    val ordered = routes.withIndex().sortedBy { it.index == selectedRoute }
    val features = ordered.flatMap { (index, geometry) ->
        val legs = if (index == selectedRoute) RouteLegs.split(geometry, data.stops) else listOf(geometry.points)
        // Le dernier tronçon dessiné en premier : le prochain passe au-dessus aux croisements.
        legs.withIndex().reversed().map { (leg, points) ->
            lineFeature(points).apply {
                addBooleanProperty(PROPERTY_SELECTED, index == selectedRoute)
                addNumberProperty(PROPERTY_INDEX, index)
                addNumberProperty(PROPERTY_LEG, leg)
            }
        }
    }
    style.getSourceAs<GeoJsonSource>(ROUTES_SOURCE)?.setGeoJson(FeatureCollection.fromFeatures(features))
    // Étiquettes à des endroits différents de chaque tracé (pour qu'elles ne se chevauchent pas).
    val labelFeatures = if (routes.size > 1) {
        routes.mapIndexedNotNull { index, geometry ->
            val text = data.labels.getOrNull(index) ?: return@mapIndexedNotNull null
            val at = geometry.pointAt(geometry.lengthMeters * (LABEL_START + LABEL_STEP * index))
            Feature.fromGeometry(Point.fromLngLat(at.longitude, at.latitude)).apply {
                addStringProperty(PROPERTY_LABEL, text)
                addBooleanProperty(PROPERTY_SELECTED, index == selectedRoute)
                addNumberProperty(PROPERTY_INDEX, index)
            }
        }
    } else {
        emptyList()
    }
    style.getSourceAs<GeoJsonSource>(ROUTE_LABELS_SOURCE)?.setGeoJson(FeatureCollection.fromFeatures(labelFeatures))
    // Avec des étapes : pastilles lettrées pour les étapes et la destination ; sinon le point de destination.
    val lettered = data.stops.isNotEmpty() && data.destination != null
    val points = if (lettered) data.stops + listOfNotNull(data.destination) else emptyList()
    val stopFeatures = points.mapIndexed { i, point ->
        Feature.fromGeometry(Point.fromLngLat(point.longitude, point.latitude)).apply {
            addStringProperty(PROPERTY_LABEL, RouteLegs.letter(data.letterOffset + i))
            addBooleanProperty(PROPERTY_NEXT, i == 0)
        }
    }
    style.getSourceAs<GeoJsonSource>(STOPS_SOURCE)?.setGeoJson(FeatureCollection.fromFeatures(stopFeatures))
    val destinationFeatures = listOfNotNull(
        data.destination?.takeUnless {
            lettered
        }?.let { Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude)) },
    )
    style.getSourceAs<GeoJsonSource>(DESTINATION_SOURCE)
        ?.setGeoJson(FeatureCollection.fromFeatures(destinationFeatures))
}

private fun updateUserLocation(style: Style, location: Location?, navigationMode: Boolean) {
    val features = listOfNotNull(
        location?.let {
            Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude)).apply {
                addNumberProperty(PROPERTY_ACCURACY, if (it.hasAccuracy() && !navigationMode) it.accuracy else 0f)
                addNumberProperty(PROPERTY_BEARING, if (it.hasBearing()) it.bearing else 0f)
                addBooleanProperty(PROPERTY_NAVIGATION, navigationMode)
            }
        },
    )
    style.getSourceAs<GeoJsonSource>(USER_SOURCE)?.setGeoJson(FeatureCollection.fromFeatures(features))
}

private fun Location.toLatLng() = LatLng(latitude, longitude)

/** Flèche de navigation (dessinée une fois, ~2 Ko) : bleue, bord blanc, pointe vers le haut. */
@Suppress("MagicNumber")
private fun navigationArrow(density: Float): Bitmap {
    val size = (ARROW_SIZE_DP * density).toInt()
    val bitmap = createBitmap(size, size)
    val canvas = Canvas(bitmap)
    val path = android.graphics.Path().apply {
        moveTo(size * 0.5f, size * 0.08f)
        lineTo(size * 0.88f, size * 0.9f)
        lineTo(size * 0.5f, size * 0.7f)
        lineTo(size * 0.12f, size * 0.9f)
        close()
    }
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2F80ED.toInt() }
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = size * 0.07f
        strokeJoin = Paint.Join.ROUND
    }
    canvas.drawPath(path, fill)
    canvas.drawPath(path, stroke)
    return bitmap
}

private const val ARROW_SIZE_DP = 44

private const val FOLLOW_ZOOM = 15.0
const val NAVIGATION_ZOOM = 16.5
private const val NAVIGATION_TILT = 50.0
private const val NAVIGATION_TOP_PADDING_RATIO = 0.4
private const val FIT_ANIMATION_MS = 600
private const val FOLLOW_ANIMATION_MS = 500
private const val NAVIGATION_ANIMATION_MS = 900

private data class PixelPadding(val left: Int, val top: Int, val right: Int, val bottom: Int)

private fun applyCamera(map: MapLibreMap, camera: MapCamera, selected: RouteGeometry?, padding: PixelPadding) {
    when (camera) {
        is MapCamera.Fixed -> map.cameraPosition = CameraPosition.Builder()
            .target(LatLng(camera.center.latitude, camera.center.longitude))
            .zoom(camera.zoom)
            .build()
        MapCamera.FitRoutes -> {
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
        // Suivi et guidage : gérés à chaque position (voir MasarMap) ; mode libre : on ne touche à rien.
        MapCamera.FollowUser, is MapCamera.Navigation, MapCamera.Free -> Unit
    }
}
