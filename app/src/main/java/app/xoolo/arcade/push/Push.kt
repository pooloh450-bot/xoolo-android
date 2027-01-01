package app.xoolo.arcade.push

import app.xoolo.arcade.core.o
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.xoolo.arcade.BuildConfig
import app.xoolo.arcade.MainActivity
import app.xoolo.arcade.R
import app.xoolo.arcade.Xoolo
import app.xoolo.arcade.core.ChatMsg
import app.xoolo.arcade.core.Session
import app.xoolo.arcade.core.jo
import app.xoolo.arcade.core.b
import app.xoolo.arcade.core.s
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.launch

/** Notifications on this phone. Text comes from the server, which hides names and messages when "Private notifications" is on. */
object Notifier {
    const val CH_CHAT = "chat2"; const val CH_LOVE = "love"; const val CH_SEC = "sec"; const val CH_CALL = "call"; const val CH_SONG = "song"

    /** Server setting "Private notifications" (on by default) — refreshed from Settings / at start. */
    @Volatile var privateOn = true

    fun channels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        // Android never changes a channel's sound, so the ding has a new one; a "Messages" switched off stays off
        val old = nm.getNotificationChannel("chat")
        val level = if (old?.importance == NotificationManager.IMPORTANCE_NONE) NotificationManager.IMPORTANCE_NONE else NotificationManager.IMPORTANCE_HIGH
        nm.createNotificationChannel(NotificationChannel(CH_CHAT, "Messages", level).apply { description = "New messages from your love"; setSound(Ding.uri(ctx), Ding.attrs) })
        if (old != null) nm.deleteNotificationChannel("chat")
        nm.createNotificationChannel(NotificationChannel(CH_LOVE, "Us", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Photos, answers and little moments" })
        nm.createNotificationChannel(NotificationChannel(CH_SEC, "Security", NotificationManager.IMPORTANCE_HIGH).apply { description = "New phones and wrong PINs" })
        nm.createNotificationChannel(NotificationChannel(CH_SONG, "Song playing", NotificationManager.IMPORTANCE_LOW).apply { description = "Pause and next, while a song plays" })
        nm.createNotificationChannel(NotificationChannel(CH_CALL, "Calls", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Your love is calling"
            setSound(android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_RINGTONE),
                android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_RINGTONE).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            enableVibration(true); vibrationPattern = longArrayOf(0, 800, 600, 800, 600, 800)
        })
    }

