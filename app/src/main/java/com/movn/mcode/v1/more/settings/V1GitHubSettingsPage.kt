package com.movn.mcode.v1.more.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.component.MPrimaryButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.core.UrlLauncher
import com.yugahashimoto.andcode.feature.settings.SettingsViewModel
import kotlinx.coroutines.launch

/**
 * GitHub device-flow sign-in backed by [SettingsViewModel] (which uses [GitHubAuthRepository]).
 * The device code, verification URL, polling state, error messages and stored login are real.
 */
@Composable
internal fun V1GitHubSettingsPage(
    app: AndCodeApplication,
    settingsViewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val colors = MCode.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by settingsViewModel.state.collectAsState()
    var notice by remember { mutableStateOf<SettingsNotice?>(null) }
    var lastOpenedUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(settingsViewModel, app) {
        settingsViewModel.onLocalRuntimeRestartNeeded = {
            scope.launch { runCatching { app.localRuntimeManager.restart() } }
        }
    }
    DisposableEffect(settingsViewModel) {
        onDispose { settingsViewModel.onLocalRuntimeRestartNeeded = null }
    }

    LaunchedEffect(notice) {
        val current = notice ?: return@LaunchedEffect
        kotlinx.coroutines.delay(4500)
        if (notice == current) notice = null
    }

    val verificationFailedText = stringResource(R.string.v1_github_verification_failed)
    val requestFailedText = stringResource(R.string.v1_github_request_failed)
    val disconnectedText = stringResource(R.string.v1_github_disconnected)
    LaunchedEffect(state.githubVerificationUrl) {
        val url = state.githubVerificationUrl?.takeIf(String::isNotBlank) ?: return@LaunchedEffect
        if (url == lastOpenedUrl) return@LaunchedEffect
        lastOpenedUrl = url
        if (!UrlLauncher.openUrl(context, url)) {
            notice = SettingsNotice(verificationFailedText, MBannerTone.WARNING)
        }
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .statusBarsPadding()
                .navigationBarsPadding(),
    ) {
        Column(Modifier.fillMaxSize()) {
            V1SettingsTopBar(title = stringResource(R.string.v1_github_page_title), onBack = onBack)
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = "intro") {
                    Text(
                        text = stringResource(R.string.v1_github_intro),
                        style = MCode.typography.callout,
                        color = colors.textSecondary,
                    )
                }
                notice?.let { current ->
                    item(key = "notice") {
                        MInlineBanner(text = current.text, tone = current.tone)
                    }
                }
                if (!state.githubConfigured) {
                    item(key = "not-configured") {
                        MInlineBanner(
                            text = stringResource(R.string.v1_github_not_configured),
                            tone = MBannerTone.WARNING,
                        )
                    }
                }
                state.githubMessage?.takeIf(String::isNotBlank)?.let { message ->
                    item(key = "message") {
                        MInlineBanner(text = message, tone = MBannerTone.ERROR)
                    }
                }
                item(key = "account") {
                    MCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                com.movn.mcode.core.designsystem.component.MIconTile(
                                    icon = Icons.Rounded.Code,
                                    tint = colors.categoryGit,
                                    size = 36.dp,
                                    iconSize = 20.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.v1_github_account_title),
                                        style = MCode.typography.subhead,
                                        color = colors.textSecondary,
                                    )
                                    Text(
                                        text = state.githubLogin?.takeIf(String::isNotBlank)
                                            ?: stringResource(R.string.v1_github_not_signed_in),
                                        style = MCode.typography.bodyStrong,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            val userCode = state.githubUserCode?.takeIf(String::isNotBlank)
                            if (userCode != null) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = stringResource(R.string.v1_github_device_code_label),
                                        style = MCode.typography.footnote,
                                        color = colors.textSecondary,
                                    )
                                    Text(
                                        text = userCode,
                                        style = MCode.typography.title1,
                                        color = colors.accent,
                                    )
                                    state.githubVerificationUrl?.takeIf(String::isNotBlank)?.let { url ->
                                        Text(
                                            text = stringResource(R.string.v1_github_verification_url, url),
                                            style = MCode.typography.footnote,
                                            color = colors.textSecondary,
                                        )
                                    }
                                    MPillButton(
                                        text = stringResource(R.string.v1_github_open_verification),
                                        onClick = {
                                            val url = state.githubVerificationUrl
                                            if (url.isNullOrBlank() || !UrlLauncher.openUrl(context, url)) {
                                                notice = SettingsNotice(verificationFailedText, MBannerTone.WARNING)
                                            }
                                        },
                                        enabled = !state.githubVerificationUrl.isNullOrBlank(),
                                    )
                                }
                            }
                            if (state.githubPolling) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = colors.accent,
                                        strokeWidth = 2.dp,
                                    )
                                    Text(
                                        text = stringResource(R.string.v1_github_waiting),
                                        style = MCode.typography.footnote,
                                        color = colors.textSecondary,
                                    )
                                }
                            }
                            if (state.githubLogin != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    MPillButton(
                                        text = stringResource(R.string.v1_github_disconnect),
                                        onClick = {
                                            settingsViewModel.disconnectGitHub()
                                            notice = SettingsNotice(disconnectedText, MBannerTone.INFO)
                                        },
                                        enabled = !state.githubPolling,
                                    )
                                }
                            } else {
                                MPrimaryButton(
                                    text =
                                        stringResource(
                                            if (state.githubPolling) {
                                                R.string.v1_github_waiting
                                            } else {
                                                R.string.v1_github_connect
                                            },
                                        ),
                                    onClick = {
                                        runCatching { settingsViewModel.beginGitHubDeviceFlow() }
                                            .onFailure { failure ->
                                                notice =
                                                    SettingsNotice(
                                                        failure.message?.takeIf(String::isNotBlank)
                                                            ?: requestFailedText,
                                                        MBannerTone.ERROR,
                                                    )
                                            }
                                    },
                                    enabled = state.githubConfigured && !state.githubPolling,
                                    loading = state.githubPolling,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            if (state.githubConfigured && state.githubLogin == null && userCode == null) {
                                Spacer(Modifier.size(2.dp))
                                Text(
                                    text = stringResource(R.string.v1_github_intro),
                                    style = MCode.typography.footnote,
                                    color = colors.textTertiary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
