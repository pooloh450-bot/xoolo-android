package app.xoolo.arcade.ui

import app.xoolo.arcade.Xoolo
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xoolo.arcade.core.ConnState
import app.xoolo.arcade.core.Logic
import app.xoolo.arcade.core.RoomConn
import app.xoolo.arcade.core.a
import app.xoolo.arcade.core.b
import app.xoolo.arcade.core.has
import app.xoolo.arcade.core.i
import app.xoolo.arcade.core.jo
import app.xoolo.arcade.core.l
import app.xoolo.arcade.core.o
import app.xoolo.arcade.core.s
import app.xoolo.arcade.core.userText
import app.xoolo.arcade.data.Content
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

/** The Games tab, kept clean as you asked: Tonight's two games, the Question Lounge, the Spicy row and (for him) Questions I’d Love to Ask. */
@Composable
fun GamesScreen(st: ConnState) {
    val g = st.room.o("game")
    val ludo = g?.takeIf { it.s("id") in TABLES }
    if (ludo != null || (g == null && LudoTable.solo.value)) return // the tables are drawn by LudoHost, which stays when you open another page
    if (g != null) { GameFrame(st, g); return }
    GamesLobby(st)
}

/** The table, kept alive in the app's frame: on Games you see it, on any other page it waits out of sight. */
@Composable
fun LudoHost(st: ConnState, visible: Boolean) {
    val g = st.room.o("game")
    val ludo = g?.takeIf { it.s("id") in TABLES }
    val sent = st.room.o("invite")?.takeIf { it.i("by") == st.seat }.s("id")
    LaunchedEffect(g != null, sent) { if (g != null || sent.isNotEmpty()) LudoTable.solo.value = false } // a shared game took over, or your invitation is waiting on the Games page
    if (ludo != null || (g == null && LudoTable.solo.value)) LudoFrame(st, ludo, visible) { LudoTable.solo.value = false }
}

/** A table fills the screen: its own first page, table and winner screen. */
@Composable
private fun LudoFrame(st: ConnState, g: JsonObject?, visible: Boolean, onClose: () -> Unit) {
    val p = pal
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var confirmExit by remember { mutableStateOf(false) }
    val leave: () -> Unit = { if (g == null) onClose() else scope.launch { try { nav.conn.act(jo("t" to "exit")) } catch (e: Exception) { nav.toast(e.userText()) } } }
    val id = if (g == null) LudoTable.id.value else g.s("id")
    // a YouTube song that plays gets its own strip above the table, so it never lies on a button, a card or a stone
    val vid = st.watch.s("vid"); val ytKey = vid + "#" + st.watch.l("run")
    val song = app.xoolo.arcade.core.Logic.isYouTube(vid) && YtHost.closed.value != ytKey && (st.watch.b("playing") || YtHost.awake.value == ytKey)
    // in a game a swipe from the edge is almost always aiming or moving a piece, so Back does nothing (the bar below still moves you)
    if (visible) androidx.activity.compose.BackHandler { if (!asksOf(g)) { if (g == null) onClose() else nav.back() } }
    val asks = asksOf(g)
    Column(if (visible) Modifier.fillMaxSize().statusBarsPadding().imePadding().navigationBarsPadding().padding(bottom = 84.dp) else Modifier.fillMaxSize().statusBarsPadding()) {
        if (song) Spacer(Modifier.height(108.dp))
        // alone, the page has its own buttons at the top: the way back to all games gets its own line
        if (g == null) Row(Modifier.fillMaxWidth().height(44.dp).pressable { if (asks) confirmExit = true else leave() }.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Close, null, tint = Ivory, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(10.dp)); Text("All games", style = T.head.copy(fontSize = 16.sp), color = Ivory)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
        LudoGame(st, g, visible, Modifier.fillMaxSize()) { if (asks) confirmExit = true else leave() }
        // the other tables have their own way back
        if (visible && g != null && id == "ludo") Box(Modifier.padding(6.dp).size(42.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).pressable { if (asks) confirmExit = true else leave() }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, "Leave the game", tint = Color.White) }
        }
    }
    if (confirmExit) AlertDialog(onDismissRequest = { confirmExit = false }, containerColor = p.surf,
        title = { Text("End this game?", color = p.text) },
        text = { Text(if (g == null) "Your game against the computer will be gone." else "It ends for both of you.", color = p.text2) },
        confirmButton = { TextButton({ confirmExit = false; leave() }) { Text("End game", color = p.bad) } },
        dismissButton = { TextButton({ confirmExit = false }) { Text("Stay", color = p.text) } })
}

/** A game is really going on: ask before leaving it. */
private fun asksOf(g: JsonObject?) = if (g == null) LudoTable.playing.value else g.o("outcome") == null

// ---------------------------------------------------------------- lobby

private val LOUNGE = listOf("deep", "mindmatch", "readmind", "hotseat")

/** The five designs of the dice, as little buttons. */
@Composable
private fun DiceKinds(kind: Int, onPick: (Int) -> Unit) {
    val looks = listOf(
        Brush.radialGradient(0f to Color(0xFFFFE0A0), 0.36f to Color(0xFFD9721F), 0.72f to Color(0xFF4A1024), 1f to Color(0xFF21091A)),
        Brush.linearGradient(0f to Color(0xFFFFE6A6), 0.38f to Color(0xFFD9941F), 0.58f to Color(0xFF6E3A04), 0.78f to Color(0xFFFFD98A), 1f to Color(0xFFB06A12)),
        Brush.linearGradient(0f to Color(0xFF17101D), 0.42f to Color(0xFF17101D), 0.48f to Color(0xFFFFC563), 0.54f to Color(0xFF17101D), 0.70f to Color(0xFF17101D), 0.75f to Color(0xFFFF8FB6), 0.80f to Color(0xFF17101D)),
        Brush.linearGradient(listOf(Color(0xFFFFF6EE), Color(0xFFF6D3DA), Color(0xFFEADFC6))),
        Brush.radialGradient(0f to Color(0xFFFFE2FF), 0.10f to Color(0xFFA8478F), 0.58f to Color(0xFF3A1656), 1f to Color(0xFF180A2A)))
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        looks.forEachIndexed { i, b ->
            Box(Modifier.size(44.dp).pressable { onPick(i) }.then(if (i == kind) Modifier.padding(4.5.dp).border(1.6.dp, Ivory, RoundedCornerShape(12.dp)) else Modifier), contentAlignment = Alignment.Center) {
                Box(Modifier.size(25.dp).clip(RoundedCornerShape(8.dp)).background(b).border(1.dp, Color(0x38FFF0E8), RoundedCornerShape(8.dp)))
            }
        }
    }
}

