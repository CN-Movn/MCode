package com.movn.mcode.feature.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MComposer
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.component.MPrimaryButton
import com.movn.mcode.core.designsystem.component.MVerticalSpacer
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
    var projectSheetOpen by rememberSaveable { mutableStateOf(false) }
    var agentSheetOpen by rememberSaveable { mutableStateOf(false) }
    var modelSheetOpen by rememberSaveable { mutableStateOf(false) }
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

        if (!home.runtimeNotice.isNullOrBlank()) {
            MInlineBanner(
                text = home.runtimeNotice,
                tone = MBannerTone.WARNING,
                actionLabel = stringResource(R.string.v1_configure_runtime),
                onAction = actions.onOpenAgents,
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HomeChip(
                icon = Icons.Rounded.SmartToy,
                text = home.agentLabel,
                contentDescription = stringResource(R.string.v1_chip_agent_desc),
                available = home.agentAvailable,
                showChevron = true,
                onClick = { agentSheetOpen = true },
            )
            HomeChip(
                icon = null,
                text = home.modelLabel,
                contentDescription = stringResource(R.string.v1_chip_model_desc),
                available = home.agentAvailable,
                showChevron = true,
                onClick = { modelSheetOpen = true },
            )
            HomeChip(
                icon = Icons.Rounded.Folder,
                text = home.projectLabel ?: stringResource(R.string.v1_no_project),
                contentDescription = stringResource(R.string.v1_chip_project_desc),
                available = true,
                showChevron = true,
                onClick = { projectSheetOpen = true },
                modifier = Modifier.weight(1f, fill = false),
            )
        }

        MComposer(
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
            onMic = actions.onOpenVoiceInput,
            canSend = prompt.isNotBlank() && home.agentAvailable,
            sendContentDescription = stringResource(R.string.v1_home_send),
            micContentDescription = stringResource(R.string.v1_home_mic),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(bottomInset))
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
            )
        }
    }

    if (agentSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { agentSheetOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surfaceRaised,
        ) {
            ChoicePickerSheet(
                title = stringResource(R.string.v1_pick_agent_title),
                emptyText = stringResource(R.string.v1_pick_agent_empty),
                onOpenManagement = {
                    agentSheetOpen = false
                    actions.onOpenAgents()
                },
                options =
                    home.agentOptions.map { option ->
                        ChoiceOption(
                            key = option.runtimeId,
                            label = option.label,
                            subtitle = option.subtitle,
                            selected = option.selected,
                            enabled = option.enabled,
                            onSelect = {
                                actions.onSelectAgent(option)
                                agentSheetOpen = false
                            },
                        )
                    },
            )
        }
    }

    if (modelSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { modelSheetOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surfaceRaised,
        ) {
            ChoicePickerSheet(
                title = stringResource(R.string.v1_pick_model_title),
                emptyText = stringResource(R.string.v1_pick_model_empty),
                onOpenManagement = {
                    modelSheetOpen = false
                    actions.onOpenAgents()
                },
                options =
                    home.modelOptions.map { option ->
                        ChoiceOption(
                            key = "${option.providerId}/${option.modelId}",
                            label = option.label,
                            subtitle = option.subtitle,
                            selected = option.selected,
                            enabled = true,
                            onSelect = {
                                actions.onSelectModel(option)
                                modelSheetOpen = false
                            },
                        )
                    },
            )
        }
    }
}

private data class ChoiceOption(
    val key: String,
    val label: String,
    val subtitle: String?,
    val selected: Boolean,
    val enabled: Boolean,
    val onSelect: () -> Unit,
)

@Composable
private fun ChoicePickerSheet(
    title: String,
    emptyText: String,
    onOpenManagement: () -> Unit,
    options: List<ChoiceOption>,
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
            text = title,
            style = MCode.typography.title2,
            color = colors.textPrimary,
            modifier = Modifier.padding(bottom = 10.dp),
        )
        if (options.isEmpty()) {
            Text(
                text = emptyText,
                style = MCode.typography.callout,
                color = colors.textSecondary,
                modifier = Modifier.padding(vertical = 12.dp),
            )
            MPrimaryButton(
                text = stringResource(R.string.v1_open_agents),
                onClick = onOpenManagement,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                options.forEach { option ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .background(
                                    if (option.selected) colors.accentSoft else colors.surfaceRaised,
                                    RoundedCornerShape(16.dp),
                                )
                                .clickable(enabled = option.enabled, onClick = option.onSelect)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = option.label,
                                style = MCode.typography.bodyStrong,
                                color =
                                    when {
                                        !option.enabled -> colors.textTertiary
                                        option.selected -> colors.accent
                                        else -> colors.textPrimary
                                    },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!option.subtitle.isNullOrBlank()) {
                                Text(
                                    text = option.subtitle,
                                    style = MCode.typography.caption,
                                    color = colors.textTertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (option.selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private enum class GreetingPeriod { MORNING, AFTERNOON, EVENING }

@Composable
private fun HomeChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    text: String,
    contentDescription: String,
    available: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    showChevron: Boolean = false,
) {
    val colors = MCode.colors
    if (onClick == null) {
        Row(
            modifier =
                modifier
                    .height(MCode.sizes.chipHeight)
                    .background(colors.surfaceStrong, RoundedCornerShape(MCode.radii.full))
                    .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (available) colors.textPrimary else colors.textTertiary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MCode.typography.subhead,
                color = if (available) colors.textPrimary else colors.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    } else {
        MPillButton(
            text = text,
            onClick = onClick,
            leadingIcon = icon,
            trailingIcon = if (showChevron) Icons.Rounded.ExpandMore else null,
            contentDescription = contentDescription,
            modifier = modifier,
        )
    }
}

@Composable
private fun ProjectPickerSheet(
    home: V1HomeState,
    onSelect: (V1ProjectOption) -> Unit,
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
                                if (selected) colors.accentSoft else colors.surfaceRaised,
                                RoundedCornerShape(16.dp),
                            )
                            .clickable { onSelect(option) }
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = if (selected) colors.accent else colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = option.label,
                            style = MCode.typography.bodyStrong,
                            color = if (selected) colors.accent else colors.textPrimary,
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
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}
