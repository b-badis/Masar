package com.masar.ui.app

import android.location.Location
import android.net.Uri
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.masar.AppContainer
import com.masar.R
import com.masar.core.common.AppError
import com.masar.core.common.Outcome
import com.masar.core.geo.GeoPoint
import com.masar.data.external.Appointment
import com.masar.data.external.ExternalDestination
import com.masar.data.fuel.fuelPrice
import com.masar.data.notes.RoadNoteType
import com.masar.data.offline.PackInfo
import com.masar.data.offline.ParkingZone
import com.masar.data.offline.StreetParkingInfo
import com.masar.data.parking.UsualParkings
import com.masar.data.places.NextPrayerFilter
import com.masar.data.places.ParkingSort
import com.masar.data.places.PlaceRanking
import com.masar.data.places.Poi
import com.masar.data.places.PoiCategory
import com.masar.data.places.RankedPoi
import com.masar.data.prayer.MosqueSchedule
import com.masar.data.prayer.NextPrayer
import com.masar.data.prayer.Prayer
import com.masar.data.prayer.PrayerMethod
import com.masar.data.prayer.PrayerSchedule
import com.masar.data.prayer.PrayerTimesCalculator
import com.masar.data.prefs.AppSettings
import com.masar.data.prefs.NightMode
import com.masar.data.prefs.OptionalFeature
import com.masar.data.prefs.ZONES_LAYER
import com.masar.data.routing.Route
import com.masar.data.routing.RouteOptions
import com.masar.data.routing.TravelMode
import com.masar.data.search.Place
import com.masar.data.search.PlaceKind
import com.masar.data.traffic.TrafficReport
import com.masar.data.trips.TripMeter
import com.masar.data.trips.TripRecord
import com.masar.navigation.NavigationEngine
import com.masar.navigation.NavigationState
import com.masar.navigation.remainingSeconds
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Ce que l'utilisateur cherche : une destination, ou l'adresse de la maison / du travail. */
enum class SearchTarget { DESTINATION, HOME, WORK, FAVORITE, STOP }

/** Où chercher des lieux (FEATURES O2, O3, A6). */
enum class PlacesMode { AROUND_ME, ALONG_ROUTE, AROUND_DESTINATION }

sealed interface Screen {
    data object Home : Screen

    data class Search(val target: SearchTarget) : Screen

    data class Preview(
        val destination: Place,
        val routes: List<Route> = emptyList(),
        val selected: Int = 0,
        val isLoading: Boolean = true,
        val error: AppError? = null,
        /** Secondes avant le départ automatique ; null si annulé. */
        val countdown: Int? = null,
        val mode: TravelMode = TravelMode.CAR,
        /** Urgence : départ immédiat dès que l'itinéraire est calculé. */
        val startImmediately: Boolean = false,
        /** Départ automatique (compte à rebours) : pas quand je viens de choisir un lieu dans une liste. */
        val autoStart: Boolean = true,
        /** Stationnement en rue à destination (pack hors ligne) : zone, tarif, zone voisine moins chère. */
        val streetParking: StreetParkingInfo? = null,
        /** Parkings recommandés près de la destination (temps de marche, prix), affichés dans l'aperçu. */
        val nearbyParkings: List<RankedPoi> = emptyList(),
        /** Circulation sur l'itinéraire choisi : accidents, travaux, bouchons (FEATURES I2). */
        val traffic: TrafficReport? = null,
        /** Péage estimé de l'itinéraire choisi (FEATURES E1). */
        val toll: com.masar.data.routing.TollEstimate? = null,
        /** Le trajet traverse une ZFE interdite à ma vignette Crit'Air. */
        val zfe: com.masar.data.zfe.ZfeWarning? = null,
        /** Coût (carburant + péage) de chaque itinéraire, dans l'ordre de [routes] ; vide pendant le calcul. */
        val costs: List<com.masar.data.cost.TripCost?> = emptyList(),
        /** Badges de chaque itinéraire (le plus rapide, le moins cher…). */
        val tags: List<Set<com.masar.data.routing.RouteTag>> = emptyList(),
        /** Étapes choisies avant de partir, dans l'ordre (station sur le trajet, ami à déposer…). */
        val stops: List<Place> = emptyList(),
        /** Météo sur l'itinéraire choisi, à l'heure de passage. */
        val weather: com.masar.data.weather.RouteWeather? = null,
        /** Cartes hors ligne des régions traversées encore absentes. */
        val download: com.masar.data.offline.RouteDownload? = null,
        /** Zone à faibles émissions à contourner (petite zone seulement). */
        val avoidZone: com.masar.data.zfe.LowEmissionZone? = null,
        /** Vignette Crit'Air pas indiquée, et le trajet traverse une ZFE : on invite à la renseigner. */
        val zfeUnknown: com.masar.data.zfe.LowEmissionZone? = null,
    ) : Screen {
        val selectedCost: com.masar.data.cost.TripCost? get() = costs.getOrNull(selected)
    }

    data object Navigation : Screen

    data class Places(
        val mode: PlacesMode,
        val category: PoiCategory,
        val reference: GeoPoint?,
        val results: List<RankedPoi> = emptyList(),
        val isLoading: Boolean = true,
        val error: AppError? = null,
        val parkingSort: ParkingSort = ParkingSort.RECOMMENDED,
        /** Résultats dans l'ordre d'origine (détour sur le trajet, distance), pour revenir à « Recommandé ». */
        val unsorted: List<RankedPoi> = emptyList(),
        val openOnly: Boolean = true,
        /** Suggestion « mosquée avant la prochaine prière » (FEATURES O5). */
        val beforePrayer: NextPrayer? = null,
        val returnTo: Screen = Home,
    ) : Screen

    data object Settings : Screen

    data object Prayer : Screen
}

data class SearchUiState(
    val query: String = "",
    /** Étapes choisies dans la recherche avant la destination finale. */
    val pendingStops: List<Place> = emptyList(),
    val results: List<Place> = emptyList(),
    val isLoading: Boolean = false,
    val error: AppError? = null,
)

/** Point touché longuement sur la carte ; [address] : adresse la plus proche (null tant qu'inconnue). */
data class PickedPoint(val point: GeoPoint, val address: Place?, val loading: Boolean)

/** Itinéraires proposés en route, depuis ma position. */
data class RouteChoices(val routes: List<Route> = emptyList(), val loading: Boolean = true)

data class PrayerUiState(val schedule: PrayerSchedule, val next: NextPrayer?, val qiblaBearing: Double)

/** État de tous les écrans (un seul état par écran, immuable : docs/QUALITE.md §5). */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
// Orchestration des écrans ; la logique métier est dans les couches data / navigation.
@Suppress("LargeClass", "TooManyFunctions")
class MainViewModel(private val container: AppContainer) : ViewModel() {

    private val prefs = container.preferences
    private val engine = container.navigation

    private val _screen = MutableStateFlow<Screen>(
        if (engine.state.value is NavigationState.Idle) Screen.Home else Screen.Navigation,
    )
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    private val _search = MutableStateFlow(SearchUiState())
    val search: StateFlow<SearchUiState> = _search.asStateFlow()

    private val _locationPermission = MutableStateFlow(container.location.hasPermission())
    val locationPermission: StateFlow<Boolean> = _locationPermission.asStateFlow()

