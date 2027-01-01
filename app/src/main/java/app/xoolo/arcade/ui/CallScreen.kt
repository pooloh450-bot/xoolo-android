package app.xoolo.arcade.ui

import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.pointer.pointerInput
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import app.xoolo.arcade.call.CallEngine
import app.xoolo.arcade.core.ConnState
import app.xoolo.arcade.core.Logic
import app.xoolo.arcade.core.i
import app.xoolo.arcade.core.jo
import app.xoolo.arcade.core.l
import app.xoolo.arcade.core.o
import app.xoolo.arcade.core.s
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

/** Mounted once over the whole app: rings, answers and shows the call — for calls from the website too. */
@Composable
fun CallOverlay(st: ConnState) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val call = st.room.o("call")
    val id = call.s("id")
    val mine = call != null && call.i("from") == st.seat
    val live = call.s("state") == "live"
    val video = call.s("kind") == "video"
    var engine by remember { mutableStateOf<CallEngine?>(null) }
    var permTick by remember { mutableStateOf(0) }
    val end: () -> Unit = { scope.launch { runCatching { nav.conn.act(jo("t" to "call", "do" to "end", "id" to id)) } } }
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.any { !it }) { nav.toast("Allow the microphone${if (video) " and camera" else ""} to call"); end() } else permTick++
    }
    fun hasPerms() = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED &&
        (!video || ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)

    val answer by app.xoolo.arcade.Xoolo.answerAt.collectAsState()
    LaunchedEffect(id, answer, live, mine) {
        if (call == null || mine || live || answer == 0L || android.os.SystemClock.elapsedRealtime() - answer > 40_000) return@LaunchedEffect
        app.xoolo.arcade.Xoolo.answerAt.value = 0L
        scope.launch { try { nav.conn.act(jo("t" to "call", "do" to "accept", "id" to id)) } catch (ex: Exception) { nav.toast(ex.message ?: "This call has ended") } }
    }
    // ring (incoming: the phone's ringtone + vibration; outgoing: a soft tone)
    DisposableEffect(id, call.s("state"), mine) {
        var ring: Ringtone? = null; var tone: ToneGenerator? = null
        val vib = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        if (call != null && !live) {
            if (!mine) {
                ring = runCatching { RingtoneManager.getRingtone(ctx, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)) }.getOrNull()
                ring?.audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                if (Build.VERSION.SDK_INT >= 28) ring?.isLooping = true
                ring?.play()
                runCatching { vib?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400, 1500), 0)) }
            } else tone = runCatching { ToneGenerator(AudioManager.STREAM_VOICE_CALL, 60).also { it.startTone(ToneGenerator.TONE_SUP_RINGTONE) } }.getOrNull()
        }
        onDispose { ring?.stop(); tone?.stopTone(); tone?.release(); runCatching { vib?.cancel() } }
    }
    // start / stop the WebRTC side (the caller starts at once; the one called starts on answer)
    LaunchedEffect(id, live, permTick) {
        if (call == null) return@LaunchedEffect
        if (engine == null && (mine || live)) {
            if (!hasPerms()) { perms.launch(if (video) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA) else arrayOf(Manifest.permission.RECORD_AUDIO)); return@LaunchedEffect }
            val e = CallEngine(ctx.applicationContext, nav.conn, id, video, mine)
            engine = e
            try { e.start() } catch (ex: Exception) { nav.toast(ex.message ?: "The call couldn’t start"); end() }
        }
    }
    DisposableEffect(id) { onDispose { engine?.close(); engine = null } }
    if (call == null) return

    BackHandler { /* stay on the call screen; hang up with the red button */ }
    val view = LocalView.current
    DisposableEffect(view) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    val e = engine
    val noState = remember { kotlinx.coroutines.flow.MutableStateFlow("new") }
    val noVideo = remember { kotlinx.coroutines.flow.MutableStateFlow<VideoTrack?>(null) }
    val rtc by (e?.state ?: noState).collectAsState()
    val remote by (e?.remoteVideo ?: noVideo).collectAsState()
    var now by remember { mutableLongStateOf(nav.conn.now()) }
    LaunchedEffect(live) { while (live) { now = nav.conn.now(); delay(1000) } }
    var muted by remember(id) { mutableStateOf(false) }
    var camOff by remember(id) { mutableStateOf(false) }
    var speaker by remember(id) { mutableStateOf(video) }
    val incoming = !mine && !live
    val status = when {
        !live -> if (mine) "Calling…" else if (video) "Video call" else "Voice call"
        rtc == "connected" -> Logic.fmtSecs(((now - call.l("live")) / 1000.0).coerceAtLeast(0.0))
        rtc == "disconnected" || rtc == "failed" -> "Reconnecting…"
        else -> "Connecting…"
    }
    val partner = st.partner
    XTheme(NeonDark) {
        val p = pal
        val seen = video && e != null && remote != null && rtc == "connected"
        // a ring of both lights round your love, moving like a voice while you talk
        LightOver("call")
        LaunchedEffect(rtc, live) { Lights.call(if (live && rtc == "connected") 2 else 1) }
        DisposableEffect(Unit) { onDispose { Lights.call(0) } }
        val floating = Logic.isYouTube(st.watch.s("vid"))
        Box(Modifier.fillMaxSize().pointerInput(Unit) {}.background(if (seen || floating) p.ink else Color.Transparent)) {
            if (video && e != null && remote != null && rtc == "connected") VideoView(e, remote, mirror = false, Modifier.fillMaxSize())
            else {
                Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("My love", style = capD(34f)); Text(status, style = TD.body.copy(fontSize = 17.sp), color = Ink20, modifier = Modifier.padding(top = 8.dp))
                }
                Box(Modifier.align(androidx.compose.ui.BiasAlignment(0f, -0.06f)).size(148.dp).lightPlace("face"), contentAlignment = Alignment.Center) {
                    val face = partner.s("photo").takeIf { it.isNotEmpty() }?.let { nav.conn.mediaUrl(it) }
                    if (face == null) Orb(st.myRole != "her-man", 148.dp, on = true) else Box(Modifier.size(148.dp).clip(CircleShape)) { PrivateImage(face, Modifier.fillMaxSize()) }
                }
            }
            if (video && e?.localVideo != null && !camOff) Box(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(14.dp).width(110.dp).height(160.dp).clip(RoundedCornerShape(16.dp))) {
                VideoView(e, e.localVideo, mirror = true, Modifier.fillMaxSize())
            }
            if (seen) Row(Modifier.align(Alignment.TopStart).statusBarsPadding().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(status, style = TD.head, color = p.text)
            }
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 30.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                if (incoming) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        SwipeToAnswer(video) {
                            scope.launch { try { nav.conn.act(jo("t" to "call", "do" to "accept", "id" to id)) } catch (ex: Exception) { nav.toast(ex.message ?: "This call has ended") } }
                        }
                        Spacer(Modifier.height(22.dp))
                        CallBtn(Icons.Rounded.CallEnd, "Decline", Color(0xFFFF4D4D)) { end() }
                    }
                } else {
                    CallBtn(if (muted) Icons.Rounded.MicOff else Icons.Rounded.Mic, if (muted) "Unmute" else "Mute", if (muted) p.accent else p.surf3) { muted = !muted; e?.mute(muted) }
                    if (video) CallBtn(if (camOff) Icons.Rounded.VideocamOff else Icons.Rounded.Videocam, if (camOff) "Camera on" else "Camera off", if (camOff) p.accent else p.surf3) { camOff = !camOff; e?.camera(!camOff) }
                    if (video) CallBtn(Icons.Rounded.Cameraswitch, "Flip camera", p.surf3) { e?.flip() }
                    else CallBtn(Icons.Rounded.VolumeUp, if (speaker) "Speaker off" else "Speaker on", if (speaker) p.accent else p.surf3) { speaker = !speaker; e?.speaker(speaker) }
                    CallBtn(Icons.Rounded.CallEnd, "End call", Color(0xFFFF4D4D)) { end() }
                }
            }
        }
    }
}

