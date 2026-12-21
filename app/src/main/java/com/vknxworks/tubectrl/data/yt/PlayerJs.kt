package com.vknxworks.tubectrl.data.yt

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File

/**
 * Runs JavaScript away from everything: no network, no files, no page, no cookies, with a time and a memory limit.
 * [run] gets one whole script and gives back the text of its last expression. The app's is Android's JavaScript
 * sandbox (an isolated process); unit tests use recorded answers.
 */
fun interface JsRunner {
    fun run(script: String): String
}

/**
 * YouTube's player JavaScript, for the one case that needs it: videos fetched with your account. The clients that
 * accept an account hand out stream addresses with a scrambled `n` parameter (and sometimes a scrambled signature),
 * and only the player's own code unscrambles them. As yt-dlp does, the player file is downloaded (it is public, no
 * account involved), and yt-dlp's small solver (yt-dlp/ejs, public domain) finds the two functions in it and runs
 * them on the scrambled values, inside [JsRunner]'s sandbox. The player (and the solver's prepared copy of it) is
 * kept by its version id, so a video costs one short sandbox run.
 */
object PlayerJs {
    /** A player version: its id ("e03ac44d"), the timestamp the player answer must be asked with, and its code. */
    class Player(val id: String, val sts: Int, val code: String)

    /** What the solver found: scrambled `n` to plain, and per signature length the order its characters go in. */
    class Solved(val n: Map<String, String>, val sig: Map<Int, List<Int>>)

    /** The variant yt-dlp uses with the TV client that takes an account. */
    const val VARIANT = "player_ias_tcl.vflset/en_US/base.js"
    private const val MAX_PLAYER = 16 * 1024 * 1024
    private val ID = Regex("""/s/player/([0-9a-fA-F]{8,})/""")
    private val STS = Regex("""(?:signatureTimestamp|sts)\s*:\s*([0-9]{5,8})""")

