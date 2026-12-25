package com.vknxworks.tubectrl.ui.common

import android.content.Context
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.data.yt.Text
import com.vknxworks.tubectrl.data.yt.Video
import com.vknxworks.tubectrl.data.yt.YtException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import javax.net.ssl.SSLException

/** Text for videos in your language: view counts, ages, run times, clocks, card lines (TubeCtrl for Linux's fmt.rs). */
object Fmt {
    /** "1:02:03" or "2:03". */
    fun clock(ms: Long): String {
        val total = (ms / 1000).coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    /** 1234 to "1.2K", 1700000 to "1.7M" (with the decimal sign of your language). */
    fun compact(ctx: Context, n: Long): String {
        val (v, unit) = when {
            n >= 1_000_000_000 -> n / 1e9 to ctx.getString(R.string.unit_b)
            n >= 1_000_000 -> n / 1e6 to ctx.getString(R.string.unit_m)
            n >= 1_000 -> n / 1e3 to ctx.getString(R.string.unit_k)
            else -> return n.toString()
        }
        var s = if (v < 10) String.format(Locale.ROOT, "%.1f", v) else String.format(Locale.ROOT, "%.0f", v)
        s = s.removeSuffix(".0")
        if (Locale.getDefault().language != "en") s = s.replace('.', ',')
        return s + unit
    }

    fun views(ctx: Context, n: Long): String = ctx.getString(if (n == 1L) R.string.n_view else R.string.n_views, compact(ctx, n))

    fun watching(ctx: Context, n: Long): String = ctx.getString(R.string.n_watching, compact(ctx, n))

    private fun ago(ctx: Context, n: Int, unit: String): String {
        val one = n == 1
        val id = when (unit) {
            "s" -> if (one) R.string.ago_s1 else R.string.ago_s
            "min" -> if (one) R.string.ago_min1 else R.string.ago_min
            "h" -> if (one) R.string.ago_h1 else R.string.ago_h
            "d" -> if (one) R.string.ago_d1 else R.string.ago_d
            "w" -> if (one) R.string.ago_w1 else R.string.ago_w
            "mo" -> if (one) R.string.ago_mo1 else R.string.ago_mo
            else -> if (one) R.string.ago_y1 else R.string.ago_y
        }
        return ctx.getString(id, n)
    }

    /** How long ago a Unix time was, in the biggest fitting unit. */
    fun agoSince(ctx: Context, at: Long): String {
        val d = (System.currentTimeMillis() / 1000 - at).coerceAtLeast(0)
        for (unit in listOf("y", "mo", "w", "d", "h", "min")) {
            val secs = Text.unitSeconds(unit)
            if (d >= secs) return ago(ctx, (d / secs).toInt(), unit)
        }
        return ctx.getString(R.string.just_now)
    }

    /** When [v] came out, in your language ("3 days ago", "Streamed 2 weeks ago"). */
    fun published(ctx: Context, v: Video): String {
        v.publishedAt?.let { return agoSince(ctx, it) }
        if (v.published.isEmpty()) return ""
        val r = Text.parseRelative(v.published) ?: return v.published
        val a = ago(ctx, r.first, r.second)
        return if (v.published.startsWith("Streamed")) ctx.getString(R.string.streamed_ago, a) else a
    }

    /** The line under a video's title: channel · views · age. */
    fun meta(ctx: Context, v: Video, withChannel: Boolean = true): String {
        val parts = ArrayList<String>()
        if (withChannel && v.channel.isNotEmpty()) parts += v.channel
        if (v.live) {
            parts += v.views?.let { watching(ctx, it) } ?: ctx.getString(R.string.live)
        } else {
            v.views?.let { parts += views(ctx, it) }
            published(ctx, v).takeIf { it.isNotEmpty() }?.let { parts += it }
        }
        if (v.upcoming) parts += ctx.getString(R.string.upcoming)
        return parts.joinToString(" · ")
    }

    /** The badge on a picture: the run time, LIVE or SHORTS. */
    fun badge(ctx: Context, v: Video): String? = when {
        v.live -> ctx.getString(R.string.badge_live)
        v.upcoming -> ctx.getString(R.string.badge_upcoming)
        v.short && v.durationS == null -> ctx.getString(R.string.badge_shorts)
        else -> v.durationS?.takeIf { it > 0 }?.let { clock(it * 1000L) }
    }
}

/** An error as a sentence for the screen. */
fun humanize(ctx: Context, e: Throwable): String {
    var t: Throwable? = e
    while (t != null) {
        when (t) {
            is YtException -> return if (t.botCheck) ctx.getString(R.string.err_bot_check) else t.message?.takeIf { it.isNotEmpty() } ?: ctx.getString(R.string.err_youtube)
            is com.vknxworks.tubectrl.data.yt.UnsureException -> return ctx.getString(R.string.err_unsure)
            is com.vknxworks.tubectrl.data.yt.SentOnException -> return ctx.getString(R.string.err_sent_on, t.host)
            is UnknownHostException, is ConnectException -> return ctx.getString(R.string.err_unreachable)
            is SocketTimeoutException -> return ctx.getString(R.string.err_timeout)
            is SSLException -> return ctx.getString(R.string.err_tls)
            is kotlinx.serialization.SerializationException, is IllegalArgumentException -> return ctx.getString(R.string.err_unexpected)
            is IOException -> return ctx.getString(R.string.err_network)
        }
        t = t.cause
    }
    return e.message?.takeIf { it.isNotEmpty() } ?: ctx.getString(R.string.err_something)
}
