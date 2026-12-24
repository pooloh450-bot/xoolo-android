package app.xoolo.arcade.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.xoolo.arcade.R
import app.xoolo.arcade.Xoolo
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The chat's backgrounds. Each one brings its own bubble colours, so the words are always easy to read.
 * The choice stays on this phone; your own photo is kept inside the app and is never sent anywhere.
 */
class ChatLook(
    val id: String, val name: String, val ground: Color, val picture: Int?, val doodle: Color?,
    val mine: Color, val mineInk: Color, val hers: Color, val hersInk: Color, val words: Color, val box: Color,
)

object ChatLooks {
    val all = listOf(
        ChatLook("lights", "Two lights", Night, null, null, Color(0xFFFFC35A), GoldInk, Color(0xFF541537), RoseInk, Ivory, Color(0xFF1D1020)),
        ChatLook("lanterns", "Lanterns", Color(0xFF07060F), R.drawable.chat_lanterns, null, Color(0xFFFFC58A), Color(0xFF2A1206), Color(0xFF2C2548), Color(0xFFF6F0FF), Color(0xFFF6F0FF), Color(0xFF1B1730)),
        ChatLook("sky", "Pink sky", Color(0xFF210A26), R.drawable.chat_sky, null, Color(0xFFFFF3F0), Color(0xFF4A0A2C), Color(0xFF5B1546), Color(0xFFFFEFF4), Color(0xFFFFF3F6), Color(0xFF3B1036)),
        ChatLook("blush", "Blush", Color(0xFFFBE1DD), null, Color(0xFFEDBDB9), Color(0xFFC2264F), Color.White, Color.White, Color(0xFF3D0B1C), Color(0xFF5A1026), Color.White),
        ChatLook("midnight", "Midnight", Color(0xFF0C1730), null, Color(0xFF1D2E55), Color(0xFF8FB8FF), Color(0xFF08122A), Color(0xFF1F3056), Color(0xFFEDF3FF), Color(0xFFEDF3FF), Color(0xFF182747)),
        ChatLook("own", "Your photo", Color(0xFF1A0A12), null, null, Color(0xFFFF9DB0), Color(0xFF34050F), Color(0xFF241820), Color(0xFFFFF1EC), Color.White, Color(0xFF241820)),
    )
    /** Counts up when the choice or your own photo changes, so the chat redraws. */
    val version = mutableIntStateOf(0)
    fun photo(ctx: android.content.Context) = File(ctx.filesDir, "chat-background.jpg")
    fun now(ctx: android.content.Context): ChatLook {
        version.intValue
        val l = all.firstOrNull { it.id == Xoolo.prefs.chatLook } ?: all[0]
        return if (l.id == "own" && !photo(ctx).exists()) all[0] else l
    }
    /** The app's own look: the two lights are the background. */
    fun plain(ctx: android.content.Context) = now(ctx).id == "lights"
    fun choose(id: String) { Xoolo.prefs.chatLook = id; version.intValue++ }
}

/** The colours every part of the chat uses, made from the chosen background. */
fun ChatLook.pal(): Pal {
    if (id == "lights") return HomePal
    val light = id == "blush"
    return HomePal.copy(
        ink = ground, surf = hers, surf2 = box, surf3 = if (light) Color(0xFFF3CBC8) else words.copy(alpha = 0.22f).over(ground),
        line = words.copy(alpha = 0.10f), line2 = words.copy(alpha = 0.18f), text = words, text2 = words.copy(alpha = 0.86f), text3 = words.copy(alpha = 0.76f),
        accent = mine, accentInk = mineInk, grad = SolidColor(mine), bad = if (light) Color(0xFFB3123B) else Color(0xFFFFA093), good = if (light) Color(0xFF1B7F4B) else Color(0xFF9FE3B4),
    )
}
private fun Color.over(b: Color) = Color(red * alpha + b.red * (1 - alpha), green * alpha + b.green * (1 - alpha), blue * alpha + b.blue * (1 - alpha))

private val DOODLES = listOf(
    "M12 20S3 14 3 8.5A4.8 4.8 0 0 1 12 6a4.8 4.8 0 0 1 9 2.5C21 14 12 20 12 20z", "M15 3a9 9 0 1 0 6 13A9.5 9.5 0 0 1 15 3z", "M3 6h18v13H3zM3 7l9 7 9-7",
    "M9 18V5l11-2v12M9 18a3 3 0 1 1-6 0 3 3 0 0 1 6 0zM20 15a3 3 0 1 1-6 0 3 3 0 0 1 6 0z", "M12 3l2.6 6 6.4 0.5-5 4.2 1.6 6.3L12 16.5 6.4 20 8 13.7 3 9.5 9.4 9z",
    "M4 8h13v6a5 5 0 0 1-5 5H9a5 5 0 0 1-5-5zM17 9h2a2.5 2.5 0 0 1 0 5h-2M8 5c0-2 2-1 2-3M12 5c0-2 2-1 2-3",
)

