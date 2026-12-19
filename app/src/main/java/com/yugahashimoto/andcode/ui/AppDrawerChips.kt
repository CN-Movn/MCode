package com.yugahashimoto.andcode.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.runtime.WorkspaceRef

// The drawer's compact pickers: project header and project chips.

@Composable
internal fun DrawerProjectsSection(
    workspaces: List<WorkspaceRef>,
    selectedProjectFilter: String?,
    collapsed: Boolean,
    onToggle: () -> Unit,
    onSelectProjectFilter: (WorkspaceRef?) -> Unit,
    onAddProject: () -> Unit,
    searchOpen: Boolean,
    onToggleSearch: () -> Unit,
    projectQuery: String,
    onProjectQueryChange: (String) -> Unit,
) {
    DrawerSectionHeader(
        text = stringResource(R.string.drawer_projects_title),
        collapsed = collapsed,
        onToggle = onToggle,
        trailing = {
            // Icon only: a "+ Add project" text button squeezed the title and was cut off on a phone.
            IconButton(
                onClick = onAddProject,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = stringResource(R.string.cd_add_project),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            // Not while the section is collapsed: the field lives inside it, so the tap would do nothing.
            if (workspaces.isNotEmpty() && !collapsed) {
                IconButton(
                    onClick = onToggleSearch,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = stringResource(R.string.cd_search_projects),
                        tint =
                            if (searchOpen) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        },
    )
    if (workspaces.isNotEmpty()) {
        AnimatedVisibility(visible = !collapsed) {
            Column(modifier = Modifier.padding(bottom = 4.dp)) {
                if (searchOpen) {
                    DrawerSearchField(
                        query = projectQuery,
                        onQueryChange = onProjectQueryChange,
                        hint = stringResource(R.string.drawer_project_search_hint),
                    )
                }
                DrawerProjectChips(
                    workspaces = filterDrawerProjects(workspaces, projectQuery),
                    selectedProjectFilter = selectedProjectFilter,
                    onSelectProjectFilter = onSelectProjectFilter,
                )
            }
        }
    }
}

@Composable
internal fun DrawerProjectChips(
    workspaces: List<WorkspaceRef>,
    selectedProjectFilter: String?,
    onSelectProjectFilter: (WorkspaceRef?) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ProjectFilterChip(
            label = stringResource(R.string.drawer_all_projects),
            selected = selectedProjectFilter.isNullOrBlank(),
            onClick = { onSelectProjectFilter(null) },
        )
        workspaces.forEach { workspace ->
            val selected = workspace.path == selectedProjectFilter
            ProjectFilterChip(
                label = workspace.name,
                selected = selected,
                // Tapping the selected project again returns to the full list, like the All chip.
                onClick = { onSelectProjectFilter(if (selected) null else workspace) },
            )
        }
    }
}

@Composable
private fun ProjectFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.semantics { this.selected = selected },
        shape = RoundedCornerShape(100.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        contentColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        border =
            BorderStroke(
                1.dp,
                if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                } else {
                    MaterialTheme.colorScheme.outline
                },
            ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                if (selected) Icons.Default.FolderOpen else Icons.Default.Folder,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}
