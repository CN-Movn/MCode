package com.movn.mcode.v1.more.terminal

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import com.movn.mcode.core.designsystem.component.MBadge
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.designsystem.theme.MCodeTheme
import com.movn.mcode.core.designsystem.theme.mcodeDarkThemeForLegacyPreference
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.feature.terminal.DevServer
import com.yugahashimoto.andcode.feature.terminal.DevServerStatus
import com.yugahashimoto.andcode.feature.terminal.StyledLine
import com.yugahashimoto.andcode.feature.terminal.TerminalKey
import com.yugahashimoto.andcode.feature.terminal.TerminalStyle
import com.yugahashimoto.andcode.feature.terminal.TerminalTextCopy
import com.yugahashimoto.andcode.feature.workspace.TerminalFailure
import com.yugahashimoto.andcode.feature.workspace.TerminalStatus
import com.yugahashimoto.andcode.feature.workspace.TerminalUiState
import com.yugahashimoto.andcode.feature.workspace.TerminalViewModel
import kotlinx.coroutines.launch
import java.util.UUID

private val OutputHorizontalPadding = 10.dp

@Composable
fun V1TerminalRoute(
    app: AndCodeApplication,
    initialDirectory: String? = null,
    initialCommand: String? = null,
    onBack: () -> Unit,
    onOpenServer: ((String) -> Unit)? = null,
) {
    val preferences by app.preferences.state.collectAsState()
    val instanceKey = rememberSaveable { UUID.randomUUID().toString() }
    val factory =
        remember(app, initialDirectory, initialCommand) {
            V1TerminalViewModelFactory {
                TerminalViewModel(
                    sessions = app.terminalSessions,
                    runtimeWork = app.runtimeWork,
                    startDirectory = initialDirectory,
                    initialCommand = initialCommand,
                )
            }
        }
    val terminalViewModel: TerminalViewModel =
        viewModel(
            key = "v1-terminal-$instanceKey",
            factory = factory,
        )
    val state by terminalViewModel.state.collectAsState()
    val owner = LocalViewModelStoreOwner.current
    val context = LocalContext.current
    DisposableEffect(terminalViewModel, owner) {
        onDispose {
            val changingConfigurations = context.findActivity()?.isChangingConfigurations == true
            if (owner !is NavBackStackEntry && !changingConfigurations) {
                terminalViewModel.close()
            }
        }
    }
    MCodeTheme(
        darkTheme = mcodeDarkThemeForLegacyPreference(preferences.theme, isSystemInDarkTheme()),
        uiFontSize = preferences.uiFontSize,
        codeFontSize = preferences.codeFontSize,
    ) {
        V1TerminalScreen(
            state = state,
            directory = initialDirectory,
            onOpen = terminalViewModel::open,
            onInputChange = terminalViewModel::updateInput,
            onSubmit = terminalViewModel::submit,
            onKey = terminalViewModel::sendKey,
            onPaste = terminalViewModel::paste,
            onRestart = terminalViewModel::restart,
            onClear = terminalViewModel::clear,
            onClose = {
                terminalViewModel.close()
                onBack()
            },
            onBack = onBack,
            onOpenServer = onOpenServer,
        )
    }
}

private data class TerminalBanner(
    val title: String,
    val text: String,
    val tone: MBannerTone,
    val actionLabel: String?,
)

