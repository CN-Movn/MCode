package com.yugahashimoto.andcode.feature.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.core.api.DeliveredFile
import com.yugahashimoto.andcode.core.api.FileChangeKind
import com.yugahashimoto.andcode.core.api.TurnFileChange
import com.yugahashimoto.andcode.data.artifacts.TurnArtifactsRecord
import com.yugahashimoto.andcode.ui.components.fileTypeVisual

private const val SHOWN_CHANGE_FILES = 3
private const val SHOWN_DELIVERED_FILES = 4

/** One turn's change and delivery cards, rendered after its final assistant reply. */
@Composable
internal fun TurnArtifactsCardGroup(
    record: TurnArtifactsRecord,
    onOpenChangeFile: (TurnFileChange) -> Unit,
    onViewAllChanges: () -> Unit,
    onOpenDelivered: (DeliveredFile) -> Unit,
    onSaveDelivered: (DeliveredFile) -> Unit,
    onShareDelivered: (DeliveredFile) -> Unit,
    onLocateDelivered: (DeliveredFile) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (record.changedFiles.isNotEmpty()) {
            TurnChangeCard(
                files = record.changedFiles,
                onOpenFile = onOpenChangeFile,
                onViewAll = onViewAllChanges,
            )
        }
        if (record.deliveredFiles.isNotEmpty()) {
            TurnDeliverCard(
                files = record.deliveredFiles,
                onOpen = onOpenDelivered,
                onSave = onSaveDelivered,
                onShare = onShareDelivered,
                onLocate = onLocateDelivered,
            )
        }
    }
}

@Composable
private fun TurnChangeCard(
    files: List<TurnFileChange>,
    onOpenFile: (TurnFileChange) -> Unit,
    onViewAll: () -> Unit,
) {
    val shown = if (files.size <= SHOWN_CHANGE_FILES) files else files.take(SHOWN_CHANGE_FILES)
    val hidden = files.size - shown.size
    TurnArtifactSurface {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.turn_changes_title, files.size),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        shown.forEach { file ->
            ChangeFileRow(file = file, onClick = { onOpenFile(file) })
        }
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 14.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        )
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClick = onViewAll)
                    .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.turn_changes_view_all),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            if (hidden > 0) {
                Text(
                    text = stringResource(R.string.turn_changes_more_files, hidden),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Icon(
                imageVector = Icons.Default.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun ChangeFileRow(
    file: TurnFileChange,
    onClick: () -> Unit,
) {
    val statusColor =
        when (file.kind) {
            FileChangeKind.CREATED -> MaterialTheme.colorScheme.primary
            FileChangeKind.DELETED -> MaterialTheme.colorScheme.error
            FileChangeKind.MODIFIED -> MaterialTheme.colorScheme.tertiary
        }
    val statusLabel =
        stringResource(
            when (file.kind) {
                FileChangeKind.CREATED -> R.string.turn_changes_created
                FileChangeKind.DELETED -> R.string.turn_changes_deleted
                FileChangeKind.MODIFIED -> R.string.turn_changes_modified
            },
        )
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 44.dp)
                .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.InsertDriveFile,
            contentDescription = null,
            tint = statusColor,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = file.displayPath.substringAfterLast('/').ifBlank { file.displayPath },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = statusLabel,
            style = MaterialTheme.typography.labelSmall,
            color = statusColor,
            maxLines = 1,
        )
        DiffCountsText(additions = file.additions, deletions = file.deletions)
    }
}

@Composable
private fun DiffCountsText(
    additions: Int,
    deletions: Int,
) {
    val parts = buildList {
        if (additions > 0 || deletions == 0) add("+$additions" to MaterialTheme.colorScheme.primary)
        if (deletions > 0) add("−$deletions" to MaterialTheme.colorScheme.error)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        parts.forEach { (text, color) ->
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TurnDeliverCard(
    files: List<DeliveredFile>,
    onOpen: (DeliveredFile) -> Unit,
    onSave: (DeliveredFile) -> Unit,
    onShare: (DeliveredFile) -> Unit,
    onLocate: (DeliveredFile) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val collapsible = files.size > SHOWN_DELIVERED_FILES
    val shown = if (collapsible && !expanded) files.take(SHOWN_DELIVERED_FILES) else files
    TurnArtifactSurface {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Description,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.turn_delivered_title, files.size),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            SnapshotSavedBadge()
        }
        shown.forEach { file ->
            DeliveredFileRow(
                file = file,
                onOpen = { onOpen(file) },
                onSave = { onSave(file) },
                onShare = { onShare(file) },
                onLocate = { onLocate(file) },
            )
        }
        if (collapsible) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 14.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) { expanded = !expanded }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text =
                        if (expanded) {
                            stringResource(R.string.turn_delivered_collapse)
                        } else {
                            stringResource(R.string.turn_delivered_all_files, files.size)
                        },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        } else {
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun SnapshotSavedBadge() {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
        contentColor = MaterialTheme.colorScheme.primary,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(12.dp))
            Text(
                text = stringResource(R.string.turn_delivered_snapshot_saved),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DeliveredFileRow(
    file: DeliveredFile,
    onOpen: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onLocate: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val visual = remember(file.name, file.mime) { fileTypeVisual(file.name, file.mime) }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onOpen)
                .heightIn(min = 52.dp)
                .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = visual.color.copy(alpha = 0.14f),
            modifier = Modifier.size(38.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = visual.icon,
                    contentDescription = null,
                    tint = visual.color,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = file.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val detail = file.description?.takeIf { it.isNotBlank() }
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.turn_delivered_more),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.turn_delivered_preview)) },
                    onClick = {
                        menuOpen = false
                        onOpen()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.turn_delivered_save)) },
                    onClick = {
                        menuOpen = false
                        onSave()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.turn_delivered_share)) },
                    onClick = {
                        menuOpen = false
                        onShare()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.turn_delivered_locate)) },
                    onClick = {
                        menuOpen = false
                        onLocate()
                    },
                )
            }
        }
    }
}

@Composable
private fun TurnArtifactSurface(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.9f)),
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}
