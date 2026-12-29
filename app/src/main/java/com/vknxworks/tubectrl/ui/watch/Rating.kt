package com.vknxworks.tubectrl.ui.watch

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.yt.Ratings
import com.vknxworks.tubectrl.player.PlayerState
import com.vknxworks.tubectrl.ui.common.Actions
import com.vknxworks.tubectrl.ui.common.Fmt
import com.vknxworks.tubectrl.ui.common.humanize

/** What the like and dislike buttons show ([likes] and [dislikes] with your own rating in them, null: not known) and do. */
class Rating(val mine: String, val likes: String?, val dislikes: String?, val tap: (String) -> Unit) {
    val liked get() = mine == Ratings.LIKE
    val disliked get() = mine == Ratings.DISLIKE
}

/** For TalkBack on a button that is on or off (a rating's: yours or not): what it does, its number and its state. */
@Composable
fun Modifier.rated(does: Int, count: String?, on: Boolean, kind: Role = Role.Checkbox): Modifier {
    val words = listOfNotNull(stringResource(does), count).joinToString(", ")
    return semantics {
        contentDescription = words
        role = kind
        toggleableState = ToggleableState(on)
    }
}

/** The rating of the video [st] plays, for the watch page and the Shorts. Signed out, a tap only says that it needs your account. */
@Composable
fun rating(st: PlayerState): Rating {
    val ctx = LocalContext.current
    val c = ctx.container
    val shown by c.ratings.shown.collectAsStateWithLifecycle()
    val account by c.account.account.collectAsStateWithLifecycle()
    val id = st.video?.id ?: ""
    // What YouTube counted already; your tap since then comes on top.
    val before = st.watch?.myRating ?: Ratings.NONE
    val mine = shown[id] ?: before
    fun own(kind: String) = (if (mine == kind) 1 else 0) - (if (before == kind) 1 else 0)
    fun count(n: Long, kind: String) = Fmt.compact(ctx, (n + own(kind)).coerceAtLeast(0))
    val likesText = st.watch?.likesText?.takeIf { it.isNotEmpty() }
    return Rating(
        mine = mine,
        likes = st.votes?.likes?.let { count(it, Ratings.LIKE) } ?: likesText?.let { t -> t.toLongOrNull()?.let { count(it, Ratings.LIKE) } ?: t },
        dislikes = st.votes?.dislikes?.let { count(it, Ratings.DISLIKE) },
        tap = { r ->
            if (account == null) Actions.toastLong(ctx, R.string.sign_in_to_rate)
            else if (id.isNotEmpty()) c.ratings.tap(id, r, mine) { e -> Actions.toast(c.context, humanize(c.context, e)) }
        },
    )
}
