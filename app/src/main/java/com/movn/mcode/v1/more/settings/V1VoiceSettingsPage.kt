package com.movn.mcode.v1.more.settings

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.component.MProgressBar
import com.movn.mcode.core.designsystem.component.MProgressTone
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.feature.assistant.AssistantStatus
import com.yugahashimoto.andcode.feature.assistant.SpeechPermissions
import com.yugahashimoto.andcode.feature.assistant.TTSManager
import com.yugahashimoto.andcode.feature.assistant.TtsPreview
import com.yugahashimoto.andcode.feature.assistant.TtsPreviewState
import com.yugahashimoto.andcode.feature.assistant.TtsTuning
import com.yugahashimoto.andcode.feature.settings.SettingsViewModel
import com.yugahashimoto.andcode.feature.wakeword.VoskModelCatalog
import com.yugahashimoto.andcode.feature.wakeword.VoskModelLanguage
import com.yugahashimoto.andcode.feature.wakeword.VoskModelState
import com.yugahashimoto.andcode.feature.wakeword.WakeWordGrammar
import com.yugahashimoto.andcode.feature.wakeword.WakeWordService
import kotlinx.coroutines.delay
import java.util.Locale

private const val VOICE_PHRASE_CHECK_DELAY_MS = 350L

/**
 * Voice settings wired to the real [com.yugahashimoto.andcode.feature.settings.SettingsViewModel],
 * [com.yugahashimoto.andcode.feature.wakeword.VoskModelStore], TTS preview and wake-word service.
 * Capability states (microphone permission, default assistant role, downloaded speech model) are
 * read from the device and shown honestly; no audio is simulated.
 */
