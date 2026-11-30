// Règle de test Compose v1 : la v2 change l'ordonnancement des coroutines, migration à part.
@file:Suppress("DEPRECATION")

package com.masar.launch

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
import com.masar.MainActivity
import com.masar.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Même parcours que le test sur émulateur, sur la JVM : détecté sans dépenser de minutes de CI. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SettingsFlowTest {
    @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun settingsScreenOpensAndCloses() {
        composeRule.waitForIdle()
        if (composeRule.onAllNodesWithTag("onboarding_skip").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithTag("onboarding_skip").performClick()
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        composeRule.onNodeWithTag("open_settings").performClick()
        composeRule.onNodeWithText(context.getString(R.string.settings_group_guidance)).performScrollTo().performClick()
        composeRule.onNodeWithText(context.getString(R.string.settings_voice)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription(context.getString(R.string.back)).performScrollTo().performClick()
        composeRule.onNodeWithTag("search_bar").assertIsDisplayed()
    }
}
