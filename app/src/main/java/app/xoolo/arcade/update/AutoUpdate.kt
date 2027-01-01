package app.xoolo.arcade.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.xoolo.arcade.BuildConfig
import app.xoolo.arcade.Xoolo
import app.xoolo.arcade.core.o
import app.xoolo.arcade.music.MusicService
import app.xoolo.arcade.push.Notifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Updates that install themselves: downloaded on Wi-Fi or mobile data, installed only after the app has been out of sight for a while,
 * never during a call or while a song plays. Android 12 or newer lets an app update itself without a question;
 * older phones, and phones that still want to ask, keep the "Install" card on Home.
 */
object AutoUpdate {
    private const val DAILY = "auto-update-v1"
    private const val SOON = "auto-update-soon"
    private const val QUIET_MINUTES = 15L

    val can get() = Build.VERSION.SDK_INT >= 31

    var on: Boolean
        get() = Xoolo.prefs.p.getBoolean("autoUpdate", true)
        set(v) { Xoolo.prefs.p.edit().putBoolean("autoUpdate", v).apply() }

    /** A version that Android wants to ask about (or that didn't go in): it isn't tried again by itself. */
    private var asked: Long
        get() = Xoolo.prefs.p.getLong("autoAsked", 0L)
        set(v) { Xoolo.prefs.p.edit().putLong("autoAsked", v).apply() }

    private fun net() = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Looks for a new version a few times a day, also when the app isn't opened. */
    fun schedule(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        if (!on) { wm.cancelUniqueWork(DAILY); wm.cancelUniqueWork(SOON); return }
        wm.enqueueUniquePeriodicWork(DAILY, ExistingPeriodicWorkPolicy.UPDATE, PeriodicWorkRequestBuilder<Worker>(6, TimeUnit.HOURS).setConstraints(net()).build())
    }

    fun turn(ctx: Context, v: Boolean) { on = v; schedule(ctx) }

    /** The app went out of sight, or came back. */
    fun visible(ctx: Context, v: Boolean) {
        val wm = WorkManager.getInstance(ctx)
        if (v) wm.cancelUniqueWork(SOON)
        else if (on && can && Updater.state.value is Updater.State.Downloaded)
            wm.enqueueUniqueWork(SOON, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<Worker>().setInitialDelay(QUIET_MINUTES, TimeUnit.MINUTES).build())
    }

    /** Nothing is going on that an update would interrupt. */
    private suspend fun free(): Boolean = withContext(Dispatchers.Main) {
        !Xoolo.foreground && System.currentTimeMillis() - Xoolo.hiddenAt >= (QUIET_MINUTES - 1) * 60_000 &&
            Xoolo.conn.value?.s?.room.o("call") == null && MusicService.player?.isPlaying != true
    }

    class Worker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
        override suspend fun doWork(): Result {
            val ctx = applicationContext
            if (!on || Xoolo.prefs.session == null) return Result.success()
            try {
                if (!Updater.check(force = true)) return Result.success()
                val got = Updater.quiet(ctx) ?: return Result.success()
                if (got.code <= asked) return Result.success()
                if (!can || !Updater.allowed(ctx)) { tell(ctx, got.code); return Result.success() }
                if (free()) withContext(Dispatchers.IO) { install(ctx, got.file, got.code) }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { /* the next round tries again */ }
            return Result.success()
        }
    }

    private fun install(ctx: Context, file: File, code: Long) {
        if (Build.VERSION.SDK_INT < 31) return
        val pi = ctx.packageManager.packageInstaller
        pi.mySessions.forEach { runCatching { pi.abandonSession(it.sessionId) } } // leftovers of an earlier try
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(ctx.packageName)
        params.setSize(file.length())
        params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = pi.createSession(params)
        try {
            pi.openSession(id).use { s ->
                s.openWrite("app", 0, file.length()).use { out -> file.inputStream().use { it.copyTo(out, 64 * 1024) }; s.fsync(out) }
                if (Xoolo.foreground) { s.abandon(); return } // you opened the app just now: another time
                val back = Intent(ctx, Answer::class.java).putExtra("code", code)
                s.commit(PendingIntent.getBroadcast(ctx, id, back, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE).intentSender)
            }
        } catch (e: Exception) { runCatching { pi.abandonSession(id) }; throw e }
    }

    /** One quiet notification per version, when the last tap has to be yours. */
    private fun tell(ctx: Context, code: Long) {
        if (code <= asked) return
        asked = code
        Notifier.show(ctx, "Update ready ✨", "Open ${BuildConfig.APP_NAME} and tap Install.", "update", "home")
    }

    /** Android's answer. When the update went in, the app is already the new one. */
    class Answer : BroadcastReceiver() {
        override fun onReceive(ctx: Context, i: Intent) {
            val status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
            if (status == PackageInstaller.STATUS_SUCCESS || status == PackageInstaller.STATUS_FAILURE_ABORTED) return
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) runCatching { ctx.packageManager.packageInstaller.abandonSession(i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)) }
            tell(ctx, i.getLongExtra("code", 0L))
        }
    }
}
