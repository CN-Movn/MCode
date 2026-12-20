package com.movn.mcode.v1

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.movn.mcode.feature.shell.R as ShellR
import com.yugahashimoto.andcode.MainActivity
import com.yugahashimoto.andcode.R as AppR
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real-activity smoke test for the v1.0 root UI: MainActivity must start directly into the new shell
 * (no legacy AndCodeApp or debug preview route), with all three tabs and the ten More cards present.
 */
@RunWith(AndroidJUnit4::class)
class V1ProductSmokeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun string(id: Int): String = composeRule.activity.getString(id)

    private fun dismissInterruptedRunDialogIfPresent() {
        val nodes = composeRule.onAllNodesWithText("知道了").fetchSemanticsNodes()
        if (nodes.isNotEmpty()) {
            composeRule.onAllNodesWithText("知道了")[0].performClick()
            composeRule.waitForIdle()
        }
    }

    @Test
    fun mainActivityStartsInNewOnboardingOrShellWithThreeTabsAndTenMoreCards() {
        val onboardingTitle = string(AppR.string.v1_onboarding_title)
        val welcomeTitle = string(AppR.string.v1_onboarding_welcome_title)
        val homeSubtitle = string(ShellR.string.v1_home_subtitle)
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodesWithText(onboardingTitle).fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithText(homeSubtitle).fetchSemanticsNodes().isNotEmpty()
        }
        val legacyPreviewNodes =
            composeRule
                .onAllNodesWithText("M1 开发预览", substring = true)
                .fetchSemanticsNodes() +
                composeRule.onAllNodesWithText("后续里程碑", substring = true).fetchSemanticsNodes()
        assert(legacyPreviewNodes.isEmpty()) { "Legacy preview/placeholder text must not be visible in the product UI" }
        if (composeRule.onAllNodesWithText(onboardingTitle).fetchSemanticsNodes().isNotEmpty()) {
            // A fresh install must enter the new onboarding flow, never the legacy UI or bare Home.
            composeRule.onNodeWithText(onboardingTitle).assertIsDisplayed()
            composeRule.onNodeWithText(welcomeTitle).assertIsDisplayed()
            composeRule.onNodeWithText(string(AppR.string.v1_onboarding_welcome_start)).assertIsDisplayed()
            return
        }
        dismissInterruptedRunDialogIfPresent()
        composeRule.onNodeWithText(homeSubtitle).assertIsDisplayed()

        // All three bottom navigation tabs exist.
        composeRule.onNodeWithContentDescription(string(ShellR.string.v1_tab_home)).assertExists()
        composeRule.onNodeWithContentDescription(string(ShellR.string.v1_tab_bots)).assertExists()
        composeRule.onNodeWithContentDescription(string(ShellR.string.v1_tab_more)).assertExists()

        // Bots tab is real: empty state has a create action rather than a preview notice.
        composeRule.onNodeWithContentDescription(string(ShellR.string.v1_tab_bots)).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(string(ShellR.string.v1_bots_title)).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(string(ShellR.string.v1_bots_title)).assertIsDisplayed()

        // More tab exposes all 10 destinations, none marked as coming later.
        composeRule.onNodeWithContentDescription(string(ShellR.string.v1_tab_more)).performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(string(ShellR.string.v1_card_projects)).fetchSemanticsNodes().isNotEmpty()
        }
        val cards =
            listOf(
                ShellR.string.v1_card_projects,
                ShellR.string.v1_card_files,
                ShellR.string.v1_card_subscriptions,
                ShellR.string.v1_card_agents,
                ShellR.string.v1_card_terminal,
                ShellR.string.v1_card_git,
                ShellR.string.v1_card_schedules,
                ShellR.string.v1_card_mcp,
                ShellR.string.v1_card_environment,
                ShellR.string.v1_card_settings,
            )
        cards.forEach { id ->
            composeRule.onNodeWithText(string(id)).assertExists()
        }
        val previewNodes =
            composeRule
                .onAllNodesWithText("M1 开发预览", substring = true)
                .fetchSemanticsNodes() +
                composeRule.onAllNodesWithText("后续里程碑", substring = true).fetchSemanticsNodes()
        assert(previewNodes.isEmpty()) { "Legacy preview/placeholder text must not be visible in the product UI" }
    }
}