@Composable
private fun V1TerminalScreen(
    state: TerminalUiState,
    directory: String?,
    onOpen: (Int, Int) -> Unit,
    onInputChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onKey: (TerminalKey) -> Unit,
    onPaste: (String) -> Unit,
    onRestart: () -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit,
    onBack: () -> Unit,
    onOpenServer: ((String) -> Unit)?,
) {
    val colors = MCode.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val running = state.status == TerminalStatus.RUNNING
    var followOutput by remember { mutableStateOf(true) }
    var selectMode by remember { mutableStateOf(false) }
    val monoStyle = MCode.typography.mono
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        TerminalTopBar(
            state = state,
            directory = directory,
            onBack = onBack,
            onClose = onClose,
        )
        TerminalStatusRow(
            state = state,
            selectMode = selectMode,
            onToggleSelect = { selectMode = !selectMode },
            onRestart = {
                selectMode = false
                followOutput = true
                onRestart()
            },
            onCopyAll = {
                val copied = TerminalTextCopy.plainOutput(state.lines)
                if (copied.text.isEmpty()) {
                    Toast.makeText(context, "没有可复制的内容", Toast.LENGTH_SHORT).show()
                } else {
                    clipboard.setText(AnnotatedString(copied.text))
                    val message =
                        if (copied.truncated) {
                            "已复制最近 ${copied.lineCount} 行"
                        } else {
                            "已复制终端输出"
                        }
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            },
            onClear = {
                selectMode = false
                followOutput = true
                onClear()
            },
        )
        val banner = terminalStatusBanner(state)
        if (banner != null) {
            MInlineBanner(
                title = banner.title,
                text = banner.text,
                tone = banner.tone,
                actionLabel = banner.actionLabel,
                onAction =
                    if (banner.actionLabel != null) {
                        {
                            selectMode = false
                            followOutput = true
                            onRestart()
                        }
                    } else {
                        null
                    },
                modifier =
                    Modifier.padding(
                        horizontal = MCode.spacing.screenHorizontal,
                        vertical = 4.dp,
                    ),
            )
        }
        TerminalServers(servers = state.servers, onOpenServer = onOpenServer)
        TerminalOutput(
            state = state,
            monoStyle = monoStyle,
            followOutput = followOutput,
            selectMode = selectMode,
            onFollowOutputChange = { followOutput = it },
            onCopyLine = { line ->
                val text = TerminalTextCopy.plainLine(line)
                if (text.isNotEmpty()) {
                    clipboard.setText(AnnotatedString(text))
                    Toast.makeText(context, "已复制该行", Toast.LENGTH_SHORT).show()
                }
            },
            onOpen = onOpen,
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = MCode.spacing.screenHorizontal, vertical = MCode.spacing.xs),
        )
        TerminalKeyRow(
            enabled = running,
            onKey = { key ->
                selectMode = false
                followOutput = true
                onKey(key)
            },
            onSubmit = {
                selectMode = false
                followOutput = true
                onSubmit()
            },
            onPaste = {
                val text = clipboard.getText()?.text.orEmpty()
                if (text.isEmpty()) {
                    Toast.makeText(context, "剪贴板为空", Toast.LENGTH_SHORT).show()
                } else {
                    selectMode = false
                    followOutput = true
                    onPaste(text)
                }
            },
        )
        TerminalInputBar(
            value = state.currentInput,
            enabled = running,
            onValueChange = onInputChange,
            onSubmit = {
                selectMode = false
                followOutput = true
                onSubmit()
            },
        )
    }
}

@Composable
private fun TerminalTopBar(
    state: TerminalUiState,
    directory: String?,
    onBack: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = MCode.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = MCode.spacing.md, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MFloatingIconButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "返回",
            onClick = onBack,
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text("终端", style = MCode.typography.title2, color = colors.textPrimary, maxLines = 1)
            Text(
                text = directory?.takeIf { it.isNotBlank() } ?: "默认目录（沙箱主目录）",
                style = MCode.typography.footnote,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val (label, tint) = terminalStatusBadge(state.status)
        MBadge(
            text = label,
            tint = tint,
            container = tint.copy(alpha = if (colors.isDark) 0.2f else 0.12f),
        )
        Spacer(Modifier.width(8.dp))
        MFloatingIconButton(
            icon = Icons.Default.Close,
            contentDescription = "关闭终端",
            onClick = onClose,
        )
    }
}

@Composable
private fun terminalStatusBadge(status: TerminalStatus): Pair<String, Color> {
    val colors = MCode.colors
    return when (status) {
        TerminalStatus.IDLE -> "准备中" to colors.accent
        TerminalStatus.STARTING -> "启动中" to colors.accent
        TerminalStatus.RUNNING -> "运行中" to colors.success
        TerminalStatus.EXITED -> "已结束" to colors.warning
        TerminalStatus.FAILED -> "启动失败" to colors.error
    }
}

