package com.masar.ui.navigation

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.masar.navigation.NavigationState

/**
 * Bluetooth pour les balises des tunnels : quand le trajet passe par un tunnel, on demande la permission
 * puis l'activation du Bluetooth (fenêtre système), une fois par trajet. Si l'utilisateur refuse, un bandeau
 * discret reste proposé pendant le guidage. Retourne l'action « Activer », ou null si rien n'est nécessaire.
 */
@Composable
fun rememberTunnelBluetooth(state: NavigationState, enabled: Boolean): (() -> Unit)? {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val enableLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        refresh++
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refresh++
        if (hasPermissions(context) && !isAdapterOn(context)) launchEnable(enableLauncher::launch)
    }
    // Bluetooth allumé ou éteint depuis les réglages rapides : le bandeau se met à jour tout seul.
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                refresh++
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }

    val active = state as? NavigationState.Active
    val hasTunnels = enabled && active?.route?.tunnels?.isNotEmpty() == true
    val supported = remember(context) { adapter(context) != null }
    val ready = remember(refresh, hasTunnels) { hasPermissions(context) && isAdapterOn(context) }
    if (!hasTunnels || !supported || ready) return null

    val request: () -> Unit = {
        if (!hasPermissions(context)) {
            permissionLauncher.launch(bluetoothPermissions().toTypedArray())
        } else {
            launchEnable(enableLauncher::launch)
        }
    }
    // Demande automatique une seule fois par trajet (clé : destination et longueur de l'itinéraire).
    val tripKey = active?.let { "${it.destination.point}-${it.route.distanceMeters}" }
    var askedFor by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(tripKey) {
        if (tripKey != null && askedFor != tripKey) {
            askedFor = tripKey
            request()
        }
    }
    return request
}

private fun adapter(context: Context): BluetoothAdapter? =
    ContextCompat.getSystemService(context, BluetoothManager::class.java)?.adapter

private fun isAdapterOn(context: Context): Boolean = runCatching {
    adapter(context)?.isEnabled == true
}.getOrDefault(false)

private fun bluetoothPermissions(): List<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
} else {
    emptyList()
}

private fun hasPermissions(context: Context): Boolean = bluetoothPermissions().all {
    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
}

private fun launchEnable(launch: (Intent) -> Unit) {
    runCatching { launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
}