@Composable
private fun GamesLobby(st: ConnState) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<String?>(null) }
    val begin: (String, JsonObject?) -> Unit = { id, opts -> scope.launch { try { nav.conn.act(if (opts == null) jo("t" to "start", "g" to id) else jo("t" to "start", "g" to id, "opts" to opts)) } catch (e: Exception) { nav.toast(e.userText()) } } }
    val mate = st.pres.online[st.other]
    Box(Modifier.fillMaxSize()) {
        OnlyBackdrop(Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()) {
            Box(Modifier.floatIn(0)) { OnlyTitle("Games") }
            Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 6.dp).floatIn(0)) {
                if (mate) OnlyHere("Your love is here. Go on, start one")
                OutgoingInvite(st)
            }
            GameRows(Modifier.padding(horizontal = 14.dp).floatIn(1)) { info = it }
            Box(Modifier.padding(horizontal = 14.dp).padding(top = 22.dp).floatIn(2)) { DuelCard(st) }
            Column(Modifier.padding(horizontal = 18.dp).floatIn(2)) { Tonight(st) { id -> GameIntro.open.value = id } }
            Column(Modifier.floatIn(2)) {
                OnlySection("The Question Lounge", Modifier.padding(horizontal = 18.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LOUNGE.forEachIndexed { i, id ->
                        Content.game(ctx, id)?.let { gi -> OnlyTile(gi.emoji, gi.name, gi.tagline, gi.theme.size, Modifier.width(196.dp).height(170.dp), phase = 1f + i * 0.9f) { info = id } }
                    }
                }
            }
            Column(Modifier.padding(horizontal = 18.dp).floatIn(3)) {
                // Appkena: no Spicy row (its questions are Yaxye's own, added only when he asks)
                if (app.xoolo.arcade.BuildConfig.APP_WORD == "Xoolo") Content.game(ctx, "wyrhot")?.let { gi ->
                    OnlySection("Spicy")
                    OnlyTile(gi.emoji, gi.name, "Both answer, then reveal.", gi.theme.size, Modifier.fillMaxWidth().height(104.dp), phase = 4f) { info = "wyrhot" }
                }
                if (st.myRole == "her-man") Content.game(ctx, "jeclaan")?.let { gi ->
                    Spacer(Modifier.height(14.dp))
                    OnlyTile(gi.emoji, gi.name, gi.tagline, gi.theme.size, Modifier.fillMaxWidth().height(112.dp), phase = 5.3f, emojiSize = 30.sp) { info = "jeclaan" }
                }
            }
            Spacer(Modifier.navigationBarsPadding().height(110.dp))
        }
    }
    info?.let { id ->
        if (id in TABLES) OnlyTableSheet(id, onPlay = { o -> info = null; begin(id, o) }, onClose = { info = null })
        else OnlyInfoSheet(id, onPlay = { info = null; begin(id, null) }, onClose = { info = null })
    }
}

/** A low wide game: its name on the left, its crystal on the right. */
@Composable
fun WideTile(name: String, art: Int, sub: String = "", onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(128.dp).pressable(onClick = onClick).lit(30.dp)) {
        Crystal(art, Modifier.align(Alignment.CenterEnd).offset(x = (-6).dp).size(146.dp))
        Column(Modifier.align(Alignment.CenterStart).padding(horizontal = 22.dp).fillMaxWidth(0.55f)) {
            Text(name, style = T.head.copy(fontSize = if (name.length > 18) 17.sp else 21.sp, lineHeight = if (name.length > 18) 21.sp else 25.sp))
            if (sub.isNotEmpty()) Text(sub, style = T.small, color = Ink3, modifier = Modifier.padding(top = 5.dp), maxLines = 2)
        }
    }
}

/** The page before a game starts. It lies over the whole app. */
object GameIntro { val open = androidx.compose.runtime.mutableStateOf<String?>(null) }

@Composable
fun GameIntroPage(st: ConnState, id: String) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val gi = Content.game(LocalContext.current, id) ?: run { GameIntro.open.value = null; return }
    LightOver("intro")
    androidx.activity.compose.BackHandler { GameIntro.open.value = null }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth.value; val h = maxHeight.value
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 8.dp)) { Ic(app.xoolo.arcade.R.drawable.i_x, "Close") { GameIntro.open.value = null } }
            Crystal(gameArt(id), Modifier.weight(1f).fillMaxWidth(0.96f).floatIn(1))
            Text(gi.name, style = cap(34f), textAlign = TextAlign.Center, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 10.dp).floatIn(2))
            Text(gi.tagline, style = T.body, color = Ink2, textAlign = TextAlign.Center, modifier = Modifier.width(290.dp).floatIn(3))
            if (gi.how.isNotEmpty()) Text(gi.how.joinToString(" "), style = T.small, color = Ink3, textAlign = TextAlign.Center, modifier = Modifier.width(310.dp).padding(top = 12.dp).floatIn(3))
            Cta("Play together", Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp).fillMaxWidth()) {
                Lights.pulse(true); Lights.pulse(false); Lights.burst(w / 2, h * 0.6f, 60, -1, 240f); Lights.flash(0.4f, w / 2, h * 0.6f)
                scope.launch {
                    try { nav.conn.act(jo("t" to "start", "g" to id)) } catch (e: Exception) { nav.toast(e.userText()) }
                    delay(380); GameIntro.open.value = null
                }
            }
            Text(if (st.pres.online[st.other]) "My love gets an invitation" else "It starts now and waits for my love", style = T.small, color = Ink3, modifier = Modifier.padding(top = 10.dp))
        }
    }
}

