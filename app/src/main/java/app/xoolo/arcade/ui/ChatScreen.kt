package app.xoolo.arcade.ui

import app.xoolo.arcade.push.Ding
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.rounded.PhotoCamera

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import app.xoolo.arcade.Xoolo
import app.xoolo.arcade.core.ChatMsg
import app.xoolo.arcade.core.ConnState
import app.xoolo.arcade.core.Logic
import app.xoolo.arcade.core.Pending
import app.xoolo.arcade.core.b
import app.xoolo.arcade.core.d
import app.xoolo.arcade.core.i
import app.xoolo.arcade.core.jo
import app.xoolo.arcade.core.l
import app.xoolo.arcade.core.s
import app.xoolo.arcade.core.userText
import app.xoolo.arcade.core.Uploads
import app.xoolo.arcade.data.Content
import app.xoolo.arcade.data.Images
import app.xoolo.arcade.data.VoicePlayer
import app.xoolo.arcade.data.VoiceRecorder
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private val REACTS = listOf("❤️", "😂", "😮", "🥺", "👍", "🔥")
/** Every other reaction, in the sheet under the quick six. */
private val MORE_REACTS = listOf(
    "😍", "🥰", "😘", "😚", "😗", "🤗", "🤭", "🫶", "💕", "💞", "💓", "💗", "💖", "💘", "💝", "💋", "🌹", "🌸", "✨", "💯", "😀", "😁", "😄", "😅", "🤣", "🙂", "😉", "😊", "😇", "🤩", "😜", "🤪", "😝", "😋", "😎", "🥳", "😏", "😌", "😴", "🤤", "🙄", "😬", "🤔", "🤨", "😐", "😶", "🫣", "🫢", "🤫", "😳", "🥹", "😢", "😭", "😤", "😠", "😡", "🤬", "😱", "😨", "😰", "😔", "😞", "🥲", "😩", "😫", "🤯", "🤒", "🤧", "🥴", "😵", "🙈", "🙉", "🙊", "💀", "👻", "🤡", "💩", "😈", "👀", "🫠", "👎", "👌", "🤌", "🤏", "✌️", "🤞", "🫰", "🤟", "🤙", "👈", "👉", "👆", "👇", "👋", "👏", "🙌", "🤲", "🙏", "💪", "🫂", "🎉", "🎂", "🎁", "🎈", "🏆", "⭐", "🌙", "☀️", "🌈", "⚡", "💦", "💤", "💔", "❤️‍🔥", "🩷", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍", "🤎", "🍓", "🍒", "🍫", "🍕", "🍔", "🍟", "☕", "🐻", "🐰", "🐱", "🐶", "🦋", "🐥", "👑", "💍", "📞", "🎵",
)

/** One row in the list: a message, a pending (sending / failed) message, or a day line. */
private sealed interface Row0 { val key: String }
private data class MsgRow(val m: ChatMsg, val first: Boolean) : Row0 { override val key get() = "m${m.id}" }
private data class PendRow(val p: Pending) : Row0 { override val key get() = "p${p.cid}" }
private data class DayRow(val label: String, val at: Long) : Row0 { override val key get() = "d$at" }

/** What you were writing stays while you look at another page. */
private object Draft { var text = "" }

/** The chat stands in the two lights (true), or on a background you picked (false). */
private val LocalLights = androidx.compose.runtime.compositionLocalOf { true }
private val LocalIsHim = androidx.compose.runtime.compositionLocalOf { true }

/** The chat, in the colours of the background you picked. */
@Composable
fun ChatScreen(st: ConnState) {
    val look = ChatLooks.now(LocalContext.current)
    // on the light background the phone's own clock and battery turn dark, so you can still read them
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(look.id) {
        val bars = (view.context as? android.app.Activity)?.window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        bars?.isAppearanceLightStatusBars = look.id == "blush"
        onDispose { bars?.isAppearanceLightStatusBars = false }
    }
    XTheme(remember(look) { look.pal() }) { Box(Modifier.fillMaxSize()) { ChatBackground(look, Modifier.fillMaxSize()); androidx.compose.runtime.CompositionLocalProvider(LocalLights provides (look.id == "lights"), LocalIsHim provides (st.myRole == "her-man")) { ChatBody(st, look) } } }
}

