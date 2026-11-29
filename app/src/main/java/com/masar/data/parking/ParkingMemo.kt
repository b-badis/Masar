package com.masar.data.parking

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.masar.MainActivity
import com.masar.R
import java.io.File

/** Photo de la place où je me suis garé (étage, numéro de place), gardée sur le téléphone. */
class CarPhotoStore(context: Context) {
    private val appContext = context.applicationContext
    private val dir = File(appContext.filesDir, "car")
    val file: File get() = File(dir, "place.jpg")

    /** Adresse à donner à l'appareil photo (FileProvider : aucune permission de stockage nécessaire). */
    fun captureUri(): Uri {
        dir.mkdirs()
        return FileProvider.getUriForFile(appContext, "${appContext.packageName}.files", file)
    }

    fun exists(): Boolean = file.exists() && file.length() > 0

    fun delete() {
        file.delete()
    }
}

/**
 * Rappel de fin de stationnement : notification 10 minutes avant la fin du ticket (alarme Android, même si
 * l'appli est fermée). Une seule alarme à la fois.
 */
object TicketReminder {
    private const val REQUEST = 4_201
    private const val NOTIFICATION_ID = 4_202
    private const val CHANNEL = "parking"
    private const val WARNING_MS = 10 * 60 * 1_000L
    private const val MS_PER_MINUTE = 60_000L

    fun schedule(context: Context, minutes: Int) {
        val alarm = ContextCompat.getSystemService(context, AlarmManager::class.java) ?: return
        val delay = (minutes * MS_PER_MINUTE - WARNING_MS).coerceAtLeast(MS_PER_MINUTE)
        alarm.setAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + delay,
            pending(context),
        )
    }

    fun cancel(context: Context) {
        ContextCompat.getSystemService(context, AlarmManager::class.java)?.cancel(pending(context))
    }

    private fun pending(context: Context) = PendingIntent.getBroadcast(
        context,
        REQUEST,
        Intent(context, TicketReminderReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    internal fun notify(context: Context) {
        val manager = ContextCompat.getSystemService(context, NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.ticket_channel),
                NotificationManager.IMPORTANCE_HIGH,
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
            Intent(context, MainActivity::class.java).setAction(ACTION_GO_CAR),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_navigation)
            .setContentTitle(context.getString(R.string.ticket_title))
            .setContentText(context.getString(R.string.ticket_text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    const val ACTION_GO_CAR = "com.masar.action.GO_CAR"
}

class TicketReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = TicketReminder.notify(context)
}