    /** GPS actif uniquement quand un écran l'observe (arrêt 5 s après) : pas de batterie gaspillée. */
    val userLocation: StateFlow<Location?> = _locationPermission
        .flatMapLatest { granted -> if (granted) container.location.updates() else emptyFlow() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val routeOptions = prefs.routeOptions
    val home = prefs.home
    val work = prefs.work
    val history = prefs.history
    val parkedCar = prefs.parkedCar

    /**
     * Temps de trajet vers Maison et Travail, affichés sur l'accueil : recalculés quand je me suis déplacé
     * d'1 km ou toutes les 10 minutes, seulement sur l'accueil (deux requêtes Valhalla au plus).
     */
    val favoriteEtas: StateFlow<Pair<Double?, Double?>> = combine(
        screen.map { it is Screen.Home }.distinctUntilChanged(),
        userLocation.map {
            it?.toGeoPoint()?.let { p -> GeoPoint(round2(p.latitude), round2(p.longitude)) }
        }.distinctUntilChanged(),
        prefs.home,
        prefs.work,
        tenMinuteTicker(),
    ) { onHome, here, home, work, _ -> if (onHome && here != null) Triple(here, home, work) else null }
        .mapLatest { input ->
            val (here, home, work) = input ?: return@mapLatest null to null
            suspend fun eta(place: Place?): Double? {
                val target = place?.location ?: return null
                if (com.masar.core.geo.GeoMath.distanceMeters(here, target) < MIN_ETA_DISTANCE_M) return null
                return (container.routing.routes(here, target, routeOptions.value, null) as? Outcome.Success)
                    ?.value?.firstOrNull()?.durationSeconds
            }
            eta(home) to eta(work)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null to null)

    private fun round2(value: Double) = kotlin.math.round(value * ETA_GRID) / ETA_GRID

    private fun tenMinuteTicker() = flow {
        while (true) {
            emit(Unit)
            delay(ETA_REFRESH_MS)
        }
    }
    val settings = prefs.settings
    val settingsLoaded = prefs.loaded
    val navigationState = engine.state
    val voiceEnabled = prefs.voiceEnabled
    val notes = container.notes.notes
    val beacons = container.beacons.beacons
    val packCatalog = container.offlinePacks.catalog
    val installedPacks = container.offlinePacks.installed
    val downloadingPack = container.offlinePacks.downloading

    private val _packError = MutableStateFlow<AppError?>(null)
    val packError: StateFlow<AppError?> = _packError.asStateFlow()

    /** Calques de la carte : lieux et zones de stationnement des packs installés, selon les réglages. */
    val mapLayers: StateFlow<MapLayersData> = combine(
        settings,
        installedPacks,
        userLocation.map { it?.toGeoPoint()?.rounded() }.distinctUntilChanged(),
    ) { s, _, here -> s.mapLayers to here }
        .distinctUntilChanged()
        .mapLatest { (selected, here) ->
            if (selected.isEmpty() || here == null) return@mapLatest MapLayersData()
            // Seulement les packs autour de moi, et les lieux à environ 20 km (pas toute la France).
            val packs = container.offlinePacks.packsNear(here)
            val area = com.masar.data.offline.Bounds(
                here.latitude - LAYER_SPAN_DEG,
                here.longitude - LAYER_SPAN_DEG,
                here.latitude + LAYER_SPAN_DEG,
                here.longitude + LAYER_SPAN_DEG,
            )
            val categories = PoiCategory.entries.filter { it.name in selected }
            val pois = packs.flatMap { pack -> categories.flatMap { pack.inBounds(it, area) } }
            // Stations : prix officiels du jour (France), affichés sous l'icône.
            val (fuel, others) = pois.partition { it.category == PoiCategory.FUEL }
            MapLayersData(
                pois = others + if (fuel.isEmpty()) emptyList() else container.fuelPrices.enrich(fuel),
                zones = if (ZONES_LAYER in selected) packs.flatMap { it.parkingZones } else emptyList(),
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), MapLayersData())

    private val _appointment = MutableStateFlow<Appointment?>(null)
    val appointment: StateFlow<Appointment?> = _appointment.asStateFlow()

    /** Horaires du jour et prochaine prière, recalculés chaque minute (hors ligne). */
    val prayer: StateFlow<PrayerUiState?> = combine(
        userLocation.map { it?.toGeoPoint()?.rounded() }.distinctUntilChanged(),
        settings,
        minuteTicker(),
    ) { location, s, _ ->
        if (location == null || !s.prayerEnabled) {
            null
        } else {
            val zone = ZoneId.systemDefault()
            PrayerUiState(
                schedule = PrayerTimesCalculator.compute(
                    LocalDate.now(zone),
                    location,
                    zone,
                    s.prayerMethod,
                    s.asrMadhab,
                ),
                next = PrayerTimesCalculator.next(ZonedDateTime.now(zone), location, s.prayerMethod, s.asrMadhab),
                qiblaBearing = PrayerTimesCalculator.qiblaBearing(location),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    /** Nuit selon le soleil à ma position (coucher → lever), ou forcée dans les réglages (FEATURES C5). */
    /** Batterie faible : carte sombre (moins d'énergie sur écran OLED) et GPS moins fréquent. */
    private val lowBattery = com.masar.core.common.lowBatteryFlow(container.appContext)
        .onEach {
            com.masar.data.location.LocationRepository.batterySaver = it
            if (it) com.masar.core.crash.DiagnosticLog.add("batterie faible : mode économie")
        }
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), replay = 1)

    /** Batterie à 20 % ou moins, hors charge : « OK Masar » se met en pause. */
    val batteryLow: StateFlow<Boolean> = lowBattery.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val isNight: StateFlow<Boolean> = combine(
        userLocation.map { it?.toGeoPoint()?.rounded() }.distinctUntilChanged(),
        settings,
        minuteTicker(),
        lowBattery,
    ) { location, s, _, saver ->
        when (s.nightMode) {
            NightMode.DAY -> false
            NightMode.NIGHT -> true
            NightMode.AUTO -> saver || isDark(location)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

    private fun isDark(location: GeoPoint?): Boolean {
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)
        if (location == null) return now.hour < DEFAULT_SUNRISE_HOUR || now.hour >= DEFAULT_SUNSET_HOUR
        val schedule = PrayerTimesCalculator.compute(now.toLocalDate(), location, zone, PrayerMethod.AUTO)
        val sunrise = schedule[Prayer.SUNRISE] ?: return false
        val sunset = schedule[Prayer.MAGHRIB] ?: return false
        return now.isBefore(sunrise) || now.isAfter(sunset)
    }

    private var routesJob: Job? = null
    private var countdownJob: Job? = null
    private var placesJob: Job? = null

    // Déclarés avant les blocs init : leurs boucles démarrent tout de suite (Dispatchers.Main.immediate)
    // et liraient sinon un champ pas encore créé (plantage à l'ouverture de la version release).
    // Utilisé dès les blocs init : déclaré avant eux (ordre d'initialisation Kotlin).
    val companion = TripCompanion(container)
    val volume = VolumeAdvisor(container.appContext)
    val restStop = companion.restStop
    val tripSummary = companion.summary

    private val zfeGuard = ZfeGuard()
    private val _zfeAhead = MutableStateFlow<Double?>(null)

    /** Guidage : distance (m) avant d'entrer dans une ZFE interdite à ma vignette, quand elle est proche. */
    val zfeAhead: StateFlow<Double?> = _zfeAhead.asStateFlow()

    private val _arrivalParking = MutableStateFlow<RankedPoi?>(null)

    /** « Parking Quai Branly à 150 m de l'arrivée · 4,80 €/h » : proposé à 800 m de la destination. */
    val arrivalParking: StateFlow<RankedPoi?> = _arrivalParking.asStateFlow()
    private var arrivalParkingFor: GeoPoint? = null

    init {
        // Cartes hors ligne à jour (routes récentes) : vérifiées au démarrage, téléchargées en Wi-Fi seulement.
        viewModelScope.launch {
            kotlinx.coroutines.delay(MAP_UPDATE_DELAY_MS)
            val idle = engine.state.value is NavigationState.Idle
            if (idle && com.masar.core.network.isUnmetered(container.appContext)) {
                container.basemaps.updateOutdated()
            }
        }
    }

    init {
        _search.map { it.query.trim() }
            .distinctUntilChanged()
            .debounce(SEARCH_DEBOUNCE_MS)
            .mapLatest { query -> runSearch(query) }
            .launchIn(viewModelScope)

        engine.state.onEach { state ->
            if (state is NavigationState.Idle && _screen.value is Screen.Navigation) _screen.value = Screen.Home
        }.launchIn(viewModelScope)
    }

    private val _locationEnabled = MutableStateFlow(container.location.isLocationEnabled())
    val locationEnabled: StateFlow<Boolean> = _locationEnabled.asStateFlow()

    fun onLocationPermissionResult(granted: Boolean) {
        _locationPermission.value = granted
        _locationEnabled.value = container.location.isLocationEnabled()
    }

    /** Au retour dans l'appli : la permission ou la localisation ont pu changer dans les réglages. */
    fun refreshLocationStatus() {
        _locationPermission.value = container.location.hasPermission()
        _locationEnabled.value = container.location.isLocationEnabled()
    }

    // --- Accueil ---------------------------------------------------------------------------------

    fun openSearch(target: SearchTarget = SearchTarget.DESTINATION, query: String = "") {
        _search.value = SearchUiState(query = query)
        _screen.value = Screen.Search(target)
    }

    fun onShortcut(target: SearchTarget) {
        val place = when (target) {
            SearchTarget.HOME -> home.value
            SearchTarget.WORK -> work.value
            SearchTarget.DESTINATION, SearchTarget.FAVORITE, SearchTarget.STOP -> null
        }
        if (place == null) openSearch(target) else showPreview(place)
    }

    /** Retrouver ma voiture (FEATURES N1) : itinéraire à pied. */
    fun goToCar() {
        parkedCar.value?.let { showPreview(it, mode = TravelMode.WALK) }
    }

    /** Oublie la voiture garée et rend la place (pour « Annuler ») ; photo et rappel attendent la confirmation. */
    fun forgetCar(): Place? {
        val previous = parkedCar.value
        viewModelScope.launch { prefs.setParkedCar(null) }
        return previous
    }

    /** « Annuler » : la voiture garée revient, avec sa photo et son rappel de ticket. */
    fun restoreCar(place: Place) {
        viewModelScope.launch { prefs.setParkedCar(place) }
    }

    /** Suppression confirmée (bandeau fermé sans « Annuler ») : photo effacée, rappel de ticket annulé. */
    fun confirmForgetCar() {
        if (parkedCar.value != null) return
        carPhoto.delete()
        com.masar.data.parking.TicketReminder.cancel(container.appContext)
    }

    fun refreshAppointment() {
        if (!settings.value.calendarEnabled) {
            _appointment.value = null
            return
        }
        viewModelScope.launch { _appointment.value = container.calendar.nextAppointment(container.clock()) }
    }

    fun goToAppointment(appointment: Appointment) = goToQuery(appointment.location)

    /** Cherche [text] et ouvre directement l'aperçu du meilleur résultat ; sinon la recherche pré-remplie. */
    /** Assistant Google (« cherche … sur Masar ») : destination trouvée directement, sinon la recherche. */
    fun goToQueryOrSearch(query: String?) =
        if (query.isNullOrBlank()) openSearch() else goToQuery(query, autoStart = false)

    /** [autoStart] : false pour une demande venue d'une autre appli (l'utilisateur confirme le départ). */
    fun goToQuery(text: String, autoStart: Boolean = true) {
        viewModelScope.launch {
            val near = userLocation.value?.toGeoPoint()
            when (val result = container.search.search(text, near)) {
                is Outcome.Success -> result.value.firstOrNull()?.let { showPreview(it, autoStart = autoStart) }
                    ?: openSearch(query = text)
                is Outcome.Failure -> openSearch(query = text)
            }
        }
    }

    // --- Entrées externes (liens, partage, contacts) ----------------------------------------------

    /**
     * Destination venue d'une autre appli (lien, partage, Assistant) : l'aperçu s'ouvre sans compte à rebours,
     * pour qu'aucune appli ne puisse lancer un guidage sans que l'utilisateur appuie sur « Démarrer ».
     */
    fun handleExternal(destination: ExternalDestination) {
        when (destination) {
            is ExternalDestination.Coordinates -> showPreview(
                autoStart = false,
                destination = Place.of(
                    name =
                    destination.label
                        ?: "%.5f, %.5f".format(destination.point.latitude, destination.point.longitude),
                    address = "",
                    location = destination.point,
                    kind = PlaceKind.POI,
                ),
            )
            is ExternalDestination.Query -> goToQuery(destination.text, autoStart = false)
            is ExternalDestination.ShortLink -> viewModelScope.launch {
                container.shortLinks.resolve(destination.url)?.let { handleExternal(it) }
            }
        }
    }

    fun onContactPicked(uri: Uri) {
        viewModelScope.launch { container.contacts.read(uri)?.let { goToQuery(it) } }
    }

    // --- Recherche --------------------------------------------------------------------------------

    fun onQueryChange(query: String) {
        _search.value = _search.value.copy(query = query)
    }

    private suspend fun runSearch(query: String) {
        if (query.length < MIN_QUERY_LENGTH) {
            _search.value = _search.value.copy(results = emptyList(), isLoading = false, error = null)
            return
        }
        // Mes lieux d'abord, tout de suite et sans réseau ; puis les résultats des services, sans doublon.
        val counts = container.trips.trips.value.groupingBy { it.destination }.eachCount()
        val mine = com.masar.data.search.LocalMatcher.match(
            query,
            listOfNotNull(prefs.home.value, prefs.work.value) + prefs.history.value,
            counts,
        )
        _search.value = _search.value.copy(results = mine, isLoading = true, error = null)
        val near = userLocation.value?.toGeoPoint()
        fun withMine(remote: List<Place>) = mine + remote.filterNot { r ->
            mine.any { com.masar.core.geo.GeoMath.distanceMeters(it.location, r.location) < SAME_PLACE_M }
        }
        // Résultats affichés dès la première source qui répond, complétés au fur et à mesure.
        val partial: (List<Place>) -> Unit = { remote ->
            if (_search.value.query.trim() == query) _search.value = _search.value.copy(results = withMine(remote))
        }
        when (val result = container.search.search(query, near, partial)) {
            is Outcome.Success ->
                _search.value =
                    _search.value.copy(results = withMine(result.value), isLoading = false)
            is Outcome.Failure -> _search.value = _search.value.copy(
                isLoading = false,
                error = result.error.takeIf { mine.isEmpty() },
            )
        }
    }

    fun onPlaceSelected(place: Place) {
        val target = (_screen.value as? Screen.Search)?.target ?: SearchTarget.DESTINATION
        viewModelScope.launch {
            when (target) {
                SearchTarget.HOME -> prefs.setHome(place.copy(kind = PlaceKind.FAVORITE))
                SearchTarget.WORK -> prefs.setWork(place.copy(kind = PlaceKind.FAVORITE))
                SearchTarget.DESTINATION -> prefs.addToHistory(place.copy(kind = PlaceKind.HISTORY))
                SearchTarget.FAVORITE -> prefs.setFavorites(
                    prefs.favorites.value + place.copy(kind = PlaceKind.FAVORITE),
                )
                SearchTarget.STOP -> Unit
            }
        }
        when (target) {
            SearchTarget.DESTINATION -> showPreview(place, stops = _search.value.pendingStops)
            SearchTarget.STOP -> addPreviewStop(place)
            else -> _screen.value = Screen.Home
        }
    }

    /** Connexion à Internet (bandeau « Hors connexion » sinon). */
    val online: StateFlow<Boolean> = com.masar.core.network.onlineFlow(container.appContext)
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), true)

    /** Lieux favoris en plus de Maison et Travail. */
    val favorites: StateFlow<List<Place>> = prefs.favorites

    fun goToFavorite(place: Place) = showPreview(place)

    /** Retire un favori ; rend sa position dans la liste (pour « Annuler »). */
    fun removeFavorite(place: Place): Int {
        val index = prefs.favorites.value.indexOf(place)
        viewModelScope.launch { prefs.setFavorites(prefs.favorites.value - place) }
        return index
    }

    fun restoreFavorite(place: Place, index: Int) {
        viewModelScope.launch {
            val list = prefs.favorites.value.toMutableList()
            list.add(index.coerceIn(0, list.size), place)
            prefs.setFavorites(list)
        }
    }

    fun removeFromHistory(place: Place) {
        viewModelScope.launch { prefs.removeFromHistory(place) }
    }

    // --- Point choisi sur la carte (appui long) ------------------------------------------------------

    private val _picked = MutableStateFlow<PickedPoint?>(null)

    /** Point choisi d'un appui long sur la carte, avec son adresse une fois trouvée. */
    val picked: StateFlow<PickedPoint?> = _picked.asStateFlow()
    private var pickJob: kotlinx.coroutines.Job? = null

    fun pickPoint(point: GeoPoint) {
        _picked.value = PickedPoint(point, address = null, loading = true)
        pickJob?.cancel()
        pickJob = viewModelScope.launch {
            val found = container.reverseGeocoder.placeAt(point, com.masar.data.cost.DefaultPrices.isTunisia(point))
            if (_picked.value?.point == point) _picked.value = PickedPoint(point, found, loading = false)
        }
    }

    fun dismissPicked() {
        pickJob?.cancel()
        _picked.value = null
    }

    /**
     * Le lieu choisi : nom et adresse trouvés, mais la position exacte du doigt (une place de parking, une entrée,
     * un portail ne sont pas au point de l'adresse).
     */
    private fun pickedPlace(kind: PlaceKind = PlaceKind.ADDRESS): Place? {
        val picked = _picked.value ?: return null
        val name = picked.address?.name ?: container.appContext.getString(R.string.picked_point)
        val address = picked.address?.address.orEmpty()
        return Place.of(name, address, picked.point, kind)
    }

    /** « Y aller » : nouvelle destination (pendant le guidage, le trajet en cours change de destination). */
    fun goToPicked() {
        val place = pickedPlace() ?: return
        dismissPicked()
        if (_screen.value is Screen.Navigation) {
            engine.changeDestination(place)
        } else {
            viewModelScope.launch { prefs.addToHistory(place.copy(kind = PlaceKind.HISTORY)) }
            showPreview(place)
        }
    }

    /** « Ajouter comme étape » : au trajet en cours, à l'aperçu affiché, ou au début d'un nouveau trajet. */
    fun addPickedAsStop() {
        val place = pickedPlace() ?: return
        dismissPicked()
        when (val current = _screen.value) {
            is Screen.Navigation -> engine.addStop(place)
            is Screen.Preview -> applyItinerary(
                current,
                (current.stops + place).take(NavigationEngine.MAX_STOPS) + current.destination,
            )
            else -> {
                // Pas encore de destination : l'étape attend dans la recherche, qui s'ouvre pour la destination.
                val pending = _search.value.pendingStops
                openSearch(SearchTarget.DESTINATION)
                _search.value = SearchUiState(pendingStops = (pending + place).take(NavigationEngine.MAX_STOPS))
            }
        }
    }

    /** « Enregistrer » : favori, Maison ou Travail. */
    fun savePicked(target: SearchTarget) {
        val place = pickedPlace(PlaceKind.FAVORITE) ?: return
        dismissPicked()
        viewModelScope.launch {
            when (target) {
                SearchTarget.HOME -> prefs.setHome(place)
                SearchTarget.WORK -> prefs.setWork(place)
                else -> prefs.setFavorites(prefs.favorites.value + place)
            }
        }
    }

    /** « Je suis garé ici » : la voiture est à l'endroit exact touché (ancienne photo de la place effacée). */
    fun parkAtPicked() {
        val picked = _picked.value ?: return
        dismissPicked()
        carPhoto.delete()
        val car = Place.of(
            container.appContext.getString(R.string.my_car),
            picked.address?.let { listOf(it.name, it.address).filter(String::isNotBlank).joinToString(", ") }.orEmpty(),
            picked.point,
            PlaceKind.FAVORITE,
        )
        viewModelScope.launch { prefs.setParkedCar(car) }
        // Garé à la main peu après être arrivé : la place compte pour la destination (parking habituel).
        val arrival = lastArrival?.takeIf { System.currentTimeMillis() - it.second < LEARN_AFTER_ARRIVAL_MS }
        (_walkAfterParking.value?.location ?: arrival?.first)?.let { learnParking(it, picked.point, null) }
    }

    private var lastArrival: Pair<GeoPoint, Long>? = null
    private var lastLearned: Pair<GeoPoint, Long>? = null

    /** Retient un parking choisi pour une destination, une seule fois par visite (6 h). */
    private fun learnParking(destination: GeoPoint, parking: GeoPoint, name: String?) {
        val now = System.currentTimeMillis()
        val previous = lastLearned
        if (previous != null &&
            now - previous.second < SAME_VISIT_MS &&
            com.masar.core.geo.GeoMath.distanceMeters(previous.first, destination) <= UsualParkings.SAME_DESTINATION_M
        ) {
            return
        }
        lastLearned = destination to now
        viewModelScope.launch { container.usualParkings.record(destination, parking, name) }
    }

    // --- Aperçu d'itinéraire ----------------------------------------------------------------------

    private fun showPreview(
        destination: Place,
        mode: TravelMode = TravelMode.CAR,
        startImmediately: Boolean = false,
        suggestParkings: Boolean = true,
        autoStart: Boolean = true,
        stops: List<Place> = emptyList(),
    ) {
        _screen.value = Screen.Preview(
            destination,
            mode = mode,
            startImmediately = startImmediately,
            // Trajet à étapes : pas de départ automatique, on vérifie l'ordre d'abord.
            autoStart = autoStart && stops.isEmpty(),
            stops = stops,
        )
        loadRoutes()
        if (mode == TravelMode.CAR) {
            viewModelScope.launch {
                val info = container.offlinePacks.packFor(destination.location)?.streetParking(destination.location)
                updatePreview { if (it.destination == destination) it.copy(streetParking = info) else it }
            }
            if (suggestParkings && !startImmediately) loadNearbyParkings(destination)
        }
    }

    /** Les 3 meilleurs parkings à distance de marche de la destination ; rien en cas d'échec (bonus discret). */
    private fun loadNearbyParkings(destination: Place) {
        viewModelScope.launch {
            val result = container.places.around(PoiCategory.PARKING, destination.location, NEARBY_PARKING_RADIUS_M)
            val found = (result as? Outcome.Success)?.value
                ?.let { container.parisParkingPrices.enrich(it, destination.location, NEARBY_PARKING_RADIUS_M) }
                ?.filter { it.fitsHeight(settings.value.vehicleHeightM) }
                ?.let { PlaceRanking.around(it, destination.location, LocalDateTime.now()) }
                ?.let { PlaceRanking.parkings(it, ParkingSort.RECOMMENDED) }
                .orEmpty()
            val usual = container.usualParkings.usualFor(destination.location)
            val ranked = UsualParkings.withUsual(found, usual, destination.location).take(NEARBY_PARKING_COUNT)
            updatePreview { if (it.destination == destination) it.copy(nearbyParkings = ranked) else it }
        }
    }

    /** Toucher un parking proposé dans l'aperçu : on y va directement. */
    fun parkAt(poi: Poi) {
        (_screen.value as? Screen.Preview)?.destination?.let { learnParking(it.location, poi.location, poi.name) }
        showPreview(
            Place.of(
                name = poi.name ?: poi.brand ?: "",
                address = listOfNotNull(poi.tags["addr:street"], poi.tags["addr:city"]).joinToString(", "),
                location = poi.location,
                kind = PlaceKind.POI,
            ),
            suggestParkings = false,
            autoStart = false,
        )
    }

    fun retryRoutes() = loadRoutes()

    private fun loadRoutes() {
        val preview = _screen.value as? Screen.Preview ?: return
        routesJob?.cancel()
        countdownJob?.cancel()
        _screen.value = preview.copy(isLoading = true, error = null, routes = emptyList(), countdown = null)
        routesJob = viewModelScope.launch {
            val origin = awaitLocation()
            if (origin == null) {
                updatePreview { it.copy(isLoading = false, error = AppError.NoLocation) }
                return@launch
            }
            val result = container.routePlanner.routes(
                from = origin.toGeoPoint(),
                to = preview.destination.location,
                options = routeOptions.value.copy(
                    mode = preview.mode,
                    excludeZones = preview.avoidZone?.rings.orEmpty(),
                ),
                heading = if (origin.hasBearing() && origin.hasSpeed() && origin.speed > MOVING_MPS) {
                    origin.bearing.toDouble()
                } else {
                    null
                },
                via = preview.stops.map { it.location },
            )
            when (result) {
                is Outcome.Success -> {
                    updatePreview {
                        it.copy(
                            routes = result.value,
                            selected = 0,
                            isLoading = false,
                            traffic = null,
                            costs = emptyList(),
                            tags = com.masar.data.routing.RouteVariants.tags(result.value, emptyList()),
                        )
                    }
                    loadCosts(result.value, preview.mode)
                    loadPreviewTraffic()
                    loadRouteExtras()
                    when {
                        preview.startImmediately -> startNavigation()
                        preview.autoStart -> startCountdown()
                    }
                }
                is Outcome.Failure -> updatePreview { it.copy(isLoading = false, error = result.error) }
            }
        }
    }

    private suspend fun awaitLocation(): Location? {
        repeat(LOCATION_WAIT_STEPS) {
            userLocation.value?.let { return it }
            if (!_locationPermission.value) return null
            delay(LOCATION_WAIT_STEP_MS)
        }
        return userLocation.value
    }

    fun selectRoute(index: Int) {
        cancelCountdown()
        updatePreview { it.copy(selected = index, traffic = null, zfe = null, zfeUnknown = null, weather = null) }
        loadPreviewTraffic()
        loadRouteExtras()
    }

    private var trafficJob: Job? = null

    /** Carburant + péage de chaque itinéraire voiture, puis badges (« Le moins cher »). */
    private fun loadCosts(routes: List<Route>, mode: TravelMode) {
        if (mode != TravelMode.CAR || routes.isEmpty()) return
        viewModelScope.launch {
            // Une erreur inattendue (réseau, données) ne doit jamais fermer l'appli : pas de coût, c'est tout.
            val costs = runCatching { container.routePlanner.costs(routes, settings.value) }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                .getOrNull() ?: return@launch
            updatePreview {
                if (it.routes ==
                    routes
                ) {
                    it.copy(costs = costs, tags = com.masar.data.routing.RouteVariants.tags(routes, costs))
                } else {
                    it
                }
            }
        }
    }

    private fun loadPreviewTraffic() {
        val preview = _screen.value as? Screen.Preview ?: return
        val route = preview.routes.getOrNull(preview.selected) ?: return
        if (preview.mode == TravelMode.CAR) checkPreviewZfe(route)
        if (preview.mode != TravelMode.CAR || !settings.value.trafficEnabled) return
        trafficJob?.cancel()
        trafficJob = viewModelScope.launch {
            val geometry = route.geometry
            val step = (geometry.lengthMeters / TRAFFIC_SAMPLES).coerceAtLeast(TRAFFIC_STEP_M)
            val report = container.traffic.along(geometry, geometry.sample(0.0, geometry.lengthMeters, step))
            updatePreview { if (it.routes.getOrNull(it.selected) === route) it.copy(traffic = report) else it }
        }
    }

    /**
     * ZFE sur le trajet : interdite à ma vignette au départ ou à l'arrivée (horaires de la zone), ou, vignette
     * pas encore indiquée, simple rappel qu'une zone est traversée.
     */
    private fun checkPreviewZfe(route: com.masar.data.routing.Route) {
        val critAir = settings.value.critAir
        viewModelScope.launch {
            val zones = runCatching { container.lowEmissionZones.zones() }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                .getOrNull().orEmpty()
            val now = java.time.LocalDateTime.now()
            val arrival = now.plusSeconds(route.durationSeconds.toLong())
            val check = com.masar.data.zfe.LowEmissionZoneCheck
            val warning = critAir?.let {
                check.check(zones, route.geometry, it, now.toLocalDate(), during = listOf(now, arrival))
            }
            val unknown = if (critAir == null) check.anyCrossed(zones, route.geometry, now.toLocalDate()) else null
            updatePreview {
                if (it.routes.getOrNull(it.selected) === route) it.copy(zfe = warning, zfeUnknown = unknown) else it
            }
        }
    }

    fun setRouteOptions(options: RouteOptions) {
        viewModelScope.launch {
            prefs.setRouteOptions(options.copy(mode = TravelMode.CAR))
            loadRoutes()
        }
    }

    fun cancelCountdown() {
        countdownJob?.cancel()
        updatePreview { it.copy(countdown = null) }
    }

    private fun startCountdown() {
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            for (remaining in AUTO_START_SECONDS downTo 1) {
                updatePreview { it.copy(countdown = remaining) }
                delay(ONE_SECOND_MS)
            }
            startNavigation()
        }
    }

