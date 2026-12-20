package com.movn.mcode.v1.more.files

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.theme.MCode
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.LocalRuntimeStatus
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.runtime.RuntimeType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun runtimeDisplayName(target: RuntimeTarget): String =
    when (target.agent) {
        LocalAgent.OPEN_CODE -> "OpenCode"
        LocalAgent.ANTIGRAVITY -> "Antigravity"
        LocalAgent.CODEX -> "Codex"
        null -> target.displayName
    }

internal fun runtimeHeaderLabel(
    target: RuntimeTarget?,
    state: RuntimeState?,
    localStatus: LocalRuntimeStatus,
): String {
    val resolved = target ?: return "未选择运行时"
    val name = runtimeDisplayName(resolved)
    val stateLabel =
        if (resolved.type == RuntimeType.LOCAL && resolved.agent == LocalAgent.OPEN_CODE) {
            when (localStatus) {
                LocalRuntimeStatus.NotInstalled -> "未安装"
                is LocalRuntimeStatus.Installing -> "安装中"
                is LocalRuntimeStatus.Updating -> "更新中"
                is LocalRuntimeStatus.Ready -> if (state is RuntimeState.Connected) "已连接" else "已就绪"
                is LocalRuntimeStatus.Broken -> "环境异常"
                is LocalRuntimeStatus.UnsupportedAbi -> "不支持"
            }
        } else {
            when (state) {
                is RuntimeState.Connected -> "已连接"
                RuntimeState.Connecting -> "连接中"
                is RuntimeState.Failed -> "连接失败"
                is RuntimeState.Unavailable -> "不可用"
                RuntimeState.Disconnected -> "未连接"
                null -> "状态未知"
            }
        }
    return "$name · $stateLabel"
}

@Composable
internal fun V1FilesLoadingRow(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = MCode.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            color = colors.accent,
            strokeWidth = 2.dp,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MCode.typography.footnote,
            color = colors.textSecondary,
        )
    }
}

internal fun formatDeliverableTime(timestamp: Long): String {
    if (timestamp <= 0L) return "时间未知"
    return runCatching {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date(timestamp))
    }.getOrDefault("时间未知")
}

internal fun formatFileSizeText(bytes: Long): String {
    if (bytes < 0L) return ""
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }
}
