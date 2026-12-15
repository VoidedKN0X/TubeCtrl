package com.vknxworks.tubectrl.ui.nav

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavHostController
import com.vknxworks.tubectrl.data.yt.Links
import com.vknxworks.tubectrl.data.yt.Playlist
import kotlinx.coroutines.flow.MutableStateFlow

/** One place that knows where things open. */
class Navigator(val nav: NavHostController, private val selectTab: (Int) -> Unit) {

    fun navigate(route: Any) = nav.navigate(route) { launchSingleTop = true }

    /**
     * Back from a pushed screen. Ignored while a navigation is still running (a second tap, or Space on a still-focused
     * back button, arrives while the previous screen animates out) and on the root screen: popping the root left an
     * empty NavHost (a blank tab under the bar).
     */
    fun back() {
        if (shouldPop(nav.previousBackStackEntry != null, nav.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED)) nav.popBackStack()
    }

    companion object {
        /** Whether Back may pop: there is a screen under this one, and this one has finished arriving. */
        fun shouldPop(hasPrevious: Boolean, currentResumed: Boolean): Boolean = hasPrevious && currentResumed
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
