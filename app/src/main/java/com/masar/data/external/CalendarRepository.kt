package com.masar.data.external

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Rendez-vous de l'agenda ayant un lieu (FEATURES M4 : Doctolib et autres ajoutent leurs RDV à l'agenda). */
data class Appointment(val title: String, val location: String, val beginMillis: Long)

class CalendarRepository(context: Context, private val io: CoroutineDispatcher) {

    private val appContext = context.applicationContext

    fun hasPermission(): Boolean = ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_CALENDAR) ==
        PackageManager.PERMISSION_GRANTED

    /** Prochain rendez-vous avec un lieu dans les [windowMillis] à venir ; null si aucun ou permission absente. */
    suspend fun nextAppointment(now: Long, windowMillis: Long = DEFAULT_WINDOW_MS): Appointment? {
        if (!hasPermission()) return null
        return withContext(io) {
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
                ContentUris.appendId(it, now)
                ContentUris.appendId(it, now + windowMillis)
            }.build()
            val projection = arrayOf(
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.EVENT_LOCATION,
                CalendarContract.Instances.BEGIN,
            )
            runCatching {
                val cursor = appContext.contentResolver.query(
                    uri,
                    projection,
                    "${CalendarContract.Instances.EVENT_LOCATION} != ''",
                    null,
                    "${CalendarContract.Instances.BEGIN} ASC",
                ) ?: return@runCatching null
                try {
                    var found: Appointment? = null
                    while (found == null && cursor.moveToNext()) {
                        val location = cursor.getString(1)?.trim().orEmpty()
                        val begin = cursor.getLong(2)
                        if (location.isNotEmpty() && begin >= now) {
                            found = Appointment(cursor.getString(0).orEmpty(), location, begin)
                        }
                    }
                    found
                } finally {
                    cursor.close()
                }
            }.getOrNull()
        }
    }

    private companion object {
        const val DEFAULT_WINDOW_MS = 24 * 60 * 60 * 1000L
    }
}
