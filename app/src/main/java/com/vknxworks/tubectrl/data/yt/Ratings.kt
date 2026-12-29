package com.vknxworks.tubectrl.data.yt

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Your ratings ("like", "dislike" or "none") per video, for the watch page and the Shorts: what you tapped shows at
 * once, and goes back when YouTube doesn't take it. Per video one request is on its way at a time; tapped again
 * meanwhile, only the last wish is sent after it. An answer only ever changes the video it is for.
 * Everything here runs on [scope]'s one thread.
 */
class Ratings(private val scope: CoroutineScope, private val clock: () -> Long = System::currentTimeMillis, private val send: suspend (id: String, rating: String) -> Unit) {
    private class One(var atYouTube: String = NONE, var changedAt: Long? = null, var sending: Job? = null)

    private val ones = HashMap<String, One>()
    private val _shown = MutableStateFlow<Map<String, String>>(emptyMap())

    /** By video ID. A video that isn't in it: YouTube's answer counts, if it came. */
    val shown: StateFlow<Map<String, String>> = _shown.asStateFlow()

    /** YouTube said, asked with your account, that your rating of [id] is [rating]. */
    fun said(id: String, rating: String) {
        val one = ones.getOrPut(id, ::One)
        // It can still give the old one just after you changed it.
        if (one.sending != null || one.changedAt?.let { clock() - it < SETTLES_MS } == true) return
        one.atYouTube = rating
        show(id, rating)
    }

    /** Your tap on [rating], while [now] shows: the same one again takes it back. */
    fun tap(id: String, rating: String, now: String, onFailed: (Throwable) -> Unit) {
        val one = ones.getOrPut(id) { One(atYouTube = now) }
        show(id, if (now == rating) NONE else rating)
        if (one.sending != null) return
        one.sending = scope.launch {
            while (true) {
                val wish = _shown.value[id] ?: break
                val failed = try {
                    send(id, wish)
                    one.atYouTube = wish
                    one.changedAt = clock()
                    null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    e
                }
                // Tapped again meanwhile: that is what is sent now, also after a failure.
                if (_shown.value[id] != wish) continue
                if (failed != null) {
                    show(id, one.atYouTube)
                    onFailed(failed)
                }
                break
            }
            one.sending = null
        }
    }

    /** Signed out, or in with another account: nothing of before counts, and nothing more of it is sent. */
    fun clear() {
        ones.values.forEach { it.sending?.cancel() }
        ones.clear()
        _shown.value = emptyMap()
    }

    private fun show(id: String, rating: String) = _shown.update { it + (id to rating) }

    companion object {
        const val NONE = "none"
        const val LIKE = "like"
        const val DISLIKE = "dislike"
        private const val SETTLES_MS = 60_000L
    }
}
