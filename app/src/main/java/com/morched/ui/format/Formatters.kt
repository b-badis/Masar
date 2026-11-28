package com.morched.ui.format

import android.content.Context
import android.text.format.DateFormat
import com.morched.R
import java.text.NumberFormat
import java.util.Date
import kotlin.math.roundToInt

object Formatters {

    private const val KM = 1000.0
    private const val ROUND_KM_FROM = 10_000.0
    private const val SHORT_DISTANCE_ROUNDING = 10
    private const val SECONDS_PER_MINUTE = 60
    private const val MINUTES_PER_HOUR = 60
    private const val MILLIS_PER_SECOND = 1000L

    fun distance(context: Context, meters: Double): String = if (meters >= KM) {
        val format = NumberFormat.getNumberInstance().apply {
            maximumFractionDigits = if (meters >= ROUND_KM_FROM) 0 else 1
        }
        context.getString(R.string.distance_km, format.format(meters / KM))
    } else {
        val rounded = ((meters / SHORT_DISTANCE_ROUNDING).roundToInt() * SHORT_DISTANCE_ROUNDING).coerceAtLeast(0)
        context.getString(R.string.distance_m, rounded)
    }

    fun duration(context: Context, seconds: Double): String {
        val totalMinutes = (seconds / SECONDS_PER_MINUTE).roundToInt().coerceAtLeast(1)
        val hours = totalMinutes / MINUTES_PER_HOUR
        val minutes = totalMinutes % MINUTES_PER_HOUR
        return if (hours > 0) {
            context.getString(R.string.duration_hours_minutes, hours, minutes)
        } else {
            context.getString(R.string.duration_minutes, minutes)
        }
    }

    fun arrivalTime(context: Context, remainingSeconds: Double, nowMillis: Long = System.currentTimeMillis()): String =
        DateFormat.getTimeFormat(context).format(Date(nowMillis + (remainingSeconds * MILLIS_PER_SECOND).toLong()))
}
