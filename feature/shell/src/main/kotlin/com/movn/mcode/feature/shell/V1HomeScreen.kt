package com.movn.mcode.feature.shell

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MIconTile
import com.movn.mcode.core.designsystem.component.MProgressiveComposer
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.theme.MCode
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun V1HomeScreen(
    state: V1ShellState,
    actions: V1ShellActions,
    bottomInset: Dp,
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    val home = state.home
    var prompt by rememberSaveable { mutableStateOf("") }
    var extensionsOpen by rememberSaveable { mutableStateOf(false) }
    var projectSheetOpen by rememberSaveable { mutableStateOf(false) }
    var modelSheetOpen by rememberSaveable { mutableStateOf(false) }

    val pickerState =
        home.modelPicker
            ?: remember(
                home.agentOptions,
                home.modelOptions,
                home.agentLabel,
            ) { v1FallbackHomePickerState(home) }

    val pickerActions =
        V1ModelPickerActions(
            onSelectRuntime = { runtimeId ->
                val existing = home.agentOptions.firstOrNull { it.runtimeId == runtimeId }
                val option =
                    existing
                        ?: V1AgentOption(
                            runtimeId = runtimeId,
                            label =
                                pickerState.runtimes
                                    .firstOrNull { it.runtimeId == runtimeId }
                                    ?.label
                                    ?: runtimeId,
                            selected = true,
                            enabled = true,
                        )
                actions.onSelectAgent(option)
            },
            onSelectModel = { providerId, modelId ->
                val existing =
                    home.modelOptions.firstOrNull {
                        it.providerId == providerId && it.modelId == modelId
                    }
                if (existing != null) {
                    actions.onSelectModel(existing)
                } else {
                    val provider = pickerState.providers.firstOrNull { it.providerId == providerId }
                    val model = provider?.models?.firstOrNull { it.modelId == modelId }
                    actions.onSelectModel(
                        V1ModelOption(
                            providerId = providerId,
                            modelId = modelId,
                            label = model?.label ?: modelId,
                            subtitle = model?.subtitle,
                            selected = true,
                            providerName = provider?.label,
                        ),
                    )
                }
            },
            onSelectPreset = actions.onSelectAgentPreset,
            onSelectVariant = actions.onSelectVariant,
            onToggleFastMode = actions.onToggleFastMode,
            onToggleAutoAccept = actions.onToggleAutoAccept,
            onRefreshProviders = actions.onRefreshProviders,
            onRefreshAgents = actions.onRefreshAgents,
            onManageAgents = {
                modelSheetOpen = false
                actions.onOpenAgents()
            },
            onManageProviders = {
                modelSheetOpen = false
                actions.onOpenMoreDestination(V1MoreDestination.SUBSCRIPTIONS)
            },
        )

    val modelChipLabel = v1PickerSelectedModelLabel(pickerState) ?: home.modelLabel
    val modelChipMeta =
        v1ModelPickerChipMeta(
            selectedVariant = pickerState.selectedVariant,
            fastModeAvailable = pickerState.fastModeAvailable,
            fastModeEnabled = pickerState.fastModeEnabled,
        )

    val openModelPicker: () -> Unit = {
        actions.onRefreshProviders?.invoke()
        if (pickerState.presets.isEmpty()) {
            actions.onRefreshAgents?.invoke()
        }
        modelSheetOpen = true
    }

    val greeting =
        remember {
            when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
                in 5..10 -> GreetingPeriod.MORNING
                in 11..17 -> GreetingPeriod.AFTERNOON
                else -> GreetingPeriod.EVENING
            }
        }
    val greetingText =
        when (greeting) {
            GreetingPeriod.MORNING -> stringResource(R.string.v1_greeting_morning)
            GreetingPeriod.AFTERNOON -> stringResource(R.string.v1_greeting_afternoon)
            GreetingPeriod.EVENING -> stringResource(R.string.v1_greeting_evening)
        }
    val greetingLine =
        home.greetingName?.takeIf { it.isNotBlank() }?.let { name ->
            stringResource(R.string.v1_greeting_with_name, greetingText, name)
        } ?: greetingText

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = MCode.spacing.screenHorizontal),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MFloatingIconButton(
                icon = Icons.Rounded.Menu,
                contentDescription = stringResource(R.string.v1_menu),
                onClick = onOpenDrawer,
            )
            Spacer(Modifier.weight(1f))
            MFloatingIconButton(
                icon = Icons.Rounded.Edit,
                contentDescription = stringResource(R.string.v1_new_chat),
                onClick = {
                    prompt = ""
                    actions.onNewChat()
                },
            )
        }

        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Spacer(Modifier.height(32.dp))
            Text(
                text = greetingLine,
                style = MCode.typography.display,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.v1_home_subtitle),
                style = MCode.typography.title3,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(32.dp))
        }

        home.runtimeNotice?.takeIf { it.isNotBlank() }?.let { notice ->
            HomeRuntimeNotice(
                text = notice,
                actionLabel = stringResource(R.string.v1_configure_runtime),
                onAction = actions.onOpenAgents,
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            )
        }

        MProgressiveComposer(
            value = prompt,
            onValueChange = { prompt = it },
            placeholder = stringResource(R.string.v1_home_composer_placeholder),
            onSend = {
                val text = prompt.trim()
                if (text.isNotEmpty() && home.agentAvailable) {
                    prompt = ""
                    actions.onSendPrompt(text)
                }
            },
            modifier = Modifier.fillMaxWidth(),
            onOpenExtensions = { extensionsOpen = true },
            onMic = actions.onOpenVoiceInput,
            canSend = prompt.isNotBlank() && home.agentAvailable,
            sendContentDescription = stringResource(R.string.v1_home_send),
            extensionContentDescription = stringResource(R.string.v1_home_composer_extensions),
            micContentDescription = stringResource(R.string.v1_home_mic),
            modelChipLabel = modelChipLabel,
            modelChipMeta = modelChipMeta,
            modelChipContentDescription = stringResource(R.string.v1_model_chip_desc),
            onModelChipClick = openModelPicker,
        )
        Spacer(Modifier.height(bottomInset))
    }

    if (extensionsOpen) {
        ModalBottomSheet(
            onDismissRequest = { extensionsOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surfaceRaised,
        ) {
            HomeExtensionsSheet(
                home = home,
                modelLabel =
                    listOfNotNull(modelChipLabel, modelChipMeta)
                        .joinToString(" · "),
                canAttach = actions.onAttachFiles != null,
                onChooseWorkspace = {
                    extensionsOpen = false
                    projectSheetOpen = true
                },
                onManageProjects = {
                    extensionsOpen = false
                    actions.onOpenMoreDestination(V1MoreDestination.PROJECTS)
                },
                onOpenModel = {
                    extensionsOpen = false
                    openModelPicker()
                },
                onAttach = {
                    extensionsOpen = false
                    actions.onAttachFiles?.invoke()
                },
            )
        }
    }

    if (projectSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { projectSheetOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surfaceRaised,
        ) {
            ProjectPickerSheet(
                home = home,
                onSelect = { option ->
                    actions.onSelectProject(option)
                    projectSheetOpen = false
                },
                onManageProjects = {
                    projectSheetOpen = false
                    actions.onOpenMoreDestination(V1MoreDestination.PROJECTS)
                },
            )
        }
    }

    if (modelSheetOpen) {
        V1ModelPickerSheet(
            state = pickerState,
            actions = pickerActions,
            onDismiss = { modelSheetOpen = false },
        )
    }
}

