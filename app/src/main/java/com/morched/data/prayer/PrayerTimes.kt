package com.morched.data.prayer

import com.morched.core.geo.GeoMath
import com.morched.core.geo.GeoPoint
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tan

/** Méthodes de calcul (angles du soleil sous l'horizon pour Fajr et Icha). */
enum class PrayerMethod(val fajrAngle: Double, val ishaAngle: Double) {
    /** Selon la position : Tunisie → ministère tunisien, ailleurs → UOIF. */
    AUTO(0.0, 0.0),

    /** Union des organisations islamiques de France (12° / 12°). */
    UOIF(12.0, 12.0),

    /** Ministère tunisien des Affaires religieuses (18° / 18°). */
    TUNISIA(18.0, 18.0),

    /** Ligue islamique mondiale (18° / 17°). */
    MWL(18.0, 17.0),
    ;

    fun resolve(location: GeoPoint): PrayerMethod = when {
        this != AUTO -> this
        isInTunisia(location) -> TUNISIA
        else -> UOIF
    }

    private fun isInTunisia(p: GeoPoint) = p.latitude in TN_LAT && p.longitude in TN_LON

    private companion object {
        val TN_LAT = 30.2..37.6
        val TN_LON = 7.5..11.7
    }
}

/** Calcul de l'Asr : ombre égale à 1 fois (majorité, dont malékites) ou 2 fois (hanafites) la hauteur. */
enum class AsrMadhab(val shadowFactor: Int) { STANDARD(1), HANAFI(2) }

enum class Prayer { FAJR, SUNRISE, DHUHR, ASR, MAGHRIB, ISHA }

data class PrayerSchedule(val date: LocalDate, val times: Map<Prayer, ZonedDateTime>) {
    operator fun get(prayer: Prayer): ZonedDateTime? = times[prayer]
}

data class NextPrayer(val prayer: Prayer, val time: ZonedDateTime)

/**
 * Calcul astronomique des horaires de prière, entièrement hors ligne (algorithme de PrayTimes.org).
 * Aux latitudes élevées en été (angle jamais atteint), Fajr et Icha suivent la règle « angle / 60 de la nuit ».
 */
@Suppress("MagicNumber") // Constantes astronomiques (PrayTimes.org).
object PrayerTimesCalculator {

    private const val RISE_SET_ANGLE = 0.833
    private const val HOURS_PER_DAY = 24.0
    private const val DEGREES_PER_HOUR = 15.0
    private const val MINUTES_PER_DEGREE_PORTION = 60.0
    private const val J2000 = 2451545.0
    private const val SECONDS_PER_HOUR = 3600.0
    private val KAABA = GeoPoint(latitude = 21.4225, longitude = 39.8262)

    fun compute(
        date: LocalDate,
        location: GeoPoint,
        zone: ZoneId,
        method: PrayerMethod,
        madhab: AsrMadhab = AsrMadhab.STANDARD,
    ): PrayerSchedule {
        val resolved = method.resolve(location)
        val lat = location.latitude
        val lng = location.longitude
        val jd = julianDay(date) - lng / (DEGREES_PER_HOUR * HOURS_PER_DAY)

        // Première estimation, puis une itération (précision < 1 min).
        var t = doubleArrayOf(5.0, 6.0, 12.0, 13.0, 18.0, 18.0)
        repeat(2) {
            val p = t.map { it / HOURS_PER_DAY }
            t = doubleArrayOf(
                sunAngleTime(jd, p[0], lat, resolved.fajrAngle, counterClockwise = true),
                sunAngleTime(jd, p[1], lat, RISE_SET_ANGLE, counterClockwise = true),
                midDay(jd, p[2]),
                asrTime(jd, p[3], lat, madhab.shadowFactor),
                sunAngleTime(jd, p[4], lat, RISE_SET_ANGLE, counterClockwise = false),
                sunAngleTime(jd, p[5], lat, resolved.ishaAngle, counterClockwise = false),
            )
        }
        adjustHighLatitudes(t, resolved)

        val offsetHours = zone.rules.getOffset(date.atStartOfDay(zone).toInstant()).totalSeconds / SECONDS_PER_HOUR
        val times = Prayer.entries.mapIndexedNotNull { index, prayer ->
            val hours = t[index]
            if (hours.isNaN()) return@mapIndexedNotNull null
            val local = hours + offsetHours - lng / DEGREES_PER_HOUR
            val seconds = (local * SECONDS_PER_HOUR).roundToLong()
            prayer to date.atStartOfDay(zone).plusSeconds(seconds)
        }.toMap()
        return PrayerSchedule(date, times)
    }

