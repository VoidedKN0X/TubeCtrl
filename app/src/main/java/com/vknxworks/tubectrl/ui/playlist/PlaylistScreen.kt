package com.vknxworks.tubectrl.ui.playlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkRemove
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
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
import com.vknxworks.tubectrl.data.yt.ChannelApi
import com.vknxworks.tubectrl.data.yt.Playlist
import com.vknxworks.tubectrl.data.yt.PlaylistApi
import com.vknxworks.tubectrl.data.yt.PlaylistPage
import com.vknxworks.tubectrl.ui.common.Actions
import com.vknxworks.tubectrl.ui.common.PagedStatus
import com.vknxworks.tubectrl.ui.common.itemList
import com.vknxworks.tubectrl.ui.common.pagedFooter
import com.vknxworks.tubectrl.ui.common.rememberItemActions
import com.vknxworks.tubectrl.ui.common.rememberPaged
import com.vknxworks.tubectrl.ui.components.CtrlSecondaryButton
import com.vknxworks.tubectrl.ui.components.PillButton
import com.vknxworks.tubectrl.ui.components.ScreenTopBar
import com.vknxworks.tubectrl.ui.components.bottomClearance
import com.vknxworks.tubectrl.ui.theme.CtrlColors
import com.vknxworks.tubectrl.ui.theme.Gutter

/** A public playlist: title, owner, count, Play all and Save to your library, and its videos, page by page. */
@Composable
fun PlaylistScreen(id: String, title: String) {
    val ctx = LocalContext.current
    val c = ctx.container
    val lib by c.library.library.collectAsStateWithLifecycle()
    val actions = rememberItemActions(queue = true)
    val state = rememberPaged(id, more = { t: String -> ChannelApi.more(t, null) }) {
        val p = PlaylistApi.open(id)
        extra = p
        p.first
    }
    val p = state.extra as? PlaylistPage
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(p?.title?.ifEmpty { null } ?: title.ifEmpty { stringResource(R.string.playlist) })
        com.vknxworks.tubectrl.ui.common.PullDown(state.refreshing, state::pull) { LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (p != null) item {
                Column(Modifier.padding(horizontal = Gutter, vertical = 4.dp)) {
                    val meta = listOf(p.channel, p.countText).filter { it.isNotEmpty() }.joinToString(" · ")
                    if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted, modifier = Modifier.then(if (p.channelId.isNotEmpty()) Modifier.padding(bottom = 4.dp) else Modifier))
                    if (p.description.isNotEmpty()) Text(p.description, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    // With large text the buttons go below each other.
                    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                    androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val videos = state.items.mapNotNull { (it as? com.vknxworks.tubectrl.data.yt.Item.V)?.video }
                        PillButton(stringResource(R.string.play_all), onClick = { c.player.playList(videos, 0) }, icon = Icons.Outlined.PlayArrow, enabled = videos.isNotEmpty())
                        val saved = lib.isSavedPlaylist(id)
                        CtrlSecondaryButton(onClick = {
                            val first = videos.firstOrNull()
                            c.library.update { it.toggleSavedPlaylist(Playlist(id, p.title, p.channel, p.channelId, videos.size.takeIf { n -> n > 0 }, first?.let { v -> "https://i.ytimg.com/vi/${v.id}/hqdefault.jpg" })) }
                        }) {
                            androidx.compose.material3.Icon(if (saved) Icons.Outlined.BookmarkRemove else Icons.Outlined.BookmarkAdd, null)
                            Text(" " + stringResource(if (saved) R.string.remove_from_library else R.string.save_to_library))
                        }
                        CtrlSecondaryButton(onClick = { Actions.share(ctx, p.title, "https://www.youtube.com/playlist?list=$id") }) { androidx.compose.material3.Icon(Icons.Outlined.Share, stringResource(R.string.share)) }
                    }
                }
            }
            if (state.items.isEmpty()) item { PagedStatus(state, stringResource(R.string.empty_playlist)) } else {
                itemList(state.items, actions, rows = true, state = state)
                pagedFooter(state)
            }
            item { Box(Modifier.bottomClearance()) }
        } }
    }
}
