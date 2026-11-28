package com.masar.data.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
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
        val listener = LocationListener { location -> trySend(location) }
        // Première position immédiate : la plus récente connue, tous fournisseurs confondus.
        locationManager.getProviders(true)
            .mapNotNull { runCatching { locationManager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.elapsedRealtimeNanos }
            ?.let { trySend(it) }
        providers(locationManager).forEach { provider ->
            runCatching {
                locationManager.requestLocationUpdates(provider, intervalMillis, 0f, listener, Looper.getMainLooper())
            }
        }
        awaitClose { locationManager.removeUpdates(listener) }
    }

    /** La localisation est-elle activée dans les réglages du téléphone ? */
    fun isLocationEnabled(): Boolean = manager?.let { LocationManagerCompat.isLocationEnabled(it) } ?: false

    /**
     * Fournisseur « fused » d'Android (GPS + Wi-Fi + réseau) quand il existe ; sinon GPS et réseau ensemble,
     * pour avoir une position même à l'intérieur ou avant que le GPS ne capte.
     */
    private fun providers(locationManager: LocationManager): List<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            locationManager.hasProvider(LocationManager.FUSED_PROVIDER)
        ) {
            listOf(LocationManager.FUSED_PROVIDER)
        } else {
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                .filter { locationManager.allProviders.contains(it) }
        }

    private companion object {
        const val DEFAULT_INTERVAL_MS = 1_000L
    }
}
