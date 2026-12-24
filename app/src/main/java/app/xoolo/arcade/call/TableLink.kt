package app.xoolo.arcade.call

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import app.xoolo.arcade.core.RoomConn
import app.xoolo.arcade.core.a
import app.xoolo.arcade.core.asObj
import app.xoolo.arcade.core.i
import app.xoolo.arcade.core.jo
import app.xoolo.arcade.core.objs
import app.xoolo.arcade.core.s
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpSender
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.AudioDeviceModule
import org.webrtc.audio.JavaAudioDeviceModule

/**
 * The voices at the Ludo table, phone to phone (WebRTC, sound only). Separate from CallEngine on purpose: normal calls stay exactly as they were.
 * Muted = there is no microphone track on the line at all, so the phone really stops recording (its green microphone dot goes out).
 */
class TableLink(ctx: Context, private val conn: RoomConn, private val cid: String, private val caller: Boolean) : VoiceLink {
    override val state = MutableStateFlow("connecting")

    private val ctx = ctx.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val am = this.ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var adm: AudioDeviceModule? = null
    private var factory: PeerConnectionFactory? = null
    private var pc: PeerConnection? = null
    private var sender: RtpSender? = null
    private var source: AudioSource? = null
    private var track: AudioTrack? = null
    private var micOn = false
    private var closed = false
    private var gotRemote = false
    private var sound = false
    private val waiting = ArrayList<IceCandidate>()
    private val out = ArrayList<JsonObject>()

    override fun start() {
        soundOn()
        scope.launch {
            val ice = iceServers()
            if (closed) return@launch
            try { open(ice) } catch (_: Exception) { state.value = "failed"; return@launch }
            launch { while (isActive) { push(); delay(250) } }
            while (isActive) { take(); delay(if (state.value == "connected") 2500L else 450L) }
        }
    }

