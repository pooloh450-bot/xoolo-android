package app.xoolo.arcade.ui

import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.offset
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.xoolo.arcade.Xoolo
import app.xoolo.arcade.core.ConnState
import app.xoolo.arcade.core.a
import app.xoolo.arcade.core.b
import app.xoolo.arcade.core.i
import app.xoolo.arcade.core.jo
import app.xoolo.arcade.core.l
import app.xoolo.arcade.core.o
import app.xoolo.arcade.core.s
import app.xoolo.arcade.core.userText
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Beat My Love: one small game a night. You each play it whenever you have a minute; the better one picks what the other has to do.
 * Every night you both played ties a knot, and knots are never lost.
 */
object DuelTable {
    val open = mutableStateOf(false)
}

private fun score(d: JsonObject?, seat: Int): Int? = (d.a("s").getOrNull(seat) as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.toIntOrNull()
private fun duelName(g: String) = when (g) { "hearts" -> "Catch the hearts"; "ten" -> "Stop at ten"; "follow" -> "Follow me"; "quick" -> "Quick heart"; else -> "Cut the ribbon" }
private fun duelHow(g: String) = when (g) {
    "hearts" -> "My love’s light drops them. Slide your finger and catch them with yours. Gold0 is 3. A broken heart takes 2 away."
    "ten" -> "The clock hides after 3 seconds. Stop it when you feel 10. You have 3 tries, the closest one counts."
    "follow" -> "The hearts light up in a row. Tap them in the same order. It gets one longer every time."
    "quick" -> "Wait until the heart turns gold, then tap it as fast as you can. Too early costs you time. 5 hearts."
    else -> "The light runs along the line. Tap when it is exactly in the middle. 5 cuts."
}
private fun duelScore(g: String, v: Int) = when (g) { "ten" -> String.format(Locale.UK, "%.2f", v / 1000f); "quick" -> "$v"; else -> "$v" }
private fun duelUnit(g: String) = when (g) { "ten" -> "seconds away"; "quick" -> "milliseconds"; "follow" -> "in a row"; "cut" -> "out of 100"; else -> "points" }

/** Tonight's game waits for you: a small light on the Games button. */
fun duelWaits(st: ConnState): Boolean {
    val d = st.room.o("duel") ?: return false
    if (st.players.size < 2) return false
    if (score(d, st.seat) == null) return true
    if (!d.b("both") || d.i("win") < 0) return false
    val dare = d.o("dare"); return if (d.i("win") == st.seat) dare == null else dare != null && !d.b("done")
}

private val DARES = listOf(
    "Sing me one line of our song", "Send your worst selfie", "Tell me why you love me, in a voice message", "Say good night in your softest voice", "Send me a photo of your view right now",
    "Tell me the first thing you noticed about me", "Do your best impression of me", "Tell me a secret I don’t know", "Send me 10 kisses, one by one", "Say “you win, my king” or “you win, my queen” out loud",
    "Tell me your favourite memory of us", "Show me what you are wearing", "Talk like a baby for one minute", "Send me the oldest photo on your phone", "Write me 3 lines about us",
    "Dance for 10 seconds and send it", "Call me and say nothing but “I love you”", "Tell me what you dream about for us", "Let me choose your next profile photo", "Say one thing you want to do when we meet",
    "Send me a sound that makes me laugh", "Give me a new nickname", "Tell me when you missed me the most", "Pick our film for tomorrow", "Wake me up with a message tomorrow",
    "Tell me what I do that makes you melt", "Send a voice message only in whispers", "Show me your hands", "Make up a story about us in 3 sentences", "Admit that I am better at this",
)

/** The big rose card at the top of Games. */
@Composable
fun DuelCard(st: ConnState, modifier: Modifier = Modifier) {
    val d = st.room.o("duel") ?: return
    val nav = LocalNav.current
    val g = d.s("g"); val mine = score(d, st.seat); val theirs = score(d, st.other); val win = d.i("win"); val dare = d.o("dare")
    fun left(): String { val m = ((d.l("nextAt") - nav.conn.now()) / 60_000).coerceAtLeast(0); return if (m >= 60) "${m / 60} h" else "$m min" }
    val (line, button) = when {
        mine == null && theirs == null -> "Tonight: ${duelName(g)}\nYou go first." to "Play"
        mine == null -> "Tonight: ${duelName(g)}\nMy love got ${duelScore(g, theirs!!)}. Your turn." to "Play"
        theirs == null -> "You got ${duelScore(g, mine)}.\nNow it’s my love’s turn." to "Look"
        win == st.seat && dare == null -> "You won tonight!\nPick what my love has to do." to "Pick"
        win == st.seat -> (if (d.b("done")) "My love did it." else "My love has to: ${dare.s("text")}") + "\nNew game in ${left()}." to "Look"
        win == st.other && dare == null -> "My love won tonight.\nWait for what you have to do." to "Look"
        win == st.other && !d.b("done") -> "You have to:\n${dare.s("text")}" to "Open"
        else -> "Tonight’s knot is tied.\nNew game in ${left()}." to "Look"
    }
    val n = d.i("knots")
    Box(modifier.fillMaxWidth().heightIn(min = 158.dp).pressable { DuelTable.open.value = true }.litDark(30.dp)) {
        Crystal(app.xoolo.arcade.R.drawable.x_rings, Modifier.align(Alignment.CenterEnd).offset(x = 2.dp).size(150.dp), phase = 2f)
        Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(0.66f).padding(start = 22.dp, top = 18.dp, bottom = 18.dp)) {
            Text("Beat My Love", style = TD.head.copy(fontSize = 21.sp, lineHeight = 25.sp))
            Text(line, style = TD.caption, color = Ink20, modifier = Modifier.padding(top = 5.dp, bottom = 13.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Cta(button, kind = if (button == "Look") 2 else 0, height = 40.dp) { DuelTable.open.value = true }
                if (n > 0) Text("$n ${if (n == 1) "knot" else "knots"}", style = TD.small, color = Ink30, modifier = Modifier.padding(start = 12.dp))
            }
        }
    }
}

/** Tonight's game, full screen. */
@Composable
fun DuelScreen(st: ConnState) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val close: () -> Unit = { DuelTable.open.value = false }
    val d = st.room.o("duel")
    LaunchedEffect(d == null) { if (d == null) close() }
    if (d == null) return
    val key = remember { d.s("key") }; val g = remember { d.s("g") }
    val mine = score(d, st.seat); val theirs = score(d, st.other)
    val fresh = d.s("key") == key
    var stage by remember { mutableStateOf(if (mine == null) "intro" else "end") }
    var got by remember { mutableStateOf<Int?>(null) }
    var sending by remember { mutableStateOf(false) }
    var live by remember { mutableStateOf("") } // the number while you play
    val buzz = Haptic()
    LaunchedEffect(fresh) { if (!fresh && stage != "play") close() }
    BackHandler { if (stage == "play") nav.toast("Finish your game first, or tap ✕ to leave it") else close() }
    LightOver(if (stage == "play") "bare" else "duel")
    val dw = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.toFloat(); val dh = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.toFloat()
    val cheer = { Lights.pulse(true); Lights.pulse(false); Lights.burst(dw / 2, dh * 0.235f, 70, -1, 230f); Lights.flash(0.4f, dw / 2, dh * 0.235f) }
    fun send(v: Int) {
        got = v; sending = true; stage = "end"
        scope.launch {
            try { nav.conn.act(jo("t" to "duel", "a" to jo("t" to "score", "key" to key, "g" to g, "v" to v))); buzz(HapticFeedbackConstants.CONFIRM); cheer() }
            catch (e: Exception) { nav.toast(e.userText()) }
            sending = false
        }
    }
    fun act(vararg a: Pair<String, Any?>) = scope.launch { try { nav.conn.act(jo("t" to "duel", "a" to jo(*a, "key" to key))); buzz(HapticFeedbackConstants.CONFIRM); cheer() } catch (e: Exception) { nav.toast(e.userText()) } }

    Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false).consume() } }) {
        if (stage == "play") {
            val done: (Int) -> Unit = { v -> send(v) }
            when (g) { "hearts" -> HeartsGame({ live = it }, done); "ten" -> TenGame({ live = it }, done); "follow" -> FollowGame({ live = it }, done); "quick" -> QuickGame({ live = it }, done); else -> CutGame({ live = it }, done) }
        }
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
                Column(Modifier.weight(1f)) { Text("You", style = TD.caption, color = Ink20); Text(if (stage == "play") live.ifEmpty { "0" } else (mine ?: got)?.let { duelScore(g, it) } ?: "–", style = numD(42f, if (st.myRole == "her-man") Color(0xFFFFD795) else Color(0xFFFF9FBD))) }
                Ic(app.xoolo.arcade.R.drawable.i_x, "Close", tint = Ivory0, onClick = close)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) { Text("My love", style = TD.caption, color = Ink20); Text(theirs?.let { duelScore(g, it) } ?: "–", style = numD(42f, if (st.myRole == "her-man") Color(0xFFFF9FBD) else Color(0xFFFFD795))) }
            }
            if (stage != "play") BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val room = maxHeight
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(room * 0.31f))
                    if (stage == "intro") {
                        Big(duelName(g)); Say(duelHow(g)); Say("You have one go tonight.")
                        Spacer(Modifier.height(20.dp)); BigBtn("Start", Gold0) { live = ""; stage = "play" }
                    } else EndPart(st, d, g, mine, got, sending, theirs, onRetry = { got?.let { send(it) } }, onAct = { a -> act(*a) }, onChat = { close(); nav.goTab(Tab.Chat) }, ctx = ctx)
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable private fun Big(t: String) = Text(t, style = capD(32f), textAlign = TextAlign.Center)
@Composable private fun Say(t: String) = Text(t, style = TD.body.copy(fontSize = androidx.compose.ui.unit.TextUnit(17f, androidx.compose.ui.unit.TextUnitType.Sp)), color = Ivory0, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
@Composable private fun BigBtn(t: String, c: Color, wide: Boolean = false, on: Boolean = true, onClick: () -> Unit) = Cta(t, (if (wide) Modifier.fillMaxWidth() else Modifier).padding(top = 10.dp), kind = if (c == Ivory0) 1 else 0, enabled = on, onClick = onClick)

@Composable
private fun ColumnScope.EndPart(st: ConnState, d: JsonObject, g: String, mine: Int?, got: Int?, sending: Boolean, theirs: Int?, onRetry: () -> Unit, onAct: (Array<out Pair<String, Any?>>) -> Unit, onChat: () -> Unit, ctx: android.content.Context) {
    val win = d.i("win"); val dare = d.o("dare"); val knots = d.i("knots")
    when {
        mine == null -> { Big("You got ${duelScore(g, got ?: 0)}"); Say(if (sending) "Sending it to my love…" else "It isn’t sent yet. Check the internet."); if (!sending) BigBtn("Send it again", Gold0, onClick = onRetry) }
        theirs == null -> { Big("You got ${duelScore(g, mine)}"); Say("${duelUnit(g).replaceFirstChar { it.uppercase() }}. Now it’s my love’s turn. You’ll get a message when it’s decided."); Knots(knots, false); BigBtn("Tell my love in chat", Ivory0, onClick = onChat) }
        win == st.seat && dare == null -> {
            Big("You win tonight"); Say("Pick what my love has to do.")
            val three = remember { DARES.shuffled().take(3) }
            var pick by remember { mutableStateOf("") }; var own by remember { mutableStateOf("") }
            Spacer(Modifier.height(8.dp))
            for (x in three) Box(Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = 56.dp).pressable { pick = x; own = "" }.then(if (pick == x) Modifier.clip(RoundedCornerShape(26.dp)).background(Both) else Modifier.litDark(26.dp)).padding(horizontal = 18.dp, vertical = 14.dp), contentAlignment = Alignment.Center) { Text(x, style = TD.head, color = if (pick == x) InkRed else Ivory0, textAlign = TextAlign.Center) }
            Box(Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = 56.dp).litDark(26.dp).padding(horizontal = 18.dp, vertical = 16.dp)) {
                BasicTextField(own, { own = it.take(120); if (own.isNotBlank()) pick = "" }, Modifier.fillMaxWidth(), textStyle = TD.head.copy(color = Ivory0), cursorBrush = SolidColor(Gold0), maxLines = 3,
                    decorationBox = { inner -> Box { if (own.isEmpty()) Text("Or write your own", style = TD.head, color = HomePal.text2); inner() } })
            }
            val text = own.trim().ifEmpty { pick }
            BigBtn("Send it", Gold0, wide = true, on = text.isNotEmpty()) { onAct(arrayOf("t" to "dare", "text" to text)) }
        }
        else -> {
            Big(if (win < 0) "You two are the same" else if (win == st.seat) "You win tonight" else "My love wins tonight")
            if (win < 0) Say("Nobody has to do anything.")
            else if (win == st.seat) { Say(if (d.b("done")) "My love did it:" else "My love has to:"); Text(dare.s("text"), style = capD(24f, Color(0xFFFF9FBD)), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp)) }
            else if (dare == null) Say("My love is picking what you have to do.")
            else {
                Say(if (d.b("done")) "You did it:" else "You have to:"); Text(dare.s("text"), style = capD(24f, Color(0xFFFF9FBD)), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                if (!d.b("done")) { BigBtn("Do it in chat", Gold0, wide = true, onClick = onChat); BigBtn("I did it", Ivory0, wide = true) { onAct(arrayOf("t" to "done")) } }
            }
            Knots(knots, true)
        }
    }
}

