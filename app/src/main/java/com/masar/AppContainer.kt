package com.masar

import android.content.Context
import com.masar.core.network.HttpClients
import com.masar.data.external.CalendarRepository
import com.masar.data.external.ContactAddressReader
import com.masar.data.external.ShortLinkResolver
import com.masar.data.fuel.FuelPriceRepository
import com.masar.data.location.LocationRepository
import com.masar.data.notes.RoadNotesStore
import com.masar.data.offline.OfflinePacksRepository
import com.masar.data.places.PlacesRepository
import com.masar.data.prayer.MosqueTimesStore
import com.masar.data.prefs.PreferencesStore
import com.masar.data.routing.RoutingRepository
import com.masar.data.routing.ValhallaRoutingRepository
import com.masar.data.search.BanPlaceSource
import com.masar.data.search.BusinessPlaceSource
import com.masar.data.search.PhotonPlaceSource
import com.masar.data.search.Place
import com.masar.data.search.PlaceKind
import com.masar.data.search.SearchRepository
import com.masar.data.traffic.TrafficReport
import com.masar.data.traffic.TrafficRepository
import com.masar.data.trips.TripLogStore
import com.masar.navigation.InstructionLanguage
import com.masar.navigation.NavigationEngine
import com.masar.navigation.NavigationService
import com.masar.navigation.tunnel.BeaconScanner
import com.masar.navigation.tunnel.BeaconStore
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Point unique de création des dépendances (injection manuelle, sans bibliothèque : appli plus légère).
 * Ne contient que des objets liés à l'application, jamais à un écran.
 */
/** Les services rarement utilisés au lancement sont créés à la demande (by lazy) : ouverture plus rapide. */
@Suppress("InjectDispatcher") // Racine de composition : c'est ici que les dispatchers sont choisis.
class AppContainer(context: Context) {

    val appContext: android.content.Context = context.applicationContext
    val io = Dispatchers.IO
    val clock: () -> Long = System::currentTimeMillis

    private val httpClient = HttpClients.create(userAgent = "Masar/${BuildConfig.VERSION_NAME} (Android)")

    val preferences = PreferencesStore(appContext, io)
    val notes = RoadNotesStore(appContext, io, clock)
    val location = LocationRepository(appContext)
    val offlinePacks = OfflinePacksRepository(appContext, httpClient, io)
    val basemaps = com.masar.data.offline.BasemapRepository(appContext, httpClient, io)
    val places = PlacesRepository(httpClient, offlinePack = { point -> offlinePacks.packFor(point) })
    val calendar by lazy { CalendarRepository(appContext, io) }
    val contacts by lazy { ContactAddressReader(appContext, io) }
    val shortLinks by lazy { ShortLinkResolver(httpClient, io) }
    val beacons = BeaconStore(appContext, io)
    val mosqueTimes = MosqueTimesStore(appContext, io)
    val trips = TripLogStore(appContext, io)
    val activeTrips = com.masar.data.trips.ActiveTripStore(appContext)
    private val beaconScanner = BeaconScanner(appContext)

    val search = SearchRepository(
        sources = listOf(
            BanPlaceSource(httpClient),
            // Lieux nommés des packs hors ligne installés : instantané, sans réseau (France et Tunisie).
            com.masar.data.search.OfflinePlaceSource(
                packsNear = { offlinePacks.packsNear(it) },
                label = { kind -> com.masar.ui.places.placeKindLabel(kind)?.let(appContext::getString).orEmpty() },
                dispatcher = Dispatchers.Default,
            ),
            // Gymnases, piscines, hôpitaux, centres médicaux… (France) : les noms connus, au plus près.
            com.masar.data.search.IgnPoiSource(httpClient),
            BusinessPlaceSource(httpClient),
            PhotonPlaceSource(httpClient, language = { photonLanguage() }),
            // Avec une clé TomTom : lieux et commerces partout, Tunisie comprise.
            com.masar.data.search.TomTomPlaceSource(
                httpClient,
                key = { preferences.settings.value.tomTomKey },
                language = { Locale.getDefault().language },
            ),
        ),
    )

    val reverseGeocoder by lazy { com.masar.data.search.ReverseGeocoder(httpClient, language = { photonLanguage() }) }

