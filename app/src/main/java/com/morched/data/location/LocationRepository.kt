package com.morched.data.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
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
        val provider = bestProvider(locationManager)
        locationManager.getLastKnownLocation(provider)?.let { trySend(it) }
        locationManager.requestLocationUpdates(provider, intervalMillis, 0f, listener, Looper.getMainLooper())
        awaitClose { locationManager.removeUpdates(listener) }
    }

    private fun bestProvider(locationManager: LocationManager): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            locationManager.hasProvider(LocationManager.FUSED_PROVIDER)
        ) {
            LocationManager.FUSED_PROVIDER
        } else {
            LocationManager.GPS_PROVIDER
        }

    private companion object {
        const val DEFAULT_INTERVAL_MS = 1_000L
    }
}
