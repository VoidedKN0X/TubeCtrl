package com.vknxworks.tubectrl.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.yt.Filters
import com.vknxworks.tubectrl.data.yt.Links
import com.vknxworks.tubectrl.data.yt.Page
import com.vknxworks.tubectrl.data.yt.Search
import com.vknxworks.tubectrl.ui.common.PagedStatus
import com.vknxworks.tubectrl.ui.common.itemList
import com.vknxworks.tubectrl.ui.common.pagedFooter
import com.vknxworks.tubectrl.ui.common.rememberItemActions
import com.vknxworks.tubectrl.ui.common.rememberPaged
import com.vknxworks.tubectrl.ui.components.CtrlBottomSheet
import com.vknxworks.tubectrl.ui.components.CtrlSquareButton
import com.vknxworks.tubectrl.ui.components.CtrlTextField
import com.vknxworks.tubectrl.ui.components.PillButton
import com.vknxworks.tubectrl.ui.components.SectionLabel
import com.vknxworks.tubectrl.ui.components.bottomClearance
import com.vknxworks.tubectrl.ui.nav.LocalNavigator
import com.vknxworks.tubectrl.ui.nav.OpenRequests
import com.vknxworks.tubectrl.ui.theme.CtrlColors
import com.vknxworks.tubectrl.ui.theme.Gutter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Search with suggestions as you type, your recent searches, and YouTube's filters; a pasted link opens directly. */
@Composable
fun SearchScreen(initial: String) {
    val ctx = LocalContext.current
    val c = ctx.container
    val nav = LocalNavigator.current
    val focus = LocalFocusManager.current
    val lib by c.library.library.collectAsStateWithLifecycle()
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf(initial) }
    var query by rememberSaveable { mutableStateOf(initial) }
    var filters by remember { mutableStateOf(Filters()) }
    var showFilters by remember { mutableStateOf(false) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    val focusRequester = remember { FocusRequester() }
    val actions = rememberItemActions()

    fun submit(q: String) {
        val t = q.trim()
        if (t.isEmpty()) return
        Links.parse(t)?.takeIf { it !is Links.Target.Search }?.let {
            OpenRequests.pending.value = it
            return
        }
        text = t
        query = t
        focus.clearFocus()
        if (settings.searchHistory) c.library.update { it.addSearch(t) }
    }

    LaunchedEffect(Unit) { if (initial.isEmpty()) focusRequester.requestFocus() }
    LaunchedEffect(text) {
        if (text.isBlank() || text == query) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(250)
        suggestions = withContext(Dispatchers.IO) { runCatching { Search.suggestions(text) }.getOrDefault(emptyList()) }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Gutter, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            CtrlSquareButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), onClick = nav::back)
            Spacer(Modifier.width(10.dp))
            CtrlTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(stringResource(R.string.search_youtube)) },
                singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = { if (text.isNotEmpty()) IconButton(onClick = { text = ""; query = ""; focusRequester.requestFocus() }) { Icon(Icons.Outlined.Close, stringResource(R.string.clear)) } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit(text) }),
                modifier = Modifier.weight(1f).focusRequester(focusRequester),
            )
            if (query.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                CtrlSquareButton(Icons.Outlined.FilterList, stringResource(R.string.search_filters), onClick = { showFilters = true }, tint = if (filters.isDefault) CtrlColors.Text else CtrlColors.AccentText)
            }
        }
        if (query.isEmpty() || text != query) {
            // Suggestions while typing, else your recent searches.
            LazyColumn(Modifier.fillMaxSize().navigationBarsPadding()) {
                if (text.isNotBlank() && text != query) {
                    items(suggestions) { s -> SuggestionRow(Icons.Outlined.Search, s, onClick = { submit(s) }) }
                } else {
                    items(lib.searches) { s -> SuggestionRow(Icons.Outlined.History, s, onClick = { submit(s) }, onRemove = { c.library.update { it.removeSearch(s) } }) }
                }
            }
            return@Column
        }
        val state = rememberPaged(query, filters, more = { t: String -> Search.more(t) }) {
            val (p, corr) = Search.search(query, filters)
            extra = corr
            p
        }
        com.vknxworks.tubectrl.ui.common.PullDown(state, status = { PagedStatus(state, stringResource(R.string.no_results), stringResource(R.string.no_results_body), Icons.Outlined.SearchOff) }) { LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            (state.extra as? String)?.let { item { Text(stringResource(R.string.showing_results_for, it), color = CtrlColors.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = Gutter, vertical = 4.dp)) } }
            itemList(state.items, actions, rows = true, hideShorts = !settings.showShortsInFeeds && filters.kind == 0, state = state)
            pagedFooter(state)
            item { Spacer(Modifier.navigationBarsPadding().bottomClearance()) }
        } }
    }
    if (showFilters) FiltersSheet(filters, onDismiss = { showFilters = false }) {
        filters = it
        showFilters = false
    }
}