    /** Prochaine prière (le lever du soleil n'en est pas une) à partir de [now]. */
    fun next(
        now: ZonedDateTime,
        location: GeoPoint,
        method: PrayerMethod,
        madhab: AsrMadhab = AsrMadhab.STANDARD,
    ): NextPrayer? {
        for (dayOffset in 0L..1L) {
            val date = now.toLocalDate().plusDays(dayOffset)
            val schedule = compute(date, location, now.zone, method, madhab)
            Prayer.entries.filter { it != Prayer.SUNRISE }.forEach { prayer ->
                val time = schedule[prayer] ?: return@forEach
                if (time.isAfter(now)) return NextPrayer(prayer, time)
            }
        }
        return null
    }

    /** Direction de la qibla depuis [location], en degrés par rapport au nord géographique. */
    fun qiblaBearing(location: GeoPoint): Double = GeoMath.bearingDegrees(location, KAABA)

    private fun adjustHighLatitudes(t: DoubleArray, method: PrayerMethod) {
        val sunrise = t[1]
        val sunset = t[4]
        if (sunrise.isNaN() || sunset.isNaN()) return
        val night = HOURS_PER_DAY - (sunset - sunrise)
        val fajrPortion = method.fajrAngle / MINUTES_PER_DEGREE_PORTION * night
        val ishaPortion = method.ishaAngle / MINUTES_PER_DEGREE_PORTION * night
        if (t[0].isNaN() || sunrise - t[0] > fajrPortion) t[0] = sunrise - fajrPortion
        if (t[5].isNaN() || t[5] - sunset > ishaPortion) t[5] = sunset + ishaPortion
    }

    // --- Astronomie -----------------------------------------------------------------------------

    private fun julianDay(date: LocalDate): Double {
        var year = date.year
        var month = date.monthValue
        if (month <= 2) {
            year -= 1
            month += 12
        }
        val a = floor(year / 100.0)
        val b = 2 - a + floor(a / 4)
        return floor(365.25 * (year + 4716)) + floor(30.6001 * (month + 1)) + date.dayOfMonth + b - 1524.5
    }

    private data class SunPosition(val declination: Double, val equation: Double)

    private fun sunPosition(jd: Double): SunPosition {
        val d = jd - J2000
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * dSin(g) + 0.020 * dSin(2 * g))
        val e = 23.439 - 0.00000036 * d
        val ra = dAtan2(dCos(e) * dSin(l), dCos(l)) / DEGREES_PER_HOUR
        val eqt = q / DEGREES_PER_HOUR - fixHour(ra)
        val decl = dAsin(dSin(e) * dSin(l))
        return SunPosition(decl, eqt)
    }

    private fun midDay(jd: Double, portion: Double): Double = fixHour(12 - sunPosition(jd + portion).equation)

    private fun sunAngleTime(
        jd: Double,
        portion: Double,
        lat: Double,
        angle: Double,
        counterClockwise: Boolean,
    ): Double {
        val decl = sunPosition(jd + portion).declination
        val noon = midDay(jd, portion)
        val cosine = (-dSin(angle) - dSin(decl) * dSin(lat)) / (dCos(decl) * dCos(lat))
        if (cosine < -1 || cosine > 1) return Double.NaN
        val t = dAcos(cosine) / DEGREES_PER_HOUR
        return noon + if (counterClockwise) -t else t
    }

    private fun asrTime(jd: Double, portion: Double, lat: Double, factor: Int): Double {
        val decl = sunPosition(jd + portion).declination
        val angle = -dAcot(factor + dTan(abs(lat - decl)))
        return sunAngleTime(jd, portion, lat, angle, counterClockwise = false)
    }

    private fun dSin(d: Double) = sin(Math.toRadians(d))
    private fun dCos(d: Double) = cos(Math.toRadians(d))
    private fun dTan(d: Double) = tan(Math.toRadians(d))
    private fun dAsin(x: Double) = Math.toDegrees(asin(x))
    private fun dAcos(x: Double) = Math.toDegrees(acos(x))
    private fun dAtan2(y: Double, x: Double) = Math.toDegrees(atan2(y, x))
    private fun dAcot(x: Double) = Math.toDegrees(atan(1 / x))
    private fun fixAngle(a: Double) = fix(a, 360.0)
    private fun fixHour(a: Double) = fix(a, HOURS_PER_DAY)
    private fun fix(a: Double, b: Double): Double {
        val r = a - b * floor(a / b)
        return if (r < 0) r + b else r
    }
}
