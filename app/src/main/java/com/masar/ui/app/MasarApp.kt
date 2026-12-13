package com.masar.ui.app

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import android.provider.ContactsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.masar.R
import com.masar.core.crash.CrashLog
import com.masar.core.geo.GeoPoint
import com.masar.core.geo.RouteGeometry
import com.masar.core.power.BackgroundRestrictions
import com.masar.data.external.ExternalDestinationParser
import com.masar.data.notes.RoadNoteType
import com.masar.data.places.PoiCategory
import com.masar.data.prefs.NightMode
import com.masar.navigation.NavigationState
import com.masar.navigation.RouteProgress
import com.masar.navigation.tunnel.BeaconStatus
import com.masar.ui.components.UpdateBanner
import com.masar.ui.format.Formatters
import com.masar.ui.home.HomeActions
import com.masar.ui.home.HomeCards
import com.masar.ui.home.HomeScreen
import com.masar.ui.layers.LayersSheet
import com.masar.ui.map.MapCamera
import com.masar.ui.map.MasarMap
import com.masar.ui.map.OPEN_FREE_MAP_DARK_STYLE
import com.masar.ui.map.OPEN_FREE_MAP_STYLE
import com.masar.ui.map.maneuverArrowPoints
import com.masar.ui.map.rememberPoiPriceLabel
import com.masar.ui.navigation.NavigationActions
import com.masar.ui.navigation.NavigationScreen
import com.masar.ui.navigation.rememberTunnelBluetooth
import com.masar.ui.places.PlaceDetailsContext
import com.masar.ui.places.PlacesScreen
import com.masar.ui.places.label
import com.masar.ui.prayer.PrayerScreen
import com.masar.ui.preview.PreviewPanelHeight
import com.masar.ui.preview.PreviewScreen
import com.masar.ui.search.SearchScreen
import com.masar.ui.settings.OfflineDataState
import com.masar.ui.settings.OfflineMapsState
import com.masar.ui.settings.SettingsScreen
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.launch

/** Vue initiale couvrant la France et la Tunisie, avant le premier signal GPS. */
private val INITIAL_CENTER = GeoPoint(latitude = 42.0, longitude = 6.0)
private const val INITIAL_ZOOM = 3.8
private const val MINUTES_PER_HOUR = 60

/**
 * Racine de l'interface : une seule carte pour toute l'appli (pas de recréation coûteuse entre écrans),
 * les écrans se superposent à elle.
 */
