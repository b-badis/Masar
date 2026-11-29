package com.masar.data.parking

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

/** Applis de paiement du stationnement en voirie en France (les plus répandues dans les villes). */
enum class ParkingPayApp(val label: String, val packageName: String) {
    PAYBYPHONE("PayByPhone", "com.paybyphone"),
    EASYPARK("EasyPark", "net.easypark.android"),
    ;

    /** Ouvre l'appli si elle est installée, sinon sa page du Play Store. */
    fun open(context: Context) {
        val launch = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: Intent(Intent.ACTION_VIEW, "market://details?id=$packageName".toUri())
        try {
            context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (ignored: ActivityNotFoundException) {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=$packageName".toUri())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
}
