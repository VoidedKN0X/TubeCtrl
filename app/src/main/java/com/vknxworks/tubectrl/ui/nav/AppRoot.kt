package com.vknxworks.tubectrl.ui.nav

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.yt.Links
import com.vknxworks.tubectrl.data.yt.Video
import com.vknxworks.tubectrl.player.Mode
import com.vknxworks.tubectrl.ui.channel.ChannelScreen
import com.vknxworks.tubectrl.ui.common.Actions
import com.vknxworks.tubectrl.ui.components.CtrlBottomBar
import com.vknxworks.tubectrl.ui.components.LocalBottomClearance
import com.vknxworks.tubectrl.ui.components.TabItem
import com.vknxworks.tubectrl.ui.home.HomeScreen
import com.vknxworks.tubectrl.ui.library.AccountListScreen
import com.vknxworks.tubectrl.ui.library.HistoryScreen
import com.vknxworks.tubectrl.ui.library.LibraryScreen
import com.vknxworks.tubectrl.ui.library.LocalPlaylistScreen
import com.vknxworks.tubectrl.ui.library.WatchLaterScreen
import com.vknxworks.tubectrl.ui.playlist.PlaylistScreen
import com.vknxworks.tubectrl.ui.search.SearchScreen
import com.vknxworks.tubectrl.ui.settings.SettingsScreen
import com.vknxworks.tubectrl.ui.settings.SignInScreen
import com.vknxworks.tubectrl.ui.settings.SponsorBlockScreen
import com.vknxworks.tubectrl.ui.settings.YouScreen
import com.vknxworks.tubectrl.ui.shorts.ShortsScreen
import com.vknxworks.tubectrl.ui.subs.ManageSubsScreen
import com.vknxworks.tubectrl.ui.subs.SubsScreen
import com.vknxworks.tubectrl.ui.theme.CtrlColors
import com.vknxworks.tubectrl.ui.theme.LocalCtrlColors
import com.vknxworks.tubectrl.ui.theme.PulseStatusBar
import com.vknxworks.tubectrl.ui.theme.islandSource
import com.vknxworks.tubectrl.ui.theme.pulseBackground
import com.vknxworks.tubectrl.ui.theme.pulseGlow
import com.vknxworks.tubectrl.ui.theme.rememberEgg
import com.vknxworks.tubectrl.ui.watch.MiniPlayer
import com.vknxworks.tubectrl.ui.watch.WatchScreen

@Composable
fun AppRoot() {
    Surface(Modifier.fillMaxSize().pulseBackground(), color = androidx.compose.ui.graphics.Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground) {
        MainScaffold()
    }
}

private data class TopDest(val route: Any, @StringRes val label: Int, val icon: ImageVector, val selectedIcon: ImageVector)

@Composable
private fun TopDest.item(): TabItem = TabItem(stringResource(label), icon, selectedIcon)

/** Home, Shorts, Subscriptions and Library; Settings, SponsorBlock and About open from the profile picture. */
private val topDestinations = listOf(
    TopDest(HomeRoute, R.string.tab_home, Icons.Outlined.Home, Icons.Filled.Home),
    TopDest(ShortsRoute, R.string.tab_shorts, Icons.Outlined.Slideshow, Icons.Filled.Slideshow),
    TopDest(SubsRoute, R.string.tab_subscriptions, Icons.Outlined.Subscriptions, Icons.Filled.Subscriptions),
    TopDest(LibraryRoute, R.string.tab_library, Icons.Outlined.VideoLibrary, Icons.Filled.VideoLibrary),
)

