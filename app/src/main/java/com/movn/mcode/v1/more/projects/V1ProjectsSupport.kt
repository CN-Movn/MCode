package com.movn.mcode.v1.more.projects

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MEmptyState
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MIconTile
import com.movn.mcode.core.designsystem.component.MListRow
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.component.MPrimaryButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.v1.components.AgentBrandBadge
import com.yugahashimoto.andcode.BuildConfig
import com.yugahashimoto.andcode.core.storage.DeviceStorageAccess
import com.yugahashimoto.andcode.feature.workspace.FolderPickerState
import com.yugahashimoto.andcode.feature.workspace.WorkspaceFolders
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.LocalRuntimeStatus
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.runtime.RuntimeType
import com.yugahashimoto.andcode.data.connection.ConnectionProfile

internal data class ProjectFeedback(
    val tone: MBannerTone,
    val message: String,
)

internal data class RuntimePresentation(
    val name: String,
    val typeLabel: String,
    val stateLabel: String,
    val detail: String,
    val tone: MBannerTone?,
    val selectable: Boolean,
    val agent: LocalAgent?,
)

internal fun runtimePresentation(
    target: RuntimeTarget,
    state: RuntimeState,
    localStatus: LocalRuntimeStatus,
    remoteBaseUrl: String?,
): RuntimePresentation {
    val isRemote = target.type == RuntimeType.REMOTE
    val typeLabel = if (isRemote) "远程" else "本机"
    val name =
        when (target.agent) {
            LocalAgent.OPEN_CODE -> "OpenCode"
            LocalAgent.ANTIGRAVITY -> "Antigravity"
            LocalAgent.CODEX -> "Codex"
            null -> target.displayName
        }
    val remoteSuffix = remoteBaseUrl?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()

    if (!isRemote && target.agent == LocalAgent.OPEN_CODE) {
        return when (localStatus) {
            LocalRuntimeStatus.NotInstalled ->
                RuntimePresentation(
                    name = name,
                    typeLabel = typeLabel,
                    stateLabel = "未安装",
                    detail = "本机运行环境尚未安装，无法使用该运行时。",
                    tone = MBannerTone.WARNING,
                    selectable = false,
                    agent = target.agent,
                )
            is LocalRuntimeStatus.Installing ->
                RuntimePresentation(
                    name = name,
                    typeLabel = typeLabel,
                    stateLabel = "安装中",
                    detail = "正在安装本机环境：${localStatus.step}",
                    tone = MBannerTone.INFO,
                    selectable = false,
                    agent = target.agent,
                )
            is LocalRuntimeStatus.Updating ->
                RuntimePresentation(
                    name = name,
                    typeLabel = typeLabel,
                    stateLabel = "更新中",
                    detail = "正在更新 ${localStatus.currentVersion} → ${localStatus.targetVersion}：${localStatus.step}",
                    tone = MBannerTone.INFO,
                    selectable = false,
                    agent = target.agent,
                )
            is LocalRuntimeStatus.Ready ->
                when (state) {
                    is RuntimeState.Connected ->
                        RuntimePresentation(
                            name = name,
                            typeLabel = typeLabel,
                            stateLabel = "已连接",
                            detail = "本机 OpenCode ${state.version} 已就绪。",
                            tone = null,
                            selectable = true,
                            agent = target.agent,
                        )
                    RuntimeState.Connecting ->
                        RuntimePresentation(
                            name = name,
                            typeLabel = typeLabel,
                            stateLabel = "连接中",
                            detail = "正在启动本机 OpenCode…",
                            tone = MBannerTone.INFO,
                            selectable = true,
                            agent = target.agent,
                        )
                    is RuntimeState.Failed ->
                        RuntimePresentation(
                            name = name,
                            typeLabel = typeLabel,
                            stateLabel = "启动失败",
                            detail = compactRuntimeMessage(state.message),
                            tone = MBannerTone.ERROR,
                            selectable = true,
                            agent = target.agent,
                        )
                    is RuntimeState.Unavailable ->
                        RuntimePresentation(
                            name = name,
                            typeLabel = typeLabel,
                            stateLabel = "不可用",
                            detail = state.reason.ifBlank { "本机运行环境当前不可用。" },
                            tone = MBannerTone.WARNING,
                            selectable = true,
                            agent = target.agent,
                        )
                    RuntimeState.Disconnected ->
                        RuntimePresentation(
                            name = name,
                            typeLabel = typeLabel,
                            stateLabel = "已就绪",
                            detail = "本机 OpenCode ${localStatus.version} 已安装，将在需要时启动。",
                            tone = null,
                            selectable = true,
                            agent = target.agent,
                        )
                }
            is LocalRuntimeStatus.Broken ->
                RuntimePresentation(
                    name = name,
                    typeLabel = typeLabel,
                    stateLabel = "环境异常",
                    detail = compactRuntimeMessage(localStatus.reason),
                    tone = MBannerTone.ERROR,
                    selectable = false,
                    agent = target.agent,
                )
            is LocalRuntimeStatus.UnsupportedAbi ->
                RuntimePresentation(
                    name = name,
                    typeLabel = typeLabel,
                    stateLabel = "不支持",
                    detail = "当前设备 CPU 架构（${localStatus.abi}）不受支持。",
                    tone = MBannerTone.ERROR,
                    selectable = false,
                    agent = target.agent,
                )
        }
    }

    return when (state) {
        is RuntimeState.Connected ->
            RuntimePresentation(
                name = name,
                typeLabel = typeLabel,
                stateLabel = "已连接",
                detail =
                    if (isRemote) {
                        "已连接${remoteSuffix} · 版本 ${state.version}"
                    } else {
                        "版本 ${state.version}，连接正常。"
                    },
                tone = null,
                selectable = true,
                agent = target.agent,
            )
        RuntimeState.Connecting ->
            RuntimePresentation(
                name = name,
                typeLabel = typeLabel,
                stateLabel = "连接中",
                detail = if (isRemote) "正在连接$remoteSuffix…" else "正在连接本机代理…",
                tone = MBannerTone.INFO,
                selectable = isRemote,
                agent = target.agent,
            )
        RuntimeState.Disconnected ->
            RuntimePresentation(
                name = name,
                typeLabel = typeLabel,
                stateLabel = "未连接",
                detail =
                    if (isRemote) {
                        "尚未连接$remoteSuffix；选择后将尝试连接。"
                    } else {
                        "尚未连接，安装并登录后可使用。"
                    },
                tone = MBannerTone.WARNING,
                selectable = isRemote,
                agent = target.agent,
            )
        is RuntimeState.Failed ->
            RuntimePresentation(
                name = name,
                typeLabel = typeLabel,
                stateLabel = "连接失败",
                detail = compactRuntimeMessage(state.message),
                tone = MBannerTone.ERROR,
                selectable = isRemote,
                agent = target.agent,
            )
        is RuntimeState.Unavailable ->
            RuntimePresentation(
                name = name,
                typeLabel = typeLabel,
                stateLabel = if (isRemote) "不可用" else "未安装",
                detail =
                    state.reason.ifBlank {
                        if (isRemote) "该远程连接当前不可用。" else "该本机代理尚未安装。"
                    },
                tone = MBannerTone.WARNING,
                selectable = isRemote,
                agent = target.agent,
            )
    }
}

