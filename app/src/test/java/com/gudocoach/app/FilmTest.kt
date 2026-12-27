package com.gudocoach.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId

class FilmTest {
    private val frames = (1..5).map { Frame(it, it * 1000L, 37.0 + it, 127.0, null, "f/8") }

    @Test fun rollRoundTripKeepsEverythingAndCleansTabs() {
        val roll = Roll(42, "제주\t여행", "Portra\n400", true, frames + Frame(6, 6000, null, null, 12.5, "메모\t탭"))
        val back = parseRoll(42, roll.serialize())!!
        assertEquals("제주 여행", back.name)
        assertEquals("Portra 400", back.film)
        assertEquals(true, back.finished)
        assertEquals(6, back.frames.size)
        assertEquals(frames[0], back.frames[0])
        assertNull(back.frames[5].lat)
        assertEquals(12.5, back.frames[5].alt!!, 0.0)
        assertEquals("메모 탭", back.frames[5].note)
        assertEquals(7, back.nextNo)
        assertNull(parseRoll(1, "not a roll"))
        assertEquals(1, Roll(1, "a", "b").nextNo)
    }

    @Test fun naturalOrderSortsNumbersAsNumbers() {
        val names = listOf("scan_10.jpg", "scan_2.jpg", "Scan_1.jpg", "scan_02b.jpg", "000123.jpg", "000045.jpg")
        assertEquals(listOf("000045.jpg", "000123.jpg", "Scan_1.jpg", "scan_2.jpg", "scan_02b.jpg", "scan_10.jpg"), names.sortedWith(NATURAL_ORDER))
    }

    @Test fun assignInOrderWithStartAndReverse() {
        assertEquals(listOf(1, 2, 3), assignFrames(3, frames).map { it?.no })
        assertEquals(listOf(3, 4, 5, null), assignFrames(4, frames, firstNo = 3).map { it?.no })
        assertEquals(listOf(3, 2, 1), assignFrames(3, frames, reversed = true).map { it?.no })
        // 중간에 지운 컷이 있으면 그 자리는 비운다
        assertEquals(listOf(1, null, 3), assignFrames(3, frames.filter { it.no != 2 }).map { it?.no })
        assertEquals(emptyList<Int?>(), assignFrames(0, frames).map { it?.no })
    }

    @Test fun exifTimeStringsRoundTrip() {
        val t = java.time.Instant.parse("2026-12-27T06:00:05Z").toEpochMilli()
        val (text, off) = exifTimeStrings(t, ZoneId.of("Asia/Seoul"))
        assertEquals("2026:12:27 15:00:05", text)
        assertEquals("+09:00", off)
        assertEquals(t, parseExifTime(text, off, ZoneId.of("UTC")))
        assertEquals("+00:00", exifTimeStrings(t, ZoneId.of("UTC")).second)
        assertEquals("-03:30", exifTimeStrings(t, ZoneId.of("America/St_Johns")).second)
    }
}
