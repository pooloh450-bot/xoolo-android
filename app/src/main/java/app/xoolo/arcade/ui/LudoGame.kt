package app.xoolo.arcade.ui

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.key
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Base64
import android.view.HapticFeedbackConstants
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.xoolo.arcade.call.LudoVoice
import app.xoolo.arcade.call.TableLink
import app.xoolo.arcade.core.ApiError
import app.xoolo.arcade.core.ConnState
import app.xoolo.arcade.core.JSONX
import app.xoolo.arcade.core.a
import app.xoolo.arcade.core.boolAt
import app.xoolo.arcade.core.i
import app.xoolo.arcade.core.jo
import app.xoolo.arcade.core.l
import app.xoolo.arcade.core.o
import app.xoolo.arcade.core.s
import app.xoolo.arcade.core.toJson
import app.xoolo.arcade.core.userText
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import java.io.ByteArrayOutputStream

/** What the Ludo page (assets/ludo.html, stored inside the app) may ask for. Nothing else can use it: the page never opens another address. */
private class LudoBridge(private val on: (String, String) -> Unit) {
    @JavascriptInterface fun ready() = on("ready", "")
    @JavascriptInterface fun send(a: String) = on("send", a)
    @JavascriptInterface fun quiet(a: String) = on("quiet", a)
    @JavascriptInterface fun chat(text: String) = on("chat", text)
    @JavascriptInterface fun rematch() = on("rematch", "")
    @JavascriptInterface fun together() = on("together", "")
    @JavascriptInterface fun exit() = on("exit", "")
    @JavascriptInterface fun buzz(strong: Boolean) = on("buzz", if (strong) "1" else "")
    @JavascriptInterface fun six() = on("six", "")
    @JavascriptInterface fun mic() = on("mic", "")
    @JavascriptInterface fun playing(x: String) = on("playing", x)
}

/** You rolled a six: short, short, long. (Android itself may skip vibrations while the phone is saving power.) */
@Suppress("DEPRECATION")
private fun shakeForSix(ctx: Context) {
    val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
    val fx = VibrationEffect.createWaveform(longArrayOf(0, 70, 60, 70, 60, 190), -1)
    runCatching {
        if (Build.VERSION.SDK_INT >= 33) v.vibrate(fx, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA))
        else v.vibrate(fx, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
    }
}

/** Ludo's place in the app. It lives in the app's frame, so another page never closes it. */
object LudoTable {
    /** Ludo is there (the floating music video then moves out of its way on the Games page). */
    val open = mutableStateOf(false)
    /** Ludo without a shared game: its first page, or a game against the bot. */
    val solo = mutableStateOf(false)
    /** A game is really going on (not the first page, not the winner screen): the app asks before you leave it. */
    val playing = mutableStateOf(false)
}