    fun startNavigation() {
        val preview = _screen.value as? Screen.Preview ?: return
        val route = preview.routes.getOrNull(preview.selected) ?: return
        val cost = preview.selectedCost
        tripMeter.start(
            preview.destination.name,
            preview.destination.location,
            cost?.total,
            cost?.currency,
            route.distanceMeters,
            cost?.co2Kg,
            route.durationSeconds,
        )
        companion.clearSummary()
        countdownJob?.cancel()
        engine.start(
            destination = preview.destination,
            route = route,
            routeOptions = routeOptions.value.copy(mode = preview.mode),
            muted = !voiceEnabled.value,
            stops = preview.stops,
        )
        container.startNavigationService()
        _screen.value = Screen.Navigation
    }

    // --- Lieux : sur la route, autour de moi, autour de la destination ----------------------------

    fun openPlaces(
        mode: PlacesMode,
        category: PoiCategory,
        beforePrayer: NextPrayer? = null,
        sort: ParkingSort = ParkingSort.RECOMMENDED,
    ) {
        cancelCountdown()
        val returnTo = _screen.value.let {
            if (it is Screen.Preview) it.copy(countdown = null, autoStart = false) else it
        }
        val reference = when (mode) {
            PlacesMode.AROUND_ME, PlacesMode.ALONG_ROUTE -> userLocation.value?.toGeoPoint()
            PlacesMode.AROUND_DESTINATION -> (returnTo as? Screen.Preview)?.destination?.location
        }
        cancelCountdown()
        _screen.value =
            Screen.Places(
                mode,
                category,
                reference,
                beforePrayer = beforePrayer,
                returnTo = returnTo,
                parkingSort = sort,
            )
        loadPlaces()
    }

