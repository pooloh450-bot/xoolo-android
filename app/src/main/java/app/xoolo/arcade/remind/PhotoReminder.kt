package app.xoolo.arcade.remind

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.xoolo.arcade.Xoolo
import app.xoolo.arcade.core.Logic
import app.xoolo.arcade.core.a
import app.xoolo.arcade.core.i
import app.xoolo.arcade.core.jo
import app.xoolo.arcade.core.o
import app.xoolo.arcade.core.objs
import app.xoolo.arcade.core.s
import app.xoolo.arcade.push.Notifier
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * One gentle reminder around 8 pm if you haven't added today's photo yet.
 * Runs on this phone (no Firebase needed). It checks the room quietly as "away", so it never shows you as online.
 */
object PhotoReminder {
    private const val NAME = "photo-reminder-v1"
    const val HOUR = 20

    fun schedule(ctx: Context) {
        if (!Xoolo.prefs.photoReminder) { WorkManager.getInstance(ctx).cancelUniqueWork(NAME); return }
        val now = Calendar.getInstance()
        val next = (now.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, HOUR); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        if (!next.after(now)) next.add(Calendar.DAY_OF_YEAR, 1)
        val req = PeriodicWorkRequestBuilder<Worker>(24, TimeUnit.HOURS)
            .setInitialDelay(next.timeInMillis - now.timeInMillis, TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun turn(ctx: Context, on: Boolean) {
        Xoolo.prefs.photoReminder = on
        WorkManager.getInstance(ctx).cancelUniqueWork(NAME)
        if (on) schedule(ctx)
    }

    class Worker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
        override suspend fun doWork(): Result {
            if (!Xoolo.prefs.photoReminder) return Result.success()
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            if (hour < 18) return Result.success() // ran early (the phone was asleep): wait for tomorrow evening
            if (Xoolo.foreground) return Result.success() // the app is open: Home already shows the empty slot
            val s = Xoolo.prefs.session ?: return Result.success()
            return try {
                val r = Xoolo.api.call("rooms/${s.roomId}/sync", jo("token" to s.token, "v" to 0, "c" to 0, "wait" to false, "ms" to 0, "p" to "", "away" to 1), 20_000)
                val room = r.o("room") ?: return Result.success()
                val players = room.a("players").objs()
                val myRole = players.firstOrNull { it.i("seat") == s.seat }.s("role", if (s.seat == 0) "her-man" else "xoolo")
                val today = Logic.localDay(System.currentTimeMillis())
                val todays = room.o("home").a("photos").objs().filter { it.s("day") == today }
                if (todays.none { it.s("by") == myRole }) {
                    val theirs = todays.any { it.s("by") != myRole }
                    Notifier.show(applicationContext, "Today’s photo 📸",
                        if (theirs) "Your love already added theirs. Add yours ♡" else "You haven’t added today’s photo yet ♡",
                        "photo-reminder", "home")
                }
                Result.success()
            } catch (e: Exception) { Result.retry() }
        }
    }
}
