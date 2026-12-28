package com.vknxworks.tubectrl.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.ext.SponsorBlock
import com.vknxworks.tubectrl.ui.common.Actions
import com.vknxworks.tubectrl.ui.components.CtrlAlertDialog
import com.vknxworks.tubectrl.ui.components.CtrlTextField
import com.vknxworks.tubectrl.ui.components.Group
import com.vknxworks.tubectrl.ui.components.GroupChoice
import com.vknxworks.tubectrl.ui.components.GroupRow
import com.vknxworks.tubectrl.ui.components.GroupSwitch
import com.vknxworks.tubectrl.ui.components.ScreenTopBar

/** SponsorBlock: on or off, what happens with each category, the skip notice, markers, counting and the server. */
@Composable
fun SponsorBlockScreen() {
    val ctx = LocalContext.current
    val c = ctx.container
    val s by c.settings.settings.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf(false) }
    val actionNames = mapOf(
        "auto" to stringResource(R.string.sb_auto),
        "auto_once" to stringResource(R.string.sb_auto_once),
        "manual" to stringResource(R.string.sb_manual),
        "show" to stringResource(R.string.sb_show),
        "off" to stringResource(R.string.sb_disable),
    )
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(stringResource(R.string.sponsorblock))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(top = 4.dp, bottom = 24.dp)) {
            Group(footer = stringResource(R.string.sb_footer)) {
                GroupSwitch(stringResource(R.string.sponsorblock), stringResource(R.string.sb_switch_sub), checked = s.sbEnabled, icon = Icons.Outlined.Shield) { on -> c.settings.set { it.copy(sbEnabled = on) } }
            }
            if (s.sbEnabled) {
                Group(stringResource(R.string.sb_categories)) {
                    for ((key, rgb) in SponsorBlock.CATEGORIES) {
                        val opts = when (key) {
                            "poi_highlight" -> listOf("manual" to stringResource(R.string.sb_manual_highlight), "show" to actionNames.getValue("show"), "off" to actionNames.getValue("off"))
                            "exclusive_access" -> listOf("manual" to stringResource(R.string.sb_say_at_start), "off" to actionNames.getValue("off"))
                            else -> SponsorBlock.ACTIONS.map { it to actionNames.getValue(it) }
                        }
                        val sel = s.sbAction(key)
                        val name = c.player.categoryName(key)
                        Box {
                            GroupChoice(name, opts, sel) { v -> c.settings.set { it.copy(sbActions = it.sbActions + (key to v)) } }
                            Box(Modifier.padding(start = 6.dp, top = 26.dp).size(6.dp, 6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF000000.toInt() or rgb)))
                        }
                    }
                }
                Group(stringResource(R.string.sb_behaviour)) {
                    GroupSwitch(stringResource(R.string.sb_notice), stringResource(R.string.sb_notice_sub), checked = s.sbNotice) { on -> c.settings.set { it.copy(sbNotice = on) } }
                    GroupSwitch(stringResource(R.string.sb_markers), stringResource(R.string.sb_markers_sub), checked = s.sbMarkers) { on -> c.settings.set { it.copy(sbMarkers = on) } }
                    GroupChoice(stringResource(R.string.sb_min_length), listOf(0, 1000, 2000, 3000, 5000, 10000).map { it to if (it == 0) ctx.getString(R.string.sb_any_length) else ctx.getString(R.string.n_s, it / 1000) }, s.sbMinMs) { v -> c.settings.set { it.copy(sbMinMs = v) } }
                    GroupSwitch(stringResource(R.string.sb_count_skips), stringResource(R.string.sb_count_skips_sub), checked = s.sbCountSkips) { on -> c.settings.set { it.copy(sbCountSkips = on) } }
                    GroupRow(stringResource(R.string.sb_server), s.sbServer.ifEmpty { "sponsor.ajay.app" }, icon = Icons.Outlined.Dns, showChevron = true, onClick = { editing = true })
                    GroupRow(stringResource(R.string.sb_reset), icon = Icons.Outlined.Restore, onClick = {
                        c.settings.set { it.copy(sbActions = emptyMap(), sbMinMs = 0, sbNotice = true, sbMarkers = true) }
                    })
                }
            }
        }
    }
    if (editing) {
        var value by remember { mutableStateOf(s.sbServer) }
        CtrlAlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(stringResource(R.string.sb_server_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.sb_server_body))
                    CtrlTextField(value, { value = it.trim() }, singleLine = true, placeholder = { Text("https://sponsor.ajay.app") }, modifier = Modifier.padding(top = 12.dp))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (value.isNotEmpty() && !value.startsWith("https://")) {
                        Actions.toast(ctx, R.string.use_https)
                    } else {
                        c.settings.set { it.copy(sbServer = value) }
                        editing = false
                        Actions.toast(ctx, R.string.saved)
                    }
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