@Composable
internal fun V1VoiceSettingsPage(
    app: AndCodeApplication,
    settingsViewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val colors = MCode.colors
    val context = LocalContext.current
    val state by settingsViewModel.state.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    var notice by remember { mutableStateOf<SettingsNotice?>(null) }
    var activeDialog by remember { mutableStateOf<VoiceSettingsDialog?>(null) }
    var microphoneGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var assistantActive by remember { mutableStateOf(AssistantStatus.isActive(context)) }
    var draftPhrase by remember(state.wakeWordPhrase) { mutableStateOf(state.wakeWordPhrase) }
    var draftSensitivity by remember(state.wakeWordSensitivity) { mutableStateOf(state.wakeWordSensitivity) }
    var unknownWords by remember { mutableStateOf(emptyList<String>()) }
    var unknownAppliedWords by remember { mutableStateOf(emptyList<String>()) }
    val modelLanguage = state.wakeWordModelLanguage
    val modelState = state.wakeWordModelStates[modelLanguage] ?: VoskModelState.Missing
    val modelInstalled = v1WakeWordModelInstalled(modelState)
    val appliedPhraseUsable = v1WakeWordPhraseUsable(unknownAppliedWords)
    val wakeWordBlockedPhrase = !appliedPhraseUsable
    val previewScope = rememberCoroutineScope()
    val preview = remember(previewScope) { TtsPreview(context, previewScope) }
    val previewState by preview.state.collectAsState()
    val previewSample = stringResource(R.string.v1_voice_preview_sample)
    val androidTtsEngines =
        remember(context) {
            TTSManager.availableAndroidEngines(context).map { it.packageName to it.label }
        }

    val wakeStartFailedText = stringResource(R.string.v1_voice_wake_start_failed)
    val wakeEnabledNoticeText = stringResource(R.string.v1_voice_wake_enabled_notice)
    val wakeDisabledNoticeText = stringResource(R.string.v1_voice_wake_disabled_notice)
    val microphoneGrantedText = stringResource(R.string.v1_voice_mic_granted_notice)
    val microphoneDeniedText = stringResource(R.string.v1_voice_mic_denied_notice)
    val requiresMicText = stringResource(R.string.v1_voice_wake_requires_mic)
    val requiresAssistantText = stringResource(R.string.v1_voice_wake_requires_assistant)
    val requiresModelText = stringResource(R.string.v1_voice_wake_requires_model)
    val modelDownloadStartedText = stringResource(R.string.v1_voice_wake_model_download_started)
    val blockedPhraseText = stringResource(R.string.v1_voice_wake_subtitle_blocked_phrase)

    val microphoneLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            microphoneGranted = granted
            notice =
                SettingsNotice(
                    text = if (granted) microphoneGrantedText else microphoneDeniedText,
                    tone = if (granted) MBannerTone.SUCCESS else MBannerTone.ERROR,
                )
        }

    LaunchedEffect(lifecycleOwner, context) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    microphoneGranted =
                        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                    assistantActive = AssistantStatus.isActive(context)
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        // Registered as a disposable effect below; this coroutine only exists to keep the observer
        // alive until the composable leaves.
        try {
            delay(Long.MAX_VALUE)
        } finally {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(preview) { onDispose(preview::release) }

    LaunchedEffect(notice) {
        val current = notice ?: return@LaunchedEffect
        delay(4500)
        if (notice == current) notice = null
    }

    LaunchedEffect(draftPhrase, modelLanguage, modelState) {
        delay(VOICE_PHRASE_CHECK_DELAY_MS)
        unknownWords = settingsViewModel.unknownWakeWordWords(modelLanguage, draftPhrase)
    }
    LaunchedEffect(state.wakeWordPhrase, modelLanguage, modelState) {
        unknownAppliedWords = settingsViewModel.unknownWakeWordWords(modelLanguage, state.wakeWordPhrase)
    }

    fun stopWakeWordService() {
        WakeWordService.stop(context)
    }

    fun disableWakeWord(showNotice: Boolean = true) {
        settingsViewModel.setWakeWordEnabled(false)
        stopWakeWordService()
        if (showNotice) {
            notice = SettingsNotice(wakeDisabledNoticeText, MBannerTone.INFO)
        }
    }

    fun restartWakeWord(language: VoskModelLanguage) {
        if (!state.wakeWordEnabled) return
        val restarted = WakeWordService.start(context, language)
        if (!restarted) {
            settingsViewModel.setWakeWordEnabled(false)
            notice = SettingsNotice(wakeStartFailedText, MBannerTone.ERROR)
        }
    }

    fun enableWakeWord() {
        val blocker =
            v1WakeWordBlocker(
                microphoneGranted = microphoneGranted,
                assistantActive = assistantActive,
                modelInstalled = modelInstalled,
                phraseUsable = appliedPhraseUsable,
            )
        when (blocker) {
            V1WakeWordBlocker.MICROPHONE -> {
                microphoneLauncher.launch(Manifest.permission.RECORD_AUDIO)
                notice = SettingsNotice(requiresMicText, MBannerTone.WARNING)
            }
            V1WakeWordBlocker.ASSISTANT -> {
                notice = SettingsNotice(requiresAssistantText, MBannerTone.WARNING)
            }
            V1WakeWordBlocker.MODEL -> {
                settingsViewModel.downloadWakeWordModel(modelLanguage)
                notice = SettingsNotice("$requiresModelText $modelDownloadStartedText", MBannerTone.WARNING)
            }
            V1WakeWordBlocker.PHRASE -> {
                notice = SettingsNotice(blockedPhraseText, MBannerTone.ERROR)
            }
            null -> {
                settingsViewModel.setWakeWordEnabled(true)
                val started = WakeWordService.start(context, modelLanguage)
                if (!started) {
                    settingsViewModel.setWakeWordEnabled(false)
                    notice = SettingsNotice(wakeStartFailedText, MBannerTone.ERROR)
                } else {
                    notice = SettingsNotice(wakeEnabledNoticeText, MBannerTone.SUCCESS)
                }
            }
        }
    }

    fun applyWakeWord() {
        settingsViewModel.setWakeWordPhrase(draftPhrase)
        settingsViewModel.setWakeWordSensitivity(draftSensitivity)
        if (state.wakeWordEnabled) {
            val restarted = WakeWordService.start(context, modelLanguage)
            if (!restarted) {
                settingsViewModel.setWakeWordEnabled(false)
                notice = SettingsNotice(wakeStartFailedText, MBannerTone.ERROR)
            }
        }
    }

    fun removeWakeWordModel() {
        // Removing the model the service is listening with would leave it running against files
        // that are no longer there.
        disableWakeWord(showNotice = false)
        settingsViewModel.removeWakeWordModel(modelLanguage)
    }

    val editedPhrase =
        WakeWordGrammar.normalize(draftPhrase) != WakeWordGrammar.normalize(state.wakeWordPhrase) ||
            draftSensitivity != state.wakeWordSensitivity
    val canApplyPhrase = editedPhrase && unknownWords.isEmpty()
    val effectiveProvider =
        v1TtsEffectiveProvider(
            provider = state.ttsProvider,
            openAiApiKey = state.ttsOpenAiApiKey,
            openAiVoice = state.ttsOpenAiVoice,
            openAiModel = state.ttsOpenAiModel,
            elevenLabsApiKey = state.ttsElevenLabsApiKey,
            elevenLabsVoiceId = state.ttsElevenLabsVoiceId,
            elevenLabsModel = state.ttsElevenLabsModel,
        )
    val blocker =
        v1WakeWordBlocker(
            microphoneGranted = microphoneGranted,
            assistantActive = assistantActive,
            modelInstalled = modelInstalled,
            phraseUsable = appliedPhraseUsable,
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
            V1SettingsTopBar(title = stringResource(R.string.v1_voice_page_title), onBack = onBack)
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                item(key = "intro") {
                    Text(
                        text = stringResource(R.string.v1_voice_intro),
                        style = MCode.typography.callout,
                        color = colors.textSecondary,
                    )
                }
                notice?.let { current ->
                    item(key = "notice") {
                        MInlineBanner(text = current.text, tone = current.tone)
                    }
                }

                item(key = "tts") {
                    V1SettingsSection(stringResource(R.string.v1_voice_section_conversation)) {
                        V1SettingsToggleRow(
                            icon = Icons.Rounded.RecordVoiceOver,
                            iconTint = colors.categoryProject,
                            title = stringResource(R.string.v1_voice_tts_title),
                            subtitle = stringResource(R.string.v1_voice_tts_subtitle),
                            checked = state.ttsEnabled,
                            onCheckedChange = settingsViewModel::setTtsEnabled,
                        )
                        if (state.ttsEnabled) {
                            V1SettingsDivider()
                            if (
                                state.ttsProvider != "android" &&
                                effectiveProvider == "android"
                            ) {
                                MInlineBanner(
                                    text = stringResource(R.string.v1_voice_provider_fallback_warning),
                                    tone = MBannerTone.WARNING,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                            V1SettingsRow(
                                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                iconTint = colors.categoryProject,
                                title = stringResource(R.string.v1_voice_tts_provider_title),
                                value = ttsProviderLabel(state.ttsProvider),
                                onClick = { activeDialog = VoiceSettingsDialog.Provider },
                            )
                            when (state.ttsProvider) {
                                "openai" -> {
                                    V1SettingsDivider()
                                    V1SettingsOutlinedField(
                                        label = stringResource(R.string.v1_voice_api_key),
                                        value = state.ttsOpenAiApiKey,
                                        onValueChange = settingsViewModel::setTtsOpenAiApiKey,
                                        secret = true,
                                    )
                                    V1SettingsOutlinedField(
                                        label = stringResource(R.string.v1_voice_voice_name),
                                        value = state.ttsOpenAiVoice,
                                        onValueChange = settingsViewModel::setTtsOpenAiVoice,
                                    )
                                    V1SettingsOutlinedField(
                                        label = stringResource(R.string.v1_voice_model),
                                        value = state.ttsOpenAiModel,
                                        onValueChange = settingsViewModel::setTtsOpenAiModel,
                                    )
                                }
                                "elevenlabs" -> {
                                    V1SettingsDivider()
                                    V1SettingsOutlinedField(
                                        label = stringResource(R.string.v1_voice_api_key),
                                        value = state.ttsElevenLabsApiKey,
                                        onValueChange = settingsViewModel::setTtsElevenLabsApiKey,
                                        secret = true,
                                    )
                                    V1SettingsOutlinedField(
                                        label = stringResource(R.string.v1_voice_voice_id),
                                        value = state.ttsElevenLabsVoiceId,
                                        onValueChange = settingsViewModel::setTtsElevenLabsVoiceId,
                                    )
                                    V1SettingsOutlinedField(
                                        label = stringResource(R.string.v1_voice_model),
                                        value = state.ttsElevenLabsModel,
                                        onValueChange = settingsViewModel::setTtsElevenLabsModel,
                                    )
                                }
                                else -> {
                                    V1SettingsDivider()
                                    V1SettingsRow(
                                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                        iconTint = colors.categoryMcp,
                                        title = stringResource(R.string.v1_voice_engine_title),
                                        value =
                                            state.ttsAndroidEngine?.let { engine ->
                                                androidTtsEngines.firstOrNull { it.first == engine }?.second ?: engine
                                            } ?: stringResource(R.string.v1_voice_engine_system_default),
                                        onClick = { activeDialog = VoiceSettingsDialog.Engine },
                                    )
                                    if (androidTtsEngines.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.v1_voice_engine_none),
                                            style = MCode.typography.footnote,
                                            color = colors.textSecondary,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                        )
                                    }
                                    V1SettingsDivider()
                                    V1SettingsSliderRow(
                                        label = stringResource(R.string.v1_voice_speech_rate),
                                        value = state.ttsSpeechRate,
                                        valueRange = TtsTuning.MIN_RATE..TtsTuning.MAX_RATE,
                                        steps = 29,
                                        valueText = String.format(Locale.US, "%.2f", state.ttsSpeechRate),
                                        onValueChange = settingsViewModel::setTtsSpeechRate,
                                    )
                                    V1SettingsSliderRow(
                                        label = stringResource(R.string.v1_voice_pitch),
                                        value = state.ttsPitch,
                                        valueRange = TtsTuning.MIN_PITCH..TtsTuning.MAX_PITCH,
                                        steps = 29,
                                        valueText = String.format(Locale.US, "%.2f", state.ttsPitch),
                                        onValueChange = settingsViewModel::setTtsPitch,
                                    )
                                }
                            }
                            V1SettingsDivider()
                            TtsPreviewRow(
                                state = previewState,
                                onPress = { preview.press(settingsViewModel.ttsSettings(), previewSample) },
                            )
                        }
                        V1SettingsDivider()
                        V1SettingsToggleRow(
                            icon = Icons.Rounded.Mic,
                            iconTint = colors.categoryMcp,
                            title = stringResource(R.string.v1_voice_continuous_title),
                            subtitle = stringResource(R.string.v1_voice_continuous_subtitle),
                            checked = state.continuousConversation,
                            onCheckedChange = settingsViewModel::setContinuousConversation,
                        )
                    }
                }

                item(key = "wake") {
                    V1SettingsSection(stringResource(R.string.v1_voice_section_wake)) {
                        if (blocker != null) {
                            when (blocker) {
                                V1WakeWordBlocker.PHRASE ->
                                    MInlineBanner(
                                        text = blockedPhraseText,
                                        tone = MBannerTone.ERROR,
                                        modifier = Modifier.padding(12.dp),
                                    )
                                V1WakeWordBlocker.MICROPHONE ->
                                    MInlineBanner(
                                        text = requiresMicText,
                                        tone = MBannerTone.WARNING,
                                        modifier = Modifier.padding(12.dp),
                                    )
                                V1WakeWordBlocker.ASSISTANT ->
                                    MInlineBanner(
                                        text = requiresAssistantText,
                                        tone = MBannerTone.WARNING,
                                        actionLabel = stringResource(R.string.v1_voice_open_assistant_settings),
                                        onAction = {
                                            if (!SpeechPermissions.openVoiceInputSettings(context)) {
                                                notice = SettingsNotice(requiresAssistantText, MBannerTone.ERROR)
                                            }
                                        },
                                        modifier = Modifier.padding(12.dp),
                                    )
                                V1WakeWordBlocker.MODEL ->
                                    MInlineBanner(
                                        text = requiresModelText,
                                        tone = MBannerTone.INFO,
                                        modifier = Modifier.padding(12.dp),
                                    )
                            }
                        }
                        V1SettingsRow(
                            icon = Icons.Rounded.RecordVoiceOver,
                            iconTint = colors.categoryScheduled,
                            title = stringResource(R.string.v1_voice_wake_title),
                            subtitle =
                                stringResource(
                                    if (wakeWordBlockedPhrase) {
                                        R.string.v1_voice_wake_subtitle_blocked_phrase
                                    } else {
                                        R.string.v1_voice_wake_subtitle
                                    },
                                ),
                            enabled = !wakeWordBlockedPhrase,
                            onClick = {
                                if (state.wakeWordEnabled) disableWakeWord() else enableWakeWord()
                            },
                            trailing = {
                                SettingsSwitch(
                                    checked = state.wakeWordEnabled,
                                    enabled = !wakeWordBlockedPhrase,
                                    contentDescription = stringResource(R.string.v1_voice_wake_title),
                                    onCheckedChange = { enabled ->
                                        if (enabled) enableWakeWord() else disableWakeWord()
                                    },
                                )
                            },
                        )
                        V1SettingsDivider()
                        V1SettingsOutlinedField(
                            label = stringResource(R.string.v1_voice_phrase_title),
                            value = draftPhrase,
                            onValueChange = { draftPhrase = it },
                            isError = unknownWords.isNotEmpty(),
                            supportingText =
                                if (unknownWords.isNotEmpty()) {
                                    stringResource(
                                        R.string.v1_voice_phrase_unknown_words,
                                        unknownWords.joinToString(", "),
                                    )
                                } else {
                                    stringResource(
                                        R.string.v1_voice_phrase_hint,
                                        WakeWordGrammar.DEFAULT_PHRASE,
                                    )
                                },
                        )
                        V1SettingsSliderRow(
                            label = stringResource(R.string.v1_voice_sensitivity),
                            value = draftSensitivity,
                            valueRange = 0f..1f,
                            steps = 19,
                            valueText = String.format(Locale.US, "%.2f", draftSensitivity),
                            onValueChange = { draftSensitivity = it },
                            supportingText = stringResource(R.string.v1_voice_sensitivity_hint),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text =
                                    when {
                                        editedPhrase ->
                                            stringResource(R.string.v1_voice_status_not_applied)
                                        state.wakeWordEnabled ->
                                            stringResource(
                                                R.string.v1_voice_status_listening,
                                                WakeWordGrammar.normalize(state.wakeWordPhrase),
                                            )
                                        else ->
                                            stringResource(
                                                R.string.v1_voice_status_applied,
                                                WakeWordGrammar.normalize(state.wakeWordPhrase),
                                            )
                                    },
                                style = MCode.typography.footnote,
                                color = colors.textSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            MPillButton(
                                text = stringResource(R.string.v1_voice_apply),
                                onClick = { applyWakeWord() },
                                enabled = canApplyPhrase,
                            )
                        }
                        V1SettingsDivider()
                        V1SettingsRow(
                            icon = Icons.AutoMirrored.Rounded.VolumeUp,
                            iconTint = colors.categorySubscription,
                            title = stringResource(R.string.v1_voice_language_title),
                            value =
                                when (modelLanguage) {
                                    VoskModelLanguage.ENGLISH -> stringResource(R.string.v1_voice_language_english)
                                    VoskModelLanguage.JAPANESE -> stringResource(R.string.v1_voice_language_japanese)
                                },
                            onClick = { activeDialog = VoiceSettingsDialog.Language },
                        )
                        V1SettingsDivider()
                        WakeWordModelRow(
                            state = modelState,
                            approximateBytes = VoskModelCatalog.forLanguage(modelLanguage).approximateBytes,
                            onDownload = { settingsViewModel.downloadWakeWordModel(modelLanguage) },
                            onCancel = { settingsViewModel.cancelWakeWordModelDownload(modelLanguage) },
                            onRemove = { removeWakeWordModel() },
                        )
                        if (state.wakeWordEnabled) {
                            V1SettingsDivider()
                            V1SettingsToggleRow(
                                icon = Icons.Rounded.Stop,
                                iconTint = colors.categoryScheduled,
                                title = stringResource(R.string.v1_voice_barge_in_title),
                                subtitle = stringResource(R.string.v1_voice_barge_in_subtitle),
                                checked = state.ttsBargeInEnabled,
                                onCheckedChange = settingsViewModel::setTtsBargeInEnabled,
                            )
                        }
                    }
                }

                item(key = "target-note") {
                    V1SettingsInfoNote(stringResource(R.string.v1_voice_assistant_target_note))
                }
            }
        }
    }

    when (activeDialog) {
        null -> Unit
        VoiceSettingsDialog.Provider -> {
            V1SettingsChoiceDialog(
                title = stringResource(R.string.v1_voice_tts_provider_title),
                options =
                    listOf(
                        SettingsChoice("android", stringResource(R.string.v1_voice_provider_android)),
                        SettingsChoice("openai", stringResource(R.string.v1_voice_provider_openai)),
                        SettingsChoice("elevenlabs", stringResource(R.string.v1_voice_provider_elevenlabs)),
                    ),
                selectedKey = state.ttsProvider,
                onSelect = { key ->
                    settingsViewModel.setTtsProvider(key)
                    activeDialog = null
                },
                onDismiss = { activeDialog = null },
            )
        }
        VoiceSettingsDialog.Engine -> {
            val options =
                listOf("" to stringResource(R.string.v1_voice_engine_system_default)) +
                    androidTtsEngines.map { (packageName, label) -> packageName to label }
            V1SettingsChoiceDialog(
                title = stringResource(R.string.v1_voice_engine_title),
                options = options.map { (key, label) -> SettingsChoice(key = key, label = label) },
                selectedKey = state.ttsAndroidEngine.orEmpty(),
                onSelect = { key ->
                    settingsViewModel.setTtsAndroidEngine(key.takeIf(String::isNotBlank))
                    activeDialog = null
                },
                onDismiss = { activeDialog = null },
            )
        }
        VoiceSettingsDialog.Language -> {
            V1SettingsChoiceDialog(
                title = stringResource(R.string.v1_voice_language_title),
                options =
                    listOf(
                        SettingsChoice("en", stringResource(R.string.v1_voice_language_english)),
                        SettingsChoice("ja", stringResource(R.string.v1_voice_language_japanese)),
                    ),
                selectedKey = modelLanguage.id,
                onSelect = { key ->
                    activeDialog = null
                    VoskModelLanguage.fromId(key)?.let { language ->
                        settingsViewModel.setWakeWordModelLanguage(language)
                        restartWakeWord(language)
                    }
                },
                onDismiss = { activeDialog = null },
            )
        }
    }
}

