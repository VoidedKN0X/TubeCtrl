package com.vknxworks.tubectrl.ui.settings

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.vknxworks.tubectrl.BuildConfig
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.library.Import
import com.vknxworks.tubectrl.data.library.Library
import com.vknxworks.tubectrl.data.settings.BackupFormatException
import com.vknxworks.tubectrl.data.settings.ChosenFile
import com.vknxworks.tubectrl.data.settings.SettingsBackups
import com.vknxworks.tubectrl.data.yt.ChannelApi
import com.vknxworks.tubectrl.ui.common.Actions
import com.vknxworks.tubectrl.ui.components.CtrlAlertDialog
import com.vknxworks.tubectrl.ui.components.Group
import com.vknxworks.tubectrl.ui.components.GroupRow
import com.vknxworks.tubectrl.ui.lock.AppLock
import com.vknxworks.tubectrl.ui.theme.CtrlColors
import com.vknxworks.tubectrl.ui.theme.PulseAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.OffsetDateTime

private const val LIBRARY_MAX_BYTES = 64 * 1024 * 1024

private fun readFile(context: Context, uri: Uri, max: Int): String? =
    context.contentResolver.openInputStream(uri)?.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > max) return@use null
        }
        out.toString(Charsets.UTF_8.name())
    }

private fun fileName(context: Context, uri: Uri): String = runCatching {
    context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
}.getOrNull() ?: uri.lastPathSegment ?: ""

private const val FILES_READ_MS = 15_000L

/** Writes [text] to a file you picked; says whether it worked. There is nothing to write (null): [refused] says why. */
@Composable
private fun rememberSave(done: () -> Int, refused: () -> Unit, text: () -> String?): (String) -> Unit {
    val ctx = LocalContext.current
    val c = ctx.container
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        c.appScope.launch {
            // Android may have ended TubeCtrl behind its file page: then both are still being read.
            // "loaded" also comes when they can't be read; the limit is for a phone whose secure storage never answers.
            val answered = withTimeoutOrNull(FILES_READ_MS) {
                c.settings.loaded.first { it }
                c.library.loaded.first { it }
            } != null
            val body = text()
            if (body == null) {
                withContext(Dispatchers.Main) { if (answered) refused() else Actions.toastLong(ctx, R.string.backup_save_failed) }
                return@launch withContext(Dispatchers.IO) { ChosenFile.deleteIfEmpty(ctx.contentResolver, uri) }
            }
            val said = withContext(Dispatchers.IO) { done() }
            val ok = runCatching { withContext(Dispatchers.IO) { ChosenFile.write(ctx.contentResolver, uri) { it.write(body.toByteArray()) } } }.isSuccess
            withContext(Dispatchers.Main) { Actions.toastLong(ctx, if (ok) said else R.string.backup_save_failed) }
        }
    }
    // Asked before the file is picked, and again after it.
    return { name -> if (text() == null) refused() else { AppLock.expectReturn(); launcher.launch(name) } }
}

/**
 * Import subscriptions, history and playlists from YouTube Takeout, NewPipe, FreeTube, LibreTube or a TubeCtrl
 * library file: says what will be added and asks first; channels that came without names are looked up.
 */
@Composable
fun rememberImport(): () -> Unit {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Library?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val text = readFile(ctx, uri, LIBRARY_MAX_BYTES) ?: throw IllegalStateException("big")
                    Import.parse(fileName(ctx, uri), text)
                }
            }
            r.onSuccess { pending = it }.onFailure { e ->
                Actions.toast(ctx, if (e is Import.NothingException) R.string.import_nothing else if (e.message == "big") R.string.file_too_big else R.string.file_unreadable)
            }
        }
    }
    pending?.let { lib ->
        CtrlAlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringResource(R.string.import_confirm_title), style = MaterialTheme.typography.titleLarge) },
            text = { Text(stringResource(R.string.import_confirm_body, lib.subscriptions.size, lib.history.size, lib.playlists.size), Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    c.appScope.launch {
                        var counts: Library.Counts? = null
                        val saved = c.library.change { cur -> cur.merge(lib, replace = false).also { counts = it.second }.first }
                        withContext(Dispatchers.Main) {
                            if (!saved) return@withContext Actions.toast(ctx, R.string.not_saved_nothing_changed)
                            counts?.let { Actions.toast(ctx, ctx.getString(R.string.imported_counts, it.subscriptions, it.history, it.playlists)) }
                            fillChannelNames(ctx)
                        }
                    }
                }) { Text(stringResource(R.string.import_title)) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(stringResource(R.string.cancel), color = CtrlColors.Text) } },
        )
    }
    return { AppLock.expectReturn(); launcher.launch(arrayOf("*/*")) }
}

/** Imported channels have IDs only: their names and pictures are looked up. */
private fun fillChannelNames(ctx: Context) {
    val c = ctx.container
    val missing = c.library.library.value.subscriptions.filter { it.name.isEmpty() || it.avatar == null }.map { it.id }.take(200)
    if (missing.isEmpty()) return
    c.appScope.launch(Dispatchers.IO) {
        for (id in missing) {
            val ch = runCatching { ChannelApi.about(id) }.getOrNull() ?: continue
            c.library.update { l -> l.copy(subscriptions = l.subscriptions.map { s -> if (s.id == id) s.copy(name = s.name.ifEmpty { ch.name }, avatar = s.avatar ?: ch.avatar) else s }) }
        }
    }
}

