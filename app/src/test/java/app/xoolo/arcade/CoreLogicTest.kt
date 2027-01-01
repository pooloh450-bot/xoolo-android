package app.xoolo.arcade

import app.xoolo.arcade.core.ChatMsg
import app.xoolo.arcade.core.Logic
import app.xoolo.arcade.core.Pres
import app.xoolo.arcade.core.RoomConn
import app.xoolo.arcade.core.jo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreLogicTest {
    @Test fun dailyQuestionIndexMatchesTheWebsite() {
        // values computed with the website's dqIndex (shared/couple.ts) for 130 questions
        assertEquals(58, Logic.dqIndex("2026-12-20", 130))
        assertEquals(54, Logic.dqIndex("2025-01-01", 130))
    }

    @Test fun watchPositionAdvancesOnlyWhilePlaying() {
        assertEquals(12.5, Logic.watchPos(jo("pos" to 12.5, "at" to 1000, "playing" to false), 9000), 0.001)
        assertEquals(20.5, Logic.watchPos(jo("pos" to 12.5, "at" to 1000, "playing" to true), 9000), 0.001)
    }

    @Test fun partnerStatusIsHonest() {
        val off = Pres.from(jo("online" to listOf(true, false), "lastSeen" to listOf(0, 0)))
        assertEquals("Offline", Logic.partnerStatus(off, 1, true).text)
        val reading = Pres.from(jo("online" to listOf(true, true), "act" to listOf(null, mapOf("s" to "chat", "d" to "up", "at" to 1))))
        assertEquals("Reading older messages", Logic.partnerStatus(reading, 1, true).text)
        val typing = Pres.from(jo("online" to listOf(true, true), "typing" to listOf(0, 5)))
        assertEquals("typing…", Logic.partnerStatus(typing, 1, true).text)
    }

    @Test fun receiptsFollowMarks() {
        val p = Pres.from(jo("read" to listOf(mapOf("id" to 0), mapOf("id" to 4)), "dlv" to listOf(mapOf("id" to 0), mapOf("id" to 6))))
        assertEquals("Seen", Logic.receipt(4, p, 1)); assertEquals("Delivered", Logic.receipt(5, p, 1)); assertEquals("Sent", Logic.receipt(7, p, 1))
    }

    @Test fun chatEventsApplyLikeTheWebsite() {
        val a = ChatMsg(jo("id" to 1, "seat" to 0, "at" to 10, "kind" to "text", "text" to "hi"))
        val b = ChatMsg(jo("id" to 2, "seat" to 1, "at" to 11, "kind" to "photo", "cm" to "x", "once" to 1))
        val edit = ChatMsg(jo("id" to 3, "seat" to 0, "at" to 12, "kind" to "edit", "target" to 1, "text" to "hello"))
        val opened = ChatMsg(jo("id" to 4, "seat" to 0, "at" to 13, "kind" to "opened", "target" to 2))
        val out = RoomConn.mergeEvents(listOf(a, b, edit, opened), listOf(edit, opened))
        assertEquals("hello", out.first { it.id == 1L }.text)
        assertTrue(out.first { it.id == 2L }.opened > 0); assertTrue(out.first { it.id == 2L }.cm.isEmpty())
        val unsent = RoomConn.mergeEvents(out, listOf(ChatMsg(jo("id" to 5, "seat" to 0, "at" to 14, "kind" to "unsend", "target" to 1))))
        assertTrue(unsent.first { it.id == 1L }.deleted); assertFalse(unsent.first { it.id == 1L }.text.isNotEmpty())
    }

    @Test fun moonIsSane() { val m = Logic.moon(947182440000L); assertEquals("New moon", m.name); assertTrue(m.lit < 0.01) }
}