/** Tonight 🌙 — the same two games on both phones, new every evening at 18:00 Somalia time. */
@Composable
private fun Tonight(st: ConnState, play: (String) -> Unit) {
    val scope2 = rememberCoroutineScope()
    val p = pal
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val C = st.room.o("caawa")
    val games = C.a("games").mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
    // ask the server to prepare tonight's games when they're missing or a new night has begun
    LaunchedEffect(C.s("key"), C.b("stale"), games.size) { if (C != null && (C.b("stale") || games.isEmpty())) runCatching { nav.conn.act(jo("t" to "caawa")) } }
    var now by remember { mutableLongStateOf(nav.conn.now()) }
    val latestC by androidx.compose.runtime.rememberUpdatedState(C)
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = nav.conn.now(); val at = latestC.l("nextAt"); if (at in 1..now) runCatching { nav.conn.act(jo("t" to "caawa")) } } }
    val allDone = games.size == 2 && games.all { C.o("prog").o(it).b("done") }
    val left = (C.l("nextAt") - now).coerceAtLeast(0)
    OnlySection("Tonight", right = if (allDone) "New games in ${left / 3_600_000}h ${(left / 60_000) % 60}m" else "")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (games.isEmpty()) repeat(2) { Shimmer(Modifier.weight(1f).height(200.dp).clip(RoundedCornerShape(26.dp))) }
        games.forEachIndexed { i, id ->
            val gi = Content.game(ctx, id)
            if (gi != null) {
                val pr = C.o("prog").o(id)
                val done = pr.b("done")
                OnlyTile(gi.emoji, gi.name, if (done) "✓ Done tonight" else "", gi.theme.size, Modifier.weight(1f).height(200.dp), phase = i * 1.7f, done = done,
                    button = if (done) null else if (pr.b("started") && pr.i("n") > 0) "Continue · ${pr.i("n")}/10" else "Play", emojiSize = 60.sp) { play(id) }
            }
        }
    }
    if (allDone) Text("We’ll play again tomorrow ❤️", style = T.caption, color = p.text3, modifier = Modifier.padding(top = 10.dp))
}

@Composable
private fun OutgoingInvite(st: ConnState) {
    val p = pal
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val inv = st.room.o("invite") ?: return
    if (inv.i("by") != st.seat) return
    val gi = Content.game(ctx, inv.s("g"))
    Row(Modifier.fillMaxWidth().padding(top = 10.dp).lit(26.dp).padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Spinner(18.dp); Spacer(Modifier.width(12.dp))
        Text("Invitation sent for ${gi?.name ?: "a game"}… waiting for your love", style = T.body, color = p.text, modifier = Modifier.weight(1f))
        Text("Cancel", style = T.caption, color = p.accent, modifier = Modifier.pressable { scope.launch { runCatching { nav.conn.act(jo("t" to "invCancel", "id" to inv.s("id"))) } } }.padding(6.dp))
    }
}

/** Shown on any screen when your love invites you to a game. */
@Composable
fun GameInviteDialog(st: ConnState, onAccepted: () -> Unit) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val inv = st.room.o("invite") ?: return
    if (inv.i("by") == st.seat) return
    val gi = Content.game(ctx, inv.s("g"))
    var answered by remember(inv.s("id")) { mutableStateOf(false) }
    if (answered) return
    XTheme(HomePal) {
        AlertDialog(onDismissRequest = {}, containerColor = pal.surf,
            title = { Text("${gi?.emoji ?: "🎮"} ${gi?.name ?: "A game"}", color = pal.text) },
            text = { Text("Your love wants to play with you now.", color = pal.text2) },
            confirmButton = { TextButton({ answered = true; scope.launch { try { nav.conn.act(jo("t" to "invAccept", "id" to inv.s("id"))); onAccepted() } catch (e: Exception) { nav.toast(e.userText()) } } }) { Text("Play", color = pal.accent) } },
            dismissButton = { TextButton({ answered = true; scope.launch { runCatching { nav.conn.act(jo("t" to "invDecline", "id" to inv.s("id"))) } } }) { Text("Not now", color = pal.text) } })
    }
}

// ---------------------------------------------------------------- the game frame

/** Context for one game screen. */
private class G(val st: ConnState, val g: JsonObject, val conn: RoomConn, val toast: (String) -> Unit, val scope: kotlinx.coroutines.CoroutineScope) {
    val s: JsonObject get() = g.o("state") ?: JsonObject(emptyMap())
    val seat get() = st.seat
    val other get() = st.other
    val iAmHim get() = st.myRole == "her-man"
    fun name(seat: Int): String = st.players.firstOrNull { it.i("seat") == seat }.s("name").ifEmpty { if (seat == st.seat) "You" else "My love" }
    fun act(vararg a: Pair<String, Any?>) { scope.launch { try { conn.act(jo("t" to "act", "a" to jo(*a))) } catch (e: Exception) { toast(e.userText()) } } }
    fun ans(seat: Int): String? = s.a("ans").getOrNull(seat)?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { p -> p !is kotlinx.serialization.json.JsonNull }?.content }
}

@Composable
private fun GameFrame(st: ConnState, g: JsonObject) {
    val p = pal
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val id = g.s("id")
    val gi = Content.game(ctx, id)
    val x = G(st, g, nav.conn, nav.toast, scope)
    var confirmExit by remember { mutableStateOf(false) }
    val outcome = g.o("outcome")
    NeonPage {
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).pressable { if (outcome != null) exitGame(x) else confirmExit = true }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, "Leave game", tint = p.text) }
            Column(Modifier.weight(1f)) {
                Text(gi?.name ?: "Game", style = T.head, color = p.text, maxLines = 1)
                val s = x.s
                val r = when { id == "jeclaan" -> ""; s.has("i") && !s.has("round") -> "Question ${minOf(10, s.i("i") + 1)} of 10"; s.has("round") -> "Round ${minOf(s.i("round"), s.i("rounds"))} of ${s.i("rounds")}"; else -> "" }
                if (r.isNotEmpty() && outcome == null) Text(r, style = T.caption, color = p.text3)
            }
            val sc = x.s.a("score")
            if (sc.size == 2 && id != "jeclaan") Text("${x.name(0)} ${sc.getOrNull(0)?.toString() ?: "0"} – ${sc.getOrNull(1)?.toString() ?: "0"} ${x.name(1)}", style = T.small, color = p.text2)
        }
        if (outcome == null && id != "jeclaan") {
            val s = x.s
            val total = if (s.has("round")) s.i("rounds") else 10
            val at = if (s.has("round")) s.i("round") else s.i("i") + 1
            if (total > 0) GlowBar(at.toFloat() / total, Modifier.padding(horizontal = 18.dp))
        }
        if (outcome == null && id == "wyrhot") Column(Modifier.weight(1f).fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 86.dp)) { Rather(x) }
        else Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
            if (outcome != null) Outcome(x, gi?.name ?: "Game", outcome)
            else when (id) {
                "deep" -> DeepDive(x)
                "mindmatch" -> MindMatch(x)
                "readmind" -> ReadMind(x)
                "hotseat" -> HotSeat(x)
                "jeclaan" -> Jeclaan(x)
                "n_ama" -> Ama(x)
                "n_qiro" -> Qiro(x)
                "n_intee" -> Intee(x)
                "n_haddii" -> Haddii(x)
                "n_shan" -> Shan(x)
                "n_weligaa" -> Weligaa(x)
                "n_hal" -> Hal(x)
                "n_cod" -> Cod(x)
                else -> EmptyNote("This game needs a newer app", "Update the app on this phone, then play.") { XButton("Update now", primary = true) { scope.launch { val U = app.xoolo.arcade.update.Updater; if (U.check(force = true)) U.start(ctx) else nav.toast(U.lastError ?: "No update is waiting for this phone yet") } }; XButton("Leave game") { exitGame(x) } }
            }
            Spacer(Modifier.height(100.dp))
        }
    }
    // a little party when you match or finish, on both phones at the same moment
    Party(x, id, outcome)
    }
    if (confirmExit) AlertDialog(onDismissRequest = { confirmExit = false }, containerColor = p.surf,
        title = { Text("Leave ${gi?.name ?: "the game"}?", color = p.text) },
        text = { Text(if (id.startsWith("n_")) "Your place is saved — you can continue tonight." else "It ends for both of you.", color = p.text2) },
        confirmButton = { TextButton({ confirmExit = false; exitGame(x) }) { Text("Leave", color = p.bad) } },
        dismissButton = { TextButton({ confirmExit = false }) { Text("Stay", color = p.text) } })
}

