package com.masar.car

import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.car.app.CarContext
import androidx.car.app.hardware.CarHardwareManager
import androidx.car.app.hardware.common.CarValue
import androidx.car.app.hardware.common.OnCarDataAvailableListener
import androidx.car.app.hardware.info.CarInfo
import androidx.car.app.hardware.info.Speed
import androidx.core.content.ContextCompat
import com.masar.navigation.CarSpeed
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Vitesse du compteur de la voiture, lue via Android Auto pendant la session, et transmise au guidage.
 * Sans permission, sans voiture compatible ou valeur indisponible : rien n'est publié, le guidage reste
 * celui d'avant (GPS seul). La vitesse reste sur le téléphone : ni enregistrée ni envoyée.
 */
class CarSpeedReader(private val carContext: CarContext, private val target: MutableStateFlow<CarSpeed?>) {
    private var carInfo: CarInfo? = null

    private val listener = OnCarDataAvailableListener<Speed> { speed ->
        val raw = speed.rawSpeedMetersPerSecond
        val value = raw.value
        target.value = if (raw.status == CarValue.STATUS_SUCCESS && value != null && value >= 0f) {
            CarSpeed(value, SystemClock.elapsedRealtime())
        } else {
            null
        }
    }

    fun hasPermission(): Boolean = PERMISSIONS.any {
        ContextCompat.checkSelfPermission(carContext, it) == PackageManager.PERMISSION_GRANTED
    }

    fun start() {
        if (carInfo != null || !hasPermission()) return
        val info =
            runCatching { carContext.getCarService(CarHardwareManager::class.java).carInfo }.getOrNull() ?: return
        runCatching { info.addSpeedListener(ContextCompat.getMainExecutor(carContext), listener) }
            .onSuccess { carInfo = info }
    }

    fun stop() {
        carInfo?.let { info -> runCatching { info.removeSpeedListener(listener) } }
        carInfo = null
        target.value = null
    }

    companion object {
        /** Android Auto (téléphone projeté), puis Android Automotive. */
        val PERMISSIONS = listOf("com.google.android.gms.permission.CAR_SPEED", "android.car.permission.CAR_SPEED")
    }
}