/** Incoming call: drag the green circle to the right to answer (a pocket can't answer it by accident). */
@Composable
private fun SwipeToAnswer(video: Boolean, onAnswer: () -> Unit) {
    val width = 300.dp; val knob = 68.dp; val pad = 6.dp
    val max = with(androidx.compose.ui.platform.LocalDensity.current) { (width - knob - pad * 2).toPx() }
    val x = remember { androidx.compose.animation.core.Animatable(0f) }
    val scope = rememberCoroutineScope()
    var sent by remember { mutableStateOf(false) }
    val answer by androidx.compose.runtime.rememberUpdatedState(onAnswer)
    Box(
        Modifier.width(width).height(knob + pad * 2).clip(CircleShape).background(Color(0x33FFFFFF))
            .semantics { onClick(label = "Answer") { answer(); true } }
            .padding(pad),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text("Swipe to answer  \u203A\u203A", style = TD.head, color = Color.White, modifier = Modifier.align(Alignment.Center).padding(start = 44.dp).graphicsLayer { alpha = 1f - (x.value / max).coerceIn(0f, 1f) })
        Box(
            Modifier.offset { androidx.compose.ui.unit.IntOffset(x.value.toInt(), 0) }.size(knob).clip(CircleShape).background(Color(0xFF30A46C))
                .pointerInput(max) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (x.value > max * 0.75f && !sent) { sent = true; scope.launch { x.animateTo(max); answer(); delay(2500); sent = false; x.animateTo(0f) } }
                            else scope.launch { x.animateTo(0f) }
                        },
                        onDragCancel = { scope.launch { x.animateTo(0f) } },
                    ) { change, d -> change.consume(); if (!sent) scope.launch { x.snapTo((x.value + d).coerceIn(0f, max)) } }
                },
            contentAlignment = Alignment.Center,
        ) { Icon(if (video) Icons.Rounded.Videocam else Icons.Rounded.Call, null, tint = Color.White, modifier = Modifier.size(30.dp)) }
    }
}