    fun changePlacesCategory(category: PoiCategory) {
        updatePlaces { it.copy(category = category, beforePrayer = null) }
        loadPlaces()
    }

    /** Le tri sert aux parkings et aux stations (« Le moins cher » : mon carburant). */
    fun setParkingSort(sort: ParkingSort) = updatePlaces { state ->
        state.copy(parkingSort = sort, results = sortPlaces(state.category, state.unsorted, sort))
    }

    private fun sortPlaces(category: PoiCategory, list: List<RankedPoi>, sort: ParkingSort): List<RankedPoi> =
        when (category) {
            PoiCategory.PARKING -> PlaceRanking.parkings(list, sort)
            PoiCategory.FUEL -> PlaceRanking.fuel(list, sort) { it.fuelPrice(settings.value.fuelType) }
            else -> list
        }

    // --- Carnet de trajets (N3) et rappel de prière en route (O5) -----------------------------------

    private val tripMeter = TripMeter()
    private val prayerAdvisor = PrayerStopAdvisor(container.places)
    val trips: StateFlow<List<TripRecord>> = container.trips.trips

    private val _prayerStop = MutableStateFlow<PrayerStopSuggestion?>(null)
    val prayerStop: StateFlow<PrayerStopSuggestion?> = _prayerStop.asStateFlow()

    init {
        resumeInterruptedTrip()
        viewModelScope.launch {
            var previous: NavigationState = NavigationState.Idle
            engine.state.collect { state ->
                tripMeter.onState(state)
                val active = state as? NavigationState.Active
                val was = previous as? NavigationState.Active
                val tripChanged = was?.destination != active?.destination || was?.stops != active?.stops
                // Nouvelle destination, étape ajoutée ou passée : la référence est le prochain itinéraire calculé.
                if (active == null || tripChanged) mainRoute = null
                if (active != null && mainRoute == null && !active.isRerouting) mainRoute = active.route
                if (active != null && tripChanged && !active.simulated) {
                    container.activeTrips.save(
                        com.masar.data.trips.ActiveTrip(
                            active.destination,
                            startedEpochMs = System.currentTimeMillis(),
                            stops = active.stops,
                        ),
                    )
                }
                if (active != null && previous !is NavigationState.Active && !active.simulated) {
                    volume.check(voiceOn = !active.isMuted)
                }
                if (state is NavigationState.Arrived) {
                    lastArrival =
                        state.destination.location to System.currentTimeMillis()
                }
                val ended = previous as? NavigationState.Active
                if (ended != null && state !is NavigationState.Active) {
                    container.activeTrips.clear()
                    // Trajet simulé : rien dans l'historique, aucun rappel.
                    val record = tripMeter.finish()?.takeUnless { ended.simulated }
                    record?.let { container.trips.add(it) }
                    if (!ended.simulated) companion.onTripEnded(record, arrived = state is NavigationState.Arrived)
                    _prayerStop.value = null
                    prayerAdvisor.reset()
                    volume.dismiss()
                    _jamGain.value = null
                    jamChecked = null
                }
                previous = state
            }
        }
        viewModelScope.launch {
            while (true) {
                (engine.state.value as? NavigationState.Active)?.let { active ->
                    prayerAdvisor.check(active, prayer.value?.next, java.time.ZonedDateTime.now())?.let {
                        showPrayerStop(it)
                    }
                }
                delay(PRAYER_CHECK_MS)
            }
        }
        viewModelScope.launch {
            while (true) {
                (engine.state.value as? NavigationState.Active)?.let {
                    checkArrivalParking(it)
                    checkJam(it)
                    checkZfe(it)
                    if (settings.value.shows(OptionalFeature.REST_REMINDER)) companion.checkRest(it)
                }
                if (engine.state.value !is NavigationState.Active) {
                    _arrivalParking.value = null
                    _zfeAhead.value = null
                    zfeGuard.reset()
                }
                delay(ARRIVAL_CHECK_MS)
            }
        }
    }

    /**
     * Reprise du guidage (appli fermée en route : appel, redémarrage) : même destination et même étape,
     * nouvel itinéraire depuis ma position.
     */
    private fun resumeInterruptedTrip() {
        val trip = container.activeTrips.recent() ?: return
        if (engine.state.value !is NavigationState.Idle) return
        viewModelScope.launch {
            val here = kotlinx.coroutines.withTimeoutOrNull(RESUME_LOCATION_TIMEOUT_MS) {
                userLocation.first { it != null }
            }?.toGeoPoint() ?: return@launch
            if (com.masar.core.geo.GeoMath.distanceMeters(here, trip.destination.location) < RESUME_MIN_DISTANCE_M) {
                container.activeTrips.clear()
                return@launch
            }
            val options = routeOptions.value
            val result = container.routing.routes(
                here,
                trip.destination.location,
                options,
                via = trip.allStops.map { it.location },
            )
            val route = (result as? Outcome.Success)?.value?.firstOrNull() ?: return@launch
            if (engine.state.value !is NavigationState.Idle) return@launch
            tripMeter.start(trip.destination.name, trip.destination.location)
            engine.start(trip.destination, route, options, muted = !voiceEnabled.value, stops = trip.allStops)
            container.startNavigationService()
            _screen.value = Screen.Navigation
        }
    }

    // --- Suggestion à l'ouverture et recherche dans mes lieux (A) --------------------------------

    private val suggestionDismissed = MutableStateFlow(false)

