package com.vknxworks.tubectrl.data.yt

import com.vknxworks.tubectrl.data.ext.Ryd
import com.vknxworks.tubectrl.data.ext.SponsorBlock
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Read-only checks against the real YouTube, SponsorBlock and Return YouTube Dislike with public videos and no
 * account (TubeCtrl for Linux's live tests). Off unless TUBECTRL_LIVE=1: `TUBECTRL_LIVE=1 ./gradlew testDebugUnitTest`.
 */
class LiveTest {
    @Test
    fun playerSearchChannelPlaylistComments() {
        assumeTrue(System.getenv("TUBECTRL_LIVE") == "1")
        val s = PlayerApi.streams("2Dnj9Dw-lX0")
        println("source=${s.source} formats=${s.formats.size} captions=${s.captions.size} title=${s.title}")
        val c = Dash.choose(s, 1080, "h264", false, null)
        println("video=${c.video?.itag}/${c.video?.height} audio=${c.audio?.itag}")
        assertTrue(c.video != null && c.audio != null)
        val (p, _) = Search.search("linus tech tips", Filters())
        println("search: ${p.items.size} items, more=${p.continuation != null}")
        assertTrue(p.items.size > 5)
        println("search page 2: ${Search.more(p.continuation!!).items.size}")
        val ch = ChannelApi.open("@LinusTechTips")
        println("channel: ${ch.channel.name} ${ch.channel.handle} ${ch.channel.subscribers} tabs=${ch.tabs.map { it.first }} videos=${ch.first.items.size}")
        assertTrue(ch.first.items.isNotEmpty())
        val w = Watch.info("2Dnj9Dw-lX0")
        println("watch: '${w.title}' views=${w.views} likes=${w.likesText} chan=${w.channel} chapters=${w.chapters.size} related=${w.related.size} comments=${w.commentsToken != null}")
        assertTrue(w.related.isNotEmpty())
        val cp = Comments.page(w.commentsToken!!)
        println("comments: ${cp.comments.size} sorts=${cp.sortTokens.size}")
        assertTrue(cp.comments.isNotEmpty())
        val pl = PlaylistApi.open("PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI")
        println("playlist: '${pl.title}' ${pl.channel} ${pl.countText} items=${pl.first.items.size}")
        val sh = ShortsApi.seedless()
        println("shorts: ${sh.ids.size} next=${sh.next != null}")
        println("rss: ${Feed.channel("UCXuqSBlHAE6Xw-yeJA0Tunw").size}")
        val segs = SponsorBlock.segments("2Dnj9Dw-lX0")
        println("sponsorblock: ${segs.map { it.category to it.startMs }}")
        println("ryd: ${Ryd.votes("2Dnj9Dw-lX0")}")
        println("suggestions: ${Search.suggestions("linus te")}")
        println("explore music shelves: ${ChannelApi.shelves("UC-9-kyTW8ZkZNDHQJ6FgpwQ").size}")
    }
}
