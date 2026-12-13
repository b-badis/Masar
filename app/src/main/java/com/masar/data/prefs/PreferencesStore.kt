package com.masar.data.prefs

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.masar.data.fuel.FuelType
import com.masar.data.prayer.AsrMadhab
import com.masar.data.prayer.PrayerMethod
import com.masar.data.routing.RouteOptions
import com.masar.data.search.Place
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Données de l'utilisateur, stockées uniquement sur le téléphone : options d'itinéraire, favoris, historique. */
/** Voix « forte » par défaut : les consignes passent au-dessus du bruit de la route. */
const val DEFAULT_VOICE_BOOST_MB = 600

class PreferencesStore(context: Context, private val io: CoroutineDispatcher) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences by lazy {
        appContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
    }
    private val json = Json { ignoreUnknownKeys = true }

    private val _routeOptions = MutableStateFlow(RouteOptions())
    val routeOptions: StateFlow<RouteOptions> = _routeOptions.asStateFlow()

    private val _home = MutableStateFlow<Place?>(null)
    val home: StateFlow<Place?> = _home.asStateFlow()

    private val _work = MutableStateFlow<Place?>(null)
    val work: StateFlow<Place?> = _work.asStateFlow()

    private val _loaded = MutableStateFlow(false)

    /** Vrai une fois les préférences lues (évite d'afficher un état par défaut trompeur au démarrage). */
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _favorites = MutableStateFlow<List<Place>>(emptyList())

    /** Lieux favoris en plus de Maison et Travail (école, famille, mosquée habituelle…). */
    val favorites: StateFlow<List<Place>> = _favorites.asStateFlow()

    suspend fun setFavorites(places: List<Place>) {
        _favorites.value = places.distinctBy { it.location }.take(MAX_FAVORITES)
        write { putString(KEY_FAVORITES, json.encodeToString(ListSerializer(Place.serializer()), _favorites.value)) }
    }

    private val _history = MutableStateFlow<List<Place>>(emptyList())
    val history: StateFlow<List<Place>> = _history.asStateFlow()

    private val _voiceEnabled = MutableStateFlow(true)
    val voiceEnabled: StateFlow<Boolean> = _voiceEnabled.asStateFlow()

    private val _parkedCar = MutableStateFlow<Place?>(null)
    val parkedCar: StateFlow<Place?> = _parkedCar.asStateFlow()

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    /** Lecture initiale hors du fil principal (docs/QUALITE.md §3.2). */
    @Suppress("LongMethod") // Un champ par réglage, rien d'autre.
    suspend fun load() = withContext(io) {
        _routeOptions.value = RouteOptions(
            avoidTolls = prefs.getBoolean(KEY_AVOID_TOLLS, false),
            avoidHighways = prefs.getBoolean(KEY_AVOID_HIGHWAYS, false),
            avoidFerries = prefs.getBoolean(KEY_AVOID_FERRIES, false),
        )
        _home.value = readPlace(KEY_HOME)
        _work.value = readPlace(KEY_WORK)
        _history.value = readHistory()
        _voiceEnabled.value = prefs.getBoolean(KEY_VOICE, true)
        _parkedCar.value = readPlace(KEY_PARKED_CAR)
        _settings.value = AppSettings(
            speedToleranceKmh = prefs.getInt(KEY_SPEED_TOLERANCE, DEFAULT_SPEED_TOLERANCE),
            prayerEnabled = prefs.getBoolean(KEY_PRAYER_ENABLED, true),
            prayerMethod = enumOrDefault(prefs.getString(KEY_PRAYER_METHOD, null), PrayerMethod.AUTO),
            asrMadhab = enumOrDefault(prefs.getString(KEY_ASR_MADHAB, null), AsrMadhab.STANDARD),
            calendarEnabled = prefs.getBoolean(KEY_CALENDAR, false),
            clipboardEnabled = prefs.getBoolean(KEY_CLIPBOARD, true),
            nightMode = enumOrDefault(prefs.getString(KEY_NIGHT_MODE, null), NightMode.AUTO),
            speedDisplay = enumOrDefault(prefs.getString(KEY_SPEED_DISPLAY, null), SpeedDisplay.ALWAYS),
            dangerZonesEnabled = prefs.getBoolean(KEY_DANGER_ZONES, true),
            tunnelBeaconsEnabled = prefs.getBoolean(KEY_TUNNEL_BEACONS, true),
            mapLayers = prefs.getStringSet(KEY_MAP_LAYERS, emptySet()).orEmpty().toSet(),
            trafficEnabled = prefs.getBoolean(KEY_TRAFFIC, true),
            tomTomKey = readTomTomKey(),
            tomTomRouting = prefs.getBoolean(KEY_TOMTOM_ROUTING, true),
            fuelType = enumOrDefault(prefs.getString(KEY_FUEL_TYPE, null), FuelType.GAZOLE),
            keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true),
            lastReport = prefs.getString(KEY_LAST_REPORT, null),
            vehicleHeightM = prefs.getFloat(KEY_VEHICLE_HEIGHT, 0f).takeIf { it > 0f }?.toDouble(),
            hapticsEnabled = prefs.getBoolean(KEY_HAPTICS, true),
            onboardingDone = prefs.getBoolean(KEY_ONBOARDING, false),
            critAir = prefs.getString(KEY_CRITAIR, null)?.let { v ->
                com.masar.data.zfe.CritAir.entries.firstOrNull {
                    it.name ==
                        v
                }
            },
            departureAlertMinutes = prefs.getInt(KEY_DEPARTURE_ALERT, -1).takeIf { it >= 0 },
            vehicleType = enumOrDefault(
                prefs.getString(KEY_VEHICLE_TYPE, null),
                com.masar.data.cost.VehicleType.SEDAN_PETROL,
            ),
            consumption = prefs.getFloat(KEY_CONSUMPTION, 0f).takeIf { it > 0f }?.toDouble(),
            autonomyKm = prefs.getInt(KEY_AUTONOMY, 0).takeIf { it > 0 },
            voiceRate = prefs.getFloat(KEY_VOICE_RATE, 1f),
            voiceBoostMb = prefs.getInt(KEY_VOICE_BOOST, DEFAULT_VOICE_BOOST_MB),
            pauseMusicForVoice = prefs.getBoolean(KEY_PAUSE_MUSIC, false),
            wakeWordEnabled = prefs.getBoolean(KEY_WAKE_WORD, false),
            wakeWordSensitive = prefs.getBoolean(KEY_WAKE_WORD_SENSITIVE, false),
            leftHanded = prefs.getBoolean(KEY_LEFT_HANDED, false),
            simpleMode = prefs.getBoolean(KEY_SIMPLE_MODE, false),
            tipsSeen = prefs.getStringSet(KEY_TIPS, emptySet()).orEmpty().toSet(),
            hiddenFeatures = prefs.getStringSet(KEY_HIDDEN_FEATURES, null)?.toSet() ?: OptionalFeature.OFF_BY_DEFAULT,
            carBluetooth = prefs.getString(KEY_CAR_BLUETOOTH, null),
            carBluetoothName = prefs.getString(KEY_CAR_BLUETOOTH_NAME, null),
            recordGps = prefs.getBoolean(KEY_RECORD_GPS, false),
            voiceImportantOnly = prefs.getBoolean(KEY_VOICE_IMPORTANT, false),
            voiceName = prefs.getString(KEY_VOICE_NAME, null),
        )
        _favorites.value = prefs.getString(KEY_FAVORITES, null)?.let {
            runCatching { json.decodeFromString(ListSerializer(Place.serializer()), it) }.getOrNull()
        }.orEmpty()
        _loaded.value = true
    }

    suspend fun setParkedCar(place: Place?) {
        _parkedCar.value = place
        write { putPlace(KEY_PARKED_CAR, place) }
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        write {
            putInt(KEY_SPEED_TOLERANCE, updated.speedToleranceKmh)
            putBoolean(KEY_PRAYER_ENABLED, updated.prayerEnabled)
            putString(KEY_PRAYER_METHOD, updated.prayerMethod.name)
            putString(KEY_ASR_MADHAB, updated.asrMadhab.name)
            putBoolean(KEY_CALENDAR, updated.calendarEnabled)
            putBoolean(KEY_CLIPBOARD, updated.clipboardEnabled)
            putString(KEY_NIGHT_MODE, updated.nightMode.name)
            putString(KEY_SPEED_DISPLAY, updated.speedDisplay.name)
            putBoolean(KEY_DANGER_ZONES, updated.dangerZonesEnabled)
            putBoolean(KEY_TUNNEL_BEACONS, updated.tunnelBeaconsEnabled)
            putStringSet(KEY_MAP_LAYERS, updated.mapLayers)
            putBoolean(KEY_TRAFFIC, updated.trafficEnabled)
            putBoolean(KEY_TOMTOM_ROUTING, updated.tomTomRouting)
            // Clé TomTom chiffrée (Keystore) ; en clair seulement si le Keystore est indisponible.
            val key = updated.tomTomKey.trim()
            val sealed = key.takeIf { it.isNotEmpty() }?.let { com.masar.core.common.SecretCipher.encrypt(it) }
            putString(KEY_TOMTOM_KEY, sealed ?: key)
            putString(KEY_FUEL_TYPE, updated.fuelType.name)
            putBoolean(KEY_KEEP_SCREEN_ON, updated.keepScreenOn)
            putString(KEY_LAST_REPORT, updated.lastReport)
            putFloat(KEY_VEHICLE_HEIGHT, updated.vehicleHeightM?.toFloat() ?: 0f)
            putBoolean(KEY_HAPTICS, updated.hapticsEnabled)
            putBoolean(KEY_ONBOARDING, updated.onboardingDone)
            putString(KEY_CRITAIR, updated.critAir?.name)
            putInt(KEY_DEPARTURE_ALERT, updated.departureAlertMinutes ?: -1)
            putString(KEY_VEHICLE_TYPE, updated.vehicleType.name)
            putFloat(KEY_CONSUMPTION, updated.consumption?.toFloat() ?: 0f)
            putInt(KEY_AUTONOMY, updated.autonomyKm ?: 0)
            putFloat(KEY_VOICE_RATE, updated.voiceRate)
            putInt(KEY_VOICE_BOOST, updated.voiceBoostMb)
            putBoolean(KEY_PAUSE_MUSIC, updated.pauseMusicForVoice)
            putBoolean(KEY_WAKE_WORD, updated.wakeWordEnabled)
            putBoolean(KEY_WAKE_WORD_SENSITIVE, updated.wakeWordSensitive)
            putBoolean(KEY_LEFT_HANDED, updated.leftHanded)
            putBoolean(KEY_SIMPLE_MODE, updated.simpleMode)
            putStringSet(KEY_TIPS, updated.tipsSeen)
            putStringSet(KEY_HIDDEN_FEATURES, updated.hiddenFeatures)
            putString(KEY_CAR_BLUETOOTH, updated.carBluetooth)
            putString(KEY_CAR_BLUETOOTH_NAME, updated.carBluetoothName)
            putBoolean(KEY_RECORD_GPS, updated.recordGps)
            putBoolean(KEY_VOICE_IMPORTANT, updated.voiceImportantOnly)
            putString(KEY_VOICE_NAME, updated.voiceName)
        }
    }

    /** Export de toutes les données personnelles (FEATURES J3). */
    fun exportJson(): String = json.encodeToString(
        ExportedData.serializer(),
        ExportedData(
            home = _home.value,
            work = _work.value,
            parkedCar = _parkedCar.value,
            history = _history.value,
            routeOptions = ExportedOptions(
                _routeOptions.value.avoidTolls,
                _routeOptions.value.avoidHighways,
                _routeOptions.value.avoidFerries,
            ),
        ),
    )

    /** Efface toutes les préférences et données personnelles (FEATURES J3). */
    suspend fun clearAll() {
        write { clear() }
        load()
    }

    /** Clé TomTom : déchiffrée si elle l'est ; une ancienne clé en clair est relue telle quelle. */
    private fun readTomTomKey(): String {
        val stored = prefs.getString(KEY_TOMTOM_KEY, null).orEmpty()
        return if (stored.startsWith("v1:")) com.masar.core.common.SecretCipher.decrypt(stored).orEmpty() else stored
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
        name?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: default

    suspend fun setRouteOptions(options: RouteOptions) {
        _routeOptions.value = options
        write {
            putBoolean(KEY_AVOID_TOLLS, options.avoidTolls)
            putBoolean(KEY_AVOID_HIGHWAYS, options.avoidHighways)
            putBoolean(KEY_AVOID_FERRIES, options.avoidFerries)
        }
    }

    suspend fun setHome(place: Place?) {
        _home.value = place
        write { putPlace(KEY_HOME, place) }
    }

    suspend fun setWork(place: Place?) {
        _work.value = place
        write { putPlace(KEY_WORK, place) }
    }

    suspend fun setVoiceEnabled(enabled: Boolean) {
        _voiceEnabled.value = enabled
        write { putBoolean(KEY_VOICE, enabled) }
    }

    /** Restauration d'une sauvegarde : l'historique est remplacé tel quel. */
    suspend fun restoreHistory(places: List<Place>) {
        _history.value = places.take(MAX_HISTORY_RESTORE)
        write { putString(KEY_HISTORY, json.encodeToString(ListSerializer(Place.serializer()), _history.value)) }
    }

    suspend fun addToHistory(place: Place) {
        val updated = (
            listOf(place) + _history.value.filterNot {
                it.name == place.name && it.address == place.address
            }
            )
            .take(MAX_HISTORY)
        _history.value = updated
        write { putString(KEY_HISTORY, json.encodeToString(ListSerializer(Place.serializer()), updated)) }
    }

    suspend fun removeFromHistory(place: Place) {
        val updated = _history.value - place
        _history.value = updated
        write { putString(KEY_HISTORY, json.encodeToString(ListSerializer(Place.serializer()), updated)) }
    }

    private suspend fun write(block: SharedPreferences.Editor.() -> Unit) = withContext(io) {
        prefs.edit(action = block)
    }

    private fun SharedPreferences.Editor.putPlace(key: String, place: Place?) {
        if (place == null) remove(key) else putString(key, json.encodeToString(Place.serializer(), place))
    }

    private fun readPlace(key: String): Place? = prefs.getString(key, null)?.let {
        try {
            json.decodeFromString(Place.serializer(), it)
        } catch (ignored: SerializationException) {
            null
        } catch (ignored: IllegalArgumentException) {
            null
        }
    }

    private fun readHistory(): List<Place> = prefs.getString(KEY_HISTORY, null)?.let {
        try {
            json.decodeFromString(ListSerializer(Place.serializer()), it)
        } catch (ignored: SerializationException) {
            emptyList()
        } catch (ignored: IllegalArgumentException) {
            emptyList()
        }
    } ?: emptyList()

    private companion object {
        const val FILE_NAME = "masar_prefs"
        const val KEY_AVOID_TOLLS = "avoid_tolls"
        const val KEY_AVOID_HIGHWAYS = "avoid_highways"
        const val KEY_AVOID_FERRIES = "avoid_ferries"
        const val KEY_HOME = "home"
        const val KEY_WORK = "work"
        const val KEY_HISTORY = "history"
        const val KEY_FAVORITES = "favorites"
        const val KEY_CRITAIR = "crit_air"
        const val KEY_DEPARTURE_ALERT = "departure_alert_minutes"
        const val KEY_VEHICLE_TYPE = "vehicle_type"
        const val KEY_CONSUMPTION = "consumption"
        const val KEY_AUTONOMY = "autonomy_km"
        const val KEY_VOICE_RATE = "voice_rate"
        const val KEY_VOICE_BOOST = "voice_boost"
        const val KEY_PAUSE_MUSIC = "pause_music_for_voice"
        const val KEY_WAKE_WORD = "wake_word"
        const val KEY_WAKE_WORD_SENSITIVE = "wake_word_sensitive"
        const val KEY_LEFT_HANDED = "left_handed"
        const val KEY_SIMPLE_MODE = "simple_mode"
        const val KEY_TIPS = "tips_seen"
        const val KEY_HIDDEN_FEATURES = "hidden_features"
        const val KEY_CAR_BLUETOOTH = "car_bluetooth"
        const val KEY_CAR_BLUETOOTH_NAME = "car_bluetooth_name"
        const val KEY_RECORD_GPS = "record_gps"
        const val KEY_VOICE_IMPORTANT = "voice_important_only"
        const val KEY_VOICE_NAME = "voice_name"
        const val MAX_FAVORITES = 12
        const val MAX_HISTORY_RESTORE = 50
        const val KEY_VOICE = "voice"
        const val KEY_PARKED_CAR = "parked_car"
        const val KEY_SPEED_TOLERANCE = "speed_tolerance"
        const val KEY_PRAYER_ENABLED = "prayer_enabled"
        const val KEY_PRAYER_METHOD = "prayer_method"
        const val KEY_ASR_MADHAB = "asr_madhab"
        const val KEY_CALENDAR = "calendar"
        const val KEY_CLIPBOARD = "clipboard"
        const val KEY_NIGHT_MODE = "night_mode"
        const val KEY_SPEED_DISPLAY = "speed_display"
        const val KEY_DANGER_ZONES = "danger_zones"
        const val KEY_TUNNEL_BEACONS = "tunnel_beacons"
        const val KEY_MAP_LAYERS = "map_layers"
        const val KEY_TRAFFIC = "traffic_enabled"
        const val KEY_TOMTOM_ROUTING = "tomtom_routing"
        const val KEY_TOMTOM_KEY = "tomtom_key"
        const val KEY_FUEL_TYPE = "fuel_type"
        const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        const val KEY_LAST_REPORT = "last_report"
        const val KEY_VEHICLE_HEIGHT = "vehicle_height"
        const val KEY_HAPTICS = "haptics"
        const val KEY_ONBOARDING = "onboarding_done"
        const val DEFAULT_SPEED_TOLERANCE = 5
        const val MAX_HISTORY = 8
    }
}

