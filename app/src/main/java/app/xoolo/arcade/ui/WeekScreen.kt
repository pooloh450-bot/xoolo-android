package app.xoolo.arcade.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xoolo.arcade.core.ConnState
import app.xoolo.arcade.core.Logic
import app.xoolo.arcade.core.a
import app.xoolo.arcade.core.i
import app.xoolo.arcade.core.l
import app.xoolo.arcade.core.longAt
import app.xoolo.arcade.core.o
import app.xoolo.arcade.core.objs
import app.xoolo.arcade.core.s
import app.xoolo.arcade.core.asArr
import app.xoolo.arcade.core.userText
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.roundToInt

private val DAYN = listOf("M", "T", "W", "T", "F", "S", "S")
private val DAYL = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
/** Your colour and my love's: gold is always him, rose is always her. */
private fun mineOf(st: ConnState) = if (st.myRole == "her-man") Gold else Rose
private fun theirsOf(st: ConnState) = if (st.myRole == "her-man") Rose else Gold
private fun mins(s: Long) = max(1, (s / 60.0).roundToInt())
private fun partOfDay(h: Int) = when { h < 5 -> "in the middle of the night"; h < 12 -> "in the morning"; h < 17 -> "in the afternoon"; h < 21 -> "in the evening"; else -> "late at night" }

/** Our Week: the week in words (Mon–Sun), counted by the server from your own chat, calls and photos. */
@Composable
fun WeekScreen(st: ConnState) {
    val p = pal
    val nav = LocalNav.current
    var w by remember { mutableIntStateOf(0) }
    val cache = remember { mutableStateMapOf<Int, JsonObject>() }
    var err by remember { mutableStateOf("") }
    var day by remember { mutableStateOf<Int?>(null) }
    var story by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(w, reload) {
        err = ""
        try {
            val tzo = -TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000
            val d = nav.conn.post("wrapped", "tzo" to tzo, "w" to w)
            cache[w] = d
            if (day == null) day = if (w == 0) (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) + 5) % 7 else 6
        } catch (e: Exception) { if (cache[w] == null) err = e.userText() }
    }
    val data = cache[w]
    val todayI = if (w == 0) (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) + 5) % 7 else 7
    PageScaffold("Our Week", nav.back) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundBtn(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous week") { day = null; w += 1 }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(when (w) { 0 -> "This week"; 1 -> "Last week"; else -> "$w weeks ago" }, style = T.head, color = p.text)
                    val start = data?.l("start") ?: 0L
                    Text(if (data != null) "${Logic.fmt(start + 12 * 3_600_000L, "d MMM")} – ${Logic.fmt(start + 6 * 86_400_000L + 12 * 3_600_000L, "d MMM")}" else " ", style = T.caption, color = p.text3)
                }
                RoundBtn(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next week", enabled = w > 0) { day = null; w = max(0, w - 1) }
            }
            when {
                err.isNotEmpty() -> Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(err, style = T.body, color = p.text, textAlign = TextAlign.Center); Spacer(Modifier.height(12.dp)); XButton("Try again") { reload++ }
                }
                data == null -> { Shimmer(Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(28.dp))); Spacer(Modifier.height(12.dp)); Shimmer(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(28.dp))) }
                else -> WeekBody(st, data, w, todayI, day, { day = it }) { story = true }
            }
            Spacer(Modifier.height(30.dp))
        }
    }
    if (story && data != null) StoryViewer(data, st.seat) { story = false }
}

@Composable
private fun RoundBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(pal.surf2).pressable(enabled, onClick), contentAlignment = Alignment.Center) { Icon(icon, label, tint = if (enabled) pal.text else pal.text3) }
}

