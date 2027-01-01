package app.xoolo.arcade.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlin.math.max
import kotlin.math.min

/**
 * The live connection to our room — a port of the website's Conn class (src/client/net.ts):
 * the same long-poll "sync", the same honest presence ("away" when the app is in the background),
 * the same chat event handling. It never creates a room and never resets anything.
 */
class RoomConn(
    val api: Api,
    val session: Session,
    private val scope: CoroutineScope,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val _state = MutableStateFlow(ConnState(seat = session.seat))
    val state: StateFlow<ConnState> = _state.asStateFlow()
    val s: ConnState get() = _state.value

    /** "msg" (partner's new message), "joined", "love" (miss / kiss burst). */
    var onEvent: (type: String, data: Any?) -> Unit = { _, _ -> }
    /** Called after every change worth saving for a fast next start. */
    var onSnapshot: (ConnState) -> Unit = {}

    private val fg = MutableStateFlow(true)
    private var bgSince = 0L
    /** True while this phone plays our music: then the room stays connected in the background too. */
    var busy: () -> Boolean = { false }
    private var loopJob: Job? = null
    private var req: Deferred<JsonObject>? = null
    private val kicks = MutableStateFlow(0)
    private var sig = ""
    private var failures = 0
    private var chatLoaded = false
    private var stopped = true
    private var lastStatus = ""
    private var lastDlv = 0L
    private var lastTyping = 0L

    fun now(): Long = clock() + s.offset
    private fun set(f: (ConnState) -> ConnState) { _state.value = f(_state.value) }

    fun restore(room: JsonObject?, chat: List<ChatMsg>) {
        if (room != null && s.room == null) set { it.copy(room = room, chat = chat) }
    }

    fun start() {
        if (!stopped) return
        stopped = false
        loopJob = scope.launch { loop() }
    }

    fun stop() {
        stopped = true
        req?.cancel(); loopJob?.cancel(); loopJob = null
    }

    /** Wake the loop now (network back, app opened). */
    fun kick() { failures = 0; kicks.value = kicks.value + 1; req?.cancel() }

    /** The app moved to the foreground / background — same rules as the website's visibilitychange. */
    fun setForeground(on: Boolean) {
        if (fg.value == on) return
        fg.value = on
        if (!on) {
            bgSince = clock()
            leave()
            req?.cancel() // the next sync says "away", so the server never shows a backgrounded phone as online
        } else {
            bgSince = 0
            kick()
            val st = lastStatus; lastStatus = ""
            if (st.isNotEmpty()) { val parts = st.split("|", limit = 2); status(parts[0], parts.getOrElse(1) { "" }) }
        }
    }
    val foreground: Boolean get() = fg.value

    fun leave() {
        scope.launch { try { api.call("rooms/${session.roomId}/leave", jo("token" to session.token), 6_000) } catch (_: Exception) { } }
    }

    private suspend fun loop() {
        var first = true
        while (currentCoroutineContext().isActive && !stopped) {
            if (!fg.value && bgSince > 0 && clock() - bgSince > 120_000 && !busy()) { // two minutes in the background: rest until opened again
                withTimeoutOrNull(3000) { fg.first { it } }
                first = true
                continue
            }
            val t0 = clock()
            try {
                val body = jo(
                    "token" to session.token, "v" to s.v, "c" to s.chatN, "wait" to !first,
                    "ms" to if (fg.value) 20_000 else 8_000, "p" to sig, "away" to if (fg.value) 0 else 1, "mus" to if (!fg.value && busy()) 1 else 0,
                )
                val d = scope.async { api.call("rooms/${session.roomId}/sync", body, 32_000) }
                req = d
                val r = d.await()
                val t1 = clock()
                if (t1 - t0 < 2500 && r.has("now")) set { it.copy(offset = r.l("now") - (t0 + t1) / 2) }
                sig = r.s("sig")
                failures = 0
                if (s.status != ConnStatus.Live) set { it.copy(status = ConnStatus.Live, error = "") }
                apply(r)
                first = false
            } catch (e: CancellationException) {
                if (!currentCoroutineContext().isActive || stopped) throw e
                first = true // kicked: start a fresh request at once
            } catch (e: ApiError) {
                when (e.code) {
                    "no_room", "bad_id" -> { stopped = true; set { it.copy(status = ConnStatus.Gone, error = e.message ?: "") }; return }
                    "auth" -> { stopped = true; set { it.copy(status = ConnStatus.Auth, error = e.message ?: "") }; return }
                    "locked" -> { stopped = true; set { it.copy(status = ConnStatus.Locked, error = e.message ?: "") }; return } // the app shows the PIN screen, then start() again
                    "no_store" -> { set { it.copy(status = ConnStatus.NoStore, error = e.message ?: "") }; delay(8000); continue }
                }
                failures++
                set { it.copy(status = if (it.room != null) ConnStatus.Reconnecting else ConnStatus.Connecting, error = e.message ?: "") }
                first = true
                waitOrKick(min(8000L, 400L * (1L shl min(failures, 5))))
            }
        }
    }

    private suspend fun waitOrKick(ms: Long) {
        val k0 = kicks.value
        withTimeoutOrNull(ms) { kicks.first { it != k0 } }
    }

    /** Merge one sync answer — the same rules as net.ts apply(). */
    internal fun apply(r: JsonObject) {
        val pres = Pres.from(r.o("pres"))
        var room = s.room; var v = s.v
        val rr = r.o("room")
        if (rr != null && rr.l("v") >= s.v) {
            val prev = s.room
            room = rr; v = rr.l("v")
            if (prev != null) diffEvents(prev, rr)
        }
        var chat = s.chat
        val incoming = r.a("chat").objs().map { ChatMsg(it) }
        if (incoming.isNotEmpty()) {
            val have = chat.mapTo(HashSet()) { it.id }
            val add = incoming.filter { it.id !in have }
            if (add.isNotEmpty()) {
                chat = mergeEvents((chat + add).sortedBy { it.id }.takeLast(600), add)
                val theirs = add.filter { it.seat != s.seat }.map { it.id }
                if (theirs.isNotEmpty()) markDelivered(theirs.max())
                if (chatLoaded) for (m in add) if (m.seat != s.seat && !m.isEvent) onEvent("msg", m)
                chatLoaded = true
            }
        }
        if (incoming.isEmpty() && rr != null) chatLoaded = true
        val chatN = if (r.has("chatN")) max(s.chatN, r.l("chatN")) else s.chatN
        val seat = if (r.has("seat")) r.i("seat") else s.seat
        set { it.copy(pres = pres, room = room, v = v, chat = chat, chatN = chatN, seat = seat) }
        if (rr != null || incoming.isNotEmpty()) onSnapshot(s)
    }

    private fun diffEvents(prev: JsonObject, next: JsonObject) {
        val miss = next.o("miss"); val pm = prev.o("miss")
        if (miss != null && miss.l("id") != pm.l("id") && miss.i("seat") != s.seat) onEvent("love", miss)
        if (next.a("players").size > prev.a("players").size) onEvent("joined", null)
    }

    // ---------------- actions ----------------

    /** A room action, e.g. {t:'home', a:{t:'photoAdd', …}} or {t:'watch', a:{t:'play'}}. */
    suspend fun act(a: JsonObject): JsonObject {
        try {
            val r = api.call("rooms/${session.roomId}/act", jo("token" to session.token, "a" to a), 15_000)
            r.o("room")?.let { room -> if (room.l("v") >= s.v) { val prev = s.room; set { it.copy(room = room, v = room.l("v")) }; if (prev != null) diffEvents(prev, room) } }
            return r
        } catch (e: ApiError) {
            e.data.o("room")?.let { room -> if (room.l("v") >= s.v) set { it.copy(room = room, v = room.l("v")) } }
            throw e
        }
    }
    suspend fun homeAct(vararg p: Pair<String, Any?>) = act(jo("t" to "home", "a" to jo(*p)))
    suspend fun watchAct(vararg p: Pair<String, Any?>) = act(jo("t" to "watch", "a" to jo(*p)))

    /** Send a chat message with an optimistic bubble; a failure stays visible with Retry. */
    suspend fun sendMsg(body: JsonObject): Boolean {
        val cid = randomId(10)
        val p = Pending(cid, body.with("cid" to cid), at = now())
        set { it.copy(pending = it.pending + p) }
        return flushPending(cid)
    }

    suspend fun flushPending(cid: String): Boolean {
        val p = s.pending.firstOrNull { it.cid == cid } ?: return false
        set { st -> st.copy(pending = st.pending.map { if (it.cid == cid) it.copy(failed = false, error = "") else it }) }
        return try {
            val r = api.call("rooms/${session.roomId}/chat", p.body.with("token" to session.token), 20_000)
            if (p.body.s("kind") != "reaction" && lastTyping > 0) { lastTyping = 0; fire("typing", "stop" to 1) }
            val msg = r.o("msg")
            set { st ->
                val chat = if (msg != null && st.chat.none { it.id == msg.l("id") }) (st.chat + ChatMsg(msg)).sortedBy { it.id } else st.chat
                st.copy(chat = chat, pending = st.pending.filter { it.cid != cid })
            }
            true
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            set { st -> st.copy(pending = st.pending.map { if (it.cid == cid) it.copy(failed = true, error = e.userText()) else it }) }
            false
        }
    }
    fun discardPending(cid: String) = set { st -> st.copy(pending = st.pending.filter { it.cid != cid }) }

    suspend fun sendText(text: String, reply: Long = 0) =
        sendMsg(if (reply > 0) jo("kind" to "text", "text" to text, "reply" to reply) else jo("kind" to "text", "text" to text))

    suspend fun react(target: Long, emoji: String) = sendMsg(jo("kind" to "reaction", "target" to target, "emoji" to emoji))

    suspend fun editMsg(target: Long, text: String) {
        api.call("rooms/${session.roomId}/msgedit", jo("token" to session.token, "target" to target, "action" to "edit", "text" to text))
        val t = now()
        set { st -> st.copy(chat = st.chat.map { if (it.id == target) ChatMsg(it.raw.with("text" to text, "edited" to t)) else it }) }
    }

    suspend fun unsendMsg(target: Long) {
        api.call("rooms/${session.roomId}/msgedit", jo("token" to session.token, "target" to target, "action" to "unsend"))
        set { st -> st.copy(chat = st.chat.map { if (it.id == target) ChatMsg(jo("id" to it.id, "seat" to it.seat, "at" to it.at, "kind" to it.kind, "deleted" to 1)) else it }) }
    }

    /** Older messages (the server keeps the whole history). */
    suspend fun loadOlder(): Boolean {
        val firstId = s.chat.firstOrNull()?.id ?: return false
        val r = api.call("rooms/${session.roomId}/hist", jo("token" to session.token, "before" to firstId), 20_000)
        val older = r.a("chat").objs().map { ChatMsg(it) }
        set { st ->
            val have = st.chat.mapTo(HashSet()) { it.id }
            val add = older.filter { it.id !in have }
            st.copy(chat = mergeEvents((add + st.chat).sortedBy { it.id }, add), hasOlder = r.b("more"))
        }
        return older.isNotEmpty()
    }

    fun markDelivered(upto: Long) {
        if (upto <= 0 || upto <= lastDlv) return
        lastDlv = upto
        scope.launch { try { api.call("rooms/${session.roomId}/read", jo("token" to session.token, "upto" to upto, "kind" to "dlv")) } catch (_: Exception) { lastDlv = 0 } }
    }

    /** Seen: only call this when the chat is open, in the foreground, at the newest message. */
    fun markRead(upto: Long) {
        if (upto <= 0 || upto <= s.lastRead) return
        set { it.copy(lastRead = upto) }
        scope.launch { try { api.call("rooms/${session.roomId}/read", jo("token" to session.token, "upto" to upto)) } catch (_: Exception) { set { it.copy(lastRead = 0) } } }
    }

    fun typing() {
        if (clock() - lastTyping < 3500) return
        lastTyping = clock()
        fire("typing")
    }

    /** What the partner sees: lobby, chat (|up when reading older messages), music|<title>, recording. */
    fun status(st: String, d: String = "") {
        val key = "$st|$d"
        if (key == lastStatus) return
        lastStatus = key
        if (!fg.value) return // never claim to be in the app while it's in the background
        scope.launch { try { api.call("rooms/${session.roomId}/status", jo("token" to session.token, "s" to st, "d" to d)) } catch (_: Exception) { lastStatus = "" } }
    }

    private fun fire(op: String, vararg extra: Pair<String, Any?>) {
        scope.launch { try { api.call("rooms/${session.roomId}/$op", jo("token" to session.token, *extra)) } catch (_: Exception) { } }
    }

    suspend fun post(op: String, vararg p: Pair<String, Any?>, timeoutMs: Long = 20_000): JsonObject =
        api.call("rooms/${session.roomId}/$op", jo("token" to session.token, *p), timeoutMs)

    // ---------------- private media URLs (only work with this room's media key; never public) ----------------
    fun photoUrl(pid: String) = api.url("rooms/${session.roomId}/p/$pid?k=${s.mediaKey}")
    fun mediaUrl(mid: String) = api.url("rooms/${session.roomId}/m/$mid?k=${s.mediaKey}")
    fun chatMediaUrl(mid: String) = api.url("rooms/${session.roomId}/cm/$mid?k=${s.mediaKey}")
    fun viewOnceUrl(tok: String) = api.url("rooms/${session.roomId}/vo/$tok")
    fun songUrl(sid: String) = api.url("rooms/${session.roomId}/s/$sid?k=${s.mediaKey}")

    companion object {
        private val ALNUM = "abcdefghijklmnopqrstuvwxyz0123456789"
        fun randomId(n: Int) = buildString { val r = java.security.SecureRandom(); repeat(n) { append(ALNUM[r.nextInt(ALNUM.length)]) } }

        /** Apply edit / unsend / opened / clear events to the visible list (same as the website). */
        fun mergeEvents(list0: List<ChatMsg>, add: List<ChatMsg>): List<ChatMsg> {
            var list = list0
            for (ev in add) {
                when (ev.kind) {
                    "edit" -> list = list.map { if (it.id == ev.target) ChatMsg(it.raw.with("text" to ev.text, "edited" to ev.at)) else it }
                    "opened" -> list = list.map { if (it.id == ev.target) ChatMsg(JsonObject(it.raw - "cm" - "vk").with("opened" to ev.at)) else it }
                    "unsend" -> list = list.map { if (it.id == ev.target) ChatMsg(jo("id" to it.id, "seat" to it.seat, "at" to it.at, "kind" to it.kind, "deleted" to 1)) else it }
                    "clear" -> {
                        val before = ev.raw.l("before"); val mode = ev.raw.s("mode")
                        list = list.filter { m ->
                            m.id >= ev.id || !(before == 0L || m.at < before) || (mode == "mine" && m.seat != ev.seat) || (m.isEvent && mode != "all")
                        }
                    }
                }
            }
            return list
        }
    }
}
