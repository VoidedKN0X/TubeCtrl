package com.vknxworks.tubectrl.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.outlined.QueuePlayNext
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.vknxworks.tubectrl.data.yt.Me
import com.vknxworks.tubectrl.data.yt.Video
import com.vknxworks.tubectrl.ui.components.CtrlBottomSheet
import com.vknxworks.tubectrl.ui.components.GroupRow
import com.vknxworks.tubectrl.ui.components.NameDialog
import com.vknxworks.tubectrl.ui.components.SectionLabel
import com.vknxworks.tubectrl.ui.theme.CtrlColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where a video's menu was opened from: these add their own entries. */
sealed class MenuPlace {
    data object Anywhere : MenuPlace()
    data object History : MenuPlace()
    data object WatchLater : MenuPlace()
    data class LocalPlaylist(val id: String) : MenuPlace()
}

/**
 * A video's ⋮ menu: play next, add to the queue, Watch later, save to a playlist, sound only, share, open on
 * youtube.com, go to the channel, and what the place it was opened from adds (remove from history, …).
 */
@Composable
fun VideoMenu(v: Video, place: MenuPlace, onDismiss: () -> Unit, openChannel: (String) -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val lib by c.library.library.collectAsStateWithLifecycle()
    var saving by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    if (removing) {
        // In your YouTube history too? Only when you say so.
        YouTubeTooDialog(
            stringResource(R.string.remove_yt_title), stringResource(R.string.remove_yt_body),
            onDismiss = { removing = false; onDismiss() },
            onlyHere = { c.library.update { it.removeFromHistory(v.id) }; removing = false; onDismiss() },
            alsoYouTube = {
                c.library.update { it.removeFromHistory(v.id) }
                onYouTube(ctx) { c.historySync.removeRemote(v.id) }
                removing = false
                onDismiss()
            },
        )
        return
    }
    if (saving) {
        SaveToPlaylistSheet(v, onDismiss = { saving = false; onDismiss() })
        return
    }
    CtrlBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(displayTitle(v), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            GroupRow(stringResource(R.string.play_next), icon = Icons.Outlined.QueuePlayNext, onClick = {
                c.player.enqueue(v, next = true)
                Actions.toast(ctx, R.string.plays_next)
                onDismiss()
            })
            GroupRow(stringResource(R.string.add_to_queue), icon = Icons.Outlined.QueueMusic, onClick = {
                c.player.enqueue(v, next = false)
                Actions.toast(ctx, R.string.added_to_queue)
                onDismiss()
            })
            val inWl = lib.inWatchLater(v.id)
            GroupRow(stringResource(if (inWl) R.string.remove_from_watch_later else R.string.save_to_watch_later), icon = Icons.Outlined.WatchLater, onClick = {
                c.library.update { it.toggleWatchLater(v) }
                Actions.toast(ctx, if (inWl) R.string.removed_from_watch_later else R.string.saved_to_watch_later)
                onDismiss()
            })
            GroupRow(stringResource(R.string.save_to_playlist), icon = Icons.Outlined.PlaylistAdd, onClick = { saving = true })
            if (!v.short && !v.live) GroupRow(stringResource(R.string.play_audio_only), icon = Icons.Outlined.Headphones, onClick = {
                c.player.play(v)
                c.player.setAudioOnly(true)
                onDismiss()
            })
            GroupRow(stringResource(R.string.share), icon = Icons.Outlined.Share, onClick = {
                Actions.share(ctx, v.title, v.watchUrl())
                onDismiss()
            })
            GroupRow(stringResource(R.string.open_on_youtube), icon = Icons.Outlined.OpenInBrowser, onClick = {
                Actions.openUrl(ctx, v.watchUrl())
                onDismiss()
            })
            if (v.channelId.isNotEmpty()) GroupRow(stringResource(R.string.go_to, v.channel.ifEmpty { stringResource(R.string.the_channel) }), icon = Icons.Outlined.AccountCircle, onClick = {
                onDismiss()
                openChannel(v.channelId)
            })
            when (place) {
                MenuPlace.History -> GroupRow(stringResource(R.string.remove_from_history), icon = Icons.Outlined.Delete, onClick = {
                    if (historySyncOn(c)) {
                        removing = true
                    } else {
                        c.library.update { it.removeFromHistory(v.id) }
                        onDismiss()
                    }
                })
                MenuPlace.WatchLater -> {}
                is MenuPlace.LocalPlaylist -> {
                    GroupRow(stringResource(R.string.move_up), icon = Icons.Outlined.ArrowUpward, onClick = { c.library.update { it.moveInPlaylist(place.id, v.id, -1) }; onDismiss() })
                    GroupRow(stringResource(R.string.move_down), icon = Icons.Outlined.ArrowDownward, onClick = { c.library.update { it.moveInPlaylist(place.id, v.id, 1) }; onDismiss() })
                    GroupRow(stringResource(R.string.remove_from_this_playlist), icon = Icons.Outlined.Delete, onClick = { c.library.update { it.removeFromPlaylist(place.id, v.id) }; onDismiss() })
                }
                MenuPlace.Anywhere -> {}
            }
        }
    }
}

