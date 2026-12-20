package com.movn.mcode.v1.more.settings

import com.yugahashimoto.andcode.feature.wakeword.VoskModelState
import com.yugahashimoto.andcode.runtime.LocalRuntimeStatus
import com.yugahashimoto.andcode.runtime.local.AdbConnectionState
import com.yugahashimoto.andcode.runtime.local.LocalRuntimeDiagnostics
import com.yugahashimoto.andcode.runtime.local.cleanAdbOutput
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Which provider [com.yugahashimoto.andcode.feature.assistant.TtsConfiguration] would actually use. */
internal fun v1TtsEffectiveProvider(
    provider: String,
    openAiApiKey: String,
    openAiVoice: String,
    openAiModel: String,
    elevenLabsApiKey: String,
    elevenLabsVoiceId: String,
    elevenLabsModel: String,
): String =
    when (provider) {
        "openai" ->
            if (openAiApiKey.isNotBlank() && openAiVoice.isNotBlank() && openAiModel.isNotBlank()) {
                "openai"
            } else {
                "android"
            }
        "elevenlabs" ->
            if (elevenLabsApiKey.isNotBlank() && elevenLabsVoiceId.isNotBlank() && elevenLabsModel.isNotBlank()) {
                "elevenlabs"
            } else {
                "android"
            }
        else -> "android"
    }

internal enum class V1WakeWordBlocker {
    MICROPHONE,
    ASSISTANT,
    MODEL,
    PHRASE,
}

/** Why the wake-word switch cannot be enabled right now, or null when every requirement is met. */
internal fun v1WakeWordBlocker(
    microphoneGranted: Boolean,
    assistantActive: Boolean,
    modelInstalled: Boolean,
    phraseUsable: Boolean,
): V1WakeWordBlocker? =
    when {
        !microphoneGranted -> V1WakeWordBlocker.MICROPHONE
        !assistantActive -> V1WakeWordBlocker.ASSISTANT
        !modelInstalled -> V1WakeWordBlocker.MODEL
        !phraseUsable -> V1WakeWordBlocker.PHRASE
        else -> null
    }

internal fun v1WakeWordModelInstalled(state: VoskModelState?): Boolean = state == VoskModelState.Installed

internal fun v1WakeWordPhraseUsable(unknownWords: List<String>): Boolean = unknownWords.isEmpty()

internal data class V1AdbUiState(
    val connectPort: Int?,
    val canConnect: Boolean,
    val canPair: Boolean,
    val canDisconnect: Boolean,
    val busy: Boolean,
)

/** Maps the real [AdbConnectionState] into the actions the ADB screen may offer. */
internal fun v1AdbUiState(
    state: AdbConnectionState,
    isPairing: Boolean,
    isConnecting: Boolean,
): V1AdbUiState {
    val port =
        when (state) {
            is AdbConnectionState.Discovered -> state.port
            is AdbConnectionState.ManuallyDisconnected -> state.retryPort
            is AdbConnectionState.Error -> state.retryPort
            else -> null
        }
    val busy = isPairing || isConnecting || state is AdbConnectionState.Pairing
    return V1AdbUiState(
        connectPort = port,
        canConnect = port != null && !busy,
        canPair = state !is AdbConnectionState.Connected && state !is AdbConnectionState.Pairing && !busy,
        canDisconnect = state is AdbConnectionState.Connected && !busy,
        busy = busy,
    )
}

/** Cleans adb daemon chatter and explains the common expired pairing-code protocol fault. */
internal fun v1AdbPairErrorMessage(
    raw: String?,
    fallback: String,
    expiredHint: String,
): String {
    val message = raw?.let(::cleanAdbOutput)?.takeIf(String::isNotBlank) ?: return fallback
    return if (message.contains("protocol fault", ignoreCase = true)) {
        message + "\n\n" + expiredHint
    } else {
        message
    }
}

/** "Google Pixel 8" rather than "Google Google Pixel 8" when the model already names the maker. */
internal fun v1DeviceModelName(
    manufacturer: String,
    model: String,
): String =
    when {
        model.isBlank() -> manufacturer.ifBlank { "Unknown" }
        manufacturer.isBlank() || model.startsWith(manufacturer, ignoreCase = true) -> model
        else -> "${manufacturer.replaceFirstChar(Char::uppercaseChar)} $model"
    }

internal fun v1FormatBytes(bytes: Long): String {
    val value = bytes.coerceAtLeast(0L)
    return when {
        value >= 1L shl 30 -> String.format(Locale.US, "%.1f GB", value / (1024.0 * 1024.0 * 1024.0))
        value >= 1L shl 20 -> String.format(Locale.US, "%.1f MB", value / (1024.0 * 1024.0))
        value >= 1024L -> String.format(Locale.US, "%.1f KB", value / 1024.0)
        else -> "$value B"
    }
}

internal fun v1FormatDuration(millis: Long): String {
    val seconds = (millis.coerceAtLeast(0L) / 1000L)
    val hours = seconds / 3600L
    val minutes = (seconds % 3600L) / 60L
    val secs = seconds % 60L
    return when {
        hours > 0L -> String.format(Locale.US, "%dh %02dm %02ds", hours, minutes, secs)
        minutes > 0L -> String.format(Locale.US, "%dm %02ds", minutes, secs)
        else -> String.format(Locale.US, "%ds", secs)
    }
}

