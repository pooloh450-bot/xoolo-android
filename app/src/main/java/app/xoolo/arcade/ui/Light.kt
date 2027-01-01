package app.xoolo.arcade.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import app.xoolo.arcade.Xoolo
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * The two lights behind every page: gold is him, rose is her. They are drawn by assets/light.html on the graphics chip, and the pages lie
 * on top of them. The page only draws: it has no internet, and your photos reach it from this app and never leave the phone.
 *
 * Battery: the light moves while you touch the phone or while something happens, then it slows down and stops, and nothing is drawn
 * until the next touch. All places are in dp.
 */
object Lights {
    private const val HOST = "https://light.xoolo.invalid/"
    private val main = Handler(Looper.getMainLooper())
    private var web: WebView? = null
    private var up = false
    private val last = LinkedHashMap<String, String>()   // what the page has to know again if Android restarts it
    private val photos = ConcurrentHashMap<String, String>()

    /** False when this phone can't draw the light: a quiet night with the same colours stands there instead, and the photos are plain. */
    val works = mutableStateOf(true)
    /** The opening is over: the pages may come. */
    val opened = mutableStateOf(false)
    /** Where the string between the two photos stands: 0.5 in the middle, near 0 or 1 when one photo is open. */
    val base = mutableFloatStateOf(0.5f)
    /** Your two photos of Home: 0 none, 1 loading, 2 there, 3 couldn't load. */
    val shown = mutableStateListOf(0, 0)
    internal val round = mutableIntStateOf(0)
    var quick = false            // opened from a message: no opening
    var onDay: (Int) -> Unit = {}
    var onTap: (Int) -> Unit = {}
    private var woke = 0L
    /** Nobody touched the phone for a while: small decorations rest too. */
    fun resting() = SystemClock.uptimeMillis() - woke > 9000

    /** The app starts: the opening plays, unless a message was tapped. */
    fun begin(straight: Boolean) { quick = straight; opened.value = straight || !works.value }

    private fun js(s: String) { val w = web; if (w != null && up) w.evaluateJavascript(s, null) }
    private fun keep(k: String, s: String) { if (last[k] != s) { last[k] = s; js(s) } }
    private fun n(v: Float) = if (v.isNaN() || v.isInfinite()) "0" else "%.1f".format(java.util.Locale.ROOT, v)

    fun wake() { val t = SystemClock.uptimeMillis(); if (t - woke < 220) return; woke = t; js("X.wake(1.8)") }
    fun place(k: String, x: Float, y: Float, w: Float, h: Float) = keep("geo$k", "X.geo('$k',${n(x)},${n(y)},${n(w)},${n(h)})")
    private val stack = ArrayList<Pair<Any, String>>(); private var page = "home"
    /** The page that is open now. */
    fun page(k: String) { page = k; show() }
    /** Something lies over the page and wants its own light (a game, a call). The newest one wins. */
    fun over(who: Any, k: String?) { stack.removeAll { it.first === who }; if (k != null) stack += who to k; show() }
    private fun show() = keep("go", "X.go('${stack.lastOrNull()?.second ?: page}')")
    /** Which of the five pages is lit in the bar. */
    fun tab(i: Int) = keep("tab", "X.tab($i)")
    fun dock(on: Boolean) = keep("dock", "X.dock($on)")
    fun pill(on: Boolean) = keep("pill", "X.pill($on)")
    /** Who is in the app. The light of the one who is away goes down. */
    fun here(him: Boolean, her: Boolean, quiet: Boolean) { val s = "X.here($him,$her,true)"; if (last["her"] == s) return; last["her"] = s; js("X.here($him,$her,$quiet)") }
    fun scroll(y: Float) = keep("off", "X.off(${n(y)})")
    fun calm(on: Boolean) = keep("calm", "X.calm($on)")
    fun film(on: Boolean) = keep("film", "X.film($on)")
    fun call(k: Int) = keep("call", "X.call($k)")
    fun song(on: Boolean, pos: Double, dur: Double, both: Boolean) { last["song"] = "X.song(false,${n(pos.toFloat())},${n(dur.toFloat())},$both)"; js("X.song($on,${n(pos.toFloat())},${n(dur.toFloat())},$both)") }
    /** One of you did something: a pulse of light runs along the thread. */
    fun pulse(him: Boolean, back: Boolean = false) = js("X.pulse(${if (him) 0 else 1},${if (back) -1.3 else 1.1})")
    /** Sparks. [who]: 0 gold, 1 rose, -1 both. */
    fun burst(x: Float, y: Float, count: Int, who: Int = -1, v: Float = 180f) = js("X.burst(${n(x)},${n(y)},$count,$who,${n(v)})")
    fun flash(k: Float, x: Float, y: Float) = js("X.flash(${"%.2f".format(java.util.Locale.ROOT, k)},${n(x)},${n(y)})")
    /** Today's photo just came: [i] 0 on his side, 1 on hers. */
    fun arrives(i: Int) = js("X.arrives($i)")
    fun centre() = js("X.centre()")
    fun down(x: Float, y: Float) = js("X.down(${n(x)},${n(y)})")
    fun move(x: Float, y: Float) = js("X.move(${n(x)},${n(y)})")
    fun release() = js("X.up()")
    fun skip() = js("X.skip()")
    /** Moving round the heart of the song. Gives back where you are in it (0…1), or -1. */
    fun drag(x: Float, y: Float, phase: Int, got: (Float) -> Unit) { val w = web; if (w == null || !up) got(-1f) else w.evaluateJavascript("X.drag(${n(x)},${n(y)},$phase)") { r -> got(r?.toFloatOrNull() ?: -1f) } }

