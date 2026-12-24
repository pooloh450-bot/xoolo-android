package app.xoolo.arcade.ui

import android.annotation.SuppressLint
import android.net.Uri
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import app.xoolo.arcade.core.FilmSync
import app.xoolo.arcade.core.s
import kotlinx.serialization.json.JsonObject

/** The website's own player for a video, or null when that site has none for other apps. */
fun siteUrl(v: JsonObject?): String? {
    val id = v.s("id")
    return when (v.s("kind")) {
        "vimeo" -> id.split(":").let { "https://player.vimeo.com/video/${it[0]}" + (if (it.size > 1) "?h=${it[1]}" else "") }
        "dailymotion" -> "https://geo.dailymotion.com/player.html?video=${Uri.encode(id)}"
        "archive" -> "https://archive.org/embed/${Uri.encode(id)}"
        "embed" -> if (v?.get("embedOk")?.toString() == "true" && v.s("url").startsWith("https://")) v.s("url") else null
        else -> null
    }
}

/**
 * Another website's own player inside Watch. assets/film.js runs in every frame of the page, also a player from another site inside it,
 * and [FilmSync] keeps its video in step with the room on both phones. The site's own play, pause and time line work for both of you too.
 * When it can't reach the page's video, [onCant] stops it on both phones: it never plays for one of you.
 * The page can't open windows, can't use the camera or the microphone, and can't lead you to another site.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SitePlayer(url: String, run: Long, where: () -> Float, playing: Boolean, lobby: Boolean, onAct: (String, Float) -> Unit, onHint: (String) -> Unit, onReady: () -> Unit, onEnded: () -> Unit, onCant: (String) -> Unit, onDur: (Float) -> Unit) {
    val ctx = LocalContext.current
    val ready by rememberUpdatedState(onReady); val ended by rememberUpdatedState(onEnded); val fail by rememberUpdatedState(onCant); val len by rememberUpdatedState(onDur)
    val at by rememberUpdatedState(where); val on by rememberUpdatedState(playing); val early by rememberUpdatedState(lobby)
    val send by rememberUpdatedState(onAct); val tip by rememberUpdatedState(onHint)
    val sync = remember(url, run) { FilmSync({ w, t -> send(w, t) }, { ready() }, { ended() }, { fail(it) }, { len(it) }, { tip(it) }) }
    val now by rememberUpdatedState(sync)
    val can = remember { WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) && WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) }
    var loaded by remember(url) { mutableStateOf(false) }
    val home = remember(url) { site(Uri.parse(url).host.orEmpty()) }
    var full by remember { mutableStateOf<Pair<View, WebChromeClient.CustomViewCallback>?>(null) }
    fun shrink() { full?.let { (v, c) -> (v.parent as? ViewGroup)?.removeView(v); runCatching { c.onCustomViewHidden() } }; full = null }
    BackHandler(enabled = full != null) { shrink() }
    val web = remember(url) {
        WebView(ctx).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(0xFF000000.toInt())
            settings.javaScriptEnabled = true; settings.domStorageEnabled = true
            settings.allowFileAccess = false; settings.allowContentAccess = false
            settings.setSupportMultipleWindows(false); settings.javaScriptCanOpenWindowsAutomatically = false
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.mediaPlaybackRequiresUserGesture = false; isSoundEffectsEnabled = false
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = request.isForMainFrame && (request.url.scheme != "https" || site(request.url.host.orEmpty()) != home)
                override fun onPageFinished(view: WebView, u: String?) { loaded = true }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) { if (request.isForMainFrame) fail("This website didn’t open on one of your phones.") }
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean { fail("This website’s player stopped on one of your phones."); return true }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest) { request.deny() }
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    val root = host(ctx)?.window?.decorView as? FrameLayout ?: run { callback.onCustomViewHidden(); return }
                    shrink(); root.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)); full = view to callback
                }
                override fun onHideCustomView() { shrink() }
            }
            if (can) {
                // both have to be there before the page loads
                WebViewCompat.addWebMessageListener(this, "FilmPlay", setOf("*"), object : WebViewCompat.WebMessageListener {
                    override fun onPostMessage(view: WebView, message: WebMessageCompat, sourceOrigin: Uri, isMainFrame: Boolean, replyProxy: JavaScriptReplyProxy) {
                        val m = message.data ?: return
                        now.hear(m, SystemClock.elapsedRealtime()) { answer -> runCatching { replyProxy.postMessage(answer) } } // a frame can be gone by now
                    }
                })
                WebViewCompat.addDocumentStartJavaScript(this, ctx.assets.open("film.js").bufferedReader().use { it.readText() }, setOf("*"))
                loadUrl(url)
            }
        }
    }
    val life = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(web, life) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) web.onPause() else if (e == androidx.lifecycle.Lifecycle.Event.ON_START) web.onResume() }
        life.lifecycle.addObserver(o)
        onDispose { life.lifecycle.removeObserver(o); shrink(); runCatching { web.stopLoading(); web.loadUrl("about:blank"); web.destroy() } }
    }
    LaunchedEffect(web, sync) {
        if (!can) { fail("Update “Android System WebView” in the Play Store on both phones, then try again."); return@LaunchedEffect }
        while (true) { sync.tick(SystemClock.elapsedRealtime(), loaded, on, early, at()); delay(250) }
    }
    AndroidView({ web }, Modifier.fillMaxSize())
}

/** The name of a site without its first parts: m.example.com and www.example.com are the same place. */
private fun site(h: String): String = h.lowercase().split(".").let { p -> if (p.size <= 2) h.lowercase() else p.takeLast(if (p[p.size - 2].length <= 3 && p.last().length == 2) 3 else 2).joinToString(".") }
private tailrec fun host(c: android.content.Context): android.app.Activity? = when (c) { is android.app.Activity -> c; is android.content.ContextWrapper -> host(c.baseContext); else -> null }