@Composable
private fun terminalStatusBanner(state: TerminalUiState): TerminalBanner? =
    when (state.status) {
        TerminalStatus.IDLE, TerminalStatus.STARTING ->
            TerminalBanner(
                title = "正在启动终端会话",
                text = "正在准备本地 Linux 环境中的交互式 Shell…",
                tone = MBannerTone.INFO,
                actionLabel = null,
            )
        TerminalStatus.RUNNING -> null
        TerminalStatus.EXITED ->
            TerminalBanner(
                title = "会话已结束",
                text = "Shell 已退出，退出码：${state.exitCode ?: 0}。",
                tone = MBannerTone.WARNING,
                actionLabel = "重新启动",
            )
        TerminalStatus.FAILED ->
            when (state.failure) {
                TerminalFailure.NOT_INSTALLED ->
                    TerminalBanner(
                        title = "本地运行时未安装",
                        text = "终端依赖本地 Linux 环境。请先在“环境”页面安装运行时，然后重试。",
                        tone = MBannerTone.ERROR,
                        actionLabel = "重试",
                    )
                TerminalFailure.START_FAILED, null ->
                    TerminalBanner(
                        title = "终端启动失败",
                        text = state.failureDetail?.takeIf { it.isNotBlank() } ?: "无法启动终端会话。",
                        tone = MBannerTone.ERROR,
                        actionLabel = "重试",
                    )
            }
    }

@Composable
private fun TerminalStatusRow(
    state: TerminalUiState,
    selectMode: Boolean,
    onToggleSelect: () -> Unit,
    onRestart: () -> Unit,
    onCopyAll: () -> Unit,
    onClear: () -> Unit,
) {
    val canRestart = state.status == TerminalStatus.EXITED || state.status == TerminalStatus.FAILED
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = MCode.spacing.screenHorizontal),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MPillButton(
            text = if (selectMode) "完成选择" else "选择文本",
            onClick = onToggleSelect,
            selected = selectMode,
            leadingIcon = Icons.Default.SelectAll,
        )
        MPillButton(
            text = "复制全部",
            onClick = onCopyAll,
            leadingIcon = Icons.Default.ContentCopy,
        )
        MPillButton(
            text = "清空",
            onClick = onClear,
            enabled = state.lines.any { it.text.isNotEmpty() },
            leadingIcon = Icons.Default.DeleteSweep,
        )
        if (canRestart) {
            MPillButton(
                text = "重新启动",
                onClick = onRestart,
                leadingIcon = Icons.Default.Refresh,
                selected = true,
            )
        }
    }
}

@Composable
private fun TerminalServers(
    servers: List<DevServer>,
    onOpenServer: ((String) -> Unit)?,
) {
    if (servers.isEmpty()) return
    val colors = MCode.colors
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = MCode.spacing.screenHorizontal, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("本地服务", style = MCode.typography.caption, color = colors.textSecondary)
        servers.forEach { server ->
            val running = server.status == DevServerStatus.RUNNING
            if (running && onOpenServer != null) {
                MPillButton(
                    text = "打开 :${server.port}",
                    onClick = { onOpenServer(server.url) },
                    selected = true,
                )
            } else {
                MBadge(
                    text = ":${server.port} ${if (running) "运行中" else "已停止"}",
                    tint = if (running) colors.success else colors.textSecondary,
                    container = if (running) colors.successSoft else colors.surfaceStrong,
                )
            }
        }
    }
}

