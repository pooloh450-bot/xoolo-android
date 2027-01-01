package app.xoolo.arcade.music

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionToken
import app.xoolo.arcade.MainActivity
import app.xoolo.arcade.Xoolo
import app.xoolo.arcade.core.ConnState
import app.xoolo.arcade.core.Logic
import app.xoolo.arcade.core.RoomConn
import app.xoolo.arcade.core.b
import app.xoolo.arcade.core.l
import app.xoolo.arcade.core.s
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Uploaded songs play here, in the background, with the normal notification and lock-screen player.
 * Buttons there (play, pause, next, previous, seek) change the shared music for both of you, like on the website.
 * YouTube can't play in the background (YouTube's rules), so YouTube stays on the Music screen.
 */
@OptIn(UnstableApi::class)
class MusicService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(OkHttpDataSource.Factory(Xoolo.http)))
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player = exo
        MusicSync.attach(exo)
        val shared = object : ForwardingPlayer(exo) {
            override fun play() { super.play(); MusicSync.userAction("play") }
            override fun pause() { super.pause(); MusicSync.userAction("pause") }
            override fun seekToNext() = MusicSync.userAction("next")
            override fun seekToNextMediaItem() = MusicSync.userAction("next")
            override fun seekToPrevious() = MusicSync.userAction("prev")
            override fun seekToPreviousMediaItem() = MusicSync.userAction("prev")
            override fun seekTo(positionMs: Long) { super.seekTo(positionMs); MusicSync.userAction("seek", positionMs / 1000.0) }
            override fun getAvailableCommands(): Player.Commands = super.getAvailableCommands().buildUpon()
                .add(Player.COMMAND_SEEK_TO_NEXT).add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS).add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM).build()
            override fun isCommandAvailable(command: Int): Boolean = command in setOf(Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM) || super.isCommandAvailable(command)
        }
        val open = PendingIntent.getActivity(this, 7, Intent(this, MainActivity::class.java).putExtra("open", "music").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        session = MediaSession.Builder(this, shared).setSessionActivity(open).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** You swiped the app away: 20 seconds later the music stops on this phone (and for both of you if your love isn't in the app). */
    override fun onTaskRemoved(rootIntent: Intent?) {
        MusicSync.closed { player?.run { playWhenReady = false; stop() }; stopSelf() }
    }

    override fun onDestroy() {
        MusicSync.detach()
        session?.run { player.release(); release() }
        session = null; player = null
        super.onDestroy()
    }

    companion object { @Volatile var player: ExoPlayer? = null }
}

/** Keeps this phone's song player in step with the shared music state (the same "watch" state the website uses). */
@OptIn(UnstableApi::class)
object MusicSync {
    /** This phone listens along (like the website's "Join" button). Turned on by pressing play or picking a song here. */
    val listening = MutableStateFlow(false)
    private var exo: ExoPlayer? = null
    private var controller: ListenableFuture<MediaController>? = null
    private var conn: RoomConn? = null
    private var curVid = ""
    private var curRun = -1L
    private var focusHold = false
    private var driftJob: Job? = null
    private var last: ConnState? = null
    private var appCtx: Context? = null

    fun attach(p: ExoPlayer) {
        exo = p
        p.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED && curVid.isNotEmpty()) finished(null)
            }
            override fun onPlayerError(error: PlaybackException) { if (curVid.isNotEmpty()) finished(error) }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                // another app took the sound (a call, a video): don't fight it until you press play again
                focusHold = !playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS
            }
        })
        last?.let { s -> conn?.let { c -> apply(c, s) } }
    }

    fun detach() { exo = null; curVid = ""; curRun = -1; driftJob?.cancel(); controller?.let { MediaController.releaseFuture(it) }; controller = null }

    private fun finished(err: PlaybackException?) {
        val c = conn ?: return
        val vid = curVid; val run = curRun
        Xoolo.scope.launch { runCatching { if (err != null) c.watchAct("t" to "finished", "vid" to vid, "run" to run, "error" to 1) else c.watchAct("t" to "finished", "vid" to vid, "run" to run) } }
    }

    /** A button on the notification / lock screen / headphones. */
    fun userAction(what: String, pos: Double? = null) {
        val c = conn ?: return
        if (what == "play") { focusHold = false; listening.value = true }
        Xoolo.scope.launch {
            runCatching {
                when (what) {
                    "play" -> c.watchAct("t" to "play")
                    "pause" -> c.watchAct("t" to "pause", "pos" to Logic.watchPos(c.s.watch, c.now()))
                    "next" -> c.watchAct("t" to "next")
                    "prev" -> c.watchAct("t" to "prev")
                    "seek" -> c.watchAct("t" to "seek", "pos" to (pos ?: 0.0))
                }
            }
        }
    }

    /** Called whenever the room changes. */
    fun onState(ctx: Context, c: RoomConn, st: ConnState) {
        appCtx = ctx.applicationContext
        conn = c; last = st
        val vid = st.watch.s("vid")
        val wantSong = listening.value && vid.startsWith("song:")
        if (wantSong && exo == null) { connect(ctx); return }
        apply(c, st)
    }

    private fun connect(ctx: Context) {
        if (controller != null) return
        val token = SessionToken(ctx.applicationContext, ComponentName(ctx.applicationContext, MusicService::class.java))
        controller = MediaController.Builder(ctx.applicationContext, token).buildAsync() // starts the service; it attaches itself
    }

    private fun apply(c: RoomConn, st: ConnState) {
        val p = exo ?: return
        val w = st.watch
        val vid = w.s("vid")
        if (!listening.value || !vid.startsWith("song:")) {
            if (p.mediaItemCount > 0) { p.stop(); p.clearMediaItems() }
            curVid = ""; curRun = -1
            return
        }
        val expected = Logic.watchPos(w, c.now())
        val run = w.l("run")
        if (vid != curVid || run != curRun) {
            curVid = vid; curRun = run
            val item = MediaItem.Builder().setMediaId(vid).setUri(c.songUrl(vid.removePrefix("song:")))
                .setMediaMetadata(MediaMetadata.Builder().setTitle(w.s("title").ifEmpty { "Our song" }).setArtist("Listening together").build()).build()
            p.setMediaItem(item, (expected * 1000).toLong())
            p.prepare()
        } else if (p.playbackState == Player.STATE_READY && abs(p.currentPosition / 1000.0 - expected) > 2.5) {
            p.seekTo((expected * 1000).toLong())
        }
        p.playWhenReady = w.b("playing") && !focusHold
        // keep in step while it plays (both phones drift a little)
        driftJob?.cancel()
        if (w.b("playing")) driftJob = Xoolo.scope.launch {
            while (true) {
                delay(5000)
                val s = last ?: break
                val e = Logic.watchPos(s.watch, c.now())
                val pl = exo ?: break
                if (pl.playbackState == Player.STATE_READY && pl.isPlaying && abs(pl.currentPosition / 1000.0 - e) > 2.5) pl.seekTo((e * 1000).toLong())
            }
        }
    }

    /** This phone is playing our song or an Audiomack song. */
    fun playing(st: ConnState): Boolean = listening.value && st.watch.b("playing") && st.watch.s("vid").let { it.startsWith("song:") || Logic.isAudio(it) }

    private var closing: Job? = null
    /** The app was closed. The music gets 20 seconds, in case you open it again. */
    fun closed(stop: () -> Unit) {
        closing?.cancel()
        val st = conn?.s
        if (st == null || !playing(st)) { stopBecauseClosed(); stop(); return }
        closing = Xoolo.scope.launch { delay(20_000); stopBecauseClosed(); stop() }
    }
    fun opened() { closing?.cancel(); closing = null }

    /** The app was closed: stop listening here; pause the shared song too unless your love is in the app or listening right now. */
    fun stopBecauseClosed() {
        listening.value = false
        val c = app.xoolo.arcade.Xoolo.conn.value ?: return
        val st = c.s
        if (st.watch.b("playing") && !st.pres.online[st.other] && !st.pres.mus[st.other]) {
            app.xoolo.arcade.Xoolo.scope.launch { runCatching { c.watchAct("t" to "pause", "pos" to app.xoolo.arcade.core.Logic.watchPos(st.watch, c.now())) } }
        }
    }

    /** "Listen on this phone" / stop listening (the music keeps playing for your love). */
    fun setListening(on: Boolean) {
        listening.value = on
        val c = conn; val s = last; val ctx = appCtx
        if (c != null && s != null && ctx != null) onState(ctx, c, s)
    }
}
