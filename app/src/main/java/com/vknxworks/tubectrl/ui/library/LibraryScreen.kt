package com.vknxworks.tubectrl.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.library.Library
import com.vknxworks.tubectrl.data.yt.Item
import com.vknxworks.tubectrl.data.yt.Me
import com.vknxworks.tubectrl.data.yt.Page
import com.vknxworks.tubectrl.data.yt.Playlist
import com.vknxworks.tubectrl.ui.common.MenuPlace
import com.vknxworks.tubectrl.ui.common.PagedStatus
import com.vknxworks.tubectrl.ui.common.PullDown
import com.vknxworks.tubectrl.ui.common.PlaylistRow
import com.vknxworks.tubectrl.ui.common.VideoRow
import com.vknxworks.tubectrl.ui.common.VideoThumb
import com.vknxworks.tubectrl.ui.common.displayTitle
import com.vknxworks.tubectrl.ui.common.itemList
import com.vknxworks.tubectrl.ui.common.pagedFooter
import com.vknxworks.tubectrl.ui.common.rememberItemActions
import com.vknxworks.tubectrl.ui.common.rememberPaged
import com.vknxworks.tubectrl.ui.common.YouTubeTooDialog
import com.vknxworks.tubectrl.ui.common.historySyncOn
import com.vknxworks.tubectrl.ui.common.onYouTube
import com.vknxworks.tubectrl.ui.components.ConfirmDialog
import com.vknxworks.tubectrl.ui.components.Group
import com.vknxworks.tubectrl.ui.components.GroupRow
import com.vknxworks.tubectrl.ui.components.MessageView
import com.vknxworks.tubectrl.ui.components.NameDialog
import com.vknxworks.tubectrl.ui.components.PillButton
import com.vknxworks.tubectrl.ui.components.ScreenTopBar
import com.vknxworks.tubectrl.ui.components.TabTitle
import com.vknxworks.tubectrl.ui.components.bottomClearance
import com.vknxworks.tubectrl.ui.nav.AccountListRoute
import com.vknxworks.tubectrl.ui.nav.HistoryRoute
import com.vknxworks.tubectrl.ui.nav.LocalNavigator
import com.vknxworks.tubectrl.ui.nav.LocalPlaylistRoute
import com.vknxworks.tubectrl.ui.nav.WatchLaterRoute
import com.vknxworks.tubectrl.ui.settings.rememberImport
import com.vknxworks.tubectrl.ui.theme.CtrlColors
import com.vknxworks.tubectrl.ui.theme.Gutter

