package com.movn.mcode.v1.more.settings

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MEmptyState
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.feature.settings.SettingsViewModel

@Composable
internal fun V1ModelVisibilityPage(
    app: AndCodeApplication,
    settingsViewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val colors = MCode.colors
    val context = LocalContext.current
    val state by settingsViewModel.state.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var collapsedProviderIds by rememberSaveable { mutableStateOf(listOf<String>()) }

    LaunchedEffect(settingsViewModel) {
        settingsViewModel.refreshProviderAuth()
    }

    val providers =
        state.availableProviders
            .filter { it.id in state.connectedProviderIds }
            .sortedBy { it.name.lowercase() }
    val searchQuery = query.trim()
    val filteredProviders =
        providers.map { provider ->
            val models =
                provider.models.values
                    .filter { it.status != "deprecated" }
                    .filter {
                        searchQuery.isBlank() ||
                            it.name.contains(searchQuery, ignoreCase = true) ||
                            it.id.contains(searchQuery, ignoreCase = true)
                    }
                    .sortedBy { it.name.lowercase() }
            provider to models
        }.filter { it.second.isNotEmpty() }
    val anyMatch = filteredProviders.isNotEmpty()

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .navigationBarsPadding()
                .statusBarsPadding(),
    ) {
        Column(Modifier.fillMaxSize()) {
            V1SettingsTopBar(
                title = stringResource(R.string.v1_model_vis_page_title),
                onBack = onBack,
                actions = {
                    MFloatingIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.v1_model_vis_refresh),
                        onClick = {
                            settingsViewModel.refreshProviderAuth()
                            app.catalogRepository.refreshProvidersOnly()
                        },
                    )
                },
            )
            if (providers.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    MEmptyState(
                        icon = Icons.Rounded.Visibility,
                        title = stringResource(R.string.v1_model_vis_empty_title),
                        body = stringResource(R.string.v1_model_vis_empty_body),
                        actionLabel = stringResource(R.string.v1_model_vis_refresh),
                        onAction = {
                            settingsViewModel.refreshProviderAuth()
                            app.catalogRepository.refreshProvidersOnly()
                        },
                        actionIcon = Icons.Rounded.Refresh,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    item(key = "intro") {
                        Text(
                            text = stringResource(R.string.v1_model_vis_intro),
                            style = MCode.typography.callout,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    item(key = "search") {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.v1_model_vis_search)) },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            colors = mcodeSettingsTextFieldColors(),
                        )
                        Spacer(Modifier.size(8.dp))
                    }
                    filteredProviders.forEach { (provider, models) ->
                        run {
                            val collapsed = searchQuery.isBlank() && provider.id in collapsedProviderIds
                            val visibleCount = models.count { "${provider.id}/${it.id}" !in state.hiddenModelKeys }
                            val triState =
                                when (v1ProviderVisibilityState(visibleCount, models.size)) {
                                    V1TriState.ON -> ToggleableState.On
                                    V1TriState.OFF -> ToggleableState.Off
                                    V1TriState.INDETERMINATE -> ToggleableState.Indeterminate
                                }
                            item(key = "provider-${provider.id}") {
                                ProviderVisibilityHeader(
                                    name = provider.name,
                                    visibleCount = visibleCount,
                                    total = models.size,
                                    collapsed = collapsed,
                                    triState = triState,
                                    onToggleCollapsed = {
                                        if (searchQuery.isBlank()) {
                                            collapsedProviderIds =
                                                if (provider.id in collapsedProviderIds) {
                                                    collapsedProviderIds - provider.id
                                                } else {
                                                    collapsedProviderIds + provider.id
                                                }
                                        }
                                    },
                                    onSetAllVisible = { visible ->
                                        settingsViewModel.setModelsVisible(
                                            provider.id,
                                            models.map { it.id },
                                            visible,
                                        )
                                    },
                                )
                            }
                            if (!collapsed) {
                                items(models, key = { "model-${provider.id}-${it.id}" }) { model ->
                                    ModelVisibilityRow(
                                        name = model.name,
                                        id = model.id,
                                        visible = "${provider.id}/${model.id}" !in state.hiddenModelKeys,
                                        onToggle = { settingsViewModel.toggleModelVisibility(provider.id, model.id) },
                                    )
                                }
                            }
                            item(key = "divider-${provider.id}") {
                                V1SettingsDivider()
                            }
                        }
                    }
                    if (!anyMatch) {
                        item(key = "no-matches") {
                            Text(
                                text = stringResource(R.string.v1_model_vis_no_matches, searchQuery),
                                style = MCode.typography.callout,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(vertical = 24.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderVisibilityHeader(
    name: String,
    visibleCount: Int,
    total: Int,
    collapsed: Boolean,
    triState: ToggleableState,
    onToggleCollapsed: () -> Unit,
    onSetAllVisible: (Boolean) -> Unit,
) {
    val colors = MCode.colors
    val toggleAllLabel = stringResource(R.string.v1_model_vis_toggle_all, name)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 14.dp, bottom = 4.dp)
                .clickable(role = Role.Button, onClick = onToggleCollapsed),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = if (collapsed) Icons.Rounded.ChevronRight else Icons.Rounded.ExpandMore,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = stringResource(R.string.v1_model_vis_provider_count, name, visibleCount, total),
            style = MCode.typography.subhead,
            fontWeight = FontWeight.SemiBold,
            color = colors.accent,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        TriStateCheckbox(
            state = triState,
            onClick = {
                val showAll =
                    when (v1ProviderVisibilityState(visibleCount, total)) {
                        V1TriState.ON -> v1ShowAllOnToggle(V1TriState.ON)
                        V1TriState.OFF -> v1ShowAllOnToggle(V1TriState.OFF)
                        V1TriState.INDETERMINATE -> v1ShowAllOnToggle(V1TriState.INDETERMINATE)
                    }
                onSetAllVisible(showAll)
            },
            modifier = Modifier.semantics { contentDescription = toggleAllLabel },
        )
    }
}

@Composable
private fun ModelVisibilityRow(
    name: String,
    id: String,
    visible: Boolean,
    onToggle: () -> Unit,
) {
    val colors = MCode.colors
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onToggle)
                .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Checkbox(checked = visible, onCheckedChange = { onToggle() })
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = MCode.typography.body,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = id,
                style = MCode.typography.footnote,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
