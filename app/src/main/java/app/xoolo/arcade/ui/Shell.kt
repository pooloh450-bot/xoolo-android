package app.xoolo.arcade.ui

import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.DisposableEffect

import androidx.compose.material.icons.rounded.SkipPrevious

import androidx.compose.material.icons.rounded.SkipNext

import androidx.compose.ui.graphics.Color

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.ime
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.xoolo.arcade.Xoolo
import app.xoolo.arcade.core.ConnState
import app.xoolo.arcade.core.RoomConn
import app.xoolo.arcade.core.a
import app.xoolo.arcade.core.b
import app.xoolo.arcade.core.o
import app.xoolo.arcade.core.l
import app.xoolo.arcade.core.s
import app.xoolo.arcade.core.strAt
import app.xoolo.arcade.core.userText
import app.xoolo.arcade.music.MusicSync
import app.xoolo.arcade.push.Notifier
import app.xoolo.arcade.push.Push
import kotlinx.coroutines.launch
import java.util.TimeZone

enum class Tab { Home, Games, Chat, Music, Watch }
enum class Page { Pictures, Week, World, Settings }

/** What every screen needs: the room connection, a toast, and navigation. */
class Nav(val conn: RoomConn, val toast: (String) -> Unit, val openPage: (Page) -> Unit, val goTab: (Tab) -> Unit, val back: () -> Unit)
val LocalNav = staticCompositionLocalOf<Nav> { error("no nav") }

