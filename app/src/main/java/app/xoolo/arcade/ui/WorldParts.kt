package app.xoolo.arcade.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xoolo.arcade.core.ConnState
import app.xoolo.arcade.core.Logic
import app.xoolo.arcade.core.a
import app.xoolo.arcade.core.d
import app.xoolo.arcade.core.i
import app.xoolo.arcade.core.l
import app.xoolo.arcade.core.o
import app.xoolo.arcade.core.objs
import app.xoolo.arcade.core.s
import app.xoolo.arcade.core.strAt
import app.xoolo.arcade.core.userText
import app.xoolo.arcade.data.Content
import app.xoolo.arcade.data.Images
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import java.util.Calendar
import java.util.TimeZone

/** Your time on your photo's side, theirs on theirs. Tap yours to set today's mood. */
@Composable
fun Clocks(st: ConnState, onMood: () -> Unit) {
    val p = pal
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }
    val H = st.home
    fun tz(s: Int) = H.a("tz").strAt(s)?.takeIf { it.isNotEmpty() } ?: if (s == st.seat) TimeZone.getDefault().id else ""
    fun clock(z: String) = if (z.isEmpty()) "—" else Logic.fmt(now, "HH:mm", TimeZone.getTimeZone(z))
    val today = Logic.somDay(now)
    fun mood(s: Int) = H.a("mood").objs().firstOrNull { it.i("seat") == s && it.s("day") == today }?.s("e")
    val online = st.pres.online[st.other]
    val meLeft = st.myRole != "xoolo"
    Column {
        Text("Moods", style = T.head)
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (him in listOf(true, false)) { val seat = if (him == !(!meLeft)) st.seat else st.other; val me = seat == st.seat; val e = mood(seat)
                Row(Modifier.weight(1f).then(if (me) Modifier.pressable(onClick = onMood) else Modifier), verticalAlignment = Alignment.CenterVertically) {
                    Orb(him, 36.dp, on = me || online)
                    Column(Modifier.padding(start = 11.dp)) {
                        Text(if (e != null) e else if (me) "Add your mood" else "No mood yet", style = if (e != null) T.head.copy(fontSize = 21.sp, lineHeight = 25.sp) else T.caption, color = if (e != null) Ivory else Ink2)
                        Text((if (me) "You" else "My love") + ", " + clock(tz(seat)), style = T.small, color = Ink3)
                    }
                }
            }
        }
    }
}

@Composable
fun MoonLine() {
    val p = pal
    val m = remember { Logic.moon() }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surf2).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        MoonArt(m.f, Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text("Same moon tonight, ${m.name.lowercase()}", style = T.caption, color = p.text2, modifier = Modifier.weight(1f))
        Text("${(m.lit * 100).toInt()}%", style = T.small, color = p.text3)
    }
}

