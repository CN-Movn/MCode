package com.movn.mcode.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
    Surface(
        modifier = modifier.widthIn(max = 420.dp).fillMaxWidth(),
        shape = RoundedCornerShape(MCode.radii.full),
        color = colors.surfaceRaised,
        border = BorderStroke(1.dp, colors.cardBorder),
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier =
                Modifier
                    .height(MCode.sizes.bottomNavHeight)
                    .padding(horizontal = 8.dp)
                    .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, item ->
                val selected = index == selectedIndex
                val interaction = remember { MutableInteractionSource() }
                val containerColor by
                    animateColorAsState(
                        targetValue = if (selected) colors.surfaceStrong else colors.surfaceRaised,
                        animationSpec = tween(MCode.motion.fastMillis),
                        label = "bottomNavItemContainer",
                    )
                val contentColor by
                    animateColorAsState(
                        targetValue = if (selected) colors.textPrimary else colors.textSecondary,
                        animationSpec = tween(MCode.motion.fastMillis),
                        label = "bottomNavItemContent",
                    )
                val iconScale by
                    animateFloatAsState(
                        targetValue = if (selected) 1.08f else 1f,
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
                            .background(containerColor)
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
