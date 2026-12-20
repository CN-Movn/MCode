package com.movn.mcode.v1.more.archive

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.yugahashimoto.andcode.MainActivity
import com.yugahashimoto.andcode.core.api.PermissionRequest
import com.yugahashimoto.andcode.core.notification.RuntimeNotificationHelper

internal data class V1PermissionSummary(
    val tag: String,
    val details: List<String>,
)

/**
 * The one-line permission label and its detail rows, matching the chat permission card's summary
 * rules: a single pattern that merely repeats the label is not shown twice.
 */
internal fun v1PermissionSummary(permission: PermissionRequest): V1PermissionSummary {
    val only = permission.patterns.singleOrNull()
    return when {
        only != null && permission.permission.startsWith("$only: ") ->
            V1PermissionSummary(only, listOf(permission.permission))
        only != null && permission.permission == only ->
            V1PermissionSummary(only, emptyList())
        else -> V1PermissionSummary(permission.permission, permission.patterns)
    }
}

/** Case-insensitive ranges of [query] inside [text], in ascending order and never overlapping. */
internal fun v1HighlightRanges(
    text: String,
    query: String,
): List<IntRange> {
    val needle = query.trim()
    if (needle.isEmpty() || text.isEmpty()) return emptyList()
    val ranges = mutableListOf<IntRange>()
    var at = text.indexOf(needle, ignoreCase = true)
    while (at >= 0) {
        ranges += at until (at + needle.length)
        at = text.indexOf(needle, at + needle.length.coerceAtLeast(1), ignoreCase = true)
    }
    return ranges
}

internal sealed interface V1RelativeTime {
    data object JustNow : V1RelativeTime

    data class Minutes(val value: Long) : V1RelativeTime

    data class Hours(val value: Long) : V1RelativeTime

    data class Days(val value: Long) : V1RelativeTime
}

internal fun v1RelativeTime(
    nowMillis: Long,
    timestampMillis: Long,
): V1RelativeTime {
    val minutes = ((nowMillis - timestampMillis).coerceAtLeast(0L)) / 60_000L
    val hours = minutes / 60L
    val days = hours / 24L
    return when {
        minutes < 1L -> V1RelativeTime.JustNow
        hours < 1L -> V1RelativeTime.Minutes(minutes)
        days < 1L -> V1RelativeTime.Hours(hours)
        else -> V1RelativeTime.Days(days)
    }
}

/**
 * Opens a session through the app's existing notification deep-link extras so screens that do not
 * own the root nav controller can still reach the new chat route when no root callback is wired.
 */
internal fun v1OpenSessionViaDeepLink(
    context: Context,
    runtimeId: String?,
    sessionId: String,
): Boolean =
    runCatching {
        val intent =
            Intent(context, MainActivity::class.java)
                .putExtra(RuntimeNotificationHelper.EXTRA_TARGET_SESSION_ID, sessionId)
                .apply {
                    runtimeId?.takeIf(String::isNotBlank)?.let {
                        putExtra(RuntimeNotificationHelper.EXTRA_RUNTIME_ID, it)
                    }
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
        context.startActivity(intent)
        true
    }.getOrDefault(false)
