package com.masar.data.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Position GPS via le LocationManager d'Android (pas de dépendance aux services Google : appli plus légère).
 * Le flux s'abonne au GPS quand il est collecté et se désabonne dès qu'il ne l'est plus : pas de fuite,
 * pas de GPS allumé inutilement.
 */
class LocationRepository(context: Context) {

    private val appContext = context.applicationContext
    private val manager = ContextCompat.getSystemService(appContext, LocationManager::class.java)

    fun hasPermission(): Boolean = ContextCompat.checkSelfPermission(
        appContext,
        Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED

    fun updates(intervalMillis: Long = DEFAULT_INTERVAL_MS): Flow<Location> = callbackFlow {
        val locationManager = manager
        if (locationManager == null ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            close()
            return@callbackFlow
        }
        val pacer = GpsPacer(intervalMillis)
        val filter = FixFilter()
        var currentInterval = intervalMillis
        val listener = object : LocationListenerCompat {
            override fun onLocationChanged(location: Location) {
                val timeMs = location.elapsedRealtimeNanos / NANOS_PER_MS
                if (!filter.accept(timeMs, location.accuracy.takeIf { location.hasAccuracy() })) return
                trySend(location)
                // À l'arrêt (feu, bouchon, parking) : position moins fréquente, le GPS consomme moins.
                val wanted = pacer.intervalFor(
                    location.speed.takeIf { location.hasSpeed() },
                    location.elapsedRealtimeNanos / NANOS_PER_MS,
                    batterySaver,
                    burst,
                    carStopped,
                )
                if (wanted != currentInterval) {
                    currentInterval = wanted
                    locationManager.removeUpdates(this)
                    subscribe(locationManager, wanted, this)
                }
            }
        }
        // Première position immédiate : la plus récente connue, tous fournisseurs confondus.
        locationManager.getProviders(true)
            .mapNotNull { runCatching { locationManager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.elapsedRealtimeNanos }
            ?.let { trySend(it) }
        subscribe(locationManager, intervalMillis, listener)
        awaitClose { locationManager.removeUpdates(listener) }
    }

    private fun subscribe(locationManager: LocationManager, interval: Long, listener: LocationListenerCompat) {
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        // Haute précision exigée (GNSS) : sans cela, Android peut se contenter du Wi-Fi ou des antennes (30-100 m).
        val request = LocationRequestCompat.Builder(interval)
            .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
            .setMinUpdateIntervalMillis(interval / 2)
            .setMinUpdateDistanceMeters(0f)
            .build()
        providers(locationManager).forEach { provider ->
            runCatching {
                LocationManagerCompat.requestLocationUpdates(
                    locationManager,
                    provider,
                    request,
                    listener,
                    Looper.getMainLooper(),
                )
            }
        }
    }

    /** La localisation est-elle activée dans les réglages du téléphone ? */
    fun isLocationEnabled(): Boolean = manager?.let { LocationManagerCompat.isLocationEnabled(it) } ?: false

    /**
     * Fournisseur « fused » d'Android (GPS + Wi-Fi + réseau) quand il existe ; sinon GPS et réseau ensemble,
     * pour avoir une position même à l'intérieur ou avant que le GPS ne capte.
     */
    private fun providers(locationManager: LocationManager): List<String> {
        val all = locationManager.allProviders
        val fused = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            locationManager.hasProvider(LocationManager.FUSED_PROVIDER)
        // Le GPS directement (positions brutes à 1 Hz ou plus, vitesse Doppler précise), plus le fournisseur
        // « fused » ou le réseau pour une première position à l'intérieur ; FixFilter écarte les moins précises.
        return listOfNotNull(
            LocationManager.GPS_PROVIDER.takeIf { it in all },
            if (fused) LocationManager.FUSED_PROVIDER else LocationManager.NETWORK_PROVIDER.takeIf { it in all },
        )
    }

    companion object {
        /** Batterie faible (réglé par l'appli) : une position toutes les 2 s au lieu de deux par seconde. */
        @Volatile var batterySaver: Boolean = false

        /** Manœuvre proche en guidage (réglé par le moteur) : positions plus fréquentes, quelques secondes. */
        @Volatile var burst: Boolean = false

        /** Compteur de la voiture à zéro depuis plus de 3 s (Android Auto) : rythme « à l'arrêt » tout de suite. */
        @Volatile var carStopped: Boolean = false

        /** Deux positions par seconde demandées : les puces GNSS récentes les fournissent (sinon 1 Hz). */
        private const val DEFAULT_INTERVAL_MS = 500L
        private const val NANOS_PER_MS = 1_000_000L
    }
}

/**
 * Rythme du GPS : normal en roulant ; espacé après 20 s à l'arrêt ; normal dès que l'on repart.
 * Logique pure, testée unitairement.
 */
class GpsPacer(private val movingIntervalMs: Long) {
    private var stoppedSinceMs: Long? = null

    fun intervalFor(
        speedMps: Float?,
        nowMs: Long,
        saver: Boolean = false,
        burst: Boolean = false,
        carStopped: Boolean = false,
    ): Long {
        val moving = when {
            saver -> maxOf(movingIntervalMs, SAVER_INTERVAL_MS)
            burst -> minOf(movingIntervalMs, BURST_INTERVAL_MS)
            else -> movingIntervalMs
        }
        // La voiture dit elle-même qu'elle est arrêtée : inutile d'attendre 20 s.
        if (carStopped) return maxOf(moving, STOPPED_INTERVAL_MS)
        if (speedMps == null || speedMps >= STOPPED_MPS) {
            stoppedSinceMs = null
            return moving
        }
        val since = stoppedSinceMs ?: nowMs.also { stoppedSinceMs = it }
        return if (nowMs - since >= STOPPED_DELAY_MS) maxOf(moving, STOPPED_INTERVAL_MS) else moving
    }

    private companion object {
        const val STOPPED_MPS = 0.8f
        const val STOPPED_DELAY_MS = 20_000L
        const val STOPPED_INTERVAL_MS = 2_000L
        const val SAVER_INTERVAL_MS = 2_000L
        const val BURST_INTERVAL_MS = 200L
    }
}
