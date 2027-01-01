package app.xoolo.arcade.ui

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.style.TextAlign
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import app.xoolo.arcade.music.Audios
import app.xoolo.arcade.music.AmHost
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.xoolo.arcade.core.ConnState
import app.xoolo.arcade.core.Logic
import app.xoolo.arcade.core.RoomConn
import app.xoolo.arcade.core.a
import app.xoolo.arcade.core.b
import app.xoolo.arcade.core.i
import app.xoolo.arcade.core.l
import app.xoolo.arcade.core.o
import app.xoolo.arcade.core.objs
import app.xoolo.arcade.core.s
import app.xoolo.arcade.core.userText
import app.xoolo.arcade.core.Uploads
import app.xoolo.arcade.data.Images
import app.xoolo.arcade.music.MusicService
import app.xoolo.arcade.music.MusicSync
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlin.math.abs

/** Music, listened to together: one shared player for both of you (the website's Music tab, same state). */
@Composable
fun MusicScreen(st: ConnState) {
    val p = pal
    val nav = LocalNav.current
    val conn = nav.conn
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val w = st.watch
    val vid = w.s("vid")
    val yt = Logic.isYouTube(vid)
    val listening by MusicSync.listening.collectAsState()
    var q by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<JsonObject>?>(null) }
    var searching by remember { mutableStateOf(false) }
    var upload by remember { mutableFloatStateOf(-1f) }
    val ytDur by YtHost.duration
    var asTitle by remember { mutableStateOf<String?>(null) }

    val act: (Array<out Pair<String, Any?>>) -> Unit = { a -> scope.launch { try { conn.watchAct(*a) } catch (e: Exception) { nav.toast(e.userText()) } } }
    val playYt: (String, String, Boolean) -> Unit = { id, title, queue -> act(arrayOf("t" to "load", "url" to "https://youtu.be/$id", "title" to title, "queue" to queue)) }
    fun search() {
        if (q.isBlank()) return
        searching = true
        scope.launch {
            try { results = conn.post("ytsearch", "q" to q.trim()).a("items").objs() } catch (e: Exception) { nav.toast(e.userText()); results = emptyList() }
            searching = false
        }
    }
    var drop by remember { mutableStateOf<JsonObject?>(null) }
    drop?.let { m -> androidx.compose.material3.AlertDialog(onDismissRequest = { drop = null }, containerColor = p.surf,
        title = { Text("Delete this song?", color = p.text) }, text = { Text("“${m.s("name")}” goes away for both of you.", color = p.text2) },
        confirmButton = { androidx.compose.material3.TextButton({ drop = null; scope.launch { try { app.xoolo.arcade.data.Vault.deleteSong(conn, m.s("sid")); nav.toast("Deleted") } catch (e: Exception) { nav.toast(e.userText()) } } }) { Text("Delete", color = p.bad) } },
        dismissButton = { androidx.compose.material3.TextButton({ drop = null }) { Text("Keep", color = p.text) } }) }
    val pickSong = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            upload = 0f
            try {
                val bytes = Images.readBytes(ctx, uri, 30_000_000)
                val swap = asTitle
                val name = swap?.ifBlank { null } ?: Images.displayName(ctx, uri)
                val sid = app.xoolo.arcade.data.Vault.addSong(conn, bytes, name, Images.mime(ctx, uri).let { if (it.startsWith("audio/")) it else "audio/mpeg" }) { upload = it }
                if (swap != null) { MusicSync.setListening(true); conn.watchAct("t" to "load", "song" to mapOf("sid" to sid, "name" to name), "queue" to false) }
                nav.toast(if (swap != null) "Now playing as audio only 🎧" else "It’s in My songs, for both of you")
            } catch (e: Exception) { nav.toast(if (e is app.xoolo.arcade.core.ApiError) e.userText() else e.message ?: "Upload failed") }
            upload = -1f
            asTitle = null
        } else asTitle = null
    }

    // a 5-second "up next" countdown from the website's player: whichever phone is first moves on
    val auto = w.o("auto")
    LaunchedEffect(auto?.l("at"), auto?.l("run")) {
        if (auto == null) return@LaunchedEffect
        val wait = auto.l("at") - conn.now()
        if (wait > 0) delay(wait)
        runCatching { conn.watchAct("t" to "autoGo", "run" to auto.l("run")) }
    }

    var sheet by remember { mutableStateOf(false) }
    val audio = Logic.isAudio(vid)
    val songs = remember { Audios.all(ctx) }
    // the whole list plays from the song you tap, for both of you
    val playFrom: (List<Audios.Song>, Int) -> Unit = { l, i ->
        MusicSync.setListening(true)
        act(arrayOf("t" to "load", "fresh" to true, "many" to (l.drop(i) + l.take(i)).map { mapOf("vid" to it.vid, "title" to it.title) }))
    }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val open = yt && YtHost.closed.value != vid + "#" + w.l("run")
    if (open) DisposableEffect(Unit) { Lights.scroll(0f); onDispose { } } else LightScroll(list)
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().graphicsLayer { alpha = if (sheet) 0f else 1f }.statusBarsPadding().padding(top = 14.dp)) {
    if (open) {
        TabHead("Music", if (st.pres.online[st.other] && w.b("playing")) "Listening together" else "")
        YouTubeSlot(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 16.dp).lightPlace("scr").aspectRatio(16f / 9f))
    }
    LazyColumn(Modifier.weight(1f).fillMaxWidth().softEnds(top = 0.dp), state = list, contentPadding = PaddingValues(bottom = 150.dp)) {
        if (!open) item { TabHead("Music", if (st.pres.online[st.other] && w.b("playing")) "Listening together" else "") }
        item { NowPlaying(st, conn, yt, audio, listening, ytDur, act, list, uploading = upload >= 0f, onAudioOnly = { asTitle = w.s("title"); pickSong.launch(arrayOf("audio/*")) }, onStart = { if (songs.isNotEmpty()) playFrom(songs, (songs.indices).random()) }) }
        // every song in one list
        if (songs.isNotEmpty()) item {
            Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 18.dp).fillMaxWidth().height(64.dp).pressable { sheet = true }.lit(32.dp).padding(start = 8.dp, end = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(app.xoolo.arcade.R.drawable.x_note), null, Modifier.size(56.dp))
                Text("Audios", style = T.head.copy(fontSize = 17.sp), modifier = Modifier.weight(1f).padding(start = 8.dp)); Text("${songs.size} songs", style = T.caption, color = Ink2)
            }
        }
        // Audiomack's own player stays out of the way; one tap shows it, and it shows itself when a song needs your touch to start
        if (audio && listening) item {
            var shown by remember { mutableStateOf(false) }
            val needs = AmHost.problem.value.startsWith("Tap ▶")
            val view = androidx.compose.ui.platform.LocalView.current; val low = 96 * LocalDensity.current.density
            Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp)) {
                if (AmHost.problem.value.isNotEmpty()) Text(AmHost.problem.value, style = T.head, color = p.text, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp))
                Text(if (shown || needs) "Hide the Audiomack player" else "Playing from Audiomack", style = T.small, color = Ink3, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().pressable { shown = !shown }.padding(10.dp))
                if (shown || needs) {
                    Box(Modifier.fillMaxWidth().height(236.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF0B0B0B)).onGloballyPositioned { val r = it.boundsInRoot(); val q = it.positionInRoot(); val full = Rect(q.x, q.y, q.x + it.size.width, q.y + it.size.height); AmHost.slot.value = if (r.height < 4f || full.top > view.height - 2 * low) null else full })
                    DisposableEffect(Unit) { onDispose { AmHost.slot.value = null } }
                }
            }
        }
        // search
        item {
            Column(Modifier.padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().height(54.dp).lit(27.dp).padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(androidx.compose.ui.res.painterResource(app.xoolo.arcade.R.drawable.i_find), null, tint = Ink2, modifier = Modifier.size(22.dp))
                BasicTextField(q, { q = it }, Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 14.dp), singleLine = true, textStyle = T.body.copy(color = p.text), cursorBrush = SolidColor(p.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { search() }),
                    decorationBox = { inner -> Box { if (q.isEmpty()) Text("Search YouTube or paste a link", style = T.body, color = Ink2); inner() } })
                if (searching) Spinner(18.dp) else if (q.isNotEmpty()) Icon(Icons.Rounded.Close, "Clear", tint = p.text3, modifier = Modifier.size(36.dp).clip(CircleShape).pressable { q = ""; results = null }.padding(8.dp))
            }
            val pasted = youtubeId(q)
            if (pasted != null) Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                XButton("Play this link", primary = true) { MusicSync.setListening(true); playYt(pasted, "", false); q = "" }
                XButton("Add to queue") { playYt(pasted, "", true); q = ""; nav.toast("Added to the queue") }
            }
            val am = Logic.audiomackId(q)
            if (am != null) Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val name = am.substringAfterLast('/').replace('-', ' ').replaceFirstChar { it.uppercase() }
                XButton("Play this song", primary = true) { MusicSync.setListening(true); act(arrayOf("t" to "load", "url" to am, "title" to name)); q = "" }
                XButton("Add to queue") { act(arrayOf("t" to "load", "url" to am, "title" to name, "queue" to true)); q = ""; nav.toast("Added to the queue") }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().pressable(enabled = upload < 0f) { pickSong.launch(arrayOf("audio/*")) }.lit(28.dp).padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.UploadFile, null, tint = p.accent); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (upload >= 0f) "Sending your song… ${(upload * 100).toInt()}%" else "Add your own song or recording", style = T.head, color = p.text)
                    Text("MP3 or M4A, up to 30 MB. It stays until you delete it.", style = T.caption, color = p.text3)
                    if (upload >= 0f) LinearProgressIndicator(progress = { upload }, Modifier.fillMaxWidth().padding(top = 6.dp).height(3.dp), color = p.accent, trackColor = p.surf3)
                }
            }
            }
        }
        results?.let { rs ->
            if (rs.isEmpty() && !searching) item { Text("Nothing found.", style = T.body, color = p.text3, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) }
            itemsIndexed(rs, key = { i, r -> "r$i-" + r.s("vid") }) { _, r ->
                SongRow(r.s("vid"), r.s("title"), listOfNotNull(r.s("channel").ifEmpty { null }, r.s("dur").ifEmpty { null }).joinToString(" · "),
                    onPlay = { MusicSync.setListening(true); playYt(r.s("vid"), r.s("title"), false) },
                    onQueue = { playYt(r.s("vid"), r.s("title"), true); nav.toast("Added to the queue") })
            }
        }
        val queue = w.a("queue").objs()
        if (queue.isNotEmpty()) {
            item { SectionTitle("Up next", Modifier.padding(horizontal = 18.dp)) { Text("Clear", style = T.caption, color = p.accent, modifier = Modifier.pressable { act(arrayOf("t" to "clearq")) }.padding(4.dp)) } }
            itemsIndexed(queue, key = { i, it -> "q$i-" + it.s("vid") }) { i, it ->
                SongRow(it.s("vid"), it.s("title").ifEmpty { it.o("song").s("name").ifEmpty { "Song" } }, from(ctx, it.s("vid")),
                    onPlay = { MusicSync.setListening(true); act(arrayOf("t" to "jump", "i" to i)) }, onRemove = { act(arrayOf("t" to "unqueue", "i" to i)) })
            }
        }
        val music = st.room.o("music")
        val own = music.a("mine").objs()
        if (own.isNotEmpty()) {
            item { SectionTitle("My songs", Modifier.padding(horizontal = 18.dp)) }
            itemsIndexed(own, key = { _, it -> "o-" + it.s("sid") }) { _, it ->
                val song = mapOf("sid" to it.s("sid"), "name" to it.s("name"))
                SongRow("song:" + it.s("sid"), it.s("name"), if (it.i("by") == st.seat) "Added by you" else "Added by my love",
                    onPlay = { MusicSync.setListening(true); act(arrayOf("t" to "load", "song" to song, "queue" to false)) },
                    onQueue = { act(arrayOf("t" to "load", "song" to song, "queue" to true)); nav.toast("Added to the queue") }, onRemove = { drop = it })
            }
        }
        val favs = music.a("favs").objs()
        if (favs.isNotEmpty()) {
            item { SectionTitle("Our favourites", Modifier.padding(horizontal = 18.dp)) }
            itemsIndexed(favs, key = { i, it -> "f$i-" + it.s("vid") }) { _, it -> PlayItem(it, act, playYt) }
        }
        val recent = music.a("recent").objs()
        if (recent.isNotEmpty()) {
            item { SectionTitle("Recently played", Modifier.padding(horizontal = 18.dp)) }
            itemsIndexed(recent.take(15), key = { i, it -> "h$i-" + it.s("vid") }) { _, it -> PlayItem(it, act, playYt) }
        }
    }
    }
    if (sheet) AudiosSheet(songs, vid, w.b("playing"), onPlay = { l, i -> playFrom(l, i); sheet = false }, onQueue = { x -> act(arrayOf("t" to "load", "url" to x.vid, "title" to x.title, "queue" to true)); nav.toast("Added to the queue") }) { sheet = false }
    }
}

