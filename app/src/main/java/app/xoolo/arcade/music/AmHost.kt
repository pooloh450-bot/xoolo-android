package app.xoolo.arcade.music

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.xoolo.arcade.BuildConfig
import app.xoolo.arcade.MainActivity
import app.xoolo.arcade.R
import app.xoolo.arcade.Xoolo
import app.xoolo.arcade.core.ConnState
import app.xoolo.arcade.core.JSONX
import app.xoolo.arcade.core.Logic
import app.xoolo.arcade.core.RoomConn
import app.xoolo.arcade.core.a
import app.xoolo.arcade.core.asObj
import app.xoolo.arcade.core.b
import app.xoolo.arcade.core.d
import app.xoolo.arcade.core.i
import app.xoolo.arcade.core.l
import app.xoolo.arcade.core.objs
import app.xoolo.arcade.core.s
import app.xoolo.arcade.push.Notifier
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.jsonPrimitive

/** Your songs in one list ("Audios"). They play in Audiomack's own player; the app keeps only their names and addresses. */
object Audios {
    class Song(val id: String, val title: String, val artist: String) { val vid get() = "am:$id" }
    @Volatile private var loaded: List<Song>? = null
    fun all(ctx: Context): List<Song> = loaded ?: runCatching {
        ctx.assets.open("audios.json").use { it.readBytes().decodeToString() }.let { t -> JSONX.parseToJsonElement("{\"l\":$t}").asObj().a("l").objs().map { Song(it.s("id"), it.s("t"), it.s("a")) } }
    }.getOrDefault(emptyList()).also { loaded = it }
    fun of(ctx: Context, vid: String): Song? = all(ctx).firstOrNull { it.vid == vid }
}

/** The one Audiomack player of the app. On Music you see it; on the other pages it keeps playing out of sight. */
object AmHost {
    /** Where Music shows the player (screen coordinates), or null. */
    val slot = mutableStateOf<Rect?>(null)
    val duration = mutableFloatStateOf(0f)
    /** The list of songs lies over the Music page: the player waits underneath it. */
    val covered = mutableStateOf(false)
    /** What to tell you when a song doesn't start. */
    val problem = mutableStateOf("")
}

// Remembers the page's own sound element, so play, pause and the place in the song can follow the two of you.
private const val HOOK = "(function(){if(window.__xh)return;window.__xh=1;var P=HTMLMediaElement.prototype,o=P.play;P.play=function(){window.__xa=this;return o.apply(this,arguments)}})()"
private const val ASK = """(function(want,pos){
var a=window.__xa||document.querySelector('audio');
var L=function(x){return (x.getAttribute('aria-label')||x.textContent||'').trim()};
var b=null,q=document.querySelectorAll('button');for(var i=0;i<q.length;i++){if(/^(play|pause)\b/i.test(L(q[i]))){b=q[i];break}}
var on=a?(!a.paused&&!a.ended):!!(b&&/^pause/i.test(L(b)));
var now=Date.now();
if(want&&!on&&b&&!(a&&a.ended)&&now-(window.__xc||0)>2600){window.__xc=now;if(a&&a.currentSrc){var r=a.play();if(r&&r.catch)r.catch(function(){b.click()})}else b.click()}
if(!want&&on){if(a)a.pause();else if(b)b.click()}
if(a&&pos>=0&&a.readyState>1&&isFinite(a.duration)&&pos<a.duration-1&&Math.abs(a.currentTime-pos)>3){try{a.currentTime=pos}catch(e){}}
var t=a?a.currentTime:0,d=a&&isFinite(a.duration)?a.duration:0;
if(!d){var m=[];document.querySelectorAll('body *').forEach(function(x){var v=x.children.length?'':(x.textContent||'').trim();if(/^\d+:\d\d(:\d\d)?$/.test(v))m.push(v)});var S=function(x){return x.split(':').reduce(function(p,c){return p*60+(+c)},0)};if(m.length>1){t=S(m[0]);d=S(m[m.length-1])}}
return JSON.stringify({on:on,t:t,d:d,end:!!(a&&a.ended),btn:!!b,snd:!!a})})"""

private suspend fun WebView.ask(js: String): String? = withTimeoutOrNull(4000) { suspendCancellableCoroutine<String?> { c -> evaluateJavascript(js) { r -> if (c.isActive) c.resume(r) } } }

