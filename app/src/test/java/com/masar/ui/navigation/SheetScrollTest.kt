// Règle de test Compose v1 : la v2 change l'ordonnancement des coroutines, migration à part.
@file:Suppress("DEPRECATION")

package com.masar.ui.navigation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.masar.navigation.NavigationState
import com.masar.navigation.TestRoutes
import com.masar.ui.theme.MasarTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Menu « … » du guidage en paysage (écran bas) : il doit défiler jusqu'à sa dernière ligne. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "fr-w891dp-h411dp-land-xxhdpi", application = android.app.Application::class)
class SheetScrollTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `more menu scrolls to its last item in landscape`() {
        val noop = {}
        compose.setContent {
            MasarTheme {
                NavigationScreen(
                    speedDisplay = com.masar.data.prefs.SpeedDisplay.ALWAYS,
                    state = NavigationState.Active(
                        destination = com.masar.data.search.Place.of(
                            "Tour Eiffel",
                            "",
                            TestRoutes.points.last(),
                            com.masar.data.search.PlaceKind.POI,
                        ),
                        route = TestRoutes.route,
                        progress = null,
                        speedLimitKmh = null,
                        isOverSpeed = false,
                        isRerouting = false,
                        isMuted = false,
                        options = com.masar.data.routing.RouteOptions(),
                    ),
                    nextPrayer = null,
                    actions = NavigationActions(noop, noop, noop, noop, {}, noop, {}, noop, {}, {}),
                )
            }
        }
        compose.onNodeWithContentDescription("Plus d'options").performClick()
        compose.waitForIdle()
        // Le menu existe en entier (toutes ses lignes), même la dernière, hors de l'écran au départ.
        compose.onNodeWithText("Partager mon heure d'arrivée").assertExists()
        compose.onNodeWithText("Autres itinéraires").performTouchInput { swipeUp() }
        compose.waitForIdle()
        compose.onNodeWithText("Partager mon heure d'arrivée").assertIsDisplayed()
    }
}
