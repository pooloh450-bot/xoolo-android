package app.xoolo.arcade.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import kotlin.math.abs
import app.xoolo.arcade.R
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.sin

/*
 * One look for the whole app (Home, Games, Chat, Music, Watch, Our World, Pictures, Our Week, Settings).
 * Everything that moves reads its clock only while DRAWING, so a moving light never rebuilds a screen.
 */

/** A calm clock (about 30 times a second) for slow background light: looks the same, uses far less battery. */
@Composable
fun rememberSlowSeconds(): FloatState {
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        while (true) {
            if (Lights.resting()) { while (Lights.resting()) delay(300); last = withFrameNanos { it } }
            delay(28); withFrameNanos { n -> t.floatValue += ((n - last) / 1_000_000_000f).coerceIn(0f, 0.1f); last = n }
        }
    }
    return t
}

/** A full page over the tabs: the light goes on behind it, and touches don't fall through. [glow] is kept for the places that still pass it. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun NeonPage(glow: Float = 1f, content: @Composable BoxScope.() -> Unit) { Box(Modifier.fillMaxSize().pointerInput(Unit) {}) { content() } }

/** How much of her is here (0 to 1), moving slowly. Read it only while drawing. */
val LocalHer = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.runtime.State<Float>> { mutableFloatStateOf(0f) }

/** The same for him. */
val LocalHim = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.runtime.State<Float>> { mutableFloatStateOf(1f) }

/** A surface between the two lights: gold on his edge, rose on hers. The side of the one who is away goes dark. */
@Composable
fun Modifier.lit(radius: Dp = 30.dp, soft: Boolean = true): Modifier = lit(RoundedCornerShape(radius), soft)
@Composable
fun Modifier.lit(shape: Shape, soft: Boolean = true): Modifier = litDark(shape, soft)

@Composable
fun Modifier.litDark(radius: Dp = 30.dp, soft: Boolean = true): Modifier = litDark(RoundedCornerShape(radius), soft)
@Composable
fun Modifier.litDark(shape: Shape, soft: Boolean = true): Modifier {
    val her = LocalHer.current; val him = LocalHim.current
    return this.clip(shape).drawWithCache {
        val r = her.value; val m = him.value; val w = size.width; val h = size.height
        val fill = Brush.verticalGradient(listOf(Color(0x13FFE6F2), Color(0x09FFE6F2)))
        // the two soft lights that fall in from the sides
        val g = Brush.radialGradient(listOf(Color(0xFFFFAA3C).copy(alpha = 0.13f * m), Color.Transparent), Offset(0f, h * 0.4f), (w * 0.5f).coerceAtLeast(1f))
        val s = Brush.radialGradient(listOf(Color(0xFFFF4682).copy(alpha = 0.17f * r), Color.Transparent), Offset(w, h * 0.6f), (w * 0.5f).coerceAtLeast(1f))
        val edge = Brush.horizontalGradient(0f to Color(0xFFFFBE5C).copy(alpha = 0.10f + 0.72f * m), 0.30f to Color(0x21FFE6EB), 0.70f to Color(0x21FFE6EB), 1f to Color(0xFFFF6EA0).copy(alpha = 0.08f + 0.80f * r))
        val line = shape.createOutline(size, layoutDirection, this); val stroke = Stroke(2.4.dp.toPx()) // half of it is cut off by the clip
        onDrawWithContent { drawRect(fill); if (soft) { drawRect(g); if (r > 0f) drawRect(s) }; drawContent(); drawOutline(line, edge, style = stroke) }
    }
}

