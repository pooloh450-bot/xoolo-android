package app.xoolo.arcade.ui

import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Canvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import app.xoolo.arcade.Xoolo
import app.xoolo.arcade.core.ConnState
import app.xoolo.arcade.core.Logic
import app.xoolo.arcade.core.RoomConn
import app.xoolo.arcade.core.a
import app.xoolo.arcade.core.b
import app.xoolo.arcade.core.d
import app.xoolo.arcade.core.i
import app.xoolo.arcade.core.jo
import app.xoolo.arcade.core.l
import app.xoolo.arcade.core.o
import app.xoolo.arcade.core.objs
import app.xoolo.arcade.core.s
import app.xoolo.arcade.core.userText
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlin.math.abs
import kotlin.math.max

private val REACTIONS = listOf("❤️", "😍", "😂", "😮", "😢", "🔥", "💋", "🥺")
/** The app itself can play, pause and move this one, on both phones. */
private fun synced(v: JsonObject?) = v.s("kind") in SYNCED || (v.s("kind") == "archive" && v.s("src").isNotEmpty())
private val SYNCED = setOf("youtube", "file", "hls", "r2")

/** Watch Together: the same video on both phones, in step, with reactions and the chat right under it. */
@Composable
fun WatchScreen(st: ConnState) {
    val p = pal
    val nav = LocalNav.current
    val conn = nav.conn
    val scope = rememberCoroutineScope()
    val c = st.room.o("cinema")
    val cur = c.o("cur")
    var joined by CinemaSeat.joined
    val hush: () -> Unit = { if (st.watch.b("playing")) scope.launch { runCatching { conn.watchAct("t" to "pause", "pos" to Logic.watchPos(st.watch, conn.now())) } } } // a film and a song never play over each other
    val act: (Array<out Pair<String, Any?>>) -> Unit = { a -> if (a[0].second in setOf("play", "jump", "next", "startNow") || (a[0].second == "load" && a.none { it.first == "queue" && it.second == true })) { joined = true; hush() }; scope.launch { try { conn.act(jo("t" to "cin", "a" to jo(*a))) } catch (e: Exception) { nav.toast(e.userText()) } } }
    var q by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<JsonObject>?>(null) }
    var searching by remember { mutableStateOf(false) }
    val load: (String, String, Boolean) -> Unit = { url, title, queue ->
        // a link: the server looks what it is first (its title, a file we can play in step, or a player we may show)
        if (url.startsWith("http") && (title.isEmpty() || !url.contains("youtu"))) scope.launch {
            searching = true
            val r = try { app.xoolo.arcade.Xoolo.api.call("cinema/resolve", jo("url" to url), 15_000) } catch (e: Exception) { null }
            searching = false
            if (r == null) { nav.toast("Couldn’t open that link. Check it and try again."); return@launch }
            // not possible on both phones: then it doesn't start on one of them either
            if (r.s("kind") == "embed" && !r.b("embedOk")) { nav.toast(NO_SYNC); return@launch }
            act(arrayOf("t" to "load", "video" to mapOf("url" to url, "title" to title.ifEmpty { r.s("title") }, "embedOk" to r.b("embedOk"), "src" to r.s("src"), "thumb" to r.s("thumb")), "queue" to queue))
        } else act(arrayOf("t" to "load", "video" to mapOf("url" to url, "title" to title), "queue" to queue))
    }
    fun search() {
        if (q.isBlank()) return
        val link = q.trim()
        if (link.startsWith("http")) { load(link, "", false); q = ""; return }
        searching = true
        scope.launch { try { results = conn.post("ytsearch", "q" to link).a("items").objs() } catch (e: Exception) { nav.toast(e.userText()); results = emptyList() }; searching = false }
    }
    val vctx = LocalContext.current
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) app.xoolo.arcade.data.Vault.addVideo(vctx, conn, uri, nav.toast) }
    // the phone's own files: also shows videos the gallery doesn't know, like fresh downloads and MKV
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) {
        runCatching { vctx.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        app.xoolo.arcade.data.Vault.addVideo(vctx, conn, uri, nav.toast)
    } }
    var drop by remember { mutableStateOf<JsonObject?>(null) }
    drop?.let { m -> AlertDialog(onDismissRequest = { drop = null }, containerColor = p.surf,
        title = { Text("Delete this video?", color = p.text) }, text = { Text("“${m.s("name")}” goes away for both of you.", color = p.text2) },
        confirmButton = { TextButton({ drop = null; scope.launch { try { app.xoolo.arcade.data.Vault.deleteVideo(conn, m.s("key")); nav.toast("Deleted") } catch (e: Exception) { nav.toast(e.userText()) } } }) { Text("Delete", color = p.bad) } },
        dismissButton = { TextButton({ drop = null }) { Text("Keep", color = p.text) } }) }
    // what is on now: kept here, outside the list, so scrolling never stops the video
    val run = c.l("run")
    val vkey = cur.s("kind") + cur.s("id")
    var dur by remember(vkey, run) { mutableFloatStateOf(0f) }
    var problem by remember(vkey, run) { mutableStateOf("") }
    var iAmReady by remember(vkey, run) { mutableStateOf(false) }
    val ready: () -> Unit = { if (!iAmReady) { iAmReady = true; act(arrayOf("t" to "ready", "run" to run)) } }
    val ended: () -> Unit = { act(arrayOf("t" to "ended", "run" to run)) }
    val failed: (String) -> Unit = { why -> problem = why; nav.toast(why); act(arrayOf("t" to "ended", "run" to run, "error" to true)) }
    // a video that one phone can't play in step stops on both phones
    val cant: (String) -> Unit = { why -> act(arrayOf("t" to "cant", "run" to run, "why" to why)) }
    val nope = c.o("nope")
    val nopeAt = nope.l("at")
    LaunchedEffect(nopeAt) { if (nopeAt > 0 && conn.now() - nopeAt < 20_000) nav.toast(nope.s("why").ifEmpty { NO_SYNC }) }
    val lobby = cur != null && c.s("phase") == "lobby"
    // your love didn't answer the invitation in time: it starts by itself instead of waiting for ever
    val invExp = c.o("invite").l("exp")
    LaunchedEffect(lobby, iAmReady, invExp, c.b("solo")) {
        if (!lobby || !iAmReady) return@LaunchedEffect
        if (invExp > 0) delay((invExp - conn.now()).coerceAtLeast(0) + 500) else if (!c.b("solo")) return@LaunchedEffect
        act(arrayOf("t" to "ready", "run" to run))
    }
    // the next video starts by itself after 5 seconds (on both phones)
    val auto = c.o("auto")
    LaunchedEffect(auto.l("at"), auto.l("run"), CinemaSeat.joined.value) {
        if (auto == null || !CinemaSeat.joined.value) return@LaunchedEffect
        delay((auto.l("at") - conn.now()).coerceAtLeast(0) + 50)
        runCatching { conn.act(jo("t" to "cin", "a" to jo("t" to "autoGo", "run" to auto.l("run")))) }
    }
    val playing = cur != null && c.b("playing") && joined
    // you leave: nothing starts by itself when you come back, and a film nobody watches stops
    val now0 by rememberUpdatedState(st)
    fun leave() {
        val k = now0.room.o("cinema"); val alone = !now0.pres.online[now0.other]
        if (CinemaSeat.joined.value && k.o("cur") != null && k.b("playing") && alone) { val at = cinPos(k!!, conn.now()); app.xoolo.arcade.Xoolo.scope.launch { runCatching { conn.act(jo("t" to "cin", "a" to jo("t" to "pause", "pos" to at))) } } }
        CinemaSeat.joined.value = false
    }
    DisposableEffect(Unit) { onDispose { leave() } }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { leave() }
    val mate = st.pres.online[st.other]
    val join: () -> Unit = {
        if (lobby || (mate && c.b("playing"))) { joined = true; hush() } // to where my love is
        else act(arrayOf("t" to "play", "pos" to max(0.1, c.d("pos"))))
    }
    val view = androidx.compose.ui.platform.LocalView.current
    val awake = playing || app.xoolo.arcade.data.Vault.sending.value != null
    DisposableEffect(view, awake) { view.keepScreenOn = awake; onDispose { view.keepScreenOn = false } } // the phone doesn't fall asleep in the middle of a film
    val full = CinemaFull.on.value && cur != null
    LaunchedEffect(cur == null) { if (cur == null) CinemaFull.on.value = false }
    DisposableEffect(Unit) { onDispose { CinemaFull.on.value = false } }
    androidx.activity.compose.BackHandler(enabled = full) { CinemaFull.on.value = false }
    FullScreen(full)

    // the room goes darker while a film plays, and the frame of light stays
    LaunchedEffect(playing) { Lights.film(playing) }
    DisposableEffect(Unit) { onDispose { Lights.film(false) } }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    if (cur == null) LightScroll(list) else LaunchedEffect(Unit) { Lights.scroll(0f) }
    Column(Modifier.fillMaxSize().background(if (full) Color.Black else Color.Transparent)) {
    if (!full && cur != null) Box(Modifier.statusBarsPadding().padding(top = 14.dp)) { TabHead("Watch", if (lobby) "Getting ready…" else if (playing) (if (mate) "You’re both here" else "Playing") else if (!joined && mate && c.b("playing")) "My love is watching" else "Paused") }
    if (cur != null) Box((if (full) Modifier.weight(1f) else Modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp).lightPlace("scr").aspectRatio(16f / 9f)).fillMaxWidth().background(Color.Black)) { if (joined) FilmPlayer(cur, c!!, conn, run, ready, ended, failed, cant, { what, at -> act(arrayOf("t" to what, "pos" to max(0.1f, at))) }) { dur = it } else FilmCover(cur, if (lobby) "Get ready together" else if (mate && c.b("playing")) "Watch with my love" else "Go on", join) }
    if (full) FullBar(c!!, dur, playing, act)
    val typingUp = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    if (!full) Column(Modifier.weight(1f).fillMaxWidth().imePadding()) {
    LazyColumn(Modifier.weight(1f).fillMaxWidth().softEnds(top = if (cur == null) 14.dp else 0.dp), state = list, contentPadding = PaddingValues(bottom = if (cur == null) 150.dp else 12.dp)) {
        if (cur != null) item { NowWatching(st, c!!, cur, dur, iAmReady, problem, joined, join, act) }
        else item {
            CinemaHead(st, searching, list) {
                // nothing chosen yet: it finds something for you both
                searching = true
                scope.launch {
                    try { val r = conn.post("ytsearch", "q" to IDEAS.random().find).a("items").objs().take(6).randomOrNull(); if (r == null) nav.toast("Nothing found. Try the search.") else load("https://www.youtube.com/watch?v=${r.s("vid")}", r.s("title"), false) } catch (e: Exception) { nav.toast(e.userText()) }
                    searching = false
                }
            }
        }
        item {
            Column(Modifier.padding(horizontal = 12.dp)) {
                if (cur == null) Spacer(Modifier.height(18.dp)) else SectionTitle("Add to the queue", Modifier.padding(horizontal = 6.dp))
                Row(Modifier.fillMaxWidth().height(54.dp).lit(27.dp).padding(start = 18.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(app.xoolo.arcade.R.drawable.i_find), null, tint = Ink2, modifier = Modifier.size(22.dp))
                    BasicTextField(q, { q = it }, Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 14.dp), singleLine = true, textStyle = T.body.copy(color = p.text), cursorBrush = SolidColor(p.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { search() }),
                        decorationBox = { inner -> Box { if (q.isEmpty()) Text("Find a film or paste a link", style = T.body, color = Ink2); inner() } })
                    if (searching) Spinner(18.dp)
                }
            }
        }
        results?.let { rs ->
            itemsIndexed(rs, key = { i, r -> "r$i" + r.s("vid") }) { _, r ->
                VideoRow("https://i.ytimg.com/vi/${r.s("vid")}/mqdefault.jpg", r.s("title"), listOf(r.s("channel"), r.s("dur")).filter { it.isNotEmpty() }.joinToString(" · "),
                    onPlay = { load("https://www.youtube.com/watch?v=${r.s("vid")}", r.s("title"), false); results = null; q = "" },
                    onQueue = if (cur != null) ({ load("https://www.youtube.com/watch?v=${r.s("vid")}", r.s("title"), true); nav.toast("Added to the queue") }) else null)
            }
        }
        if (cur == null) item { Moods { idea -> q = idea; search() } }
        val queue = c.a("queue").objs()
        if (queue.isNotEmpty()) {
            item { Column(Modifier.padding(horizontal = 18.dp)) { SectionTitle("Up next") } }
            itemsIndexed(queue, key = { i, v -> "q$i" + v.s("id") }) { i, v -> VideoRow(v.s("thumb"), v.s("title"), kindLabel(v.s("kind")), onPlay = { act(arrayOf("t" to "jump", "i" to i)) }, onRemove = { act(arrayOf("t" to "unqueue", "i" to i)) }) }
        }
        val movies = c.a("movies").objs()
        item {
            Column(Modifier.padding(horizontal = 12.dp)) {
                SectionTitle("Our videos", Modifier.padding(horizontal = 6.dp))
                val going = app.xoolo.arcade.data.Vault.sending.value
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).lit(28.dp).padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (going != null) "Sending ${going.first}, ${(going.second * 100).toInt()}%" else "Add a video of ours", style = T.head, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (going != null) "Keep the app open until it’s done." else "Your own videos. Only you two can see them, and they stay until you delete them.", style = T.caption, color = p.text2)
                        if (going != null) GlowBar(going.second, Modifier.padding(top = 8.dp))
                        else Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Cta("From files", Modifier.weight(1f)) { pickFile.launch(arrayOf("video/*", "application/*")) }
                            Cta("From gallery", Modifier.weight(1f), kind = 2) { pickVideo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }
                        }
                    }
                    if (going != null) Text("Cancel", style = T.caption, color = p.accent, modifier = Modifier.pressable { app.xoolo.arcade.data.Vault.cancelVideo() }.padding(10.dp))
                }
            }
        }
        if (movies.isNotEmpty()) {
            itemsIndexed(movies, key = { _, m -> "m" + m.s("key") }) { _, m ->
                val resume = c.o("resume").l(m.s("key"))
                VideoRow(null, m.s("name"), (if (resume > 5) "Go on from ${Logic.fmtSecs(resume.toDouble())}" else "Our video") + (if (m.l("dur") > 0) " · ${Logic.fmtSecs(m.d("dur"))}" else ""),
                    onPlay = { load("r2:" + m.s("key"), m.s("name"), false) }, onQueue = if (cur != null) ({ load("r2:" + m.s("key"), m.s("name"), true) }) else null, onRemove = { drop = m })
            }
        }
        val favs = c.a("favs").objs()
        if (favs.isNotEmpty()) {
            item { Column(Modifier.padding(horizontal = 18.dp)) { SectionTitle("Our favourites") } }
            itemsIndexed(favs.take(20), key = { i, v -> "f$i" + v.s("id") }) { _, v -> VideoRow(v.s("thumb"), v.s("title"), kindLabel(v.s("kind")), onPlay = { load(v.s("url"), v.s("title"), false) }) }
        }
        val recent = c.a("recent").objs()
        if (recent.isNotEmpty()) {
            item { Column(Modifier.padding(horizontal = 18.dp)) { SectionTitle("Watched lately") } }
            itemsIndexed(recent.take(15), key = { i, v -> "h$i" + v.s("id") }) { _, v -> VideoRow(v.s("thumb"), v.s("title"), kindLabel(v.s("kind")), onPlay = { load(v.s("url"), v.s("title"), false) }) }
        }
    }
    // the chat never sits behind the keyboard: it is pinned under the list, right above what you type with
    if (cur != null) Column(Modifier.padding(horizontal = 14.dp)) { MiniChat(st, if (typingUp) 3 else 2) }
    if (cur != null) Spacer(Modifier.height(if (typingUp) 8.dp else 92.dp).then(if (typingUp) Modifier else Modifier.navigationBarsPadding()))
    }
    }
}

