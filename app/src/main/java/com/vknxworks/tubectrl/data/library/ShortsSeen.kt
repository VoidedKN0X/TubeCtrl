package com.vknxworks.tubectrl.data.library

import com.vknxworks.tubectrl.data.crypto.SealedJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * The Shorts already shown, so they don't come first again: their IDs only, the last [MAX], sealed in a file of their
 * own (never in an export). Written only while watch history is on ([keep]); with it off they are forgotten when
 * TubeCtrl stops.
 */
class ShortsSeen(private val store: SealedJson, private val scope: CoroutineScope, private val keep: () -> Boolean) {
    private var ids: List<String> = emptyList()
    private var pending: Job? = null
    private var cleared = false

    private val loading = scope.async(Dispatchers.IO) {
        val saved = store.read().text?.let { runCatching { Json.decodeFromString(ListSerializer(String.serializer()), it) }.getOrNull() }.orEmpty()
        synchronized(this@ShortsSeen) { if (!cleared) ids = merge(saved, ids) }
    }

    /** The IDs, longest ago first. */
    suspend fun list(): List<String> {
        loading.await()
        return synchronized(this) { ids }
    }

    @Synchronized
    fun add(id: String) {
        ids = merge(ids, listOf(id))
        if (!keep()) return
        pending?.cancel()
        pending = scope.launch(Dispatchers.IO) {
            delay(1_000)
            loading.await()
            flush()
        }
    }

    /** Writes now (the app goes to the background). */
    @Synchronized
    fun flush() {
        if (pending == null || !loading.isCompleted) return
        pending = null
        if (keep()) store.write(Json.encodeToString(ListSerializer(String.serializer()), ids), must = false)
    }

    /** "Clear history", or watch history turned off. */
    @Synchronized
    fun clear() {
        pending?.cancel()
        pending = null
        cleared = true
        ids = emptyList()
        scope.launch(Dispatchers.IO) { synchronized(this@ShortsSeen) { if (pending == null) store.wipe() } }
    }

    companion object {
        const val MAX = 500

        /** [new] after [old], each once, the last [MAX]. */
        fun merge(old: List<String>, new: List<String>): List<String> = (old.filter { it !in new } + new).takeLast(MAX)
    }
}
