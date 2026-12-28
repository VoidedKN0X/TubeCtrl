package com.vknxworks.tubectrl.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.tubectrl.BuildConfig
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.ui.common.NetImage
import com.vknxworks.tubectrl.ui.components.ConfirmDialog
import com.vknxworks.tubectrl.ui.components.CtrlAlertDialog
import com.vknxworks.tubectrl.ui.components.CtrlButton
import com.vknxworks.tubectrl.ui.components.CtrlSquareButton
import com.vknxworks.tubectrl.ui.components.Group
import com.vknxworks.tubectrl.ui.components.GroupRow
import com.vknxworks.tubectrl.ui.components.SectionLabel
import com.vknxworks.tubectrl.ui.components.StatTile
import com.vknxworks.tubectrl.ui.lock.AppLock
import com.vknxworks.tubectrl.ui.nav.HistoryRoute
import com.vknxworks.tubectrl.ui.nav.LocalNavigator
import com.vknxworks.tubectrl.ui.nav.ManageSubsRoute
import com.vknxworks.tubectrl.ui.nav.SettingsRoute
import com.vknxworks.tubectrl.ui.nav.SignInRoute
import com.vknxworks.tubectrl.ui.nav.SponsorBlockRoute
import com.vknxworks.tubectrl.ui.nav.WatchLaterRoute
import com.vknxworks.tubectrl.ui.theme.CtrlColors
import com.vknxworks.tubectrl.ui.theme.CtrlType
import com.vknxworks.tubectrl.ui.theme.Gutter
import com.vknxworks.tubectrl.ui.theme.rememberEgg
import com.vknxworks.tubectrl.ui.theme.secretTaps
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SPONSOR_URL = "https://github.com/sponsors/VoidedKN0X"
private const val REPO_URL = "https://github.com/VoidedKN0X/TubeCtrl"
private const val ISSUES_URL = "https://github.com/VoidedKN0X/TubeCtrl/issues"
private const val LICENCE_URL = "https://www.gnu.org/licenses/gpl-3.0.html"

/**
 * You: there's no account needed, so this is about you on this phone: your (optional) YouTube account, what
 * SponsorBlock saved you, your lists, Settings and About.
 */