internal fun compactRuntimeMessage(message: String): String {
    val firstUsefulLine =
        message.lineSequence()
            .map(String::trim)
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
    val compact = firstUsefulLine.take(160)
    return when {
        compact.isBlank() -> "运行时出现问题，请稍后重试。"
        compact.length < firstUsefulLine.length -> "$compact…"
        else -> compact
    }
}

/** Official agent brand badge for local agents; neutral device glyph for remote/unknown targets. */
@Composable
internal fun RuntimeTargetGlyph(
    target: RuntimeTarget,
    tint: Color,
    size: Dp = 40.dp,
) {
    val agent = target.agent
    if (agent != null) {
        AgentBrandBadge(
            agent = agent,
            contentDescription = null,
            size = size,
        )
    } else {
        MIconTile(
            icon = if (target.type == RuntimeType.REMOTE) Icons.Rounded.Computer else Icons.Rounded.PhoneAndroid,
            tint = tint,
            size = size,
            iconSize = if (size >= 40.dp) 22.dp else 20.dp,
        )
    }
}

internal fun connectionProfileTitle(profile: ConnectionProfile): String =
    profile.name.ifBlank { profile.baseUrl.ifBlank { profile.id.take(8) } }

@Composable
internal fun V1SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailingText: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val colors = MCode.colors
    Row(
        modifier = modifier.fillMaxWidth().padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = title,
            style = MCode.typography.title3,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        if (!trailingText.isNullOrBlank()) {
            Text(
                text = trailingText,
                style = MCode.typography.footnote,
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
        action?.invoke()
    }
}

@Composable
internal fun V1ConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String? = "取消",
    confirmEnabled: Boolean = true,
    destructive: Boolean = false,
    busy: Boolean = false,
    extraContent: (@Composable () -> Unit)? = null,
) {
    val colors = MCode.colors
    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(MCode.radii.lg),
                color = colors.surfaceRaised,
                contentColor = colors.textPrimary,
                border = BorderStroke(1.dp, colors.cardBorder),
                shadowElevation = 6.dp,
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text(
                        text = title,
                        style = MCode.typography.title3,
                        color = colors.textPrimary,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = body,
                        style = MCode.typography.callout,
                        color = colors.textSecondary,
                    )
                    if (extraContent != null) {
                        Spacer(Modifier.height(12.dp))
                        extraContent()
                    }
                    if (busy) {
                        Spacer(Modifier.height(14.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = colors.accent,
                                strokeWidth = 2.dp,
                            )
                            Text(
                                text = "正在处理，请稍候…",
                                style = MCode.typography.footnote,
                                color = colors.textSecondary,
                            )
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (dismissLabel != null) {
                            MPillButton(
                                text = dismissLabel,
                                onClick = onDismiss,
                                enabled = !busy,
                            )
                        }
                        if (destructive) {
                            V1DestructivePill(
                                text = confirmLabel,
                                onClick = onConfirm,
                                enabled = confirmEnabled && !busy,
                            )
                        } else {
                            MPrimaryButton(
                                text = confirmLabel,
                                onClick = onConfirm,
                                enabled = confirmEnabled,
                                loading = busy,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun V1DestructivePill(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean,
) {
    val colors = MCode.colors
    val interaction = remember { MutableInteractionSource() }
    Surface(
        modifier =
            Modifier
                .defaultMinSize(minHeight = MCode.sizes.touchTarget)
                .alpha(if (enabled) 1f else 0.38f)
                .clip(RoundedCornerShape(MCode.radii.full))
                .clickable(
                    interactionSource = interaction,
                    indication = ripple(),
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ),
        shape = RoundedCornerShape(MCode.radii.full),
        color = colors.error,
        contentColor = colors.onAccent,
    ) {
        Box(
            modifier =
                Modifier
                    .padding(horizontal = 20.dp)
                    .defaultMinSize(minHeight = MCode.sizes.touchTarget),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MCode.typography.bodyStrong,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun rememberDeviceStorageRequester(onResult: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val access = remember(context) { DeviceStorageAccess(context) }
    val latestOnResult by rememberUpdatedState(onResult)
    val settingsLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            latestOnResult()
        }
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            latestOnResult()
        }
    return {
        val permission = access.runtimePermissions().firstOrNull()
        if (permission != null) {
            permissionLauncher.launch(permission)
        } else {
            runCatching { settingsLauncher.launch(access.settingsIntent()) }
                .onFailure { runCatching { settingsLauncher.launch(access.settingsFallbackIntent()) } }
        }
    }
}

@Composable
internal fun V1FolderPickerScreen(
    picker: FolderPickerState,
    onOpenChild: (String) -> Unit,
    onUp: () -> Unit,
    onRefresh: () -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    onOpenDeviceStorage: () -> Unit,
    onDeviceStorageAccessChanged: () -> Unit,
) {
    val colors = MCode.colors
    val requestDeviceStorage = rememberDeviceStorageRequester(onDeviceStorageAccessChanged)
    var showStorageWarning by remember { mutableStateOf(false) }
    val atRoot = picker.path == WorkspaceFolders.GUEST_ROOT
    val title = if (picker.setAsDefault) "选择默认工作区" else "添加项目"

    BackHandler(onBack = onDismiss)

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MFloatingIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
                onClick = onDismiss,
            )
            Text(
                text = title,
                style = MCode.typography.title2,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            )
            MFloatingIconButton(
                icon = Icons.Rounded.Refresh,
                contentDescription = "刷新文件夹",
                onClick = onRefresh,
                enabled = !picker.unavailable && !picker.isLoading,
            )
        }

        if (picker.unavailable) {
            MEmptyState(
                icon = Icons.Rounded.FolderOff,
                title = "无法浏览本机文件夹",
                body = "本机运行环境尚未安装或不可用，安装本地环境后才能在这里选择已有文件夹。",
                modifier = Modifier.weight(1f),
                actionLabel = "返回",
                onAction = onDismiss,
            )
        } else {
            MCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "当前位置（选择的是这个文件夹本身）",
                            style = MCode.typography.caption,
                            color = colors.textSecondary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text =
                                if (picker.path == WorkspaceFolders.DEVICE_STORAGE_PATH) {
                                    "${picker.path}（手机存储）"
                                } else {
                                    picker.path
                                },
                            style = MCode.typography.mono,
                            color = colors.textPrimary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    MFloatingIconButton(
                        icon = Icons.Rounded.ArrowUpward,
                        contentDescription = "上一级",
                        onClick = onUp,
                        enabled = !atRoot && !picker.isLoading,
                    )
                }
            }

            if (picker.isLoading) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = colors.accent,
                        strokeWidth = 2.dp,
                    )
                    Text(
                        text = "正在读取文件夹…",
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!atRoot) {
                    item(key = "folder-picker-up") {
                        FolderPickerRow(
                            icon = Icons.Rounded.ArrowUpward,
                            label = "上一级",
                            onClick = onUp,
                        )
                    }
                }
                if (picker.deviceStorageAvailable &&
                    picker.path != WorkspaceFolders.DEVICE_STORAGE_PATH &&
                    !picker.path.startsWith("${WorkspaceFolders.DEVICE_STORAGE_PATH}/")
                ) {
                    item(key = "folder-picker-device-storage") {
                        FolderPickerRow(
                            icon = Icons.Rounded.PhoneAndroid,
                            label = "手机存储",
                            subtitle = WorkspaceFolders.DEVICE_STORAGE_PATH,
                            onClick = onOpenDeviceStorage,
                        )
                    }
                }
                if (!BuildConfig.IS_PLAY_DISTRIBUTION && atRoot && !picker.deviceStorageAvailable) {
                    item(key = "folder-picker-storage-access") {
                        MCard(
                            onClick = { showStorageWarning = true },
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                MIconTile(
                                    icon = Icons.Rounded.PhoneAndroid,
                                    tint = colors.categoryFiles,
                                    size = 36.dp,
                                    iconSize = 20.dp,
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "开启手机存储访问",
                                        style = MCode.typography.bodyStrong,
                                        color = colors.textPrimary,
                                    )
                                    Text(
                                        text = "授权后可直接浏览手机 Download、Documents 等文件夹。",
                                        style = MCode.typography.footnote,
                                        color = colors.textSecondary,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
                items(picker.directories, key = { name -> "dir-$name" }) { name ->
                    val label =
                        when {
                            atRoot && name == "sdcard" -> "手机存储"
                            atRoot && name == "workspace" -> "应用工作区"
                            atRoot && name == "storage" -> "存储卷"
                            else -> name
                        }
                    val icon =
                        if (atRoot && name == "sdcard") {
                            Icons.Rounded.PhoneAndroid
                        } else {
                            Icons.Rounded.Folder
                        }
                    FolderPickerRow(
                        icon = icon,
                        label = label,
                        onClick = { onOpenChild(name) },
                    )
                }
                if (picker.directories.isEmpty() && !picker.isLoading) {
                    item(key = "folder-picker-empty") {
                        Text(
                            text = "这个文件夹中没有子文件夹，可以直接选择当前文件夹。",
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MPrimaryButton(
                    text = if (picker.setAsDefault) "设为默认工作区" else "选择此文件夹",
                    onClick = onConfirm,
                    enabled = !picker.unavailable && !atRoot && !picker.isLoading,
                    leadingIcon = Icons.Rounded.Folder.takeIf { !picker.setAsDefault },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showStorageWarning) {
        V1ConfirmDialog(
            title = "允许访问手机存储？",
            body = "MCode 将申请“所有文件访问权限”，用于浏览并读取你主动选择的工作区文件夹（例如 Download、Documents）。该权限不会在后台自动读取你的文件。",
            confirmLabel = "继续授权",
            onConfirm = {
                showStorageWarning = false
                requestDeviceStorage()
            },
            onDismiss = { showStorageWarning = false },
        )
    }
}

@Composable
private fun FolderPickerRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    subtitle: String? = null,
) {
    val colors = MCode.colors
    MCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
    ) {
        MListRow(
            title = label,
            subtitle = subtitle,
            leading = {
                MIconTile(
                    icon = icon,
                    tint = colors.categoryProject,
                    size = 36.dp,
                    iconSize = 20.dp,
                )
            },
            trailing = {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            },
        )
    }
}

internal fun formatWorkspaceName(path: String): String =
    WorkspaceFolders.displayName(WorkspaceFolders.canonicalGuestPath(path))