/** Réglages (FEATURES J1) : chacun a une valeur par défaut raisonnable. */
data class AppSettings(
    val speedToleranceKmh: Int = 5,
    val prayerEnabled: Boolean = true,
    val prayerMethod: PrayerMethod = PrayerMethod.AUTO,
    val asrMadhab: AsrMadhab = AsrMadhab.STANDARD,
    val calendarEnabled: Boolean = false,
    val clipboardEnabled: Boolean = true,
    val nightMode: NightMode = NightMode.AUTO,
    val speedDisplay: SpeedDisplay = SpeedDisplay.ALWAYS,
    val dangerZonesEnabled: Boolean = true,
    /** Balises Bluetooth dans les tunnels (scan uniquement pendant le passage d'un tunnel). */
    val tunnelBeaconsEnabled: Boolean = true,
    /** Calques affichés sur la carte : noms de catégories de lieux, et [ZONES_LAYER] pour le stationnement en rue. */
    val mapLayers: Set<String> = emptySet(),
    /** Circulation sur le trajet : TomTom avec [tomTomKey], sinon Bison Futé et chantiers de Paris. */
    val trafficEnabled: Boolean = true,
    /** Clé TomTom personnelle (gratuite), gardée uniquement sur le téléphone. */
    val tomTomKey: String = "",
    /** Avec une clé TomTom : itinéraires, limitations et heure d'arrivée calculés par TomTom (trafic en direct). */
    val tomTomRouting: Boolean = true,
    /** Carburant mis en avant et utilisé pour « Le moins cher ». */
    val fuelType: FuelType = FuelType.GAZOLE,
    /** Écran allumé pendant le guidage (sinon : voix et notification seulement, batterie économisée). */
    val keepScreenOn: Boolean = true,
    /** Dernier type de signalement : le bouton « Signaler » le refait en un toucher. */
    val lastReport: String? = null,
    /** Hauteur du véhicule en mètres (null : voiture ordinaire) ; les parkings trop bas sont écartés. */
    val vehicleHeightM: Double? = null,
    /** Vibrations courtes avant une manœuvre et à l'entrée d'une zone radar. */
    val hapticsEnabled: Boolean = true,
    /** Accueil des premiers pas déjà vu. */
    val onboardingDone: Boolean = false,
    /** Vignette Crit'Air (null : non renseignée, pas d'avertissement ZFE). */
    val critAir: com.masar.data.zfe.CritAir? = null,
    /** Heure de départ habituelle vers le travail, en minutes depuis minuit (null : pas d'alerte de départ). */
    val departureAlertMinutes: Int? = null,
    /** Type de voiture : remplit la consommation par défaut. */
    val vehicleType: com.masar.data.cost.VehicleType = com.masar.data.cost.VehicleType.SEDAN_PETROL,
    /** Consommation saisie (L/100 km, ou kWh/100 km) ; null : celle du type de voiture. */
    val consumption: Double? = null,
    /** Autonomie avec un plein (km) ; null : pas de conseil de pause carburant. */
    val autonomyKm: Int? = null,
    /** Vitesse de la voix (1 = normale). */
    val voiceRate: Float = 1f,
    /** Renfort de la voix des consignes, en millibels (0, 600 ou 1200). */
    val voiceBoostMb: Int = DEFAULT_VOICE_BOOST_MB,
    /** Musique en pause pendant les annonces (sinon elle baisse). */
    val pauseMusicForVoice: Boolean = false,
    /** « OK Masar » : commandes à la voix sans toucher l'écran, pendant le guidage. */
    val wakeWordEnabled: Boolean = false,
    /** « Masar » seul suffit, prononciations approchantes acceptées (plus de faux déclenchements). */
    val wakeWordSensitive: Boolean = false,
    /** Boutons du guidage à gauche. */
    val leftHanded: Boolean = false,
    /** Guidage simplifié : grande flèche, distance et heure d'arrivée. */
    val simpleMode: Boolean = false,
    /** Astuces déjà montrées (une seule fois chacune). */
    val tipsSeen: Set<String> = emptySet(),
    /** Options masquées (noms de [OptionalFeature]) : l'interface reste simple pour qui n'en veut pas. */
    val hiddenFeatures: Set<String> = OptionalFeature.OFF_BY_DEFAULT,
    /** Adresse Bluetooth de ma voiture : à la connexion, Masar propose la destination habituelle. */
    val carBluetooth: String? = null,
    val carBluetoothName: String? = null,
    /** Enregistrer les positions GPS brutes des trajets (pour signaler un problème de suivi). */
    val recordGps: Boolean = false,
    /** Voix : seulement les messages importants (manœuvres proches, zones de danger, arrivée). */
    val voiceImportantOnly: Boolean = false,
    /** Voix de synthèse choisie (nom Android) ; null : voix par défaut. */
    val voiceName: String? = null,
) {
    /** Consommation utilisée pour les calculs. */
    val effectiveConsumption: Double get() = consumption ?: vehicleType.consumption

    /** Voiture électrique : bornes de recharge à la place des stations-service. */
    val electric: Boolean get() = vehicleType.energy == com.masar.data.cost.Energy.ELECTRIC

    fun shows(feature: OptionalFeature): Boolean = feature.name !in hiddenFeatures
}

