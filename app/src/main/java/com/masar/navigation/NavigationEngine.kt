package com.masar.navigation

import android.content.Context
import android.location.Location
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import com.masar.core.common.Outcome
import com.masar.core.geo.GeoMath
import com.masar.core.geo.GeoPoint
import com.masar.core.geo.RouteGeometry
import com.masar.data.location.LocationRepository
import com.masar.data.notes.RoadNote
import com.masar.data.notes.RoadNoteType
import com.masar.data.notes.RoadNotesStore
import com.masar.data.routing.RoadAttributes
import com.masar.data.routing.Route
import com.masar.data.routing.RouteOptions
import com.masar.data.routing.RoutingRepository
import com.masar.data.routing.ShapeSpan
import com.masar.data.routing.TravelMode
import com.masar.data.search.Place
import com.masar.data.traffic.IncidentSource
import com.masar.data.traffic.RouteIncident
import com.masar.data.traffic.TrafficReport
import com.masar.navigation.tunnel.BeaconScanner
import com.masar.navigation.tunnel.BeaconStore
import com.masar.navigation.tunnel.TunnelSession
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface NavigationState {
    data object Idle : NavigationState

    data class Active(
        val destination: Place,
        val route: Route,
        val progress: RouteProgress?,
        val speedLimitKmh: Int?,
        val isOverSpeed: Boolean,
        val isRerouting: Boolean,
        val isMuted: Boolean,
        val options: RouteOptions,
        /** Étapes intermédiaires restantes, dans l'ordre (station, mosquée, ami à déposer…). */
        val stops: List<Place> = emptyList(),
        /** Étapes déjà atteintes : les lettres A, B, C… restent les mêmes sur la carte pendant le trajet. */
        val stopsPassed: Int = 0,
        /** Note de route que je viens de dépasser : « Toujours là ? ». */
        val notePrompt: RoadNote? = null,
        /** Dernière note créée, pour le bandeau « Annuler » (5 s). */
        val lastReported: RoadNote? = null,
        /** Dans un tunnel (données OSM) : la carte passe en mode nuit. */
        val inTunnel: Boolean = false,
        /** Nombre de voies de la route actuelle, si connu. */
        val lanes: Int? = null,
        /** La limitation vient de changer (affichage « intelligent » de la vitesse). */
        val limitChangedRecently: Boolean = false,
        /** Zone de vigilance où je suis, ou toute proche (jamais la position d'un radar). */
        val vigilance: Vigilance? = null,
        /** Zones de vigilance du trajet, dessinées sur la carte. */
        val vigilanceZones: List<DangerZone> = emptyList(),
        /** Position dans le tunnel recalée par une balise Bluetooth connue. */
        val beaconAssisted: Boolean = false,
        /** Prochain événement de circulation sur le trajet et sa distance (FEATURES I2). */
        val nextIncident: RouteIncident? = null,
        val nextIncidentMeters: Double? = null,
        /** Retard dû au trafic encore devant (TomTom), en secondes. */
        val trafficDelaySeconds: Int = 0,
        /** Source des informations de circulation (null : aucune donnée). */
        val trafficSource: IncidentSource? = null,
        /** Tous les événements de circulation sur le trajet (affichés sur la carte). */
        val incidents: List<RouteIncident> = emptyList(),
        /** Limitation probable (type de route) quand la vraie est inconnue : affichée « ≈ », sans alerte. */
        val probableLimitKmh: Int? = null,
        /** Signal GPS faible (précision au-delà de 30 m) : la flèche peut hésiter, on le dit. */
        val weakGps: Boolean = false,
        /**
         * Trafic en direct (TomTom) : temps réel / temps prévu pour le reste du trajet, mis à jour toutes les
         * 3 minutes. Null : pas de donnée en direct.
         */
        val liveTrafficRatio: Double? = null,
        /** Retard constaté sur la route (ralentissement, bouchon) quand le trafic en direct est inconnu. */
        val paceDelaySeconds: Int = 0,
        /** Trajet simulé (Réglages › Outils de test) : ni historique, ni place de parking, ni trace. */
        val simulated: Boolean = false,
    ) : NavigationState {
        /** Prochaine étape. */
        val stop: Place? get() = stops.firstOrNull()
    }

    data class Arrived(val destination: Place) : NavigationState
}

/**
 * Moteur de guidage. Il vit dans l'AppContainer (et non dans un écran) pour continuer écran éteint ;
 * le [NavigationService] maintient le processus en vie pendant ce temps.
 *
 * Tout le traitement se fait sur un seul fil logique ([worker]) : pas de concurrence sur l'état du trajet.
 * [stop] annule la portée et libère GPS, synthèse vocale et bip : rien ne survit au trajet.
 */
