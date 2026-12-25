package com.vknxworks.tubectrl.data.crypto

import java.io.File

/**
 * One JSON file in the app's private folder, sealed with the data key ([DataKeyStore], AES-256-GCM); nothing is ever
 * written unsealed. Versions up to 0.3.0 wrote an ordinary file when they got no key: that is read as it is, and sealed
 * by [read] as soon as there is a key.
 *
 * A sealed file that can't be opened (its key can't be had, now or any more) stays where it is: [unreadable] is set and
 * the next start tries again. Only a [write] that has to go through moves it to `<name>.unreadable-<time>`, also when it
 * opens again by then: what is written doesn't have its contents yet.
 * What was moved aside is given back by [read] as soon as it opens again.
 *
 * With [copies] (a folder that isn't backed up) it is kept twice ([LastGood]), and [fits] says whether a text is one of
 * these at all: one that isn't counts as [unreadable] too, never as an empty one.
 */
class SealedJson(
    private val dir: File,
    private val name: String,
    private val keys: DataKeyStore,
    copies: File? = null,
    private val fits: (String) -> Boolean = { true },
) {
    private val copy = copies?.let { File(it, "$name.copy") }
    private val twice = copy?.let { c -> LastGood(File(dir, name), c) { bytes -> open(bytes)?.let(fits) == true } }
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
        sealReadable()
        val text = if (twice == null) open(file).also { unreadable = it == null && file.exists() }
        // An ordinary file isn't copied: that waits until it is sealed.
        else twice.read(refresh = SealedFile.isSealed(file)).let { 
            unreadable = it.state == LastGood.State.UNREADABLE
            // Written once, so the damaged one is set aside and the good one is there twice again.
            if (it.state == LastGood.State.RESCUED && SealedFile.isSealed(it.bytes!!)) twice.write(it.bytes)
            it.bytes?.let(::open)
        }
        return Found(text, asides().mapNotNull(::open).filter(fits))
    }

    /**
     * What still lies here readable is sealed: the file, and what was set aside. Each is replaced in one step, after the
     * sealed one was read back from the disk and opened ([SealedFile.sealInPlace]). Without a key, or when that fails,
     * it stays as it is until the next start.
     */
    private fun sealReadable() {
        // A write that was cut off halfway, by a version that may have written it readable. It never counted.
        tmp.delete()
        for (f in listOf(file) + asides()) {
            val bytes = runCatching { f.readBytes() }.getOrNull() ?: continue
            if (SealedFile.isSealed(bytes)) continue
            // Only what is a text of ours: a damaged sealed file also looks like an ordinary one, and stays as it is.
            val text = String(bytes, Charsets.UTF_8)
            if (text.trimStart().firstOrNull() !in listOf('{', '[') || !text.toByteArray(Charsets.UTF_8).contentEquals(bytes)) continue
            if (f == file && !fits(text)) continue
            val key = keys.get(create = true) ?: return
            val since = f.lastModified()
            if (SealedFile.sealInPlace(key, f, tmp)) f.setLastModified(since)
        }
    }

    private fun open(f: File): String? {
        return open(runCatching { f.readBytes() }.getOrNull() ?: return null)
    }

    private fun open(bytes: ByteArray): String? {
        if (!SealedFile.isSealed(bytes)) return String(bytes, Charsets.UTF_8)
        for (key in sequence { keys.get(create = false)?.let { yield(it) }; yieldAll(keys.older()) }) {
            runCatching { SealedFile.open(key, bytes) }.getOrNull()?.let { return String(it, Charsets.UTF_8) }
        }
        return null
    }

    private fun asides() = dir.listFiles().orEmpty().filter { it.name.startsWith("$name.unreadable") }.sortedByDescending { it.lastModified() }

    /**
     * Writes [text] sealed; null deletes everything (false when something of it is left). False when nothing was written. With [must] a file that can't be
     * opened is moved aside, and a data key that is lost is followed by a new one (not one that only didn't answer:
     * [busy]). Without it (a list that can be
     * fetched again) nothing is written while there is no key, and nothing is kept aside.
     * [another]: this is somebody else's, so nothing of before may come back.
     * Call off the main thread.
     */
    @Synchronized
    fun write(text: String?, must: Boolean = true, another: Boolean = false): Boolean = runCatching {
        if (text == null) return wipe()
        if (must) keys.reset()
        val key = keys.get(create = true) ?: (if (must && !busy) keys.startNew() else null) ?: return false
        if (twice != null) {
            val sealed = SealedFile.sealChecked(key, text.toByteArray(Charsets.UTF_8)) ?: return false
            return twice.write(sealed, another).also {
                if (it) unreadable = false
                // Also what an earlier version renamed.
                if (it && another) asides().forEach { old -> old.delete() }
            }
        }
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
        for (f in asides()) if (open(f)?.let(fits) == true) runCatching { f.delete() }
    }

    /** The file or its copy is there, whether it can be opened or not. */
    val present: Boolean get() = file.exists() || copy?.exists() == true

    /** Something that was set aside is still on the disk. */
    val hasAside: Boolean get() = asides().isNotEmpty() || twice?.asides().orEmpty().isNotEmpty()

    /** Deletes the file, its copy and anything set aside. False when one of the first two is still there; see [hasAside] too. */
    @Synchronized
    fun wipe(): Boolean {
        runCatching { twice?.wipe() }
        tmp.delete()
        file.delete()
        asides().forEach { it.delete() }
        return (!file.exists() && copy?.exists() != true).also { if (it) unreadable = false }
    }
}
