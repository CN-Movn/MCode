package com.yugahashimoto.andcode.feature.chat

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.runtime.RateLimitGroup
import com.yugahashimoto.andcode.runtime.RateLimitWindow
import com.yugahashimoto.andcode.runtime.SubscriptionRateLimit
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private const val WARNING_THRESHOLD_PERCENT = 70f
private const val CRITICAL_THRESHOLD_PERCENT = 90f

/**
 * Compact quota gauges placed at the bottom-right corner of the composer (under the send button).
 *
 * Shows one ring per subscription window: `5h` (rolling 5-hour), `W` (weekly) and, for plans that
 * report one (OpenCode Go), `M` (monthly). Each ring's arc and number show the remaining percentage
 * by default, or the consumed percentage when the user toggles the display mode in the quota sheet.
 */
@Composable
fun SubscriptionRateLimitRings(
    rateLimit: SubscriptionRateLimit?,
    selectedModelId: String?,
    supportsMonthly: Boolean,
    showRemaining: Boolean,
    refreshing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val group = rateLimit?.primaryGroup(selectedModelId)
    Row(
        modifier = modifier.testTag("chat-rate-limit-ring"),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QuotaRing(
            label = "5h",
            window = group?.fiveHour,
            fullLabel = stringResource(R.string.rate_limit_window_five_hour),
            showRemaining = showRemaining,
            refreshing = refreshing,
            onClick = onClick,
        )
        QuotaRing(
            label = "W",
            window = group?.weekly,
            fullLabel = stringResource(R.string.rate_limit_window_weekly),
            showRemaining = showRemaining,
            refreshing = refreshing,
            onClick = onClick,
        )
        if (supportsMonthly) {
            QuotaRing(
                label = "M",
                window = group?.monthly,
                fullLabel = stringResource(R.string.rate_limit_window_monthly),
                showRemaining = showRemaining,
                refreshing = refreshing,
                onClick = onClick,
            )
        }
    }
}

@Composable
private fun QuotaRing(
    label: String,
    window: RateLimitWindow?,
    fullLabel: String,
    showRemaining: Boolean,
    refreshing: Boolean,
    onClick: () -> Unit,
) {
    val usedPercent = window?.usedPercent?.coerceIn(0f, 100f)
    val displayPercent = usedPercent?.let { if (showRemaining) 100f - it else it }
    val trackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.20f)
    val ringColor =
        when {
            usedPercent == null -> trackColor
            refreshing -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            else -> rateLimitColor(usedPercent)
        }
    val percentText = displayPercent?.let { "${it.roundToInt()}%" } ?: "--"
    val accessibilityLabel =
        if (displayPercent != null) {
            val pct = displayPercent.roundToInt()
            val phrase =
                stringResource(
                    if (showRemaining) R.string.rate_limit_ring_cd_remaining else R.string.rate_limit_ring_cd_percent,
                    pct,
                )
            "$fullLabel $phrase"
        } else {
            "$fullLabel ${stringResource(R.string.rate_limit_ring_cd_unknown)}"
        }

    Box(
        modifier =
            Modifier
                .size(35.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = accessibilityLabel }
                .testTag("chat-rate-limit-ring-$label"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 2.4.dp.toPx()
            val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            val inset = strokeWidth / 2f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = stroke,
            )
            if (displayPercent != null && displayPercent > 0f) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = (displayPercent / 100f) * 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = stroke,
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = label,
                fontSize = 9.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = percentText,
                fontSize = 8.sp,
                lineHeight = 9.sp,
                fontWeight = FontWeight.Medium,
                color = if (displayPercent == null) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f) else ringColor,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RateLimitDetailSheet(
    backendName: String,
    rateLimit: SubscriptionRateLimit?,
    selectedModelId: String?,
    canRefresh: Boolean,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    showRemaining: Boolean = true,
    onToggleDisplayMode: () -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.rate_limit_sheet_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (backendName.isNotBlank()) {
                        Text(
                            text = backendName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = onToggleDisplayMode,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(50),
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwapHoriz,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text =
                                stringResource(
                                    if (showRemaining) {
                                        R.string.rate_limit_display_remaining
                                    } else {
                                        R.string.rate_limit_display_used
                                    },
                                ),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    }
                    if (canRefresh) {
                        IconButton(onClick = onRefresh, enabled = !refreshing) {
                            if (refreshing) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = stringResource(R.string.rate_limit_refresh_cd),
                                )
                            }
                        }
                    }
                }
            }

            val groups = rateLimit?.groups.orEmpty()
            if (groups.isEmpty()) {
                Text(
                    text =
                        stringResource(
                            if (canRefresh) {
                                R.string.rate_limit_empty_refreshable
                            } else {
                                R.string.rate_limit_empty_passive
                            },
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val primaryId = rateLimit?.primaryGroup(selectedModelId)?.id
                groups.forEach { group ->
                    RateLimitGroupCard(
                        group = group,
                        showHeader = groups.size > 1 || !group.label.isNullOrBlank(),
                        highlighted = groups.size > 1 && group.id == primaryId,
                        showRemaining = showRemaining,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun RateLimitGroupCard(
    group: RateLimitGroup,
    showHeader: Boolean,
    highlighted: Boolean,
    showRemaining: Boolean,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color =
            if (highlighted) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (showHeader) {
                Text(
                    text = group.label ?: group.id,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            group.fiveHour?.let { window ->
                RateLimitWindowRow(
                    label = stringResource(R.string.rate_limit_window_five_hour),
                    window = window,
                    showRemaining = showRemaining,
                )
            }
            group.weekly?.let { window ->
                RateLimitWindowRow(
                    label = stringResource(R.string.rate_limit_window_weekly),
                    window = window,
                    showRemaining = showRemaining,
                )
            }
            group.monthly?.let { window ->
                RateLimitWindowRow(
                    label = stringResource(R.string.rate_limit_window_monthly),
                    window = window,
                    showRemaining = showRemaining,
                )
            }
        }
    }
}

@Composable
private fun RateLimitWindowRow(
    label: String,
    window: RateLimitWindow,
    showRemaining: Boolean,
) {
    val usedPercent = window.usedPercent.coerceIn(0f, 100f)
    val displayPercent = if (showRemaining) 100f - usedPercent else usedPercent
    val barColor = rateLimitColor(usedPercent)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text =
                    stringResource(
                        if (showRemaining) R.string.rate_limit_remaining_value else R.string.rate_limit_used_value,
                        displayPercent.roundToInt(),
                    ),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = barColor,
            )
        }
        LinearProgressIndicator(
            progress = { displayPercent / 100f },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
            color = barColor,
            trackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f),
            strokeCap = StrokeCap.Butt,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
        window.resetsAtEpochSeconds?.let { epochSeconds ->
            Text(
                text = stringResource(R.string.rate_limit_resets_at, formatResetTime(epochSeconds)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun rateLimitColor(usedPercent: Float): Color =
    when {
        usedPercent >= CRITICAL_THRESHOLD_PERCENT -> MaterialTheme.colorScheme.error
        usedPercent >= WARNING_THRESHOLD_PERCENT -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }

private fun formatResetTime(epochSeconds: Long): String {
    val zoned = Instant.ofEpochSecond(epochSeconds).atZone(ZoneId.systemDefault())
    val formatter = DateTimeFormatter.ofPattern("M/d HH:mm", Locale.getDefault())
    return formatter.format(zoned)
}
