package com.movn.mcode.v1.more.accounts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.v1.components.AgentBrandBadge
import com.yugahashimoto.andcode.core.UrlLauncher
import com.yugahashimoto.andcode.feature.settings.ProviderAuthDialogState
import com.yugahashimoto.andcode.feature.settings.ProviderAuthNotice
import com.yugahashimoto.andcode.feature.settings.SettingsViewModel
import com.yugahashimoto.andcode.runtime.local.OPENCODE_GO_PROVIDER_ID
import com.yugahashimoto.andcode.runtime.LocalAgent

/** Real OpenCode provider connect/disconnect UI driving [SettingsViewModel]'s provider auth flow. */
@Composable
internal fun V1OpenCodeProviderConnectCard(
    settingsViewModel: SettingsViewModel,
    onRefreshRuntimeCatalog: () -> Unit,
) {
    val colors = MCode.colors
    val state by settingsViewModel.state.collectAsState()
    var pickerOpen by remember { mutableStateOf(false) }
    val connectedIds = state.connectedProviderIds
    val providers = state.availableProviders.sortedBy { it.name.lowercase() }

    MCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AgentBrandBadge(
                    agent = LocalAgent.OPEN_CODE,
                    contentDescription = "OpenCode",
                    size = 40.dp,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "连接 OpenCode 提供商",
                        style = MCode.typography.title3,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "使用 API Key 或浏览器登录连接模型提供商；凭据保存在本机加密存储并同步到运行环境。",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            when (state.providerAuthNotice) {
                ProviderAuthNotice.CONNECTED ->
                    MInlineBanner(
                        text = "提供商已连接。",
                        tone = MBannerTone.SUCCESS,
                        modifier = Modifier.fillMaxWidth(),
                    )
                ProviderAuthNotice.DISCONNECTED ->
                    MInlineBanner(
                        text = "提供商已断开。",
                        tone = MBannerTone.INFO,
                        modifier = Modifier.fillMaxWidth(),
                    )
                null -> Unit
            }
            state.oauthMessage?.takeIf { it.isNotBlank() }?.let { message ->
                Text(
                    text = message,
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MPillButton(
                    text = "选择提供商",
                    onClick = { pickerOpen = true },
                    selected = connectedIds.isEmpty(),
                )
                MPillButton(
                    text = "刷新目录",
                    onClick = {
                        settingsViewModel.refreshProviderAuth()
                        onRefreshRuntimeCatalog()
                    },
                )
            }
            if (connectedIds.isNotEmpty()) {
                Text(
                    text = "已连接提供商",
                    style = MCode.typography.subhead,
                    color = colors.textSecondary,
                )
                connectedIds.sorted().forEach { id ->
                    val name = providers.firstOrNull { it.id == id }?.name?.takeIf { it.isNotBlank() } ?: id
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = name,
                            style = MCode.typography.callout,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TextButton(
                            onClick = { settingsViewModel.disconnectProvider(id) },
                            enabled = state.providerAuthDialog == null,
                        ) {
                            Text("断开", color = colors.error)
                        }
                    }
                }
            } else {
                Text(
                    text = "当前没有已连接的提供商。新安装环境需要先连接一个提供商才能选择模型并开始对话。",
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
            }
            if (providers.isEmpty()) {
                Text(
                    text = "运行时尚未返回提供商目录；请确认 OpenCode 已启动并刷新目录。",
                    style = MCode.typography.footnote,
                    color = colors.textTertiary,
                )
            }
        }
    }

    if (pickerOpen) {
        AlertDialog(
            onDismissRequest = { pickerOpen = false },
            containerColor = colors.surfaceRaised,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text("选择 OpenCode 提供商", style = MCode.typography.title2) },
            text = {
                if (providers.isEmpty()) {
                    Text(
                        text = "没有可选择的提供商。请先确认运行时已连接并刷新目录。",
                        style = MCode.typography.callout,
                    )
                } else {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = 460.dp)
                                .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        providers.forEach { provider ->
                            val connected = provider.id in connectedIds
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            pickerOpen = false
                                            settingsViewModel.openProviderAuth(provider.id)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = provider.name.ifBlank { provider.id },
                                        style = MCode.typography.bodyStrong,
                                        color = colors.textPrimary,
                                    )
                                    Text(
                                        text = if (connected) "${provider.id} · 已连接" else provider.id,
                                        style = MCode.typography.caption,
                                        color = if (connected) colors.success else colors.textTertiary,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pickerOpen = false }) { Text("关闭", color = colors.accent) }
            },
        )
    }

    state.providerAuthDialog?.let { dialog ->
        V1ProviderAuthDialog(
            state = dialog,
            onSelectMethod = settingsViewModel::selectProviderAuthMethod,
            onInputChange = settingsViewModel::updateProviderAuthInput,
            onApiKeyChange = settingsViewModel::updateProviderApiKey,
            onSubmit = settingsViewModel::submitProviderAuth,
            onCompleteCode = settingsViewModel::completeProviderOAuth,
            onDismiss = settingsViewModel::dismissProviderAuth,
        )
    }
}