/** Emojis fill the screen when you both pick the same thing, and when a game ends well. Never for something that was already there. */
@Composable
private fun Party(x: G, id: String, outcome: JsonObject?) {
    val match = outcome == null && x.s.b("match")
    val key = when { outcome != null -> "end"; match -> "m${x.s.i("round")}-${x.s.i("i")}"; else -> "" }
    var last by remember { mutableStateOf(key) }
    var rain by remember { mutableStateOf<Pair<String, Long>?>(null) }
    val buzz = Haptic()
    LaunchedEffect(key) {
        if (key == last) return@LaunchedEffect
        last = key
        if (key.isEmpty()) return@LaunchedEffect
        val won = outcome == null || outcome.b("coop") || outcome.sOrNullInt("winner").let { it == null || it == x.seat }
        if (!won) return@LaunchedEffect
        rain = (if (outcome != null) "🎉" else if (id == "wyrhot") "🔥" else "💗") to System.nanoTime()
        buzz(android.view.HapticFeedbackConstants.CONFIRM)
    }
    rain?.let { (e, k) -> EmojiRain(e, k, Modifier.fillMaxSize()) }
}

private fun exitGame(x: G) { x.scope.launch { try { x.conn.act(jo("t" to "exit")) } catch (e: Exception) { x.toast(e.userText()) } } }

@Composable
private fun Outcome(x: G, name: String, o: JsonObject) {
    val p = pal
    val w = o.sOrNullInt("winner")
    Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        BobEmoji(if (o.b("coop")) "💞" else if (w == x.seat) "🏆" else if (w == null) "🤝" else "😈", 84.sp)
        Spacer(Modifier.height(12.dp))
        Text(if (o.b("coop")) "You finished $name together" else if (w == null) "It’s a draw" else if (w == x.seat) "You win!" else "${x.name(w)} wins", style = cap(30f), textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(o.s("note"), style = T.body, color = p.text2, textAlign = TextAlign.Center)
        Spacer(Modifier.height(28.dp))
        val id = x.g.s("id")
        if (!id.startsWith("n_") && id != "jeclaan") {
            val asked = x.g.a("rematch").getOrNull(x.seat)?.toString() == "true"
            XButton(if (asked) "Waiting for your love…" else "Play again", Modifier.fillMaxWidth(), primary = true, enabled = !asked) { x.scope.launch { try { x.conn.act(jo("t" to "rematch")) } catch (e: Exception) { x.toast(e.userText()) } } }
            Spacer(Modifier.height(10.dp))
        }
        XButton("Back to games", Modifier.fillMaxWidth()) { exitGame(x) }
    }
}

private fun JsonObject.sOrNullInt(k: String): Int? = (this[k] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()

// ---------------------------------------------------------------- building blocks

@Composable
private fun QCard(label: String, text: String, key: Any) {
    val p = pal
    AnimatedContent(key, transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.96f)) togetherWith fadeOut() }, label = "q") { _ ->
        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp).lit(30.dp).padding(22.dp)) {
            Text(label, style = T.caption, color = Ink2)
            Spacer(Modifier.height(8.dp))
            Text(text, style = cap(23f, p.text, 28f))
        }
    }
}

@Composable
private fun Choice(text: String, on: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val p = pal
    Box(Modifier.fillMaxWidth().padding(vertical = 5.dp).pressable(enabled = enabled, onClick = onClick)
        .then(if (on) Modifier.clip(RoundedCornerShape(26.dp)).background(Both) else Modifier.lit(26.dp)).padding(horizontal = 18.dp, vertical = 18.dp)) {
        Text(text, style = T.head, color = if (on) p.accentInk else if (enabled) p.text else p.text2)
    }
}

@Composable private fun Waiting(text: String) = Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) { Spinner(16.dp); Spacer(Modifier.width(10.dp)); Text(text, style = T.body, color = pal.text2) }

@Composable private fun NextBtn(x: G, text: String = "Next") { Spacer(Modifier.height(16.dp)); XButton(text, Modifier.fillMaxWidth(), primary = true) { x.act("t" to "next") } }

@Composable private fun SkipBtn(x: G) { Text("Skip this one", style = T.caption, color = pal.text3, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).pressable { x.act("t" to "skip") }.padding(8.dp), textAlign = TextAlign.Center) }

@Composable
private fun Reveal(who: String, text: String, hi: Boolean = false) {
    val p = pal
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp).lit(26.dp).then(if (hi) Modifier.border(1.6.dp, Both, RoundedCornerShape(26.dp)) else Modifier).padding(horizontal = 18.dp, vertical = 16.dp)) {
        Text(who, style = T.small, color = p.text3); Spacer(Modifier.height(4.dp)); Text(text, style = T.body, color = p.text)
    }
}

@Composable
private fun Verdict(text: String) = Text(text, style = cap(25f), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))

@Composable
private fun WriteAnswer(key: Any, hint: String, max: Int, onSend: (String) -> Unit) {
    var t by remember(key) { mutableStateOf("") }
    OutlinedTextField(t, { t = it.take(max) }, Modifier.fillMaxWidth(), placeholder = { Text(hint) }, minLines = 2, colors = fieldColors())
    Spacer(Modifier.height(10.dp))
    XButton("Send", Modifier.fillMaxWidth(), primary = true, enabled = t.isNotBlank()) { onSend(t.trim()) }
}