/** The moon drawn with its real lit side. */
@Composable
fun MoonArt(f: Double, modifier: Modifier) {
    val p = pal
    androidx.compose.foundation.Canvas(modifier) {
        val r = size.minDimension / 2
        drawCircle(p.surf3, r)
        val k = kotlin.math.cos(2 * Math.PI * f).toFloat() // 1 new … -1 full
        val waxing = f < 0.5
        val path = androidx.compose.ui.graphics.Path()
        val cx = center.x; val cy = center.y
        val steps = 40
        // lit limb: right half when waxing, left half when waning
        for (i in 0..steps) { val t = Math.PI * i / steps - Math.PI / 2; val x = cx + (if (waxing) 1 else -1) * r * kotlin.math.cos(t).toFloat(); val y = cy + r * kotlin.math.sin(t).toFloat(); if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
        // terminator back up
        for (i in steps downTo 0) { val t = Math.PI * i / steps - Math.PI / 2; val x = cx + (if (waxing) -1 else 1) * k * r * kotlin.math.cos(t).toFloat(); val y = cy + r * kotlin.math.sin(t).toFloat(); path.lineTo(x, y) }
        path.close()
        drawPath(path, p.text)
    }
}

@Composable
fun DailyQuestionCard(st: ConnState, onOpen: () -> Unit) {
    val p = pal
    val ctx = LocalContext.current
    val qs = remember { Content.dailyQuestions(ctx) }
    val day = Logic.utcDay(System.currentTimeMillis())
    val e = st.home.o("cp").a("dq").objs().firstOrNull { it.s("day") == day }
    val q = qs.getOrNull(e?.i("q") ?: Logic.dqIndex(day, qs.size)) ?: ""
    val ans = e?.a("a")
    val mine = ans?.strAt(st.seat); val theirs = ans?.strAt(st.other)
    val both = mine != null && theirs != null; val hot = theirs != null && mine == null
    val status = when { both -> "You both answered"; mine != null -> "Waiting for My love"; hot -> "My love answered"; else -> "" }
    val cta = when { both -> "See both answers"; mine != null -> "See your answer"; hot -> "Answer to see theirs"; else -> "Answer" }
    XCard(Modifier.fillMaxWidth().pressable(onClick = onOpen), pad = 22.dp, radius = 30.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Today’s question", style = T.caption, color = Ink2, modifier = Modifier.weight(1f))
            if (hot) { Box(Modifier.size(7.dp).clip(CircleShape).background(p.accent)); Spacer(Modifier.width(6.dp)) }
            if (status.isNotEmpty()) Text(status, style = T.small, color = if (hot) p.accent else p.text3)
        }
        Spacer(Modifier.height(8.dp))
        Text(q, style = cap(23f, p.text, 28f))
        Spacer(Modifier.height(18.dp))
        Cta(cta, height = 40.dp, onClick = onOpen)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyQuestionSheet(st: ConnState, onClose: () -> Unit) {
    val p = pal
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val qs = remember { Content.dailyQuestions(ctx) }
    val day = Logic.utcDay(System.currentTimeMillis())
    val e = st.home.o("cp").a("dq").objs().firstOrNull { it.s("day") == day }
    val q = qs.getOrNull(e?.i("q") ?: Logic.dqIndex(day, qs.size)) ?: ""
    val mine = e?.a("a")?.strAt(st.seat); val theirs = e?.a("a")?.strAt(st.other)
    var edit by remember { mutableStateOf(mine == null) }
    var text by remember { mutableStateOf(mine ?: "") }
    var busy by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = p.surf) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().imePadding().padding(bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Today’s question", style = T.caption, color = p.text3, modifier = Modifier.weight(1f))
                Text(if (history) "Today" else "Past answers ›", style = T.caption, color = p.accent, modifier = Modifier.pressable { history = !history }.padding(6.dp))
            }
            if (history) { DqHistory(st, qs); return@Column }
            Spacer(Modifier.height(8.dp))
            Text(q, style = T.title, color = p.text)
            Spacer(Modifier.height(16.dp))
            if (edit) {
                OutlinedTextField(text, { text = it.take(600) }, Modifier.fillMaxWidth(), placeholder = { Text(if (theirs != null) "They answered — answer to see it 👀" else "Your answer…") }, minLines = 2, colors = fieldColors())
                Spacer(Modifier.height(12.dp))
                XButton(if (busy) "Sending…" else "Send", Modifier.fillMaxWidth(), primary = true, enabled = text.isNotBlank() && !busy) {
                    busy = true
                    scope.launch {
                        try { nav.conn.homeAct("t" to "c_dq", "text" to text.trim()); edit = false } catch (ex: Exception) { nav.toast(ex.userText()) }
                        busy = false
                    }
                }
            } else {
                Answer("You", mine ?: "") { text = mine ?: ""; edit = true }
                Spacer(Modifier.height(10.dp))
                Answer("My love", if (theirs == null || theirs == "🔒") "Hasn’t answered yet…" else theirs, dim = theirs == null)
            }
        }
    }
}

@Composable
private fun Answer(who: String, text: String, dim: Boolean = false, onTap: (() -> Unit)? = null) {
    val p = pal
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(p.surf2).then(if (onTap != null) Modifier.pressable(onClick = onTap) else Modifier).padding(14.dp)) {
        Text(who, style = T.small, color = p.text3)
        Spacer(Modifier.height(4.dp))
        Text(text, style = T.body, color = if (dim) p.text3 else p.text)
    }
}