/**
 * Back up and restore: the settings as a small JSON file (the same "tubectrl-settings" file TubeCtrl for Linux
 * writes; never the app lock or its PIN) and your library (subscriptions, history, playlists, Watch later) as
 * TubeCtrl's library file, to move it to another phone or keep it safe; and the imports.
 */
@Composable
fun BackupGroup() {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    var pendingSettings by remember { mutableStateOf<SettingsBackups.Restored?>(null) }
    var pendingLibrary by remember { mutableStateOf<Library?>(null) }
    val saveSettings = rememberSave({ R.string.backup_saved }, refused = c.settings.file::sayAgain) {
        c.settings.saved.value?.let { SettingsBackups.write(it, PulseAccent.enabled, PulseAccent.reduceTransparency, BuildConfig.VERSION_NAME, OffsetDateTime.now().toString()) }
    }
    val exportLibrary = rememberSave({ if (c.library.partly) R.string.library_exported_partly else R.string.library_exported }, refused = { Actions.toastLong(ctx, R.string.library_not_exported) }) { c.library.exportText() }
    val importFile = rememberImport()
    val openSettings = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { SettingsBackups.read(readFile(ctx, uri, SettingsBackups.MAX_BYTES) ?: throw BackupFormatException(false), c.settings.settings.value) } }
            r.onSuccess {
                if (it.settings == c.settings.settings.value && it.wallpaperColour in listOf(null, PulseAccent.enabled) && it.reduceTransparency in listOf(null, PulseAccent.reduceTransparency)) Actions.toast(ctx, R.string.backup_same)
                else pendingSettings = it
            }.onFailure { e -> Actions.toast(ctx, if (e is BackupFormatException && e.newer) R.string.backup_too_new else R.string.backup_not_valid) }
        }
    }
    val openLibrary = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val lib = withContext(Dispatchers.IO) { runCatching { readFile(ctx, uri, LIBRARY_MAX_BYTES)?.let { c.library.parseExport(it) } }.getOrNull() }
            if (lib == null) Actions.toast(ctx, R.string.library_not_valid) else pendingLibrary = lib
        }
    }

    Group(stringResource(R.string.backup_title), footer = stringResource(R.string.backup_footer)) {
        GroupRow(stringResource(R.string.backup_save), stringResource(R.string.backup_save_sub), icon = Icons.Outlined.FileDownload, onClick = { saveSettings("tubectrl-settings-${LocalDate.now()}.json") })
        GroupRow(stringResource(R.string.backup_restore), stringResource(R.string.backup_restore_sub), icon = Icons.Outlined.FileUpload, onClick = {
            // What a backup doesn't say stays as it is saved, so that has to be readable.
            if (c.settings.saved.value == null) return@GroupRow c.settings.file.sayAgain()
            AppLock.expectReturn()
            openSettings.launch(arrayOf("application/json", "text/*", "application/octet-stream"))
        })
        GroupRow(stringResource(R.string.export_library), icon = Icons.Outlined.Inventory2, onClick = { exportLibrary("tubectrl-library-${LocalDate.now()}.json") })
        GroupRow(stringResource(R.string.restore_library), icon = Icons.Outlined.Unarchive, onClick = {
            AppLock.expectReturn()
            openLibrary.launch(arrayOf("application/json", "text/*", "application/octet-stream"))
        })
        GroupRow(stringResource(R.string.import_title), stringResource(R.string.import_sub), icon = Icons.Outlined.FileDownload, onClick = importFile)
    }

    pendingSettings?.let { b ->
        CtrlAlertDialog(
            onDismissRequest = { pendingSettings = null },
            title = { Text(stringResource(R.string.backup_restore_title), style = MaterialTheme.typography.titleLarge) },
            text = { Text(stringResource(R.string.backup_restore_body, b.createdAt?.take(10) ?: "?"), Modifier.verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = {
                    pendingSettings = null
                    c.appScope.launch {
                        val saved = c.settings.replace(b.settings)
                        withContext(Dispatchers.Main) {
                            if (saved) {
                                b.wallpaperColour?.let { PulseAccent.set(it) }
                                b.reduceTransparency?.let { PulseAccent.changeReduceTransparency(it) }
                            }
                            Actions.toast(ctx, if (saved) R.string.backup_restored else R.string.not_saved_nothing_changed)
                        }
                    }
                }) { Text(stringResource(R.string.backup_restore_confirm)) }
            },
            dismissButton = { TextButton(onClick = { pendingSettings = null }) { Text(stringResource(R.string.cancel), color = CtrlColors.Text) } },
        )
    }
    pendingLibrary?.let { lib ->
        CtrlAlertDialog(
            onDismissRequest = { pendingLibrary = null },
            title = { Text(stringResource(R.string.replace_library_title), style = MaterialTheme.typography.titleLarge) },
            text = { Text(stringResource(R.string.replace_library_body), Modifier.verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = {
                    pendingLibrary = null
                    c.appScope.launch {
                        val saved = c.library.change { cur -> cur.merge(lib, replace = true).first }
                        withContext(Dispatchers.Main) { Actions.toast(ctx, if (saved) R.string.library_restored else R.string.not_saved_nothing_changed) }
                    }
                }) { Text(stringResource(R.string.backup_restore_confirm), color = CtrlColors.Error) }
            },
            dismissButton = { TextButton(onClick = { pendingLibrary = null }) { Text(stringResource(R.string.cancel), color = CtrlColors.Text) } },
            guard = true,
        )
    }
}