/** Where a song comes from: its singer when we know it. */
private fun from(ctx: android.content.Context, vid: String): String = if (vid.startsWith("song:")) "From a phone" else if (Logic.isAudio(vid)) Audios.of(ctx, vid)?.artist ?: "Audiomack" else "YouTube"

/** Audios: all your songs in one list. Tap one and it plays for both of you, and the rest follow. */
@Composable
private fun AudiosSheet(songs: List<Audios.Song>, now: String, playing: Boolean, onPlay: (List<Audios.Song>, Int) -> Unit, onQueue: (Audios.Song) -> Unit, onClose: () -> Unit) {
    val p = pal
    var q by remember { mutableStateOf("") }
    val shown = remember(q) { val t = q.trim().lowercase(); if (t.isEmpty()) songs else songs.filter { (it.title + " " + it.artist).lowercase().contains(t) } }
    val list = androidx.compose.foundation.lazy.rememberLazyListState(songs.indexOfFirst { it.vid == now }.let { if (it > 2) it - 2 else 0 })
    val up = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(Unit) { AmHost.covered.value = true; up.animateTo(0f, androidx.compose.animation.core.tween(480, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0.9f, 0.25f, 1f))) }
    DisposableEffect(Unit) { onDispose { AmHost.covered.value = false } }
    androidx.activity.compose.BackHandler { onClose() }
    Column(Modifier.fillMaxSize().graphicsLayer { translationY = up.value * size.height }.clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { }.statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Audios", style = PageTitle, modifier = Modifier.weight(1f))
            Icon(Icons.Rounded.Shuffle, "Play them mixed", tint = p.text, modifier = Modifier.size(48.dp).clip(CircleShape).pressable { onPlay(songs.shuffled(), 0) }.padding(11.dp))
            Icon(Icons.Rounded.KeyboardArrowDown, "Close", tint = p.text, modifier = Modifier.size(48.dp).clip(CircleShape).pressable(onClick = onClose).padding(8.dp))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp).height(54.dp).lit(27.dp).padding(start = 20.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(q, { q = it }, Modifier.weight(1f).padding(vertical = 16.dp), singleLine = true, textStyle = T.body.copy(color = p.text), cursorBrush = SolidColor(p.accent),
                decorationBox = { inner -> Box { if (q.isEmpty()) Text("Find a song or singer", style = T.body, color = p.text2); inner() } })
            if (q.isNotEmpty()) Icon(Icons.Rounded.Close, "Clear", tint = p.text2, modifier = Modifier.size(40.dp).clip(CircleShape).pressable { q = "" }.padding(9.dp))
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().softEnds(top = 0.dp), state = list, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 150.dp)) {
            if (shown.isEmpty()) item { Text("No song with that name.", style = T.body, color = p.text2, modifier = Modifier.padding(14.dp)) }
            itemsIndexed(shown, key = { _, x -> x.id }) { _, x ->
                val on = x.vid == now
                Row(Modifier.fillMaxWidth().pressable { onPlay(songs, songs.indexOf(x)) }.then(if (on) Modifier.lit(26.dp) else Modifier).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Sleeve(x.title, x.id, Modifier.size(50.dp).clip(RoundedCornerShape(16.dp)))
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(x.title, style = T.head, color = p.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(x.artist, style = T.caption, color = p.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (on) Icon(if (playing) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Playing now", tint = Rose, modifier = Modifier.padding(end = 10.dp).size(26.dp))
                    else Icon(Icons.AutoMirrored.Rounded.QueueMusic, "Add to queue", tint = p.text2, modifier = Modifier.size(44.dp).clip(CircleShape).pressable { onQueue(x) }.padding(10.dp))
                }
            }
        }
    }
}

private val SLEEVES = listOf(0xFFFFB347 to 0xFFFF5F8F, 0xFFFF8A5C to 0xFF7A1238, 0xFFE23B3B to 0xFF1C0408, 0xFFC27BFF to 0xFFFF5F97, 0xFFFFD98A to 0xFFB06A12, 0xFFFF8FB6 to 0xFF3A1656, 0xFF7FA8FF to 0xFF2A1466)

/** A song's cover, made from its name: a light that falls into the dark, and one letter. */
@Composable
fun Sleeve(title: String, id: String, modifier: Modifier) {
    val h = remember(id) { id.fold(7) { a, c -> a * 31 + c.code } and 0x7FFFFFFF }
    val (a, b) = SLEEVES[h % SLEEVES.size]
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val big = maxWidth.value
        Canvas(Modifier.fillMaxSize()) { if (size.width > 1f) drawRect(androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color(a), Color(b)), Offset(size.width * (0.2f + 0.15f * ((h shr 4) % 4)), size.height * 0.25f), size.width * 1.05f)) }
        Text(title.trim().take(1).uppercase().ifEmpty { "♥" }, style = cap(big * 0.42f, Color.White.copy(alpha = 0.92f)))
    }
}

