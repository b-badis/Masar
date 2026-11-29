package com.masar.car

import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.lifecycle.lifecycleScope
import com.masar.AppContainer
import com.masar.R
import com.masar.core.common.Outcome
import com.masar.data.search.Place
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Accueil dans la voiture : Maison, Travail et destinations récentes, un toucher pour partir. */
class CarHomeScreen(carContext: CarContext, private val container: AppContainer) : Screen(carContext) {

    private var loading = false

    override fun onGetTemplate(): Template {
        val prefs = container.preferences
        val places = listOfNotNull(
            prefs.home.value?.let { carContext.getString(R.string.shortcut_home) to it },
            prefs.work.value?.let { carContext.getString(R.string.shortcut_work) to it },
        ) + prefs.history.value.take(RECENT).map { it.name to it }
        val list = ItemList.Builder().apply {
            if (places.isEmpty()) setNoItemsMessage(carContext.getString(R.string.car_no_places))
            places.distinctBy { it.second.location }.forEach { (title, place) ->
                addItem(
                    Row.Builder()
                        .setTitle(title)
                        .apply { if (place.address.isNotBlank() && title != place.address) addText(place.address) }
                        .setOnClickListener { start(place) }
                        .build(),
                )
            }
        }.build()
        return ListTemplate.Builder()
            .setHeader(
                androidx.car.app.model.Header.Builder()
                    .setTitle(carContext.getString(R.string.app_name))
                    .setStartHeaderAction(Action.APP_ICON)
                    .build(),
            )
            .apply { if (loading) setLoading(true) else setSingleList(list) }
            .build()
    }

    /** Calcule l'itinéraire depuis ma position, démarre le guidage et ouvre l'écran de navigation. */
    private fun start(place: Place) {
        loading = true
        invalidate()
        lifecycleScope.launch {
            val here = withTimeoutOrNull(LOCATION_TIMEOUT_MS) { container.location.updates().first() }
            val options = container.preferences.routeOptions.value
            val result = here?.let {
                container.routing.routes(
                    com.masar.core.geo.GeoPoint(it.latitude, it.longitude),
                    place.location,
                    options,
                    null,
                )
            }
            loading = false
            val route = (result as? Outcome.Success)?.value?.firstOrNull()
            if (route == null) {
                CarToast.makeText(carContext, R.string.car_no_route, CarToast.LENGTH_LONG).show()
                invalidate()
                return@launch
            }
            container.navigation.start(place, route, options, muted = !container.preferences.voiceEnabled.value)
            container.startNavigationService()
            screenManager.push(CarNavigationScreen(carContext, container))
            // Coût estimé du trajet (carburant + péage), annoncé sans rien à toucher.
            container.routePlanner.costs(
                listOf(route),
                container.preferences.settings.value,
            ).firstOrNull()?.let { cost ->
                val money = com.masar.ui.format.Formatters.money(carContext, cost.total, cost.currency)
                CarToast.makeText(
                    carContext,
                    carContext.getString(R.string.car_trip_cost, money),
                    CarToast.LENGTH_LONG,
                ).show()
            }
        }
    }

    private companion object {
        const val RECENT = 5
        const val LOCATION_TIMEOUT_MS = 15_000L
    }
}
