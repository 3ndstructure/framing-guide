package com.gudocoach.app

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** 위치 기록의 점 하나. time은 1970년부터의 밀리초(폰 시계). */
data class TrackPoint(val time: Long, val lat: Double, val lon: Double, val alt: Double? = null, val acc: Float? = null)

fun TrackPoint.toCsv(): String = "$time,$lat,$lon,${alt ?: ""},${acc ?: ""}"

/** 한 줄에 점 하나씩 적힌 기록을 읽는다. 깨진 줄은 건너뛴다. */
fun parseTrack(text: String): List<TrackPoint> = text.lineSequence().mapNotNull { line ->
    val p = line.trim().split(",")
    val time = p.getOrNull(0)?.toLongOrNull()
    val lat = p.getOrNull(1)?.toDoubleOrNull()
    val lon = p.getOrNull(2)?.toDoubleOrNull()
    if (time == null || lat == null || lon == null) null
    else TrackPoint(time, lat, lon, p.getOrNull(3)?.toDoubleOrNull(), p.getOrNull(4)?.toFloatOrNull())
}.sortedBy { it.time }.toList()

data class Fix(val lat: Double, val lon: Double, val alt: Double?)

/** 기록된 점이 이 시간 안에 있으면 그 위치를 그대로 쓴다. */
const val MAX_NEAR_MS = 5 * 60_000L

/** 앞뒤 점 사이가 이 시간 이하면 그 사이를 이동했다고 보고 중간 위치를 계산한다. */
const val MAX_SPAN_MS = 20 * 60_000L

/**
 * 시각 t에 어디에 있었는지 기록에서 찾는다. points는 시간순이어야 한다.
 * 기록이 없던 시간대의 사진에 엉뚱한 위치가 들어가지 않도록, 가까운 기록이 없으면 null.
 */
fun locate(points: List<TrackPoint>, t: Long): Fix? {
    if (points.isEmpty()) return null
    var lo = 0
    var hi = points.size
    while (lo < hi) {
        val mid = (lo + hi) / 2
        if (points[mid].time < t) lo = mid + 1 else hi = mid
    }
    val after = points.getOrNull(lo)
    val before = points.getOrNull(lo - 1)
    if (before != null && after != null && after.time - before.time <= MAX_SPAN_MS) {
        val span = after.time - before.time
        val f = if (span == 0L) 0.0 else (t - before.time).toDouble() / span
        val alt = if (before.alt != null && after.alt != null) before.alt + (after.alt - before.alt) * f else before.alt ?: after.alt
        return Fix(before.lat + (after.lat - before.lat) * f, before.lon + (after.lon - before.lon) * f, alt)
    }
    val nearest = listOfNotNull(before, after).minBy { kotlin.math.abs(it.time - t) }
    return if (kotlin.math.abs(nearest.time - t) <= MAX_NEAR_MS) Fix(nearest.lat, nearest.lon, nearest.alt) else null
}

private val EXIF_TIME = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")
private val OFFSET = Regex("[+-]\\d{2}:\\d{2}")

/**
 * 사진에 적힌 촬영 시각을 밀리초로 바꾼다.
 * 사진에 시간대(offset)가 적혀 있으면 그것을 쓰고, 없으면 zone(보통 폰의 시간대)으로 본다.
 */
fun parseExifTime(dateTime: String?, offset: String?, zone: ZoneId): Long? {
    val local = runCatching { LocalDateTime.parse(dateTime?.trim()?.take(19), EXIF_TIME) }.getOrNull() ?: return null
    val off = offset?.trim()?.takeIf { OFFSET.matches(it) }?.let { ZoneOffset.of(it) }
    return if (off != null) local.toInstant(off).toEpochMilli() else local.atZone(zone).toInstant().toEpochMilli()
}

/** 다른 프로그램(라이트룸 등)에서 쓸 수 있는 GPX 파일 내용을 만든다. */
fun toGpx(points: List<TrackPoint>, name: String): String = buildString {
    append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
    append("<gpx version=\"1.1\" creator=\"GudoCoach\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
    append("  <trk><name>").append(name.replace("&", "&amp;").replace("<", "&lt;")).append("</name><trkseg>\n")
    points.forEach { p ->
        append("    <trkpt lat=\"${p.lat}\" lon=\"${p.lon}\">")
        if (p.alt != null) append("<ele>${p.alt}</ele>")
        append("<time>${Instant.ofEpochMilli(p.time)}</time></trkpt>\n")
    }
    append("  </trkseg></trk>\n</gpx>\n")
}
