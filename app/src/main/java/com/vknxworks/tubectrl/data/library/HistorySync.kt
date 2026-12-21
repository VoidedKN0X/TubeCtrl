package com.vknxworks.tubectrl.data.library

import com.vknxworks.tubectrl.data.yt.History
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/**
 * The reading half of "Sync watch history with YouTube": your YouTube account's history merged into the one on this
 * phone. Asked when TubeCtrl comes to the front (at most every quarter of an hour, one page) and when you open
 * History (more pages); never in the background, and never unless [enabled].
 */
class HistorySync(private val library: LibraryRepository, private val scope: CoroutineScope, private val enabled: () -> Boolean) {
    data class State(val loading: Boolean = false, val error: String? = null, /** YouTube isn't recording (null: not known yet). */ val paused: Boolean? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var lastAt = 0L
    private var running = false

    /** Reads [pages] pages of your YouTube history and merges them; [force]: also when it was read a moment ago. */
    fun refresh(force: Boolean = false, pages: Int = 1) {
        if (!enabled()) {
            if (_state.value != State()) _state.value = State()
            return
        }
        val now = System.currentTimeMillis()
        synchronized(this) {
            if (running || (!force && now - lastAt < EVERY_MS)) return
            running = true
            lastAt = now
        }
        _state.value = _state.value.copy(loading = true, error = null)
        scope.launch(Dispatchers.IO) {
            val r = runCatching {
                val all = ArrayList<History.Entry>()
                var feed = History.first()
                val paused = feed.paused
                all += feed.entries
                var left = pages - 1
                while (left-- > 0) {
                    feed = History.more(feed.continuation ?: break)
                    all += feed.entries
                }
                // The library was read from storage before anything is merged into it.
                if (library.loaded.value && enabled()) library.update { it.mergeRemote(toRemote(all, LocalDate.now(ZoneId.systemDefault())), library.now) }
                paused
            }
            synchronized(this@HistorySync) { running = false }
            _state.value = State(false, r.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName }, r.getOrNull() ?: _state.value.paused)
        }
    }

    /** Removes one video from your YouTube history (you said so). */
    suspend fun removeRemote(id: String): Boolean = withContext(Dispatchers.IO) {
        runCatching { History.remove(id) }.getOrDefault(false).also { if (it) library.update { l -> l.forgetRemote(id) } }
    }

    /** Clears your whole YouTube history (you said so). */
    suspend fun clearRemote(): Boolean = withContext(Dispatchers.IO) {
        runCatching { History.clear() }.getOrDefault(false).also { if (it) library.update { l -> l.forgetRemote(null) } }
    }

    /** Pauses or resumes YouTube's own recording (you said so). */
    suspend fun setRecording(on: Boolean): Boolean = withContext(Dispatchers.IO) {
        runCatching { History.setRecording(on) }.getOrDefault(false).also { if (it) _state.value = _state.value.copy(paused = !on) }
    }

    /** Whether YouTube records at the moment; null when it can't be told. */
    suspend fun recording(): Boolean? = withContext(Dispatchers.IO) { runCatching { !History.first().paused }.getOrNull() }

    companion object {
        private const val EVERY_MS = 15 * 60_000L

        /** Entries as the library merges them: a day other than today becomes that day's last second. */
        fun toRemote(entries: List<History.Entry>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<Library.Remote> = entries.map { e ->
            Library.Remote(e.video, e.percent, e.day?.takeIf { it.isBefore(today) }?.plusDays(1)?.atStartOfDay(zone)?.toEpochSecond()?.minus(1))
        }
    }
}
