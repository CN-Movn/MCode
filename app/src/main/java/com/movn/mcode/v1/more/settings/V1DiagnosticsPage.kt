package com.movn.mcode.v1.more.settings

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.StatFs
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.BuildConfig
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.core.diagnostics.CrashLog
import com.yugahashimoto.andcode.runtime.LocalRuntimeStatus
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.local.LocalRuntimeDiagnostics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Diagnostics report built from real device values, the selected runtime's state and
 * [com.yugahashimoto.andcode.runtime.local.LocalRuntimeDiagnosticsCollector] (version, ABI, PIDs,
 * RSS, storage, tools, logs). Supports refresh, clipboard copy and system share.
 */
@Composable
internal fun V1DiagnosticsPage(
    app: AndCodeApplication,
    onBack: () -> Unit,
) {
    val colors = MCode.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val selectedTarget by app.runtimeRegistry.selected.collectAsState()
    val runtimeFlow = remember(selectedTarget) { selectedTarget?.state ?: MutableStateFlow<RuntimeState>(RuntimeState.Disconnected) }
    val runtimeState by runtimeFlow.collectAsState()
    val progressFlow = remember { MutableStateFlow<LocalRuntimeDiagnostics?>(null) }
    var diagnostics by remember { mutableStateOf<LocalRuntimeDiagnostics?>(null) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var refreshToken by remember { mutableIntStateOf(0) }
    var notice by remember { mutableStateOf<SettingsNotice?>(null) }

    val reportTitle = stringResource(R.string.v1_diag_page_title)
    val copiedText = stringResource(R.string.v1_diag_copied)
    val copyFailedText = stringResource(R.string.v1_diag_copy_failed)
    val shareSubject = stringResource(R.string.v1_diag_share_subject)
    val shareChooser = stringResource(R.string.v1_diag_share_chooser)
    val shareFailedText = stringResource(R.string.v1_diag_share_failed)

    LaunchedEffect(progressFlow) {
        progressFlow.collect { progress ->
            if (progress != null) diagnostics = progress
        }
    }
    LaunchedEffect(refreshToken) {
        loading = true
        loadError = null
        runCatching {
            withContext(Dispatchers.IO) {
                app.localRuntimeDiagnosticsCollector.collectForScreen(force = true) { progress ->
                    progressFlow.value = progress
                }
            }
        }.onSuccess { result ->
            diagnostics = result
            loading = false
        }.onFailure { failure ->
            loadError = failure.message?.takeIf(String::isNotBlank)
            loading = false
        }
    }
    LaunchedEffect(notice) {
        val current = notice ?: return@LaunchedEffect
        kotlinx.coroutines.delay(4000)
        if (notice == current) notice = null
    }

    val deviceModel = v1DeviceModelName(Build.MANUFACTURER.orEmpty(), Build.MODEL.orEmpty())
    val androidVersion = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
    val runtimeStateText =
        when (val current = runtimeState) {
            RuntimeState.Disconnected -> stringResource(R.string.v1_diag_disconnected)
            RuntimeState.Connecting -> stringResource(R.string.v1_diag_connecting)
            is RuntimeState.Connected -> stringResource(R.string.v1_diag_connected_version, current.version)
            is RuntimeState.Unavailable -> current.reason
            is RuntimeState.Failed -> current.message
        }
    val connectionStatusText =
        when (runtimeState) {
            is RuntimeState.Connected -> stringResource(R.string.v1_status_connected)
            RuntimeState.Connecting -> stringResource(R.string.v1_diag_connecting)
            else -> stringResource(R.string.v1_diag_disconnected)
        }
    val process = Runtime.getRuntime()
    val heapUsed = (process.totalMemory() - process.freeMemory()).coerceAtLeast(0L)
    val heapMax = process.maxMemory()
    val storageStats =
        remember(refreshToken) {
            runCatching {
                val stat = StatFs(Environment.getDataDirectory().path)
                stat.availableBytes to stat.totalBytes
            }.getOrDefault(0L to 0L)
        }
    val lastCrash = remember(refreshToken) { CrashLog.read(context) }
    val report =
        remember(
            diagnostics,
            runtimeStateText,
            connectionStatusText,
            heapUsed,
            heapMax,
            lastCrash,
            refreshToken,
        ) {
            v1DiagnosticsReport(
                V1DiagnosticsReportInput(
                    appVersion = BuildConfig.VERSION_NAME,
                    versionCode = BuildConfig.VERSION_CODE,
                    buildType = BuildConfig.BUILD_TYPE,
                    packageName = context.packageName,
                    deviceModel = deviceModel,
                    androidVersion = androidVersion,
                    connectionStatus = connectionStatusText,
                    runtimeStatus = runtimeStateText,
                    diagnostics = diagnostics,
                    heapUsedBytes = heapUsed,
                    heapMaxBytes = heapMax,
                    dataAvailableBytes = storageStats.first,
                    dataTotalBytes = storageStats.second,
                    lastCrash = lastCrash,
                ),
            )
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
            V1SettingsTopBar(
                title = reportTitle,
                onBack = onBack,
                actions = {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = colors.accent,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        MFloatingIconButton(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.v1_diag_refresh),
                            onClick = { refreshToken += 1 },
                        )
                    }
                },
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = "intro") {
                    Text(
                        text = stringResource(R.string.v1_diag_intro),
                        style = MCode.typography.callout,
                        color = colors.textSecondary,
                    )
                }
                notice?.let { current ->
                    item(key = "notice") {
                        MInlineBanner(text = current.text, tone = current.tone)
                    }
                }
                loadError?.let { message ->
                    item(key = "load-error") {
                        MInlineBanner(
                            text = message,
                            tone = MBannerTone.ERROR,
                            title = stringResource(R.string.v1_diag_runtime_unavailable),
                        )
                    }
                }
                item(key = "app") {
                    V1SettingsSection(stringResource(R.string.v1_diag_section_app)) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            V1SettingsMetricRow(
                                stringResource(R.string.v1_diag_version),
                                BuildConfig.VERSION_NAME,
                            )
                            V1SettingsMetricRow(
                                stringResource(R.string.v1_diag_version_code),
                                BuildConfig.VERSION_CODE.toString(),
                            )
                            V1SettingsMetricRow(
                                stringResource(R.string.v1_diag_build_type),
                                BuildConfig.BUILD_TYPE,
                            )
                            V1SettingsMetricRow(
                                stringResource(R.string.v1_diag_package),
                                context.packageName,
                            )
                        }
                    }
                }
                item(key = "device") {
                    V1SettingsSection(stringResource(R.string.v1_diag_section_device)) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            V1SettingsMetricRow(stringResource(R.string.v1_diag_model), deviceModel)
                            V1SettingsMetricRow(stringResource(R.string.v1_diag_android), androidVersion)
                        }
                    }
                }
                item(key = "connection") {
                    V1SettingsSection(stringResource(R.string.v1_diag_section_connection)) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            V1SettingsMetricRow(
                                stringResource(R.string.v1_diag_runtime_connection),
                                selectedTarget?.displayName?.takeIf(String::isNotBlank)
                                    ?: selectedTarget?.id?.takeIf(String::isNotBlank)
                                    ?: stringResource(R.string.v1_diag_not_reported),
                            )
                            V1SettingsMetricRow(
                                stringResource(R.string.v1_diag_runtime_state),
                                runtimeStateText,
                            )
                        }
                    }
                }
                item(key = "local-runtime") {
                    V1SettingsSection(stringResource(R.string.v1_diag_section_local_runtime)) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            val current = diagnostics
                            if (current == null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    if (loading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            color = colors.accent,
                                            strokeWidth = 2.dp,
                                        )
                                    }
                                    Text(
                                        text =
                                            stringResource(
                                                if (loading) {
                                                    R.string.v1_diag_loading_runtime
                                                } else {
                                                    R.string.v1_diag_runtime_unavailable
                                                },
                                            ),
                                        style = MCode.typography.footnote,
                                        color = colors.textSecondary,
                                    )
                                }
                            } else {
                                V1SettingsMetricRow(
                                    stringResource(R.string.v1_diag_runtime_status),
                                    localRuntimeStatusLabel(current.status),
                                )
                                V1SettingsMetricRow(
                                    stringResource(R.string.v1_diag_runtime_version),
                                    current.version ?: stringResource(R.string.v1_diag_not_reported),
                                )
                                V1SettingsMetricRow(stringResource(R.string.v1_diag_abi), current.abi)
                                if (current.storageScanning) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.v1_diag_runtime_bytes),
                                            style = MCode.typography.footnote,
                                            color = colors.textSecondary,
                                            modifier = Modifier.weight(1f),
                                        )
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            color = colors.accent,
                                            strokeWidth = 2.dp,
                                        )
                                        Text(
                                            text = stringResource(R.string.v1_diag_storage_scanning),
                                            style = MCode.typography.footnote,
                                            color = colors.textPrimary,
                                        )
                                    }
                                } else {
                                    V1SettingsMetricRow(
                                        stringResource(R.string.v1_diag_runtime_bytes),
                                        v1FormatBytes(current.runtimeBytes),
                                    )
                                }
                                V1SettingsMetricRow(
                                    stringResource(R.string.v1_diag_free_bytes),
                                    v1FormatBytes(current.freeBytes),
                                )
                                val processMetrics = current.process
                                if (processMetrics == null) {
                                    Text(
                                        text = stringResource(R.string.v1_diag_no_process),
                                        style = MCode.typography.footnote,
                                        color = colors.textSecondary,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                } else {
                                    V1SettingsMetricRow(
                                        stringResource(R.string.v1_diag_process_pid),
                                        processMetrics.pid?.toString()
                                            ?: stringResource(R.string.v1_diag_not_reported),
                                    )
                                    V1SettingsMetricRow(
                                        stringResource(R.string.v1_diag_process_rss),
                                        processMetrics.rssBytes?.let(::v1FormatBytes)
                                            ?: stringResource(R.string.v1_diag_not_reported),
                                    )
                                    V1SettingsMetricRow(
                                        stringResource(R.string.v1_diag_process_uptime),
                                        v1FormatDuration(processMetrics.uptimeMillis),
                                    )
                                    if (processMetrics.restartCount > 0) {
                                        V1SettingsMetricRow(
                                            stringResource(R.string.v1_diag_restart_count),
                                            processMetrics.restartCount.toString(),
                                        )
                                    }
                                    processMetrics.lastExitCode?.let { code ->
                                        V1SettingsMetricRow(
                                            stringResource(R.string.v1_diag_last_exit_code),
                                            code.toString(),
                                        )
                                    }
                                    processMetrics.lastExitAtMillis?.let { at ->
                                        V1SettingsMetricRow(
                                            stringResource(R.string.v1_diag_last_exit_at),
                                            formatV1Timestamp(at),
                                        )
                                    }
                                }
                                V1SettingsMetricRow(
                                    stringResource(R.string.v1_diag_collected_at),
                                    formatV1Timestamp(current.collectedAtMillis),
                                )
                            }
                        }
                    }
                }
                val currentDiagnostics = diagnostics
                if (currentDiagnostics != null && currentDiagnostics.tools.isNotEmpty()) {
                    item(key = "tools") {
                        V1SettingsSection(stringResource(R.string.v1_diag_section_tools)) {
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                Text(
                                    text =
                                        stringResource(
                                            if (currentDiagnostics.tools.size > 9) {
                                                R.string.v1_diag_tools_full
                                            } else {
                                                R.string.v1_diag_tools_base
                                            },
                                        ),
                                    style = MCode.typography.footnote,
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(bottom = 4.dp),
                                )
                                currentDiagnostics.tools.forEach { tool ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector =
                                                if (tool.available) {
                                                    Icons.Rounded.CheckCircle
                                                } else {
                                                    Icons.Rounded.ErrorOutline
                                                },
                                            contentDescription = null,
                                            tint = if (tool.available) colors.success else colors.warning,
                                            modifier = Modifier.padding(top = 1.dp).size(16.dp),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text =
                                                    tool.label +
                                                        " · " +
                                                        stringResource(
                                                            if (tool.available) {
                                                                R.string.v1_diag_tool_available
                                                            } else {
                                                                R.string.v1_diag_tool_unavailable
                                                            },
                                                        ),
                                                style = MCode.typography.subhead,
                                                color = colors.textPrimary,
                                            )
                                            if (tool.detail.isNotBlank()) {
                                                Text(
                                                    text = tool.detail,
                                                    style = MCode.typography.footnote,
                                                    color = colors.textSecondary,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (currentDiagnostics != null && currentDiagnostics.logTail.isNotBlank()) {
                    item(key = "log-tail") {
                        V1SettingsSection(stringResource(R.string.v1_diag_log_tail_title)) {
                            SelectionContainer {
                                Text(
                                    text = currentDiagnostics.logTail.takeLast(1800),
                                    style = MCode.typography.mono,
                                    color = colors.textSecondary,
                                    maxLines = 12,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }
                item(key = "memory") {
                    V1SettingsSection(stringResource(R.string.v1_diag_section_memory)) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            V1SettingsMetricRow(
                                stringResource(R.string.v1_diag_heap_used),
                                v1FormatBytes(heapUsed),
                            )
                            V1SettingsMetricRow(
                                stringResource(R.string.v1_diag_heap_max),
                                v1FormatBytes(heapMax),
                            )
                            V1SettingsMetricRow(
                                stringResource(R.string.v1_diag_data_available),
                                v1FormatBytes(storageStats.first),
                            )
                            V1SettingsMetricRow(
                                stringResource(R.string.v1_diag_data_total),
                                v1FormatBytes(storageStats.second),
                            )
                        }
                    }
                }
                item(key = "crash") {
                    MCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.v1_diag_section_crash),
                                style = MCode.typography.title3,
                                color = colors.textPrimary,
                            )
                            if (lastCrash == null) {
                                Text(
                                    text = stringResource(R.string.v1_diag_no_crash),
                                    style = MCode.typography.footnote,
                                    color = colors.textSecondary,
                                )
                            } else {
                                SelectionContainer {
                                    Text(
                                        text = lastCrash.lineSequence().take(14).joinToString("\n"),
                                        style = MCode.typography.mono,
                                        color = colors.textSecondary,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }
                item(key = "actions") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MPillButton(
                            text = stringResource(R.string.v1_diag_copy),
                            onClick = {
                                runCatching { clipboard.setText(AnnotatedString(report)) }
                                    .onSuccess { notice = SettingsNotice(copiedText, MBannerTone.SUCCESS) }
                                    .onFailure { notice = SettingsNotice(copyFailedText, MBannerTone.ERROR) }
                            },
                            leadingIcon = Icons.Rounded.ContentCopy,
                            modifier = Modifier.weight(1f),
                        )
                        MPillButton(
                            text = stringResource(R.string.v1_diag_share),
                            onClick = {
                                runCatching {
                                    val send =
                                        Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, shareSubject)
                                            putExtra(Intent.EXTRA_TEXT, report)
                                        }
                                    val chooser = Intent.createChooser(send, shareChooser)
                                    if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    context.startActivity(chooser)
                                }.onFailure {
                                    notice = SettingsNotice(shareFailedText, MBannerTone.ERROR)
                                }
                            },
                            leadingIcon = Icons.Rounded.Share,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun localRuntimeStatusLabel(status: LocalRuntimeStatus): String =
    when (status) {
        LocalRuntimeStatus.NotInstalled -> stringResource(R.string.v1_diag_runtime_not_installed)
        is LocalRuntimeStatus.Installing -> stringResource(R.string.v1_diag_runtime_installing, status.step)
        is LocalRuntimeStatus.Updating ->
            stringResource(
                R.string.v1_diag_runtime_updating,
                status.currentVersion,
                status.targetVersion,
                status.step,
            )
        is LocalRuntimeStatus.Ready -> stringResource(R.string.v1_diag_runtime_ready, status.version)
        is LocalRuntimeStatus.Broken -> stringResource(R.string.v1_diag_runtime_broken, status.reason)
        is LocalRuntimeStatus.UnsupportedAbi ->
            stringResource(R.string.v1_diag_runtime_unsupported_abi, status.abi)
    }

private fun formatV1Timestamp(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(millis))