private fun strList(o: JsonObject?, k: String) = o.a(k).map { (it as? kotlinx.serialization.json.JsonPrimitive)?.content ?: "" }

// ---------------------------------------------------------------- Would You Rather 🌶️ (and other two-choice games)

/** Two big places with the thread of light between them. You each put your own light on one. */
@Composable
private fun ColumnScope.Rather(x: G) {
    val s = x.s; val q = s.o("q"); val opts = strList(q, "opts")
    val asking = s.s("phase") == "ask"
    val mine = x.ans(x.seat)?.toIntOrNull(); val theirs = if (asking) null else x.ans(x.other)?.toIntOrNull()
    val match = !asking && s.b("match")
    LightOver("wyr")
    val dens = androidx.compose.ui.platform.LocalDensity.current.density
    val mid = remember { FloatArray(3) }
    LaunchedEffect(s.i("round"), asking) { if (!asking) { if (match) { Lights.flash(0.55f, mid[0], mid[1]); Lights.burst(mid[0], mid[1], 90, -1, 300f) } else Lights.burst(mid[0], mid[1], 26, if (x.iAmHim) 1 else 0, 160f) } }
    Text(q.s("text").ifEmpty { "Would you rather" }, style = cap(25f), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 10.dp, bottom = 14.dp))
    opts.take(2).forEachIndexed { i, o ->
        val low = (asking && mine != null && mine != i) || (match && theirs != i)
        val a by androidx.compose.animation.core.animateFloatAsState(if (low) 0.36f else 1f, androidx.compose.animation.core.tween(400), label = "a")
        val g by androidx.compose.animation.core.animateFloatAsState(if (low) 0.72f else 1f, androidx.compose.animation.core.tween(550, easing = Drawer), label = "g")
        if (i == 1) Spacer(Modifier.height(10.dp).fillMaxWidth().onGloballyPositioned { c -> val p = c.positionInRoot(); mid[0] = (p.x + c.size.width / 2) / dens; mid[1] = p.y / dens; Lights.place("gap", 0f, p.y / dens + 5f, 10f, 10f) })
        Box(Modifier.weight(g).fillMaxWidth().graphicsLayer { alpha = a }.pressable(enabled = asking && mine == null) { x.act("t" to "answer", "v" to i) }.lit(34.dp).then(if (match && theirs == i) Modifier.border(2.dp, Both, RoundedCornerShape(34.dp)) else Modifier)) {
            Text(o, style = cap(25f, line = 29f), textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(horizontal = 26.dp).padding(bottom = 26.dp))
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp).height(46.dp), verticalAlignment = Alignment.CenterVertically) {
                for (him in listOf(true, false)) { val who = if (him == x.iAmHim) mine else theirs
                    AnimatedVisibility(who == i, enter = scaleIn(androidx.compose.animation.core.spring(0.6f, 380f), initialScale = 0.4f) + fadeIn() + androidx.compose.animation.slideInVertically { it }, exit = fadeOut()) { Orb(him, 42.dp, on = true) } }
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(76.dp), contentAlignment = Alignment.Center) {
        if (!asking) Cta(if (match) "Same page. Next" else "Two sides. Next", Modifier.fillMaxWidth()) { x.act("t" to "next") }
        else if (mine != null) Text("${x.name(x.other)} is choosing…", style = T.caption, color = Ink2)
    }
}

// ---------------------------------------------------------------- the Question Lounge

@Composable
private fun DeepDive(x: G) {
    val s = x.s
    val lvl = listOf("Shallow", "Deeper", "Deepest").getOrElse(s.i("lv")) { "" }
    QCard("🌊 $lvl", s.s("q"), s.i("round"))
    if (s.s("phase") == "ask") {
        val mine = x.ans(x.seat)
        if (mine == null) WriteAnswer(s.i("round"), "Your answer…", 600) { x.act("t" to "answer", "v" to it) }
        else Waiting(if (x.ans(x.other) == "locked") "Both in — revealing…" else "Waiting for ${x.name(x.other)}…")
    } else {
        Reveal("You", x.ans(x.seat) ?: "")
        val felt = s.a("felt").getOrNull(x.seat)?.toString() == "true"
        Reveal(x.name(x.other), x.ans(x.other) ?: "", felt)
        Pill(if (felt) "💗 You felt that" else "I felt that 💗", on = felt) { x.act("t" to "felt") }
        NextBtn(x)
    }
}

@Composable
private fun MindMatch(x: G) {
    val s = x.s; val pair = strList(s, "p")
    QCard("This or that · ${s.i("hits")} in sync", "${pair.getOrElse(0) { "" }}  or  ${pair.getOrElse(1) { "" }}?", s.i("round"))
    val mine = x.ans(x.seat)
    if (s.s("phase") == "ask") {
        pair.forEachIndexed { i, o -> Choice(o, on = mine == "$i", enabled = mine == null) { x.act("t" to "answer", "v" to i) } }
        if (mine != null) Waiting("Waiting for ${x.name(x.other)}…")
    } else {
        Reveal("You", pair.getOrElse(x.ans(x.seat)?.toIntOrNull() ?: -1) { "—" }, s.b("match"))
        Reveal(x.name(x.other), pair.getOrElse(x.ans(x.other)?.toIntOrNull() ?: -1) { "—" }, s.b("match"))
        Verdict(if (s.b("match")) "In sync 🧠✨" else "Not this time")
        NextBtn(x)
    }
}

@Composable
private fun ReadMind(x: G) {
    val s = x.s; val q = s.o("q"); val opts = strList(q, "o")
    val star = s.i("star"); val me = star == x.seat
    QCard(if (me) "About you" else "Guess ${x.name(star)}", q.s("q"), s.i("round"))
    val myV = if (me) s.sOrNullInt("own") else s.sOrNullInt("guess")
    if (s.s("phase") == "ask") {
        opts.forEachIndexed { i, o -> Choice(o, on = myV == i, enabled = myV == null) { x.act("t" to "answer", "v" to i) } }
        if (myV != null) Waiting("Waiting for ${x.name(x.other)}…")
    } else {
        Reveal("${x.name(star)}’s answer", opts.getOrElse(s.i("own")) { "—" }, s.b("right"))
        Reveal("${x.name(1 - star)}’s guess", opts.getOrElse(s.i("guess")) { "—" }, s.b("right"))
        Verdict(if (s.b("right")) "Read like a book 🔮" else "Nope 😅")
        NextBtn(x)
    }
}

