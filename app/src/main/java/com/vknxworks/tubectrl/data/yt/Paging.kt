package com.vknxworks.tubectrl.data.yt

/**
 * How every endless list in TubeCtrl gets its next page. A list goes on for as long as YouTube hands out a token
 * for more, and only then ends:
 *  - items already in the list are left out (by ID), so a page of repeats adds nothing but doesn't end the list;
 *  - a page with nothing to show (only repeats, only Shorts while they're hidden, an empty shelf) but with a token
 *    is followed at once by the next one, [MAX_EMPTY] pages at most; after that the list waits for "Load more";
 *  - a token YouTube already gave (a loop) ends the list;
 *  - a failure keeps the token, so "Try again" continues where the list stopped.
 */
object Paging {
    /** So many pages in a row with nothing to show are fetched without asking. */
    const val MAX_EMPTY = 3

    enum class Status {
        /** There is more: ask again with [More.next] when the list nears its end. */
        MORE,

        /** YouTube gave no token: the real end. */
        END,

        /** Several pages in a row had nothing to show: go on only when asked ("Load more"). */
        PAUSED,

        /** The request failed: [More.next] is the token to try again. */
        ERROR,
    }

    class More(val items: List<Item>, val next: String?, val status: Status, val error: Throwable? = null)

    /**
     * Fetches from [token] on until something to show arrived. [seen] holds the IDs already in the list and
     * [tokens] the tokens already used (both are added to). [usable]: whether an item will show in this list.
     * [active]: false once the list is no longer on screen (nothing more is fetched then).
     */
    fun more(
        token: String,
        seen: MutableSet<String>,
        tokens: MutableSet<String>,
        usable: (Item) -> Boolean = { true },
        active: () -> Boolean = { true },
        fetch: (String) -> Page,
    ): More {
        val out = ArrayList<Item>()
        var t = token
        var empty = 0
        tokens.add(t)
        while (true) {
            val page = try {
                fetch(t)
            } catch (e: Exception) {
                return More(out, t, Status.ERROR, e)
            }
            val fresh = page.items.filter { it.id.isNotEmpty() && seen.add(it.id) }
            out += fresh
            val next = page.continuation?.takeIf { it.isNotEmpty() && tokens.add(it) } ?: return More(out, null, Status.END)
            if (fresh.any(usable)) return More(out, next, Status.MORE)
            empty++
            if (empty >= MAX_EMPTY || !active()) return More(out, next, Status.PAUSED)
            t = next
        }
    }
}
