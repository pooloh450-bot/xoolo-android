package app.xoolo.arcade.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.xoolo.arcade.R
import app.xoolo.arcade.Xoolo
import app.xoolo.arcade.core.ConnState
import app.xoolo.arcade.core.jo
import app.xoolo.arcade.data.Content
import kotlinx.serialization.json.JsonObject

/* The Games page, drawn exactly like OnlyUs: its purple, its lights, its letters and its rows. */

private val Plum = Color(0xFF21091A)
private val ONight = Color(0xFF17101D)
private val Cream = Color(0xFFFFF4EE)
private val Surf = Color(0xFF2E1430)
private val Surf2 = Color(0xFF3A1A3C)
private val Big = FontFamily(Font(R.font.ou_big, FontWeight.Normal))
private val Text4 = FontFamily(Font(R.font.ou_regular, FontWeight.Normal), Font(R.font.ou_medium, FontWeight.Medium), Font(R.font.ou_semibold, FontWeight.SemiBold), Font(R.font.ou_bold, FontWeight.Bold))
private val Title = TextStyle(fontFamily = Big, fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = (-0.8).sp, color = Cream)
private val Head = TextStyle(fontFamily = Text4, fontWeight = FontWeight.Bold, fontSize = 17.5.sp, lineHeight = 22.sp, color = Cream)
private val Body = TextStyle(fontFamily = Text4, fontSize = 15.sp, lineHeight = 21.sp, color = Cream.copy(alpha = 0.85f))
private val Caption = TextStyle(fontFamily = Text4, fontWeight = FontWeight.Medium, fontSize = 12.5.sp, lineHeight = 17.sp, color = Cream.copy(alpha = 0.85f))

/** One of our tables: its picture, its name, one short line and three shades of its colour (left, right, the edge below). */
internal class Row5(val id: String, val pic: Int, val name: String, val line: String, val a: Long, val b: Long, val c: Long)
internal val ROWS = listOf(
    Row5("ludo", R.drawable.row_ludo, "Ludo", "40 dice, 24 stones", 0xFFF2506A, 0xFFC01742, 0xFF7D0A2A),
    Row5("jackaroo", R.drawable.row_jackaroo, "Jackaroo", "Complex or Basic", 0xFF9A5BEA, 0xFF5F22B8, 0xFF3A0F7C),
    Row5("turub", R.drawable.row_turub, "Turub", "Most cards wins", 0xFF3F97EA, 0xFF1757B4, 0xFF0A2F70),
    Row5("shax", R.drawable.row_shax, "Shax", "Three in a row", 0xFFF7AC35, 0xFFD86C12, 0xFF8A3D05),
    Row5("pool", R.drawable.row_pool, "8 Ball", "Pot the black last", 0xFF2BBFC9, 0xFF0B7285, 0xFF04414F),
    Row5("domino", R.drawable.row_domino, "Dominoes", "1 against 1, or a team", 0xFF1FB981, 0xFF08754F, 0xFF034430),
)
private val Go = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

/** Our purple with its light behind the upper half. Drawn once. */
@Composable
internal fun OnlyBackdrop(modifier: Modifier) = Canvas(modifier) {
    drawRect(Plum)
    val rx = size.width * 0.8f; val ry = size.height * 0.6f; val c = Offset(size.width / 2, size.height * 0.35f)
    withTransform({ scale(1f, ry / rx, c) }) { drawRect(Brush.radialGradient(0f to Color(0xFF4B0F33), 0.75f to Plum, center = c, radius = rx), Offset(-size.width, -size.height * 3), Size(size.width * 3, size.height * 8)) }
}

@Composable
internal fun OnlyTitle(text: String) {
    Box(Modifier.fillMaxWidth()) {
        Garland(Modifier.fillMaxWidth().height(112.dp))
        Text(text, style = Title.copy(fontSize = 44.sp, lineHeight = 48.sp, brush = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFFFD9A0)))), modifier = Modifier.align(Alignment.TopCenter).padding(top = 62.dp))
    }
}

@Composable
internal fun OnlyHere(text: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFF86E8B8))); Spacer(Modifier.width(6.dp))
    Text(text, style = Caption)
}

