package com.vknxworks.tubectrl.data.yt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The unit tests of TubeCtrl for Linux's yt module, ported (the same vectors). */
class YtTest {
    @Test
    fun numbers() {
        assertEquals(1020, Text.parseClock("17:00"))
        assertEquals(3723, Text.parseClock("1:02:03"))
        assertNull(Text.parseClock("LIVE"))
        assertEquals(1_788_590L, Text.parseCount("1,788,590 views"))
        assertEquals(1_700_000L, Text.parseCount("1.7M views"))
        assertEquals(68_000L, Text.parseCount("68K"))
        assertEquals(0L, Text.parseCount("No views"))
        assertEquals(2 to "w", Text.parseRelative("Streamed 2 weeks ago"))
        assertEquals(1 to "d", Text.parseRelative("1 day ago"))
    }

    @Test
    fun links() {
        assertEquals(Links.Target.Video("dQw4w9WgXcQ", 42), Links.parse("https://youtu.be/dQw4w9WgXcQ?t=42"))
        assertEquals(Links.Target.Video("dQw4w9WgXcQ", 90), Links.parse("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=1m30s"))
        assertEquals(Links.Target.Short("CzMkJSoHn1U"), Links.parse("https://m.youtube.com/shorts/CzMkJSoHn1U"))
        assertEquals(Links.Target.Video("dQw4w9WgXcQ"), Links.parse("vnd.youtube:dQw4w9WgXcQ"))
        assertEquals(Links.Target.Channel("@LinusTechTips"), Links.parse("https://www.youtube.com/@LinusTechTips"))
        assertEquals(Links.Target.Playlist("PL123"), Links.parse("https://www.youtube.com/playlist?list=PL123"))
        assertEquals(Links.Target.Channel("UCXuqSBlHAE6Xw-yeJA0Tunw"), Links.parse("youtube.com/channel/UCXuqSBlHAE6Xw-yeJA0Tunw"))
        assertEquals(Links.Target.Video("dQw4w9WgXcQ"), Links.parse("https://music.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertNull(Links.parse("https://example.com/watch?v=dQw4w9WgXcQ"))
        assertEquals(Links.Target.Search("cats and dogs"), Links.parse("https://www.youtube.com/results?search_query=cats+and+dogs"))
        assertEquals(Links.Target.Video("dQw4w9WgXcQ"), Links.parse("youtube://www.youtube.com/watch?v=dQw4w9WgXcQ"))
    }

    @Test
    fun searchParams() {
        assertEquals("EgIQAQ==", Filters(kind = 1).params())
        assertEquals("EgIQAg==", Filters(kind = 2).params())
        assertEquals("CAI=", Filters(sort = 2).params())
        assertNull(Filters().params())
    }

    private fun fmt(itag: Int, mime: String, codecs: String, w: Int, h: Int, br: Long) =
        Format(itag = itag, mime = mime, codecs = codecs, url = "https://x/$itag?a=1&b=2", bitrate = br, width = w, height = h, fps = 30, init = 0L..700L, index = 701L..800L, audioDefault = true)

    @Test
    fun picksH264AndAac() {
        val s = Streams(
            videoId = "abc", lengthS = 60,
            formats = listOf(
                fmt(137, "video/mp4", "avc1.640028", 1920, 1080, 4_000_000),
                fmt(399, "video/mp4", "av01.0.08M.08", 1920, 1080, 2_000_000),
                fmt(401, "video/mp4", "av01.0.12M.08", 3840, 2160, 9_000_000),
                fmt(136, "video/mp4", "avc1.4d401f", 1280, 720, 2_000_000),
                fmt(303, "video/webm", "vp9", 1920, 1080, 3_000_000),
                fmt(140, "audio/mp4", "mp4a.40.2", 0, 0, 130_000),
                fmt(251, "audio/webm", "opus", 0, 0, 140_000),
            ),
        )
        var c = Dash.choose(s, 1080, "h264", false, null)
        assertEquals(137, c.video!!.itag)
        assertEquals(140, c.audio!!.itag)
        c = Dash.choose(s, 0, "av1", false, null)
        assertEquals(401, c.video!!.itag)
        c = Dash.choose(s, 720, "h264", false, null)
        assertEquals(136, c.video!!.itag)
        val m = Dash.manifest(c, 60)
        assertTrue(m.contains("a=1&amp;b=2") && m.contains("""indexRange="701-800""""))
        assertNull(Dash.choose(s, 0, "h264", true, null).video)
        // A height picked by hand is played, also when only AV1 comes in it; H.264 where both do.
        assertEquals(401, Dash.choose(s, 2160, "h264", false, null, exact = true).video!!.itag)
        assertEquals(137, Dash.choose(s, 1080, "h264", false, null, exact = true).video!!.itag)
        assertEquals(137, Dash.choose(s, 2160, "h264", false, null).video!!.itag)
        assertEquals(listOf(2160, 1080, 720), Dash.heights(s))
        assertTrue(Dash.source(s, c) is Dash.Source.Manifest)
    }

    @Test
    fun rss() {
        val xml = """<feed><title>Chan &amp; Co</title><entry><id>yt:video:abc</id><yt:videoId>abc</yt:videoId><yt:channelId>UCxyz</yt:channelId><title>A &quot;video&quot;</title><link rel="alternate" href="https://www.youtube.com/shorts/abc"/><author><name>Chan &amp; Co</name></author><published>2026-12-13T17:00:15+00:00</published><media:group><media:community><media:statistics views="1234"/></media:community></media:group></entry></feed>"""
        val v = Feed.parse(xml)
        assertEquals(1, v.size)
        assertEquals("A \"video\"", v[0].title)
        assertEquals("Chan & Co", v[0].channel)
        assertEquals(1234L, v[0].views)
        assertTrue(v[0].short)
        assertEquals(1797181215L, v[0].publishedAt)
    }

    @Test
    fun descriptionChapters() {
        val c = Watch.chaptersFromDescription("Hello\n00:00 Intro\n00:05 The cool thing\n1:00:17 End")
        assertEquals(3, c.size)
        assertEquals(3617_000L, c[2].startMs)
        assertEquals("The cool thing", c[1].title)
    }

    @Test
    fun captionCues() {
        val t = Captions.parse(parseJson("""{"events":[{"tStartMs":0,"dDurationMs":1000,"segs":[{"utf8":"Hello"}]},{"tStartMs":1500,"dDurationMs":1000,"segs":[{"utf8":"wor"},{"utf8":"ld"}]}]}"""))
        assertEquals("Hello", t.at(500))
        assertEquals("", t.at(1200))
        assertEquals("world", t.at(2000))
    }

    @Test
    fun lockupAndContinuation() {
        val v = parseJson(SUBS_FEED)
        val p = Parse.page(v)
        val video = p.videos().single()
        assertEquals("dQw4w9WgXcQ", video.id)
        assertEquals("A new video", video.title)
        assertEquals("Chan", video.channel)
        assertEquals("UCaaaaaaaaaaaaaaaaaaaaaa", video.channelId)
        assertEquals(605, video.durationS)
        assertEquals(12_000L, video.views)
        assertEquals("2 hours ago", video.published)
        assertEquals("NEXT", p.continuation)
    }

    @Test
    fun adsAreNeverPickedUp() {
        val v = parseJson("""{"contents":[{"adSlotRenderer":{"videoRenderer":{"videoId":"adadadadada"}}},{"videoRenderer":{"videoId":"realrealrea","title":{"runs":[{"text":"Real"}]},"lengthText":{"simpleText":"1:00"}}}]}""")
        val list = Parse.videos(v)
        assertEquals(listOf("realrealrea"), list.map { it.id })
        assertEquals(60, list[0].durationS)
    }

    @Test
    fun tvTiles() {
        val v = parseJson(TV_HOME)
        val video = Parse.videos(v).single()
        assertEquals("TV tile", video.title)
        assertEquals("Chan", video.channel)
        assertEquals(260, video.durationS)
        assertEquals(1_200_000L, video.views)
    }

    @Test
    fun playerAnswer() {
        val v = parseJson(
            """{"playabilityStatus":{"status":"OK"},"adPlacements":[{"x":1}],"videoDetails":{"videoId":"abcdefghijk","title":"T","author":"A","channelId":"UCx","lengthSeconds":"212","viewCount":"99","isLiveContent":false},
            "streamingData":{"expiresInSeconds":"21540","adaptiveFormats":[{"itag":137,"url":"https://v/137","mimeType":"video/mp4; codecs=\"avc1.640028\"","bitrate":4000000,"width":1920,"height":1080,"fps":30,"initRange":{"start":"0","end":"740"},"indexRange":{"start":"741","end":"1200"},"contentLength":"123456","qualityLabel":"1080p"},
            {"itag":140,"url":"https://v/140","mimeType":"audio/mp4; codecs=\"mp4a.40.2\"","bitrate":130000,"audioSampleRate":"44100","audioChannels":2,"initRange":{"start":"0","end":"630"},"indexRange":{"start":"631","end":"900"},"audioTrack":{"displayName":"English original","audioIsDefault":true}},
            {"itag":999,"signatureCipher":"s=x","mimeType":"video/mp4; codecs=\"avc1\""}]},
            "captions":{"playerCaptionsTracklistRenderer":{"captionTracks":[{"baseUrl":"https://c/en","languageCode":"en","name":{"simpleText":"English"},"kind":"asr"}]}}}""",
        )
        val s = PlayerApi.parseStreams(v, "visionos")
        assertEquals(2, s.formats.size)
        assertEquals("avc1.640028", s.formats[0].codecs)
        assertEquals(0L..740L, s.formats[0].init)
        assertEquals(44100, s.formats[1].audioSampleRate)
        assertEquals("English original", s.formats[1].audioTrack)
        assertEquals(212, s.lengthS)
        assertFalse(s.live)
        assertTrue(s.captions.single().auto)
    }

    @Test
    fun commentsFromPayloads() {
        val v = parseJson(
            """{"onResponseReceivedEndpoints":[{"reloadContinuationItemsCommand":{"continuationItems":[
              {"commentThreadRenderer":{"renderingPriority":"RENDERING_PRIORITY_PINNED_COMMENT","commentViewModel":{"commentViewModel":{"commentKey":"K1"}},"replies":{"commentRepliesRenderer":{"contents":[{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"REPLIES"}}}}]}}}},
              {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"MORE"}}}}]}}],
             "frameworkUpdates":{"entityBatchUpdate":{"mutations":[{"entityKey":"K1","payload":{"commentEntityPayload":{"properties":{"commentId":"c1","content":{"content":"Nice"},"publishedTime":"1 day ago"},"author":{"displayName":"@me","isCreator":true},"toolbar":{"likeCountNotliked":" 12 ","replyCount":"3","heartActiveTooltip":"♥ by creator"}}}}]}}}""",
        )
        val p = Comments.parse(v)
        val c = p.comments.single()
        assertEquals("Nice", c.text)
        assertTrue(c.pinned && c.byCreator && c.hearted)
        assertEquals("12", c.likes)
        assertEquals("REPLIES", c.repliesToken)
        assertEquals("MORE", p.next)
    }

    companion object {
        const val SUBS_FEED = """{"contents":{"twoColumnBrowseResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"richGridRenderer":{"contents":[{"richItemRenderer":{"content":{"lockupViewModel":{"contentId":"dQw4w9WgXcQ","contentType":"LOCKUP_CONTENT_TYPE_VIDEO","metadata":{"lockupMetadataViewModel":{"title":{"content":"A new video"},"metadata":{"contentMetadataViewModel":{"metadataRows":[{"metadataParts":[{"text":{"content":"Chan","commandRuns":[{"onTap":{"innertubeCommand":{"browseEndpoint":{"browseId":"UCaaaaaaaaaaaaaaaaaaaaaa"}}}}]}}]},{"metadataParts":[{"text":{"content":"12K views"}},{"text":{"content":"2 hours ago"}}]}]}}}},"contentImage":{"thumbnailViewModel":{"overlays":[{"thumbnailBottomOverlayViewModel":{"badges":[{"thumbnailBadgeViewModel":{"text":"10:05"}}]}}]}}}}}},{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"NEXT"}}}}]}}}}]}}}"""
        const val TV_HOME = """{"contents":{"tvBrowseRenderer":{"content":{"tvSurfaceContentRenderer":{"content":{"sectionListRenderer":{"contents":[{"shelfRenderer":{"content":{"horizontalListRenderer":{"items":[{"tileRenderer":{"contentType":"TILE_CONTENT_TYPE_VIDEO","onSelectCommand":{"watchEndpoint":{"videoId":"dQw4w9WgXcQ"}},"metadata":{"tileMetadataRenderer":{"title":{"simpleText":"TV tile"},"lines":[{"lineRenderer":{"items":[{"lineItemRenderer":{"text":{"simpleText":"Chan"}}}]}},{"lineRenderer":{"items":[{"lineItemRenderer":{"text":{"simpleText":"1.2M views"}}},{"lineItemRenderer":{"text":{"simpleText":"3 days ago"}}}]}}]}},"header":{"tileHeaderRenderer":{"thumbnailOverlays":[{"thumbnailOverlayTimeStatusRenderer":{"text":{"simpleText":"4:20"}}}]}}}}]}}}}]}}}}}}}"""
    }
}
