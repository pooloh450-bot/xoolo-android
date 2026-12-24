package app.xoolo.arcade.core

import kotlinx.serialization.json.JsonObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt

/** Text and numbers shared by several screens — each one mirrors the website so both apps say the same thing. */
object Logic {
    // ---------- partner status (ui.tsx partnerStatus) ----------
    data class PartnerStatus(val text: String, val live: Boolean, val kind: String)

    fun partnerStatus(p: Pres, o: Int, hasPartner: Boolean, now: Long = System.currentTimeMillis()): PartnerStatus {
        if (!hasPartner) return PartnerStatus("", false, "none")
        val a = p.act[o]
        if (p.online[o]) {
            if (p.typing[o] > 0) return PartnerStatus("typing…", true, "typing")
            when {
                a?.s == "recording" -> return PartnerStatus("recording voice message…", true, "recording")
                a?.s == "game" -> return PartnerStatus("Playing ${a.d.ifEmpty { "a game" }}", true, "game")
                a?.s == "music" -> return PartnerStatus("Listening to ${a.d.ifEmpty { "music" }}", true, "music")
                a?.s == "chat" && a.d == "up" -> return PartnerStatus("Reading older messages", true, "chat")
                a?.s == "chat" -> return PartnerStatus("Viewing the chat", true, "chat")
                a?.s == "watch" -> {
                    val parts = a.d.split("·", limit = 2); val t = parts.getOrElse(1) { "" }
                    return PartnerStatus(if (t.isNotEmpty()) (if (parts[0] == "playing") "Watching $t" else "In Watch Together · $t") else "In Watch Together", true, "watch")
                }
                a?.s == "lobby" -> return PartnerStatus("In the lobby", true, "lobby")
            }
            return PartnerStatus("Online", true, "online")
        }
        val ls = p.lastSeen[o]
        return if (ls > 0) PartnerStatus("Last seen ${lastSeen(ls, now)}", false, "offline") else PartnerStatus("Offline", false, "offline")
    }

    fun lastSeen(ts: Long, now: Long = System.currentTimeMillis()): String {
        if (now - ts < 60_000) return "just now"
        val time = hm(ts)
        val d = cal(ts); val n = cal(now)
        if (sameDay(d, n)) return "today at $time"
        n.add(Calendar.DAY_OF_YEAR, -1)
        if (sameDay(d, n)) return "yesterday at $time"
        return "${fmt(ts, "d MMM")} at $time"
    }

    fun ago(t: Long, now: Long = System.currentTimeMillis()): String {
        val m = ((now - t) / 60000.0).roundToInt()
        return when { m < 1 -> "Just now"; m < 60 -> "$m min ago"; m < 1440 -> "${(m / 60.0).roundToInt()} h ago"; else -> fmt(t, "d MMM") }
    }

    // ---------- dates ----------
    private fun cal(t: Long) = Calendar.getInstance().apply { timeInMillis = t }
    private fun sameDay(a: Calendar, b: Calendar) = a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    fun fmt(t: Long, pattern: String, tz: TimeZone? = null): String = SimpleDateFormat(pattern, Locale.UK).apply { if (tz != null) timeZone = tz }.format(Date(t))
    fun hm(t: Long) = fmt(t, "HH:mm")
    /** "2026-12-20" in this phone's time zone (daily photos use it, like the website). */
    fun localDay(t: Long) = fmt(t, "yyyy-MM-dd")
    /** UTC day (the daily question uses it). */
    fun utcDay(t: Long) = fmt(t, "yyyy-MM-dd", TimeZone.getTimeZone("UTC"))
    /** Somalia day (UTC+3) — moods and the miss-you counter. */
    fun somDay(t: Long) = fmt(t + 3 * 3_600_000L, "yyyy-MM-dd", TimeZone.getTimeZone("UTC"))
    fun dayLabel(t: Long, now: Long = System.currentTimeMillis()): String {
        val d = cal(t); val n = cal(now)
        if (sameDay(d, n)) return "Today"
        n.add(Calendar.DAY_OF_YEAR, -1)
        if (sameDay(d, n)) return "Yesterday"
        return if (d.get(Calendar.YEAR) == cal(now).get(Calendar.YEAR)) fmt(t, "EEEE d MMMM") else fmt(t, "d MMMM yyyy")
    }

    fun greeting(hour: Int) = when {
        hour < 5 -> "Still awake, my love?"
        hour < 12 -> "Good morning, my love"
        hour < 18 -> "Good afternoon, my love"
        hour < 22 -> "Good evening, my love"
        else -> "Sleep well soon, my love"
    }

