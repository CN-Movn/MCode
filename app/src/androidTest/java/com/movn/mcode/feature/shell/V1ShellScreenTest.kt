package com.movn.mcode.feature.shell

import com.yugahashimoto.andcode.R
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.movn.mcode.core.designsystem.theme.MCodeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented Compose tests for the MCode UI 2.0 M1 shell preview ([V1ShellScreen]).
 *
 * All callbacks are recorded in memory via [RecordingActions] so the tests exercise only the
 * stateless shell UI and never touch app storage, runtimes or network state. Labels are resolved
 * from the module resources at runtime so the tests pass under any device locale.
 */
@RunWith(AndroidJUnit4::class)
class V1ShellScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun string(@StringRes resId: Int, vararg args: Any): String =
        if (args.isEmpty()) {
            composeRule.activity.getString(resId)
        } else {
            composeRule.activity.getString(resId, *args)
        }

    private fun setShellContent(
        state: () -> V1ShellState,
        actions: V1ShellActions,
        darkTheme: Boolean = false,
        homeChatContent: (@Composable (Dp) -> Unit)? = null,
        botsChatContent: (@Composable (Dp) -> Unit)? = null,
    ) {
        composeRule.setContent {
            MCodeTheme(darkTheme = darkTheme) {
                var selectedTab by remember { mutableStateOf(V1ShellTab.HOME) }
                V1ShellScreen(
                    state = state(),
                    actions = actions,
                    selectedTab = selectedTab,
                    onSelectTab = { selectedTab = it },
                    homeChatContent = homeChatContent,
                    botsChatContent = botsChatContent,
                )
            }
        }
    }

    @Test
    fun homeDisplaysInitialContent() {
        val actions = RecordingActions()
        setShellContent({ baseState() }, actions.shellActions)

        composeRule.onNodeWithContentDescription(string(R.string.v1_tab_home)).assertExists()
        composeRule.onNodeWithContentDescription(string(R.string.v1_tab_bots)).assertExists()
        composeRule.onNodeWithContentDescription(string(R.string.v1_tab_more)).assertExists()

        composeRule.onNodeWithText(string(R.string.v1_home_subtitle)).assertExists()
        composeRule.onNodeWithText(string(R.string.v1_home_composer_placeholder)).assertExists()
        composeRule.onNodeWithContentDescription(string(R.string.v1_home_send)).assertDoesNotExist()
    }

    @Test
    fun homeEmptyAndBlankInputCannotSend() {
        val actions = RecordingActions()
        setShellContent({ baseState() }, actions.shellActions)

        val sendLabel = string(R.string.v1_home_send)
        composeRule.onNodeWithContentDescription(sendLabel).assertDoesNotExist()

        composeRule.onNode(hasSetTextAction()).performTextInput("   ")
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(sendLabel).assertDoesNotExist()

        composeRule.runOnIdle {
            assertTrue("No prompt should be sendable when the composer is empty or blank", actions.sentPrompts.isEmpty())
        }
    }

    @Test
    fun homeTypedPromptSendsTrimmedTextAndClearsInput() {
        val actions = RecordingActions()
        setShellContent({ baseState() }, actions.shellActions)

        val placeholder = string(R.string.v1_home_composer_placeholder)
        val sendLabel = string(R.string.v1_home_send)
        composeRule.onNode(hasSetTextAction()).performTextInput("  fix login bug  ")
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription(sendLabel).assertExists()
        composeRule.onNodeWithContentDescription(sendLabel).performClick()
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(listOf("fix login bug"), actions.sentPrompts)
        }
        // Placeholder returns only when the composer state is empty again.
        composeRule.onNodeWithText(placeholder).assertExists()
        composeRule.onNodeWithContentDescription(sendLabel).assertDoesNotExist()
    }

    @Test
    fun homeNewChatResetsComposerAndStaysOnHomeOverview() {
        val actions = RecordingActions()
        setShellContent({ baseState() }, actions.shellActions)

        val placeholder = string(R.string.v1_home_composer_placeholder)
        composeRule.onNode(hasSetTextAction()).performTextInput("draft before new chat")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("draft before new chat").assertExists()

        composeRule.onNodeWithContentDescription(string(R.string.v1_new_chat)).performClick()
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(1, actions.newChatCalls.size)
        }
        composeRule.onNodeWithText(string(R.string.v1_home_subtitle)).assertExists()
        composeRule.onNodeWithText(placeholder).assertExists()
        composeRule.onNodeWithText("draft before new chat").assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.v1_home_send)).assertDoesNotExist()
    }

    @Test
    fun homeOverviewResetRequestClearsComposerDraft() {
        val actions = RecordingActions()
        val resetRequest = mutableIntStateOf(0)
        composeRule.setContent {
            MCodeTheme {
                V1ShellScreen(
                    state = baseState(),
                    actions = actions.shellActions,
                    homeOverviewResetRequest = resetRequest.intValue,
                )
            }
        }

        composeRule.onNode(hasSetTextAction()).performTextInput("draft from old chat")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("draft from old chat").assertExists()

        composeRule.runOnIdle { resetRequest.intValue += 1 }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("draft from old chat").assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.v1_home_composer_placeholder)).assertExists()
    }

    @Test
    fun drawerShowsChatsWithoutNavigationDestinationsAndHandlesActions() {
        val actions = RecordingActions()
        setShellContent({ baseState(recentChats = testChats()) }, actions.shellActions)

        val menuLabel = string(R.string.v1_menu)
        val chatsHeader = string(R.string.v1_drawer_chats)
        composeRule.onNodeWithContentDescription(menuLabel).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(string(R.string.v1_app_name)).assertExists()
        composeRule.onNodeWithText(chatsHeader).assertExists()
        composeRule.onNodeWithText(string(R.string.v1_card_projects)).assertExists()
        composeRule.onNodeWithContentDescription(string(R.string.v1_add_project)).assertExists()
        composeRule.onNodeWithText(string(R.string.v1_drawer_recent)).assertExists()
        composeRule.onNodeWithText(string(R.string.v1_tab_home)).assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.v1_tab_bots)).assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.v1_tab_more)).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(string(R.string.v1_drawer_open_search)).assertExists()
        composeRule.onNodeWithContentDescription(string(R.string.v1_drawer_open_settings)).assertExists()
        composeRule.onNodeWithText("Fix login crash").assertExists()
        composeRule.onNodeWithText("Pinned release plan").assertExists()

        composeRule.onNodeWithText("Fix login crash").performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals(listOf("chat-1"), actions.openedChats.map { it.id })
        }
        composeRule.onNodeWithText(chatsHeader).assertDoesNotExist()

        composeRule.onNodeWithContentDescription(menuLabel).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(chatsHeader).assertExists()
        composeRule.onNodeWithText(string(R.string.v1_drawer_new)).performClick()
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(1, actions.newChatCalls.size)
        }
        composeRule.onNodeWithText(chatsHeader).assertDoesNotExist()
    }

    @Test
    fun drawerDismissesViaScrimWithoutTabDestinations() {
        val actions = RecordingActions()
        setShellContent({ baseState(recentChats = testChats()) }, actions.shellActions)

        val menuLabel = string(R.string.v1_menu)
        val chatsHeader = string(R.string.v1_drawer_chats)
        val moreSearch = string(R.string.v1_more_search)

        composeRule.onNodeWithContentDescription(menuLabel).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(chatsHeader).assertExists()
        composeRule.onNodeWithText(string(R.string.v1_tab_home)).assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.v1_tab_bots)).assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.v1_tab_more)).assertDoesNotExist()

        // The sidebar is at most 86% of the root width, so the right edge always lands on the scrim.
        composeRule.onRoot().performTouchInput {
            click(Offset(width * 0.96f, height / 2f))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(chatsHeader).assertDoesNotExist()
        composeRule.onNodeWithText(moreSearch).assertDoesNotExist()
    }

    @Test
    fun botsTabShowsEmptyStateAndCreateBotAction() {
        val actions = RecordingActions(withCreateBot = true, withCreateGroup = true)
        setShellContent({ baseState() }, actions.shellActions)
        composeRule.onNodeWithContentDescription(string(R.string.v1_tab_bots)).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(string(R.string.v1_bots_title)).assertExists()
        composeRule.onNodeWithText(string(R.string.v1_bots_empty_title_plus)).assertExists()
        composeRule.onNodeWithText(string(R.string.v1_bots_empty_body_plus)).assertExists()
        composeRule.onNodeWithContentDescription(string(R.string.v1_bots_add_cd)).assertExists()
        composeRule.onNodeWithText(string(R.string.v1_bots_new)).assertDoesNotExist()

        composeRule.onNodeWithContentDescription(string(R.string.v1_bots_add_cd)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(string(R.string.v1_bots_menu_create_bot)).assertExists()
        composeRule.onNodeWithText(string(R.string.v1_bots_menu_create_group)).assertExists()
        composeRule.onNodeWithText(string(R.string.v1_bots_menu_create_bot)).performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals(1, actions.createBotCalls)
        }

        composeRule.onNodeWithContentDescription(string(R.string.v1_bots_add_cd)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(string(R.string.v1_bots_menu_create_group)).performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals(1, actions.createGroupCalls)
        }
    }

    @Test
    fun botsTabShowsListAndHandlesBotClicks() {
        val actions = RecordingActions()
        val bots =
            listOf(
                V1BotSummary(
                    id = "docs-bot",
                    name = "Docs Reviewer",
                    subtitle = "Reviews documentation",
                    avatarIconKey = "book",
                    avatarColorKey = "teal",
                ),
                V1BotSummary(
                    id = "reviewer-bot",
                    name = "Code Reviewer",
                    subtitle = "Reviews pull requests",
                    avatarIconKey = "shield",
                    avatarColorKey = "purple",
                    pinned = true,
                ),
            )
        setShellContent({ baseState(bots = bots) }, actions.shellActions)
        composeRule.onNodeWithContentDescription(string(R.string.v1_tab_bots)).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(string(R.string.v1_bots_title)).assertExists()
        composeRule.onNodeWithText(string(R.string.v1_bots_count, 2)).assertExists()
        composeRule.onNodeWithText("Code Reviewer").assertExists()
        composeRule.onNodeWithText("Docs Reviewer").assertExists()
        composeRule.onNodeWithContentDescription(string(R.string.v1_drawer_pinned)).assertExists()

        val pinnedTop =
            composeRule.onNodeWithText("Code Reviewer").fetchSemanticsNode().boundsInRoot.top
        val unpinnedTop =
            composeRule.onNodeWithText("Docs Reviewer").fetchSemanticsNode().boundsInRoot.top
        assertTrue("Pinned bot should be listed before unpinned bots", pinnedTop < unpinnedTop)

        composeRule.onNodeWithText("Docs Reviewer").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Code Reviewer").performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals(listOf("docs-bot", "reviewer-bot"), actions.openedBots)
        }

        composeRule.onAllNodesWithContentDescription(string(R.string.v1_settings)).onFirst().performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals(listOf("reviewer-bot"), actions.openedBotSettings)
        }
    }

    @Test
    fun moreTabShowsAllEightCardsWithoutScrolling() {
        val actions = RecordingActions()
        setShellContent({ baseState() }, actions.shellActions)
        composeRule.onNodeWithContentDescription(string(R.string.v1_tab_more)).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(string(R.string.v1_more_search)).assertExists()
        assertEquals(8, V1MoreDestination.entries.size)
        val rootBounds = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        val cardBounds =
            V1MoreDestination.entries.map { destination ->
                val bounds = composeRule.onNodeWithText(string(destination.titleRes)).fetchSemanticsNode().boundsInRoot
                assertTrue(
                    "${destination.name} should be fully visible on screen without scrolling",
                    bounds.top >= rootBounds.top && bounds.bottom <= rootBounds.bottom &&
                        bounds.left >= rootBounds.left && bounds.right <= rootBounds.right,
                )
                bounds
            }
        // 2 columns x 4 rows: the four rows are spread across the screen with equal row pitch.
        val rowTops = cardBounds.map { it.top }.distinct()
        assertEquals(4, rowTops.size)
        val rowPitch = rowTops.zipWithNext { a, b -> b - a }
        assertTrue("Rows should have uniform height", rowPitch.max() - rowPitch.min() < 2f)
    }

    @Test
    fun moreTabCardClicksRespectEnabledState() {
        val actions = RecordingActions()
        val cards =
            V1MoreDestination.entries.map { destination ->
                V1MoreCardState(
                    destination = destination,
                    enabled = destination != V1MoreDestination.FILES,
                )
            }
        setShellContent({ baseState(moreCards = cards) }, actions.shellActions)
        composeRule.onNodeWithContentDescription(string(R.string.v1_tab_more)).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(string(V1MoreDestination.PROJECTS.titleRes)).performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals(listOf(V1MoreDestination.PROJECTS), actions.openedDestinations)
        }

        composeRule.onNodeWithText(string(V1MoreDestination.FILES.titleRes)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(string(R.string.v1_more_coming_later)).assertExists()
        composeRule.runOnIdle {
            assertEquals(listOf(V1MoreDestination.PROJECTS), actions.openedDestinations)
        }

        composeRule.onNodeWithContentDescription(string(R.string.v1_settings)).performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals(1, actions.openSettingsCalls)
        }
    }

    @Test
    fun moreTabLongPressTogglesPinAndPinnedCardMovesFirst() {
        val actions = RecordingActions()
        val shellState = mutableStateOf(baseState())
        setShellContent({ shellState.value }, actions.shellActions)
        composeRule.onNodeWithContentDescription(string(R.string.v1_tab_more)).performClick()
        composeRule.waitForIdle()

        val projectsTitle = string(V1MoreDestination.PROJECTS.titleRes)
        composeRule.onNodeWithText(projectsTitle).performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals(listOf(V1MoreDestination.PROJECTS), actions.toggledPins)
        }

        // Hosts normally update V1ShellState from a ViewModel; mirror that here with snapshot state.
        composeRule.runOnIdle {
            shellState.value =
                shellState.value.copy(
                    moreCards =
                        shellState.value.moreCards.map { card ->
                            if (card.destination == V1MoreDestination.MCP) {
                                card.copy(pinned = true)
                            } else {
                                card
                            }
                        },
                )
        }
        composeRule.waitForIdle()

        val pinnedLabel = string(R.string.v1_more_pinned)
        composeRule.onNodeWithContentDescription(pinnedLabel).assertExists()

        val mcpBounds =
            composeRule.onNodeWithText(string(V1MoreDestination.MCP.titleRes)).fetchSemanticsNode().boundsInRoot
        val projectsBounds =
            composeRule.onNodeWithText(projectsTitle).fetchSemanticsNode().boundsInRoot
        val filesBounds =
            composeRule.onNodeWithText(string(V1MoreDestination.FILES.titleRes)).fetchSemanticsNode().boundsInRoot
        assertTrue("Pinned card should be placed above unpinned cards", mcpBounds.top < filesBounds.top)
        assertTrue("Pinned card should occupy the first column", mcpBounds.left < projectsBounds.left)
    }

    @Test
    fun searchCapsuleOpensSearchAndResultsInvokeCallbacksAndClose() {
        val actions = RecordingActions()
        val state =
            baseState(
                recentChats = testChats(),
                bots =
                    listOf(
                        V1BotSummary(
                            id = "bot-review",
                            name = "Docs Reviewer",
                            subtitle = "Reviews documentation",
                            avatarIconKey = "book",
                            avatarColorKey = "teal",
                        ),
                    ),
            )
        setShellContent({ state }, actions.shellActions)
        composeRule.onNodeWithContentDescription(string(R.string.v1_tab_more)).performClick()
        composeRule.waitForIdle()

        val searchCapsule = string(R.string.v1_more_search)
        val searchHint = string(R.string.v1_search_hint)

        composeRule.onNodeWithText(searchCapsule).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(searchHint).assertExists()
        composeRule.onNodeWithText(string(R.string.v1_search_empty_title)).assertExists()
        composeRule.onNodeWithText(string(R.string.v1_search_empty_body)).assertExists()

        // Recent chat result.
        composeRule.onNode(hasSetTextAction()).performTextInput("Fix login")
        composeRule.waitForIdle()
        composeRule.onNodeWithText(string(R.string.v1_search_section_chats)).assertExists()
        composeRule.onNodeWithText("Fix login crash").performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals(listOf("chat-1"), actions.openedChats.map { it.id })
        }
        composeRule.onNodeWithText(searchHint).assertDoesNotExist()
        composeRule.onNodeWithText(searchCapsule).assertExists()

        // Tool result. Query is a prefix so the search field text does not collide with the result title.
        composeRule.onNodeWithText(searchCapsule).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(searchHint).assertExists()
        composeRule.onNode(hasSetTextAction()).performTextInput("MCP")
        composeRule.waitForIdle()
        composeRule.onNodeWithText(string(R.string.v1_search_section_tools)).assertExists()
        composeRule.onNodeWithText(string(V1MoreDestination.MCP.titleRes)).performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals(listOf(V1MoreDestination.MCP), actions.openedDestinations)
        }
        composeRule.onNodeWithText(searchHint).assertDoesNotExist()

        // Bot result.
        composeRule.onNodeWithText(searchCapsule).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(searchHint).assertExists()
        composeRule.onNode(hasSetTextAction()).performTextInput("Docs")
        composeRule.waitForIdle()
        composeRule.onNodeWithText(string(R.string.v1_search_section_bots)).assertExists()
        composeRule.onNodeWithText("Docs Reviewer").performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals(listOf("bot-review"), actions.openedBots)
        }
        composeRule.onNodeWithText(searchHint).assertDoesNotExist()
        composeRule.onNodeWithText(searchCapsule).assertExists()
    }

    @Test
    fun searchShowsNoResultsAndBackClosesOverlay() {
        val actions = RecordingActions()
        setShellContent({ baseState(recentChats = testChats()) }, actions.shellActions)
        composeRule.onNodeWithContentDescription(string(R.string.v1_tab_more)).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(string(R.string.v1_more_search)).performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasSetTextAction()).performTextInput("zzz-no-such-result")
        composeRule.waitForIdle()

        composeRule.onNodeWithText(string(R.string.v1_search_no_results)).assertExists()
        composeRule.onNodeWithText(string(R.string.v1_search_empty_title)).assertDoesNotExist()

        composeRule.onNodeWithContentDescription(string(R.string.v1_search_back)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(string(R.string.v1_search_hint)).assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.v1_search_no_results)).assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.v1_more_search)).assertExists()
    }

    @Test
    fun darkThemeRendersShell() {
        val actions = RecordingActions()
        setShellContent(
            state = { baseState(recentChats = testChats()) },
            actions = actions.shellActions,
            darkTheme = true,
        )

        composeRule.onNodeWithText(string(R.string.v1_home_subtitle)).assertExists()
        composeRule.onNodeWithText(string(R.string.v1_home_composer_placeholder)).assertExists()
        composeRule.onNodeWithContentDescription(string(R.string.v1_tab_home)).assertExists()
        composeRule.onNodeWithContentDescription(string(R.string.v1_tab_bots)).assertExists()
        composeRule.onNodeWithContentDescription(string(R.string.v1_tab_more)).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(string(R.string.v1_more_search)).assertExists()
        composeRule.onNodeWithText(string(V1MoreDestination.PROJECTS.titleRes)).assertExists()
    }

    @Test
    fun shellTabSelectionIsHoistedAndControllable() {
        val actions = RecordingActions()
        val selectedTab = mutableStateOf(V1ShellTab.HOME)
        composeRule.setContent {
            MCodeTheme {
                V1ShellScreen(
                    state = baseState(),
                    actions = actions.shellActions,
                    selectedTab = selectedTab.value,
                    onSelectTab = { selectedTab.value = it },
                )
            }
        }

        composeRule.onNodeWithText(string(R.string.v1_home_subtitle)).assertExists()
        composeRule.onNodeWithContentDescription(string(R.string.v1_tab_more)).performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertEquals(V1ShellTab.MORE, selectedTab.value) }
        composeRule.onNodeWithText(string(R.string.v1_more_search)).assertExists()

        // A root-initiated switch (deep link, notification, sidebar action) is reflected by the shell.
        composeRule.runOnIdle { selectedTab.value = V1ShellTab.BOTS }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(string(R.string.v1_bots_title)).assertExists()
        composeRule.onNodeWithText(string(R.string.v1_home_subtitle)).assertDoesNotExist()
    }

    @Test
    fun chatSlotsReplaceTabContentAndKeepBottomNavVisible() {
        val actions = RecordingActions()
        var homeInset: Dp? = null
        var botsInset: Dp? = null
        setShellContent(
            state = { baseState() },
            actions = actions.shellActions,
            homeChatContent = { inset ->
                homeInset = inset
                Text("home-chat-slot")
            },
            botsChatContent = { inset ->
                botsInset = inset
                Text("bots-chat-slot")
            },
        )

        composeRule.onNodeWithText("home-chat-slot").assertExists()
        composeRule.onNodeWithText(string(R.string.v1_home_subtitle)).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(string(R.string.v1_tab_home)).assertExists()
        composeRule.onNodeWithContentDescription(string(R.string.v1_tab_bots)).assertExists()
        composeRule.onNodeWithContentDescription(string(R.string.v1_tab_more)).assertExists()
        composeRule.runOnIdle { assertEquals(V1MoreLayout.BOTTOM_NAV_CLEARANCE, homeInset) }

        composeRule.onNodeWithContentDescription(string(R.string.v1_tab_bots)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("bots-chat-slot").assertExists()
        composeRule.onNodeWithText("home-chat-slot").assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.v1_bots_title)).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(string(R.string.v1_tab_home)).assertExists()
        composeRule.runOnIdle { assertEquals(V1MoreLayout.BOTTOM_NAV_CLEARANCE, botsInset) }
    }

    @Test
    fun chatSlotDraftSurvivesTabSwitchAndClearsWhenChatCloses() {
        val actions = RecordingActions()
        val homeChatOpen = mutableStateOf(true)
        composeRule.setContent {
            MCodeTheme {
                var selectedTab by remember { mutableStateOf(V1ShellTab.HOME) }
                V1ShellScreen(
                    state = baseState(),
                    actions = actions.shellActions,
                    selectedTab = selectedTab,
                    onSelectTab = { selectedTab = it },
                    homeChatContent =
                        if (homeChatOpen.value) {
                            { _ ->
                                var draft by rememberSaveable { mutableStateOf("") }
                                TextField(
                                    value = draft,
                                    onValueChange = { draft = it },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        } else {
                            null
                        },
                )
            }
        }

        composeRule.onNode(hasSetTextAction()).performTextInput("unsent draft")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("unsent draft").assertExists()

        // Leaving Home unmounts the chat slot; returning restores its saveable draft.
        composeRule.onNodeWithContentDescription(string(R.string.v1_tab_more)).performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasSetTextAction()).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(string(R.string.v1_tab_home)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("unsent draft").assertExists()

        // Closing the chat back to the Home overview drops the slot state for the next chat start.
        composeRule.runOnIdle { homeChatOpen.value = false }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(string(R.string.v1_home_subtitle)).assertExists()
        composeRule.runOnIdle { homeChatOpen.value = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("unsent draft").assertDoesNotExist()
    }

    @Test
    fun botsChatSlotDraftClearsWhenChatClosesOnBotsTab() {
        val actions = RecordingActions()
        val botsChatOpen = mutableStateOf(true)
        composeRule.setContent {
            MCodeTheme {
                V1ShellScreen(
                    state = baseState(),
                    actions = actions.shellActions,
                    selectedTab = V1ShellTab.BOTS,
                    onSelectTab = {},
                    botsChatContent =
                        if (botsChatOpen.value) {
                            { _ ->
                                var draft by rememberSaveable { mutableStateOf("") }
                                TextField(
                                    value = draft,
                                    onValueChange = { draft = it },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        } else {
                            null
                        },
                )
            }
        }

        composeRule.onNode(hasSetTextAction()).performTextInput("active bot draft")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("active bot draft").assertExists()

        // Returning to Bots closes the active Bot chat; the list replaces it and drops saved state.
        composeRule.runOnIdle { botsChatOpen.value = false }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(string(R.string.v1_bots_title)).assertExists()
        composeRule.onNode(hasSetTextAction()).assertDoesNotExist()

        composeRule.runOnIdle { botsChatOpen.value = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("active bot draft").assertDoesNotExist()
    }

    @Test
    fun drawerConsumesBackBeforeActiveChatSlot() {
        val actions = RecordingActions()
        val drawerRequest = mutableIntStateOf(0)
        var chatBacks = 0
        composeRule.setContent {
            MCodeTheme {
                V1ShellScreen(
                    state = baseState(),
                    actions = actions.shellActions,
                    selectedTab = V1ShellTab.HOME,
                    onSelectTab = {},
                    openDrawerRequest = drawerRequest.intValue,
                    homeChatContent = { _ ->
                        BackHandler { chatBacks++ }
                        Text("home-chat-slot")
                    },
                )
            }
        }

        composeRule.runOnIdle { drawerRequest.intValue += 1 }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(string(R.string.v1_drawer_chats)).assertExists()

        // Dispatch through the Activity's back dispatcher directly: this asserts the same
        // OnBackPressedCallback ordering as a hardware back without depending on Espresso's
        // window-focus root picker (which can be blocked by system dialogs on API 37 emulators).
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertEquals(0, chatBacks) }
        composeRule.onNodeWithText(string(R.string.v1_drawer_chats)).assertDoesNotExist()
        composeRule.onNodeWithText("home-chat-slot").assertExists()

        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertEquals(1, chatBacks) }
    }

    @Test
    fun searchOverlayFindsCategorizedShortcutsAndSettingsEntries() {
        val actions = RecordingActions()
        val entries =
            listOf(
                V1SearchEntry(
                    id = "more:environment",
                    category = V1SearchEntryCategory.MORE,
                    title = "运行环境管理",
                    subtitle = "本地运行时",
                    keywords = "environment runtime",
                ),
                V1SearchEntry(
                    id = "settings:dialog:theme",
                    category = V1SearchEntryCategory.SETTINGS,
                    title = "主题",
                    subtitle = "外观：浅色、深色或跟随系统",
                    keywords = "theme appearance dark",
                ),
                V1SearchEntry(
                    id = "settings:page:voice",
                    category = V1SearchEntryCategory.SETTINGS,
                    title = "语音与唤醒词",
                    subtitle = "TTS",
                    keywords = "voice speech tts",
                ),
            )
        val state = baseState(recentChats = testChats()).copy(searchEntries = entries)
        setShellContent({ state }, actions.shellActions)
        composeRule.onNodeWithContentDescription(string(R.string.v1_tab_more)).performClick()
        composeRule.waitForIdle()

        val searchCapsule = string(R.string.v1_more_search)
        composeRule.onNodeWithText(searchCapsule).performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasSetTextAction()).performTextInput("主题")
        composeRule.waitForIdle()
        composeRule.onNodeWithText(string(R.string.v1_search_section_settings)).assertExists()
        composeRule.onNodeWithText("外观：浅色、深色或跟随系统", substring = true).performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals(listOf("settings:dialog:theme"), actions.openedSearchEntries.map { it.id })
        }

        composeRule.onNodeWithText(searchCapsule).performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasSetTextAction()).performTextInput("environment")
        composeRule.waitForIdle()
        composeRule.onNodeWithText(string(R.string.v1_search_section_more)).assertExists()
        composeRule.onNodeWithText("运行环境管理").performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals(
                listOf("settings:dialog:theme", "more:environment"),
                actions.openedSearchEntries.map { it.id },
            )
        }
    }

    private class RecordingActions(
        withCreateBot: Boolean = false,
        withCreateGroup: Boolean = false,
    ) {
        val newChatCalls = mutableListOf<Unit>()
        val sentPrompts = mutableListOf<String>()
        val openedChats = mutableListOf<V1RecentChat>()
        val selectedProjects = mutableListOf<V1ProjectOption>()
        val openedDestinations = mutableListOf<V1MoreDestination>()
        val toggledPins = mutableListOf<V1MoreDestination>()
        var openSettingsCalls = 0
        val openedBots = mutableListOf<String>()
        val openedBotSettings = mutableListOf<String>()
        val openedGroups = mutableListOf<String>()
        val openedSearchEntries = mutableListOf<V1SearchEntry>()
        var createBotCalls = 0
        var createGroupCalls = 0

        val shellActions =
            V1ShellActions(
                onNewChat = { newChatCalls += Unit },
                onSendPrompt = { sentPrompts += it },
                onOpenRecentChat = { openedChats += it },
                onSelectProject = { selectedProjects += it },
                onOpenMoreDestination = { openedDestinations += it },
                onToggleMoreCardPinned = { toggledPins += it },
                onOpenSettings = { openSettingsCalls++ },
                onOpenBot = { openedBots += it },
                onOpenBotSettings = { openedBotSettings += it },
                onOpenBotGroup = { openedGroups += it },
                onOpenSearchEntry = { openedSearchEntries += it },
                onCreateBot = if (withCreateBot) ({ createBotCalls++ }) else null,
                onCreateBotGroup = if (withCreateGroup) ({ createGroupCalls++ }) else null,
            )
    }

    private companion object {
        fun testHome() =
            V1HomeState(
                greetingName = "Tester",
                agentLabel = "Test Agent",
                modelLabel = "Test Model",
                projectLabel = "demo-app",
            )

        fun testChats() =
            listOf(
                V1RecentChat(
                    id = "chat-1",
                    title = "Fix login crash",
                    subtitle = "workspace-a",
                    timeLabel = "5m",
                    runtimeId = "local",
                    directory = "/tmp/a",
                    pinned = false,
                ),
                V1RecentChat(
                    id = "chat-2",
                    title = "Pinned release plan",
                    subtitle = "workspace-b",
                    timeLabel = "1h",
                    runtimeId = "local",
                    directory = "/tmp/b",
                    pinned = true,
                ),
            )

        fun baseState(
            recentChats: List<V1RecentChat> = emptyList(),
            bots: List<V1BotSummary> = emptyList(),
            botGroups: List<V1BotGroupSummary> = emptyList(),
            moreCards: List<V1MoreCardState> = V1MoreDestination.entries.map { V1MoreCardState(it) },
        ) =
            V1ShellState(
                home = testHome(),
                recentChats = recentChats,
                bots = bots,
                botGroups = botGroups,
                moreCards = moreCards,
            )
    }
}
