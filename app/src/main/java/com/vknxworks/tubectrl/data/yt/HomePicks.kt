package com.vknxworks.tubectrl.data.yt

/**
 * What Home's sections put first after a pull. Without an account YouTube often answers with the same lists; then
 * the videos the page already put first go to the back, so a pull does give another selection. In memory only.
 */
class HomePicks {
    private val times = HashMap<String, Int>()

    fun shown(videos: List<Video>) {
        for (v in videos) times[v.id] = (times[v.id] ?: 0) + 1
    }

    /** [again]: the page was pulled down. Least shown first, else in YouTube's order. */
    fun order(videos: List<Video>, again: Boolean): List<Video> = if (again) videos.sortedBy { times[it.id] ?: 0 } else videos

    fun items(items: List<Item>, again: Boolean): List<Item> = if (again) items.sortedBy { if (it is Item.V) times[it.video.id] ?: 0 else 0 } else items
}