    /** « Travail · 22 min » sur l'accueil, d'après mes habitudes ; null si rien à proposer. */
    val launchSuggestion: StateFlow<Pair<Place, Double?>?> = combine(
        combine(screen.map { it is Screen.Home }.distinctUntilChanged(), suggestionDismissed) { home, dismissed ->
            home &&
                !dismissed
        },
        userLocation.map {
            it?.toGeoPoint()?.let { p -> GeoPoint(round2(p.latitude), round2(p.longitude)) }
        }.distinctUntilChanged(),
        combine(prefs.home, prefs.work, container.trips.trips) { h, w, t -> Triple(h, w, t) },
        tenMinuteTicker(),
    ) { show, here, (home, work, trips), _ ->
        if (show) {
            com.masar.data.trips.LaunchSuggester.suggest(java.time.ZonedDateTime.now(), trips, home, work, here)?.let {
                it to
                    here
            }
        } else {
            null
        }
    }
        .distinctUntilChanged()
        .mapLatest { input ->
            val (place, here) = input ?: return@mapLatest null
            val eta = here?.let {
                (container.routing.routes(it, place.location, routeOptions.value, alternatives = 0) as? Outcome.Success)
                    ?.value?.firstOrNull()?.durationSeconds
            }
            place to eta
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    fun acceptSuggestion() {
        launchSuggestion.value?.first?.let { showPreview(it) }
    }

    fun dismissSuggestion() {
        suggestionDismissed.value = true
    }

    // --- Commandes vocales (B) --------------------------------------------------------------------

    private val _overviewRequest = MutableStateFlow(0)

    /** Incrémenté à chaque demande de vue d'ensemble (bouton ou voix) : l'écran cadre le trajet restant. */
    val overviewRequest: StateFlow<Int> = _overviewRequest.asStateFlow()

    fun showOverview() {
        _overviewRequest.value++
    }

    /** Phrase reconnue par le micro : action correspondante, sinon recherche de destination. */
    fun onVoice(spoken: String) {
        val command = VoiceCommandParser.parse(spoken) ?: return
        if (engine.state.value is NavigationState.Active && onGuidanceVoice(command)) return
        when (command) {
            is VoiceCommand.Places -> openPlacesByVoice(command)
            VoiceCommand.GoHome -> onShortcut(SearchTarget.HOME)
            VoiceCommand.GoWork -> onShortcut(SearchTarget.WORK)
            VoiceCommand.Mute -> if (voiceEnabled.value) toggleVoice()
            VoiceCommand.Unmute -> if (!voiceEnabled.value) toggleVoice()
            is VoiceCommand.Search -> openSearch(SearchTarget.DESTINATION, command.text)
            else -> Unit
        }
    }

    private fun openPlacesByVoice(command: VoiceCommand.Places) {
        val navigating = engine.state.value is NavigationState.Active
        val sort = if (command.cheapest) ParkingSort.CHEAPEST else ParkingSort.RECOMMENDED
        openPlaces(if (navigating) PlacesMode.ALONG_ROUTE else PlacesMode.AROUND_ME, command.category, sort = sort)
    }

    /** Commandes propres au guidage ; false si la commande ne le concerne pas. */
    private fun onGuidanceVoice(command: VoiceCommand): Boolean {
        val active = engine.state.value as? NavigationState.Active ?: return false
        val action: (() -> Unit)? = when (command) {
            is VoiceCommand.Report -> ({ report(command.type) })
            VoiceCommand.Stop -> ::stopNavigation
            VoiceCommand.OtherRoutes -> ({ showRouteChoices(spoken = true) })
            VoiceCommand.Overview -> ::showOverview
            else -> midTripAction(command, active)
        }
        action?.invoke()
        return action != null
    }

    /** Questions en cours de trajet : temps restant, trajet principal, maison, travail, parking. */
    private fun midTripAction(command: VoiceCommand, active: NavigationState.Active): (() -> Unit)? {
        val parking = command is VoiceCommand.Places && command.category == PoiCategory.PARKING && !command.cheapest
        if (command is VoiceCommand.Places && command.addStop) {
            return { viewModelScope.launch { addStopByVoice(active, command) } }
        }
        return when {
            command == VoiceCommand.Remaining -> ({ sayRemaining(active) })
            command == VoiceCommand.MainRoute -> ({ backToMainRoute(active) })
            command == VoiceCommand.GoHome -> home.value?.let { place -> { goByVoice(place) } }
            command == VoiceCommand.GoWork -> work.value?.let { place -> { goByVoice(place) } }
            parking -> ({ viewModelScope.launch { proposeParkingByVoice(active) } })
            else -> null
        }
    }

    private val phrases = com.masar.navigation.InstructionLanguage.phrases()

    /** Habitudes de conduite à cette heure : le même temps restant qu'à l'écran. */
    /** « OK Masar » sans commande : « Oui ? », la suite est écoutée. */
    fun onWakeWord() = engine.say(phrases.listening())

    val voiceBusy: Boolean get() = engine.isSpeaking

    private fun etaFactor() =
        com.masar.data.trips.EtaLearning.factor(container.trips.trips.value, java.time.LocalTime.now().hour)

    private fun remainingSeconds(active: NavigationState.Active) = active.remainingSeconds(etaFactor())

    private fun sayRemaining(active: NavigationState.Active) {
        val seconds = remainingSeconds(active)
        val meters = active.progress?.remainingDistanceMeters ?: active.route.distanceMeters
        engine.say(phrases.remaining(seconds, meters, java.time.LocalTime.now().plusSeconds(seconds.toLong())))
    }

    /** Itinéraire choisi au départ (ou après un changement de destination, d'étape) : la référence. */
    private var mainRoute: Route? = null

    private fun backToMainRoute(active: NavigationState.Active) {
        val main = mainRoute ?: active.route
        val position = active.progress?.position ?: return
        when (val plan = com.masar.navigation.MainRoute.plan(main.geometry, position)) {
            com.masar.navigation.MainRoute.Plan.OnRoute -> if (active.route === main) {
                engine.say(phrases.alreadyOnMainRoute())
            } else {
                engine.switchRoute(main, announce = false)
                engine.say(phrases.backToMainRoute())
            }
            is com.masar.navigation.MainRoute.Plan.Rejoin -> viewModelScope.launch {
                val result = container.routing.routes(
                    from = position,
                    to = active.destination.location,
                    options = active.options,
                    headingDegrees = active.progress.bearingDegrees?.toDouble(),
                    alternatives = 0,
                    via = listOfNotNull(plan.point) + active.stops.map { it.location },
                )
                val route = (result as? Outcome.Success)?.value?.firstOrNull() ?: return@launch
                if (engine.state.value !is NavigationState.Active) return@launch
                engine.switchRoute(route, announce = false)
                engine.say(phrases.backToMainRoute())
            }
        }
    }

    /** « On rentre à la maison » en route : nouvelle destination tout de suite ; sinon, la recherche. */
    private fun goByVoice(place: Place) {
        engine.changeDestination(place, announce = false)
        engine.say(phrases.newDestination(place.name))
    }

    /** « Ajoute une station » en route : le meilleur lieu devant moi devient une étape, sans passer par la liste. */
    private suspend fun addStopByVoice(active: NavigationState.Active, command: VoiceCommand.Places) {
        val geometry = active.route.geometry
        val along = active.progress?.distanceAlongMeters ?: 0.0
        val line = geometry.sample(along, along + VOICE_STOP_LOOKAHEAD_M, VOICE_STOP_STEP_M)
        val found = (container.places.alongLine(command.category, line, VOICE_STOP_RADIUS_M) as? Outcome.Success)
            ?.value.orEmpty()
        val fuel = settings.value.fuelType
        val price: ((com.masar.data.places.Poi) -> Double?)? =
            if (command.cheapest && command.category == PoiCategory.FUEL) ({ it.fuelPrice(fuel) }) else null
        val best = PlaceRanking.bestStop(PlaceRanking.alongRoute(found, geometry, along, LocalDateTime.now()), price)
        if (engine.state.value !is NavigationState.Active) return
        if (best == null) {
            engine.say(phrases.noPlaceAhead())
            return
        }
        val name = best.poi.name ?: best.poi.brand
        engine.addStop(Place.of(name.orEmpty(), "", best.poi.location, PlaceKind.POI), announce = false)
        engine.say(phrases.stopAdded(name, best.aheadMeters ?: best.distanceMeters))
    }

    /** « Trouve un parking » en route : le meilleur près de la destination, proposé comme à l'arrivée. */
    private suspend fun proposeParkingByVoice(active: NavigationState.Active) {
        val best = bestParkingNear(active.destination.location)
        if (engine.state.value !is NavigationState.Active) return
        if (best == null) {
            engine.say(phrases.noParkingFound())
            return
        }
        arrivalParkingFor = active.destination.location
        _arrivalParking.value = best
        engine.say(phrases.parkingProposed(best.poi.name, best.distanceMeters))
    }

    private val _jamGain = MutableStateFlow<Pair<String, Int>?>(null)

    /** Dans un bouchon : (bouchon, minutes gagnées par un autre itinéraire), si ça vaut le coup. */
    val jamGain: StateFlow<Pair<String, Int>?> = _jamGain.asStateFlow()
    private var jamChecked: String? = null

    /** Une fois par bouchon : un autre itinéraire (trafic en direct) fait-il gagner au moins 3 min ? */
    private suspend fun checkJam(active: NavigationState.Active) {
        val progress = active.progress ?: return
        val jam = com.masar.navigation.Jams.current(active.incidents, progress.distanceAlongMeters, progress.speedKmh)
        if (jam == null || jam.incidentId == jamChecked) return
        jamChecked = jam.incidentId
        val now = remainingSeconds(active)
        val best = engine.alternatives()
            .filter {
                it.fromTomTom &&
                    !com.masar.navigation.Jams.samePath(it.geometry, active.route.geometry, progress.position)
            }
            .minOfOrNull { it.durationSeconds } ?: return
        val gain = roundDeltaMinutes(now - best)
        if (gain >= MIN_JAM_GAIN_MIN) _jamGain.value = jam.incidentId to gain
    }

    /** ZFE interdite à ma vignette sur l'itinéraire suivi (recalculé à chaque nouvel itinéraire) : prévenir avant. */
    private suspend fun checkZfe(active: NavigationState.Active) {
        val critAir = settings.value.critAir
        if (critAir == null || active.options.mode != TravelMode.CAR) return
        val geometry = active.route.geometry
        if (zfeGuard.needsCheck(geometry)) {
            val zones = runCatching { container.lowEmissionZones.zones() }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                .getOrNull().orEmpty()
            val entry = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                com.masar.data.zfe.LowEmissionZoneCheck.entry(zones, geometry, critAir, java.time.LocalDateTime.now())
            }
            zfeGuard.set(geometry, entry)
        }
        val ahead = zfeGuard.ahead(active.progress?.distanceAlongMeters ?: return)
        _zfeAhead.value = ahead?.takeIf { it <= ZfeGuard.SHOW_M }
        if (ahead != null && zfeGuard.warnOnce(ahead)) {
            engine.say(com.masar.navigation.GuidanceWording.of(phrases).zfeAhead(ahead))
        }
    }

    /** « Autres itinéraires » pendant le guidage : null fermé, liste vide en cours de calcul. */
    private val _routeChoices = MutableStateFlow<RouteChoices?>(null)
    val routeChoices: StateFlow<RouteChoices?> = _routeChoices.asStateFlow()

    fun showRouteChoices() = showRouteChoices(spoken = false)

    /** [spoken] : demandé à la voix, on dit aussi combien il y en a et ce que gagne la meilleure. */
    private fun showRouteChoices(spoken: Boolean) {
        _routeChoices.value = RouteChoices(loading = true)
        viewModelScope.launch {
            val routes = engine.alternatives()
            if (_routeChoices.value == null) return@launch
            _routeChoices.value = RouteChoices(routes = routes, loading = false)
            val active = engine.state.value as? NavigationState.Active ?: return@launch
            if (spoken) {
                val now = remainingSeconds(active)
                val best = routes.minOfOrNull { it.durationSeconds * etaFactor() }
                engine.say(phrases.routeChoices(routes.size, best?.let { roundDeltaMinutes(it - now) }))
            }
        }
    }

    fun chooseRoute(route: Route?) {
        _routeChoices.value = null
        route?.let(engine::switchRoute)
    }

    /** Nouvelle destination en route : recherche, puis aperçu ; le guidage en cours continue d'ici là. */
    fun changeDestination() {
        _routeChoices.value = null
        openSearch(SearchTarget.DESTINATION)
    }

    /** La proposition s'efface seule après 45 s sans réponse (« Non » implicite) : la carte reste dégagée. */
    private fun showPrayerStop(suggestion: PrayerStopSuggestion) {
        _prayerStop.value = suggestion
        viewModelScope.launch {
            delay(PRAYER_CARD_MS)
            if (_prayerStop.value === suggestion) _prayerStop.value = null
        }
    }

    /** « Y aller » : la mosquée devient une étape ; « Non merci » : plus de proposition pour cette prière. */
    fun answerPrayerStop(answer: PrayerAnswer) {
        val suggestion = _prayerStop.value ?: return
        _prayerStop.value = null
        val poi = suggestion.mosque.poi
        val mosque = Place.of(
            poi.name ?: container.appContext.getString(R.string.prayer_stop_mosque),
            "",
            poi.location,
            PlaceKind.POI,
        )
        when (answer) {
            PrayerAnswer.NO -> Unit
            // D'abord la mosquée : étape avant la destination.
            PrayerAnswer.FIRST -> engine.addStop(mosque)
            // Après l'arrivée : la destination devient une étape, le guidage continue vers la mosquée.
            PrayerAnswer.AFTER_ARRIVAL -> engine.continueAfterArrival(mosque)
        }
    }

    // --- À l'arrivée (C) : parking proposé, photo de la place, rappel du ticket ----------------------