@Composable
fun Shell() {
    val conn = Xoolo.conn.collectAsState().value ?: return
    val st by conn.state.collectAsState()
    var tab by rememberSaveable { mutableStateOf(if (Xoolo.openRequest.value == "chat") Tab.Chat else Tab.Home) }
    val pages = remember { mutableStateListOf<Page>() }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val nav = remember(conn) {
        Nav(conn,
            toast = { m -> scope.launch { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(m) } },
            openPage = { pg -> pages.remove(pg); pages.add(pg) },
            goTab = { t -> pages.clear(); GameIntro.open.value = null; tab = t },
            back = { if (pages.isNotEmpty()) pages.removeAt(pages.size - 1) else if (tab != Tab.Home) tab = Tab.Home })
    }

    // a notification asked for a screen
    val req by Xoolo.openRequest.collectAsState()
    LaunchedEffect(req) { when (req) { "chat" -> { SnapCam.open.value = false; DuelTable.open.value = false; CinemaFull.on.value = false; nav.goTab(Tab.Chat) }; "music" -> nav.goTab(Tab.Music); "home" -> nav.goTab(Tab.Home); "games" -> nav.goTab(Tab.Games); "watch" -> nav.goTab(Tab.Watch) }; if (req != null) Xoolo.openRequest.value = null }

    // leaving a game for another page never asks: the table stays open behind and goes on
    BackHandler(enabled = pages.isNotEmpty() || tab != Tab.Home) { nav.back() }

    // Notifications: every new version asks again while they are off on this phone (see NotifyAsk)
    NotifyAsk(quiet = st.room.o("call") != null)
    // this phone's time zone for the clocks on Home (the website does the same)
    LaunchedEffect(st.room != null) {
        if (st.room == null) return@LaunchedEffect
        val tz = TimeZone.getDefault().id
        if (st.home.a("tz").strAt(st.seat) != tz && Regex("^[A-Za-z]+(?:/[A-Za-z0-9_+-]+){0,2}$").matches(tz)) runCatching { conn.homeAct("t" to "tz", "tz" to tz) }
    }
    // free private auto-update: look for a newer app now and every 30 minutes while open
    LaunchedEffect(Unit) { while (true) { runCatching { val A = app.xoolo.arcade.update.AutoUpdate; if (app.xoolo.arcade.update.Updater.check() && A.on) app.xoolo.arcade.update.Updater.quiet(ctx) }; kotlinx.coroutines.delay(30 * 60_000L) } }
    // his New Year surprise for her
    val busyNow by androidx.compose.runtime.rememberUpdatedState(st.room.o("call") != null || SnapCam.open.value)
    LaunchedEffect(st.room != null, st.myRole) {
        if (st.room == null) return@LaunchedEffect
        val N = app.xoolo.arcade.newyear.NewYear
        N.role(ctx, st.myRole)
        while (N.hers() && !N.seen) { val left = N.AT - N.clock(); if (left <= 0) N.openIfDue(ctx, busyNow); kotlinx.coroutines.delay(if (left > 0) left.coerceIn(200L, 30_000L) else 3000L) }
    }
    // Closing the app ends a YouTube song on this phone (and pauses it if your love isn't in the app), so it doesn't
    // come back by itself when you return. A quick trip out (picking a photo or a song file) doesn't count: 20 seconds grace.
    val life = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(life) {
        val P = Xoolo.prefs.p
        fun closeNow(key: String) { YtHost.closed.value = key; app.xoolo.arcade.music.MusicSync.stopBecauseClosed() }
        // the app was closed and Android ended it: keep that song closed
        P.getString("ytOff", null)?.split("|")?.takeIf { it.size == 2 }?.let { (k, t) -> if (System.currentTimeMillis() - (t.toLongOrNull() ?: 0) > 20_000) YtHost.closed.value = k }
        var job: kotlinx.coroutines.Job? = null
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> {
                    val w = conn.s.watch; val v = w.s("vid")
                    if (v.isNotEmpty() && app.xoolo.arcade.core.Logic.isYouTube(v) && w.b("playing")) {
                        val key = v + "#" + w.l("run")
                        P.edit().putString("ytOff", key + "|" + System.currentTimeMillis()).apply()
                        job = Xoolo.scope.launch { kotlinx.coroutines.delay(20_000); closeNow(key) }
                    }
                }
                androidx.lifecycle.Lifecycle.Event.ON_START -> {
                    job?.cancel(); job = null
                    P.edit().remove("ytOff").apply()
                    app.xoolo.arcade.update.Updater.back(ctx)
                }
                else -> {}
            }
        }
        life.lifecycle.addObserver(obs)
        onDispose { life.lifecycle.removeObserver(obs) }
    }
    // what the partner sees (the chat reports its own state)
    val musicOn = st.watch.s("vid").isNotEmpty() && st.watch.b("playing")
    val gameName = st.room.o("game")?.let { g -> app.xoolo.arcade.data.Content.game(ctx, g.s("id"))?.name } ?: ""
    val cin = st.room.o("cinema"); val cinTitle = cin.o("cur").s("title"); val cinPlaying = cin.b("playing")
    LaunchedEffect(tab, musicOn, st.watch.s("title"), gameName, cinTitle, cinPlaying) {
        when {
            tab == Tab.Chat -> {}
            tab == Tab.Games && gameName.isNotEmpty() -> conn.status("game", gameName)
            tab == Tab.Watch -> conn.status("watch", if (cinTitle.isEmpty()) "" else (if (cinPlaying) "playing" else "paused") + "·" + cinTitle)
            musicOn -> conn.status("music", st.watch.s("title").ifEmpty { "music" })
            else -> conn.status("lobby")
        }
    }
    // a game just started (you accepted, or your love accepted yours) → open Games, like the website
    val gameKey = st.room.o("game")?.let { it.s("id") + "#" + it.l("startedAt") } ?: ""
    val lastGame = remember { mutableStateOf<String?>(null) }
    LaunchedEffect(gameKey) { val prev = lastGame.value; lastGame.value = gameKey; if (prev != null && gameKey.isNotEmpty() && prev != gameKey) { GameIntro.open.value = null; nav.goTab(Tab.Games) } }
    LaunchedEffect(tab) { Xoolo.chatVisible = tab == Tab.Chat && pages.isEmpty(); if (tab == Tab.Chat) Notifier.clearChat(ctx) }

    // no click sounds anywhere in the app
    val root = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(root) { root.isSoundEffectsEnabled = false }

    // where the two lights are now
    val ytOn = app.xoolo.arcade.core.Logic.isYouTube(st.watch.s("vid"))
    val gameOn = st.room.o("game") != null || LudoTable.solo.value
    val covered = app.xoolo.arcade.music.AmHost.covered.value
    val keyboard = androidx.compose.foundation.layout.WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    val paged = pages.isNotEmpty() || DuelTable.open.value || GameIntro.open.value != null || st.room.o("call") != null
    val spot = when {
        pages.isNotEmpty() -> if (pages.last() == Page.World) "world" else "bare"
        tab == Tab.Home -> "home"
        tab == Tab.Games -> if (gameOn) "bare" else "games"
        tab == Tab.Chat -> "chat"
        tab == Tab.Music -> if (covered || ytOn && YtHost.closed.value.isNotEmpty()) "bare" else if (ytOn) "watch" else "music"
        else -> "watch"
    }
    LaunchedEffect(spot) { Lights.page(spot) }
    LaunchedEffect(tab) { Lights.tab(tab.ordinal) }
    val full = CinemaFull.on.value
    val dock = !keyboard && !paged && !full && FullViews.open.intValue == 0
    LaunchedEffect(dock) { Lights.dock(dock) }
    // Home is light: dark clock and battery icons while it is the page you see
    val bar = androidx.compose.ui.platform.LocalView.current
    val lightTop = !full && (pages.isNotEmpty() || tab == Tab.Home && !paged)
    LaunchedEffect(lightTop, tab, gameOn) {
        val w = (bar.context as? android.app.Activity)?.window ?: return@LaunchedEffect
        if (tab == Tab.Home) androidx.core.view.WindowCompat.getInsetsController(w, bar).isAppearanceLightStatusBars = false
        else if (tab != Tab.Chat) androidx.core.view.WindowCompat.getInsetsController(w, bar).isAppearanceLightStatusBars = false
    }
    val hush = remember { Any() }
    LaunchedEffect(full) { Lights.hold(hush, full) }
    // gold is always him, rose is always her, and the one who is away goes dark
    val iAmHim = st.myRole == "her-man"; val mate = st.pres.online[st.other]
    val met = remember { booleanArrayOf(false) }
    LaunchedEffect(iAmHim, mate) { Lights.here(iAmHim || mate, !iAmHim || mate, quiet = !met[0]); met[0] = true }
    val himK = androidx.compose.animation.core.animateFloatAsState(if (iAmHim || mate) 1f else 0f, tween(1500), label = "him")
    val herK = androidx.compose.animation.core.animateFloatAsState(if (!iAmHim || mate) 1f else 0f, tween(1500), label = "her")

    CompositionLocalProvider(LocalNav provides nav, LocalHim provides himK, LocalHer provides herK) {
        // every touch wakes the light (it only looks, it never takes the touch)
        Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Initial); Lights.wake() } } }) {
            val away by androidx.compose.animation.core.animateFloatAsState(if (paged) 0f else 1f, tween(200), label = "away")
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = away }) {
                Box(Modifier.fillMaxSize().clipToBounds()) {
                    // Ludo stays open behind the other pages, so a game never disappears
                    XTheme(HomePal) { LudoHost(st, visible = tab == Tab.Games) }
                    // light first, then the page
                    AnimatedContent(tab, transitionSpec = { fadeIn(tween(160, 50)) togetherWith fadeOut(tween(130)) }, label = "tab") { t ->
                        when (t) {
                            Tab.Home -> HomeScreen(st)
                            Tab.Games -> XTheme(HomePal) { GamesScreen(st) }
                            Tab.Chat -> ChatScreen(st)
                            Tab.Music -> XTheme(HomePal) { MusicScreen(st) }
                            Tab.Watch -> XTheme(HomePal) { WatchScreen(st) }
                        }
                    }
                    app.xoolo.arcade.music.AudiomackPlayer(st, conn)
                }
            }
            // while you type the keyboard has the whole width: no bar in between
            Dock(dock, tab, unread(st), st.room.o("game")?.o("outcome") == null && st.room.o("game") != null || duelWaits(st), cinPlaying && mate, Modifier.align(Alignment.BottomCenter), plain = tab == Tab.Home || tab == Tab.Games || tab == Tab.Chat && !ChatLooks.plain(ctx)) { t -> nav.goTab(t) }
            GameIntro.open.value?.let { id -> XTheme(HomePal) { NeonPage { GameIntroPage(st, id) } } }
            // tonight's game, over everything
            if (DuelTable.open.value) XTheme(HomePal) { DuelScreen(st) }
            // full pages over the tabs (quiet look)
            for (pg in pages) {
                key(pg) {
                    XTheme(HomePal) {
                        NeonPage {
                            Box(Modifier.fillMaxSize().background(Night))
                            when (pg) {
                                Page.Pictures -> PicturesScreen(st)
                                Page.Week -> WeekScreen(st)
                                Page.World -> WorldScreen(st)
                                Page.Settings -> SettingsScreen(st)
                            }
                        }
                    }
                }
            }
            // a YouTube song keeps playing on every screen (a small video floats when you're not on Music)
            PersistentYouTube(st, conn, onMusic = tab == Tab.Music && pages.isEmpty(), hidden = (tab == Tab.Watch && cinPlaying) || SnapCam.open.value, spot = if (pages.isEmpty() && (tab == Tab.Chat || tab == Tab.Music)) "top" else if (pages.isEmpty() && tab == Tab.Games && LudoTable.open.value) "ludo" else "bottom") { pages.clear(); nav.goTab(Tab.Music) }
            // the snap camera, over everything
            if (SnapCam.open.value) SnapCamera { SnapCam.open.value = false }
            GameInviteDialog(st) { nav.goTab(Tab.Games) }
            CinemaInviteDialog(st) { CinemaSeat.joined.value = true; nav.goTab(Tab.Watch) }
            CallOverlay(st)
            SnackbarHost(snack, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp)) { d ->
                Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) { Text(d.visuals.message, style = T.head.copy(fontSize = 14.5.sp, lineHeight = 19.sp), color = Ivory, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.clip(RoundedCornerShape(24.dp)).background(Garnet).lit(24.dp).padding(horizontal = 22.dp, vertical = 13.dp)) }
            }
        }
    }
}