@Composable
private fun HotSeat(x: G) {
    val p = pal
    val ctx = LocalContext.current
    val s = x.s; val hot = s.i("seat"); val asker = 1 - hot; val iAsk = asker == x.seat
    val heat = listOf("🌸 Sweet", "😏 Cheeky", "🔥 Hot")
    when (s.s("phase")) {
        "pick" -> {
            QCard("Hot seat: ${x.name(hot)}", if (iAsk) "Pick a card for ${x.name(hot)}" else "${x.name(asker)} is picking your question…", s.i("round"))
            if (iAsk) {
                val deal = s.a("deal")
                for (h in 0..2) {
                    val idx = deal.getOrNull(h)?.toString()?.toIntOrNull() ?: continue
                    val text = Content.list(ctx, "lounge.seat.$h").getOrNull(idx) ?: continue
                    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp).pressable { x.act("t" to "pick", "h" to h) }.lit(26.dp).padding(18.dp)) {
                        Text(heat[h], style = T.small, color = p.accent); Spacer(Modifier.height(4.dp)); Text(text, style = T.body, color = p.text)
                    }
                }
            }
        }
        "answer" -> {
            QCard(heat.getOrElse(s.i("heat")) { "" } + " · for ${x.name(hot)}", s.s("q"), "${s.i("round")}a")
            if (hot == x.seat) WriteAnswer(s.i("round"), "Your answer…", 600) { x.act("t" to "answer", "v" to it) } else Waiting("${x.name(hot)} is writing…")
        }
        "rate" -> {
            QCard("${x.name(hot)} answered", s.s("q"), "${s.i("round")}r")
            Reveal(x.name(hot), s.s("ans"))
            if (iAsk) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (r in 1..3) Box(Modifier.weight(1f)) { Choice("🔥".repeat(r)) { x.act("t" to "rate", "v" to r) } } }
            else Waiting("${x.name(asker)} is rating your answer…")
        }
        else -> {
            QCard("${x.name(hot)} answered", s.s("q"), "${s.i("round")}v")
            Reveal(x.name(hot), s.s("ans"), true)
            Verdict("🔥".repeat(s.i("rate").coerceIn(0, 3)))
            NextBtn(x)
        }
    }
}

// ---------------------------------------------------------------- Questions I’d Love to Ask ❤️ (text shown exactly as written)

@Composable
private fun Jeclaan(x: G) {
    val p = pal
    val ctx = LocalContext.current
    val s = x.s
    val qs = remember { Content.objs(ctx, "jeclaan.questions") }
    val order = s.a("order").mapNotNull { it.toString().toIntOrNull() }
    val qi = order.getOrNull(s.i("i")) ?: 0
    val q = qs.getOrNull(qi)
    val opts = strList(q, "o")
    val host = s.i("host") == x.seat
    QCard("Question ${s.i("i") + 1} of ${order.size}", q.s("q"), s.i("i"))
    val ans = s.o("ans")
    if (ans == null) {
        if (host) Waiting(if (x.st.pres.online[x.other]) "Waiting for her answer ❤️" else "She’s offline — it waits for her")
        else {
            opts.forEachIndexed { i, o -> Choice(o) { x.act("t" to "answer", "i" to s.i("i"), "v" to i) } }
            if (!s.b("fixed")) WriteAnswer(s.i("i"), "Or write your own…", 200) { x.act("t" to "own", "i" to s.i("i"), "text" to it) }
            SkipBtn2 { x.act("t" to "skip", "i" to s.i("i")) }
        }
    } else {
        val txt = when (ans.s("k")) { "opt" -> opts.getOrElse(ans.i("v")) { "" }; "own" -> ans.s("text"); else -> "Skipped" }
        Reveal(if (host) "Her answer" else "Your answer", txt, true)
        if (host) NextBtn(x, if (s.i("i") >= order.size - 1) "Finish" else "Next question") { x.act("t" to "next", "i" to s.i("i")) }
        else Waiting("He’ll move to the next one ❤️")
    }
    Spacer(Modifier.height(6.dp))
    Text("Private to the two of you.", style = T.small, color = p.text3, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
}

@Composable private fun SkipBtn2(onClick: () -> Unit) { Text("Skip", style = T.caption, color = pal.text3, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).pressable(onClick = onClick).padding(8.dp), textAlign = TextAlign.Center) }
@Composable private fun NextBtn(x: G, text: String, onClick: () -> Unit) { Spacer(Modifier.height(16.dp)); XButton(text, Modifier.fillMaxWidth(), primary = true, onClick = onClick); void(x) }
private fun void(@Suppress("UNUSED_PARAMETER") a: Any?) {}

// ---------------------------------------------------------------- Tonight 🌙

private fun idAt(s: JsonObject): Int = s.a("ids").getOrNull(s.i("i"))?.toString()?.toIntOrNull() ?: 0

@Composable
private fun Ama(x: G) {
    val ctx = LocalContext.current
    val s = x.s; val q = Content.list(ctx, "caawa.ama").getOrNull(idAt(s)) ?: ""
    QCard("Who is it?", q, s.i("i"))
    val opts = listOf("0" to x.name(0), "1" to x.name(1), "both" to "Both of us 💞")
    val mine = x.ans(x.seat)
    if (s.s("phase") == "q") {
        opts.forEach { (v, l) -> Choice(l, on = mine == v, enabled = mine == null) { x.act("t" to "answer", "v" to v) } }
        if (mine != null) Waiting("Waiting for ${x.name(x.other)}…") else SkipBtn(x)
    } else {
        val lbl = { v: String? -> opts.firstOrNull { it.first == v }?.second ?: "—" }
        val same = x.ans(0) == x.ans(1)
        Reveal("You", lbl(x.ans(x.seat)), same); Reveal(x.name(x.other), lbl(x.ans(x.other)), same)
        Verdict(if (same) "Same answer 💞" else "Different 👀")
        NextBtn(x)
    }
}

