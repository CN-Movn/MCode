package com.movn.mcode.v1.more.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.runtime.local.AdbConnectionState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Wireless debugging (ADB) settings backed by the app-wide [com.yugahashimoto.andcode.runtime.local.AdbConnectionManager].
 * Discovery, pairing, connect, disconnect and refresh invoke the real manager and show its real
 * state and errors; commands run inside the local Linux runtime.
 */
@Composable
internal fun V1AdbSettingsPage(
    app: AndCodeApplication,
    onBack: () -> Unit,
) {
    val colors = MCode.colors
    val manager = app.adbConnectionManager
    val scope = rememberCoroutineScope()
    val adbState by manager.state.collectAsState()
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<SettingsNotice?>(null) }
    var showPairDialog by remember { mutableStateOf(false) }
    var isPairing by remember { mutableStateOf(false) }
    var pairError by remember { mutableStateOf<String?>(null) }
    var isConnecting by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var manualPortText by rememberSaveable { mutableStateOf("") }

    val pairFailedText = stringResource(R.string.v1_adb_pair_failed)
    val expiredHintText = stringResource(R.string.v1_adb_pair_code_expired_hint)
    val connectFailedText = stringResource(R.string.v1_adb_connect_failed)
    val pairedText = stringResource(R.string.v1_adb_paired)

    DisposableEffect(manager) {
        manager.startDiscovery()
        onDispose { manager.stopDiscovery() }
    }

    LaunchedEffect(notice) {
        val current = notice ?: return@LaunchedEffect
        delay(4500)
        if (notice == current) notice = null
    }

    fun refresh() {
        if (isRefreshing || isConnecting || isPairing) return
        error = null
        scope.launch {
            isRefreshing = true
            runCatching {
                manager.startDiscovery()
                manager.refreshExistingConnection()
            }.onFailure { failure ->
                error = failure.message?.takeIf(String::isNotBlank) ?: connectFailedText
            }
            isRefreshing = false
        }
    }

    fun connect(port: Int) {
        if (isConnecting || isPairing) return
        error = null
        scope.launch {
            isConnecting = true
            val result = manager.connect(port)
            isConnecting = false
            result.onFailure { failure ->
                error = failure.message?.takeIf(String::isNotBlank) ?: connectFailedText
            }
        }
    }

    fun disconnect() {
        scope.launch {
            error = null
            runCatching { manager.disconnect() }
                .onFailure { failure ->
                    error = failure.message?.takeIf(String::isNotBlank) ?: connectFailedText
                }
        }
    }

    fun pair(port: Int, code: String) {
        if (isPairing) return
        scope.launch {
            isPairing = true
            pairError = null
            val result = manager.pair(port, code)
            isPairing = false
            result
                .onSuccess {
                    showPairDialog = false
                    notice = SettingsNotice(pairedText, MBannerTone.SUCCESS)
                }
                .onFailure { failure ->
                    pairError = v1AdbPairErrorMessage(failure.message, pairFailedText, expiredHintText)
                }
        }
    }

    val ui = v1AdbUiState(adbState, isPairing = isPairing, isConnecting = isConnecting)
    val busy = ui.busy || isRefreshing
    val manualPort = manualPortText.toIntOrNull()
    val canManualConnect =
        manualPort != null &&
            manualPort in 1..65535 &&
            !busy &&
            adbState !is AdbConnectionState.Connected
    val detailError =
        (adbState as? AdbConnectionState.Error)?.message?.takeIf(String::isNotBlank)
            ?: error?.takeIf(String::isNotBlank)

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
                title = stringResource(R.string.v1_adb_page_title),
                onBack = onBack,
                actions = {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = colors.accent,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        MFloatingIconButton(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.v1_adb_refresh),
                            onClick = { refresh() },
                            enabled = !ui.busy,
                        )
                    }
                },
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                    item(key = "sdk-warning") {
                        MInlineBanner(
                            text = stringResource(R.string.v1_adb_requires_android11),
                            tone = MBannerTone.WARNING,
                        )
                    }
                }
                notice?.let { current ->
                    item(key = "notice") {
                        MInlineBanner(text = current.text, tone = current.tone)
                    }
                }
                item(key = "status") {
                    MCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = stringResource(R.string.v1_adb_setup_title),
                                style = MCode.typography.title3,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = stringResource(R.string.v1_adb_setup_description),
                                style = MCode.typography.footnote,
                                color = colors.textSecondary,
                            )
                            val isError = adbState is AdbConnectionState.Error
                            val connectedState = adbState as? AdbConnectionState.Connected
                            val isConnected = connectedState != null
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector =
                                        when {
                                            isConnected -> Icons.Rounded.CheckCircle
                                            isError -> Icons.Rounded.ErrorOutline
                                            else -> Icons.Rounded.WarningAmber
                                        },
                                    contentDescription = null,
                                    tint =
                                        when {
                                            isConnected -> colors.success
                                            isError -> colors.error
                                            else -> colors.textSecondary
                                        },
                                    modifier = Modifier.padding(top = 2.dp).size(18.dp),
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = adbStatusText(adbState, detailError),
                                        style = MCode.typography.callout,
                                        color = if (isError) colors.error else colors.textPrimary,
                                    )
                                    if (connectedState != null) {
                                        Text(
                                            text = stringResource(R.string.v1_adb_status_connected_target, connectedState.target),
                                            style = MCode.typography.footnote,
                                            color = colors.textSecondary,
                                        )
                                    }
                                }
                                if (ui.busy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = colors.accent,
                                        strokeWidth = 2.dp,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ui.connectPort?.let { port ->
                                    MPillButton(
                                        text = stringResource(R.string.v1_adb_connect),
                                        onClick = { connect(port) },
                                        enabled = ui.canConnect,
                                    )
                                }
                                if (adbState !is AdbConnectionState.Connected) {
                                    MPillButton(
                                        text = stringResource(R.string.v1_adb_pair),
                                        onClick = {
                                            pairError = null
                                            showPairDialog = true
                                            manager.startDiscovery()
                                        },
                                        enabled = ui.canPair,
                                    )
                                }
                                if (adbState is AdbConnectionState.Connected) {
                                    MPillButton(
                                        text = stringResource(R.string.v1_adb_disconnect),
                                        onClick = { disconnect() },
                                        enabled = ui.canDisconnect,
                                    )
                                }
                            }
                        }
                    }
                }
                detailError?.let { message ->
                    item(key = "error") {
                        MInlineBanner(
                            title = stringResource(R.string.v1_adb_error_label),
                            text = message,
                            tone = MBannerTone.ERROR,
                        )
                    }
                }
                item(key = "manual") {
                    MCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.v1_adb_manual_connect_title),
                                style = MCode.typography.title3,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = stringResource(R.string.v1_adb_manual_connect_hint),
                                style = MCode.typography.footnote,
                                color = colors.textSecondary,
                            )
                            OutlinedTextField(
                                value = manualPortText,
                                onValueChange = { manualPortText = it.filter(Char::isDigit).take(5) },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.v1_adb_port_label)) },
                                singleLine = true,
                                colors = mcodeSettingsTextFieldColors(),
                            )
                            MPillButton(
                                text = stringResource(R.string.v1_adb_connect_to_port),
                                onClick = { manualPort?.let { connect(it) } },
                                enabled = canManualConnect,
                            )
                        }
                    }
                }
                item(key = "runtime-note") {
                    V1SettingsInfoNote(stringResource(R.string.v1_adb_runtime_note))
                }
            }
        }
    }

    if (showPairDialog) {
        AdbPairDialog(
            isPairing = isPairing,
            pairError = pairError,
            onDismiss = {
                if (!isPairing) {
                    showPairDialog = false
                    pairError = null
                }
            },
            onPair = { port, code -> pair(port, code) },
        )
    }
}

