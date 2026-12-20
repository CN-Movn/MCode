package com.movn.mcode.v1.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.movn.mcode.core.designsystem.component.AgentBrand
import com.movn.mcode.core.designsystem.component.AgentBrandBadge as CoreAgentBrandBadge
import com.movn.mcode.core.designsystem.component.AgentBrandIcon as CoreAgentBrandIcon
import com.yugahashimoto.andcode.runtime.LocalAgent

/** Maps the app-layer runtime enum onto the shared design-system brand enum. */
fun LocalAgent.toAgentBrand(): AgentBrand =
    when (this) {
        LocalAgent.OPEN_CODE -> AgentBrand.OPEN_CODE
        LocalAgent.CODEX -> AgentBrand.CODEX
        LocalAgent.ANTIGRAVITY -> AgentBrand.ANTIGRAVITY
    }

/** App-layer wrapper so v1 screens can render the official mark directly from a [LocalAgent]. */
@Composable
fun AgentBrandIcon(
    agent: LocalAgent,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    size: Dp = 20.dp,
) {
    CoreAgentBrandIcon(
        brand = agent.toAgentBrand(),
        modifier = modifier,
        contentDescription = contentDescription,
        size = size,
    )
}

/** App-layer wrapper for the neutral badge container variant. */
@Composable
fun AgentBrandBadge(
    agent: LocalAgent,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    size: Dp = 36.dp,
) {
    CoreAgentBrandBadge(
        brand = agent.toAgentBrand(),
        modifier = modifier,
        contentDescription = contentDescription,
        size = size,
    )
}
