// Règle de test Compose v1 : la v2 change l'ordonnancement des coroutines, migration à part.
@file:Suppress("MaxLineLength", "DEPRECATION")

package com.masar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.masar.core.geo.GeoPoint
import com.masar.core.geo.Polyline
import com.masar.core.geo.RouteGeometry
import com.masar.data.places.PlaceRanking
import com.masar.data.places.Poi
import com.masar.data.places.PoiCategory
import com.masar.data.prefs.AppSettings
import com.masar.data.routing.Maneuver
import com.masar.data.routing.ManeuverType
import com.masar.data.routing.Route
import com.masar.data.routing.RouteOptions
import com.masar.data.search.Place
import com.masar.data.search.PlaceKind
import com.masar.navigation.NavigationState
import com.masar.navigation.RouteProgress
import com.masar.ui.app.PlacesMode
import com.masar.ui.app.Screen
import com.masar.ui.app.SearchTarget
import com.masar.ui.app.SearchUiState
import com.masar.ui.home.HomeActions
import com.masar.ui.home.HomeCards
import com.masar.ui.home.HomeScreen
import com.masar.ui.navigation.NavigationActions
import com.masar.ui.navigation.NavigationScreen
import com.masar.ui.places.PlacesScreen
import com.masar.ui.preview.PreviewScreen
import com.masar.ui.search.SearchScreen
import com.masar.ui.settings.SettingsScreen
import com.masar.ui.theme.MasarTheme
import java.time.LocalDateTime
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Captures des écrans principaux (sans carte : remplacée par un fond neutre), pour relire le design
 * sans téléphone. Lancées uniquement avec : ./gradlew testDebugUnitTest -Pmasar.screenshots=true
 * --tests '*ScreenshotsTest*' ; images dans app/build/screenshots/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// Application vide : MapLibre (code natif) ne peut pas démarrer sur la JVM.
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class ScreenshotsTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun onlyWhenRequested() = assumeTrue(System.getProperty("masar.screenshots") == "true")

    /** [dark] : thème sombre ; [arabic] : textes arabes, écran de droite à gauche. */
    private fun capture(
        name: String,
        dark: Boolean = false,
        arabic: Boolean = false,
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        if (arabic) org.robolectric.RuntimeEnvironment.setQualifiers("+ar")
        compose.setContent {
            val density = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(density.density, fontScale),
            ) {
                MasarTheme(darkTheme = dark) {
                    Box(Modifier.fillMaxSize().background(if (dark) Color(0xFF1B2230) else Color(0xFFE9E4DA))) {
                        content()
                    }
                }
            }
        }
        assertEverythingTouchableIsLabelled(name)
        compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    /** Accessibilité (TalkBack) : tout élément touchable a un texte ou une description. */
    private fun assertEverythingTouchableIsLabelled(screen: String) {
        val unlabelled = compose.onAllNodes(
            androidx.compose.ui.test.hasClickAction(),
        ).fetchSemanticsNodes().filter { node ->
            val config = node.config
            listOf(
                androidx.compose.ui.semantics.SemanticsProperties.ContentDescription,
                androidx.compose.ui.semantics.SemanticsProperties.Text,
                androidx.compose.ui.semantics.SemanticsProperties.EditableText,
            ).none { config.contains(it) }
        }
        org.junit.Assert.assertTrue(
            "$screen : éléments touchables sans libellé : " + unlabelled.joinToString { "${it.boundsInRoot}" },
            unlabelled.isEmpty(),
        )
        // Zones tactiles : les composants Material étendent eux-mêmes la zone de toucher à 48 dp à partir de
        // 32 dp visibles ; on vérifie la taille complète de chaque élément (même coupé par le bord de l'écran).
        val density = compose.density.density
        val minPx = MIN_VISIBLE_DP * density - 1
        val tooSmall = compose.onAllNodes(
            androidx.compose.ui.test.hasClickAction(),
        ).fetchSemanticsNodes().filter { node ->
            node.size.width > 0 && node.size.height > 0 && (node.size.width < minPx || node.size.height < minPx)
        }
        org.junit.Assert.assertTrue(
            "$screen : zones tactiles trop petites : " + tooSmall.joinToString {
                "${it.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Text) {
                    null
                }} ${it.boundsInRoot}"
            },
            tooSmall.isEmpty(),
        )
    }

    private companion object {
        const val MIN_VISIBLE_DP = 32f
    }

    private val destination = Place.of(
        "Tour Eiffel",
        "5 Avenue Anatole France, 75007 Paris",
        GeoPoint(48.858, 2.294),
        PlaceKind.POI,
    )

    private val route: Route = run {
        val points = (0..30).map { GeoPoint(48.85, 2.30 + it * 0.001) }
        fun m(type: ManeuverType, index: Int, instruction: String, street: String?, exit: Int? = null) = Maneuver(
            type, instruction, null, null, street, 0.0, 60.0, index, exit,
        )
        Route(
            geometry = RouteGeometry(points),
            maneuvers = listOf(
                m(ManeuverType.DEPART, 0, "Roulez vers l'est", "Rue de Rivoli"),
                m(ManeuverType.RIGHT, 10, "Tournez à droite sur Avenue de New York.", "Avenue de New York"),
                m(ManeuverType.ROUNDABOUT, 13, "Au rond-point, prenez la 2e sortie.", null, exit = 2),
                m(ManeuverType.DESTINATION, 30, "Vous êtes arrivé.", null),
            ),
            distanceMeters = 8400.0,
            durationSeconds = 1260.0,
            hasTolls = false,
            hasHighways = true,
            hasFerries = false,
            encodedShape = Polyline.encode(points),
            laneGuidance = mapOf(
                1 to listOf(
                    com.masar.data.routing.Lane(setOf(com.masar.data.routing.LaneDirection.LEFT), false),
                    com.masar.data.routing.Lane(setOf(com.masar.data.routing.LaneDirection.STRAIGHT), false),
                    com.masar.data.routing.Lane(
                        setOf(
                            com.masar.data.routing.LaneDirection.STRAIGHT,
                            com.masar.data.routing.LaneDirection.RIGHT,
                        ),
                        true,
                    ),
                    com.masar.data.routing.Lane(setOf(com.masar.data.routing.LaneDirection.RIGHT), true),
                ),
            ),
        )
    }

    private val noop: () -> Unit = {}

    private val sampleIncident = com.masar.data.traffic.TrafficIncident(
        id = "a",
        kind = com.masar.data.traffic.IncidentKind.JAM,
        points = listOf(GeoPoint(48.85, 2.31)),
        description = "Bouchon · Porte Maillot → Défense",
        road = "A14",
        delaySeconds = 420,
        start = null,
        end = null,
        source = com.masar.data.traffic.IncidentSource.TOMTOM,
    )

    @Test
    fun home() = capture("01-accueil") { HomeContent() }

    @Composable
    private fun HomeContent() {
        HomeScreen(
            hasLocationPermission = true,
            locationEnabled = true,
            waitingForFix = false,
            onOpenLocationSettings = noop,
            cards = HomeCards(
                nextPrayerLabel = "Asr at 3:42 PM · in 1 h 12",
                hasParkedCar = true,
                homeEta = "18 min",
                workEta = "25 min",
            ),
            actions = HomeActions(noop, noop, noop, noop, noop, noop, noop, noop, noop),
            onSearchClick = noop,
            onHomeClick = noop,
            onWorkClick = noop,
            onHomeLongClick = noop,
            onWorkLongClick = noop,
            onRecenter = noop,
            onRequestPermission = noop,
        )
    }

    @Test
    fun search() = capture("02-recherche") { SearchContent() }

    @Composable
    private fun SearchContent() {
        SearchScreen(
            target = SearchTarget.DESTINATION,
            state = SearchUiState(
                query = "tour eif",
                results = listOf(
                    destination,
                    Place.of("Tour Eiffel - Sommet", "Champ de Mars, Paris", GeoPoint(48.8584, 2.2945), PlaceKind.POI),
                    Place.of("Rue de la Tour Eiffel", "92100 Boulogne", GeoPoint(48.83, 2.24), PlaceKind.STREET),
                ),
            ),
            history = emptyList(),
            userLocation = null,
            onQueryChange = {},
            onPlaceSelected = {},
            onRemoveHistory = {},
            onBack = noop,
        )
    }

    @Test
    fun preview() = capture("03-apercu") { PreviewContent() }

    @Composable
    private fun PreviewContent() {
        PreviewScreen(
            state = Screen.Preview(
                destination = destination,
                routes = listOf(
                    route,
                    route.copy(durationSeconds = 1500.0, distanceMeters = 7900.0, hasHighways = false),
                ),
                isLoading = false,
                countdown = 7,
                costs = listOf(
                    com.masar.data.cost.TripCost(0.62, com.masar.data.cost.Energy.FUEL, 1.79, true, 1.11, null, "EUR"),
                    com.masar.data.cost.TripCost(0.51, com.masar.data.cost.Energy.FUEL, 1.79, true, 0.91, null, "EUR"),
                ),
                tags = listOf(
                    setOf(com.masar.data.routing.RouteTag.FASTEST),
                    setOf(com.masar.data.routing.RouteTag.SHORTEST),
                ),
                traffic = com.masar.data.traffic.TrafficReport(
                    listOf(
                        com.masar.data.traffic.RouteIncident(sampleIncident, 3_200.0),
                        com.masar.data.traffic.RouteIncident(
                            sampleIncident.copy(
                                id = "b",
                                kind = com.masar.data.traffic.IncidentKind.ROADWORKS,
                                road = "N118",
                                delaySeconds = null,
                            ),
                            5_100.0,
                        ),
                    ),
                    com.masar.data.traffic.IncidentSource.TOMTOM,
                ),
                nearbyParkings = PlaceRanking.around(
                    listOf(
                        Poi(
                            10,
                            PoiCategory.PARKING,
                            "Parking Quai Branly",
                            GeoPoint(48.861, 2.299),
                            mapOf(
                                "price:1h" to "4.80",
                                "price:24h" to "36.20",
                                "capacity" to "543",
                            ),
                        ),
                        Poi(11, PoiCategory.PARKING, "Parking Suffren", GeoPoint(48.856, 2.297), mapOf("fee" to "yes")),
                    ),
                    GeoPoint(48.858, 2.294),
                    LocalDateTime.of(2026, 12, 2, 10, 0),
                ),
            ),
            options = RouteOptions(avoidTolls = true),
            onSelectRoute = {},
            onOptionsChange = {},
            onStart = noop,
            onRetry = noop,
            onBack = noop,
            onInteraction = noop,
        )
    }

    /** Aides du trajet (lot H) : étapes, météo, cartes hors ligne du trajet. */
    @Test
    fun routeHelpers() = capture("07-apercu-aides") {
        androidx.compose.runtime.CompositionLocalProvider(
            com.masar.ui.preview.LocalPreviewHelpers provides com.masar.ui.preview.PreviewHelpers(canOptimize = true),
        ) {
            androidx.compose.material3.Surface {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.padding(18.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp),
                ) {
                    com.masar.ui.preview.StopsBlock(
                        listOf(
                            com.masar.data.search.Place.of(
                                "Boulangerie Paul",
                                "",
                                GeoPoint(48.86, 2.31),
                                com.masar.data.search.PlaceKind.POI,
                            ),
                            com.masar.data.search.Place.of(
                                "Gare de Lyon",
                                "",
                                GeoPoint(48.84, 2.37),
                                com.masar.data.search.PlaceKind.POI,
                            ),
                        ),
                        destination,
                    ) {}
                    com.masar.ui.preview.WeatherLine(
                        com.masar.data.weather.RouteWeather(
                            listOf(
                                com.masar.data.weather.WeatherAt(
                                    GeoPoint(47.0, 3.0),
                                    1_764_421_200,
                                    com.masar.data.weather.Sky.RAIN,
                                    9.0,
                                ),
                                com.masar.data.weather.WeatherAt(
                                    GeoPoint(45.7, 4.8),
                                    1_764_428_400,
                                    com.masar.data.weather.Sky.CLOUDY,
                                    12.0,
                                ),
                            ),
                        ),
                    )
                    com.masar.ui.preview.RouteDownloadLine(
                        com.masar.data.offline.RouteDownload(
                            listOf(com.masar.data.offline.MapInfo("ara", "ARA", "ara.pmtiles", 180_000_000)),
                            listOf(com.masar.data.offline.PackInfo("ara", "ARA", "ara.json.gz", 2_000_000)),
                        ),
                    )
                }
            }
        }
    }

    /** Arrivée : bilan du trajet, paiement du stationnement, erreur de carte. */
    @Test
    fun arrival() = capture("08-arrivee") {
        NavigationScreen(
            speedDisplay = com.masar.data.prefs.SpeedDisplay.ALWAYS,
            state = NavigationState.Arrived(destination),
            nextPrayer = null,
            actions = NavigationActions(noop, noop, noop, noop, {}, noop, {}, noop, {}, {}).copy(
                summary = com.masar.data.trips.TripRecord(
                    0,
                    2_280,
                    8_400.0,
                    "Tour Eiffel",
                    cost = 1.11,
                    currency = "EUR",
                    co2Kg = 1.4,
                    jamSeconds = 540,
                    cautionZones = 2,
                    cautionZonesOverSpeed = 0,
                ),
                showParkingPay = true,
                onMapError = {},
            ),
        )
    }

    @Test
    fun navigation() = capture("04-guidage") { NavigationContent() }

    /** Paysage (support de voiture) : bandeau à gauche, boutons en ligne, barre d'arrivée entière. */
    @Test
    fun navigationLandscape() {
        org.robolectric.RuntimeEnvironment.setQualifiers("w891dp-h411dp-land")
        capture("09-guidage-paysage") { NavigationContent() }
    }

    /** Sortie 12 vers Lyon sur autoroute, dans le dernier kilomètre : la vue d'échangeur s'affiche. */
    private val motorwayExit: Route = route.copy(
        maneuvers = route.maneuvers.mapIndexed { i, maneuver ->
            if (i != 1) {
                maneuver
            } else {
                maneuver.copy(
                    type = ManeuverType.EXIT_RIGHT,
                    instruction = "Prenez la sortie 12 vers Lyon.",
                    streetName = "A7",
                    exitNumber = "12",
                    exitToward = listOf("Lyon", "Vienne"),
                )
            }
        },
    )

    @Test
    fun navigationJunction() = capture("41-guidage-echangeur") { NavigationContent(motorwayExit, 650.0, 112, 130) }

    @Test
    fun navigationJunctionDark() = capture("42-guidage-echangeur-sombre", dark = true) {
        NavigationContent(motorwayExit, 650.0, 112, 130)
    }

    @Test
    fun navigationJunctionArabic() = capture("43-guidage-echangeur-arabe", arabic = true) {
        NavigationContent(motorwayExit, 650.0, 112, 130)
    }

    /** À 800 m de l'arrivée : mon parking habituel proposé. */
    @Test
    fun arrivalUsualParking() = capture("44-parking-habituel") {
        NavigationScreen(
            speedDisplay = com.masar.data.prefs.SpeedDisplay.ALWAYS,
            state = NavigationState.Active(
                destination = destination,
                route = route,
                progress = RouteProgress(
                    position = GeoPoint(48.85, 2.32),
                    bearingDegrees = 90f,
                    shapeIndex = 20,
                    nextManeuverIndex = 3,
                    distanceToNextManeuverMeters = 750.0,
                    remainingDistanceMeters = 750.0,
                    remainingSeconds = 120.0,
                    speedKmh = 32,
                    isOffRoute = false,
                    hasArrived = false,
                ),
                speedLimitKmh = 50,
                isOverSpeed = false,
                isRerouting = false,
                isMuted = false,
                options = RouteOptions(),
            ),
            nextPrayer = null,
            arrivalParking = com.masar.data.places.RankedPoi(
                Poi(-1, PoiCategory.PARKING, "Parking du Port", GeoPoint(48.851, 2.33), mapOf("fee" to "yes")),
                distanceMeters = 180.0,
                usual = true,
            ),
            actions = NavigationActions(noop, noop, noop, noop, {}, noop, {}, noop, {}, {}),
        )
    }

    @Composable
    private fun NavigationContent(
        shownRoute: Route = route,
        toManeuver: Double = 180.0,
        speed: Int = 47,
        limit: Int = 50,
        vigilance: com.masar.navigation.Vigilance? = null,
        jam: Boolean = false,
        lowVolume: Boolean = false,
    ) {
        NavigationScreen(
            speedDisplay = com.masar.data.prefs.SpeedDisplay.ALWAYS,
            state = NavigationState.Active(
                destination = destination,
                route = shownRoute,
                progress = RouteProgress(
                    position = GeoPoint(48.85, 2.305),
                    bearingDegrees = 90f,
                    shapeIndex = 5,
                    nextManeuverIndex = 1,
                    distanceToNextManeuverMeters = toManeuver,
                    remainingDistanceMeters = 6200.0,
                    remainingSeconds = 980.0,
                    speedKmh = speed,
                    isOffRoute = false,
                    hasArrived = false,
                ),
                speedLimitKmh = limit,
                isOverSpeed = false,
                isRerouting = false,
                isMuted = false,
                options = RouteOptions(),
                lanes = 3,
                nextIncident = com.masar.data.traffic.RouteIncident(sampleIncident, 4_000.0),
                nextIncidentMeters = 1_800.0,
                trafficDelaySeconds = 420,
                vigilance = vigilance,
                incidents = if (jam) {
                    // Bouchon de 2 km qui commence juste devant moi.
                    listOf(
                        com.masar.data.traffic.RouteIncident(
                            sampleIncident.copy(
                                id = "jam",
                                points = listOf(GeoPoint(48.85, 2.30), GeoPoint(48.85, 2.3273)),
                            ),
                            100.0,
                        ),
                    )
                } else {
                    emptyList()
                },
            ),
            nextPrayer = null,
            actions = NavigationActions(noop, noop, noop, noop, {}, noop, {}, noop, {}, {}).copy(
                jamGain = ("jam" to 6).takeIf { jam },
                lowVolume = lowVolume,
            ),
        )
    }

    /** Dans une zone de vigilance de 2 km : reste, progression, limitation (jamais de radar). */
    @Test
    fun navigationVigilance() = capture("45-zone-vigilance") {
        NavigationContent(
            toManeuver = 1_400.0,
            speed = 84,
            limit = 90,
            vigilance = com.masar.navigation.Vigilance(0.0, 1_200.0, 2_000.0, 90),
        )
    }

    /** Au pas dans un bouchon : longueur restante, retard, et un autre itinéraire qui fait gagner 6 min. */
    @Test
    fun navigationJam() = capture("47-mode-bouchon") {
        NavigationContent(toManeuver = 2_400.0, speed = 8, limit = 90, jam = true)
    }

    /** Départ avec le volume du téléphone trop bas. */
    @Test
    fun navigationLowVolume() = capture("48-volume-bas") { NavigationContent(lowVolume = true) }

    /** À l'approche d'une zone de vigilance, en mode sombre. */
    @Test
    fun navigationVigilanceAhead() = capture("46-zone-vigilance-approche", dark = true) {
        NavigationContent(
            toManeuver = 1_400.0,
            speed = 84,
            limit = 90,
            vigilance = com.masar.navigation.Vigilance(600.0, 2_000.0, 2_000.0, 90),
        )
    }

    @Test
    fun places() = capture("05-lieux") { PlacesContent() }

    @Composable
    private fun PlacesContent() {
        val here = GeoPoint(48.85, 2.35)
        val pois = listOf(
            Poi(
                1,
                PoiCategory.PARKING,
                "Parking Saemes Notre-Dame",
                GeoPoint(48.852, 2.35),
                mapOf(
                    "fee" to "yes",
                    "capacity" to "420",
                ),
            ),
            Poi(2, PoiCategory.PARKING, "Parking de la Mairie", GeoPoint(48.855, 2.351), mapOf("fee" to "no")),
            Poi(3, PoiCategory.PARKING, null, GeoPoint(48.857, 2.349), emptyMap()),
        )
        PlacesScreen(
            state = Screen.Places(
                mode = PlacesMode.AROUND_DESTINATION,
                category = PoiCategory.PARKING,
                reference = here,
                results = PlaceRanking.around(pois, here, LocalDateTime.of(2026, 12, 2, 10, 0)),
                isLoading = false,
            ),
            onCategory = {},
            onParkingSort = {},
            onToggleOpenOnly = noop,
            onSelect = {},
            onRetry = noop,
            onBack = noop,
        )
    }

    @Test
    fun settings() = capture("06-reglages") { SettingsContent() }

    @Composable
    private fun SettingsContent() {
        SettingsScreen(
            settings = AppSettings(),
            beaconsCount = 4,
            confirmedBeacons = 3,
            onClearBeacons = noop,
            offlineData = com.masar.ui.settings.OfflineDataState(),
            onDownloadPack = {},
            onDeletePack = {},
            onImportPack = noop,
            trips = emptyList(),
            offlineMaps = com.masar.ui.settings.OfflineMapsState(),
            onDownloadMap = {},
            onDeleteMap = {},
            onClearTrips = noop,
            voiceEnabled = true,
            notesCount = 2,
            crashLog = { "" },
            onToggleVoice = noop,
            onUpdate = {},
            onEnableCalendar = noop,
            onClearNotes = noop,
            onExport = noop,
            onRestore = noop,
            backupMessage = null,
            onClearAll = noop,
            onShareCrashLog = {},
            onBack = noop,
        )
    }

    private val junction = com.masar.navigation.JunctionPlan(
        exitOnRight = true,
        branchDegrees = 25.0,
        mainLanes = 3,
        branchLanes = 1,
        recommendedLanes = setOf(2),
        exitNumber = "12",
        toward = listOf("Lyon"),
    )

    @Test
    fun junctionView() = capture("40-echangeur") {
        androidx.compose.foundation.layout.Column(
            Modifier.padding(12.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
        ) {
            com.masar.ui.navigation.JunctionView(junction, night = false)
            com.masar.ui.navigation.JunctionView(
                junction.copy(
                    exitOnRight = false,
                    branchDegrees = 50.0,
                    mainLanes = 2,
                    branchLanes = 2,
                    recommendedLanes = setOf(0),
                ),
                night = true,
            )
        }
    }

    @Test
    fun homeLargeText() = capture("31-accueil-grand-texte", fontScale = 1.5f) { HomeContent() }

    @Test
    fun navigationLargeText() = capture("34-guidage-grand-texte", fontScale = 1.5f) { NavigationContent() }

    @Test
    fun settingsLargeText() = capture("36-reglages-grand-texte", fontScale = 1.5f) { SettingsContent() }

    @Test
    fun homeDark() = capture("11-accueil-sombre", dark = true) { HomeContent() }

    @Test
    fun previewDark() = capture("13-apercu-sombre", dark = true) { PreviewContent() }

    @Test
    fun navigationDark() = capture("14-guidage-sombre", dark = true) { NavigationContent() }

    @Test
    fun placesDark() = capture("15-lieux-sombre", dark = true) { PlacesContent() }

    @Test
    fun homeArabic() = capture("21-accueil-arabe", arabic = true) { HomeContent() }

    @Test
    fun previewArabic() = capture("23-apercu-arabe", arabic = true) { PreviewContent() }

    @Test
    fun navigationArabic() = capture("24-guidage-arabe", arabic = true) { NavigationContent() }
}
