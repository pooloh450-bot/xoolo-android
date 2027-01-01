package app.xoolo.arcade.newyear

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.graphics.drawable.IconCompat
import app.xoolo.arcade.R
import app.xoolo.arcade.Xoolo
import java.io.ByteArrayInputStream

/**
 * His New Year surprise for her (assets/newyear.html, made by him). It stays closed until 00:00 on 1 January 2027 in Kenya.
 * If she is in the app at that moment it opens by itself; if not, her phone rings with it, full screen, like a call.
 * Everything is on the phone already, so it also works without internet.
 */
object NewYear {
    /** 1 January 2027, 00:00 in Nairobi (UTC+3). */
    const val AT = 1_798_750_800_000L
    private const val UNTIL = AT + 3 * 86_400_000L
    /** It rings at midnight, and again after 5 and 15 minutes if she didn't pick up. */
    private val RINGS = longArrayOf(AT, AT + 5 * 60_000L, AT + 15 * 60_000L)
    private const val CHANNEL = "ny27"
    private const val TAG = "ny27"
    /** She closed it before the end: leave her alone for half an hour. */
    var restUntil = 0L
    /** The room's own clock when it's known, so changing the time on the phone doesn't open it early. */
    fun clock(): Long = Xoolo.conn.value?.now() ?: System.currentTimeMillis()

    private val P get() = Xoolo.prefs.p
    var seen: Boolean get() = P.getBoolean("ny27seen", false); set(v) { P.edit().putBoolean("ny27seen", v).apply() }
    private fun here(ctx: Context) = runCatching { ctx.assets.open("newyear.html").close(); true }.getOrDefault(false) // only in Sariya's app
    /** Is this her phone? Known from the room, and before that from the seat. */
    fun hers(): Boolean = (P.getString("ny27role", null) ?: (Xoolo.prefs.session?.let { if (it.seat == 1) "xoolo" else "her-man" })) == "xoolo"
    fun role(ctx: Context, r: String) { if (P.getString("ny27role", null) != r) { P.edit().putString("ny27role", r).apply(); arm(ctx) } }
    fun due(now: Long) = now in AT until UNTIL

    private fun ring(ctx: Context, i: Int) = PendingIntent.getBroadcast(ctx, 2700 + i, Intent(ctx, Ring::class.java).setAction("ring"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    /** Called whenever the app's process starts, after an update and after the phone restarts. */
    fun arm(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val on = hers() && !seen && here(ctx)
        RINGS.forEachIndexed { i, t ->
            val pi = ring(ctx, i)
            if (!on || t <= System.currentTimeMillis()) { if (!on) am.cancel(pi) }
            else runCatching {
                if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi)
            }
        }
    }

    /** While the app is open: at midnight it opens by itself, unless you two are in a call right now. */
    fun openIfDue(ctx: Context, busy: Boolean) {
        val t = clock()
        if (hers() && !seen && !busy && due(t) && t > restUntil && Xoolo.foreground && here(ctx) && !inCall(ctx)) { restUntil = t + 60_000; ctx.startActivity(open(ctx, "wake")) }
    }
    /** For Settings: he can always try it, she can watch it again once she has seen it. */
    fun canWatch(ctx: Context) = here(ctx) && (!hers() || seen) && clock() < AT + 30 * 86_400_000L

    fun open(ctx: Context, mode: String) = Intent(ctx, NewYearActivity::class.java).putExtra("mode", mode).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    fun quiet(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(TAG, 27)
    fun inCall(ctx: Context) = (ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager).mode.let { it == AudioManager.MODE_IN_CALL || it == AudioManager.MODE_IN_COMMUNICATION || it == AudioManager.MODE_RINGTONE }

    internal fun call(ctx: Context) {
        // a phone clock that runs a little fast: wait for the real midnight
        val early = AT - clock()
        if (early > 0 && hers() && !seen) {
            if (early < 600_000L) runCatching { (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).let { am -> val t = System.currentTimeMillis() + early + 300; if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, ring(ctx, 9)) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, ring(ctx, 9)) } }
            return
        }
        if (!hers() || seen || !due(clock()) || !here(ctx) || inCall(ctx) || Xoolo.foreground) return // in the app it opens by itself
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Calls from him", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            enableVibration(true); vibrationPattern = longArrayOf(0, 700, 500, 700, 900); lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        val im = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val full = PendingIntent.getActivity(ctx, 2710, open(ctx, "ring"), im)
        val yes = PendingIntent.getActivity(ctx, 2711, open(ctx, "accept").setAction("accept"), im)
        val no = PendingIntent.getBroadcast(ctx, 2712, Intent(ctx, Ring::class.java).setAction("no"), im)
        val face = runCatching { ctx.assets.open("ny_av.jpg").use { BitmapFactory.decodeStream(it) } }.getOrNull()
        val who = Person.Builder().setName("her man ❤️").setImportant(true).apply { if (face != null) setIcon(IconCompat.createWithBitmap(face)) }.build()
        val n = NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_notif).setColor(0xFFFF7BA5.toInt())
            .setContentTitle("her man ❤️").setContentText("is calling you").setCategory(NotificationCompat.CATEGORY_CALL).setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setOngoing(true).setAutoCancel(true).setTimeoutAfter(50_000)
            .setContentIntent(full).setFullScreenIntent(full, true).setStyle(NotificationCompat.CallStyle.forIncomingCall(who, no, yes)).build()
        n.flags = n.flags or Notification.FLAG_INSISTENT
        try { NotificationManagerCompat.from(ctx).notify(TAG, 27, n) } catch (_: Exception) { }
    }

    /** The alarm at midnight, "Decline" on the notification, a restarted phone, and a fresh update of the app. */
    class Ring : BroadcastReceiver() {
        override fun onReceive(ctx: Context, i: Intent) {
            when (i.action) {
                "ring" -> call(ctx.applicationContext)
                "no" -> quiet(ctx)
                else -> arm(ctx.applicationContext)
            }
        }
    }
}

