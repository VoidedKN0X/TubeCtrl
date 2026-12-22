package com.vknxworks.tubectrl.data.yt

/**
 * The rest of Home under its sections, page by page, for as long as there is something to give.
 *
 * Signed in, that is YouTube's own Home feed: its "more" token is followed until YouTube gives none. Without an
 * account YouTube has no Home feed at all, so what comes is what the app can honestly offer, in this order: more
 * videos like the last ones you watched (each video's related list, to its end), the rest of your subscriptions'
 * newest videos, and the rest of Explore. That is a finite list, and Home says so where it ends.
 *
 * Tokens are this class's own ("yt", "rel", "subs", "ex" and where it was), so the list code treats every source alike.
 */
class HomeMore(
    /** Videos already on the page (the sections above): never repeated. */
    private val shown: Set<String>,
    /** The last videos you watched, newest first ([firstRelatedToken] belongs to the first). Empty: no "more like" part. */
    private val recent: List<String>,
    private val firstRelatedToken: String?,
    private val subs: List<Video>,
    private val explore: List<Video>,
    /** A video's related videos and the token for more of them. */
    private val related: (String) -> Pair<List<Video>, String?>,
    private val moreRelated: (String) -> Page,
    /** More of the account's Home feed. */
    private val account: (String) -> Page,
) {
    /** Where to start: YouTube's token for the account's feed when there is one, else the app's own sources. */
    fun start(accountToken: String?): String? = when {
        accountToken != null -> "yt$SEP$accountToken"
        recent.isEmpty() -> local("subs", 0)
        firstRelatedToken != null -> "rel${SEP}0$SEP$firstRelatedToken"
        else -> afterRelated(0)
    }

    private fun afterRelated(i: Int): String? = if (i + 1 < recent.size) "rel$SEP${i + 1}$SEP" else local("subs", 0)

    private fun local(kind: String, offset: Int): String? = when (kind) {
        "subs" -> if (offset < subs.size) "subs$SEP$offset" else local("ex", 0)
        else -> if (offset < explore.size) "ex$SEP$offset" else null
    }

    private fun fresh(videos: List<Video>): List<Item> = videos.filter { it.id !in shown }.map { Item.V(it) }

    fun page(token: String): Page {
        val parts = token.split(SEP, limit = 3)
        return when (parts[0]) {
            "yt" -> {
                val p = account(token.substringAfter(SEP))
                Page(p.items.filter { it.id !in shown }, p.continuation?.let { "yt$SEP$it" })
            }
            "rel" -> {
                val i = parts[1].toInt()
                val cont = parts.getOrElse(2) { "" }
                val (videos, next) = if (cont.isEmpty()) related(recent[i]) else moreRelated(cont).let { it.videos() to it.continuation }
                Page(fresh(videos.filter { !it.short }), next?.takeIf { it != cont }?.let { "rel$SEP$i$SEP$it" } ?: afterRelated(i))
            }
            else -> {
                val offset = parts[1].toInt()
                val list = if (parts[0] == "subs") subs else explore
                val end = minOf(list.size, offset + CHUNK)
                Page(fresh(list.subList(offset.coerceAtMost(end), end)), local(parts[0], end))
            }
        }
    }

    companion object {
        private const val SEP = "\n"
        const val CHUNK = 30
    }
}