/** A person, drawn as their light: gold for him, rose for her. The one who is away is dim. */
@Composable
fun Orb(him: Boolean, size: Dp, modifier: Modifier = Modifier, on: Boolean? = null) {
    val here = if (him) LocalHim.current else LocalHer.current
    Canvas(modifier.size(size)) {
        val k = if (on != null) (if (on) 1f else 0f) else here.value
        val r = this.size.minDimension / 2; if (r < 1f) return@Canvas; val c = Offset(this.size.width / 2, this.size.height / 2)
        val dim = 0.40f + 0.60f * k; fun col(x: Long) = Color(x).let { Color(it.red * dim, it.green * dim, it.blue * dim, it.alpha) }
        val halo = if (him) 0.10f + 0.32f * k else 0.10f + 0.45f * k; val far = r * 1.55f
        drawCircle(Brush.radialGradient(0f to Color.Transparent, 0.62f to (if (him) Color(0xFFFFA52D) else Color(0xFFFF3C7D)).copy(alpha = halo), 1f to Color.Transparent, center = c, radius = far), far, c)
        val body = if (him) arrayOf(0f to col(0xFFFFFBEF), 0.15f to col(0xFFFFDF9C), 0.34f to col(0xFFFFB03A), 0.58f to col(0xFFC4650A), 0.84f to col(0xFF4D1D02), 1f to col(0xFF6B2C05))
            else arrayOf(0f to col(0xFFFFF5F8), 0.15f to col(0xFFFFB9CF), 0.34f to col(0xFFFF4F88), 0.58f to col(0xFFB10F4C), 0.84f to col(0xFF42031F), 1f to col(0xFF64082F))
        drawCircle(Brush.radialGradient(*body, center = c.copy(y = c.y * 1.04f), radius = r * 1.42f), r, c)
        val low = Offset(c.x + r * 0.2f, c.y + r * 0.84f)
        drawCircle(Brush.radialGradient(listOf((if (him) Color(0xFFFFD68C) else Color(0xFFFF96BE)).copy(alpha = 0.6f * dim), Color.Transparent), low, r * 0.95f), r, c)
        val top = Offset(c.x - r * 0.28f, c.y - r * 0.6f)
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.8f * dim), Color.Transparent), top, r * 0.55f), r, c)
        drawCircle((if (him) Color(0xFFFFE8BE) else Color(0xFFFFCDDE)).copy(alpha = 0.37f), r - 0.5f.dp.toPx(), c, style = Stroke(1.dp.toPx()))
    }
}

/** The big button: both lights ([kind] 0), white (1) or clear glass (2). */
@Composable
fun Cta(text: String, modifier: Modifier = Modifier, kind: Int = 0, height: Dp = 50.dp, enabled: Boolean = true, icon: Int? = null, onClick: () -> Unit) {
    val s = RoundedCornerShape(height / 2)
    val ink = if (!enabled) Ink3 else if (kind == 2) Ivory else InkRed
    Row(modifier.pressable(enabled, onClick).height(height).clip(s)
        .then(when { !enabled -> Modifier.background(Color(0x17FFF0E8)); kind == 0 -> Modifier.background(Both); kind == 1 -> Modifier.background(Ivory); else -> Modifier.background(Color(0x17FFF0E8)).border(1.2.dp, Color(0x38FFF0E8), s) })
        .padding(horizontal = if (height < 45.dp) 20.dp else 26.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { androidx.compose.material3.Icon(painterResource(icon), null, tint = ink, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(9.dp)) }
        Text(text, style = T.button.copy(fontSize = if (height < 45.dp) 14.5.sp else 16.sp), color = ink, maxLines = 1)
    }
}

/** One of the drawn icons, in a round place you can touch. */
@Composable
fun Ic(icon: Int, label: String, modifier: Modifier = Modifier, size: Dp = 44.dp, art: Dp = 22.dp, tint: Color = Ivory, bg: Color = Color.Transparent, enabled: Boolean = true, onClick: () -> Unit) {
    Box(modifier.size(size).pressable(enabled, onClick).clip(androidx.compose.foundation.shape.CircleShape).background(bg), contentAlignment = Alignment.Center) { androidx.compose.material3.Icon(painterResource(icon), label, tint = tint, modifier = Modifier.size(art)) }
}

/** The pages go soft at the top and behind the bar at the bottom. */
@Composable
fun Modifier.softEnds(top: Dp = 14.dp, bottom: Dp = 112.dp, clear: Dp = 66.dp): Modifier {
    val d = androidx.compose.ui.platform.LocalDensity.current
    val st = androidx.compose.foundation.layout.WindowInsets.statusBars.getTop(d); val nb = androidx.compose.foundation.layout.WindowInsets.navigationBars.getBottom(d)
    return this.graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithCache {
        val h = size.height.coerceAtLeast(1f); val a = (st + top.toPx()) / h; val b = 1f - (bottom.toPx() + nb) / h; val c = 1f - (clear.toPx() + nb) / h
        val m = Brush.verticalGradient(0f to Color.Transparent, a.coerceIn(0.001f, 0.4f) to Color.Black, b.coerceIn(0.45f, 0.98f) to Color.Black, c.coerceIn(0.5f, 1f) to Color.Transparent)
        onDrawWithContent { drawContent(); drawRect(m, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn) }
    }
}

/** The head of a tab: its name, and a quiet word on the right. */
@Composable
fun TabHead(title: String, right: String = "") {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(44.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = cap(29f), modifier = Modifier.weight(1f)); if (right.isNotEmpty()) Text(right, style = T.caption, color = Ink2)
    }
}

