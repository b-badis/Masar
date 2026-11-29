package com.masar.core.network

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/** Réponse HTTP lue entièrement (les réponses de nos API sont petites). */
data class HttpResponse(val code: Int, val body: String) {
    val isSuccessful: Boolean get() = code in SUCCESS_RANGE

    private companion object {
        val SUCCESS_RANGE = 200..299
    }
}

object HttpClients {
    private const val TIMEOUT_SECONDS = 10L

    /** Client unique de l'appli : un seul pool de connexions, délais bornés (docs/QUALITE.md §3.1). */
    fun create(userAgent: String): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .callTimeout(TIMEOUT_SECONDS * 2, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", userAgent).build())
        }
        .addInterceptor(RetryOnReset())
        .build()
}

/**
 * Coupure de connexion (changement d'antenne, sortie de tunnel, proxy) : on réessaie deux fois, brièvement,
 * avant de signaler « Pas de connexion ». Les requêtes de l'appli sont toutes sans effet de bord.
 */
class RetryOnReset(private val attempts: Int = 3, private val pauseMs: Long = 400) : okhttp3.Interceptor {
    override fun intercept(chain: okhttp3.Interceptor.Chain): Response {
        var last: IOException? = null
        repeat(attempts) { attempt ->
            if (chain.call().isCanceled()) throw last ?: IOException("Canceled")
            try {
                return chain.proceed(chain.request())
            } catch (e: java.io.InterruptedIOException) {
                throw e // délai dépassé : inutile d'insister
            } catch (e: IOException) {
                last = e
                if (attempt < attempts - 1) Thread.sleep(pauseMs * (attempt + 1))
            }
        }
        throw last ?: IOException("Échec réseau")
    }
}

/** Exécute la requête sans bloquer de fil ; annulée proprement si la coroutine est annulée. */
suspend fun OkHttpClient.execute(request: Request): HttpResponse = suspendCancellableCoroutine { continuation ->
    val call = newCall(request)
    continuation.invokeOnCancellation { call.cancel() }
    call.enqueue(
        object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                val result = runCatching { response.use { HttpResponse(it.code, it.body?.string().orEmpty()) } }
                result.fold(
                    onSuccess = { if (continuation.isActive) continuation.resume(it) },
                    onFailure = { if (continuation.isActive) continuation.resumeWithException(it) },
                )
            }
        },
    )
}
