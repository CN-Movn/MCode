package com.movn.mcode.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.LayoutDirection
import com.movn.mcode.core.designsystem.theme.MTransitions
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.designsystem.theme.mPressScale

data class MBottomNavItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
)

/** Floating capsule bottom navigation with three root destinations. */
@Composable
fun MBottomNav(
    items: List<MBottomNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    require(items.isNotEmpty()) { "MBottomNav needs at least one item" }
    val colors = MCode.colors
    val position by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = MTransitions.indicator,
        label = "selectedTabPosition",
    )
    Surface(
        modifier = modifier.widthIn(max = 420.dp).fillMaxWidth(),
        shape = RoundedCornerShape(MCode.radii.full),
        color = colors.surfaceRaised,
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier =
                Modifier
                    .height(MCode.sizes.bottomNavHeight)
                    .padding(horizontal = 8.dp)
                    .drawBehind {
                        val gap = 4.dp.toPx()
                        val width = ((size.width + gap) / items.size - gap).coerceAtLeast(0f)
                        val height = 48.dp.toPx().coerceAtMost(size.height)
                        val slot = if (layoutDirection == LayoutDirection.Rtl) items.lastIndex - position else position
                        drawRoundRect(
                            color = colors.surfaceStrong,
                            topLeft = Offset(slot * (width + gap), (size.height - height) / 2),
                            size = Size(width, height),
                            cornerRadius = CornerRadius(height / 2),
                        )
                    }
                    .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, item ->
                val selected = index == selectedIndex
                val interaction = remember { MutableInteractionSource() }
                val contentColor by
                    animateColorAsState(
                        targetValue = if (selected) colors.textPrimary else colors.textSecondary,
                        animationSpec = tween(MCode.motion.fastMillis),
                        label = "bottomNavItemContent",
                    )
                val iconScale by
                    animateFloatAsState(
                        targetValue = if (selected) MTransitions.selectedScale else 1f,
                        animationSpec =
                            spring(
                                dampingRatio = MCode.motion.settleDampingRatio,
                                stiffness = MCode.motion.settleStiffness,
                            ),
                        label = "bottomNavIconScale",
                    )
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .height(48.dp)
                            .mPressScale(interaction, pressedScale = 0.93f)
                            .clip(RoundedCornerShape(MCode.radii.full))
                            .selectable(
                                selected = selected,
                                interactionSource = interaction,
                                indication = androidx.compose.material3.ripple(bounded = false),
                                role = Role.Tab,
                                onClick = { onSelect(index) },
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (selected) item.selectedIcon else item.icon,
                        contentDescription = item.label,
                        tint = contentColor,
                        modifier =
                            Modifier
                                .size(24.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                },
                    )
                }
            }
        }
    }
}
