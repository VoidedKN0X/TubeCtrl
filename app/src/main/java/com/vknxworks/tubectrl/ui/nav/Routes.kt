package com.vknxworks.tubectrl.ui.nav

import kotlinx.serialization.Serializable

// Tabs
@Serializable data object HomeRoute
@Serializable data object ShortsRoute
@Serializable data object SubsRoute
@Serializable data object LibraryRoute

// Opened from the profile picture: the You page, Settings and SponsorBlock from there
@Serializable data object YouRoute
@Serializable data object SettingsRoute
@Serializable data object SponsorBlockRoute
@Serializable data object SignInRoute

// Pushed screens
@Serializable data class SearchRoute(val query: String = "")
/** A channel: "UC…", "@handle", "c/name" or "user/name". */
@Serializable data class ChannelRoute(val ref: String)
@Serializable data class PlaylistRoute(val id: String, val title: String = "")
@Serializable data class LocalPlaylistRoute(val id: String)
@Serializable data object HistoryRoute
@Serializable data object WatchLaterRoute
@Serializable data object ManageSubsRoute
/** A list of your YouTube account: "history", "WL" (Watch later), "LL" (liked videos) or "playlists". */
@Serializable data class AccountListRoute(val kind: String)