/** Your knots: every night you both played. Seven of them make a full row of hearts, and then a new row begins. */
@Composable
private fun Knots(n: Int, tonight: Boolean) {
    Text(if (n == 0) "Your first knot is waiting" else if (n == 1) "1 knot together" else "$n knots together", style = TD.title, modifier = Modifier.padding(top = 26.dp))
    val row = if (n > 0 && n % 7 == 0) 7 else n % 7
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (i in 0 until 7) Icon(Icons.Rounded.Favorite, null, tint = if (i < row - 1 || (i < row && !tonight)) Rose else if (i < row) Gold0 else HomePal.surf3, modifier = Modifier.size(28.dp)) }
}

/** The two lights while you play Catch the hearts: a tail of light behind your finger and one behind my love's. Drawn here, so they are never late. */
private class Tail { val p = FloatArray(2 * 40); var n = 0; var x = 0f; var y = 0f
    fun to(nx: Float, ny: Float) { x = nx; y = ny; p.copyInto(p, 2, 0, minOf(n, 39) * 2); p[0] = nx; p[1] = ny; n = minOf(40, n + 1) }
    fun draw(s: DrawScope, dens: Float, c: Color, hot: Color) = with(s) {
        for (i in 1 until n) { val k = 1f - i / 40f; val a = Offset(p[i * 2 - 2] * dens, (p[i * 2 - 1] + i * 1.1f) * dens); val b = Offset(p[i * 2] * dens, (p[i * 2 + 1] + i * 1.1f) * dens)
            drawLine(c.copy(alpha = 0.10f * k), a, b, 34f * k * dens, StrokeCap.Round); drawLine(c.copy(alpha = 0.55f * k), a, b, 11f * k * dens, StrokeCap.Round); drawLine(hot.copy(alpha = 0.9f * k), a, b, 4f * k * dens, StrokeCap.Round) }
        val o = Offset(x * dens, y * dens); drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(hot, c.copy(alpha = 0.5f), Color.Transparent), o, 30f * dens), 30f * dens, o)
    }
}