private sealed interface VoiceSettingsDialog {
    data object Provider : VoiceSettingsDialog

    data object Engine : VoiceSettingsDialog

    data object Language : VoiceSettingsDialog
}

@Composable
private fun ttsProviderLabel(provider: String): String =
    when (provider) {
        "openai" -> stringResource(R.string.v1_voice_provider_openai)
        "elevenlabs" -> stringResource(R.string.v1_voice_provider_elevenlabs)
        else -> stringResource(R.string.v1_voice_provider_android)
    }

@Composable
private fun TtsPreviewRow(
    state: TtsPreviewState,
    onPress: () -> Unit,
) {
    val colors = MCode.colors
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.v1_voice_preview_title),
                    style = MCode.typography.bodyStrong,
                    color = colors.textPrimary,
                )
                when (state) {
                    TtsPreviewState.PREPARING ->
                        Text(
                            text = stringResource(R.string.v1_voice_preview_preparing),
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                        )
                    TtsPreviewState.SPEAKING ->
                        Text(
                            text = stringResource(R.string.v1_voice_preview_speaking),
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                        )
                    TtsPreviewState.FAILED ->
                        Text(
                            text = stringResource(R.string.v1_voice_preview_failed),
                            style = MCode.typography.footnote,
                            color = colors.error,
                        )
                    TtsPreviewState.IDLE -> Unit
                }
            }
            if (state.isRunning) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = colors.accent,
                    strokeWidth = 2.dp,
                )
            }
            MPillButton(
                text =
                    stringResource(
                        if (state.isRunning) R.string.v1_voice_preview_stop else R.string.v1_voice_preview_play,
                    ),
                onClick = onPress,
                leadingIcon = if (state.isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
            )
        }
    }
}

