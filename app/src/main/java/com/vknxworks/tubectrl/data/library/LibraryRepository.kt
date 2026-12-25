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
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * The library, sealed in library.json (the same JSON as TubeCtrl for Linux's). Changes show at once; writes are
 * collected for a moment so the playing position (saved every few seconds) doesn't write all the time.
 */
class LibraryRepository(private val store: SealedJson, private val scope: CoroutineScope) {
    private val state = MutableStateFlow(Library())
    private val ready = MutableStateFlow(false)
    private val lost = MutableStateFlow(false)
    private var pending: Job? = null
    private val writing = Any()

    val library: StateFlow<Library> = state.asStateFlow()
    val loaded: StateFlow<Boolean> = ready.asStateFlow()

    /** The saved library can't be opened right now. It is kept, and tried again at the next start. */
    val unreadable: StateFlow<Boolean> = lost.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) {
            val found = store.read()
            // What couldn't be read for a while and was kept aside is added to what came after it.
            val older = found.older.mapNotNull(::parse)
            val lib = (listOfNotNull(found.text?.let(::parse)) + older).reduceOrNull { a, b -> a.merge(b, replace = false).first }
            synchronized(this@LibraryRepository) {
                if (lib != null) state.value = if (state.value == Library()) lib else lib.merge(state.value, replace = false).first
                lost.value = store.unreadable
                ready.value = true
            }
            if (older.isNotEmpty() && older.size == found.older.size && flush()) store.forgetOlder()
        }
    }

    val now: Long get() = System.currentTimeMillis() / 1000

    @Synchronized
    fun update(f: (Library) -> Library) {
        state.value = f(state.value).copy(marker = 1)
        schedule(500)
    }

    /** [update] for a restore or an import: on the disk before it counts. False: it couldn't be saved, and the library is as before. */
    suspend fun change(f: (Library) -> Library): Boolean = withContext(Dispatchers.IO) {
        val before = synchronized(this@LibraryRepository) {
            if (!ready.value) return@withContext false
            pending?.cancel()
            state.value.also { state.value = f(it).copy(marker = 1) }
        }
        flush().also { saved -> if (!saved) synchronized(this@LibraryRepository) {
            state.value = before
            // What was waiting to be written still is.
            schedule(500)
        } }
    }

    private fun schedule(ms: Long) {
        pending?.cancel()
        pending = scope.launch(Dispatchers.IO) {
            delay(ms)
            while (!flush() && store.busy) delay(RETRY)
        }
    }

    /** Writes the newest state now (also when the app goes to the background). Never an older one over a newer one. */
    fun flush(): Boolean = synchronized(writing) {
        if (!ready.value || state.value == Library()) return false
        store.write(json.encodeToString(Library.serializer(), state.value))
    }

    companion object {
        private const val RETRY = 10_000L
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; coerceInputValues = true }

        private fun parse(text: String) = runCatching { json.decodeFromString(Library.serializer(), text) }.getOrNull()

        /** Whether [text] is a saved library. */
        fun fits(text: String) = parse(text) != null
    }

    /** What was set aside in an earlier run, because it couldn't be opened, isn't in an export. */
    val partly: Boolean get() = store.hasAside

    /** The library as TubeCtrl's own export file; null while the saved one can't be opened: a file without it would look whole. */
    fun exportText(): String? = if (!ready.value || lost.value) null else json.encodeToString(Library.serializer(), state.value.copy(marker = 1))

    /** Parses a TubeCtrl library file (null when it isn't one). */
    fun parseExport(text: String): Library? = runCatching {
        val e = com.vknxworks.tubectrl.data.yt.parseJson(text)
        if (e.let { it as? kotlinx.serialization.json.JsonObject }?.containsKey("tubectrl_library") != true) null else json.decodeFromJsonElement(Library.serializer(), e)
    }.getOrNull()

    /** Forgets everything ("Forgot PIN?"). */
    fun wipe() {
        pending?.cancel()
        state.value = Library()
        lost.value = false
        scope.launch(Dispatchers.IO) { synchronized(writing) { store.wipe() } }
    }
}
