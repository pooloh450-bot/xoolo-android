package app.xoolo.arcade.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xoolo.arcade.Xoolo
import coil.compose.SubcomposeAsyncImage

/** Emil-style press: a small, quick scale-down that settles back (no slow springy squash). */
@Composable
private fun PressModifierImpl(enabled: Boolean, onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.972f else 1f, tween(if (pressed) 100 else 220, easing = Out), label = "press")
    val view = LocalView.current
    return Modifier
        .graphicsLayer { scaleX = s; scaleY = s }
        .clickable(interactionSource = src, indication = null, enabled = enabled, role = Role.Button) {
            if (Xoolo.prefs.haptics) view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            onClick()
        }
}

/** Use this inside composables: Modifier.pressable { … } */
@Composable
fun Modifier.pressable(enabled: Boolean = true, onClick: () -> Unit): Modifier = this.then(PressModifierImpl(enabled, onClick))

@Composable
fun Haptic(): (Int) -> Unit { val v = LocalView.current; return { k -> if (Xoolo.prefs.haptics) v.performHapticFeedback(k) } }

@Composable
fun XCard(modifier: Modifier = Modifier, pad: Dp = 16.dp, radius: Dp = 28.dp, content: @Composable ColumnScope.() -> Unit) {
    val p = pal
    Column(
        modifier
            .lit(radius)
            .padding(pad),
        content = content,
    )
}

@Composable
fun XButton(text: String, modifier: Modifier = Modifier, primary: Boolean = false, enabled: Boolean = true, danger: Boolean = false, icon: ImageVector? = null, onClick: () -> Unit) {
    val s = RoundedCornerShape(25.dp)
    val fg = when { !enabled -> Ink3; primary -> InkRed; danger -> pal.bad; else -> Ivory }
    Row(
        modifier.pressable(enabled, onClick).height(50.dp).clip(s)
            .then(if (primary && enabled) Modifier.background(Both) else Modifier.background(Color(0x17FFF0E8)).border(1.2.dp, Color(0x38FFF0E8), s))
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(9.dp)) }
        Text(text, style = T.button, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, on: Boolean = false, onClick: (() -> Unit)? = null) {
    val p = pal
    Box(
        modifier
            .then(if (onClick != null) Modifier.pressable(onClick = onClick) else Modifier)
            .clip(RoundedCornerShape(999.dp))
            .then(if (on) Modifier.background(Ivory) else Modifier.background(p.surf2).border(1.dp, p.line, RoundedCornerShape(999.dp)))
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) { Text(text, style = T.caption, color = if (on) InkRed else p.text2, maxLines = 1) }
}

/** A page with a back arrow and a title (Pictures, Our Week, Settings…). */
@Composable
fun PageScaffold(title: String, onBack: () -> Unit, right: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    val p = pal
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).pressable(onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = p.text)
            }
            Text(title, style = PageTitle, modifier = Modifier.weight(1f).padding(start = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            right()
        }
        content()
    }
}

/** A private picture: shimmer until it has really loaded, a clear sign if it fails. */
@Composable
fun PrivateImage(url: String, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop, desc: String? = null, keep: Boolean = true) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // one-time photos (keep = false) are never written to this phone, not even to the picture cache
    val model: Any = if (keep) url else remember(url) {
        coil.request.ImageRequest.Builder(ctx).data(url).diskCachePolicy(coil.request.CachePolicy.DISABLED).memoryCachePolicy(coil.request.CachePolicy.DISABLED).build()
    }
    SubcomposeAsyncImage(
        model = model, contentDescription = desc, contentScale = contentScale, modifier = modifier,
        loading = { Shimmer(Modifier.fillMaxSize()) },
        error = { Box(Modifier.fillMaxSize().background(pal.surf2), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.BrokenImage, "Photo couldn’t load", tint = pal.text3) } },
    )
}

@Composable
fun Shimmer(modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "sh")
    val a by t.animateFloat(0.35f, 0.7f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
    Box(modifier.background(pal.surf3.copy(alpha = a)))
}

@Composable
fun Spinner(size: Dp = 22.dp) = CircularProgressIndicator(Modifier.size(size), color = pal.accent, strokeWidth = 2.dp)

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, right: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 26.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = T.title, color = pal.text, modifier = Modifier.weight(1f)); right()
    }
}

@Composable
fun EmptyNote(title: String, sub: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = T.head, color = pal.text)
        Spacer(Modifier.height(6.dp))
        Text(sub, style = T.body, color = pal.text2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (action != null) { Spacer(Modifier.height(16.dp)); action() }
    }
}

/** A small round avatar: the profile picture if there is one, otherwise a soft initial. No names on screen. */
@Composable
fun Avatar(photoUrl: String?, label: String, size: Dp = 38.dp, online: Boolean = false) {
    val p = pal
    Box(Modifier.size(size)) {
        Box(Modifier.size(size).clip(CircleShape).background(p.surf3), contentAlignment = Alignment.Center) {
            if (!photoUrl.isNullOrEmpty()) PrivateImage(photoUrl, Modifier.fillMaxSize())
            else Text(label, style = T.head, color = p.accent)
        }
        if (online) Box(Modifier.align(Alignment.BottomEnd).size(size / 3.6f).clip(CircleShape).background(p.ink).padding(2.dp).clip(CircleShape).background(p.good))
    }
}

val ContentPad = PaddingValues(horizontal = 18.dp)
