// Règle de test Compose v1 : la v2 change l'ordonnancement des coroutines, migration à part.
@file:Suppress("DEPRECATION")

package com.masar

import android.Manifest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import leakcanary.DetectLeaksAfterTestSuccess
import leakcanary.TestDescriptionHolder
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Lance l'application complète (carte comprise) et vérifie l'absence de fuite après fermeture. */
@RunWith(AndroidJUnit4::class)
class MainActivityTest {

    private val composeRule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(TestDescriptionHolder)
        .around(
            GrantPermissionRule.grant(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ),
        )
        .around(DetectLeaksAfterTestSuccess())
        .around(composeRule)

    /** Premiers pas : passés pour tester l'accueil (ils s'affichent au premier lancement). */
    @org.junit.Before
    fun skipOnboarding() {
        composeRule.waitForIdle()
        val skip = composeRule.onAllNodesWithTag("onboarding_skip").fetchSemanticsNodes()
        if (skip.isNotEmpty()) composeRule.onNodeWithTag("onboarding_skip").performClick()
    }

    @Test
    fun appStartsAndShowsSearchBar() {
        composeRule.onNodeWithTag("search_bar").assertIsDisplayed()
    }

    @Test
    fun myLocationButtonIsAlwaysVisibleAndClickable() {
        composeRule.onNodeWithTag("my_location").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("search_bar").assertIsDisplayed()
    }

    @Test
    fun searchScreenOpensAndClosesWithBack() {
        composeRule.onNodeWithTag("search_bar").performClick()
        composeRule.onNodeWithTag("search_field").assertIsDisplayed()
        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.onNodeWithTag("search_bar").assertIsDisplayed()
    }

    @Test
    fun settingsScreenOpensAndCloses() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        composeRule.onNodeWithTag("open_settings").performClick()
        // Réglages en groupes repliables : ouvrir « Guidage » pour voir la voix.
        composeRule.onNodeWithText(context.getString(R.string.settings_group_guidance)).performScrollTo().performClick()
        composeRule.onNodeWithText(context.getString(R.string.settings_voice)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription(context.getString(R.string.back)).performScrollTo().performClick()
        composeRule.onNodeWithTag("search_bar").assertIsDisplayed()
    }

    @Test
    fun appSurvivesRecreation() {
        composeRule.activityRule.scenario.recreate()
        composeRule.onNodeWithTag("search_bar").assertIsDisplayed()
    }
}