/** Lives in the app's frame while an Audiomack song is loaded, so changing page never stops it. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AudiomackPlayer(st: ConnState, conn: RoomConn) {
    val listening by MusicSync.listening.collectAsState()
    val vid = st.watch.s("vid")
    if (!listening || !Logic.isAudio(vid)) return
    val ctx = LocalContext.current
    val gen = remember { androidx.compose.runtime.mutableIntStateOf(0) }
    key(gen.intValue) {
        val web = remember {
            WebView(ctx).apply {
                layoutParams = android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
                setBackgroundColor(0xFF0B0B0B.toInt())
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.cacheMode = WebSettings.LOAD_DEFAULT
                settings.textZoom = 100
                isSoundEffectsEnabled = false
                webViewClient = object : WebViewClient() {
                    override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) { view.evaluateJavascript(HOOK, null) }
                    override fun onPageCommitVisible(view: WebView, url: String?) { view.evaluateJavascript(HOOK, null) }
                    // it stays on the player: a link in it never takes over the app
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = request.isForMainFrame && !(request.url.host.orEmpty().endsWith("audiomack.com") && request.url.path.orEmpty().startsWith("/embed/"))
                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) { if (request.isForMainFrame) AmHost.problem.value = "No connection to the music. Check the internet." }
                    override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) { if (request.isForMainFrame) AmHost.problem.value = if (response.statusCode == 404) "This song isn’t on Audiomack any more. Tap next." else "Audiomack didn’t open this song. Tap next, or try again later." }
                    override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean { if (gen.intValue < 3) gen.intValue++; return true }
                }
            }
        }
        // reads the room itself and not the screen's copy: in the background the screen stands still, and the next song has to start anyway
        LaunchedEffect(web) {
            var cur = ""; var run = -1L
            var began = false; var lined = false; var told = false; var waited = 0
            while (true) {
                val now = conn.s; val w = now.watch; val v = w.s("vid")
                if (!Logic.isAudio(v)) { if (cur.isNotEmpty()) { cur = ""; web.loadUrl("about:blank") }; delay(500); continue }
                if (v != cur || w.l("run") != run) {
                    cur = v; run = w.l("run"); began = false; lined = false; told = false; waited = 0
                    AmHost.duration.floatValue = 0f; AmHost.problem.value = ""
                    web.loadUrl("https://audiomack.com/embed/" + v.removePrefix("am:"))
                    SongService.follow(ctx, w.b("playing"), w.s("title"))
                }
                delay(if (began) 1000 else 500)
                val want = w.b("playing"); val here = Logic.watchPos(w, conn.now())
                // the shared clock leads once this phone has really started; the one who chose the song sets the clock to the true start
                val pos = if (began && lined) here else -1.0
                val raw = web.ask(ASK + String.format(Locale.US, "(%b,%.2f)", want, pos)) ?: continue
                if (conn.s.watch.s("vid") != cur || conn.s.watch.l("run") != run) continue
                val o = runCatching { JSONX.parseToJsonElement(JSONX.parseToJsonElement(raw).jsonPrimitive.content).asObj() }.getOrNull() ?: continue
                val t = o.d("t"); val d = o.d("d")
                if (d > 1) AmHost.duration.floatValue = d.toFloat()
                if (o.b("on")) {
                    if (!began) { began = true; AmHost.problem.value = "" }
                    if (!lined && t > 0.2) {
                        lined = true
                        if (w.i("by") == now.seat && here - t in 1.0..40.0 && here < 45) runCatching { conn.watchAct("t" to "seek", "pos" to t) }
                    }
                } else if (want && !began) { waited++; if (waited == 28 && AmHost.problem.value.isEmpty()) AmHost.problem.value = if (o.b("btn")) "Tap ▶ in the player below to start it." else "This song didn’t open. Tap next, or check the internet." }
                if (want && began && !told && (o.b("end") || (d > 5 && t >= d - 0.4 && !o.b("on")))) { told = true; val id = cur; val n = run; runCatching { conn.watchAct("t" to "finished", "vid" to id, "run" to n) } }
            }
        }
        DisposableEffect(web) { onDispose { runCatching { web.loadUrl("about:blank"); web.destroy() }; AmHost.duration.floatValue = 0f; AmHost.problem.value = "" } }
        val playing = st.watch.b("playing"); val title = st.watch.s("title")
        LaunchedEffect(playing, title) { SongService.follow(ctx, playing, title) }
        DisposableEffect(Unit) { onDispose { SongService.stop(ctx) } }
        val r = if (AmHost.covered.value) null else AmHost.slot.value; val dens = LocalDensity.current
        val wd = if (r != null) with(dens) { r.width.toDp() } else 340.dp; val ht = if (r != null) with(dens) { r.height.toDp() } else 236.dp
        // out of sight means to the side, never switched off: that is what keeps the song going
        AndroidView({ web }, Modifier.offset { if (r != null) IntOffset(r.left.roundToInt(), r.top.roundToInt()) else IntOffset(-20000, 0) }.size(wd, ht).clip(RoundedCornerShape(24.dp)))
    }
}

/** Keeps an Audiomack song alive when you leave the app, with pause and next in the notification. */
class SongService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "pause" -> { MusicSync.userAction("pause"); return START_NOT_STICKY }
            "next" -> { MusicSync.userAction("next"); return START_NOT_STICKY }
        }
        val title = intent?.getStringExtra("title").orEmpty().ifEmpty { "Our song" }
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(77, note(title), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(77, note(title))
        } catch (_: Exception) { stopSelf() }
        return START_NOT_STICKY
    }

    private fun act(name: String, n: Int) = PendingIntent.getService(this, n, Intent(this, SongService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun note(title: String): Notification {
        val open = PendingIntent.getActivity(this, 78, Intent(this, MainActivity::class.java).putExtra("open", "music").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, Notifier.CH_SONG).setSmallIcon(R.drawable.ic_notif).setContentTitle(title).setContentText("Playing in ${BuildConfig.APP_NAME}").setContentIntent(open)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true).setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .addAction(0, "Pause", act("pause", 79)).addAction(0, "Next", act("next", 80)).build()
    }

    /** You swiped the app away: the music ends with it. */
    override fun onTaskRemoved(rootIntent: Intent?) { MusicSync.stopBecauseClosed(); stopSelf() }

    companion object {
        private var up = false
        fun follow(ctx: Context, playing: Boolean, title: String) {
            if (!playing) { stop(ctx); return }
            val i = Intent(ctx, SongService::class.java).putExtra("title", title)
            up = try { if (up) ctx.startService(i) else ContextCompat.startForegroundService(ctx, i); true } catch (_: Exception) { false } // Android said no: the song still plays while the app is open
        }
        fun stop(ctx: Context) { if (up) { up = false; runCatching { ctx.stopService(Intent(ctx, SongService::class.java)) } } }
    }
}