@Composable
private fun ChatBody(st: ConnState, look: ChatLook) {
    val p = pal
    val nav = LocalNav.current
    val conn = nav.conn
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    var text by remember { mutableStateOf(Draft.text) }
    var looks by remember { mutableStateOf(false) }
    var reply by remember { mutableStateOf<ChatMsg?>(null) }
    val haptic = LocalHapticFeedback.current
    var editing by remember { mutableStateOf<ChatMsg?>(null) }
    var menu by remember { mutableStateOf<ChatMsg?>(null) }
    var viewPhoto by remember { mutableStateOf<String?>(null) }
    var viewVideo by remember { mutableStateOf<String?>(null) }
    var once by remember { mutableStateOf<Pair<String, String>?>(null) } // (url, kind) + token in onceTok
    var onceTok by remember { mutableStateOf("") }
    var uploading by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var recSecs by remember { mutableIntStateOf(0) }
    var loadingOlder by remember { mutableStateOf(false) }
    val recorder = remember { VoiceRecorder(ctx) }

    // reactions: the latest one per person per message ('✕' removes it)
    val reacts = remember(st.chat) {
        val m = HashMap<Long, MutableList<ChatMsg>>()
        for (r in st.chat) if (r.kind == "reaction") { val l = m.getOrPut(r.target) { mutableListOf() }; l.removeAll { it.seat == r.seat }; if (r.emoji != "✕") l += r }
        m
    }
    val played = remember(st.chat) { st.chat.filter { it.kind == "played" }.map { it.target }.toSet() }
    val byId = remember(st.chat) { st.chat.associateBy { it.id } }
    val visible = remember(st.chat) { st.chat.filter { !it.isEvent } }
    val rows: List<Row0> = remember(visible, st.pending) {
        val out = ArrayList<Row0>()
        var lastDay = ""; var lastSeat = -1; var lastAt = 0L
        for (m in visible) {
            val d = Logic.localDay(m.at)
            if (d != lastDay) { out += DayRow(Logic.dayLabel(m.at), m.at); lastDay = d; lastSeat = -1 }
            out += MsgRow(m, m.seat != lastSeat || m.at - lastAt > 5 * 60_000)
            lastSeat = m.seat; lastAt = m.at
        }
        st.pending.forEach { out += PendRow(it) }
        out.reversed() // newest first for the reversed list
    }
    val atBottom by remember { derivedStateOf { list.firstVisibleItemIndex <= 1 } }
    val myLastId = visible.lastOrNull { it.seat == st.seat }?.id ?: 0L
    val partnerLast = visible.lastOrNull { it.seat == st.other }?.id ?: 0L

    // Seen only when the chat is open, the app is in front, and you're at the newest message (like the website)
    LaunchedEffect(partnerLast, atBottom, Xoolo.foreground) { if (atBottom && Xoolo.foreground && partnerLast > 0) conn.markRead(partnerLast) }
    LaunchedEffect(atBottom) { conn.status("chat", if (atBottom) "" else "up") }
    DisposableEffect(Unit) { Xoolo.chatVisible = true; onDispose { Xoolo.chatVisible = false; if (recording) recorder.cancel() } }
    // load older messages when the top is reached
    val rowCount by rememberUpdatedState(rows.size)
    val hasOlder by rememberUpdatedState(st.hasOlder && visible.isNotEmpty())
    LaunchedEffect(list) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.distinctUntilChanged().collect { last ->
            if (last >= rowCount - 3 && hasOlder && !loadingOlder) { loadingOlder = true; runCatching { conn.loadOlder() }; loadingOlder = false }
        }
    }
    // new message from me → jump to the bottom
    LaunchedEffect(myLastId, st.pending.size) { if (rows.isNotEmpty()) list.animateScrollToItem(0) }
    // a new message from my love scrolls into view by itself (only someone far up in old messages is left there; the arrow takes them down)
    val firstLast = remember { partnerLast }
    LaunchedEffect(partnerLast) { if (partnerLast != firstLast && list.firstVisibleItemIndex <= 12 && rows.isNotEmpty()) list.animateScrollToItem(0) }
    LaunchedEffect(text, editing) { if (editing == null) Draft.text = text }
    val paperBack = look.id != "lights"; val iAmHim = st.myRole == "her-man"
    val seenPluck = remember { longArrayOf(myLastId, partnerLast) }
    LaunchedEffect(myLastId, partnerLast) {
        if (partnerLast > seenPluck[1] && !paperBack) Lights.burst(37f, 60f, 12, if (st.myRole == "her-man") 1 else 0, 70f) // a few sparks from her picture
        seenPluck[0] = maxOf(seenPluck[0], myLastId); seenPluck[1] = maxOf(seenPluck[1], partnerLast)
    }
    LaunchedEffect(recording) { while (recording) { recSecs = recorder.seconds; if (recSecs >= 150) break; delay(250) } }

    var picked by remember { mutableStateOf<android.net.Uri?>(null) } // chosen from the gallery, waiting for "Send"
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) picked = uri
    }
    fun sendPicked(uri: android.net.Uri, oneTime: Boolean) {
        val rp: Long = reply?.id ?: 0L; picked = null; reply = null
        scope.launch {
            uploading = true
            try {
                val s = Images.forChat(ctx, uri)
                val ok = if (oneTime) app.xoolo.arcade.data.Snap.send(conn, s.bytes, s.w, s.h, true) else Uploads(conn).sendChatPhoto(s.bytes, rp)
                if (!ok) nav.toast("Couldn’t send that photo. Try again.")
            }
            catch (e: Exception) { nav.toast(if (e is app.xoolo.arcade.core.ApiError) e.userText() else e.message ?: "Couldn’t send that photo") }
            uploading = false
        }
    }
    val micAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (!ok) nav.toast("Allow the microphone to send voice messages") }
    fun startRec() {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { micAsk.launch(Manifest.permission.RECORD_AUDIO); return }
        try { recorder.start(); recording = true; conn.status("recording") } catch (e: Exception) { nav.toast("Couldn’t start the microphone") }
    }
    fun stopRec(send: Boolean) {
        recording = false; conn.status("chat", if (atBottom) "" else "up")
        if (!send) { recorder.cancel(); return }
        val r = recorder.stop() ?: run { nav.toast("Hold on a little longer to record"); return }
        scope.launch { uploading = true; try { Uploads(conn).sendVoice(r.first, r.second) } catch (e: Exception) { nav.toast(e.userText()) }; uploading = false }
    }
    fun send() {
        val t = text.trim(); if (t.isEmpty()) return
        val ed = editing
        if (ed != null) { editing = null; text = ""; scope.launch { try { conn.editMsg(ed.id, t) } catch (e: Exception) { nav.toast(e.userText()) } }; return }
        val rp = reply?.id ?: 0; text = ""; reply = null
        scope.launch { conn.sendText(t, rp) }
    }

    val boxInk = if (look.id == "blush") look.hersInk else look.words
    val partner = st.partner
    val status = Logic.partnerStatus(st.pres, st.other, partner != null)
    Column(Modifier.fillMaxSize().imePadding()) {
        // header: her picture in her light, her name and how she is
        val kb = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
        Box(Modifier.fillMaxWidth().statusBarsPadding().height(76.dp).drawBehind { drawLine(Brush.horizontalGradient(listOf(Color(0x57FFC35A), Color(0x57FF7BA5))), Offset(18.dp.toPx(), size.height), Offset(size.width - 18.dp.toPx(), size.height), 1.dp.toPx()) }) {
            val face = st.players.firstOrNull { it.i("seat") == st.other }.s("photo").takeIf { it.isNotEmpty() }?.let { conn.mediaUrl(it) }
            Row(Modifier.fillMaxSize().padding(start = 13.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).lightPlace("av").border(1.8.dp, if (status.live) (if (iAmHim) Rose else Gold) else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
                    if (face == null) Orb(!iAmHim, 38.dp) else Box(Modifier.size(38.dp).clip(CircleShape)) { PrivateImage(face, Modifier.fillMaxSize()) }
                }
                Column(Modifier.weight(1f).padding(start = 13.dp)) {
                    Text("My love", style = cap(20f, p.text))
                    Text(status.text.replace("Last seen ", "Seen ").replace(" at ", " "), style = CT.caption, color = if (status.kind == "typing" || status.kind == "recording") (if (paperBack) p.text else if (iAmHim) Color(0xFFFF9DBB) else Gold) else p.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Rounded.Palette, "Change the chat background", tint = p.text, modifier = Modifier.size(44.dp).pressable { looks = true }.padding(11.dp))
                CallButtons(st)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (st.room == null && st.chat.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Spinner() }
            else if (rows.isEmpty()) EmptyNote("Say hello 💌", "Your messages are private to the two of you.", Modifier.align(Alignment.Center))
            LazyColumn(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(0f to Color.Transparent, (26.dp.toPx() / size.height).coerceIn(0.001f, 0.4f) to Color.Black, (1f - 14.dp.toPx() / size.height).coerceIn(0.5f, 0.999f) to Color.Black, 1f to Color.Transparent), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
            }, state = list, reverseLayout = true, contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 20.dp, bottom = 12.dp)) {
                items(rows, key = { it.key }) { row ->
                    when (row) {
                        is DayRow -> Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) { Text(row.label, style = CT.small, color = if (paperBack) p.text else p.text3, modifier = if (paperBack) Modifier.clip(RoundedCornerShape(999.dp)).background(p.ink.copy(alpha = 0.62f)).padding(horizontal = 14.dp, vertical = 5.dp) else Modifier.padding(vertical = 4.dp)) }
                        is PendRow -> PendingBubble(row.p, conn)
                        is MsgRow -> {
                            val m = row.m
                            val mine = m.seat == st.seat
                            SwipeReply(m.id, on = !m.deleted && m.kind != "system" && m.kind != "call", onReply = { reply = m; editing = null }, modifier = Modifier.padding(top = if (row.first) 11.dp else 3.dp).animateItem()) {
                            Column(Modifier.fillMaxWidth(), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
                                Column {
                                Bubble(m, mine, row.first, byId[m.reply], st,
                                    onLong = { if (!m.deleted && m.kind != "system" && m.kind != "call") menu = m },
                                    onLove = {
                                        if (!m.deleted) {
                                            val loved = reacts[m.id]?.any { it.seat == st.seat && it.emoji == "❤️" } == true
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            scope.launch { conn.react(m.id, if (loved) "✕" else "❤️") }
                                        }
                                    },
                                    onPhoto = { viewPhoto = it }, onVideo = { viewVideo = it },
                                    onOnce = {
                                        scope.launch {
                                            try { val r = conn.post("vo", "what" to "open", "target" to m.id); onceTok = r.s("token"); once = conn.viewOnceUrl(onceTok) to r.s("kind") }
                                            catch (e: Exception) { nav.toast(e.userText()) }
                                        }
                                    },
                                    onVoice = { url -> VoicePlayer.toggle(ctx, "v${m.id}", url); if (!mine && m.id !in played) scope.launch { runCatching { conn.sendMsg(jo("kind" to "played", "target" to m.id)) } } })
                                reacts[m.id]?.takeIf { it.isNotEmpty() }?.let { rs ->
                                    Row(Modifier.offset(y = (-9).dp).padding(start = if (mine) 8.dp else 0.dp, end = if (mine) 0.dp else 8.dp).align(if (mine) Alignment.Start else Alignment.End).height(28.dp).clip(RoundedCornerShape(14.dp)).background(if (paperBack) p.surf2 else Color(0xFF2A0F20)).border(2.dp, if (paperBack) p.line else Color(0xFF0B0610), RoundedCornerShape(14.dp)).padding(horizontal = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                        rs.forEach { r -> Text(r.emoji, fontSize = 13.sp) }
                                    }
                                }
                                }
                                if (mine && m.id == myLastId && !m.deleted) Receipt(Logic.receipt(m.id, st.pres, st.other), iAmHim, if (paperBack) p.text else p.text3)
                            }
                            }
                        }
                    }
                }
                if (loadingOlder) item(key = "older") { Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) { Spinner(18.dp) } }
            }
            // chat magic: a lone ❤️ / 🔥 / 😂 … floats up the screen for both of you (new messages only, not old ones)
            val firstSeen = remember { st.chat.lastOrNull()?.id ?: 0L }
            var rain by remember { mutableStateOf<Pair<String, Long>?>(null) }
            var aura by remember { mutableStateOf(0L) }
            val newest = st.chat.lastOrNull { !it.isEvent && it.kind == "text" && !it.deleted }
            val buzz = Haptic()
            LaunchedEffect(newest?.id) {
                val m = newest ?: return@LaunchedEffect
                // the last message with a sound that has not had its moment yet, even if it came while you were away
                val done = Xoolo.prefs.p.getLong("fxSeen", 0L)
                val from = if (done == 0L) firstSeen else done
                val special = st.chat.lastOrNull { it.id > from && !it.isEvent && it.kind == "text" && !it.deleted && chatFx(it.text) != null }
                if (m.id > done) Xoolo.prefs.p.edit().putLong("fxSeen", m.id).apply()
                special?.let { s ->
                    val fx = chatFx(s.text)!!
                    Ding.fx(ctx, fx)
                    if (fx == "xoolo") aura = s.id else fxRain(fx)?.let { rain = it to s.id }
                }
                if (m.id <= firstSeen) return@LaunchedEffect
                val t = m.text.trim()
                if (t in RAIN && chatFx(t) == null) rain = t to m.id
                if (m.seat != st.seat) buzz(android.view.HapticFeedbackConstants.CONFIRM)
            }
            rain?.let { (e, k) -> EmojiRain(e, k, Modifier.fillMaxSize()) }
            if (aura != 0L) XooloAura(aura)
            if (!atBottom) Box(Modifier.align(Alignment.BottomEnd).padding(14.dp).size(42.dp).clip(CircleShape).background(if (paperBack) p.surf2 else p.surf2).border(1.dp, p.line2, CircleShape).pressable { scope.launch { list.animateScrollToItem(0) } }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.KeyboardArrowDown, "Newest", tint = p.text)
            }
        }
        if (uploading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = p.accent, trackColor = p.surf)
        // reply / edit bar
        (editing ?: reply)?.let { r ->
            Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth().then(if (paperBack) Modifier.clip(RoundedCornerShape(22.dp)).background(p.surf) else Modifier.lit(22.dp)).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (editing != null) Icons.Rounded.Edit else Icons.AutoMirrored.Rounded.Reply, null, tint = p.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (editing != null) "Editing message" else if (r.seat == st.seat) "Replying to yourself" else "Replying to My love", style = CT.small, color = p.accent)
                    Text(preview(ctx, r), style = CT.caption, color = p.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Rounded.Close, "Cancel", tint = p.text2, modifier = Modifier.size(32.dp).clip(CircleShape).pressable { if (editing != null) text = ""; editing = null; reply = null }.padding(6.dp))
            }
        }
        // composer
        Row(Modifier.fillMaxWidth().then(if (kb) Modifier else Modifier.navigationBarsPadding()).padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = if (kb) 12.dp else 88.dp), verticalAlignment = Alignment.Bottom) {
            if (recording) {
                Row(Modifier.weight(1f).heightIn(min = 50.dp).then(if (paperBack) Modifier.clip(RoundedCornerShape(25.dp)).background(p.surf2) else Modifier.lit(25.dp)).padding(horizontal = 19.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(p.bad)); Spacer(Modifier.width(10.dp))
                    Text("Recording ${Logic.fmtSecs(recSecs.toDouble())}", style = CT.body, color = p.text, modifier = Modifier.weight(1f))
                    Text("Cancel", style = CT.caption, color = p.text2, modifier = Modifier.pressable { stopRec(false) }.padding(8.dp))
                }
                Spacer(Modifier.width(8.dp))
                RoundAction(null, "Send voice message", primary = true, him = iAmHim, art = app.xoolo.arcade.R.drawable.i_send) { stopRec(true) }
            } else {
                Row(Modifier.weight(1f).heightIn(min = 50.dp).then(if (paperBack) Modifier.clip(RoundedCornerShape(25.dp)).background(p.surf2) else Modifier.lit(25.dp)).padding(start = 19.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(text, { text = it; if (editing == null && it.isNotEmpty()) conn.typing() }, Modifier.weight(1f).padding(vertical = 12.dp),
                        textStyle = CT.body.copy(color = boxInk), cursorBrush = SolidColor(p.accent), maxLines = 6, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences),
                        decorationBox = { inner -> Box { if (text.isEmpty()) Text(if (editing != null) "Edit message" else "Message", style = CT.body, color = boxInk.copy(alpha = if (paperBack) 0.74f else 0.46f)); inner() } })
                    if (text.isBlank() && editing == null) Icon(painterResource(app.xoolo.arcade.R.drawable.i_cam), "Take a snap", tint = p.text2, modifier = Modifier.size(42.dp).clip(CircleShape).pressable(enabled = !uploading) { SnapCam.open.value = true }.padding(9.dp))
                    if (text.isBlank() && editing == null) Icon(painterResource(app.xoolo.arcade.R.drawable.i_img), "Send a photo", tint = p.text2, modifier = Modifier.size(42.dp).clip(CircleShape).pressable(enabled = !uploading) { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }.padding(9.dp))
                }
                Spacer(Modifier.width(8.dp))
                if (text.isBlank() && editing == null) RoundAction(null, "Record a voice message", primary = true, enabled = !uploading, him = iAmHim, art = app.xoolo.arcade.R.drawable.i_mic) { startRec() }
                else RoundAction(null, if (editing != null) "Save" else "Send", primary = true, him = iAmHim, art = if (editing != null) app.xoolo.arcade.R.drawable.i_check else app.xoolo.arcade.R.drawable.i_send) { send() }
            }
        }
    }

    val bgPick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            try { val b = Images.shrink(ctx, uri, 2000, 1_500_000).bytes; kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ChatLooks.photo(ctx).writeBytes(b) }; ChatLooks.choose("own") }
            catch (e: Exception) { nav.toast(e.message ?: "Couldn’t open that picture") }
        }
    }
    if (looks) ChatLookSheet(look, onPhoto = { bgPick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, onClose = { looks = false })
    menu?.let { m -> MessageMenu(m, m.seat == st.seat, reacts[m.id]?.any { it.seat == st.seat } == true, reacts[m.id]?.firstOrNull { it.seat == st.seat }?.emoji,
        onReact = { e, mineAlready -> menu = null; scope.launch { conn.react(m.id, if (mineAlready) "✕" else e) } },
        onReply = { menu = null; reply = m; editing = null },
        onCopy = { menu = null; (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("message", m.text)); nav.toast("Copied") },
        onEdit = { menu = null; editing = m; reply = null; text = m.text },
        onUnsend = { menu = null; scope.launch { try { conn.unsendMsg(m.id) } catch (e: Exception) { nav.toast(e.userText()) } } },
        onClose = { menu = null }) }
    picked?.let { u -> SendPhoto(u, onClose = { picked = null }) { oneTime -> sendPicked(u, oneTime) } }
    viewPhoto?.let { url -> FullPhoto(url) { viewPhoto = null } }
    viewVideo?.let { url -> FullVideo(url) { viewVideo = null } }
    once?.let { (url, kind) ->
        val close: () -> Unit = { val tok = onceTok; scope.launch { runCatching { conn.post("vo", "what" to "close", "vtok" to tok) } }; once = null }
        NoScreenshots()
        // leaving the app ends it: a one-time photo never waits on the screen or in the list of open apps
        androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { close() }
        Box(Modifier.fillMaxSize()) {
            if (kind == "video") FullVideo(url, onClose = close) else FullPhoto(url, onClose = close, keep = false)
            Text("① One time · screenshots are blocked", style = CT.small, color = Color.White.copy(alpha = 0.6f),
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 18.dp, start = 24.dp, end = 24.dp))
        }
    }
}

