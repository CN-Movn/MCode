package com.movn.mcode.v1.more.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.Rule
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.designsystem.theme.MCodeTheme
import com.movn.mcode.core.designsystem.theme.mcodeDarkThemeForLegacyPreference
import com.movn.mcode.v1.more.archive.V1ArchiveRoute
import com.movn.mcode.v1.more.archive.V1InboxRoute
import com.movn.mcode.v1.more.archive.V1MessageSearchRoute
import com.movn.mcode.v1.more.archive.v1OpenSessionViaDeepLink
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.BuildConfig
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.core.locale.AppLanguage
import com.yugahashimoto.andcode.feature.androidcontrol.agentdisplay.AgentDisplayState
import com.yugahashimoto.andcode.feature.androidcontrol.agentdisplay.AgentDisplayUnavailable
import com.yugahashimoto.andcode.feature.androidcontrol.agentdisplay.agentDisplayUnavailableReason
import com.yugahashimoto.andcode.feature.androidcontrol.rememberAndroidControlStatus
import com.yugahashimoto.andcode.feature.settings.LegalDocument
import com.yugahashimoto.andcode.feature.todooverlay.rememberCanDrawOverlays
import com.yugahashimoto.andcode.runtime.local.AdbConnectionState
import kotlinx.coroutines.delay

private const val UI_FONT_MIN = 12
private const val UI_FONT_MAX = 22
private const val CODE_FONT_MIN = 10
private const val CODE_FONT_MAX = 20

internal sealed class SettingsPage(val key: String) {
    data object Main : SettingsPage("main")

    data object AgentInstructions : SettingsPage("agent-instructions")

    data object SystemPromptPresets : SettingsPage("system-prompt-presets")

    data object Voice : SettingsPage("voice")

    data object Adb : SettingsPage("adb")

    data object Diagnostics : SettingsPage("diagnostics")

    data object GitHub : SettingsPage("github")

    data object ModelVisibility : SettingsPage("model-visibility")

    data object ProjectActions : SettingsPage("project-actions")

    data object Archive : SettingsPage("archive")

    data object MessageSearch : SettingsPage("message-search")

    data object Inbox : SettingsPage("inbox")

    data class Legal(val document: LegalDocument) : SettingsPage("legal/${document.name}")
}

internal fun settingsPageFromKey(key: String?): SettingsPage? =
    when (key) {
        SettingsPage.Main.key -> SettingsPage.Main
        SettingsPage.AgentInstructions.key -> SettingsPage.AgentInstructions
        SettingsPage.SystemPromptPresets.key -> SettingsPage.SystemPromptPresets
        SettingsPage.Voice.key -> SettingsPage.Voice
        SettingsPage.Adb.key -> SettingsPage.Adb
        SettingsPage.Diagnostics.key -> SettingsPage.Diagnostics
        SettingsPage.GitHub.key -> SettingsPage.GitHub
        SettingsPage.ModelVisibility.key -> SettingsPage.ModelVisibility
        SettingsPage.ProjectActions.key -> SettingsPage.ProjectActions
        SettingsPage.Archive.key -> SettingsPage.Archive
        SettingsPage.MessageSearch.key -> SettingsPage.MessageSearch
        SettingsPage.Inbox.key -> SettingsPage.Inbox
        else ->
            LegalDocument.entries.firstOrNull { "legal/${it.name}" == key }
                ?.let { SettingsPage.Legal(it) }
    }

private fun settingsDialogFromKey(key: String?): SettingsDialog? =
    when (key) {
        "theme" -> SettingsDialog.Theme
        "language" -> SettingsDialog.Language
        "sendBehavior" -> SettingsDialog.SendBehavior
        "toolCallDetail" -> SettingsDialog.ToolCallDetail
        "rateLimitDisplay" -> SettingsDialog.RateLimitDisplay
        "archiveDays" -> SettingsDialog.ArchiveDays
        "maxSessions" -> SettingsDialog.MaxSessions
        "syntaxTheme" -> SettingsDialog.SyntaxTheme
        else -> null
    }

internal val settingsPageSaver = Saver<SettingsPage, String>(
    save = { it.key },
    restore = { key -> settingsPageFromKey(key) ?: SettingsPage.Main },
)

private sealed interface SettingsDialog {
    data object Theme : SettingsDialog

    data object Language : SettingsDialog

    data object SendBehavior : SettingsDialog

    data object ToolCallDetail : SettingsDialog

    data object RateLimitDisplay : SettingsDialog

    data object ArchiveDays : SettingsDialog

    data object MaxSessions : SettingsDialog

    data object SyntaxTheme : SettingsDialog
}

private data class LegalRow(val document: LegalDocument, val icon: ImageVector, val tint: Color)

/**
 * MCode v1.0 Settings screen.
 *
 * Every control is wired to a real [com.yugahashimoto.andcode.data.settings.AppPreferencesRepository]
 * setter (or persisted store) and reflects its collected state; text edits and legal documents are
 * bundled locally with no remote calls.
 */
