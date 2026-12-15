package com.vknxworks.tubectrl.data.library

import com.vknxworks.tubectrl.data.yt.Video
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryTest {
    @Test
    fun takeoutCsv() {
        val l = Import.parse("subscriptions.csv", "Channel Id,Channel Url,Channel Title\nUCXuqSBlHAE6Xw-yeJA0Tunw,http://www.youtube.com/channel/UCXuqSBlHAE6Xw-yeJA0Tunw,\"Tech, Tips\"\n")
        assertEquals(1, l.subscriptions.size)
        assertEquals("Tech, Tips", l.subscriptions[0].name)
    }

    @Test
    fun newPipeJson() {
        val l = Import.parse("subs.json", """{"app_version":"0.27","subscriptions":[{"service_id":0,"url":"https://www.youtube.com/channel/UCXuqSBlHAE6Xw-yeJA0Tunw","name":"A"}]}""")
        assertEquals("UCXuqSBlHAE6Xw-yeJA0Tunw", l.subscriptions[0].id)
    }

    @Test
    fun takeoutHistory() {
        val l = Import.parse("watch-history.json", """[{"header":"YouTube","title":"Watched A video","titleUrl":"https://www.youtube.com/watch?v=dQw4w9WgXcQ","subtitles":[{"name":"Chan","url":"https://www.youtube.com/channel/UCXuqSBlHAE6Xw-yeJA0Tunw"}],"time":"2024-01-02T03:04:05.000Z"}]""")
        assertEquals("A video", l.history[0].video.title)
        assertEquals("UCXuqSBlHAE6Xw-yeJA0Tunw", l.history[0].video.channelId)
        assertEquals(1704164645L, l.history[0].watchedAt)
    }

    @Test
    fun playlistCsv() {
        val l = Import.parse("Music-videos.csv", "Video ID,Playlist Video Creation Timestamp\ndQw4w9WgXcQ,2024-01-01T00:00:00+00:00\n")
        assertEquals("Music", l.playlists[0].name)
        assertEquals(1, l.playlists[0].videos.size)
    }

    @Test
    fun freeTube() {
        val l = Import.parse("profiles.db", """{"name":"All","subscriptions":[{"id":"UCXuqSBlHAE6Xw-yeJA0Tunw","name":"A","thumbnail":"https://x"}]}""" + "\n")
        assertEquals("A", l.subscriptions.single().name)
    }

    @Test
    fun freeTubeLines() {
        val l = Import.parse("subscriptions.db", "{\"name\":\"All\",\"subscriptions\":[{\"id\":\"UCXuqSBlHAE6Xw-yeJA0Tunw\",\"name\":\"A\"}]}\n{\"name\":\"Other\",\"subscriptions\":[{\"id\":\"UCaaaaaaaaaaaaaaaaaaaaaa\",\"name\":\"B\"}]}\n")
        assertEquals(listOf("A", "B"), l.subscriptions.map { it.name })
    }

    @Test(expected = Import.NothingException::class)
    fun nothing() {
        Import.parse("x.txt", "hello")
    }

    /** A library file as TubeCtrl for Linux writes it (serde: positions as [pos, dur]). */
    @Test
    fun linuxLibraryFileRoundTrips() {
        val linux = """{"tubectrl_library":1,"subscriptions":[{"id":"UCaaaaaaaaaaaaaaaaaaaaaa","name":"Chan","avatar":null,"added_at":1700000000,"notify":true}],
            "history":[{"video":{"id":"dQw4w9WgXcQ","title":"T","channel":"Chan","channel_id":"UCa","duration_s":212,"views":5,"published":"","published_at":null,"live":false,"upcoming":false,"short":false,"channel_avatar":null,"thumbnail":null},"watched_at":1700000100}],
            "positions":{"dQw4w9WgXcQ":[30000,212000]},"playlists":[],"watch_later":[],"saved_playlists":[],"searches":["cats"],"stats":{"sb_skips":3,"sb_saved_ms":45000}}"""
        val l = Import.parse("tubectrl-library.json", linux)
        assertTrue(l.subscriptions[0].notify)
        assertEquals(30_000L, l.resumePosition("dQw4w9WgXcQ"))
        assertEquals(3L, l.stats.sbSkips)
        val json = Json { encodeDefaults = false }
        val back = json.encodeToString(Library.serializer(), l)
        assertTrue(back.contains("\"positions\":{\"dQw4w9WgXcQ\":[30000,212000]}"))
        assertTrue(back.contains("\"channel_id\":\"UCa\""))
    }

    @Test
    fun historyPositionsAndPlaylists() {
        var l = Library()
        val v = Video(id = "aaaaaaaaaaa", title = "A")
        l = l.watched(v, 10).watched(Video(id = "bbbbbbbbbbb"), 11).watched(v, 12)
        assertEquals(listOf("aaaaaaaaaaa", "bbbbbbbbbbb"), l.history.map { it.video.id })
        l = l.savePosition("aaaaaaaaaaa", 3_000, 100_000)
        assertNull(l.resumePosition("aaaaaaaaaaa"))
        l = l.savePosition("aaaaaaaaaaa", 95_000, 100_000)
        assertEquals(listOf(100_000L, 100_000L), l.positions["aaaaaaaaaaa"])
        assertEquals(1f, l.progress("aaaaaaaaaaa"))
        l = l.newPlaylist("p1", " Mine ", 1).addToPlaylist("p1", v).addToPlaylist("p1", Video(id = "bbbbbbbbbbb")).addToPlaylist("p1", v)
        assertEquals("Mine", l.playlists[0].name)
        assertEquals(2, l.playlists[0].videos.size)
        l = l.moveInPlaylist("p1", "bbbbbbbbbbb", -1)
        assertEquals("bbbbbbbbbbb", l.playlists[0].videos[0].id)
        assertTrue(l.toggleWatchLater(v).inWatchLater(v.id))
        assertFalse(l.toggleWatchLater(v).toggleWatchLater(v).inWatchLater(v.id))
        l = l.addSearch("Cats").addSearch("dogs").addSearch("cats")
        assertEquals(listOf("cats", "dogs"), l.searches)
        val (merged, counts) = Library().subscribe("UCx", "X", null, 1).merge(l.subscribe("UCx", "X", null, 1).subscribe("UCy", "Y", null, 1), replace = false)
        assertEquals(2, merged.subscriptions.size)
        assertEquals(1, counts.subscriptions)
    }
}