@Composable
private fun Qiro(x: G) {
    val ctx = LocalContext.current
    val s = x.s; val turn = s.i("turn"); val mine = turn == x.seat
    if (s.s("phase") == "q") {
        QCard(if (mine) "Your turn" else "${x.name(turn)}’s turn", if (mine) "Truth or dare?" else "${x.name(turn)} is choosing…", s.i("i"))
        if (mine) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { Choice("🤫 Truth") { x.act("t" to "choose", "v" to "qiro") } }
            Box(Modifier.weight(1f)) { Choice("🔥 Dare") { x.act("t" to "choose", "v" to "samee") } }
        }
    } else {
        val truth = s.s("kind") == "qiro"
        val text = Content.list(ctx, if (truth) "caawa.qiro" else "caawa.samee").getOrNull(s.i("card")) ?: ""
        QCard(if (truth) "🤫 Truth · ${x.name(turn)}" else "🔥 Dare · ${x.name(turn)}", text, "${s.i("i")}${s.s("kind")}")
        val rx = s.o("rx")
        if (rx != null) Text("${x.name(rx.i("by"))} reacted ${rx.s("e")}", style = T.caption, color = pal.text2, modifier = Modifier.padding(vertical = 6.dp))
        if (!mine) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("😂", "😍", "🔥", "🥺").forEach { e -> Pill(e) { x.act("t" to "react", "e" to e) } } }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { XButton("Done ✓", Modifier.fillMaxWidth(), primary = true) { x.act("t" to "done") } }
            Box(Modifier.weight(1f)) { XButton("Skip", Modifier.fillMaxWidth()) { x.act("t" to "skip") } }
        }
    }
}

@Composable
private fun PickOrWrite(x: G, opts: List<String>, max: Int, mine: String?) {
    if (mine != null) { Choice(mine, on = true, enabled = false) {}; Waiting("Waiting for ${x.name(x.other)}…"); return }
    opts.forEach { o -> Choice(o) { x.act("t" to "answer", "v" to o) } }
    var open by remember(x.s.i("i")) { mutableStateOf(false) }
    if (!open) Text("Write my own", style = T.caption, color = pal.accent, modifier = Modifier.padding(top = 8.dp).pressable { open = true }.padding(6.dp))
    else WriteAnswer(x.s.i("i"), "Your answer…", max) { x.act("t" to "answer", "v" to it) }
    SkipBtn(x)
}

@Composable
private fun Intee(x: G) {
    val ctx = LocalContext.current
    val s = x.s; val q = Content.objs(ctx, "caawa.intee").getOrNull(idAt(s))
    val subj = if (s.i("i") % 2 == 0) s.i("turn") else 1 - s.i("turn"); val me = subj == x.seat
    QCard(if (me) "Answer about you" else "Guess ${x.name(subj)}", q.s("q"), s.i("i"))
    if (s.s("phase") == "q") PickOrWrite(x, strList(q, "o"), 80, x.ans(x.seat))
    else {
        Reveal("${x.name(subj)}’s answer", x.ans(subj) ?: "", s.b("match"))
        Reveal("${x.name(1 - subj)}’s guess", x.ans(1 - subj) ?: "", s.b("match"))
        Verdict(if (s.b("match")) "Right! +1 ${x.name(1 - subj)}" else "Nope 😅")
        if (!s.b("match") && me) Text("Close enough — give the point", style = T.caption, color = pal.accent, modifier = Modifier.fillMaxWidth().pressable { x.act("t" to "close") }.padding(8.dp), textAlign = TextAlign.Center)
        NextBtn(x)
    }
}

@Composable
private fun Haddii(x: G) {
    val ctx = LocalContext.current
    val s = x.s; val q = Content.objs(ctx, "caawa.haddii").getOrNull(idAt(s))
    QCard("If we were together…", q.s("q"), s.i("i"))
    if (s.s("phase") == "q") PickOrWrite(x, strList(q, "o"), 120, x.ans(x.seat))
    else {
        Reveal("You", x.ans(x.seat) ?: "", s.b("match")); Reveal(x.name(x.other), x.ans(x.other) ?: "", s.b("match"))
        Verdict(if (s.b("match")) "Same mind 💞" else "Two ideas, both lovely")
        NextBtn(x)
    }
}

@Composable
private fun Weligaa(x: G) {
    val ctx = LocalContext.current
    val s = x.s; val q = Content.list(ctx, "caawa.weligaa").getOrNull(idAt(s)) ?: ""
    QCard("Have you ever…?", q, s.i("i"))
    val mine = x.ans(x.seat)
    val L = { v: String? -> if (v == "haa") "Yes 🙈" else if (v == "maya") "No 🙅" else "—" }
    if (s.s("phase") == "q") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { Choice("Yes 🙈", on = mine == "haa", enabled = mine == null) { x.act("t" to "answer", "v" to "haa") } }
            Box(Modifier.weight(1f)) { Choice("No 🙅", on = mine == "maya", enabled = mine == null) { x.act("t" to "answer", "v" to "maya") } }
        }
        if (mine != null) Waiting("Waiting for ${x.name(x.other)}…") else SkipBtn(x)
    } else {
        Reveal("You", L(x.ans(x.seat))); Reveal(x.name(x.other), L(x.ans(x.other)))
        Verdict(if (x.ans(0) == "haa" && x.ans(1) == "haa") "You both said yes 🙈" else if (x.ans(0) == x.ans(1)) "Same" else "Different 👀")
        NextBtn(x)
    }
}

@Composable
private fun Hal(x: G) {
    val p = pal
    val ctx = LocalContext.current
    val s = x.s; val q = Content.objs(ctx, "caawa.hal").getOrNull(idAt(s))
    val opts = listOf(q.s("a")) + strList(q, "w")
    val order = s.a("order").getOrNull(s.i("i")).let { (it as? kotlinx.serialization.json.JsonArray)?.mapNotNull { e -> e.toString().toIntOrNull() } } ?: listOf(0, 1, 2, 3)
    QCard("Riddle 🧩", q.s("q"), s.i("i"))
    if (s.s("phase") == "q") {
        var now by remember(s.i("i")) { mutableLongStateOf(x.conn.now()) }
        val endsAt = s.l("endsAt")
        LaunchedEffect(s.i("i"), endsAt) { while (true) { now = x.conn.now(); if (now > endsAt + 1600) { x.act("t" to "timeout"); break }; delay(250) } }
        val left = ((endsAt - now) / 1000).coerceAtLeast(0)
        Text("⏳ $left s", style = T.head, color = if (left <= 5) p.bad else p.text2, modifier = Modifier.padding(bottom = 6.dp))
        val mine = s.sOrNullIntAt("ans", x.seat)
        order.forEach { k -> Choice(opts.getOrElse(k) { "" }, on = mine == k, enabled = mine == null) { x.act("t" to "answer", "v" to k) } }
        if (mine != null) Waiting("Waiting for ${x.name(x.other)}…") else SkipBtn(x)
    } else {
        val a0 = s.sOrNullIntAt("ans", x.seat); val a1 = s.sOrNullIntAt("ans", x.other)
        Reveal("The answer", q.s("a"), true)
        Reveal("You", if (a0 == -1) "Too late ⏰" else opts.getOrElse(a0 ?: -1) { "—" }, a0 == 0)
        Reveal(x.name(x.other), if (a1 == -1) "Too late ⏰" else opts.getOrElse(a1 ?: -1) { "—" }, a1 == 0)
        NextBtn(x)
    }
}

