package com.movn.mcode.v1.onboarding

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Surface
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.component.MProgressBar
import com.movn.mcode.core.designsystem.component.MProgressTone
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.core.api.ProviderCatalog
import com.yugahashimoto.andcode.feature.settings.CodexSignInViewModel
import com.yugahashimoto.andcode.feature.settings.SettingsViewModel
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.LocalRuntimeStatus
import com.yugahashimoto.andcode.runtime.local.AntigravityAuthCoordinator
import com.yugahashimoto.andcode.runtime.local.AntigravityInstallStatus
import com.yugahashimoto.andcode.runtime.local.CodexInstallStatus
import com.yugahashimoto.andcode.ui.ViewModelFactory
import kotlinx.coroutines.delay

/**
 * Complete MCode v1.0 onboarding flow.
 *
 * First-run mode persists every step/decision in [V1OnboardingStore] and finishes through
 * [onFinished] after marking the existing legacy onboarding flag complete.
 *
 * Re-entry mode ([startInSetupMode] = true) opens the same flow as a setup guide at the device/
 * environment step, allows jumping between steps, never overwrites first-run completion progress,
 * and returns through [onBack] (or [onFinished] when no back callback was supplied) when closed.
 *
 * The caller is expected to host this route inside MCodeTheme, like every other v1 route.
 */
