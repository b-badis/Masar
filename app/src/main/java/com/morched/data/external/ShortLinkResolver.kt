package com.morched.data.external

import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Suit les redirections d'un lien court de carte pour obtenir l'URL complète (avec coordonnées ou adresse). */
class ShortLinkResolver(private val client: OkHttpClient, private val io: CoroutineDispatcher) {

    suspend fun resolve(url: String): ExternalDestination? = try {
        val finalUrl = withContext(io) {
            client.newBuilder().followRedirects(true).followSslRedirects(true).build()
                .newCall(Request.Builder().url(url).head().build())
                .execute()
                .use { it.request.url.toString() }
        }
        ExternalDestinationParser.fromUri(finalUrl)?.takeIf { it !is ExternalDestination.ShortLink }
    } catch (ignored: IOException) {
        null
    } catch (ignored: IllegalArgumentException) {
        null
    }
}
