package com.gudocoach.app

data class Mood(
    val name: String,
    val sat: Float = 1f,
    val contrast: Float = 1f,
    val bright: Float = 1f,
    /** 양수면 따뜻하게(빨강 올리고 파랑 내림), 음수면 차갑게 */
    val warm: Float = 0f,
    /** 검정을 살짝 띄워 필름처럼 */
    val fade: Float = 0f,
    val tint: Int = 0xFFFFFF,
    val tintAlpha: Float = 0f,
)

val MOODS = listOf(
    Mood("원본"),
    Mood("필름 낮", sat = .92f, contrast = .94f, warm = .06f, fade = .06f, tint = 0xFFE9B8, tintAlpha = .08f),
    Mood("늦은 오후", sat = 1.15f, contrast = 1.02f, warm = .14f, tint = 0xFF9A4D, tintAlpha = .10f),
    Mood("맑은 청량", sat = 1.1f, contrast = .96f, bright = 1.06f, warm = -.08f, tint = 0xA8E4FF, tintAlpha = .08f),
    Mood("빛바랜 필름", sat = .65f, contrast = .85f, warm = .04f, fade = .12f, tint = 0xE7D3CF, tintAlpha = .10f),
    Mood("비 온 거리", sat = .7f, contrast = 1.08f, bright = .94f, warm = -.10f, tint = 0x38618C, tintAlpha = .12f),
    Mood("차분한 흑백", sat = 0f, contrast = 1.12f, fade = .03f),
)

val IDENTITY = floatArrayOf(
    1f, 0f, 0f, 0f, 0f,
    0f, 1f, 0f, 0f, 0f,
    0f, 0f, 1f, 0f, 0f,
    0f, 0f, 0f, 1f, 0f,
)

/**
 * 색감을 4x5 색상 행렬 하나로 만든다. 촬영 화면과 저장되는 사진에 같은 행렬을 써서 보이는 대로 저장된다.
 * strength: 0이면 원본, 1이면 색감 전체.
 */
fun moodMatrix(m: Mood, strength: Float): FloatArray {
    val lr = .2126f; val lg = .7152f; val lb = .0722f
    val s = m.sat
    // 채도
    val rows = arrayOf(
        floatArrayOf(lr + (1 - lr) * s, lg * (1 - s), lb * (1 - s)),
        floatArrayOf(lr * (1 - s), lg + (1 - lg) * s, lb * (1 - s)),
        floatArrayOf(lr * (1 - s), lg * (1 - s), lb + (1 - lb) * s),
    )
    val warmth = floatArrayOf(1f + m.warm, 1f, 1f - m.warm)
    val tint = floatArrayOf(((m.tint shr 16) and 255).toFloat(), ((m.tint shr 8) and 255).toFloat(), (m.tint and 255).toFloat())
    val out = IDENTITY.copyOf()
    for (i in 0..2) {
        // 채널마다: 대비 -> 밝기와 따뜻함 -> 검정 띄우기 -> 색 입히기 순서로 곱과 더하기를 합친다.
        var scale = m.contrast
        var offset = 128f * (1f - m.contrast)
        val gain = m.bright * warmth[i]
        scale *= gain; offset *= gain
        scale *= (1f - m.fade); offset = offset * (1f - m.fade) + 255f * m.fade * .5f
        scale *= (1f - m.tintAlpha); offset = offset * (1f - m.tintAlpha) + tint[i] * m.tintAlpha
        for (j in 0..2) out[i * 5 + j] = rows[i][j] * scale
        out[i * 5 + 4] = offset
    }
    val k = strength.coerceIn(0f, 1f)
    return FloatArray(20) { IDENTITY[it] + (out[it] - IDENTITY[it]) * k }
}
