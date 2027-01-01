package app.xoolo.arcade.data

import app.xoolo.arcade.Xoolo
import app.xoolo.arcade.core.ApiError
import app.xoolo.arcade.core.RoomConn
import app.xoolo.arcade.core.Uploads
import app.xoolo.arcade.core.jo
import app.xoolo.arcade.core.s
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Base64

/** Sends a snap: view once (opens one time, then it's gone) or kept in the chat. Private storage, same as the website. */
object Snap {
    suspend fun send(conn: RoomConn, jpeg: ByteArray, w: Int, h: Int, once: Boolean): Boolean {
        val data = Base64.getEncoder().encodeToString(jpeg)
        val r = try {
            conn.post("cm", "type" to "image/jpeg", "size" to jpeg.size, "once" to once, "data" to if (once) data else null, timeoutMs = 60_000)
        } catch (e: ApiError) {
            // no private storage for kept photos: send it as a normal chat photo
            if (!once && e.status == 400) return Uploads(conn).sendChatPhoto(jpeg)
            throw e
        }
        val mid = r.s("mid")
        if (r.s("mode") == "r2") {
            withContext(Dispatchers.IO) {
                val req = Request.Builder().url(r.s("url")).put(jpeg.toRequestBody("image/jpeg".toMediaType())).build()
                Xoolo.http.newCall(req).execute().use { if (!it.isSuccessful) throw ApiError(it.code, "upload", "Couldn’t send the snap. Try again.") }
            }
            return conn.sendMsg(jo("kind" to "photo", "cm" to mid, "w" to w, "h" to h))
        }
        return conn.sendMsg(jo("kind" to "photo", "vk" to mid))
    }
}
