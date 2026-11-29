package com.masar.data.notes

import com.masar.core.geo.GeoPoint
import com.masar.core.network.execute
import java.io.IOException
import java.util.Locale
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Erreur de carte signalée à OpenStreetMap sous forme de « note » anonyme (API 0.6), que les
 * contributeurs bénévoles corrigent ensuite. Le texte et la position sont publics.
 */
class MapErrorReporter(private val client: OkHttpClient, private val url: String = NOTES_URL) {

    /** Vrai si la note a été créée. */
    suspend fun report(point: GeoPoint, text: String): Boolean {
        val message = text.trim().take(MAX_LENGTH)
        if (message.length < MIN_LENGTH) return false
        val body = FormBody.Builder()
            .add("lat", String.format(Locale.ROOT, "%.6f", point.latitude))
            .add("lon", String.format(Locale.ROOT, "%.6f", point.longitude))
            .add("text", "$message\n\n#Masar")
            .build()
        return try {
            client.execute(Request.Builder().url(url).post(body).build()).isSuccessful
        } catch (ignored: IOException) {
            false
        } catch (ignored: IllegalArgumentException) {
            false
        }
    }

    companion object {
        const val NOTES_URL = "https://api.openstreetmap.org/api/0.6/notes"
        const val MIN_LENGTH = 5
        const val MAX_LENGTH = 1_000
    }
}