@Composable
internal fun OnlySection(text: String, modifier: Modifier = Modifier, right: String = "") = Row(modifier.fillMaxWidth().padding(top = 22.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(text, style = Head, modifier = Modifier.weight(1f))
    if (right.isNotEmpty()) Text(right, style = Caption)
}

/** The rows. A heart keeps a game at the top, remembered on this phone. */
@Composable
internal fun GameRows(modifier: Modifier, open: (String) -> Unit) {
    val prefs = Xoolo.prefs.p
    var fav by remember { mutableStateOf((prefs.getString("gameFavs", "") ?: "").split(",").filter { f -> ROWS.any { it.id == f } }) }
    val order = ROWS.sortedBy { it.id !in fav }
    Box(modifier.fillMaxWidth().padding(top = 26.dp).height(116.dp * ROWS.size - 8.dp)) {
        ROWS.forEach { g -> key(g.id) {
            val y by animateDpAsState(116.dp * order.indexOf(g), tween(380, easing = Go), label = "row")
            GameRow(g, g.id in fav, Modifier.offset { IntOffset(0, y.roundToPx()) }, onHeart = {
                fav = if (g.id in fav) fav - g.id else fav + g.id; prefs.edit().putString("gameFavs", fav.joinToString(",")).apply()
            }) { open(g.id) }
        } }
    }
}

@Composable
private fun GameRow(g: Row5, fav: Boolean, modifier: Modifier, onHeart: () -> Unit, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val sink by animateDpAsState(if (down) 4.dp else 0.dp, tween(if (down) 80 else 220, easing = Go), label = "sink")
    val buzz = Haptic()
    Box(modifier.fillMaxWidth().height(99.dp)) {
        Box(Modifier.fillMaxWidth().padding(top = 5.dp).height(94.dp).clip(shape).background(Color(g.c)))
        Box(Modifier.fillMaxWidth().height(94.dp).offset { IntOffset(0, sink.roundToPx()) }) {
            Row(Modifier.fillMaxSize().clip(shape).background(Brush.horizontalGradient(listOf(Color(g.a), Color(g.b)))).drawWithContent { drawContent(); drawRoundRect(Brush.verticalGradient(0f to Color(0x66FFFFFF), 0.06f to Color.Transparent), cornerRadius = CornerRadius(24.dp.toPx())) }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).fillMaxHeight().clickable(src, null, onClickLabel = "Play ${g.name}", role = Role.Button) { buzz(android.view.HapticFeedbackConstants.CONTEXT_CLICK); onOpen() }.padding(start = 128.dp, end = 6.dp), verticalArrangement = Arrangement.Center) {
                    Text(g.name, style = TextStyle(fontFamily = Text4, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 30.sp, letterSpacing = (-0.4).sp, shadow = Shadow(Color(g.c), Offset(0f, 5f), 0.1f)), color = Color(0xFFFFF4EE), maxLines = 1)
                    Text(g.line, style = Caption.copy(fontSize = 14.sp, lineHeight = 18.sp), color = Color(0xEBFFFFFF), maxLines = 2)
                }
                Box(Modifier.width(66.dp).fillMaxHeight().background(Color(0x22000000)).pressable(onClick = onHeart), contentAlignment = Alignment.Center) {
                    val pop by animateFloatAsState(if (fav) 1f else 0f, spring(dampingRatio = 0.45f, stiffness = 420f), label = "heart")
                    Icon(Icons.Rounded.Favorite, if (fav) "Don’t keep ${g.name} at the top" else "Keep ${g.name} at the top", tint = lerp(Color(0x4D000000), Color(0xFFFFE3E8), pop.coerceIn(0f, 1f)), modifier = Modifier.size(38.dp))
                    if (pop > 0.02f) Icon(Icons.Rounded.Favorite, null, tint = Color(0xFFE8254C), modifier = Modifier.graphicsLayer { scaleX = pop; scaleY = pop }.size(33.dp))
                }
            }
            Image(painterResource(g.pic), null, Modifier.align(Alignment.BottomStart).offset(x = (-2).dp, y = 1.dp).requiredSize(124.dp))
        }
    }
}

/** Strings of small gold lights along the top. Drawn once, nothing moves. */
@Composable
private fun Garland(modifier: Modifier) = Canvas(modifier) {
    val k = size.width / 412f; val gold = Brush.verticalGradient(listOf(Color(0xFFFFF0B8), Color(0xFFE3A53A)), 0f, 100f * k)
    fun at(x: Float, y: Float) = Offset(x * k, y * k)
    fun swag(x0: Float, y0: Float, x1: Float, y1: Float, s: Float, n: Int) { for (i in 0..n) { val t = i / n.toFloat(); drawCircle(gold, (if (i % 4 == 0) 2f else 1.15f) * k, at(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t + s * 4 * t * (1 - t))) } }
    fun star(x: Float, y: Float, r: Float) {
        var h = 0f; while (h < y - r - 2) { drawCircle(gold, 0.9f * k, at(x, h)); h += 5f }
        val p = Path()
        for (i in 0 until 16) { val a = i * Math.PI / 8 - Math.PI / 2; val q = if (i % 2 == 1) r * 0.72f else r; val o = at(x + (Math.cos(a) * q).toFloat(), y + (Math.sin(a) * q).toFloat()); if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y) }
        p.close(); drawPath(p, gold); drawCircle(Color(0xFF5C1A55), r * 0.42f * k, at(x, y)); drawCircle(gold, r * 0.2f * k, at(x, y))
    }
    swag(-10f, 8f, 140f, -4f, 42f, 34); swag(272f, -4f, 422f, 8f, 42f, 34); swag(96f, -6f, 316f, -6f, 30f, 44); star(44f, 84f, 13f); star(368f, 84f, 13f); star(86f, 58f, 8f); star(326f, 58f, 8f)
}

