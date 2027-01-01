package app.xoolo.arcade.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.xoolo.arcade.R
import app.xoolo.arcade.core.userText
import app.xoolo.arcade.data.Snap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/** Opens the snap camera from anywhere (Chat's camera button). */
object SnapCam { val open = mutableStateOf(false) }

private class Sticker(val emoji: String, x: Float, y: Float) { var x by mutableStateOf(x); var y by mutableStateOf(y) }

private val EMOJIS = listOf("❤️", "🔥", "😘", "🥰", "😂", "🙈", "😍", "💋", "🌹", "✨", "🥺", "😴", "☕", "🍕", "👀", "💯")

/**
 * Snap camera, like Snapchat: full-screen camera → write a caption, drop emojis (drag them anywhere) →
 * send as a view-once snap (default) or keep it in the chat.
 */
@Composable
fun SnapCamera(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }
    var front by remember { mutableStateOf(false) }
    var shot by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    val controller = remember { LifecycleCameraController(ctx).apply { setEnabledUseCases(CameraController.IMAGE_CAPTURE) } }
    DisposableEffect(owner, granted) {
        if (granted) runCatching { controller.bindToLifecycle(owner) }
        onDispose { runCatching { controller.unbind() } }
    }
    LaunchedEffect(front) { controller.cameraSelector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA }
    var boxW by remember { mutableStateOf(1) }; var boxH by remember { mutableStateOf(1) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val b = runCatching { app.xoolo.arcade.data.Images.shrink(ctx, uri, 2000, 6_000_000, 92).let { r -> android.graphics.BitmapFactory.decodeByteArray(r.bytes, 0, r.bytes.size) } }.getOrNull()
            if (b != null) shot = cropTo(b, boxW, boxH) else nav.toast("Couldn’t open that photo")
        }
    }
    BackHandler { if (shot != null) shot = null else onClose() }
    NoLight()

    Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { } }) {
        val s = shot
        if (s == null) {
            // ---- the camera ----
            if (granted) AndroidView(factory = { c -> PreviewView(c).apply { scaleType = PreviewView.ScaleType.FILL_CENTER; this.controller = controller } },
                modifier = Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onDoubleTap = { front = !front }) })
            else Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${app.xoolo.arcade.BuildConfig.APP_NAME} needs the camera for snaps", style = TD.title, color = Color.White, textAlign = TextAlign.Center)
                Spacer(Modifier.height(14.dp))
                XButton("Allow camera", primary = true) { ask.launch(Manifest.permission.CAMERA) }
            }
            Box(Modifier.fillMaxSize().onSizeChanged { boxW = it.width; boxH = it.height })
            CamBtn(Icons.Rounded.Close, "Close", Modifier.align(Alignment.TopStart).statusBarsPadding().padding(14.dp), onClose)
            CamBtn(Icons.Rounded.FlipCameraAndroid, "Flip camera", Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(14.dp)) { front = !front }
            Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 34.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                CamBtn(Icons.Rounded.Photo, "From your photos") { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                // the shutter
                Box(Modifier.size(84.dp).clip(CircleShape).border(5.dp, Color.White, CircleShape).padding(8.dp).clip(CircleShape)
                    .background(if (busy) Pink else Color.White.copy(alpha = 0.2f)).pressable(enabled = granted && !busy) {
                        busy = true
                        controller.takePicture(ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageCapturedCallback() {
                            override fun onCaptureSuccess(image: ImageProxy) {
                                val rot = image.imageInfo.rotationDegrees
                                val raw = runCatching { image.toBitmap() }.getOrNull()
                                image.close()
                                busy = false
                                if (raw == null) { nav.toast("Couldn’t take the photo"); return }
                                val m = Matrix().apply { postRotate(rot.toFloat()); if (front) postScale(-1f, 1f) }
                                val upright = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
                                shot = cropTo(upright, boxW, boxH)
                            }
                            override fun onError(exception: ImageCaptureException) { busy = false; nav.toast("Couldn’t take the photo") }
                        })
                    })
                Spacer(Modifier.size(48.dp))
            }
            Text("Double-tap to flip", style = TD.small, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp))
        } else {
            SnapEditor(s, onBack = { shot = null }, onSent = onClose)
        }
    }
}

