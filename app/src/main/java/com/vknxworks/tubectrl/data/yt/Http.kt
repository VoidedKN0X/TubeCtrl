package com.vknxworks.tubectrl.data.yt

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

class HttpResponse(val code: Int, val body: String, val headers: Map<String, List<String>> = emptyMap()) {
    val ok get() = code in 200..299
    fun header(name: String): List<String> = headers.entries.filter { it.key.equals(name, ignoreCase = true) }.flatMap { it.value }
}

/** How requests go out: the phone's own HTTP stack, or a fake in unit tests. */
fun interface HttpEngine {
    fun request(method: String, url: String, headers: List<Pair<String, String>>, body: ByteArray?, maxBytes: Int): HttpResponse
}

/** HttpURLConnection with timeouts like TubeCtrl for Linux's client (10 s to connect, 30 s to read). */
object UrlConnectionEngine : HttpEngine {
    override fun request(method: String, url: String, headers: List<Pair<String, String>>, body: ByteArray?, maxBytes: Int): HttpResponse {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 10_000
            c.readTimeout = 30_000
            // Following a redirect turns a POST into a GET: the answer would be about something else, and the sign-in would go along.
            c.instanceFollowRedirects = body == null
            c.useCaches = false
            var ua = false
            for ((k, v) in headers) {
                if (k.equals("User-Agent", true)) ua = true
                c.addRequestProperty(k, v)
            }
            if (!ua) c.setRequestProperty("User-Agent", Http.WEB_UA)
            if (body != null) {
                c.doOutput = true
                c.setFixedLengthStreamingMode(body.size)
                c.outputStream.use { it.write(body) }
            }
            val code = c.responseCode
            val stream = (if (code >= 400) c.errorStream else c.inputStream) ?: return HttpResponse(code, "", c.headerFields.filterKeys { it != null })
            val input = if (c.contentEncoding.equals("gzip", true)) GZIPInputStream(stream) else stream
            val out = ByteArrayOutputStream()
            input.use {
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = it.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > maxBytes) throw IOException("answer too large")
                }
            }
            return HttpResponse(code, out.toString(Charsets.UTF_8.name()), c.headerFields.filterKeys { it != null })
        } finally {
            c.disconnect()
        }
    }
}

object Http {
    /** The browser TubeCtrl's web client and pictures pretend to be. */
    const val WEB_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"
    private const val MAX = 32 * 1024 * 1024

    @Volatile
    var engine: HttpEngine = UrlConnectionEngine

    fun get(url: String, headers: List<Pair<String, String>> = emptyList(), maxBytes: Int = MAX): HttpResponse =
        engine.request("GET", url, headers, null, maxBytes)

    fun post(url: String, headers: List<Pair<String, String>>, body: ByteArray, maxBytes: Int = MAX): HttpResponse =
        engine.request("POST", url, headers, body, maxBytes)

    fun form(url: String, fields: List<Pair<String, String>>): HttpResponse {
        val body = fields.joinToString("&") { (k, v) -> enc(k) + "=" + enc(v) }.toByteArray()
        return post(url, listOf("Content-Type" to "application/x-www-form-urlencoded"), body)
    }

    /** GETs [url] as text; fails on an error status. */
    fun getText(url: String): String {
        val r = get(url)
        if (!r.ok) throw YtException("HTTP ${r.code}")
        return r.body
    }

    /** GETs [url] as JSON; 404 is null. */
    fun getJson(url: String): kotlinx.serialization.json.JsonElement? {
        val r = get(url, listOf("Accept" to "application/json"))
        if (r.code == 404) return null
        if (!r.ok) throw YtException("HTTP ${r.code}")
        return parseJson(r.body)
    }

    fun enc(s: String): String = java.net.URLEncoder.encode(s, "UTF-8")
}