@Composable
fun MasarApp(viewModel: MainViewModel, onLanguage: (com.masar.core.locale.AppLanguage) -> Unit = {}) {
    val context = LocalContext.current
    val screen by viewModel.screen.collectAsStateWithLifecycle()
    val walkAfterParking by viewModel.walkAfterParking.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val online by viewModel.online.collectAsStateWithLifecycle()
    val hasPermission by viewModel.locationPermission.collectAsStateWithLifecycle()
    val userLocation by viewModel.userLocation.collectAsStateWithLifecycle()
    val navigation by viewModel.navigationState.collectAsStateWithLifecycle()
    val search by viewModel.search.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val options by viewModel.routeOptions.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val settingsLoaded by viewModel.settingsLoaded.collectAsStateWithLifecycle()
    val simulation by viewModel.simulation.collectAsStateWithLifecycle()
    val traces by viewModel.traces.collectAsStateWithLifecycle()
    val zfeAhead by viewModel.zfeAhead.collectAsStateWithLifecycle()
    val tripQuality by viewModel.tripQuality.collectAsStateWithLifecycle()
    val parkedCar by viewModel.parkedCar.collectAsStateWithLifecycle()
    val picked by viewModel.picked.collectAsStateWithLifecycle()
    val prayer by viewModel.prayer.collectAsStateWithLifecycle()
    val appointment by viewModel.appointment.collectAsStateWithLifecycle()
    val voiceEnabled by viewModel.voiceEnabled.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val beacons by viewModel.beacons.collectAsStateWithLifecycle()
    val packCatalog by viewModel.packCatalog.collectAsStateWithLifecycle()
    val installedPacks by viewModel.installedPacks.collectAsStateWithLifecycle()
    val downloadingPack by viewModel.downloadingPack.collectAsStateWithLifecycle()
    val packError by viewModel.packError.collectAsStateWithLifecycle()
    val mapLayers by viewModel.mapLayers.collectAsStateWithLifecycle()
    val mosqueSchedules by viewModel.mosqueSchedules.collectAsStateWithLifecycle()
    val poiLabel = rememberPoiPriceLabel(settings.fuelType)
    val favoriteEtas by viewModel.favoriteEtas.collectAsStateWithLifecycle()
    val launchSuggestion by viewModel.launchSuggestion.collectAsStateWithLifecycle()
    // Le widget d'écran d'accueil reprend les derniers temps de trajet calculés.
    LaunchedEffect(favoriteEtas) {
        val (homeSeconds, workSeconds) = favoriteEtas
        if (homeSeconds != null || workSeconds != null) {
            com.masar.widget.FavoritesWidget.update(
                context,
                homeSeconds?.let { Formatters.duration(context, it) },
                workSeconds?.let { Formatters.duration(context, it) },
            )
        }
    }
    val prayerStop by viewModel.prayerStop.collectAsStateWithLifecycle()
    val routeChoices by viewModel.routeChoices.collectAsStateWithLifecycle()
    val overviewRequest by viewModel.overviewRequest.collectAsStateWithLifecycle()
    val arrivalParking by viewModel.arrivalParking.collectAsStateWithLifecycle()
    val backupMessage by viewModel.backupMessage.collectAsStateWithLifecycle()
    val restStop by viewModel.restStop.collectAsStateWithLifecycle()
    val tripSummary by viewModel.tripSummary.collectAsStateWithLifecycle()
    val mapErrorSent by viewModel.mapErrorSent.collectAsStateWithLifecycle()
    val update by viewModel.update.collectAsStateWithLifecycle()
    val updateCheckResult by viewModel.updateCheckResult.collectAsStateWithLifecycle()
    // Sauvegarde : fichier choisi par l'utilisateur (Drive, téléchargements…), écrit et lu hors du fil principal.
    val backupScope = rememberCoroutineScope()
    // Bandeau « Supprimé · Annuler » après une suppression.
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    val undoLabel = stringResource(R.string.undo)
    val carForgotten = stringResource(R.string.car_forgotten)
    val favoriteRemoved = stringResource(R.string.favorite_removed, "\u0000")
    val mapErrorText = stringResource(if (mapErrorSent == true) R.string.map_error_sent else R.string.map_error_failed)
    // Mise à jour : une vérification par jour au démarrage ; résultat de « Vérifier » dans les réglages.
    // À chaque retour dans l'appli : vérification (6 h au plus) et reprise après l'autorisation d'installer.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) viewModel.onAppResumed()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val checkMessages = mapOf(
        UpdateCheckResult.CHECKING to stringResource(R.string.update_checking),
        UpdateCheckResult.UP_TO_DATE to stringResource(R.string.update_up_to_date),
        UpdateCheckResult.FAILED to stringResource(R.string.update_check_failed),
    )
    LaunchedEffect(updateCheckResult) {
        val result = updateCheckResult ?: return@LaunchedEffect
        snackbar.currentSnackbarData?.dismiss()
        if (result != UpdateCheckResult.CHECKING) viewModel.updateCheckShown()
        // Version trouvée : le bandeau « Mettre à jour » apparaît en bas, pas de message par-dessus.
        checkMessages[result]?.let { snackbar.showSnackbar(it) }
    }
    LaunchedEffect(mapErrorSent) {
        if (mapErrorSent != null) {
            snackbar.showSnackbar(mapErrorText)
            viewModel.mapErrorShown()
        }
    }
    fun undoable(message: String, onUndo: () -> Unit, onConfirm: () -> Unit = {}) {
        backupScope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message,
                actionLabel = undoLabel,
                duration = androidx.compose.material3.SnackbarDuration.Short,
            )
            if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) onUndo() else onConfirm()
        }
    }
    val backupSaver =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            uri ?: return@rememberLauncherForActivityResult
            val text = viewModel.exportData()
            backupScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } }
            }
        }
    val backupOpener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        backupScope.launch {
            val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                }.getOrNull()
            }
            viewModel.restore(text)
        }
    }
    val carPhotoVersion by viewModel.carPhotoVersion.collectAsStateWithLifecycle()
    val carPhotoLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture(), viewModel::onCarPhotoTaken)
    // Micro : reconnaissance vocale d'Android (hors ligne si la langue est téléchargée sur le téléphone).
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.getStringArrayListExtra(
            android.speech.RecognizerIntent.EXTRA_RESULTS,
        )?.firstOrNull()?.let(viewModel::onVoice)
    }
    val voicePrompt = stringResource(R.string.voice_prompt)
    val startVoice: () -> Unit = {
        runCatching {
            voiceLauncher.launch(
                Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(
                        android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                    )
                    .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, voicePrompt),
            )
        }
    }
    val trips by viewModel.trips.collectAsStateWithLifecycle()
    val mapCatalog by viewModel.mapCatalog.collectAsStateWithLifecycle()
    val installedMaps by viewModel.installedMaps.collectAsStateWithLifecycle()
    val downloadingMap by viewModel.downloadingMap.collectAsStateWithLifecycle()
    val offlineStyle by viewModel.offlineStyle.collectAsStateWithLifecycle()
    var showLayers by rememberSaveable { mutableStateOf(false) }
    val importPack = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importPack)
    }
    val locationEnabled by viewModel.locationEnabled.collectAsStateWithLifecycle()
    val isNight by viewModel.isNight.collectAsStateWithLifecycle()
    val jamGain by viewModel.jamGain.collectAsStateWithLifecycle()
    val lowVolume by viewModel.volume.low.collectAsStateWithLifecycle()

    var following by rememberSaveable { mutableStateOf(true) }
    var recenterRequest by remember { mutableIntStateOf(0) }
    var askedPermission by rememberSaveable { mutableStateOf(false) }
    var clipboardAddress by remember { mutableStateOf<String?>(null) }
    var dismissedClipboard by rememberSaveable { mutableStateOf<String?>(null) }

    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.onLocationPermissionResult(it[Manifest.permission.ACCESS_FINE_LOCATION] == true)
    }
    val navigationPermissionsLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.updateSettings { it.copy(wakeWordEnabled = true) }
    }
    // « OK Masar » : écoute pendant le guidage, appli à l'écran, micro autorisé, batterie pas trop faible.
    val batteryLow by viewModel.batteryLow.collectAsStateWithLifecycle()
    val wakeWordOn = settings.wakeWordEnabled &&
        !batteryLow &&
        screen is Screen.Navigation &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    var wakeListening by remember { mutableStateOf(false) }
    if (wakeWordOn) {
        androidx.lifecycle.compose.LifecycleResumeEffect(settings.wakeWordSensitive) {
            val listener = WakeWordListener(
                context,
                java.util.Locale.getDefault().toLanguageTag(),
                busy = { viewModel.voiceBusy },
                onCommand = viewModel::onVoice,
                onCalled = viewModel::onWakeWord,
                sensitive = settings.wakeWordSensitive,
            )
            wakeListening = listener.start()
            if (!wakeListening) {
                com.masar.core.crash.DiagnosticLog.add("OK Masar indisponible (reconnaissance hors ligne absente)")
                android.widget.Toast.makeText(context, R.string.wake_word_unavailable, android.widget.Toast.LENGTH_LONG)
                    .show()
            }
            onPauseOrDispose {
                listener.stop()
                wakeListening = false
            }
        }
    }
    val calendarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.updateSettings { it.copy(calendarEnabled = granted) }
    }
    val contactLauncher = rememberLauncherForActivityResult(PickPostalAddress()) { uri ->
        uri?.let(viewModel::onContactPicked)
    }
    // Au début du guidage (bouton ou départ automatique) : notification du guidage en arrière-plan.
    val navigationStarted = screen is Screen.Navigation
    LaunchedEffect(navigationStarted) {
        val missing = navigationPermissions().filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (navigationStarted && missing.isNotEmpty()) navigationPermissionsLauncher.launch(missing.toTypedArray())
    }
    val tunnelBluetooth = rememberTunnelBluetooth(navigation, settings.tunnelBeaconsEnabled)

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
    // Au retour dans l'appli : rendez-vous à jour et adresse éventuellement copiée (FEATURES M4, M6).
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshLocationStatus()
        viewModel.refreshAppointment()
        clipboardAddress = if (settings.clipboardEnabled) readClipboardAddress(context) else null
    }
    // Revient en mode « suivi » à chaque changement d'écran.
    LaunchedEffect(screen::class) { following = true }

    BackHandler(enabled = screen !is Screen.Home && screen !is Screen.Navigation) { viewModel.back() }

    val isNavigating = screen is Screen.Navigation
    // Carte déplacée à la main pendant le guidage : retour au suivi 10 s après le dernier geste.
    var mapGestures by remember { mutableIntStateOf(0) }
    LaunchedEffect(mapGestures, isNavigating) {
        if (isNavigating && !following) {
            kotlinx.coroutines.delay(AUTO_RECENTER_MS)
            following = true
            recenterRequest += 1
        }
    }
    val activeNavigation = navigation as? NavigationState.Active
    val preview = screen as? Screen.Preview

    val mapLocation: Location? = if (isNavigating && activeNavigation?.progress != null) {
        val progress = activeNavigation.progress
        remember(progress) {
            Location("masar").apply {
                latitude = progress.position.latitude
                longitude = progress.position.longitude
                progress.bearingDegrees?.let { bearing = it }
                // Vitesse : la carte prédit la position entre deux mesures GPS (suivi sans retard).
                progress.speedKmh?.let { speed = it / KMH_PER_MPS }
            }
        }
    } else {
        userLocation
    }

    // Écran allumé pendant le guidage (réglage) ; sinon la voix et la notification continuent écran éteint.
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(isNavigating, settings.keepScreenOn) {
        view.keepScreenOn = isNavigating && settings.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }
    // Vue d'ensemble : tout le trajet restant pendant 10 s, puis retour au guidage.
    var overview by remember { mutableStateOf(false) }
    LaunchedEffect(overviewRequest) {
        if (overviewRequest == 0) return@LaunchedEffect
        overview = true
        kotlinx.coroutines.delay(OVERVIEW_MS)
        overview = false
    }

    val camera = when {
        !following -> MapCamera.Free
        isNavigating && overview -> MapCamera.FitRoutes
        isNavigating -> MapCamera.Navigation(navigationZoom(activeNavigation?.progress))
        preview != null && preview.routes.isNotEmpty() -> MapCamera.FitRoutes
        userLocation != null -> MapCamera.FollowUser
        else -> MapCamera.Fixed(INITIAL_CENTER, INITIAL_ZOOM)
    }
    val routes = when {
        // Guidage : seule la route restante est dessinée (la portion parcourue s'efface).
        isNavigating -> listOfNotNull(activeNavigation?.let { remainingGeometry(it) })
        preview != null -> preview.routes.map { it.geometry }
        else -> emptyList()
    }
    val destination = when {
        isNavigating -> activeNavigation?.destination?.location
        preview != null -> preview.destination.location
        else -> null
    }
    val mapDescription = stringResource(R.string.map_description)
    val landscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    // Toucher la carte replie le panneau de l'aperçu ouvert (comme dans les applis de cartes).
    var mapTaps by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val share = { text: String -> shareText(context, text) }
    val onMyLocation: () -> Unit = {
        if (!hasPermission) requestLocation()
        following = true
        recenterRequest += 1
    }

    Box(modifier = Modifier.fillMaxSize()) {
        MasarMap(
            camera = camera,
            userLocation = mapLocation,
            routes = routes,
            selectedRoute = if (isNavigating) 0 else preview?.selected ?: 0,
            destination = destination,
            contentPadding = PaddingValues(
                // Paysage en guidage : le bandeau occupe la gauche, la flèche se place dans la zone libre.
                start = if (isNavigating && landscape) LANDSCAPE_MAP_START else 48.dp,
                // Paysage en guidage : la colonne de boutons occupe le bord droit.
                end = if (isNavigating && landscape) LANDSCAPE_MAP_END else 48.dp,
                top = 120.dp,
                bottom = when {
                    preview != null -> PreviewPanelHeight + 24.dp
                    isNavigating && landscape -> LANDSCAPE_MAP_BOTTOM
                    else -> 48.dp
                },
            ),
            onUserMovedMap = {
                following = false
                mapGestures += 1
            },
            recenterRequest = recenterRequest,
            navigationMode = isNavigating,
            poiLayer = mapLayers.pois,
            parkingZones = mapLayers.zones,
            poiLabel = poiLabel,
            maneuverArrow = activeNavigation?.takeIf { isNavigating }?.let { maneuverArrowPoints(it) }.orEmpty(),
            vigilanceZones = com.masar.ui.map.rememberVigilancePoints(activeNavigation?.takeIf { isNavigating }),
            // ZFE interdite à ma vignette sur le trajet proposé : contour rouge sur la carte.
            lowEmissionZone = preview?.zfe?.zone?.rings.orEmpty(),
            incidents = (if (isNavigating) activeNavigation?.incidents else preview?.traffic?.incidents)
                .orEmpty().map { it.incident },
            styleUrl = if (isNight) OPEN_FREE_MAP_DARK_STYLE else OPEN_FREE_MAP_STYLE,
            styleJson = offlineStyle,
            routeLabels = if (isNavigating) {
                emptyList()
            } else {
                preview?.routes.orEmpty().mapIndexed { index, route ->
                    listOfNotNull(
                        com.masar.ui.format.Formatters.duration(context, route.durationSeconds),
                        preview?.costs?.getOrNull(index)?.let {
                            com.masar.ui.format.Formatters.money(context, it.total, it.currency)
                        },
                    ).joinToString(" · ")
                }
            },
            onRouteClick = if (!isNavigating && (preview?.routes?.size ?: 0) > 1) viewModel::selectRoute else null,
            onMapClick = { mapTaps++ },
            // Appui long : choisir un point (pas pendant la recherche, qui couvre la carte).
            onMapLongClick = if (screen is Screen.Search) null else viewModel::pickPoint,
            pickedPoint = picked?.point,
            stops = when {
                isNavigating -> activeNavigation?.stops.orEmpty().map { it.location }
                else -> preview?.stops.orEmpty().map { it.location }
            },
            stopLetterOffset = if (isNavigating) activeNavigation?.stopsPassed ?: 0 else 0,
            // Nuit : selon le soleil, ou automatiquement dans un tunnel / sans GPS (FEATURES C5, H1).
            night = isNight ||
                (
                    settings.nightMode == NightMode.AUTO &&
                        isNavigating &&
                        activeNavigation?.inTunnel == true
                    ),
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = mapDescription },
        )

        when (val current = screen) {
            Screen.Home -> HomeScreen(
                hasLocationPermission = hasPermission,
                locationEnabled = locationEnabled,
                waitingForFix = hasPermission && locationEnabled && userLocation == null,
                onOpenLocationSettings = {
                    context.startActivity(
                        Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                },
                cards = HomeCards(
                    favorites = favorites,
                    suggestion = launchSuggestion?.let { (place, eta) ->
                        listOfNotNull(
                            when (place) {
                                viewModel.home.value -> stringResource(R.string.shortcut_home)
                                viewModel.work.value -> stringResource(R.string.shortcut_work)
                                else -> place.name
                            },
                            eta?.let { Formatters.duration(context, it) },
                        ).joinToString(" · ")
                    },
                    homeEta = favoriteEtas.first?.let { Formatters.duration(context, it) },
                    workEta = favoriteEtas.second?.let { Formatters.duration(context, it) },
                    nextPrayerLabel = prayer?.next?.let { next ->
                        stringResource(
                            R.string.home_next_prayer,
                            stringResource(next.prayer.label()),
                            next.time.toLocalTime().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)),
                            untilText(next.time),
                        )
                    },
                    appointmentLabel = appointment?.let {
                        stringResource(
                            R.string.home_appointment,
                            it.title,
                            android.text.format.DateFormat.getTimeFormat(
                                context,
                            ).format(java.util.Date(it.beginMillis)),
                        )
                    },
                    hasParkedCar = parkedCar != null,
                    clipboardAddress = clipboardAddress?.takeIf { it != dismissedClipboard },
                ),
                actions = HomeActions(
                    onFavorite = viewModel::goToFavorite,
                    onRemoveFavorite = { place ->
                        val index = viewModel.removeFavorite(place)
                        undoable(favoriteRemoved.replace("\u0000", place.name), onUndo = {
                            viewModel.restoreFavorite(place, index)
                        })
                    },
                    onAddFavorite = { viewModel.openSearch(SearchTarget.FAVORITE) },
                    onPrayer = viewModel::openPrayer,
                    onAppointment = { appointment?.let(viewModel::goToAppointment) },
                    onCar = viewModel::goToCar,
                    onForgetCar = {
                        viewModel.forgetCar()?.let { car ->
                            undoable(carForgotten, onUndo = {
                                viewModel.restoreCar(car)
                            }, onConfirm = viewModel::confirmForgetCar)
                        }
                    },
                    onClipboardGo = {
                        clipboardAddress?.let {
                            dismissedClipboard = it
                            viewModel.goToQuery(it)
                        }
                    },
                    onClipboardDismiss = { dismissedClipboard = clipboardAddress },
                    onAroundMe = { viewModel.openPlaces(PlacesMode.AROUND_ME, PoiCategory.FUEL) },
                    onEmergency = viewModel::emergency,
                    onSettings = viewModel::openSettings,
                    onLayers = { showLayers = true },
                    onSuggestion = viewModel::acceptSuggestion,
                    onDismissSuggestion = viewModel::dismissSuggestion,
                    onVoice = startVoice,
                ),
                onSearchClick = { viewModel.openSearch() },
                onHomeClick = { viewModel.onShortcut(SearchTarget.HOME) },
                onWorkClick = { viewModel.onShortcut(SearchTarget.WORK) },
                onHomeLongClick = { viewModel.openSearch(SearchTarget.HOME) },
                onWorkLongClick = { viewModel.openSearch(SearchTarget.WORK) },
                onRecenter = onMyLocation,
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
                onCategory = { viewModel.openPlaces(PlacesMode.AROUND_ME, it) },
                onPickContact = { contactLauncher.launch(Unit) },
                onAddStop = viewModel::addSearchStop.takeIf {
                    current.target == SearchTarget.DESTINATION &&
                        settings.shows(com.masar.data.prefs.OptionalFeature.STOPS)
                },
                onRemovePendingStop = viewModel::removeSearchStop,
            )
            is Screen.Preview -> PreviewScreen(
                state = current,
                options = options,
                onSelectRoute = viewModel::selectRoute,
                onOptionsChange = viewModel::setRouteOptions,
                onStart = viewModel::startNavigation,
                onRetry = viewModel::retryRoutes,
                onBack = { viewModel.back() },
                onInteraction = viewModel::cancelCountdown,
                onParking = { viewModel.openPlaces(PlacesMode.AROUND_DESTINATION, PoiCategory.PARKING) },
                onParkAt = viewModel::parkAt,
                onAlongRoute = { category -> viewModel.openPlaces(PlacesMode.ALONG_ROUTE, category) },
                onRemoveStop = viewModel::removePreviewStop,
                onAvoidZfe = viewModel::avoidZfe,
                showMapTip = TIP_MAP_ROUTES !in settings.tipsSeen,
                onMapTipSeen = { viewModel.tipSeen(TIP_MAP_ROUTES) },
                autonomyKm = settings.autonomyKm,
                carPhoto = viewModel.carPhoto.file.takeIf {
                    current.mode == com.masar.data.routing.TravelMode.WALK &&
                        current.destination == parkedCar &&
                        viewModel.carPhoto.exists()
                },
                carPhotoVersion = carPhotoVersion,
                onMyLocation = onMyLocation,
                collapseRequest = mapTaps,
                helpers = com.masar.ui.preview.PreviewHelpers(
                    electric = settings.electric,
                    showCo2 = settings.shows(com.masar.data.prefs.OptionalFeature.CO2),
                    showStops = settings.shows(com.masar.data.prefs.OptionalFeature.STOPS),
                    canOptimize = viewModel.canOptimize(current),
                    onAddStop = viewModel::searchStop,
                    onOptimize = viewModel::optimizeStops,
                    onMove = viewModel::moveStop,
                    onReverse = viewModel::reverseStops,
                    onDownload = viewModel::downloadForRoute,
                ),
            )
            Screen.Navigation -> NavigationScreen(
                state = navigation,
                speedDisplay = settings.speedDisplay,
                onEnableBluetooth = tunnelBluetooth,
                prayerStop = prayerStop,
                routeChoices = routeChoices,
                arrivalParking = arrivalParking,
                nextPrayer = prayer?.next,
                actions = NavigationActions(
                    onRecenter = onMyLocation,
                    onToggleVoice = viewModel::toggleVoice,
                    onStop = viewModel::stopNavigation,
                    onFinish = viewModel::finishArrival,
                    onReport = viewModel::report,
                    onUndoReport = viewModel::undoReport,
                    onNoteAnswer = viewModel::answerNotePrompt,
                    onAlongRoute = {
                        viewModel.openPlaces(
                            PlacesMode.ALONG_ROUTE,
                            if (settings.electric) PoiCategory.CHARGING else PoiCategory.FUEL,
                        )
                    },
                    onMosqueBeforePrayer = { viewModel.openPlaces(PlacesMode.ALONG_ROUTE, PoiCategory.MOSQUE, it) },
                    onCheapestFuel = {
                        viewModel.openPlaces(
                            PlacesMode.ALONG_ROUTE,
                            if (settings.electric) PoiCategory.CHARGING else PoiCategory.FUEL,
                            sort = com.masar.data.places.ParkingSort.CHEAPEST,
                        )
                    },
                    onPrayerStop = viewModel::answerPrayerStop,
                    onRepeat = viewModel::repeatInstruction,
                    leftHanded = settings.leftHanded,
                    simpleMode = settings.simpleMode,
                    showRepeatTip = TIP_REPEAT !in settings.tipsSeen,
                    onRepeatTipSeen = { viewModel.tipSeen(TIP_REPEAT) },
                    onOtherRoutes = viewModel::showRouteChoices,
                    onChangeDestination = viewModel::changeDestination,
                    onChooseRoute = viewModel::chooseRoute,
                    onOverview = viewModel::showOverview,
                    onArrivalParking = viewModel::answerArrivalParking,
                    walkTo = walkAfterParking,
                    onWalkTo = viewModel::walkToDestination,
                    onCarPhoto = { runCatching { carPhotoLauncher.launch(viewModel.carPhoto.captureUri()) } },
                    onTicketReminder = viewModel::remindTicket,
                    onVoice = startVoice,
                    lastReport = settings.lastReport?.let { name ->
                        RoadNoteType.entries.firstOrNull { it.name == name }
                    },
                    onShareArrival = share,
                    voiceImportantOnly = settings.voiceImportantOnly,
                    etaFactor = remember(trips) {
                        com.masar.data.trips.EtaLearning.factor(trips, java.time.LocalTime.now().hour)
                    },
                    onVoiceImportantOnly = { v -> viewModel.updateSettings { it.copy(voiceImportantOnly = v) } },
                    restStop = restStop,
                    onRestStop = viewModel::answerRestStop,
                    summary = tripSummary.takeIf { settings.shows(com.masar.data.prefs.OptionalFeature.TRIP_SUMMARY) },
                    showCo2 = settings.shows(com.masar.data.prefs.OptionalFeature.CO2),
                    showParkingPay = settings.shows(com.masar.data.prefs.OptionalFeature.PARKING_PAYMENT) &&
                        (navigation as? com.masar.navigation.NavigationState.Arrived)?.destination?.location
                            ?.let { !com.masar.data.cost.DefaultPrices.isTunisia(it) } == true,
                    onMapError = viewModel::reportMapError.takeIf {
                        settings.shows(com.masar.data.prefs.OptionalFeature.MAP_NOTES)
                    },
                    jamGain = jamGain,
                    wakeWordListening = wakeListening,
                    zfeAheadMeters = zfeAhead,
                    lowVolume = lowVolume,
                    onRaiseVolume = viewModel.volume::raise,
                    onDismissVolume = viewModel.volume::dismiss,
                ),
            )
            is Screen.Places -> PlacesScreen(
                state = current,
                onCategory = viewModel::changePlacesCategory,
                onParkingSort = viewModel::setParkingSort,
                onToggleOpenOnly = viewModel::toggleOpenOnly,
                onSelect = { viewModel.onPoiSelected(it.poi) },
                onRetry = viewModel::retryPlaces,
                onBack = { viewModel.back() },
                details = PlaceDetailsContext(
                    settings.fuelType,
                    settings.prayerMethod,
                    settings.asrMadhab,
                    mosqueSchedules,
                ),
                onSaveMosqueTimes = viewModel::saveMosqueTimes,
                onDeleteMosqueTimes = viewModel::deleteMosqueTimes,
            )
            Screen.Settings -> SettingsScreen(
                settings = settings,
                beaconsCount = beacons.size,
                offlineData = OfflineDataState(packCatalog, installedPacks, downloadingPack, packError),
                onDownloadPack = viewModel::downloadPack,
                onDeletePack = viewModel::deletePack,
                trips = trips,
                offlineMaps = OfflineMapsState(
                    mapCatalog,
                    installedMaps,
                    downloadingMap,
                    userLocation?.let {
                        com.masar.core.geo.GeoPoint(it.latitude, it.longitude)
                    },
                ),
                onDownloadMap = viewModel::downloadMap,
                onDeleteMap = viewModel::deleteMap,
                onClearTrips = viewModel::clearTrips,
                onImportPack = {
                    importPack.launch(arrayOf("application/gzip", "application/x-gzip", "application/octet-stream"))
                },
                confirmedBeacons = beacons.count { it.status == BeaconStatus.CONFIRMED },
                onClearBeacons = viewModel::clearBeacons,
                voiceEnabled = voiceEnabled,
                notesCount = notes.size,
                crashLog = {
                    listOf(CrashLog.read(context), com.masar.core.crash.DiagnosticLog.read())
                        .filter { it.isNotBlank() }
                        .joinToString("\n")
                },
                onToggleVoice = viewModel::toggleVoice,
                onUpdate = viewModel::updateSettings,
                onEnableCalendar = { calendarLauncher.launch(Manifest.permission.READ_CALENDAR) },
                onEnableWakeWord = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                onClearNotes = viewModel::clearNotes,
                onExport = { runCatching { backupSaver.launch("masar-sauvegarde.json") } },
                onRestore = {
                    runCatching {
                        backupOpener.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                    }
                },
                backupMessage = backupMessage,
                onClearAll = viewModel::clearAllData,
                onShareCrashLog = share,
                onLanguage = onLanguage,
                onDownloadPackGroup = viewModel::downloadPackGroup,
                onDeletePackGroup = viewModel::deletePackGroup,
                onMapError = viewModel::reportMapError,
                onShareTrace = { shareTrace(context, viewModel.latestGpsTrace()) },
                onCheckUpdates = { viewModel.checkForUpdates(manual = true) },
                testTools = com.masar.ui.settings.TestTools(
                    simulation = simulation,
                    onSimulation = viewModel::setSimulation,
                    reports = tripQuality,
                    onClearReports = viewModel::clearTripQuality,
                    traces = traces,
                    onLoadTraces = viewModel::loadTraces,
                    onReplay = { name, speed ->
                        viewModel.replayTrace(name, speed) {
                            android.widget.Toast.makeText(
                                context,
                                R.string.replay_failed,
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                ),
                update = update,
                onInstallUpdate = viewModel::installUpdate,
                onDismissUpdate = viewModel::dismissUpdate,
                onBack = { viewModel.back() },
            )
            Screen.Prayer -> PrayerScreen(
                state = prayer,
                userLocation = userLocation,
                onNearbyMosques = { viewModel.openPlaces(PlacesMode.AROUND_ME, PoiCategory.MOSQUE) },
                onBack = { viewModel.back() },
            )
        }

        val pendingUpdate = update
        // Bandeau de mise à jour sur l'accueil ; dans les réglages, il remplace « Vérifier les mises à jour ».
        val showsUpdate = screen is Screen.Home && !showLayers
        if (pendingUpdate != null && showsUpdate) {
            UpdateBanner(
                state = pendingUpdate,
                onUpdate = viewModel::installUpdate,
                onLater = viewModel::dismissUpdate,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .safeDrawingPadding()
                    .padding(start = 12.dp, end = 12.dp, bottom = 180.dp),
            )
        }
        if (showLayers && screen is Screen.Home) {
            LayersSheet(
                selected = settings.mapLayers,
                hasOfflineData = installedPacks.isNotEmpty(),
                onToggle = viewModel::toggleMapLayer,
                onOpenSettings = {
                    showLayers = false
                    viewModel.openSettings()
                },
                onDismiss = { showLayers = false },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        LaunchedEffect(screen::class) { if (screen is Screen.Settings) viewModel.refreshPackCatalog() }

        // L'appli s'est fermée sur une erreur la dernière fois : proposer d'envoyer le rapport.
        var crashReport by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(Unit) {
            crashReport =
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { CrashLog.pending(context) }
        }
        crashReport?.let { report ->
            val dismiss = {
                crashReport = null
                CrashLog.dismissPending(context)
            }
            androidx.compose.material3.AlertDialog(
                onDismissRequest = dismiss,
                title = { androidx.compose.material3.Text(stringResource(R.string.crash_report_title)) },
                text = { androidx.compose.material3.Text(stringResource(R.string.crash_report_text)) },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        share(
                            crashHeader() + report,
                        )
                        dismiss()
                    }) { androidx.compose.material3.Text(stringResource(R.string.crash_report_send)) }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = dismiss) {
                        androidx.compose.material3.Text(stringResource(R.string.crash_report_ignore))
                    }
                },
            )
        }

        // Téléphone qui coupe les applis écran éteint (Samsung…) : prévenir une fois, avant un trajet.
        var batteryRestricted by remember { mutableStateOf(false) }
        LaunchedEffect(settingsLoaded, settings.onboardingDone) {
            batteryRestricted = settingsLoaded &&
                settings.onboardingDone &&
                TIP_BATTERY !in settings.tipsSeen &&
                BackgroundRestrictions.isRestricted(context)
        }
        if (batteryRestricted && screen is Screen.Home && crashReport == null) {
            val dismiss = {
                batteryRestricted = false
                viewModel.tipSeen(TIP_BATTERY)
            }
            androidx.compose.material3.AlertDialog(
                onDismissRequest = dismiss,
                title = { androidx.compose.material3.Text(stringResource(R.string.battery_restricted_title)) },
                text = { androidx.compose.material3.Text(stringResource(R.string.battery_restricted_text)) },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        dismiss()
                        BackgroundRestrictions.openSettings(context)
                    }) { androidx.compose.material3.Text(stringResource(R.string.battery_restricted_open)) }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = dismiss) {
                        androidx.compose.material3.Text(stringResource(R.string.battery_restricted_later))
                    }
                },
            )
        }

        // Premiers pas, une seule fois (et jamais en plein guidage).
        if (settingsLoaded && !settings.onboardingDone && screen is Screen.Home) {
            val finish = { viewModel.updateSettings { it.copy(onboardingDone = true) } }
            com.masar.ui.onboarding.OnboardingScreen(
                com.masar.ui.onboarding.OnboardingActions(
                    onAllowLocation = requestLocation,
                    onSetHome = {
                        finish()
                        viewModel.openSearch(SearchTarget.HOME)
                    },
                    onSetWork = {
                        finish()
                        viewModel.openSearch(SearchTarget.WORK)
                    },
                    onOfflineData = {
                        finish()
                        viewModel.openSettings()
                    },
                    onDone = finish,
                ),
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
        if (!online && showsOfflineBanner(screen)) {
            OfflineBanner(Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 76.dp))
        }
        picked?.let { point ->
            val savedText = stringResource(R.string.picked_saved)
            val parkedText = stringResource(R.string.picked_parked)
            fun confirm(text: String, action: () -> Unit) {
                action()
                backupScope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    snackbar.showSnackbar(text)
                }
            }
            com.masar.ui.map.PickedPointSheet(
                picked = point,
                myPosition = userLocation?.let { com.masar.core.geo.GeoPoint(it.latitude, it.longitude) },
                navigating = screen is Screen.Navigation,
                actions = com.masar.ui.map.PickedPointActions(
                    onGo = viewModel::goToPicked,
                    onAddStop = viewModel::addPickedAsStop,
                    onPark = { confirm(parkedText, viewModel::parkAtPicked) },
                    onSaveFavorite = { confirm(savedText) { viewModel.savePicked(SearchTarget.FAVORITE) } },
                    onSaveHome = { confirm(savedText) { viewModel.savePicked(SearchTarget.HOME) } },
                    onSaveWork = { confirm(savedText) { viewModel.savePicked(SearchTarget.WORK) } },
                    onDismiss = viewModel::dismissPicked,
                    onShare = {
                        share(
                            com.masar.data.external.PointShare.text(
                                point.address?.name,
                                point.address?.address,
                                point.point,
                            ),
                        )
                    },
                ),
            )
        }
        // Astuce, une seule fois : l'appui long sur la carte n'est pas évident à deviner.
        val longPressTip = stringResource(R.string.tip_map_long_press)
        val okLabel = stringResource(R.string.close)
        LaunchedEffect(screen is Screen.Home, TIP_LONG_PRESS in settings.tipsSeen) {
            if (screen is Screen.Home && TIP_LONG_PRESS !in settings.tipsSeen) {
                kotlinx.coroutines.delay(TIP_DELAY_MS)
                viewModel.tipSeen(TIP_LONG_PRESS)
                snackbar.showSnackbar(
                    longPressTip,
                    actionLabel = okLabel,
                    duration = androidx.compose.material3.SnackbarDuration.Long,
                )
            }
        }
        androidx.compose.material3.SnackbarHost(
            snackbar,
            modifier = Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 96.dp),
        )
    }
}

