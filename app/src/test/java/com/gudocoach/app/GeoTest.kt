package com.gudocoach.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class GeoTest {
    private val min = 60_000L
    private val track = listOf(
        TrackPoint(0, 37.0, 127.0, 10.0),
        TrackPoint(10 * min, 37.1, 127.2, 30.0),
        // 여기서 기록이 2시간 끊김
        TrackPoint(130 * min, 35.0, 129.0, null),
    )

    @Test fun interpolatesBetweenNeighbours() {
        val f = locate(track, 5 * min)!!
        assertEquals(37.05, f.lat, 1e-9)
        assertEquals(127.1, f.lon, 1e-9)
        assertEquals(20.0, f.alt!!, 1e-9)
    }

    @Test fun exactPointAndEnds() {
        assertEquals(37.1, locate(track, 10 * min)!!.lat, 1e-9)
        assertEquals(37.0, locate(track, -3 * min)!!.lat, 1e-9)
        assertEquals(35.0, locate(track, 133 * min)!!.lat, 1e-9)
    }

    @Test fun doesNotGuessAcrossAGapOrFarFromLog() {
        // 끊긴 구간 한가운데: 앞뒤를 이어 붙이지 않는다
        assertNull(locate(track, 70 * min))
        // 끊긴 구간이지만 앞 점에서 5분 안: 앞 점 위치
        assertEquals(37.1, locate(track, 13 * min)!!.lat, 1e-9)
        assertNull(locate(track, -6 * min))
        assertNull(locate(track, 136 * min))
        assertNull(locate(emptyList(), 0))
    }

    @Test fun csvRoundTripSkipsBrokenLines() {
        val text = track.joinToString("\n") { it.toCsv() } + "\nbroken,line\n\n"
        assertEquals(track, parseTrack(text))
        assertEquals(listOf(1L, 2L), parseTrack("2,1.0,1.0,,\n1,1.0,1.0,,").map { it.time })
    }

    @Test fun exifTimeUsesOffsetWhenPresentElseZone() {
        val seoul = ZoneId.of("Asia/Seoul")
        // 2026-12-27 15:00:00 +09:00 == 06:00:00 UTC
        val utc = java.time.Instant.parse("2026-12-27T06:00:00Z").toEpochMilli()
        assertEquals(utc, parseExifTime("2026:12:27 15:00:00", "+09:00", ZoneId.of("UTC")))
        assertEquals(utc, parseExifTime("2026:12:27 15:00:00", null, seoul))
        assertEquals(utc, parseExifTime("2026:12:27 15:00:00", "   ", seoul))
        assertEquals(utc, parseExifTime("2026:12:27 07:00:00", "+01:00", seoul))
        assertNull(parseExifTime(null, null, seoul))
        assertNull(parseExifTime("0000:00:00 00:00:00", null, seoul))
        assertNull(parseExifTime("garbage", null, seoul))
    }

    @Test fun gpxHasEveryPointWithUtcTime() {
        val gpx = toGpx(track, "a<b&c")
        assertEquals(3, Regex("<trkpt ").findAll(gpx).count())
        assertTrue(gpx.contains("<time>1970-01-01T00:10:00Z</time>"))
        assertTrue(gpx.contains("<ele>30.0</ele>"))
        assertTrue(gpx.contains("a&lt;b&amp;c"))
        assertNotNull(Regex("lat=\"35.0\" lon=\"129.0\"").find(gpx))
    }
}