/** Unread messages from the partner (newer than what I've seen). */
fun unread(st: ConnState): Int {
    val mine = maxOf(st.lastRead, st.pres.read[st.seat].id)
    return st.chat.count { it.seat == st.other && !it.isEvent && it.kind != "system" && it.id > mine && !it.deleted }
}

/** The bar at the bottom: glass that the light looks through, with a pool of both lights under the page you are on. */
@Composable
private fun Dock(on: Boolean, tab: Tab, unread: Int, gameLive: Boolean, watchLive: Boolean, modifier: Modifier, plain: Boolean, onTab: (Tab) -> Unit) {
    val items = listOf(
        Tab.Home to (app.xoolo.arcade.R.drawable.i_home to app.xoolo.arcade.R.drawable.i_home_on), Tab.Games to (app.xoolo.arcade.R.drawable.i_games to app.xoolo.arcade.R.drawable.i_games_on),
        Tab.Chat to (app.xoolo.arcade.R.drawable.i_chat to app.xoolo.arcade.R.drawable.i_chat_on), Tab.Music to (app.xoolo.arcade.R.drawable.i_music to app.xoolo.arcade.R.drawable.i_music_on),
        Tab.Watch to (app.xoolo.arcade.R.drawable.i_watch to app.xoolo.arcade.R.drawable.i_watch_on))
    val k by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, tween(320, easing = Out), label = "dock")
    if (k < 0.01f) return
    Box(modifier.navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 12.dp).fillMaxWidth().height(66.dp).lightPlace("dock").graphicsLayer { translationY = (1f - k) * 90.dp.toPx(); alpha = k }) {
        Box(Modifier.matchParentSize().clip(RoundedCornerShape(33.dp)).background(Color(0xE6231625)).litDark(33.dp))
        Row(Modifier.fillMaxSize().padding(horizontal = 6.dp)) {
            for ((t, ic) in items) {
                val sel = t == tab
                val c by androidx.compose.animation.animateColorAsState(if (sel) Ivory0 else Ink30, tween(200), label = "c")
                Column(Modifier.weight(1f).fillMaxHeight().pressable { onTab(t) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Box {
                        Icon(androidx.compose.ui.res.painterResource(if (sel) ic.second else ic.first), t.name, tint = c, modifier = Modifier.size(24.dp))
                        if (!sel && ((t == Tab.Games && gameLive) || (t == Tab.Watch && watchLive))) Box(Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-1).dp).size(9.dp).clip(CircleShape).background(Gold0))
                        if (t == Tab.Chat && unread > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-5).dp).clip(CircleShape).background(Rose).padding(horizontal = 5.5.dp, vertical = 0.5.dp)) {
                            Text(if (unread > 9) "9+" else "$unread", style = TD.small.copy(fontSize = 11.5.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = InkRed)
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(t.name, style = TD.small.copy(fontSize = 11.sp, lineHeight = 14.sp), color = c)
                }
            }
        }
    }
}

