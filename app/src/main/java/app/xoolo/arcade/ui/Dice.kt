package app.xoolo.arcade.ui

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import app.xoolo.arcade.R
import app.xoolo.arcade.Xoolo
import java.io.ByteArrayInputStream

/** The two dice on Games: his gold one and her rose one, drawn live by assets/dice.html. While nothing moves, nothing is drawn. */
object DicePair {
    val NAMES = listOf("Crystal", "Gold0", "Onyx", "Pearl", "Stardust")
    val sum = mutableStateOf("")
    val works = mutableStateOf(true)
    internal val round = mutableIntStateOf(0)
    private val main = Handler(Looper.getMainLooper())
    private var web: WebView? = null
    private var up = false
    private var kind = 0
    private var her = false

    private fun js(s: String) { val w = web; if (w != null && up) w.evaluateJavascript(s, null) }
    fun roll() { sum.value = ""; js("D.roll()") }
    fun wear(k: Int) { kind = k; sum.value = ""; js("D.wear($k)") }
    fun her(on: Boolean) { her = on; js("D.her($on)") }
    fun show(on: Boolean) { val w = web; js("D.show($on)"); if (on) w?.onResume() else w?.onPause() }

    private class Bridge(val me: () -> WebView?) {
        @JavascriptInterface fun say(k: String, v: String) { main.post {
            if (me() === web) when (k) {
                "dice" -> { up = true; js("D.wear($kind,true);D.her($her);D.show(true)") }
                "nodice" -> works.value = false
                "sum" -> sum.value = v
                "hit" -> if (Xoolo.prefs.haptics) web?.performHapticFeedback(if ((v.toFloatOrNull() ?: 0f) > 0.5f) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.CLOCK_TICK)
            }
        } }
    }

    @SuppressLint("SetJavaScriptEnabled")
    internal fun get(ctx: android.content.Context): WebView {
        web?.let { (it.parent as? ViewGroup)?.removeView(it); return it }
        val w = WebView(ctx.applicationContext); web = w; up = false; w.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT); kind = Xoolo.prefs.p.getInt("dice", 0).coerceIn(0, 4)
        w.setBackgroundColor(0); w.isFocusable = false; w.isFocusableInTouchMode = false
        w.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        w.isVerticalScrollBarEnabled = false; w.isHorizontalScrollBarEnabled = false; w.overScrollMode = View.OVER_SCROLL_NEVER
        w.settings.apply { javaScriptEnabled = true; allowFileAccess = false; allowContentAccess = false; textZoom = 100; setSupportZoom(false); useWideViewPort = true }
        w.addJavascriptInterface(Bridge { w }, "Xo")
        w.webViewClient = object : WebViewClient() {
            // nothing goes to the internet
            override fun shouldInterceptRequest(view: WebView, r: WebResourceRequest): WebResourceResponse =
                if (r.url.host == "dice.xoolo.invalid" && r.url.path == "/") WebResourceResponse("text/html", "utf-8", 200, "OK", mapOf("Cache-Control" to "no-store"), view.context.applicationContext.assets.open("dice.html"))
                else WebResourceResponse("text/plain", "utf-8", 404, "Not here", emptyMap(), ByteArrayInputStream(ByteArray(0)))
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean { if (view === web) { web = null; up = false; if (++lost > 3) works.value = false else round.intValue++ }; runCatching { (view.parent as? ViewGroup)?.removeView(view); view.destroy() }; return true }
        }
        w.loadUrl("https://dice.xoolo.invalid/")
        return w
    }
    private var lost = 0
}

@Composable
fun DiceView(modifier: Modifier) {
    if (!DicePair.works.value) { Image(painterResource(R.drawable.ludo_dice), null, modifier, contentScale = ContentScale.Crop); return }
    key(DicePair.round.intValue) {
        AndroidView(factory = { DicePair.get(it) }, modifier = modifier)
        DisposableEffect(Unit) { DicePair.show(true); onDispose { DicePair.show(false) } }
    }
}