    fun allowed(ctx: Context) = (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
        NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    /** "Messages" switched off by itself in the phone's settings (the app as a whole is still allowed). */
    fun messagesOff(ctx: Context) = Build.VERSION.SDK_INT >= 26 &&
        ctx.getSystemService(NotificationManager::class.java).getNotificationChannel(CH_CHAT)?.importance == NotificationManager.IMPORTANCE_NONE

    /**
     * A message can arrive twice: through the live connection and through Firebase. Each one is shown (and heard) once.
     * True the first time this message number is seen.
     */
    @Synchronized fun fresh(id: Long): Boolean {
        if (id <= 0) return true
        val last = Xoolo.prefs.notifLast
        if (id <= last && last - id < 400) return false
        Xoolo.prefs.notifLast = id
        return true
    }

    fun show(ctx: Context, title: String, body: String, tag: String, open: String, missed: Boolean = false) {
        if (!allowed(ctx)) return
        if (Xoolo.foreground && tag != "sec" && tag != "test") return // you are in the app: nothing pops up over it
        val ring = tag == "call" && !missed
        val ch = when (tag) { "call" -> if (missed) CH_CHAT else CH_CALL; "chat", "test" -> CH_CHAT; "sec" -> CH_SEC; else -> CH_LOVE }
        val intent = Intent(ctx, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP; putExtra("open", open) }
        val pi = PendingIntent.getActivity(ctx, tag.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, ch)
            .setSmallIcon(R.drawable.ic_notif)
            .setColor(0xFFFF7BA5.toInt())
            .setContentTitle(title).setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true).setContentIntent(pi)
            .apply { if (Build.VERSION.SDK_INT < 26 && ch == CH_CHAT) setSound(Ding.uri(ctx)) }
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPriority(if (ch == CH_LOVE) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (ring) NotificationCompat.CATEGORY_CALL else if (tag == "chat") NotificationCompat.CATEGORY_MESSAGE else NotificationCompat.CATEGORY_SOCIAL)
            .apply {
                if (ring) {
                    setTimeoutAfter(40_000) // the server gives up on a call after about this long
                    val yes = Intent(ctx, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP; putExtra("open", "home"); putExtra("answer", true) }
                    val no = Intent(ctx, DeclineCall::class.java)
                    addAction(0, "Decline", PendingIntent.getBroadcast(ctx, 7102, no, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                    addAction(0, "Answer", PendingIntent.getActivity(ctx, 7101, yes, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                }
            }
            .build()
        if (ring) n.flags = n.flags or android.app.Notification.FLAG_INSISTENT // keeps ringing until it's opened or the call ends
        try { NotificationManagerCompat.from(ctx).notify(tag, 1, n) } catch (_: SecurityException) { }
    }

    /** A message that arrived through the live connection while the chat isn't on screen. Same wording as the server's. */
    fun localMessage(ctx: Context, m: ChatMsg) {
        val preview = when (m.kind) {
            "text" -> m.text.take(140)
            "photo" -> if (m.once) "① Photo" else "📷 Photo"
            "video" -> if (m.once) "① Video" else "🎥 Video"
            "voice" -> "🎤 Voice message"
            "sticker" -> "sent you a sticker 💌"
            else -> return
        }
        if (!fresh(m.id)) return
        if (privateOn) chat(ctx, app.xoolo.arcade.BuildConfig.APP_NAME, "New message 💌")
        else chat(ctx, "My love ❤️", if (Xoolo.prefs.previews) preview else "New message 💌")
    }

    /** One chat notification that counts: "New message 💌", then "3 new messages 💌". */
    @Synchronized fun chat(ctx: Context, title: String, body: String) {
        if (Xoolo.foreground) return // the number on Chat shows it
        val n = Xoolo.prefs.notifCount + 1; Xoolo.prefs.notifCount = n
        val plain = body == "New message 💌"
        show(ctx, title, if (n < 2) body else if (plain) "$n new messages 💌" else "$body\n$n new messages", "chat", "chat")
    }

    /** The app is open: the ringing stops here, the call screen takes over. */
    fun clearCall(ctx: Context) { try { NotificationManagerCompat.from(ctx).cancel("call", 1) } catch (_: Exception) { } }

    fun clearChat(ctx: Context) { Xoolo.prefs.notifCount = 0; try { NotificationManagerCompat.from(ctx).cancel("chat", 1) } catch (_: Exception) { } }
}

/** "Decline" on the ringing notification: hangs up without opening the app. */
class DeclineCall : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Notifier.clearCall(ctx)
        val s = Xoolo.prefs.session ?: return
        val done = goAsync()
        Xoolo.scope.launch {
            try {
                kotlinx.coroutines.withTimeoutOrNull(8_000) {
                    val r = Xoolo.api.call("rooms/${s.roomId}/sync", jo("token" to s.token, "v" to 0, "c" to 0, "wait" to false, "away" to 1))
                    val id = r.o("room").o("call").s("id")
                    if (id.isNotEmpty()) Xoolo.api.call("rooms/${s.roomId}/act", jo("token" to s.token, "a" to jo("t" to "call", "do" to "end", "id" to id)))
                }
            } catch (_: Exception) { } finally { done.finish() }
        }
    }
}

/** Registers this phone with the server for notifications (Firebase). Does nothing until google-services.json is added. */
object Push {
    val enabled: Boolean get() = BuildConfig.HAS_FIREBASE && FirebaseApp.getApps(Xoolo.app).isNotEmpty()

    @Volatile private var savedAt = 0L

    fun register() {
        if (!enabled) return
        try {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { t -> if (!t.isNullOrEmpty()) send(t) }
        } catch (_: Exception) { }
    }

    /** Each time the app opens: make sure the server still knows this phone (a failed or old registration is repeated). */
    fun keep() { if (enabled && (System.currentTimeMillis() - savedAt > 6 * 3_600_000L || Xoolo.prefs.permSent != (if (canShow(Xoolo.app)) "1" else "0"))) register() }

    /** Messages can really show on this phone: the app is allowed, and "Messages" isn't switched off by itself. */
    fun canShow(ctx: Context) = Notifier.allowed(ctx) && !Notifier.messagesOff(ctx)

    private suspend fun address(): String? = kotlinx.coroutines.withTimeoutOrNull(15_000) {
        kotlinx.coroutines.suspendCancellableCoroutine<String?> { c ->
            try { FirebaseMessaging.getInstance().token.addOnCompleteListener { t -> if (c.isActive) c.resumeWith(Result.success(if (t.isSuccessful) t.result else null)) } }
            catch (_: Exception) { if (c.isActive) c.resumeWith(Result.success(null)) }
        }
    }

    /** Samsung and others put apps to sleep to save battery; a sleeping app gets its messages late or never. */
    fun staysAwake(ctx: Context) = ctx.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
    fun askStayAwake(ctx: Context) {
        try { ctx.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (_: Exception) { runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }

    /** The moment the last test notification really reached this phone. */
    val testArrived = kotlinx.coroutines.flow.MutableStateFlow(0L)

    /** Sends a real notification to this phone, the same way a message travels. Returns what is wrong, or null when it was sent. */
    suspend fun test(ctx: Context): String? {
        if (!Notifier.allowed(ctx)) return "Notifications are off for this app in the phone’s settings."
        if (Notifier.messagesOff(ctx)) return "“Messages” is switched off in the phone’s notification settings for this app."
        if (!enabled) return "This app was built without Firebase, so nothing can arrive while it’s closed."
        val conn = Xoolo.conn.value ?: return "Not signed in."
        val t = address() ?: return "Google Play services gave this phone no address for notifications. Check the internet and try again."
        val r = conn.post("push", "fcm" to t, "prev" to Xoolo.prefs.fcmToken?.takeIf { it != t }, "preview" to Xoolo.prefs.previews, "perm" to 1, "test" to 1, "wait" to 5000, timeoutMs = 25_000)
        Xoolo.prefs.fcmToken = t; savedAt = System.currentTimeMillis()
        return when {
            !r.b("ready") -> "The server has no Firebase key yet (FCM_SERVICE_ACCOUNT in Vercel)."
            r.s("sent") == "ok" -> null
            r.s("sent") == "gone" -> "Google says this phone’s address is old. Close the app, open it and try again."
            r.s("sent").isEmpty() -> "The server is an older version. Update it first."
            else -> "Google didn’t accept the notification. The Firebase key in Vercel and the app may be from different projects."
        }
    }

    fun send(token: String, off: Boolean = false) {
        val conn = Xoolo.conn.value ?: return
        val prev = Xoolo.prefs.fcmToken
        val perm = if (canShow(Xoolo.app)) 1 else 0
        Xoolo.scope.launch {
            try {
                conn.post("push", "fcm" to token, "prev" to (if (prev != null && prev != token) prev else null), "preview" to Xoolo.prefs.previews, "off" to (if (off) 1 else null), "perm" to perm)
                Xoolo.prefs.permSent = if (perm == 1) "1" else "0"
                Xoolo.prefs.fcmToken = token; savedAt = System.currentTimeMillis()
            } catch (_: Exception) { savedAt = 0 }
        }
    }

    fun unregister(s: Session?) {
        val t = Xoolo.prefs.fcmToken ?: return
        if (s == null) return
        Xoolo.scope.launch { try { Xoolo.api.call("rooms/${s.roomId}/push", jo("token" to s.token, "fcm" to t, "off" to 1)) } catch (_: Exception) { } }
    }

    /** Server-side "Private notifications" switch (shared by both of you). */
    fun refreshPrivacy() {
        val conn = Xoolo.conn.value ?: return
        Xoolo.scope.launch { try { Notifier.privateOn = conn.post("privn").b("on") } catch (_: Exception) { } }
    }
}

class PushService : FirebaseMessagingService() {
    override fun onNewToken(token: String) { Push.send(token) }

    override fun onMessageReceived(msg: RemoteMessage) {
        val d = msg.data
        val tag = d["tag"] ?: "xoolo"
        val missed = d["k"] == "missed"
        if (tag == "chat") {
            if (Xoolo.foreground && Xoolo.chatVisible) return
            if (!Notifier.fresh(d["mid"]?.toLongOrNull() ?: 0L)) return // already shown by the live connection
            Notifier.chat(this, d["title"] ?: app.xoolo.arcade.BuildConfig.APP_NAME, d["body"] ?: "New message 💌"); return
        }
        if (tag == "call" && Xoolo.foreground && !missed) return // the open app shows the call by itself
        if (tag == "test") Push.testArrived.value = System.currentTimeMillis()
        if (d["body"]?.startsWith("Your streak") == true) return // the snap streak was removed
        Notifier.show(this, d["title"] ?: app.xoolo.arcade.BuildConfig.APP_NAME, d["body"] ?: "Something new for you ❤️", tag, d["open"] ?: "home", missed)
    }
}