/** A light that travels around a card's edge. Put it after .clip(shape).background(…). */
@Composable
fun Modifier.shine(shape: Shape, periodMs: Int = 3600, width: Dp = 1.2.dp): Modifier {
    val clock = rememberSlowSeconds()
    return this.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val stroke = Stroke(width.toPx() * 2f) // half of it is cut off by the clip
        onDrawWithContent {
            drawContent()
            val x = -1f + 3f * ((clock.floatValue * 1000f / periodMs) % 1f)
            drawOutline(outline, shineBrush(x), style = stroke)
        }
    }
}

private fun shineBrush(x: Float) = Brush.linearGradient(
    listOf(Pink.copy(alpha = 0.15f), Pink.copy(alpha = 0.15f), PinkSoft, Gold, Pink.copy(alpha = 0.15f), Pink.copy(alpha = 0.15f)),
    start = Offset(x * 900f - 600f, 0f), end = Offset(x * 900f + 300f, 600f),
)

/** Sections float up into place one after another, then stop (no work once they've landed). */
@Composable
fun Modifier.floatIn(i: Int): Modifier {
    val f = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (f.floatValue < 1f) withFrameNanos { n -> f.floatValue = (((n - start) / 1_000_000_000f - 0.07f - 0.042f * i) / 0.52f).coerceIn(0f, 1f) }
    }
    return this.graphicsLayer {
        val r = 1f - f.floatValue
        val e = 1f - r * r * r * r
        alpha = e; translationY = (1f - e) * 14f * density
    }
}

/** Big page title. */
val PageTitle = cap(29f)

/** Frosted glass block, used for every card. */
@Composable
fun Modifier.glass(radius: Dp = 30.dp, edge: Color = Color.Transparent): Modifier = if (edge == Color.Transparent) lit(radius) else lit(radius).border(1.2.dp, edge, RoundedCornerShape(radius))

/** The crystal that belongs to a game. */
fun gameArt(id: String): Int = when (id) {
    "deep" -> R.drawable.x_drop; "mindmatch", "n_hal", "n_ama" -> R.drawable.x_rings; "readmind", "n_intee" -> R.drawable.x_ball; "hotseat", "n_qiro" -> R.drawable.x_flame
    "wyrhot" -> R.drawable.x_chilli; "n_cod" -> R.drawable.x_mic; "ludo" -> R.drawable.x_heart
    else -> R.drawable.x_question
}