    @Volatile private var currentId: Pair<String, Long>? = null
    @Volatile private var loaded: Player? = null
    private val sigCache = HashMap<String, List<Int>>()
    private val nCache = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 200
    }

    private fun now() = System.currentTimeMillis()

    fun idIn(text: String): String? = ID.find(text.replace("\\/", "/"))?.groupValues?.get(1)

    fun stsIn(code: String): Int? = STS.find(code)?.groupValues?.get(1)?.toIntOrNull()

    /** The id of the player YouTube serves now (asked at most every six hours). */
    fun currentId(): String {
        currentId?.let { (id, at) -> if (now() - at < 6 * 3600_000L) return id }
        val base = YtConfig.innertubeBase ?: "https://www.youtube.com"
        val r = Http.get("$base/iframe_api", listOf("User-Agent" to Http.WEB_UA), maxBytes = 1024 * 1024)
        val id = (if (r.ok) idIn(r.body) else null) ?: run {
            val e = Http.get("$base/embed/", listOf("User-Agent" to Http.WEB_UA, "Cookie" to "SOCS=CAI"), maxBytes = 4 * 1024 * 1024)
            if (e.ok) idIn(e.body) else null
        } ?: throw YtException("YouTube's player version wasn't found")
        currentId = id to now()
        return id
    }

    private fun dir(): File? = YtConfig.playerCacheDir()?.also { it.mkdirs() }

    /** The player [id]: from memory, from the cache folder, or downloaded. */
    @Synchronized
    fun load(id: String): Player {
        loaded?.takeIf { it.id == id }?.let { return it }
        val file = dir()?.let { File(it, "$id.js") }
        var code = file?.takeIf { it.exists() }?.let { runCatching { it.readText() }.getOrNull() }?.takeIf { stsIn(it) != null }
        if (code == null) {
            val base = YtConfig.innertubeBase ?: "https://www.youtube.com"
            val r = Http.get("$base/s/player/$id/$VARIANT", listOf("User-Agent" to Http.WEB_UA), maxBytes = MAX_PLAYER)
            if (!r.ok) throw YtException("YouTube's player code didn't download (HTTP ${r.code})")
            code = r.body
            if (file != null) runCatching {
                // Older versions go: one player (and its prepared copy) is all that's kept.
                file.parentFile?.listFiles()?.forEach { if (!it.name.startsWith("$id.")) it.delete() }
                file.writeText(code)
            }
        }
        val sts = stsIn(code) ?: throw YtException("YouTube's player code has no timestamp")
        sigCache.clear()
        nCache.clear()
        return Player(id, sts, code).also { loaded = it }
    }

    fun current(): Player = load(currentId())

    /**
     * Gets the current player ready ahead of the first video: downloads it and lets the solver prepare it, which takes
     * a few seconds once per player version (YouTube brings out a new one about weekly). Does nothing when that's done.
     */
    fun warmUp() {
        val p = current()
        if (dir()?.let { File(it, "${p.id}.pre.js").exists() } != true) solve(p, setOf("0123456789abcdef"), emptySet())
    }

    /** The player in use turned out stale (addresses refused): ask YouTube for the current id again next time. */
    fun forgetCurrent() {
        currentId = null
    }

    fun resetForTests() {
        currentId = null
        loaded = null
        sigCache.clear()
        nCache.clear()
    }

    /** The string of [len] characters whose scrambling shows the order a signature's characters go in (yt-dlp's trick). */
    fun probe(len: Int): String = String(CharArray(len) { it.toChar() })

    /** The script for the sandbox: the solver's library, its `require`, the solver, and one call with [input]. */
    fun script(lib: String, core: String, input: JsonObject): String = buildString(lib.length + core.length + 512) {
        append(lib)
        append("\nfunction require(name){const r=(lib?.lib??lib)[name];if(!r){throw `Missing library: \${name}`;}return r;}\n")
        append("if(typeof structuredClone!==\"function\"){globalThis.structuredClone=function(x){return JSON.parse(JSON.stringify(x));};}\n")
        append(core)
        append("\nJSON.stringify(jsc.default(")
        append(input.toString())
        append("));\n")
    }

    /** Unscrambles [ns] and finds the order for signatures of [sigLens] characters, with [player]'s own code. */
    @Synchronized
    fun solve(player: Player, ns: Set<String>, sigLens: Set<Int>): Solved {
        val needN = ns.filter { "${player.id}/$it" !in nCache }
        val needSig = sigLens.filter { "${player.id}/$it" !in sigCache }
        if (needN.isNotEmpty() || needSig.isNotEmpty()) {
            val runner = YtConfig.jsRunner ?: throw YtException("This phone can't run YouTube's player code safely")
            val (lib, core) = YtConfig.solverScripts() ?: throw YtException("The solver is missing")
            val requests = JsonArray(
                listOfNotNull(
                    needN.takeIf { it.isNotEmpty() }?.let { JsonObject(mapOf("type" to JsonPrimitive("n"), "challenges" to JsonArray(it.map(::JsonPrimitive)))) },
                    needSig.takeIf { it.isNotEmpty() }?.let { JsonObject(mapOf("type" to JsonPrimitive("sig"), "challenges" to JsonArray(it.map { l -> JsonPrimitive(probe(l)) }))) },
                ),
            )
            val pre = dir()?.let { File(it, "${player.id}.pre.js") }
            val prepared = pre?.takeIf { it.exists() }?.let { runCatching { it.readText() }.getOrNull() }
            var out = run(runner, lib, core, player, prepared, requests)
            // A prepared copy that no longer works (a newer solver): once more from the player itself.
            if (prepared != null && (out.g("type").str() != "result" || out.g("responses").arr().any { it.g("type").str() != "result" })) {
                runCatching { pre.delete() }
                out = run(runner, lib, core, player, null, requests)
            }
            if (out.g("type").str() != "result") throw YtException("The player code couldn't be solved: ${out.g("error").str() ?: "no answer"}")
            out.g("preprocessed_player").str()?.let { p -> if (pre != null) runCatching { pre.writeText(p) } }
            for (resp in out.g("responses").arr()) {
                if (resp.g("type").str() != "result") throw YtException("The player code couldn't be solved: ${resp.g("error").str() ?: "no answer"}")
                for ((challenge, result) in resp.g("data").obj() ?: continue) {
                    val res = result.str() ?: continue
                    if (challenge in needN) {
                        nCache["${player.id}/$challenge"] = res
                    } else if (challenge == probe(challenge.length) && res.all { it.code < challenge.length }) {
                        sigCache["${player.id}/${challenge.length}"] = res.map { it.code }
                    }
                }
            }
        }
        val n = ns.associateWith { nCache["${player.id}/$it"] ?: throw YtException("The player code gave no answer for an address") }
        val sig = sigLens.associateWith { sigCache["${player.id}/$it"] ?: throw YtException("The player code gave no answer for a signature") }
        return Solved(n, sig)
    }

    private fun run(runner: JsRunner, lib: String, core: String, player: Player, prepared: String?, requests: JsonArray) = parseJson(
        runner.run(
            script(
                lib, core,
                JsonObject(
                    if (prepared != null) {
                        mapOf("type" to JsonPrimitive("preprocessed"), "preprocessed_player" to JsonPrimitive(prepared), "requests" to requests)
                    } else {
                        mapOf("type" to JsonPrimitive("player"), "player" to JsonPrimitive(player.code), "requests" to requests, "output_preprocessed" to JsonPrimitive(true))
                    },
                ),
            ),
        ),
    )

    // ------------------------------------------------------------------ addresses

    /** The parts of a `signatureCipher` value ("s=…&sp=sig&url=…"): the address, the scrambled signature, its parameter name. */
    fun cipherParts(cipher: String): Triple<String, String, String>? {
        val q = cipher.split('&').mapNotNull { p -> p.indexOf('=').takeIf { it > 0 }?.let { p.substring(0, it) to dec(p.substring(it + 1)) } }.toMap()
        // https only (a test stand-in's own address excepted: that base is never set in a release).
        val url = q["url"]?.takeIf { u -> u.startsWith("https://") || YtConfig.innertubeBase?.let { u.startsWith("$it/") } == true } ?: return null
        return Triple(url, q["s"] ?: return null, q["sp"] ?: "signature")
    }

    /** The value of query parameter [name] in [url] (decoded), or null. */
    fun queryParam(url: String, name: String): String? {
        val q = url.substringAfter('?', "").substringBefore('#')
        return q.split('&').firstOrNull { it.startsWith("$name=") }?.let { dec(it.substring(name.length + 1)) }
    }

    fun setQueryParam(url: String, name: String, value: String): String {
        val head = url.substringBefore('?')
        val parts = url.substringAfter('?', "").split('&').filter { it.isNotEmpty() && !it.startsWith("$name=") }
        return head + "?" + (parts + "$name=${Http.enc(value)}").joinToString("&")
    }

    private fun dec(s: String): String = runCatching { java.net.URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)

    /** What one format of a player answer needs solved: (scrambled n or null, signature length or null). */
    fun needs(format: JsonObject): Pair<String?, Int?> {
        format["url"].str()?.let { return queryParam(it, "n") to null }
        val (url, s, _) = format["signatureCipher"].str()?.let { cipherParts(it) } ?: return null to null
        return queryParam(url, "n") to s.length
    }

    /** The playable address of one format, or null when it has none (YouTube's newer streaming format only). */
    fun address(format: JsonObject, solved: Solved): String? {
        var url = format["url"].str()
        if (url == null) {
            val (u, s, sp) = format["signatureCipher"].str()?.let { cipherParts(it) } ?: return null
            val order = solved.sig[s.length] ?: return null
            url = setQueryParam(u, sp, String(CharArray(order.size) { s[order[it]] }))
        }
        val n = queryParam(url, "n") ?: return url
        return setQueryParam(url, "n", solved.n[n] ?: return null)
    }

    /** A manifest address ("…/n/<scrambled>/…") with its `n` solved. */
    fun manifestN(url: String): String? = Regex("""/n/([^/]+)/""").find(url.substringBefore('?'))?.groupValues?.get(1)

    fun manifestAddress(url: String, solved: Solved): String? {
        val n = manifestN(url) ?: return url
        return url.replaceFirst("/n/$n/", "/n/${solved.n[n] ?: return null}/")
    }
}