/** Did you sit down for this film? It only plays on this phone after you tapped it. */
object CinemaSeat { val joined = mutableStateOf(false) }

/** A film that waits for you: its picture and one button. */
@Composable
private fun FilmCover(cur: JsonObject, word: String, onJoin: () -> Unit) {
    Box(Modifier.fillMaxSize().pressable(onClick = onJoin), contentAlignment = Alignment.Center) {
        val thumb = cur.s("thumb").ifEmpty { if (cur.s("kind") == "youtube") "https://i.ytimg.com/vi/${cur.s("id")}/hqdefault.jpg" else "" }
        if (thumb.isNotEmpty()) PrivateImage(thumb, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Color(0x8C07040B)))
        Cta(word, icon = app.xoolo.arcade.R.drawable.i_play, onClick = onJoin)
    }
}

/** The film fills the whole phone, turned on its side. */
object CinemaFull { val on = mutableStateOf(false) }

private tailrec fun android.content.Context.activity(): android.app.Activity? = when (this) { is android.app.Activity -> this; is android.content.ContextWrapper -> baseContext.activity(); else -> null }

@Composable
private fun FullScreen(on: Boolean) {
    val act = LocalContext.current.activity() ?: return
    DisposableEffect(on) {
        if (on) {
            val bars = androidx.core.view.WindowCompat.getInsetsController(act.window, act.window.decorView)
            act.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            bars.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (on) {
                act.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                androidx.core.view.WindowCompat.getInsetsController(act.window, act.window.decorView).show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            }
        }
    }
}

