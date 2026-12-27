package com.gudocoach.app

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 필름 한 컷의 기록. 위치를 모르면 lat, lon이 null. */
data class Frame(val no: Int, val time: Long, val lat: Double? = null, val lon: Double? = null, val alt: Double? = null, val note: String = "")

/** 필름 한 롤. id는 만든 시각. */
data class Roll(val id: Long, val name: String, val film: String, val finished: Boolean = false, val frames: List<Frame> = emptyList()) {
    val nextNo get() = (frames.maxOfOrNull { it.no } ?: 0) + 1
}

/** 파일 한 줄에 한 항목씩 탭으로 구분해 적으므로, 글자 속의 탭과 줄바꿈은 빈칸으로 바꾼다. */
fun cleanField(s: String) = s.replace(Regex("[\\t\\r\\n]+"), " ").trim()

fun Roll.serialize(): String = buildString {
    append("ROLL\t${cleanField(name)}\t${cleanField(film)}\t$finished\n")
    frames.forEach { f -> append("${f.no}\t${f.time}\t${f.lat ?: ""}\t${f.lon ?: ""}\t${f.alt ?: ""}\t${cleanField(f.note)}\n") }
}

fun parseRoll(id: Long, text: String): Roll? {
    val lines = text.lines().filter { it.isNotBlank() }
    val head = lines.firstOrNull()?.split("\t")?.takeIf { it.firstOrNull() == "ROLL" } ?: return null
    val frames = lines.drop(1).mapNotNull { line ->
        val p = line.split("\t")
        val no = p.getOrNull(0)?.toIntOrNull()
        val time = p.getOrNull(1)?.toLongOrNull()
        if (no == null || time == null) null
        else Frame(no, time, p.getOrNull(2)?.toDoubleOrNull(), p.getOrNull(3)?.toDoubleOrNull(), p.getOrNull(4)?.toDoubleOrNull(), p.getOrNull(5) ?: "")
    }.sortedBy { it.no }
    return Roll(id, head.getOrNull(1) ?: "", head.getOrNull(2) ?: "", head.getOrNull(3) == "true", frames)
}

/** 파일 이름 속 숫자를 숫자로 비교한다. scan_2.jpg가 scan_10.jpg보다 앞에 온다. */
val NATURAL_ORDER: Comparator<String> = Comparator { a, b ->
    val pa = Regex("\\d+|\\D+").findAll(a.lowercase()).map { it.value }.toList()
    val pb = Regex("\\d+|\\D+").findAll(b.lowercase()).map { it.value }.toList()
    for (i in 0 until minOf(pa.size, pb.size)) {
        val x = pa[i]
        val y = pb[i]
        val c = if (x[0].isDigit() && y[0].isDigit()) {
            val nx = x.trimStart('0')
            val ny = y.trimStart('0')
            if (nx.length != ny.length) nx.length.compareTo(ny.length) else nx.compareTo(ny)
        } else x.compareTo(y)
        if (c != 0) return@Comparator c
    }
    pa.size.compareTo(pb.size)
}

/**
 * 순서대로 놓인 스캔 파일 scanCount장에 컷 기록을 차례로 짝짓는다.
 * firstNo: 첫 스캔이 몇 번째 컷인지. reversed: 스캔이 마지막 컷부터 거꾸로 저장된 경우.
 * 짝이 없는 스캔은 null.
 */
fun assignFrames(scanCount: Int, frames: List<Frame>, firstNo: Int = 1, reversed: Boolean = false): List<Frame?> {
    val byNo = frames.associateBy { it.no }
    return List(scanCount) { i ->
        val position = if (reversed) scanCount - 1 - i else i
        byNo[firstNo + position]
    }
}

private val EXIF_OUT = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")

/** 사진에 적을 촬영 시각 글자와 시간대 글자(+09:00 꼴)를 만든다. */
fun exifTimeStrings(time: Long, zone: ZoneId): Pair<String, String> {
    val z = Instant.ofEpochMilli(time).atZone(zone)
    val total = z.offset.totalSeconds
    val sign = if (total < 0) "-" else "+"
    val abs = kotlin.math.abs(total)
    return EXIF_OUT.format(z) to "%s%02d:%02d".format(sign, abs / 3600, abs % 3600 / 60)
}