@Composable
fun YouScreen() {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val lib by c.library.library.collectAsStateWithLifecycle()
    val account by c.account.account.collectAsStateWithLifecycle()
    val accountLost by c.account.unreadable.collectAsStateWithLifecycle()
    val libraryLost by c.library.unreadable.collectAsStateWithLifecycle()
    val accountLeft by c.account.earlier.collectAsStateWithLifecycle()
    var signingOut by remember { mutableStateOf(false) }
    var earlier by remember { mutableStateOf(false) }
    var notices by remember { mutableStateOf(false) }
    if (notices) {
        // The notices of what is built in: the solver's own header (it names its parts and their licences) and its licence.
        val text = remember {
            runCatching {
                fun asset(n: String) = context.assets.open("solver/$n").use { it.readBytes().toString(Charsets.UTF_8) }
                val header = asset("yt.solver.lib.min.js").substringBefore("*/").lines().joinToString("\n") { it.removePrefix("/*!").removePrefix(" * ").removePrefix(" *") }.trim()
                "yt-dlp/ejs 0.9.0\n\n" + asset("LICENSE.txt").trim() + "\n\n" + header
            }.getOrDefault("")
        }
        com.vknxworks.tubectrl.ui.components.CtrlAlertDialog(
            onDismissRequest = { notices = false },
            title = { Text(stringResource(R.string.open_source)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.open_source_intro), style = MaterialTheme.typography.bodyMedium)
                    Text(text, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = Modifier.padding(top = 12.dp))
                }
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { notices = false }) { Text(stringResource(R.string.close)) } },
        )
    }
    val egg = rememberEgg()

    fun open(url: String) {
        try {
            AppLock.expectReturn()
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Gutter, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            CtrlSquareButton(Icons.Outlined.Close, stringResource(R.string.back), onClick = nav::back)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { SectionLabel(stringResource(R.string.label_profile)) }
            Spacer(Modifier.size(44.dp))
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
            Group(stringResource(R.string.youtube_account)) {
                val a = account
                if (a != null) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        NetImage(listOfNotNull(a.avatar), Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)))
                        Column(Modifier.padding(start = 14.dp)) {
                            Text(a.name.ifEmpty { stringResource(R.string.signed_in) }, style = MaterialTheme.typography.bodyLarge)
                            val how = stringResource(if (a.kind == "oauth") R.string.signed_in_code else R.string.signed_in_google)
                            Text(if (a.handle.isEmpty()) how else "${a.handle} · $how", style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
                        }
                    }
                    GroupRow(stringResource(R.string.sign_out), icon = Icons.Outlined.Logout, onClick = { signingOut = true })
                } else {
                    GroupRow(stringResource(R.string.sign_in_google), stringResource(if (accountLost) R.string.sign_in_unreadable else R.string.sign_in_google_sub), icon = Icons.Outlined.AccountCircle, showChevron = true, onClick = { nav.navigate(SignInRoute) })
                    if (accountLeft) GroupRow(stringResource(R.string.earlier_title), stringResource(R.string.earlier_sub), icon = Icons.Outlined.History, onClick = { earlier = true })
                }
            }
            if (libraryLost) Text(stringResource(R.string.library_unreadable), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = Modifier.padding(horizontal = Gutter, vertical = 6.dp))
            // The hero: how much SponsorBlock saved you.
            Column(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 10.dp).secretTaps { egg.fire(context.getString(R.string.sb_milestone, lib.stats.sbSkips)) }) {
                Text(stringResource(R.string.sb_saved_you), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted)
                val m = lib.stats.sbSavedMs / 60_000
                Text(if (m >= 120) stringResource(R.string.n_h, m / 60) else stringResource(R.string.n_min, m), style = MaterialTheme.typography.displaySmall, color = CtrlColors.Text)
                Text(stringResource(if (lib.stats.sbSkips == 1L) R.string.n_segment_skipped else R.string.n_segments_skipped, lib.stats.sbSkips), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 6.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(stringResource(R.string.videos_watched), lib.history.size.toString(), Modifier.weight(1f).fillMaxHeight())
                StatTile(stringResource(R.string.subscriptions), lib.subscriptions.size.toString(), Modifier.weight(1f).fillMaxHeight())
                StatTile(stringResource(R.string.playlists), lib.playlists.size.toString(), Modifier.weight(1f).fillMaxHeight())
            }
            Group(stringResource(R.string.your_stuff), footer = stringResource(R.string.your_stuff_footer)) {
                GroupRow(stringResource(R.string.history), icon = Icons.Outlined.History, showChevron = true, onClick = { nav.navigate(HistoryRoute) })
                GroupRow(stringResource(R.string.watch_later), stringResource(if (lib.watchLater.size == 1) R.string.n_video else R.string.n_videos, lib.watchLater.size), icon = Icons.Outlined.WatchLater, showChevron = true, onClick = { nav.navigate(WatchLaterRoute) })
                GroupRow(stringResource(R.string.subscriptions), icon = Icons.Outlined.Subscriptions, showChevron = true, onClick = { nav.navigate(ManageSubsRoute) })
            }
            Group(stringResource(R.string.label_app)) {
                GroupRow(stringResource(R.string.settings), stringResource(R.string.settings_subtitle), icon = Icons.Outlined.Tune, showChevron = true, onClick = { nav.navigate(SettingsRoute) })
                GroupRow(stringResource(R.string.sponsorblock), stringResource(R.string.sb_switch_sub), icon = Icons.Outlined.Shield, showChevron = true, onClick = { nav.navigate(SponsorBlockRoute) })
            }
            Group(stringResource(R.string.group_about)) {
                GroupRow(stringResource(R.string.bugs_title), stringResource(R.string.bugs_subtitle), icon = Icons.Outlined.BugReport, showChevron = true, onClick = { open(ISSUES_URL) })
                GroupRow(stringResource(R.string.source_title), stringResource(R.string.source_subtitle), icon = Icons.Outlined.Code, showChevron = true, onClick = { open(REPO_URL) })
                GroupRow(stringResource(R.string.licence_title), stringResource(R.string.licence_subtitle), icon = Icons.Outlined.Gavel, value = "GPL-3.0", onClick = { open(LICENCE_URL) })
                GroupRow(stringResource(R.string.open_source), stringResource(R.string.open_source_sub), icon = Icons.Outlined.Code, showChevron = true, onClick = { notices = true })
                GroupRow(stringResource(R.string.not_affiliated), stringResource(R.string.not_affiliated_sub), icon = Icons.Outlined.Info)
            }
            Column(Modifier.fillMaxWidth().padding(start = Gutter, end = Gutter, top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CtrlButton(stringResource(R.string.support_title), onClick = { open(SPONSOR_URL) }, icon = Icons.Outlined.FavoriteBorder, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.support_sub), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, textAlign = TextAlign.Center)
                Text(stringResource(R.string.label_footer_badges).uppercase(), style = CtrlType.Label.copy(letterSpacing = 0.12.em), color = CtrlColors.Muted, textAlign = TextAlign.Center)
                Text(stringResource(R.string.about_footer, BuildConfig.VERSION_NAME), style = CtrlType.Data, color = CtrlColors.Muted, textAlign = TextAlign.Center)
            }
        }
    }
    if (earlier && accountLeft) {
        fun then(what: suspend () -> Int) {
            earlier = false
            c.appScope.launch(Dispatchers.Main) { Toast.makeText(context, what(), Toast.LENGTH_LONG).show() }
        }
        CtrlAlertDialog(
            onDismissRequest = { earlier = false },
            title = { Text(stringResource(R.string.earlier_title), style = MaterialTheme.typography.titleLarge) },
            text = { Text(stringResource(R.string.earlier_body), Modifier.verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = { then { if (c.account.useEarlier()) R.string.signed_in else R.string.earlier_shut } }) { Text(stringResource(R.string.earlier_use), color = CtrlColors.Text) }
            },
            dismissButton = {
                TextButton(onClick = { earlier = false }) { Text(stringResource(R.string.cancel), color = CtrlColors.Text) }
                TextButton(onClick = { then { if (c.account.deleteEarlier()) R.string.earlier_deleted else R.string.earlier_not_deleted } }) { Text(stringResource(R.string.delete), color = CtrlColors.Error) }
            },
            guard = true,
        )
    }
    if (signingOut) ConfirmDialog(stringResource(R.string.sign_out_title), stringResource(R.string.sign_out_body), stringResource(R.string.sign_out), onDismiss = { signingOut = false }) {
        signingOut = false
        c.appScope.launch(Dispatchers.Main) {
            val say = if (!c.account.signOut()) R.string.sign_out_not_deleted else R.string.sign_out_aside_left.takeIf { withContext(Dispatchers.IO) { c.account.asideLeft } }
            say?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
        }
    }
}
