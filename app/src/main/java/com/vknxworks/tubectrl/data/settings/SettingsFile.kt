package com.vknxworks.tubectrl.data.settings

import com.vknxworks.tubectrl.data.crypto.SealedFile
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Settings in an ordinary text file, for which "can't be read" is never "nothing there" (what the Ctrl apps with a
 * DataStore have in SafePrefs).
 *
 * While the file is damaged, empty or can't be read:
 * - [settings] gives [cautious]: the defaults with everything that protects the user on, and everything that sends or
 *   deletes by itself off. [saved] is null then;
 * - nothing is written, and a change isn't kept either;
 * - [notice] is true once per start, and again when a change was refused: "Try again" ([tryAgain]) or "Start over"
 *   ([startOver]), which sets the file aside. Only show that while the app is unlocked.
 *
 * A file that is gone altogether is a first start. Everything here belongs off the main thread.
 */
class SettingsFile<T : Any>(
    private val file: File,
    private val standard: T,
    private val cautious: T,
    private val decode: (String) -> T,
    private val encode: (T) -> String,
) {
    private val tmp = File(file.path + ".tmp")
    private val lock = Mutex()
    private val current = MutableStateFlow(standard)
    private val known = MutableStateFlow<T?>(null)
    private val read = MutableStateFlow(false)
    private val bad = MutableStateFlow(false)
    private val say = MutableStateFlow(false)

    /** What counts now; the defaults until the first [load] (see [loaded]). */
    val settings: StateFlow<T> = current

    /** The settings as they are saved; null before they are read, and while they can't be. */
    val saved: StateFlow<T?> = known

    /** [load] is through, whatever it found. */
    val loaded: StateFlow<Boolean> = read
    val unreadable: StateFlow<Boolean> = bad
    val notice: StateFlow<Boolean> = say

    /** At the start. */
    suspend fun load() = lock.withLock {
        // Once more by itself: a read can fail for a moment.
        if (!reload()) {
            delay(150)
            if (!reload()) {
                current.value = cautious
                bad.value = true
                say.value = true
            }
        }
        read.value = true
    }

    /** True when the settings are there. Changes nothing otherwise. */
    private fun reload(): Boolean {
        val now = try {
            if (file.exists()) decode(file.readText()) else standard
        } catch (_: IOException) {
            return false
        } catch (_: IllegalArgumentException) {
            // What the JSON library throws for a text that isn't one of ours.
            return false
        }
        found(now)
        return true
    }

    private fun found(now: T) {
        current.value = now
        known.value = now
        bad.value = false
        say.value = false
    }

    /**
     * Saves a change. False when it isn't on the disk: a full phone keeps it for this run ([keep]) or not at all; settings
     * that can't be read are never changed.
     */
    suspend fun change(keep: Boolean, transform: (T) -> T): Boolean = lock.withLock {
        // It may be there again; a change always starts from what is saved, never from the cautious settings.
        if (known.value == null && !reload()) {
            say.value = true
            return false
        }
        val new = transform(current.value)
        val ok = runCatching { SealedFile.writeAtomic(file, tmp, encode(new).toByteArray()) }.isSuccess
        if (ok || keep) found(new)
        ok
    }

    /** Something that needs the saved settings was asked for: says that they can't be read. */
    fun sayAgain() {
        if (bad.value) say.value = true
    }

    /** "Not now": the settings stay as they are, and [cautious] counts. */
    fun dismissNotice() {
        say.value = false
    }

    /** "Try again". True when the settings are there. */
    suspend fun tryAgain(): Boolean = lock.withLock { known.value != null || reload() }

    /**
     * "Start over", the user's own choice: the file is set aside and the settings start with their defaults. When it can be
     * read after all, it is used instead. Throws an IOException, with nothing changed, when it can't be set aside.
     */
    suspend fun startOver() = lock.withLock {
        if (known.value != null || reload()) return@withLock
        if (!file.renameTo(aside())) throw IOException("can't put ${file.name} aside")
        if (!reload()) throw IOException("no new ${file.name}")
    }

    private fun aside(): File {
        val name = file.path + ".unreadable-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
        return generateSequence(1) { it + 1 }.map { File(if (it == 1) name else "$name-$it") }.first { !it.exists() }
    }
}
