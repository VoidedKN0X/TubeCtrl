package com.vknxworks.tubectrl.ui.nav

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation.NavHostController
import com.vknxworks.tubectrl.data.yt.Links
import com.vknxworks.tubectrl.data.yt.Playlist
import kotlinx.coroutines.flow.MutableStateFlow

/** One place that knows where things open. */
class Navigator(val nav: NavHostController, private val selectTab: (Int) -> Unit) {

    fun navigate(route: Any) = nav.navigate(route) { launchSingleTop = true }

    fun back() {
        nav.popBackStack()
    }

    fun channel(ref: String) {
        if (ref.isNotEmpty()) navigate(ChannelRoute(ref))
    }

    fun playlist(p: Playlist) = navigate(PlaylistRoute(p.id, p.title))

    /** The Shorts tab, starting with [id] when given. */
    fun shorts(id: String? = null) {
        if (id != null) OpenRequests.shortSeed.value = id
        selectTab(1)
    }
}

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("No navigator") }

/** Links other apps asked TubeCtrl to open, waiting for the screen to show them. */
object OpenRequests {
    val pending = MutableStateFlow<Links.Target?>(null)
    /** Open the watch page (the notification was tapped). */
    val showPlayer = MutableStateFlow(false)
    val shortSeed = MutableStateFlow<String?>(null)
}