/** Library: history, Watch later, your playlists and saved YouTube playlists; signed in, your account's lists too. */
@Composable
fun LibraryScreen() {
    val ctx = LocalContext.current
    val c = ctx.container
    val nav = LocalNavigator.current
    val lib by c.library.library.collectAsStateWithLifecycle()
    val account by c.account.account.collectAsStateWithLifecycle()
    val libraryLost by c.library.unreadable.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    val importFile = rememberImport()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    com.vknxworks.tubectrl.ui.nav.ScrollToTopOnReselect(com.vknxworks.tubectrl.ui.nav.LibraryRoute, listState)
    // Library itself is on this phone; with history sync on, pulling it down asks YouTube for what you watched elsewhere.
    val sync by c.historySync.state.collectAsStateWithLifecycle()
    var pulled by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(pulled, sync.loading) {
        if (!pulled || sync.loading) return@LaunchedEffect
        pulled = false
        if (sync.error != null) com.vknxworks.tubectrl.ui.common.Actions.toast(ctx, R.string.refresh_failed)
    }
    PullDown(pulled && sync.loading, if (historySyncOn(c)) ({ c.historySync.refresh(force = true, pages = 1); pulled = true }) else null) { LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
        item { TabTitle(stringResource(R.string.tab_library), Modifier.statusBarsPadding()) }
        if (libraryLost) item { Text(stringResource(R.string.library_unreadable), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = Modifier.padding(horizontal = Gutter, vertical = 6.dp)) }
        val recent = lib.history.take(12).map { it.video }
        if (recent.isNotEmpty()) item {
            Column {
                Row(Modifier.fillMaxWidth().clickable { nav.navigate(HistoryRoute) }.padding(horizontal = Gutter, vertical = 10.dp)) {
                    Text(stringResource(R.string.history), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text(stringResource(R.string.see_all), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.AccentText)
                }
                LazyRow(contentPadding = PaddingValues(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(recent, key = { it.id }) { v ->
                        Column(Modifier.width(168.dp).clickable { c.player.play(v) }) {
                            VideoThumb(v, Modifier.fillMaxWidth(), px = 480)
                            Text(displayTitle(v), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
            }
        }
        item {
            Group(stringResource(R.string.on_this_phone)) {
                GroupRow(stringResource(R.string.history), stringResource(R.string.n_videos, lib.history.size), icon = Icons.Outlined.History, showChevron = true, onClick = { nav.navigate(HistoryRoute) })
                GroupRow(stringResource(R.string.watch_later), stringResource(if (lib.watchLater.size == 1) R.string.n_video else R.string.n_videos, lib.watchLater.size), icon = Icons.Outlined.WatchLater, showChevron = true, onClick = { nav.navigate(WatchLaterRoute) })
                for (p in lib.playlists) {
                    GroupRow(p.name, stringResource(if (p.videos.size == 1) R.string.n_video else R.string.n_videos, p.videos.size), icon = Icons.Outlined.PlaylistPlay, showChevron = true, onClick = { nav.navigate(LocalPlaylistRoute(p.id)) })
                }
                GroupRow(stringResource(R.string.new_playlist), icon = Icons.Outlined.Add, onClick = { creating = true })
                GroupRow(stringResource(R.string.import_title), stringResource(R.string.import_sub_short), icon = Icons.Outlined.FileDownload, onClick = importFile)
            }
        }
        if (lib.savedPlaylists.isNotEmpty()) {
            item { Text(stringResource(R.string.saved_from_youtube), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = Gutter, vertical = 10.dp)) }
            items(lib.savedPlaylists, key = { "saved-${it.id}" }) { p -> PlaylistRow(p, onClick = { nav.playlist(p) }) }
        }
        if (account != null) item {
            Group(stringResource(R.string.your_youtube_account)) {
                GroupRow(stringResource(R.string.history), icon = Icons.Outlined.History, showChevron = true, onClick = { nav.navigate(AccountListRoute("history")) })
                GroupRow(stringResource(R.string.watch_later), icon = Icons.Outlined.WatchLater, showChevron = true, onClick = { nav.navigate(AccountListRoute("WL")) })
                GroupRow(stringResource(R.string.liked_videos), icon = Icons.Outlined.ThumbUp, showChevron = true, onClick = { nav.navigate(AccountListRoute("LL")) })
                GroupRow(stringResource(R.string.playlists), icon = Icons.Outlined.Bookmark, showChevron = true, onClick = { nav.navigate(AccountListRoute("playlists")) })
            }
        }
        item { Spacer(Modifier.bottomClearance()) }
    } }
    if (creating) NameDialog(stringResource(R.string.new_playlist), "", confirm = stringResource(R.string.create), onDismiss = { creating = false }) { name ->
        creating = false
        val id = Library.newPlaylistId(c.library.now)
        c.library.update { it.newPlaylist(id, name, c.library.now) }
        nav.navigate(LocalPlaylistRoute(id))
    }
}

/** A list of videos from the library, with Play all and the place's own menu entries. */
@Composable
private fun LocalVideos(title: String, videos: List<com.vknxworks.tubectrl.data.yt.Video>, place: MenuPlace, emptyTitle: String, emptyBody: String, note: String? = null, busy: Boolean = false, onRefresh: (() -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    val c = LocalContext.current.container
    val item = rememberItemActions(place)
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(title) { actions() }
        if (busy) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = Gutter), color = CtrlColors.AccentText)
        if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = Modifier.padding(horizontal = Gutter, vertical = 6.dp))
        // Only a list that also comes from the network can be pulled down. The line above shows that it is asked.
        PullDown(false, onRefresh) {
            if (videos.isEmpty()) {
                LazyColumn(Modifier.fillMaxSize()) { item { MessageView(Icons.Outlined.PlaylistPlay, emptyTitle, emptyBody) } }
                return@PullDown
            }
            LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    PillButton(stringResource(R.string.play_all), onClick = { c.player.playList(videos.filter { !it.short }.ifEmpty { videos }, 0) }, icon = Icons.Outlined.PlayArrow, modifier = Modifier.padding(horizontal = Gutter, vertical = 8.dp))
                }
                items(videos, key = { it.id }) { v -> VideoRow(v, onClick = { c.player.playList(videos, videos.indexOf(v)) }, onMenu = { item.menu(v) }) }
                item { Box(Modifier.bottomClearance()) }
            }
        }
    }
}

