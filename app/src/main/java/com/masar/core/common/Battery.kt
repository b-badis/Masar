package com.masar.core.common

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

private const val LOW_PERCENT = 20
private const val PERCENT = 100

/** Batterie faible (20 % ou moins) et pas en charge : mode économie de Masar. */
fun lowBatteryFlow(context: Context): Flow<Boolean> = callbackFlow {
    fun low(intent: Intent?): Boolean {
        intent ?: return false
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        return level >= 0 && scale > 0 && level * PERCENT / scale <= LOW_PERCENT && !charging
    }
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            trySend(low(intent))
        }
    }
    val sticky = ContextCompat.registerReceiver(
        context.applicationContext,
        receiver,
        IntentFilter(Intent.ACTION_BATTERY_CHANGED),
        ContextCompat.RECEIVER_NOT_EXPORTED,
    )
    trySend(low(sticky))
    awaitClose { runCatching { context.applicationContext.unregisterReceiver(receiver) } }
}.distinctUntilChanged()