// Dépendances injectées explicitement (AppContainer) ; chef d'orchestre du guidage, d'où ses nombreuses fonctions.
@Suppress("LongParameterList", "TooManyFunctions")
class NavigationEngine(
    context: Context,
    private val locationRepository: LocationRepository,
    private val routing: RoutingRepository,
    private val notes: RoadNotesStore,
    private val worker: CoroutineDispatcher,
    private val main: CoroutineDispatcher,
    private val onCarParked: suspend (GeoPoint) -> Unit,
    private val speedToleranceKmh: () -> Int,
    private val speedCameras: suspend (List<GeoPoint>) -> List<GeoPoint>,
    private val dangerZonesEnabled: () -> Boolean,
    /** Libellé « zone radar » (sinon « zone de danger »). */
    private val beaconStore: BeaconStore,
    private val beaconScanner: BeaconScanner,
    private val beaconsEnabled: () -> Boolean,
    /** Événements de circulation le long d'un tracé (vide si indisponible). */
    private val traffic: suspend (
        RouteGeometry,
        List<GeoPoint>,
    ) -> TrafficReport = { _, _ -> TrafficReport(emptyList(), null) },
    /** Vibration courte (true : double, pour une alerte) ; le réglage est vérifié par l'appelant. */
    private val haptic: (com.masar.HapticKind) -> Unit = {},
    private val voiceRate: () -> Float = { 1f },
    private val voiceBoost: () -> Int = { 0 },
    private val pauseMusic: () -> Boolean = { false },
    /** Position brute reçue (enregistrement du trajet, réglage) et fin du trajet. */
    private val onRawLocation: (Location) -> Unit = {},
    private val onTripEnded: () -> Unit = {},
    /** Messages vocaux importants seulement : manœuvres proches, zones de danger, arrivée. */
    private val importantOnly: () -> Boolean = { false },
    /** Voix choisie dans les réglages (nom Android), ou null. */
    private val voiceName: () -> String? = { null },
    /** Vitesse de la voiture (Android Auto), quand elle la transmet. */
    private val carSpeed: StateFlow<CarSpeed?> = MutableStateFlow(null),
    /** Scénario à simuler au prochain guidage (consommé au démarrage), ou null : vrai GPS. */
    private val simulation: MutableStateFlow<SimulationScenario?> = MutableStateFlow(null),
    /** Trajet enregistré à rejouer au prochain guidage (consommé au démarrage), ou null. */
    private val replay: MutableStateFlow<TraceReplay?> = MutableStateFlow(null),
    /** Bilan local du trajet terminé (précision, coupures, fluidité, batterie). */
    private val onQualityReport: (TripQualityReport) -> Unit = {},
) {
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow<NavigationState>(NavigationState.Idle)
    val state: StateFlow<NavigationState> = _state.asStateFlow()

    private var scope: CoroutineScope? = null
    private var voice: VoiceGuide? = null
    private var tone: ToneGenerator? = null
    private var tracker: RouteProgressTracker? = null
    private var planner: AnnouncementPlanner? = null
    private var noteAlerts: NoteAlerts? = null
    private var rerouteJob: Job? = null
    private var lastFixElapsedMs = 0L
    private var lastSpeedMps = 0.0
    private var lastRawPosition: GeoPoint? = null
    private val vigilanceAlerts = VigilanceAlerts(speedCameras)
    private var lastLimit: Int? = null
    private var tunnelSession: TunnelSession? = null
    private var tunnelSessionEnd = 0.0
    private var lastFixAccuracy = Float.MAX_VALUE
    private var lastLimitChangeMs = 0L
    private val incidentAlerts = IncidentAlerts()
    private val positionFilter = PositionFilter()
    private val sensors = NavigationSensors(context, carSpeed)
    private val diagnostics = TripDiagnostics(context)
    private var simulated = false
    private val etaPace = EtaPace()
    private val arrival = ArrivalCheck()
    private val rerouteCalm = RerouteCalm()
    private var lastRerouteFailureMs = 0L
    private var trafficJob: Job? = null
    private val phrases = InstructionLanguage.phrases()

    /** [stops] : étapes déjà incluses dans [route] (choisies avant le départ), gardées lors des recalculs. */
    fun start(
        destination: Place,
        route: Route,
        routeOptions: RouteOptions,
        muted: Boolean,
        stops: List<Place> = emptyList(),
    ) {
        stop()
        val scenario = simulation.getAndUpdate { null }
        val replayed = replay.getAndUpdate { null }
        simulated = scenario != null || replayed != null
        val newScope = CoroutineScope(SupervisorJob() + worker)
        scope = newScope
        voice = VoiceGuide(appContext, InstructionLanguage.locale()).also {
            it.muted = muted
            it.rate = voiceRate()
            it.boostMb = voiceBoost()
            it.pauseMusic = pauseMusic
            it.voiceName = voiceName()
        }
        tone = runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, BEEP_VOLUME) }.getOrNull()
        _state.value = NavigationState.Active(
            destination = destination,
            route = route,
            progress = null,
            speedLimitKmh = null,
            isOverSpeed = false,
            isRerouting = false,
            isMuted = muted,
            options = routeOptions,
            stops = stops,
            simulated = simulated,
        )
        startedAtMs = SystemClock.elapsedRealtime()
        pendingDeparture = null
        rerouteCalm.reset()
        sensors.start(newScope)
        diagnostics.start(scenario, replayed != null, route.distanceMeters)
        val locations = testLocations(scenario, replayed) { tracker?.route } ?: locationRepository.updates()
        newScope.launch {
            useRoute(route, announceDeparture = true)
            lastFixElapsedMs = SystemClock.elapsedRealtime()
            launch { deadReckoningLoop() }
            locations.collect { onLocation(it) }
        }
    }

    fun stop() {
        diagnostics.finish(simulated)?.let(onQualityReport)
        scope?.cancel()
        scope = null
        rerouteJob = null
        voice?.shutdown()
        voice = null
        tone?.release()
        tone = null
        tracker = null
        planner = null
        positionFilter.reset()
        sensors.stop()
        onTripEnded()
        com.masar.data.location.LocationRepository.burst = false
        noteAlerts = null
        lastRawPosition = null
        vigilanceAlerts.reset()
        lastLimit = null
        trafficJob = null
        incidentAlerts.clear()
        endTunnelSession()
        _state.value = NavigationState.Idle
    }

    /**
     * Toucher le bandeau : réentendre la prochaine instruction (« Dans 300 m, tournez à droite… »),
     * même voix coupée.
     */
    private fun maneuverAhead(progress: RouteProgress) =
        (_state.value as? NavigationState.Active)?.route?.maneuvers?.getOrNull(progress.nextManeuverIndex)

    fun repeatInstruction() {
        val active = _state.value as? NavigationState.Active ?: return
        val progress = active.progress ?: return
        val maneuver = active.route.maneuvers.getOrNull(progress.nextManeuverIndex) ?: return
        val text = phrases.inDistance(
            progress.distanceToNextManeuverMeters,
            maneuver.verbalAlert ?: maneuver.verbalPre ?: maneuver.instruction,
        )
        voice?.speakAlways(text)
    }

    /** Une annonce est en cours. */
    val isSpeaking: Boolean get() = voice?.isSpeaking == true

    /** Réponse à une commande vocale : dite même voix coupée (c'est moi qui ai demandé). */
    fun say(text: String) {
        voice?.speakAlways(text)
    }

    fun setMuted(muted: Boolean) {
        voice?.muted = muted
        updateActive { it.copy(isMuted = muted) }
    }

    /** Itinéraires possibles depuis ma position (étape comprise), pour en changer en route. */
    suspend fun alternatives(): List<Route> {
        val active = _state.value as? NavigationState.Active ?: return emptyList()
        val from = active.progress?.position ?: return emptyList()
        val result = routing.routes(
            from = from,
            to = active.destination.location,
            options = active.options,
            headingDegrees = active.progress.bearingDegrees?.toDouble(),
            alternatives = if (active.stop == null) MAX_ALTERNATIVES else 0,
            via = active.stops.map { it.location },
        )
        return (result as? Outcome.Success)?.value.orEmpty()
    }

    /** Nouvelle destination en route (parking proposé à l'arrivée) : itinéraire recalculé depuis ma position. */
    fun changeDestination(place: Place, announce: Boolean = true) {
        val active = _state.value as? NavigationState.Active ?: return
        val from = active.progress?.position ?: return
        updateActive { it.copy(isRerouting = true) }
        rerouteJob?.cancel()
        rerouteJob = scope?.launch {
            val result = routing.routes(
                from,
                place.location,
                active.options,
                active.progress.bearingDegrees?.toDouble(),
                alternatives = 0,
            )
            if (result is Outcome.Success) {
                updateActive { it.copy(destination = place, stops = emptyList()) }
                useRoute(result.value.first(), announceDeparture = false)
                if (announce) speakRerouting()
            }
            updateActive { it.copy(isRerouting = false) }
        }
    }

    /** Prend l'itinéraire choisi en route (« Autres itinéraires »). */
    fun switchRoute(route: Route, announce: Boolean = true) {
        if (_state.value !is NavigationState.Active) return
        rerouteJob?.cancel()
        useRoute(route, announceDeparture = false)
        if (announce) speakRerouting()
    }

    /** Ajoute une étape (FEATURES O2) : le trajet passe par [stop] puis reprend vers la destination. */
    fun addStop(stop: Place, announce: Boolean = true) {
        val active = _state.value as? NavigationState.Active ?: return
        val from = active.progress?.position ?: return
        val stops = (active.stops + stop).take(MAX_STOPS)
        updateActive { it.copy(isRerouting = true, stops = stops) }
        rerouteJob?.cancel()
        rerouteJob = scope?.launch {
            val result = routing.routes(
                from = from,
                to = active.destination.location,
                options = active.options,
                headingDegrees = active.progress.bearingDegrees?.toDouble(),
                alternatives = 0,
                via = stops.map { it.location },
            )
            if (result is Outcome.Success) {
                useRoute(result.value.first(), announceDeparture = false)
                if (announce) speakRerouting()
            } else {
                updateActive { it.copy(stops = active.stops) }
            }
            updateActive { it.copy(isRerouting = false) }
        }
    }

    /**
     * Prolonge le trajet : la destination actuelle devient la dernière étape et [next] la nouvelle destination
     * (« la mosquée après mon rendez-vous »). Le guidage continue tout seul après l'étape.
     */
    fun continueAfterArrival(next: Place) {
        val active = _state.value as? NavigationState.Active ?: return
        if (active.stops.size >= MAX_STOPS) return
        val from = active.progress?.position ?: return
        val stops = active.stops + active.destination
        updateActive { it.copy(isRerouting = true) }
        rerouteJob?.cancel()
        rerouteJob = scope?.launch {
            val result = routing.routes(
                from = from,
                to = next.location,
                options = active.options,
                headingDegrees = active.progress.bearingDegrees?.toDouble(),
                alternatives = 0,
                via = stops.map { it.location },
            )
            if (result is Outcome.Success) {
                updateActive { it.copy(destination = next, stops = stops) }
                useRoute(result.value.first(), announceDeparture = false)
                speakRerouting()
            }
            updateActive { it.copy(isRerouting = false) }
        }
    }

    /** Note de route à la position actuelle (FEATURES F1) : un tap, enregistrée immédiatement. */
    fun report(type: RoadNoteType) {
        val active = _state.value as? NavigationState.Active ?: return
        val position = active.progress?.position ?: lastRawPosition ?: return
        scope?.launch {
            val note = notes.add(type, position, active.progress?.bearingDegrees)
            updateActive { it.copy(lastReported = note) }
            delay(UNDO_WINDOW_MS)
            updateActive { if (it.lastReported?.id == note.id) it.copy(lastReported = null) else it }
        }
    }

    fun undoReport() {
        val note = (_state.value as? NavigationState.Active)?.lastReported ?: return
        updateActive { it.copy(lastReported = null) }
        scope?.launch { notes.remove(note.id) }
    }

    /** Réponse à « Toujours là ? » : oui prolonge la note, non la supprime. */
    fun answerNotePrompt(stillThere: Boolean) {
        val note = (_state.value as? NavigationState.Active)?.notePrompt ?: return
        updateActive { it.copy(notePrompt = null) }
        scope?.launch { if (stillThere) notes.confirm(note.id) else notes.remove(note.id) }
    }

    private fun useRoute(route: Route, announceDeparture: Boolean) {
        // Nouvel itinéraire : une session tunnel en cours n'a plus de sens (abscisses différentes).
        endTunnelSession()
        tracker = RouteProgressTracker(route)
        noteAlerts = NoteAlerts(route.geometry)
        planner =
            AnnouncementPlanner(
                route.maneuvers,
                phrases,
                lanesFor = { index -> tracker?.route?.laneGuidance?.get(index) },
                lightAt = { index, along -> tracker?.route?.trafficLightOrdinal(index, along) },
                importantOnly = importantOnly,
            ).also { p ->
                if (announceDeparture && !importantOnly()) pendingDeparture = p.departure()
                // Après un recalcul : pas de consigne pour un virage déjà sous les roues (il reste affiché).
                if (!announceDeparture) p.mute(RerouteChoice.maneuversWithin(route, RerouteChoice.TOO_CLOSE_M))
            }
        etaPace.reset()
        arrival.reset()
        updateActive {
            it.copy(
                route = route,
                progress = null,
                speedLimitKmh = null,
                // Itinéraire TomTom : ses durées comptent déjà le trafic du moment.
                liveTrafficRatio = if (route.fromTomTom) 1.0 else null,
                paceDelaySeconds = 0,
                vigilance = null,
                vigilanceZones = emptyList(),
            )
        }
        if ((_state.value as? NavigationState.Active)?.options?.mode == TravelMode.WALK) return
        vigilanceAlerts.reset()
        startTrafficUpdates(route)
        scope?.launch {
            val attributes = routing.roadAttributes(route)
            var current = route
            if (attributes != RoadAttributes() && tracker?.route === route) {
                current = route.withAttributes(attributes)
                tracker = RouteProgressTracker(current)
                updateActive { it.copy(route = current) }
            }
            // Voies conseillées (FEATURES C4) : demandées une fois par itinéraire, jamais bloquant.
            val active = _state.value as? NavigationState.Active
            val lanes = routing.laneGuidance(
                current,
                active?.options ?: RouteOptions(),
                active?.stops.orEmpty().map { it.location },
            )
            if (lanes.isNotEmpty() && tracker?.route === current) {
                current = current.copy(laneGuidance = lanes)
                tracker = RouteProgressTracker(current)
                updateActive { it.copy(route = current) }
            }
            if (dangerZonesEnabled() &&
                vigilanceAlerts.load(current) { tracker?.route?.geometry === current.geometry }
            ) {
                updateActive { it.copy(vigilanceZones = vigilanceAlerts.zones) }
            }
        }
    }

    /**
     * Circulation (FEATURES I1–I3) : événements sur la partie restante du trajet, mis à jour toutes les
     * 3 minutes. Les annonces déjà faites ne sont pas répétées après une mise à jour.
     */
    private fun startTrafficUpdates(route: Route) {
        trafficJob?.cancel()
        incidentAlerts.clear()
        trafficJob = scope?.launch {
            var first = true
            while (true) {
                val geometry = route.geometry
                val along = (_state.value as? NavigationState.Active)?.progress?.distanceAlongMeters ?: 0.0
                val step = (geometry.lengthMeters / MAX_TRAFFIC_SAMPLES).coerceAtLeast(TRAFFIC_SAMPLE_STEP_M)
                val report = traffic(geometry, geometry.sample(along, geometry.lengthMeters, step))
                if (tracker?.route?.geometry !== geometry) break
                incidentAlerts.update(report.incidents)
                updateActive { it.copy(trafficSource = report.source, incidents = report.incidents) }
                // Itinéraire TomTom tout juste calculé : son temps compte déjà le trafic, pas besoin de redemander.
                if (!(first && route.fromTomTom)) refreshLiveEta(route)
                first = false
                delay(TRAFFIC_REFRESH_MS)
            }
        }
    }

    /** Heure d'arrivée avec le trafic en direct (TomTom) : temps actuel du reste du trajet. */
    private suspend fun refreshLiveEta(route: Route) {
        val progress = (_state.value as? NavigationState.Active)?.progress
        val live = routing.liveDurationSeconds(route, progress?.shapeIndex ?: 0) ?: return
        if (tracker?.route?.geometry !== route.geometry) return
        val base = progress?.remainingSeconds ?: route.durationSeconds
        if (base < 1.0) return
        updateActive { it.copy(liveTrafficRatio = (live / base).coerceIn(MIN_LIVE_RATIO, MAX_LIVE_RATIO)) }
    }

    private suspend fun onLocation(location: Location) {
        if (!simulated) onRawLocation(location)
        val activeTracker = tracker ?: return
        val active = _state.value as? NavigationState.Active ?: return
        val raw = sensors.enrich(rawFix(location, lastSpeedMps), location.elapsedRealtimeNanos / NANOS_PER_MS)
        // Dans un tunnel, le GPS renvoie souvent des positions fausses avant de se taire : on les ignore
        // et la navigation à l'estime prend le relais (FEATURES H1).
        if (active.inTunnel && raw.accuracyMeters > TUNNEL_MAX_ACCURACY_METERS) return
        // Kalman : position et vitesse lissées selon la précision de chaque mesure (plus de rebonds).
        val filtered = positionFilter.update(raw, location.elapsedRealtimeNanos / NANOS_PER_MS)
        val fix = raw.copy(
            position = filtered.position,
            speedMetersPerSecond = filtered.speedMps?.toFloat() ?: raw.speedMetersPerSecond,
            bearingDegrees = filtered.bearingDegrees ?: raw.bearingDegrees,
        )
        lastFixElapsedMs = SystemClock.elapsedRealtime()
        lastFixAccuracy = fix.accuracyMeters
        diagnostics.onFix(fix, gyro = fix.fusedBearingDegrees != null, carSpeed = sensors.hasCarSpeed(lastFixElapsedMs))
        updateWeakGps(active, raw.accuracyMeters)
        releaseDeparture(raw.accuracyMeters)
        lastRawPosition = raw.position
        fix.speedMetersPerSecond?.let { lastSpeedMps = it.toDouble() }
        val progress = arrival.apply(active, activeTracker.update(fix), raw, fix.speedMetersPerSecond, lastFixElapsedMs)
        updateBurst(progress, fix)
        handleProgress(active, activeTracker, progress)
        if (arrival.holdsReroute(active, progress, raw.position)) return
        // Après un échec (serveur saturé, pas de réseau), on garde l'itinéraire et on réessaie 10 s plus tard.
        val retryOk = SystemClock.elapsedRealtime() - lastRerouteFailureMs > REROUTE_RETRY_MS
        if (activeTracker.needsReroute && rerouteJob?.isActive != true && retryOk) reroute(active, fix)
    }

    /** « Nouvel itinéraire » : pas en mode messages importants (le bandeau l'affiche). */
    private var pendingDeparture: String? = null
    private var startedAtMs = 0L

    /** Près d'une manœuvre en roulant : positions GPS plus fréquentes (jusqu'à 5 par seconde). */
    private fun updateBurst(progress: RouteProgress, fix: NavigationFix) {
        com.masar.data.location.LocationRepository.burst =
            progress.distanceToNextManeuverMeters < BURST_METERS &&
            (fix.speedMetersPerSecond ?: 0f) > BURST_MIN_MPS
    }

    /** Départ : la première consigne attend une position précise (ou 8 s), pour ne pas partir de travers. */
    private fun releaseDeparture(accuracy: Float) {
        val text = pendingDeparture ?: return
        if (accuracy > GOOD_START_ACCURACY_M && !startedLongAgo()) return
        pendingDeparture = null
        voice?.speak(text)
    }

    private fun startedLongAgo() = SystemClock.elapsedRealtime() - startedAtMs > START_WAIT_MS

    /** « GPS faible » au-delà de 30 m, et retour à la normale sous 20 m (pas de clignotement). */
    private fun updateWeakGps(active: NavigationState.Active, accuracy: Float) {
        val weak = if (active.weakGps) accuracy > GPS_RECOVERED_M else accuracy > GPS_WEAK_M
        if (weak != active.weakGps) updateActive { it.copy(weakGps = weak) }
    }

    private fun speakRerouting() {
        if (!importantOnly()) voice?.speak(phrases.rerouting())
    }

    private suspend fun handleProgress(
        active: NavigationState.Active,
        activeTracker: RouteProgressTracker,
        progress: RouteProgress,
    ) {
        if (progress.hasArrived) {
            onArrived(active)
            return
        }
        passStop(active, progress)
        val route = activeTracker.route
        val limit = route.speedLimitAt(progress.shapeIndex)
        val now = SystemClock.elapsedRealtime()
        if (limit != null && limit != lastLimit) lastLimitChangeMs = now
        lastLimit = limit
        val overSpeed = isOverSpeed(limit, progress.speedKmh)
        if (overSpeed && !active.isOverSpeed) tone?.startTone(ToneGenerator.TONE_PROP_BEEP, BEEP_DURATION_MS)
        announceVigilance(vigilanceAlerts.update(progress.distanceAlongMeters))
        manageTunnelSession(route, progress, now)
        val along = progress.distanceAlongMeters
        val incidentSpeech = incidentAlerts.speech(along, phrases)
        val nextIncident = incidentAlerts.next(along)

        val passed = announceAhead(progress, incidentSpeech)
        updateActive {
            it.copy(
                progress = progress,
                speedLimitKmh = limit,
                probableLimitKmh = route.probableLimitAt(progress.shapeIndex),
                isOverSpeed = overSpeed,
                notePrompt = passed ?: it.notePrompt,
                inTunnel = route.isTunnelAt(progress.shapeIndex),
                lanes = route.lanesAt(progress.shapeIndex),
                limitChangedRecently = lastLimitChangeMs > 0 && now - lastLimitChangeMs < LIMIT_CHANGE_DISPLAY_MS,
                vigilance = vigilanceAlerts.status(progress.distanceAlongMeters),
                beaconAssisted = tunnelSession?.beaconAssisted == true,
                nextIncident = nextIncident,
                nextIncidentMeters = nextIncident?.let { n -> (n.alongMeters - along).coerceAtLeast(0.0) },
                trafficDelaySeconds = incidentAlerts.delayAheadSeconds(along, progress.remainingDistanceMeters),
                paceDelaySeconds = etaPace.update(now, progress.remainingSeconds),
            )
        }
        if (passed != null) {
            scope?.launch {
                delay(NOTE_PROMPT_MS)
                updateActive { s -> if (s.notePrompt?.id == passed.id) s.copy(notePrompt = null) else s }
            }
        }
    }

    /** Annonces vocales (manœuvre, trafic, note) et vibration ; renvoie la note tout juste dépassée. */
    private fun announceAhead(progress: RouteProgress, incidentSpeech: String?): RoadNote? {
        // Tant que la consigne de départ attend une position précise, pas d'autre annonce de manœuvre.
        val announcement = if (pendingDeparture == null) planner?.next(progress) else null
        val currentNotes = notes.notes.value
        val noteAhead = noteAlerts?.toAnnounce(currentNotes, progress.distanceAlongMeters, progress.speedKmh ?: 0)
        // Messages importants : ni trafic ni notes de route à la voix (ils restent affichés).
        val quiet = importantOnly()
        voice.speakInOrder(
            announcement,
            incidentSpeech.takeUnless { quiet },
            noteAhead?.takeUnless { quiet }?.let { phrases.noteAhead(it.type) },
        )
        when {
            incidentSpeech != null || noteAhead != null -> haptic(com.masar.HapticKind.ALERT)
            announcement != null -> maneuverAhead(progress)?.let { haptic(com.masar.Haptics.kindFor(it.type)) }
        }
        return noteAlerts?.justPassed(currentNotes, progress.distanceAlongMeters)
    }

    /**
     * Sessions tunnel (plan « Positionnement dans les tunnels avec mémorisation des balises ») : début à
     * l'entrée d'un tunnel OSM de l'itinéraire, scan des balises pendant le passage, apprentissage au premier
     * GPS fiable après la sortie.
     */
    private suspend fun manageTunnelSession(route: Route, progress: RouteProgress, nowMs: Long) {
        val along = progress.distanceAlongMeters
        val session = tunnelSession
        if (session == null) {
            val cumulative = route.geometry.cumulativeMeters
            val span = route.tunnels.firstOrNull { span ->
                along >= cumulative[span.beginIndex] - TUNNEL_ENTRY_MARGIN_M && along < cumulative[span.endIndex]
            } ?: return
            val entry = cumulative[span.beginIndex]
            val key = tunnelKey(route, span)
            val newSession =
                TunnelSession(key, entry, cumulative[span.endIndex] - entry, beaconStore.inTunnel(key), nowMs)
            tunnelSession = newSession
            tunnelSessionEnd = cumulative[span.endIndex]
            if (beaconsEnabled()) {
                beaconScanner.start { sighting -> scope?.launch { tunnelSession?.onSighting(sighting, lastSpeedMps) } }
            }
            return
        }
        val reliableFix = !progress.isEstimated && lastFixAccuracy <= RELIABLE_EXIT_ACCURACY_M
        when {
            reliableFix && along > tunnelSessionEnd + TUNNEL_EXIT_MARGIN_M -> {
                session.predict(nowMs, lastSpeedMps)
                val updated = session.finish(
                    trueExitS = along - session.entryAlongMeters,
                    nowMs = System.currentTimeMillis(),
                )
                endTunnelSession()
                if (updated.isNotEmpty()) beaconStore.replaceTunnel(session.tunnelKey, updated)
            }
            // Sortie manquée ou détour : on abandonne sans apprendre (données peu fiables).
            along > tunnelSessionEnd + TUNNEL_ABANDON_M -> endTunnelSession()
        }
    }

    private fun endTunnelSession() {
        beaconScanner.stop()
        tunnelSession = null
    }

    private fun isOverSpeed(limit: Int?, speedKmh: Int?): Boolean =
        limit != null && speedKmh != null && speedKmh > limit + speedToleranceKmh()

    private fun announceVigilance(change: VigilanceAlerts.Change?) {
        when (change) {
            is VigilanceAlerts.Change.Entered -> {
                haptic(com.masar.HapticKind.ALERT)
                tone?.startTone(ToneGenerator.TONE_PROP_BEEP2, BEEP_DURATION_MS)
                voice?.speak(phrases.dangerZone(change.remainingMeters, change.zone.limitKmh))
            }
            VigilanceAlerts.Change.Left -> if (!importantOnly()) voice?.speak(phrases.dangerZoneEnd())
            null -> Unit
        }
    }

    /** Sans position GPS depuis quelques secondes (tunnel…), le curseur continue d'avancer sur le tracé. */
    private suspend fun deadReckoningLoop() {
        while (currentCoroutineContext().isActive) {
            delay(DEAD_RECKONING_TICK_MS)
            estimateIfSignalLost()
        }
    }

    private suspend fun estimateIfSignalLost() {
        val now = SystemClock.elapsedRealtime()
        // Compteur de la voiture : arrêt franc (GPS au ralenti) et distance parcourue depuis le dernier tour.
        val carMeters = sensors.tick(now)
        val activeTracker = tracker ?: return
        val active = _state.value as? NavigationState.Active ?: return
        val last = active.progress ?: return
        val silenceMs = now - lastFixElapsedMs
        val signalLost = silenceMs in GPS_LOST_AFTER_MS..MAX_ESTIMATION_MS
        val session = tunnelSession
        // Vitesse de la voiture quand Android Auto la transmet, sinon la dernière vitesse du GPS.
        val speed = sensors.speed(now, lastSpeedMps)
        // Hors tunnel, le GPS revient vite : on n'estime qu'à vitesse de route, pour ne pas faire sauter la flèche.
        val minSpeed = if (session != null) MIN_ESTIMATION_SPEED else MIN_OPEN_AIR_ESTIMATION_SPEED
        if (!signalLost || speed < minSpeed) return
        val estimated = when {
            // Dans un tunnel : filtre de Kalman à une dimension, recalé par les balises connues.
            session != null -> activeTracker.estimateAt(last, session.entryAlongMeters + session.predict(now, speed))
            // Distance mesurée par la voiture : suit freinages et accélérations.
            carMeters != null -> activeTracker.estimateAt(last, last.distanceAlongMeters + carMeters)
            else -> activeTracker.estimate(last, DEAD_RECKONING_TICK_MS / MS_PER_SECOND, speed)
        }
        // Gyroscope : juste après un embranchement, un cap qui s'écarte de la route rend l'estimation douteuse.
        val uncertain = sensors.isUncertain(now, activeTracker, estimated.distanceAlongMeters)
        diagnostics.onEstimated()
        handleProgress(active, activeTracker, estimated.copy(isUncertain = uncertain))
    }

    private fun reroute(active: NavigationState.Active, fix: NavigationFix) {
        updateActive { it.copy(isRerouting = true) }
        // Recalculs rapprochés : le conducteur suit son propre chemin, on cherche un itinéraire qui continue.
        val insistent = rerouteCalm.onReroute(SystemClock.elapsedRealtime())
        diagnostics.onReroute(insistent)
        rerouteJob = scope?.launch {
            val result = routing.routes(
                from = fix.position,
                to = active.destination.location,
                options = active.options,
                headingDegrees = fix.bearingDegrees?.toDouble(),
                alternatives = if (active.stops.isNotEmpty()) {
                    0
                } else if (insistent) {
                    2
                } else {
                    1
                },
                via = active.stops.map { it.location },
            )
            when (result) {
                is Outcome.Success -> {
                    if (rerouteCalm.shouldSpeak(SystemClock.elapsedRealtime())) speakRerouting()
                    useRoute(RerouteChoice.pick(result.value, preferAhead = insistent), announceDeparture = false)
                }
                // Échec (pas de réseau…) : on garde l'itinéraire et on réessaiera après quelques positions.
                is Outcome.Failure -> {
                    diagnostics.onRerouteFailed(result.error.toString())
                    lastRerouteFailureMs = SystemClock.elapsedRealtime()
                    tracker?.resetOffRoute()
                }
            }
            updateActive { it.copy(isRerouting = false) }
        }
    }

    private suspend fun onArrived(active: NavigationState.Active) {
        voice?.speak(phrases.arrived(active.route.maneuvers.lastOrNull()?.arrivalSide))
        if (active.options.mode == TravelMode.CAR && !active.simulated) {
            (lastRawPosition ?: active.progress?.position)?.let { onCarParked(it) }
        }
        _state.value = NavigationState.Arrived(active.destination)
        // Laisse le temps à l'annonce d'être dite, puis libère tout.
        delay(ARRIVAL_ANNOUNCE_DELAY_MS)
        withContext(main) { if (_state.value is NavigationState.Arrived) releaseResources() }
    }

    /** Étape atteinte : retirée de la liste (les recalculs ne m'y renvoient plus), annoncée. */
    private fun passStop(active: NavigationState.Active, progress: RouteProgress) {
        val next = active.stop ?: return
        if (GeoMath.distanceMeters(progress.position, next.location) > STOP_REACHED_M) return
        updateActive { it.copy(stops = it.stops.drop(1), stopsPassed = it.stopsPassed + 1) }
        voice?.speak(phrases.stopReached(next.name))
    }

    private fun releaseResources() {
        val arrived = _state.value
        stop()
        _state.value = arrived
    }

    /** Remet l'état à « inactif » après l'écran d'arrivée. */
    fun dismissArrival() {
        if (_state.value is NavigationState.Arrived) _state.value = NavigationState.Idle
    }

    private inline fun updateActive(transform: (NavigationState.Active) -> NavigationState.Active) {
        val current = _state.value
        if (current is NavigationState.Active) _state.value = transform(current)
    }

    companion object {
        /** Étapes au plus (le serveur d'itinéraires et la lisibilité limitent). */
        const val MAX_STOPS = 5
        private const val STOP_REACHED_M = 80.0
        private const val NANOS_PER_MS = 1_000_000L
        private const val BURST_METERS = 300.0
        private const val REROUTE_RETRY_MS = 10_000L
        private const val GPS_WEAK_M = 30f
        private const val GPS_RECOVERED_M = 20f
        private const val GOOD_START_ACCURACY_M = 20f
        private const val START_WAIT_MS = 8_000L
        private const val BURST_MIN_MPS = 5f
        private const val BEEP_VOLUME = 80
        private const val BEEP_DURATION_MS = 200
        private const val ARRIVAL_ANNOUNCE_DELAY_MS = 4_000L
        private const val UNDO_WINDOW_MS = 5_000L
        private const val NOTE_PROMPT_MS = 8_000L
        private const val DEAD_RECKONING_TICK_MS = 1_000L
        private const val MS_PER_SECOND = 1_000.0

        // Au-delà de l'intervalle GPS le plus long (4 s à l'arrêt) : pas de « position estimée » dans un bouchon.
        private const val GPS_LOST_AFTER_MS = 5_000L
        private const val MIN_OPEN_AIR_ESTIMATION_SPEED = 8.0
        private const val MAX_ESTIMATION_MS = 120_000L
        private const val MIN_ESTIMATION_SPEED = 2.0
        private const val LIMIT_CHANGE_DISPLAY_MS = 15_000L
        private const val TUNNEL_MAX_ACCURACY_METERS = 30f
        private const val TUNNEL_ENTRY_MARGIN_M = 30.0
        private const val TUNNEL_EXIT_MARGIN_M = 20.0
        private const val TUNNEL_ABANDON_M = 2_000.0
        private const val RELIABLE_EXIT_ACCURACY_M = 20f
        private const val MAX_TRAFFIC_SAMPLES = 300
        private const val TRAFFIC_SAMPLE_STEP_M = 1_000.0
        private const val TRAFFIC_REFRESH_MS = 180_000L
        private const val MIN_LIVE_RATIO = 0.6
        private const val MAX_LIVE_RATIO = 4.0
        private const val MAX_ALTERNATIVES = 2
    }
}

