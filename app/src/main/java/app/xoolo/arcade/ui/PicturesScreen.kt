package app.xoolo.arcade.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.xoolo.arcade.core.ConnState
import app.xoolo.arcade.core.Logic
import app.xoolo.arcade.core.a
import app.xoolo.arcade.core.boolAt
import app.xoolo.arcade.core.l
import app.xoolo.arcade.core.objs
import app.xoolo.arcade.core.s
import app.xoolo.arcade.core.userText
import app.xoolo.arcade.core.Uploads
import app.xoolo.arcade.data.Images
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

/** Pictures: every photo you both added, newest first, grouped by month. Private: each one loads only with our room's key. */
@Composable
fun PicturesScreen(st: ConnState) {
    val p = pal
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf("all") }
    var viewer by remember { mutableStateOf<Int?>(null) }
    var upTotal by remember { mutableIntStateOf(0) }
    var upDone by remember { mutableIntStateOf(0) }
    var upFailed by remember { mutableIntStateOf(0) }
    var upErr by remember { mutableStateOf("") }
    var cur by remember { mutableFloatStateOf(0f) }
    val busy = upTotal > 0 && upDone + upFailed < upTotal
    val all = st.home.a("photos").objs().reversed()
    val list = all.filter { ph ->
        when (filter) { "fav" -> ph.a("fav").boolAt(st.seat); "mine" -> ph.s("by") == st.myRole; "theirs" -> ph.s("by") == st.partnerRole; else -> true }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            upTotal = uris.size; upDone = 0; upFailed = 0; upErr = ""
            for (u in uris) {
                cur = 0.3f
                try { val s = Images.forGallery(ctx, u); cur = 0.6f; Uploads(nav.conn).addPicture(s.bytes, s.w, s.h); upDone++ }
                catch (e: Exception) { upFailed++; upErr = if (e is app.xoolo.arcade.core.ApiError) e.userText() else e.message ?: "Upload failed" }
            }
            if (upDone > 0) nav.toast(if (upDone == 1) "Photo added ✓" else "$upDone photos added ✓")
            if (upFailed == 0) upTotal = 0
        }
    }
    val launchPick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    // month groups
    val groups = remember(list) { list.withIndex().groupBy { Logic.fmt(it.value.l("at"), "MMMM yyyy") }.toList() }

    PageScaffold("Pictures", nav.back, right = {
        Box(Modifier.size(44.dp).clip(CircleShape).pressable(enabled = !busy) { launchPick() }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Add pictures", tint = if (busy) p.text3 else p.text) }
    }) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("all" to "All ${all.size}", "fav" to "Favourites", "mine" to "By you", "theirs" to "By My love").forEach { (k, l) -> Pill(l, on = filter == k) { filter = k } }
        }
        if (upTotal > 0) Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            Row {
                Text(if (busy) "Adding ${minOf(upDone + upFailed + 1, upTotal)} of $upTotal…" else if (upFailed > 0) "$upFailed didn’t upload" else "Done", style = T.caption, color = p.text, modifier = Modifier.weight(1f))
                if (!busy) Text("Dismiss", style = T.caption, color = p.accent, modifier = Modifier.pressable { upTotal = 0 })
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(progress = { ((upDone + upFailed) + (if (busy) cur else 0f)) / upTotal }, modifier = Modifier.fillMaxWidth().height(3.dp), color = p.accent, trackColor = p.surf3)
            if (upErr.isNotEmpty() && !busy) Text(upErr, style = T.small, color = p.bad, modifier = Modifier.padding(top = 4.dp))
        }
        if (list.isEmpty()) {
            when (filter) {
                "fav" -> EmptyNote("No favourites yet", "Open a photo and tap the star to keep it here.")
                "all" -> EmptyNote("Your first photo goes here", "Photos you both add show up for both of you.") { XButton("Add a photo", primary = true) { launchPick() } }
                else -> EmptyNote("Nothing here yet", "Photos added by ${if (filter == "mine") "you" else "My love"} will show up here.")
            }
        } else LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((label, items) in groups) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "h-$label") {
                    Row(Modifier.padding(top = 16.dp, bottom = 6.dp, start = 4.dp)) { Text(label, style = T.head, color = p.text, modifier = Modifier.weight(1f)); Text("${items.size}", style = T.caption, color = p.text3) }
                }
                items(items, key = { it.value.s("pid") }) { (k, ph) ->
                    Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(18.dp)).pressable { viewer = k }) {
                        PrivateImage(nav.conn.photoUrl(ph.s("pid")), Modifier.fillMaxSize(), desc = ph.s("cap").ifEmpty { "Picture" })
                        if (ph.a("hearts").boolAt(0) || ph.a("hearts").boolAt(1)) Icon(Icons.Rounded.Favorite, null, tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(14.dp))
                        if (ph.a("fav").boolAt(st.seat)) Icon(Icons.Rounded.Star, null, tint = Color.White, modifier = Modifier.align(Alignment.TopStart).padding(5.dp).size(14.dp))
                    }
                }
            }
        }
    }
    viewer?.let { start -> PhotoViewer(st, list, start) { viewer = null } }
}

