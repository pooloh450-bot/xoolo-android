package app.xoolo.arcade.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.mutableStateOf
import app.xoolo.arcade.Xoolo
import app.xoolo.arcade.core.ApiError
import app.xoolo.arcade.core.RoomConn
import app.xoolo.arcade.core.a
import app.xoolo.arcade.core.jo
import app.xoolo.arcade.core.l
import app.xoolo.arcade.core.objs
import app.xoolo.arcade.core.s
import app.xoolo.arcade.core.userText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.InputStream
import java.util.concurrent.TimeUnit

/** Your own videos and songs, kept in the room's private storage until you delete them. The files go straight there from this phone. */
object Vault {
    /** The video that is on its way: its name and how far it is (0 to 1). */
    val sending = mutableStateOf<Pair<String, Float>?>(null)
    private var job: Job? = null
    // no cookies and no sign-in on these requests: each one carries its own short signed address
    private val plain by lazy { OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).writeTimeout(120, TimeUnit.SECONDS).build() }

    private class Piece(val bytes: ByteArray, val size: Int, val type: MediaType?, val on: (Int) -> Unit) : RequestBody() {
        override fun contentType() = type
        override fun contentLength() = size.toLong()
        override fun writeTo(sink: BufferedSink) { var i = 0; while (i < size) { val n = minOf(65_536, size - i); sink.write(bytes, i, n); i += n; on(i) } }
    }

    /** Sends one piece, with a few new tries when the connection drops. Gives back the storage's receipt. */
    private suspend fun put(url: suspend () -> String, bytes: ByteArray, size: Int, type: MediaType?, on: (Int) -> Unit): String {
        var n = 0
        while (true) {
            try {
                val u = url()
                return withContext(Dispatchers.IO) { plain.newCall(Request.Builder().url(u).put(Piece(bytes, size, type, on)).build()).execute().use { r -> if (!r.isSuccessful) throw ApiError(r.code, "upload", "The storage didn’t take it (${r.code}). Try again."); r.header("ETag") ?: "" } }
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                if (++n > 5) throw if (e is ApiError) e else ApiError(0, "network", "The connection stopped. Try again on Wi-Fi.")
                delay(1500L * n)
            }
        }
    }

    private fun size(ctx: Context, uri: Uri): Long {
        val q = runCatching { ctx.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L } }.getOrNull() ?: 0L
        return if (q > 0) q else runCatching { ctx.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } }.getOrNull() ?: 0L
    }
    private fun fill(i: InputStream, b: ByteArray, want: Int): Int { var n = 0; while (n < want) { val r = i.read(b, n, want - n); if (r < 0) break; n += r }; return n }

    /** Tries the video on this phone before it is sent: "" when it plays, otherwise what is wrong with it. */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private suspend fun check(ctx: Context, uri: Uri): String = withContext(Dispatchers.Main) {
        val done = kotlinx.coroutines.CompletableDeferred<String>()
        val pl = androidx.media3.exoplayer.ExoPlayer.Builder(ctx).build()
        try {
            pl.volume = 0f
            pl.addListener(object : androidx.media3.common.Player.Listener {
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) { done.complete("This phone can’t play that file. Try the MP4 version of it.") }
                override fun onPlaybackStateChanged(state: Int) {
                    if (state != androidx.media3.common.Player.STATE_READY) return
                    val t = pl.currentTracks
                    done.complete(when {
                        !t.containsType(androidx.media3.common.C.TRACK_TYPE_VIDEO) -> "There is no video in that file."
                        !t.isTypeSupported(androidx.media3.common.C.TRACK_TYPE_VIDEO) -> "This phone can’t show that video’s format. Try the MP4 version of it."
                        t.containsType(androidx.media3.common.C.TRACK_TYPE_AUDIO) && !t.isTypeSupported(androidx.media3.common.C.TRACK_TYPE_AUDIO) -> "That video would play without sound here. Try the MP4 version of it."
                        else -> ""
                    })
                }
            })
            pl.setMediaItem(androidx.media3.common.MediaItem.fromUri(uri)); pl.prepare()
            kotlinx.coroutines.withTimeoutOrNull(15_000) { done.await() } ?: "" // slow to open: let it try
        } finally { pl.release() }
    }

    /** Adds a video of yours to Watch. It goes on while you use other pages; the app has to stay open. */
    fun addVideo(ctx: Context, conn: RoomConn, uri: Uri, say: (String) -> Unit) {
        if (sending.value != null) { say("One video is still on its way"); return }
        val app = ctx.applicationContext
        job = Xoolo.scope.launch {
            var key = ""; var up = ""
            try {
                val total = withContext(Dispatchers.IO) { size(app, uri) }; if (total <= 0) throw ApiError(0, "file", "Couldn’t open that video")
                val name = Images.displayName(app, uri).let { if (it == "Song") "Our video" else it }
                sending.value = name to 0f
                check(app, uri).let { if (it.isNotEmpty()) throw ApiError(0, "file", it) }
                val r = conn.post("movie", "what" to "init", "name" to (if (name.contains('.')) name else "$name.mp4"), "size" to total, "type" to "video/mp4", timeoutMs = 30_000)
                key = r.s("key"); up = r.s("uploadId"); val part = r.l("partSize").toInt(); val parts = r.l("parts").toInt()
                val done = ArrayList<Map<String, Any>>(); var sent = 0L
                withContext(Dispatchers.IO) { app.contentResolver.openInputStream(uri) ?: throw ApiError(0, "file", "Couldn’t open that video") }.use { ins ->
                    val buf = ByteArray(part)
                    for (n in 1..parts) {
                        val got = withContext(Dispatchers.IO) { fill(ins, buf, part) }; if (got <= 0) throw ApiError(0, "file", "That video ended too early. Try again.")
                        val before = sent
                        val tag = put({ conn.post("movie", "what" to "sign", "key" to key, "uploadId" to up, "parts" to listOf(n)).a("urls").objs().first().s("url") }, buf, got, null) { i -> sending.value = name to ((before + i).toFloat() / total).coerceIn(0f, 0.99f) }
                        sent += got; done += mapOf("n" to n, "etag" to tag)
                    }
                }
                if (sent != total) throw ApiError(0, "file", "That video changed while it was sending. Try again.")
                conn.post("movie", "what" to "complete", "key" to key, "uploadId" to up, "parts" to done, timeoutMs = 60_000); up = ""
                val title = name.replace(Regex("\\.[A-Za-z0-9]{2,5}$"), "")
                conn.act(jo("t" to "cin", "a" to jo("t" to "movieAdd", "key" to key, "name" to title, "size" to total)))
                val secs = withContext(Dispatchers.IO) { runCatching { val m = MediaMetadataRetriever(); try { m.setDataSource(app, uri); m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.div(1000) } finally { m.release() } }.getOrNull() } ?: 0L
                if (secs > 0) runCatching { conn.act(jo("t" to "cin", "a" to jo("t" to "movieDur", "key" to key, "dur" to secs))) }
                say("Your video is ready for both of you")
            } catch (e: Exception) {
                val k = key; val u = up
                if (u.isNotEmpty()) Xoolo.scope.launch { runCatching { conn.post("movie", "what" to "abort", "key" to k, "uploadId" to u) } }
                if (e !is CancellationException) say(if (e is ApiError) e.userText() else "Couldn’t send that video. Try again.")
            }
            sending.value = null
        }
    }
    fun cancelVideo() { job?.cancel(); sending.value = null }

    /** Keeps a song or recording of yours. Gives back its number. */
    suspend fun addSong(conn: RoomConn, bytes: ByteArray, name: String, mime: String, on: (Float) -> Unit): String {
        val r = conn.post("songkeep", "what" to "init", "name" to name, "mime" to mime, "size" to bytes.size, timeoutMs = 30_000)
        val sid = r.s("sid"); val url = r.s("put")
        put({ url }, bytes, bytes.size, mime.toMediaTypeOrNull()) { i -> on(i.toFloat() / bytes.size) }
        conn.post("songkeep", "what" to "done", "sid" to sid, timeoutMs = 30_000)
        val title = name.replace(Regex("\\.[A-Za-z0-9]{2,5}$"), "")
        conn.act(jo("t" to "mysong", "do" to "add", "sid" to sid, "name" to title))
        return sid
    }
    suspend fun deleteSong(conn: RoomConn, sid: String) { conn.act(jo("t" to "mysong", "do" to "del", "sid" to sid)); runCatching { conn.post("songkeep", "what" to "delete", "sid" to sid) } }
    suspend fun deleteVideo(conn: RoomConn, key: String) { conn.act(jo("t" to "cin", "a" to jo("t" to "movieDel", "key" to key))); runCatching { conn.post("movie", "what" to "delete", "key" to key) } }
}
