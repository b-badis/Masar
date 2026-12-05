package com.masar.car

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.lifecycleScope
import com.masar.MasarApplication
import com.masar.navigation.NavigationState
import kotlinx.coroutines.launch

/**
 * Android Auto (FEATURES K1) : Masar sur l'écran de la voiture, avec les modèles de navigation officiels.
 * Seuls les vrais hôtes (Android Auto, Android Automotive, signés par Google) peuvent afficher le guidage
 * en version publiée : une autre appli ne peut pas se faire passer pour la voiture et lire le trajet.
 * La version de développement accepte tous les hôtes (émulateur de voiture, outils de test).
 */
class MasarCarAppService : CarAppService() {

    override fun createHostValidator(): HostValidator = if (com.masar.BuildConfig.DEBUG) {
        HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    } else {
        HostValidator.Builder(applicationContext)
            .addAllowedHosts(com.masar.R.array.car_hosts_allowlist)
            .build()
    }

    override fun onCreateSession(): Session = object : Session() {
        private var speedReader: CarSpeedReader? = null

        override fun onCreateScreen(intent: Intent): Screen {
            val container = (carContext.applicationContext as MasarApplication).container
            startCarSpeed(container)
            return if (container.navigation.state.value is NavigationState.Active) {
                CarNavigationScreen(carContext, container)
            } else {
                CarHomeScreen(carContext, container)
            }
        }

        /**
         * Vitesse de la voiture pendant la session ; permission demandée une seule fois. En cas de refus, rien ne
         * change. Le lecteur s'arrête avec la session (pas de fuite).
         */
        private fun startCarSpeed(container: com.masar.AppContainer) {
            val reader = CarSpeedReader(carContext, container.carSpeed)
            speedReader = reader
            lifecycle.addObserver(
                object : androidx.lifecycle.DefaultLifecycleObserver {
                    override fun onDestroy(owner: androidx.lifecycle.LifecycleOwner) {
                        reader.stop()
                        speedReader = null
                    }
                },
            )
            reader.start()
            val settings = container.preferences.settings.value
            if (reader.hasPermission() || CAR_SPEED_ASKED in settings.tipsSeen) return
            lifecycleScope.launch {
                container.preferences.updateSettings { it.copy(tipsSeen = it.tipsSeen + CAR_SPEED_ASKED) }
            }
            runCatching {
                carContext.requestPermissions(CarSpeedReader.PERMISSIONS) { granted, _ ->
                    if (granted.isNotEmpty()) speedReader?.start()
                }
            }
        }
    }

    private companion object {
        const val CAR_SPEED_ASKED = "car_speed_asked"
    }
}