@Composable
private fun TerminalOutput(
    state: TerminalUiState,
    monoStyle: TextStyle,
    followOutput: Boolean,
    selectMode: Boolean,
    onFollowOutputChange: (Boolean) -> Unit,
    onCopyLine: (StyledLine) -> Unit,
    onOpen: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    val listState = rememberLazyListState()
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val cell = remember(density, monoStyle) { measurer.measure("M", monoStyle).size }
    val horizontalPaddingPx = with(density) { OutputHorizontalPadding.toPx() } * 2
    var gridSize by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var viewportHeightPx by remember { mutableStateOf(0) }
    val shape = RoundedCornerShape(MCode.radii.md)

    LaunchedEffect(gridSize) {
        val (columns, rows) = gridSize ?: return@LaunchedEffect
        onOpen(columns, rows)
    }
    LaunchedEffect(listState) {
        var dragging = false
        launch {
            listState.interactionSource.interactions.collect {
                if (it is DragInteraction.Start) dragging = true
            }
        }
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (!scrolling && dragging) {
                dragging = false
                onFollowOutputChange(!listState.canScrollForward)
            }
        }
    }
    LaunchedEffect(state.lines, viewportHeightPx, followOutput, selectMode) {
        if (followOutput && !selectMode && state.lines.isNotEmpty()) {
            listState.scrollToItem(state.lines.lastIndex)
        }
    }
    Box(
        modifier =
            modifier
                .clip(shape)
                .background(colors.codeSurface)
                .border(1.dp, colors.cardBorder, shape)
                .onSizeChanged { size ->
                    viewportHeightPx = size.height
                    terminalGridSize(
                        widthPx = size.width,
                        heightPx = size.height,
                        horizontalPaddingPx = horizontalPaddingPx,
                        cellWidthPx = cell.width,
                        cellHeightPx = cell.height,
                    )?.let { measured ->
                        if (measured != gridSize) gridSize = measured
                    }
                },
    ) {
        val blank = state.lines.size <= 1 && state.lines.firstOrNull()?.text.isNullOrEmpty()
        if (blank && state.status != TerminalStatus.RUNNING) {
            val message =
                when (state.status) {
                    TerminalStatus.IDLE, TerminalStatus.STARTING -> "正在启动终端会话…"
                    TerminalStatus.EXITED -> "会话已结束"
                    TerminalStatus.FAILED ->
                        if (state.failure == TerminalFailure.NOT_INSTALLED) {
                            "本地运行时未安装"
                        } else {
                            "终端启动失败"
                        }
                    TerminalStatus.RUNNING -> ""
                }
            Text(
                text = message,
                style = MCode.typography.footnote,
                color = colors.textSecondary,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        val cursorRow = state.cursorRow.takeIf { state.status == TerminalStatus.RUNNING && !selectMode }
        if (selectMode) {
            val plain = remember(selectMode) { TerminalTextCopy.plainOutput(state.lines).text }
            val scrollState = rememberScrollState()
            LaunchedEffect(Unit) { scrollState.scrollTo(scrollState.maxValue) }
            SelectionContainer(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(horizontal = OutputHorizontalPadding, vertical = 8.dp),
            ) {
                Text(
                    text = plain,
                    style = monoStyle,
                    color = colors.textPrimary,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = OutputHorizontalPadding, vertical = 8.dp),
                state = listState,
            ) {
                itemsIndexed(state.lines) { index, line ->
                    Text(
                        text =
                            line.toAnnotatedString(
                                cursorColumn = state.cursorColumn.takeIf { index == cursorRow },
                                defaultForeground = colors.textPrimary,
                                defaultBackground = colors.codeSurface,
                            ),
                        modifier =
                            Modifier.pointerInput(line) {
                                detectTapGestures(onLongPress = { onCopyLine(line) })
                            },
                        style = monoStyle,
                        color = colors.textPrimary,
                        softWrap = false,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                }
            }
        }
    }
}

private fun terminalGridSize(
    widthPx: Int,
    heightPx: Int,
    horizontalPaddingPx: Float,
    cellWidthPx: Int,
    cellHeightPx: Int,
): Pair<Int, Int>? {
    if (cellWidthPx <= 0 || cellHeightPx <= 0) return null
    val columns = ((widthPx - horizontalPaddingPx) / cellWidthPx).toInt()
    val rows = heightPx / cellHeightPx
    return if (columns > 0 && rows > 0) columns to rows else null
}

@Composable
private fun TerminalKeyRow(
    enabled: Boolean,
    onKey: (TerminalKey) -> Unit,
    onSubmit: () -> Unit,
    onPaste: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = MCode.spacing.screenHorizontal),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MPillButton(
            text = "Esc",
            onClick = { onKey(TerminalKey.ESCAPE) },
            enabled = enabled,
            contentDescription = "Esc 键",
        )
        MPillButton(
            text = "Tab",
            onClick = { onKey(TerminalKey.TAB) },
            enabled = enabled,
            contentDescription = "Tab 键",
        )
        MPillButton(
            text = "^C",
            onClick = { onKey(TerminalKey.CTRL_C) },
            enabled = enabled,
            contentDescription = "中断（Ctrl+C）",
        )
        MPillButton(
            text = "^D",
            onClick = { onKey(TerminalKey.CTRL_D) },
            enabled = enabled,
            contentDescription = "结束输入（Ctrl+D）",
        )
        MPillButton(
            text = "←",
            onClick = { onKey(TerminalKey.LEFT) },
            enabled = enabled,
            contentDescription = "左方向键",
        )
        MPillButton(
            text = "↑",
            onClick = { onKey(TerminalKey.UP) },
            enabled = enabled,
            contentDescription = "上方向键",
        )
        MPillButton(
            text = "↓",
            onClick = { onKey(TerminalKey.DOWN) },
            enabled = enabled,
            contentDescription = "下方向键",
        )
        MPillButton(
            text = "→",
            onClick = { onKey(TerminalKey.RIGHT) },
            enabled = enabled,
            contentDescription = "右方向键",
        )
        MPillButton(
            text = "Enter",
            onClick = onSubmit,
            enabled = enabled,
            contentDescription = "回车",
        )
        MPillButton(
            text = "粘贴",
            onClick = onPaste,
            enabled = enabled,
            contentDescription = "粘贴剪贴板",
            leadingIcon = Icons.Default.ContentPaste,
        )
    }
}

