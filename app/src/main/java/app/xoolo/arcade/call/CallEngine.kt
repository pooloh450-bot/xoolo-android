package app.xoolo.arcade.call

import android.content.Context
import android.media.AudioManager
import app.xoolo.arcade.core.RoomConn
import app.xoolo.arcade.core.a
import app.xoolo.arcade.core.asObj
import app.xoolo.arcade.core.i
import app.xoolo.arcade.core.jo
import app.xoolo.arcade.core.objs
import app.xoolo.arcade.core.s
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule

/**
 * Voice & video calls, phone to phone (WebRTC) — the same protocol as the website's Call.tsx,
 * so the app can call the website and the website can call the app.
 * The room says who is calling; offers / answers / ICE travel through the server's tiny queue (op "rtc").
 */
class CallEngine(private val ctx: Context, private val conn: RoomConn, val callId: String, val video: Boolean, private val caller: Boolean) {
    /** "new" "connecting" "connected" "disconnected" "failed" "closed" */
    val state = MutableStateFlow("new")
    val remoteVideo = MutableStateFlow<VideoTrack?>(null)
    var localVideo: VideoTrack? = null; private set
    val egl: EglBase = EglBase.create()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var factory: PeerConnectionFactory? = null
    private var pc: PeerConnection? = null
    private var audio: AudioTrack? = null
    private var capturer: CameraVideoCapturer? = null
    private var surface: SurfaceTextureHelper? = null
    private var vsource: VideoSource? = null
    private val out = ArrayList<JsonObject>()
    private val pendingIce = ArrayList<IceCandidate>()
    private var gotRemote = false
    private var closed = false
    private var front = true
    private var loops: Job? = null
    private val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    suspend fun start() {
        initFactory(ctx)
        val f = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
            .setAudioDeviceModule(JavaAudioDeviceModule.builder(ctx).setUseHardwareAcousticEchoCanceler(true).setUseHardwareNoiseSuppressor(true).createAudioDeviceModule())
            .createPeerConnectionFactory()
        factory = f
        val ice = iceServers()
        if (closed) return // hung up while fetching ICE servers (close() already disposed the factory)
        val cfg = PeerConnection.RTCConfiguration(ice).apply { sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN; continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY }
        val p = f.createPeerConnection(cfg, observer) ?: throw IllegalStateException("Couldn’t start the call")
        pc = p
        audio = f.createAudioTrack("a0", f.createAudioSource(MediaConstraints())).also { p.addTrack(it, listOf("s0")) }
        if (video) startCamera(f)?.let { p.addTrack(it, listOf("s0")) }
        am.mode = AudioManager.MODE_IN_COMMUNICATION
        @Suppress("DEPRECATION") run { am.isSpeakerphoneOn = video }
        loops = scope.launch {
            launch { while (isActive && !closed) { push(); delay(250) } }
            launch { while (isActive && !closed) { take(); delay(450) } }
        }
        if (caller) createOffer(false)
        state.value = "connecting"
    }

    private fun startCamera(f: PeerConnectionFactory): VideoTrack? {
        val en = Camera2Enumerator(ctx)
        val name = en.deviceNames.firstOrNull { en.isFrontFacing(it) } ?: en.deviceNames.firstOrNull() ?: return null
        val cap = en.createCapturer(name, null) ?: return null
        val helper = SurfaceTextureHelper.create("cam", egl.eglBaseContext)
        val src = f.createVideoSource(false)
        cap.initialize(helper, ctx, src.capturerObserver)
        cap.startCapture(1280, 720, 30)
        capturer = cap; surface = helper; vsource = src
        return f.createVideoTrack("v0", src).also { localVideo = it }
    }

    private suspend fun iceServers(): List<PeerConnection.IceServer> {
        val list = try { conn.post("ice", timeoutMs = 8000).a("iceServers").objs() } catch (_: Exception) { listOf(jo("urls" to "stun:stun.l.google.com:19302")) }
        return list.mapNotNull { o ->
            val urls = when (val u = o["urls"]) { is JsonArray -> u.mapNotNull { (it as? JsonPrimitive)?.content }; is JsonPrimitive -> listOf(u.content); else -> emptyList() }
            if (urls.isEmpty()) null
            else PeerConnection.IceServer.builder(urls).apply { o.s("username").takeIf { it.isNotEmpty() }?.let { setUsername(it) }; o.s("credential").takeIf { it.isNotEmpty() }?.let { setPassword(it) } }.createIceServer()
        }
    }

    private fun send(m: JsonObject) { synchronized(out) { out += m } }

    private suspend fun push() {
        val batch = synchronized(out) { if (out.isEmpty()) return; ArrayList(out).also { out.clear() } }
        try { conn.post("rtc", "what" to "send", "cid" to callId, "msgs" to batch, timeoutMs = 10_000) }
        catch (_: Exception) { synchronized(out) { out.addAll(0, batch) } }
    }

