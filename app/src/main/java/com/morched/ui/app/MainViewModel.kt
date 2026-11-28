package com.morched.ui.app

import android.location.Location
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.morched.AppContainer
import com.morched.core.common.AppError
import com.morched.core.common.Outcome
import com.morched.core.geo.GeoPoint
import com.morched.data.routing.Route
import com.morched.data.routing.RouteOptions
import com.morched.data.search.Place
import com.morched.data.search.PlaceKind
import com.morched.navigation.NavigationState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Ce que l'utilisateur cherche : une destination, ou l'adresse de la maison / du travail. */
enum class SearchTarget { DESTINATION, HOME, WORK }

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
    ) : Screen

    data object Navigation : Screen
}

data class SearchUiState(
    val query: String = "",
    val results: List<Place> = emptyList(),
    val isLoading: Boolean = false,
    val error: AppError? = null,
)

/** État de tous les écrans (un seul état par écran, immuable : docs/QUALITE.md §5). */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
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
    val navigationState = engine.state
    val voiceEnabled = prefs.voiceEnabled

    private var routesJob: Job? = null
    private var countdownJob: Job? = null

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

    fun onLocationPermissionResult(granted: Boolean) {
        _locationPermission.value = granted
    }

    // --- Accueil ---------------------------------------------------------------------------------

    fun openSearch(target: SearchTarget = SearchTarget.DESTINATION) {
        _search.value = SearchUiState()
        _screen.value = Screen.Search(target)
    }

    fun onShortcut(target: SearchTarget) {
        val place = when (target) {
            SearchTarget.HOME -> home.value
            SearchTarget.WORK -> work.value
            SearchTarget.DESTINATION -> null
        }
        if (place == null) openSearch(target) else showPreview(place)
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
        _search.value = _search.value.copy(isLoading = true, error = null)
        val near = userLocation.value?.toGeoPoint()
        when (val result = container.search.search(query, near)) {
            is Outcome.Success -> _search.value = _search.value.copy(results = result.value, isLoading = false)
            is Outcome.Failure -> _search.value = _search.value.copy(isLoading = false, error = result.error)
        }
    }

    fun onPlaceSelected(place: Place) {
        val target = (_screen.value as? Screen.Search)?.target ?: SearchTarget.DESTINATION
        viewModelScope.launch {
            when (target) {
                SearchTarget.HOME -> prefs.setHome(place.copy(kind = PlaceKind.FAVORITE))
                SearchTarget.WORK -> prefs.setWork(place.copy(kind = PlaceKind.FAVORITE))
                SearchTarget.DESTINATION -> prefs.addToHistory(place.copy(kind = PlaceKind.HISTORY))
            }
        }
        if (target == SearchTarget.DESTINATION) showPreview(place) else _screen.value = Screen.Home
    }

    fun removeFromHistory(place: Place) {
        viewModelScope.launch { prefs.removeFromHistory(place) }
    }

    // --- Aperçu d'itinéraire ----------------------------------------------------------------------

    private fun showPreview(destination: Place) {
        _screen.value = Screen.Preview(destination)
        loadRoutes()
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
            val result = container.routing.routes(
                from = origin.toGeoPoint(),
                to = preview.destination.location,
                options = routeOptions.value,
                headingDegrees = if (origin.hasBearing() && origin.hasSpeed() && origin.speed > MOVING_MPS) {
                    origin.bearing.toDouble()
                } else {
                    null
                },
            )
            when (result) {
                is Outcome.Success -> {
                    updatePreview { it.copy(routes = result.value, selected = 0, isLoading = false) }
                    startCountdown()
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
        updatePreview { it.copy(selected = index) }
    }

    fun setRouteOptions(options: RouteOptions) {
        viewModelScope.launch {
            prefs.setRouteOptions(options)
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
        countdownJob?.cancel()
        engine.start(preview.destination, route, routeOptions.value, muted = !voiceEnabled.value)
        container.startNavigationService()
        _screen.value = Screen.Navigation
    }

    // --- Guidage ----------------------------------------------------------------------------------

    fun stopNavigation() {
        engine.stop()
        _screen.value = Screen.Home
    }

    fun finishArrival() {
        engine.dismissArrival()
        _screen.value = Screen.Home
    }

    fun toggleVoice() {
        val enabled = !voiceEnabled.value
        viewModelScope.launch { prefs.setVoiceEnabled(enabled) }
        engine.setMuted(!enabled)
    }

    // --- Retour arrière ---------------------------------------------------------------------------

    /** Retourne false si l'écran d'accueil est déjà affiché (l'activité gère alors le retour). */
    fun back(): Boolean {
        when (_screen.value) {
            Screen.Home -> return false
            is Screen.Search -> _screen.value = Screen.Home
            is Screen.Preview -> {
                routesJob?.cancel()
                countdownJob?.cancel()
                _screen.value = Screen.Home
            }
            Screen.Navigation -> return false
        }
        return true
    }

    private inline fun updatePreview(transform: (Screen.Preview) -> Screen.Preview) {
        val current = _screen.value
        if (current is Screen.Preview) _screen.value = transform(current)
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val SEARCH_DEBOUNCE_MS = 300L
        const val MIN_QUERY_LENGTH = 3
        const val AUTO_START_SECONDS = 10
        const val ONE_SECOND_MS = 1_000L
        const val LOCATION_WAIT_STEPS = 20
        const val LOCATION_WAIT_STEP_MS = 500L
        const val MOVING_MPS = 2f
    }
}

fun Location.toGeoPoint() = GeoPoint(latitude = latitude, longitude = longitude)