@Composable
private fun PlayItem(it: JsonObject, act: (Array<out Pair<String, Any?>>) -> Unit, playYt: (String, String, Boolean) -> Unit) {
    val nav = LocalNav.current
    val v = it.s("vid")
    val song = it.o("song")
    SongRow(v, it.s("title").ifEmpty { song.s("name").ifEmpty { "Song" } }, from(LocalContext.current, v),
        onPlay = {
            MusicSync.setListening(true)
            if (v.startsWith("song:")) act(arrayOf("t" to "load", "song" to mapOf("sid" to v.removePrefix("song:"), "name" to song.s("name").ifEmpty { it.s("title") }), "queue" to false))
            else if (Logic.isAudio(v)) act(arrayOf("t" to "load", "url" to v, "title" to it.s("title")))
            else playYt(v, it.s("title"), false)
        },
        onQueue = {
            if (v.startsWith("song:")) act(arrayOf("t" to "load", "song" to mapOf("sid" to v.removePrefix("song:"), "name" to song.s("name").ifEmpty { it.s("title") }), "queue" to true))
            else if (Logic.isAudio(v)) act(arrayOf("t" to "load", "url" to v, "title" to it.s("title"), "queue" to true))
            else playYt(v, it.s("title"), true)
            nav.toast("Added to the queue")
        })
}

