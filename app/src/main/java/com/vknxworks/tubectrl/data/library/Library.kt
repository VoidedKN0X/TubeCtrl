package com.vknxworks.tubectrl.data.library

import com.vknxworks.tubectrl.data.yt.Playlist
import com.vknxworks.tubectrl.data.yt.Video
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.security.SecureRandom

/**
 * Your library, kept only on this phone: subscriptions, watch history with resume positions, your playlists,
 * Watch later, saved YouTube playlists and searches. The same JSON as TubeCtrl for Linux's library.json and its
 * library export, so an export from either restores on the other. No Google account is involved.
 */
@Serializable
data class Subscription(
    val id: String = "",
    val name: String = "",
    val avatar: String? = null,
    @SerialName("added_at") val addedAt: Long = 0,
    /** New uploads are announced. */
    val notify: Boolean = false,
)

@Serializable
data class HistoryEntry(val video: Video = Video(), @SerialName("watched_at") val watchedAt: Long = 0)

@Serializable
data class LocalPlaylist(
    val id: String = "",
    val name: String = "",
    val videos: List<Video> = emptyList(),
    @SerialName("created_at") val createdAt: Long = 0,
)

/** Counters for the You page. */
@Serializable
data class Stats(@SerialName("sb_skips") val sbSkips: Long = 0, @SerialName("sb_saved_ms") val sbSavedMs: Long = 0)

