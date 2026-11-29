package com.masar.data.trips

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.masar.MainActivity
import com.masar.MasarApplication
import com.masar.R
import com.masar.widget.FavoritesWidget
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Je monte dans ma voiture (son Bluetooth se connecte) : Masar propose la destination habituelle à cette
 * heure-ci (« Travail ? »), d'après mes trajets. Rien n'est envoyé hors du téléphone.
 */
class CarBluetoothReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BluetoothDevice.ACTION_ACL_CONNECTED) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val device = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        val address = device?.address ?: return
        val app = context.applicationContext as? MasarApplication ?: return
        val result = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(TIMEOUT_MS) { suggest(app, address) }
            } finally {
                result.finish()
            }
        }
    }

    private suspend fun suggest(app: MasarApplication, address: String) {
        val container = app.container
        container.preferences.load()
        if (container.preferences.settings.value.carBluetooth != address) return
        container.trips.load()
        val prefs = container.preferences
        val place = LaunchSuggester.suggest(
            ZonedDateTime.now(),
            container.trips.trips.value,
            prefs.home.value,
            prefs.work.value,
            here = null,
        ) ?: return
        val action = when (place.location) {
            prefs.home.value?.location -> FavoritesWidget.ACTION_GO_HOME
            prefs.work.value?.location -> FavoritesWidget.ACTION_GO_WORK
            else -> null
        }
        notify(app, place.name, action)
    }

    private fun notify(context: Context, destination: String, action: String?) {
        val manager = ContextCompat.getSystemService(context, NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.car_bt_channel),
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
            Intent(context, MainActivity::class.java).setAction(action ?: Intent.ACTION_MAIN),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_navigation)
            .setContentTitle(context.getString(R.string.car_bt_title))
            .setContentText(context.getString(R.string.car_bt_text, destination))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setTimeoutAfter(TIMEOUT_NOTIFICATION_MS)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    private companion object {
        const val CHANNEL = "car_bluetooth"
        const val REQUEST = 4_401
        const val NOTIFICATION_ID = 4_402
        const val TIMEOUT_MS = 15_000L
        const val TIMEOUT_NOTIFICATION_MS = 10 * 60 * 1_000L
    }
}
