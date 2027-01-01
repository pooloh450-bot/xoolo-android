package app.xoolo.arcade.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import app.xoolo.arcade.BuildConfig
import app.xoolo.arcade.Xoolo
import app.xoolo.arcade.core.Damaged
import app.xoolo.arcade.core.Fetch
import app.xoolo.arcade.core.Piece
import app.xoolo.arcade.core.Refused
import app.xoolo.arcade.core.jo
import app.xoolo.arcade.core.l
import app.xoolo.arcade.core.s
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File

/**
 * Free, private auto-update: GitHub puts each new build into your own storage, and only phones signed into
 * your room can fetch it (a 1-hour private link). The app downloads it, checks it's exactly the file GitHub
 * made (SHA-256), and Android asks once: "Install update?".
 * On Wi-Fi or mobile data it downloads and installs by itself: see [AutoUpdate].
 * The download belongs to the app, not to a page: you can open Chat, turn the phone or lose the internet for a moment.
 */
object Updater {
    sealed interface State {
        data object Idle : State
        data class Ready(val name: String, val code: Long, val size: Long) : State
        /** Android first wants to know if this app may install updates. */
        data object Allow : State
        data class Downloading(val name: String, val progress: Float) : State
        data class Downloaded(val name: String, val file: File) : State
        data class Failed(val message: String) : State
    }
    val state = MutableStateFlow<State>(State.Idle)
    private var lastCheck = 0L
    /** Why the last check didn't work (for Settings only). */
    var lastError: String? = null; private set
    /** A version that only his phone has: it waits until he sends it to his love (its number and its name). */
    val held = MutableStateFlow<Pair<Long, String>?>(null)
    /** Which version my love's phone has (only he sees it; empty when it isn't known yet). */
    val hers = MutableStateFlow("")
    /** Sends the waiting version to my love's phone. */
    suspend fun sendToMyLove() {
        val s = Xoolo.prefs.session ?: return; val h = held.value ?: return
        val r = Xoolo.api.call("rooms/${s.roomId}/app", jo("token" to s.token, "send" to true, "code" to h.first), 15_000)
        held.value = r.l("held").takeIf { it > 0 }?.let { it to r.s("heldName") }
    }
    private class Info(val url: String, val sha: String, val code: Long, val name: String)
    private var info: Info? = null
    private var job: Job? = null

    /** Ask the website if a newer version exists (at most every 30 minutes unless forced). */
    suspend fun check(force: Boolean = false): Boolean {
        val s = Xoolo.prefs.session ?: return false
        if (!force && System.currentTimeMillis() - lastCheck < 30 * 60_000) return state.value is State.Ready || state.value is State.Downloaded
        if (state.value is State.Downloading) return true
        lastCheck = System.currentTimeMillis()
        return try {
            val r = Xoolo.api.call("rooms/${s.roomId}/app", jo("token" to s.token, "have" to BuildConfig.VERSION_NAME), 15_000)
            lastError = null; hers.value = r.s("hers")
            held.value = r.l("held").takeIf { it > 0 }?.let { it to r.s("heldName") }
            val code = r.l("code")
            if (code > BuildConfig.VERSION_CODE && r.s("url").isNotEmpty()) {
                info = Info(r.s("url"), r.s("sha256"), code, r.s("name"))
                if ((state.value as? State.Downloaded)?.file?.name?.startsWith("xoolo-$code-") != true) state.value = State.Ready(r.s("name"), code, r.l("size"))
                true
            } else { if (state.value !is State.Downloading) state.value = State.Idle; false }
        } catch (e: Exception) {
            // a check that didn't work isn't news: Home stays clean; Settings shows this when you tap Check
            lastError = if (e is app.xoolo.arcade.core.ApiError && e.status == 404) "Updates aren’t switched on on the server yet (update the website)." else "Couldn’t reach the server. Try again."
            if (state.value is State.Failed) state.value = State.Idle
            false
        }
    }

    /** Download, verify, then open Android's installer. Tapping again while it's busy does nothing. */
    fun start(ctx: Context) {
        if (job?.isActive == true) return
        val app = ctx.applicationContext
        job = Xoolo.scope.launch { go(app) }
    }

    /** You came back from Android's "Allow from this source" page: go on by itself. */
    fun back(ctx: Context) { if (state.value is State.Allow && allowed(ctx)) start(ctx) }

    class Got(val file: File, val code: Long)
    private val lock = kotlinx.coroutines.sync.Mutex()

    /** Downloads the waiting version without opening Android's installer. Null when it didn't work (the card on Home stays as it was). */
    suspend fun quiet(ctx: Context): Got? {
        if (job?.isActive == true) return null // you tapped Update: that one goes on
        for (n in 0..1) {
            val x = info ?: return null
            try {
                val file = get(ctx, x, show = false)
                if (job?.isActive != true) state.value = State.Downloaded(x.name, file)
                return Got(file, x.code)
            } catch (e: Refused) { if (n == 1 || !check(force = true)) return null } // the private link got too old: ask for a new one
            catch (e: java.io.IOException) { return null }
        }
        return null
    }

    /** One download at a time, whoever asked for it. */
    private suspend fun get(ctx: Context, x: Info, show: Boolean): File {
        lock.lock()
        try { return withContext(Dispatchers.IO) { download(ctx, x, show) } } finally { lock.unlock() }
    }

    private suspend fun go(ctx: Context) {
        val done = state.value
        if (done is State.Downloaded && done.file.exists()) { install(ctx, done.file); return }
        // this question comes before the download, because some phones close the app when you allow it
        if (!allowed(ctx)) { state.value = State.Allow; askToAllow(ctx); return }
        if (info == null || state.value is State.Failed) check(force = true)
        var again = true
        while (true) {
            val x = info
            if (x == null) { state.value = State.Failed("No connection. Check your internet and tap Retry."); return }
            state.value = State.Downloading(x.name, 0f)
            try {
                val file = get(ctx, x, show = true)
                state.value = State.Downloaded(x.name, file)
                install(ctx, file)
                return
            } catch (e: Exception) {
                if (e is Refused && again) { again = false; state.value = State.Ready(x.name, x.code, 0); check(force = true); continue } // the private link got too old: ask for a new one
                state.value = State.Failed(if (e is Damaged) "The download was damaged. Tap Retry." else "The internet stopped. Tap Retry to go on.")
                return
            }
        }
    }

    private fun download(ctx: Context, x: Info, show: Boolean): File {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        val out = File(dir, "xoolo-${x.code}-${x.sha.take(8)}.apk")
        dir.listFiles()?.forEach { if (!it.name.startsWith(out.name)) it.delete() } // older updates
        Fetch.file(out, x.sha, onProgress = { if (show) state.value = State.Downloading(x.name, it) }) { from ->
            val res = Xoolo.http.newCall(Request.Builder().url(x.url).apply { if (from > 0) header("Range", "bytes=$from-") }.build()).execute()
            val body = res.body
            if (!res.isSuccessful || body == null) { val c = res.code; res.close(); throw Refused(c) }
            val start = if (res.code == 206) from else 0L // 200 = the whole file from the beginning
            val len = body.contentLength()
            Piece(start, if (len > 0) start + len else 0L, body.byteStream()) { res.close() }
        }
        return out
    }

    fun allowed(ctx: Context) = Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    private fun askToAllow(ctx: Context) {
        runCatching { ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private fun install(ctx: Context, file: File) {
        if (!allowed(ctx)) { askToAllow(ctx); return }
        // if the app isn't on the screen Android may not open this; the card on Home then still says "Install"
        runCatching {
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
            ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
