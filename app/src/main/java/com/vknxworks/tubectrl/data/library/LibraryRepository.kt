package com.vknxworks.tubectrl.data.library

import com.vknxworks.tubectrl.data.crypto.SealedJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/**
 * The library, sealed in library.json (the same JSON as TubeCtrl for Linux's). Changes show at once; writes are
 * collected for a moment so the playing position (saved every few seconds) doesn't write all the time.
 */
class LibraryRepository(private val store: SealedJson, private val scope: CoroutineScope) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; coerceInputValues = true }
    private val state = MutableStateFlow(Library())
    private val ready = MutableStateFlow(false)
    private var pending: Job? = null

    val library: StateFlow<Library> = state.asStateFlow()
    val loaded: StateFlow<Boolean> = ready.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) {
            val text = store.read()
            val lib = text?.let { runCatching { json.decodeFromString(Library.serializer(), it) }.getOrNull() }
            if (lib != null) state.value = if (state.value == Library()) lib else lib.merge(state.value, replace = false).first
            ready.value = true
        }
    }

    val now: Long get() = System.currentTimeMillis() / 1000

    @Synchronized
    fun update(f: (Library) -> Library) {
        state.value = f(state.value).copy(marker = 1)
        schedule(500)
    }

    private fun schedule(ms: Long) {
        pending?.cancel()
        pending = scope.launch(Dispatchers.IO) {
            delay(ms)
            flush()
        }
    }

    /** Writes now (the app goes to the background). */
    fun flush() {
        if (!ready.value) return
        store.write(json.encodeToString(Library.serializer(), state.value))
    }

    /** The library as TubeCtrl's own export file. */
    fun exportText(): String = json.encodeToString(Library.serializer(), state.value.copy(marker = 1))

    /** Parses a TubeCtrl library file (null when it isn't one). */
    fun parseExport(text: String): Library? = runCatching {
        val e = com.vknxworks.tubectrl.data.yt.parseJson(text)
        if (e.let { it as? kotlinx.serialization.json.JsonObject }?.containsKey("tubectrl_library") != true) null else json.decodeFromJsonElement(Library.serializer(), e)
    }.getOrNull()

    /** Forgets everything ("Forgot PIN?"). */
    fun wipe() {
        pending?.cancel()
        state.value = Library()
        scope.launch(Dispatchers.IO) { store.wipe() }
    }
}
