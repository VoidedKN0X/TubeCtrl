package com.vknxworks.tubectrl.data.yt

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

/** Like and dislike: what shows, what is sent, and what an answer that comes late may change. */
class RatingsTest {
    private val sent = mutableListOf<String>()
    private val answers = ArrayDeque<CompletableDeferred<Unit>>()
    private val said = mutableListOf<String>()
    private var time = 0L
    private lateinit var r: Ratings

    private fun run(test: suspend CoroutineScope.() -> Unit) = runBlocking {
        r = Ratings(this, clock = { time }) { id, rating ->
            sent += "$id $rating"
            CompletableDeferred<Unit>().also(answers::add).await()
        }
        test()
        coroutineContext.cancelChildren()
    }

    private fun tap(id: String, rating: String) = r.tap(id, rating, r.shown.value[id] ?: "none") { said += it.message.orEmpty() }
    private suspend fun answer(e: Exception? = null) {
        settle()
        answers.removeFirst().let { if (e == null) it.complete(Unit) else it.completeExceptionally(e) }
        settle()
    }
    private suspend fun settle() = repeat(5) { yield() }

    @Test
    fun likedTakenBackAndChanged() = run {
        tap("a", "like"); assertEquals("like", r.shown.value["a"]); answer()
        tap("a", "dislike"); assertEquals("dislike", r.shown.value["a"]); answer()
        tap("a", "dislike"); assertEquals("none", r.shown.value["a"]); answer()
        assertEquals(listOf("a like", "a dislike", "a none"), sent)
        assertEquals(emptyList<String>(), said)
    }

    @Test
    fun refusedGoesBackToWhatYouTubeHas() = run {
        r.said("a", "dislike")
        tap("a", "like"); answer(IOException("refused"))
        assertEquals("dislike", r.shown.value["a"])
        assertEquals(listOf("refused"), said)
    }

    @Test
    fun oneRequestAtATimeAndTheLastTapCounts() = run {
        tap("a", "like"); settle()
        tap("a", "dislike"); tap("a", "like"); tap("a", "dislike"); settle()
        assertEquals(listOf("a like"), sent)
        answer(); assertEquals(listOf("a like", "a dislike"), sent)
        answer(); assertEquals("dislike", r.shown.value["a"]); assertEquals(0, answers.size)
        // Tapped twice in a row: like and taken back.
        tap("b", "like"); settle(); tap("b", "like"); answer(IOException("cut")); answer()
        assertEquals(listOf("b like", "b none"), sent.drop(2))
        assertEquals("none", r.shown.value["b"]); assertEquals(emptyList<String>(), said)
    }

    @Test
    fun aLateAnswerChangesOnlyItsOwnVideo() = run {
        tap("a", "like"); settle(); tap("b", "dislike"); settle()
        answer(IOException("refused"))
        assertEquals("none", r.shown.value["a"]); assertEquals("dislike", r.shown.value["b"])
    }

    @Test
    fun whatYouTubeSaysAfterwards() = run {
        r.said("a", "like"); assertEquals("like", r.shown.value["a"])
        tap("a", "like"); r.said("a", "like"); assertEquals("none", r.shown.value["a"])
        answer(); r.said("a", "like"); assertEquals("none", r.shown.value["a"])
        time += 61_000; r.said("a", "like"); assertEquals("like", r.shown.value["a"])
    }

    @Test
    fun anotherAccount() = run {
        tap("a", "like"); settle(); tap("a", "dislike"); r.clear(); settle()
        answers.removeFirst().complete(Unit); settle()
        assertNull(r.shown.value["a"]); assertEquals(listOf("a like"), sent)
    }
}
