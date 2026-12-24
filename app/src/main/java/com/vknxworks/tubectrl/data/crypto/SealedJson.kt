package com.vknxworks.tubectrl.data.crypto

import java.io.File

/**
 * One JSON file in the app's private folder, sealed with the data key ([DataKeyStore], AES-256-GCM). An ordinary
 * file from a version before sealing is read as it is and sealed at its next write; nothing is ever written unsealed.
 *
 * A sealed file that can't be opened (its key can't be had, now or any more) stays where it is: [unreadable] is set and
 * the next start tries again. Only a [write] that has to go through moves it to `<name>.unreadable-<time>`, also when it
 * opens again by then: what is written doesn't have its contents yet.
 * What was moved aside is given back by [read] as soon as it opens again.
 */
class SealedJson(private val dir: File, private val name: String, private val keys: DataKeyStore) {
    private val file = File(dir, name)
    private val tmp = File(dir, "$name.tmp")

    /** There is a file that can't be opened. Set by [read]. */
    @Volatile
    var unreadable = false
        private set

    /** The phone's secure storage didn't answer: nothing is written, and it is worth trying again in a moment. */
    val busy: Boolean get() = keys.state == DataKeyStore.State.BUSY

    /** What [read] found: the file's own text, and what had been moved aside and opens again (newest first). */
    class Found(val text: String?, val older: List<String>)

    /** Call off the main thread. After the older texts are merged and written, call [forgetOlder]. */
    @Synchronized
    fun read(): Found {
        val text = open(file)
        unreadable = text == null && file.exists()
        return Found(text, asides().mapNotNull(::open))
    }

    private fun open(f: File): String? {
        val bytes = runCatching { f.readBytes() }.getOrNull() ?: return null
        if (!SealedFile.isSealed(bytes)) return String(bytes, Charsets.UTF_8)
        for (key in sequence { keys.get(create = false)?.let { yield(it) }; yieldAll(keys.older()) }) {
            runCatching { SealedFile.open(key, bytes) }.getOrNull()?.let { return String(it, Charsets.UTF_8) }
        }
        return null
    }

    private fun asides() = dir.listFiles().orEmpty().filter { it.name.startsWith("$name.unreadable") }.sortedByDescending { it.lastModified() }

    /**
     * Writes [text] sealed; null deletes everything. False when nothing was written. With [must] a file that can't be
     * opened is moved aside, and a data key that is lost is followed by a new one (not one that only didn't answer:
     * [busy]). Without it (a list that can be
     * fetched again) nothing is written while there is no key, and nothing is kept aside.
     * Call off the main thread.
     */
    @Synchronized
    fun write(text: String?, must: Boolean = true): Boolean = runCatching {
        if (text == null) {
            wipe()
            return true
        }
        if (must) keys.reset()
        val key = keys.get(create = true) ?: (if (must && !busy) keys.startNew() else null) ?: return false
        if (must && file.exists() && (unreadable || open(file) == null) && !file.renameTo(aside())) return false
        SealedFile.writeAtomic(file, tmp, SealedFile.sealChecked(key, text.toByteArray(Charsets.UTF_8)) ?: return false)
        unreadable = false
        true
    }.getOrDefault(false)

    private fun aside(): File {
        var time = System.currentTimeMillis()
        while (File(dir, "$name.unreadable-$time").exists()) time++
        return File(dir, "$name.unreadable-$time")
    }

    /** Deletes what was moved aside and could be read: it's in the file now. */
    @Synchronized
    fun forgetOlder() {
        for (f in asides()) if (open(f) != null) runCatching { f.delete() }
    }

    /** Deletes the file and anything set aside. */
    @Synchronized
    fun wipe() {
        unreadable = false
        runCatching {
            file.delete()
            asides().forEach { it.delete() }
        }
    }
}