@Composable
internal fun V1ProviderAuthDialog(
    state: ProviderAuthDialogState,
    onSelectMethod: (Int) -> Unit,
    onInputChange: (String, String) -> Unit,
    onApiKeyChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onCompleteCode: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MCode.colors
    val context = LocalContext.current
    val authorization = state.authorization
    var code by remember(authorization?.url) { mutableStateOf("") }
    val cancellable = !state.isSubmitting || authorization?.method == "auto"

    LaunchedEffect(authorization?.url) {
        authorization?.url?.takeIf(String::isNotBlank)?.let { url -> UrlLauncher.openUrl(context, url) }
    }

    AlertDialog(
        onDismissRequest = { if (!state.isSubmitting) onDismiss() },
        containerColor = colors.surfaceRaised,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = {
            Text(
                if (state.providerId == OPENCODE_GO_PROVIDER_ID) "登录 ${state.providerName}" else "连接 ${state.providerName}",
                style = MCode.typography.title2,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when {
                    authorization != null -> {
                        Text(authorization.instructions, style = MCode.typography.callout)
                        confirmationCode(authorization.instructions)?.let { confirmation ->
                            Text(
                                text = "确认码：$confirmation",
                                style = MCode.typography.bodyStrong,
                                color = colors.textPrimary,
                            )
                        }
                        if (authorization.method == "code") {
                            OutlinedTextField(
                                value = code,
                                onValueChange = { code = it },
                                label = { Text("授权码") },
                                singleLine = true,
                                enabled = !state.isSubmitting,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            Text(
                                text = "请在浏览器完成登录，本页会自动继续。",
                                style = MCode.typography.footnote,
                                color = colors.textSecondary,
                            )
                            if (authorization.url.isNotBlank()) {
                                MPillButton(
                                    text = "重新打开浏览器",
                                    onClick = { UrlLauncher.openUrl(context, authorization.url) },
                                )
                            }
                        }
                    }
                    state.methodIndex == null -> {
                        Text("选择登录方式", style = MCode.typography.callout)
                        state.methods.forEachIndexed { index, method ->
                            MPillButton(
                                text = method.label,
                                onClick = { onSelectMethod(index) },
                                enabled = !state.isSubmitting,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    else -> {
                        val method = state.selectedMethod
                        state.visiblePrompts.forEach { prompt ->
                            if (prompt.type == "select") {
                                Text(prompt.message, style = MCode.typography.subhead)
                                prompt.options.forEach { option ->
                                    MPillButton(
                                        text = if (state.inputs[prompt.key] == option.value) "✓ ${option.label}" else option.label,
                                        onClick = { onInputChange(prompt.key, option.value) },
                                        selected = state.inputs[prompt.key] == option.value,
                                        enabled = !state.isSubmitting,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            } else {
                                OutlinedTextField(
                                    value = state.inputs[prompt.key].orEmpty(),
                                    onValueChange = { onInputChange(prompt.key, it) },
                                    label = { Text(prompt.message) },
                                    placeholder = prompt.placeholder?.let { value -> { Text(value) } },
                                    singleLine = true,
                                    enabled = !state.isSubmitting,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        if (method?.type == "api") {
                            OutlinedTextField(
                                value = state.apiKey,
                                onValueChange = onApiKeyChange,
                                label = { Text("API Key") },
                                singleLine = true,
                                enabled = !state.isSubmitting,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (state.providerId == OPENCODE_GO_PROVIDER_ID) {
                                Text(
                                    text = "在 OpenCode 控制台获取 API Key 后填入；密钥仅保存在本机并同步到 OpenCode 运行时。",
                                    style = MCode.typography.footnote,
                                    color = colors.textTertiary,
                                )
                            }
                        }
                    }
                }
                if (state.failed) {
                    Text(
                        text = state.error ?: "连接失败，请检查凭据或网络后重试。",
                        style = MCode.typography.footnote,
                        color = colors.error,
                    )
                }
                if (state.isSubmitting) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = colors.accent, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("正在连接…", style = MCode.typography.footnote, color = colors.textSecondary)
                    }
                }
            }
        },
        confirmButton = {
            when {
                authorization?.method == "code" ->
                    MPillButton(
                        text = "继续",
                        onClick = { onCompleteCode(code) },
                        enabled = code.isNotBlank() && !state.isSubmitting,
                        selected = true,
                    )
                authorization != null -> Unit
                state.methodIndex != null ->
                    MPillButton(
                        text = if (state.providerId == OPENCODE_GO_PROVIDER_ID) "登录" else "继续",
                        onClick = onSubmit,
                        enabled =
                            state.promptsComplete &&
                                (state.selectedMethod?.type != "api" || state.apiKey.isNotBlank()) &&
                                !state.isSubmitting,
                        selected = true,
                    )
                else -> Unit
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = cancellable) {
                Text("取消", color = colors.textSecondary)
            }
        },
    )
}

private fun confirmationCode(instructions: String): String? {
    val marker = instructions.substringAfterLast(':', missingDelimiterValue = "").trim()
    return marker.takeIf { candidate ->
        candidate.isNotBlank() && candidate.length <= 32 && candidate.none(Char::isWhitespace)
    }
}