@Composable
fun V1SettingsRoute(
    environmentSummary: String,
    onOpenEnvironment: () -> Unit,
    app: AndCodeApplication,
    onBack: () -> Unit,
    onOpenSession: ((runtimeId: String?, sessionId: String, title: String?, directory: String?) -> Unit)? = null,
    archivedSessionIds: Set<String> = emptySet(),
    deletedSessionIds: Set<String> = emptySet(),
    inboxVisibleSessionId: String? = null,
    onArchiveRestored: (Set<String>) -> Unit = {},
    onArchiveDeleted: (Set<String>) -> Unit = {},
    initialPageKey: String? = null,
    initialDialogKey: String? = null,
    initialSectionKey: String? = null,
    onInitialTargetConsumed: () -> Unit = {},
) {
    val preferences by app.preferences.state.collectAsState()
    val context = LocalContext.current
    val initialPage = remember { settingsPageFromKey(initialPageKey) ?: SettingsPage.Main }
    var initialDialog by remember { mutableStateOf(initialDialogKey) }
    var initialSection by remember { mutableStateOf(initialSectionKey) }
    val openSession: (runtimeId: String?, sessionId: String, title: String?, directory: String?) -> Unit =
        onOpenSession ?: { runtimeId, sessionId, _, _ ->
            v1OpenSessionViaDeepLink(context, runtimeId, sessionId)
        }
    LaunchedEffect(initialPage) {
        if (initialPage != SettingsPage.Main) onInitialTargetConsumed()
    }
    MCodeTheme(
        darkTheme = mcodeDarkThemeForLegacyPreference(preferences.theme, isSystemInDarkTheme()),
        uiFontSize = preferences.uiFontSize,
        codeFontSize = preferences.codeFontSize,
    ) {
        var page by rememberSaveable(stateSaver = settingsPageSaver) { mutableStateOf<SettingsPage>(initialPage) }
        when (val current = page) {
            SettingsPage.Main -> {
                V1SettingsMain(
                    environmentSummary = environmentSummary,
                    onOpenEnvironment = onOpenEnvironment,
                    app = app,
                    onBack = onBack,
                    onOpenPage = { page = it },
                    initialDialogKey = initialDialog,
                    initialSectionKey = initialSection,
                    onInitialTargetConsumed = {
                        initialDialog = null
                        initialSection = null
                        onInitialTargetConsumed()
                    },
                )
            }
            SettingsPage.AgentInstructions -> {
                V1AgentInstructionsPage(
                    app = app,
                    onBack = { page = SettingsPage.Main },
                )
            }
            SettingsPage.SystemPromptPresets -> {
                V1SystemPromptPresetsPage(
                    app = app,
                    onBack = { page = SettingsPage.Main },
                )
            }
            SettingsPage.Voice -> {
                V1VoiceSettingsPage(
                    app = app,
                    settingsViewModel = rememberV1SettingsViewModel(app, key = "v1-settings-route"),
                    onBack = { page = SettingsPage.Main },
                )
            }
            SettingsPage.Adb -> {
                V1AdbSettingsPage(app = app, onBack = { page = SettingsPage.Main })
            }
            SettingsPage.Diagnostics -> {
                V1DiagnosticsPage(app = app, onBack = { page = SettingsPage.Main })
            }
            SettingsPage.GitHub -> {
                V1GitHubSettingsPage(
                    app = app,
                    settingsViewModel = rememberV1SettingsViewModel(app, key = "v1-settings-route"),
                    onBack = { page = SettingsPage.Main },
                )
            }
            SettingsPage.ModelVisibility -> {
                V1ModelVisibilityPage(
                    app = app,
                    settingsViewModel = rememberV1SettingsViewModel(app, key = "v1-settings-route"),
                    onBack = { page = SettingsPage.Main },
                )
            }
            SettingsPage.ProjectActions -> {
                V1ProjectActionsPage(app = app, onBack = { page = SettingsPage.Main })
            }
            SettingsPage.Archive -> {
                V1ArchiveRoute(
                    app = app,
                    onBack = { page = SettingsPage.Main },
                    onOpenSession = { chat ->
                        openSession(chat.runtimeId, chat.session.id, chat.session.title, chat.session.directory)
                    },
                    onSessionsRestored = onArchiveRestored,
                    onSessionsDeleted = onArchiveDeleted,
                    onOpenAutoArchiveSettings = { page = SettingsPage.Main },
                )
            }
            SettingsPage.MessageSearch -> {
                V1MessageSearchRoute(
                    app = app,
                    onBack = { page = SettingsPage.Main },
                    onOpenSession = { runtimeId, sessionId, title, directory ->
                        openSession(runtimeId, sessionId, title, directory)
                    },
                    hiddenSessionIds = deletedSessionIds,
                    archivedSessionIds = archivedSessionIds,
                )
            }
            SettingsPage.Inbox -> {
                V1InboxRoute(
                    app = app,
                    onBack = { page = SettingsPage.Main },
                    onOpenSession = { sessionId, title, runtimeId ->
                        openSession(runtimeId, sessionId, title, null)
                    },
                    visibleSessionId = inboxVisibleSessionId,
                    hiddenSessionIds = deletedSessionIds + archivedSessionIds,
                )
            }
            is SettingsPage.Legal -> {
                V1LegalDocumentPage(
                    document = current.document,
                    onBack = { page = SettingsPage.Main },
                )
            }
        }
    }
}

