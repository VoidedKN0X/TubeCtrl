package com.vknxworks.tubectrl.ui.settings

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.account.Account
import com.vknxworks.tubectrl.data.account.TvSignIn
import com.vknxworks.tubectrl.data.yt.Me
import com.vknxworks.tubectrl.ui.common.Actions
import com.vknxworks.tubectrl.ui.common.humanize
import com.vknxworks.tubectrl.ui.components.Group
import com.vknxworks.tubectrl.ui.components.GroupRow
import com.vknxworks.tubectrl.ui.components.ScreenTopBar
import com.vknxworks.tubectrl.ui.nav.LocalNavigator
import com.vknxworks.tubectrl.ui.theme.CtrlColors
import com.vknxworks.tubectrl.ui.theme.Gutter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SIGN_IN_URL = "https://accounts.google.com/ServiceLogin?service=youtube&uilel=3&passive=true&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26app%3Ddesktop%26next%3D%252F"

/**
 * Signing in with Google, optional: Google's own page in TubeCtrl (a WebView; Google sometimes refuses it with
 * "This browser or app may not be secure"), or a code entered at google.com/device on another device (the YouTube
 * TV app's sign-in). TubeCtrl never sees the password; what it keeps is sealed on this phone.
 */
@Composable
fun SignInScreen() {
    com.vknxworks.tubectrl.ui.lock.SecretScreen()
    var mode by remember { mutableStateOf("choose") }
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(stringResource(R.string.sign_in_google))
        when (mode) {
            "web" -> WebSignIn()
            "code" -> CodeSignIn()
            else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
                Text(stringResource(R.string.sign_in_intro), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted, modifier = Modifier.padding(horizontal = Gutter, vertical = 8.dp))
                Group(footer = stringResource(R.string.sign_in_footer)) {
                    GroupRow(stringResource(R.string.sign_in_page), stringResource(R.string.sign_in_page_sub), icon = Icons.Outlined.Language, showChevron = true, onClick = { mode = "web" })
                    GroupRow(stringResource(R.string.sign_in_code), stringResource(R.string.sign_in_code_sub), icon = Icons.Outlined.Tv, showChevron = true, onClick = { mode = "code" })
                }
            }
        }
    }
}

/** After signing in: the account's name and picture, then back. */
private suspend fun finish(ctx: android.content.Context, a: Account, back: () -> Unit) {
    val c = ctx.container
    c.account.set(a)
    val r = withContext(Dispatchers.IO) { runCatching { Me.about(ctx.getString(R.string.sign_in_not_accepted)) } }
    r.onSuccess { (name, handle, photo) ->
        c.account.update { it.copy(name = name, handle = handle, avatar = photo) }
        Actions.toast(ctx, ctx.getString(R.string.signed_in_as, name))
    }.onFailure { Actions.toast(ctx, ctx.getString(R.string.signed_in_but, humanize(ctx, it))) }
    back()
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebSignIn() {
    val ctx = LocalContext.current
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    var done by remember { mutableStateOf(false) }
    val cookies = CookieManager.getInstance()
    // The WebView's own cookies and storage go once TubeCtrl has its copy (or you leave).
    DisposableEffect(Unit) {
        cookies.removeAllCookies(null)
        onDispose {
            cookies.removeAllCookies(null)
            cookies.flush()
            WebStorage.getInstance().deleteAllData()
        }
    }
    if (done) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = CtrlColors.Muted) }
        return
    }
    AndroidView(
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                // Google's sign-in pages and nothing else: no files, no content providers, no plain HTTP, no pop-ups.
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.setSupportMultipleWindows(false)
                settings.javaScriptCanOpenWindowsAutomatically = false
                webViewClient = object : WebViewClient() {
                    // The page itself may only go to Google's and YouTube's own sign-in hosts over HTTPS; a link
                    // or redirect to anywhere else isn't followed inside this window (which holds your session).
                    override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean =
                        request.isForMainFrame && !com.vknxworks.tubectrl.data.account.SignInHosts.allowed(request.url?.scheme, request.url?.host)

                    override fun onPageFinished(view: WebView, url: String) {
                        if (done || !url.startsWith("https://www.youtube.com") && !url.startsWith("https://m.youtube.com")) return
                        val a = Account.fromCookieString(cookies.getCookie("https://www.youtube.com") ?: "")
                        if (!a.isValid) return
                        done = true
                        scope.launch { finish(ctx, a) { nav.back() } }
                    }
                }
                loadUrl(SIGN_IN_URL)
            }
        },
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
    )
}

@Composable
private fun CodeSignIn() {
    val ctx = LocalContext.current
    val nav = LocalNavigator.current
    var code by remember { mutableStateOf<TvSignIn.DeviceCode?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        val r = withContext(Dispatchers.IO) { runCatching { TvSignIn.deviceCode() } }
        r.onSuccess { code = it }.onFailure { error = ctx.getString(R.string.no_code) + "\n" + humanize(ctx, it) }
    }
    LaunchedEffect(code) {
        val dc = code ?: return@LaunchedEffect
        val until = System.currentTimeMillis() + dc.expiresIn * 1000
        while (System.currentTimeMillis() < until) {
            delay(dc.interval.coerceAtLeast(5) * 1000)
            val r = withContext(Dispatchers.IO) { runCatching { TvSignIn.poll(dc) } }
            val a = r.getOrNull()
            if (a != null) {
                finish(ctx, a) { nav.back() }
                return@LaunchedEffect
            }
            r.exceptionOrNull()?.let { e ->
                error = when ((e as? TvSignIn.Refused)?.message) {
                    "expired" -> ctx.getString(R.string.code_expired)
                    "denied" -> ctx.getString(R.string.sign_in_refused)
                    else -> null
                } ?: error
                if (e is TvSignIn.Refused) return@LaunchedEffect
            }
        }
        error = ctx.getString(R.string.code_expired)
    }
    Column(Modifier.fillMaxSize().padding(Gutter), horizontalAlignment = Alignment.CenterHorizontally) {
        val dc = code
        when {
            error != null -> Text(error!!, color = CtrlColors.Muted)
            dc == null -> CircularProgressIndicator(color = CtrlColors.Muted)
            else -> {
                Text(stringResource(R.string.code_instructions, dc.verificationUrl.removePrefix("https://")), style = MaterialTheme.typography.bodyLarge)
                SelectionContainer { Text(dc.userCode, fontSize = 34.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(vertical = 24.dp)) }
                Group {
                    GroupRow(stringResource(R.string.copy_code), icon = Icons.Outlined.ContentCopy, onClick = {
                        ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("code", dc.userCode).apply { description.extras = android.os.PersistableBundle().apply { putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true) } })
                        // The code is only good for this sign-in: it leaves the clipboard again after a minute, if it's still there.
                        val copied = dc.userCode
                        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                            runCatching {
                                val cm = ctx.getSystemService(ClipboardManager::class.java)
                                if (cm.primaryClip?.getItemAt(0)?.text?.toString() == copied) cm.clearPrimaryClip()
                            }
                        }, 60_000)
                        Actions.toast(ctx, R.string.copied)
                    })
                }
                Text(stringResource(R.string.waiting_allow), color = CtrlColors.Muted, modifier = Modifier.fillMaxWidth().padding(top = 16.dp))
            }
        }
    }
}
