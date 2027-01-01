package app.xoolo.arcade.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.xoolo.arcade.core.ConnState
import app.xoolo.arcade.core.Logic
import app.xoolo.arcade.core.RoomConn
import app.xoolo.arcade.core.b
import app.xoolo.arcade.core.l
import app.xoolo.arcade.core.s
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * One YouTube player for the whole app, so a YouTube song keeps playing when you leave Music.
 * On Music it sits in the middle of the record; anywhere else it floats as a small video above the music bar
 * (YouTube only allows playing with its video visible, so it's never hidden or covered).
 */
object YtHost {
    /** Where Music wants the video (in screen coordinates), or null when Music isn't showing it. */
    val slot = mutableStateOf<Rect?>(null)
    val duration = mutableFloatStateOf(0f)
    /** How far you've dragged the floating video from its corner. */
    val drag = mutableStateOf(Offset.Zero)
    /** Where you dragged it, remembered per spot ("top" on Chat and Music, "bottom" elsewhere). */
    val drags = androidx.compose.runtime.mutableStateMapOf<String, Offset>()
    /** The song that was really playing on this phone a moment ago. A paused song never floats over your chat or games; it waits in Music. */
    val awake = mutableStateOf("")
    /** The song you closed the video for (on this phone only); it comes back for the next song or from Music. */
    val closed = mutableStateOf("")
}

/** Music's place for the video. The real player is drawn there by [PersistentYouTube]. */
@Composable
fun YouTubeSlot(modifier: Modifier) {
    DisposableEffect(Unit) { onDispose { YtHost.slot.value = null } }
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(Color.Black).border(1.5.dp, Pink.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
        .onGloballyPositioned { val b = it.boundsInRoot(); if (b != YtHost.slot.value) YtHost.slot.value = b })
}

/**
 * Lives in the app's frame (above every tab) while a YouTube song is loaded. One player that moves, so it never restarts.
 * Away from Music it's a small floating video with its own controls under it (no second music bar). Drag the controls to move it.
 */
@Composable
fun PersistentYouTube(st: ConnState, conn: RoomConn, onMusic: Boolean, hidden: Boolean, spot: String = "bottom", onOpen: () -> Unit) {
    val vid = st.watch.s("vid")
    if (vid.isEmpty() || !Logic.isYouTube(vid) || hidden) return
    val key = vid + "#" + st.watch.l("run")
    if (YtHost.closed.value == key) return
    val on = st.watch.b("playing")
    LaunchedEffect(key, on) { if (on) YtHost.awake.value = key else { delay(10_000); if (YtHost.awake.value == key) YtHost.awake.value = "" } } // just paused: a few seconds to press play again
    if (!on && !onMusic && YtHost.awake.value != key) return
    val ludo = spot == "ludo" // in its own strip above the table (see LudoFrame), so it never covers anything
    val slot by YtHost.slot
    val d = LocalDensity.current
    val scope = rememberCoroutineScope()
    val navBottom = WindowInsets.navigationBars.getBottom(d).toFloat()
    val imeBottom = WindowInsets.ime.getBottom(d).toFloat() // the keyboard: keep the video above it while you type
    val drag = YtHost.drags[spot] ?: Offset.Zero
    val statusTop = WindowInsets.statusBars.getTop(d).toFloat()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val W = constraints.maxWidth.toFloat(); val H = constraints.maxHeight.toFloat()
        val px = { v: Float -> with(d) { v.dp.toPx() } }
        val r = slot
        val docked = onMusic && r != null
        val fw = px(if (ludo) 112f else 164f); val fh = fw * 9f / 16f; val bar = px(36f)
        // default spot: bottom-right just above the tabs; your drag moves it (kept on screen)
        val floor = if (imeBottom > navBottom) H - imeBottom - px(64f) else H - navBottom - px(70f) // above the keyboard / the tabs
        // Chat and Music: top-right under the title (keeps the message box and the controls free); elsewhere bottom-right above the tabs
        val baseL = if (ludo) px(6f) else W - px(12f) - fw
        val baseT = if (ludo) statusTop + px(4f) else if (spot == "top") statusTop + px(84f) else H - navBottom - px(88f) - bar - fh
        val left = (baseL + drag.x).coerceIn(px(4f), W - fw - px(4f))
        val top = (baseT + drag.y).coerceIn(statusTop + px(6f), maxOf(statusTop + px(6f), floor - bar - fh))
        val rect = if (docked) r!! else Rect(left, top, left + fw, top + fh)
        val corner = if (docked) 14.dp else 12.dp
        Box(Modifier.offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }.size(with(d) { rect.width.toDp() }, with(d) { rect.height.toDp() })
            .clip(RoundedCornerShape(corner)).border(1.5.dp, Pink.copy(alpha = 0.8f), RoundedCornerShape(corner))) {
            YouTubeBox(st, conn) { YtHost.duration.floatValue = it }
            if (!docked) Box(Modifier.fillMaxSize().pointerInput(spot) { detectDragGestures { ch, amount -> ch.consume(); val o = YtHost.drags[spot] ?: Offset.Zero; YtHost.drags[spot] = Offset(o.x + amount.x, o.y + amount.y) } })
        }
        if (!docked) {
            val w = st.watch
            val playing = w.b("playing")
            fun act(vararg a: Pair<String, Any?>) = scope.launch { runCatching { conn.watchAct(*a) } }
            Row(
                Modifier.offset { IntOffset(rect.left.roundToInt(), (rect.bottom + px(3f)).roundToInt()) }.size(with(d) { fw.toDp() }, 32.dp)
                    .clip(RoundedCornerShape(16.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF5E1026), Color(0xFF5E1026)))).border(1.dp, Pink.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                    .pointerInput(spot) { detectDragGestures { ch, amount -> ch.consume(); val o = YtHost.drags[spot] ?: Offset.Zero; YtHost.drags[spot] = Offset(o.x + amount.x, o.y + amount.y) } },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                if (!ludo) Icon(Icons.Rounded.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(28.dp).clip(CircleShape).pressable { act("t" to "prev") }.padding(4.dp))
                Box(Modifier.size(26.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Ivory0, Ivory0))).pressable {
                    if (playing) act("t" to "pause", "pos" to Logic.watchPos(w, conn.now())) else act("t" to "play")
                }, contentAlignment = Alignment.Center) { Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play", tint = InkRed, modifier = Modifier.size(16.dp)) }
                Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(28.dp).clip(CircleShape).pressable { act("t" to "next") }.padding(4.dp))
                if (!ludo) Icon(Icons.Rounded.OpenInFull, "Open Music", tint = Color.White, modifier = Modifier.size(28.dp).clip(CircleShape).pressable(onClick = onOpen).padding(7.dp))
                Icon(Icons.Rounded.Close, "Close the video", tint = Color.White, modifier = Modifier.size(28.dp).clip(CircleShape).pressable { YtHost.closed.value = key }.padding(6.dp))
            }
        }
    }
}