private enum class GreetingPeriod { MORNING, AFTERNOON, EVENING }

@Composable
private fun HomeRuntimeNotice(
    text: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(MCode.radii.lg),
        color = colors.surfaceMuted,
        border = BorderStroke(1.dp, colors.cardBorder),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = text,
                style = MCode.typography.footnote,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = actionLabel,
                style = MCode.typography.subhead,
                color = colors.textPrimary,
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button, onClick = onAction)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun HomeExtensionsSheet(
    home: V1HomeState,
    modelLabel: String,
    canAttach: Boolean,
    onChooseWorkspace: () -> Unit,
    onManageProjects: () -> Unit,
    onOpenModel: () -> Unit,
    onAttach: () -> Unit,
) {
    val colors = MCode.colors
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = MCode.spacing.lg)
                .padding(bottom = 28.dp),
    ) {
        Text(
            text = stringResource(R.string.v1_home_extensions_title),
            style = MCode.typography.title2,
            color = colors.textPrimary,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        HomeSheetRow(
            icon = Icons.Rounded.Folder,
            title = stringResource(R.string.v1_home_extension_workspace),
            subtitle = stringResource(R.string.v1_home_extension_choose_workspace),
            value = home.projectLabel ?: stringResource(R.string.v1_no_project),
            onClick = onChooseWorkspace,
        )
        HomeSheetRow(
            icon = Icons.Rounded.FolderOpen,
            title = stringResource(R.string.v1_home_extension_manage_projects),
            onClick = onManageProjects,
        )
        Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .height(1.dp)
                .background(colors.divider),
        )
        HomeSheetRow(
            icon = Icons.Rounded.Tune,
            title = stringResource(R.string.v1_home_extension_model),
            value = modelLabel,
            onClick = onOpenModel,
        )
        if (canAttach) {
            HomeSheetRow(
                icon = Icons.Rounded.Add,
                title = stringResource(R.string.v1_home_extension_attach),
                onClick = onAttach,
            )
        }
    }
}

@Composable
private fun HomeSheetRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    value: String? = null,
) {
    val colors = MCode.colors
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MIconTile(
            icon = icon,
            tint = colors.textSecondary,
            size = 36.dp,
            iconSize = 20.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MCode.typography.bodyStrong,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val secondary = value?.takeIf { it.isNotBlank() } ?: subtitle
            if (!secondary.isNullOrBlank()) {
                Text(
                    text = secondary,
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun ProjectPickerSheet(
    home: V1HomeState,
    onSelect: (V1ProjectOption) -> Unit,
    onManageProjects: () -> Unit,
) {
    val colors = MCode.colors
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = MCode.spacing.lg)
                .padding(bottom = 28.dp),
    ) {
        Text(
            text = stringResource(R.string.v1_project_select_title),
            style = MCode.typography.title2,
            color = colors.textPrimary,
            modifier = Modifier.padding(bottom = 10.dp),
        )
        val defaultOption =
            V1ProjectOption(
                path = "",
                label = stringResource(R.string.v1_project_default_option),
            )
        val options = listOf(defaultOption) + home.projectOptions
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEach { option ->
                val selected = (home.selectedProjectPath.orEmpty() == option.path)
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .background(
                                if (selected) colors.surfaceMuted else colors.surfaceRaised,
                                RoundedCornerShape(16.dp),
                            )
                            .clickable { onSelect(option) }
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = if (selected) colors.textPrimary else colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = option.label,
                            style = MCode.typography.bodyStrong,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (option.path.isNotBlank()) {
                            Text(
                                text = option.path,
                                style = MCode.typography.caption,
                                color = colors.textTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = stringResource(R.string.v1_model_picker_selected),
                            tint = colors.textPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp)
                .height(1.dp)
                .background(colors.divider),
        )
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClick = onManageProjects)
                    .padding(horizontal = 6.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.FolderOpen,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.v1_home_manage_projects),
                style = MCode.typography.subhead,
                color = colors.textPrimary,
            )
        }
    }
}