    // ---------- daily question (shared/couple.ts dqIndex) ----------
    fun dqIndex(day: String, count: Int): Int {
        var h = 7L
        for (ch in day) h = (h * 31 + ch.code) and 0xFFFFFFFFL
        return (h % count).toInt()
    }

    // ---------- the moon (Couple7.tsx moon) ----------
    data class Moon(val f: Double, val lit: Double, val name: String)
    private const val SYNODIC = 29.530588853
    private const val NEW_MOON = 947182440000L // 2000-01-06 18:14 UTC
    fun moon(t: Long = System.currentTimeMillis()): Moon {
        val age = ((((t - NEW_MOON) / 86_400_000.0) % SYNODIC) + SYNODIC) % SYNODIC
        val f = age / SYNODIC
        val lit = (1 - cos(2 * PI * f)) / 2
        val name = when { age < 1.2 -> "New moon"; age < 6.6 -> "Waxing crescent"; age < 8.6 -> "First quarter"; age < 13.8 -> "Waxing gibbous"; age < 15.8 -> "Full moon"; age < 21.1 -> "Waning gibbous"; age < 23.1 -> "Last quarter"; age < 28.3 -> "Waning crescent"; else -> "New moon" }
        return Moon(f, lit, name)
    }

    // ---------- distance (Home's "km apart") ----------
    fun km(aLat: Double, aLng: Double, bLat: Double, bLng: Double): Double {
        val r = PI / 180; val dLa = (bLat - aLat) * r; val dLo = (bLng - aLng) * r
        val x = Math.sin(dLa / 2).let { it * it } + cos(aLat * r) * cos(bLat * r) * Math.sin(dLo / 2).let { it * it }
        return 2 * 6371 * Math.asin(Math.sqrt(x))
    }

    // ---------- shared music position (games/together.ts posOf) ----------
    /** Seconds into the current song right now, from the shared state (both phones compute the same). */
    fun watchPos(w: JsonObject?, serverNow: Long): Double {
        if (w == null) return 0.0
        val pos = w.d("pos"); val at = w.l("at")
        return max(0.0, pos + if (w.b("playing")) (serverNow - at) / 1000.0 else 0.0)
    }

    // ---------- 🔥 snap streak (same rules as the server: shared/home.ts) ----------
    /** A streak day ends at 3am UK time. */
    fun streakDay(t: Long): String = fmt(t - 3 * 3_600_000L, "yyyy-MM-dd", TimeZone.getTimeZone("Europe/London"))
    fun prevDay(d: String): String {
        val f = SimpleDateFormat("yyyy-MM-dd", Locale.UK).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val t = runCatching { f.parse(d)!!.time }.getOrNull() ?: return ""
        return f.format(Date(t + 12 * 3_600_000L - 86_400_000L))
    }
    data class Streak(val n: Int, val best: Int, val doneToday: Boolean, val atRisk: Boolean, val iSentToday: Boolean, val theySentToday: Boolean)
    fun streak(home: JsonObject?, seat: Int, now: Long): Streak {
        val S = home.o("snap")
        val d = streakDay(now)
        val last = S.a("last")
        val mine = last.strAt(seat) == d; val theirs = last.strAt(if (seat == 0) 1 else 0) == d
        val both = S.s("both")
        if (S == null || both.isEmpty()) return Streak(0, 0, false, false, mine, theirs)
        val alive = both == d || both == prevDay(d)
        return Streak(if (alive) S.i("n") else 0, S.i("best"), both == d, alive && both != d, mine, theirs)
    }

    fun fmtSecs(s: Double): String { val t = max(0, s.roundToInt()); return "${t / 60}:${(t % 60).toString().padStart(2, '0')}" }

    fun isYouTube(vid: String) = vid.length == 11 && !vid.startsWith("song:") && !vid.startsWith("am:")
    /** A song that plays in Audiomack's own player ("am:artist/song/name"). */
    fun isAudio(vid: String) = vid.startsWith("am:")
    private val AM = Regex("^(?:am:|(?:https?://)?(?:www\\.)?audiomack\\.com/(?:embed/)?)([\\w.-]{1,80})/song/([\\w.%-]{1,140})(?:[/?#].*)?$", RegexOption.IGNORE_CASE)
    /** Reads a pasted Audiomack song link. */
    fun audiomackId(raw: String): String? = AM.find(raw.trim())?.let { "am:${it.groupValues[1]}/song/${it.groupValues[2]}" }

    /** ✓ sent, ✓✓ delivered, Seen — for my own message. */
    fun receipt(msgId: Long, p: Pres, o: Int): String = when {
        p.read[o].id >= msgId -> "Seen"
        p.dlv[o].id >= msgId -> "Delivered"
        else -> "Sent"
    }

    fun approxEq(a: Double, b: Double, tol: Double) = abs(a - b) <= tol
}
