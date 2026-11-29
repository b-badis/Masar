package com.masar.data.prayer

import android.content.Context
import com.masar.core.geo.GeoMath
import com.masar.core.geo.GeoPoint
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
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

/** Horaire d'une prière à la mosquée : heure fixe (« 13:45 ») ou délai après l'adhan calculé (« +10 »). */
@Serializable
data class MosqueTime(val fixed: String? = null, val offsetMinutes: Int? = null) {
    fun at(date: LocalDate, calculated: ZonedDateTime?, zone: java.time.ZoneId): ZonedDateTime? = when {
        fixed != null -> runCatching { LocalTime.parse(fixed).atDate(date).atZone(zone) }.getOrNull()
        offsetMinutes != null -> calculated?.plusMinutes(offsetMinutes.toLong())
        else -> null
    }

    /** Texte tel qu'il a été saisi. */
    fun text(): String = fixed ?: offsetMinutes?.let { if (it >= 0) "+$it" else "$it" }.orEmpty()

    companion object {
        private val time = Regex("""^(\d{1,2})[:hH.](\d{2})$""")
        private val offset = Regex("""^\+\s?(\d{1,3})$""")
        private const val MAX_HOUR = 23
        private const val MAX_MINUTE = 59
        private const val MAX_OFFSET = 180

        /** « 13:45 », « 13h45 », « 9.05 » ou « +10 » ; null si la saisie n'est pas comprise. */
        fun parse(input: String): MosqueTime? {
            val text = input.trim()
            time.matchEntire(text)?.let { m ->
                val (h, min) = m.destructured
                val hour = h.toInt()
                val minute = min.toInt()
                return if (hour <= MAX_HOUR &&
                    minute <= MAX_MINUTE
                ) {
                    MosqueTime(fixed = "%02d:%02d".format(hour, minute))
                } else {
                    null
                }
            }
            return offset.matchEntire(text)?.groupValues?.get(1)?.toInt()?.takeIf { it <= MAX_OFFSET }
                ?.let { MosqueTime(offsetMinutes = it) }
        }
    }
}

/** Horaires saisis pour une mosquée, repérée par son emplacement (les identifiants des packs changent). */
@Serializable
data class MosqueSchedule(
    val name: String,
    val lat: Double,
    val lon: Double,
    val times: Map<Prayer, MosqueTime> = emptyMap(),
    val jumua: String? = null,
) {
    val location: GeoPoint get() = GeoPoint(lat, lon)

    /** Horaires du jour à la mosquée : ceux saisis, sinon les horaires calculés. */
    fun apply(calculated: PrayerSchedule, zone: java.time.ZoneId): Map<Prayer, ZonedDateTime> =
        calculated.times.mapValues { (prayer, time) -> times[prayer]?.at(calculated.date, time, zone) ?: time }
}

/** Prochaine prière à une mosquée et si l'heure vient des horaires de la mosquée (sinon calculée). */
data class MosqueNextPrayer(val prayer: Prayer, val time: ZonedDateTime, val fromMosque: Boolean)

object MosquePrayers {
    fun next(
        now: ZonedDateTime,
        location: GeoPoint,
        method: PrayerMethod,
        madhab: AsrMadhab,
        schedule: MosqueSchedule?,
    ): MosqueNextPrayer? {
        for (dayOffset in 0L..1L) {
            val date = now.toLocalDate().plusDays(dayOffset)
            val calculated = PrayerTimesCalculator.compute(date, location, now.zone, method.resolve(location), madhab)
            val times = schedule?.apply(calculated, now.zone) ?: calculated.times
            Prayer.entries.filter { it != Prayer.SUNRISE }.forEach { prayer ->
                val time = times[prayer] ?: return@forEach
                if (time.isAfter(now)) {
                    return MosqueNextPrayer(
                        prayer,
                        time,
                        schedule?.times?.containsKey(prayer) == true,
                    )
                }
            }
        }
        return null
    }
}

/** Horaires des mosquées saisis par l'utilisateur, gardés uniquement sur le téléphone (fichier JSON). */
class MosqueTimesStore(context: Context, private val io: CoroutineDispatcher) {

    private val file = File(context.applicationContext.filesDir, FILE_NAME)
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(MosqueSchedule.serializer())
    private val mutex = Mutex()
    private val _schedules = MutableStateFlow<List<MosqueSchedule>>(emptyList())
    val schedules: StateFlow<List<MosqueSchedule>> = _schedules.asStateFlow()

    suspend fun load() = mutex.withLock { _schedules.value = withContext(io) { read() } }

    suspend fun save(schedule: MosqueSchedule) = update { list ->
        list.filterNot { it.matches(schedule.location) } +
            schedule
    }

    suspend fun replaceAll(schedules: List<MosqueSchedule>) = update { schedules }

    suspend fun remove(location: GeoPoint) = update { list -> list.filterNot { it.matches(location) } }

    private suspend fun update(transform: (List<MosqueSchedule>) -> List<MosqueSchedule>) = mutex.withLock {
        _schedules.value = transform(_schedules.value)
        withContext(io) {
            runCatching {
                val tmp = File(file.parentFile, "$FILE_NAME.tmp")
                tmp.writeText(json.encodeToString(serializer, _schedules.value))
                tmp.renameTo(file)
            }
        }
    }

    private fun read(): List<MosqueSchedule> = try {
        if (file.exists()) json.decodeFromString(serializer, file.readText()) else emptyList()
    } catch (ignored: IOException) {
        emptyList()
    } catch (ignored: SerializationException) {
        emptyList()
    } catch (ignored: IllegalArgumentException) {
        emptyList()
    }

    private companion object {
        const val FILE_NAME = "mosque_times.json"
    }
}

/** Même mosquée : à moins de 60 m (les coordonnées varient d'une mise à jour des données à l'autre). */
fun MosqueSchedule.matches(point: GeoPoint): Boolean = GeoMath.distanceMeters(location, point) <= MATCH_METERS

fun List<MosqueSchedule>.forPlace(point: GeoPoint): MosqueSchedule? = firstOrNull { it.matches(point) }

private const val MATCH_METERS = 60.0
