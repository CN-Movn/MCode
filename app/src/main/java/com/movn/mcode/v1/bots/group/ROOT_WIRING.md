# Multi-Bot group chat — root wiring (for main agent)

This directory (`com.movn.mcode.v1.bots.group`) contains the complete group domain, persistence,
orchestration engine, real runtime executor and MCode UI. **Root files (`MCodeV1App.kt`,
`AndCodeApplication.kt`) were intentionally not modified.** Wire them as below.

## 1. Production service (once, above the NavHost)

```kotlin
// Inside MCodeV1App, alongside other remembered state (outside NavHost destinations):
val botGroupService = rememberBotGroupService(app) // ui/BotGroupRouteSupport.kt
```

Equivalent explicit form (use a long-lived scope; do not create inside a screen composable):

```kotlin
val groupScope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
val botGroupService = remember(app, groupScope) {
    BotGroupService.createProduction(app, groupScope)
}
DisposableEffect(botGroupService, groupScope) {
    onDispose { botGroupService.close(); groupScope.cancel() }
}
```

`BotGroupService.createProduction` builds:

- `BotGroupRepository(app, app.bots)` → `files/bots/groups.json` (atomic write + `.bak` recovery)
- `RuntimeBotGroupTurnExecutor(app.runtimeRegistry, app.activityRepository, shouldAutoAccept =
  { app.preferences.state.value.autoAcceptPermissions })` → real runtime turns per Bot
- `BotGroupOrchestrator(repository, app.bots, executor, scope)` → bounded multi-Bot routing
- A Bot-membership observer that calls `repository.syncWithBots(...)` when `app.bots.bots`
  changes, so deleting a Bot removes it from groups (groups with fewer than 2 members are dropped
  with their messages/sessions). Explicit alternative: `botGroupService.syncMembershipWithBots()`.

`BotGroupService` exposes `groups`, `messages`, `loadError`, `runStates`, CRUD wrapper methods,
`sendUserMessage`, `awaitGroupIdle`, `cancelGroupRun`, `retryMessage`, `reloadFromDisk`.

## 2. Shell Bots tab (`feature/shell`)

`V1ShellState` gained `botGroups: List<V1BotGroupSummary> = emptyList()`.
`V1ShellActions` gained `onOpenBotGroup: (String) -> Unit = {}` and
`onCreateBotGroup: (() -> Unit)? = null`.

```kotlin
// In MCodeV1App before building V1ShellState/V1ShellActions:
val botGroups by botGroupService.groups.collectAsState()
val groupRunStates by botGroupService.runStates.collectAsState()
val botGroupSummaries = remember(botGroups, groupRunStates, bots) {
    botGroups.map { group ->
        val memberNames = group.memberBotIds.mapNotNull { id -> bots.firstOrNull { it.id == id }?.name }
        V1BotGroupSummary(
            id = group.id,
            name = group.name,
            subtitle = memberNames.joinToString(" · "),
            memberCount = group.memberBotIds.size,
            statusLabel =
                if (groupRunStates[group.id]?.status == BotGroupRunStatus.RUNNING) "运行中" else null,
        )
    }
}

// V1ShellState(...)
V1ShellState(
    // ...existing fields...
    botGroups = botGroupSummaries,
)

// V1ShellActions(...)
V1ShellActions(
    // ...existing fields...
    onCreateBot = { navController.navigate(botEditorRoute(null)) { launchSingleTop = true } },
    onCreateBotGroup = { navController.navigate(botGroupEditorRoute(null)) { launchSingleTop = true } },
    onOpenBotGroup = { id ->
        navController.navigate(botGroupChatRoute(id)) { launchSingleTop = true }
    },
)
```

The Bots tab now renders **one** top-right `+` button. Its menu contains `Create Bot`
(`actions.onCreateBot`) and `Create group chat` (`actions.onCreateBotGroup`). There is no
list-internal create row and no empty-state action button; empty copy points at the top-right `+`.

## 3. Routes

Add route constants next to `ROUTE_BOT_EDIT` in `MCodeV1App.kt`:

```kotlin
private const val ROUTE_BOT_GROUP_EDIT = "v1/bots/group/edit?groupId={groupId}"
private const val ROUTE_BOT_GROUP_CHAT = "v1/bots/group/chat?groupId={groupId}"

private fun botGroupEditorRoute(groupId: String? = null): String =
    if (groupId.isNullOrBlank()) "v1/bots/group/edit" else "v1/bots/group/edit?groupId=${encodeArg(groupId)}"

private fun botGroupChatRoute(groupId: String): String =
    "v1/bots/group/chat?groupId=${encodeArg(groupId)}"
```