@Composable
private fun V1SettingsMain(
    environmentSummary: String,
    onOpenEnvironment: () -> Unit,
    app: AndCodeApplication,
    onBack: () -> Unit,
    onOpenPage: (SettingsPage) -> Unit,
    initialDialogKey: String? = null,
    initialSectionKey: String? = null,
    onInitialTargetConsumed: () -> Unit = {},
) {
    val colors = MCode.colors
    val context = LocalContext.current
    val preferences by app.preferences.state.collectAsState()
    val presets by app.systemPromptStore.presets.collectAsState()
    val selectedPresetId by app.systemPromptStore.selectedId.collectAsState()
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }
    var notice by remember { mutableStateOf<SettingsNotice?>(null) }
    var showAndroidSetup by remember { mutableStateOf(false) }
    var showOverlayRationale by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    LaunchedEffect(initialDialogKey, initialSectionKey) {
        if (initialDialogKey == null && initialSectionKey == null) return@LaunchedEffect
        settingsDialogFromKey(initialDialogKey)?.let { dialog = it }
        val sectionOffset =
            when (initialSectionKey) {
                "environment" -> 0
                "appearance" -> 1
                "chat" -> 2
                "sessions" -> 3
                "agent" -> 4
                "devices" -> 5
                "privacy" -> 6
                "legal" -> 7
                "licenses" -> 8
                "about" -> 9
                else -> null
            }
        if (sectionOffset != null) {
            withFrameNanos { }
            listState.scrollToItem((sectionOffset + if (notice != null) 1 else 0).coerceAtLeast(0))
        }
        onInitialTargetConsumed()
    }
    val androidControlStatus = rememberAndroidControlStatus()
    val overlayPermissionGranted = rememberCanDrawOverlays()
    val adbState by app.adbConnectionManager.state.collectAsState()
    val agentDisplayState by app.agentDisplaySession.state.collectAsState()
    val githubLogin = app.settings.githubLogin
    val openSettingsFailedText = stringResource(R.string.v1_android_open_settings_failed)

    LaunchedEffect(notice) {
        val current = notice ?: return@LaunchedEffect
        delay(4500)
        if (notice == current) notice = null
    }

    val selectedPresetLabel =
        when {
            selectedPresetId == null -> context.getString(R.string.v1_pref_main_unset)
            else -> {
                val preset = presets.firstOrNull { it.id == selectedPresetId }
                if (preset != null) systemPromptDisplayName(preset) else context.getString(R.string.v1_pref_main_missing)
            }
        }

    val mainLegalRows =
        listOf(
            LegalRow(LegalDocument.PRIVACY_POLICY, Icons.Rounded.Shield, colors.categoryScheduled),
            LegalRow(LegalDocument.TERMS_OF_USE, Icons.Rounded.Gavel, colors.categoryScheduled),
            LegalRow(LegalDocument.THIRD_PARTY_SERVICES, Icons.Rounded.Policy, colors.categoryScheduled),
            LegalRow(LegalDocument.AUTH_DATA_FLOW, Icons.Rounded.Lock, colors.categoryScheduled),
            LegalRow(LegalDocument.OSS_LICENSES, Icons.Rounded.Description, colors.categoryScheduled),
            LegalRow(LegalDocument.NOTICE_AGGREGATE, Icons.Rounded.Description, colors.categoryScheduled),
            LegalRow(LegalDocument.TRADEMARKS, Icons.Rounded.Description, colors.categoryScheduled),
        )
    val licenseRows =
        listOf(
            LegalRow(LegalDocument.LICENSE_GPL_2_0, Icons.Rounded.Description, colors.categoryFiles),
            LegalRow(LegalDocument.LICENSE_GPL_3_0, Icons.Rounded.Description, colors.categoryFiles),
            LegalRow(LegalDocument.LICENSE_LGPL_3_0, Icons.Rounded.Description, colors.categoryFiles),
            LegalRow(LegalDocument.LICENSE_BSD_3_CLAUSE, Icons.Rounded.Description, colors.categoryFiles),
            LegalRow(LegalDocument.LICENSE_APACHE_2_0, Icons.Rounded.Description, colors.categoryFiles),
            LegalRow(LegalDocument.LICENSE_OFL_1_1, Icons.Rounded.Description, colors.categoryFiles),
        )

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .statusBarsPadding()
                .navigationBarsPadding(),
    ) {
        Column(Modifier.fillMaxSize()) {
            V1SettingsTopBar(title = context.getString(R.string.v1_pref_main_title), onBack = onBack)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                notice?.let { current ->
                    item(key = "notice") {
                        MInlineBanner(text = current.text, tone = current.tone)
                    }
                }

                item(key = "environment") {
                    V1SettingsSection(context.getString(R.string.v1_pref_main_runtime)) {
                        V1SettingsRow(
                            icon = Icons.Rounded.Dns,
                            iconTint = colors.textSecondary,
                            title = context.getString(R.string.v1_pref_main_environment),
                            subtitle = environmentSummary,
                            onClick = onOpenEnvironment,
                        )
                    }
                }

                item(key = "appearance") {
                    V1SettingsSection(context.getString(R.string.v1_pref_main_appearance)) {
                        V1SettingsRow(
                            icon = Icons.Rounded.Palette,
                            iconTint = colors.categoryProject,
                            title = context.getString(R.string.v1_pref_main_theme),
                            value = context.themeDisplayName(preferences.theme),
                            onClick = { dialog = SettingsDialog.Theme },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Translate,
                            iconTint = colors.categoryProject,
                            title = context.getString(R.string.v1_pref_main_language),
                            subtitle = context.getString(R.string.v1_pref_main_language_hint),
                            value = context.languageDisplayName(preferences.language),
                            onClick = { dialog = SettingsDialog.Language },
                        )
                        V1SettingsDivider()
                        V1SettingsStepperRow(
                            icon = Icons.Rounded.FormatSize,
                            iconTint = colors.categoryFiles,
                            title = context.getString(R.string.v1_pref_main_size),
                            subtitle = context.getString(R.string.v1_pref_main_size_hint, UI_FONT_MIN, UI_FONT_MAX),
                            value = "${preferences.uiFontSize}sp",
                            decrementEnabled = preferences.uiFontSize > UI_FONT_MIN,
                            incrementEnabled = preferences.uiFontSize < UI_FONT_MAX,
                            onDecrement = {
                                app.preferences.setUiFontSize(
                                    (preferences.uiFontSize - 1).coerceIn(UI_FONT_MIN, UI_FONT_MAX),
                                )
                            },
                            onIncrement = {
                                app.preferences.setUiFontSize(
                                    (preferences.uiFontSize + 1).coerceIn(UI_FONT_MIN, UI_FONT_MAX),
                                )
                            },
                        )
                        V1SettingsDivider()
                        V1SettingsStepperRow(
                            icon = Icons.Rounded.DataObject,
                            iconTint = colors.categorySubscription,
                            title = context.getString(R.string.v1_pref_main_code_size),
                            subtitle = context.getString(R.string.v1_pref_main_code_size_hint, CODE_FONT_MIN, CODE_FONT_MAX),
                            value = "${preferences.codeFontSize}sp",
                            decrementEnabled = preferences.codeFontSize > CODE_FONT_MIN,
                            incrementEnabled = preferences.codeFontSize < CODE_FONT_MAX,
                            onDecrement = {
                                app.preferences.setCodeFontSize(
                                    (preferences.codeFontSize - 1).coerceIn(CODE_FONT_MIN, CODE_FONT_MAX),
                                )
                            },
                            onIncrement = {
                                app.preferences.setCodeFontSize(
                                    (preferences.codeFontSize + 1).coerceIn(CODE_FONT_MIN, CODE_FONT_MAX),
                                )
                            },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Vibration,
                            iconTint = colors.categoryMcp,
                            title = context.getString(R.string.v1_pref_main_haptics),
                            subtitle = context.getString(R.string.v1_pref_main_haptics_hint),
                            onClick = { app.preferences.setHapticsEnabled(!preferences.hapticsEnabled) },
                            trailing = {
                                SettingsSwitch(
                                    checked = preferences.hapticsEnabled,
                                    onCheckedChange = { app.preferences.setHapticsEnabled(it) },
                                    contentDescription = context.getString(R.string.v1_pref_main_haptics),
                                )
                            },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Code,
                            iconTint = colors.categoryMcp,
                            title = stringResource(R.string.v1_syntax_theme_title),
                            subtitle = stringResource(R.string.v1_syntax_theme_subtitle),
                            value = syntaxThemeDisplayName(preferences.syntaxTheme),
                            onClick = { dialog = SettingsDialog.SyntaxTheme },
                        )
                    }
                }

                item(key = "chat") {
                    V1SettingsSection(context.getString(R.string.v1_pref_main_input)) {
                        V1SettingsRow(
                            icon = Icons.AutoMirrored.Rounded.Send,
                            iconTint = colors.categoryProject,
                            title = context.getString(R.string.v1_pref_main_behavior),
                            subtitle = context.getString(R.string.v1_pref_main_behavior_hint),
                            value = context.sendBehaviorDisplayName(preferences.sendBehavior),
                            onClick = { dialog = SettingsDialog.SendBehavior },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.AutoMirrored.Rounded.KeyboardReturn,
                            iconTint = colors.categoryMcp,
                            title = context.getString(R.string.v1_pref_main_enter),
                            subtitle = context.getString(R.string.v1_pref_main_enter_hint),
                            onClick = { app.preferences.setEnterToSend(!preferences.enterToSend) },
                            trailing = {
                                SettingsSwitch(
                                    checked = preferences.enterToSend,
                                    onCheckedChange = { app.preferences.setEnterToSend(it) },
                                    contentDescription = context.getString(R.string.v1_pref_main_enter),
                                )
                            },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Shield,
                            iconTint = colors.categoryFiles,
                            title = context.getString(R.string.v1_pref_main_allow),
                            subtitle = context.getString(R.string.v1_pref_main_allow_hint),
                            onClick = {
                                app.preferences.setAutoAcceptPermissions(!preferences.autoAcceptPermissions)
                            },
                            trailing = {
                                SettingsSwitch(
                                    checked = preferences.autoAcceptPermissions,
                                    onCheckedChange = { app.preferences.setAutoAcceptPermissions(it) },
                                    contentDescription = context.getString(R.string.v1_pref_main_allow),
                                )
                            },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Psychology,
                            iconTint = colors.categorySubscription,
                            title = context.getString(R.string.v1_pref_main_reasoning),
                            subtitle = context.getString(R.string.v1_pref_main_reasoning_hint),
                            onClick = {
                                app.preferences.setAutoExpandReasoning(!preferences.autoExpandReasoning)
                            },
                            trailing = {
                                SettingsSwitch(
                                    checked = preferences.autoExpandReasoning,
                                    onCheckedChange = { app.preferences.setAutoExpandReasoning(it) },
                                    contentDescription = context.getString(R.string.v1_pref_main_reasoning),
                                )
                            },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Tune,
                            iconTint = colors.categoryProject,
                            title = context.getString(R.string.v1_pref_main_details),
                            subtitle = context.getString(R.string.v1_pref_main_details_hint),
                            value = context.toolCallDetailDisplayName(preferences.toolCallDetailLevel),
                            onClick = { dialog = SettingsDialog.ToolCallDetail },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Speed,
                            iconTint = colors.categoryMcp,
                            title = context.getString(R.string.v1_pref_main_usage),
                            subtitle = context.getString(R.string.v1_pref_main_usage_hint),
                            value = context.rateLimitDisplayName(preferences.rateLimitDisplayMode),
                            onClick = { dialog = SettingsDialog.RateLimitDisplay },
                        )
                    }
                }

                item(key = "sessions") {
                    V1SettingsSection(context.getString(R.string.v1_pref_main_archive)) {
                        V1SettingsRow(
                            icon = Icons.Rounded.Archive,
                            iconTint = colors.categoryFiles,
                            title = context.getString(R.string.v1_pref_main_stale),
                            subtitle = context.getString(R.string.v1_pref_main_stale_hint),
                            onClick = {
                                app.preferences.setAutoArchiveStaleEnabled(!preferences.autoArchiveStaleEnabled)
                            },
                            trailing = {
                                SettingsSwitch(
                                    checked = preferences.autoArchiveStaleEnabled,
                                    onCheckedChange = { app.preferences.setAutoArchiveStaleEnabled(it) },
                                    contentDescription = context.getString(R.string.v1_pref_main_stale),
                                )
                            },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Timer,
                            iconTint = colors.categoryFiles,
                            title = context.getString(R.string.v1_pref_main_days_limit),
                            subtitle = context.getString(R.string.v1_pref_main_days_hint),
                            value = context.getString(R.string.v1_pref_main_days, preferences.autoArchiveStaleDays),
                            onClick = { dialog = SettingsDialog.ArchiveDays },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Storage,
                            iconTint = colors.categorySubscription,
                            title = context.getString(R.string.v1_pref_main_limit),
                            subtitle = context.getString(R.string.v1_pref_main_limit_hint),
                            onClick = {
                                app.preferences.setAutoArchiveMaxSessionsEnabled(
                                    !preferences.autoArchiveMaxSessionsEnabled,
                                )
                            },
                            trailing = {
                                SettingsSwitch(
                                    checked = preferences.autoArchiveMaxSessionsEnabled,
                                    onCheckedChange = { app.preferences.setAutoArchiveMaxSessionsEnabled(it) },
                                    contentDescription = context.getString(R.string.v1_pref_main_limit),
                                )
                            },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Storage,
                            iconTint = colors.categorySubscription,
                            title = context.getString(R.string.v1_pref_main_max),
                            subtitle = context.getString(R.string.v1_pref_main_max_hint),
                            value = context.getString(R.string.v1_pref_main_count, preferences.autoArchiveMaxSessions),
                            onClick = { dialog = SettingsDialog.MaxSessions },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Archive,
                            iconTint = colors.categoryFiles,
                            title = stringResource(R.string.v1_sessions_archive_row),
                            subtitle = stringResource(R.string.v1_sessions_archive_subtitle),
                            onClick = { onOpenPage(SettingsPage.Archive) },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Inbox,
                            iconTint = colors.categoryScheduled,
                            title = stringResource(R.string.v1_sessions_inbox_row),
                            subtitle = stringResource(R.string.v1_sessions_inbox_subtitle),
                            onClick = { onOpenPage(SettingsPage.Inbox) },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Search,
                            iconTint = colors.categoryProject,
                            title = stringResource(R.string.v1_sessions_search_row),
                            subtitle = stringResource(R.string.v1_sessions_search_subtitle),
                            onClick = { onOpenPage(SettingsPage.MessageSearch) },
                        )
                    }
                }

                item(key = "agent") {
                    V1SettingsSection(context.getString(R.string.v1_pref_main_rules)) {
                        V1SettingsRow(
                            icon = Icons.AutoMirrored.Rounded.Rule,
                            iconTint = colors.categoryProject,
                            title = context.getString(R.string.v1_pref_main_shared),
                            subtitle = context.getString(R.string.v1_pref_main_shared_hint),
                            value =
                                if (preferences.agentInstructions.isBlank()) {
                                    context.getString(R.string.v1_pref_main_empty)
                                } else {
                                    context.getString(R.string.v1_pref_main_chars, preferences.agentInstructions.length)
                                },
                            onClick = { onOpenPage(SettingsPage.AgentInstructions) },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.AutoAwesome,
                            iconTint = colors.categoryScheduled,
                            title = context.getString(R.string.v1_pref_main_presets),
                            subtitle = context.getString(R.string.v1_pref_main_presets_hint),
                            value = selectedPresetLabel,
                            onClick = { onOpenPage(SettingsPage.SystemPromptPresets) },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Visibility,
                            iconTint = colors.categoryProject,
                            title = stringResource(R.string.v1_model_vis_page_title),
                            subtitle = stringResource(R.string.v1_model_vis_intro),
                            onClick = { onOpenPage(SettingsPage.ModelVisibility) },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.PlayArrow,
                            iconTint = colors.categoryFiles,
                            title = stringResource(R.string.v1_project_actions_page_title),
                            subtitle = stringResource(R.string.v1_project_actions_row_subtitle),
                            onClick = { onOpenPage(SettingsPage.ProjectActions) },
                        )
                    }
                }

                item(key = "devices") {
                    V1SettingsSection(stringResource(R.string.v1_settings_section_devices)) {
                        V1SettingsRow(
                            icon = Icons.Rounded.RecordVoiceOver,
                            iconTint = colors.categoryProject,
                            title = stringResource(R.string.v1_voice_settings_row),
                            subtitle = stringResource(R.string.v1_voice_settings_subtitle),
                            value =
                                stringResource(
                                    when {
                                        preferences.wakeWordEnabled && preferences.ttsEnabled ->
                                            R.string.v1_voice_value_tts_wake
                                        preferences.wakeWordEnabled -> R.string.v1_voice_value_wake
                                        preferences.ttsEnabled -> R.string.v1_voice_value_tts
                                        else -> R.string.v1_voice_value_off
                                    },
                                ),
                            onClick = { onOpenPage(SettingsPage.Voice) },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Code,
                            iconTint = colors.categoryGit,
                            title = stringResource(R.string.v1_github_settings_row),
                            subtitle = stringResource(R.string.v1_github_settings_subtitle),
                            value =
                                if (!githubLogin.isNullOrBlank()) {
                                    stringResource(R.string.v1_github_connected_value, githubLogin)
                                } else {
                                    stringResource(R.string.v1_github_not_connected_value)
                                },
                            onClick = { onOpenPage(SettingsPage.GitHub) },
                        )
                        V1SettingsDivider()
                        val deviceControlReady =
                            (BuildConfig.IS_PLAY_DISTRIBUTION ||
                                (androidControlStatus.accessibilityGranted &&
                                    androidControlStatus.notificationAccessGranted)) &&
                                (Build.VERSION.SDK_INT < Build.VERSION_CODES.R ||
                                    androidControlStatus.adbConnected)
                        V1SettingsToggleRow(
                            icon = Icons.Rounded.Smartphone,
                            iconTint = colors.categoryMcp,
                            title = stringResource(R.string.v1_android_device_control_title),
                            subtitle =
                                if (preferences.androidDeviceControlEnabled) {
                                    stringResource(
                                        if (deviceControlReady) {
                                            R.string.v1_android_device_control_ready
                                        } else {
                                            R.string.v1_android_device_control_missing
                                        },
                                    )
                                } else {
                                    stringResource(R.string.v1_android_device_control_subtitle)
                                },
                            checked = preferences.androidDeviceControlEnabled,
                            onCheckedChange = { enabled ->
                                val wasEnabled = preferences.androidDeviceControlEnabled
                                app.preferences.setAndroidDeviceControlEnabled(enabled)
                                if (enabled && !wasEnabled) showAndroidSetup = true
                            },
                        )
                        if (preferences.androidDeviceControlEnabled) {
                            V1SettingsDivider()
                            if (!BuildConfig.IS_PLAY_DISTRIBUTION) {
                                V1SettingsRow(
                                    icon = Icons.Rounded.Build,
                                    iconTint = colors.categoryMcp,
                                    title = stringResource(R.string.v1_android_setup_accessibility),
                                    value =
                                        stringResource(
                                            if (androidControlStatus.accessibilityGranted) {
                                                R.string.v1_status_granted
                                            } else {
                                                R.string.v1_status_not_granted
                                            },
                                        ),
                                    onClick = {
                                        if (
                                            !openV1AndroidSettingsScreen(
                                                context,
                                                Settings.ACTION_ACCESSIBILITY_SETTINGS,
                                            )
                                        ) {
                                            notice =
                                                SettingsNotice(
                                                    openSettingsFailedText,
                                                    MBannerTone.ERROR,
                                                )
                                        }
                                    },
                                )
                                V1SettingsDivider()
                                V1SettingsRow(
                                    icon = Icons.Rounded.Notifications,
                                    iconTint = colors.categoryScheduled,
                                    title = stringResource(R.string.v1_android_setup_notifications),
                                    value =
                                        stringResource(
                                            if (androidControlStatus.notificationAccessGranted) {
                                                R.string.v1_status_granted
                                            } else {
                                                R.string.v1_status_not_granted
                                            },
                                        ),
                                    onClick = {
                                        if (
                                            !openV1AndroidSettingsScreen(
                                                context,
                                                Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS,
                                            )
                                        ) {
                                            notice =
                                                SettingsNotice(
                                                    openSettingsFailedText,
                                                    MBannerTone.ERROR,
                                                )
                                        }
                                    },
                                )
                            } else {
                                V1SettingsInfoNote(
                                    text = stringResource(R.string.v1_android_setup_play_limited),
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                            V1SettingsDivider()
                            V1SettingsRow(
                                icon = Icons.Rounded.Terminal,
                                iconTint = colors.categoryTerminal,
                                title = stringResource(R.string.v1_android_setup_adb),
                                value =
                                    stringResource(
                                        if (androidControlStatus.adbConnected) {
                                            R.string.v1_status_connected
                                        } else {
                                            R.string.v1_status_not_connected
                                        },
                                    ),
                                onClick = { onOpenPage(SettingsPage.Adb) },
                            )
                            V1SettingsDivider()
                            V1SettingsToggleRow(
                                icon = Icons.Rounded.Build,
                                iconTint = colors.categoryFiles,
                                title = stringResource(R.string.v1_android_apk_install_title),
                                subtitle = stringResource(R.string.v1_android_apk_install_subtitle),
                                checked = preferences.androidApkInstallEnabled,
                                onCheckedChange = app.preferences::setAndroidApkInstallEnabled,
                            )
                            V1SettingsDivider()
                            val agentDisplayUnavailable =
                                agentDisplayUnavailableReason(
                                    androidControlEnabled = preferences.androidDeviceControlEnabled,
                                    sdkInt = Build.VERSION.SDK_INT,
                                    adbConnected = androidControlStatus.adbConnected,
                                )
                            val agentDisplayReason =
                                when (agentDisplayUnavailable) {
                                    AgentDisplayUnavailable.ANDROID_CONTROL_OFF ->
                                        stringResource(R.string.v1_android_agent_display_needs_control)
                                    AgentDisplayUnavailable.ANDROID_TOO_OLD ->
                                        stringResource(R.string.v1_android_agent_display_needs_android11)
                                    AgentDisplayUnavailable.ADB_NOT_CONNECTED ->
                                        stringResource(R.string.v1_android_agent_display_needs_adb)
                                    null -> null
                                }
                            val agentDisplayStatus =
                                if (preferences.androidAgentDisplayEnabled) {
                                    when (val displayState = agentDisplayState) {
                                        AgentDisplayState.Off -> null
                                        AgentDisplayState.Starting ->
                                            stringResource(R.string.v1_android_agent_display_status_starting)
                                        is AgentDisplayState.Ready ->
                                            stringResource(
                                                R.string.v1_android_agent_display_status_running,
                                                displayState.displayId,
                                            )
                                        is AgentDisplayState.Lost ->
                                            stringResource(
                                                R.string.v1_android_agent_display_status_lost,
                                                displayState.reason,
                                            )
                                    }
                                } else {
                                    null
                                }
                            V1SettingsToggleRow(
                                icon = Icons.Rounded.Smartphone,
                                iconTint = colors.categoryTerminal,
                                title = stringResource(R.string.v1_android_agent_display_title),
                                subtitle =
                                    listOfNotNull(
                                        stringResource(R.string.v1_android_agent_display_subtitle),
                                        agentDisplayReason,
                                        agentDisplayStatus,
                                    ).joinToString("\n"),
                                checked = preferences.androidAgentDisplayEnabled,
                                enabled = agentDisplayUnavailable == null || preferences.androidAgentDisplayEnabled,
                                onCheckedChange = app.preferences::setAndroidAgentDisplayEnabled,
                            )
                        }
                        V1SettingsDivider()
                        V1SettingsToggleRow(
                            icon = Icons.Rounded.OpenInBrowser,
                            iconTint = colors.categoryMcp,
                            title = stringResource(R.string.v1_guest_browser_agent_control_title),
                            subtitle = stringResource(R.string.v1_guest_browser_agent_control_subtitle),
                            checked = preferences.guestBrowserAgentControlEnabled,
                            onCheckedChange = app.preferences::setGuestBrowserAgentControlEnabled,
                        )
                        V1SettingsDivider()
                        V1SettingsToggleRow(
                            icon = Icons.Rounded.PictureInPictureAlt,
                            iconTint = colors.categoryScheduled,
                            title = stringResource(R.string.v1_floating_todo_title),
                            subtitle = stringResource(R.string.v1_floating_todo_subtitle),
                            checked = preferences.floatingTodoOverlayEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && !overlayPermissionGranted) {
                                    // The system permission is only requested from this switch, with
                                    // its rationale in front of it - never by a chat or an agent.
                                    showOverlayRationale = true
                                } else {
                                    app.preferences.setFloatingTodoOverlayEnabled(enabled)
                                }
                            },
                        )
                        if (preferences.floatingTodoOverlayEnabled && !overlayPermissionGranted) {
                            V1SettingsDivider()
                            V1SettingsRow(
                                icon = Icons.Rounded.PictureInPictureAlt,
                                iconTint = colors.categoryScheduled,
                                title = stringResource(R.string.v1_floating_todo_permission_title),
                                value = stringResource(R.string.v1_status_not_granted),
                                onClick = {
                                    if (!openV1OverlayPermissionSettings(context)) {
                                        notice =
                                            SettingsNotice(
                                                openSettingsFailedText,
                                                MBannerTone.ERROR,
                                            )
                                    }
                                },
                            )
                        }
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Terminal,
                            iconTint = colors.categoryTerminal,
                            title = stringResource(R.string.v1_adb_row_title),
                            value =
                                when (val currentAdb = adbState) {
                                    is AdbConnectionState.Connected ->
                                        stringResource(R.string.v1_adb_row_connected, currentAdb.port)
                                    is AdbConnectionState.Error ->
                                        stringResource(R.string.v1_adb_row_error)
                                    else -> stringResource(R.string.v1_status_not_connected)
                                },
                            onClick = { onOpenPage(SettingsPage.Adb) },
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.BugReport,
                            iconTint = colors.categorySubscription,
                            title = stringResource(R.string.v1_diagnostics_row),
                            subtitle = stringResource(R.string.v1_diagnostics_row_subtitle),
                            onClick = { onOpenPage(SettingsPage.Diagnostics) },
                        )
                    }
                }

                item(key = "privacy") {
                    V1SettingsSection(context.getString(R.string.v1_pref_main_data)) {
                        V1SettingsRow(
                            icon = Icons.Rounded.BarChart,
                            iconTint = colors.categorySubscription,
                            title = context.getString(R.string.v1_pref_main_analytics),
                            subtitle = context.getString(R.string.v1_pref_main_analytics_hint),
                            onClick = {
                                app.preferences.setAnalyticsEnabled(!preferences.analyticsEnabled)
                            },
                            trailing = {
                                SettingsSwitch(
                                    checked = preferences.analyticsEnabled,
                                    onCheckedChange = { app.preferences.setAnalyticsEnabled(it) },
                                    contentDescription = context.getString(R.string.v1_pref_main_analytics),
                                )
                            },
                        )
                    }
                }

                item(key = "legal") {
                    V1SettingsSection(context.getString(R.string.v1_pref_main_legal)) {
                        mainLegalRows.forEachIndexed { index, row ->
                            if (index > 0) V1SettingsDivider()
                            V1SettingsRow(
                                icon = row.icon,
                                iconTint = row.tint,
                                title = legalDocumentTitle(row.document),
                                onClick = { onOpenPage(SettingsPage.Legal(row.document)) },
                            )
                        }
                    }
                }

                item(key = "licenses") {
                    V1SettingsSection(context.getString(R.string.v1_pref_main_licenses)) {
                        licenseRows.forEachIndexed { index, row ->
                            if (index > 0) V1SettingsDivider()
                            V1SettingsRow(
                                icon = row.icon,
                                iconTint = row.tint,
                                title = legalDocumentTitle(row.document),
                                onClick = { onOpenPage(SettingsPage.Legal(row.document)) },
                            )
                        }
                    }
                }

                item(key = "about") {
                    V1SettingsSection(context.getString(R.string.v1_pref_main_about)) {
                        V1SettingsRow(
                            icon = Icons.Rounded.Info,
                            iconTint = colors.categoryProject,
                            title = context.getString(R.string.v1_pref_main_app_name),
                            value = "MCode",
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Info,
                            iconTint = colors.categoryProject,
                            title = context.getString(R.string.v1_pref_main_version),
                            value = BuildConfig.VERSION_NAME,
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.DataObject,
                            iconTint = colors.categoryProject,
                            title = context.getString(R.string.v1_pref_main_build),
                            value = BuildConfig.VERSION_CODE.toString(),
                        )
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.Rounded.Info,
                            iconTint = colors.categoryProject,
                            title = context.getString(R.string.v1_pref_main_package),
                            value = context.packageName,
                        )
                    }
                }

                item(key = "footer") {
                    V1SettingsNote(
                        context.getString(R.string.v1_pref_main_local),
                    )
                }
            }
        }
    }

    when (val currentDialog = dialog) {
        null -> Unit
        SettingsDialog.Theme -> {
            V1SettingsChoiceDialog(
                title = context.getString(R.string.v1_pref_main_choose_theme),
                options =
                    listOf(
                        SettingsChoice(key = "light", label = context.getString(R.string.v1_pref_main_light), subtitle = context.getString(R.string.v1_pref_main_light_hint)),
                        SettingsChoice(key = "dark", label = context.getString(R.string.v1_pref_main_dark), subtitle = context.getString(R.string.v1_pref_main_dark_hint)),
                        SettingsChoice(key = "auto", label = context.getString(R.string.v1_pref_main_system), subtitle = context.getString(R.string.v1_pref_main_system_hint)),
                    ),
                selectedKey = preferences.theme.takeIf { it == "light" || it == "dark" || it == "auto" },
                onSelect = { key ->
                    app.preferences.setTheme(key)
                    dialog = null
                    notice = SettingsNotice(context.getString(R.string.v1_pref_main_theme_set, context.themeDisplayName(key)), MBannerTone.SUCCESS)
                },
                onDismiss = { dialog = null },
            )
        }
        SettingsDialog.Language -> {
            V1SettingsChoiceDialog(
                title = context.getString(R.string.v1_pref_main_choose_language),
                options =
                    AppLanguage.supported.map { code ->
                        SettingsChoice(
                            key = code,
                            label = context.languageDisplayName(code),
                            subtitle = if (code == AppLanguage.SYSTEM) context.getString(R.string.v1_pref_main_follow_language) else code,
                        )
                    },
                selectedKey = preferences.language,
                onSelect = { code ->
                    dialog = null
                    runCatching { app.preferences.setLanguage(code) }
                        .onSuccess {
                            val activity = context.findActivity()
                            if (activity != null) {
                                activity.recreate()
                            } else {
                                notice =
                                    SettingsNotice(
                                        text = context.getString(R.string.v1_pref_main_language_set, context.languageDisplayName(code)),
                                        tone = MBannerTone.INFO,
                                    )
                            }
                        }
                        .onFailure {
                            notice = SettingsNotice(context.getString(R.string.v1_pref_main_language_error, it.message ?: context.getString(R.string.v1_pref_main_unknown)), MBannerTone.ERROR)
                        }
                },
                onDismiss = { dialog = null },
            )
        }
        SettingsDialog.SendBehavior -> {
            V1SettingsChoiceDialog(
                title = context.getString(R.string.v1_pref_main_choose_behavior),
                options =
                    listOf(
                        SettingsChoice(
                            key = "auto",
                            label = context.getString(R.string.v1_pref_main_auto),
                            subtitle = context.getString(R.string.v1_pref_main_auto_hint),
                        ),
                        SettingsChoice(
                            key = "steer",
                            label = context.getString(R.string.v1_pref_main_steer),
                            subtitle = context.getString(R.string.v1_pref_main_steer_hint),
                        ),
                        SettingsChoice(
                            key = "queue",
                            label = context.getString(R.string.v1_pref_main_queue),
                            subtitle = context.getString(R.string.v1_pref_main_queue_hint),
                        ),
                        SettingsChoice(
                            key = "interrupt",
                            label = context.getString(R.string.v1_pref_main_interrupt),
                            subtitle = context.getString(R.string.v1_pref_main_interrupt_hint),
                        ),
                    ),
                selectedKey = preferences.sendBehavior,
                onSelect = { key ->
                    app.preferences.setSendBehavior(key)
                    dialog = null
                },
                onDismiss = { dialog = null },
            )
        }
        SettingsDialog.ToolCallDetail -> {
            V1SettingsChoiceDialog(
                title = context.getString(R.string.v1_pref_main_choose_detail),
                options =
                    listOf(
                        SettingsChoice(key = "detailed", label = context.getString(R.string.v1_pref_main_detailed), subtitle = context.getString(R.string.v1_pref_main_detailed_hint)),
                        SettingsChoice(key = "overview", label = context.getString(R.string.v1_pref_main_overview), subtitle = context.getString(R.string.v1_pref_main_overview_hint)),
                    ),
                selectedKey = preferences.toolCallDetailLevel,
                onSelect = { key ->
                    app.preferences.setToolCallDetailLevel(key)
                    dialog = null
                },
                onDismiss = { dialog = null },
            )
        }
        SettingsDialog.RateLimitDisplay -> {
            V1SettingsChoiceDialog(
                title = context.getString(R.string.v1_pref_main_choose_usage),
                options =
                    listOf(
                        SettingsChoice(key = "remaining", label = context.getString(R.string.v1_pref_main_remaining), subtitle = context.getString(R.string.v1_pref_main_remaining_hint)),
                        SettingsChoice(key = "used", label = context.getString(R.string.v1_pref_main_used), subtitle = context.getString(R.string.v1_pref_main_used_hint)),
                    ),
                selectedKey = preferences.rateLimitDisplayMode,
                onSelect = { key ->
                    app.preferences.setRateLimitDisplayMode(key)
                    dialog = null
                },
                onDismiss = { dialog = null },
            )
        }
        SettingsDialog.ArchiveDays -> {
            val days = (listOf(7, 14, 30, 60, 90, 180) + preferences.autoArchiveStaleDays).distinct().sorted()
            V1SettingsChoiceDialog(
                title = context.getString(R.string.v1_pref_main_choose_days),
                options = days.map { SettingsChoice(key = it.toString(), label = context.getString(R.string.v1_pref_main_days, it)) },
                selectedKey = preferences.autoArchiveStaleDays.toString(),
                onSelect = { key ->
                    key.toIntOrNull()?.let { app.preferences.setAutoArchiveStaleDays(it) }
                    dialog = null
                },
                onDismiss = { dialog = null },
            )
        }
        SettingsDialog.MaxSessions -> {
            val counts = (listOf(10, 20, 30, 50, 100, 200, 500) + preferences.autoArchiveMaxSessions).distinct().sorted()
            V1SettingsChoiceDialog(
                title = context.getString(R.string.v1_pref_main_choose_limit),
                options = counts.map { SettingsChoice(key = it.toString(), label = context.getString(R.string.v1_pref_main_count, it)) },
                selectedKey = preferences.autoArchiveMaxSessions.toString(),
                onSelect = { key ->
                    key.toIntOrNull()?.let { app.preferences.setAutoArchiveMaxSessions(it) }
                    dialog = null
                },
                onDismiss = { dialog = null },
            )
        }
        SettingsDialog.SyntaxTheme -> {
            V1SettingsChoiceDialog(
                title = stringResource(R.string.v1_syntax_theme_title),
                options =
                    SYNTAX_THEMES.map { key ->
                        SettingsChoice(key = key, label = syntaxThemeDisplayName(key))
                    },
                selectedKey = preferences.syntaxTheme,
                onSelect = { key ->
                    app.preferences.setSyntaxTheme(key)
                    dialog = null
                },
                onDismiss = { dialog = null },
            )
        }
    }

    if (showAndroidSetup) {
        V1AndroidControlSetupDialog(
            status = androidControlStatus,
            onOpenAccessibility = {
                if (!openV1AndroidSettingsScreen(context, Settings.ACTION_ACCESSIBILITY_SETTINGS)) {
                    notice = SettingsNotice(openSettingsFailedText, MBannerTone.ERROR)
                }
            },
            onOpenNotificationAccess = {
                if (!openV1AndroidSettingsScreen(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) {
                    notice = SettingsNotice(openSettingsFailedText, MBannerTone.ERROR)
                }
            },
            onOpenAdb = {
                showAndroidSetup = false
                onOpenPage(SettingsPage.Adb)
            },
            onDismiss = { showAndroidSetup = false },
        )
    }

    if (showOverlayRationale) {
        V1SettingsConfirmDialog(
            title = stringResource(R.string.v1_floating_todo_rationale_title),
            body = stringResource(R.string.v1_floating_todo_rationale_body),
            confirmLabel = stringResource(R.string.v1_floating_todo_rationale_confirm),
            danger = false,
            onConfirm = {
                showOverlayRationale = false
                app.preferences.setFloatingTodoOverlayEnabled(true)
                if (!openV1OverlayPermissionSettings(context)) {
                    notice = SettingsNotice(openSettingsFailedText, MBannerTone.ERROR)
                }
            },
            onDismiss = { showOverlayRationale = false },
        )
    }
}

