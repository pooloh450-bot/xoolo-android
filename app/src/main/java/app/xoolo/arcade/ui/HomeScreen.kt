package app.xoolo.arcade.ui

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.animation.togetherWith
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import app.xoolo.arcade.core.l

import androidx.compose.material.icons.rounded.PhotoCamera

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.xoolo.arcade.core.ApiError
import app.xoolo.arcade.core.ConnState
import app.xoolo.arcade.core.ConnStatus
import app.xoolo.arcade.core.Logic
import app.xoolo.arcade.core.Uploads
import app.xoolo.arcade.core.a
import app.xoolo.arcade.core.objs
import app.xoolo.arcade.core.s
import app.xoolo.arcade.core.userText
import app.xoolo.arcade.data.Images
import kotlinx.coroutines.launch
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.xoolo.arcade.core.strAt
import kotlinx.coroutines.delay
import java.util.TimeZone
import kotlinx.serialization.json.JsonObject
import java.util.Calendar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.rounded.PhotoLibrary
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import coil.size.Scale
import kotlin.math.abs
import kotlin.math.max


/**
 * Home: today's two photos and the string of light between them. Pull the string to see more of one, tap a photo to open it, swipe for
 * earlier days. The photos are drawn by the light itself (Light.kt), so they can glow, develop and swing; your fingers are read here.
 */
@Composable
fun HomeScreen(st: ConnState) = XTheme(HomePal) { HomeBody(st) }