@Composable
private fun DqHistory(st: ConnState, qs: List<String>) {
    val p = pal
    val list = st.home.o("cp").a("dq").objs().reversed()
    Column(Modifier.fillMaxWidth().height(480.dp).verticalScroll(rememberScrollState())) {
        if (list.isEmpty()) Text("Answer today’s question — then both answers show up here.", style = T.body, color = p.text2, modifier = Modifier.padding(vertical = 20.dp))
        for (e in list) {
            Spacer(Modifier.height(14.dp))
            Text(e.s("day"), style = T.small, color = p.text3)
            Text(qs.getOrNull(e.i("q")) ?: "", style = T.head, color = p.text)
            Spacer(Modifier.height(6.dp))
            val a = e.a("a")
            Answer("You", a.strAt(st.seat) ?: "—")
            Spacer(Modifier.height(6.dp))
            val t = a.strAt(st.other)
            Answer("My love", if (t == "🔒") "Answer this one to see theirs 🔒" else t ?: "—", dim = t == null || t == "🔒")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoodSheet(st: ConnState, onClose: () -> Unit) {
    val p = pal
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val today = Logic.somDay(System.currentTimeMillis())
    val cur = st.home.a("mood").objs().firstOrNull { it.i("seat") == st.seat && it.s("day") == today }
    var note by remember { mutableStateOf(cur?.s("note") ?: "") }
    ModalBottomSheet(onDismissRequest = onClose, containerColor = p.surf) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().imePadding().padding(bottom = 16.dp)) {
            Text("How do you feel today?", style = T.title, color = p.text)
            Spacer(Modifier.height(14.dp))
            Content.MOODS.chunked(5).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    row.forEach { m ->
                        Box(Modifier.size(54.dp).clip(CircleShape).background(if (cur?.s("e") == m) p.accent.copy(alpha = 0.25f) else p.surf2).pressable {
                            scope.launch { try { nav.conn.homeAct("t" to "mood", "e" to m, "note" to note.trim()); onClose() } catch (e: Exception) { nav.toast(e.userText()) } }
                        }, contentAlignment = Alignment.Center) { Text(m, fontSize = 26.sp) }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            OutlinedTextField(note, { note = it.take(140) }, Modifier.fillMaxWidth(), placeholder = { Text("A few words (optional)") }, singleLine = true, colors = fieldColors())
        }
    }
}

@Composable
fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Color(0x99FFC35A), unfocusedBorderColor = pal.line2, focusedTextColor = pal.text, unfocusedTextColor = pal.text,
    cursorColor = pal.accent, focusedPlaceholderColor = pal.text3, unfocusedPlaceholderColor = pal.text3, focusedContainerColor = pal.surf2, unfocusedContainerColor = pal.surf2,
)

@Composable
fun IndexRow(icon: ImageVector, title: String, meta: String, onClick: () -> Unit) {
    val p = pal
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).pressable(onClick = onClick).padding(horizontal = 12.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(p.grad), contentAlignment = Alignment.Center) { Icon(icon, null, tint = p.accentInk, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(12.dp))
        Text(title, style = T.head, color = p.text, modifier = Modifier.weight(1f))
        Text(meta, style = T.caption, color = p.text3)
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = p.text3, modifier = Modifier.size(18.dp))
    }
}

@Composable
fun Recently(st: ConnState) {
    val p = pal
    val nav = LocalNav.current
    val acts = st.home.a("photos").objs().filter { it.s("by") == st.partnerRole && it.s("src") != "seed" }.sortedByDescending { it.l("at") }.take(3)
    SectionTitle("Recently") { if (acts.isNotEmpty()) Text("See all", style = T.caption, color = p.accent, modifier = Modifier.pressable { nav.openPage(Page.Pictures) }.padding(4.dp)) }
    if (acts.isEmpty()) Text("When either of you adds a photo, it shows up here.", style = T.body, color = p.text3)
    else XCard(pad = 4.dp) {
        for (a in acts) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).pressable { nav.openPage(Page.Pictures) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                PrivateImage(nav.conn.photoUrl(a.s("pid")), Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
                Spacer(Modifier.width(12.dp))
                val cap = a.s("cap")
                Text(if (a.s("day").isNotEmpty()) "My love added today’s photo" else "My love added a photo" + (if (cap.isNotEmpty()) ": $cap" else ""), style = T.body, color = p.text, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(Logic.ago(a.l("at")), style = T.small, color = p.text3)
            }
        }
    }
}