/**
 * Zoom automatique du guidage : large sur autoroute pour anticiper, rapproché en ville,
 * et encore plus près juste avant une manœuvre. Valeurs par paliers pour éviter les va-et-vient.
 */
private fun navigationZoom(progress: RouteProgress?): Double {
    val speed = progress?.speedKmh ?: 0
    val base = when {
        speed >= HIGHWAY_KMH -> HIGHWAY_ZOOM
        speed >= ROAD_KMH -> ROAD_ZOOM
        else -> CITY_ZOOM
    }
    // Dernières centaines de mètres : vue rapprochée des rues et des parkings autour de l'arrivée.
    if ((progress?.remainingDistanceMeters ?: Double.MAX_VALUE) < ARRIVAL_ZOOM_METERS) return maxOf(base, ARRIVAL_ZOOM)
    // À l'approche d'une manœuvre, la carte zoome progressivement sur le carrefour (plus de saut de zoom).
    val distance = progress?.distanceToNextManeuverMeters ?: Double.MAX_VALUE
    if (distance >= MANEUVER_ZOOM_METERS || base >= MANEUVER_ZOOM) return base
    val closeness = 1.0 - distance / MANEUVER_ZOOM_METERS
    return base + (MANEUVER_ZOOM - base) * closeness
}

private const val OVERVIEW_MS = 10_000L
private const val HIGHWAY_KMH = 90
private const val ROAD_KMH = 50
private const val HIGHWAY_ZOOM = 14.8
private const val ROAD_ZOOM = 15.8
private const val CITY_ZOOM = 16.6
private const val MANEUVER_ZOOM = 17.3
private const val MANEUVER_ZOOM_METERS = 250.0
private const val ARRIVAL_ZOOM_METERS = 500.0
private const val ARRIVAL_ZOOM = 17.0