/** The song pill on Home and Games: cover, name, previous, play and next. YouTube songs have their own small video with controls. */
@Composable
fun MiniPlayer(st: ConnState, modifier: Modifier, onOpen: () -> Unit) {
    val w = st.watch
    val vid = w.s("vid")
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    AnimatedVisibility(vid.isNotEmpty() && !app.xoolo.arcade.core.Logic.isYouTube(vid), modifier, enter = fadeIn(), exit = fadeOut()) {
        val listening by MusicSync.listening.collectAsState()
        val playing = w.b("playing"); val on = playing && listening
        val title = w.s("title").ifEmpty { w.o("song").s("name").ifEmpty { "Music" } }
        fun act(vararg a: Pair<String, Any?>) = scope.launch { try { nav.conn.watchAct(*a) } catch (e: Exception) { nav.toast(e.userText()) } }
        Row(Modifier.fillMaxWidth().height(56.dp).pressable(onClick = onOpen).lit(28.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Sleeve(title, vid, Modifier.size(40.dp).clip(CircleShape))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(title, style = T.head.copy(fontSize = 15.sp, lineHeight = 18.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!on) Text(if (playing) "Tap ▶ to listen too" else "Paused", style = T.small, color = Ink2, maxLines = 1)
            }
            Ic(app.xoolo.arcade.R.drawable.i_prev, "Previous", size = 36.dp, art = 19.dp) { act("t" to "prev") }
            Ic(if (on) app.xoolo.arcade.R.drawable.i_pause else app.xoolo.arcade.R.drawable.i_play, if (on) "Pause" else "Play", size = 40.dp, art = 21.dp, tint = InkRed, bg = Ivory) {
                if (on) act("t" to "pause", "pos" to app.xoolo.arcade.core.Logic.watchPos(w, nav.conn.now())) else { MusicSync.setListening(true); if (!playing) act("t" to "play") }
            }
            Ic(app.xoolo.arcade.R.drawable.i_next, "Next", size = 36.dp, art = 19.dp) { act("t" to "next") }
        }
    }
}

/** Asks for notifications in plain words, then shows Android's own question. Every new version asks again while they are off. */
@kotlin.OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun NotifyAsk(quiet: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val version = app.xoolo.arcade.BuildConfig.VERSION_NAME
    var show by remember { mutableStateOf(false) }
    var waiting by remember { mutableStateOf(false) } // the phone's own settings page is open
    fun settings() { waiting = true; runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName)) } }
    // it works: register this phone, let messages through while it sleeps, and send one real notification as proof
    fun works() {
        Push.register()
        if (Push.enabled && !Push.staysAwake(ctx) && Xoolo.prefs.sleepAskedIn != version) { Xoolo.prefs.sleepAskedIn = version; Push.askStayAwake(ctx) }
        scope.launch { runCatching { Push.test(ctx) } }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok && Push.canShow(ctx)) works() else settings() }
    // calls need the microphone, camera and notifications: ask for all of them up front, not in the middle of a call
    val answered = remember { kotlinx.coroutines.channels.Channel<Unit>(1) }
    val askAll = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answered.trySend(Unit); if (Push.canShow(ctx)) Push.register() }
    LaunchedEffect(quiet) {
        Push.refreshPrivacy()
        if (quiet) return@LaunchedEffect
        kotlinx.coroutines.delay(900)
        if (Xoolo.prefs.p.getString("callAskedIn", "") != version) {
            val want = buildList {
                add(Manifest.permission.RECORD_AUDIO); add(Manifest.permission.CAMERA)
                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            }.filter { androidx.core.content.ContextCompat.checkSelfPermission(ctx, it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
            Xoolo.prefs.p.edit().putString("callAskedIn", version).apply()
            if (want.isNotEmpty()) { askAll.launch(want.toTypedArray()); answered.receive() }
        }
        kotlinx.coroutines.delay(700)
        if (!Push.canShow(ctx)) { if (Xoolo.prefs.notifAskedIn != version) show = true }
        else if (Push.enabled && !Push.staysAwake(ctx) && Xoolo.prefs.sleepAskedIn != version) { Xoolo.prefs.sleepAskedIn = version; Push.askStayAwake(ctx) }
    }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { if (waiting) { waiting = false; if (Push.canShow(ctx)) works() }; onPauseOrDispose { } }
    if (show) androidx.compose.material3.ModalBottomSheet(onDismissRequest = { show = false; Xoolo.prefs.notifAskedIn = version }, containerColor = Garnet) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Never miss my love", style = cap(27f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Text("Turn on notifications, so a message, a new photo or tonight’s game always reaches you.", style = T.body, color = Ink2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 10.dp, bottom = 22.dp))
            Cta("Turn on", Modifier.fillMaxWidth()) {
                show = false; Xoolo.prefs.notifAskedIn = version
                if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else settings()
            }
            Box(Modifier.fillMaxWidth().height(54.dp).pressable { show = false; Xoolo.prefs.notifAskedIn = version }, contentAlignment = Alignment.Center) { Text("Not now", style = T.head, color = Ink2) }
        }
    }
}