// ---------------------------------------------------------------- the five games

/** Time that runs only while this is on the screen, and tells the drawing to follow. */
@Composable
private fun rememberTicker(onFrame: (Float) -> Unit): androidx.compose.runtime.MutableLongState {
    val tick = remember { mutableLongStateOf(0L) }
    val f by rememberUpdatedState(onFrame)
    LaunchedEffect(Unit) { var last = 0L; while (true) withFrameNanos { n -> f(if (last == 0L) 0.016f else ((n - last) / 1e9f).coerceIn(0.001f, 0.05f)); last = n; tick.longValue = n } }
    return tick
}

private val HeartPath = Path().apply { moveTo(0f, 9f); cubicTo(0f, 9f, -10f, 2.5f, -10f, -3.5f); cubicTo(-10f, -8.6f, -3f, -10.6f, 0f, -6f); cubicTo(3f, -10.6f, 10f, -8.6f, 10f, -3.5f); cubicTo(10f, 2.5f, 0f, 9f, 0f, 9f); close() }
private val CrackPath = Path().apply { moveTo(1f, -6f); lineTo(-2.5f, -1f); lineTo(2f, 2f); lineTo(-1f, 8f) }
private fun DrawScope.heart(x: Float, y: Float, s: Float, c: Color, turn: Float = 0f, broken: Boolean = false) = withTransform({ translate(x, y); rotate(turn, Offset.Zero); scale(s, s, Offset.Zero) }) {
    drawPath(HeartPath, c)
    if (broken) { drawPath(HeartPath, Ivory0, style = Stroke(1.2f)); drawPath(CrackPath, Ivory0, style = Stroke(1.2f, cap = StrokeCap.Round)) }
}

