// Runs the app's real core code (sync, chat, PIN, link code, uploads) against a local copy of the website's server.
// Start the server first (website repo):  node --experimental-strip-types test/localserver.ts
import app.xoolo.arcade.core.*
import kotlinx.coroutines.*
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

class JdkEngine : HttpEngine {
    private val c = HttpClient.newBuilder().cookieHandler(java.net.CookieManager()).build()
    override suspend fun send(method: String, url: String, body: String?, timeoutMs: Long, headers: Map<String, String>): HttpResult = withContext(Dispatchers.IO) {
        val b = HttpRequest.newBuilder(URI(url)).timeout(Duration.ofMillis(timeoutMs))
        headers.forEach { (k, v) -> b.header(k, v) }
        b.method(method, if (body != null) HttpRequest.BodyPublishers.ofString(body) else HttpRequest.BodyPublishers.noBody())
        val f = c.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString())
        try { val r = runInterruptible { f.get() }; HttpResult(r.statusCode(), r.body()) }
        catch (e: java.util.concurrent.ExecutionException) { throw java.io.IOException(e.cause) }
        finally { f.cancel(true) }
    }
}

var fails = 0
fun ok(c: Boolean, m: String) { if (!c) { fails++; println("FAIL $m") } else println("ok   $m") }

fun main(): Unit = runBlocking {
    val base = System.getenv("BASE") ?: "http://localhost:8790"
    val web = Api(base, JdkEngine())
    // a room made the website's way: two web phones
    val c = web.call("rooms", jo("name" to "Yaxye", "role" to "her-man", "teddy" to "honey"))
    val id = c.s("roomId"); val t0 = c.s("token")
    val j = web.call("rooms/$id/join", jo("name" to "Sariya", "role" to "xoolo", "teddy" to "rose")); val t1 = j.s("token")
    web.call("rooms/$id/chat", jo("token" to t0, "kind" to "text", "text" to "hello from the website"))

    // the website's Settings makes a code for seat 0; the app claims it
    val code = web.call("rooms/$id/linkcode", jo("token" to t0)).s("code")
    val appApi = Api(base, JdkEngine())
    val auth = Auth(appApi)
    val ps = auth.pinStatus(); ok(!ps.hasPin && ps.unlocked, "pin status: no lock on this room")
    val bad = runCatching { auth.claim("AAAA-AAAA") }.exceptionOrNull() as? ApiError
    ok(bad?.code == "bad_code", "a wrong code is refused: ${bad?.message}")
    val sess = auth.claim(code.lowercase().chunked(4).joinToString("-"))
    ok(sess.roomId == id && sess.seat == 0 && sess.token.isNotEmpty(), "claimed the same room, seat 0")

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val conn = RoomConn(appApi, sess, scope)
    val events = mutableListOf<String>()
    conn.onEvent = { t, d -> events += t + ":" + ((d as? ChatMsg)?.text ?: "") }
    conn.start()
    withTimeout(10_000) { while (conn.s.room == null) delay(50) }
    ok(conn.s.status == ConnStatus.Live, "live")
    ok(conn.s.players.size == 2 && conn.s.mediaKey.isNotEmpty(), "room has both players and a media key")
    ok(conn.s.chat.any { it.text == "hello from the website" }, "existing chat history is there")
    ok(conn.s.home != null && conn.s.home.a("photos").size >= 0, "home data present")

    // partner (web seat 1) writes → app sees it through the long poll and gets a 'msg' event
    web.call("rooms/$id/chat", jo("token" to t1, "kind" to "text", "text" to "hi from her phone"))
    withTimeout(10_000) { while (conn.s.chat.none { it.text == "hi from her phone" }) delay(50) }
    ok(events.any { it == "msg:hi from her phone" }, "new partner message arrives live with an event")
    val her = conn.s.chat.last { it.seat == 1 }
    delay(400)
    val wsync = web.call("rooms/$id/sync", jo("token" to t1, "v" to 0, "c" to 0))
    ok(wsync.o("pres").a("dlv").getOrNull(0).asObj().l("id") >= her.id, "delivered receipt sent")

    // app sends text, reply, reaction, edit, unsend
    ok(conn.sendText("from the app"), "send text")
    val mine = conn.s.chat.last { it.text == "from the app" }
    ok(mine.seat == 0, "my message is seat 0")
    ok(conn.sendText("replying", reply = her.id), "send reply")
    ok(conn.react(her.id, "❤️"), "react")
    conn.editMsg(mine.id, "from the app (edited)")
    ok(conn.s.chat.first { it.id == mine.id }.text == "from the app (edited)", "edit")
    val w2 = web.call("rooms/$id/sync", jo("token" to t1, "v" to 0, "c" to 0))
    ok(w2.a("chat").objs().any { it.s("kind") == "edit" && it.l("target") == mine.id }, "the website sees the edit")
    conn.unsendMsg(mine.id)
    ok(conn.s.chat.first { it.id == mine.id }.deleted, "unsend")

    // read receipt only when asked
    conn.markRead(her.id); delay(400)
    val w3 = web.call("rooms/$id/sync", jo("token" to t1, "v" to 0, "c" to 0))
    ok(w3.o("pres").a("read").getOrNull(0).asObj().l("id") >= her.id, "seen receipt")

    // presence: background → away; the website must not show the app as online
    conn.status("chat")
    delay(300)
    conn.setForeground(false)
    delay(1500)
    val w4 = web.call("rooms/$id/sync", jo("token" to t1, "v" to 0, "c" to 0))
    ok(!w4.o("pres").a("online").boolAt(0), "backgrounded app is not shown online")
    conn.setForeground(true)
    withTimeout(8_000) { while (true) { val w = web.call("rooms/$id/sync", jo("token" to t1, "v" to 0, "c" to 0)); if (w.o("pres").a("online").boolAt(0)) break; delay(300) } }
    ok(true, "foreground app shows online again")

    // home actions + uploads
    val up = Uploads(conn)
    val jpeg = java.util.Base64.getDecoder().decode("/9j/4AAQSkZJRgABAQEASABIAAD/2wBDAP" + "A".repeat(200) + "//2Q==")
    runCatching { up.addPicture(jpeg, 10, 10, day = Logic.localDay(System.currentTimeMillis())) }.onFailure { println("  (picture: ${it.message})") }
    ok(conn.s.home.a("photos").objs().any { it.s("day") == Logic.localDay(System.currentTimeMillis()) && it.s("by") == "her-man" }, "today's photo added (as her-man)")
    conn.homeAct("t" to "c_dq", "text" to "you ❤️")
    val day = Logic.utcDay(conn.now())
    ok(conn.s.home.o("cp").a("dq").objs().any { it.s("day") == day }, "answered today's question")
    val dqQ = conn.s.home.o("cp").a("dq").objs().first { it.s("day") == day }.i("q")
    ok(dqQ == Logic.dqIndex(day, 130), "daily question index matches the server ($dqQ)")
    val mid = up.uploadMedia(byteArrayOf(0x52, 0x49, 0x46, 0x46) + ByteArray(400), "audio/mp4")
    ok(mid.length == 16, "voice upload gives a private id")
    ok(conn.sendMsg(jo("kind" to "voice", "media" to mid, "dur" to 3)), "voice message sent")
    val wk = conn.post("wrapped", "tzo" to 0, "w" to 0)
    ok(wk.a("days").size == 7, "Our Week loads (7 days)")

    // music: load YouTube, pause, favourite
    conn.watchAct("t" to "load", "url" to "https://youtu.be/dQw4w9WgXcQ", "title" to "Test song")
    ok(conn.s.watch.s("vid") == "dQw4w9WgXcQ" && conn.s.watch.b("playing"), "music: load YouTube")
    conn.watchAct("t" to "pause", "pos" to 12.5)
    ok(!conn.s.watch.b("playing") && Logic.watchPos(conn.s.watch, conn.now()) == 12.5, "music: pause at shared position")
    conn.act(jo("t" to "mfav", "vid" to "dQw4w9WgXcQ", "title" to "Test song"))
    ok(conn.s.room.o("music").a("favs").size == 1, "music: favourite")
    val song = ByteArray(2_000_000) { (it % 251).toByte() }
    var prog = 0f
    up.uploadSong(song, "our song.mp3", "audio/mpeg", queue = true) { prog = it }
    ok(prog == 1f && conn.s.watch.a("queue").objs().any { it.s("vid").startsWith("song:") }, "music: uploaded song queued (2 pieces)")

    // history paging
    val older = runCatching { conn.loadOlder() }
    ok(older.isSuccess, "older history request works")

    // web phones still fine
    ok(web.call("rooms/$id/sync", jo("token" to t0, "v" to 0, "c" to 0)).i("seat") == 0, "website seat 0 token still works")
    // 🔥 streak rules match the server
    val sday = { d: String, h: Int -> java.time.Instant.parse("${d}T${"%02d".format(h)}:00:00Z").toEpochMilli() }
    ok(Logic.streakDay(sday("2026-12-21", 2)) == "2026-12-20", "streak day ends at 3am UK")
    ok(Logic.prevDay("2026-03-01") == "2026-02-28", "prevDay crosses months")
    val hs = kotlinx.serialization.json.Json.parseToJsonElement("""{"snap":{"n":4,"best":6,"last":["2026-12-21","2026-12-20"],"both":"2026-12-20"}}""") as kotlinx.serialization.json.JsonObject
    val st0 = Logic.streak(hs, 0, sday("2026-12-21", 15))
    ok(st0.n == 4 && st0.atRisk && st0.iSentToday && !st0.theySentToday, "alive, at risk, I sent today, my love hasn't")
    ok(Logic.streak(hs, 0, sday("2026-12-23", 15)).n == 0, "a missed day shows 0")
    ok(Logic.streak(null, 0, sday("2026-12-23", 15)).n == 0, "no streak yet")

    conn.stop(); scope.cancel()
    println(if (fails == 0) "\nALL CORE TESTS PASSED" else "\n$fails FAILED")
    kotlin.system.exitProcess(if (fails == 0) 0 else 1)
}
