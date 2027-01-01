package app.xoolo.arcade.ui

import androidx.compose.ui.graphics.graphicsLayer

import androidx.compose.ui.graphics.Color

import androidx.compose.ui.graphics.Brush

import androidx.compose.material.icons.rounded.Favorite

import androidx.compose.foundation.layout.width

import androidx.compose.material.icons.rounded.Fingerprint

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xoolo.arcade.BuildConfig
import app.xoolo.arcade.Xoolo
import app.xoolo.arcade.core.ApiError
import app.xoolo.arcade.core.ConnStatus
import app.xoolo.arcade.core.userText
import kotlinx.coroutines.launch

private sealed interface Gate {
    data object Checking : Gate
    data class Pin(val len: Int) : Gate
    data object Open : Gate
}

/** Start-up: PIN (if the lock is on) → sign-in code (first time only) → the app. */
@Composable
fun Root() {
    XTheme(HomePal) {
        val conn by Xoolo.conn.collectAsState()
        var gate by remember { mutableStateOf<Gate>(Gate.Checking) }
        var recheck by remember { mutableIntStateOf(0) }
        LaunchedEffect(recheck) {
            // opened from a message and no PIN here last time: don't wait for the server before showing the chat
            if (recheck == 0 && Xoolo.openRequest.value == "chat" && !Xoolo.prefs.p.getBoolean("hadPin", true)) { gate = Gate.Open; conn?.start() }
            gate = try {
                val st = Xoolo.auth.pinStatus()
                Xoolo.prefs.p.edit().putBoolean("hadPin", st.hasPin).apply()
                if (st.hasPin && !st.unlocked) Gate.Pin(st.len) else Gate.Open
            } catch (e: Exception) {
                Gate.Open // offline: open with the copy saved on this phone; the connection retries by itself
            }
            if (gate == Gate.Open) conn?.start()
        }
        // opened from a message: straight to it. Otherwise the two lights draw their heart first (a tap skips the rest of it).
        remember { Lights.begin(Xoolo.openRequest.value != null); Lights.calm(!Xoolo.prefs.ribbonsMove); true }
        val opened by Lights.opened
        LaunchedEffect(Unit) { kotlinx.coroutines.delay(12_000); Lights.opened.value = true } // whatever happens, the app opens
        val status = conn?.state?.collectAsState()?.value?.status
        LaunchedEffect(status) { if (status == ConnStatus.Locked) recheck++ }
        val inside = gate == Gate.Open && conn != null && status != ConnStatus.Auth && status != ConnStatus.Gone
        LaunchedEffect(inside, gate) { if (gate != Gate.Checking && !inside) Lights.page("world") }

        Box(Modifier.fillMaxSize().background(pal.ink)) {
            LightStage()
            val show by androidx.compose.animation.core.animateFloatAsState(if (opened) 1f else 0f, androidx.compose.animation.core.tween(260), label = "open")
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = show }) {
                AnimatedContent(targetState = Triple(gate, conn == null, status == ConnStatus.Auth || status == ConnStatus.Gone), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "gate") { (g, noConn, lost) ->
                    when {
                        g == Gate.Checking -> Box(Modifier.fillMaxSize())
                        g is Gate.Pin -> Box(Modifier.fillMaxSize().background(Night)) { NeonPage { PinScreen(g.len) { conn?.start(); gate = Gate.Open } } }
                        noConn -> Box(Modifier.fillMaxSize().background(Night)) { NeonPage { LinkScreen() } }
                        lost -> Box(Modifier.fillMaxSize().background(Night)) { NeonPage { SignedOutScreen(status == ConnStatus.Gone) } }
                        else -> Shell()
                    }
                }
            }
            if (!opened) Box(Modifier.fillMaxSize().clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { Lights.skip() })
        }
    }
}