@Composable
private fun SnapEditor(photo: Bitmap, onBack: () -> Unit, onSent: () -> Unit) {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val d = LocalDensity.current
    var caption by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    var capY by remember { mutableStateOf(0.62f) }
    val stickers = remember { mutableStateListOf<Sticker>() }
    var tray by remember { mutableStateOf(false) }
    var once by remember { mutableStateOf(true) }
    var sending by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(editing) { if (editing) runCatching { focus.requestFocus() } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val W = constraints.maxWidth.toFloat(); val H = constraints.maxHeight.toFloat()
        Image(photo.asImageBitmap(), null, Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { o -> if (!editing) { capY = (o.y / H).coerceIn(0.1f, 0.9f); editing = true } else editing = false } }, contentScale = ContentScale.FillBounds)
        // the caption bar (drag it up or down)
        if (caption.isNotEmpty() || editing) {
            Box(Modifier.offset { IntOffset(0, (capY * H - with(d) { 22.dp.toPx() }).roundToInt()) }.fillMaxWidth().background(Color.Black.copy(alpha = 0.55f))
                .pointerInput(Unit) { detectDragGestures { ch, a -> ch.consume(); capY = (capY + a.y / H).coerceIn(0.08f, 0.92f) } }
                .padding(horizontal = 14.dp, vertical = 9.dp)) {
                if (editing) BasicTextField(caption, { caption = it.take(80) }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
                    textStyle = CT.body.copy(color = Color.White, fontSize = 18.sp, textAlign = TextAlign.Center), cursorBrush = SolidColor(Pink),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { editing = false }))
                else Text(caption, style = CT.body.copy(fontSize = 18.sp), color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().pressable { editing = true })
            }
        }
        // emojis: drag to move, long-press to remove
        for (st in stickers) {
            Text(st.emoji, fontSize = 56.sp, modifier = Modifier.offset { IntOffset((st.x * W - with(d) { 34.dp.toPx() }).roundToInt(), (st.y * H - with(d) { 38.dp.toPx() }).roundToInt()) }
                .pointerInput(st) {
                    detectDragGestures { ch, a -> ch.consume(); st.x = (st.x + a.x / W).coerceIn(0.03f, 0.97f); st.y = (st.y + a.y / H).coerceIn(0.05f, 0.95f) }
                }
                .pointerInput(st) { detectTapGestures(onLongPress = { stickers.remove(st) }) })
        }
        // top: close, text, emojis
        CamBtn(Icons.Rounded.Close, "Discard", Modifier.align(Alignment.TopStart).statusBarsPadding().padding(14.dp), onBack)
        Column(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CamBtn(Icons.Rounded.TextFields, "Add text") { editing = true }
            Box(Modifier.size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)).pressable { tray = !tray }, contentAlignment = Alignment.Center) { Text("😀", fontSize = 24.sp) }
        }
        if (tray) Row(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 80.dp, start = 12.dp, end = 12.dp).clip(RoundedCornerShape(24.dp)).background(Color.Black.copy(alpha = 0.6f))
            .horizontalScroll(rememberScrollState()).padding(8.dp)) {
            for (e in EMOJIS) Text(e, fontSize = 32.sp, modifier = Modifier.clip(CircleShape).pressable { stickers.add(Sticker(e, 0.5f, 0.42f)); tray = false }.padding(6.dp))
        }
        // bottom: view once / keep, send
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().imePadding().navigationBarsPadding().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.clip(RoundedCornerShape(999.dp)).background(Color.Black.copy(alpha = 0.55f)).border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(999.dp)).pressable { once = !once }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (once) "①" else "∞", style = CT.head, color = if (once) PinkSoft else Color.White); Spacer(Modifier.width(8.dp))
                Text(if (once) "View once" else "Keep in chat", style = CT.caption, color = Color.White)
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.clip(RoundedCornerShape(999.dp)).background(Gold0).pressable(enabled = !sending) {
                sending = true; editing = false
                scope.launch {
                    try {
                        val (jpeg, w, h) = withContext(Dispatchers.Default) { render(ctx, photo, caption, capY, stickers.map { Triple(it.emoji, it.x, it.y) }) }
                        if (Snap.send(nav.conn, jpeg, w, h, once)) { nav.toast(if (once) "Snap sent 🔥" else "Sent 🔥"); onSent() } else { nav.toast("Couldn’t send. Try again."); sending = false }
                    } catch (e: Exception) { nav.toast(e.userText()); sending = false }
                }
            }.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (sending) "Sending…" else "Send", style = CT.head, color = InkRed); Spacer(Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Rounded.Send, null, tint = InkRed, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun CamBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)).pressable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(24.dp))
    }
}

/** Crop the photo to the screen's shape (like Snapchat, the snap fills the screen). */
private fun cropTo(b: Bitmap, w: Int, h: Int): Bitmap {
    if (w <= 1 || h <= 1) return b
    val target = w.toFloat() / h
    val cur = b.width.toFloat() / b.height
    return if (cur > target) { val nw = (b.height * target).toInt(); Bitmap.createBitmap(b, (b.width - nw) / 2, 0, nw, b.height) }
    else { val nh = (b.width / target).toInt(); Bitmap.createBitmap(b, 0, (b.height - nh) / 2, b.width, nh) }
}

/** Draws the caption and emojis into the photo and makes a JPEG (max 1440 px). */
private fun render(ctx: android.content.Context, src: Bitmap, caption: String, capY: Float, stickers: List<Triple<String, Float, Float>>): Triple<ByteArray, Int, Int> {
    val scale = minOf(1f, 1440f / maxOf(src.width, src.height))
    val w = (src.width * scale).toInt().coerceAtLeast(1); val h = (src.height * scale).toInt().coerceAtLeast(1)
    val out = Bitmap.createScaledBitmap(src, w, h, true).copy(Bitmap.Config.ARGB_8888, true)
    val c = android.graphics.Canvas(out)
    if (caption.isNotBlank()) {
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE; textSize = w * 0.048f; textAlign = Paint.Align.CENTER
            typeface = runCatching { androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.mona_strong) }.getOrNull()
        }
        val barH = tp.textSize * 2.0f; val cy = capY * h
        c.drawRect(RectF(0f, cy - barH / 2, w.toFloat(), cy + barH / 2), Paint().apply { color = android.graphics.Color.argb(140, 0, 0, 0) })
        c.drawText(caption, w / 2f, cy - (tp.descent() + tp.ascent()) / 2, tp)
    }
    val ep = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = w * 0.15f; textAlign = Paint.Align.CENTER }
    for ((e, x, y) in stickers) c.drawText(e, x * w, y * h - (ep.descent() + ep.ascent()) / 2, ep)
    val bos = ByteArrayOutputStream(); out.compress(Bitmap.CompressFormat.JPEG, 82, bos)
    return Triple(bos.toByteArray(), w, h)
}
