package com.knightonnatasha.yt

import org.junit.Assert.*
import org.junit.Test

class LogicTest {
    private var t = 1_000_000L
    private val gate = DriveGate { t }

    @Test fun startsLockedAndRedLightDoesNotUnlock() {
        assertTrue(gate.locked)
        repeat(600) { t += 1000; gate.onSpeed(0f); gate.tick() }
        assertTrue(gate.locked)
    }

    @Test fun drivingLocksAndStoppingAloneDoesNotUnlock() {
        gate.onHostConfirmedParked()
        assertFalse(gate.locked)
        gate.onSpeed(5f) // GPS แกว่งขณะจอด
        assertFalse(gate.locked)
        gate.onSpeed(7f)
        assertTrue(gate.locked)
        gate.onSpeed(0f)
        assertTrue(gate.locked)
    }

    @Test fun staysOpenWithProofButExpiresWithout() {
        gate.onHostConfirmedParked()
        repeat(1000) { t += 1000; gate.onSpeed(0.5f); gate.tick() }
        assertFalse(gate.locked)
        t += DriveGate.BLIND_MS + 1
        gate.tick()
        assertTrue(gate.locked)
    }

    @Test fun movingAwayLocks() {
        gate.onHostConfirmedParked()
        gate.onMovedAway()
        assertTrue(gate.locked)
    }

    @Test fun mirrorFitsAndMapsTouches() {
        val f = Fit.of(800, 480, 2000, 1000) // จอมือถือกว้างกว่า: ขอบดำซ้ายขวา
        assertEquals(listOf(166, 0, 1667, 1000), listOf(f.x, f.y, f.w, f.h))
        assertEquals(400f, f.toSourceX(1000f), 1f)
        assertEquals(240f, f.toSourceY(500f), 1f)
        assertTrue(f.toSourceX(10f) < 0)
    }

    @Test fun linksFromInput() {
        assertNull(Links.fromInput("  "))
        assertEquals("https://m.youtube.com/results?search_query=lo-fi+%E0%B9%80%E0%B8%9E%E0%B8%A5%E0%B8%87", Links.fromInput("lo-fi เพลง"))
        assertEquals("https://example.com/a", Links.fromInput("example.com/a"))
        assertEquals("https://m.youtube.com/watch?v=abc123", Links.fromInput("https://youtu.be/abc123?si=zzz"))
        assertEquals("https://m.youtube.com/watch?v=abc&list=PL1&t=30", Links.fromInput("http://www.youtube.com/watch?t=30&v=abc&list=PL1"))
        assertEquals("https://m.youtube.com/watch?v=live1", Links.fromInput("https://youtube.com/live/live1?feature=share"))
        assertEquals("https://music.youtube.com/watch?v=x", Links.fromInput("https://music.youtube.com/watch?v=x"))
        assertNull(Links.normalize("javascript:alert(1)"))
        assertNull(Links.normalize("intent://x"))
        assertFalse(Links.isYouTube("notyoutube.com"))
    }

    @Test fun sharedAndResume() {
        assertEquals("https://m.youtube.com/watch?v=q1", Links.fromShared("ดูนี่ https://youtu.be/q1 สนุกมาก"))
        assertNull(Links.fromShared("ไม่มีลิงก์"))
        assertEquals("https://m.youtube.com/watch?v=a&t=95s", Links.resume("https://m.youtube.com/watch?v=a&t=3", 95))
        assertEquals("https://example.com/v", Links.resume("https://example.com/v", 95))
    }

    @Test fun eqRoundTripAndBadData() {
        EqSettings.PRESETS.forEach { assertEquals(it, EqSettings.decode(it.encode())); assertEquals(10, it.gains.size) }
        assertEquals(EqSettings.PRESETS[0], EqSettings.decode("พัง|1,2|x"))
        assertEquals(12, EqSettings.decode("x|99,0,0,0,0,0,0,0,0,0|0").gains[0])
    }
}
