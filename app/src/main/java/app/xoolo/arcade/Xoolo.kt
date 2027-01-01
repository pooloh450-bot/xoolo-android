package app.xoolo.arcade

import app.xoolo.arcade.push.Ding
import kotlinx.coroutines.flow.distinctUntilChanged
import app.xoolo.arcade.music.MusicSync
import android.app.Application
import app.xoolo.arcade.core.Api
import app.xoolo.arcade.core.Auth
import app.xoolo.arcade.core.ChatMsg
import app.xoolo.arcade.core.ConnState
import app.xoolo.arcade.core.ConnStatus
import app.xoolo.arcade.core.JSONX
import app.xoolo.arcade.core.RoomConn
import app.xoolo.arcade.core.Session
import app.xoolo.arcade.core.Uploads
import app.xoolo.arcade.core.a
import app.xoolo.arcade.core.asObj
import app.xoolo.arcade.core.i
import app.xoolo.arcade.core.jo
import app.xoolo.arcade.core.l
import app.xoolo.arcade.core.o
import app.xoolo.arcade.core.objs
import app.xoolo.arcade.core.s
import app.xoolo.arcade.data.CookieStore
import app.xoolo.arcade.data.OkEngine
import app.xoolo.arcade.data.Prefs
import app.xoolo.arcade.update.AutoUpdate
import app.xoolo.arcade.push.Notifier
import app.xoolo.arcade.push.Push
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** The app's single source of truth: one connection to our room, shared by every screen. */
object Xoolo {
    lateinit var app: Application; private set
    lateinit var prefs: Prefs; private set
    lateinit var cookies: CookieStore; private set
    lateinit var http: OkHttpClient; private set
    lateinit var api: Api; private set
    lateinit var auth: Auth; private set
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val conn = MutableStateFlow<RoomConn?>(null)
    /** Which screen a notification asked for ("chat" / "home" / "music"). */
    val openRequest = MutableStateFlow<String?>(null)
    /** When "Answer" was tapped on the ringing notification (elapsedRealtime), 0 = not waiting. */
    val answerAt = MutableStateFlow(0L)
    /** True while the chat is on screen (no chat notifications then). */
    @Volatile var chatVisible = false
    @Volatile var foreground = false
    /** When the app last went out of sight. */
    @Volatile var hiddenAt = 0L

    private val baseHost: String by lazy { java.net.URI(BuildConfig.BASE_URL).host ?: "" }

    fun init(a: Application) {
        app = a
        prefs = Prefs(a)
        cookies = CookieStore(a)
        http = OkHttpClient.Builder()
            .cookieJar(cookies)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(90, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                val req = chain.request()
                val b = req.newBuilder().header("user-agent", "OurLittleWorld-Android/${BuildConfig.VERSION_NAME} (Linux; Android ${android.os.Build.VERSION.RELEASE}; ${android.os.Build.MODEL} Build/x)")
                // our own server only: this phone is already signed into its seat, so it never needs the PIN
                val s = prefs.session
                if (s != null && req.url.host == baseHost) b.header("x-xoolo-app", "${s.roomId}.${s.token}")
                chain.proceed(b.build())
            }
            // a song can lead on to the private storage: our own sign-in never goes along to another address
            .addNetworkInterceptor { chain -> val r = chain.request(); chain.proceed(if (r.url.host != baseHost && r.header("x-xoolo-app") != null) r.newBuilder().removeHeader("x-xoolo-app").build() else r) }
            .build()
        api = Api(BuildConfig.BASE_URL, OkEngine(http))
        auth = Auth(api)
        Notifier.channels(a)
        Ding.load(a)
        prefs.session?.let { open(it, start = false) }
    }

    val session: Session? get() = conn.value?.session

    /** Open our room with this seat. Never creates a room. */
    fun open(s: Session, start: Boolean = true) {
        conn.value?.stop()
        prefs.session = s
        val c = RoomConn(api, s, scope)
        // speed: show the last copy saved on this phone straight away (14 days max), then refresh from the server
        try {
            val snap = prefs.snapshot?.let { JSONX.parseToJsonElement(it).asObj() }
            if (snap != null && snap.i("seat") == s.seat && snap.s("roomId") == s.roomId && System.currentTimeMillis() - snap.l("at") < 14 * 86_400_000L) {
                c.restore(snap.o("room"), snap.a("chat").objs().map { ChatMsg(it) })
            }
        } catch (_: Exception) { }
        c.onEvent = { type, data -> onEvent(c, type, data) }
        c.onSnapshot = { saveSnapSoon(it) }
        if (foreground) c.setForeground(true)
        conn.value = c
        // the music follows the room from here and not from the screen, so the next song also starts while the app is in the background
        c.busy = { MusicSync.playing(c.s) }
        musicJob?.cancel()
        musicJob = scope.launch { c.state.distinctUntilChanged { a, b -> a.watch == b.watch && a.offset == b.offset }.collect { MusicSync.onState(app, c, it) } }
        if (start) c.start()
        Push.register()
    }

    private var musicJob: Job? = null
    fun signOutThisPhone() {
        musicJob?.cancel()
        conn.value?.stop(); conn.value = null
        Push.unregister(prefs.session)
        prefs.session = null; prefs.snapshot = null
    }

    val uploads: Uploads? get() = conn.value?.let { Uploads(it) }

    private fun onEvent(c: RoomConn, type: String, data: Any?) {
        when (type) {
            "msg" -> if (foreground) { if (Notifier.fresh((data as ChatMsg).id)) Ding.play(app) } else Notifier.localMessage(app, data as ChatMsg)
            "love" -> if (!foreground) Notifier.show(app, "My love ❤️", if ((data as? JsonObject).s("kind") == "kiss") "sent you a kiss 💋" else "is missing you 🥺", "love", "home")
        }
        void(c)
    }

    private var snapJob: Job? = null
    private fun saveSnapSoon(st: ConnState) {
        if (snapJob?.isActive == true) return
        snapJob = scope.launch {
            delay(2000)
            val s = conn.value?.s ?: return@launch
            val sess = conn.value?.session ?: return@launch
            val chat = s.chat.filter { !it.once || it.opened > 0 }.takeLast(150).map { it.raw }
            try { prefs.snapshot = jo("at" to System.currentTimeMillis(), "seat" to sess.seat, "roomId" to sess.roomId, "room" to s.room, "chat" to chat).toString() } catch (_: Exception) { }
        }
    }

    fun appVisible(on: Boolean) {
        foreground = on
        if (on) MusicSync.opened()
        if (!on) hiddenAt = System.currentTimeMillis()
        runCatching { AutoUpdate.visible(app, on) }
        conn.value?.setForeground(on)
        if (on) { Push.keep(); Notifier.clearCall(app); if (chatVisible) Notifier.clearChat(app) }
        if (on) conn.value?.let { if (it.s.status != ConnStatus.Live) it.start() }
    }
}

@Suppress("UNUSED_PARAMETER") private fun void(x: Any?) {}