@Composable
private fun adbStatusText(
    state: AdbConnectionState,
    error: String?,
): String =
    when (state) {
        AdbConnectionState.Disconnected -> stringResource(R.string.v1_adb_status_disconnected)
        is AdbConnectionState.ManuallyDisconnected ->
            stringResource(R.string.v1_adb_status_manually_disconnected, state.retryPort)
        is AdbConnectionState.Discovered ->
            stringResource(R.string.v1_adb_status_discovered, state.port)
        is AdbConnectionState.Pairing -> stringResource(R.string.v1_adb_status_pairing)
        is AdbConnectionState.Connected ->
            stringResource(R.string.v1_adb_status_connected, state.port)
        is AdbConnectionState.Error ->
            error ?: stringResource(R.string.v1_adb_status_error)
    }

@Composable
private fun AdbPairDialog(
    isPairing: Boolean,
    pairError: String?,
    onDismiss: () -> Unit,
    onPair: (Int, String) -> Unit,
) {
    val colors = MCode.colors
    var portText by rememberSaveable { mutableStateOf("") }
    var codeText by rememberSaveable { mutableStateOf("") }
    val port = portText.toIntOrNull()
    val canPair = port != null && port in 1..65535 && codeText.length == 6 && !isPairing
    AlertDialog(
        onDismissRequest = { if (!isPairing) onDismiss() },
        containerColor = colors.surfaceRaised,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = { Text(stringResource(R.string.v1_adb_pair_dialog_title), style = MCode.typography.title3) },
        text = {
            Column(
                modifier = Modifier.imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.v1_adb_pair_dialog_instructions),
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it.filter(Char::isDigit).take(5) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.v1_adb_pair_port_label)) },
                    singleLine = true,
                    enabled = !isPairing,
                    colors = mcodeSettingsTextFieldColors(),
                )
                OutlinedTextField(
                    value = codeText,
                    onValueChange = { codeText = it.filter(Char::isDigit).take(6) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.v1_adb_pair_code_label)) },
                    singleLine = true,
                    enabled = !isPairing,
                    colors = mcodeSettingsTextFieldColors(),
                )
                if (isPairing) {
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
                            text = stringResource(R.string.v1_adb_pairing_in_progress),
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                        )
                    }
                }
                if (!pairError.isNullOrBlank() && !isPairing) {
                    MInlineBanner(text = pairError, tone = MBannerTone.ERROR)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { port?.let { onPair(it, codeText) } },
                enabled = canPair,
            ) {
                Text(stringResource(R.string.v1_adb_pair_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isPairing) {
                Text(stringResource(R.string.v1_adb_cancel))
            }
        },
    )
}
