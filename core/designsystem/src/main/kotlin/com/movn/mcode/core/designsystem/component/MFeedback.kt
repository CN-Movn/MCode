package com.movn.mcode.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.theme.MCode

/** Circular Bot avatar: low-saturation container + linear icon, or a caller-supplied image. */
@Composable
fun MBotAvatar(
    icon: ImageVector?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    size: Dp = MCode.sizes.botAvatar,
    containerColor: Color? = null,
    contentColor: Color? = null,
    image: (@Composable () -> Unit)? = null,
) {
    val colors = MCode.colors
    Box(
        modifier =
            modifier
                .size(size)
                .clip(CircleShape)
                .background(containerColor ?: colors.surfaceStrong)
                .semantics {
                    contentDescription?.let { this.contentDescription = it }
                },
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            image()
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor ?: colors.textPrimary,
                modifier = Modifier.size(size * 0.44f),
            )
        }
    }
}

enum class MBannerTone {
    INFO,
    SUCCESS,
    WARNING,
    ERROR,
}

@Composable
fun MInlineBanner(
    text: String,
    modifier: Modifier = Modifier,
    tone: MBannerTone = MBannerTone.INFO,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    title: String? = null,
) {
    val colors = MCode.colors
    val (container, foreground, icon) =
        when (tone) {
            MBannerTone.INFO -> Triple(colors.accentSoft, colors.accent, Icons.Rounded.Info)
            MBannerTone.SUCCESS -> Triple(colors.successSoft, colors.success, Icons.Rounded.CheckCircle)
            MBannerTone.WARNING -> Triple(colors.warningSoft, colors.warning, Icons.Rounded.WarningAmber)
            MBannerTone.ERROR -> Triple(colors.errorSoft, colors.error, Icons.Rounded.ErrorOutline)
        }
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(MCode.radii.md))
                .background(container)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, contentDescription = null, tint = foreground, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            if (!title.isNullOrBlank()) {
                Text(title, style = MCode.typography.subhead, color = foreground)
            }
            Text(
                text = text,
                style = MCode.typography.footnote,
                color = if (title != null) colors.textSecondary else foreground,
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = actionLabel,
                style = MCode.typography.subhead,
                color = foreground,
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClick = onAction)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

enum class MProgressTone { NEUTRAL, ACCENT, SUCCESS, WARNING, ERROR }

@Composable
fun MProgressBar(
    fraction: Float?,
    modifier: Modifier = Modifier,
    tone: MProgressTone = MProgressTone.NEUTRAL,
    contentDescription: String? = null,
) {
    val colors = MCode.colors
    val fill =
        when (tone) {
            MProgressTone.NEUTRAL -> colors.textPrimary
            MProgressTone.ACCENT -> colors.accent
            MProgressTone.SUCCESS -> colors.success
            MProgressTone.WARNING -> colors.warning
            MProgressTone.ERROR -> colors.error
        }
    val clamped = fraction?.coerceIn(0f, 1f)
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(MCode.sizes.progressHeight)
                .clip(RoundedCornerShape(MCode.radii.full))
                .background(colors.surfaceStrong)
                .semantics {
                    contentDescription?.let { this.contentDescription = it }
                    if (clamped != null) {
                        progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f)
                    }
                },
    ) {
        if (clamped != null) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(clamped)
                        .height(MCode.sizes.progressHeight)
                        .clip(RoundedCornerShape(MCode.radii.full))
                        .background(fill),
            )
        }
    }
}

@Composable
fun MEmptyState(
    icon: ImageVector,
    title: String,
    body: String? = null,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    actionIcon: ImageVector? = null,
) {
    val colors = MCode.colors
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = MCode.spacing.xl, vertical = MCode.spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(72.dp).clip(CircleShape).background(colors.surfaceMuted),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(MCode.spacing.md))
        Text(
            text = title,
            style = MCode.typography.title2,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
        )
        if (!body.isNullOrBlank()) {
            Spacer(Modifier.height(MCode.spacing.xs))
            Text(
                text = body,
                style = MCode.typography.callout,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(MCode.spacing.lg))
            MPrimaryButton(text = actionLabel, onClick = onAction, leadingIcon = actionIcon)
        }
    }
}

enum class MActivityStatus { RUNNING, COMPLETED, FAILED, WAITING }

@Composable
fun MActivityRow(
    text: String,
    status: MActivityStatus,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailingText: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = MCode.colors
    val (statusColor, statusIcon) =
        when (status) {
            MActivityStatus.RUNNING -> colors.accent to Icons.Rounded.Info
            MActivityStatus.COMPLETED -> colors.success to Icons.Rounded.CheckCircle
            MActivityStatus.FAILED -> colors.error to Icons.Rounded.ErrorOutline
            MActivityStatus.WAITING -> colors.warning to Icons.Rounded.WarningAmber
        }
    val clickModifier = if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .then(clickModifier)
                .defaultMinSize(minHeight = 36.dp)
                .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = leadingIcon ?: statusIcon,
            contentDescription = null,
            tint = if (leadingIcon != null) colors.textSecondary else statusColor,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MCode.typography.footnote,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!trailingText.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(text = trailingText, style = MCode.typography.caption, color = colors.textTertiary)
        }
    }
}
