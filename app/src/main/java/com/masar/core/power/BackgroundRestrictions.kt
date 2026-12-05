package com.masar.core.power

import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/**
 * Le téléphone risque-t-il de couper le guidage en arrière-plan ? Samsung, Xiaomi, Huawei… mettent les applis
 * en veille ou les ferment écran éteint quand la batterie est « optimisée » : plus de voix, plus de position.
 */
object BackgroundRestrictions {

    /** Fabricants connus pour fermer les applis en arrière-plan malgré le service de premier plan. */
    private val AGGRESSIVE = setOf(
        "samsung", "xiaomi", "redmi", "poco", "huawei", "honor", "oppo", "vivo", "oneplus", "realme",
    )

    fun isRestricted(context: Context): Boolean {
        val app = context.applicationContext
        val activity = app.getSystemService(ActivityManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && activity?.isBackgroundRestricted == true) return true
        val power = app.getSystemService(PowerManager::class.java) ?: return false
        return isAggressive(Build.MANUFACTURER) && !power.isIgnoringBatteryOptimizations(app.packageName)
    }

    fun isAggressive(manufacturer: String?): Boolean = manufacturer?.lowercase()?.trim() in AGGRESSIVE

    /** Page de l'appli dans les réglages d'Android, où se trouve « Batterie › Non restreinte ». */
    fun openSettings(context: Context) {
        val uri = Uri.fromParts("package", context.packageName, null)
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
