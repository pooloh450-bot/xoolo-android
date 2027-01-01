package app.xoolo.arcade.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.xoolo.arcade.core.ConnState
import app.xoolo.arcade.core.ConnStatus
import app.xoolo.arcade.data.Content
import app.xoolo.arcade.core.Logic
import app.xoolo.arcade.core.a
import app.xoolo.arcade.core.b
import app.xoolo.arcade.core.i
import app.xoolo.arcade.core.o
import app.xoolo.arcade.core.objs
import app.xoolo.arcade.core.s
import app.xoolo.arcade.core.strAt
import app.xoolo.arcade.core.userText
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.TimeZone

private const val HOME = "https://home.xoolo.invalid/"
/** The camera flies round the tiles once each time the app is started, not every time you come back to Home. */
private var flown = false
private val WORDS = listOf("Loved", "Happy", "Calm", "Sleepy", "Low", "Sad", "Cross", "Unwell", "Excited", "Needy")

/** Everything a tile shows. Only real things: what isn't known stays empty and the page says so. */
private fun homeData(st: ConnState): String {
    val towns = st.home.a("town"); val zones = st.home.a("tz")
    val day = Logic.somDay(System.currentTimeMillis())
    fun one(seat: Int): JSONObject {
        val me = seat == st.seat
        val o = JSONObject().put("seat", seat).put("live", me || st.pres.online[seat])
        o.put("tz", zones.strAt(seat)?.takeIf { it.isNotEmpty() } ?: if (me) TimeZone.getDefault().id else "")
        towns.getOrNull(seat)?.let { t -> runCatching { JSONObject(t.toString()) }.getOrNull()?.let { o.put("city", it) } }
        st.home.a("mood").objs().firstOrNull { it.i("seat") == seat && it.s("day") == day }?.let { m ->
            val e = m.s("e")
            val mood = JSONObject().put("e", e).put("word", WORDS.getOrElse(Content.MOODS.indexOf(e)) { "Today" })
            if (m.containsKey("energy")) mood.put("energy", m.i("energy"))
            o.put("mood", mood)
        }
        return o
    }
    val w = st.watch
    val title = if (w.s("vid").isEmpty()) "" else w.s("title").ifEmpty { w.o("song").s("name").ifEmpty { "Music" } }
    val game = st.room.o("game")
    val games = when { game != null && game.o("outcome") == null -> "Game is on"; duelWaits(st) -> "Your turn"; else -> "Play together" }
    val status = when (st.status) { ConnStatus.Live -> ""; ConnStatus.Connecting -> "connecting…"; ConnStatus.Reconnecting -> "reconnecting…"; else -> "offline" }
    val moods = JSONArray(); Content.MOODS.forEachIndexed { i, e -> moods.put(JSONArray().put(e).put(WORDS.getOrElse(i) { "" })) }
    return JSONObject().put("her", one(st.other)).put("me", one(st.seat)).put("song", JSONObject().put("title", title).put("playing", w.b("playing")))
        .put("games", games).put("unread", unread(st)).put("status", status).put("moods", moods).toString()
}

/**
 * Home: tiles for the two of you (time, weather, mood, who is here, the song, games, messages), drawn by assets/tiles.html.
 * The weather comes from Open-Meteo for a town's position rounded to about 1 km; the town's name is never shown on Home.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HomeScreen(st: ConnState) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var lost by remember { mutableIntStateOf(0) }
    var web by remember { mutableStateOf<WebView?>(null) }
    var ready by remember { mutableStateOf(false) }
    val opened by Lights.opened
    val d = LocalDensity.current
    val top = WindowInsets.statusBars.getTop(d) / d.density
    val navBar = WindowInsets.navigationBars.getBottom(d) / d.density
    // a YouTube song floats above the tabs: the tiles make room for it, so it never covers one
    val extra = if (st.watch.s("vid").let { it.isNotEmpty() && Logic.isYouTube(it) } && st.watch.b("playing")) 130 else 0
    val data = homeData(st)
    LaunchedEffect(data, ready) { if (ready) web?.evaluateJavascript("home($data)", null) }
    LaunchedEffect(top, navBar, extra, ready) { if (ready) web?.evaluateJavascript("homeInsets(${top.toInt()},${(navBar + 82).toInt()},$extra)", null) }
    LaunchedEffect(ready, opened) { if (ready && opened) web?.evaluateJavascript("homeStart(${!flown})", null) }
    val life = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(life, web) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) { web?.evaluateJavascript("homeRest(true)", null); web?.onPause() }
            if (e == androidx.lifecycle.Lifecycle.Event.ON_START) { web?.onResume(); web?.evaluateJavascript("homeRest(false)", null) }
        }
        life.lifecycle.addObserver(o); onDispose { life.lifecycle.removeObserver(o) }
    }
    Box(Modifier.fillMaxSize()) {
        key(lost) {
            AndroidView(modifier = Modifier.fillMaxSize(), onRelease = { it.destroy() }, factory = { c ->
                WebView(c).apply {
                    layoutParams = android.view.ViewGroup.LayoutParams(-1, -1)
                    setBackgroundColor(0xFFE9E3D6.toInt())
                    isVerticalScrollBarEnabled = false; overScrollMode = android.view.View.OVER_SCROLL_NEVER
                    settings.javaScriptEnabled = true; settings.domStorageEnabled = true; settings.allowFileAccess = false; settings.allowContentAccess = false; settings.textZoom = 100
                    addJavascriptInterface(object {
                        @JavascriptInterface fun ready() { post { ready = true } }
                        @JavascriptInterface fun seen() { flown = true }
                        @JavascriptInterface fun go(where: String) { post {
                            when (where) {
                                "chat" -> nav.goTab(Tab.Chat); "music" -> nav.goTab(Tab.Music); "games" -> nav.goTab(Tab.Games)
                                "pictures" -> nav.openPage(Page.Pictures); "world" -> nav.openPage(Page.World); "settings" -> nav.openPage(Page.Settings)
                            }
                        } }
                        @JavascriptInterface fun town(seat: Int, name: String, lat: Double, lng: Double, tz: String) {
                            post { scope.launch { try { nav.conn.homeAct("t" to "town", "who" to seat, "name" to name, "lat" to lat, "lng" to lng, "tz" to tz) } catch (e: Exception) { nav.toast("Couldn’t save that. Check the internet.") } } }
                        }
                        @JavascriptInterface fun mood(e: String, energy: Int) {
                            post { scope.launch { try { nav.conn.homeAct("t" to "mood", "e" to e, "energy" to energy) } catch (x: Exception) { nav.toast(x.userText()) } } }
                        }
                    }, "HomeApp")
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(view: WebView, r: WebResourceRequest): WebResourceResponse? =
                            if (r.url.host == "home.xoolo.invalid") WebResourceResponse("text/html", "utf-8", view.context.assets.open("tiles.html")) else null
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean { ready = false; web = null; lost++; return true }
                    }
                    loadUrl(HOME); web = this
                }
            })
        }
        XTheme(HomePal) { UpdateBanner(Modifier.statusBarsPadding().padding(start = 12.dp, end = 12.dp, top = 62.dp)) }
    }
}
