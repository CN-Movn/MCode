package com.movn.mcode.v1.bots.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.model.AgentKind
import com.movn.mcode.core.model.BotMemorySource
import com.yugahashimoto.andcode.data.schedule.CronExpression
import com.yugahashimoto.andcode.data.schedule.Schedule
import com.yugahashimoto.andcode.data.schedule.ScheduleRunStatus
import com.yugahashimoto.andcode.feature.workspace.WorkspaceFolders
import com.yugahashimoto.andcode.runtime.LocalAgent
import com.yugahashimoto.andcode.runtime.RuntimeState
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Icon ids understood by V1BotsScreen's preset avatar renderer. */
internal val BotAvatarIconIds: List<String> = listOf("code", "shield", "book", "layers", "terminal", "search", "edit")

/** Color ids understood by V1BotsScreen's preset avatar renderer. */
internal val BotAvatarColorIds: List<String> = listOf("blue", "green", "amber", "purple", "teal", "orange")

/** One of the nine tappable preset avatars in the Bot editor (icon + color combination). */
internal data class BotAvatarPreset(
    val id: String,
    val iconId: String,
    val colorId: String,
    val label: String,
)

/** The nine default avatar presets shown in the 5-column, 2-row picker. */
internal val BotAvatarPresets: List<BotAvatarPreset> =
    listOf(
        BotAvatarPreset("code-blue", "code", "blue", "代码"),
        BotAvatarPreset("shield-green", "shield", "green", "审查"),
        BotAvatarPreset("book-purple", "book", "purple", "研究"),
        BotAvatarPreset("layers-amber", "layers", "amber", "架构"),
        BotAvatarPreset("terminal-teal", "terminal", "teal", "终端"),
        BotAvatarPreset("search-orange", "search", "orange", "检索"),
        BotAvatarPreset("edit-green", "edit", "green", "编辑"),
        BotAvatarPreset("code-purple", "code", "purple", "开发"),
        BotAvatarPreset("shield-blue", "shield", "blue", "安全"),
    )

/**
 * Picks a random icon/color pair for the tenth "random" avatar button. The current pair is
 * skipped when possible so tapping random always produces a visible change.
 */
internal fun randomBotAvatar(
    currentIconId: String,
    currentColorId: String,
    random: kotlin.random.Random = kotlin.random.Random.Default,
): Pair<String, String> {
    val currentIcon = canonicalAvatarIconId(currentIconId)
    val currentColor = canonicalAvatarColorId(currentColorId)
    val all =
        BotAvatarIconIds.flatMap { icon ->
            BotAvatarColorIds.map { color -> icon to color }
        }
    val alternatives = all.filterNot { (icon, color) -> icon == currentIcon && color == currentColor }
    return alternatives.ifEmpty { all }.random(random)
}

/** Maps stored/legacy avatar icon ids onto the canonical ids supported by the preset picker. */
internal fun canonicalAvatarIconId(key: String): String =
    when (key.lowercase()) {
        "shield", "review" -> "shield"
        "book", "research" -> "book"
        "layers", "ops" -> "layers"
        "terminal" -> "terminal"
        "search" -> "search"
        "edit" -> "edit"
        else -> "code"
    }

/** Maps stored/legacy avatar color ids onto the canonical ids supported by the preset picker. */
internal fun canonicalAvatarColorId(key: String): String =
    when (key.lowercase()) {
        "green" -> "green"
        "amber" -> "amber"
        "purple" -> "purple"
        "teal" -> "teal"
        "orange" -> "orange"
        else -> "blue"
    }

internal fun botAvatarIconFor(key: String): ImageVector =
    when (key.lowercase()) {
        "shield", "review" -> Icons.Rounded.Shield
        "book", "research" -> Icons.Rounded.Book
        "layers", "ops" -> Icons.Rounded.Layers
        "terminal" -> Icons.Rounded.Terminal
        "search" -> Icons.Rounded.Search
        "edit" -> Icons.Rounded.Edit
        else -> Icons.Rounded.Code
    }

@Composable
internal fun botAvatarTintFor(key: String): Color {
    val colors = MCode.colors
    return when (key.lowercase()) {
        "green" -> colors.success
        "amber" -> colors.warning
        "purple" -> colors.categorySubscription
        "teal" -> colors.categoryMcp
        "orange" -> colors.categoryGit
        else -> colors.accent
    }
}

@Composable
internal fun botAvatarContainerFor(key: String): Color {
    val colors = MCode.colors
    val alpha = if (colors.isDark) 0.20f else 0.14f
    return botAvatarTintFor(key).copy(alpha = alpha)
}

/** The Bot's stored agent kind, mapped from the app's local runtime agent enum by stable id. */
internal fun LocalAgent.toAgentKind(): AgentKind? = AgentKind.fromId(id)

internal fun LocalAgent.isSameAgent(kind: AgentKind): Boolean = id == kind.id

internal fun runtimeTargetSelectable(state: RuntimeState): Boolean =
    state !is RuntimeState.Unavailable && state !is RuntimeState.Failed

internal fun runtimeStateLabel(state: RuntimeState): String =
    when (state) {
        RuntimeState.Disconnected -> "未连接"
        RuntimeState.Connecting -> "连接中…"
        is RuntimeState.Connected -> "已连接 · ${state.version}"
        is RuntimeState.Unavailable -> "不可用：${state.reason}"
        is RuntimeState.Failed -> "异常：${state.message}"
    }

private val DATE_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.SIMPLIFIED_CHINESE)

