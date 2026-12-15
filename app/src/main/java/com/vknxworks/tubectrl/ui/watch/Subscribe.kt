package com.vknxworks.tubectrl.ui.watch

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.yt.Me
import com.vknxworks.tubectrl.ui.common.Actions
import com.vknxworks.tubectrl.ui.common.humanize
import com.vknxworks.tubectrl.ui.components.ConfirmDialog
import com.vknxworks.tubectrl.ui.theme.CtrlColors
import com.vknxworks.tubectrl.work.NotifierJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Subscribe: on this phone (your library), or on your YouTube account when you signed in. Subscribed on this phone,
 * the bell next to it announces the channel's new videos.
 */
@Composable
fun SubscribeButton(channelId: String, name: String, avatar: String?, compact: Boolean = false) {
    val ctx = LocalContext.current
    val c = ctx.container
    val lib by c.library.library.collectAsStateWithLifecycle()
    val account by c.account.account.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var remote by remember(channelId, account) { mutableStateOf(if (account != null) Me.isSubscribed(channelId) else null) }
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(channelId, account) {
        if (account != null && remote == null) {
            withContext(Dispatchers.IO) { runCatching { Me.channels() } }
            remote = Me.isSubscribed(channelId)
        }
    }
    val subscribed = if (account != null) remote == true else lib.isSubscribed(channelId)
    val notifyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    fun set(on: Boolean) {
        if (account != null) {
            scope.launch {
                val r = withContext(Dispatchers.IO) { runCatching { Me.subscribe(channelId, on) } }
                r.onSuccess { remote = on }.onFailure { Actions.toast(ctx, humanize(ctx, it)) }
            }
        } else {
            c.library.update { if (on) it.subscribe(channelId, name, avatar, c.library.now) else it.unsubscribe(channelId) }
            NotifierJob.sync(ctx)
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        if (subscribed && account == null) {
            val bell = lib.subscriptions.firstOrNull { it.id == channelId }?.notify == true
            IconButton(onClick = {
                c.library.update { it.setNotify(channelId, !bell) }
                if (!bell && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                c.appScope.launch { kotlinx.coroutines.delay(300); withContext(Dispatchers.Main) { NotifierJob.sync(ctx) } }
            }) {
                Icon(if (bell) Icons.Filled.NotificationsActive else Icons.Outlined.NotificationsNone, stringResource(R.string.notify_new_videos), tint = if (compact) androidx.compose.ui.graphics.Color.White else CtrlColors.Text)
            }
        }
        Button(
            onClick = { if (subscribed) confirm = true else set(true) },
            shape = RoundedCornerShape(50),
            modifier = Modifier.heightIn(min = if (compact) 32.dp else 40.dp),
            contentPadding = ButtonDefaults.ContentPadding.let { androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 4.dp) },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (subscribed) CtrlColors.Raised else CtrlColors.Text,
                contentColor = if (subscribed) CtrlColors.Text else CtrlColors.Background,
            ),
        ) { Text(stringResource(if (subscribed) R.string.subscribed else R.string.subscribe), modifier = Modifier.padding(0.dp)) }
    }
    if (confirm) ConfirmDialog(
        stringResource(R.string.unsubscribe_from, name),
        "",
        stringResource(R.string.unsubscribe),
        onDismiss = { confirm = false },
        onConfirm = {
            confirm = false
            set(false)
        },
    )
}