/** The one line of controls under the film in full screen (under it, never on top of it). */
@Composable
private fun FullBar(c: JsonObject, dur: Float, playing: Boolean, act: (Array<out Pair<String, Any?>>) -> Unit) {
    val conn = LocalNav.current.conn
    var now by remember { mutableLongStateOf(conn.now()) }
    LaunchedEffect(Unit) { while (true) { now = conn.now(); delay(500) } }
    val pos = cinPos(c, now)
    var drag by remember { mutableStateOf<Float?>(null) }
    Row(Modifier.fillMaxWidth().background(Color.Black).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play", tint = Color.White, modifier = Modifier.size(48.dp).clip(CircleShape).pressable { act(arrayOf("t" to (if (playing) "pause" else "play"), "pos" to pos)) }.padding(9.dp))
        Text(Logic.fmtSecs((drag?.let { it * dur } ?: pos).toDouble()), style = T.caption, color = Color.White, modifier = Modifier.padding(horizontal = 10.dp))
        if (dur > 0) Box(Modifier.weight(1f)) { NeonSeek(drag ?: (pos / dur).coerceIn(0f, 1f), { drag = it }, { drag?.let { f -> act(arrayOf("t" to "seek", "pos" to f * dur)) }; drag = null }) } else Spacer(Modifier.weight(1f))
        Text("Small screen", style = T.caption, color = Color.White, modifier = Modifier.pressable { CinemaFull.on.value = false }.padding(12.dp))
    }
}