@Composable
private fun CallBtn(icon: ImageVector, label: String, bg: Color, onClick: () -> Unit) {
    Box(Modifier.size(if (bg == Color(0xFFFF4D4D) || bg == Color(0xFF30A46C)) 76.dp else 60.dp).clip(CircleShape).background(bg).pressable(onClick = onClick), contentAlignment = Alignment.Center) { Icon(icon, label, tint = if (bg == Gold0) InkRed else Color.White, modifier = Modifier.size(30.dp)) }
}

@Composable
private fun VideoView(e: CallEngine, track: VideoTrack?, mirror: Boolean, modifier: Modifier) {
    val ctx = LocalContext.current
    val view = remember(e) { SurfaceViewRenderer(ctx).apply { init(e.egl.eglBaseContext, null); setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL); setEnableHardwareScaler(true); if (mirror) setZOrderMediaOverlay(true) } }
    DisposableEffect(track, view) {
        view.setMirror(mirror)
        track?.addSink(view)
        onDispose { runCatching { track?.removeSink(view) } }
    }
    DisposableEffect(view) { onDispose { runCatching { view.release() } } }
    AndroidView({ view }, modifier)
}

/** The two call buttons for the chat header. */
@Composable
fun CallButtons(st: ConnState) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    if (st.players.size < 2) return
    val busy = st.room.o("call") != null
    val start: (String) -> Unit = { kind -> scope.launch { try { nav.conn.act(jo("t" to "call", "do" to "start", "kind" to kind)) } catch (e: Exception) { nav.toast(e.message ?: "Couldn’t call") } } }
    Row {
        Ic(app.xoolo.arcade.R.drawable.i_call, "Voice call", tint = if (busy) pal.text3 else pal.text, enabled = !busy) { start("audio") }
        Ic(app.xoolo.arcade.R.drawable.i_vid, "Video call", tint = if (busy) pal.text3 else pal.text, enabled = !busy) { start("video") }
    }
}