    /** TomTom quand une clé est enregistrée et l'option active ; Valhalla (OpenStreetMap) sinon ou en secours. */
    val routing: RoutingRepository = com.masar.data.routing.HybridRoutingRepository(
        valhalla = ValhallaRoutingRepository(client = httpClient, language = { InstructionLanguage.valhallaCode() }),
        tomTom = com.masar.data.routing.TomTomRouting(
            client = httpClient,
            key = { preferences.settings.value.tomTomKey },
            language = { InstructionLanguage.valhallaCode() },
        ),
        tomTomEnabled = { preferences.settings.value.let { it.trafficEnabled && it.tomTomRouting } },
    )

    val fuelPrices by lazy { FuelPriceRepository(httpClient) }
    val routePlanner by lazy { com.masar.ui.app.RoutePlanner(routing) { fuelPrices } }
    val lowEmissionZones by lazy { com.masar.data.zfe.LowEmissionZoneRepository(appContext, httpClient, io) }
    val parisParkingPrices by lazy { com.masar.data.parking.ParisParkingPrices(httpClient) }
    val updates by lazy { com.masar.data.update.UpdateChecker(httpClient, io) }
    val weather by lazy { com.masar.data.weather.WeatherRepository(httpClient) }
    val mapErrors by lazy { com.masar.data.notes.MapErrorReporter(httpClient) }

    val traffic = TrafficRepository(
        client = httpClient,
        tomTomKey = { preferences.settings.value.tomTomKey.takeIf { preferences.settings.value.trafficEnabled } },
    )

    val gpsTraces = com.masar.data.location.GpsTraceRecorder(appContext)

    /** Vitesse de la voiture transmise par Android Auto (null : pas de voiture, refus ou indisponible). */
    val carSpeed = kotlinx.coroutines.flow.MutableStateFlow<com.masar.navigation.CarSpeed?>(null)

    /** Scénario d'essai sans conduire pour le prochain guidage (Réglages › Outils de test). */
    val simulation = kotlinx.coroutines.flow.MutableStateFlow<com.masar.navigation.SimulationScenario?>(null)

    /** Trajet enregistré à rejouer au prochain guidage (Réglages › Outils de test). */
    val replay = kotlinx.coroutines.flow.MutableStateFlow<com.masar.navigation.TraceReplay?>(null)

    /** Bilans locaux des derniers trajets. */
    val tripQuality = com.masar.data.trips.TripQualityStore(appContext)
    val usualParkings = com.masar.data.parking.UsualParkingStore(appContext)
    private val backgroundScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + io)

    val navigation = NavigationEngine(
        carSpeed = carSpeed,
        simulation = simulation,
        replay = replay,
        onQualityReport = { report ->
            backgroundScope.launch { tripQuality.add(report) }
        },
        context = appContext,
        locationRepository = location,
        routing = routing,
        notes = notes,
        worker = Dispatchers.Default.limitedParallelism(1),
        main = Dispatchers.Main,
        onCarParked = { point ->
            // Nouvelle place : l'ancienne photo n'a plus de sens.
            com.masar.data.parking.CarPhotoStore(appContext).delete()
            preferences.setParkedCar(Place.of(appContext.getString(R.string.my_car), "", point, PlaceKind.FAVORITE))
        },
        speedToleranceKmh = { preferences.settings.value.speedToleranceKmh },
        speedCameras = { line -> places.speedCamerasAlong(line) },
        dangerZonesEnabled = { preferences.settings.value.dangerZonesEnabled },
        beaconStore = beacons,
        beaconScanner = beaconScanner,
        beaconsEnabled = { preferences.settings.value.tunnelBeaconsEnabled },
        haptic = { kind -> if (preferences.settings.value.hapticsEnabled) Haptics.vibrate(appContext, kind) },
        voiceRate = { preferences.settings.value.voiceRate },
        voiceBoost = { preferences.settings.value.voiceBoostMb },
        pauseMusic = { preferences.settings.value.pauseMusicForVoice },
        traffic = { geometry, line ->
            if (preferences.settings.value.trafficEnabled) {
                traffic.along(geometry, line)
            } else {
                TrafficReport(emptyList(), null)
            }
        },
        onRawLocation = { if (preferences.settings.value.recordGps) gpsTraces.record(it) },
        onTripEnded = { gpsTraces.close() },
        importantOnly = { preferences.settings.value.voiceImportantOnly },
        voiceName = { preferences.settings.value.voiceName },
    )

    fun startNavigationService() = NavigationService.start(appContext)

    /** Photon ne propose pas l'arabe : français par défaut. */
    private fun photonLanguage(): String = if (Locale.getDefault().language == "en") "en" else "fr"
}