    private suspend fun checkArrivalParking(active: NavigationState.Active) {
        val remaining = active.progress?.remainingDistanceMeters ?: return
        val destination = active.destination.location
        if (remaining > ARRIVAL_PARKING_M || arrivalParkingFor == destination) return
        arrivalParkingFor = destination
        if (active.options.mode != TravelMode.CAR ||
            active.destination.name.contains("parking", ignoreCase = true)
        ) {
            return
        }
        val best = bestParkingNear(destination) ?: return
        if (engine.state.value is NavigationState.Active) _arrivalParking.value = best
    }

    private suspend fun bestParkingNear(destination: GeoPoint): RankedPoi? {
        // Sans réseau, le parking habituel reste proposé (il vient de mes visites, pas d'Internet).
        val found = (
            container.places.around(PoiCategory.PARKING, destination, ARRIVAL_PARKING_RADIUS_M) as? Outcome.Success
            )?.value.orEmpty()
        val enriched = container.parisParkingPrices.enrich(found, destination, ARRIVAL_PARKING_RADIUS_M)
            .filter { it.fitsHeight(settings.value.vehicleHeightM) }
        val ranked = PlaceRanking.parkings(
            PlaceRanking.around(enriched, destination, LocalDateTime.now()),
            ParkingSort.RECOMMENDED,
        )
        return UsualParkings.withUsual(ranked, container.usualParkings.usualFor(destination), destination)
            .firstOrNull { it.distanceMeters > MIN_PARKING_DISTANCE_M }
    }

    private val _walkAfterParking = MutableStateFlow<Place?>(null)

    /** Garé au parking proposé : la vraie destination, à rejoindre à pied (fin du trajet à pied). */
    val walkAfterParking: StateFlow<Place?> = _walkAfterParking.asStateFlow()

    fun answerArrivalParking(accept: Boolean) {
        val parking = _arrivalParking.value ?: return
        _arrivalParking.value = null
        if (accept) {
            _walkAfterParking.value = (engine.state.value as? NavigationState.Active)?.destination
            val poi = parking.poi
            _walkAfterParking.value?.let { learnParking(it.location, poi.location, poi.name) }
            engine.changeDestination(Place.of(poi.name ?: poi.brand ?: "Parking", "", poi.location, PlaceKind.POI))
        }
    }

    val carPhoto = com.masar.data.parking.CarPhotoStore(container.appContext)
    private val _carPhotoVersion = MutableStateFlow(0)

    /** Change quand la photo de la place est prise ou effacée (pour rafraîchir l'affichage). */
    val carPhotoVersion: StateFlow<Int> = _carPhotoVersion.asStateFlow()

    fun onCarPhotoTaken(saved: Boolean) {
        if (saved) _carPhotoVersion.value++
    }

    fun remindTicket(minutes: Int) = com.masar.data.parking.TicketReminder.schedule(container.appContext, minutes)

    fun clearTrips() {
        viewModelScope.launch { container.trips.clear() }
    }

    // --- Fond de carte hors ligne (L1) ------------------------------------------------------------

    val mapCatalog = container.basemaps.catalog
    val installedMaps = container.basemaps.installed
    val downloadingMap = container.basemaps.downloading