@Composable
private fun CountIn(onGo: () -> Unit) {
    var n by remember { mutableIntStateOf(3) }
    LaunchedEffect(Unit) { while (n > 0) { delay(650); n-- }; onGo() }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { if (n > 0) Text("$n", style = numD(120f)) }
}

private class Drop(var x: Float, var y: Float, var vx: Float, var vy: Float, val kind: Int) { var a = 0f }
private class Pop(val x: Float, val y: Float, val t: String) { var a = 0f }

/** 1. Catch the hearts: 30 seconds, all places in dp. */
@Composable
private fun HeartsGame(onLive: (String) -> Unit, onDone: (Int) -> Unit) {
    val ctx = LocalContext.current
    val dens = LocalDensity.current.density
    val buzz = Haptic()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val W = maxWidth.value; val H = maxHeight.value
        var go by remember { mutableStateOf(false) }
        var secs by remember { mutableIntStateOf(30) }
        var dbl by remember { mutableStateOf(false) }
        val f = remember { floatArrayOf(W * 0.3f, H * 0.75f, 30f, 0f) } // finger x, y, time left, next heart
        val n = remember { intArrayOf(0, 0, 0) } // points, in a row, finished
        val drops = remember { ArrayList<Drop>() }; val pops = remember { ArrayList<Pop>() }
        val ink = remember { android.graphics.Paint().apply { isAntiAlias = true; color = android.graphics.Color.WHITE; textAlign = android.graphics.Paint.Align.CENTER; textSize = 30f * dens; typeface = runCatching { androidx.core.content.res.ResourcesCompat.getFont(ctx, app.xoolo.arcade.R.font.mona_strong) }.getOrNull() } }
        val tails = remember { arrayOf(Tail(), Tail()) }; val clock = remember { floatArrayOf(0f) }
        val tick = rememberTicker { dt ->
            clock[0] += dt; val z = clock[0]; val q = if (go) 1 + (30 - f[2]) / 45 else 1f
            val rx = W / 2 + W * 0.38f * sin(z * 1.15f * q + sin(z * 0.7f)); val ry = H * 0.27f + H * 0.09f * sin(z * 1.9f * q + 1)
            tails[1].to(rx, ry); tails[0].to(f[0], f[1])
            if (go && n[2] == 0) {
                f[2] -= dt; val s = max(0, kotlin.math.ceil(f[2]).toInt()); if (s != secs) secs = s
                f[3] -= dt
                if (f[3] <= 0 && f[2] > 1.2f) { val r = Math.random(); f[3] = 0.55f - 0.25f * (1 - f[2] / 30); drops += Drop(rx.coerceIn(20f, W - 20), ry, ((Math.random() - 0.5) * 60).toFloat(), 40f, if (r < 0.17) 2 else if (r < 0.33) 1 else 0) }
                val it = drops.iterator()
                while (it.hasNext()) {
                    val o = it.next(); o.a += dt; o.vy = min(o.vy + (170 + (30 - f[2]) * 5) * dt, 250 + (30 - f[2]) * 5); o.x += o.vx * dt; o.y += o.vy * dt
                    if (o.x < 14 || o.x > W - 14) o.vx = -o.vx
                    if (o.a > 0.25f && hypot(o.x - f[0], o.y - f[1]) < 42) {
                        it.remove(); val p = if (o.kind == 2) -2 else (if (o.kind == 1) 3 else 1) * (if (n[1] >= 8) 2 else 1)
                        n[1] = if (o.kind == 2) 0 else n[1] + 1; n[0] = max(0, n[0] + p); onLive("${n[0]}"); pops += Pop(o.x, o.y, if (p > 0) "+$p" else "$p")
                        if (p > 0) Lights.burst(o.x, o.y, if (o.kind == 1) 14 else 6, if (o.kind == 1) 0 else 1, 90f)
                        buzz(if (p < 0) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.CLOCK_TICK)
                    } else if (o.y > H + 20) { it.remove(); if (o.kind != 2) n[1] = 0 }
                }
                val d2 = n[1] >= 8; if (d2 != dbl) dbl = d2
                if (f[2] <= 0) { n[2] = 1; onDone(n[0]) }
            } else if (!go) { f[0] = W / 2 + W * 0.26f * sin(z * 0.9f); f[1] = H * 0.8f + H * 0.05f * cos(z * 1.3f) }
            val pi = pops.iterator(); while (pi.hasNext()) { val p = pi.next(); p.a += dt; if (p.a > 0.8f) pi.remove() }
        }
        Canvas(Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); e.changes.lastOrNull { it.pressed }?.let { c -> if (go) { f[0] = c.position.x / dens; f[1] = c.position.y / dens }; c.consume() } } }
        }) {
            tick.longValue
            tails[1].draw(this, dens, Color(0xFFFF4F88), Color(0xFFFFD0DE)); tails[0].draw(this, dens, Color(0xFFFFA83A), Color(0xFFFFF0C8))
            if (go) drawCircle(Ivory0.copy(alpha = 0.4f), 34 * dens, Offset(f[0] * dens, f[1] * dens), style = Stroke(2.5f * dens))
            for (o in drops) { val s = (if (o.kind == 1) 1.9f else 1.7f) * min(1f, o.a * 5) * dens; heart(o.x * dens, o.y * dens, s, if (o.kind == 0) Color(0xFFFF5C7C) else if (o.kind == 1) Color(0xFFFFC64F) else Color(0xFF2A1528), sin(o.a * 3) * 11f, o.kind == 2) }
            for (p in pops) { ink.alpha = ((1.4f - p.a * 1.7f).coerceIn(0f, 1f) * 255).roundToInt(); drawContext.canvas.nativeCanvas.drawText(p.t, p.x * dens, (p.y - 20 - p.a * 60) * dens, ink) }
        }
        if (!go) CountIn { go = true }
        else Column(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 62.dp), horizontalAlignment = Alignment.CenterHorizontally) { Text("$secs", style = numD(36f)); if (dbl) Text("Double!", style = capD(24f, Gold0)) }
    }
}