/** The player itself: nothing is ever drawn on top of it. */
@Composable
private fun FilmPlayer(cur: JsonObject, c: JsonObject, conn: RoomConn, run: Long, ready: () -> Unit, ended: () -> Unit, failed: (String) -> Unit, cant: (String) -> Unit, control: (String, Float) -> Unit, onDur: (Float) -> Unit) {
    val nav = LocalNav.current
    val latest by rememberUpdatedState(c)
    val kind = cur.s("kind")
    when {
        kind == "youtube" -> CinemaYouTube(cur.s("id"), run, c, conn, ready, ended, failed, onDur)
        synced(cur) -> CinemaExo(cur, kind, run, c, conn, ready, ended, cant, onDur)
        siteUrl(cur) != null -> SitePlayer(siteUrl(cur)!!, run, { cinPos(latest, conn.now()) }, c.b("playing"), c.s("phase") == "lobby", control, nav.toast, ready, ended, cant, onDur)
        else -> LaunchedEffect(cur.s("id"), run) { cant(NO_SYNC) }
    }
}
private const val NO_SYNC = "This website can’t play together on both phones."

private class Idea(val art: Int, val name: String, val find: String)
private val IDEAS = listOf(
    Idea(app.xoolo.arcade.R.drawable.x_note, "Somali songs", "somali songs"), Idea(app.xoolo.arcade.R.drawable.x_globe, "Beautiful places", "most beautiful places"),
    Idea(app.xoolo.arcade.R.drawable.x_play, "New trailers", "new movie trailers"), Idea(app.xoolo.arcade.R.drawable.x_lantern, "Scary stories", "scary stories"),
    Idea(app.xoolo.arcade.R.drawable.x_ball, "Funny videos", "funny videos"), Idea(app.xoolo.arcade.R.drawable.x_flame, "Easy recipes", "easy recipes"),
)

