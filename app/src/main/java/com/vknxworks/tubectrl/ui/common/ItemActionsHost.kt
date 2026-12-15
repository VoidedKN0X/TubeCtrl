package com.vknxworks.tubectrl.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.yt.Video
import com.vknxworks.tubectrl.ui.nav.LocalNavigator

/**
 * What tapping a video, a channel or a playlist in a list does, and the videos' ⋮ menu (shown here while open).
 * Tapping a video plays it (a Short opens the Shorts player); with [queue] the list's other videos come after it.
 */
@Composable
fun rememberItemActions(place: MenuPlace = MenuPlace.Anywhere, queue: Boolean = false): ItemActions {
    val c = LocalContext.current.container
    val nav = LocalNavigator.current
    var menuFor by remember { mutableStateOf<Video?>(null) }
    menuFor?.let { v -> VideoMenu(v, place, onDismiss = { menuFor = null }, openChannel = nav::channel) }
    return remember(place, queue) {
        ItemActions(
            openVideo = { v, list ->
                if (v.short) {
                    nav.shorts(v.id)
                } else if (queue && list.size > 1) {
                    c.player.playList(list, list.indexOfFirst { it.id == v.id }.coerceAtLeast(0))
                } else {
                    c.player.play(v)
                }
            },
            openChannel = nav::channel,
            openPlaylist = nav::playlist,
            menu = { menuFor = it },
        )
    }
}
