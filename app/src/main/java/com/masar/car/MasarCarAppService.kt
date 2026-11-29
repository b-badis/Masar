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
 * Usage personnel : l'appli n'est pas publiée sur le Play Store, d'où l'acceptation de tous les hôtes
 * (Android Auto en mode développeur, « Sources inconnues »).
 */
class MasarCarAppService : CarAppService() {

    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR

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