@Serializable
data class Library(
    /** Marks the file as TubeCtrl's (exports carry it too). */
    @SerialName("tubectrl_library") val marker: Int = 0,
    val subscriptions: List<Subscription> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    /** Video ID to [position ms, duration ms]. */
    val positions: Map<String, List<Long>> = emptyMap(),
    val playlists: List<LocalPlaylist> = emptyList(),
    @SerialName("watch_later") val watchLater: List<Video> = emptyList(),
    @SerialName("saved_playlists") val savedPlaylists: List<Playlist> = emptyList(),
    val searches: List<String> = emptyList(),
    val stats: Stats = Stats(),
    /**
     * History sync: per video, the watched share (1..100) your YouTube account had when TubeCtrl last looked or last
     * reported. A different share on the next look means you watched on another device since, so YouTube's position
     * is the newer one.
     */
    @SerialName("yt_seen") val ytSeen: Map<String, Int> = emptyMap(),
    /** Videos you removed from the history here but kept on YouTube: not brought back until you watch them again. */
    @SerialName("yt_hidden") val ytHidden: Set<String> = emptySet(),
) {
    // ------------------------------------------------------------ subscriptions

    fun isSubscribed(id: String) = subscriptions.any { it.id == id }

    fun subscribe(id: String, name: String, avatar: String?, now: Long): Library =
        if (id.isEmpty() || isSubscribed(id)) this else copy(subscriptions = subscriptions + Subscription(id, name, avatar, now, false))

    fun unsubscribe(id: String) = copy(subscriptions = subscriptions.filter { it.id != id })

    fun setNotify(id: String, on: Boolean) = copy(subscriptions = subscriptions.map { if (it.id == id) it.copy(notify = on) else it })

    // ------------------------------------------------------------ history and positions

    /** [v] was opened: to the top of the history. */
    fun watched(v: Video, now: Long): Library {
        if (v.id.isEmpty()) return this
        return copy(history = (listOf(HistoryEntry(v, now)) + history.filter { it.video.id != v.id }).take(HISTORY_MAX), ytHidden = ytHidden - v.id)
    }

    /** Removes one entry here. What YouTube has of it stays hidden here (it is only removed there when you say so). */
    fun removeFromHistory(id: String) = copy(history = history.filter { it.video.id != id }, positions = positions - id, ytHidden = if (id in ytSeen) ytHidden + id else ytHidden)

    fun clearHistory() = copy(history = emptyList(), positions = emptyMap(), ytHidden = ytSeen.keys)

    /** After the same was done on YouTube: nothing left to remember about it. */
    fun forgetRemote(id: String?) = if (id == null) copy(ytSeen = emptyMap(), ytHidden = emptySet()) else copy(ytSeen = ytSeen - id, ytHidden = ytHidden - id)

    /** One entry of your YouTube history: the video, the watched share (1..100) and roughly when (Unix seconds), as far as YouTube says. */
    data class Remote(val video: Video, val percent: Int?, val at: Long?)

    /** YouTube's share differs from what was last seen there: you watched on another device since. */
    fun remoteChanged(id: String, percent: Int?): Boolean {
        val base = ytSeen[id] ?: return false
        return percent != null && kotlin.math.abs(percent - base) > 1
    }

    /** TubeCtrl told YouTube how far you are: that is now what YouTube has. */
    fun reported(id: String, posMs: Long, durMs: Long): Library {
        if (id.isEmpty() || durMs <= 0) return this
        return copy(ytSeen = trimSeen(ytSeen + (id to (posMs * 100 / durMs).toInt().coerceIn(1, 100))))
    }

    private fun trimSeen(m: Map<String, Int>): Map<String, Int> {
        if (m.size <= HISTORY_MAX * 2) return m
        val keep = history.map { it.video.id }.toSet()
        return m.filterKeys { it in keep }
    }

    /**
     * Your YouTube history ([remote], newest first) merged into this one, by video: entries this phone doesn't have
     * are added where YouTube files them; a video you watched further on another device since the last look moves up
     * and takes YouTube's position; a position only this phone has, or one YouTube hasn't changed, stays.
     */
    fun mergeRemote(remote: List<Remote>, now: Long): Library {
        val byId = history.associateBy { it.video.id }.toMutableMap()
        val pos = positions.toMutableMap()
        val seen = ytSeen.toMutableMap()
        val hidden = ytHidden.toMutableSet()
        var anchor = now
        for (r in remote) {
            val id = r.video.id
            if (id.isEmpty()) continue
            val base = seen[id]
            val changed = r.percent != null && base != null && kotlin.math.abs(r.percent - base) > 1
            if (r.percent != null) seen[id] = r.percent
            if (id in hidden) {
                if (!changed) continue
                hidden -= id
            }
            val local = byId[id]
            val t = minOf(anchor - 1, r.at ?: (anchor - 1))
            if (local == null) {
                byId[id] = HistoryEntry(r.video, t)
                anchor = t
            } else if (changed && local.watchedAt < t) {
                byId[id] = local.copy(watchedAt = t)
                anchor = t
            }
            val durMs = (r.video.durationS ?: local?.video?.durationS)?.let { it * 1000L } ?: pos[id]?.getOrNull(1) ?: 0
            if (r.percent != null && durMs > 0 && !r.video.short && (changed || (base == null && id !in pos))) {
                pos[id] = listOf(if (r.percent >= 95) durMs else durMs * r.percent / 100, durMs)
            }
        }
        return copy(history = byId.values.sortedByDescending { it.watchedAt }.take(HISTORY_MAX), positions = pos, ytSeen = trimSeen(seen), ytHidden = hidden)
    }

    /** Where you left [id] (ms), when it's worth resuming (not in the first or last few seconds). */
    fun resumePosition(id: String): Long? {
        val p = positions[id] ?: return null
        val pos = p.getOrElse(0) { 0 }
        val dur = p.getOrElse(1) { 0 }
        return pos.takeIf { pos > 5_000 && (dur <= 0 || pos < dur - 10_000) }
    }

    /** How far into [id] you got (0..1), for the progress line on pictures. */
    fun progress(id: String): Float? {
        val p = positions[id] ?: return null
        val pos = p.getOrElse(0) { 0 }
        val dur = p.getOrElse(1) { 0 }
        return if (dur > 0 && pos > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else null
    }

    fun savePosition(id: String, posMs: Long, durMs: Long): Library {
        if (id.isEmpty()) return this
        // Finished: kept as watched to the end.
        val pos = if (durMs > 0 && posMs > durMs - 10_000) durMs else posMs
        var map = positions + (id to listOf(pos, durMs))
        if (map.size > HISTORY_MAX * 2) {
            val keep = history.map { it.video.id }.toSet()
            map = map.filterKeys { it in keep }
        }
        return copy(positions = map)
    }

    // ------------------------------------------------------------ Watch later and playlists

    fun inWatchLater(id: String) = watchLater.any { it.id == id }

    fun toggleWatchLater(v: Video): Library =
        if (inWatchLater(v.id)) copy(watchLater = watchLater.filter { it.id != v.id }) else copy(watchLater = listOf(v) + watchLater)

    fun newPlaylist(id: String, name: String, now: Long) = copy(playlists = playlists + LocalPlaylist(id, name.trim(), emptyList(), now))

    private fun withPlaylist(pid: String, f: (LocalPlaylist) -> LocalPlaylist) = copy(playlists = playlists.map { if (it.id == pid) f(it) else it })

    fun addToPlaylist(pid: String, v: Video) = withPlaylist(pid) { p -> if (p.videos.any { it.id == v.id }) p else p.copy(videos = p.videos + v) }

    fun removeFromPlaylist(pid: String, vid: String) = withPlaylist(pid) { p -> p.copy(videos = p.videos.filter { it.id != vid }) }

    /** Moves a video one place up (-1) or down (+1). */
    fun moveInPlaylist(pid: String, vid: String, by: Int) = withPlaylist(pid) { p ->
        val i = p.videos.indexOfFirst { it.id == vid }
        if (i < 0) return@withPlaylist p
        val j = (i + by).coerceIn(0, p.videos.size - 1)
        val list = p.videos.toMutableList()
        val t = list[i]
        list[i] = list[j]
        list[j] = t
        p.copy(videos = list)
    }

    fun renamePlaylist(pid: String, name: String) = withPlaylist(pid) { it.copy(name = name.trim()) }

    fun deletePlaylist(pid: String) = copy(playlists = playlists.filter { it.id != pid })

    fun isSavedPlaylist(id: String) = savedPlaylists.any { it.id == id }

    fun toggleSavedPlaylist(p: Playlist) =
        if (isSavedPlaylist(p.id)) copy(savedPlaylists = savedPlaylists.filter { it.id != p.id }) else copy(savedPlaylists = listOf(p) + savedPlaylists)

    /** A SponsorBlock segment of [ms] was skipped. */
    fun countSkip(ms: Long) = copy(stats = stats.copy(sbSkips = stats.sbSkips + 1, sbSavedMs = stats.sbSavedMs + ms.coerceAtLeast(0)))

    // ------------------------------------------------------------ searches

    fun addSearch(q: String): Library {
        val t = q.trim()
        if (t.isEmpty()) return this
        return copy(searches = (listOf(t) + searches.filter { !it.equals(t, ignoreCase = true) }).take(SEARCHES_MAX))
    }

    fun removeSearch(q: String) = copy(searches = searches.filter { it != q })

    // ------------------------------------------------------------ whole library

    data class Counts(val subscriptions: Int, val history: Int, val playlists: Int)

    /** [other] added to this one (an import), or replacing it (a restore). */
    fun merge(other: Library, replace: Boolean): Pair<Library, Counts> {
        val base = if (replace) Library() else this
        var subs = 0
        var hist = 0
        var pls = 0
        val subscriptions = base.subscriptions.toMutableList()
        for (s in other.subscriptions) if (subscriptions.none { it.id == s.id }) {
            subscriptions += s
            subs++
        }
        val history = base.history.toMutableList()
        for (h in other.history) if (history.none { it.video.id == h.video.id }) {
            history += h
            hist++
        }
        val positions = base.positions.toMutableMap()
        for ((k, v) in other.positions) positions.putIfAbsent(k, v)
        val playlists = base.playlists.toMutableList()
        for (p in other.playlists) {
            val i = playlists.indexOfFirst { it.name == p.name }
            if (i >= 0) {
                val x = playlists[i]
                playlists[i] = x.copy(videos = x.videos + p.videos.filter { v -> x.videos.none { it.id == v.id } })
            } else {
                playlists += p
            }
            pls++
        }
        val watchLater = base.watchLater.toMutableList()
        for (v in other.watchLater) if (watchLater.none { it.id == v.id }) watchLater += v
        val saved = base.savedPlaylists.toMutableList()
        for (p in other.savedPlaylists) if (saved.none { it.id == p.id }) saved += p
        val searches = base.searches.toMutableList()
        for (s in other.searches) if (s !in searches) searches += s
        val lib = base.copy(
            ytSeen = base.ytSeen + other.ytSeen.filterKeys { it !in base.ytSeen },
            ytHidden = base.ytHidden + other.ytHidden,
            subscriptions = subscriptions,
            history = history.sortedByDescending { it.watchedAt }.take(HISTORY_MAX),
            positions = positions,
            playlists = playlists,
            watchLater = watchLater,
            savedPlaylists = saved,
            searches = searches,
        )
        return lib to Counts(subs, hist, pls)
    }

    companion object {
        const val HISTORY_MAX = 5000
        const val SEARCHES_MAX = 50

        private val random = SecureRandom()

        /** An ID for a new playlist on this phone ("local-<time>-<random>", as on Linux). */
        fun newPlaylistId(now: Long): String = "local-$now-${random.nextInt().toUInt()}"
    }
}
