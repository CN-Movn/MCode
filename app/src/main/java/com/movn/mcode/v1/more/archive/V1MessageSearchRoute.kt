package com.movn.mcode.v1.more.archive

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.movn.mcode.core.designsystem.component.MEmptyState
import com.movn.mcode.core.designsystem.component.MFloatingIconButton
import com.movn.mcode.core.designsystem.component.MPillButton
import com.movn.mcode.core.designsystem.component.MProgressBar
import com.movn.mcode.core.designsystem.component.MProgressTone
import com.movn.mcode.core.designsystem.theme.MCode
import com.movn.mcode.core.designsystem.theme.MCodeTheme
import com.movn.mcode.core.designsystem.theme.mcodeDarkThemeForLegacyPreference
import com.movn.mcode.v1.more.settings.mcodeSettingsTextFieldColors
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.data.repository.MessageSearchHit
import com.yugahashimoto.andcode.data.repository.RuntimeSessionRef
import com.yugahashimoto.andcode.feature.archive.listArchivedChats
import com.yugahashimoto.andcode.feature.search.MessageSearchViewModel

/**
 * Full-text message search across every runtime's chats, using [MessageSearchViewModel] and the
 * real app-wide `MessageSearchRepository`. Archived chats are loaded through
 * [listArchivedChats] plus the root-provided [archivedSessionIds] overlay.
 *
 * @param onOpenSession called when a hit is tapped; root should navigate to that runtime/session.
 * @param initialQuery optional prefilled query.
 * @param hiddenSessionIds sessions pending removal/deletion; excluded from active and archived search.
 * @param archivedSessionIds root-owned archived overlay; excluded from active search and included
 * when the "Include archived" toggle is on.
 */
@Composable
fun V1MessageSearchRoute(
    app: AndCodeApplication,
    onBack: () -> Unit,
    onOpenSession: (runtimeId: String, sessionId: String, title: String?, directory: String?) -> Unit,
    initialQuery: String = "",
    hiddenSessionIds: Set<String> = emptySet(),
    archivedSessionIds: Set<String> = emptySet(),
) {
    val preferences by app.preferences.state.collectAsState()
    MCodeTheme(
        darkTheme = mcodeDarkThemeForLegacyPreference(preferences.theme, isSystemInDarkTheme()),
        uiFontSize = preferences.uiFontSize,
        codeFontSize = preferences.codeFontSize,
    ) {
        V1MessageSearchContent(
            app = app,
            onBack = onBack,
            onOpenSession = onOpenSession,
            initialQuery = initialQuery,
            hiddenSessionIds = hiddenSessionIds,
            archivedSessionIds = archivedSessionIds,
        )
    }
}