/**
 * Ludo. The table, dice, stones, emojis and sounds are one page inside the app (the same one Yaxye tried and approved).
 * Two players: the game lives on the server; this passes taps to it, and passes back what it says.
 * One player ([g] is null): the page plays its own game against the bot on this phone, and nothing is sent anywhere.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LudoGame(st: ConnState, g: JsonObject?, visible: Boolean, modifier: Modifier = Modifier, onTogether: () -> Unit, onExit: () -> Unit) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val buzz = Haptic()
    val exit by rememberUpdatedState(onExit)
    val together by rememberUpdatedState(onTogether)
    val me = st.seat
    var ready by remember { mutableStateOf(false) }

    // ---- talking while you play: only at a shared table, only while the app is open, and never during a call ----
    var voice by remember { mutableStateOf<LudoVoice?>(null) }
    var front by remember { mutableStateOf(true) }
    val calling = st.room.o("call") != null
    val talk = g != null && front && !calling && visible // no voices while you are on another page
    DisposableEffect(talk) {
        val v = if (!talk) null else LudoVoice(me, scope, { nav.conn.post("lv", *it, timeoutMs = 10_000) }, { cid, caller -> TableLink(ctx, nav.conn, cid, caller) })
        voice = v; v?.begin()
        onDispose { voice = null; v?.stop { bye -> app.xoolo.arcade.Xoolo.scope.launch { runCatching { nav.conn.post("lv", *bye, timeoutMs = 8_000) } } } }
    }
    val micAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) voice?.setMic(true) else nav.toast("Allow the microphone for this app in the phone’s settings")
    }
    fun micTap() {
        val v = voice ?: return
        if (v.ui.value.mic) { v.setMic(false); return }
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) micAsk.launch(Manifest.permission.RECORD_AUDIO)
        else { v.setMic(true); if (!v.ui.value.here) nav.toast("My love isn’t at the table yet") }
    }
    val quietVoice = remember { MutableStateFlow(LudoVoice.Ui()) }
    val vui by (voice?.ui ?: quietVoice).collectAsState()

    var page by remember { mutableIntStateOf(0) }
    val web = remember(page) {
        WebView(ctx).apply {
            setBackgroundColor(0xFF2A0D14.toInt())
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true // remembers your dice, stones and sound on this phone
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowContentAccess = false
            settings.allowFileAccess = false
            settings.textZoom = 100
            isVerticalScrollBarEnabled = false
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true
                // Android closed the page to save memory: open it again (the game is safe on the server) instead of closing the whole app
                override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean { ready = false; LudoTable.playing.value = false; page++; return true }
            }
        }
    }
    fun js(code: String) { web.evaluateJavascript(code, null) }

    suspend fun act(raw: String, loud: Boolean) {
        val ok = try {
            nav.conn.act(jo("t" to "act", "a" to JSONX.parseToJsonElement(raw))); true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 400 = the computer was a moment faster than the tap; the table already shows it
            if (loud && (e as? ApiError)?.status != 400) nav.toast(e.userText())
            false
        }
        if (loud) js("ludoSent($ok)")
    }

    DisposableEffect(Unit) { LudoTable.open.value = true; onDispose { LudoTable.open.value = false; LudoTable.playing.value = false } }
    // on another page the game rests quietly; when you come back it goes on where it was
    LaunchedEffect(ready, visible) { if (ready) js("window.ludoRest&&ludoRest(${!visible})") }
    DisposableEffect(web) {
        web.addJavascriptInterface(LudoBridge { what, x ->
            scope.launch {
                when (what) {
                    "ready" -> ready = true
                    "send" -> act(x, true)
                    "quiet" -> act(x, false)
                    "chat" -> if (x.isNotBlank() && !nav.conn.sendText(x.trim())) nav.toast("Message not sent. Try again.")
                    "rematch" -> try { nav.conn.act(jo("t" to "rematch")) } catch (e: CancellationException) { throw e } catch (e: Exception) { nav.toast(e.userText()) }
                    "together" -> together()
                    "exit" -> exit()
                    "buzz" -> buzz(if (x == "1") HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.CLOCK_TICK)
                    "mic" -> micTap()
                    "playing" -> LudoTable.playing.value = x == "1"
                    "six" -> if (app.xoolo.arcade.Xoolo.prefs.haptics) shakeForSix(ctx)
                }
            }
        }, "LudoApp")
        web.loadUrl("file:///android_asset/ludo.html")
        onDispose { web.removeJavascriptInterface("LudoApp"); web.stopLoading() }
    }

    val life = LocalLifecycleOwner.current
    DisposableEffect(life, web) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_START) front = true
            if (e == Lifecycle.Event.ON_STOP) front = false // the microphone never stays on behind your back
            if (e == Lifecycle.Event.ON_PAUSE) web.onPause()
            if (e == Lifecycle.Event.ON_RESUME) { web.onResume(); js("window.ludoArrive&&ludoArrive()") }
        }
        life.lifecycle.addObserver(obs)
        onDispose { life.lifecycle.removeObserver(obs) }
    }

    LaunchedEffect(ready, talk, vui) {
        if (ready) js("window.ludoVoice&&ludoVoice(" + jo("show" to talk, "mic" to vui.mic, "her" to vui.her, "live" to vui.live, "trouble" to vui.trouble).toString() + ")")
    }

    LaunchedEffect(vui.trouble) { if (vui.trouble) nav.toast("Your voices can’t connect. Check the internet on both phones.") }

    fun player(seat: Int) = st.players.firstOrNull { it.i("seat") == seat }

    // the game → the page
    LaunchedEffect(ready, g) {
        if (!ready) return@LaunchedEffect
        if (g == null) { // no shared game: the first page, 1 player or 2 players
            js("ludoHome(" + jo("names" to listOf(player(me).s("name"), player(1 - me).s("name")), "word" to app.xoolo.arcade.BuildConfig.APP_WORD.uppercase()).toString() + ")")
            return@LaunchedEffect
        }
        val state = g.o("state")
        if (state != null) js("ludoState(" + jo(
            "state" to state, "me" to me, "names" to listOf(player(0).s("name"), player(1).s("name")), "now" to nav.conn.now(),
            "key" to g.l("startedAt").toString() + "-" + g.i("round"), "again" to g.a("rematch").boolAt(me), "word" to app.xoolo.arcade.BuildConfig.APP_WORD.uppercase(),
        ).toString() + ")")
    }

    // our own chat: the same messages as the Chat tab
    val words = remember(st.chat) { st.chat.filter { it.kind == "text" && !it.deleted && it.id > 0 && it.text.isNotEmpty() }.takeLast(40).map { jo("id" to it.id, "seat" to (if (it.seat == me) 0 else 1), "text" to it.text) } }
    LaunchedEffect(ready, words) { if (ready) js("ludoChat(" + words.toJson().toString() + ")") }

    // our profile photos, fetched the private way and handed over as pictures, never as links
    for (seat in 0..1) {
        val photo = player(seat).s("photo")
        LaunchedEffect(ready, photo) {
            if (!ready || photo.isEmpty()) return@LaunchedEffect
            val bmp = runCatching { ctx.imageLoader.execute(ImageRequest.Builder(ctx).data(nav.conn.mediaUrl(photo)).size(256).allowHardware(false).build()).drawable?.toBitmap(256, 256) }.getOrNull() ?: return@LaunchedEffect
            val out = ByteArrayOutputStream(); bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
            js("ludoPhoto(" + (if (seat == me) 0 else 1) + ",'data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP) + "')")
        }
    }

    key(page) { AndroidView(factory = { web }, modifier = modifier, update = { it.visibility = if (visible) android.view.View.VISIBLE else android.view.View.INVISIBLE }, onRelease = { it.destroy() }) }
}