    /** Style local quand une carte téléchargée couvre ma position (null : fond de carte en ligne). */
    val offlineStyle: StateFlow<String?> = combine(
        userLocation.map {
            it?.toGeoPoint()?.let { p -> GeoPoint(round2(p.latitude), round2(p.longitude)) }
        }.distinctUntilChanged(),
        isNight,
        installedMaps,
    ) { here, night, _ -> here to night }
        .mapLatest { (here, night) ->
            here?.let { container.basemaps.localStyle(it, night, java.util.Locale.getDefault().language) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    fun downloadMap(info: com.masar.data.offline.MapInfo) {
        viewModelScope.launch { _packError.value = (container.basemaps.download(info) as? Outcome.Failure)?.error }
    }

    fun deleteMap(region: String) {
        viewModelScope.launch { container.basemaps.delete(region) }
    }

    /** Horaires saisis pour les mosquées (FEATURES O5). */
    val mosqueSchedules: StateFlow<List<MosqueSchedule>> = container.mosqueTimes.schedules

    fun saveMosqueTimes(schedule: MosqueSchedule) {
        viewModelScope.launch { container.mosqueTimes.save(schedule) }
    }

    fun deleteMosqueTimes(location: GeoPoint) {
        viewModelScope.launch { container.mosqueTimes.remove(location) }
    }

    fun toggleOpenOnly() = updatePlaces { it.copy(openOnly = !it.openOnly) }

    fun retryPlaces() = loadPlaces()

    private fun loadPlaces() {
        val state = _screen.value as? Screen.Places ?: return
        placesJob?.cancel()
        updatePlaces { it.copy(isLoading = true, error = null, results = emptyList()) }
        placesJob = viewModelScope.launch {
            val now = LocalDateTime.now()
            val active = engine.state.value as? NavigationState.Active
            val result: Outcome<List<RankedPoi>> = when {
                state.mode == PlacesMode.ALONG_ROUTE && active != null ->
                    alongRoute(state.category, active.route.geometry, active.progress?.distanceAlongMeters ?: 0.0, now)
                state.mode == PlacesMode.ALONG_ROUTE && previewRoute(state) != null ->
                    alongRoute(state.category, previewRoute(state)!!.geometry, 0.0, now)
                state.reference != null -> around(state.category, state.reference, now)
                else -> Outcome.Failure(AppError.NoLocation)
            }
            when (result) {
                is Outcome.Success -> {
                    val unsorted = prepare(state, result.value, now)
                    val list = sortPlaces(state.category, unsorted, state.parkingSort)
                    updatePlaces { it.copy(results = list, unsorted = unsorted, isLoading = false) }
                }
                is Outcome.Failure -> updatePlaces { it.copy(isLoading = false, error = result.error) }
            }
        }
    }

    /** Lieux autour d'un point ; parkings trop bas pour le véhicule écartés, tarifs parisiens ajoutés. */
    private suspend fun around(
        category: PoiCategory,
        reference: GeoPoint,
        now: LocalDateTime,
    ): Outcome<List<RankedPoi>> {
        val radius = if (category == PoiCategory.PARKING) PARKING_RADIUS_M else AROUND_RADIUS_M
        return when (val r = container.places.around(category, reference, radius)) {
            is Outcome.Success -> {
                val pois = if (category == PoiCategory.PARKING) {
                    container.parisParkingPrices.enrich(r.value, reference, radius)
                        .filter { it.fitsHeight(settings.value.vehicleHeightM) }
                } else {
                    r.value
                }
                Outcome.Success(PlaceRanking.around(pois, reference, now))
            }
            is Outcome.Failure -> r
        }
    }

    /** Filtre « avant la prière » et prix des carburants (stations françaises). */
    private suspend fun prepare(state: Screen.Places, results: List<RankedPoi>, now: LocalDateTime): List<RankedPoi> {
        var list = results
        state.beforePrayer?.let { prayer -> list = NextPrayerFilter.reachableBefore(list, prayer, now) }
        if (state.category == PoiCategory.FUEL) {
            val enriched = container.fuelPrices.enrich(list.map { it.poi }).associateBy { it.id }
            list = list.map { r -> enriched[r.poi.id]?.let { r.copy(poi = it) } ?: r }
        }
        return list
    }

    /** Itinéraire de l'aperçu d'où vient la recherche « sur le trajet » avant le départ. */
    private fun previewRoute(state: Screen.Places): Route? =
        (state.returnTo as? Screen.Preview)?.let { it.routes.getOrNull(it.selected) }

    private suspend fun alongRoute(
        category: PoiCategory,
        geometry: com.masar.core.geo.RouteGeometry,
        along: Double,
        now: LocalDateTime,
    ): Outcome<List<RankedPoi>> {
        val line = geometry.sample(along, along + ALONG_ROUTE_LOOKAHEAD_M, ALONG_ROUTE_SAMPLE_STEP_M)
        return when (val r = container.places.alongLine(category, line, ALONG_ROUTE_RADIUS_M)) {
            is Outcome.Success -> Outcome.Success(PlaceRanking.alongRoute(r.value, geometry, along, now))
            is Outcome.Failure -> r
        }
    }

    fun onPoiSelected(poi: Poi) {
        val state = _screen.value as? Screen.Places ?: return
        val place = Place.of(
            name = poi.name ?: poi.brand ?: "",
            address = listOfNotNull(poi.tags["addr:street"], poi.tags["addr:city"]).joinToString(", "),
            location = poi.location,
            kind = PlaceKind.POI,
        )
        val fromPreview = state.returnTo as? Screen.Preview
        if (state.mode == PlacesMode.ALONG_ROUTE && engine.state.value is NavigationState.Active) {
            engine.addStop(place)
            _screen.value = Screen.Navigation
        } else if (state.mode == PlacesMode.ALONG_ROUTE && fromPreview != null) {
            // Avant le départ : même destination, en passant par ce lieu.
            _screen.value = fromPreview.copy(
                stops = (fromPreview.stops + place).take(NavigationEngine.MAX_STOPS),
                autoStart = false,
                countdown = null,
            )
            loadRoutes()
        } else {
            showPreview(place, suggestParkings = poi.category != PoiCategory.PARKING, autoStart = false)
        }
    }

    /** Urgences (FEATURES O4) : guidage immédiat vers l'hôpital avec urgences le plus proche. */
    fun emergency() {
        val here = userLocation.value?.toGeoPoint() ?: return
        viewModelScope.launch {
            val result = container.places.around(PoiCategory.HOSPITAL, here, EMERGENCY_RADIUS_M)
            val hospitals = (result as? Outcome.Success)?.value.orEmpty()
            val ranked = PlaceRanking.around(hospitals, here, LocalDateTime.now())
            val target = ranked.firstOrNull { it.poi.hasEmergency } ?: ranked.firstOrNull() ?: return@launch
            if (engine.state.value is NavigationState.Active) engine.stop()
            showPreview(
                Place.of(target.poi.name ?: "", "", target.poi.location, PlaceKind.POI),
                startImmediately = true,
            )
        }
    }

    // --- Guidage ----------------------------------------------------------------------------------

    fun stopNavigation() {
        engine.stop()
        _screen.value = Screen.Home
    }

    fun finishArrival() {
        engine.dismissArrival()
        companion.clearSummary()
        _walkAfterParking.value = null
        _screen.value = Screen.Home
    }

    /** Depuis le parking : itinéraire à pied jusqu'à la destination d'origine. */
    fun walkToDestination() {
        val destination = _walkAfterParking.value ?: return
        engine.dismissArrival()
        _walkAfterParking.value = null
        showPreview(destination, mode = TravelMode.WALK, suggestParkings = false, autoStart = false)
    }

    fun repeatInstruction() = engine.repeatInstruction()

    /** Astuce vue : elle ne revient plus. */
    fun tipSeen(id: String) = updateSettings { it.copy(tipsSeen = it.tipsSeen + id) }

    /** Contourne la petite ZFE traversée par l'itinéraire (le serveur refuse les grandes zones). */
    fun avoidZfe() {
        val zone = (_screen.value as? Screen.Preview)?.zfe?.zone?.takeIf { it.avoidable } ?: return
        cancelCountdown()
        updatePreview { it.copy(avoidZone = zone, zfe = null) }
        loadRoutes()
    }

    /** Retire une étape choisie avant de partir et recalcule. */
    fun removePreviewStop(index: Int) {
        updatePreview { it.copy(stops = it.stops.filterIndexed { i, _ -> i != index }) }
        loadRoutes()
    }

    // --- Étapes, météo, cartes du trajet, pause, bilan, erreur de carte (lot H) -------------------

    /** « Ajouter une étape » dans l'aperçu : recherche, puis retour à l'aperçu avec l'étape en plus. */
    private var stopFor: Screen.Preview? = null

    fun searchStop() {
        val preview = _screen.value as? Screen.Preview ?: return
        cancelCountdown()
        stopFor = preview.copy(countdown = null)
        openSearch(SearchTarget.STOP)
    }

    private fun addPreviewStop(place: Place) {
        val preview = stopFor ?: return
        stopFor = null
        _screen.value = preview.copy(
            stops = (preview.stops + place).take(NavigationEngine.MAX_STOPS),
            autoStart = false,
        )
        loadRoutes()
    }

    /** « + » dans la recherche : le lieu devient une étape, la recherche continue pour la destination finale. */
    fun addSearchStop(place: Place) {
        val pending = _search.value.pendingStops
        if (pending.size >= NavigationEngine.MAX_STOPS) return
        _search.value = SearchUiState(pendingStops = pending + place)
    }

    fun removeSearchStop(index: Int) {
        _search.value =
            _search.value.copy(pendingStops = _search.value.pendingStops.filterIndexed { i, _ -> i != index })
    }

    /** Déplace un point du trajet (étapes puis destination) : la destination peut devenir une étape. */
    fun moveStop(from: Int, to: Int) {
        val preview = _screen.value as? Screen.Preview ?: return
        val points = (preview.stops + preview.destination).toMutableList()
        if (from !in points.indices || to !in points.indices || from == to) return
        points.add(to, points.removeAt(from))
        applyItinerary(preview, points)
    }

    /** Inverse l'ordre des étapes et de la destination (je pars toujours de ma position). */
    fun reverseStops() {
        val preview = _screen.value as? Screen.Preview ?: return
        applyItinerary(preview, (preview.stops + preview.destination).reversed())
    }

    private fun applyItinerary(preview: Screen.Preview, points: List<Place>) {
        cancelCountdown()
        _screen.value = preview.copy(
            destination = points.last(),
            stops = points.dropLast(1),
            countdown = null,
            autoStart = false,
            streetParking = if (points.last() == preview.destination) preview.streetParking else null,
            nearbyParkings = if (points.last() == preview.destination) preview.nearbyParkings else emptyList(),
        )
        loadRoutes()
    }

    /** Remet les étapes dans l'ordre le plus court (à vol d'oiseau), puis recalcule. */
    fun optimizeStops() {
        val preview = _screen.value as? Screen.Preview ?: return
        val from = userLocation.value?.toGeoPoint() ?: return
        val ordered = com.masar.data.routing.StopOrder.optimize(from, preview.stops, preview.destination.location) {
            it.location
        }
        if (ordered == preview.stops) return
        cancelCountdown()
        updatePreview { it.copy(stops = ordered) }
        loadRoutes()
    }

    /** Ordre déjà optimal ? (le bouton « Optimiser » ne s'affiche que s'il raccourcit le trajet). */
    fun canOptimize(preview: Screen.Preview): Boolean {
        if (preview.stops.size < 2) return false
        val from = userLocation.value?.toGeoPoint() ?: return false
        val to = preview.destination.location
        val ordered = com.masar.data.routing.StopOrder.optimize(from, preview.stops, to) { it.location }
        return ordered != preview.stops
    }

    private var extrasJob: Job? = null

    /** Météo et cartes hors ligne de l'itinéraire choisi (discret : rien en cas d'échec). */
    private fun loadRouteExtras() {
        val preview = _screen.value as? Screen.Preview ?: return
        val route = preview.routes.getOrNull(preview.selected) ?: return
        if (preview.mode == TravelMode.CAR && settings.value.shows(OptionalFeature.ROUTE_DOWNLOAD)) {
            val download = companion.downloadFor(route).takeUnless { it.isEmpty }
            updatePreview { if (it.routes.getOrNull(it.selected) === route) it.copy(download = download) else it }
        }
        if (!settings.value.shows(OptionalFeature.WEATHER) || route.distanceMeters < MIN_WEATHER_DISTANCE_M) return
        extrasJob?.cancel()
        extrasJob = viewModelScope.launch {
            val weather = companion.weather(route)
            updatePreview { if (it.routes.getOrNull(it.selected) === route) it.copy(weather = weather) else it }
        }
    }

    /** « Télécharger pour ce trajet » : cartes et lieux des régions traversées, l'un après l'autre. */
    fun downloadForRoute() {
        val download = (_screen.value as? Screen.Preview)?.download ?: return
        updatePreview { it.copy(download = null) }
        viewModelScope.launch {
            download.maps.forEach { info ->
                (container.basemaps.download(info) as? Outcome.Failure)?.let { _packError.value = it.error }
            }
            download.packs.forEach { info ->
                (container.offlinePacks.download(info) as? Outcome.Failure)?.let { _packError.value = it.error }
            }
        }
    }

    /** Pause proposée : « Y aller » ajoute l'aire comme étape. */
    fun answerRestStop(accept: Boolean) {
        val area = companion.answerRest(accept) ?: return
        val poi = area.poi
        engine.addStop(Place.of(poi.name ?: poi.brand.orEmpty(), "", poi.location, PlaceKind.POI))
    }

    private val _mapErrorSent = MutableStateFlow<Boolean?>(null)

    /** Résultat du dernier signalement d'erreur de carte (true : envoyé), pour le message de confirmation. */
    val mapErrorSent: StateFlow<Boolean?> = _mapErrorSent.asStateFlow()

    /** Erreur de carte à ma position (ou à la destination à l'arrivée), envoyée à OpenStreetMap. */
    fun reportMapError(text: String) {
        val arrived = (engine.state.value as? NavigationState.Arrived)?.destination?.location
        val point = arrived ?: userLocation.value?.toGeoPoint() ?: run {
            _mapErrorSent.value = false
            return
        }
        viewModelScope.launch { _mapErrorSent.value = companion.reportMapError(point, text) }
    }

    fun mapErrorShown() {
        _mapErrorSent.value = null
    }

    fun latestGpsTrace(): java.io.File? = container.gpsTraces.latest()

    // --- Mises à jour (version de test publiée sur GitHub) ----------------------------------------

    private val _update = MutableStateFlow<UpdateState?>(null)

    /** Nouvelle version disponible, en téléchargement, ou téléchargement échoué ; null : rien à proposer. */
    val update: StateFlow<UpdateState?> = _update.asStateFlow()

    private val _updateCheckResult = MutableStateFlow<UpdateCheckResult?>(null)

    /** Résultat de « Vérifier les mises à jour » (réglages), pour le message affiché. */
    val updateCheckResult: StateFlow<UpdateCheckResult?> = _updateCheckResult.asStateFlow()

    private val updatePrefs by lazy {
        container.appContext.getSharedPreferences("updates", android.content.Context.MODE_PRIVATE)
    }

    /** Au démarrage : une vérification par jour au plus ; depuis les réglages ([manual]) : tout de suite. */
    fun checkForUpdates(manual: Boolean = false) {
        val current = com.masar.BuildConfig.VERSION_CODE
        // Version construite sur un poste de développement (numéro 1) : pas de proposition automatique.
        if (!manual && current <= 1) return
        val now = System.currentTimeMillis()
        if (!manual && now - updatePrefs.getLong(KEY_LAST_CHECK, 0) < UPDATE_CHECK_INTERVAL_MS) return
        viewModelScope.launch {
            if (manual) _updateCheckResult.value = UpdateCheckResult.CHECKING
            val result = container.updates.check(current)
            val found = result.getOrNull()
            if (result.isSuccess) updatePrefs.edit { putLong(KEY_LAST_CHECK, now) }
            val dismissed = updatePrefs.getInt(KEY_DISMISSED, 0)
            if (found != null && (manual || found.build > dismissed)) offer(found)
            if (manual) {
                _updateCheckResult.value = when {
                    result.isFailure -> UpdateCheckResult.FAILED
                    found != null -> UpdateCheckResult.FOUND
                    else -> UpdateCheckResult.UP_TO_DATE
                }
            }
        }
    }

    /** Nouvelle version : « Installer » tout de suite si elle est déjà téléchargée, sinon « Mettre à jour ». */
    private fun offer(found: com.masar.data.update.AvailableUpdate) {
        if (_update.value is UpdateState.Downloading) return
        val ready = container.updates.downloaded(container.appContext, found) != null
        _update.value = if (ready) UpdateState.Ready(found) else UpdateState.Available(found)
    }

    fun updateCheckShown() {
        _updateCheckResult.value = null
    }

    /** « Mettre à jour » : téléchargement, puis l'installateur d'Android (autorisation demandée une fois). */
    fun installUpdate() {
        val update = _update.value?.update ?: return
        val context = container.appContext
        if (!com.masar.data.update.UpdateChecker.canInstall(context)) {
            // Autorisation Android d'installer : la mise à jour reprend d'elle-même au retour dans l'appli.
            awaitingInstallPermission = true
            com.masar.data.update.UpdateChecker.openInstallPermission(context)
            return
        }
        awaitingInstallPermission = false
        container.updates.downloaded(context, update)?.let { apk ->
            // Déjà téléchargée : on ouvre l'installateur tout de suite.
            if (com.masar.data.update.UpdateChecker.install(context, apk)) _update.value = UpdateState.Ready(update)
            return
        }
        _update.value = UpdateState.Downloading(update)
        viewModelScope.launch {
            val apk = container.updates.download(context, update) { progress ->
                _update.value = UpdateState.Downloading(update, progress)
            }
            _update.value = if (apk != null && com.masar.data.update.UpdateChecker.install(context, apk)) {
                // Si l'installateur est fermé sans installer, « Installer » le rouvre sans retélécharger.
                UpdateState.Ready(update)
            } else {
                UpdateState.Failed(update)
            }
        }
    }

    private var awaitingInstallPermission = false

    /** Retour dans l'appli : si l'installation vient d'être autorisée, la mise à jour continue toute seule. */
    fun onAppResumed() {
        if (awaitingInstallPermission &&
            com.masar.data.update.UpdateChecker.canInstall(container.appContext)
        ) {
            installUpdate()
        }
        checkForUpdates()
    }

    /** « Plus tard » : plus de bandeau pour cette version (la suivante sera proposée). */
    fun dismissUpdate() {
        _update.value?.update?.let { updatePrefs.edit { putInt(KEY_DISMISSED, it.build) } }
        _update.value = null
    }

    fun setCarBluetooth(address: String?, name: String?) =
        updateSettings { it.copy(carBluetooth = address, carBluetoothName = name) }

    fun toggleVoice() {
        val enabled = !voiceEnabled.value
        viewModelScope.launch { prefs.setVoiceEnabled(enabled) }
        engine.setMuted(!enabled)
    }

    fun report(type: RoadNoteType) {
        engine.report(type)
        if (settings.value.lastReport != type.name) updateSettings { it.copy(lastReport = type.name) }
    }
    fun undoReport() = engine.undoReport()
    fun answerNotePrompt(stillThere: Boolean) = engine.answerNotePrompt(stillThere)

    // --- Réglages et prière -----------------------------------------------------------------------

    fun openSettings() {
        _screen.value = Screen.Settings
    }

    fun openPrayer() {
        _screen.value = Screen.Prayer
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            val before = settings.value.departureAlertMinutes
            prefs.updateSettings(transform)
            if (settings.value.departureAlertMinutes != before) {
                com.masar.data.trips.DepartureAlert.schedule(container.appContext, settings.value.departureAlertMinutes)
            }
            refreshAppointment()
        }
    }

    fun clearNotes() {
        viewModelScope.launch { container.notes.clear() }
    }

    fun refreshPackCatalog() {
        viewModelScope.launch { container.basemaps.refreshCatalog() }
        viewModelScope.launch {
            _packError.value = (container.offlinePacks.refreshCatalog() as? Outcome.Failure)?.error
        }
    }

    fun downloadPack(info: PackInfo) {
        viewModelScope.launch {
            _packError.value = (container.offlinePacks.download(info) as? Outcome.Failure)?.error
        }
    }

    /** Import d'un fichier de pack choisi dans le sélecteur de fichiers Android. */
    fun importPack(uri: android.net.Uri) {
        viewModelScope.launch {
            _packError.value = (container.offlinePacks.import(uri) as? Outcome.Failure)?.error
        }
    }

    fun deletePack(region: String) {
        viewModelScope.launch { container.offlinePacks.delete(region) }
    }

    /** « Toute la France » : tous les packs du groupe, ou leur suppression. */
    fun downloadPackGroup(group: String) {
        viewModelScope.launch {
            _packError.value =
                (container.offlinePacks.downloadGroup(group) as? Outcome.Failure)?.error
        }
    }

    fun deletePackGroup(group: String) {
        viewModelScope.launch { container.offlinePacks.deleteGroup(group) }
    }

    fun toggleMapLayer(layer: String) = updateSettings { s ->
        s.copy(mapLayers = if (layer in s.mapLayers) s.mapLayers - layer else s.mapLayers + layer)
    }

    fun clearBeacons() {
        viewModelScope.launch { container.beacons.clear() }
    }

    /** Scénario simulé au prochain guidage (Réglages › Outils de test). */
    val simulation: StateFlow<com.masar.navigation.SimulationScenario?> = container.simulation.asStateFlow()

    fun setSimulation(scenario: com.masar.navigation.SimulationScenario?) {
        container.simulation.value = scenario
    }

    private val replays = TraceReplays(container.gpsTraces, container.routing, container.io)
    private val _traces = MutableStateFlow<List<TraceSummary>>(emptyList())

    /** Trajets enregistrés sur le téléphone, à rejouer (Réglages › Outils de test). */
    val traces: StateFlow<List<TraceSummary>> = _traces.asStateFlow()

    fun loadTraces() {
        viewModelScope.launch { _traces.value = replays.list() }
    }

    /** Rejoue un trajet enregistré [speed] fois plus vite : vrai guidage, positions de l'enregistrement. */
    fun replayTrace(name: String, speed: Int, onFailure: () -> Unit) {
        viewModelScope.launch {
            val options = routeOptions.value
            val prepared = replays.prepare(name, options) ?: return@launch onFailure()
            if (engine.state.value !is NavigationState.Idle) engine.stop()
            container.replay.value = com.masar.navigation.TraceReplay(prepared.points, speed)
            val destination = Place.of(
                container.appContext.getString(R.string.replay_destination),
                "",
                prepared.end,
                PlaceKind.ADDRESS,
            )
            engine.start(destination, prepared.route, options, muted = !voiceEnabled.value)
            container.startNavigationService()
            _screen.value = Screen.Navigation
        }
    }

    val tripQuality: StateFlow<List<com.masar.navigation.TripQualityReport>> = container.tripQuality.reports

    fun clearTripQuality() {
        viewModelScope.launch { container.tripQuality.clear() }
    }

    fun clearAllData() {
        viewModelScope.launch {
            prefs.clearAll()
            container.tripQuality.clear()
            container.usualParkings.clear()
            container.notes.clear()
            container.beacons.clear()
        }
    }

    fun exportData(): String = backup().encode()

    /** Sauvegarde complète (changement de téléphone), voir [com.masar.data.backup.Backup]. */
    fun backup(): com.masar.data.backup.Backup {
        val options = routeOptions.value
        return com.masar.data.backup.Backup(
            home = home.value,
            work = work.value,
            parkedCar = parkedCar.value,
            history = history.value,
            avoidTolls = options.avoidTolls,
            avoidHighways = options.avoidHighways,
            avoidFerries = options.avoidFerries,
            mosques = container.mosqueTimes.schedules.value,
            trips = container.trips.trips.value,
            beacons = container.beacons.beacons.value,
            favorites = prefs.favorites.value,
        )
    }

    private val _backupMessage = MutableStateFlow<Boolean?>(null)

    /** Résultat de la dernière restauration (true : réussie), affiché dans les réglages. */
    val backupMessage: StateFlow<Boolean?> = _backupMessage.asStateFlow()

    fun restore(text: String?) {
        val data = text?.let(com.masar.data.backup.Backup::decode)
        if (data == null) {
            _backupMessage.value = false
            return
        }
        viewModelScope.launch {
            data.home?.let { prefs.setHome(it) }
            data.work?.let { prefs.setWork(it) }
            data.parkedCar?.let { prefs.setParkedCar(it) }
            prefs.restoreHistory(data.history)
            if (data.favorites.isNotEmpty()) prefs.setFavorites(data.favorites)
            prefs.setRouteOptions(
                routeOptions.value.copy(
                    avoidTolls = data.avoidTolls,
                    avoidHighways = data.avoidHighways,
                    avoidFerries = data.avoidFerries,
                ),
            )
            container.mosqueTimes.replaceAll(data.mosques)
            container.trips.replaceAll(data.trips)
            container.beacons.replaceAll(data.beacons)
            _backupMessage.value = true
        }
    }

    // --- Retour arrière ---------------------------------------------------------------------------

    /** Retourne false si l'écran d'accueil est déjà affiché (l'activité gère alors le retour). */
    fun back(): Boolean {
        when (val current = _screen.value) {
            Screen.Home, Screen.Navigation -> return false
            is Screen.Search -> {
                val preview = stopFor.takeIf { current.target == SearchTarget.STOP }
                stopFor = null
                _screen.value = preview ?: homeOrGuidance()
            }
            Screen.Settings, Screen.Prayer -> _screen.value = homeOrGuidance()
            is Screen.Preview -> {
                routesJob?.cancel()
                countdownJob?.cancel()
                _screen.value = homeOrGuidance()
            }
            is Screen.Places -> {
                placesJob?.cancel()
                _screen.value = current.returnTo
            }
        }
        return true
    }

    /** Pendant un guidage, revenir en arrière ramène au guidage (changement de destination abandonné). */
    private fun homeOrGuidance(): Screen =
        if (engine.state.value is NavigationState.Active) Screen.Navigation else Screen.Home

    private inline fun updatePreview(transform: (Screen.Preview) -> Screen.Preview) {
        val current = _screen.value
        if (current is Screen.Preview) _screen.value = transform(current)
    }

    private inline fun updatePlaces(transform: (Screen.Places) -> Screen.Places) {
        val current = _screen.value
        if (current is Screen.Places) _screen.value = transform(current)
    }

    private fun minuteTicker() = flow {
        while (true) {
            emit(Unit)
            delay(ONE_MINUTE_MS)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val MAP_UPDATE_DELAY_MS = 20_000L
        const val ETA_REFRESH_MS = 600_000L
        const val RESUME_LOCATION_TIMEOUT_MS = 20_000L
        const val RESUME_MIN_DISTANCE_M = 200.0
        const val SAME_PLACE_M = 60.0
        const val PRAYER_CHECK_MS = 60_000L
        const val PRAYER_CARD_MS = 45_000L
        const val ARRIVAL_CHECK_MS = 10_000L
        const val ARRIVAL_PARKING_M = 800.0
        const val ARRIVAL_PARKING_RADIUS_M = 400
        const val MIN_PARKING_DISTANCE_M = 30.0
        const val VOICE_STOP_LOOKAHEAD_M = 30_000.0
        const val VOICE_STOP_STEP_M = 1_500.0
        const val VOICE_STOP_RADIUS_M = 1_000
        const val MIN_JAM_GAIN_MIN = 3
        const val LEARN_AFTER_ARRIVAL_MS = 2 * 60 * 60 * 1000L
        const val SAME_VISIT_MS = 6 * 60 * 60 * 1000L
        const val ETA_GRID = 100.0 // ~1 km
        const val MIN_ETA_DISTANCE_M = 300.0
        const val SEARCH_DEBOUNCE_MS = 300L
        const val MIN_QUERY_LENGTH = 3
        const val AUTO_START_SECONDS = 10
        const val ONE_SECOND_MS = 1_000L
        const val ONE_MINUTE_MS = 60_000L
        const val LOCATION_WAIT_STEPS = 20
        const val LOCATION_WAIT_STEP_MS = 500L
        const val MOVING_MPS = 2f
        const val AROUND_RADIUS_M = 3_000
        const val PARKING_RADIUS_M = 800
        const val NEARBY_PARKING_RADIUS_M = 600
        const val NEARBY_PARKING_COUNT = 3
        const val TRAFFIC_SAMPLES = 300
        const val TRAFFIC_STEP_M = 1_000.0
        const val EMERGENCY_RADIUS_M = 30_000
        const val ALONG_ROUTE_RADIUS_M = 2_000
        const val ALONG_ROUTE_LOOKAHEAD_M = 40_000.0
        const val ALONG_ROUTE_SAMPLE_STEP_M = 1_500.0
        const val DEFAULT_SUNRISE_HOUR = 7
        const val DEFAULT_SUNSET_HOUR = 20
        const val MIN_WEATHER_DISTANCE_M = 20_000.0
        const val KEY_LAST_CHECK = "last_check"
        const val KEY_DISMISSED = "dismissed_build"

        // Toutes les 6 h au plus : une version publiée le jour même est proposée sans attendre le lendemain.
        const val UPDATE_CHECK_INTERVAL_MS = 6 * 60 * 60 * 1_000L
    }
}

/** « Vérifier les mises à jour » : en cours, version trouvée, déjà à jour, ou vérification impossible. */
enum class UpdateCheckResult { CHECKING, FOUND, UP_TO_DATE, FAILED }

/** Mise à jour de Masar : proposée, en téléchargement, ou téléchargement échoué. */
sealed interface UpdateState {
    val update: com.masar.data.update.AvailableUpdate

    data class Available(override val update: com.masar.data.update.AvailableUpdate) : UpdateState
    data class Downloading(
        override val update: com.masar.data.update.AvailableUpdate,
        /** Avancement, de 0 à 1. */
        val progress: Float = 0f,
    ) : UpdateState
    data class Failed(override val update: com.masar.data.update.AvailableUpdate) : UpdateState

    /** Téléchargée, prête à installer (l'installateur a été ouvert, ou fermé sans installer). */
    data class Ready(override val update: com.masar.data.update.AvailableUpdate) : UpdateState
}

/** Données des calques de la carte. */
data class MapLayersData(val pois: List<Poi> = emptyList(), val zones: List<ParkingZone> = emptyList())

fun Location.toGeoPoint() = GeoPoint(latitude = latitude, longitude = longitude)

/** Arrondi à ~1 km : les horaires de prière ne changent pas sur cette distance (évite des recalculs). */
private fun GeoPoint.rounded() = GeoPoint(
    latitude = Math.round(latitude * ROUNDING) / ROUNDING,
    longitude = Math.round(longitude * ROUNDING) / ROUNDING,
)

private const val ROUNDING = 100.0

/** Calques de la carte : lieux à environ 20 km autour de moi. */
private const val LAYER_SPAN_DEG = 0.2

/** Écart en minutes entier (négatif : plus court). */
private fun roundDeltaMinutes(seconds: Double): Int = kotlin.math.round(seconds / SECONDS_PER_MINUTE_D).toInt()

private const val SECONDS_PER_MINUTE_D = 60.0