/** Options affichables ou non (Réglages › Options affichées). */
enum class OptionalFeature {
    /** Pause conseillée toutes les 2 h de conduite, avec l'aire la plus proche. */
    REST_REMINDER,

    /** Météo sur le trajet à l'heure de passage. */
    WEATHER,

    /** Émissions de CO₂ de chaque itinéraire et du trajet. */
    CO2,

    /** Plusieurs étapes et ordre optimisé. */
    STOPS,

    /** Bilan à l'arrivée : distance, durée, coût, CO₂. */
    TRIP_SUMMARY,

    /** Boutons pour payer le stationnement (applis de paiement). */
    PARKING_PAYMENT,

    /** Signaler une erreur de carte à OpenStreetMap. */
    MAP_NOTES,

    /** Proposer les cartes hors ligne des régions traversées. */
    ROUTE_DOWNLOAD,
    ;

    companion object {
        val OFF_BY_DEFAULT: Set<String> = emptySet()
    }
}

const val ZONES_LAYER = "STREET_PARKING_ZONES"

/** Carte de nuit : automatique (coucher → lever du soleil, tunnels), ou forcée. */
enum class NightMode { AUTO, DAY, NIGHT }

/** Affichage de la vitesse pendant le guidage. */
enum class SpeedDisplay {
    ALWAYS,

    /** Seulement près de la limite (à 10 km/h ou moins), au-dessus, ou quand elle vient de changer. */
    SMART,
    NEVER,
}

@Serializable
private data class ExportedOptions(val avoidTolls: Boolean, val avoidHighways: Boolean, val avoidFerries: Boolean)

@Serializable
private data class ExportedData(
    val home: Place?,
    val work: Place?,
    val parkedCar: Place?,
    val history: List<Place>,
    val routeOptions: ExportedOptions,
)