/** The screen with the light round it, and the two of you in front. Your love's seat is empty while she is away. */
@Composable
private fun CinemaHead(st: ConnState, busy: Boolean, list: androidx.compose.foundation.lazy.LazyListState, onStart: () -> Unit) {
    val mate = st.pres.online[st.other]
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        TabHead("Watch", if (mate) "You’re both here" else "")
        Box(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 12.dp).lightPlace("scr", list = list).aspectRatio(16f / 9f).clip(RoundedCornerShape(20.dp)).background(Color(0xFF12060F)).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0x38FFA94A), Color(0x14000000), Color(0x3DEF3F7D)))), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Crystal(app.xoolo.arcade.R.drawable.x_play, Modifier.size(104.dp))
                Text("Movie night?", style = capD(24f)); Text("It plays on both phones together", style = TD.small, color = Ink20, modifier = Modifier.padding(top = 3.dp, bottom = 10.dp))
            }
        }
        Seats(st, Modifier.padding(top = 10.dp))
        HoldButton(if (busy) "Finding something…" else "Hold to start", Modifier.padding(top = 14.dp).width(214.dp), enabled = !busy, onDone = onStart)
        Text("It picks something for you two", style = TD.small, color = Ink30, modifier = Modifier.padding(top = 9.dp))
    }
}

/** The two of you, side by side. */
@Composable
private fun Seats(st: ConnState, modifier: Modifier) {
    val iAmHim = st.myRole == "her-man"; val mate = st.pres.online[st.other]
    val k by androidx.compose.animation.core.animateFloatAsState(if (mate) 1f else 0f, androidx.compose.animation.core.tween(1200, easing = androidx.compose.animation.core.CubicBezierEasing(0.3f, 0.9f, 0.3f, 1f)), label = "seat")
    Row(modifier.height(54.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (him in listOf(true, false)) { val me = him == iAmHim
            Orb(him, 46.dp, Modifier.graphicsLayer { if (me) translationX = (if (him) 26f else -26f) * (1f - k) * density else { translationX = (if (him) -170f else 170f) * (1f - k) * density; alpha = k } }) }
    }
}

/** A button you hold until it is full of light. */
@Composable
fun HoldButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onDone: () -> Unit) {
    val fill = remember { androidx.compose.animation.core.Animatable(0f) }
    val scope = rememberCoroutineScope()
    val done by rememberUpdatedState(onDone); val can by rememberUpdatedState(enabled)
    val buzz = Haptic()
    val s = RoundedCornerShape(29.dp)
    Box(modifier.height(58.dp).clip(s).then(if (enabled) Modifier.background(Both) else Modifier.background(Color(0x17FFF0E8)))
        .pointerInput(Unit) {
            detectTapGestures(onPress = {
                if (!can) return@detectTapGestures
                buzz(android.view.HapticFeedbackConstants.CLOCK_TICK)
                val job = scope.launch { fill.animateTo(1f, androidx.compose.animation.core.tween(((1f - fill.value) * 850).toInt().coerceAtLeast(1), easing = androidx.compose.animation.core.LinearEasing)); buzz(android.view.HapticFeedbackConstants.LONG_PRESS); Lights.pulse(true); Lights.pulse(false); done(); fill.snapTo(0f) }
                tryAwaitRelease()
                if (fill.value < 1f) { job.cancel(); scope.launch { fill.animateTo(0f, androidx.compose.animation.core.tween(280)) } }
            })
        }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) { if (fill.value > 0f) drawRect(Color(0x73FFFFFF), size = androidx.compose.ui.geometry.Size(size.width * fill.value, size.height)) }
        Text(text, style = T.button.copy(fontSize = 17.sp), color = if (enabled) InkRed else Ink3)
    }
}

/** Real ideas: each one searches YouTube. */
@Composable
private fun Moods(onIdea: (String) -> Unit) {
    SectionTitle("Pick a mood", Modifier.padding(horizontal = 20.dp))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        IDEAS.forEachIndexed { k, i -> GameTile(i.name, i.art, Modifier.width(132.dp).height(158.dp), artSize = 104.dp, phase = k * 1.3f, pad = 15.dp) { onIdea(i.find) } }
    }
}

private fun kindLabel(k: String) = when (k) { "youtube" -> "YouTube"; "vimeo" -> "Vimeo"; "dailymotion" -> "Dailymotion"; "archive" -> "Internet Archive"; "file" -> "Video file"; "hls" -> "Live stream"; "r2" -> "Our video"; else -> "Website" }

@Composable
private fun VideoRow(thumb: String?, title: String, sub: String, onPlay: () -> Unit, onQueue: (() -> Unit)? = null, onRemove: (() -> Unit)? = null) {
    val p = pal
    Row(Modifier.fillMaxWidth().pressable(onClick = onPlay).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(96.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp)).background(p.grad), contentAlignment = Alignment.Center) {
            if (!thumb.isNullOrEmpty()) PrivateImage(thumb, Modifier.fillMaxSize()) else Icon(Icons.Rounded.Movie, null, tint = InkRed)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title.ifEmpty { "Video" }, style = T.head, color = p.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (sub.isNotEmpty()) Text(sub, style = T.caption, color = p.text3, maxLines = 1)
        }
        if (onQueue != null) Icon(Icons.AutoMirrored.Rounded.QueueMusic, "Add to the queue", tint = p.text2, modifier = Modifier.size(40.dp).clip(CircleShape).pressable(onClick = onQueue).padding(9.dp))
        if (onRemove != null) Icon(Icons.Rounded.Close, "Remove", tint = p.text3, modifier = Modifier.size(40.dp).clip(CircleShape).pressable(onClick = onRemove).padding(10.dp))
    }
}