@Composable
private fun WeekBody(st: ConnState, data: JsonObject, w: Int, todayI: Int, day: Int?, onDay: (Int) -> Unit, onStory: () -> Unit) {
    val p = pal
    val nav = LocalNav.current
    val days = data.a("days").objs()
    val mine = days.sumOf { it.a("msgs").longAt(0) }; val theirs = days.sumOf { it.a("msgs").longAt(1) }; val total = mine + theirs
    val calls = data.l("calls"); val callSecs = data.l("callSecs")
    val peak = max(1L, days.maxOfOrNull { max(it.a("msgs").longAt(0), it.a("msgs").longAt(1)) } ?: 1L)
    XCard {
        Text("$total", style = num(56f))
        Text(if (total == 1L) "message between you" else "messages between you", style = T.caption, color = p.text3)
        Spacer(Modifier.height(10.dp))
        Text(
            if (total > 0) "You wrote $mine, My love wrote $theirs." + (if (calls > 0) " And you talked for ${mins(callSecs)} min." else "") else if (w == 0) "A fresh week. The first message starts it." else "A quiet week.",
            style = T.body, color = p.text2,
        )
    }
    Spacer(Modifier.height(12.dp))
    XCard {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Key(mineOf(st), "You"); Key(theirsOf(st), "My love"); Key(p.good, "Call")
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().height(130.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            days.forEachIndexed { i, d ->
                val fut = i > todayI
                val m = d.a("msgs")
                Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(if (day == i) p.surf2 else Color.Transparent).pressable(enabled = !fut) { onDay(i) }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f).width(8.dp), contentAlignment = Alignment.BottomCenter) { Bar(m.longAt(0).toFloat() / peak, mineOf(st)) }
                    Spacer(Modifier.height(2.dp))
                    Box(Modifier.weight(1f).width(8.dp), contentAlignment = Alignment.TopCenter) { Bar(m.longAt(1).toFloat() / peak, theirsOf(st)) }
                    Box(Modifier.padding(vertical = 3.dp).size(5.dp).clip(CircleShape).background(if (d.l("calls") > 0) p.good else Color.Transparent))
                    Text(DAYN[i], style = T.small, color = if (i == todayI) p.accent else if (fut) p.text3.copy(alpha = 0.4f) else p.text3)
                    Text(Logic.fmt(data.l("start") + i * 86_400_000L + 12 * 3_600_000L, "d"), style = T.small, color = if (fut) p.text3.copy(alpha = 0.4f) else p.text2)
                }
            }
        }
    }
    val D = day?.let { days.getOrNull(it) }
    if (D != null && day != null) {
        Spacer(Modifier.height(12.dp))
        XCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Logic.fmt(data.l("start") + day * 86_400_000L + 12 * 3_600_000L, "EEEE d MMMM"), style = T.head, color = p.text, modifier = Modifier.weight(1f))
                if (D.l("love") > 0) { Icon(Icons.Rounded.Favorite, null, tint = p.accent, modifier = Modifier.size(14.dp)); Text(" ${D.l("love")}", style = T.caption, color = p.accent) }
            }
            val dm = D.a("msgs"); val n = dm.longAt(0) + dm.longAt(1)
            val moments = data.a("tl").objs().filter { it.i("day") == day }.map { it.s("title") } + data.a("plans").objs().filter { it.i("day") == day }.map { it.s("text") }
            val pics = data.a("photos").objs().count { it.i("day") == day }
            Spacer(Modifier.height(8.dp))
            if (n + D.l("calls") + pics + moments.size == 0L) Text(if (day == todayI) "Nothing shared yet today." else "A quiet day. Nothing shared.", style = T.body, color = p.text3)
            if (n > 0) Line(Icons.Rounded.ChatBubbleOutline, "$n messages", "You ${dm.longAt(0)}, My love ${dm.longAt(1)}. From ${Logic.hm(D.l("first"))} to ${Logic.hm(D.l("last"))}")
            if (D.l("calls") > 0) Line(Icons.Rounded.Call, "${D.l("calls")} call${if (D.l("calls") > 1) "s" else ""}", "${mins(D.l("callSecs"))} min together")
            moments.forEach { Line(Icons.Rounded.Favorite, it, null) }
            if (pics > 0) Line(Icons.Rounded.PhotoCamera, "$pics photo${if (pics > 1) "s" else ""}", "Open Pictures") { nav.openPage(Page.Pictures) }
        }
    }
    // the week in words — only what really happened
    val facts = mutableListOf<Pair<String, Pair<String, String>>>()
    if (total > 0) {
        val busy = days.indices.maxByOrNull { days[it].a("msgs").longAt(0) + days[it].a("msgs").longAt(1) } ?: 0
        facts += "Busiest day" to (DAYL[busy] to "${days[busy].a("msgs").longAt(0) + days[busy].a("msgs").longAt(1)} messages")
        val pk = data.i("peak")
        facts += "Your hour" to ("${pk.toString().padStart(2, '0')}:00" to "you talk most ${partOfDay(pk)}")
        val lateKey = { t: Long -> val c = Calendar.getInstance().apply { timeInMillis = t }; val h = c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60.0; if (h < 5) h + 24 else h }
        val withMsgs = days.indices.filter { days[it].l("first") > 0 }
        if (withMsgs.isNotEmpty()) {
            val early = withMsgs.minBy { lateKey(days[it].l("first")) }; val late = withMsgs.maxBy { lateKey(days[it].l("last")) }
            facts += "Earliest hello" to (Logic.hm(days[early].l("first")) to DAYL[early])
            if (days[late].l("last") != days[early].l("first")) facts += "Latest goodnight" to (Logic.hm(days[late].l("last")) to DAYL[late])
        }
    }
    if (calls > 0) facts += "On calls" to ("${mins(callSecs)} min" to "$calls call${if (calls == 1L) "" else "s"}")
    val love = days.sumOf { it.l("love") }
    if (love > 0) facts += "“I love you”" to ("$love time${if (love == 1L) "" else "s"}" to "typed this week")
    val emo = data.a("emoji").firstOrNull()?.asArr()
    if (emo != null) facts += "Emoji of the week" to (emo[0].jsonPrimitive.content to "used ${emo.longAt(1)} time${if (emo.longAt(1) == 1L) "" else "s"}")
    if (facts.isNotEmpty()) {
        SectionTitle("The week in words")
        XCard(pad = 6.dp) {
            facts.forEach { (k, v) ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(k, style = T.caption, color = p.text3, modifier = Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.End) { Text(v.first, style = T.head, color = p.text); Text(v.second, style = T.small, color = p.text3) }
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    val canStory = total > 0 || data.l("pics") > 0 || calls > 0
    Row(Modifier.fillMaxWidth().pressable(enabled = canStory, onClick = onStory).lit(28.dp).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(Both), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.PlayArrow, null, tint = p.accentInk) }
        Spacer(Modifier.width(12.dp))
        Column { Text("Play the week as a story", style = T.head, color = if (canStory) p.text else p.text3); Text("Your hour, your emoji and every “I love you”, in a few slides", style = T.caption, color = p.text3) }
    }
    if (data.l("pics") > 0) {
        Spacer(Modifier.height(10.dp))
        IndexRow(Icons.Rounded.PhotoLibrary, "${data.l("pics")} photo${if (data.l("pics") == 1L) "" else "s"} added this week", "") { nav.openPage(Page.Pictures) }
    }
}