    private val holds = HashSet<Any>()
    /** Something covers the whole screen (a film, the camera): the light rests. */
    fun hold(who: Any, on: Boolean) { if (on) holds.add(who) else holds.remove(who); js("X.hold(${holds.isNotEmpty()})") }

    /** Puts a photo on his side (0) or hers (1). */
    fun photo(i: Int, url: String?) {
        if (url == null) { shown[i] = 0; keep("photo$i", "X.photo($i,'')"); return }
        val id = "p" + Integer.toHexString(url.hashCode()) + "-" + url.length
        photos[id] = url
        if (last["photo$i"] == "X.photo($i,'$id')" && shown[i] != 3) return
        shown[i] = 1; last["photo$i"] = "X.photo($i,'$id')"; js("X.photo($i,'$id')")
    }

    private fun said(k: String, v: String) {
        when (k) {
            "ready" -> {
                up = true
                last.values.toList().forEach { js(it) }
                js("X.hold(${holds.isNotEmpty()})"); if (app.xoolo.arcade.BuildConfig.APP_WORD != "Xoolo") js("X.noname()"); js("X.open(${opened.value || quick})")
            }
            "opened" -> opened.value = true
            "nolight" -> { works.value = false; opened.value = true }
            "lost" -> restart()
            "base" -> base.floatValue = v.toFloatOrNull() ?: 0.5f
            "day" -> onDay(v.toIntOrNull() ?: 0)
            "tap" -> onTap(v.toIntOrNull() ?: 0)
            "photo" -> v.toIntOrNull()?.let { if (it in 0..1) shown[it] = 2 }
            "nophoto" -> v.toIntOrNull()?.let { if (it in 0..1) shown[it] = 3 }
            "buzz" -> if (Xoolo.prefs.haptics) web?.performHapticFeedback(if ((v.toIntOrNull() ?: 0) >= 16) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    private var tries = 0
    /** Android took the drawing away (low memory): build it again, a few times at most. */
    private fun restart() { up = false; if (++tries > 4) { works.value = false; opened.value = true; web = null } else round.intValue++ }

    private class Bridge(val me: () -> WebView?) {
        @JavascriptInterface fun say(k: String, v: String) { main.post { if (me() === web) said(k, v) } }
    }

    private fun none() = WebResourceResponse("text/plain", "utf-8", 404, "Not here", emptyMap(), ByteArrayInputStream(ByteArray(0)))

    @SuppressLint("SetJavaScriptEnabled")
    internal fun make(ctx: android.content.Context): WebView {
        val w = WebView(ctx)
        // without this Android tells the page that it has no height at all, and nothing is drawn
        w.layoutParams = android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
        web = w; up = false
        w.setBackgroundColor(0xFF07040B.toInt())
        w.isFocusable = false; w.isFocusableInTouchMode = false
        w.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        w.isVerticalScrollBarEnabled = false; w.isHorizontalScrollBarEnabled = false; w.overScrollMode = View.OVER_SCROLL_NEVER
        w.settings.apply { javaScriptEnabled = true; allowFileAccess = false; allowContentAccess = false; textZoom = 100; setSupportZoom(false); useWideViewPort = true }
        w.addJavascriptInterface(Bridge { w }, "Xo")
        w.webViewClient = object : WebViewClient() {
            // everything this page asks for is answered here; nothing goes to the internet
            override fun shouldInterceptRequest(view: WebView, r: WebResourceRequest): WebResourceResponse {
                val path = r.url.path ?: ""
                if (r.url.host != "light.xoolo.invalid") return none()
                if (path == "/") return WebResourceResponse("text/html", "utf-8", 200, "OK", mapOf("Cache-Control" to "no-store"), view.context.applicationContext.assets.open("light.html"))
                if (!path.startsWith("/p/")) return none()
                val url = photos[path.removePrefix("/p/")] ?: return none()
                val app = view.context.applicationContext
                return try {
                    val got = runBlocking { app.imageLoader.execute(ImageRequest.Builder(app).data(url).size(1200, 1500).allowHardware(false).build()) }
                    val bmp = ((got as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap ?: return none()
                    val k = minOf(1f, 1500f / maxOf(bmp.width, bmp.height))
                    val fit = if (k < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt().coerceAtLeast(1), (bmp.height * k).toInt().coerceAtLeast(1), true) else bmp
                    val out = ByteArrayOutputStream(); fit.compress(Bitmap.CompressFormat.JPEG, 92, out)
                    WebResourceResponse("image/jpeg", null, 200, "OK", mapOf("Cache-Control" to "no-store"), ByteArrayInputStream(out.toByteArray()))
                } catch (e: Exception) { none() }
            }
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean { if (view === web) restart(); return true }
        }
        w.loadUrl(HOST)
        // the app never waits long for the light: after a few seconds it opens, with or without it
        main.postDelayed({ if (web === w && !up) { works.value = false; opened.value = true; web = null } }, 5000)
        main.postDelayed({ if (web === w) opened.value = true }, 8000)
        return w
    }
    internal fun gone(w: WebView) { if (web === w) { web = null; up = false }; runCatching { w.removeAllViews(); w.destroy() } }
    /** Only the drawing that belongs to this window goes to sleep with it. */
    internal fun sleep(w: WebView, on: Boolean) { if (on) w.onPause() else { w.onResume(); if (w === web) { js("X.wake(1.5)"); check(w) } } }
    /** Does it really draw? If not (Android can take the picture away behind our back), build it again. */
    private fun check(w: WebView) {
        if (!up || holds.isNotEmpty()) return
        w.evaluateJavascript("X.wake(3);X.count()") { a -> main.postDelayed({ if (w === web && up && holds.isEmpty()) w.evaluateJavascript("document.hidden?-1:X.count()") { b -> if (b != "-1" && w === web && a == b) restart() else if (a != b) tries = 0 } }, 1800) }
    }
}

/** The night with the two lights in it, under everything. */
@Composable
fun LightStage() {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Night0); if (size.width < 2f) return@Canvas
        drawRect(Brush.radialGradient(listOf(Color(0x59FFA23C), Color.Transparent), Offset(-size.width * 0.12f, size.height * 0.34f), size.width * 0.95f))
        drawRect(Brush.radialGradient(listOf(Color(0x4DEF3F7D), Color.Transparent), Offset(size.width * 1.12f, size.height * 0.55f), size.width * 0.95f))
    }
    if (Lights.works.value) key(Lights.round.intValue) { Drawing() }
}

@Composable
private fun Drawing() {
    val mine = androidx.compose.runtime.remember { arrayOfNulls<WebView>(1) }
    AndroidView(factory = { c -> Lights.make(c).also { mine[0] = it } }, modifier = Modifier.fillMaxSize(), onRelease = { Lights.gone(it) })
    val life = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(life) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> mine[0]?.let { w -> if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) Lights.sleep(w, true) else if (e == androidx.lifecycle.Lifecycle.Event.ON_START) Lights.sleep(w, false) } }
        life.lifecycle.addObserver(o); onDispose { life.lifecycle.removeObserver(o) }
    }
}

