package com.movn.mcode.v1.more.git

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yugahashimoto.andcode.core.api.OpenCodeFileChange
import com.yugahashimoto.andcode.core.api.OpenCodeVcsInfo
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.core.util.isNonGitWorkspaceError
import com.yugahashimoto.andcode.core.util.safeMessage
import com.yugahashimoto.andcode.feature.workspace.WorkspaceFolders
import com.yugahashimoto.andcode.runtime.RuntimeState
import com.yugahashimoto.andcode.runtime.RuntimeTarget
import com.yugahashimoto.andcode.runtime.RuntimeType
import com.yugahashimoto.andcode.runtime.WorkspaceRef
import com.yugahashimoto.andcode.runtime.local.WorkspaceGit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class GitWorkspaceOption(
    val path: String,
    val name: String,
)

data class GitWorktreeEntry(
    val path: String,
    val head: String? = null,
    val branch: String? = null,
    val bare: Boolean = false,
    val detached: Boolean = false,
    val isCurrent: Boolean = false,
    val isMain: Boolean = false,
)

data class GitRepoExtras(
    val root: String? = null,
    val head: String? = null,
    val originUrl: String? = null,
)

data class GitCommandOutcome(
    val title: String,
    val command: String,
    val exitCode: Int,
    val output: String,
) {
    val success: Boolean get() = exitCode == 0
}