/** While this is on screen, Android blocks screenshots and screen recording of the app (the screen shows black in them). */
@Composable
fun NoScreenshots() {
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(view) {
        val win = (view.context as? android.app.Activity)?.window ?: generateSequence(view.context) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<android.app.Activity>().firstOrNull()?.window
        secureCount++
        win?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        // a moment later than the photo, so its last frame can't be caught either
        onDispose { view.postDelayed({ secureCount--; if (secureCount <= 0) win?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }, 600) }
    }
}
private var secureCount = 0

/** A photo from the gallery before it goes: keep it in the chat, or let it open one time only. */
@Composable
private fun SendPhoto(uri: android.net.Uri, onClose: () -> Unit, onSend: (Boolean) -> Unit) {
    val p = pal
    var oneTime by remember(uri) { mutableStateOf(false) }
    BackHandler { onClose() }
    NoLight()
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        coil.compose.AsyncImage(model = uri, contentDescription = "Your photo", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        Box(Modifier.statusBarsPadding().padding(10.dp).size(48.dp).clip(CircleShape).background(Color(0x88000000)).pressable(onClick = onClose), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.height(52.dp).clip(RoundedCornerShape(26.dp)).background(if (oneTime) Rose else Color(0xE625030C)).pressable { oneTime = !oneTime }.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("①", style = CT.title, color = if (oneTime) InkRed else Ivory0); Spacer(Modifier.width(9.dp))
                Text(if (oneTime) "Opens one time" else "One time", style = CT.head, color = if (oneTime) InkRed else Ivory0)
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.height(52.dp).clip(RoundedCornerShape(26.dp)).background(p.grad).pressable { onSend(oneTime) }.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Send", style = CT.head, color = p.accentInk); Spacer(Modifier.width(9.dp))
                Icon(Icons.AutoMirrored.Rounded.Send, null, tint = p.accentInk, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Her words sit on her bubble, which can be white. */
@Composable
private fun bubbleInk(): Color = ChatLooks.now(LocalContext.current).hersInk

/** True for one to three emojis and nothing else. */
private fun onlyEmoji(t0: String): Boolean {
    val t = t0.trim(); if (t.isEmpty() || t.length > 24) return false
    var n = 0; var i = 0; var joined = false
    while (i < t.length) {
        val c = t.codePointAt(i); i += Character.charCount(c)
        when {
            c == 0x200D -> joined = true
            c == 0xFE0F || c == 0x20E3 || c in 0x1F3FB..0x1F3FF || c in 0xE0020..0xE007F -> {}
            c in 0x1F1E6..0x1F1FF -> { n++; if (i < t.length && t.codePointAt(i) in 0x1F1E6..0x1F1FF) i += 2; joined = false }
            c in 0x1F300..0x1FAFF || c in 0x2600..0x27BF || c in 0x2B00..0x2BFF || c == 0x2764 || c == 0x203C || c == 0x2049 -> { if (!joined) n++; joined = false }
            else -> return false
        }
    }
    return n in 1..3
}

private fun preview(ctx: Context, m: ChatMsg): String = when {
    m.deleted -> "Message unsent"
    m.kind == "text" -> m.text
    m.kind == "photo" -> if (m.once) "① Photo" else "📷 Photo"
    m.kind == "video" -> if (m.once) "① Video" else "🎥 Video"
    m.kind == "voice" -> "🎤 Voice message"
    m.kind == "sticker" -> Content.sticker(ctx, m.sticker)?.let { "${Content.catEmoji(it.cat)} ${it.name}" } ?: "Sticker"
    else -> m.text.ifEmpty { "Message" }
}

@Composable
private fun RoundAction(icon: androidx.compose.ui.graphics.vector.ImageVector?, label: String, primary: Boolean, enabled: Boolean = true, him: Boolean = true, art: Int = 0, onClick: () -> Unit) {
    val p = pal
    val lights = LocalLights.current
    val fill = if (!primary || !enabled) SolidColor(p.surf2) else if (!lights) SolidColor(p.accent) else if (him) Brush.verticalGradient(listOf(Color(0xFFFFD481), Color(0xFFF59C2C))) else Brush.verticalGradient(listOf(Color(0xFFFF9DBE), Color(0xFFEF4A83)))
    val ink = if (!enabled) p.text3 else if (!primary) p.text else if (lights) (if (him) GoldInk else Color(0xFF3A0519)) else p.accentInk
    Box(Modifier.size(50.dp).pressable(enabled, onClick).clip(CircleShape).background(fill), contentAlignment = Alignment.Center) {
        if (icon != null) Icon(icon, label, tint = ink) else Icon(painterResource(art), label, tint = ink, modifier = Modifier.size(23.dp))
    }
}

/** Two rings: yours, and your love's that slides into it when the message is seen. */
@Composable
private fun Receipt(word: String, him: Boolean, color: Color) {
    val seen = word.startsWith("Seen"); val there = seen || word.startsWith("Deliv")
    val k by androidx.compose.animation.core.animateFloatAsState(if (seen) 1f else 0f, androidx.compose.animation.core.tween(700, easing = Drawer), label = "seen")
    Row(Modifier.padding(top = 4.dp, end = 3.dp).height(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(25.dp, 14.dp)) {
            val u = 1.dp.toPx(); val r = 5.5f * u; val s = androidx.compose.ui.graphics.drawscope.Stroke(2f * u)
            drawCircle(if (him) Gold else Rose, r, Offset(7f * u, 7f * u), style = s)
            if (there) drawCircle(androidx.compose.ui.graphics.lerp(Color(0x66FFF0E8), if (him) Rose else Gold, k), r, Offset((18f - 4f * k) * u, 7f * u), style = s)
        }
        Text(word, style = CT.small, color = color, modifier = Modifier.padding(start = 5.dp))
    }
}

/** Pull a message to the right to answer it: it follows your finger, an arrow grows behind it, and it springs back. */
@Composable
private fun SwipeReply(key: Long, on: Boolean, onReply: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val x = remember(key) { Animatable(0f) }
    val reply by rememberUpdatedState(onReply)
    val density = LocalDensity.current
    val far = with(density) { 60.dp.toPx() }
    val most = with(density) { 86.dp.toPx() }
    Box(modifier.fillMaxWidth().then(if (!on) Modifier else Modifier.pointerInput(key) {
        var pull = 0f
        detectHorizontalDragGestures(
            onDragStart = { pull = x.value },
            onDragEnd = { if (pull >= far) reply(); pull = 0f; scope.launch { x.animateTo(0f, spring(dampingRatio = 0.7f)) } },
            onDragCancel = { pull = 0f; scope.launch { x.animateTo(0f) } },
        ) { change, dx ->
            val next = (pull + dx).coerceIn(0f, most)
            if (next > 0f) change.consume()
            if (pull < far && next >= far) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            pull = next
            scope.launch { x.snapTo(next) }
        }
    })) {
        if (x.value > 1f) Icon(Icons.AutoMirrored.Rounded.Reply, null, tint = pal.accent, modifier = Modifier.align(Alignment.CenterStart).size(24.dp).graphicsLayer { val f = (x.value / far).coerceIn(0f, 1f); alpha = f; scaleX = 0.5f + 0.5f * f; scaleY = 0.5f + 0.5f * f })
        Box(Modifier.graphicsLayer { translationX = x.value }) { content() }
    }
}

@kotlin.OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Bubble(m: ChatMsg, mine: Boolean, first: Boolean, quoted: ChatMsg?, st: ConnState, onLong: () -> Unit, onLove: () -> Unit, onPhoto: (String) -> Unit, onVideo: (String) -> Unit, onOnce: () -> Unit, onVoice: (String) -> Unit) {
    val p = pal
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val lights = LocalLights.current; val him = mine == (st.myRole == "her-man")
    val near = if (first) 22.dp else 7.dp // bubbles that belong together sit close, with small corners between them
    val shape = RoundedCornerShape(topStart = if (mine) 22.dp else near, topEnd = if (mine) near else 22.dp, bottomStart = if (mine) 22.dp else 7.dp, bottomEnd = if (mine) 7.dp else 22.dp)
    val fg = if (lights) personInk(him) else if (mine) p.accentInk else bubbleInk()
    val sub = fg.copy(alpha = 0.78f)
    // one, two or three emojis alone: big, without a bubble
    val big = m.kind == "text" && !m.deleted && quoted == null && onlyEmoji(m.text)
    val bare = big || (m.kind == "photo" && !m.once && !m.deleted)
    val named = !m.deleted && m.kind == "text" && XOOLO_WORD.containsMatchIn(m.text)
    val glow = if (named && !big) Modifier.shadow(16.dp, shape, clip = false, ambientColor = Color(0xFFFFC35A), spotColor = Color(0xFFFFC35A)).border(2.dp, Brush.linearGradient(listOf(Color(0xFFFFF0B8), Color(0xFFFFC35A), Color(0xFFFF7BA5))), shape) else Modifier
    val bg = if (bare) Modifier else if (lights) Modifier.background(personFill(him), shape).border(1.dp, if (him) Color(0x66FFF6DC) else Color(0x4DFF82AA), shape) else Modifier.background(if (mine) p.accent else p.surf, shape)
    val time = Logic.hm(m.at) + if (m.edited > 0 && !m.deleted) " · edited" else ""
    // system lines and calls sit in the middle
    if (m.kind == "system" || m.kind == "call") {
        val c = m.call
        val t = if (m.kind == "call") (if (c.b("missed")) "📞 Missed call" else "📞 Call · ${maxOf(1, (c.d("dur") / 60).toInt())} min") else m.text
        Text("$t · ${Logic.hm(m.at)}", style = CT.caption, color = p.text, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
        return
    }
    run {
        Column(Modifier.widthIn(max = 300.dp).then(bg).then(glow).clip(shape).combinedClickable(onClick = {}, onLongClick = onLong, onDoubleClick = onLove)) {
            if (quoted != null && !m.deleted) Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x22000000)).padding(8.dp)) {
                Text(if (quoted.seat == st.seat) "You" else "My love", style = CT.small, color = sub)
                Text(preview(ctx, quoted), style = CT.caption, color = fg, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            when {
                m.deleted -> Text("Message unsent", style = CT.body.copy(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic), color = sub, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                big -> Text(m.text.trim(), fontSize = 52.sp, lineHeight = 62.sp)
                m.kind == "text" && m.text.length < 24 && '\n' !in m.text -> Row(Modifier.padding(start = 15.dp, end = 12.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
                    Text(m.text, style = CT.body, color = fg, modifier = Modifier.weight(1f, fill = false))
                    Text(time, style = CT.small.copy(fontSize = 11.5.sp, lineHeight = 14.sp), color = fg.copy(alpha = 0.62f), modifier = Modifier.padding(start = 12.dp, bottom = 1.dp))
                }
                m.kind == "text" -> Column(Modifier.padding(start = 15.dp, end = 13.dp, top = 9.dp, bottom = 8.dp)) {
                    Text(m.text, style = CT.body, color = fg)
                    Text(time, style = CT.small.copy(fontSize = 11.5.sp, lineHeight = 14.sp), color = fg.copy(alpha = 0.62f), modifier = Modifier.align(Alignment.End))
                }
                m.once -> Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp).then(if (!mine && m.opened == 0L) Modifier.pressable(onClick = onOnce) else Modifier), verticalAlignment = Alignment.CenterVertically) {
                    Text("①", style = CT.title, color = fg); Spacer(Modifier.width(10.dp))
                    Column {
                        Text(if (m.kind == "video") "Video" else "Photo", style = CT.head, color = fg)
                        Text(when { m.opened > 0 -> "Opened"; mine -> "View once · not opened yet"; else -> "Tap to view once" }, style = CT.caption, color = sub)
                    }
                }
                m.kind == "photo" -> {
                    val url = if (m.cm.isNotEmpty()) nav.conn.chatMediaUrl(m.cm) else nav.conn.mediaUrl(m.media)
                    val ratio = if (m.w > 0 && m.h > 0) (m.w.toFloat() / m.h).coerceIn(0.6f, 1.8f) else 1f
                    Box(if (lights) Modifier.background(personFill(him), shape).padding(4.dp) else Modifier) {
                        PrivateImage(url, Modifier.width(236.dp).height((236 / ratio).dp).clip(shape).combinedClickable(onClick = { onPhoto(url) }, onLongClick = onLong, onDoubleClick = onLove), desc = "Photo")
                        Text(time, style = CT.small, color = Color.White, modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(RoundedCornerShape(999.dp)).background(Color(0x8C000000)).padding(horizontal = 9.dp, vertical = 3.dp))
                    }
                }
                m.kind == "video" -> Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp).combinedClickable(onClick = { onVideo(nav.conn.chatMediaUrl(m.cm)) }, onLongClick = onLong, onDoubleClick = onLove), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = fg); Spacer(Modifier.width(8.dp))
                    Text("Video · ${Logic.fmtSecs(m.dur)}", style = CT.head, color = fg)
                }
                m.kind == "voice" -> VoiceRow(m, nav.conn.mediaUrl(m.media), fg, sub, onVoice)
                m.kind == "sticker" -> {
                    val sk = Content.sticker(ctx, m.sticker)
                    Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(sk?.let { Content.catEmoji(it.cat) } ?: "💌", fontSize = 44.sp)
                        Text(sk?.name ?: "Sticker", style = CT.head, color = fg)
                    }
                }
                else -> Text(m.text.ifEmpty { "Message" }, style = CT.body, color = fg, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
            }
        }
    }
}

@Composable
private fun VoiceRow(m: ChatMsg, url: String, fg: Color, sub: Color, onVoice: (String) -> Unit) {
    val now by VoicePlayer.now.collectAsState()
    val me = now.id == "v${m.id}"
    LaunchedEffect(me && now.playing) { while (me && now.playing) { VoicePlayer.poll(); delay(200) } }
    Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp).widthIn(min = 200.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(if (LocalLights.current) (if (fg == GoldInk) GoldInk else Color(0xFFFFD9E5)) else fg.copy(alpha = 0.18f)).pressable { onVoice(url) }, contentAlignment = Alignment.Center) {
            Icon(if (me && now.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (me && now.playing) "Pause" else "Play", tint = if (LocalLights.current) (if (fg == GoldInk) Gold else Color(0xFF4A0A26)) else fg)
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            val f = if (me && now.dur > 0) (now.pos.toFloat() / now.dur).coerceIn(0f, 1f) else 0f
            // a drawing of a voice (made from the message's number), filled as far as you have listened
            Canvas(Modifier.fillMaxWidth().height(26.dp)) { val n = 26; val g = size.width / n; for (i in 0 until n) { val h = (5f + 20f * kotlin.math.abs(kotlin.math.sin(i * 1.7f + m.id % 7) * kotlin.math.cos(i * 0.53f + 1f))).dp.toPx(); drawRoundRect(fg.copy(alpha = if (i < f * n) 1f else 0.38f), Offset(g * i + g * 0.2f, (size.height - h) / 2), androidx.compose.ui.geometry.Size(2.6.dp.toPx(), h), androidx.compose.ui.geometry.CornerRadius(1.3.dp.toPx())) } }
            Spacer(Modifier.height(4.dp))
            Text(Logic.fmtSecs(if (me && now.pos > 0) now.pos / 1000.0 else m.dur) + " · " + Logic.hm(m.at), style = CT.small, color = sub)
        }
    }
}

