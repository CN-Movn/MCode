package com.movn.mcode.v1.more.files

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.MBadge
import com.movn.mcode.core.designsystem.component.MBannerTone
import com.movn.mcode.core.designsystem.component.MCard
import com.movn.mcode.core.designsystem.component.MEmptyState
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MIconTile
import com.movn.mcode.core.designsystem.component.MInlineBanner
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.v1.components.fileTypeVisual
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.core.api.DeliveredFile
import com.yugahashimoto.andcode.core.api.FileChangeKind
import com.yugahashimoto.andcode.core.api.OpenCodeSession
import com.yugahashimoto.andcode.core.api.TurnFileChange
import com.yugahashimoto.andcode.data.artifacts.TurnArtifactsRecord
import com.yugahashimoto.andcode.feature.workspace.WorkspaceFolders
import com.yugahashimoto.andcode.runtime.WorkspaceRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

internal data class DeliverableEntry(
    val id: String,
    val timestamp: Long,
    val runtimeId: String,
    val sessionId: String,
    val sessionTitle: String?,
    val sessionDirectory: String?,
    val fileName: String,
    val displayPath: String,
    val payload: DeliverablePayload,
)

internal sealed interface DeliverablePayload {
    data class Delivered(val file: DeliveredFile) : DeliverablePayload

    data class Changed(val change: TurnFileChange) : DeliverablePayload
}

internal data class SessionInfo(
    val runtimeId: String,
    val sessionId: String,
    val title: String?,
    val directory: String?,
)

private data class DeliverableLoadResult(
    val entries: List<DeliverableEntry> = emptyList(),
    val error: String? = null,
    val warning: String? = null,
)

private val artifactsJson = Json { ignoreUnknownKeys = true }

