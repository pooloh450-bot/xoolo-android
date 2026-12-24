package app.xoolo.arcade.data

import android.content.Context
import android.content.SharedPreferences
import app.xoolo.arcade.BuildConfig
import app.xoolo.arcade.core.HttpEngine
import app.xoolo.arcade.core.HttpResult
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Cookies for our own website only (the PIN unlock cookie). Kept in this app's private storage,
 * never backed up (see data_extraction_rules.xml).
 */
class CookieStore(ctx: Context) : CookieJar {
    private val prefs = ctx.getSharedPreferences("xoolo.cookies", Context.MODE_PRIVATE)
    private val base: HttpUrl = BuildConfig.BASE_URL.toHttpUrl()
    private val list = mutableListOf<Cookie>()

    init {
        prefs.getStringSet("c", emptySet())?.forEach { s -> Cookie.parse(base, s)?.let { list += it } }
    }

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (url.host != base.host) return
        for (c in cookies) {
            list.removeAll { it.name == c.name && it.domain == c.domain && it.path == c.path }
            if (c.expiresAt > System.currentTimeMillis()) list += c
        }
        persist()
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        if (list.removeAll { it.expiresAt <= now }) persist()
        return list.filter { it.matches(url) }
    }

    @Synchronized
    fun clear() { list.clear(); persist() }

    private fun persist() { prefs.edit().putStringSet("c", list.filter { it.persistent }.map { it.toString() }.toSet()).apply() }
}

class OkEngine(private val http: OkHttpClient) : HttpEngine {
    override suspend fun send(method: String, url: String, body: String?, timeoutMs: Long, headers: Map<String, String>): HttpResult {
        val rb = Request.Builder().url(url).header("cache-control", "no-store")
        headers.forEach { (k, v) -> rb.header(k, v) }
        val reqBody = body?.toRequestBody("application/json".toMediaType())
        rb.method(method, if (reqBody == null && (method == "POST" || method == "PUT")) ByteArray(0).toRequestBody(null) else reqBody)
        val call = http.newCall(rb.build())
        call.timeout().timeout(timeoutMs, TimeUnit.MILLISECONDS)
        val res = call.await()
        return res.use { HttpResult(it.code, it.body?.string() ?: "") }
    }
}

suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) { if (cont.isActive) cont.resumeWithException(e) }
        override fun onResponse(call: Call, response: Response) { if (cont.isActive) cont.resume(response) else response.close() }
    })
    cont.invokeOnCancellation { try { cancel() } catch (_: Throwable) { } }
}

/** Small settings + the session, in this app's private storage. */
class Prefs(ctx: Context) {
    val p: SharedPreferences = ctx.getSharedPreferences("xoolo", Context.MODE_PRIVATE)

    val deviceId: String = p.getString("dev", null) ?: buildString {
        val r = java.security.SecureRandom(); val a = "abcdefghijklmnopqrstuvwxyz0123456789"; repeat(20) { append(a[r.nextInt(a.length)]) }
    }.also { p.edit().putString("dev", it).apply() }

    var session: app.xoolo.arcade.core.Session?
        get() {
            val id = p.getString("room", null) ?: return null
            val tok = p.getString("token", null) ?: return null
            return app.xoolo.arcade.core.Session(id, tok, p.getInt("seat", 0))
        }
        set(v) {
            if (v == null) p.edit().remove("room").remove("token").remove("seat").remove("snap").apply()
            else p.edit().putString("room", v.roomId).putString("token", v.token).putInt("seat", v.seat).apply()
        }

    var previews: Boolean
        get() = p.getBoolean("previews", false)
        set(v) { p.edit().putBoolean("previews", v).apply() }

    var photoReminder: Boolean
        get() = p.getBoolean("photoRem", true)
        set(v) { p.edit().putBoolean("photoRem", v).apply() }

    var haptics: Boolean
        get() = p.getBoolean("haptics", true)
        set(v) { p.edit().putBoolean("haptics", v).apply() }

    var fcmToken: String?
        get() = p.getString("fcm", null)
        set(v) { p.edit().putString("fcm", v).apply() }

    var snapshot: String?
        get() = p.getString("snap", null)
        set(v) { p.edit().putString("snap", v).apply() }

    /** The newest message already shown as a notification (or read in the open chat), and how many are waiting. */
    var notifLast: Long
        get() = p.getLong("notifLast", 0L)
        set(v) { p.edit().putLong("notifLast", v).apply() }
    var notifCount: Int
        get() = p.getInt("notifCount", 0)
        set(v) { p.edit().putInt("notifCount", v).apply() }

    var askedSleep: Boolean
        get() = p.getBoolean("askedSleep", false)
        set(v) { p.edit().putBoolean("askedSleep", v).apply() }

    /** Does the light move, and the chat's background. */
    var ribbonsMove: Boolean
        get() = p.getBoolean("ribMove", true)
        set(v) { p.edit().putBoolean("ribMove", v).apply() }
    var ribbonLook: Int
        get() = p.getInt("ribLook", 0)
        set(v) { p.edit().putInt("ribLook", v).apply() }
    var chatLook: String
        get() = p.getString("chatLook2", null) ?: "lights"
        set(v) { p.edit().putString("chatLook2", v).apply() }

    /** The app version that last asked for notifications: every new version asks again while they are off. */
    var notifAskedIn: String
        get() = p.getString("notifAskedIn", null) ?: ""
        set(v) { p.edit().putString("notifAskedIn", v).apply() }
    var sleepAskedIn: String
        get() = p.getString("sleepAskedIn", null) ?: ""
        set(v) { p.edit().putString("sleepAskedIn", v).apply() }
    /** What the server last heard about this phone: "1" notifications can show, "0" they are off. */
    var permSent: String
        get() = p.getString("permSent", null) ?: ""
        set(v) { p.edit().putString("permSent", v).apply() }

    var askedNotif: Boolean
        get() = p.getBoolean("askedNotif2", false)
        set(v) { p.edit().putBoolean("askedNotif2", v).apply() }
}
