package com.vknxworks.tubectrl.data.crypto

import java.io.File

/**
 * One JSON file in TubeCtrl's private storage, encrypted at rest with the app's data key ([DataKeyStore],
 * [SealedFile]). A sealed file that can't be opened (the key in the phone's secure hardware is gone, or the file
 * is damaged) is never overwritten: it is moved aside as `<name>.unreadable` and a new one starts.
 */
class SealedJson(private val dir: File, private val name: String, private val keys: DataKeyStore) {
    private val file = File(dir, name)
    private val tmp = File(dir, "$name.tmp")
    private var blocked = false

    /** The file's text; null when there is none (or it had to be moved aside). Call off the main thread. */
    @Synchronized
    fun read(): String? {
        if (!file.exists()) return null
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        if (!SealedFile.isSealed(bytes)) return String(bytes, Charsets.UTF_8)
        val plain = keys.get(create = false)?.let { runCatching { SealedFile.open(it, bytes) }.getOrNull() }
        if (plain == null) {
            val moved = runCatching {
                var aside = File(dir, "$name.unreadable")
                if (aside.exists()) aside = File(dir, "$name.unreadable.${System.currentTimeMillis()}")
                file.renameTo(aside)
            }.getOrDefault(false)
            if (!moved) blocked = true
            return null
        }
        return String(plain, Charsets.UTF_8)
    }

    /** Writes [text] sealed (or deletes the file for null). Call off the main thread. */
    @Synchronized
    fun write(text: String?): Boolean = runCatching {
        if (blocked) return false
        if (text == null) {
            file.delete()
        } else {
            val plain = text.toByteArray(Charsets.UTF_8)
            val sealed = keys.get(create = true)?.let { SealedFile.sealChecked(it, plain) }
            SealedFile.writeAtomic(file, tmp, sealed ?: plain)
        }
        true
    }.getOrDefault(false)

    /** Deletes the file and anything set aside. */
    @Synchronized
    fun wipe() {
        blocked = false
        runCatching {
            file.delete()
            dir.listFiles().orEmpty().filter { it.name.startsWith("$name.unreadable") }.forEach { it.delete() }
        }
    }
}
