@file:Suppress("MaxLineLength")

package com.masar.launch

import android.Manifest
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.masar.MainActivity
import com.masar.MasarApplication
import com.masar.core.geo.GeoPoint
import com.masar.data.search.Place
import com.masar.data.search.PlaceKind
import com.masar.data.trips.ActiveTrip
import com.masar.data.trips.TripRecord
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** L'appli complète démarre (carte native remplacée par une zone vide), à neuf ou mise à jour avec des données. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LaunchTest {

    private val app get() = ApplicationProvider.getApplicationContext<MasarApplication>()

    /**
     * Comme sur un téléphone, les coroutines lancées par le ViewModel démarrent tout de suite (sous Robolectric,
     * elles attendent sinon le prochain tour de boucle et un champ pas encore créé passe inaperçu).
     */
    @Before
    fun immediateMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun resetMain() = Dispatchers.resetMain()

    private fun launchAndIdle() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        repeat(30) { ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS) }
        controller.pause().stop().destroy()
    }

    @Test
    fun `fresh install opens`() = launchAndIdle()

    /** Le ViewModel se construit sans lire un champ pas encore initialisé (plantage de la version 0.1.90). */
    @Test
    fun `view model builds with coroutines starting immediately`() = kotlinx.coroutines.test.runTest {
        // runTest remonte les erreurs des coroutines du ViewModel, qui seraient sinon avalées par le test.
        val viewModel = com.masar.ui.app.MainViewModel(app.container)
        org.junit.Assert.assertNull(viewModel.arrivalParking.value)
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun `updated install with data opens`() {
        shadowOf(
            app,
        ).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        val home = Place.of("Maison", "Montreuil", GeoPoint(48.86, 2.44), PlaceKind.FAVORITE)
        val work = Place.of("Travail", "La Défense", GeoPoint(48.892, 2.238), PlaceKind.FAVORITE)
        runBlocking {
            val c = app.container
            c.preferences.load()
            c.preferences.setHome(home)
            c.preferences.setWork(work)
            c.preferences.addToHistory(Place.of("Gare de Lyon", "Paris", GeoPoint(48.844, 2.374), PlaceKind.HISTORY))
            c.preferences.updateSettings { it.copy(onboardingDone = true) }
            c.trips.replaceAll(
                List(12) {
                    TripRecord(System.currentTimeMillis() - it * 86_400_000L, 1_500, 12_000.0, "Travail", 48.892, 2.238)
                } +
                    TripRecord(1_600_000_000_000, 900, 5_000.0, "Ancien trajet"),
            )
            c.activeTrips.save(ActiveTrip(work, startedEpochMs = System.currentTimeMillis() - 60_000))
        }
        launchAndIdle()
    }
}
