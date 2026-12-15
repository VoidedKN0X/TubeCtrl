package com.vknxworks.tubectrl.ui.common

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.yt.Http
import com.vknxworks.tubectrl.ui.theme.CtrlColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Pictures from YouTube (i.ytimg.com, yt3.ggpht.com, DeArrow): fetched without cookies, scaled down to the size they
 * are shown at, kept in memory and in the cache folder ("Clear the picture cache" in Settings empties it).
 */
class Images(private val dir: File) {
    private val memory = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val missing = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val gate = Semaphore(6)

    private fun key(url: String) = MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).take(16).joinToString("") { "%02x".format(it) }

    fun cached(url: String, width: Int): Bitmap? = memory.get("$width|$url")

    /** The picture at [url], at most [width] pixels wide; null when it can't be had (404). */
    suspend fun load(url: String, width: Int): Bitmap? {
        val mk = "$width|$url"
        memory.get(mk)?.let { return it }
        if (url in missing) return null
        return withContext(Dispatchers.IO) {
            gate.withPermit {
                val file = File(dir, key(url))
                val bytes = if (file.exists()) runCatching { file.readBytes() }.getOrNull() else null
                val data = bytes ?: fetch(url)?.also { b ->
                    runCatching {
                        dir.mkdirs()
                        val tmp = File(dir, "${file.name}.tmp")
                        tmp.writeBytes(b)
                        tmp.renameTo(file)
                    }
                }
                if (data == null) {
                    missing += url
                    return@withPermit null
                }
                decode(data, width)?.also { memory.put(mk, it) }
            }
        }
    }

    private fun fetch(url: String): ByteArray? = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            c.setRequestProperty("User-Agent", Http.WEB_UA)
            if (c.responseCode !in 200..299) return null
            c.inputStream.use { it.readBytes() }.takeIf { it.size < 8 * 1024 * 1024 }
        } finally {
            c.disconnect()
        }
    }.getOrNull()

    private fun decode(data: ByteArray, width: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, o)
        if (o.outWidth <= 0) return null
        var sample = 1
        while (width > 0 && o.outWidth / (sample * 2) >= width) sample *= 2
        return BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    fun clear() {
        memory.evictAll()
        missing.clear()
        runCatching { dir.listFiles()?.forEach { it.delete() } }
    }
}

/**
 * A picture from the first address of [urls] that works (thumbnail chains: hq720, then sddefault, …), cropped to
 * fill the box. Shows the surface colour until it's there.
 */
@Composable
fun NetImage(urls: List<String>, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop, cropBars: Boolean = false) {
    val images = LocalContext.current.container.images
    BoxWithConstraints(modifier.background(CtrlColors.Raised)) {
        val px = with(LocalDensity.current) { maxWidth.toPx().toInt().coerceIn(64, 1600) }
        var bmp by remember(urls) { mutableStateOf<ImageBitmap?>(urls.firstNotNullOfOrNull { images.cached(it, px) }?.asImageBitmap()) }
        LaunchedEffect(urls, px) {
            if (bmp != null) return@LaunchedEffect
            for (u in urls) {
                val b = images.load(u, px)
                if (b != null) {
                    bmp = (if (cropBars) cropBlackBars(b) else b).asImageBitmap()
                    break
                }
            }
        }
        bmp?.let { Image(it, null, Modifier.matchParentSize(), contentScale = contentScale) } ?: Box(Modifier.matchParentSize())
    }
}

/** YouTube's 4:3 pictures (sddefault, hqdefault) carry black bars around a 16:9 picture: the middle 16:9 part. */
private fun cropBlackBars(b: Bitmap): Bitmap {
    if (b.width * 3 != b.height * 4) return b
    val h = b.width * 9 / 16
    return Bitmap.createBitmap(b, 0, (b.height - h) / 2, b.width, h)
}
