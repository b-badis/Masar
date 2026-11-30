package com.masar.car

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator
import com.masar.MasarApplication
import com.masar.navigation.NavigationState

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
        override fun onCreateScreen(intent: Intent): Screen {
            val container = (carContext.applicationContext as MasarApplication).container
            return if (container.navigation.state.value is NavigationState.Active) {
                CarNavigationScreen(carContext, container)
            } else {
                CarHomeScreen(carContext, container)
            }
        }
    }
}