private fun JsonObject.sOrNullIntAt(k: String, i: Int): Int? = a(k).getOrNull(i)?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() }

@Composable
private fun Shan(x: G) {
    val p = pal
    val ctx = LocalContext.current
    val s = x.s; val q = Content.list(ctx, "caawa.shan").getOrNull(idAt(s)) ?: ""
    val turn = s.i("turn"); val mine = turn == x.seat
    QCard(if (mine) "5 seconds · you" else "5 seconds · ${x.name(turn)}", q, s.i("i"))
    when (s.s("phase")) {
        "q" -> if (mine) {
            XButton("Start the 5 seconds", Modifier.fillMaxWidth(), primary = true) { x.act("t" to "go", "mode" to "text") }
            SkipBtn(x)
        } else Waiting("Waiting for ${x.name(turn)}…")
        "run" -> {
            var now by remember(s.i("i")) { mutableLongStateOf(x.conn.now()) }
            val endsAt = s.l("endsAt")
            LaunchedEffect(s.i("i"), endsAt) { while (true) { now = x.conn.now(); if (now > endsAt + 1600) { if (s.s("mode") != "voice") x.act("t" to "timeout"); break }; delay(100) } }
            val left = ((endsAt - now + 999) / 1000).coerceIn(0, 5)
            Text("$left", style = num(72f), color = if (left <= 2) p.bad else p.accent, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            if (mine) WriteAnswer(s.i("i"), "Quick! Three things…", 200) { x.act("t" to "submit", "text" to it) }
            else Waiting("${x.name(turn)} is answering…")
        }
        "judge", "result" -> {
            val t = s.s("text"); val media = s.s("media")
            if (t.isNotEmpty()) Reveal(x.name(turn), "“$t”" + if (s.b("late")) "  (too late)" else "", true)
            if (media.isNotEmpty()) VoiceNote(x, media, "s${s.i("i")}")
            if (t.isEmpty() && media.isEmpty()) Reveal(x.name(turn), "Time’s up ⏰")
            if (s.s("phase") == "judge") {
                if (!mine) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) { XButton("Counts ✓", Modifier.fillMaxWidth(), primary = true) { x.act("t" to "judge", "ok" to true) } }
                    Box(Modifier.weight(1f)) { XButton("Nope ✗", Modifier.fillMaxWidth()) { x.act("t" to "judge", "ok" to false) } }
                } else Waiting("${x.name(x.other)} decides 😏")
            } else { Verdict(if (s.b("ok")) "Point! ✓" else "No point ✗"); NextBtn(x) }
        }
    }
}

@Composable
private fun Cod(x: G) {
    val ctx = LocalContext.current
    val s = x.s; val q = Content.list(ctx, "caawa.cod").getOrNull(idAt(s)) ?: ""
    val turn = s.i("turn"); val mine = turn == x.seat
    QCard(if (mine) "Your voice 🎙️" else "${x.name(turn)}’s voice 🎙️", q, s.i("i"))
    if (s.s("phase") == "q") {
        if (mine) { Recorder(x) { mid, dur -> x.act("t" to "send", "media" to mid, "dur" to dur) }; SkipBtn(x) }
        else Waiting("Waiting for ${x.name(turn)}…")
    } else {
        VoiceNote(x, s.s("media"), "c${s.i("i")}")
        val rx = s.s("rx")
        if (rx.isNotEmpty()) Verdict(rx)
        if (!mine) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) { listOf("❤️", "😍", "🥺", "🔥", "😂").forEach { e -> Pill(e, on = rx == e) { x.act("t" to "react", "e" to e) } } }
        NextBtn(x)
    }
}

/** Record → listen → redo → send (the server keeps the voice note private to your room). */
@Composable
private fun Recorder(x: G, onSend: (String, Int) -> Unit) {
    val p = pal
    val ctx = LocalContext.current
    val rec = remember { app.xoolo.arcade.data.VoiceRecorder(ctx) }
    var state by remember { mutableStateOf("idle") }
    var clip by remember { mutableStateOf<Pair<ByteArray, Int>?>(null) }
    var secs by remember { mutableLongStateOf(0) }
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok -> if (!ok) x.toast("Allow the microphone to record") }
    LaunchedEffect(state) { while (state == "rec") { secs = rec.seconds.toLong(); delay(250) } }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (state == "rec") rec.cancel() } }
    when (state) {
        "idle" -> XButton("🎙️  Record", Modifier.fillMaxWidth(), primary = true) {
            if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) ask.launch(android.Manifest.permission.RECORD_AUDIO)
            else try { rec.start(); state = "rec" } catch (_: Exception) { x.toast("Couldn’t start the microphone") }
        }
        "rec" -> XButton("⏹  ${secs}s · Stop", Modifier.fillMaxWidth(), primary = true) { clip = rec.stop(); state = if (clip != null) "preview" else "idle" }
        "preview" -> {
            Text("Recorded ${clip?.second ?: 0}s", style = T.body, color = p.text2, modifier = Modifier.padding(vertical = 6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) { XButton("Record again", Modifier.fillMaxWidth()) { clip = null; state = "idle" } }
                Box(Modifier.weight(1f)) {
                    XButton("Send", Modifier.fillMaxWidth(), primary = true) {
                        val c = clip ?: return@XButton
                        state = "sending"
                        x.scope.launch {
                            try { val mid = app.xoolo.arcade.core.Uploads(x.conn).uploadMedia(c.first, "audio/mp4"); onSend(mid, c.second); clip = null; state = "idle" }
                            catch (e: Exception) { x.toast(e.userText()); state = "preview" }
                        }
                    }
                }
            }
        }
        else -> Waiting("Sending…")
    }
}

@Composable
private fun VoiceNote(x: G, mid: String, id: String) {
    val p = pal
    val ctx = LocalContext.current
    val now by app.xoolo.arcade.data.VoicePlayer.now.collectAsState()
    val me = now.id == id
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(18.dp)).background(p.surf2).pressable { app.xoolo.arcade.data.VoicePlayer.toggle(ctx, id, x.conn.mediaUrl(mid)) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (me && now.playing) "⏸" else "▶️", fontSize = 22.sp); Spacer(Modifier.width(12.dp)); Text(if (me && now.playing) "Playing…" else "Play the voice note", style = T.head, color = p.text)
    }
}

