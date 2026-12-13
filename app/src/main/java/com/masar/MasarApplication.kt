package com.masar

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.os.StrictMode
import com.masar.core.crash.CrashLog
import com.masar.core.locale.AppLocale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre

@Suppress("LateinitUsage") // Initialisé dans onCreate, avant tout accès.
class MasarApplication : Application() {

    lateinit var container: AppContainer
        private set

    /** Portée liée à la vie de l'application (et non GlobalScope) pour les tâches de démarrage. */
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLocale.wrap(base))
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        AppLocale.reapplyDefault()
    }

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) enableStrictMode()
        CrashLog.install(this)
        com.masar.core.crash.DiagnosticLog.install(this)
        if (!NativeMap.unavailable) MapLibre.getInstance(this)
        container = AppContainer(this)
        applicationScope.launch(Dispatchers.IO) { CrashLog.recordExitReasons(this@MasarApplication) }
        applicationScope.launch {
            container.preferences.load()
            com.masar.data.trips.DepartureAlert.schedule(
                this@MasarApplication,
                container.preferences.settings.value.departureAlertMinutes,
            )
            container.notes.load()
            container.beacons.load()
            container.mosqueTimes.load()
            container.trips.load()
            container.tripQuality.load()
            container.usualParkings.load()
            container.basemaps.load()
            container.offlinePacks.load()
            // Données hors ligne déjà installées : mises à jour d'elles-mêmes quand une version plus récente
            // est publiée (quelques Mo ; les cartes, plus lourdes, restent à mettre à jour à la main).
            container.offlinePacks.updateInstalled()
        }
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

/** Carte native indisponible : tests sur la JVM (Robolectric), où le code natif de MapLibre ne se charge pas. */
internal object NativeMap {
    val unavailable: Boolean = android.os.Build.FINGERPRINT == "robolectric"
}