@Composable
private fun WakeWordModelRow(
    state: VoskModelState,
    approximateBytes: Long,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = MCode.colors
    val megabytes = (approximateBytes / (1024L * 1024L)).toInt()
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.v1_voice_language_title),
                    style = MCode.typography.bodyStrong,
                    color = colors.textPrimary,
                )
                Text(
                    text =
                        when (state) {
                            VoskModelState.Missing ->
                                stringResource(R.string.v1_voice_model_not_downloaded, megabytes)
                            is VoskModelState.Downloading ->
                                state.fraction?.let {
                                    stringResource(
                                        R.string.v1_voice_model_downloading_percent,
                                        (it * 100).toInt(),
                                    )
                                } ?: stringResource(R.string.v1_voice_model_downloading)
                            VoskModelState.Extracting ->
                                stringResource(R.string.v1_voice_model_extracting)
                            VoskModelState.Installed ->
                                stringResource(R.string.v1_voice_model_ready)
                            is VoskModelState.Failed ->
                                state.message?.takeIf(String::isNotBlank)
                                    ?: stringResource(R.string.v1_voice_model_failed)
                        },
                    style = MCode.typography.footnote,
                    color = if (state is VoskModelState.Failed) colors.error else colors.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            when (state) {
                is VoskModelState.Downloading, VoskModelState.Extracting ->
                    MPillButton(
                        text = stringResource(R.string.v1_voice_model_cancel),
                        onClick = onCancel,
                    )
                VoskModelState.Installed ->
                    MPillButton(
                        text = stringResource(R.string.v1_voice_model_remove),
                        onClick = onRemove,
                    )
                else ->
                    MPillButton(
                        text = stringResource(R.string.v1_voice_model_download),
                        onClick = onDownload,
                    )
            }
        }
        val downloadingFraction = (state as? VoskModelState.Downloading)?.fraction
        if (state is VoskModelState.Downloading || state == VoskModelState.Extracting) {
            if (downloadingFraction != null) {
                MProgressBar(
                    fraction = downloadingFraction,
                    tone = MProgressTone.ACCENT,
                    contentDescription = stringResource(R.string.v1_voice_model_downloading),
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        color = colors.accent,
                        strokeWidth = 2.dp,
                    )
                    Text(
                        text =
                            stringResource(
                                if (state == VoskModelState.Extracting) {
                                    R.string.v1_voice_model_extracting
                                } else {
                                    R.string.v1_voice_model_downloading
                                },
                            ),
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                    )
                }
            }
        }
        if (state == VoskModelState.Missing) {
            Text(
                text = stringResource(R.string.v1_voice_model_disclosure),
                style = MCode.typography.footnote,
                color = colors.textSecondary,
            )
        }
        if (state is VoskModelState.Failed) {
            Spacer(Modifier.height(2.dp))
            MInlineBanner(
                text =
                    state.message?.takeIf(String::isNotBlank)
                        ?: stringResource(R.string.v1_voice_model_failed),
                tone = MBannerTone.ERROR,
            )
        }
    }
}