@Composable
private fun MainScaffold() {
    val ctx = LocalContext.current
    val c = ctx.container
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val dest = backStack?.destination
    val selectedIndex = topDestinations.indexOfFirst { top -> dest?.hierarchy?.any { it.hasRoute(top.route::class) } == true }

    fun selectTab(i: Int) {
        // The tab you're on: back to the top of its page (the bar only shows on the tabs' own pages).
        if (i == selectedIndex) {
            TabReselect.fire(topDestinations[i].route)
            return
        }
        navController.navigate(topDestinations[i].route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val navigator = remember(navController) { Navigator(navController, ::selectTab) }
    val player by c.player.state.collectAsStateWithLifecycle()

    // Links handed to TubeCtrl by other apps (a tap on a YouTube link, Share, the notification).
    val opening by OpenRequests.pending.collectAsStateWithLifecycle()
    LaunchedEffect(opening) {
        val t = opening ?: return@LaunchedEffect
        OpenRequests.pending.value = null
        when (t) {
            is Links.Target.Video -> c.player.play(Video(id = t.id), t.start)
            is Links.Target.Short -> navigator.shorts(t.id)
            is Links.Target.Channel -> navigator.channel(t.ref)
            is Links.Target.Playlist -> navigator.navigate(PlaylistRoute(t.id))
            is Links.Target.Search -> navigator.navigate(SearchRoute(t.query))
        }
    }
    val showPlayer by OpenRequests.showPlayer.collectAsStateWithLifecycle()
    LaunchedEffect(showPlayer) {
        if (showPlayer) {
            OpenRequests.showPlayer.value = false
            if (player.video != null && player.mode == Mode.Video) c.player.setExpanded(true)
        }
    }
    // Every 100th skipped segment.
    val egg = rememberEgg()
    val milestone by c.player.milestones.collectAsStateWithLifecycle()
    LaunchedEffect(milestone) { milestone?.let { egg.fire(ctx.getString(R.string.sb_milestone, it)) } }
    val sleep by c.player.sleepFired.collectAsStateWithLifecycle()
    LaunchedEffect(sleep) { if (sleep != null) Actions.toast(ctx, R.string.sleep_paused) }

    // The screen stays on while a video's picture plays, wherever it shows (watch page, mini player, Shorts), also
    // while the next one loads; not for sound only, and not once it's paused or over.
    val keepAwake = player.video != null && !player.audioOnly && player.error == null && (player.playing || player.loading)
    val rootView = LocalView.current
    DisposableEffect(keepAwake, rootView) {
        rootView.keepScreenOn = keepAwake
        onDispose { rootView.keepScreenOn = false }
    }

    // The Shorts tab plays in the same player: leaving it stops the Short.
    val onShorts = selectedIndex == 1
    LaunchedEffect(onShorts) {
        if (!onShorts && c.player.state.value.mode == Mode.Short) c.player.stop()
    }

    CompositionLocalProvider(LocalNavigator provides navigator) {
        // One navigation host for both layouts: turning the phone keeps the page you were on, with what you typed.
        val host = remember(navController) { androidx.compose.runtime.movableContentOf { AppNavHost(navController) } }
        BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).pulseGlow(LocalCtrlColors.current.isDark)) {
            val watchOpen = player.video != null && player.mode == Mode.Video && player.expanded
            if (maxWidth >= 600.dp && !watchOpen) {
                // Sideways, the navigation buttons and the camera cutout sit at the left or right edge: keep clear of them.
                Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal))) {
                    NavigationRail(containerColor = androidx.compose.ui.graphics.Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground, modifier = Modifier.fillMaxHeight().statusBarsPadding()) {
                        Spacer(Modifier.weight(1f))
                        topDestinations.forEachIndexed { i, d ->
                            val top = d.item()
                            val selected = i == selectedIndex
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectTab(i) },
                                icon = { Icon(if (selected) top.selectedIcon else top.icon, contentDescription = top.label) },
                                label = { Text(top.label, Modifier.padding(horizontal = 8.dp), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                                colors = NavigationRailItemDefaults.colors(selectedIconColor = CtrlColors.OnAccent, selectedTextColor = CtrlColors.Text, indicatorColor = CtrlColors.Accent, unselectedIconColor = CtrlColors.Muted, unselectedTextColor = CtrlColors.Muted),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        Box(Modifier.weight(1f).fillMaxWidth()) { host() }
                        if (player.video != null && player.mode == Mode.Video) Box(Modifier.navigationBarsPadding().padding(8.dp)) { MiniPlayer() }
                    }
                }
            } else {
                PhoneLayout(host, showTabs = selectedIndex >= 0, selectedIndex = selectedIndex, onSelect = ::selectTab, showMini = player.video != null && player.mode == Mode.Video && !player.expanded)
            }
            if (watchOpen) {
                BackHandler { if (player.fullscreen) c.player.setFullscreen(false) else c.player.setExpanded(false) }
                WatchScreen()
            }
            // Shorts and the watch page run full-bleed black under the status bar.
            if (!watchOpen && !onShorts) PulseStatusBar(LocalCtrlColors.current.isDark)
        }
    }
}

/**
 * Phones: content runs edge to edge and scrolls under the floating bottom bar; the mini player sits just above it
 * (and above the navigation bar on pushed screens) while something plays.
 */
@Composable
private fun PhoneLayout(host: @Composable () -> Unit, showTabs: Boolean, selectedIndex: Int, onSelect: (Int) -> Unit, showMini: Boolean) {
    val density = LocalDensity.current
    var overlayHeight by remember { mutableStateOf(0.dp) }
    CompositionLocalProvider(LocalBottomClearance provides overlayHeight) {
        Box(Modifier.fillMaxSize()) {
            host()
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().onSizeChanged { overlayHeight = with(density) { it.height.toDp() } },
            ) {
                if (showMini) Box(Modifier.padding(start = 12.dp, end = 12.dp, bottom = if (showTabs) 8.dp else 16.dp)) { MiniPlayer() }
                AnimatedVisibility(
                    visible = showTabs,
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 },
                ) {
                    Box(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp)) {
                        CtrlBottomBar(items = topDestinations.map { it.item() }, selectedIndex = selectedIndex, onSelect = onSelect)
                    }
                }
                if (!showMini && !showTabs) Spacer(Modifier.height(0.dp))
            }
        }
    }
}

@Composable
private fun AppNavHost(navController: NavHostController) {
    NavHost(navController, startDestination = HomeRoute, modifier = Modifier.islandSource()) {
        composable<HomeRoute> { HomeScreen() }
        composable<ShortsRoute> { ShortsScreen() }
        composable<SubsRoute> { SubsScreen() }
        composable<LibraryRoute> { LibraryScreen() }
        composable<YouRoute> { YouScreen() }
        composable<SettingsRoute> { SettingsScreen() }
        composable<SponsorBlockRoute> { SponsorBlockScreen() }
        composable<SignInRoute> { SignInScreen() }
        composable<SearchRoute> { SearchScreen(it.toRoute<SearchRoute>().query) }
        composable<ChannelRoute> { ChannelScreen(it.toRoute<ChannelRoute>().ref) }
        composable<PlaylistRoute> { val r = it.toRoute<PlaylistRoute>(); PlaylistScreen(r.id, r.title) }
        composable<LocalPlaylistRoute> { LocalPlaylistScreen(it.toRoute<LocalPlaylistRoute>().id) }
        composable<HistoryRoute> { HistoryScreen() }
        composable<WatchLaterRoute> { WatchLaterScreen() }
        composable<ManageSubsRoute> { ManageSubsScreen() }
        composable<AccountListRoute> { AccountListScreen(it.toRoute<AccountListRoute>().kind) }
    }
}
