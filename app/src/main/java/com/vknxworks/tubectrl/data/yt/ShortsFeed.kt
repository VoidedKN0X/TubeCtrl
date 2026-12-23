package com.vknxworks.tubectrl.data.yt

/** The rules of the Shorts list (the same in TubeCtrl for Linux): what is left out, and when a new one is due. */
object ShortsFeed {
    /** Away from Shorts for this long: a new list. Shorter, and your place is kept. */
    const val AWAY_MS = 30 * 60_000L

    /** Debug builds shorten [AWAY_MS] for tests. */
    @Volatile
    var awayMs = AWAY_MS

    /** A list with fewer new Shorts than this asks for more pages, at most [PAGES] at a time. */
    const val ENOUGH = 3
    const val PAGES = 3

    /** [leftAt]: when Shorts was last on screen (the phone's running time); 0 when it still is. */
    fun stale(leftAt: Long, now: Long): Boolean = leftAt > 0 && now - leftAt >= awayMs

    /**
     * [first] without the Shorts already shown ([seen], longest ago first) or in the list ([have]). When little is
     * left, the next pages are asked too; when that isn't enough, the shown ones come after all, longest ago first:
     * better those than an empty page.
     */
    fun unseen(first: ShortsApi.Sequence, seen: List<String>, have: Set<String> = emptySet(), enough: Int = ENOUGH, more: (String) -> ShortsApi.Sequence): ShortsApi.Sequence {
        val known = seen.toSet()
        val all = LinkedHashSet(first.ids)
        var next = first.next
        var pages = 0
        fun fresh() = all.filter { it !in known && it !in have }
        while (fresh().size < enough && next != null && pages < PAGES) {
            val s = runCatching { more(next) }.getOrNull() ?: break
            all += s.ids
            next = s.next?.takeIf { it != next }
            pages++
        }
        val new = fresh()
        if (new.size >= enough) return first.copy(ids = new, next = next)
        val order = seen.withIndex().associate { (i, id) -> id to i }
        return first.copy(ids = new + all.filter { it in known && it !in have }.sortedBy { order[it] }, next = next)
    }
}
