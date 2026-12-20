package com.movn.mcode.v1.more.settings

import com.yugahashimoto.andcode.feature.wakeword.VoskModelState
import com.yugahashimoto.andcode.runtime.LocalRuntimeStatus
import com.yugahashimoto.andcode.runtime.local.AdbConnectionState
import com.yugahashimoto.andcode.runtime.local.LocalRuntimeDiagnostics
import com.yugahashimoto.andcode.runtime.local.LocalRuntimeProcessMetrics
import com.yugahashimoto.andcode.runtime.local.LocalRuntimeToolCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V1SettingsExtraSupportTest {
    @Test
    fun `tts provider falls back to android when cloud fields are incomplete`() {
        assertEquals("android", v1TtsEffectiveProvider("android", "", "", "", "", "", ""))
        assertEquals("openai", v1TtsEffectiveProvider("openai", "key", "alloy", "model", "", "", ""))
        assertEquals("android", v1TtsEffectiveProvider("openai", "key", "", "model", "", "", ""))
        assertEquals(
            "openai",
            v1TtsEffectiveProvider("openai", "key", "alloy", "model", "", "", ""),
        )
        assertEquals(
            "elevenlabs",
            v1TtsEffectiveProvider("elevenlabs", "", "", "", "key", "voice", "model"),
        )
        assertEquals("android", v1TtsEffectiveProvider("elevenlabs", "", "", "", "key", "voice", ""))
        assertEquals("android", v1TtsEffectiveProvider("unknown", "key", "v", "m", "k", "v", "m"))
    }

    @Test
    fun `wake word blocker reports the first unmet requirement`() {
        assertEquals(
            V1WakeWordBlocker.MICROPHONE,
            v1WakeWordBlocker(false, false, false, false),
        )
        assertEquals(
            V1WakeWordBlocker.ASSISTANT,
            v1WakeWordBlocker(true, false, false, false),
        )
        assertEquals(
            V1WakeWordBlocker.MODEL,
            v1WakeWordBlocker(true, true, false, false),
        )
        assertEquals(
            V1WakeWordBlocker.PHRASE,
            v1WakeWordBlocker(true, true, true, false),
        )
        assertNull(v1WakeWordBlocker(true, true, true, true))
        assertTrue(v1WakeWordModelInstalled(VoskModelState.Installed))
        assertFalse(v1WakeWordModelInstalled(VoskModelState.Missing))
        assertFalse(v1WakeWordModelInstalled(null))
        assertTrue(v1WakeWordPhraseUsable(emptyList()))
        assertFalse(v1WakeWordPhraseUsable(listOf("andcode")))
    }

    @Test
    fun `adb ui state exposes actions only for matching connection states`() {
        val disconnected = v1AdbUiState(AdbConnectionState.Disconnected, isPairing = false, isConnecting = false)
        assertNull(disconnected.connectPort)
        assertTrue(disconnected.canPair)
        assertFalse(disconnected.canConnect)
        assertFalse(disconnected.canDisconnect)

        val discovered = v1AdbUiState(AdbConnectionState.Discovered(41234, "svc"), false, false)
        assertEquals(41234, discovered.connectPort)
        assertTrue(discovered.canConnect)
        assertTrue(discovered.canPair)

        val retry = v1AdbUiState(AdbConnectionState.Error("failed", retryPort = 5555), false, false)
        assertEquals(5555, retry.connectPort)
        assertTrue(retry.canConnect)

        val connected = v1AdbUiState(AdbConnectionState.Connected(5555), false, false)
        assertTrue(connected.canDisconnect)
        assertFalse(connected.canPair)
        assertFalse(connected.canConnect)

        val pairing = v1AdbUiState(AdbConnectionState.Pairing(37000), isPairing = false, isConnecting = false)
        assertTrue(pairing.busy)
        assertFalse(pairing.canPair)
        assertFalse(pairing.canConnect)

        val connecting = v1AdbUiState(AdbConnectionState.Discovered(41234, "svc"), false, true)
        assertTrue(connecting.busy)
        assertFalse(connecting.canConnect)
        assertFalse(connecting.canPair)
    }

    @Test
    fun `adb pair error cleans daemon chatter and explains expired codes`() {
        val raw =
            "Enter pairing code: * daemon not running; starting now at tcp:5037\n" +
                "* daemon started successfully\n" +
                "error: protocol fault (couldn't read status message): Success\n"
        val message = v1AdbPairErrorMessage(raw, fallback = "Pairing failed", expiredHint = "Code expired")
        assertFalse(message.contains("daemon not running"))
        assertTrue(message.contains("protocol fault"))
        assertTrue(message.endsWith("Code expired"))
        assertEquals("Pairing failed", v1AdbPairErrorMessage("  ", "Pairing failed", "Code expired"))
        assertEquals("simple error", v1AdbPairErrorMessage("simple error", "fallback", "hint"))
    }

    @Test
    fun `device model name avoids repeating the manufacturer`() {
        assertEquals("Google Pixel 8", v1DeviceModelName("Google", "Pixel 8"))
        assertEquals("Google Pixel 8", v1DeviceModelName("google", "Pixel 8"))
        assertEquals("Google Pixel 8", v1DeviceModelName("Google", "Google Pixel 8"))
        assertEquals("Unknown", v1DeviceModelName("", ""))
        assertEquals("Xiaomi", v1DeviceModelName("Xiaomi", ""))
    }

    @Test
    fun `bytes and durations format real values`() {
        assertEquals("0 B", v1FormatBytes(0))
        assertEquals("0 B", v1FormatBytes(-5))
        assertEquals("1023 B", v1FormatBytes(1023))
        assertEquals("1.5 KB", v1FormatBytes(1536))
        assertEquals("2.0 MB", v1FormatBytes(2L * 1024 * 1024))
        assertEquals("1.5 GB", v1FormatBytes((1.5 * 1024 * 1024 * 1024).toLong()))
        assertEquals("45s", v1FormatDuration(45_000))
        assertEquals("2m 05s", v1FormatDuration(125_000))
        assertEquals("1h 01m 01s", v1FormatDuration(3_661_000))
        assertEquals("0s", v1FormatDuration(-1))
    }

    @Test
    fun `provider visibility state and bulk toggle`() {
        assertEquals(V1TriState.ON, v1ProviderVisibilityState(3, 3))
        assertEquals(V1TriState.OFF, v1ProviderVisibilityState(0, 3))
        assertEquals(V1TriState.INDETERMINATE, v1ProviderVisibilityState(1, 3))
        assertEquals(V1TriState.OFF, v1ProviderVisibilityState(0, 0))
        assertFalse(v1ShowAllOnToggle(V1TriState.ON))
        assertTrue(v1ShowAllOnToggle(V1TriState.OFF))
        assertTrue(v1ShowAllOnToggle(V1TriState.INDETERMINATE))
    }

    @Test
    fun `diagnostics report includes only real collected fields`() {
        val diagnostics =
            LocalRuntimeDiagnostics(
                status = LocalRuntimeStatus.Ready("1.2.3"),
                version = "1.2.3",
                abi = "arm64-v8a",
                runtimeBytes = 2L * 1024 * 1024,
                freeBytes = 512L * 1024 * 1024,
                process =
                    LocalRuntimeProcessMetrics(
                        pid = 4321,
                        rssBytes = 128L * 1024 * 1024,
                        uptimeMillis = 125_000,
                        restartCount = 2,
                        lastExitCode = 137,
                        lastExitAtMillis = 1_700_000_000_000L,
                    ),
                tools =
                    listOf(
                        LocalRuntimeToolCheck("git", "Git", available = true, detail = "git version 2.45"),
                        LocalRuntimeToolCheck("node", "Node.js", available = false, detail = "not installed"),
                    ),
                logTail = "server ready",
                collectedAtMillis = 1_700_000_100_000L,
                restartCount = 2,
                lastExitCode = 137,
                lastExitAtMillis = 1_700_000_000_000L,
                storageScanning = false,
            )
        val report =
            v1DiagnosticsReport(
                V1DiagnosticsReportInput(
                    appVersion = "1.0.0",
                    versionCode = 42,
                    buildType = "fdroidDebug",
                    packageName = "com.movn.mcode",
                    deviceModel = "Google Pixel 8",
                    androidVersion = "15 (API 35)",
                    connectionStatus = "Connected",
                    runtimeStatus = "Ready (1.2.3)",
                    diagnostics = diagnostics,
                    heapUsedBytes = 48L * 1024 * 1024,
                    heapMaxBytes = 256L * 1024 * 1024,
                    dataAvailableBytes = 10L * 1024 * 1024 * 1024,
                    dataTotalBytes = 64L * 1024 * 1024 * 1024,
                    lastCrash = "MCode crash\nstack",
                ),
            )
        assertTrue(report.contains("- Version: 1.0.0"))
        assertTrue(report.contains("- Model: Google Pixel 8"))
        assertTrue(report.contains("- Status: Ready (1.2.3)"))
        assertTrue(report.contains("- OpenCode version: 1.2.3"))
        assertTrue(report.contains("- Device ABI: arm64-v8a"))
        assertTrue(report.contains("- Runtime files: 2.0 MB"))
        assertTrue(report.contains("- Process PID: 4321"))
        assertTrue(report.contains("- Process RSS: 128.0 MB"))
        assertTrue(report.contains("- Process restarts: 2"))
        assertTrue(report.contains("- Last exit code: 137"))
        assertTrue(report.contains("- Git: available (git version 2.45)"))
        assertTrue(report.contains("- Node.js: unavailable (not installed)"))
        assertTrue(report.contains("server ready"))
        assertTrue(report.contains("10.0 GB"))
        assertTrue(report.contains("64.0 GB"))
        assertTrue(report.contains("## Last crash"))
        assertTrue(report.contains("MCode crash"))

        val minimal =
            v1DiagnosticsReport(
                V1DiagnosticsReportInput(
                    appVersion = "1.0.0",
                    versionCode = 1,
                    buildType = "release",
                    packageName = "com.movn.mcode",
                    deviceModel = "Unknown",
                    androidVersion = "14 (API 34)",
                    connectionStatus = "Disconnected",
                    runtimeStatus = "Disconnected",
                    diagnostics = null,
                    heapUsedBytes = 1024,
                    heapMaxBytes = 2048,
                    dataAvailableBytes = 0,
                    dataTotalBytes = 0,
                    lastCrash = null,
                ),
            )
        assertTrue(minimal.contains("- Status: Disconnected"))
        assertFalse(minimal.contains("## Local runtime"))
        assertFalse(minimal.contains("## Last crash"))
        assertFalse(minimal.contains("NaN"))
    }
}