@Composable
private fun SuggestionRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, onClick: () -> Unit, onRemove: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = Gutter, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = CtrlColors.Muted)
        Spacer(Modifier.width(16.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (onRemove != null) IconButton(onClick = onRemove) { Icon(Icons.Outlined.Close, stringResource(R.string.remove), tint = CtrlColors.Muted) }
    }
}

/** YouTube's search filters: type, upload date, length, features and sort order. */
@Composable
private fun FiltersSheet(current: Filters, onDismiss: () -> Unit, onApply: (Filters) -> Unit) {
    var f by remember { mutableStateOf(current) }
    CtrlBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.search_filters), style = MaterialTheme.typography.titleLarge)
            @Composable
            fun Choice(label: Int, options: List<Pair<Int, Int>>, value: Int, set: (Int) -> Unit) {
                SectionLabel(stringResource(label), Modifier.padding(top = 14.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((v, l) in options) FilterChip(selected = value == v, onClick = { set(v) }, label = { Text(stringResource(l)) }, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CtrlColors.Accent, selectedLabelColor = CtrlColors.OnAccent))
                }
            }
            Choice(R.string.f_type, listOf(0 to R.string.f_all, 1 to R.string.videos, 2 to R.string.channels, 3 to R.string.playlists, 4 to R.string.f_films), f.kind) { f = f.copy(kind = it) }
            Choice(R.string.f_upload_date, listOf(0 to R.string.f_any_time, 1 to R.string.f_last_hour, 2 to R.string.f_today, 3 to R.string.f_this_week, 4 to R.string.f_this_month, 5 to R.string.f_this_year), f.date) { f = f.copy(date = it) }
            Choice(R.string.f_length, listOf(0 to R.string.f_any_length, 1 to R.string.f_under_4, 3 to R.string.f_4_20, 2 to R.string.f_over_20), f.length) { f = f.copy(length = it) }
            SectionLabel(stringResource(R.string.f_features), Modifier.padding(top = 14.dp, bottom = 6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val chip = @Composable { on: Boolean, l: Int, set: (Boolean) -> Unit ->
                    FilterChip(selected = on, onClick = { set(!on) }, label = { Text(stringResource(l)) }, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CtrlColors.Accent, selectedLabelColor = CtrlColors.OnAccent))
                }
                chip(f.live, R.string.live) { f = f.copy(live = it) }
                chip(f.hd, R.string.f_hd) { f = f.copy(hd = it) }
                chip(f.uhd, R.string.f_4k) { f = f.copy(uhd = it) }
                chip(f.subtitles, R.string.f_subtitles) { f = f.copy(subtitles = it) }
                chip(f.creativeCommons, R.string.f_cc) { f = f.copy(creativeCommons = it) }
            }
            Choice(R.string.f_sort_by, listOf(0 to R.string.f_relevance, 1 to R.string.f_rating, 2 to R.string.f_upload_date, 3 to R.string.f_view_count), f.sort) { f = f.copy(sort = it) }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { f = Filters() }) { Text(stringResource(R.string.reset)) }
                Spacer(Modifier.weight(1f))
                PillButton(stringResource(R.string.apply), onClick = { onApply(f) })
            }
        }
    }
}

