package com.morched.ui.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.morched.R
import com.morched.ui.theme.MorchedTheme
import leakcanary.DetectLeaksAfterTestSuccess
import leakcanary.TestDescriptionHolder
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeOverlayTest {

    private val composeRule = createComposeRule()

    // Le test échoue si une fuite mémoire est détectée après son exécution.
    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(TestDescriptionHolder)
        .around(DetectLeaksAfterTestSuccess())
        .around(composeRule)

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun searchBarAndShortcutsAreDisplayed() {
        composeRule.setContent {
            MorchedTheme { HomeOverlay(onSearchClick = {}, onHomeClick = {}, onWorkClick = {}) }
        }
        composeRule.onNodeWithText(context.getString(R.string.search_hint)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.shortcut_home)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.shortcut_work)).assertIsDisplayed()
    }

    @Test
    fun tappingSearchBarTriggersCallback() {
        var clicked = false
        composeRule.setContent {
            MorchedTheme { HomeOverlay(onSearchClick = { clicked = true }, onHomeClick = {}, onWorkClick = {}) }
        }
        composeRule.onNodeWithTag("search_bar").performClick()
        assertTrue(clicked)
    }
}