/** The surprise itself, on its own, so closing it on a locked phone leads back to the lock screen and never into your chat. */
class NewYearActivity : ComponentActivity() {
    private var web: WebView? = null
    @Volatile private var mode = "wake"
    private var ringing = false // rang, and nobody has picked up yet
    private var tone: android.media.Ringtone? = null // her phone's own ringtone, at its own ring volume
    private fun ringOn() {
        if (!ringing) return
        if (tone == null) tone = runCatching { RingtoneManager.getRingtone(applicationContext, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)) }.getOrNull()?.also { t ->
            runCatching { t.audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(); if (Build.VERSION.SDK_INT >= 28) t.isLooping = true }
        }
        runCatching { tone?.let { if (!it.isPlaying) it.play() } }
        runCatching { vib?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 500, 700, 900), 0)) }
    }
    private fun ringOff() { runCatching { tone?.stop() }; tone = null; vib?.cancel() }
    private var end = false
    private var backAt = 0L
    private val main = Handler(Looper.getMainLooper())
    private val vib by lazy { @Suppress("DEPRECATION") getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator }

    private inner class Bridge {
        @JavascriptInterface fun mode(): String { val m = mode; mode = "wake"; return m } // once: "tap to start again" begins at the beginning
        @JavascriptInterface fun say(k: String) { main.post { when (k) {
            "in" -> { ringing = false; ringOff() }
            "fin" -> { end = true; if (NewYear.hers()) { NewYear.seen = true; NewYear.arm(applicationContext) } }
            "close" -> finish()
        } } }
    }

    override fun onCreate(state: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        super.onCreate(state)
        // never before midnight in Kenya on her phone, whatever opens it
        if (NewYear.hers() && !NewYear.due(NewYear.clock() + (if (intent?.getStringExtra("mode") == "wake") 0L else 5000L)) && !NewYear.seen) { finish(); return }
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) } else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        volumeControlStream = AudioManager.STREAM_MUSIC
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            // one accidental swipe doesn't end it; two in a row do
            override fun handleOnBackPressed() { val t = System.currentTimeMillis(); if (end || t - backAt < 2500) finish() else backAt = t }
        })
        start(intent)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); start(intent) }

    @SuppressLint("SetJavaScriptEnabled")
    private fun start(i: Intent?) {
        mode = i?.getStringExtra("mode") ?: "wake"
        NewYear.quiet(this)
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        runCatching { am.requestAudioFocus(AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).build()) }
        app.xoolo.arcade.music.MusicSync.setListening(false)
        web?.let { (it.parent as? ViewGroup)?.removeView(it); it.destroy() }
        val w = WebView(this); web = w
        w.setBackgroundColor(0xFF000000.toInt())
        w.settings.javaScriptEnabled = true; w.settings.mediaPlaybackRequiresUserGesture = false
        w.settings.allowFileAccess = false; w.settings.allowContentAccess = false; w.settings.textZoom = 100
        w.isVerticalScrollBarEnabled = false; w.overScrollMode = WebView.OVER_SCROLL_NEVER
        w.addJavascriptInterface(Bridge(), "NY")
        w.webViewClient = object : WebViewClient() {
            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean { (view.parent as? ViewGroup)?.removeView(view); view.destroy(); web = null; finish(); return true }
            // the page and its pictures are in the app; nothing goes to the internet
            override fun shouldInterceptRequest(view: WebView, r: WebResourceRequest): WebResourceResponse =
                if (r.url.host == "newyear.xoolo.invalid" && r.url.path == "/") WebResourceResponse("text/html", "utf-8", 200, "OK", mapOf("Cache-Control" to "no-store"), applicationContext.assets.open("newyear.html"))
                else WebResourceResponse("text/plain", "utf-8", 404, "Not here", emptyMap(), ByteArrayInputStream(ByteArray(0)))
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.url.host != "newyear.xoolo.invalid"
        }
        setContentView(w, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        w.loadUrl("https://newyear.xoolo.invalid/")
        main.removeCallbacksAndMessages(null)
        ringing = mode == "ring"
        ringOff()
        if (ringing) { ringOn(); main.postDelayed({ if (ringing) finish() }, 50_000) } // a missed call: the screen goes dark again, it rings later
    }

    override fun onPause() { super.onPause(); ringOff(); web?.onPause() }
    override fun onResume() { super.onResume(); web?.onResume(); ringOn() }
    override fun onDestroy() { if (web != null && !ringing && !NewYear.seen) NewYear.restUntil = NewYear.clock() + 30 * 60_000L; ringOff(); main.removeCallbacksAndMessages(null); web?.destroy(); web = null; super.onDestroy() }
}