/** The PIN keypad (only when the app lock is turned on in Settings). The PIN is checked on the server only. */
@Composable
fun PinScreen(len: Int, onUnlocked: () -> Unit) {
    val p = pal
    var pin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptic = Haptic()
    fun check(v: String) {
        busy = true
        scope.launch {
            val e = Xoolo.auth.verifyPin(v, Xoolo.prefs.deviceId)
            busy = false
            if (e == null) { haptic(android.view.HapticFeedbackConstants.CONFIRM); onUnlocked() } else { err = e; pin = ""; haptic(android.view.HapticFeedbackConstants.REJECT) }
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("Enter your PIN", style = T.title, color = p.text)
        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(len) { i -> Box(Modifier.size(14.dp).clip(CircleShape).background(if (i < pin.length) p.accent else p.surf3)) }
        }
        Spacer(Modifier.height(14.dp))
        Text(if (busy) "Checking…" else err, style = T.caption, color = if (err.isNotEmpty()) p.bad else p.text3, modifier = Modifier.height(18.dp))
        Spacer(Modifier.height(18.dp))
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "⌫")
        keys.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp), modifier = Modifier.padding(vertical = 9.dp)) {
                row.forEach { k ->
                    Box(Modifier.size(74.dp).clip(CircleShape).background(if (k.isEmpty()) Color.Transparent else p.surf2.copy(alpha = 0.7f)).then(if (k.isEmpty()) Modifier else Modifier.border(1.dp, p.line, CircleShape).pressable(enabled = !busy) {
                        err = ""
                        if (k == "⌫") pin = pin.dropLast(1)
                        else if (pin.length < len) { pin += k; if (pin.length == len) check(pin) }
                    }), contentAlignment = Alignment.Center) {
                        if (k == "⌫") Icon(Icons.AutoMirrored.Rounded.Backspace, "Delete", tint = p.text2)
                        else if (k.isNotEmpty()) Text(k, style = cap(27f), color = p.text)
                    }
                }
            }
        }
    }
}

/** First start: type the 8-character code from Settings → Android app on the website. Your same seat, same room. */
@Composable
fun LinkScreen() {
    val p = pal
    var code by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val clean = code.uppercase().filter { it.isLetterOrDigit() }
    fun go() {
        if (clean.length != 8 || busy) return
        busy = true; err = ""
        scope.launch {
            try { val s = Xoolo.auth.claim(clean); Xoolo.open(s) }
            catch (e: Exception) { err = if (e is ApiError && e.code == "locked") "The app lock is on — close and reopen the app to enter your PIN first." else e.userText() }
            busy = false
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Spacer(Modifier.height(48.dp))
        Text(app.xoolo.arcade.BuildConfig.APP_NAME, style = PageTitle)
        Spacer(Modifier.height(10.dp))
        Text("Open your room on this phone. Your chats, photos and music are all already there.", style = T.body, color = p.text2)
        Spacer(Modifier.height(28.dp))
        XCard {
            Text("1.  On the other phone, open ${app.xoolo.arcade.BuildConfig.APP_NAME} → Settings", style = T.body, color = p.text)
            Spacer(Modifier.height(8.dp))
            Text("2.  Under “Sign in a new phone”, tap the code for this phone", style = T.body, color = p.text)
            Spacer(Modifier.height(8.dp))
            Text("3.  Type the 8 letters and numbers here", style = T.body, color = p.text)
        }
        Spacer(Modifier.height(22.dp))
        BasicTextField(
            value = code, onValueChange = { v -> code = v.uppercase().filter { it.isLetterOrDigit() }.take(8); err = "" },
            singleLine = true, enabled = !busy,
            textStyle = TextStyle(fontFamily = Figtree, fontSize = 26.sp, letterSpacing = 6.sp, color = p.text, textAlign = TextAlign.Center),
            cursorBrush = SolidColor(p.accent),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { go() }),
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.surf).border(1.dp, if (err.isNotEmpty()) p.bad else p.line2, RoundedCornerShape(18.dp)).padding(vertical = 18.dp, horizontal = 12.dp),
            decorationBox = { inner -> Box(contentAlignment = Alignment.Center) { if (code.isEmpty()) Text("XXXX XXXX", style = TextStyle(fontFamily = Figtree, fontSize = 26.sp, letterSpacing = 6.sp, color = p.text3)); inner() } },
        )
        Spacer(Modifier.height(10.dp))
        if (err.isNotEmpty()) Text(err, style = T.caption, color = p.bad)
        Spacer(Modifier.height(18.dp))
        XButton(if (busy) "Opening your room…" else "Open our room", Modifier.fillMaxWidth(), primary = true, enabled = clean.length == 8 && !busy) { go() }
        Spacer(Modifier.height(18.dp))
        Text("The code works once and only for 10 minutes.", style = T.caption, color = p.text3)
        Spacer(Modifier.height(8.dp))
        Text("Server: ${BuildConfig.BASE_URL.removePrefix("https://")}", style = T.small, color = p.text3)
    }
}

@Composable
private fun SignedOutScreen(gone: Boolean) {
    val p = pal
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text(if (gone) "This room isn’t there any more" else "This phone was signed out", style = T.title, color = p.text)
        Spacer(Modifier.height(10.dp))
        Text(if (gone) "The server says the room doesn’t exist. Nothing was deleted from this phone’s side." else "Its sign-in isn’t valid any more. Get a new code from the other phone: ${app.xoolo.arcade.BuildConfig.APP_NAME} → Settings → Sign in a new phone.", style = T.body, color = p.text2)
        Spacer(Modifier.height(22.dp))
        XButton("Sign in again", Modifier.fillMaxWidth(), primary = true) { Xoolo.signOutThisPhone() }
    }
}

