package app.xoolo.arcade.ui

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.xoolo.arcade.BuildConfig
import app.xoolo.arcade.Xoolo
import app.xoolo.arcade.core.ConnState
import app.xoolo.arcade.core.Logic
import app.xoolo.arcade.core.a
import app.xoolo.arcade.core.b
import app.xoolo.arcade.core.jo
import app.xoolo.arcade.core.l
import app.xoolo.arcade.core.o
import app.xoolo.arcade.core.objs
import app.xoolo.arcade.core.s
import app.xoolo.arcade.core.userText
import app.xoolo.arcade.push.Notifier
import app.xoolo.arcade.push.Push
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

@Composable
fun SettingsScreen(st: ConnState) {
    val p = pal
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var priv by remember { mutableStateOf<Boolean?>(null) }
    var hers by remember { mutableStateOf("") }
    var move by remember { mutableStateOf(Xoolo.prefs.ribbonsMove) }
    var previews by remember { mutableStateOf(Xoolo.prefs.previews) }
    var haptics by remember { mutableStateOf(Xoolo.prefs.haptics) }
    var photoRem by remember { mutableStateOf(Xoolo.prefs.photoReminder) }
    val sctx = androidx.compose.ui.platform.LocalContext.current
    var pin by remember { mutableStateOf<app.xoolo.arcade.core.Auth.PinStatus?>(null) }
    var log by remember { mutableStateOf<List<JsonObject>?>(null) }
    var changing by remember { mutableStateOf(false) }
    var confirmOut by remember { mutableStateOf(false) }
    LaunchedEffect(tick) {
        runCatching { val r = nav.conn.post("privn"); priv = r.b("on"); hers = r.s("other"); Notifier.privateOn = priv != false }
        runCatching { pin = Xoolo.auth.pinStatus() }
    }
    val openNotif = { runCatching { ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) }; Unit }
    // after two "no"s Android stops asking, so the button opens the phone's own page instead of doing nothing
    val notifAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> tick++; if (ok) Push.register() else openNotif() }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }
    val asleep = remember(tick) { !Push.staysAwake(ctx) }
    var testing by remember { mutableStateOf(false) }
    var testNote by remember { mutableStateOf("") }
    val arrived by Push.testArrived.collectAsState()
    val allowed = remember(tick) { Push.canShow(ctx) }

    PageScaffold("Settings", nav.back) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            XCard {
                Text("Room", style = T.caption, color = p.text2)
                Text(nav.conn.session.roomId, style = T.title, color = p.text)
                Spacer(Modifier.height(4.dp))
                Text("You’re signed in as ${if (st.myRole == "xoolo") (if (app.xoolo.arcade.BuildConfig.APP_WORD == "Xoolo") "Xoolo" else "Xabiibi") else "Her man"}.", style = T.caption, color = p.text2)
            }

            // New Year has passed: his card is gone; she can still watch his call again once she has seen it
            val nyc = LocalContext.current
            if (st.myRole != "her-man" && app.xoolo.arcade.newyear.NewYear.canWatch(nyc)) {
                SectionTitle("New Year")
                XCard {
                    Text("His New Year call", style = T.head, color = p.text)
                    Text("Watch it again.", style = T.caption, color = p.text2)
                    Spacer(Modifier.height(10.dp))
                    Cta("Watch again") { nyc.startActivity(app.xoolo.arcade.newyear.NewYear.open(nyc, "wake")) }
                }
            }

            // a new version comes to him first; she gets it when he says so
            val waiting by app.xoolo.arcade.update.Updater.held.collectAsState()
            LaunchedEffect(Unit) { runCatching { app.xoolo.arcade.update.Updater.check(force = true) } }
            val hers by app.xoolo.arcade.update.Updater.hers.collectAsState()
            if (hers.isNotEmpty()) Text("My love has version $hers", style = T.caption, color = p.text2, modifier = Modifier.padding(start = 6.dp, top = 12.dp))
            waiting?.let { (code, name) ->
                SectionTitle("New version")
                XCard {
                    val have = app.xoolo.arcade.BuildConfig.VERSION_CODE.toLong() >= code
                    Text("Version $name is only on your phone", style = T.head, color = p.text)
                    Text(if (have) "My love still has the one before. Send it when you like it." else "Install it on your phone first and look at it. Then send it from here.", style = T.caption, color = p.text2, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
                    var going by remember { mutableStateOf(false) }
                    Cta(if (going) "Sending…" else "Send it to my love", Modifier.fillMaxWidth(), enabled = have && !going) {
                        going = true
                        scope.launch { try { app.xoolo.arcade.update.Updater.sendToMyLove(); nav.toast("Sent. She gets a notification now.") } catch (e: Exception) { nav.toast(e.userText()) }; going = false }
                    }
                }
            }

            SectionTitle("Notifications")
            XCard {
                // the most important thing first: does it work on both phones?
                Text(if (allowed) "On this phone: on" else "On this phone: off", style = T.head, color = if (allowed) p.good else p.bad)
                Text(when (hers) { "on" -> "On my love’s phone: on"; "off" -> "On my love’s phone: off. Ask to turn them on in Settings."; else -> "On my love’s phone: known after the next update there" }, style = T.head, color = when (hers) { "on" -> p.good; "off" -> p.bad; else -> p.text2 })
                Spacer(Modifier.height(14.dp))
                if (!allowed) {
                    Text("Notifications are off for this app.", style = T.body, color = p.text)
                    Spacer(Modifier.height(10.dp))
                    XButton("Turn on notifications", Modifier.fillMaxWidth(), primary = true) {
                        if (Build.VERSION.SDK_INT >= 33) notifAsk.launch(Manifest.permission.POST_NOTIFICATIONS) else openNotif()
                    }
                    Spacer(Modifier.height(12.dp))
                } else {
                    XButton(if (testing) "Sending… lock your phone now" else "Send a test notification", Modifier.fillMaxWidth(), primary = true, enabled = !testing) {
                        testing = true; testNote = ""; Push.testArrived.value = 0L
                        scope.launch {
                            val wrong = try { Push.test(ctx) } catch (e: Exception) { e.userText() }
                            if (wrong != null) testNote = wrong
                            else {
                                val ok = kotlinx.coroutines.withTimeoutOrNull(12_000) { Push.testArrived.first { it > 0L } } != null
                                testNote = if (ok) "" else "It was sent, but it hasn’t arrived yet. Check the internet, and allow it below to work while the phone sleeps."
                            }
                            testing = false
                        }
                    }
                    if (arrived > 0L) { Spacer(Modifier.height(8.dp)); Text("It arrived ✓ Notifications work on this phone.", style = T.body, color = p.good) }
                    else if (testNote.isNotEmpty()) { Spacer(Modifier.height(8.dp)); Text(testNote, style = T.caption, color = p.text2) }
                    Spacer(Modifier.height(12.dp))
                }
                if (asleep) {
                    XButton("Work while the phone sleeps", Modifier.fillMaxWidth()) { Push.askStayAwake(ctx) }
                    Spacer(Modifier.height(12.dp))
                }
                Toggle("Private notifications", if (priv != false) "The lock screen never shows names, messages or photos (for both of you)." else "Notifications can show a preview on the lock screen.", priv != false, enabled = priv != null) { on ->
                    priv = on
                    scope.launch { try { priv = nav.conn.post("privn", "on" to on).b("on"); Notifier.privateOn = priv != false } catch (e: Exception) { nav.toast(e.userText()) } }
                }
                Toggle("Show message text on this phone", "Only when private notifications are off.", previews) { on -> previews = on; Xoolo.prefs.previews = on; Xoolo.prefs.fcmToken?.let { Push.send(it) } }
                if (!Push.enabled) {
                    Spacer(Modifier.height(8.dp))
                    Text("While the app is closed, notifications need the Firebase setup (google-services.json). Until then you get them while the app is open or was used in the last few minutes.", style = T.caption, color = p.text3)
                }
            }

            SectionTitle("Security")
            XCard {
                val ps = pin
                when {
                    ps == null -> Spinner()
                    !ps.hasPin -> Text("No PIN on this phone. It stays signed in to your room by itself.", style = T.body, color = p.text2)
                    else -> {
                        Text("The PIN protects your room in a browser. This app is already signed in, so it opens without it.", style = T.body, color = p.text2)
                        Spacer(Modifier.height(12.dp))
                        XButton(if (changing) "Cancel" else "Change PIN", Modifier.fillMaxWidth()) { changing = !changing }
                        if (changing) ChangePin { changing = false; nav.toast("PIN changed — the other phones need the new PIN") }
                        Spacer(Modifier.height(8.dp))
                        XButton(if (log != null) "Hide activity" else "Recent activity", Modifier.fillMaxWidth()) {
                            if (log != null) log = null else scope.launch { try { log = Xoolo.api.call("pin/log", jo()).a("log").objs() } catch (e: Exception) { nav.toast(e.userText()) } }
                        }
                        log?.let { l ->
                            Spacer(Modifier.height(8.dp))
                            if (l.isEmpty()) Text("Nothing yet", style = T.caption, color = p.text3)
                            l.take(20).forEach { e ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                                    Text(if (e.b("ok")) (if (e.b("isNew")) "🆕" else "✅") else "⛔", modifier = Modifier.padding(end = 8.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text((if (e.b("ok")) "Unlocked" else "Wrong PIN") + if (e.s("dev") == Xoolo.prefs.deviceId) " · this phone" else "", style = T.head, color = p.text)
                                        Text(e.s("ua"), style = T.caption, color = p.text3)
                                    }
                                    Text(Logic.fmt(e.l("at"), "d MMM HH:mm"), style = T.small, color = p.text3)
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        XButton("Sign out all other phones", Modifier.fillMaxWidth()) {
                            scope.launch { try { Xoolo.api.call("pin/signout-all", jo()); nav.toast("Other phones are signed out 🔐") } catch (e: Exception) { nav.toast(e.userText()) } }
                        }
                    }
                }
            }

            SectionTitle("Sign in a new phone")
            XCard {
                val nav2 = LocalNav.current
                val lscope = rememberCoroutineScope()
                var lcode by remember { mutableStateOf<Pair<String, Long>?>(null) }
                var lfor by remember { mutableStateOf("") }
                var lnow by remember { mutableStateOf(System.currentTimeMillis()) }
                LaunchedEffect(lcode) { while (lcode != null) { lnow = System.currentTimeMillis(); if (lnow > lcode!!.second) lcode = null; kotlinx.coroutines.delay(1000) } }
                Text("A new or reinstalled phone needs a one-time code. Type it on the new phone. It works once, for 10 minutes.", style = T.caption, color = p.text3)
                Spacer(Modifier.height(10.dp))
                lcode?.let { (c, exp) ->
                    Text(c.chunked(4).joinToString(" "), style = T.display.copy(letterSpacing = 4.sp), color = p.text)
                    val left = ((exp - lnow) / 1000).coerceAtLeast(0)
                    Text("$lfor · ${left / 60}:${"%02d".format(left % 60)} left", style = T.caption, color = p.text3)
                    Spacer(Modifier.height(10.dp))
                }
                for ((who, label) in listOf("me" to "Code for my new phone", "partner" to "Code for my love’s new phone")) {
                    XButton(label, Modifier.fillMaxWidth()) {
                        lscope.launch {
                            try {
                                val r = nav2.conn.post("linkcode", "for" to who)
                                lcode = r.s("code") to r.l("exp"); lfor = if (who == "partner") "For your love’s phone" else "For your phone"
                            } catch (e: Exception) { nav2.toast(e.userText()) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }

            SectionTitle("This phone")
            XCard {
                Toggle("Moving light", "It rests by itself when nobody touches the phone.", move) { on -> move = on; Xoolo.prefs.ribbonsMove = on; Lights.calm(!on) }
                Spacer(Modifier.height(8.dp))
                Toggle("Haptics", "A light tap when you press things.", haptics) { on -> haptics = on; Xoolo.prefs.haptics = on }
                Spacer(Modifier.height(8.dp))
                Toggle("Photo reminder", "Around 8 pm, if you haven’t added today’s photo yet.", photoRem) { on -> photoRem = on; app.xoolo.arcade.remind.PhotoReminder.turn(sctx, on) }
                Spacer(Modifier.height(8.dp))
                var autoUp by remember { mutableStateOf(app.xoolo.arcade.update.AutoUpdate.on) }
                Toggle("Update by itself", if (app.xoolo.arcade.update.AutoUpdate.can) "On Wi-Fi or mobile data, while you’re not using the app." else "Downloads on Wi-Fi or mobile data. This phone still asks before installing.", autoUp) { on -> autoUp = on; app.xoolo.arcade.update.AutoUpdate.turn(sctx, on) }
                Spacer(Modifier.height(8.dp))
                Spacer(Modifier.height(8.dp))
                var checking by remember { mutableStateOf(false) }
                var upNote by remember { mutableStateOf("") }
                val upScope = rememberCoroutineScope()
                Text("App version ${app.xoolo.arcade.BuildConfig.VERSION_NAME}", style = T.head, color = p.text)
                if (upNote.isNotEmpty()) Text(upNote, style = T.caption, color = p.text3)
                Spacer(Modifier.height(6.dp))
                XButton(if (checking) "Checking…" else "Check for updates", Modifier.fillMaxWidth(), enabled = !checking) {
                    checking = true
                    upScope.launch {
                        val has = app.xoolo.arcade.update.Updater.check(force = true)
                        upNote = if (has) "A new version is ready. It’s downloading now." else app.xoolo.arcade.update.Updater.lastError ?: "You have the newest version ✓"
                        if (has) app.xoolo.arcade.update.Updater.start(sctx)
                        checking = false
                    }
                }
                Spacer(Modifier.height(8.dp))
                XButton("Sign this phone out", Modifier.fillMaxWidth(), danger = true) { confirmOut = true }
                Spacer(Modifier.height(6.dp))
                Text("Only removes the room from this phone. Your chat and photos stay safe.", style = T.caption, color = p.text3)
            }

            SectionTitle("Version")
            XCard {
                Text("Android app ${BuildConfig.VERSION_NAME}", style = T.head, color = p.text)
                Text("Server: ${BuildConfig.BASE_URL.removePrefix("https://")}", style = T.small, color = p.text3)
            }
            Spacer(Modifier.navigationBarsPadding().height(30.dp))
        }
    }
    if (confirmOut) AlertDialog(onDismissRequest = { confirmOut = false }, containerColor = p.surf,
        title = { Text("Sign this phone out?", color = p.text) },
        text = { Text("To sign in again you need a code from the other phone (Settings → Sign in a new phone). Make sure one of you stays signed in.", color = p.text2) },
        confirmButton = { TextButton({ confirmOut = false; Xoolo.signOutThisPhone() }) { Text("Sign out", color = p.bad) } },
        dismissButton = { TextButton({ confirmOut = false }) { Text("Cancel", color = p.text) } })
}

@Composable
private fun Toggle(title: String, sub: String, on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val p = pal
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) { Text(title, style = T.head, color = p.text); Text(sub, style = T.caption, color = p.text3) }
        Switch(on, onChange, enabled = enabled, colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFFFF7391), checkedThumbColor = Color.White, uncheckedTrackColor = Color(0x24FFF0E8), uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent))
    }
}

@Composable
private fun ChangePin(onDone: () -> Unit) {
    val p = pal
    val scope = rememberCoroutineScope()
    var cur by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).background(p.surf2, RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val opts = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
        OutlinedTextField(cur, { cur = it.filter(Char::isDigit).take(6) }, Modifier.fillMaxWidth(), label = { Text("Current PIN") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = opts, colors = fieldColors())
        OutlinedTextField(next, { next = it.filter(Char::isDigit).take(6) }, Modifier.fillMaxWidth(), label = { Text("New PIN (4–6 digits)") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = opts, colors = fieldColors())
        OutlinedTextField(again, { again = it.filter(Char::isDigit).take(6) }, Modifier.fillMaxWidth(), label = { Text("New PIN again") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = opts, colors = fieldColors())
        if (err.isNotEmpty()) Text(err, style = T.caption, color = p.bad)
        XButton("Save new PIN", Modifier.fillMaxWidth(), primary = true, enabled = cur.length >= 4 && next.length >= 4 && next == again) {
            scope.launch { try { Xoolo.api.call("pin/change", jo("current" to cur, "next" to next)); onDone() } catch (e: Exception) { err = e.userText() } }
        }
    }
}
