package app.xoolo.arcade.core

import kotlinx.serialization.json.JsonObject

data class Session(val roomId: String, val token: String, val seat: Int)

/** One chat entry exactly as the server stores it. Events (edit, unsend, reaction…) are entries too. */
data class ChatMsg(val raw: JsonObject) {
    val id: Long get() = raw.l("id")
    val seat: Int get() = raw.i("seat")
    val at: Long get() = raw.l("at")
    val kind: String get() = raw.s("kind")
    val text: String get() = raw.s("text")
    val media: String get() = raw.s("media")
    val cm: String get() = raw.s("cm")
    val vk: String get() = raw.s("vk")
    val once: Boolean get() = raw.b("once")
    val opened: Long get() = raw.l("opened")
    val deleted: Boolean get() = raw.b("deleted")
    val edited: Long get() = raw.l("edited")
    val reply: Long get() = raw.l("reply")
    val target: Long get() = raw.l("target")
    val emoji: String get() = raw.s("emoji")
    val sticker: String get() = raw.s("sticker")
    val dur: Double get() = raw.d("dur")
    val w: Int get() = raw.i("w")
    val h: Int get() = raw.i("h")
    val call: JsonObject? get() = raw.o("call")
    val isEvent: Boolean get() = kind in EVENT_KINDS
    companion object { val EVENT_KINDS = setOf("edit", "unsend", "played", "reaction", "clear", "opened") }
}

data class Mark(val id: Long = 0, val at: Long = 0)
data class Activity(val s: String, val d: String, val at: Long)

data class Pres(
    val online: List<Boolean> = listOf(false, false),
    val typing: List<Long> = listOf(0, 0),
    val lastSeen: List<Long> = listOf(0, 0),
    val read: List<Mark> = listOf(Mark(), Mark()),
    val dlv: List<Mark> = listOf(Mark(), Mark()),
    val act: List<Activity?> = listOf(null, null),
    val mus: List<Boolean> = listOf(false, false), // in the app, or listening while it's in the background
) {
    companion object {
        fun from(o: JsonObject?): Pres {
            if (o == null) return Pres()
            fun marks(k: String) = o.a(k).let { arr -> listOf(0, 1).map { i -> arr.getOrNull(i).asObj().let { Mark(it.l("id"), it.l("at")) } } }
            val seen = o.a("lastSeen").takeIf { it.isNotEmpty() } ?: o.a("seen")
            return Pres(
                online = listOf(o.a("online").boolAt(0), o.a("online").boolAt(1)),
                typing = listOf(o.a("typing").longAt(0), o.a("typing").longAt(1)),
                lastSeen = listOf(seen.longAt(0), seen.longAt(1)),
                mus = listOf(o.a("mus").boolAt(0), o.a("mus").boolAt(1)),
                read = marks("read"), dlv = marks("dlv"),
                act = o.a("act").let { arr -> listOf(0, 1).map { i -> arr.getOrNull(i).asObj()?.let { Activity(it.s("s"), it.s("d"), it.l("at")) } } },
            )
        }
    }
}

enum class ConnStatus { Connecting, Live, Reconnecting, Gone, Auth, NoStore, Locked }

data class Pending(val cid: String, val body: JsonObject, val failed: Boolean = false, val error: String = "", val at: Long)

data class ConnState(
    val status: ConnStatus = ConnStatus.Connecting,
    val error: String = "",
    val room: JsonObject? = null,
    val v: Long = 0,
    val seat: Int = 0,
    val chat: List<ChatMsg> = emptyList(),
    val chatN: Long = 0,
    val pres: Pres = Pres(),
    val offset: Long = 0,
    val pending: List<Pending> = emptyList(),
    val hasOlder: Boolean = true,
    val lastRead: Long = 0,
) {
    val other: Int get() = if (seat == 0) 1 else 0
    val players: List<JsonObject> get() = room.a("players").objs()
    val me: JsonObject? get() = players.firstOrNull { it.i("seat") == seat }
    val partner: JsonObject? get() = players.firstOrNull { it.i("seat") == other }
    val mediaKey: String get() = room.s("mediaKey")
    val home: JsonObject? get() = room.o("home")
    val watch: JsonObject? get() = room.o("watch")
    val myRole: String get() = me.s("role", if (seat == 0) "her-man" else "xoolo")
    val partnerRole: String get() = partner.s("role", if (seat == 0) "xoolo" else "her-man")
    fun roleOfSeat(s: Int) = if (s == seat) myRole else partnerRole
}
