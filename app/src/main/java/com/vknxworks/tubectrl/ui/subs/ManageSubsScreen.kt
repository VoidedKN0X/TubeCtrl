package com.vknxworks.tubectrl.ui.subs

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.yt.Channel
import com.vknxworks.tubectrl.ui.common.ChannelRow
import com.vknxworks.tubectrl.ui.components.ConfirmDialog
import com.vknxworks.tubectrl.ui.components.GroupRow
import com.vknxworks.tubectrl.ui.components.MessageView
import com.vknxworks.tubectrl.ui.components.ScreenTopBar
import com.vknxworks.tubectrl.ui.nav.LocalNavigator
import com.vknxworks.tubectrl.ui.settings.rememberImport
import com.vknxworks.tubectrl.ui.theme.CtrlColors
import com.vknxworks.tubectrl.work.NotifierJob

/** Your subscriptions on this phone: the bell for each (new-video notifications), unsubscribe, and import. */
@Composable
fun ManageSubsScreen() {
    val ctx = LocalContext.current
    val c = ctx.container
    val nav = LocalNavigator.current
    val lib by c.library.library.collectAsStateWithLifecycle()
    var unsub by remember { mutableStateOf<Channel?>(null) }
    val importFile = rememberImport()
    val notifyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { NotifierJob.sync(ctx) }
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(stringResource(R.string.subscriptions))
        LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                GroupRow(stringResource(R.string.import_subs), stringResource(R.string.import_sub), icon = Icons.Outlined.FileDownload, onClick = importFile)
                Text(stringResource(R.string.bell_footer), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            }
            if (lib.subscriptions.isEmpty()) item { MessageView(Icons.Outlined.Subscriptions, stringResource(R.string.no_subs), stringResource(R.string.no_subs_body)) }
            items(lib.subscriptions.sortedBy { it.name.lowercase() }, key = { it.id }) { s ->
                val ch = Channel(id = s.id, name = s.name.ifEmpty { s.id }, avatar = s.avatar)
                ChannelRow(ch, onClick = { nav.channel(s.id) }) {
                    Row {
                        IconButton(onClick = {
                            c.library.update { it.setNotify(s.id, !s.notify) }
                            if (!s.notify && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            else NotifierJob.sync(ctx)
                        }) { Icon(if (s.notify) Icons.Filled.NotificationsActive else Icons.Outlined.NotificationsNone, stringResource(R.string.notify_new_videos)) }
                        IconButton(onClick = { unsub = ch }) { Icon(Icons.Outlined.PersonRemove, stringResource(R.string.unsubscribe)) }
                    }
                }
            }
        }
    }
    unsub?.let { ch ->
        ConfirmDialog(stringResource(R.string.unsubscribe_from, ch.name), "", stringResource(R.string.unsubscribe), onDismiss = { unsub = null }) {
            c.library.update { it.unsubscribe(ch.id) }
            unsub = null
            NotifierJob.sync(ctx)
        }
    }
}