@Composable
private fun HomeBody(st: ConnState) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val photos = st.home.a("photos").objs()
    val today = Logic.localDay(System.currentTimeMillis())
    // days that have photos, newest first; today is always first
    val days = remember(photos, today) {
        val m = LinkedHashMap<String, Pair<JsonObject?, JsonObject?>>()
        for (ph in photos) { val d = ph.s("day"); if (d.isEmpty()) continue; val cur = m[d] ?: (null to null); m[d] = if (ph.s("by") == "her-man") ph to cur.second else cur.first to ph }
        val list = m.entries.sortedByDescending { it.key }.map { it.key to it.value }
        if (list.firstOrNull()?.first == today) list else listOf(today to (null to null)) + list
    }
    var busy by remember { mutableStateOf(false) }
    var full by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf(false) }
    fun add(uri: android.net.Uri) {
        scope.launch {
            busy = true
            try {
                val s = Images.forGallery(ctx, uri); Uploads(nav.conn).addPicture(s.bytes, s.w, s.h, day = today)
                Lights.arrives(if (st.myRole == "her-man") 0 else 1)
                nav.toast("Your photo is on both phones")
            } catch (e: Exception) { nav.toast(if (e is ApiError) e.userText() else e.message ?: "Couldn’t add that photo") }
            busy = false
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) add(uri) }
    val shot = remember { java.io.File(ctx.cacheDir, "camera/today.jpg") }
    fun shotUri(): android.net.Uri { shot.parentFile?.mkdirs(); return androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", shot) }
    val take = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) add(shotUri()) }
    fun openCamera() { try { take.launch(shotUri()) } catch (e: Exception) { nav.toast("This phone couldn’t open the camera") } }
    val camAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) openCamera() else nav.toast("Allow the camera to take a photo") }

    var idx by remember { mutableStateOf(0) }
    if (idx >= days.size) idx = 0
    val (shownDay, pair) = days[idx]
    val isToday = shownDay == today
    val himSeat = if (st.myRole == "her-man") st.seat else st.other
    val meLeft = himSeat == st.seat
    val memory = rememberMemory(photos)
    var turned by remember { mutableStateOf(0) }
    fun toDay(to: Int) {
        if (to < 0 || to >= days.size) { Lights.centre(); return }
        idx = to; turned++; Lights.centre()
    }
    // the photos stand in the light itself: it holds them, develops them and lets the string between them swing
    val lu = pair.first?.let { nav.conn.photoUrl(it.s("pid")) }; val ru = pair.second?.let { nav.conn.photoUrl(it.s("pid")) }
    LaunchedEffect(lu) { Lights.photo(0, lu) }
    LaunchedEffect(ru) { Lights.photo(1, ru) }
    // your love's photo comes while you look
    val hersUrl = if (meLeft) ru else lu
    val firstHers = remember { arrayOf(hersUrl, shownDay) }
    LaunchedEffect(hersUrl, shownDay) { if (isToday && hersUrl != null && hersUrl != firstHers[0] && firstHers[1] == shownDay) { delay(500); Lights.arrives(if (meLeft) 1 else 0) }; firstHers[0] = hersUrl; firstHers[1] = shownDay }
    val mePhoto = if (meLeft) pair.first else pair.second
    val goBy by rememberUpdatedState<(Int) -> Unit> { d -> toDay(idx + d) }
    val tapped by rememberUpdatedState<(Int) -> Unit> { side ->
        val ph = if (side == 0) pair.first else pair.second
        if (ph != null) full = nav.conn.photoUrl(ph.s("pid")) else if (isToday && st.room != null && (side == 0) == meLeft && !busy) ask = true
    }
    DisposableEffect(Unit) { Lights.onDay = { goBy(it) }; Lights.onTap = { tapped(it) }; onDispose { Lights.onDay = {}; Lights.onTap = {} } }
    val scroll = rememberScrollState()
    LightScroll(scroll)
    LaunchedEffect(Unit) { Lights.pill(true) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val H = maxHeight
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Column(Modifier.fillMaxWidth().height(H).statusBarsPadding().navigationBarsPadding().padding(top = 14.dp, bottom = 90.dp)) {
                Row(Modifier.floatIn(0).fillMaxWidth().padding(start = 20.dp, end = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.Top) {
                    val hi = if (isToday) Logic.greeting(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)).substringBefore(',') + ",\nmy love" else dayTitle(shownDay).let { if (it.first().isDigit()) it else it.replaceFirst(" ", "\n") }
                    androidx.compose.animation.AnimatedContent(hi, transitionSpec = { androidx.compose.animation.fadeIn(tween(220, 120)) togetherWith androidx.compose.animation.fadeOut(tween(140)) }, label = "hi", modifier = Modifier.weight(1f)) { t -> Text(t, style = cap(29f), maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    Ic(app.xoolo.arcade.R.drawable.i_grid, "Our World") { nav.openPage(Page.World) }
                    Ic(app.xoolo.arcade.R.drawable.i_set, "Settings") { nav.openPage(Page.Settings) }
                }
                if (st.status != ConnStatus.Live) Text(statusWord(st), style = T.small, color = Ink3, modifier = Modifier.padding(start = 20.dp, bottom = 4.dp))
                UpdateBanner(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp))
                // the two photos
                val dens = LocalDensity.current.density
                val at = remember { FloatArray(2) }
                Box(
                    Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp).lightPlace("slab", scroll).onGloballyPositioned { val o = it.positionInRoot(); at[0] = o.x / dens; at[1] = (o.y + scroll.value) / dens }
                        .semantics { contentDescription = "Your two photos, joined by a string of light. Pull it to see more of one, swipe for other days, tap a photo to open it." }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val d = awaitFirstDown(requireUnconsumed = false); if (d.isConsumed) return@awaitEachGesture
                                val near = abs(d.position.x / size.width - Lights.base.floatValue) * size.width / dens < 46f
                                Lights.down(at[0] + d.position.x / dens, at[1] + d.position.y / dens)
                                var side = near; if (near) d.consume()
                                while (true) {
                                    val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break
                                    if (!c.pressed) { Lights.release(); break }
                                    val m = c.position - d.position
                                    if (!side && c.isConsumed) { Lights.move(at[0] + d.position.x / dens + 12f, at[1] + d.position.y / dens); Lights.release(); break } // the page scrolls instead
                                    if (!side && abs(m.x) > 10 * dens && abs(m.x) > abs(m.y)) side = true
                                    if (side) c.consume()
                                    if (side || near) Lights.move(at[0] + c.position.x / dens, at[1] + c.position.y / dens)
                                }
                            }
                        },
                ) {
                    if (!Lights.works.value) Row(Modifier.fillMaxSize().clip(RoundedCornerShape(36.dp))) { // this phone can't draw the light: the photos stand here by themselves
                        for (l in listOf(true, false)) { val u = if (l) lu else ru
                            Box(Modifier.weight(1f).fillMaxHeight().background(if (l) Color(0xFF6B3A08) else Color(0xFF5A0F2C)).pressable { tapped(if (l) 0 else 1) }) { if (u != null) PrivateImage(u, Modifier.fillMaxSize()) } }
                    }
                    if (st.room != null) Row(Modifier.fillMaxSize()) {
                        for (l in listOf(true, false)) Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                            val ph = if (l) pair.first else pair.second; val i = if (l) 0 else 1
                            if (ph == null) Empty(mine = l == meLeft, today = isToday, busy = busy && l == meLeft)
                            else if (Lights.shown[i] == 1) Spinner(26.dp)
                            else if (Lights.shown[i] == 3) Text("Photo couldn’t load", style = T.small, color = Ivory)
                        }
                    }
                    // all our pictures
                    if (st.room != null && photos.isNotEmpty()) Box(Modifier.align(if (meLeft) Alignment.BottomEnd else Alignment.BottomStart).padding(14.dp).size(48.dp).pressable { nav.openPage(Page.Pictures) }.clip(CircleShape).background(Color(0x751C0C06)).border(1.2.dp, Color(0x6BFFE8C8), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(painterResource(app.xoolo.arcade.R.drawable.i_img), "All our pictures", tint = Color(0xFFFFF6EA), modifier = Modifier.size(22.dp))
                    }
                    // another photo for today
                    if (isToday && mePhoto != null) Box(Modifier.align(if (meLeft) Alignment.BottomStart else Alignment.BottomEnd).padding(14.dp).size(48.dp).pressable(enabled = !busy) { ask = true }.clip(CircleShape).background(Color(0x751C0C06)).border(1.2.dp, Color(0x6BFFE8C8), CircleShape), contentAlignment = Alignment.Center) {
                        if (busy) Spinner(22.dp) else Icon(painterResource(app.xoolo.arcade.R.drawable.i_cam), "Change today’s photo", tint = Color(0xFFFFF6EA), modifier = Modifier.size(22.dp))
                    }
                }
                TimesRow(st, himSeat, Modifier.lightPlace("clocks", scroll).floatIn(2).padding(start = 22.dp, end = 22.dp, top = 13.dp)) { nav.openPage(Page.World) }
                NowPill(st, Modifier.floatIn(3).padding(start = 12.dp, end = 12.dp, top = 14.dp), Modifier.lightPlace("now", scroll))
            }
            memory?.let { (ph, label) -> OnThisDay(ph, label, Modifier.padding(start = 12.dp, end = 12.dp, top = 2.dp)) { full = it }; Spacer(Modifier.navigationBarsPadding().height(98.dp)) }
        }
    }
    if (ask) PhotoFrom(onClose = { ask = false }, onCamera = {
        ask = false
        if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) openCamera() else camAsk.launch(android.Manifest.permission.CAMERA)
    }, onGallery = { ask = false; pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
    full?.let { FullPhoto(it) { full = null } }
}