    private fun open(ice: List<PeerConnection.IceServer>) {
        CallEngine.initFactory(ctx)
        val m = JavaAudioDeviceModule.builder(ctx).setUseHardwareAcousticEchoCanceler(true).setUseHardwareNoiseSuppressor(true).createAudioDeviceModule()
        adm = m
        val f = PeerConnectionFactory.builder().setAudioDeviceModule(m).createPeerConnectionFactory()
        factory = f
        val cfg = PeerConnection.RTCConfiguration(ice).apply { sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN; continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY }
        val p = f.createPeerConnection(cfg, observer) ?: throw IllegalStateException("no connection")
        pc = p
        if (caller) {
            // one line for sound in both directions from the start, so a microphone can come and go without a new offer
            sender = p.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO, RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_RECV, listOf("ludo"))).sender
            applyMic()
            offer(false)
        }
    }

    override fun mic(on: Boolean) { micOn = on; if (!closed) applyMic() }

    private fun applyMic() {
        val s = sender ?: return; val f = factory ?: return
        if (micOn) {
            val t = track ?: f.createAudioTrack("ludo0", (source ?: f.createAudioSource(MediaConstraints()).also { source = it })).also { track = it }
            t.setEnabled(true); s.setTrack(t, false)
        } else { track?.setEnabled(false); s.setTrack(null, false) }
    }

    // ---- offer, answer and addresses travel through the server's small queue, like in a call ----
    private fun offer(restart: Boolean) {
        val p = pc ?: return
        val mc = MediaConstraints().apply { if (restart) mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true")) }
        p.createOffer(made { sdp -> pc?.setLocalDescription(set { send(jo("t" to "offer", "sdp" to sdp.description)) }, sdp) }, mc)
    }

    private fun answer() {
        val p = pc ?: return
        // the caller's sound line: open our side of it too, and put our microphone on it if it is on
        p.transceivers.firstOrNull { it.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO }?.let { it.setDirection(RtpTransceiver.RtpTransceiverDirection.SEND_RECV); sender = it.sender }
        applyMic()
        p.createAnswer(made { sdp -> pc?.setLocalDescription(set { send(jo("t" to "answer", "sdp" to sdp.description)) }, sdp) }, MediaConstraints())
    }

    private fun send(m: JsonObject) { synchronized(out) { out += m } }

    private suspend fun push() {
        val batch = synchronized(out) { if (out.isEmpty()) return; ArrayList(out).also { out.clear() } }
        try { conn.post("rtc", "what" to "send", "cid" to cid, "msgs" to batch, timeoutMs = 10_000) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { synchronized(out) { out.addAll(0, batch) }; delay(500) }
    }

    private suspend fun take() {
        val msgs = try { conn.post("rtc", "what" to "take", "cid" to cid, timeoutMs = 10_000).a("msgs").objs() } catch (e: CancellationException) { throw e } catch (_: Exception) { return }
        val p = pc ?: return
        for (m in msgs) when (m.s("t")) {
            "offer" -> if (!caller) p.setRemoteDescription(set { remote(); answer() }, SessionDescription(SessionDescription.Type.OFFER, m.s("sdp")))
            "answer" -> if (caller && p.signalingState() == PeerConnection.SignalingState.HAVE_LOCAL_OFFER) p.setRemoteDescription(set { remote() }, SessionDescription(SessionDescription.Type.ANSWER, m.s("sdp")))
            "ice" -> {
                val c = m["c"].asObj() ?: continue
                val k = IceCandidate(c.s("sdpMid"), c.i("sdpMLineIndex"), c.s("candidate"))
                if (k.sdp.isEmpty()) continue
                if (gotRemote) p.addIceCandidate(k) else waiting += k
            }
        }
    }

    private fun remote() { gotRemote = true; val p = pc ?: return; waiting.forEach { p.addIceCandidate(it) }; waiting.clear() }

    private suspend fun iceServers(): List<PeerConnection.IceServer> {
        val list = try { conn.post("ice", timeoutMs = 8000).a("iceServers").objs() } catch (e: CancellationException) { throw e } catch (_: Exception) { listOf(jo("urls" to "stun:stun.l.google.com:19302")) }
        return list.mapNotNull { o ->
            val urls = when (val u = o["urls"]) { is JsonArray -> u.mapNotNull { (it as? JsonPrimitive)?.content }; is JsonPrimitive -> listOf(u.content); else -> emptyList() }
            if (urls.isEmpty()) null
            else PeerConnection.IceServer.builder(urls).apply { o.s("username").takeIf { it.isNotEmpty() }?.let { setUsername(it) }; o.s("credential").takeIf { it.isNotEmpty() }?.let { setPassword(it) } }.createIceServer()
        }
    }

    /** WebRTC answers on its own thread; everything of ours happens on Main, and never after [close]. */
    private fun main(block: () -> Unit) { scope.launch { if (!closed) block() } }
    private fun made(ok: (SessionDescription) -> Unit): SdpObserver = object : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) { if (sdp != null) main { ok(sdp) } }
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) { main { state.value = "failed" } }
        override fun onSetFailure(error: String?) {}
    }
    private fun set(ok: () -> Unit): SdpObserver = object : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) {}
        override fun onSetSuccess() { main(ok) }
        override fun onCreateFailure(error: String?) {}
        override fun onSetFailure(error: String?) { main { state.value = "failed" } }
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
        override fun onAddTrack(r: RtpReceiver?, s: Array<out MediaStream>?) {}
        override fun onConnectionChange(s: PeerConnection.PeerConnectionState?) {
            val v = when (s) {
                PeerConnection.PeerConnectionState.CONNECTED -> "connected"
                PeerConnection.PeerConnectionState.DISCONNECTED -> "disconnected"
                PeerConnection.PeerConnectionState.FAILED -> "failed"
                else -> return
            }
            main { state.value = v; if (v == "failed" && caller) offer(true) }
        }
    }

    // ---- where the sound comes out: earphones if there are any, otherwise the loudspeaker (you are looking at the board) ----
    private val plugged = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(d: Array<out AudioDeviceInfo>?) = route()
        override fun onAudioDevicesRemoved(d: Array<out AudioDeviceInfo>?) = route()
    }

    private fun soundOn() { sound = true; am.mode = AudioManager.MODE_IN_COMMUNICATION; am.registerAudioDeviceCallback(plugged, null) ; route() }

    @Suppress("DEPRECATION")
    private fun route() {
        if (!sound) return
        runCatching {
            if (Build.VERSION.SDK_INT >= 31) {
                val all = am.availableCommunicationDevices
                val best = EARS.firstNotNullOfOrNull { t -> all.firstOrNull { it.type == t } } ?: all.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                if (best != null && am.communicationDevice?.id != best.id) am.setCommunicationDevice(best)
            } else {
                val all = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.type }
                val blue = AudioDeviceInfo.TYPE_BLUETOOTH_SCO in all
                am.isSpeakerphoneOn = all.none { it in EARS }
                if (blue) { am.startBluetoothSco(); am.isBluetoothScoOn = true }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun soundOff() {
        if (!sound) return
        sound = false
        runCatching { am.unregisterAudioDeviceCallback(plugged) }
        runCatching {
            if (Build.VERSION.SDK_INT >= 31) am.clearCommunicationDevice()
            else { if (am.isBluetoothScoOn) { am.isBluetoothScoOn = false; am.stopBluetoothSco() }; am.isSpeakerphoneOn = false }
        }
        am.mode = AudioManager.MODE_NORMAL
    }

    override fun close() {
        if (closed) return
        closed = true
        scope.cancel()
        runCatching { sender?.setTrack(null, false) }; sender = null
        runCatching { pc?.close(); pc?.dispose() }; pc = null
        runCatching { track?.dispose() }; track = null
        runCatching { source?.dispose() }; source = null
        runCatching { factory?.dispose() }; factory = null
        runCatching { adm?.release() }; adm = null
        soundOff()
        state.value = "closed"
    }

    private companion object {
        val EARS = listOf(26 /* TYPE_BLE_HEADSET */, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET)
    }
}
