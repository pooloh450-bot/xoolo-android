package app.xoolo.arcade.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/**
 * Seconds since this appeared, ticking every frame. Our decorations run on this instead of Android's animation
 * settings, so they keep moving even when battery saver or "Remove animations" switches system animations off.
 */
@Composable
fun rememberSeconds(): androidx.compose.runtime.FloatState {
    val t = androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        val start = androidx.compose.runtime.withFrameNanos { it }
        while (true) androidx.compose.runtime.withFrameNanos { t.floatValue = (it - start) / 1_000_000_000f }
    }
    return t
}

/** The same garnet on every page. */
val HomePal = Neon

/** Her colour, used for soft edges and lights. */
val Pink = Rose
val PinkSoft = Color(0xFFFFC4D6)

/**
 * A neon equaliser: bars that dance while music plays and rest low when it's paused.
 * Decoration only (it doesn't claim to read the audio). [center] makes it peak in the middle (Home's mini player),
 * otherwise it's even across (the Music screen's sides).
 */
@Composable
fun Waveform(playing: Boolean, modifier: Modifier, bars: Int = 48, color: Color = Pink, center: Boolean = true) {
    val clock = rememberSeconds()
    Canvas(modifier) {
        val ph = (clock.floatValue * (2 * PI).toFloat() / 2.4f) % (2 * PI).toFloat()
        val gap = size.width / bars
        val bw = (gap * 0.42f).coerceAtLeast(1.5f)
        for (i in 0 until bars) {
            val x = gap * i + gap / 2
            val rel = (i - bars / 2f) / (bars / 2f)
            val env = if (center) exp(-rel * rel * 3.2f) else 0.55f + 0.45f * abs(sin(i * 0.7f))
            val wob = if (playing) 0.35f + 0.65f * abs(sin(ph * 2 + i * 0.55f) * sin(ph + i * 0.23f)) else 0.12f
            val h = (size.height * env * wob).coerceAtLeast(2f)
            val y0 = size.height - h
            // glow, then the bar
            drawLine(color.copy(alpha = 0.18f), Offset(x, y0), Offset(x, size.height), strokeWidth = bw * 3f, cap = StrokeCap.Round)
            drawLine(Brush.verticalGradient(listOf(PinkSoft, color), y0, size.height), Offset(x, y0), Offset(x, size.height), strokeWidth = bw, cap = StrokeCap.Round)
        }
    }
}

/** Frosted glass for cards over the aurora. */
val GlassFill = SolidColor(Color(0xF224121F))

/** Pink to violet for big text. */
val PinkText = Brush.horizontalGradient(listOf(Gold, Rose))

/** "Xoolo🔥 2.4 is ready → Update": appears on Home only when a newer version is waiting. */
@Composable
fun UpdateBanner(modifier: Modifier = Modifier) {
    val st by app.xoolo.arcade.update.Updater.state.collectAsState()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val show = st !is app.xoolo.arcade.update.Updater.State.Idle
    androidx.compose.animation.AnimatedVisibility(show, modifier, enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut()) {
        val shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
        val (title, sub, action) = when (val s = st) {
            is app.xoolo.arcade.update.Updater.State.Ready -> Triple("Update ready ✨", "${app.xoolo.arcade.BuildConfig.APP_NAME} ${s.name} · ${"%.1f".format(s.size / 1_048_576f)} MB", "Update")
            is app.xoolo.arcade.update.Updater.State.Allow -> Triple("One thing first", "Turn on “Allow from this source”, then come back", "Update")
            is app.xoolo.arcade.update.Updater.State.Downloading -> Triple("Downloading update…", "${(s.progress * 100).toInt()}%", "")
            is app.xoolo.arcade.update.Updater.State.Downloaded -> Triple("Update downloaded", if (app.xoolo.arcade.update.AutoUpdate.on && app.xoolo.arcade.update.AutoUpdate.can) "It installs by itself later, or tap Install" else "Tap Install to finish", "Install")
            is app.xoolo.arcade.update.Updater.State.Failed -> Triple("Update didn’t finish", s.message, "Retry")
            else -> Triple("", "", "")
        }
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().clip(shape).background(GlassFill).shine(shape, 2600).padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                androidx.compose.material3.Text(title, style = T.head, color = Color.White)
                androidx.compose.material3.Text(sub, style = T.caption, color = PinkSoft.copy(alpha = 0.8f), maxLines = 2)
                val s = st
                if (s is app.xoolo.arcade.update.Updater.State.Downloading) androidx.compose.material3.LinearProgressIndicator(progress = { s.progress }, Modifier.fillMaxWidth().padding(top = 6.dp).height(3.dp), color = Pink, trackColor = Color.White.copy(alpha = 0.1f))
            }
            if (action.isNotEmpty()) androidx.compose.foundation.layout.Box(
                Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(999.dp)).background(Both)
                    .pressable { app.xoolo.arcade.update.Updater.start(ctx) }
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            ) { androidx.compose.material3.Text(action, style = T.caption, color = InkRed) }
        }
    }
}

