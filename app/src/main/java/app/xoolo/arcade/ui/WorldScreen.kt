package app.xoolo.arcade.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.xoolo.arcade.R
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.xoolo.arcade.core.ConnState
import app.xoolo.arcade.core.Logic
import app.xoolo.arcade.core.a
import app.xoolo.arcade.core.l
import app.xoolo.arcade.core.objs
import app.xoolo.arcade.core.s

/** Our World: today's question, the two of you right now (clocks, moods, the moon), Pictures and Our Week. */
@Composable
fun WorldScreen(st: ConnState) {
    val nav = LocalNav.current
    var dqOpen by remember { mutableStateOf(false) }
    var moodOpen by remember { mutableStateOf(false) }
    val pics = st.home.a("photos").objs()
    val last = pics.filter { it.s("src") != "seed" }.maxOfOrNull { it.l("at") } ?: 0L
    val scroll = rememberScrollState()
    LightScroll(scroll)
    val week = remember { mutableStateOf<kotlinx.serialization.json.JsonObject?>(null) }
    LaunchedEffect(Unit) { runCatching { week.value = nav.conn.post("wrapped", "tzo" to -java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000, "w" to 0) } }
    Column(Modifier.fillMaxSize().softEnds(bottom = 30.dp, clear = 0.dp).verticalScroll(scroll).statusBarsPadding().padding(top = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Our World", style = cap(29f), modifier = Modifier.weight(1f)); Ic(R.drawable.i_x, "Close", bg = Color(0x1AFFF0E8)) { nav.back() }
        }
        Spacer(Modifier.height(50.dp).fillMaxWidth().lightPlace("top", scroll)) // the thread of light crosses here
        Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            DailyQuestionCard(st) { dqOpen = true }
            MoonCard()
            XCard(Modifier.fillMaxWidth(), pad = 20.dp, radius = 30.dp) { Clocks(st) { moodOpen = true } }
            // the two newest pictures: his on the left, hers on the right
            val him = pics.lastOrNull { it.s("by") == "her-man" }; val her = pics.lastOrNull { it.s("by") != "her-man" }
            Box(Modifier.fillMaxWidth().height(if (him == null && her == null) 84.dp else 252.dp).pressable { nav.openPage(Page.Pictures) }.lit(30.dp)) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(3.dp)) { for (ph in listOfNotNull(him, her)) PrivateImage(nav.conn.photoUrl(ph.s("pid")), Modifier.weight(1f).fillMaxHeight()) }
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000)))).padding(start = 22.dp, end = 22.dp, top = 30.dp, bottom = 18.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) { Text("Pictures", style = TD.head, modifier = Modifier.weight(1f)); Text("${pics.size} photo${if (pics.size == 1) "" else "s"}${if (last > 0) ", last on ${Logic.fmt(last, "d MMM")}" else ""}", style = TD.small, color = Ink20) }
                }
            }
            WeekCard(st, week.value) { nav.openPage(Page.Week) }
        }
        Column(Modifier.padding(horizontal = 18.dp)) { Recently(st) }
        Spacer(Modifier.navigationBarsPadding().height(34.dp))
    }
    if (dqOpen) DailyQuestionSheet(st) { dqOpen = false }
    if (moodOpen) MoodSheet(st) { moodOpen = false }
}

/** The moon as it really is tonight: the dark side is worked out from the day of its month. */
@Composable
private fun MoonCard() {
    val m = remember { Logic.moon() }
    val moon = androidx.compose.ui.graphics.ImageBitmap.imageResource(R.drawable.x_moon)
    val dark = remember { // how the night lies on it, one small picture stretched over the moon
        val n = 150; val r = n * 0.485; val a = kotlin.math.sin(2 * Math.PI * m.f); val b = -kotlin.math.cos(2 * Math.PI * m.f); val px = IntArray(n * n)
        for (i in 0 until n * n) { val x = (i % n + 0.5 - n / 2) / r; val y = (i / n + 0.5 - n / 2) / r; val z = kotlin.math.sqrt(maxOf(0.0, 1 - x * x - y * y))
            val lit = ((x * a + z * b) * 1.7 + 0.06 + 0.8 * Math.pow(m.lit, 6.0)).coerceIn(0.0, 1.0); px[i] = (((1 - lit) * 244).toInt() shl 24) or 0x0A050E }
        android.graphics.Bitmap.createBitmap(px, n, n, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    Box(Modifier.fillMaxWidth().height(214.dp).lit(30.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val d = 232.dp.toPx(); val x = size.width - d * 0.80f; val y = (size.height - d) / 2; val o = IntOffset(x.toInt(), y.toInt()); val s = IntSize(d.toInt(), d.toInt()); val c = Offset(x + d / 2, y + d / 2)
            drawCircle(Brush.radialGradient(listOf(Color(0x40FFD6C4), Color.Transparent), c, d * 0.85f), d * 0.85f, c)
            clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, d * 0.487f)) }) {
                drawImage(moon, dstOffset = o, dstSize = s, filterQuality = FilterQuality.Medium)
                drawImage(dark, dstOffset = o, dstSize = s, filterQuality = FilterQuality.Medium)
            }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(22.dp)) { Text("Same\nmoon\ntonight", style = cap(29f)); Text("${m.name}, ${(m.lit * 100).toInt()}% lit", style = T.caption, color = Ink2, modifier = Modifier.padding(top = 7.dp)) }
    }
}

/** Our Week in one look: what you two wrote, day by day. His bars are gold, hers rose. */
@Composable
private fun WeekCard(st: ConnState, w: kotlinx.serialization.json.JsonObject?, onOpen: () -> Unit) {
    val days = w.a("days").objs(); val himSeat = if (st.myRole == "her-man") st.seat else st.other
    fun n(i: Int, seat: Int) = days.getOrNull(i).a("msgs").getOrNull(seat)?.toString()?.toLongOrNull() ?: 0L
    val total = days.indices.sumOf { n(it, 0) + n(it, 1) }; val peak = maxOf(1L, days.indices.maxOfOrNull { maxOf(n(it, 0), n(it, 1)) } ?: 1L)
    Column(Modifier.fillMaxWidth().pressable(onClick = onOpen).lit(30.dp).padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) { Text("Our Week", style = T.caption, color = Ink2); Text(if (w == null) "…" else "%,d".format(java.util.Locale.UK, total), style = num(40f)) }
            Text("messages", style = T.small, color = Ink3, modifier = Modifier.padding(bottom = 7.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp).height(110.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            for (i in 0..6) Column(Modifier.width(34.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
                    for (him in listOf(true, false)) { val v = n(i, if (him) himSeat else 1 - himSeat).toFloat() / peak
                        Box(Modifier.width(9.dp).fillMaxHeight(maxOf(0.05f, v)).clip(RoundedCornerShape(5.dp)).background(if (him) Brush.verticalGradient(listOf(Color(0xFFFFD98F), Color(0xFFF39A26))) else Brush.verticalGradient(listOf(Color(0xFFFF9DBE), Color(0xFFEF3F7D))), alpha = if (v > 0f) 1f else 0.25f)) }
                }
                Text("MTWTFSS"[i].toString(), style = T.small, color = Ink3, modifier = Modifier.padding(top = 5.dp))
            }
        }
    }
}
