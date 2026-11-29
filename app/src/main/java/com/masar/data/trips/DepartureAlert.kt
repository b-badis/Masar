package com.masar.data.trips

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.masar.MainActivity
import com.masar.MasarApplication
import com.masar.R
import com.masar.core.common.Outcome
import com.masar.widget.FavoritesWidget
import java.time.DayOfWeek
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Alerte de départ (jours de semaine) : 15 min avant l'heure de départ habituelle, durée Maison → Travail
 * avec le trafic : « Travail : 34 min, dont 8 min de bouchons. Partez vers 8:00. »
 */
object DepartureAlert {
    private const val REQUEST = 4_301
    private const val NOTIFICATION_ID = 4_302
    private const val CHANNEL = "departure"
    const val LEAD_MINUTES = 15L
    private const val SECONDS_PER_MINUTE = 60

    /** Prochaine alerte : un jour de semaine, [LEAD_MINUTES] avant [departureMinutes] (minutes depuis minuit). */
    fun nextAlert(now: ZonedDateTime, departureMinutes: Int): ZonedDateTime {
        var day = now.toLocalDate()
        while (true) {
            val at = day.atStartOfDay(now.zone).plusMinutes(departureMinutes.toLong() - LEAD_MINUTES)
            if (at.isAfter(now) && day.dayOfWeek != DayOfWeek.SATURDAY && day.dayOfWeek != DayOfWeek.SUNDAY) return at
            day = day.plusDays(1)
        }
    }

    /** Programme (ou annule, avec null) l'alerte de départ. */
    fun schedule(context: Context, departureMinutes: Int?) {
        val alarm = ContextCompat.getSystemService(context, AlarmManager::class.java) ?: return
        alarm.cancel(pending(context))
        if (departureMinutes == null) return
        val at = nextAlert(ZonedDateTime.now(), departureMinutes)
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toInstant().toEpochMilli(), pending(context))
    }

    private fun pending(context: Context) = PendingIntent.getBroadcast(
        context,
        REQUEST,
        Intent(context, DepartureAlertReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    internal fun notify(context: Context, minutes: Int, delayMinutes: Int, departAt: String) {
        val manager = ContextCompat.getSystemService(context, NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.departure_channel),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val open = PendingIntent.getActivity(
            context,
            REQUEST,
            Intent(context, MainActivity::class.java).setAction(FavoritesWidget.ACTION_GO_WORK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = if (delayMinutes > 0) {
            context.getString(R.string.departure_text_traffic, minutes, delayMinutes, departAt)
        } else {
            context.getString(R.string.departure_text, minutes, departAt)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_navigation)
            .setContentTitle(context.getString(R.string.departure_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    internal fun minutes(seconds: Double): Int = (seconds / SECONDS_PER_MINUTE).toInt().coerceAtLeast(1)
}

/** Calcule le trajet Maison → Travail (avec le trafic) puis prévient ; reprogramme le jour suivant. */
class DepartureAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? MasarApplication ?: return
        val result = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(TIMEOUT_MS) { alert(app) }
            } finally {
                result.finish()
            }
        }
    }

    private suspend fun alert(app: MasarApplication) {
        val container = app.container
        container.preferences.load()
        val settings = container.preferences.settings.value
        DepartureAlert.schedule(app, settings.departureAlertMinutes)
        val departure = settings.departureAlertMinutes ?: return
        val home = container.preferences.home.value ?: return
        val work = container.preferences.work.value ?: return
        val route =
            (
                container.routing.routes(
                    home.location,
                    work.location,
                    container.preferences.routeOptions.value,
                    alternatives = 0,
                ) as? Outcome.Success
                )
                ?.value?.firstOrNull() ?: return
        val delay = if (settings.trafficEnabled) {
            val geometry = route.geometry
            container.traffic.along(geometry, geometry.sample(0.0, geometry.lengthMeters, SAMPLE_M))
                .incidents.sumOf { it.incident.delaySeconds ?: 0 }
        } else {
            0
        }
        val departAt = java.time.LocalTime.of(departure / MINUTES_PER_HOUR, departure % MINUTES_PER_HOUR)
            .format(DateTimeFormatter.ofPattern("H:mm"))
        DepartureAlert.notify(
            app,
            DepartureAlert.minutes(route.durationSeconds + delay),
            if (delay > 0) DepartureAlert.minutes(delay.toDouble()) else 0,
            departAt,
        )
    }

    private companion object {
        const val TIMEOUT_MS = 25_000L
        const val SAMPLE_M = 2_000.0
        const val MINUTES_PER_HOUR = 60
    }
}