private suspend fun loadDeliverableEntries(
    app: AndCodeApplication,
    sessions: List<SessionInfo>,
): DeliverableLoadResult =
    withContext(Dispatchers.IO) {
        val sessionByKey = linkedMapOf<Pair<String, String>, SessionInfo>()
        sessions.forEach { info ->
            sessionByKey[info.runtimeId to info.sessionId] = info
        }
        val pairs = linkedSetOf<Pair<String, String>>()
        val directory = File(app.filesDir, "artifacts/turns")
        var skipped = 0
        var scanError: String? = null
        if (directory.isDirectory) {
            val listed = directory.listFiles()
            if (listed == null) {
                scanError = "无法读取交付记录目录。"
            } else {
                val files = listed.filter { it.isFile && it.extension == "json" }
                for (file in files) {
                    val text = runCatching { file.readText() }.getOrNull()
                    if (text == null) {
                        skipped += 1
                        continue
                    }
                    val records =
                        runCatching { artifactsJson.decodeFromString<List<TurnArtifactsRecord>>(text) }.getOrNull()
                    if (records == null) {
                        skipped += 1
                        continue
                    }
                    records.forEach { record ->
                        if (record.runtimeId.isBlank() || record.sessionId.isBlank()) return@forEach
                        val key = record.runtimeId to record.sessionId
                        pairs += key
                        if (key !in sessionByKey) {
                            sessionByKey[key] =
                                SessionInfo(record.runtimeId, record.sessionId, title = null, directory = null)
                        }
                    }
                }
            }
        } else if (directory.exists()) {
            scanError = "无法读取交付记录目录。"
        }

        val entries = mutableListOf<DeliverableEntry>()
        for (key in pairs) {
            val (runtimeId, sessionId) = key
            val info = sessionByKey[key]
            val records =
                runCatching { app.turnArtifactsRepository.load(runtimeId, sessionId) }.getOrElse { failure ->
                    if (scanError == null) {
                        scanError = failure.message?.takeIf { it.isNotBlank() } ?: "读取交付记录失败。"
                    }
                    emptyList()
                }
            for (record in records) {
                val timestamp = if (record.completedAt > 0L) record.completedAt else record.startedAt
                record.deliveredFiles.forEach { file ->
                    entries +=
                        DeliverableEntry(
                            id = "delivered:$runtimeId:$sessionId:${record.turnKey}:${file.snapshotId}:${file.path}",
                            timestamp = timestamp,
                            runtimeId = runtimeId,
                            sessionId = sessionId,
                            sessionTitle = info?.title,
                            sessionDirectory = info?.directory,
                            fileName = file.name.ifBlank { file.displayPath.substringAfterLast('/') },
                            displayPath = file.displayPath.ifBlank { file.path },
                            payload = DeliverablePayload.Delivered(file),
                        )
                }
                record.changedFiles.forEachIndexed { index, change ->
                    val display = change.displayPath.ifBlank { change.path }
                    entries +=
                        DeliverableEntry(
                            id = "changed:$runtimeId:$sessionId:${record.turnKey}:$index:$display:${change.kind.name}",
                            timestamp = timestamp,
                            runtimeId = runtimeId,
                            sessionId = sessionId,
                            sessionTitle = info?.title,
                            sessionDirectory = info?.directory,
                            fileName = display.substringAfterLast('/').ifBlank { display },
                            displayPath = display,
                            payload = DeliverablePayload.Changed(change),
                        )
                }
            }
        }
        val sorted =
            entries.sortedWith(
                compareByDescending<DeliverableEntry> { it.timestamp }
                    .thenBy { it.fileName.lowercase() },
            )
        val warnings =
            buildList {
                if (skipped > 0) add("有 $skipped 个交付记录文件无法读取，已跳过。")
            }.joinToString(" ").takeIf { it.isNotBlank() }
        DeliverableLoadResult(
            entries = sorted,
            error = scanError,
            warning = warnings,
        )
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun V1DeliverablesTab(
    app: AndCodeApplication,
    selectedRuntimeId: String?,
    workspacePath: String?,
    workspaces: List<WorkspaceRef>,
    onOpenEntry: (DeliverableEntry) -> Unit,
) {
    val colors = MCode.colors
    val catalogState by app.catalogRepository.state.collectAsState()
    val allSessions by app.catalogRepository.allSessions.collectAsState()
    val targets by app.runtimeRegistry.targets.collectAsState()
    val runtimeNames =
        remember(targets) {
            targets.associate { target -> target.id to runtimeDisplayName(target) }
        }
    val sessions =
        remember(allSessions, catalogState.sessions, selectedRuntimeId, workspaces) {
            val result = mutableListOf<SessionInfo>()
            val seen = mutableSetOf<Pair<String, String>>()
            fun addSession(
                runtimeId: String,
                session: OpenCodeSession,
            ) {
                val key = runtimeId to session.id
                if (!seen.add(key)) return
                val directory =
                    session.directory?.takeIf { it.isNotBlank() }
                        ?: session.projectId
                            ?.takeIf { it.isNotBlank() && it != "global" }
                            ?.let { projectId -> workspaces.firstOrNull { it.projectId == projectId }?.path }
                result +=
                    SessionInfo(
                        runtimeId = runtimeId,
                        sessionId = session.id,
                        title = session.title.takeIf { it.isNotBlank() },
                        directory = directory,
                    )
            }
            allSessions.forEach { ref -> addSession(ref.runtimeId, ref.session) }
            val selectedId = selectedRuntimeId ?: catalogState.runtime?.id
            if (selectedId != null) {
                catalogState.sessions.forEach { session -> addSession(selectedId, session) }
            }
            result
        }

    var refreshToken by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf(DeliverableLoadResult()) }
    var isLoading by remember { mutableStateOf(true) }
    var filter by rememberSaveable { mutableStateOf("ALL") }
    var onlyCurrentWorkspace by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(refreshToken, sessions) {
        isLoading = true
        result = loadDeliverableEntries(app, sessions)
        isLoading = false
    }
    LaunchedEffect(workspacePath) {
        if (workspacePath == null) onlyCurrentWorkspace = false
    }

    val deliveredCount = result.entries.count { it.payload is DeliverablePayload.Delivered }
    val changedCount = result.entries.count { it.payload is DeliverablePayload.Changed }
    val filteredEntries =
        remember(result.entries, filter, onlyCurrentWorkspace, workspacePath) {
            result.entries.filter { entry ->
                val typeMatches =
                    when (filter) {
                        "DELIVERED" -> entry.payload is DeliverablePayload.Delivered
                        "CHANGED" -> entry.payload is DeliverablePayload.Changed
                        else -> true
                    }
                val workspaceMatches =
                    if (onlyCurrentWorkspace) {
                        val targetPath = workspacePath?.let(WorkspaceFolders::normalize)
                        val entryPath = entry.sessionDirectory?.let(WorkspaceFolders::normalize)
                        targetPath != null && entryPath == targetPath
                    } else {
                        true
                    }
                typeMatches && workspaceMatches
            }
        }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "交付记录",
                    style = MCode.typography.title3,
                    color = colors.textPrimary,
                )
                Text(
                    text = "来自各会话中 Agent 交付与修改的文件",
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                )
            }
            MFloatingIconButton(
                icon = Icons.Rounded.Refresh,
                contentDescription = "刷新交付记录",
                onClick = { refreshToken += 1 },
                enabled = !isLoading,
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MPillButton(
                text = "全部（${result.entries.size}）",
                selected = filter == "ALL",
                onClick = { filter = "ALL" },
            )
            MPillButton(
                text = "交付（$deliveredCount）",
                selected = filter == "DELIVERED",
                onClick = { filter = "DELIVERED" },
            )
            MPillButton(
                text = "更改（$changedCount）",
                selected = filter == "CHANGED",
                onClick = { filter = "CHANGED" },
            )
            if (workspacePath != null) {
                MPillButton(
                    text = "仅当前工作区",
                    selected = onlyCurrentWorkspace,
                    onClick = { onlyCurrentWorkspace = !onlyCurrentWorkspace },
                )
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            result.error?.takeIf { it.isNotBlank() }?.let { error ->
                item(key = "deliverables-error") {
                    MInlineBanner(
                        title = "加载交付记录失败",
                        text = error,
                        tone = MBannerTone.ERROR,
                        actionLabel = "重试",
                        onAction = { refreshToken += 1 },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            result.warning?.takeIf { it.isNotBlank() }?.let { warning ->
                item(key = "deliverables-warning") {
                    MInlineBanner(
                        text = warning,
                        tone = MBannerTone.WARNING,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (isLoading && result.entries.isEmpty()) {
                item(key = "deliverables-loading") {
                    V1FilesLoadingRow(
                        text = "正在加载交付记录…",
                        modifier = Modifier.padding(vertical = 28.dp),
                    )
                }
            }
            if (!isLoading && result.entries.isEmpty()) {
                item(key = "deliverables-empty") {
                    MEmptyState(
                        icon = Icons.Rounded.Description,
                        title = "还没有交付记录",
                        body = "让 Agent 在对话中使用 present 交付文件后会出现在这里。",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else if (!isLoading && filteredEntries.isEmpty()) {
                item(key = "deliverables-filtered-empty") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "当前筛选条件下没有记录。",
                            style = MCode.typography.footnote,
                            color = colors.textSecondary,
                        )
                        MPillButton(
                            text = "显示全部",
                            onClick = {
                                filter = "ALL"
                                onlyCurrentWorkspace = false
                            },
                        )
                    }
                }
            } else {
                items(filteredEntries, key = { it.id }) { entry ->
                    DeliverableCard(
                        entry = entry,
                        workspaceText =
                            deliverableWorkspaceText(
                                entry = entry,
                                workspaces = workspaces,
                                runtimeName = runtimeNames[entry.runtimeId],
                            ),
                        onClick = { onOpenEntry(entry) },
                    )
                }
            }
        }
    }
}

internal fun deliverableWorkspaceText(
    entry: DeliverableEntry,
    workspaces: List<WorkspaceRef>,
    runtimeName: String?,
): String {
    val directory = entry.sessionDirectory
    if (!directory.isNullOrBlank()) {
        val name = workspaces.firstOrNull { it.path == directory }?.name ?: WorkspaceFolders.displayName(directory)
        return "$name · $directory"
    }
    val resolvedRuntime = runtimeName?.takeIf { it.isNotBlank() }
    return if (resolvedRuntime != null) {
        "未关联工作区 · 运行时 $resolvedRuntime"
    } else {
        "未关联工作区"
    }
}

@Composable
private fun DeliverableCard(
    entry: DeliverableEntry,
    workspaceText: String,
    onClick: () -> Unit,
) {
    val colors = MCode.colors
    val payload = entry.payload
    val isDelivered = payload is DeliverablePayload.Delivered
    val title = entry.fileName.ifBlank { entry.displayPath }
    val mime = (payload as? DeliverablePayload.Delivered)?.file?.mime
    val visual = remember(title, mime) { fileTypeVisual(title, mime) }

    MCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MIconTile(
                icon = visual.icon,
                tint = visual.color,
                size = 36.dp,
                iconSize = 20.dp,
            )
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = title,
                        style = MCode.typography.bodyStrong,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isDelivered) {
                        MBadge(text = "交付", tint = colors.success, container = colors.successSoft)
                    } else {
                        MBadge(text = "更改", tint = colors.categoryGit, container = colors.surfaceStrong)
                    }
                    if (payload is DeliverablePayload.Changed) {
                        val kindLabel =
                            when (payload.change.kind) {
                                FileChangeKind.CREATED -> "新增"
                                FileChangeKind.MODIFIED -> "修改"
                                FileChangeKind.DELETED -> "删除"
                            }
                        MBadge(text = kindLabel)
                    }
                }
                Spacer(Modifier.size(4.dp))
                Text(
                    text = "工作区：$workspaceText",
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.size(2.dp))
                val meta =
                    buildList {
                        add(formatDeliverableTime(entry.timestamp))
                        when (payload) {
                            is DeliverablePayload.Delivered -> {
                                add("交付文件")
                                if (payload.file.sizeBytes >= 0L) add(formatFileSizeText(payload.file.sizeBytes))
                            }
                            is DeliverablePayload.Changed -> {
                                add("+${payload.change.additions} / -${payload.change.deletions}")
                            }
                        }
                    }.filter { it.isNotBlank() }.joinToString(" · ")
                Text(
                    text = meta,
                    style = MCode.typography.footnote,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val description =
                    (payload as? DeliverablePayload.Delivered)?.file?.description?.takeIf { it.isNotBlank() }
                if (description != null) {
                    Spacer(Modifier.size(2.dp))
                    Text(
                        text = description,
                        style = MCode.typography.footnote,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "打开预览",
                tint = colors.textTertiary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
