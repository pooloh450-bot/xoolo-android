package app.xoolo.arcade.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

val XOOLO_WORD = Regex("\\bxoolo+\\b", RegexOption.IGNORE_CASE)
private val DADDY = Regex("\\bda+d+y+\\b", RegexOption.IGNORE_CASE)
private val MOMMY = Regex("\\b(mom+y+|mum+y+|mami+)\\b", RegexOption.IGNORE_CASE)
private val LOVE = Regex("\\b(i )?(love|luv) (you+|u+|yah?)\\b|\\bily\\b", RegexOption.IGNORE_CASE)
private val KISS = Regex("💋|😘|😚|😗|😙|\\b(kiss(es)?|mwa+h+)\\b", RegexOption.IGNORE_CASE)

/** Which sound a message carries, if any. */
fun chatFx(text: String): String? = when {
    XOOLO_WORD.containsMatchIn(text) -> "xoolo"
    DADDY.containsMatchIn(text) -> "daddy"
    MOMMY.containsMatchIn(text) -> "mommy"
    LOVE.containsMatchIn(text) -> "love"
    KISS.containsMatchIn(text) -> "kiss"
    else -> null
}

/** What floats up with the sound. */
fun fxRain(fx: String) = when (fx) { "kiss" -> "💋"; "love" -> "❤️"; "daddy" -> "🔥"; "mommy" -> "💕"; else -> null }

/** Her name: a golden glow round the screen, sparkles and the name itself, for four seconds, then nothing. */
@Composable
fun XooloAura(key: Long) {
    val time = remember(key) { mutableFloatStateOf(0f) }
    LaunchedEffect(key) {
        val start = withFrameNanos { it }
        while (time.floatValue < 4.2f) withFrameNanos { time.floatValue = (it - start) / 1_000_000_000f }
    }
    val t = time.floatValue
    if (t >= 4.2f) return
    val show = min(1f, t / 0.5f) * min(1f, (4.2f - t) / 0.9f)
    val stars = remember(key) { val r = java.util.Random(key); List(26) { floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat()) } }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        Canvas(Modifier.fillMaxSize()) {
            val breathe = 0.85f + 0.15f * sin(t * 2f * PI.toFloat())
            drawRect(Brush.radialGradient(0f to Color.Transparent, 0.55f to Color.Transparent, 0.82f to Color(0xFFFF7BA5).copy(alpha = 0.28f * show * breathe), 1f to Color(0xFFFFC35A).copy(alpha = 0.6f * show * breathe), center = center, radius = size.maxDimension * 0.62f))
            drawRect(Brush.radialGradient(listOf(Color(0xFF07040B).copy(alpha = 0.62f * show), Color.Transparent), center = center, radius = size.width * 0.6f))
        }
        for (s in stars) {
            val rise = (s[1] + t * (0.05f + 0.09f * s[2])) % 1f
            val blink = 0.55f + 0.45f * sin(t * (3f + 4f * s[3]) + s[0] * 9f)
            Text(if (s[3] > 0.66f) "💛" else if (s[3] > 0.33f) "✨" else "🤍", fontSize = (12 + 18 * s[2]).sp,
                modifier = Modifier.align(Alignment.TopStart).offset { IntOffset((s[0] * (w - 60f)).toInt(), ((1f - rise) * h).toInt()) }.graphicsLayer { alpha = show * blink })
        }
        Text("Xoolo", style = TextStyle(brush = Brush.verticalGradient(listOf(Color(0xFFFFF4D6), Color(0xFFFFC35A), Color(0xFFFF7BA5))), fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Bold, fontSize = 72.sp, lineHeight = 90.sp, shadow = Shadow(Color(0xFFFFC35A), Offset.Zero, 44f)),
            modifier = Modifier.graphicsLayer { val pop = min(1f, t / 0.7f); val k = 0.6f + 0.4f * (1f - (1f - pop) * (1f - pop)); scaleX = k; scaleY = k; alpha = show })
    }
}
