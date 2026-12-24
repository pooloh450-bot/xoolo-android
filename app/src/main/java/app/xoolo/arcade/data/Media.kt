package app.xoolo.arcade.data

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import app.xoolo.arcade.Xoolo
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

/** Plays voice messages (one at a time), streamed privately through our own connection. */
object VoicePlayer {
    data class Now(val id: String = "", val playing: Boolean = false, val pos: Long = 0, val dur: Long = 0)
    val now = MutableStateFlow(Now())
    private var exo: ExoPlayer? = null

    @OptIn(UnstableApi::class)
    fun player(ctx: Context): ExoPlayer = exo ?: ExoPlayer.Builder(ctx.applicationContext)
        .setMediaSourceFactory(DefaultMediaSourceFactory(OkHttpDataSource.Factory(Xoolo.http)))
        .build().also { p ->
            exo = p
            p.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) { now.value = now.value.copy(playing = isPlaying) }
                override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) { now.value = now.value.copy(playing = false, pos = 0); p.seekTo(0); p.pause() } }
            })
        }

    fun toggle(ctx: Context, id: String, url: String) {
        val p = player(ctx)
        if (now.value.id == id) { if (p.isPlaying) p.pause() else p.play(); return }
        now.value = Now(id = id)
        p.setMediaItem(MediaItem.fromUri(url)); p.prepare(); p.play()
    }

    /** Called by the UI clock to refresh the progress bar. */
    fun poll() { val p = exo ?: return; if (now.value.id.isNotEmpty()) now.value = now.value.copy(pos = p.currentPosition, dur = p.duration.coerceAtLeast(0)) }

    fun stop() { exo?.stop(); now.value = Now() }
}

/** Records a voice message as AAC in an .m4a file (audio/mp4, which the server accepts). */
class VoiceRecorder(private val ctx: Context) {
    private var rec: MediaRecorder? = null
    private var file: File? = null
    private var started = 0L

    fun start() {
        val f = File(ctx.cacheDir, "voice-${System.currentTimeMillis()}.m4a"); file = f
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else @Suppress("DEPRECATION") MediaRecorder()
        r.setAudioSource(MediaRecorder.AudioSource.MIC)
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        r.setAudioEncodingBitRate(32_000)
        r.setAudioSamplingRate(22_050)
        r.setAudioChannels(1)
        r.setMaxDuration(150_000)
        r.setOutputFile(f.absolutePath)
        r.prepare(); r.start()
        rec = r; started = System.currentTimeMillis()
    }

    val seconds: Int get() = if (started == 0L) 0 else ((System.currentTimeMillis() - started) / 1000).toInt()

    /** Returns the recording and its length in seconds, or null if it was too short. */
    fun stop(): Pair<ByteArray, Int>? {
        val r = rec ?: return null
        val secs = seconds
        rec = null; started = 0
        return try { r.stop(); r.release(); val f = file; if (secs < 1 || f == null) null else (f.readBytes() to secs).also { f.delete() } }
        catch (_: Exception) { r.release(); file?.delete(); null }
    }

    fun cancel() { try { rec?.stop() } catch (_: Exception) { }; rec?.release(); rec = null; started = 0; file?.delete() }
}