/** 2. Stop at ten. */
@Composable
private fun TenGame(onLive: (String) -> Unit, onDone: (Int) -> Unit) {
    val buzz = Haptic()
    var n by remember { mutableIntStateOf(0) }; var best by remember { mutableIntStateOf(Int.MAX_VALUE) }
    var from by remember { mutableLongStateOf(0L) }; var ms by remember { mutableIntStateOf(0) }; var last by remember { mutableIntStateOf(-1) }
    LaunchedEffect(from) { if (from > 0) while (true) withFrameNanos { ms = ((System.nanoTime() - from) / 1_000_000).toInt() } }
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1.15f))
        Text(if (from > 0) (if (ms < 3000) String.format(Locale.UK, "%.2f", ms / 1000f) else "? ? ?") else if (last < 0) "0.00" else String.format(Locale.UK, "%.2f", last / 1000f), style = numD(84f))
        Say(if (from > 0) "Try ${n + 1} of 3" else if (last < 0) "3 tries" else if (abs(last - 10_000) < 100) "Wow. So close." else if (last < 10_000) "Too early." else "Too late.")
        Spacer(Modifier.height(18.dp))
        Box(Modifier.size(150.dp).clip(CircleShape).background(if (from > 0) androidx.compose.ui.graphics.SolidColor(Ivory0) else Both).pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown().consume()
                if (from > 0) {
                    val v = ((System.nanoTime() - from) / 1_000_000).toInt(); from = 0L; last = v; best = min(best, abs(v - 10_000)); n++; onLive(duelScore("ten", best)); buzz(HapticFeedbackConstants.CONFIRM)
                } else if (n < 3) { from = System.nanoTime(); buzz(HapticFeedbackConstants.CLOCK_TICK) }
            }
        }, contentAlignment = Alignment.Center) { Text(if (from > 0) "Stop" else if (n == 0) "Go" else if (n < 3) "Again" else "", style = capD(30f, InkRed)) }
        Spacer(Modifier.weight(1f))
    }
    LaunchedEffect(n) { if (n >= 3) { delay(1300); onDone(best.coerceAtMost(60_000)) } }
}

