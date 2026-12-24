package com.vknxworks.tubectrl.data.library

import com.vknxworks.tubectrl.data.crypto.SealedJson
import com.vknxworks.tubectrl.data.yt.Feed
import com.vknxworks.tubectrl.data.yt.Video
import com.vknxworks.tubectrl.data.yt.YtException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Your subscriptions' newest videos: every channel's RSS feed, eight at a time, newest first, kept for a while
 * (sealed in feed.json) so switching tabs doesn't ask again. A channel whose feed fails keeps what was there.
 */
class SubsFeed(private val store: SealedJson) {
    @Serializable
    private data class Cache(val at: Long = 0, val ids: List<String> = emptyList(), val videos: List<Video> = emptyList())

    private val json = Json { ignoreUnknownKeys = true }
    @Volatile
    private var mem: Cache? = null

    private fun cached(): Cache? = mem ?: store.read().text?.let { runCatching { json.decodeFromString(Cache.serializer(), it) }.getOrNull() }?.also { mem = it }

    suspend fun fetch(ids0: List<String>, force: Boolean, failed: String): List<Video> = withContext(Dispatchers.IO) {
        val ids = ids0.sorted()
        if (ids.isEmpty()) return@withContext emptyList()
        val now = System.currentTimeMillis() / 1000
        val c = cached()
        if (c != null && !force && c.ids == ids && now - c.at < FRESH_SECS) return@withContext c.videos
        val gate = Semaphore(8)
        val results = coroutineScope { ids.map { id -> async { id to gate.withPermit { runCatching { Feed.channel(id) } } } }.awaitAll() }
        val videos = ArrayList<Video>()
        var bad = 0
        for ((id, r) in results) {
            r.onSuccess { videos += it }.onFailure {
                bad++
                c?.videos?.filter { it.channelId == id }?.let { videos += it }
            }
        }
        if (bad == ids.size) throw YtException(failed)
        val out = videos.sortedByDescending { it.publishedAt ?: 0 }.distinctBy { it.id }.take(600)
        val nc = Cache(now, ids, out)
        mem = nc
        store.write(json.encodeToString(Cache.serializer(), nc), must = false)
        out
    }

    fun wipe() {
        mem = null
        store.wipe()
    }

    companion object {
        const val FRESH_SECS = 30 * 60L
    }
}
