package com.vknxworks.tubectrl

import com.vknxworks.tubectrl.data.account.Account
import com.vknxworks.tubectrl.data.yt.YtConfig
import com.vknxworks.tubectrl.data.yt.g
import com.vknxworks.tubectrl.data.yt.num
import com.vknxworks.tubectrl.data.yt.parseJson
import com.vknxworks.tubectrl.data.yt.str
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/**
 * Debug builds only (never in a release): a file "mock.json" in the app's private files points YouTube's API at a
 * stand-in on this device ({"base": "http://127.0.0.1:PORT", "cookies": "NAME=value; …"}) and signs a made-up
 * account in, so the signed-in paths can be tested without any real account.
 */
object DebugHooks {
    fun apply(c: AppContainer) {
        // The app's private files, or (for a test build that isn't debuggable: no run-as) its own folder on shared storage.
        val f = listOfNotNull(File(c.context.filesDir, "mock.json"), c.context.getExternalFilesDir(null)?.let { File(it, "mock.json") }).firstOrNull { it.exists() } ?: return
        val v = runCatching { parseJson(f.readText()) }.getOrNull() ?: return
        v.g("base").str()?.takeIf { it.startsWith("http://127.0.0.1:") || it.startsWith("http://localhost:") }?.let {
            YtConfig.innertubeBase = it
            // A test with a stand-in talks to nothing else: no picture, vote or skip server, and never YouTube.
            runCatching {
                java.net.URL.setURLStreamHandlerFactory { protocol ->
                    if (protocol != "https") null else object : java.net.URLStreamHandler() {
                        override fun openConnection(u: java.net.URL): java.net.URLConnection = throw java.io.IOException("Only the stand-in in this test")
                    }
                }
            }
        }
        v.g("away_ms").num()?.let { com.vknxworks.tubectrl.data.yt.ShortsFeed.awayMs = it }
        v.g("cookies").str()?.let { cookies ->
            // After the store has read its (empty) file, so that read doesn't undo this.
            c.appScope.launch {
                delay(400)
                if (c.account.account.value == null) c.account.set(Account.fromCookieString(cookies).copy(name = "Test account", handle = "@test"))
            }
        }
    }
}