internal fun formatDateTime(epochMillis: Long): String =
    DATE_TIME_FORMATTER.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))

internal fun formatRelativeTime(
    epochMillis: Long,
    now: Long = System.currentTimeMillis(),
): String {
    val diff = now - epochMillis
    return when {
        diff < 0L -> formatDateTime(epochMillis)
        diff < 60_000L -> "刚刚"
        diff < 3_600_000L -> "${diff / 60_000L} 分钟前"
        diff < 86_400_000L -> "${diff / 3_600_000L} 小时前"
        diff < 7L * 86_400_000L -> "${diff / 86_400_000L} 天前"
        else -> formatDateTime(epochMillis)
    }
}

internal fun memorySourceLabel(source: BotMemorySource): String =
    when (source) {
        BotMemorySource.USER -> "手动编辑"
        BotMemorySource.AGENT_TIDY -> "Agent 整理"
        BotMemorySource.CREATED -> "初始版本"
        BotMemorySource.RESTORED -> "恢复版本"
    }

internal fun scheduleRunStatusLabel(status: ScheduleRunStatus): String =
    when (status) {
        ScheduleRunStatus.PENDING -> "等待中"
        ScheduleRunStatus.RUNNING -> "运行中"
        ScheduleRunStatus.COMPLETED -> "已完成"
        ScheduleRunStatus.FAILED -> "失败"
        ScheduleRunStatus.SKIPPED -> "已跳过"
    }

internal fun scheduleTimingLabel(schedule: Schedule): String {
    val oneTime = schedule.oneTimeAt
    if (oneTime != null) return "单次 · ${formatDateTime(oneTime)}"
    val cron = schedule.cron ?: return "未设置触发时间"
    val parsed = CronExpression.parse(cron)
    val friendly =
        if (parsed != null && parsed.hours.size == 1 && parsed.minutes.size == 1) {
            val time = "%02d:%02d".format(parsed.hours.first(), parsed.minutes.first())
            val daily = parsed.daysOfMonth == (1..31).toList() && parsed.daysOfWeek == (0..6).toList()
            val weekly = parsed.daysOfMonth == (1..31).toList() && parsed.daysOfWeek.size == 1
            val monthly = parsed.daysOfMonth.size == 1 && parsed.daysOfWeek == (0..6).toList()
            when {
                daily -> "每天 $time"
                weekly -> "每周${chineseWeekday(parsed.daysOfWeek.first())} $time"
                monthly -> "每月 ${parsed.daysOfMonth.first()} 日 $time"
                else -> null
            }
        } else {
            null
        }
    return if (friendly != null) "$friendly（$cron）" else "Cron · $cron"
}

private fun chineseWeekday(cronDay: Int): String =
    when (cronDay) {
        0 -> "日"
        1 -> "一"
        2 -> "二"
        3 -> "三"
        4 -> "四"
        5 -> "五"
        else -> "六"
    }

internal fun thinkingLevelLabel(level: String): String =
    when (level.lowercase()) {
        "none" -> "关闭"
        "minimal" -> "最低"
        "low" -> "低"
        "medium" -> "中"
        "high" -> "高"
        "xhigh" -> "超高"
        "max" -> "最大"
        "ultra" -> "极限"
        else -> level.replaceFirstChar { it.uppercase() }
    }

internal sealed interface TriggerValidation {
    data class Valid(
        val oneTimeAt: Long?,
        val cron: String?,
        val nextFireAtMillis: Long?,
    ) : TriggerValidation

    data class Invalid(val message: String) : TriggerValidation
}

/** Parses `HH:mm` (also accepts a single-digit hour such as `9:05`). */
internal fun parseClockTime(text: String): LocalTime? {
    val trimmed = text.trim()
    val match = Regex("^(\\d{1,2}):(\\d{2})$").matchEntire(trimmed)
    if (match != null) {
        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return LocalTime.of(hour, minute)
    }
    return runCatching { LocalTime.parse(trimmed) }.getOrNull()
}

internal fun validateOneTimeTrigger(
    dateText: String,
    timeText: String,
    now: Long = System.currentTimeMillis(),
): TriggerValidation {
    val date = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull()
        ?: return TriggerValidation.Invalid("日期格式无效，请使用 YYYY-MM-DD")
    val time = parseClockTime(timeText)
        ?: return TriggerValidation.Invalid("时间格式无效，请使用 HH:mm（例如 09:30）")
    val millis =
        date.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    if (millis <= now) return TriggerValidation.Invalid("单次执行时间必须晚于当前时间")
    return TriggerValidation.Valid(oneTimeAt = millis, cron = null, nextFireAtMillis = millis)
}

internal fun validateCronTrigger(
    cronText: String,
    now: Long = System.currentTimeMillis(),
): TriggerValidation {
    val expression = cronText.trim()
    if (expression.isEmpty()) return TriggerValidation.Invalid("请输入 Cron 表达式")
    val parsed = CronExpression.parse(expression)
        ?: return TriggerValidation.Invalid("Cron 表达式无效，需为五段式：分 时 日 月 周")
    val next = parsed.nextAfter(now)
        ?: return TriggerValidation.Invalid("该 Cron 表达式没有未来的触发时间")
    return TriggerValidation.Valid(oneTimeAt = null, cron = expression, nextFireAtMillis = next)
}

/** Normalizes a user-entered sandbox working directory to the canonical guest spelling. */
internal fun normalizedWorkingDirectory(raw: String): String =
    WorkspaceFolders.canonicalGuestPath(raw.trim())