@Composable
fun V1OnboardingRoute(
    app: AndCodeApplication,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    startInSetupMode: Boolean = false,
    onBack: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val colors = MCode.colors
    val onboardingViewModel: V1OnboardingViewModel =
        viewModel(
            key = if (startInSetupMode) "v1-onboarding-setup-guide" else "v1-onboarding-first-run",
            factory = ViewModelFactory { V1OnboardingViewModel(app) },
        )
    val progress by onboardingViewModel.progress.collectAsState()
    val metadata by onboardingViewModel.metadata.collectAsState()
    val metadataLoaded by onboardingViewModel.metadataLoaded.collectAsState()
    val installStarting by onboardingViewModel.installStarting.collectAsState()
    val environmentRefreshing by onboardingViewModel.environmentRefreshing.collectAsState()

    val runtimeStatus by app.localRuntimeManager.state.collectAsState()
    val codexUi by app.codexController.state.collectAsState()
    val antigravityUi by app.antigravityController.state.collectAsState()
    val catalogState by app.catalogRepository.state.collectAsState()
    val preferences by app.preferences.state.collectAsState()
    val targets by app.runtimeRegistry.targets.collectAsState()
    val selectedTarget by app.runtimeRegistry.selected.collectAsState()

    val settingsViewModel: SettingsViewModel =
        viewModel(
            key = "v1-onboarding-settings",
            factory =
                ViewModelFactory {
                    SettingsViewModel(
                        catalog = app.catalogRepository,
                        preferences = app.preferences,
                        credentials = app.providerCredentials,
                        customProviders = app.customProviders,
                        settings = app.settings,
                        registry = app.runtimeRegistry,
                        voskModels = app.voskModels,
                        providerDisconnectRejectedMessage = context.getString(R.string.provider_disconnect_rejected),
                        customProviderInvalidMessage = context.getString(R.string.provider_custom_invalid),
                        customProviderFetchNeedsBaseUrlMessage =
                            context.getString(R.string.provider_custom_fetch_needs_base_url),
                        customProviderFetchEmptyMessage = context.getString(R.string.provider_custom_fetch_empty),
                        customProviderFetchFailedMessage = context.getString(R.string.provider_custom_fetch_failed),
                        providerApiKeyTimeoutMessage = context.getString(R.string.provider_api_key_save_timeout),
                        providerApiKeyRuntimeUnavailableMessage =
                            context.getString(R.string.provider_api_key_runtime_unavailable),
                    )
                },
        )
    val settingsState by settingsViewModel.state.collectAsState()
    settingsViewModel.onLocalRuntimeRestartNeeded = onboardingViewModel::restartLocalRuntime
    settingsViewModel.onProviderAuthCompleted = { app.catalogRepository.refreshProvidersOnly() }

    val codexSignInViewModel: CodexSignInViewModel =
        viewModel(
            key = "v1-onboarding-codex-sign-in",
            factory =
                ViewModelFactory {
                    CodexSignInViewModel(
                        target = app.codexTarget,
                        onSignedIn = {
                            app.codexController.refresh()
                            onboardingViewModel.refreshMetadata()
                            app.catalogRepository.refreshProvidersOnly()
                        },
                    )
                },
        )
    val codexSignInDialog by codexSignInViewModel.dialog.collectAsState()

    val notificationRequired = Build.VERSION.SDK_INT >= 33
    fun hasNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

    var notificationGranted by remember { mutableStateOf(hasNotificationPermission()) }
    var permissionRequested by rememberSaveable { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    notificationGranted = hasNotificationPermission()
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            permissionRequested = true
            notificationGranted = granted || hasNotificationPermission()
            if (notificationGranted) onboardingViewModel.setPermissionOutcome("granted")
        }
    LaunchedEffect(notificationRequired, notificationGranted) {
        if (notificationRequired && notificationGranted && progress.permissionOutcome != "granted") {
            onboardingViewModel.setPermissionOutcome("granted")
        }
    }
    val requestNotificationPermission: () -> Unit = {
        permissionRequested = true
        if (Build.VERSION.SDK_INT >= 33) {
            runCatching { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                .onFailure { notificationGranted = hasNotificationPermission() }
        }
    }
    val openNotificationSettings: () -> Unit = {
        val opened =
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
            }.isSuccess
        if (!opened) {
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:${context.packageName}"),
                    ),
                )
            }
        }
    }

    val initialStep =
        remember(startInSetupMode) {
            resolveInitialOnboardingStep(startInSetupMode, onboardingViewModel.progress.value)
        }
    var currentStepKey by rememberSaveable(startInSetupMode) { mutableStateOf(initialStep.key) }
    val currentStep = remember(currentStepKey) { V1OnboardingStep.fromKey(currentStepKey) }

    fun goTo(step: V1OnboardingStep) {
        currentStepKey = step.key
        if (!startInSetupMode) onboardingViewModel.saveStep(step)
    }

    var setupSelectionApplied by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(startInSetupMode, metadataLoaded) {
        if (startInSetupMode && metadataLoaded && !setupSelectionApplied) {
            val installed =
                effectiveInstalledAgents(
                    metadata = metadata,
                    runtimeStatus = runtimeStatus,
                    codexInstalled = codexUi.installed,
                    antigravityInstalled = antigravityUi.installed,
                )
            onboardingViewModel.selectAgentsForSetup(installed)
            setupSelectionApplied = true
        }
    }

    val installedAgents =
        effectiveInstalledAgents(
            metadata = metadata,
            runtimeStatus = runtimeStatus,
            codexInstalled = codexUi.installed,
            antigravityInstalled = antigravityUi.installed,
        )
    val abiSupported =
        isLocalRuntimeAbiSupported(Build.SUPPORTED_ABIS.toList(), runtimeStatus)
    val remoteConnections =
        remember(targets) { runCatching { app.runtimeRegistry.remoteProfiles().size }.getOrDefault(0) }
    val openCodeConnected = settingsState.connectedProviderIds.isNotEmpty()
    val openCodeConnectedNames =
        remember(settingsState.availableProviders, settingsState.connectedProviderIds) {
            settingsState.connectedProviderIds
                .sorted()
                .joinToString(", ") { id ->
                    settingsState.availableProviders
                        .firstOrNull { it.id == id }
                        ?.name
                        ?.takeIf(String::isNotBlank) ?: id
                }
        }
    val codexSignedIn = codexUi.signedIn
    val antigravitySignedIn =
        antigravityUi.auth is AntigravityAuthCoordinator.State.SignedIn
    val anyInstallActive =
        installStarting ||
            runtimeStatus is LocalRuntimeStatus.Installing ||
            runtimeStatus is LocalRuntimeStatus.Updating ||
            codexUi.install is CodexInstallStatus.Installing ||
            antigravityUi.install is AntigravityInstallStatus.Installing

    LaunchedEffect(metadataLoaded) {
        if (metadataLoaded) {
            delay(800)
            onboardingViewModel.reconcilePendingInstall()
        }
    }
    LaunchedEffect(
        progress.installPendingAgentIds,
        runtimeStatus,
        codexUi.install,
        antigravityUi.install,
        metadataLoaded,
    ) {
        if (metadataLoaded && progress.installPendingAgentIds.isNotEmpty()) {
            delay(500)
            onboardingViewModel.reconcilePendingInstall()
        }
    }
    LaunchedEffect(openCodeConnected, codexSignedIn, antigravitySignedIn) {
        if (openCodeConnected) onboardingViewModel.onAgentAuthenticated(LocalAgent.OPEN_CODE)
        if (codexSignedIn) onboardingViewModel.onAgentAuthenticated(LocalAgent.CODEX)
        if (antigravitySignedIn) onboardingViewModel.onAgentAuthenticated(LocalAgent.ANTIGRAVITY)
    }

    val refreshProviders: () -> Unit = {
        app.catalogRepository.refreshProvidersOnly()
        settingsViewModel.refreshProviderAuth()
    }
    val refreshModelCatalog: () -> Unit = {
        app.codexController.refresh()
        app.antigravityController.refresh()
        app.catalogRepository.refresh()
        app.catalogRepository.refreshProvidersOnly()
        settingsViewModel.refreshProviderAuth()
    }

    LaunchedEffect(currentStep, installedAgents, selectedTarget?.id) {
        when (currentStep) {
            V1OnboardingStep.AUTH -> {
                app.codexController.refresh()
                app.antigravityController.refresh()
                if (LocalAgent.OPEN_CODE in installedAgents) {
                    app.catalogRepository.refreshProvidersOnly()
                    settingsViewModel.refreshProviderAuth()
                    repeat(4) {
                        val state = settingsViewModel.state.value
                        if (state.availableProviders.isNotEmpty() && state.providerAuthMethods.isNotEmpty()) {
                            return@LaunchedEffect
                        }
                        settingsViewModel.refreshProviderAuth()
                        app.catalogRepository.refreshProvidersOnly()
                        delay(2500)
                    }
                }
            }
            V1OnboardingStep.MODEL -> {
                if (selectedTarget == null) {
                    val targetId =
                        v1AgentDisplayOrder.firstOrNull { it in installedAgents }?.targetId
                    if (targetId != null) app.selectRuntime(targetId)
                }
                refreshModelCatalog()
            }
            else -> Unit
        }
    }

    val modelCatalog: ProviderCatalog =
        remember(
            selectedTarget?.id,
            catalogState.runtime?.id,
            catalogState.providers,
            settingsState.connectedProviderIds,
            settingsState.providerAuthNotice,
        ) {
            val targetId = selectedTarget?.id
            if (targetId != null && catalogState.runtime?.id == targetId) {
                settingsViewModel.chatProviders(targetId, catalogState.providers)
            } else {
                ProviderCatalog()
            }
        }
    val modelRuntimeChoices: List<Pair<String, String>> =
        remember(targets, installedAgents, progress.selectedAgentIds, context) {
            val agents =
                v1AgentDisplayOrder.filter { agent ->
                    agent in installedAgents &&
                        (progress.selectedAgentIds.isEmpty() || agent in progress.selectedAgents)
                }
            agents.mapNotNull { agent ->
                val target = targets.firstOrNull { it.agent == agent } ?: return@mapNotNull null
                target.id to context.getString(agent.displayNameRes)
            }
        }
    val modelCatalogConnectedProviders =
        remember(modelCatalog) {
            val connected = modelCatalog.connected.toSet()
            modelCatalog.all.filter { it.id in connected && it.models.isNotEmpty() }
        }
    var selectedModelChoice by remember(selectedTarget?.id) {
        mutableStateOf<Pair<String, String>?>(null)
    }
    LaunchedEffect(currentStep, selectedTarget?.id, modelCatalog, preferences.providerId, preferences.modelId) {
        if (currentStep != V1OnboardingStep.MODEL) return@LaunchedEffect
        val current = selectedModelChoice
        val currentValid =
            current != null &&
                modelCatalog.connected.contains(current.first) &&
                modelCatalog.all.any { provider ->
                    provider.id == current.first && current.second in provider.models
                }
        if (!currentValid) {
            val preferredProvider = preferences.providerId
            val preferredModel = preferences.modelId
            val preferredValid =
                preferredProvider != null &&
                    preferredModel != null &&
                    modelCatalog.connected.contains(preferredProvider) &&
                    modelCatalog.all.any { provider ->
                        provider.id == preferredProvider && preferredModel in provider.models
                    }
            selectedModelChoice =
                if (preferredValid) {
                    preferredProvider!! to preferredModel!!
                } else {
                    recommendedModelChoice(modelCatalog)
                }
        }
    }

    var showAntigravityConsent by rememberSaveable { mutableStateOf(false) }

    val selectedAgents = progress.selectedAgents
    val allSelectedInstalled =
        selectedAgents.isNotEmpty() && selectedAgents.all { it in installedAgents }
    val installUnsupported = !abiSupported || runtimeStatus is LocalRuntimeStatus.UnsupportedAbi
    val unfinishedAuthAgents =
        selectedAgents.filter { agent ->
            agent in installedAgents &&
                when (agent) {
                    LocalAgent.OPEN_CODE -> !openCodeConnected
                    LocalAgent.CODEX -> !codexSignedIn
                    LocalAgent.ANTIGRAVITY -> !antigravitySignedIn
                }
        }.toSet()

    fun continueFromAuth() {
        if (unfinishedAuthAgents.isNotEmpty()) {
            onboardingViewModel.skipUnfinishedAuth(unfinishedAuthAgents)
        }
        goTo(V1OnboardingStep.MODEL)
    }

    fun finishModelStep(saveSelection: Boolean) {
        if (saveSelection) {
            val choice = selectedModelChoice
            if (choice != null &&
                modelCatalog.connected.contains(choice.first) &&
                modelCatalog.all.any { provider ->
                    provider.id == choice.first && choice.second in provider.models
                }
            ) {
                app.preferences.selectModel(choice.first, choice.second)
            }
        }
        goTo(V1OnboardingStep.SUMMARY)
    }

    val selectedReadyForFinish =
        selectedAgents.isNotEmpty() && selectedAgents.all { it in installedAgents }

    val bottomAction: V1BottomAction =
        when (currentStep) {
            V1OnboardingStep.WELCOME ->
                V1BottomAction(
                    primaryText = stringResource(R.string.v1_onboarding_welcome_start),
                    onPrimary = {
                        onboardingViewModel.markStarted()
                        goTo(V1OnboardingStep.ENVIRONMENT)
                    },
                )
            V1OnboardingStep.ENVIRONMENT ->
                V1BottomAction(
                    primaryText = stringResource(R.string.v1_onboarding_env_next),
                    primaryEnabled = !installUnsupported,
                    onPrimary = { goTo(V1OnboardingStep.PERMISSIONS) },
                    secondaryText = stringResource(R.string.v1_onboarding_env_recheck),
                    onSecondary = { onboardingViewModel.refreshEnvironment() },
                )
            V1OnboardingStep.PERMISSIONS ->
                when {
                    !notificationRequired || notificationGranted ->
                        V1BottomAction(
                            primaryText = stringResource(R.string.v1_onboarding_permissions_next),
                            onPrimary = { goTo(V1OnboardingStep.RUNTIME) },
                        )
                    progress.permissionOutcome == "skipped" ->
                        V1BottomAction(
                            primaryText = stringResource(R.string.v1_onboarding_permissions_next),
                            onPrimary = { goTo(V1OnboardingStep.RUNTIME) },
                            secondaryText = stringResource(R.string.v1_onboarding_permissions_allow),
                            onSecondary = requestNotificationPermission,
                        )
                    else ->
                        V1BottomAction(
                            primaryText = stringResource(R.string.v1_onboarding_permissions_allow),
                            onPrimary = requestNotificationPermission,
                            secondaryText = stringResource(R.string.v1_onboarding_permissions_skip),
                            onSecondary = {
                                onboardingViewModel.setPermissionOutcome("skipped")
                                goTo(V1OnboardingStep.RUNTIME)
                            },
                        )
                }
            V1OnboardingStep.RUNTIME ->
                V1BottomAction(
                    primaryText = stringResource(R.string.v1_onboarding_runtime_next),
                    primaryEnabled = !installUnsupported,
                    onPrimary = { goTo(V1OnboardingStep.AGENTS) },
                    secondaryText = stringResource(R.string.v1_onboarding_runtime_recheck),
                    onSecondary = { onboardingViewModel.refreshEnvironment() },
                )
            V1OnboardingStep.AGENTS ->
                when {
                    selectedAgents.isEmpty() ->
                        V1BottomAction(
                            primaryText = stringResource(R.string.v1_onboarding_agents_required),
                            primaryEnabled = false,
                            onPrimary = {},
                            secondaryText = stringResource(R.string.v1_onboarding_runtime_recheck),
                            onSecondary = { onboardingViewModel.refreshEnvironment() },
                        )
                    anyInstallActive ->
                        V1BottomAction(
                            primaryText = stringResource(R.string.v1_onboarding_agents_installing_button),
                            primaryEnabled = false,
                            primaryLoading = true,
                            onPrimary = {},
                        )
                    allSelectedInstalled ->
                        V1BottomAction(
                            primaryText = stringResource(R.string.v1_onboarding_agents_next_auth),
                            onPrimary = { goTo(V1OnboardingStep.AUTH) },
                        )
                    else ->
                        V1BottomAction(
                            primaryText =
                                stringResource(
                                    if (progress.installInterrupted ||
                                        progress.installFailedAgents.any { it in selectedAgents }
                                    ) {
                                        R.string.v1_onboarding_agents_retry_install
                                    } else {
                                        R.string.v1_onboarding_agents_install_selected
                                    },
                                ),
                            primaryEnabled = !installUnsupported,
                            onPrimary = { onboardingViewModel.startInstall(selectedAgents) },
                            secondaryText = stringResource(R.string.v1_onboarding_runtime_recheck),
                            onSecondary = { onboardingViewModel.refreshEnvironment() },
                        )
                }
            V1OnboardingStep.AUTH ->
                V1BottomAction(
                    primaryText =
                        stringResource(
                            if (unfinishedAuthAgents.isNotEmpty()) {
                                R.string.v1_onboarding_auth_next_skipping
                            } else {
                                R.string.v1_onboarding_auth_next
                            },
                        ),
                    onPrimary = ::continueFromAuth,
                )
            V1OnboardingStep.MODEL ->
                if (modelCatalogConnectedProviders.isNotEmpty()) {
                    V1BottomAction(
                        primaryText = stringResource(R.string.v1_onboarding_model_save_continue),
                        onPrimary = { finishModelStep(saveSelection = true) },
                        secondaryText = stringResource(R.string.v1_onboarding_model_skip_continue),
                        onSecondary = { finishModelStep(saveSelection = false) },
                    )
                } else {
                    V1BottomAction(
                        primaryText = stringResource(R.string.v1_onboarding_model_skip_continue),
                        onPrimary = { finishModelStep(saveSelection = false) },
                    )
                }
            V1OnboardingStep.SUMMARY ->
                if (startInSetupMode) {
                    V1BottomAction(
                        primaryText = stringResource(R.string.v1_onboarding_summary_finish_setup),
                        onPrimary = { onBack?.invoke() ?: onFinished() },
                    )
                } else {
                    V1BottomAction(
                        primaryText = stringResource(R.string.v1_onboarding_summary_finish),
                        primaryEnabled = selectedReadyForFinish,
                        onPrimary = {
                            onboardingViewModel.completeOnboarding()
                            onFinished()
                        },
                        secondaryText =
                            if (!selectedReadyForFinish) {
                                stringResource(R.string.v1_onboarding_summary_back_to_agents)
                            } else {
                                null
                            },
                        onSecondary = if (!selectedReadyForFinish) ({ goTo(V1OnboardingStep.AGENTS) }) else null,
                    )
                }
        }

    val canStepBack =
        if (startInSetupMode && currentStep == V1OnboardingStep.ENVIRONMENT) {
            false
        } else {
            currentStep.previous() != null
        }
    val handleSystemBack: () -> Unit = {
        val previous = if (canStepBack) currentStep.previous() else null
        when {
            previous != null -> goTo(previous)
            onBack != null -> onBack()
            startInSetupMode -> onFinished()
            else -> Unit
        }
    }
    BackHandler(enabled = canStepBack || onBack != null || startInSetupMode) {
        handleSystemBack()
    }

    val selectedRuntimeLabel =
        selectedTarget?.let { target ->
            target.agent?.let { agent -> context.getString(agent.displayNameRes) } ?: target.displayName
        }
    val modelLabel: String? =
        remember(preferences.providerId, preferences.modelId, catalogState.providers, settingsState.availableProviders) {
            val providerId = preferences.providerId
            val modelId = preferences.modelId
            if (providerId.isNullOrBlank() || modelId.isNullOrBlank()) {
                null
            } else {
                val provider =
                    catalogState.providers.all.firstOrNull { it.id == providerId }
                        ?: settingsState.availableProviders.firstOrNull { it.id == providerId }
                val modelName =
                    provider?.models?.get(modelId)?.name?.takeIf(String::isNotBlank) ?: modelId
                listOfNotNull(provider?.name?.takeIf(String::isNotBlank), modelName)
                    .distinct()
                    .joinToString(" · ")
            }
        }

    Box(modifier = modifier.fillMaxSize().background(colors.canvas)) {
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
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = MCode.spacing.screenHorizontal, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when {
                    canStepBack ->
                        MFloatingIconButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.v1_onboarding_back),
                            onClick = { currentStep.previous()?.let(::goTo) },
                        )
                    onBack != null && !startInSetupMode ->
                        MFloatingIconButton(
                            icon = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.v1_onboarding_close),
                            onClick = onBack,
                        )
                    else -> Spacer(Modifier.size(48.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text =
                            stringResource(
                                if (startInSetupMode) {
                                    R.string.v1_onboarding_setup_guide_title
                                } else {
                                    R.string.v1_onboarding_title
                                },
                            ),
                        style = MCode.typography.title2,
                        color = colors.textPrimary,
                        maxLines = 1,
                    )
                    Text(
                        text = stringResource(v1OnboardingStepTitleRes(currentStep)),
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                        maxLines = 1,
                    )
                }
                if (startInSetupMode || (onBack != null && canStepBack)) {
                    MFloatingIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.v1_onboarding_close),
                        onClick = { onBack?.invoke() ?: onFinished() },
                    )
                }
            }
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = MCode.spacing.screenHorizontal, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(v1OnboardingStepTitleRes(currentStep)),
                        style = MCode.typography.subhead,
                        color = colors.textSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text =
                            stringResource(
                                R.string.v1_onboarding_step_counter,
                                currentStep.number,
                                V1OnboardingStep.total,
                            ),
                        style = MCode.typography.caption,
                        color = colors.textTertiary,
                    )
                }
                MProgressBar(
                    fraction = currentStep.number.toFloat() / V1OnboardingStep.total.toFloat(),
                    tone = MProgressTone.ACCENT,
                    contentDescription = stringResource(R.string.v1_onboarding_step_progress_cd),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (startInSetupMode) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = MCode.spacing.screenHorizontal, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    V1OnboardingStep.entries
                        .filter { it != V1OnboardingStep.WELCOME }
                        .forEach { step ->
                            MPillButton(
                                text = stringResource(v1OnboardingStepTitleRes(step)),
                                onClick = { goTo(step) },
                                selected = step == currentStep,
                            )
                        }
                }
            }
            AnimatedContent(
                targetState = currentStep,
                transitionSpec = {
                    fadeIn(tween(MCode.motion.standardMillis)) togetherWith
                        fadeOut(tween(MCode.motion.fastMillis))
                },
                label = "v1OnboardingStep",
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { step ->
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(
                                horizontal = MCode.spacing.screenHorizontal,
                                vertical = MCode.spacing.sm,
                            ),
                    verticalArrangement = Arrangement.spacedBy(MCode.spacing.lg),
                ) {
                    when (step) {
                        V1OnboardingStep.WELCOME -> V1WelcomeStep()
                        V1OnboardingStep.ENVIRONMENT ->
                            V1EnvironmentStep(
                                runtimeStatus = runtimeStatus,
                                metadata = metadata,
                                installedAgents = installedAgents,
                                remoteConnections = remoteConnections,
                                abiSupported = abiSupported,
                                refreshing = environmentRefreshing,
                            )
                        V1OnboardingStep.PERMISSIONS ->
                            V1PermissionsStep(
                                permissionRequired = notificationRequired,
                                granted = notificationGranted,
                                outcome = progress.permissionOutcome,
                                permissionRequested = permissionRequested,
                                onOpenSettings = openNotificationSettings,
                            )
                        V1OnboardingStep.RUNTIME ->
                            V1RuntimeStep(
                                runtimeStatus = runtimeStatus,
                                metadata = metadata,
                                installedAgents = installedAgents,
                                installInterrupted = progress.installInterrupted,
                                refreshing = environmentRefreshing,
                            )
                        V1OnboardingStep.AGENTS ->
                            V1AgentsStep(
                                selectedAgents = selectedAgents,
                                onToggleAgent = onboardingViewModel::toggleAgent,
                                installedAgents = installedAgents,
                                runtimeStatus = runtimeStatus,
                                metadata = metadata,
                                codexUi = codexUi,
                                antigravityUi = antigravityUi,
                                progress = progress,
                                installStarting = installStarting,
                                abiSupported = abiSupported,
                            )
                        V1OnboardingStep.AUTH ->
                            V1AuthStep(
                                selectedAgents = selectedAgents,
                                installedAgents = installedAgents,
                                progress = progress,
                                settingsState = settingsState,
                                codexUi = codexUi,
                                antigravityUi = antigravityUi,
                                onSkipAuth = onboardingViewModel::markAuthSkipped,
                                onClearAuthSkip = onboardingViewModel::clearAuthSkipped,
                                onOpenCodeOpenProviderAuth = settingsViewModel::openProviderAuth,
                                onOpenCodeDisconnectProvider = settingsViewModel::disconnectProvider,
                                onOpenCodeRefresh = refreshProviders,
                                onCodexSignIn = codexSignInViewModel::open,
                                onCodexSignOut = {
                                    app.codexController.signOut()
                                    onboardingViewModel.refreshMetadata()
                                },
                                onAntigravitySignIn = { showAntigravityConsent = true },
                                onAntigravitySubmitCode = app.antigravityController::submitAuthCode,
                                onAntigravityCancel = app.antigravityController::cancelAuth,
                                onAntigravitySignOut = {
                                    app.antigravityController.logout()
                                    onboardingViewModel.refreshMetadata()
                                },
                                onRefreshAgentStates = {
                                    app.codexController.refresh()
                                    app.antigravityController.refresh()
                                    refreshProviders()
                                    onboardingViewModel.refreshMetadata()
                                },
                            )
                        V1OnboardingStep.MODEL ->
                            V1ModelStep(
                                runtimeChoices = modelRuntimeChoices,
                                selectedRuntimeId = selectedTarget?.id,
                                onSelectRuntime = { targetId ->
                                    app.selectRuntime(targetId)
                                    app.catalogRepository.refresh()
                                    settingsViewModel.refreshProviderAuth()
                                },
                                catalogState = catalogState,
                                catalog = modelCatalog,
                                selectedChoice = selectedModelChoice,
                                onSelectChoice = { providerId, modelId ->
                                    selectedModelChoice = providerId to modelId
                                },
                                preferencesProviderId = preferences.providerId,
                                preferencesModelId = preferences.modelId,
                                onRefresh = refreshModelCatalog,
                            )
                        V1OnboardingStep.SUMMARY ->
                            V1SummaryStep(
                                startInSetupMode = startInSetupMode,
                                selectedAgents = selectedAgents,
                                installedAgents = installedAgents,
                                runtimeStatus = runtimeStatus,
                                codexUi = codexUi,
                                antigravityUi = antigravityUi,
                                openCodeConnected = openCodeConnected,
                                openCodeConnectedNames = openCodeConnectedNames,
                                authSkippedAgents = progress.authSkippedAgents,
                                permissionRequired = notificationRequired,
                                notificationGranted = notificationGranted,
                                permissionOutcome = progress.permissionOutcome,
                                selectedRuntimeLabel = selectedRuntimeLabel,
                                modelLabel = modelLabel,
                            )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            V1OnboardingBottomBar(bottomAction = bottomAction)
        }

        settingsState.providerAuthDialog?.let { dialog ->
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
        codexSignInDialog?.let { dialog ->
            V1ProviderAuthDialog(
                state = dialog,
                titleOverride = stringResource(R.string.v1_onboarding_auth_dialog_codex_title),
                onSelectMethod = codexSignInViewModel::selectMethod,
                onInputChange = { _, _ -> },
                onApiKeyChange = codexSignInViewModel::updateApiKey,
                onSubmit = codexSignInViewModel::submit,
                onCompleteCode = {},
                onDismiss = codexSignInViewModel::dismiss,
            )
        }
        if (showAntigravityConsent) {
            V1AntigravityConsentDialog(
                onConfirm = {
                    showAntigravityConsent = false
                    app.antigravityController.beginAuth()
                },
                onDismiss = { showAntigravityConsent = false },
            )
        }
    }
}

private data class V1BottomAction(
    val primaryText: String,
    val primaryEnabled: Boolean = true,
    val primaryLoading: Boolean = false,
    val onPrimary: () -> Unit,
    val secondaryText: String? = null,
    val secondaryEnabled: Boolean = true,
    val onSecondary: (() -> Unit)? = null,
)

@Composable
private fun V1OnboardingBottomBar(bottomAction: V1BottomAction) {
    val colors = MCode.colors
    Surface(color = colors.canvas) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.divider))
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = MCode.spacing.screenHorizontal, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (bottomAction.secondaryText != null && bottomAction.onSecondary != null) {
                    V1OnboardingSecondaryButton(
                        text = bottomAction.secondaryText,
                        onClick = bottomAction.onSecondary,
                        enabled = bottomAction.secondaryEnabled,
                    )
                }
                V1OnboardingActionButton(
                    text = bottomAction.primaryText,
                    onClick = bottomAction.onPrimary,
                    enabled = bottomAction.primaryEnabled,
                    loading = bottomAction.primaryLoading,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private fun v1OnboardingStepTitleRes(step: V1OnboardingStep): Int =
    when (step) {
        V1OnboardingStep.WELCOME -> R.string.v1_onboarding_step_welcome
        V1OnboardingStep.ENVIRONMENT -> R.string.v1_onboarding_step_environment
        V1OnboardingStep.PERMISSIONS -> R.string.v1_onboarding_step_permissions
        V1OnboardingStep.RUNTIME -> R.string.v1_onboarding_step_runtime
        V1OnboardingStep.AGENTS -> R.string.v1_onboarding_step_agents
        V1OnboardingStep.AUTH -> R.string.v1_onboarding_step_auth
        V1OnboardingStep.MODEL -> R.string.v1_onboarding_step_model
        V1OnboardingStep.SUMMARY -> R.string.v1_onboarding_step_summary
    }

private fun recommendedModelChoice(catalog: ProviderCatalog): Pair<String, String>? {
    val connected = catalog.connected.toSet()
    val providers = catalog.all.filter { it.id in connected && it.models.isNotEmpty() }
    providers.forEach { provider ->
        val defaultId = catalog.default[provider.id]?.takeIf { it in provider.models }
        if (defaultId != null) return provider.id to defaultId
    }
    val provider = providers.firstOrNull() ?: return null
    val model =
        provider.models.values.firstOrNull { it.status == null || it.status == "active" }
            ?: provider.models.values.firstOrNull()
            ?: return null
    return provider.id to model.id
}
