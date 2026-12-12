package com.masar.data.trips

import android.content.Context
import com.masar.navigation.NavigationState
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Un trajet guidé : départ, durée, distance réellement parcourue, destination. */
@Serializable
data class TripRecord(
    val startEpochMs: Long,
    val durationSeconds: Long,
    val distanceMeters: Double,
    val destination: String,
    /** Position de la destination (absente des trajets enregistrés avant cette version). */
    val lat: Double? = null,
    val lon: Double? = null,
    /** Coût estimé (carburant + péage), proportionnel à la distance réellement parcourue. */
    val cost: Double? = null,
    val currency: String? = null,
    /** CO₂ estimé (kg), proportionnel à la distance parcourue. */
    val co2Kg: Double? = null,
    /** Durée prévue au départ (secondes) : comparée à la durée réelle pour corriger les heures d'arrivée. */
    val predictedSeconds: Double? = null,
    /** Temps passé au pas dans des bouchons signalés (secondes). */
    val jamSeconds: Long? = null,
    /** Zones de vigilance traversées, et celles où j'ai dépassé la limitation. */
    val cautionZones: Int? = null,
    val cautionZonesOverSpeed: Int? = null,
) {
    val start: Instant get() = Instant.ofEpochMilli(startEpochMs)
}

/** Totaux d'un mois (FEATURES N3). */
data class MonthSummary(
    val month: YearMonth,
    val trips: Int,
    val distanceMeters: Double,
    val durationSeconds: Long,
    /** Coûts du mois par monnaie (« EUR » → 46,2). */
    val costs: Map<String, Double> = emptyMap(),
)

/** Carnet de trajets, gardé sur le téléphone (500 derniers trajets au plus). */
class TripLogStore(context: Context, private val io: CoroutineDispatcher) {

    private val file = File(context.applicationContext.filesDir, FILE_NAME)
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(TripRecord.serializer())
    private val mutex = Mutex()
    private val _trips = MutableStateFlow<List<TripRecord>>(emptyList())
    val trips: StateFlow<List<TripRecord>> = _trips.asStateFlow()

    suspend fun load() = mutex.withLock {
        _trips.value = withContext(io) {
            try {
                if (file.exists()) json.decodeFromString(serializer, file.readText()) else emptyList()
            } catch (ignored: IOException) {
                emptyList()
            } catch (ignored: SerializationException) {
                emptyList()
            } catch (ignored: IllegalArgumentException) {
                emptyList()
            }
        }
    }

    suspend fun add(trip: TripRecord) = update { (it + trip).takeLast(MAX_TRIPS) }

    suspend fun clear() = update { emptyList() }

    suspend fun replaceAll(trips: List<TripRecord>) = update { trips.takeLast(MAX_TRIPS) }

    private suspend fun update(transform: (List<TripRecord>) -> List<TripRecord>) = mutex.withLock {
        _trips.value = transform(_trips.value)
        withContext(io) {
            runCatching {
                val tmp = File(file.parentFile, "$FILE_NAME.tmp")
                tmp.writeText(json.encodeToString(serializer, _trips.value))
                tmp.renameTo(file)
            }
        }
    }

    private companion object {
        const val FILE_NAME = "trips.json"
        const val MAX_TRIPS = 500
    }
}

fun List<TripRecord>.monthSummary(month: YearMonth, zone: ZoneId = ZoneId.systemDefault()): MonthSummary {
    val inMonth = filter { YearMonth.from(it.start.atZone(zone)) == month }
    val costs = inMonth.filter { it.cost != null && it.currency != null }
        .groupBy { it.currency!! }
        .mapValues { (_, list) -> list.sumOf { it.cost!! } }
    return MonthSummary(
        month,
        inMonth.size,
        inMonth.sumOf {
            it.distanceMeters
        },
        inMonth.sumOf { it.durationSeconds },
        costs,
    )
}

/**
 * Mesure un trajet pendant le guidage : distance parcourue (avancées le long des itinéraires successifs, recalculs
 * compris) et durée. Logique pure, testée unitairement.
 */
class TripMeter(private val clock: () -> Long = System::currentTimeMillis) {
    private var startMs = 0L
    private var destination = ""
    private var destinationPoint: com.masar.core.geo.GeoPoint? = null
    private var costPerMeter: Double? = null
    private var currency: String? = null
    private var co2PerMeter: Double? = null
    private var predicted: Double? = null
    private var traveled = 0.0
    private var lastRouteLength = -1.0
    private var lastAlong = 0.0
    private var active = false
    private var jamMs = 0L
    private var lastStateMs: Long? = null
    private var zones = 0
    private var zonesOver = 0
    private var inZone = false
    private var overInZone = false

