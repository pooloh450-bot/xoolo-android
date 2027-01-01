package app.xoolo.arcade.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.xoolo.arcade.R

/**
 * Two Lights (2.20). Gold is always him, rose is always her, both together means "together".
 * Every surface sits between them: lit from the left by his light, from the right by hers.
 * When she isn't here, her side of the whole app goes dark.
 */
data class Pal(
    val ink: Color, val surf: Color, val surf2: Color, val surf3: Color,
    val line: Color, val line2: Color,
    val text: Color, val text2: Color, val text3: Color,
    val accent: Color, val accentInk: Color, val accent2: Color,
    val gold: Color, val good: Color, val bad: Color,
    val grad: Brush, val neon: Boolean,
)

val Night = Color(0xFF07040B)
/** The dark set: for what lies over video, cameras, calls and games, and for the bottom bar. */
val Night0 = Color(0xFF07040B)
val Ivory0 = Color(0xFFFFF2EA)
val Ink20 = Color(0xADFFF0E8)
val Ink30 = Color(0x75FFF0E8)
val Gold0 = Color(0xFFFFC35A)
/** A white tile and a dark tile. */
val Tile = Color(0xFF251622)
val TileDark = Color(0xFF2B1928)
val Gold = Color(0xFFFFC35A)
val Gold2 = Color(0xFFF39A26)
val Rose = Color(0xFFFF7BA5)
val Rose2 = Color(0xFFEF3F7D)
val Ivory = Color(0xFFFFF2EA)
val Ink2 = Color(0xADFFF0E8)
val Ink3 = Color(0x75FFF0E8)
/** Dark words on a light button. */
val InkRed = Color(0xFF26060F)
/** A closed panel: sheets, menus, messages at the top. */
val Garnet = Color(0xFF1D0E1F)
val GarnetDeep = Night
/** Both lights at once, on the buttons that matter. */
val Both = Brush.linearGradient(0.04f to Color(0xFFFFC259), 0.46f to Color(0xFFFF9A76), 0.96f to Color(0xFFFF6D9F), start = Offset.Zero, end = Offset(Float.POSITIVE_INFINITY, 0f))

/** What he writes is gold, what she writes is rose, on both phones. */
val GoldFill = Brush.linearGradient(0f to Color(0xFFFFD481), 0.78f to Color(0xFFF7A636), start = Offset(Float.POSITIVE_INFINITY, 0f), end = Offset(0f, Float.POSITIVE_INFINITY))
val GoldInk = Color(0xFF2C1402)
val RoseFill = Brush.linearGradient(0f to Color(0xFF6B1C44), 0.70f to Color(0xFF45112E), start = Offset(Float.POSITIVE_INFINITY, 0f), end = Offset(0f, Float.POSITIVE_INFINITY))
val RoseInk = Color(0xFFFFEEF4)
fun personFill(him: Boolean) = if (him) GoldFill else RoseFill
fun personInk(him: Boolean) = if (him) GoldInk else RoseInk

val Neon = Pal(
    ink = Night, surf = Garnet, surf2 = Color(0x1AFFE8F2), surf3 = Color(0x2EFFE8F2),
    line = Color(0x1FFFE6EB), line2 = Color(0x38FFF0E8),
    text = Ivory, text2 = Ink2, text3 = Ink3,
    accent = Gold, accentInk = InkRed, accent2 = Rose,
    gold = Gold, good = Color(0xFF9FE3B4), bad = Color(0xFFFF8E86),
    grad = Both, neon = true,
)
val NeonDark = Pal(
    ink = Night0, surf = Color(0xFF1D0E1F), surf2 = Color(0x1AFFE8F2), surf3 = Color(0x2EFFE8F2),
    line = Color(0x1FFFE6EB), line2 = Color(0x38FFF0E8),
    text = Ivory0, text2 = Ink20, text3 = Ink30,
    accent = Gold0, accentInk = InkRed, accent2 = Rose,
    gold = Gold0, good = Color(0xFF9FE3B4), bad = Color(0xFFFF8E86),
    grad = Both, neon = true,
)
val Quiet = Neon

val LocalPal = staticCompositionLocalOf { Quiet }
val pal: Pal @Composable get() = LocalPal.current

