package com.masar.navigation

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.masar.MainActivity
import com.masar.MasarApplication
import com.masar.R
import com.masar.ui.format.Formatters
import kotlinx.coroutines.launch

/**
 * Service de premier plan pendant le guidage (docs/FEATURES.md, C6) : notification avec la prochaine
 * manœuvre et un bouton « Arrêter ». Il s'arrête de lui-même dès que le guidage se termine.
 */
class NavigationService : LifecycleService() {

    private val engine by lazy { (application as MasarApplication).container.navigation }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) {
            engine.stop()
            stopSelf()
            return START_NOT_STICKY
        }
        createChannel()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(Guidance(getString(R.string.navigation_notification_starting), null, null)),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0,
        )
        lifecycleScope.launch {
            engine.state.collect { state ->
                when (state) {
                    NavigationState.Idle, is NavigationState.Arrived -> {
                        com.masar.widget.FavoritesWidget.setTrip(this@NavigationService, null)
                        stopSelf()
                    }
                    is NavigationState.Active -> {
                        describe(state).let { if (it != lastShown) notify(it) }
                        com.masar.widget.FavoritesWidget.setTrip(this@NavigationService, widgetText(state))
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    /** Contenu de la notification : « 180 m · Tournez à droite », la rue et l'heure d'arrivée, la flèche. */
    private data class Guidance(
        val title: String,
        val text: String?,
        val maneuver: com.masar.data.routing.ManeuverType?,
    )

    private var lastShown: Guidance? = null

    private fun describe(state: NavigationState.Active): Guidance {
        val progress = state.progress
            ?: return Guidance(getString(R.string.navigation_notification_starting), null, null)
        val maneuver = state.route.maneuvers.getOrNull(progress.nextManeuverIndex)
        val distance = Formatters.distance(this, progress.distanceToNextManeuverMeters)
        val arrival = java.time.LocalTime.now().plusSeconds(
            (progress.remainingSeconds + state.trafficDelaySeconds).toLong(),
        )
            .format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT))
        val title = listOfNotNull(distance, maneuver?.instruction?.takeIf { it.isNotBlank() }).joinToString(" · ")
        val text = listOfNotNull(
            maneuver?.streetName,
            getString(R.string.navigation_notification_arrival, arrival),
        ).joinToString(" · ")
        return Guidance(title, text, maneuver?.type)
    }

    /** « Travail · arrivée 18:42 » pour le widget. */
    private fun widgetText(state: NavigationState.Active): String {
        val remaining = (state.progress?.remainingSeconds ?: state.route.durationSeconds) + state.trafficDelaySeconds
        return getString(R.string.widget_trip, state.destination.name, Formatters.arrivalTime(this, remaining))
    }

    private fun notify(guidance: Guidance) {
        lastShown = guidance
        ContextCompat.getSystemService(this, NotificationManager::class.java)
            ?.notify(NOTIFICATION_ID, buildNotification(guidance))
    }

    private fun buildNotification(guidance: Guidance): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, NavigationService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_navigation)
            .setContentTitle(guidance.title)
            .setContentText(guidance.text ?: getString(R.string.app_name))
            .setLargeIcon(
                ManeuverDrawables.bitmap(
                    this,
                    ManeuverDrawables.of(guidance.maneuver),
                    (LARGE_ICON_DP * resources.displayMetrics.density).toInt(),
                    ARROW_COLOR,
                ),
            )
            // Écran verrouillé : la prochaine manœuvre est visible sans déverrouiller (rien de personnel).
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .addAction(0, getString(R.string.navigation_stop), stop)
            .build()
    }

    private fun createChannel() {
        val manager = ContextCompat.getSystemService(this, NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.navigation_channel), NotificationManager.IMPORTANCE_LOW),
        )
    }

    companion object {
        private const val CHANNEL_ID = "navigation"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_STOP = "com.masar.action.STOP_NAVIGATION"
        private const val LARGE_ICON_DP = 48
        private const val ARROW_COLOR = 0xFF0B6E73.toInt()

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, NavigationService::class.java))
        }
    }
}