@Composable
private fun SongRow(vid: String, title: String, sub: String, onPlay: () -> Unit, onQueue: (() -> Unit)? = null, onRemove: (() -> Unit)? = null) {
    val p = pal
    Row(Modifier.fillMaxWidth().pressable(onClick = onPlay).padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Art(vid, title, Modifier.size(50.dp).clip(RoundedCornerShape(16.dp)))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title.ifEmpty { "YouTube video" }, style = T.head, color = p.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotEmpty()) Text(sub, style = T.caption, color = p.text3, maxLines = 1)
        }
        if (onQueue != null) Icon(Icons.AutoMirrored.Rounded.QueueMusic, "Add to queue", tint = p.text2, modifier = Modifier.size(40.dp).clip(CircleShape).pressable(onClick = onQueue).padding(9.dp))
        if (onRemove != null) Icon(Icons.Rounded.Close, "Remove", tint = p.text3, modifier = Modifier.size(40.dp).clip(CircleShape).pressable(onClick = onRemove).padding(10.dp))
    }
}

@Composable
private fun Art(vid: String, title: String, modifier: Modifier) {
    if (Logic.isYouTube(vid)) PrivateImage("https://i.ytimg.com/vi/$vid/mqdefault.jpg", modifier) else Sleeve(title, vid, modifier)
}