    private suspend fun take() {
        val msgs = try { conn.post("rtc", "what" to "take", "cid" to callId, timeoutMs = 10_000).a("msgs").objs() } catch (_: Exception) { return }
        val p = pc ?: return
        for (m in msgs) when (m.s("t")) {
            "offer" -> if (!caller) {
                p.setRemoteDescription(Sdp { gotRemote = true; drainIce(); if (!caller) answer() }, SessionDescription(SessionDescription.Type.OFFER, m.s("sdp")))
            }
            "answer" -> if (caller && p.signalingState() == PeerConnection.SignalingState.HAVE_LOCAL_OFFER) {
                p.setRemoteDescription(Sdp { gotRemote = true; drainIce() }, SessionDescription(SessionDescription.Type.ANSWER, m.s("sdp")))
            }
            "ice" -> {
                val c = m["c"].asObj() ?: continue
                val cand = IceCandidate(c.s("sdpMid"), c.i("sdpMLineIndex"), c.s("candidate"))
                if (cand.sdp.isEmpty()) continue
                if (gotRemote) p.addIceCandidate(cand) else synchronized(pendingIce) { pendingIce += cand }
            }
        }
    }

    private fun drainIce() { val p = pc ?: return; synchronized(pendingIce) { pendingIce.forEach { p.addIceCandidate(it) }; pendingIce.clear() } }

    private fun createOffer(restart: Boolean) {
        val p = pc ?: return
        val mc = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (video) "true" else "false"))
            if (restart) mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
        }
        p.createOffer(object : Sdp() {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                if (sdp == null) return
                p.setLocalDescription(Sdp { send(jo("t" to "offer", "sdp" to sdp.description)) }, sdp)
            }
        }, mc)
    }

    private fun answer() {
        val p = pc ?: return
        p.createAnswer(object : Sdp() {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                if (sdp == null) return
                p.setLocalDescription(Sdp { send(jo("t" to "answer", "sdp" to sdp.description)) }, sdp)
            }
        }, MediaConstraints())
    }

    private val observer = object : PeerConnection.Observer {
        override fun onSignalingChange(s: PeerConnection.SignalingState?) {}
        override fun onIceConnectionChange(s: PeerConnection.IceConnectionState?) {}
        override fun onIceConnectionReceivingChange(b: Boolean) {}
        override fun onIceGatheringChange(s: PeerConnection.IceGatheringState?) {}
        override fun onIceCandidate(c: IceCandidate?) { if (c != null) send(jo("t" to "ice", "c" to jo("candidate" to c.sdp, "sdpMid" to c.sdpMid, "sdpMLineIndex" to c.sdpMLineIndex))) }
        override fun onIceCandidatesRemoved(c: Array<out IceCandidate>?) {}
        override fun onAddStream(s: MediaStream?) {}
        override fun onRemoveStream(s: MediaStream?) {}
        override fun onDataChannel(d: DataChannel?) {}
        override fun onRenegotiationNeeded() {}
        override fun onAddTrack(r: org.webrtc.RtpReceiver?, s: Array<out MediaStream>?) {}
        override fun onConnectionChange(s: PeerConnection.PeerConnectionState?) {
            val v = when (s) { PeerConnection.PeerConnectionState.CONNECTED -> "connected"; PeerConnection.PeerConnectionState.DISCONNECTED -> "disconnected"; PeerConnection.PeerConnectionState.FAILED -> "failed"; PeerConnection.PeerConnectionState.CLOSED -> "closed"; else -> "connecting" }
            scope.launch { state.value = v; if (v == "failed" && caller && !closed) createOffer(true) }
        }
        override fun onTrack(t: RtpTransceiver?) {
            val tr = t?.receiver?.track()
            if (tr is VideoTrack) scope.launch { remoteVideo.value = tr }
        }
    }

    fun mute(on: Boolean) { audio?.setEnabled(!on) }
    fun camera(on: Boolean) { localVideo?.setEnabled(on) }
    @Suppress("DEPRECATION") fun speaker(on: Boolean) { am.isSpeakerphoneOn = on }
    fun flip() { front = !front; capturer?.switchCamera(null) }

    fun close() {
        if (closed) return
        closed = true
        loops?.cancel()
        try { capturer?.stopCapture() } catch (_: Exception) { }
        capturer?.dispose(); surface?.dispose()
        try { pc?.close() } catch (_: Exception) { }
        pc?.dispose(); pc = null
        vsource?.dispose(); factory?.dispose(); factory = null
        try { egl.release() } catch (_: Exception) { }
        am.mode = AudioManager.MODE_NORMAL
        @Suppress("DEPRECATION") run { am.isSpeakerphoneOn = false }
        scope.cancel()
        state.value = "closed"
    }

    companion object {
        @Volatile private var inited = false
        fun initFactory(ctx: Context) {
            if (inited) return
            PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(ctx.applicationContext).createInitializationOptions())
            inited = true
        }
    }
}

/** SdpObserver with empty defaults; pass a block to run on success of set*Description. */
private open class Sdp(private val onSet: (() -> Unit)? = null) : SdpObserver {
    override fun onCreateSuccess(sdp: SessionDescription?) {}
    override fun onSetSuccess() { onSet?.invoke() }
    override fun onCreateFailure(error: String?) {}
    override fun onSetFailure(error: String?) {}
}