/** 3. Follow me: repeat the row of hearts, one longer every time. */
@Composable
private fun FollowGame(onLive: (String) -> Unit, onDone: (Int) -> Unit) {
    val buzz = Haptic()
    val cs = remember { listOf(Gold0, Rose, Ivory0, Color(0xFFB48CFF)) }
    val row = remember { ArrayList<Int>() }
    var lit by remember { mutableIntStateOf(-1) }; var at by remember { mutableIntStateOf(0) }; var yours by remember { mutableStateOf(false) }; var round by remember { mutableIntStateOf(1) }; var over by remember { mutableStateOf(false) }
    LaunchedEffect(round) {
        yours = false; row += (0..3).random(); delay(800)
        val on = (520L - round * 22).coerceAtLeast(230)
        for (x in row.toList()) { lit = x; delay(on); lit = -1; delay(150) }
        at = 0; yours = true
    }
    LaunchedEffect(over) { if (over) { delay(1100); onDone((round - 1).coerceIn(0, 99)) } }
    fun tap(i: Int) {
        if (!yours || over) return
        buzz(HapticFeedbackConstants.CLOCK_TICK)
        if (row[at] != i) { over = true; yours = false; lit = row[at]; buzz(HapticFeedbackConstants.LONG_PRESS); return }
        at++; if (at == row.size) { onLive("$round"); yours = false; round++ }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1.25f))
        Say(if (over) "It was this one" else if (yours) "Your turn" else "Watch")
        Spacer(Modifier.height(14.dp))
        for (r in 0..1) Row(horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.padding(bottom = 18.dp)) {
            for (c in 0..1) {
                val i = r * 2 + c; var down by remember { mutableStateOf(false) }; val on = lit == i || down
                val k by androidx.compose.animation.core.animateFloatAsState(if (on) 1.16f else 1f, androidx.compose.animation.core.tween(110), label = "k")
                Canvas(Modifier.size(132.dp).graphicsLayer { scaleX = k; scaleY = k }.pointerInput(i) { awaitEachGesture { awaitFirstDown().consume(); down = true; tap(i); while (true) { val e = awaitPointerEvent(); if (e.changes.none { it.pressed }) break }; down = false } }) {
                    heart(size.width / 2, size.height / 2, size.width / 23f, cs[i].copy(alpha = if (on) 1f else 0.42f))
                }
            }
        }
        Spacer(Modifier.weight(1f))
    }
}