@Composable
private fun V1MessageSearchContent(
    app: AndCodeApplication,
    onBack: () -> Unit,
    onOpenSession: (runtimeId: String, sessionId: String, title: String?, directory: String?) -> Unit,
    initialQuery: String,
    hiddenSessionIds: Set<String>,
    archivedSessionIds: Set<String>,
) {
    val colors = MCode.colors
    val hiddenState = rememberUpdatedState(hiddenSessionIds)
    val archivedState = rememberUpdatedState(archivedSessionIds)
    val searchViewModel: MessageSearchViewModel =
        viewModel(
            key = "v1-message-search-${hiddenSessionIds.hashCode()}-${archivedSessionIds.hashCode()}",
            factory =
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                        MessageSearchViewModel(
                            repository = app.messageSearch,
                            activeChats = {
                                val hidden = hiddenState.value
                                val archived = archivedState.value
                                app.catalogRepository.allSessions.value.filterNot {
                                    it.session.id in hidden || it.session.id in archived
                                }
                            },
                            archivedChats = {
                                val hidden = hiddenState.value
                                val archived = archivedState.value
                                val runtimeArchived =
                                    listArchivedChats(app.runtimeRegistry.targets.value)
                                        .filterNot { it.session.id in hidden }
                                        .map { RuntimeSessionRef(it.runtimeId, it.agent, it.session) }
                                val overlay =
                                    app.catalogRepository.allSessions.value.filter {
                                        it.session.id in archived && it.session.id !in hidden
                                    }
                                (runtimeArchived + overlay).distinctBy { it.runtimeId to it.session.id }
                            },
                            initialQuery = initialQuery,
                        ) as T
                },
        )
    val state by searchViewModel.state.collectAsState()
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (state.query.isEmpty()) runCatching { focusRequester.requestFocus() }
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MFloatingIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.v1_common_back),
                    onClick = onBack,
                )
                Spacer(Modifier.width(10.dp))
                OutlinedTextField(
                    value = state.query,
                    onValueChange = searchViewModel::setQuery,
                    modifier = Modifier.weight(1f).focusRequester(focusRequester),
                    placeholder = { Text(stringResource(R.string.v1_message_search_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { searchViewModel.setQuery("") }) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.v1_message_search_clear),
                                )
                            }
                        }
                    },
                    colors = mcodeSettingsTextFieldColors(),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MPillButton(
                    text = stringResource(R.string.v1_message_search_include_archived),
                    onClick = { searchViewModel.setIncludeArchived(!state.includeArchived) },
                    selected = state.includeArchived,
                    leadingIcon = Icons.Rounded.Archive,
                )
                Spacer(Modifier.weight(1f))
                if (state.total > 0) {
                    Text(
                        text =
                            stringResource(
                                R.string.v1_message_search_progress,
                                state.searched,
                                state.total,
                            ),
                        style = MCode.typography.caption,
                        color = colors.textSecondary,
                    )
                }
            }
            if (state.searching) {
                MProgressBar(
                    fraction = if (state.total > 0) state.searched.toFloat() / state.total else null,
                    tone = MProgressTone.ACCENT,
                    contentDescription = stringResource(R.string.v1_message_search_searching),
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            } else {
                Spacer(Modifier.height(4.dp))
            }
            when {
                state.query.isBlank() ->
                    MEmptyState(
                        icon = Icons.Rounded.Search,
                        title = stringResource(R.string.v1_message_search_empty_title),
                        body = stringResource(R.string.v1_message_search_empty_body),
                        modifier = Modifier.fillMaxSize(),
                    )
                state.hits.isEmpty() && !state.searching ->
                    MEmptyState(
                        icon = Icons.Rounded.Search,
                        title = stringResource(R.string.v1_message_search_no_results_title),
                        body =
                            stringResource(
                                if (state.includeArchived) {
                                    R.string.v1_message_search_no_results_body
                                } else {
                                    R.string.v1_message_search_no_results_archived
                                },
                            ),
                        modifier = Modifier.fillMaxSize(),
                    )
                else -> {
                    val query = state.query.trim()
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(state.hits, key = { "${it.ref.runtimeId}/${it.ref.session.id}" }) { hit ->
                            SearchHitRow(
                                hit = hit,
                                query = query,
                                onClick = {
                                    onOpenSession(
                                        hit.ref.runtimeId,
                                        hit.ref.session.id,
                                        hit.ref.session.title.takeIf(String::isNotBlank),
                                        hit.ref.session.directory,
                                    )
                                },
                            )
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp)
                                    .height(1.dp)
                                    .background(colors.divider),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchHitRow(
    hit: MessageSearchHit,
    query: String,
    onClick: () -> Unit,
) {
    val colors = MCode.colors
    val highlightStyle =
        SpanStyle(
            fontWeight = FontWeight.SemiBold,
            background = colors.accent.copy(alpha = 0.2f),
        )
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            hit.ref.agent?.let { agent ->
                Icon(
                    painter = painterResource(agent.iconRes),
                    contentDescription = stringResource(agent.displayNameRes),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
            val title =
                hit.ref.session.title.ifBlank {
                    hit.ref.session.slug?.takeIf(String::isNotBlank)
                        ?: stringResource(R.string.v1_common_untitled_chat)
                }
            Text(
                text = highlightedText(title, query, highlightStyle),
                style = MCode.typography.bodyStrong,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (hit.messageMatches > 0) {
                Text(
                    text = stringResource(R.string.v1_message_search_match_count, hit.messageMatches),
                    style = MCode.typography.caption,
                    color = colors.textSecondary,
                )
            }
        }
        if (hit.snippet.isNotEmpty()) {
            Text(
                text = highlightedText(hit.snippet, query, highlightStyle),
                style = MCode.typography.footnote,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun highlightedText(
    text: String,
    query: String,
    style: SpanStyle,
): AnnotatedString =
    buildAnnotatedString {
        append(text)
        v1HighlightRanges(text, query).forEach { range ->
            addStyle(style, range.first, (range.last + 1).coerceAtMost(text.length))
        }
    }