/** Full-screen photos: swipe, pinch to zoom, heart, favourite, and delete (only your own). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoViewer(st: ConnState, list: List<JsonObject>, start: Int, onClose: () -> Unit) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    BackHandler { onClose() }
    if (list.isEmpty()) { onClose(); return }
    val pager = rememberPagerState(initialPage = start.coerceIn(0, list.size - 1)) { list.size }
    var chrome by remember { mutableStateOf(true) }
    var confirmDel by remember { mutableStateOf<JsonObject?>(null) }
    NoLight()
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { list[it].s("pid") }) { i ->
            var scale by remember { mutableFloatStateOf(1f) }
            var ox by remember { mutableFloatStateOf(0f) }
            var oy by remember { mutableFloatStateOf(0f) }
            val tf = rememberTransformableState { z, pan, _ -> scale = (scale * z).coerceIn(1f, 5f); if (scale > 1f) { ox += pan.x; oy += pan.y } else { ox = 0f; oy = 0f } }
            PrivateImage(nav.conn.photoUrl(list[i].s("pid")), Modifier.fillMaxSize()
                .pointerInput(Unit) { detectTapGestures(onTap = { chrome = !chrome }, onDoubleTap = { if (scale > 1f) { scale = 1f; ox = 0f; oy = 0f } else scale = 2.5f }) }
                .transformable(tf, canPan = { scale > 1f })
                .graphicsLayer { scaleX = scale; scaleY = scale; translationX = ox; translationY = oy }, contentScale = ContentScale.Fit, desc = list[i].s("cap").ifEmpty { "Picture" })
        }
        if (chrome) {
            val ph = list.getOrNull(pager.currentPage)
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0x66000000)).pressable(onClick = onClose), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
                Spacer(Modifier.weight(1f))
                if (ph != null) Text("${pager.currentPage + 1} / ${list.size}", style = TD.caption, color = Color.White)
            }
            if (ph != null) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0x88000000)).navigationBarsPadding().padding(16.dp)) {
                if (ph.s("cap").isNotEmpty()) Text(ph.s("cap"), style = TD.body, color = Color.White)
                val who = when (ph.s("by")) { st.myRole -> "Added by you"; else -> "Added by My love" }
                Text(if (ph.s("src") == "seed") who else "$who · ${Logic.fmt(ph.l("at"), "d MMM yyyy · HH:mm")}", style = TD.caption, color = Color(0xCCFFFFFF))
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val hearted = ph.a("hearts").boolAt(st.seat)
                    val fav = ph.a("fav").boolAt(st.seat)
                    ViewerBtn(if (hearted) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (hearted) "Unheart" else "Heart", if (hearted) Pink else Color.White) {
                        scope.launch { try { nav.conn.homeAct("t" to "photoHeart", "pid" to ph.s("pid")) } catch (e: Exception) { nav.toast(e.userText()) } }
                    }
                    ViewerBtn(if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder, if (fav) "Remove from favourites" else "Favourite", if (fav) Gold else Color.White) {
                        scope.launch { try { nav.conn.homeAct("t" to "photoFav", "pid" to ph.s("pid")) } catch (e: Exception) { nav.toast(e.userText()) } }
                    }
                    if (ph.s("by") == st.myRole) ViewerBtn(Icons.Rounded.Delete, "Delete", Color.White) { confirmDel = ph }
                }
            }
        }
    }
    confirmDel?.let { ph ->
        AlertDialog(onDismissRequest = { confirmDel = null }, containerColor = pal.surf,
            title = { Text("Delete this picture?", color = pal.text) },
            text = { Text("It’s removed for both of you.", color = pal.text2) },
            confirmButton = { TextButton({ confirmDel = null; scope.launch { try { nav.conn.homeAct("t" to "photoDel", "pid" to ph.s("pid")); runCatching { nav.conn.post("photo", "what" to "del", "pid" to ph.s("pid")) }; nav.toast("Picture deleted") } catch (e: Exception) { nav.toast(e.userText()) } } }) { Text("Delete", color = pal.bad) } },
            dismissButton = { TextButton({ confirmDel = null }) { Text("Keep", color = pal.text) } })
    }
}

@Composable
private fun ViewerBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Box(Modifier.size(46.dp).clip(CircleShape).background(Color(0x33FFFFFF)).pressable(onClick = onClick), contentAlignment = Alignment.Center) { Icon(icon, label, tint = tint) }
}