/** What stands on an empty side: a clear place for your own photo, or a word that hers isn't there yet. */
@Composable
private fun Empty(mine: Boolean, today: Boolean, busy: Boolean) {
    Column(Modifier.padding(horizontal = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (mine && today) {
            Box(Modifier.size(74.dp).clip(CircleShape).background(Color(0x57280E00)).border(1.4.dp, Color(0xBFFFE0AA), CircleShape), contentAlignment = Alignment.Center) {
                if (busy) Spinner(30.dp) else Icon(painterResource(app.xoolo.arcade.R.drawable.i_cam), null, tint = Color(0xFFFFF4E4), modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text(if (busy) "Sending it" else "Add today’s photo", style = T.head.copy(fontSize = 18.sp, lineHeight = 21.sp), textAlign = TextAlign.Center, modifier = Modifier.width(110.dp))
        } else Text(if (!today) "No photo that day" else "My love’s photo comes here", style = T.head.copy(lineHeight = 20.sp), color = Color(0xCCFFF2EA), textAlign = TextAlign.Center, modifier = Modifier.width(120.dp))
    }
}

/** What is happening now, in one line: the song you both hear, your love who is here, or tonight's games. */
@Composable
private fun NowPill(st: ConnState, modifier: Modifier, glass: Modifier) {
    val nav = LocalNav.current
    val vid = st.watch.s("vid")
    if (vid.isNotEmpty() && !Logic.isYouTube(vid)) { Box(modifier.then(glass)) { MiniPlayer(st, Modifier.fillMaxWidth()) { nav.goTab(Tab.Music) } }; return }
    val mate = st.pres.online[st.other]; val news = unread(st)
    val waits = duelWaits(st)
    val (text, go) = when {
        news > 0 -> (if (news == 1) "A new message from my love" else "$news new messages from my love") to Tab.Chat
        mate -> "My love is here now" to Tab.Chat
        waits -> "Your turn in Beat My Love" to Tab.Games
        else -> "Tonight’s two games are ready" to Tab.Games
    }
    Row(modifier.then(glass).fillMaxWidth().height(56.dp).pressable { nav.goTab(go) }.then(if (Lights.works.value) Modifier else Modifier.lit(28.dp)).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Orb(st.myRole != "her-man", 40.dp, on = mate)
        Text(text, style = T.head.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
        Icon(painterResource(app.xoolo.arcade.R.drawable.i_go), null, tint = Color(0x8CFFF2EA), modifier = Modifier.padding(end = 8.dp).size(20.dp))
    }
}

/** Where today's photo comes from. */
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhotoFrom(onClose: () -> Unit, onCamera: () -> Unit, onGallery: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, containerColor = pal.surf) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Today’s photo", style = T.title, modifier = Modifier.padding(start = 6.dp, bottom = 4.dp))
            XButton("Take one now", Modifier.fillMaxWidth(), primary = true, icon = Icons.Rounded.PhotoCamera, onClick = onCamera)
            XButton("Choose from this phone", Modifier.fillMaxWidth(), icon = Icons.Rounded.PhotoLibrary, onClick = onGallery)
        }
    }
}

/** "One year ago today…" / "One month ago today…": a photo of yours from this same date, if there is one. */
@Composable
private fun rememberMemory(photos: List<JsonObject>): Pair<JsonObject, String>? = remember(photos) {
        val now = Calendar.getInstance()
        fun cal(t: Long) = Calendar.getInstance().apply { timeInMillis = t }
        val real = photos.filter { it.s("src") != "seed" && it.l("at") > 0 }
        // same date in an earlier year first, then the same day last month
        real.mapNotNull { ph -> val c = cal(ph.l("at"))
            if (c.get(Calendar.MONTH) == now.get(Calendar.MONTH) && c.get(Calendar.DAY_OF_MONTH) == now.get(Calendar.DAY_OF_MONTH) && c.get(Calendar.YEAR) < now.get(Calendar.YEAR))
                ph to (now.get(Calendar.YEAR) - c.get(Calendar.YEAR)).let { y -> if (y == 1) "One year ago today" else "$y years ago today" } else null
        }.maxByOrNull { it.first.l("at") }
            ?: real.firstOrNull { ph -> val c = cal(ph.l("at")); val m = cal(now.timeInMillis).apply { add(Calendar.MONTH, -1) }
                c.get(Calendar.YEAR) == m.get(Calendar.YEAR) && c.get(Calendar.MONTH) == m.get(Calendar.MONTH) && c.get(Calendar.DAY_OF_MONTH) == now.get(Calendar.DAY_OF_MONTH) }?.let { it to "One month ago today" }
}

@Composable
private fun OnThisDay(ph: JsonObject, label: String, modifier: Modifier, onOpen: (String) -> Unit) {
    val nav = LocalNav.current
    val url = nav.conn.photoUrl(ph.s("pid"))
    val shape = RoundedCornerShape(28.dp)
    Box(modifier.fillMaxWidth().height(220.dp).clip(shape).pressable { onOpen(url) }) {
        PrivateImage(url, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.75f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            Text("$label", style = T.head, color = Color.White)
            Text(Logic.fmt(ph.l("at"), "EEEE d MMMM yyyy"), style = T.caption, color = PinkSoft)
        }
    }
}

/** Your two times: his on his side in gold, hers on hers in rose. */
@Composable
private fun TimesRow(st: ConnState, himSeat: Int, modifier: Modifier, onOpen: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(10_000); now = System.currentTimeMillis() } }
    val zones = st.home.a("tz")
    fun clock(seat: Int): String {
        val z = zones.strAt(seat)?.takeIf { it.isNotEmpty() } ?: if (seat == st.seat) TimeZone.getDefault().id else return "–:–"
        return Logic.fmt(now, "HH:mm", TimeZone.getTimeZone(z))
    }
    Row(modifier.fillMaxWidth().pressable(onClick = onOpen), verticalAlignment = Alignment.Bottom) {
        for (seat in listOf(himSeat, 1 - himSeat)) {
            val left = seat == himSeat
            Column(Modifier.weight(1f), horizontalAlignment = if (left) Alignment.Start else Alignment.End) {
                Text(clock(seat), style = num(38f, if (left) androidx.compose.ui.graphics.lerp(Color(0xFF8D8068), Color(0xFFFFD795), LocalHim.current.value.coerceIn(0f, 1f) * 0.75f + 0.25f) else androidx.compose.ui.graphics.lerp(Color(0xFF8D6D78), Color(0xFFFF9FBD), LocalHer.current.value.coerceIn(0f, 1f) * 0.65f + 0.35f)))
                Text(if (seat == st.seat) "You" else "My love", style = T.caption.copy(fontSize = 13.5.sp), color = Ink2)
            }
        }
    }
}

private fun statusWord(st: ConnState) = when (st.status) {
    ConnStatus.Live -> ""
    ConnStatus.Connecting -> "connecting…"
    ConnStatus.Reconnecting -> "reconnecting…"
    else -> "offline"
}

private fun dayTitle(d: String): String {
    val t = runCatching { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.UK).parse(d)?.time }.getOrNull() ?: return d
    return Logic.dayLabel(t + 12 * 3_600_000L)
}

