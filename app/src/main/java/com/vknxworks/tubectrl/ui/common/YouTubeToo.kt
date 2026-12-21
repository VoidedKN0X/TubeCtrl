package com.vknxworks.tubectrl.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.ui.components.CtrlAlertDialog
import com.vknxworks.tubectrl.ui.theme.CtrlColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Asks whether something done to the history here should be done in your YouTube account too. Nothing changes on
 * YouTube unless "On YouTube too" is tapped; Cancel does nothing at all.
 */
@Composable
fun YouTubeTooDialog(title: String, body: String, onDismiss: () -> Unit, onlyHere: () -> Unit, alsoYouTube: () -> Unit) {
    CtrlAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = {
            FlowRow(horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = CtrlColors.Text) }
                TextButton(onClick = onlyHere) { Text(stringResource(R.string.only_here), color = CtrlColors.Text) }
                TextButton(onClick = alsoYouTube) { Text(stringResource(R.string.also_on_youtube), color = CtrlColors.Error) }
            }
        },
        guard = true,
    )
}

/** Whether changes to the history here can be offered for YouTube too: signed in, with history sync on. */
fun historySyncOn(c: com.vknxworks.tubectrl.AppContainer): Boolean = c.account.signedIn() && c.settings.settings.value.ytHistorySync

/** Runs [work] (a change in your YouTube account you asked for) and says whether YouTube did it. */
fun onYouTube(ctx: android.content.Context, work: suspend () -> Boolean) {
    val app = ctx.applicationContext
    app.container.appScope.launch {
        val ok = runCatching { work() }.getOrDefault(false)
        withContext(Dispatchers.Main) { Actions.toast(app, if (ok) R.string.yt_did_it else R.string.yt_did_not) }
    }
}