/** Tells the light where this is on the screen. In a page that scrolls, give its [scroll]. */
@Composable
fun Modifier.lightPlace(name: String, scroll: ScrollState? = null, list: androidx.compose.foundation.lazy.LazyListState? = null): Modifier {
    val dens = LocalDensity.current.density
    return this.onGloballyPositioned { c ->
        val p = c.positionInRoot()
        val off = scroll?.value ?: if (list != null && list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset else 0
        if (c.size.width > 0 && (list == null || list.firstVisibleItemIndex == 0)) Lights.place(name, p.x / dens, (p.y + off) / dens, c.size.width / dens, c.size.height / dens)
    }
}

/** The light behind a scrolling page moves with the page. */
@Composable
fun LightScroll(s: ScrollState) {
    val dens = LocalDensity.current.density
    LaunchedEffect(s) { snapshotFlow { s.value }.collect { Lights.scroll(it / dens) } }
    DisposableEffect(s) { onDispose { Lights.scroll(0f) } }
}

/** The same for a long list. */
@Composable
fun LightScroll(s: androidx.compose.foundation.lazy.LazyListState) {
    val dens = LocalDensity.current.density
    LaunchedEffect(s) { snapshotFlow { if (s.firstVisibleItemIndex > 0) 900f else s.firstVisibleItemScrollOffset / dens }.collect { Lights.scroll(it) } }
    DisposableEffect(s) { onDispose { Lights.scroll(0f) } }
}

/** While this is on the screen the light takes the shape [k]: "duel", "call", "intro", "wyr", "world" or "bare". */
@Composable
fun LightOver(k: String) {
    val me = androidx.compose.runtime.remember { Any() }
    LaunchedEffect(k) { Lights.over(me, k) }
    DisposableEffect(Unit) { onDispose { Lights.over(me, null) } }
}

/** Put this in anything that covers a whole page: the light rests while it is open. */
@Composable
fun NoLight() { val me = androidx.compose.runtime.remember { Any() }; DisposableEffect(Unit) { Lights.hold(me, true); FullViews.open.intValue++; onDispose { Lights.hold(me, false); FullViews.open.intValue-- } } }

/** Photos, videos and the camera that fill the screen: the bar at the bottom goes away, so it never lies on their buttons. */
object FullViews { val open = androidx.compose.runtime.mutableIntStateOf(0) }