Add destinations inside the existing `NavHost`:

```kotlin
composable(
    route = ROUTE_BOT_GROUP_EDIT,
    arguments = listOf(navArgument("groupId") { type = NavType.StringType; defaultValue = "" }),
) { entry ->
    val groupId = decodeArg(entry.arguments?.getString("groupId"))?.takeIf { it.isNotBlank() }
    V1BotGroupEditorRoute(
        app = app,
        service = botGroupService,
        groupId = groupId,
        onBack = popBack,
        onOpenCreatedChat = { createdId ->
            // Replace editor with the new group's chat (keep Home underneath).
            navController.navigate(botGroupChatRoute(createdId)) {
                popUpTo(ROUTE_HOME) { inclusive = false }
                launchSingleTop = true
            }
        },
    )
}

composable(
    route = ROUTE_BOT_GROUP_CHAT,
    arguments = listOf(navArgument("groupId") { type = NavType.StringType; defaultValue = "" }),
) { entry ->
    val groupId = decodeArg(entry.arguments?.getString("groupId")).orEmpty()
    V1BotGroupChatRoute(
        app = app,
        service = botGroupService,
        groupId = groupId,
        onBack = popBack,
        onEditGroup = { id ->
            navController.navigate(botGroupEditorRoute(id)) { launchSingleTop = true }
        },
    )
}
```

Public root-callable composables (package `com.movn.mcode.v1.bots.group.ui`):

```kotlin
@Composable
fun rememberBotGroupService(app: AndCodeApplication): BotGroupService

@Composable
fun V1BotGroupEditorRoute(
    app: AndCodeApplication,
    service: BotGroupService,
    groupId: String?,                       // null = create, non-null = edit/rename/members/delete
    onBack: () -> Unit,
    onOpenCreatedChat: ((groupId: String) -> Unit)? = null,
)

@Composable
fun V1BotGroupChatRoute(
    app: AndCodeApplication,
    service: BotGroupService,
    groupId: String,
    onBack: () -> Unit,
    onEditGroup: (groupId: String) -> Unit = {},
)
```

Both routes wrap themselves in `MCodeTheme` (same pattern as `V1BotEditorRoute`).

## 4. Engine / execution contract notes

- `BotGroupTurnExecutor` is the injectable per-Bot turn interface (`execute(request, onEvent)`).
  `RuntimeBotGroupTurnExecutor(runtimeRegistry, activityRepository, shouldAutoAccept)` is the
  production implementation; fakes are used only in unit tests.
- Runtime resolution matches the Bot's **current** `AgentKind` to a runtime target. Remote targets
  with no local agent speak OpenCode and are eligible for OpenCode Bots only. Never falls back to
  another agent's runtime; missing runtime produces a failed Bot message with a clear error.
- Each production turn opens a fresh runtime session in the Bot's working directory, sends
  `PromptRequest` with the Bot's provider/model/agent/variant (Codex service tier best-effort from
  the target catalog), streams text/tool snapshots from `RuntimeActivityRepository.events`, polls
  the transcript as fallback, and aborts the runtime session on cancellation/timeout/pending
  approval. Sessions are **not** linked into `BotRepository` conversations; the group store keeps
  only its own per-member session mapping.
- Prompt isolation: `BotGroupPromptComposer` uses `BotPromptBuilder.composeTaskPrompt(bot, memory,
  task, additionalSessionNote = groupContext)`. Each turn receives only that Bot's own `BotMemory`
  and `Bot` identity; the group transcript is a bounded context block and is never written to
  memory.
- Permissions: when `app.preferences.state.value.autoAcceptPermissions` is true, permission asks
  are auto-answered `ONCE`. Otherwise the turn ends with status `PENDING_APPROVAL` and an
  explanatory error (same for questions); the UI shows “Needs approval” and offers Retry. Nothing
  fakes tool execution or hangs indefinitely.
- Restart recovery: on load, any persisted `QUEUED`/`RUNNING`/`PENDING_APPROVAL` group message is
  converted to `FAILED` with an “interrupted by restart, retry” error; UI Retry re-runs that
  member turn in place.
- The UI relies on shared internal helpers from `v1.bots.ui` (`BotTextField`, `BotSectionCard`,
  `BotAvatarPreview`, `MCodeConfirmDialog`, etc.); they are in the same `:app` module.
