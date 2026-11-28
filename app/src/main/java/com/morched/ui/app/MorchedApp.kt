package com.morched.ui.app

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.morched.R
import com.morched.core.geo.GeoPoint
import com.morched.navigation.NavigationState
import com.morched.ui.home.HomeScreen
import com.morched.ui.map.MapCamera
import com.morched.ui.map.MorchedMap
import com.morched.ui.navigation.NavigationScreen
import com.morched.ui.preview.PreviewPanelHeight
import com.morched.ui.preview.PreviewScreen
import com.morched.ui.search.SearchScreen

/** Vue initiale couvrant la France et la Tunisie, avant le premier signal GPS. */
private val INITIAL_CENTER = GeoPoint(latitude = 42.0, longitude = 6.0)
private const val INITIAL_ZOOM = 3.8

/**
 * Racine de l'interface : une seule carte pour toute l'appli (pas de recréation coûteuse entre écrans),
 * les écrans se superposent à elle.
 */
@Composable
fun MorchedApp(viewModel: MainViewModel) {
    val context = LocalContext.current
    val screen by viewModel.screen.collectAsStateWithLifecycle()
    val hasPermission by viewModel.locationPermission.collectAsStateWithLifecycle()
    val userLocation by viewModel.userLocation.collectAsStateWithLifecycle()
    val navigation by viewModel.navigationState.collectAsStateWithLifecycle()
    val search by viewModel.search.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val options by viewModel.routeOptions.collectAsStateWithLifecycle()

    var following by rememberSaveable { mutableStateOf(true) }
    var askedPermission by rememberSaveable { mutableStateOf(false) }

    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.onLocationPermissionResult(it[Manifest.permission.ACCESS_FINE_LOCATION] == true)
    }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val requestLocation = {
        locationLauncher.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
        )
    }

    LaunchedEffect(Unit) {
        if (!hasPermission && !askedPermission) {
            askedPermission = true
            requestLocation()
        }
    }
    // Revient en mode « suivi » à chaque changement d'écran.
    LaunchedEffect(screen::class) { following = true }

    BackHandler(enabled = screen is Screen.Search || screen is Screen.Preview) { viewModel.back() }

    val isNavigating = screen is Screen.Navigation
    val activeNavigation = navigation as? NavigationState.Active
    val preview = screen as? Screen.Preview

    val mapLocation: Location? = if (isNavigating && activeNavigation?.progress != null) {
        val progress = activeNavigation.progress
        remember(progress) {
            Location("morched").apply {
                latitude = progress.position.latitude
                longitude = progress.position.longitude
                progress.bearingDegrees?.let { bearing = it }
            }
        }
    } else {
        userLocation
    }

    val camera = when {
        !following -> MapCamera.Free
        isNavigating -> MapCamera.Navigation
        preview != null && preview.routes.isNotEmpty() -> MapCamera.FitRoutes
        userLocation != null -> MapCamera.FollowUser
        else -> MapCamera.Fixed(INITIAL_CENTER, INITIAL_ZOOM)
    }
    val routes = when {
        isNavigating -> listOfNotNull(activeNavigation?.route?.geometry)
        preview != null -> preview.routes.map { it.geometry }
        else -> emptyList()
    }
    val destination = when {
        isNavigating -> activeNavigation?.destination?.location
        preview != null -> preview.destination.location
        else -> null
    }
    val mapDescription = stringResource(R.string.map_description)

    Box(modifier = Modifier.fillMaxSize()) {
        MorchedMap(
            camera = camera,
            userLocation = mapLocation,
            routes = routes,
            selectedRoute = if (isNavigating) 0 else preview?.selected ?: 0,
            destination = destination,
            contentPadding = PaddingValues(
                start = 48.dp,
                end = 48.dp,
                top = 120.dp,
                bottom = if (preview != null) PreviewPanelHeight + 24.dp else 48.dp,
            ),
            onUserMovedMap = { following = false },
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = mapDescription },
        )

        when (val current = screen) {
            Screen.Home -> HomeScreen(
                hasLocationPermission = hasPermission,
                showRecenter = !following,
                onSearchClick = { viewModel.openSearch() },
                onHomeClick = { viewModel.onShortcut(SearchTarget.HOME) },
                onWorkClick = { viewModel.onShortcut(SearchTarget.WORK) },
                onHomeLongClick = { viewModel.openSearch(SearchTarget.HOME) },
                onWorkLongClick = { viewModel.openSearch(SearchTarget.WORK) },
                onRecenter = { following = true },
                onRequestPermission = requestLocation,
            )
            is Screen.Search -> SearchScreen(
                target = current.target,
                state = search,
                history = history,
                userLocation = userLocation,
                onQueryChange = viewModel::onQueryChange,
                onPlaceSelected = viewModel::onPlaceSelected,
                onRemoveHistory = viewModel::removeFromHistory,
                onBack = { viewModel.back() },
            )
            is Screen.Preview -> PreviewScreen(
                state = current,
                options = options,
                onSelectRoute = viewModel::selectRoute,
                onOptionsChange = viewModel::setRouteOptions,
                onStart = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    viewModel.startNavigation()
                },
                onRetry = viewModel::retryRoutes,
                onBack = { viewModel.back() },
                onInteraction = viewModel::cancelCountdown,
            )
            Screen.Navigation -> NavigationScreen(
                state = navigation,
                showRecenter = !following,
                onRecenter = { following = true },
                onToggleVoice = viewModel::toggleVoice,
                onStop = viewModel::stopNavigation,
                onFinish = viewModel::finishArrival,
            )
        }

        if (screen is Screen.Home) {
            Text(
                text = stringResource(R.string.map_attribution),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .safeDrawingPadding()
                    .padding(top = 140.dp, end = 12.dp),
            )
        }
    }
}