/** Under the player: its controls, reactions and a little chat. */
@Composable
private fun NowWatching(st: ConnState, c: JsonObject, cur: JsonObject, dur: Float, iAmReady: Boolean, problem: String, joined: Boolean, join: () -> Unit, act: (Array<out Pair<String, Any?>>) -> Unit) {
    val p = pal
    val conn = LocalNav.current.conn
    val ctx = LocalContext.current
    val kind = cur.s("kind")
    var now by remember { mutableLongStateOf(conn.now()) }
    LaunchedEffect(Unit) { while (true) { now = conn.now(); delay(500) } }
    val pos = cinPos(c, now)

    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
            Seats(st, Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(cur.s("title"), style = T.head, color = p.text, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                val fav = c.a("favs").objs().any { it.s("id") == cur.s("id") }
                Icon(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (fav) "Remove from favourites" else "Favourite", tint = if (fav) p.accent else p.text2,
                    modifier = Modifier.size(44.dp).clip(CircleShape).pressable { act(arrayOf("t" to "fav", "video" to mapOf("url" to cur.s("url"), "title" to cur.s("title")))) }.padding(10.dp))
            }
            if (problem.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).lit(24.dp).padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(problem, style = T.caption, color = p.text, modifier = Modifier.weight(1f))
                Text("Open it", style = T.caption, color = p.accent, modifier = Modifier.pressable { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(cur.s("url")))) } }.padding(10.dp))
            }
            c.o("auto")?.let { a ->
                val left = ((a.l("at") - now + 999) / 1000).coerceIn(0, 5)
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).lit(24.dp).padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Next in $left: ${a.o("v").s("title")}", style = T.caption, color = p.text, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("Cancel", style = T.caption, color = p.accent, modifier = Modifier.pressable { act(arrayOf("t" to "autoCancel")) }.padding(10.dp))
                }
            }
            if (c.s("phase") == "lobby") {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).lit(24.dp).padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Spinner(16.dp); Spacer(Modifier.width(10.dp))
                    Text(if (iAmReady) "Waiting for your love to get ready…" else "Getting the video ready…", style = T.body, color = p.text, modifier = Modifier.weight(1f))
                }
                HoldButton(if (st.pres.online[st.other] && !c.b("solo")) "Hold to ask again" else "Hold to start", Modifier.align(Alignment.CenterHorizontally).padding(vertical = 6.dp).width(214.dp)) { act(arrayOf("t" to "startNow")) }
            }
            if (dur > 0) {
                var drag by remember { mutableStateOf<Float?>(null) }
                NeonSeek(drag ?: (pos / dur).coerceIn(0f, 1f), { drag = it }, { drag?.let { f -> act(arrayOf("t" to "seek", "pos" to f * dur)) }; drag = null })
                Row { Text(Logic.fmtSecs((drag?.let { it * dur } ?: pos).toDouble()), style = T.small, color = p.text3, modifier = Modifier.weight(1f)); Text(Logic.fmtSecs(dur.toDouble()), style = T.small, color = p.text3) }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Stop, "Stop", tint = p.text2, modifier = Modifier.size(48.dp).clip(CircleShape).pressable { act(arrayOf("t" to "stop")) }.padding(11.dp))
                Box(Modifier.size(66.dp).clip(CircleShape).background(Ivory).pressable { if (!joined) join() else if (c.b("playing")) act(arrayOf("t" to "pause", "pos" to pos)) else act(arrayOf("t" to "play", "pos" to pos)) }, contentAlignment = Alignment.Center) {
                    Icon(if (joined && c.b("playing")) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (joined && c.b("playing")) "Pause" else "Play", tint = InkRed, modifier = Modifier.size(32.dp))
                }
                Icon(Icons.Rounded.SkipNext, "Next", tint = p.text2, modifier = Modifier.size(48.dp).clip(CircleShape).pressable { act(arrayOf("t" to "next")) }.padding(11.dp))
                Icon(Icons.Rounded.Fullscreen, "Full screen", tint = p.text2, modifier = Modifier.size(48.dp).clip(CircleShape).pressable { CinemaFull.on.value = true }.padding(10.dp))
            }
            // reactions: tap to send, the latest ones show here (never on top of the video)
            val rx = c.a("rx").objs().filter { now - it.l("at") < 15_000 }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                REACTIONS.forEach { e -> Box(Modifier.size(40.dp).clip(CircleShape).background(p.surf2).pressable { act(arrayOf("t" to "react", "e" to e)) }, contentAlignment = Alignment.Center) { Text(e, fontSize = 18.sp) } }
            }
            if (rx.isNotEmpty()) Text(rx.takeLast(6).joinToString("  ") { (if (it.i("by") == st.seat) "" else "💞") + it.s("e") }, style = T.title, color = p.text, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

private fun cinPos(c: JsonObject, now: Long): Float = max(0.0, if (c.b("playing")) c.d("pos") + (now - c.l("at")) / 1000.0 else c.d("pos")).toFloat()

/** The last few messages and a box to answer, so you can talk while you watch. */
@Composable
private fun MiniChat(st: ConnState, last: Int) {
    val p = pal
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    st.chat.filter { it.kind == "text" && !it.deleted }.takeLast(last).forEach { m ->
        val mine = m.seat == st.seat
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
            Text(m.text, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = T.body, color = personInk(mine == (st.myRole == "her-man")), modifier = Modifier.clip(RoundedCornerShape(16.dp)).then(if (mine) Modifier.background(personFill(st.myRole == "her-man")) else Modifier.background(personFill(st.myRole != "her-man"))).padding(horizontal = 12.dp, vertical = 8.dp))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).lit(25.dp).padding(start = 19.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(text, { text = it; if (it.isNotEmpty()) nav.conn.typing() }, Modifier.weight(1f).padding(vertical = 12.dp), singleLine = true, textStyle = T.body.copy(color = p.text), cursorBrush = SolidColor(p.accent),
            decorationBox = { inner -> Box { if (text.isEmpty()) Text("Message", style = T.body, color = p.text3); inner() } })
        Icon(Icons.AutoMirrored.Rounded.Send, "Send", tint = p.accent, modifier = Modifier.size(42.dp).clip(CircleShape).pressable(enabled = text.isNotBlank()) { val t = text.trim(); text = ""; scope.launch { nav.conn.sendText(t) } }.padding(10.dp))
    }
}

/** YouTube's own player, following the shared clock. */
@Composable
private fun CinemaYouTube(vid: String, run: Long, c: JsonObject, conn: RoomConn, onReady: () -> Unit, onEnded: () -> Unit, onFail: (String) -> Unit, onDur: (Float) -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var player by remember { mutableStateOf<YouTubePlayer?>(null) }
    var loaded by remember { mutableStateOf("") }
    var second by remember { mutableFloatStateOf(0f) }
    var ytState by remember { mutableStateOf(PlayerConstants.PlayerState.UNKNOWN) }
    var lost by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val latest by rememberUpdatedState(c)
    val readyCb by rememberUpdatedState(onReady)
    val endCb by rememberUpdatedState(onEnded)
    val failCb by rememberUpdatedState(onFail)
    val durCb by rememberUpdatedState(onDur)
    var tries by remember { mutableIntStateOf(0) }
    var err by remember { mutableStateOf<PlayerConstants.PlayerError?>(null) }
    androidx.compose.runtime.key(lost) { AndroidView(factory = { ctx ->
        YouTubePlayerView(ctx).apply {
            guardWebViews { player = null; loaded = ""; lost++ }
            enableAutomaticInitialization = false
            lifecycle.addObserver(this)
            initialize(object : AbstractYouTubePlayerListener() {
                override fun onReady(youTubePlayer: YouTubePlayer) { player = youTubePlayer }
                override fun onCurrentSecond(youTubePlayer: YouTubePlayer, sec: Float) { second = sec }
                override fun onVideoDuration(youTubePlayer: YouTubePlayer, duration: Float) { durCb(duration) }
                override fun onStateChange(youTubePlayer: YouTubePlayer, state: PlayerConstants.PlayerState) {
                    ytState = state
                    if (state == PlayerConstants.PlayerState.VIDEO_CUED || state == PlayerConstants.PlayerState.PLAYING || state == PlayerConstants.PlayerState.PAUSED) readyCb()
                    if (state == PlayerConstants.PlayerState.ENDED) endCb()
                }
                override fun onError(youTubePlayer: YouTubePlayer, error: PlayerConstants.PlayerError) { err = error }
            }, IFramePlayerOptions.Builder(ctx).controls(0).rel(0).ivLoadPolicy(3).ccLoadPolicy(0).build())
        }
    }, modifier = Modifier.fillMaxSize(), onRelease = { v -> lifecycle.removeObserver(v); v.release() }) }
    val playing = c.b("playing")
    LaunchedEffect(player, vid, run, playing, c.l("at")) {
        val pl = player ?: return@LaunchedEffect
        val expected = cinPos(c, conn.now())
        if (loaded != "$vid#$run") { loaded = "$vid#$run"; tries = 0; err = null; if (playing) pl.loadVideo(vid, expected) else pl.cueVideo(vid, expected); return@LaunchedEffect }
        if (abs(second - expected) > 2.5f) pl.seekTo(expected)
        if (playing) pl.play() else pl.pause()
    }
    LaunchedEffect(player, playing) {
        while (playing && player != null) {
            delay(4000)
            val e = cinPos(latest, conn.now())
            if (!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) continue
            when (ytState) {
                PlayerConstants.PlayerState.PLAYING -> if (abs(second - e) > 2.5f) player?.seekTo(e)
                // you came back to the app, or the phone paused it: catch up with your love
                PlayerConstants.PlayerState.PAUSED, PlayerConstants.PlayerState.VIDEO_CUED -> { player?.seekTo(e); player?.play() }
                else -> {}
            }
        }
    }
    // a video that can't play says why, instead of just disappearing; a small hiccup gets one more try first
    LaunchedEffect(err) {
        val e = err ?: return@LaunchedEffect
        val final = e == PlayerConstants.PlayerError.VIDEO_NOT_FOUND || e == PlayerConstants.PlayerError.VIDEO_NOT_PLAYABLE_IN_EMBEDDED_PLAYER
        if (!final && tries < 1) {
            tries++; delay(1500); err = null
            val at = cinPos(latest, conn.now())
            if (latest.b("playing")) player?.loadVideo(vid, at) else player?.cueVideo(vid, at)
            return@LaunchedEffect
        }
        failCb(if (e == PlayerConstants.PlayerError.VIDEO_NOT_PLAYABLE_IN_EMBEDDED_PLAYER) "The owner doesn’t allow this video in other apps. Pick another one."
            else if (e == PlayerConstants.PlayerError.VIDEO_NOT_FOUND) "This video isn’t on YouTube any more." else "YouTube couldn’t play this video. Try another one.")
    }
    DisposableEffect(Unit) { onDispose { player = null } }
}

/** Our uploaded movies and direct video links, played with Android's own player and kept in step. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun CinemaExo(cur: JsonObject, kind: String, run: Long, c: JsonObject, conn: RoomConn, onReady: () -> Unit, onEnded: () -> Unit, onCant: (String) -> Unit, onDur: (Float) -> Unit) {
    val ctx = LocalContext.current
    val cantCb by rememberUpdatedState(onCant)
    val pauseBoth by rememberUpdatedState { if (c.b("playing")) Xoolo.scope.launch { runCatching { conn.act(jo("t" to "cin", "a" to jo("t" to "pause", "pos" to cinPos(c, conn.now())))) } } }
    var again by remember(cur.s("id"), run) { mutableIntStateOf(0) }
    var url by remember(cur.s("id"), run) { mutableStateOf<String?>(null) }
    var err by remember(cur.s("id"), run) { mutableStateOf("") }
    LaunchedEffect(cur.s("id"), run) {
        if (kind == "r2") try { url = conn.post("movie", "what" to "url", "key" to cur.s("id")).s("url") } catch (e: Exception) { err = "Couldn’t open the movie: ${e.userText()}" }
        else url = cur.s("src").ifEmpty { cur.s("url") }
    }
    val readyCb by rememberUpdatedState(onReady)
    val endCb by rememberUpdatedState(onEnded)
    val player = remember(url) {
        val u = url ?: return@remember null
        ExoPlayer.Builder(ctx, androidx.media3.exoplayer.DefaultRenderersFactory(ctx).setEnableDecoderFallback(true)).setMediaSourceFactory(DefaultMediaSourceFactory(OkHttpDataSource.Factory(Xoolo.http))).build().apply {
            setMediaItem(MediaItem.fromUri(u)); prepare()
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_READY) { err = ""; readyCb(); if (duration > 0) onDur(duration / 1000f) }
                    if (state == Player.STATE_ENDED) endCb()
                }
                override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                    if (tracks.containsType(androidx.media3.common.C.TRACK_TYPE_VIDEO) && !tracks.isTypeSupported(androidx.media3.common.C.TRACK_TYPE_VIDEO)) cantCb("One of your phones can’t show this video’s format. Try the MP4 version of it.")
                }
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    // 2001 and 2002 are a lost connection: pause for both and try again; anything else will never play here
                    if (error.errorCode in 2001..2002) { err = "The internet stopped. It’s paused for both of you."; pauseBoth(); again++ }
                    else cantCb("This video can’t play on one of your phones.")
                }
            })
        }
    }
    LaunchedEffect(again) { if (again > 0) { delay(3000); player?.prepare() } }
    DisposableEffect(player) { onDispose { player?.release() } }
    // leaving the app stops the film's sound on this phone; coming back catches up
    var front by remember { mutableStateOf(true) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { front = false }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_START) { front = true }
    val playing = c.b("playing") && front
    LaunchedEffect(player, run, playing, c.l("at")) {
        val pl = player ?: return@LaunchedEffect
        val e = cinPos(c, conn.now())
        if (abs(pl.currentPosition / 1000f - e) > 2f) pl.seekTo((e * 1000).toLong())
        pl.playWhenReady = playing
        while (playing) {
            delay(4000)
            val x = cinPos(c, conn.now())
            if (pl.playbackState == Player.STATE_READY && abs(pl.currentPosition / 1000f - x) > 2.5f) pl.seekTo((x * 1000).toLong())
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (player != null) AndroidView({ v -> PlayerView(v).apply { this.player = player; useController = false } }, Modifier.fillMaxSize(), update = { it.player = player })
        if (err.isNotEmpty()) Text(err, style = T.body, color = Color.White, modifier = Modifier.padding(20.dp))
        else if (player == null) Spinner()
    }
}

/** Shown on any screen when your love wants to watch something together. */
@Composable
fun CinemaInviteDialog(st: ConnState, onAccepted: () -> Unit) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val c = st.room.o("cinema") ?: return
    val inv = c.o("invite") ?: return
    if (inv.i("by") == st.seat || nav.conn.now() > inv.l("exp")) return
    var answered by remember(inv.s("id")) { mutableStateOf(false) }
    if (answered) return
    XTheme(HomePal) {
        AlertDialog(onDismissRequest = {}, containerColor = pal.surf,
            title = { Text("🍿 Watch together?", color = pal.text) },
            text = { Text("Your love wants to watch “${inv.s("title")}” with you.", color = pal.text2) },
            confirmButton = { TextButton({ answered = true; onAccepted(); scope.launch { runCatching { nav.conn.act(jo("t" to "cin", "a" to jo("t" to "invAccept"))) } } }) { Text("Watch", color = pal.accent) } },
            dismissButton = { TextButton({ answered = true; scope.launch { runCatching { nav.conn.act(jo("t" to "cin", "a" to jo("t" to "invDecline"))) } } }) { Text("Not now", color = pal.text) } })
    }
}