/** Une manœuvre passe avant tout ; l'événement de circulation suit ; la note de route seulement seule. */
private fun VoiceGuide?.speakInOrder(maneuver: String?, incident: String?, note: String?) {
    listOfNotNull(maneuver, incident, note.takeIf { maneuver == null && incident == null })
        .forEachIndexed { index, text -> this?.speak(text, afterCurrent = index > 0) }
}

/** Position Android → position du guidage ; sans vitesse (fréquent en ville), la dernière connue plutôt qu'un « – ». */
private fun rawFix(location: Location, lastSpeedMps: Double) = NavigationFix(
    position = GeoPoint(location.latitude, location.longitude),
    accuracyMeters = if (location.hasAccuracy()) location.accuracy else Float.MAX_VALUE,
    speedMetersPerSecond = if (location.hasSpeed()) location.speed else lastSpeedMps.toFloat(),
    bearingDegrees = if (location.hasBearing()) location.bearing else null,
    speedAccuracyMps = location.speedAccuracyMetersPerSecond.takeIf { location.hasSpeedAccuracy() },
    bearingAccuracyDegrees = location.bearingAccuracyDegrees.takeIf { location.hasBearingAccuracy() },
    timeMs = location.elapsedRealtimeNanos / FIX_NANOS_PER_MS,
)

private const val FIX_NANOS_PER_MS = 1_000_000L

/** Clé stable d'un tunnel dans un sens : entrée et sortie arrondies (~100 m). Chaque tube a la sienne. */
private fun tunnelKey(route: Route, span: ShapeSpan): String {
    val a = route.geometry.points[span.beginIndex]
    val b = route.geometry.points[span.endIndex.coerceAtMost(route.geometry.points.size - 1)]
    fun GeoPoint.r() = "%.3f,%.3f".format(java.util.Locale.ROOT, latitude, longitude)
    return "${a.r()}>${b.r()}"
}
