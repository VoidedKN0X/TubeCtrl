package com.vknxworks.tubectrl.data.yt

/**
 * Picking the streams to play. Above 360p YouTube keeps picture and sound in separate files; like NewPipe,
 * TubeCtrl writes a small DASH manifest naming the two (with their index ranges, so seeking fetches only what it
 * needs, in small pieces YouTube doesn't slow down) and the player plays them in sync. Only MP4 files go in, as in
 * TubeCtrl for Linux; H.264 is decoded by the phone's hardware, AV1 (the only MP4 above 1080p) by whatever
 * decoder the phone has.
 */
object Dash {
    data class Choice(val video: Format?, val audio: Format?)

    private fun side(f: Format) = minOf(f.width, f.height).coerceAtLeast(1)

    /**
     * What to play: [maxHeight] (0 = no limit), [codec] "h264", "av1" or "any", [audioOnly], [audioTrack] the
     * wanted dubbed track's name (null = the original). [exact]: the height was picked by hand, so it is used even when
     * the preferred codec doesn't come in it (above 1080p there's only AV1).
     */
    fun choose(s: Streams, maxHeight: Int, codec: String, audioOnly: Boolean, audioTrack: String?, exact: Boolean = false): Choice {
        val audio = chooseAudio(s, audioTrack)
        if (audioOnly) return Choice(null, audio)
        val usable = s.formats.filter { it.isVideo && it.isMp4 && it.init != null && it.index != null && it.codecs.length > 2 }
        val limit = if (maxHeight == 0) Int.MAX_VALUE else maxHeight
        // The short side counts, so a vertical Short at 1080x1920 is "1080p".
        val cmp = compareBy<Format>({ side(it) }, { minOf(it.fps, 60) }, { it.bitrate })
        fun pick(want: String) = usable.filter { side(it) <= limit && (want == "any" || it.codec == want) }.maxWithOrNull(cmp)
        val bestAny = pick("any")
        val preferred = when (codec) {
            "av1" -> pick("av1")
            "any" -> bestAny
            else -> pick("h264")
        }
        // The preferred codec only when it isn't much smaller than the best there is.
        var video = when {
            exact && preferred != null && bestAny != null -> if (side(preferred) == side(bestAny)) preferred else bestAny
            preferred != null && bestAny != null -> if (side(preferred) >= side(bestAny) || (codec == "h264" && side(preferred) >= minOf(720, side(bestAny)))) preferred else bestAny
            bestAny != null -> bestAny
            else -> preferred
        }
        // Nothing seekable: the old combined 360p file if there is one (played as one file).
        if (video == null) video = s.formats.firstOrNull { it.isVideo && it.isMp4 && it.codecs.contains("mp4a") }
        return Choice(video, audio)
    }

    private fun chooseAudio(s: Streams, track: String?): Format? {
        val all = s.formats.filter { it.isAudio }
        val tracked = if (track != null) {
            all.filter { it.audioTrack == track }.ifEmpty { all.filter { it.audioDefault } }
        } else {
            all.filter { it.audioDefault }
        }
        var pool = tracked.ifEmpty { all }
        pool = pool.filter { !it.drc }.ifEmpty { pool }
        // AAC in MP4 (seekable through its index) first, the 128 kbit/s one (itag 140) if there.
        return pool.filter { it.isMp4 && it.init != null }.maxWithOrNull(compareBy<Format>({ it.itag == 140 }, { it.bitrate }))
            ?: pool.maxByOrNull { it.bitrate }
    }

    /** The names of the dubbed audio tracks (empty when there's only one). */
    fun audioTracks(s: Streams): List<String> {
        val out = s.formats.filter { it.isAudio }.mapNotNull { it.audioTrack }.distinct()
        return if (out.size < 2) emptyList() else out
    }

    /** Every picture height offered, best first (for the quality menu). */
    fun heights(s: Streams): List<Int> =
        s.formats.filter { it.isVideo && it.isMp4 && it.init != null }.map { minOf(it.width, it.height) }.distinct().sortedDescending()

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun representation(out: StringBuilder, f: Format) {
        out.append("""<Representation id="${f.itag}" bandwidth="${f.bitrate.coerceAtLeast(1)}" codecs="${esc(f.codecs)}"""")
        if (f.isVideo) {
            out.append(""" width="${f.width}" height="${f.height}" frameRate="${f.fps.coerceAtLeast(1)}"""")
        } else {
            out.append(""" audioSamplingRate="${if (f.audioSampleRate > 0) f.audioSampleRate else 44100}"""")
        }
        out.append('>')
        if (f.isAudio) {
            out.append("""<AudioChannelConfiguration schemeIdUri="urn:mpeg:dash:23003:3:audio_channel_configuration:2011" value="${f.audioChannels.coerceAtLeast(1)}"/>""")
        }
        out.append("<BaseURL>${esc(f.url)}</BaseURL>")
        if (f.init != null && f.index != null) {
            out.append("""<SegmentBase indexRange="${f.index.first}-${f.index.last}"><Initialization range="${f.init.first}-${f.init.last}"/></SegmentBase>""")
        }
        out.append("</Representation>")
    }

    /** A DASH manifest for the chosen streams. */
    fun manifest(c: Choice, durationS: Int): String {
        val out = StringBuilder()
        out.append("""<?xml version="1.0" encoding="UTF-8"?><MPD xmlns="urn:mpeg:dash:schema:mpd:2011" profiles="urn:mpeg:dash:profile:isoff-on-demand:2011" type="static" mediaPresentationDuration="PT${durationS.coerceAtLeast(1)}S" minBufferTime="PT2S"><Period>""")
        for (f in listOfNotNull(c.video, c.audio)) {
            out.append("""<AdaptationSet mimeType="${esc(f.mime)}" subsegmentAlignment="true" startWithSAP="1">""")
            representation(out, f)
            out.append("</AdaptationSet>")
        }
        out.append("</Period></MPD>")
        return out.toString()
    }

    /** How a choice is played: a manifest when picture and sound are separate (or indexed), else one file. */
    sealed class Source {
        data class Manifest(val xml: String) : Source()
        data class File(val url: String) : Source()
    }

    fun source(s: Streams, c: Choice): Source? {
        val combined = c.video?.codecs?.contains("mp4a") == true
        if (combined) return Source.File(c.video!!.url)
        if (c.video == null && c.audio == null) return null
        if (c.video == null) {
            val a = c.audio!!
            if (!(a.init != null && a.index != null && a.isMp4)) return Source.File(a.url)
        }
        return Source.Manifest(manifest(c, s.lengthS))
    }
}
