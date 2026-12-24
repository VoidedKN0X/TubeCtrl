package com.vknxworks.tubectrl.data.crypto

import java.io.File
import java.security.SecureRandom

/** Wraps and unwraps the data key with a key that never leaves the phone's secure hardware. */
interface KeyWrapper {
    fun wrap(plain: ByteArray): ByteArray
    fun unwrap(wrapped: ByteArray): ByteArray

    /** Made the way an earlier version did; replaced as long as it still opens. */
    fun isOld(wrapped: ByteArray): Boolean = false
}

/**
 * The app's **data key**: 32 random bytes that encrypt files at rest ([SealedFile]). It is stored in the app's
 * private folder, encrypted ("wrapped") twice, each time with another key of the Android Keystore
 * ([KeystoreWrapper]): in `data.key` and in `data.key.2`. Either one is enough. In memory while the app runs.
 * It needs no fingerprint or PIN, so nothing has to be unlocked first.
 *
 * Rules that keep data safe:
 * - a wrap that can't be opened is only replaced when the other one gave the key: then it's the same key again;
 * - when neither opens there is no key for now, and nothing is replaced: the phone's secure storage may only be
 *   busy. Files sealed with it stay as they are;
 * - only when the app has to save something new, [startNew] makes another data key. The old wraps are kept
 *   (`data.key.unreadable-<time>`), and once one of them opens again, [older] gives that key back;
 * - a new wrap is written in one step, read back and unwrapped again before anything counts on it.
 */
class DataKeyStore(private val dir: File, private val wrapper: KeyWrapper) {
    private val files = listOf(File(dir, FILE), File(dir, "$FILE.2"))
    private val tmp = File(dir, "$FILE.tmp")

    private var cached: ByteArray? = null
    /** Unwrapping or making the key failed in this run; not tried again until [reset]. */
    private var failed = false
    private var olderKeys: List<ByteArray>? = null

    /**
     * The data key, or null when there is none to be had. With [create] a new key is made when no key file
     * exists yet. Slow the first time (it asks the secure hardware): call it off the main thread.
     */
    @Synchronized
    fun get(create: Boolean): ByteArray? {
        cached?.let { return it }
        if (failed) return null
        val there = files.filter { it.exists() }
        if (there.isEmpty()) return if (create) make() else null
        val opened = there.associateWith(::unwrap)
        val key = opened.values.firstNotNullOfOrNull { it }
        if (key == null) {
            failed = true
            return null
        }
        cached = key
        // Never one wrap only, and none of the old kind: made again one after the other, so one always opens.
        val good = files.filter { f -> opened[f]?.contentEquals(key) == true && !isOld(f) }
        if (good.size < files.size) runCatching { (files - good.toSet()).sortedBy { it.exists() }.forEach { put(it, key) } }
        return key
    }

    private fun make(): ByteArray? {
        val key = ByteArray(KEY_LEN).also(SecureRandom()::nextBytes)
        return try {
            files.forEach { put(it, key) }
            cached = key
            key
        } catch (e: Exception) {
            // Nothing was encrypted with this key yet (it was never handed out), so its files can go.
            failed = true
            runCatching { files.forEach { it.delete() } }
            null
        }
    }

    /** Writes a wrap of [key] beside [file], opens it again from the disk, and only then puts it in its place. */
    private fun put(file: File, key: ByteArray) {
        try {
            tmp.outputStream().use {
                it.write(wrapper.wrap(key))
                it.fd.sync()
            }
            if (!wrapper.unwrap(tmp.readBytes()).contentEquals(key)) throw IllegalStateException("key check failed")
            if (!tmp.renameTo(file)) throw IllegalStateException("can't replace the key file")
        } finally {
            tmp.delete()
        }
    }

    private fun unwrap(file: File): ByteArray? = runCatching { wrapper.unwrap(file.readBytes()).takeIf { it.size == KEY_LEN } }.getOrNull()

    private fun isOld(file: File): Boolean = runCatching { wrapper.isOld(file.readBytes()) }.getOrDefault(true)

    /** Forgets that the key couldn't be had, so the next [get] asks the secure hardware again. */
    @Synchronized
    fun reset() {
        failed = false
        olderKeys = null
    }

    /**
     * The data key for saving something new. When the one there is can't be opened (asked once more here), its wraps
     * are kept under another name and a new key starts; the old one comes back through [older].
     */
    @Synchronized
    fun startNew(): ByteArray? {
        get(create = true)?.let { return it }
        reset()
        get(create = true)?.let { return it }
        val time = System.currentTimeMillis()
        for (f in files) if (f.exists() && !f.renameTo(File(dir, "${f.name}$KEPT$time"))) return null
        reset()
        return get(create = true)
    }

    /** Keys from before a [startNew] that can be opened (again). */
    @Synchronized
    fun older(): List<ByteArray> = olderKeys ?: dir.listFiles().orEmpty()
        .filter { it.name.startsWith(FILE) && (KEPT in it.name || it.name == "$FILE.unreadable") }
        .mapNotNull(::unwrap).distinctBy { it.toList() }.also { olderKeys = it }

    companion object {
        const val FILE = "data.key"
        private const val KEPT = ".unreadable-"
        private const val KEY_LEN = 32
    }
}
