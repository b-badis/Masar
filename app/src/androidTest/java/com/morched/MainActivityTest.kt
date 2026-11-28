package com.morched

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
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
        .around(DetectLeaksAfterTestSuccess())
        .around(composeRule)

    @Test
    fun appStartsAndShowsSearchBar() {
        composeRule.onNodeWithTag("search_bar").assertIsDisplayed()
    }

    @Test
    fun appSurvivesRecreation() {
        composeRule.activityRule.scenario.recreate()
        composeRule.onNodeWithTag("search_bar").assertIsDisplayed()
    }
}