@Composable private fun Key(c: Color, t: String) = Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(8.dp).clip(CircleShape).background(c)); Spacer(Modifier.width(5.dp)); Text(t, style = T.small, color = pal.text3) }
@Composable private fun Bar(f: Float, c: Color) { if (f > 0f) Box(Modifier.width(8.dp).fillMaxHeight(max(0.06f, minOf(1f, f))).clip(RoundedCornerShape(4.dp)).background(c)) }

@Composable
private fun Line(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String?, onClick: (() -> Unit)? = null) {
    val p = pal
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).then(if (onClick != null) Modifier.pressable(onClick = onClick) else Modifier), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = p.accent, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(12.dp))
        Column { Text(title, style = T.head, color = p.text); if (sub != null) Text(sub, style = T.caption, color = p.text3) }
    }
}

/** The week as a story: a few full-screen slides, tap left/right, hold to pause. */
@Composable
private fun StoryViewer(w: JsonObject, seat: Int, onClose: () -> Unit) {
    BackHandler { onClose() }
    val other = if (seat == 0) 1 else 0
    val stats = w.a("st").objs()
    val a = stats.getOrNull(seat); val b = stats.getOrNull(other)
    val am = a.l("msgs"); val bm = b.l("msgs"); val tot = am + bm
    val slides = remember(w) {
        val s = mutableListOf<SlideData>()
        s += SlideData(0xFF3B1E2B, "${Logic.fmt(w.l("from"), "d MMM")} – ${Logic.fmt(w.l("to"), "d MMM")}", "Our Week,\nWrapped", "Seven days of you two. Tap to see it.")
        s += SlideData(0xFF2B1E3B, "Messages", "$tot", "things you said to each other this week\n\nYou $am · My love $bm\n" + when { am == bm -> "Perfectly even. Of course."; am > bm -> "You’re the chatty one (${(am * 100 / max(1, tot))}%)."; else -> "My love carried the conversation (${(bm * 100 / max(1, tot))}%)." })
        if (tot > 0) { val h = w.i("peak"); s += SlideData(0xFF1E2B3B, "Your hour", "${h.toString().padStart(2, '0')}:00", "is when you talk the most — ${partOfDay(h).removePrefix("in the ")}.") }
        w.a("emoji").firstOrNull()?.asArr()?.let { e -> s += SlideData(0xFF3B2B1E, "Emoji of the week", e[0].jsonPrimitive.content, "used ${e.longAt(1)} time${if (e.longAt(1) == 1L) "" else "s"}") }
        val love = a.l("love") + b.l("love")
        s += SlideData(0xFF3B1E24, "Love, counted", "$love", "times “I love you” was typed\nYou ${a.l("love")} · My love ${b.l("love")}\nThumb kisses (all time): ${w.o("thumbs").l("n")}")
        if (w.l("calls") > 0) s += SlideData(0xFF1E3B2E, "Calls", "${mins(w.l("callSecs"))} min", "on ${w.l("calls")} call${if (w.l("calls") == 1L) "" else "s"} — ${if (w.l("callSecs") > 3600) "that’s a whole film’s worth of just you two." else "every minute counted."}")
        val longest = b.s("longest")
        if (longest.isNotEmpty()) s += SlideData(0xFF2E1E3B, "The longest thing My love wrote you", "“" + (if (longest.length > 260) longest.take(257) + "…" else longest) + "”", "${b.l("words")} words from My love this week.", quote = true)
        s += SlideData(0xFF3B1E2B, "", "Same time\nnext week", "Screenshot this and send it to My love.")
        s.toList()
    }
    var i by remember { mutableIntStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    LaunchedEffect(i, paused) { if (!paused) { delay(6500); if (i < slides.size - 1) i++ } }
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(slides[i].bg), Night0)))
        .pointerInput(slides.size) { detectTapGestures(onPress = { paused = true; tryAwaitRelease(); paused = false }, onTap = { o -> if (o.x < size.width / 3) i = max(0, i - 1) else if (i == slides.size - 1) onClose() else i++ }) }) {
        AnimatedContent(i, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "story") { k -> Box(Modifier.fillMaxSize()) { val d = slides[k]; Slide(d.kicker, d.big, d.sub, d.quote) } }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            slides.indices.forEach { k -> Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(if (k <= i) Color.White else Color(0x44FFFFFF))) }
        }
        Box(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 18.dp, end = 8.dp).size(44.dp).clip(CircleShape).pressable(onClick = onClose), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
    }
}

private data class SlideData(val bg: Long, val kicker: String, val big: String, val sub: String, val quote: Boolean = false)

@Composable
private fun Slide(kicker: String, big: String, sub: String, quote: Boolean = false) {
    Column(Modifier.fillMaxSize().navigationBarsPadding().padding(32.dp), verticalArrangement = Arrangement.Center) {
        if (kicker.isNotEmpty()) Text(kicker, style = TD.small, color = Color(0xB3FFFFFF))
        Spacer(Modifier.height(12.dp))
        Text(big, style = if (quote) capD(22f, line = 29f) else capD(42f), color = Color.White)
        Spacer(Modifier.height(14.dp))
        Text(sub, style = TD.body, color = Color(0xCCFFFFFF))
    }
}