    /** [cost] : coût estimé de l'itinéraire choisi ([routeMeters] de long), pour le carnet. */
    @Suppress("LongParameterList") // Valeurs facultatives, passées par nom.
    fun start(
        destinationName: String,
        point: com.masar.core.geo.GeoPoint? = null,
        cost: Double? = null,
        currency: String? = null,
        routeMeters: Double? = null,
        co2Kg: Double? = null,
        predictedSeconds: Double? = null,
    ) {
        predicted = predictedSeconds
        costPerMeter = if (cost != null && routeMeters != null && routeMeters > 0) cost / routeMeters else null
        co2PerMeter = if (co2Kg != null && routeMeters != null && routeMeters > 0) co2Kg / routeMeters else null
        this.currency = currency
        startMs = clock()
        destination = destinationName
        destinationPoint = point
        traveled = 0.0
        lastRouteLength = -1.0
        lastAlong = 0.0
        active = true
        jamMs = 0L
        lastStateMs = null
        zones = 0
        zonesOver = 0
        inZone = false
        overInZone = false
    }

    fun onState(state: NavigationState) {
        val nav = state as? NavigationState.Active ?: return
        val along = nav.progress?.distanceAlongMeters ?: return
        countJamAndZones(nav, along)
        val length = nav.route.distanceMeters
        if (length != lastRouteLength) {
            // Nouvel itinéraire (recalcul) : on repart de sa position actuelle.
            lastRouteLength = length
            lastAlong = along
            return
        }
        if (along > lastAlong) traveled += along - lastAlong
        lastAlong = along
    }

    private fun countJamAndZones(nav: NavigationState.Active, along: Double) {
        val now = clock()
        val previous = lastStateMs
        lastStateMs = now
        val jam = com.masar.navigation.Jams.current(nav.incidents, along, nav.progress?.speedKmh)
        if (jam != null && previous != null) jamMs += (now - previous).coerceAtMost(MAX_GAP_MS)
        val inside = nav.vigilance?.inside == true
        if (inside && !inZone) {
            zones++
            overInZone = false
        }
        if (inside && nav.isOverSpeed && !overInZone) {
            overInZone = true
            zonesOver++
        }
        inZone = inside
    }

    /** Fin du trajet : l'enregistrement, ou null pour un trajet trop court (essai, demi-tour). */
    fun finish(): TripRecord? {
        if (!active) return null
        active = false
        val duration = (clock() - startMs) / MS_PER_SECOND
        return TripRecord(
            startMs,
            duration,
            traveled,
            destination,
            destinationPoint?.latitude,
            destinationPoint?.longitude,
            costPerMeter?.let { it * traveled },
            currency.takeIf { costPerMeter != null },
            co2PerMeter?.let { it * traveled },
            predicted,
            jamSeconds = jamMs / MS_PER_SECOND,
            cautionZones = zones,
            cautionZonesOverSpeed = zonesOver,
        )
            .takeIf { traveled >= MIN_TRIP_M }
    }

    private companion object {
        const val MS_PER_SECOND = 1_000L
        const val MIN_TRIP_M = 200.0

        /** Pas de position pendant plus longtemps (tunnel, appli en pause) : on ne compte pas le trou. */
        const val MAX_GAP_MS = 30_000L
    }
}

/**
 * Heure d'arrivée apprise (logique pure, testée) : sur mes trajets récents commencés à la même heure, la durée
 * réelle comparée à la durée prévue donne un facteur de correction (bouchons habituels, ma façon de conduire).
 */
object EtaLearning {
    private const val MIN_TRIPS = 3
    private const val MIN_SECONDS = 300.0
    private const val HOUR_WINDOW = 1
    private const val MIN_FACTOR = 0.85
    private const val MAX_FACTOR = 1.4
    private const val RECENT = 30

    /** Facteur à appliquer à la durée prévue (1.0 : pas assez de trajets comparables). */
    fun factor(trips: List<TripRecord>, hour: Int, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Double {
        val ratios = trips.takeLast(RECENT)
            .filter { (it.predictedSeconds ?: 0.0) >= MIN_SECONDS }
            .filter { kotlin.math.abs(it.start.atZone(zone).hour - hour) <= HOUR_WINDOW }
            .map { it.durationSeconds / checkNotNull(it.predictedSeconds) }
            .sorted()
        if (ratios.size < MIN_TRIPS) return 1.0
        return ratios[ratios.size / 2].coerceIn(MIN_FACTOR, MAX_FACTOR)
    }
}
