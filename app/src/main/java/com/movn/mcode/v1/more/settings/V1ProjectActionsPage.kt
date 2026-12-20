package com.movn.mcode.v1.more.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPrimaryButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.feature.actions.ProjectActionSource
import com.yugahashimoto.andcode.feature.actions.ProjectActionsParse
import com.yugahashimoto.andcode.feature.actions.ProjectActionsParser

@Composable
internal fun V1ProjectActionsPage(
    app: AndCodeApplication,
    onBack: () -> Unit,
) {
    val colors = MCode.colors
    val preferences by app.preferences.state.collectAsState()
    var draft by rememberSaveable(preferences.globalProjectActions) {
        mutableStateOf(preferences.globalProjectActions)
    }
    var notice by remember { mutableStateOf<SettingsNotice?>(null) }
    val valid =
        remember(draft) {
            ProjectActionsParser.parse(draft, ProjectActionSource.GLOBAL) is ProjectActionsParse.Parsed
        }
    val savedText = stringResource(R.string.v1_project_actions_saved)
    val failedText = stringResource(R.string.v1_project_actions_save_failed)
    val counterText = stringResource(R.string.v1_project_actions_counter, draft.length)

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .statusBarsPadding()
                .navigationBarsPadding(),
    ) {
        Column(Modifier.fillMaxSize().imePadding()) {
            V1SettingsTopBar(
                title = stringResource(R.string.v1_project_actions_page_title),
                onBack = onBack,
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = "intro") {
                    Text(
                        text =
                            stringResource(
                                R.string.v1_project_actions_intro,
                                ProjectActionsParser.FILE_RELATIVE_PATH,
                            ),
                        style = MCode.typography.callout,
                        color = colors.textSecondary,
                    )
                }
                notice?.let { current ->
                    item(key = "notice") {
                        MInlineBanner(text = current.text, tone = current.tone)
                    }
                }
                item(key = "editor") {
                    V1SettingsOutlinedField(
                        label = stringResource(R.string.v1_project_actions_label),
                        value = draft,
                        onValueChange = {
                            draft = it
                            notice = null
                        },
                        placeholder =
                            """{"actions": [
  {"label": "Pull", "command": "git pull --ff-only"},
  {"label": "Test", "command": "npm test"}
]}""",
                        isError = !valid,
                        supportingText =
                            if (valid) {
                                counterText
                            } else {
                                stringResource(R.string.v1_project_actions_invalid)
                            },
                        minLines = 8,
                        maxLines = 20,
                        textStyle = MCode.typography.mono,
                    )
                }
                item(key = "save") {
                    MPrimaryButton(
                        text = stringResource(R.string.v1_project_actions_save),
                        onClick = {
                            runCatching { app.preferences.setGlobalProjectActions(draft) }
                                .onSuccess { notice = SettingsNotice(savedText, MBannerTone.SUCCESS) }
                                .onFailure { failure ->
                                    val detail = failure.message?.takeIf(String::isNotBlank)
                                    notice =
                                        SettingsNotice(
                                            if (detail != null) "$failedText: $detail" else failedText,
                                            MBannerTone.ERROR,
                                        )
                                }
                        },
                        enabled = valid && draft != preferences.globalProjectActions,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