/** A crystal that floats a little while you use the phone, and rests with the light. */
@Composable
fun Crystal(art: Int, modifier: Modifier = Modifier, phase: Float = 0f, dim: Boolean = false) {
    val clock = rememberSlowSeconds()
    Image(painterResource(art), null, modifier.graphicsLayer {
        val u = (1f - kotlin.math.cos((clock.floatValue + phase) * 0.8976f)) / 2f
        translationY = -5f * density * u; rotationZ = 1.6f * u; alpha = if (dim) 0.4f else 1f
    })
}

/** An emoji that bobs and sways gently, like it's alive. */
@Composable
fun BobEmoji(emoji: String, size: TextUnit, modifier: Modifier = Modifier, phase: Float = 0f, still: Boolean = false) {
    val clock = rememberSlowSeconds()
    Text(emoji, fontSize = size, lineHeight = size * 1.2f, modifier = modifier.graphicsLayer {
        if (!still) {
            val t = clock.floatValue + phase
            translationY = sin(t * 2.1f) * 4f * density
            rotationZ = sin(t * 1.4f) * 5f
        }
    })
}

/** A game: glass between the two lights, its crystal above and its name below. */
@Composable
fun GameTile(name: String, art: Int, modifier: Modifier = Modifier, sub: String = "", done: Boolean = false, artSize: Dp = 150.dp, phase: Float = 0f, pad: Dp = 18.dp, onClick: () -> Unit) {
    Box(modifier.pressable(enabled = !done, onClick = onClick).lit(30.dp)) {
        Crystal(art, Modifier.align(Alignment.TopEnd).offset(x = if (artSize > 130.dp) 8.dp else (-8).dp, y = if (artSize > 130.dp) 2.dp else 8.dp).size(artSize), phase, dim = done)
        Column(Modifier.align(Alignment.BottomStart).padding(pad)) {
            Text(name, style = T.head.copy(fontSize = 17.sp), color = if (done) Ink2 else Ivory)
            if (sub.isNotEmpty()) Text(sub, style = T.small, color = Ink3, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** A slim glowing progress line (game rounds). */
@Composable
fun GlowBar(value: Float, modifier: Modifier = Modifier) {
    val v by androidx.compose.animation.core.animateFloatAsState(value.coerceIn(0f, 1f), androidx.compose.animation.core.tween(500), label = "bar")
    Canvas(modifier.fillMaxWidth().height(14.dp)) { neonLine(v, thumb = false) }
}

/** The song / movie position: a glowing line you can tap or drag. */
@Composable
fun NeonSeek(value: Float, onDrag: (Float) -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier, thumb: Boolean = true) {
    val drag by rememberUpdatedState(onDrag)
    val done by rememberUpdatedState(onDone)
    Canvas(
        modifier.fillMaxWidth().height(34.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(0f, 1f), 0f..1f)
                setProgress { t -> drag(t.coerceIn(0f, 1f)); done(); true }
            }
            .pointerInput(Unit) { detectTapGestures { o -> drag((o.x / size.width).coerceIn(0f, 1f)); done() } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(onDragEnd = { done() }, onDragCancel = { done() }) { ch, _ -> ch.consume(); drag((ch.position.x / size.width).coerceIn(0f, 1f)) }
            },
    ) { neonLine(value.coerceIn(0f, 1f), thumb = thumb) }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.neonLine(v: Float, thumb: Boolean) {
    val h = 5.dp.toPx(); val y = size.height / 2; val r = CornerRadius(h, h)
    drawRoundRect(HomePal.surf3, Offset(0f, y - h / 2), Size(size.width, h), r)
    val w = size.width * v
    if (w > 1f) {
        drawRoundRect(Brush.horizontalGradient(listOf(Gold, Rose), 0f, size.width), Offset(0f, y - h / 2), Size(w, h), r)
    }
    if (thumb) {
        val x = w.coerceIn(8.dp.toPx(), size.width - 8.dp.toPx())
        drawCircle(Ivory, 8.dp.toPx(), Offset(x, y))
    }
}
