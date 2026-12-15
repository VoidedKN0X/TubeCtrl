package com.vknxworks.tubectrl.player

import android.content.Context
import java.io.File
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * The playback log (Settings → Save playback diagnostics, off by default): technical facts only (which player client,
 * the chosen streams' codecs and sizes, the decoder, what the watchdog did), never titles, IDs or addresses.
 * At most 64 KB, on this phone only; "Copy the playback log" copies it for a bug report.
 */
class Diag(context: Context, private val enabled: () -> Boolean) {
    private val file = File(context.filesDir, "playback.log")

    @Synchronized
    fun log(kind: String, text: String) {
        if (!enabled()) return
        runCatching {
            if (file.length() > 64 * 1024) {
                val keep = file.readText().takeLast(32 * 1024)
                file.writeText(keep.substringAfter('\n'))
            }
            file.appendText("${LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))} $kind $text\n")
        }
    }

    fun read(): String = runCatching { file.readText() }.getOrDefault("")

    fun clear() {
        runCatching { file.delete() }
    }
}