/** Everything you read. */
val Figtree = FontFamily(
    Font(R.font.mona_text, FontWeight.Normal),
    Font(R.font.mona_medium, FontWeight.Medium),
    Font(R.font.mona_head, FontWeight.SemiBold),
    Font(R.font.mona_strong, FontWeight.Bold),
    Font(R.font.mona_bold, FontWeight.ExtraBold),
)
/** Titles: light and wide. */
val Cap = FontFamily(Font(R.font.mona_num, FontWeight.ExtraLight), Font(R.font.mona_wide, FontWeight.Light), Font(R.font.mona_wide_mid, FontWeight.Normal))
/** A title in the wide lettering. */
fun cap(size: Float, color: Color = Ivory, line: Float = size * 1.12f) = TextStyle(fontFamily = Cap, fontWeight = if (size >= 25f) FontWeight.Light else FontWeight.Normal, fontSize = size.sp, lineHeight = line.sp, letterSpacing = (if (size >= 25f) -0.022f else -0.015f).em, color = color)
/** Big numbers: the clocks, the dice, a score. */
fun num(size: Float, color: Color = Ivory) = TextStyle(fontFamily = Cap, fontWeight = FontWeight.ExtraLight, fontSize = size.sp, lineHeight = (size * 1.06f).sp, letterSpacing = (-0.035f).em, color = color)

fun capD(size: Float, color: Color = Ivory0, line: Float = size * 1.12f) = cap(size, color, line)
fun numD(size: Float, color: Color = Ivory0) = num(size, color)

/** Quick at first, soft at the end. */
val Out = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
/** A drawer that slides open. */
val Drawer = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

object T {
    val display = cap(29f)
    val title = cap(21f)
    val head = TextStyle(fontFamily = Figtree, color = Ivory, fontWeight = FontWeight.SemiBold, fontSize = 16.5.sp, lineHeight = 21.sp, letterSpacing = (-0.008f).em)
    val body = TextStyle(fontFamily = Figtree, color = Ivory, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 22.5.sp)
    val caption = TextStyle(fontFamily = Figtree, color = Ivory, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 19.sp)
    val small = TextStyle(fontFamily = Figtree, color = Ivory, fontWeight = FontWeight.Medium, fontSize = 12.5.sp, lineHeight = 16.sp)
    val button = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp)
}

/** The same lettering for dark places. */
object TD {
    val display = cap(29f, Ivory0)
    val title = cap(21f, Ivory0)
    val head = TextStyle(fontFamily = Figtree, color = Ivory0, fontWeight = FontWeight.SemiBold, fontSize = 16.5.sp, lineHeight = 21.sp, letterSpacing = (-0.008f).em)
    val body = TextStyle(fontFamily = Figtree, color = Ivory0, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 22.5.sp)
    val caption = TextStyle(fontFamily = Figtree, color = Ivory0, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 19.sp)
    val small = TextStyle(fontFamily = Figtree, color = Ivory0, fontWeight = FontWeight.Medium, fontSize = 12.5.sp, lineHeight = 16.sp)
    val button = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp)
}

@Composable
fun XTheme(p: Pal, content: @Composable () -> Unit) {
    val light = p.text.red < 0.5f
    val scheme = if (light) androidx.compose.material3.lightColorScheme(
        primary = p.accent, onPrimary = p.accentInk, secondary = p.accent2, background = p.ink, onBackground = p.text,
        surface = p.surf, onSurface = p.text, surfaceVariant = Color(0xFFF0E9DB), onSurfaceVariant = p.text2, outline = p.line2, error = p.bad,
        surfaceContainer = p.surf, surfaceContainerHigh = Tile, surfaceContainerHighest = Color(0xFFF0E9DB), surfaceContainerLow = p.surf, surfaceContainerLowest = p.ink,
    ) else darkColorScheme(
        primary = p.accent, onPrimary = p.accentInk, secondary = p.accent2, background = p.ink, onBackground = p.text,
        surface = p.surf, onSurface = p.text, surfaceVariant = Color(0xFF2A1528), onSurfaceVariant = p.text2, outline = p.line2, error = p.bad,
        surfaceContainer = p.surf, surfaceContainerHigh = Color(0xFF24121F), surfaceContainerHighest = Color(0xFF2E1829), surfaceContainerLow = p.surf, surfaceContainerLowest = p.ink,
    )
    val typo = Typography(
        bodyLarge = T.body, bodyMedium = T.body, bodySmall = T.caption, titleLarge = T.title, titleMedium = T.head, titleSmall = T.head,
        labelLarge = T.head.copy(fontSize = 15.sp), labelMedium = T.caption, labelSmall = T.small, headlineSmall = T.display,
    )
    CompositionLocalProvider(LocalPal provides p) { MaterialTheme(colorScheme = scheme, typography = typo, content = content) }
}