private val Blocks = listOf(Color(0xFFFF9D45), Color(0xFFD8BCFF), Color(0xFFFF8E7C), Color(0xFFFFD27A), Color(0xFF9BE6C6))

/** A game card: one strong colour, fat letters, its emoji floating in the corner. */
@Composable
internal fun OnlyTile(emoji: String, name: String, sub: String, theme: Int, modifier: Modifier = Modifier, phase: Float = 0f, done: Boolean = false, button: String? = null, emojiSize: TextUnit = 56.sp, onClick: () -> Unit) {
    val c = Blocks[((phase * 10).toInt() + theme) % Blocks.size]
    val ink = if (done) Cream.copy(alpha = 0.85f) else Color(0xFF2A0730)
    Box(modifier.pressable(enabled = !done, onClick = onClick).clip(RoundedCornerShape(30.dp)).background(if (done) Surf2 else c)) {
        BobEmoji(emoji, emojiSize, Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 12.dp).graphicsLayer { alpha = if (done) 0.45f else 1f }, phase, still = done)
        Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 12.dp, bottom = 15.dp)) {
            Text(name, style = TextStyle(fontFamily = Big, fontSize = 20.sp, lineHeight = 24.sp), color = ink, maxLines = 3)
            if (sub.isNotEmpty()) Text(sub, style = Caption, color = ink.copy(alpha = 0.85f), maxLines = 2, modifier = Modifier.padding(top = 3.dp))
            if (button != null) Box(Modifier.padding(top = 10.dp).clip(RoundedCornerShape(999.dp)).background(ONight).padding(horizontal = 18.dp, vertical = 8.dp)) {
                Text(button, style = Caption.copy(fontWeight = FontWeight.Bold), color = Color(0xFFFBF7EE))
            }
        }
    }
}

@Composable
private fun Two(a: String, b: String, second: Boolean, g: Row5, onPick: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Surf2).padding(4.dp)) {
    listOf(a to false, b to true).forEach { (t, v) ->
        Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (second == v) Brush.horizontalGradient(listOf(Color(g.a), Color(g.b))) else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))).clickable { onPick(v) }.padding(vertical = 13.dp), contentAlignment = Alignment.Center) {
            Text(t, style = Head.copy(fontSize = 15.sp), color = Color(0xFFFFF4EE))
        }
    }
}

@Composable
private fun PlayButton(onClick: () -> Unit) = Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(999.dp)).background(Brush.linearGradient(listOf(Color(0xFFFFB05E), Color(0xFFFF9238)))).pressable(onClick = onClick).padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
    Text("Play together", style = Head.copy(fontSize = 15.sp), color = Color(0xFF3A1500))
}

/** How a table starts: its options, then one button. Your last choice is remembered on this phone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OnlyTableSheet(id: String, onPlay: (JsonObject?) -> Unit, onClose: () -> Unit) {
    val g = ROWS.firstOrNull { it.id == id } ?: return
    val prefs = Xoolo.prefs.p
    var basic by remember { mutableStateOf(prefs.getBoolean("jackBasic", false)) }
    var team by remember { mutableStateOf(prefs.getBoolean("team-$id", false)) }
    ModalBottomSheet(onDismissRequest = onClose, containerColor = Surf, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 22.dp).padding(bottom = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(g.pic), null, Modifier.size(104.dp)); Spacer(Modifier.width(12.dp))
                Column { Text(g.name, style = Title.copy(fontSize = 32.sp, lineHeight = 38.sp)); Text(g.line, style = Body) }
            }
            Spacer(Modifier.height(16.dp))
            if (id == "jackaroo") { Two("Complex", "Basic", basic, g) { basic = it }; Spacer(Modifier.height(10.dp)) }
            if (id == "jackaroo" || id == "domino") { Two("1 against 1", "One team", team, g) { team = it }; Spacer(Modifier.height(16.dp)) }
            PlayButton {
                prefs.edit().putBoolean("jackBasic", basic).putBoolean("team-$id", team).apply()
                val n = if (team) 4 else 2
                onPlay(when (id) { "jackaroo" -> jo("mode" to (if (basic) "basic" else "complex"), "n" to n); "domino" -> jo("n" to n); else -> null })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OnlyInfoSheet(id: String, onPlay: () -> Unit, onClose: () -> Unit) {
    val gi = Content.game(LocalContext.current, id) ?: return
    ModalBottomSheet(onDismissRequest = onClose, containerColor = Surf) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 22.dp).padding(bottom = 18.dp)) {
            BobEmoji(gi.emoji, 56.sp)
            Spacer(Modifier.height(6.dp))
            Text(gi.name, style = Title.copy(fontSize = 26.sp, lineHeight = 32.sp))
            Text(gi.tagline, style = Body)
            Spacer(Modifier.height(18.dp))
            PlayButton(onPlay)
        }
    }
}