/** "Clear watch history?": here, and (only when you say so, with history sync on) in your YouTube account too. */
@Composable
fun ClearHistoryDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    if (historySyncOn(c)) {
        YouTubeTooDialog(
            stringResource(R.string.clear_history_title), stringResource(R.string.clear_yt_body), onDismiss = onDismiss,
            onlyHere = { c.clearHistory(); onDismiss() },
            alsoYouTube = {
                c.clearHistory()
                onYouTube(ctx) { c.historySync.clearRemote() }
                onDismiss()
            },
        )
    } else {
        ConfirmDialog(stringResource(R.string.clear_history_title), stringResource(R.string.clear_history_body), stringResource(R.string.clear), onDismiss = onDismiss) {
            c.clearHistory()
            onDismiss()
        }
    }
}

@Composable
fun HistoryScreen() {
    val c = LocalContext.current.container
    val lib by c.library.library.collectAsStateWithLifecycle()
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    var clearing by remember { mutableStateOf(false) }
    val sync by c.historySync.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    // With history sync on: what you watched on your other devices, read now (three pages).
    androidx.compose.runtime.LaunchedEffect(settings.ytHistorySync, settings.historyEnabled) { c.historySync.refresh(force = true, pages = 3) }
    val note = when {
        !historySyncOn(c) -> null
        sync.error != null -> stringResource(R.string.yt_history_failed, sync.error ?: "")
        sync.paused == true -> stringResource(R.string.yt_history_paused)
        else -> null
    }
    LocalVideos(
        stringResource(R.string.history), lib.history.map { it.video }, MenuPlace.History, stringResource(R.string.no_history),
        stringResource(if (settings.historyEnabled) R.string.no_history_body else R.string.history_off_body), note = note, busy = sync.loading,
        onRefresh = if (historySyncOn(c)) ({ c.historySync.refresh(force = true, pages = 3) }) else null,
    ) {
        if (lib.history.isNotEmpty()) com.vknxworks.tubectrl.ui.components.CtrlSquareButton(Icons.Outlined.DeleteSweep, stringResource(R.string.clear_history), onClick = { clearing = true })
    }
    if (clearing) ClearHistoryDialog(onDismiss = { clearing = false })
}

@Composable
fun WatchLaterScreen() {
    val c = LocalContext.current.container
    val lib by c.library.library.collectAsStateWithLifecycle()
    LocalVideos(stringResource(R.string.watch_later), lib.watchLater, MenuPlace.WatchLater, stringResource(R.string.nothing_saved), stringResource(R.string.watch_later_empty))
}

@Composable
fun LocalPlaylistScreen(id: String) {
    val c = LocalContext.current.container
    val nav = LocalNavigator.current
    val lib by c.library.library.collectAsStateWithLifecycle()
    val p = lib.playlists.firstOrNull { it.id == id }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    if (p == null) {
        Column(Modifier.fillMaxSize()) { ScreenTopBar(stringResource(R.string.playlist)) }
        return
    }
    LocalVideos(p.name, p.videos, MenuPlace.LocalPlaylist(id), stringResource(R.string.empty_playlist), stringResource(R.string.empty_playlist_body)) {
        com.vknxworks.tubectrl.ui.components.CtrlSquareButton(Icons.Outlined.Edit, stringResource(R.string.rename), onClick = { renaming = true })
        com.vknxworks.tubectrl.ui.components.CtrlSquareButton(Icons.Outlined.Delete, stringResource(R.string.delete_playlist), onClick = { deleting = true })
    }
    if (renaming) NameDialog(stringResource(R.string.rename_playlist), p.name, onDismiss = { renaming = false }) { name ->
        c.library.update { it.renamePlaylist(id, name) }
        renaming = false
    }
    if (deleting) ConfirmDialog(stringResource(R.string.delete_playlist_title), p.name, stringResource(R.string.delete), onDismiss = { deleting = false }) {
        deleting = false
        nav.back()
        c.library.update { it.deletePlaylist(id) }
    }
}

/** A list of your YouTube account: history, Watch later, liked videos or your playlists. */
@Composable
fun AccountListScreen(kind: String) {
    val actions = rememberItemActions(queue = kind != "history")
    val title = stringResource(
        when (kind) {
            "history" -> R.string.history
            "WL" -> R.string.watch_later
            "LL" -> R.string.liked_videos
            else -> R.string.playlists
        },
    )
    val state = rememberPaged(kind, more = { t: String -> Me.more(t) }) {
        when (kind) {
            "history" -> Me.history()
            "playlists" -> Me.playlists()
            else -> Me.playlist(kind)
        }
    }
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(title)
        PullDown(state, status = { PagedStatus(state, stringResource(R.string.nothing_here)) }) {
            LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
                itemList(state.items, actions, rows = true, state = state)
                pagedFooter(state)
            }
        }
    }
}