/** Tracé restant : de ma position (recalée) jusqu'à l'arrivée. */
private const val ROUTE_TRAIL_M = 25.0
private val LANDSCAPE_MAP_START = 400.dp
private val LANDSCAPE_MAP_BOTTOM = 48.dp
private val LANDSCAPE_MAP_END = 96.dp

/** Partage du dernier trajet GPS enregistré (fichier CSV), par l'appli choisie par l'utilisateur. */
private fun shareTrace(context: android.content.Context, file: java.io.File?) {
    if (file == null) {
        android.widget.Toast.makeText(context, R.string.settings_record_gps_none, android.widget.Toast.LENGTH_SHORT)
            .show()
        return
    }
    val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).setType("text/csv")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(Intent.createChooser(send, null)) }
}
private const val KMH_PER_MPS = 3.6f

private fun remainingGeometry(state: NavigationState.Active): RouteGeometry {
    val geometry = state.route.geometry
    val progress = state.progress ?: return geometry
    // Coupé un peu derrière moi : la flèche glisse entre deux positions GPS sans « décrocher » du tracé.
    val back = (progress.distanceAlongMeters - ROUTE_TRAIL_M).coerceAtLeast(0.0)
    val from = geometry.cumulativeMeters.indexOfFirst { it > back }.let { if (it < 0) geometry.points.size - 1 else it }
    val points = listOf(geometry.pointAt(back)) + geometry.points.drop(from)
    return if (points.size >= 2) RouteGeometry(points) else geometry
}