internal enum class V1TriState { ON, OFF, INDETERMINATE }

internal fun v1ProviderVisibilityState(
    visibleCount: Int,
    total: Int,
): V1TriState =
    when {
        total > 0 && visibleCount >= total -> V1TriState.ON
        visibleCount <= 0 -> V1TriState.OFF
        else -> V1TriState.INDETERMINATE
    }

/** Like other grouped checkboxes, a mixed group shows all models; a fully shown group hides them all. */
internal fun v1ShowAllOnToggle(state: V1TriState): Boolean = state != V1TriState.ON

internal data class V1DiagnosticsReportInput(
    val appVersion: String,
    val versionCode: Int,
    val buildType: String,
    val packageName: String,
    val deviceModel: String,
    val androidVersion: String,
    val connectionStatus: String,
    val runtimeStatus: String,
    val diagnostics: LocalRuntimeDiagnostics?,
    val heapUsedBytes: Long,
    val heapMaxBytes: Long,
    val dataAvailableBytes: Long,
    val dataTotalBytes: Long,
    val lastCrash: String?,
)

private fun v1FormatTimestamp(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(millis))

private fun v1LocalRuntimeStatusText(status: LocalRuntimeStatus): String =
    when (status) {
        LocalRuntimeStatus.NotInstalled -> "Not installed"
        is LocalRuntimeStatus.Installing -> {
            val progress = status.progress?.let { " ${(it * 100).toInt()}%" }.orEmpty()
            "Installing$progress (${status.step})"
        }
        is LocalRuntimeStatus.Updating -> "Updating ${status.currentVersion} -> ${status.targetVersion} (${status.step})"
        is LocalRuntimeStatus.Ready -> "Ready (${status.version})"
        is LocalRuntimeStatus.Broken -> "Broken: ${status.reason}"
        is LocalRuntimeStatus.UnsupportedAbi -> "Unsupported ABI: ${status.abi}"
    }

/** Builds the copy/share report strictly from the collected values. */
internal fun v1DiagnosticsReport(input: V1DiagnosticsReportInput): String =
    buildString {
        appendLine("# MCode Diagnostics")
        appendLine()
        appendLine("## App")
        appendLine("- Version: ${input.appVersion}")
        appendLine("- Version code: ${input.versionCode}")
        appendLine("- Build type: ${input.buildType}")
        appendLine("- Package: ${input.packageName}")
        appendLine()
        appendLine("## Device")
        appendLine("- Model: ${input.deviceModel}")
        appendLine("- Android: ${input.androidVersion}")
        appendLine()
        appendLine("## Connection")
        appendLine("- Status: ${input.connectionStatus}")
        appendLine("- Runtime: ${input.runtimeStatus}")
        val diagnostics = input.diagnostics
        if (diagnostics != null) {
            appendLine()
            appendLine("## Local runtime")
            appendLine("- Status: ${v1LocalRuntimeStatusText(diagnostics.status)}")
            appendLine("- OpenCode version: ${diagnostics.version ?: "not reported"}")
            appendLine("- Device ABI: ${diagnostics.abi}")
            appendLine("- Runtime files: ${if (diagnostics.storageScanning) "scanning" else v1FormatBytes(diagnostics.runtimeBytes)}")
            appendLine("- Device free space: ${v1FormatBytes(diagnostics.freeBytes)}")
            val process = diagnostics.process
            if (process == null) {
                appendLine("- Process: none (started on demand)")
            } else {
                appendLine("- Process PID: ${process.pid ?: "not reported"}")
                appendLine("- Process RSS: ${process.rssBytes?.let(::v1FormatBytes) ?: "not reported"}")
                appendLine("- Process uptime: ${v1FormatDuration(process.uptimeMillis)}")
                appendLine("- Process restarts: ${process.restartCount}")
                process.lastExitCode?.let { appendLine("- Last exit code: $it") }
                process.lastExitAtMillis?.let { appendLine("- Last exit time: ${v1FormatTimestamp(it)}") }
            }
            appendLine("- Collected at: ${v1FormatTimestamp(diagnostics.collectedAtMillis)}")
            if (diagnostics.tools.isNotEmpty()) {
                appendLine()
                appendLine("### Runtime tools")
                diagnostics.tools.forEach { tool ->
                    val state = if (tool.available) "available" else "unavailable"
                    appendLine("- ${tool.label}: $state (${tool.detail})")
                }
            }
            if (diagnostics.logTail.isNotBlank()) {
                appendLine()
                appendLine("### Runtime log tail")
                appendLine("```")
                appendLine(diagnostics.logTail.takeLast(4000))
                appendLine("```")
            }
        }
        appendLine()
        appendLine("## App process memory and storage")
        appendLine("- Heap used: ${v1FormatBytes(input.heapUsedBytes)}")
        appendLine("- Heap max: ${v1FormatBytes(input.heapMaxBytes)}")
        appendLine("- Data partition available: ${v1FormatBytes(input.dataAvailableBytes)}")
        appendLine("- Data partition total: ${v1FormatBytes(input.dataTotalBytes)}")
        val crash = input.lastCrash?.takeIf(String::isNotBlank)
        if (crash != null) {
            appendLine()
            appendLine("## Last crash")
            appendLine("```")
            appendLine(crash.takeLast(4000))
            appendLine("```")
        }
    }.trimEnd()
