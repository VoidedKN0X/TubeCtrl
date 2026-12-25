package com.vknxworks.tubectrl.ui.common

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.ui.lock.AppLock

object Actions {
    fun toast(ctx: Context, text: String) = Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show()
    fun toast(ctx: Context, id: Int) = Toast.makeText(ctx, id, Toast.LENGTH_SHORT).show()

    /** Shown longer, for a message that has to be read. */
    fun toastLong(ctx: Context, id: Int) = Toast.makeText(ctx, id, Toast.LENGTH_LONG).show()

    /** Android's share sheet with a link (Linux copies it: Phosh has no share sheet). */
    fun share(ctx: Context, title: String, url: String) {
        AppLock.expectReturn()
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url).putExtra(Intent.EXTRA_SUBJECT, title)
        ctx.startActivity(Intent.createChooser(send, ctx.getString(R.string.share)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Opens [url] in the browser (or another app for it), never in TubeCtrl itself. */
    fun openUrl(ctx: Context, url: String) {
        try {
            AppLock.expectReturn()
            val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            // youtube.com links would come straight back to TubeCtrl: offer the other apps.
            if (url.contains("youtube.com") || url.contains("youtu.be")) {
                ctx.startActivity(Intent.createChooser(i, null).putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(android.content.ComponentName(ctx, com.vknxworks.tubectrl.MainActivity::class.java))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } else {
                ctx.startActivity(i)
            }
        } catch (_: ActivityNotFoundException) {
        }
    }
}
