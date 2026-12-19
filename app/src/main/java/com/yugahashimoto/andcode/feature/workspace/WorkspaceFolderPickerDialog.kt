package com.yugahashimoto.andcode.feature.workspace

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.core.storage.DeviceStorageAccess

/**
 * Walks the on-device environment so an existing directory can be made a working folder or the
 * app's default workspace.
 *
 * Selects the folder that is open, not one highlighted in the list: the user has to be able to pick
 * a directory whose own contents they just looked at, and that is also how they reach a folder with
 * no subfolders at all.
 */
@Composable
internal fun WorkspaceFolderPickerDialog(
    picker: FolderPickerState,
    onOpenChild: (String) -> Unit,
    onUp: () -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    onDeviceStorageAccessChanged: () -> Unit = {},
    onOpenDeviceStorage: () -> Unit = {},
) {
    val atRoot = picker.path == WorkspaceFolders.GUEST_ROOT
    val requestDeviceStorage = rememberDeviceStorageRequest(onDeviceStorageAccessChanged)
    var showAllFilesWarning by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (picker.setAsDefault) R.string.default_workspace_dialog_title else R.string.workspace_choose_folder,
                ),
            )
        },
        text = {
            Column {
                if (picker.unavailable) {
                    Text(
                        stringResource(R.string.workspace_folder_picker_unavailable),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    return@Column
                }
                Text(
                    text =
                        if (picker.path == WorkspaceFolders.DEVICE_STORAGE_PATH) {
                            stringResource(R.string.workspace_phone_storage_path)
                        } else {
                            picker.path
                        },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                if (picker.isLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    if (!atRoot) {
                        item {
                            FolderPickerRow(
                                icon = Icons.Default.ArrowUpward,
                                label = stringResource(R.string.workspace_folder_picker_up),
                                onClick = onUp,
                            )
                        }
                    }
                    if (
                        picker.deviceStorageAvailable &&
                        picker.path != WorkspaceFolders.DEVICE_STORAGE_PATH &&
                        !picker.path.startsWith("${WorkspaceFolders.DEVICE_STORAGE_PATH}/")
                    ) {
                        item {
                            FolderPickerRow(
                                icon = Icons.Default.PhoneAndroid,
                                label = stringResource(R.string.workspace_phone_storage_row),
                                onClick = onOpenDeviceStorage,
                            )
                        }
                    }
                    // Only at the root: that is where the device's own storage would be listed, so
                    // it is where its absence is the thing the user is looking at.
                    if (!com.yugahashimoto.andcode.BuildConfig.IS_PLAY_DISTRIBUTION && atRoot && !picker.deviceStorageAvailable) {
                        item {
                            FolderPickerRow(
                                icon = Icons.Default.PhoneAndroid,
                                label = stringResource(R.string.workspace_device_storage_row),
                                onClick = { showAllFilesWarning = true },
                            )
                            Text(
                                stringResource(R.string.workspace_device_storage_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                    items(picker.directories, key = { it }) { name ->
                        val label =
                            when {
                                atRoot && name == "sdcard" -> stringResource(R.string.workspace_phone_storage_row)
                                atRoot && name == "workspace" -> stringResource(R.string.workspace_app_workspace_label)
                                atRoot && name == "storage" -> stringResource(R.string.workspace_storage_volumes_label)
                                else -> name
                            }
                        FolderPickerRow(
                            icon = if (atRoot && name == "sdcard") Icons.Default.PhoneAndroid else Icons.Default.Folder,
                            label = label,
                            onClick = { onOpenChild(name) },
                        )
                    }
                    if (picker.directories.isEmpty() && !picker.isLoading) {
                        item {
                            Text(
                                stringResource(R.string.workspace_folder_picker_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            // The environment root itself is not a project; anything below it can be one.
            Button(onClick = onConfirm, enabled = !picker.unavailable && !atRoot) {
                Text(stringResource(R.string.workspace_folder_picker_select))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )

    if (showAllFilesWarning) {
        RiskWarningDialog(
            titleRes = R.string.risk_warning_all_files_title,
            bodyRes = R.string.risk_warning_all_files_body,
            onConfirm = {
                showAllFilesWarning = false
                requestDeviceStorage()
            },
            onDismiss = { showAllFilesWarning = false },
        )
    }
}

/**
 * Sends the user wherever this Android release grants all-files access, and reports back when they
 * return so the caller can list what has just become reachable.
 *
 * Android 11 moved the grant from a permission dialog to a settings screen, so which of the two is
 * launched depends on the platform rather than on anything the caller knows.
 */
@Composable
internal fun rememberDeviceStorageRequest(onChanged: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val access = remember(context) { DeviceStorageAccess(context) }
    val settingsLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { onChanged() }
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onChanged() }
    return {
        val permission = access.runtimePermissions().firstOrNull()
        if (permission != null) {
            permissionLauncher.launch(permission)
        } else {
            // A few devices ship without the per-app screen; the full app list still has the toggle.
            runCatching { settingsLauncher.launch(access.settingsIntent()) }
                .onFailure { runCatching { settingsLauncher.launch(access.settingsFallbackIntent()) } }
        }
    }
}

@Composable
private fun FolderPickerRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onClick() }
                .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Text(label, maxLines = 1)
    }
}
