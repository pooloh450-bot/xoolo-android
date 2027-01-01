package app.xoolo.arcade.core

import kotlin.math.abs

/**
 * Keeps a website's own video in step with the room's clock. It hears from assets/film.js in every frame of the page,
 * picks the frame with the film, and answers only that one. No Android in here, so it can be tested against a real browser.
 * A small difference is caught up by playing 6 % faster or slower; more than 3 seconds is a jump.
 */
class FilmSync(
    private val act: (String, Float) -> Unit, // to the room: play, pause, seek
    private val ready: () -> Unit, private val ended: () -> Unit, private val cant: (String) -> Unit,
    private val length: (Float) -> Unit, private val hint: (String) -> Unit,
) {
    private class Frame(val id: String, val t: Float, val paused: Boolean, val state: Int, val dur: Float, val end: Boolean, val top: Float, val other: Boolean, val rate: Float, val seeking: Boolean, val at: Long, val reply: (String) -> Unit) {
        fun pos(now: Long) = if (paused || state < 3) t else t + (now - at) / 1000f * rate
        val long get() = top >= LONG
    }
    private val frames = LinkedHashMap<String, Frame>()
    private var film: String? = null
    private var born = 0L; private var seenAt = 0L; private var warmAt = 0L; private var goAt = 0L; private var rateAt = 0L
    private var jumpAt = 0L; private var lead = 0f; private var quiet = 0L
    private var hinted = false; private var played = false; private var over = false; private var gone = false
    private var stuck = 0L; private var waiting = false; private var actAt = 0L; private var shortMs = 0L; private var lastTick = 0L; private var speed = 1f; private var ranAt = 0L; private var onSince = 0L
    // what the room does now
    private var playing = false; private var lobby = true

    /** A message from one frame of the page. */
    fun hear(msg: String, now: Long, reply: (String) -> Unit) {
        if (msg.length > 200) return
        val p = msg.split("|"); if (p.size < 5) return
        val id = p[1].take(12); val t = p[2].toFloatOrNull()?.takeIf { it.isFinite() && it >= 0 } ?: return
        if (p[0] == "u") { // someone used the site's own buttons on this phone: the other phone follows
            if (id != film || lobby || gone) return
            val paused = p[3] == "1"
            if (paused == playing) tell(if (paused) "pause" else "play", t, now) else if (p[4] == "1") tell("seek", t, now) else return
            waiting = false; quiet = now + 1200
        } else if (p[0] == "s" && p.size >= 11) {
            if (id !in frames && frames.size >= 24) return
            frames[id] = Frame(id, t, p[3] == "1", p[4].toIntOrNull() ?: 0, p[5].toFloatOrNull() ?: 0f, p[6] == "1", p[7].toFloatOrNull()?.takeIf { it.isFinite() } ?: 0f, p[8] == "1", p[9].toFloatOrNull() ?: 1f, p[10] == "1", now, reply)
        }
    }

    private fun tell(what: String, pos: Float, now: Long) { actAt = now; act(what, pos) }
    private fun stop(why: String) { if (!gone) { gone = true; cant(why) } }

    /** Four times a second. [target] is where the film should be now. */
    fun tick(now: Long, loaded: Boolean, playing: Boolean, lobby: Boolean, target: Float) {
        this.playing = playing; this.lobby = lobby
        if (gone) return
        if (born == 0L) { born = now; seenAt = now; lastTick = now }
        val step = (now - lastTick).coerceIn(0, 1000); lastTick = now
        frames.values.removeAll { now - it.at > 2500 }
        val best = frames.values.maxByOrNull { it.top }
        val cur = film?.let { frames[it] }
        val f = if (cur != null && best != null && best.top <= cur.top * 1.1f + 1f) cur else best
        if (f == null) {
            if (!hinted && loaded && now - seenAt > 8000) { hinted = true; hint("Press play on the video once. It waits for both of you.") }
            if (now - seenAt > (if (loaded) 45_000 else 60_000)) stop("This website can’t play together on both phones.")
            return
        }
        seenAt = now; film = f.id
        if (f.dur < 0) { stop("A live video can’t play together on both phones."); return }
        if (f.top > 0) length(f.top)
        if (now < quiet) return

        if (lobby) {
            if (f.state >= 2) { stuck = 0; f.reply("hold"); ready() } else { // many players load nothing until play is pressed: press it, the page holds it as soon as there is a picture
                if (stuck == 0L) stuck = now
                if (now - warmAt > 4000) { warmAt = now; f.reply("warm") }
                if (!hinted && now - stuck > 9000) { hinted = true; hint("Press play on the video once. It waits for both of you.") }
                if (now - stuck > 60_000) stop("This website doesn’t let the app play its video.")
            }
            return
        }
        // the site's own advert: it plays to its end, and the film waits for it on both phones
        val advert = f.long && ((f.dur > 0 && f.dur < LONG) || (f.paused && (f.other || frames.values.any { it.id != f.id && !it.paused && it.state >= 2 && it.top > 1f })))
        if (advert) {
            stuck = 0
            if (playing && now - actAt > 1500) { waiting = true; tell("pause", if (f.paused && f.long && abs(target - f.t) < 15f) f.t else target, now) }
            if (f.dur > 0 && f.dur < LONG) { if (f.paused && now - goAt > 1000) { goAt = now; f.reply("play") } }
            return
        }
        if (waiting) { if (playing) waiting = false else if (now - actAt > 700) { waiting = false; tell("play", target, now); return } }
        if (!f.long) { if (playing && !f.paused) shortMs += step }
        else if (shortMs > 0) { // an advert before the film, in the same player: the film begins now, for both of you
            val before = shortMs / 1000f; shortMs = 0
            if (playing && target - before < 6f) { tell("seek", f.pos(now), now); quiet = now + 1000; return }
        }
        if (f.end) { if (playing && !over && target > f.top - 8f) { over = true; ended() } ; return }
        over = false
        val diff = target - f.pos(now)
        if (!playing) {
            stuck = 0; ranAt = 0; onSince = 0
            if (now - goAt > 1000 || !f.paused) { goAt = now; f.reply("hold") }
            if (f.rate != 1f && now - rateAt > 500) { rateAt = now; f.reply("rate|1") }
            if (f.long && f.state >= 1 && !f.seeking && abs(diff) > 0.4f && now - jumpAt > 2000) { jumpAt = now; f.reply("to|$target") }
            return
        }
        if (onSince == 0L) onSince = now
        if (f.paused) {
            if (now - onSince > 1500 && now - ranAt < 2500) return // the site stopped it by itself: often an advert is about to come, so look first
            if (now - goAt > 600) { goAt = now; f.reply("play") }
            if (f.state >= 2 && !played) { if (stuck == 0L) stuck = now else if (now - stuck > 10_000) { stop("This website doesn’t let the app play its video."); return } }
        } else { f.reply("go"); played = true; stuck = 0; ranAt = now }
        if (!f.long || f.seeking || f.state < 1) return
        if (abs(diff) > 3f) {
            if (target >= f.top - 1f) return
            if (now - jumpAt < 1500 || (f.state < 3 && now - jumpAt < 6000)) return
            // late again just after a jump: loading took that long, so aim a little ahead this time
            lead = if (diff > 0 && now - jumpAt < 12_000) (lead + diff).coerceIn(0f, 8f) else 0f
            jumpAt = now; speed = 1f; f.reply("to|${target + lead}")
            if (f.rate != 1f) f.reply("rate|1")
            return
        }
        speed = if (f.state < 3) 1f else if (abs(diff) > 0.25f) (if (diff > 0) 1.06f else 0.94f) else if (abs(diff) < 0.06f || (speed > 1f) != (diff > 0)) 1f else speed
        if (abs(f.rate - speed) > 0.005f && now - rateAt > 350) { rateAt = now; f.reply("rate|$speed") }
    }

    private companion object { const val LONG = 90f } // anything shorter can be an advert: it is never moved
}