@Composable
fun ChatBackground(look: ChatLook, modifier: Modifier = Modifier, small: Boolean = false) {
    val ctx = LocalContext.current
    if (look.id == "lights") { // the light itself is behind the chat; only the little preview draws it
        if (small) Box(modifier.background(Night).background(Brush.radialGradient(listOf(Color(0x66EF3F7D), Color.Transparent), androidx.compose.ui.geometry.Offset(0f, 120f), 260f)).background(Brush.radialGradient(listOf(Color(0x59FFA23C), Color.Transparent), androidx.compose.ui.geometry.Offset(300f, 420f), 280f)))
        return
    }
    Box(modifier.background(look.ground)) {
        if (look.picture != null) Image(painterResource(look.picture), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (look.doodle != null) {
            val paths = remember { DOODLES.map { PathParser().parsePathString(it).toPath() } }
            Canvas(Modifier.fillMaxSize()) {
                val u = if (small) 0.5f * density else density; val cell = 62f * u
                val cols = (size.width / cell).toInt() + 2; val rows = (size.height / cell).toInt() + 1
                for (y in 0 until rows) for (x in 0 until cols) {
                    withTransform({
                        translate(x * cell + (y % 2) * 30f * u - 20f * u, y * cell + 12f * u); rotate(((x * 53 + y * 97) % 60 - 30).toFloat(), androidx.compose.ui.geometry.Offset(12f * u, 12f * u))
                        val s = u * (1.05f + ((x + y) % 3) * 0.2f); scale(s, s, androidx.compose.ui.geometry.Offset.Zero)
                    }) { drawPath(paths[(x * 5 + y * 7) % paths.size], look.doodle, style = Stroke(1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
                }
            }
        }
        if (look.id == "own") {
            val v = ChatLooks.version.intValue
            var bmp by remember { mutableStateOf<ImageBitmap?>(null) }
            LaunchedEffect(v) { bmp = withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(ChatLooks.photo(ctx).path)?.asImageBitmap() }.getOrNull() } }
            bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        // a shade at the top and bottom keeps the words there clear
        if (look.picture != null || look.id == "own") Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to look.ground.copy(alpha = 0.82f), 0.24f to look.ground.copy(alpha = if (look.id == "own") 0.25f else 0.08f), 0.62f to look.ground.copy(alpha = if (look.id == "own") 0.25f else 0f), 1f to look.ground.copy(alpha = 0.72f))))
        else if (!small) Box(Modifier.fillMaxWidth().height(190.dp).background(Brush.verticalGradient(0f to look.ground, 0.68f to look.ground, 1f to look.ground.copy(alpha = 0f))))
    }
}

/** Pick a background. [onPhoto] opens the phone's own pictures. */
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatLookSheet(now: ChatLook, onPhoto: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    ModalBottomSheet(onDismissRequest = onClose, containerColor = Garnet) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 18.dp)) {
            Text("Chat background", style = T.title, modifier = Modifier.padding(horizontal = 20.dp))
            Text("Only on this phone. My love can choose another one.", style = T.caption, color = HomePal.text3, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (l in ChatLooks.all) {
                    val has = l.id != "own" || ChatLooks.photo(ctx).exists()
                    Column(Modifier.width(112.dp).pressable { if (l.id == "own") onPhoto() else ChatLooks.choose(l.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.border(3.dp, if (now.id == l.id) Ivory else Color.Transparent, RoundedCornerShape(26.dp)).padding(5.dp).size(102.dp, 180.dp).clip(RoundedCornerShape(21.dp))) {
                            ChatBackground(l, Modifier.fillMaxSize(), small = true)
                            if (has) {
                                Box(Modifier.offset(9.dp, 82.dp).size(58.dp, 23.dp).clip(RoundedCornerShape(12.dp)).background(if (l.id == "lights") RoseFill else SolidColor(l.hers)))
                                Box(Modifier.offset(43.dp, 110.dp).size(50.dp, 23.dp).clip(RoundedCornerShape(12.dp)).background(if (l.id == "lights") GoldFill else SolidColor(l.mine)))
                                Box(Modifier.offset(25.dp, 138.dp).size(68.dp, 23.dp).clip(RoundedCornerShape(12.dp)).background(if (l.id == "lights") GoldFill else SolidColor(l.mine)))
                            } else Icon(Icons.Rounded.PhotoLibrary, null, tint = Ivory, modifier = Modifier.align(Alignment.Center).size(36.dp))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(l.name, style = T.caption.copy(fontWeight = FontWeight.Bold), color = Ivory)
                    }
                }
            }
        }
    }
}