data class V1GitUiState(
    val targetId: String? = null,
    val targetName: String? = null,
    val targetType: RuntimeType? = null,
    val runtimeState: RuntimeState = RuntimeState.Disconnected,
    val workspaces: List<GitWorkspaceOption> = emptyList(),
    val selectedWorkspacePath: String? = null,
    val workspaceMenuOpen: Boolean = false,
    val isLoadingWorkspaces: Boolean = false,
    val workspacesError: String? = null,
    val isRefreshing: Boolean = false,
    val isRefreshingRepo: Boolean = false,
    val vcsInfo: OpenCodeVcsInfo? = null,
    val repoExtras: GitRepoExtras? = null,
    val changes: List<OpenCodeFileChange> = emptyList(),
    val diff: List<OpenCodeFileChange> = emptyList(),
    val repoError: String? = null,
    val changesError: String? = null,
    val diffError: String? = null,
    val worktreeLoading: Boolean = false,
    val worktreeError: String? = null,
    val worktrees: List<GitWorktreeEntry> = emptyList(),
    val worktreeListed: Boolean = false,
    val isMutatingWorktree: Boolean = false,
    val showCreateForm: Boolean = false,
    val branchInput: String = "",
    val pathInput: String = "",
    val pathEdited: Boolean = false,
    val formError: String? = null,
    val lastOutcome: GitCommandOutcome? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class V1GitViewModel(
    private val app: AndCodeApplication,
    private val initialWorkspacePath: String?,
) : ViewModel() {
    private val _state = MutableStateFlow(V1GitUiState())
    val state: StateFlow<V1GitUiState> = _state.asStateFlow()

    private var currentTarget: RuntimeTarget? = null
    private var currentRuntimeState: RuntimeState = RuntimeState.Disconnected
    private var catalogWorkspaces: List<WorkspaceRef> = emptyList()
    private var fetchedWorkspaces: List<WorkspaceRef>? = null
    private var selectedWorkspace: String? = null
    private var refreshJob: Job? = null
    private var repoJob: Job? = null
    private var worktreeJob: Job? = null
    private var mutationJob: Job? = null
    private var dataGeneration = 0
    private var initialized = false

    private val workspaceHostDir: File
        get() = File(app.filesDir, "runtime/workspace").apply { mkdirs() }

    init {
        viewModelScope.launch {
            app.runtimeRegistry.selected
                .flatMapLatest { target ->
                    val stateFlow = target?.state ?: flowOf(RuntimeState.Disconnected)
                    stateFlow.map { runtimeState -> target to runtimeState }
                }
                .collectLatest { (target, runtimeState) ->
                    val targetChanged = target?.id != currentTarget?.id
                    val becameConnected =
                        runtimeState is RuntimeState.Connected && currentRuntimeState !is RuntimeState.Connected
                    val wasInitialized = initialized
                    currentTarget = target
                    currentRuntimeState = runtimeState
                    _state.update {
                        it.copy(
                            targetId = target?.id,
                            targetName = target?.displayName,
                            targetType = target?.type,
                            runtimeState = runtimeState,
                        )
                    }
                    if (!wasInitialized || targetChanged) {
                        initialized = true
                        if (targetChanged) {
                            selectedWorkspace = null
                            fetchedWorkspaces = null
                            catalogWorkspaces =
                                if (app.catalogRepository.state.value.runtime?.id == target?.id) {
                                    app.catalogRepository.state.value.workspaces
                                } else {
                                    emptyList()
                                }
                            clearWorkspaceData()
                            mutationJob?.cancel()
                            mutationJob = null
                            _state.update { it.copy(isMutatingWorktree = false, lastOutcome = null) }
                        }
                        reloadAll(connectFirst = false, forceSelectInitial = targetChanged)
                    } else if (becameConnected) {
                        reloadAll(connectFirst = false, forceSelectInitial = false)
                    } else {
                        if (runtimeState !is RuntimeState.Connected) {
                            repoJob?.cancel()
                            worktreeJob?.cancel()
                            _state.update { it.copy(isRefreshingRepo = false, worktreeLoading = false) }
                        }
                        recomputeWorkspaces(
                            forceSelectInitial = false,
                            loadIfChanged = runtimeState is RuntimeState.Connected,
                        )
                    }
                }
        }
        viewModelScope.launch {
            app.catalogRepository.state.collect { catalog ->
                val matches = catalog.runtime?.id == currentTarget?.id
                val next = if (matches) catalog.workspaces else emptyList()
                if (next != catalogWorkspaces) {
                    catalogWorkspaces = next
                    recomputeWorkspaces(
                        forceSelectInitial = false,
                        loadIfChanged = currentRuntimeState is RuntimeState.Connected,
                    )
                }
            }
        }
    }

    fun refresh() {
        if (_state.value.isMutatingWorktree) return
        reloadAll(connectFirst = true, forceSelectInitial = false)
    }

    fun toggleWorkspaceMenu() {
        if (_state.value.isMutatingWorktree) return
        _state.update { it.copy(workspaceMenuOpen = !it.workspaceMenuOpen) }
    }

    fun selectWorkspace(path: String) {
        if (_state.value.isMutatingWorktree) return
        if (path == selectedWorkspace) {
            _state.update { it.copy(workspaceMenuOpen = false) }
            return
        }
        selectedWorkspace = path
        _state.update {
            it.copy(
                selectedWorkspacePath = path,
                workspaceMenuOpen = false,
                lastOutcome = null,
            )
        }
        clearWorkspaceData()
        if (isConnected(currentTarget)) {
            loadWorkspaceData(path)
        }
    }

    fun openCreateForm() {
        if (_state.value.isMutatingWorktree) return
        _state.update {
            it.copy(
                showCreateForm = true,
                branchInput = "",
                pathInput = "",
                pathEdited = false,
                formError = null,
            )
        }
    }

    fun closeCreateForm() {
        if (_state.value.isMutatingWorktree) return
        _state.update { it.copy(showCreateForm = false, formError = null) }
    }

    fun updateBranchInput(value: String) {
        _state.update { state ->
            val nextPath = if (state.pathEdited) state.pathInput else defaultWorktreePath(value)
            state.copy(branchInput = value, pathInput = nextPath, formError = null)
        }
    }

    fun updatePathInput(value: String) {
        _state.update { it.copy(pathInput = value, pathEdited = true, formError = null) }
    }

    fun dismissOutcome() {
        _state.update { it.copy(lastOutcome = null) }
    }

    fun submitCreateWorktree() {
        val snapshot = _state.value
        val target = currentTarget ?: return
        if (target.type != RuntimeType.LOCAL || snapshot.isMutatingWorktree) return
        val branch = snapshot.branchInput.trim()
        val rawPath = snapshot.pathInput.trim().ifBlank { defaultWorktreePath(branch) }
        val validation = validateBranch(branch) ?: validatePath(rawPath)
        if (validation != null) {
            _state.update { it.copy(formError = validation) }
            return
        }
        val repoRoot = snapshot.worktrees.firstOrNull()?.path ?: selectedWorkspace ?: return
        val command =
            "git -C ${posixShellQuote(repoRoot)} worktree add -b ${posixShellQuote(branch)} -- ${posixShellQuote(rawPath)}"
        mutationJob?.cancel()
        _state.update { it.copy(isMutatingWorktree = true, formError = null) }
        mutationJob =
            viewModelScope.launch {
                val result = runLocalShell(command, timeoutSeconds = 120L, outputLimit = 24_000)
                val outcome =
                    GitCommandOutcome(
                        title = "创建 Worktree",
                        command = command,
                        exitCode = result.exitCode,
                        output = result.output.trimEnd(),
                    )
                if (result.exitCode == 0) {
                    _state.update {
                        it.copy(
                            isMutatingWorktree = false,
                            showCreateForm = false,
                            branchInput = "",
                            pathInput = "",
                            pathEdited = false,
                            formError = null,
                            lastOutcome = outcome,
                        )
                    }
                    reloadAfterMutation()
                } else {
                    _state.update { it.copy(isMutatingWorktree = false, lastOutcome = outcome) }
                }
            }
    }

    fun removeWorktree(path: String) {
        val target = currentTarget ?: return
        if (target.type != RuntimeType.LOCAL || _state.value.isMutatingWorktree) return
        val validation = validatePath(path)
        if (validation != null) {
            _state.update { it.copy(formError = validation) }
            return
        }
        val snapshot = _state.value
        val mainPath =
            snapshot.worktrees.firstOrNull { it.isMain }?.path
                ?: snapshot.worktrees.firstOrNull()?.path
                ?: selectedWorkspace
                ?: return
        val command = "git -C ${posixShellQuote(mainPath)} worktree remove -- ${posixShellQuote(path)}"
        mutationJob?.cancel()
        _state.update { it.copy(isMutatingWorktree = true, formError = null) }
        mutationJob =
            viewModelScope.launch {
                val result = runLocalShell(command, timeoutSeconds = 60L, outputLimit = 24_000)
                val outcome =
                    GitCommandOutcome(
                        title = "移除 Worktree",
                        command = command,
                        exitCode = result.exitCode,
                        output = result.output.trimEnd(),
                    )
                if (result.exitCode == 0) {
                    val removedPath = path.trimEnd('/')
                    val selected = selectedWorkspace?.trimEnd('/')
                    val currentRemoved =
                        selected != null && (selected == removedPath || selected.startsWith("$removedPath/"))
                    _state.update { it.copy(isMutatingWorktree = false, lastOutcome = outcome) }
                    if (currentRemoved) {
                        val next =
                            mainPath.takeIf { it.trimEnd('/') != removedPath }
                                ?: _state.value.workspaces.firstOrNull { it.path != path }?.path
                        if (next != null) {
                            selectedWorkspace = next
                            _state.update {
                                it.copy(
                                    selectedWorkspacePath = next,
                                    workspaceMenuOpen = false,
                                    showCreateForm = false,
                                    formError = null,
                                )
                            }
                            clearWorkspaceData()
                            loadWorkspaceData(next)
                        } else {
                            reloadAfterMutation()
                        }
                    } else {
                        reloadAfterMutation()
                    }
                } else {
                    _state.update { it.copy(isMutatingWorktree = false, lastOutcome = outcome) }
                }
            }
    }

    private fun reloadAfterMutation() {
        val path = selectedWorkspace ?: return
        if (currentTarget?.type == RuntimeType.LOCAL && isConnected(currentTarget)) {
            loadWorkspaceData(path)
        }
    }

    private fun reloadAll(connectFirst: Boolean, forceSelectInitial: Boolean) {
        refreshJob?.cancel()
        val target = currentTarget
        if (target == null) {
            fetchedWorkspaces = emptyList()
            recomputeWorkspaces(forceSelectInitial = forceSelectInitial, loadIfChanged = false)
            _state.update { it.copy(isRefreshing = false, isLoadingWorkspaces = false) }
            return
        }
        refreshJob =
            viewModelScope.launch {
                _state.update { it.copy(isLoadingWorkspaces = true, isRefreshing = true, workspacesError = null) }
                if (connectFirst && !isConnected(target)) {
                    runCatchingCancellable { withContext(Dispatchers.IO) { target.connect() } }
                }
                val listed = runCatchingCancellable { withContext(Dispatchers.IO) { target.listWorkspaces() } }
                if (currentTarget?.id != target.id) return@launch
                listed
                    .onSuccess { fetchedWorkspaces = it }
                    .onFailure { error ->
                        _state.update { it.copy(workspacesError = error.safeMessage("无法读取工作区列表")) }
                    }
                if (forceSelectInitial) selectedWorkspace = null
                recomputeWorkspaces(forceSelectInitial = forceSelectInitial, loadIfChanged = false)
                _state.update { it.copy(isLoadingWorkspaces = false, isRefreshing = false) }
                val selected = selectedWorkspace
                if (isConnected(target) && selected != null) {
                    loadWorkspaceData(selected)
                } else {
                    _state.update { it.copy(isRefreshingRepo = false, worktreeLoading = false) }
                }
            }
    }

    private fun recomputeWorkspaces(forceSelectInitial: Boolean, loadIfChanged: Boolean): Boolean {
        val target = currentTarget
        val options = buildWorkspaceOptions(target)
        val current = if (forceSelectInitial) null else selectedWorkspace
        val existingValid = current != null && options.any { it.path == current }
        val nextPath =
            if (existingValid) {
                current
            } else {
                val initial = normalizedInitialPath(target)
                when {
                    initial != null && options.any { it.path == initial } -> initial
                    else -> {
                        val catalogFirst =
                            if (target != null && app.catalogRepository.state.value.runtime?.id == target.id) {
                                catalogWorkspaces.firstOrNull { ref -> options.any { it.path == ref.path } }?.path
                            } else {
                                null
                            }
                        catalogFirst ?: options.firstOrNull()?.path
                    }
                }
            }
        val changed = nextPath != selectedWorkspace
        if (changed) selectedWorkspace = nextPath
        _state.update { state ->
            state.copy(
                workspaces = options,
                selectedWorkspacePath = nextPath,
                workspaceMenuOpen = if (nextPath == null) false else state.workspaceMenuOpen,
            )
        }
        if (changed && loadIfChanged && nextPath != null && isConnected(currentTarget)) {
            clearWorkspaceData()
            loadWorkspaceData(nextPath)
        }
        return changed
    }

    private fun buildWorkspaceOptions(target: RuntimeTarget?): List<GitWorkspaceOption> {
        if (target == null) return emptyList()
        val localSelected = target.type == RuntimeType.LOCAL
        val settings = app.settings
        val hidden = runCatching { settings.hiddenWorkspacePaths }.getOrDefault(emptyList()).toSet()
        val runtimeWorkspaces =
            buildList {
                if (app.catalogRepository.state.value.runtime?.id == target.id) addAll(catalogWorkspaces)
                fetchedWorkspaces?.let(::addAll)
            }.distinctBy { it.path }
        val options: List<WorkspaceRef> =
            if (localSelected) {
                val defaultPath =
                    WorkspaceFolders.sanitizedDefaultWorkspacePath(
                        runCatching { settings.defaultWorkspacePath }.getOrNull(),
                    )
                val registered =
                    runCatching { settings.projectPaths }.getOrDefault(emptyList()).map { path ->
                        val canonical = WorkspaceFolders.canonicalGuestPath(path)
                        WorkspaceRef(
                            id = canonical,
                            name = WorkspaceFolders.displayName(canonical),
                            path = canonical,
                        )
                    }
                val visible =
                    WorkspaceFolders.visibleWorkspaces(
                        runtimeWorkspaces = runtimeWorkspaces,
                        registered = registered,
                        hidden = hidden,
                        phoneStorageOnly = true,
                    )
                listOf(WorkspaceFolders.defaultWorkspaceRef(defaultPath)) +
                    visible.filterNot { it.path == defaultPath }
            } else {
                WorkspaceFolders.visibleWorkspaces(runtimeWorkspaces, emptyList(), hidden)
            }
        val mutable = options.toMutableList()
        val initial = normalizedInitialPath(target)
        if (initial != null && mutable.none { it.path == initial }) {
            mutable += WorkspaceRef(id = initial, name = WorkspaceFolders.displayName(initial), path = initial)
        }
        return mutable.map { GitWorkspaceOption(path = it.path, name = it.name) }
    }

    private fun normalizedInitialPath(target: RuntimeTarget?): String? {
        val raw = initialWorkspacePath?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val localSelected = target == null || target.type == RuntimeType.LOCAL
        return if (localSelected) {
            WorkspaceFolders.canonicalGuestPath(raw)
        } else {
            raw.trimEnd('/').ifBlank { raw }
        }
    }

    private fun clearWorkspaceData() {
        dataGeneration++
        repoJob?.cancel()
        worktreeJob?.cancel()
        _state.update { state ->
            state.copy(
                isRefreshingRepo = false,
                vcsInfo = null,
                repoExtras = null,
                changes = emptyList(),
                diff = emptyList(),
                repoError = null,
                changesError = null,
                diffError = null,
                worktreeLoading = false,
                worktreeError = null,
                worktrees = emptyList(),
                worktreeListed = false,
                showCreateForm = false,
                formError = null,
            )
        }
    }

    private fun loadWorkspaceData(path: String) {
        repoJob?.cancel()
        worktreeJob?.cancel()
        val target = currentTarget
        val generation = ++dataGeneration
        if (target == null || !isConnected(target)) {
            _state.update { it.copy(isRefreshingRepo = false, worktreeLoading = false) }
            return
        }
        _state.update {
            it.copy(
                isRefreshingRepo = true,
                repoError = null,
                changesError = null,
                diffError = null,
                worktreeError = null,
            )
        }
        if (target.type == RuntimeType.LOCAL) {
            loadWorktrees(target, path)
        } else {
            _state.update {
                it.copy(
                    worktrees = emptyList(),
                    worktreeListed = false,
                    worktreeLoading = false,
                    worktreeError = null,
                )
            }
        }
        repoJob =
            viewModelScope.launch {
                val result =
                    try {
                        withContext(Dispatchers.IO) { fetchRepo(target, path) }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (e: Exception) {
                        RepoLoadResult(
                            info = null,
                            extras = null,
                            changes = emptyList(),
                            diff = emptyList(),
                            changesError = null,
                            diffError = null,
                            error = describeRepoError(e),
                        )
                    }
                if (generation != dataGeneration || currentTarget?.id != target.id || selectedWorkspace != path) {
                    return@launch
                }
                _state.update { state ->
                    state.copy(
                        isRefreshingRepo = false,
                        vcsInfo = result.info,
                        repoExtras = result.extras,
                        changes = result.changes,
                        diff = result.diff,
                        repoError = result.error,
                        changesError = result.changesError,
                        diffError = result.diffError,
                    )
                }
            }
    }

    private fun loadWorktrees(target: RuntimeTarget, path: String) {
        worktreeJob?.cancel()
        _state.update { it.copy(worktreeLoading = true, worktreeError = null) }
        worktreeJob =
            viewModelScope.launch {
                val result =
                    runLocalShell(
                        "cd ${posixShellQuote(path)} && git worktree list --porcelain",
                        timeoutSeconds = 20L,
                        outputLimit = 32_000,
                    )
                if (currentTarget?.id != target.id || selectedWorkspace != path) return@launch
                if (result.exitCode == 0) {
                    val entries = parseWorktreeList(result.output, path)
                    _state.update {
                        it.copy(
                            worktrees = entries,
                            worktreeListed = true,
                            worktreeLoading = false,
                            worktreeError = null,
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            worktrees = emptyList(),
                            worktreeListed = false,
                            worktreeLoading = false,
                            worktreeError = describeWorktreeFailure(result),
                        )
                    }
                }
            }
    }

    private suspend fun fetchRepo(target: RuntimeTarget, path: String): RepoLoadResult {
        val (infoResult, statusResult, diffResult) =
            coroutineScope {
                val info = async { runCatchingCancellable { target.vcsInfo(path) } }
                val status = async { runCatchingCancellable { target.vcsStatus(path) } }
                val diff = async { runCatchingCancellable { target.vcsDiff(path) } }
                Triple(info.await(), status.await(), diff.await())
            }
        if (target.type == RuntimeType.LOCAL) {
            var info = infoResult.getOrNull()
            var status = statusResult.getOrNull()
            var diff = diffResult.getOrNull()
            var localFailureOutput: String? = null
            if (info == null) {
                when (val fallback = localGitInfo(path)) {
                    is GitFallback.Success -> info = fallback.value
                    is GitFallback.Failure -> localFailureOutput = fallback.output
                }
            }
            if (info == null) {
                return RepoLoadResult(
                    info = null,
                    extras = null,
                    changes = emptyList(),
                    diff = emptyList(),
                    changesError = null,
                    diffError = null,
                    error =
                        describeLocalRepoError(
                            localFailureOutput,
                            infoResult.exceptionOrNull() ?: statusResult.exceptionOrNull() ?: diffResult.exceptionOrNull(),
                        ),
                )
            }
            var changesError: String? = null
            var diffError: String? = null
            if (status == null) {
                when (val fallback = localGitStatus(path)) {
                    is GitFallback.Success -> status = fallback.value
                    is GitFallback.Failure ->
                        changesError =
                            "无法读取变更列表：${describeLocalRepoError(fallback.output, statusResult.exceptionOrNull())}"
                }
            }
            if (diff == null) {
                when (val fallback = localGitDiff(path)) {
                    is GitFallback.Success -> diff = fallback.value
                    is GitFallback.Failure ->
                        diffError = "无法读取差异：${describeLocalRepoError(fallback.output, diffResult.exceptionOrNull())}"
                }
            }
            return RepoLoadResult(
                info = info,
                extras = localRepoExtras(path),
                changes = status.orEmpty(),
                diff = diff.orEmpty(),
                changesError = changesError,
                diffError = diffError,
                error = null,
            )
        }
        val info = infoResult.getOrNull()
        val status = statusResult.getOrNull()
        val diff = diffResult.getOrNull()
        if (info == null) {
            return RepoLoadResult(
                info = null,
                extras = null,
                changes = emptyList(),
                diff = emptyList(),
                changesError = null,
                diffError = null,
                error = describeRepoError(infoResult.exceptionOrNull() ?: statusResult.exceptionOrNull() ?: diffResult.exceptionOrNull()),
            )
        }
        return RepoLoadResult(
            info = info,
            extras = null,
            changes = status.orEmpty(),
            diff = diff.orEmpty(),
            changesError = if (status == null) "无法读取变更列表：${describeRepoError(statusResult.exceptionOrNull())}" else null,
            diffError = if (diff == null) "无法读取差异：${describeRepoError(diffResult.exceptionOrNull())}" else null,
            error = null,
        )
    }

    private suspend fun localGitInfo(path: String): GitFallback<OpenCodeVcsInfo> {
        val quoted = posixShellQuote(path)
        val result =
            runLocalShell(
                "cd $quoted && git rev-parse --is-inside-work-tree >/dev/null && " +
                    "{ git rev-parse --abbrev-ref HEAD 2>/dev/null || git symbolic-ref --short HEAD 2>/dev/null || echo HEAD; } && " +
                    "{ git symbolic-ref --quiet refs/remotes/origin/HEAD || echo; }",
            )
        return if (result.exitCode == 0) {
            GitFallback.Success(WorkspaceGit.parseInfo(result.output))
        } else {
            GitFallback.Failure(result.output, result.exitCode)
        }
    }

    private suspend fun localGitStatus(path: String): GitFallback<List<OpenCodeFileChange>> {
        val status = runLocalShell("cd ${posixShellQuote(path)} && git status --porcelain=v1")
        if (status.exitCode != 0) return GitFallback.Failure(status.output, status.exitCode)
        val counts = runLocalShell("cd ${posixShellQuote(path)} && git --no-pager diff --numstat HEAD")
        val countsMap = if (counts.exitCode == 0) WorkspaceGit.parseNumstat(counts.output) else emptyMap()
        return GitFallback.Success(WorkspaceGit.parseStatus(status.output, countsMap))
    }

    private suspend fun localGitDiff(path: String): GitFallback<List<OpenCodeFileChange>> {
        val result =
            runLocalShell(
                "cd ${posixShellQuote(path)} && { git --no-pager diff --no-color -U3 HEAD 2>/dev/null || git --no-pager diff --no-color -U3; }",
                timeoutSeconds = 30L,
                outputLimit = 96_000,
            )
        return if (result.exitCode == 0) {
            GitFallback.Success(WorkspaceGit.parseDiff(result.output))
        } else {
            GitFallback.Failure(result.output, result.exitCode)
        }
    }

    private suspend fun localRepoExtras(path: String): GitRepoExtras? {
        val quoted = posixShellQuote(path)
        val result =
            runLocalShell(
                "cd $quoted && echo __ROOT__ && git rev-parse --show-toplevel && echo __HEAD__ && " +
                    "{ git rev-parse --short HEAD 2>/dev/null || true; } && echo __ORIGIN__ && " +
                    "{ git remote get-url origin 2>/dev/null || true; }",
                timeoutSeconds = 15L,
                outputLimit = 4_000,
            )
        if (result.exitCode != 0) return null
        var root: String? = null
        var head: String? = null
        var origin: String? = null
        var section = ""
        result.output.lineSequence().forEach { line ->
            when (line.trim()) {
                "__ROOT__" -> section = "root"
                "__HEAD__" -> section = "head"
                "__ORIGIN__" -> section = "origin"
                else -> {
                    val value = line.trim().takeIf { it.isNotEmpty() } ?: return@forEach
                    when (section) {
                        "root" -> if (root == null) root = value
                        "head" -> if (head == null) head = value
                        "origin" -> if (origin == null) origin = value
                    }
                }
            }
        }
        if (root == null && head == null && origin == null) return null
        return GitRepoExtras(root = root, head = head, originUrl = origin)
    }

    private suspend fun runLocalShell(
        command: String,
        timeoutSeconds: Long = 30L,
        outputLimit: Int = 32_000,
    ): LocalGitCommand =
        withContext(Dispatchers.IO) {
            try {
                val result =
                    app.commandRunner.runShell(
                        commandText = command,
                        timeoutSeconds = timeoutSeconds,
                        workspaceDirectory = workspaceHostDir,
                        outputLimit = outputLimit,
                    )
                LocalGitCommand(result.exitCode, result.output)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                LocalGitCommand(-1, e.safeMessage("命令执行失败"))
            }
        }

    private fun isConnected(target: RuntimeTarget?): Boolean = target != null && target.state.value is RuntimeState.Connected

    private suspend fun <T> runCatchingCancellable(block: suspend () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Result.failure(error)
        }

    private fun describeRepoError(error: Throwable?): String {
        if (error == null) return NON_GIT_MESSAGE
        if (error is UnsupportedOperationException || error.isNonGitWorkspaceError()) return NON_GIT_MESSAGE
        val message = error.safeMessage("")
        val lower = message.lowercase()
        if ("not a git" in lower || "git repository" in lower || "unsupported" in lower || "不支持" in message) {
            return NON_GIT_MESSAGE
        }
        return if (message.isBlank()) NON_GIT_MESSAGE else "读取 Git 信息失败：$message"
    }

    private fun describeLocalRepoError(output: String?, error: Throwable?): String {
        val text = output?.trim().orEmpty()
        val lower = text.lowercase()
        if ("not a git repository" in lower || "not a git repo" in lower) return NON_GIT_MESSAGE
        if ("not installed" in lower || "未安装" in text) return "本地运行时尚未安装，无法读取 Git 信息。"
        if (text.isNotEmpty()) {
            return "读取 Git 信息失败：${text.lineSequence().take(4).joinToString(" ")}"
        }
        return describeRepoError(error)
    }

    private fun describeWorktreeFailure(result: LocalGitCommand): String {
        val text = result.output.trim()
        val lower = text.lowercase()
        return when {
            "not a git repository" in lower || "not a git repo" in lower ->
                "当前工作区不是 Git 仓库，无法管理 Worktree。"
            "not installed" in lower || "未安装" in text ->
                "本地运行时尚未安装，无法管理 Worktree。"
            text.isNotEmpty() ->
                "无法读取 Worktree 列表：${text.lineSequence().take(4).joinToString(" ")}"
            else -> "无法读取 Worktree 列表（退出码 ${result.exitCode}）"
        }
    }

    private fun validateBranch(branch: String): String? {
        if (branch.isBlank()) return "请输入分支名称"
        if (branch.startsWith("-")) return "分支名称不能以 - 开头"
        if (branch.any { it.isWhitespace() || it.isISOControl() }) return "分支名称不能包含空白或控制字符"
        if (branch.contains("..") || branch.contains("@{") || branch.contains("//")) return "分支名称格式无效"
        if (branch.any { it in "~^:?*[\\" }) return "分支名称包含无效字符（~ ^ : ? * [ \\）"
        if (branch.startsWith("/") || branch.endsWith("/") || branch.endsWith(".") || branch.endsWith(".lock")) {
            return "分支名称格式无效"
        }
        if (branch.split('/').any { it.isEmpty() || it.startsWith(".") || it.endsWith(".lock") }) {
            return "分支名称格式无效"
        }
        return null
    }

    private fun validatePath(path: String): String? {
        if (path.isBlank()) return "请输入 Worktree 路径"
        if (path.startsWith("-")) return "路径不能以 - 开头"
        if (path.any { it.isISOControl() }) return "路径不能包含控制字符"
        return null
    }

    private fun defaultWorktreePath(branch: String): String {
        val cleaned =
            branch
                .trim()
                .map { ch -> if (ch.isLetterOrDigit() || ch == '.' || ch == '_' || ch == '-') ch else '-' }
                .joinToString("")
                .trim('-', '.')
        return if (cleaned.isEmpty()) "" else "../$cleaned"
    }

    private fun parseWorktreeList(output: String, selectedPath: String): List<GitWorktreeEntry> {
        val entries = mutableListOf<GitWorktreeEntry>()
        var path: String? = null
        var head: String? = null
        var branch: String? = null
        var bare = false
        var detached = false

        fun flush() {
            val currentPath = path ?: return
            entries +=
                GitWorktreeEntry(
                    path = currentPath,
                    head = head,
                    branch = branch,
                    bare = bare,
                    detached = detached,
                )
            path = null
            head = null
            branch = null
            bare = false
            detached = false
        }

        output.lineSequence().forEach { line ->
            when {
                line.startsWith("worktree ") -> {
                    flush()
                    path = line.removePrefix("worktree ").trim()
                }
                line.startsWith("HEAD ") -> head = line.removePrefix("HEAD ").trim()
                line.startsWith("branch ") ->
                    branch = line.removePrefix("branch ").trim().removePrefix("refs/heads/")
                line.trim() == "bare" -> bare = true
                line.trim() == "detached" -> detached = true
                line.isBlank() -> flush()
            }
        }
        flush()
        val normalizedSelected = selectedPath.trimEnd('/')
        return entries.mapIndexed { index, entry ->
            val normalizedPath = entry.path.trimEnd('/')
            val current =
                normalizedPath == normalizedSelected ||
                    (normalizedPath.isNotEmpty() && normalizedSelected.startsWith("$normalizedPath/"))
            entry.copy(isCurrent = current, isMain = index == 0)
        }
    }

    private sealed interface GitFallback<out T> {
        data class Success<T>(val value: T) : GitFallback<T>

        data class Failure(val output: String, val exitCode: Int) : GitFallback<Nothing>
    }

    private data class LocalGitCommand(
        val exitCode: Int,
        val output: String,
    )

    private data class RepoLoadResult(
        val info: OpenCodeVcsInfo?,
        val extras: GitRepoExtras?,
        val changes: List<OpenCodeFileChange>,
        val diff: List<OpenCodeFileChange>,
        val changesError: String?,
        val diffError: String?,
        val error: String?,
    )

    private companion object {
        const val NON_GIT_MESSAGE = "当前工作区不是 Git 仓库或当前运行时不支持"
    }
}

/** Single-quotes [value] for a POSIX shell, escaping embedded single quotes. */
internal fun posixShellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
