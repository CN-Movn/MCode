package com.movn.mcode.v1.bots.group.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import com.movn.mcode.v1.bots.group.BotGroupService
import com.yugahashimoto.andcode.AndCodeApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * Creates and remembers the production [BotGroupService] for the app root.
 *
 * Call this once above the NavHost (not inside a screen destination) so group runs keep executing
 * while the user navigates between chat/edit and the Bots tab. The returned service is backed by
 * `RuntimeBotGroupTurnExecutor` (real runtime targets + activity event stream + auto-accept
 * preference) and `BotGroupRepository` at `files/bots/groups.json`.
 *
 * The service is closed (observer cancelled, owned scope cancelled) when the calling composition
 * leaves, e.g. when the app activity is destroyed.
 */
@Composable
fun rememberBotGroupService(app: AndCodeApplication): BotGroupService {
    val scope = remember(app) { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    val service = remember(app, scope) { BotGroupService.createProduction(app, scope) }
    DisposableEffect(service, scope) {
        onDispose {
            service.close()
            scope.cancel()
        }
    }
    return service
}