@Composable
private fun untilText(time: ZonedDateTime): String {
    val minutes = Duration.between(ZonedDateTime.now(time.zone), time).toMinutes().coerceAtLeast(0)
    return if (minutes >= MINUTES_PER_HOUR) {
        stringResource(R.string.in_hours_minutes, minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR)
    } else {
        stringResource(R.string.in_minutes, minutes)
    }
}

private fun navigationPermissions(): List<String> = buildList {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
}

/** Lit le presse-papiers (appli au premier plan uniquement) et garde le texte s'il ressemble à une adresse. */
private fun readClipboardAddress(context: Context): String? {
    val clipboard = ContextCompat.getSystemService(context, ClipboardManager::class.java) ?: return null
    val text = runCatching { clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString() }.getOrNull()
        ?: return null
    return text.takeIf { ExternalDestinationParser.looksLikeAddress(it) }?.lines()?.joinToString(" ")?.trim()
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Sélecteur de contacts limité aux adresses postales : aucune permission « Contacts » nécessaire. */
private class PickPostalAddress : androidx.activity.result.contract.ActivityResultContract<Unit, android.net.Uri?>() {
    override fun createIntent(context: Context, input: Unit) =
        Intent(Intent.ACTION_PICK).setType(ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_TYPE)

    override fun parseResult(resultCode: Int, intent: Intent?): android.net.Uri? =
        intent?.data.takeIf { resultCode == android.app.Activity.RESULT_OK }
}

/** En-tête du rapport de plantage : version de Masar et d'Android, rien de personnel. */
private fun crashHeader() =
    "Masar ${com.masar.BuildConfig.VERSION_NAME} · Android ${android.os.Build.VERSION.RELEASE}\n\n"

/** Hors connexion : ce qui marche encore, au lieu d'une erreur. */
@Composable
private fun OfflineBanner(modifier: Modifier = Modifier) {
    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.inverseSurface,
        modifier = modifier.padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            androidx.compose.material3.Icon(
                androidx.compose.material.icons.Icons.Rounded.CloudOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.inverseOnSurface,
            )
            Text(
                stringResource(R.string.offline_banner),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.inverseOnSurface,
            )
        }
    }
}

private const val TIP_MAP_ROUTES = "map_routes"
private const val TIP_REPEAT = "repeat_instruction"
private const val TIP_LONG_PRESS = "map_long_press"
private const val TIP_BATTERY = "battery_restricted"
private const val TIP_DELAY_MS = 4_000L

/** Écrans où le réseau compte (recherche, itinéraires) : le bandeau « Hors connexion » y est utile. */
private fun showsOfflineBanner(screen: Screen) =
    screen is Screen.Home || screen is Screen.Preview || screen is Screen.Search

/** Pendant le guidage, la carte revient sur ma position 10 s après le dernier geste. */
private const val AUTO_RECENTER_MS = 10_000L