@Composable
private fun NowPlaying(st: ConnState, conn: RoomConn, yt: Boolean, audio: Boolean, listening: Boolean, ytDur: Float, act: (Array<out Pair<String, Any?>>) -> Unit, list: androidx.compose.foundation.lazy.LazyListState, uploading: Boolean, onAudioOnly: () -> Unit, onStart: () -> Unit) {
    val p = pal
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val w = st.watch
    val vid = w.s("vid")
    val playing = w.b("playing")
    var now by remember { mutableLongStateOf(conn.now()) }
    LaunchedEffect(playing) { while (true) { now = conn.now(); delay(500) } }
    val pos = Logic.watchPos(w, now)
    val songDur = MusicService.player?.duration?.takeIf { it > 0 && !yt && !audio && listening }?.div(1000.0) ?: 0.0
    val dur = if (yt) ytDur.toDouble() else if (audio) AmHost.duration.floatValue.toDouble() else songDur
    var dragging by remember { mutableStateOf<Float?>(null) }
    val isFav = st.room.o("music").a("favs").objs().any { it.s("vid") == vid }
    val frac = if (dur > 0) ((dragging?.toDouble() ?: (pos / dur))).toFloat().coerceIn(0f, 1f) else 0f
    val toggle: () -> Unit = { if (vid.isEmpty()) onStart() else if (playing && (yt || listening)) act(arrayOf("t" to "pause", "pos" to pos)) else { MusicSync.setListening(true); if (!playing) act(arrayOf("t" to "play")) } }
    val on = playing && (yt || listening)
    // the light round the heart shows how far the song is
    val both = st.pres.online[st.other] && playing
    val step = (pos / 8).toInt()
    LaunchedEffect(on, dur, both, step, vid) { Lights.song(on && !yt, pos, if (dur > 0) dur else 1e6, both) }
    DisposableEffect(Unit) { onDispose { Lights.song(false, pos, if (dur > 0) dur else 1e6, false) } }
    val dens = LocalDensity.current.density
    val seek by androidx.compose.runtime.rememberUpdatedState<(Float) -> Unit> { f -> if (dur > 0) act(arrayOf("t" to "seek", "pos" to f * dur)) }
    val tap by androidx.compose.runtime.rememberUpdatedState(toggle)
    val can by androidx.compose.runtime.rememberUpdatedState(dur > 0 && vid.isNotEmpty())
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (!yt) {
            val high = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.44f).coerceIn(230f, 330f)
            val me = remember { FloatArray(2) }
            Box(Modifier.fillMaxWidth().height(high.dp).lightPlace("mus", list = list), contentAlignment = Alignment.Center) {
                val clock = rememberSlowSeconds()
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(app.xoolo.arcade.R.drawable.x_heart), if (on) "Pause" else "Play", Modifier.size(176.dp).graphicsLayer {
                    val t = clock.floatValue; val u = (t * 1.27f) % 1f
                    val beat = if (on) kotlin.math.exp(-u * 6f) * 0.8f else 0f; val k = (1f + beat * 0.08f) * minOf(1f, high / 330f)
                    scaleX = k; scaleY = k; translationY = (kotlin.math.sin(t * 1.3f) * 3f - 2f) * density; rotationZ = kotlin.math.sin(t * 0.7f) * 1.6f
                })
                // tap the heart to play; slide round its light to move through the song
                Box(Modifier.size(270.dp).onGloballyPositioned { val o = it.positionInRoot(); me[0] = o.x; me[1] = o.y }.pointerInput(Unit) {
                    awaitEachGesture {
                        val d = awaitFirstDown(requireUnconsumed = false)
                        var held = false; var far = 0f; var last = d.position
                        val ox = me[0]; val oy = me[1]
                        if (can) Lights.drag((ox + d.position.x) / dens, (oy + d.position.y) / dens, 0) { f -> if (f >= 0f) { held = true; dragging = f } }
                        while (true) {
                            val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break
                            far = maxOf(far, (c.position - d.position).getDistance()); last = c.position
                            if (!c.pressed) { if (!held && far < 10 * dens && !c.isConsumed) tap(); break }
                            if (held) { c.consume(); Lights.drag((ox + last.x) / dens, (oy + last.y) / dens, 1) { f -> if (f >= 0f) dragging = f } } else if (c.isConsumed) break
                        }
                        if (held) Lights.drag(0f, 0f, 2) { f -> if (f >= 0f) seek(f); dragging = null }
                    }
                })
            }
        }
        if (vid.isNotEmpty() && dur > 0) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 26.dp)) { Text(Logic.fmtSecs(dragging?.let { it * dur } ?: pos.coerceAtMost(dur)), style = T.small, color = Ink3, modifier = Modifier.weight(1f)); Text(Logic.fmtSecs(dur), style = T.small, color = Ink3) }
            if (yt || !Lights.works.value) NeonSeek(frac, { dragging = it }, { dragging?.let { f -> seek(f) }; dragging = null }, Modifier.padding(horizontal = 24.dp))
        } // (without the song's length there is nothing true to show: the shared clock can run past the end)
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(44.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                val title = w.s("title").ifEmpty { w.o("song").s("name").ifEmpty { if (vid.isEmpty()) "Play us something" else "Now playing" } }
                Text(title, style = cap(if (title.length > 26) 21f else 27f), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                Text(if (vid.isEmpty()) "It plays for both of you" else if (playing && !yt && !listening) "Playing for my love. Tap ▶ to listen too" else from(ctx, vid), style = T.caption, color = Ink2, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
            }
            if (vid.isEmpty()) Spacer(Modifier.width(44.dp)) else Icon(if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (isFav) "Remove from favourites" else "Favourite", tint = if (isFav) Rose else Ink2,
                modifier = Modifier.size(44.dp).pressable {
                    scope.launch { try { conn.act(app.xoolo.arcade.core.jo("t" to "mfav", "vid" to vid, "title" to w.s("title"), "song" to w.o("song"))) } catch (e: Exception) { nav.toast(e.userText()) } }
                }.padding(10.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            val has = vid.isNotEmpty(); val rep = w.s("repeat").ifEmpty { "auto" }
            Ic(app.xoolo.arcade.R.drawable.i_shuf, if (w.b("shuffle")) "Shuffle on" else "Shuffle off", size = 52.dp, art = 26.dp, tint = if (w.b("shuffle")) Color(0xFFFFB98A) else Ink3, enabled = has) { act(arrayOf("t" to "shuffle")) }
            Ic(app.xoolo.arcade.R.drawable.i_prev, "Previous", size = 52.dp, art = 26.dp, tint = if (has) Ivory else Ink3, enabled = has) { Lights.pulse(true, back = true); act(arrayOf("t" to "prev")) }
            Ic(if (on) app.xoolo.arcade.R.drawable.i_pause else app.xoolo.arcade.R.drawable.i_play, if (on) "Pause" else "Play", size = 76.dp, art = 32.dp, tint = Color(0xFF1D0A14), bg = Ivory, onClick = toggle)
            Ic(app.xoolo.arcade.R.drawable.i_next, "Next", size = 52.dp, art = 26.dp, tint = if (has) Ivory else Ink3, enabled = has) { Lights.pulse(false); act(arrayOf("t" to "next")) }
            Box { Ic(app.xoolo.arcade.R.drawable.i_rep, "Repeat: $rep", size = 52.dp, art = 26.dp, tint = if (rep == "auto") Ink3 else Color(0xFFFFB98A), enabled = has) { act(arrayOf("t" to "repeat")) }; if (rep == "one") Text("1", style = T.small.copy(fontSize = 11.sp), color = Color(0xFFFFB98A), modifier = Modifier.align(Alignment.TopEnd).padding(9.dp)) }
        }
        if (vid.isNotEmpty()) {
        if (yt && YtHost.closed.value == vid + "#" + w.l("run")) { Spacer(Modifier.height(10.dp)); XButton("Bring the video back", icon = Icons.Rounded.PlayArrow) { YtHost.closed.value = "" } }
        if (yt) { Spacer(Modifier.height(10.dp)); XButton(if (uploading) "Adding the song…" else "Play as audio only", enabled = !uploading, icon = Icons.Rounded.Headphones, onClick = onAudioOnly) }
        if (!yt && listening && playing) { Spacer(Modifier.height(10.dp)); XButton("Stop on this phone", icon = Icons.Rounded.Headphones) { MusicSync.setListening(false) } }
        }
    }
}

private fun youtubeId(input: String): String? {
    val t = input.trim()
    if (Regex("^[A-Za-z0-9_-]{11}$").matches(t) && t.any { it.isDigit() || it == '_' || it == '-' }) return t
    val m = Regex("(?:youtu\\.be/|youtube\\.com/(?:watch\\?(?:.*&)?v=|shorts/|embed/|live/))([A-Za-z0-9_-]{11})").find(t) ?: return null
    return m.groupValues[1]
}