@Composable
private fun TerminalInputBar(
    value: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val colors = MCode.colors
    val mono = MCode.typography.mono
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = MCode.spacing.screenHorizontal, vertical = MCode.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier =
                Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(MCode.radii.full))
                    .background(colors.surfaceRaised)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(MCode.radii.full))
                    .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$",
                style = mono.copy(color = colors.accent),
                modifier = Modifier.padding(end = 8.dp),
            )
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(
                        text = if (enabled) "输入命令…" else "会话未运行",
                        style = mono.copy(color = colors.textTertiary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    enabled = enabled,
                    singleLine = true,
                    textStyle = mono.copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.accent),
                    keyboardOptions =
                        KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            imeAction = ImeAction.Send,
                        ),
                    keyboardActions = KeyboardActions(onSend = { if (enabled) onSubmit() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        MFloatingIconButton(
            icon = Icons.AutoMirrored.Filled.Send,
            contentDescription = "发送命令",
            onClick = onSubmit,
            enabled = enabled,
            containerColor = if (enabled) colors.accent else colors.surfaceStrong,
            contentColor = if (enabled) colors.onAccent else colors.textTertiary,
        )
    }
}

private fun StyledLine.toAnnotatedString(
    cursorColumn: Int?,
    defaultForeground: Color,
    defaultBackground: Color,
): AnnotatedString {
    val shown = text.padEnd(maxOf(1, (cursorColumn ?: -1) + 1))
    return buildAnnotatedString {
        append(shown)
        spans.forEach { addStyle(it.style.toSpanStyle(defaultForeground, defaultBackground), it.start, it.end) }
        if (cursorColumn != null) {
            addStyle(SpanStyle(color = defaultBackground, background = defaultForeground), cursorColumn, cursorColumn + 1)
        }
    }
}

private fun TerminalStyle.toSpanStyle(
    defaultForeground: Color,
    defaultBackground: Color,
): SpanStyle {
    val foreground = foreground?.let(::Color)
    val background = background?.let(::Color)
    val textColor = if (inverse) background ?: defaultBackground else foreground
    val backColor = if (inverse) foreground ?: defaultForeground else background
    return SpanStyle(
        color = textColor ?: Color.Unspecified,
        background = backColor ?: Color.Unspecified,
        fontWeight = if (bold) FontWeight.Bold else null,
        fontStyle = if (italic) FontStyle.Italic else null,
        textDecoration = if (underline) TextDecoration.Underline else null,
    )
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

private class V1TerminalViewModelFactory(
    private val creator: () -> TerminalViewModel,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = creator() as T
}
