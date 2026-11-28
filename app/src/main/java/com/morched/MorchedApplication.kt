package com.morched

import android.app.Application
import android.os.StrictMode
import com.morched.core.crash.CrashLog
import org.maplibre.android.MapLibre

class MorchedApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) enableStrictMode()
        CrashLog.install(this)
        MapLibre.getInstance(this)
    }

    private fun enableStrictMode() {
        // Disque lent sur le fil principal : signalé dans les logs.
        // Réseau sur le fil principal : toujours une erreur, l'appli de debug plante volontairement.
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectAll()
                .penaltyLog()
                .penaltyDeathOnNetwork()
                .build(),
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .detectLeakedRegistrationObjects()
                .detectActivityLeaks()
                .penaltyLog()
                .build(),
        )
    }
}