@Composable
private fun PendingBubble(pnd: Pending, conn: app.xoolo.arcade.core.RoomConn) {
    val p = pal
    val scope = rememberCoroutineScope()
    val kind = pnd.body.s("kind")
    if (kind == "reaction" || kind == "played") return
    Column(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalAlignment = Alignment.End) {
        Box(Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(22.dp, 22.dp, 7.dp, 22.dp)).then(if (LocalLights.current) Modifier.background(personFill(LocalIsHim.current)) else Modifier.background(p.accent)).padding(horizontal = 14.dp, vertical = 9.dp).then(Modifier)) {
            Text(when (kind) { "text" -> pnd.body.s("text"); "photo" -> "📷 Photo"; "voice" -> "🎤 Voice message"; else -> "Message" }, style = CT.body, color = (if (LocalLights.current) personInk(LocalIsHim.current) else p.accentInk).copy(alpha = 0.78f))
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
            if (pnd.failed) {
                Text("Not sent · ${pnd.error}", style = CT.small, color = p.text, maxLines = 1)
                Icon(Icons.Rounded.Refresh, "Retry", tint = p.accent, modifier = Modifier.size(30.dp).clip(CircleShape).pressable { scope.launch { conn.flushPending(pnd.cid) } }.padding(5.dp))
                Icon(Icons.Rounded.Delete, "Discard", tint = p.text3, modifier = Modifier.size(30.dp).clip(CircleShape).pressable { conn.discardPending(pnd.cid) }.padding(5.dp))
            } else Text("Sending…", style = CT.small, color = p.text)
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessageMenu(m: ChatMsg, mine: Boolean, reacted: Boolean, myEmoji: String?, onReact: (String, Boolean) -> Unit, onReply: () -> Unit, onCopy: () -> Unit, onEdit: () -> Unit, onUnsend: () -> Unit, onClose: () -> Unit) {
    val p = HomePal
    var confirm by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onClose, containerColor = p.surf, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                REACTS.forEach { e ->
                    val on = reacted && myEmoji == e
                    Box(Modifier.size(50.dp).clip(CircleShape).background(if (on) p.accent.copy(alpha = 0.3f) else p.surf2).pressable { onReact(e, on) }, contentAlignment = Alignment.Center) { Text(e, fontSize = 24.sp) }
                }
            }
            Spacer(Modifier.height(10.dp))
            LazyVerticalGrid(GridCells.Adaptive(46.dp), Modifier.fillMaxWidth().height(192.dp)) {
                gridItems(MORE_REACTS) { e ->
                    val on = reacted && myEmoji == e
                    Box(Modifier.size(48.dp).clip(CircleShape).background(if (on) p.accent.copy(alpha = 0.3f) else Color.Transparent).pressable { onReact(e, on) }, contentAlignment = Alignment.Center) { Text(e, fontSize = 26.sp) }
                }
            }
            Spacer(Modifier.height(6.dp))
            MenuRow(Icons.AutoMirrored.Rounded.Reply, "Reply", onReply)
            if (m.kind == "text") MenuRow(Icons.Rounded.ContentCopy, "Copy", onCopy)
            if (mine && m.kind == "text") MenuRow(Icons.Rounded.Edit, "Edit", onEdit)
            if (mine) MenuRow(Icons.Rounded.Delete, "Unsend", { confirm = true }, danger = true)
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, containerColor = p.surf,
        title = { Text("Unsend this message?", color = p.text) }, text = { Text("It disappears for both of you.", color = p.text2) },
        confirmButton = { TextButton({ confirm = false; onUnsend() }) { Text("Unsend", color = p.bad) } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel", color = p.text) } })
}

@Composable
private fun MenuRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, danger: Boolean = false) {
    val p = HomePal
    Row(Modifier.fillMaxWidth().pressable(onClick = onClick).padding(horizontal = 8.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = if (danger) p.bad else p.text2); Spacer(Modifier.width(14.dp)); Text(label, style = CT.head, color = if (danger) p.bad else p.text)
    }
}

@Composable
fun FullPhoto(url: String, keep: Boolean = true, onClose: () -> Unit) {
    BackHandler { onClose() }
    NoLight()
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        PrivateImage(url, Modifier.fillMaxSize(), contentScale = ContentScale.Fit, desc = "Photo", keep = keep)
        Box(Modifier.statusBarsPadding().padding(8.dp).size(44.dp).clip(CircleShape).background(Color(0x66000000)).pressable(onClick = onClose), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun FullVideo(url: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    BackHandler { onClose() }
    NoLight()
    val player = remember(url) {
        ExoPlayer.Builder(ctx).setMediaSourceFactory(DefaultMediaSourceFactory(OkHttpDataSource.Factory(Xoolo.http))).build().apply { setMediaItem(MediaItem.fromUri(url)); prepare(); playWhenReady = true }
    }
    DisposableEffect(player) { VoicePlayer.stop(); onDispose { player.release() } }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView({ c -> PlayerView(c).apply { this.player = player; useController = true } }, Modifier.fillMaxSize())
        Box(Modifier.statusBarsPadding().padding(8.dp).size(44.dp).clip(CircleShape).background(Color(0x66000000)).pressable(onClick = onClose), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
    }
}