@Composable
internal fun SettingsSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    contentDescription: String,
    enabled: Boolean = true,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        colors = mcodeSettingsSwitchColors(),
        modifier = Modifier.semantics { this.contentDescription = contentDescription },
    )
}

private val SYNTAX_THEMES = listOf("one-dark", "monokai", "github-dark", "solarized-dark")

private fun syntaxThemeDisplayName(key: String): String =
    when (key) {
        "one-dark" -> "One Dark"
        "monokai" -> "Monokai"
        "github-dark" -> "GitHub Dark"
        "solarized-dark" -> "Solarized Dark"
        else -> key
    }

private fun Context.themeDisplayName(key: String): String =
    when (key) {
        "light" -> getString(R.string.v1_pref_main_light)
        "dark" -> getString(R.string.v1_pref_main_dark)
        "auto" -> getString(R.string.v1_pref_main_system)
        else -> getString(R.string.v1_pref_main_legacy, key)
    }

private fun Context.sendBehaviorDisplayName(key: String): String =
    when (key) {
        "auto" -> getString(R.string.v1_pref_main_auto)
        "steer" -> getString(R.string.v1_pref_main_steer)
        "queue" -> getString(R.string.v1_pref_main_queue)
        "interrupt" -> getString(R.string.v1_pref_main_interrupt)
        else -> key
    }

private fun Context.toolCallDetailDisplayName(level: String): String =
    when (level) {
        "detailed" -> getString(R.string.v1_pref_main_detailed)
        "overview" -> getString(R.string.v1_pref_main_overview)
        else -> level
    }

private fun Context.rateLimitDisplayName(mode: String): String =
    when (mode) {
        "used" -> getString(R.string.v1_pref_main_used)
        "remaining" -> getString(R.string.v1_pref_main_remaining)
        else -> mode
    }

private fun Context.languageDisplayName(code: String): String =
    when (code) {
        "system" -> getString(R.string.v1_pref_main_system)
        "zh-CN" -> "简体中文"
        "en" -> "English"
        "ja" -> "日本語"
        "ru" -> "Русский"
        "es" -> "Español"
        "fr" -> "Français"
        "pt-BR" -> "Português (Brasil)"
        "ar" -> "العربية"
        "bn" -> "বাংলা"
        "fa" -> "فارسی"
        "tr" -> "Türkçe"
        else -> code
    }

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