/** Save to a playlist: yours on this phone, a new one, and (signed in) your YouTube account's. */
@Composable
fun SaveToPlaylistSheet(v: Video, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val lib by c.library.library.collectAsStateWithLifecycle()
    val account by c.account.account.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var creating by remember { mutableStateOf(false) }
    var creatingRemote by remember { mutableStateOf(false) }
    var remote by remember { mutableStateOf<List<Triple<String, String, Boolean>>?>(null) }
    LaunchedEffect(account) {
        if (account != null) remote = withContext(Dispatchers.IO) { runCatching { Me.playlistsFor(v.id) }.getOrNull() }
    }
    CtrlBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(stringResource(R.string.save_to_playlist), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            SectionLabel(stringResource(R.string.on_this_phone), Modifier.padding(horizontal = 24.dp, vertical = 6.dp))
            for (p in lib.playlists) {
                val inIt = p.videos.any { it.id == v.id }
                GroupRow(p.name, icon = if (inIt) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank, onClick = {
                    c.library.update { if (inIt) it.removeFromPlaylist(p.id, v.id) else it.addToPlaylist(p.id, v) }
                    Actions.toast(ctx, ctx.getString(if (inIt) R.string.removed_from else R.string.added_to, p.name))
                })
            }
            GroupRow(stringResource(R.string.new_playlist), icon = Icons.Outlined.Add, onClick = { creating = true })
            if (account != null) {
                SectionLabel(stringResource(R.string.your_youtube_account), Modifier.padding(horizontal = 24.dp, vertical = 6.dp))
                for ((id, title, has) in remote.orEmpty()) {
                    GroupRow(title, icon = if (has) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank, onClick = {
                        scope.launch {
                            val r = withContext(Dispatchers.IO) { runCatching { Me.addToPlaylist(id, v.id, !has) } }
                            r.onSuccess {
                                remote = remote?.map { if (it.first == id) it.copy(third = !has) else it }
                                Actions.toast(ctx, ctx.getString(if (has) R.string.removed_from else R.string.added_to, title))
                            }.onFailure { Actions.toast(ctx, humanize(ctx, it)) }
                        }
                    })
                }
                GroupRow(stringResource(R.string.new_playlist), stringResource(R.string.private_playlist_sub), icon = Icons.Outlined.Add, onClick = { creatingRemote = true })
            }
        }
    }
    if (creating) NameDialog(stringResource(R.string.new_playlist), "", confirm = stringResource(R.string.create), onDismiss = { creating = false }) { name ->
        creating = false
        val id = Library.newPlaylistId(c.library.now)
        c.library.update { it.newPlaylist(id, name, c.library.now).addToPlaylist(id, v) }
        Actions.toast(ctx, ctx.getString(R.string.added_to, name))
    }
    if (creatingRemote) NameDialog(stringResource(R.string.new_playlist), "", confirm = stringResource(R.string.create), onDismiss = { creatingRemote = false }) { name ->
        creatingRemote = false
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Me.createPlaylist(name, v.id) } }
            r.onSuccess { id ->
                remote = remote.orEmpty() + Triple(id, name, true)
                Actions.toast(ctx, ctx.getString(R.string.added_to, name))
            }.onFailure { Actions.toast(ctx, humanize(ctx, it)) }
        }
    }
}