/** The chat's text styles (big enough to read without trying). */
object CT {
    private fun st(w: androidx.compose.ui.text.font.FontWeight, size: Float, lh: Float, ls: Float = 0f) =
        androidx.compose.ui.text.TextStyle(fontFamily = Figtree, fontWeight = w, fontSize = androidx.compose.ui.unit.TextUnit(size, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(lh, androidx.compose.ui.unit.TextUnitType.Sp), letterSpacing = androidx.compose.ui.unit.TextUnit(ls, androidx.compose.ui.unit.TextUnitType.Sp))
    val title = st(androidx.compose.ui.text.font.FontWeight.SemiBold, 20f, 24f)
    val head = st(androidx.compose.ui.text.font.FontWeight.SemiBold, 16.5f, 21f)
    val body = st(androidx.compose.ui.text.font.FontWeight.Normal, 16.5f, 22.5f)
    val caption = st(androidx.compose.ui.text.font.FontWeight.Medium, 14f, 19f)
    val small = st(androidx.compose.ui.text.font.FontWeight.Medium, 12.5f, 16f)
}

/** Emojis that fill the chat when sent on their own. */
val RAIN = setOf("❤️", "❤", "🔥", "😂", "😘", "🥰", "😍", "💋", "🌹", "🎉")

/** Emojis float up the screen for ~3 seconds (chat magic, a match, a win). Gone completely once finished. */
@Composable
fun EmojiRain(emoji: String, key: Long, modifier: Modifier) {
    val time = androidx.compose.runtime.remember(key) { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var over by androidx.compose.runtime.remember(key) { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(key) {
        val start = androidx.compose.runtime.withFrameNanos { it }
        while (time.floatValue < 3.8f) androidx.compose.runtime.withFrameNanos { time.floatValue = (it - start) / 1_000_000_000f }
        over = true
    }
    if (over) return
    val parts = androidx.compose.runtime.remember(key) {
        val r = java.util.Random(key)
        List(28) { floatArrayOf(r.nextFloat(), 0.9f + r.nextFloat() * 0.8f, 26f + r.nextFloat() * 26f, r.nextFloat() * 0.9f, (r.nextFloat() - 0.5f) * 0.12f) } // x, speed, size, delay, drift
    }
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val H = constraints.maxHeight.toFloat(); val W = constraints.maxWidth.toFloat()
        for (p in parts) {
            androidx.compose.material3.Text(emoji, fontSize = androidx.compose.ui.unit.TextUnit(p[2], androidx.compose.ui.unit.TextUnitType.Sp),
                modifier = Modifier.graphicsLayer {
                    val lt = (time.floatValue - p[3]).coerceAtLeast(0f)
                    val y = H * (1.05f - lt * p[1] * 0.45f)
                    translationX = W * (p[0] * 0.92f + p[4] * lt) + sin(lt * 4f + p[0] * 10f) * 18f
                    translationY = y
                    alpha = (if (lt < 0.3f) lt / 0.3f else 1f) * (if (y < H * 0.15f) (y / (H * 0.15f)).coerceIn(0f, 1f) else 1f) * ((3.7f - time.floatValue) / 0.5f).coerceIn(0f, 1f)
                    rotationZ = sin(lt * 3f + p[0] * 6f) * 18f
                })
        }
    }
}