/** 4. Quick heart: five times, the average counts. */
@Composable
private fun QuickGame(onLive: (String) -> Unit, onDone: (Int) -> Unit) {
    val buzz = Haptic()
    var n by remember { mutableIntStateOf(0) }; var sum by remember { mutableIntStateOf(0) }; var gold by remember { mutableLongStateOf(0L) }; var word by remember { mutableStateOf("Wait…") }; var wait by remember { mutableStateOf(true) }
    LaunchedEffect(n) {
        if (n >= 5) { delay(1100); onDone((sum / 5).coerceIn(80, 9000)); return@LaunchedEffect }
        if (n > 0) delay(1000)
        word = "Wait…"; wait = false; delay((1100L..3600L).random()); gold = System.nanoTime(); word = "Now!"
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1.2f))
        Text(word, style = capD(44f))
        val k by androidx.compose.animation.core.animateFloatAsState(if (gold > 0) 1.12f else 1f, androidx.compose.animation.core.tween(90), label = "k")
        Canvas(Modifier.padding(vertical = 14.dp).size(250.dp).graphicsLayer { scaleX = k; scaleY = k }.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown().consume()
                if (n < 5 && !wait) {
                    if (gold > 0) { val v = ((System.nanoTime() - gold) / 1_000_000).toInt().coerceAtLeast(80); sum += v; word = "$v"; buzz(HapticFeedbackConstants.CONFIRM) }
                    else { sum += 1000; word = "Too early"; buzz(HapticFeedbackConstants.LONG_PRESS) }
                    gold = 0L; wait = true; n++; onLive("${sum / n}")
                }
            }
        }) { heart(size.width / 2, size.height / 2, size.width / 23f, if (gold > 0) Gold0 else Color(0xFF5A1236)) }
        Say("Heart ${min(n + 1, 5)} of 5")
        Spacer(Modifier.weight(1f))
    }
}

