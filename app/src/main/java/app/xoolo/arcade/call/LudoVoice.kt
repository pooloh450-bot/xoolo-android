package app.xoolo.arcade.call

import app.xoolo.arcade.core.b
import app.xoolo.arcade.core.o
import app.xoolo.arcade.core.s
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject

/** One voice connection between the two phones. */
interface VoiceLink {
    /** "connecting" "connected" "disconnected" "failed" "closed" */
    val state: StateFlow<String>
    fun start()
    fun mic(on: Boolean)
    fun close()
}

/**
 * Talking while you play Ludo (2 players).
 *  - Your microphone is off each time you sit down, and off again when you leave the table, the app or start a call.
 *  - The voices connect when the first of you turns a microphone on, and stay connected, so mute and unmute are instant.
 *  - You hear the other one even while your own microphone is off.
 * Who connects to whom: both phones tell the server a short random number; the two numbers together name the connection.
 * If either phone comes back with a new number, both throw the old connection away and make the same new one.
 *
 * Everything here runs on one thread (Main in the app).
 */
class LudoVoice(
    private val seat: Int,
    private val scope: CoroutineScope,
    private val post: suspend (Array<out Pair<String, Any?>>) -> JsonObject,
    private val make: (cid: String, caller: Boolean) -> VoiceLink,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
    private val number: () -> String = { (1..4).map { "abcdefghijklmnopqrstuvwxyz0123456789".random() }.joinToString("") },
) {
    /** [mic] yours is on, [her] the other's is on, [here] the other is at the table, [live] the voices are connected, [trouble] several tries failed */
    data class Ui(val mic: Boolean = false, val her: Boolean = false, val here: Boolean = false, val live: Boolean = false, val trouble: Boolean = false)
    val ui = MutableStateFlow(Ui())

    private var sid = number()
    private var mic = false
    private var peerSid = ""
    private var peerMic = false
    private var peerAt = 0L
    private var link: VoiceLink? = null
    private var linkId = ""
    private var badSince = 0L
    private var fails = 0
    private var watch: Job? = null
    private var loop: Job? = null
    private var stopped = false
    private val nudge = Channel<Unit>(Channel.CONFLATED)

    fun begin() {
        if (loop != null || stopped) return
        loop = scope.launch {
            while (isActive) {
                beat()
                withTimeoutOrNull(if (link != null || mic) 2000L else 3000L) { nudge.receive() }
            }
        }
    }

    fun setMic(on: Boolean) {
        if (stopped || mic == on) return
        mic = on
        link?.mic(on) // at once; the server and the other phone's picture follow
        show()
        nudge.trySend(Unit)
    }

    /** Leaves the table: microphone off, connection gone. [bye] tells the server (it would notice by itself in ten seconds). */
    fun stop(bye: (Array<out Pair<String, Any?>>) -> Unit = {}) {
        if (stopped) return
        stopped = true; mic = false
        loop?.cancel(); unlink()
        ui.value = Ui()
        bye(arrayOf("what" to "leave", "sid" to sid))
    }

    private suspend fun beat() {
        val r = try { post(arrayOf("what" to "here", "sid" to sid, "mic" to mic)) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { check(); show(); return } // no internet for a moment: keep what we have
        if (stopped) return
        val p = r.o("peer")
        if (p != null) { peerSid = p.s("sid"); peerMic = p.b("mic"); peerAt = clock() }
        else {
            peerMic = false
            // gone. If we still hear each other, the server only missed a beat or two: give it a little while
            if (link?.state?.value != "connected" || clock() - peerAt > 20_000) { unlink(); peerSid = ""; fails = 0 }
        }
        if (peerSid.isNotEmpty() && p != null) {
            val id = if (seat == 0) sid + peerSid else peerSid + sid
            if (link != null && linkId != id) unlink()
            if (link == null && (mic || peerMic)) connect(id)
        }
        check(); show()
    }

    private fun connect(id: String) {
        linkId = id; badSince = clock()
        val l = make(id, seat == 0)
        link = l
        l.mic(mic)
        watch = scope.launch { l.state.collect { v ->
            if (link !== l) return@collect
            if (v == "connected") { badSince = 0; fails = 0 } else if (badSince == 0L) badSince = clock()
            show()
        } }
        l.start()
    }

    /** One phone (the first player's) decides that a connection is stuck and starts a new one; the other follows. */
    private fun check() {
        if (link == null || badSince == 0L || clock() - badSince < 15_000) return
        fails++; badSince = clock()
        if (seat == 0) { unlink(); sid = number(); nudge.trySend(Unit) }
    }

    private fun unlink() { watch?.cancel(); watch = null; val l = link; link = null; linkId = ""; badSince = 0; l?.close() }

    private fun show() {
        if (stopped) return
        val live = link?.state?.value == "connected"
        ui.value = Ui(mic, peerMic, peerSid.isNotEmpty(), live, !live && fails >= 2)
    }
}