/** The YouTube player: follows the shared play / pause / position. */
@Composable
private fun YouTubeBox(st: ConnState, conn: RoomConn, onDur: (Float) -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var player by remember { mutableStateOf<YouTubePlayer?>(null) }
    var loaded by remember { mutableStateOf("") }
    var second by remember { mutableFloatStateOf(0f) }
    var ytState by remember { mutableStateOf(PlayerConstants.PlayerState.UNKNOWN) }
    var lost by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val latest by rememberUpdatedState(st)
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        androidx.compose.runtime.key(lost) { AndroidView(factory = { c ->
            YouTubePlayerView(c).apply {
                guardWebViews { player = null; loaded = ""; lost++ }
                enableAutomaticInitialization = false
                lifecycle.addObserver(this)
                initialize(object : AbstractYouTubePlayerListener() {
                    override fun onReady(youTubePlayer: YouTubePlayer) { player = youTubePlayer }
                    override fun onCurrentSecond(youTubePlayer: YouTubePlayer, sec: Float) { second = sec }
                    override fun onVideoDuration(youTubePlayer: YouTubePlayer, duration: Float) { onDur(duration) }
                    override fun onStateChange(youTubePlayer: YouTubePlayer, state: PlayerConstants.PlayerState) {
                        ytState = state
                        val w = latest.watch
                        if (state == PlayerConstants.PlayerState.ENDED) conn.let { cn -> app.xoolo.arcade.Xoolo.scope.launch { runCatching { cn.watchAct("t" to "finished", "vid" to w.s("vid"), "run" to w.l("run")) } } }
                    }
                    override fun onError(youTubePlayer: YouTubePlayer, error: PlayerConstants.PlayerError) {
                        val w = latest.watch
                        app.xoolo.arcade.Xoolo.scope.launch { runCatching { conn.watchAct("t" to "finished", "vid" to w.s("vid"), "run" to w.l("run"), "error" to 1) } }
                    }
                }, IFramePlayerOptions.Builder(c).controls(0).rel(0).ivLoadPolicy(3).ccLoadPolicy(0).build())
            }
        }, modifier = Modifier.fillMaxSize(), onRelease = { v -> lifecycle.removeObserver(v); v.release() }) }
    }
    // follow the shared state
    val w = st.watch
    val vid = w.s("vid")
    val playing = w.b("playing")
    val run = w.l("run")
    LaunchedEffect(player, vid, run, playing, w.l("at")) {
        val pl = player ?: return@LaunchedEffect
        val expected = Logic.watchPos(w, conn.now()).toFloat()
        if (loaded != "$vid#$run") {
            loaded = "$vid#$run"
            if (playing) pl.loadVideo(vid, expected) else pl.cueVideo(vid, expected)
            return@LaunchedEffect
        }
        if (abs(second - expected) > 2.5f) pl.seekTo(expected)
        if (playing) pl.play() else pl.pause()
    }
    // drift check while playing
    LaunchedEffect(player, playing) {
        while (playing && player != null) {
            delay(4000)
            val e = Logic.watchPos(latest.watch, conn.now()).toFloat()
            if (ytState == PlayerConstants.PlayerState.PLAYING && abs(second - e) > 2.5f) player?.seekTo(e)
        }
    }
    DisposableEffect(Unit) { onDispose { player = null } }
}

