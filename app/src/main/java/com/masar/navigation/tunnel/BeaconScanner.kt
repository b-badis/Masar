package com.masar.navigation.tunnel

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import android.os.SystemClock
import androidx.core.content.ContextCompat

/**
 * Scan Bluetooth Low Energy des balises de tunnel (Eddystone-UID, dont Waze, et iBeacon).
 * Il ne tourne que pendant une session tunnel : [start] à l'entrée, [stop] à la sortie et à la fin du guidage
 * (sinon le scan continuerait et viderait la batterie).
 */
class BeaconScanner(context: Context) {

    private val appContext = context.applicationContext
    private val adapter = ContextCompat.getSystemService(appContext, BluetoothManager::class.java)?.adapter
    private var callback: ScanCallback? = null

    fun hasPermission(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_SCAN) ==
            PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun isAvailable(): Boolean = adapter?.isEnabled == true && hasPermission()

    @SuppressLint("MissingPermission") // Permission vérifiée par isAvailable() juste avant.
    fun start(onSighting: (BeaconSighting) -> Unit) {
        if (callback != null || !isAvailable()) return
        val scanner = adapter?.bluetoothLeScanner ?: return
        val newCallback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                decode(result)?.let(onSighting)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach { result -> decode(result)?.let(onSighting) }
            }
        }
        val filters = listOf(
            ScanFilter.Builder().setServiceUuid(EDDYSTONE_SERVICE).build(),
            ScanFilter.Builder().setManufacturerData(APPLE_COMPANY_ID, IBEACON_PREFIX, IBEACON_PREFIX_MASK).build(),
        )
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        runCatching { scanner.startScan(filters, settings, newCallback) }
            .onSuccess { callback = newCallback }
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        val current = callback ?: return
        callback = null
        if (hasPermission()) runCatching { adapter?.bluetoothLeScanner?.stopScan(current) }
    }

    private fun decode(result: ScanResult): BeaconSighting? {
        val record = result.scanRecord ?: return null
        val key = BeaconParser.eddystoneUid(record.getServiceData(EDDYSTONE_SERVICE))
            ?: BeaconParser.iBeacon(record.getManufacturerSpecificData(APPLE_COMPANY_ID))
            ?: return null
        return BeaconSighting(key, result.rssi, SystemClock.elapsedRealtime())
    }

    private companion object {
        val EDDYSTONE_SERVICE: ParcelUuid = ParcelUuid.fromString("0000FEAA-0000-1000-8000-00805F9B34FB")
        const val APPLE_COMPANY_ID = 0x004C
        val IBEACON_PREFIX = byteArrayOf(0x02, 0x15)
        val IBEACON_PREFIX_MASK = byteArrayOf(0xFF.toByte(), 0xFF.toByte())
    }
}