/** 5. Cut the ribbon in the middle: five cuts, 20 points each. */
@Composable
private fun CutGame(onLive: (String) -> Unit, onDone: (Int) -> Unit) {
    val buzz = Haptic()
    var n by remember { mutableIntStateOf(0) }; var sum by remember { mutableIntStateOf(0) }; var word by remember { mutableStateOf("Tap in the middle") }
    val p = remember { floatArrayOf(0f, -1f) } // phase, where it was cut (-1: it runs)
    var stopped by remember { mutableStateOf(false) }
    val place = { ph: Float -> 0.5f + 0.5f * sin(ph) }
    val tick = rememberTicker { dt -> if (!stopped) p[0] += dt * (2.6f + n * 0.75f) }
    LaunchedEffect(stopped) { if (stopped) { delay(1000); if (n >= 5) onDone(sum.coerceIn(0, 100)) else { p[0] = (Math.random() * PI * 2).toFloat(); p[1] = -1f; stopped = false; word = "Cut ${n + 1} of 5" } } }
    Column(Modifier.fillMaxSize().pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown().consume()
            if (!stopped && n < 5) {
                val x = place(p[0]); p[1] = x; val v = (20 * (1 - abs(x - 0.5f) / 0.22f)).roundToInt().coerceIn(0, 20); sum += v; n++; word = if (v == 20) "Perfect! +20" else "+$v"; onLive("$sum"); stopped = true
                buzz(if (v >= 15) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CLOCK_TICK)
            }
        }
    }.padding(horizontal = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1.2f))
        Text(word, style = capD(36f), textAlign = TextAlign.Center)
        Canvas(Modifier.fillMaxWidth().height(190.dp)) {
            tick.longValue
            val y = size.height / 2; val t = 26.dp.toPx(); val x = size.width * (if (p[1] >= 0) p[1] else place(p[0])); val gap = if (p[1] >= 0) 9.dp.toPx() else 0f
            val b = Brush.horizontalGradient(listOf(Gold0, Rose), 0f, size.width)
            drawLine(b, Offset(t / 2, y), Offset(max(t / 2, x - gap), y), t, StrokeCap.Butt); drawLine(b, Offset(min(size.width - t / 2, x + gap), y), Offset(size.width - t / 2, y), t, StrokeCap.Butt)
            drawLine(Ivory0, Offset(size.width / 2, y - 48.dp.toPx()), Offset(size.width / 2, y + 48.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
            heart(x, y, 2.1.dp.toPx(), InkRed); heart(x, y, 1.6.dp.toPx(), Ivory0)
        }
        Say("Tap anywhere to cut")
        Spacer(Modifier.weight(1f))
    }
}
