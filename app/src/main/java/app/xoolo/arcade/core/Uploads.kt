package app.xoolo.arcade.core

import kotlinx.serialization.json.JsonObject
import java.util.Base64

/** PIN lock and signing the app into your existing seat. */
class Auth(private val api: Api) {
    data class PinStatus(val hasPin: Boolean, val len: Int, val unlocked: Boolean)

    suspend fun pinStatus(): PinStatus {
        val r = api.call("pin/status")
        return PinStatus(r.b("hasPin"), r.i("len", 4), r.b("unlocked"))
    }

    /** Returns null when correct, otherwise the message to show (wrong PIN, wait…). */
    suspend fun verifyPin(pin: String, deviceId: String): String? = try {
        api.call("pin/verify", jo("pin" to pin, "dev" to deviceId)); null
    } catch (e: ApiError) {
        if (e.code == "bad_pin") { val left = e.data.i("left", -1); if (left in 1..3) "Wrong PIN · $left left" else "Wrong PIN" } else e.message ?: "Couldn’t check the PIN"
    }

    /** The one-time code from Settings → Android app on the website. Gives this phone a token for the SAME seat. */
    suspend fun claim(code: String): Session {
        val r = api.call("link/claim", jo("code" to code.uppercase().filter { it.isLetterOrDigit() }), 20_000)
        return Session(r.s("roomId"), r.s("token"), r.i("seat"))
    }

    suspend fun peek(roomId: String): JsonObject = api.call("rooms/$roomId/peek")
}

/** Uploads use the same endpoints as the website, with the same limits. */
class Uploads(private val conn: RoomConn) {
    private fun b64(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)

    /** A picture for Pictures (or today's photo on Home when [day] is set). */
    suspend fun addPicture(jpeg: ByteArray, w: Int, h: Int, day: String? = null, cap: String = "") {
        val r = conn.post("photo", "what" to "add", "data" to b64(jpeg), "type" to "image/jpeg", timeoutMs = 90_000)
        val a = mutableListOf<Pair<String, Any?>>("t" to "photoAdd", "pid" to r.s("pid"), "src" to r.s("src"), "w" to w, "h" to h, "who" to conn.s.myRole)
        if (day != null) { a += "day" to day; a += "slide" to false }
        if (cap.isNotBlank()) a += "cap" to cap
        conn.homeAct(*a.toTypedArray())
    }

    /** A normal (not view-once) chat photo or voice note: stored privately, the message carries only its id. */
    suspend fun uploadMedia(bytes: ByteArray, mime: String): String {
        val data = b64(bytes)
        if (data.length > 950_000) throw ApiError(413, "too_big", "That file is too large (max ~700 KB)")
        return conn.post("media", "mime" to mime, "data" to data, timeoutMs = 60_000).s("mid")
    }

    suspend fun sendChatPhoto(jpeg: ByteArray, reply: Long = 0): Boolean {
        val mid = uploadMedia(jpeg, "image/jpeg")
        return conn.sendMsg(if (reply > 0) jo("kind" to "photo", "media" to mid, "reply" to reply) else jo("kind" to "photo", "media" to mid))
    }

    suspend fun sendVoice(m4a: ByteArray, durSec: Int): Boolean {
        val mid = uploadMedia(m4a, "audio/mp4")
        return conn.sendMsg(jo("kind" to "voice", "media" to mid, "dur" to durSec))
    }

    /** A song from this phone for Music: sent in 1.5 MB pieces, then played for both of you. */
    suspend fun uploadSong(bytes: ByteArray, name: String, mime: String, queue: Boolean, onProgress: (Float) -> Unit) {
        val r = conn.post("song", "name" to name, "mime" to mime, "size" to bytes.size, timeoutMs = 30_000)
        val sid = r.s("sid"); val chunk = r.i("chunk", 1_500_000); val n = r.i("chunks", 1)
        for (i in 0 until n) {
            val part = bytes.copyOfRange(i * chunk, minOf(bytes.size, (i + 1) * chunk))
            var tries = 0
            while (true) {
                try { conn.post("songchunk", "sid" to sid, "i" to i, "data" to b64(part), timeoutMs = 90_000); break }
                catch (e: ApiError) { if (tries >= 2 || e.status == 507 || e.status == 413 || e.status == 415) throw e; tries++; kotlinx.coroutines.delay(1200L * tries) }
            }
            onProgress((i + 1f) / n)
        }
        val title = name.replace(Regex("\\.[A-Za-z0-9]{2,5}$"), "")
        conn.watchAct("t" to "load", "song" to jo("sid" to sid, "name" to title), "queue" to (queue && conn.s.watch.s("vid").isNotEmpty()))
    }
}
