package com.gudocoach.app

import kotlin.math.abs

/** 구도가 주인공을 놓고 싶은 자리. 값이 null인 축은 따지지 않는다. (0~1, 화면 왼쪽 위가 0,0) */
data class Anchor(val x: Float?, val y: Float?)

enum class Cat(val label: String) { PLACE("배치"), SPACE("여백"), DEPTH("깊이"), VIEW("시점"), LIGHT("빛") }

data class Comp(
    val id: String,
    val name: String,
    val cat: Cat,
    /** 가로 90, 세로 120 좌표로 그린 안내선 */
    val path: String,
    val how: String,
    val out: String,
    val anchors: List<Anchor> = emptyList(),
    /** 좌우를 뒤집어도 되는 구도 */
    val mirror: Boolean = false,
    /** 미리보기에서 지금 화면을 잘라낼 크기 (1 = 화면 전체) */
    val crop: Float = 0.7f,
    val minSize: Float? = null,
    val maxSize: Float? = null,
    val skipLevel: Boolean = false,
) {
    /** 지금 자리에서 자동으로 안내할 수 있는 구도인지 */
    val live get() = anchors.isNotEmpty()
}

private fun a(x: Float?, y: Float?) = Anchor(x, y)
private const val T = 1f / 3f

val COMPS: List<Comp> = listOf(
    Comp("third", "삼분할", Cat.PLACE, "M30 0V120M60 0V120M0 40H90M0 80H90", "주인공을 선이 만나는 점에 놓아요.", "안정적이면서 심심하지 않은 사진이 나와요.",
        listOf(a(T, T), a(2 * T, T), a(T, 2 * T), a(2 * T, 2 * T))),
    Comp("center", "중앙", Cat.PLACE, "M45 24V96M20 60H70M20 24H70V96H20Z", "주인공을 정가운데에 두고 주변을 비워요.", "시선이 한곳에 모이는 단단한 사진이 나와요.",
        listOf(a(.5f, .5f))),
    Comp("sym", "좌우 대칭", Cat.PLACE, "M45 0V120M12 20V100M78 20V100", "가운데 선을 기준으로 양쪽을 똑같이 맞춰요.", "정돈되고 고요한 사진이 나와요.",
        listOf(a(.5f, null)), crop = .85f),
    Comp("gold", "황금나선", Cat.PLACE, "M0 120C0 50 30 4 56 4C78 4 88 22 88 40C88 56 76 64 64 64C54 64 47 56 47 48C47 41 52 37 57 37", "나선이 말려 들어가는 곳에 주인공을 놓아요.", "눈이 자연스럽게 주인공으로 흘러가요.",
        listOf(a(.63f, .36f)), mirror = true),
    Comp("diag", "대각선", Cat.PLACE, "M0 120L90 0M0 60L45 0M45 120L90 60", "주인공이나 배경의 선을 비스듬히 놓아요.", "움직임과 긴장감이 느껴져요.",
        listOf(a(.67f, .33f), a(.33f, .67f)), skipLevel = true),
    Comp("tri", "삼각형", Cat.PLACE, "M45 28L12 100H78Z", "세 요소, 또는 몸의 윤곽이 삼각형이 되게 해요.", "안정감 있고 묵직한 사진이 나와요.",
        listOf(a(.5f, .34f))),
    Comp("scurve", "S곡선", Cat.PLACE, "M20 120C80 96 84 78 45 62C6 46 14 24 66 0", "굽은 길이나 강이 화면을 가로지르는 자리로 옮겨요.", "시선이 굽이굽이 안으로 들어가요."),
    Comp("vanish", "소실점", Cat.PLACE, "M45 48L0 120M45 48L90 120M45 48L0 10M45 48L90 10", "길이나 복도의 한가운데에 서서 선이 모이는 곳을 봐요.", "깊이감이 크고 빨려드는 사진이 나와요."),

    Comp("neg", "넓은 여백", Cat.SPACE, "M6 6H84V114H6ZM52 66H84V114H52Z", "주인공을 한쪽 아래로 보내고 나머지는 비워요.", "조용하고 감성적인 사진이 나와요.",
        listOf(a(.72f, .68f)), mirror = true, crop = .9f, maxSize = .45f),
    Comp("tiny", "작은 인물, 큰 배경", Cat.SPACE, "M4 4H86V116H4ZM38 52H52V72H38Z", "뒤로 물러나 배경을 크게 담아요.", "공간의 크기와 쓸쓸함이 살아나요.",
        listOf(a(.5f, .55f)), crop = 1f, maxSize = .25f),
    Comp("gaze", "시선 방향 여백", Cat.SPACE, "M27 34V62M36 48H78M70 40L78 48L70 56", "바라보는 쪽에 빈 공간을 남겨요.", "무엇을 보는지 상상하게 돼요.",
        listOf(a(.3f, .4f)), mirror = true),
    Comp("close", "화면 가득", Cat.SPACE, "M10 14H26M10 14V30M80 14H64M80 14V30M10 106H26M10 106V90M80 106H64M80 106V90", "한 걸음 더 다가가 배경을 없애요.", "표정과 질감이 강하게 다가와요.",
        listOf(a(.5f, .45f)), crop = .45f, minSize = .6f),
    Comp("part", "일부만 보여주기", Cat.SPACE, "M46 0V120M54 20H84M54 60H84M54 100H84", "주인공의 절반을 화면 밖으로 보내요.", "궁금증이 남는 세련된 사진이 나와요.",
        listOf(a(.9f, .42f)), mirror = true, crop = .5f),
    Comp("edge", "가장자리 배치", Cat.SPACE, "M22 0V120M4 40H22M4 70H22", "주인공을 화면 끝에 바짝 붙여요.", "의외성이 있는 스냅 느낌이 나요.",
        listOf(a(.15f, .45f)), mirror = true),

    Comp("frame", "프레임 속 프레임", Cat.DEPTH, "M12 14H78V106H12ZM28 32H62V92H28Z", "문, 창문, 나뭇가지 사이로 들여다봐요.", "몰래 엿보는 듯한 깊이가 생겨요."),
    Comp("bokeh", "앞을 흐리게", Cat.DEPTH, "M0 120C4 92 30 84 40 120M50 30a12 12 0 1 0 .1 0ZM36 90C36 62 64 62 64 90", "꽃이나 컵을 렌즈 바로 앞에 살짝 걸쳐요.", "부드럽고 공간감 있는 사진이 나와요."),
    Comp("layers", "앞·중간·먼 풍경", Cat.DEPTH, "M0 40L30 22L60 44L90 26M0 70C30 56 60 80 90 62M0 98C30 88 60 108 90 94", "가까운 풀이나 난간을 화면 아래에 넣어요.", "풍경에 층이 생겨 깊어 보여요."),
    Comp("stack", "겹쳐 쌓기", Cat.DEPTH, "M10 50H46V104H10ZM30 34H64V88H30ZM50 18H82V72H50Z", "사물이 서로 조금씩 겹치는 각도로 옮겨요.", "풍성하고 이야기가 많은 사진이 나와요."),
    Comp("shoulder", "어깨너머", Cat.DEPTH, "M0 120C0 78 12 60 40 72C52 80 54 100 54 120M66 34a11 11 0 1 0 .1 0ZM52 84C52 62 82 62 82 84", "한 사람의 어깨를 앞에 걸치고 상대를 찍어요.", "대화 속에 있는 듯한 사진이 나와요."),
    Comp("glass", "유리 너머", Cat.DEPTH, "M10 10H80V110H10ZM45 10V110M20 50L38 26M54 96L72 72", "창밖에서 안을, 또는 안에서 밖을 찍어요.", "빛과 풍경이 겹쳐 영화 같아져요."),

    Comp("top", "바로 위에서", Cat.VIEW, "M45 48a24 24 0 1 0 .1 0ZM45 60a12 12 0 1 0 .1 0ZM45 6V34M36 25L45 34L54 25", "폰을 테이블과 나란히 들고 내려다봐요.", "사물이 그림처럼 평평하게 정리돼요."),
    Comp("deg", "45도", Cat.VIEW, "M8 100H82M16 34L42 72M42 72V56M42 72H27M50 100a12 9 0 0 1 24 0", "앉은 눈높이에서 살짝 내려다봐요.", "음식이 가장 자연스럽고 맛있어 보여요."),
    Comp("low", "낮은 시점", Cat.VIEW, "M10 106H80M45 92V26M33 39L45 26L57 39", "폰을 무릎 높이로 내려 살짝 올려다봐요.", "다리가 길어 보이고 하늘이 넓어져요."),
    Comp("high", "높은 시점", Cat.VIEW, "M10 106H80M45 20V88M33 75L45 88L57 75", "팔을 뻗거나 계단 위에서 내려다봐요.", "바닥 무늬와 그림자가 배경이 돼요."),
    Comp("eye", "피사체 눈높이", Cat.VIEW, "M10 60C28 36 62 36 80 60C62 84 28 84 10 60ZM45 50a10 10 0 1 0 .1 0Z", "아이나 동물의 눈높이까지 몸을 낮춰요.", "가까운 친구처럼 느껴져요."),

    Comp("sil", "실루엣", Cat.LIGHT, "M0 92H90M50 40a10 10 0 1 0 .1 0ZM37 92V74C37 60 63 60 63 74V92M18 18a8 8 0 1 0 .1 0Z", "해를 등진 주인공에 두고 밝은 쪽에 초점을 맞춰요.", "윤곽만 남아 드라마틱해져요."),
    Comp("shadow", "그림자", Cat.LIGHT, "M28 24a8 8 0 1 0 .1 0ZM28 42V72M28 72L80 112M18 72H40", "늦은 오후에 길어진 그림자까지 함께 담아요.", "주인공이 둘인 듯한 사진이 나와요."),
    Comp("refl", "반사", Cat.LIGHT, "M0 60H90M45 52L24 22H66ZM45 68L24 98H66Z", "물웅덩이나 유리에 렌즈를 가까이 대요.", "위아래가 이어진 낯선 장면이 돼요."),
    Comp("pattern", "반복 무늬", Cat.LIGHT, "M12 20H32V44H12ZM36 20H56V44H36ZM60 20H80V44H60ZM12 50H32V74H12ZM60 50H80V74H60ZM12 80H32V104H12ZM36 80H56V104H36ZM60 80H80V104H60ZM46 53a9 9 0 1 0 .1 0Z", "같은 모양이 반복되는 벽을 찾고, 하나만 다르게 둬요.", "리듬감 있고 그래픽 같은 사진이 나와요."),
    Comp("blur", "움직임 흔들림", Cat.LIGHT, "M10 40H52M4 60H46M14 80H54M70 30a10 10 0 1 0 .1 0ZM70 52V92", "폰은 고정하고 지나가는 사람을 느린 셔터로 찍어요.", "시간이 흐르는 느낌이 담겨요."),
)

fun comp(id: String): Comp = COMPS.firstOrNull { it.id == id } ?: COMPS[0]

enum class Scene(val label: String, val suggest: List<String>) {
    PORTRAIT("인물", listOf("third", "gaze", "close", "neg", "part", "low")),
    LANDSCAPE("풍경", listOf("third", "tiny", "neg", "center", "layers", "scurve")),
    CAFE("카페", listOf("center", "edge", "close", "gold", "top", "deg")),
    DAILY("일상", listOf("third", "sym", "tiny", "diag", "shadow", "refl")),
}

/** 카메라가 찾은 주인공. 좌표와 크기는 화면에 대한 비율(0~1). size는 화면 높이에 대한 주인공 높이. */
data class Subject(val cx: Float, val cy: Float, val size: Float, val isFace: Boolean = false)

data class Advice(
    val text: String,
    val ok: Boolean,
    /** 주인공을 놓을 자리 (없으면 표시하지 않음) */
    val target: Anchor? = null,
    /** 안내선을 좌우로 뒤집어 그려야 하는지 */
    val mirrored: Boolean = false,
)

const val POS_TOL = 0.07f
const val LEVEL_TOL = 2f

/** 주인공과 가장 가까운 자리를 고른다. 뒤집을 수 있는 구도는 좌우 반대편 자리도 후보다. */
fun nearestAnchor(c: Comp, s: Subject?): Pair<Anchor, Boolean> {
    val cands = c.anchors.map { it to false } +
        if (c.mirror) c.anchors.map { Anchor(it.x?.let { x -> 1f - x }, it.y) to true } else emptyList()
    if (s == null) return cands.first()
    return cands.minBy { (p, _) ->
        val dx = (p.x ?: s.cx) - s.cx
        val dy = (p.y ?: s.cy) - s.cy
        dx * dx + dy * dy
    }
}

/**
 * 지금 화면에서 한 가지만 안내한다. 순서: 수평 -> 주인공 찾기 -> 거리 -> 위치.
 * rollDeg: 수평에서 기운 각도(도). 알 수 없으면 null.
 */
fun advise(c: Comp, s: Subject?, rollDeg: Float?): Advice {
    if (!c.live) return Advice(c.how, ok = false)
    val (anchor, mirrored) = nearestAnchor(c, s)
    if (rollDeg != null && !c.skipLevel && abs(rollDeg) > LEVEL_TOL && abs(rollDeg) < 20f)
        return Advice("수평이 ${abs(rollDeg).toInt()}도 기울었어요", false, anchor, mirrored)
    if (s == null) return Advice("주인공을 화면에 담아주세요", false, anchor, mirrored)
    if (c.minSize != null && s.size < c.minSize)
        return Advice("한 걸음 더 다가가세요", false, anchor, mirrored)
    if (c.maxSize != null && s.size > c.maxSize)
        return Advice("뒤로 물러나거나 줌을 줄여요", false, anchor, mirrored)
    val dx = (anchor.x ?: s.cx) - s.cx
    val dy = (anchor.y ?: s.cy) - s.cy
    if (abs(dx) < POS_TOL && abs(dy) < POS_TOL) return Advice("좋아요, 지금 찍어보세요", true, anchor, mirrored)
    // 주인공이 화면에서 오른쪽으로 가야 하면 폰은 왼쪽으로, 아래로 가야 하면 폰은 위로 움직인다.
    val text = if (abs(dx) >= abs(dy)) {
        "폰을 ${if (abs(dx) > .2f) "많이" else "조금"} ${if (dx > 0) "왼쪽" else "오른쪽"}으로"
    } else {
        "폰을 ${if (abs(dy) > .2f) "많이" else "조금"} ${if (dy > 0) "위로" else "아래로"}"
    }
    return Advice(text, false, anchor, mirrored)
}

/** 잘라낼 영역. 값은 모두 원본에 대한 비율. */
data class Crop(val left: Float, val top: Float, val size: Float)

/** 지금 화면을 잘라 "이 구도로 찍으면 이런 느낌"을 만든다. 주인공이 구도의 자리에 오도록 자른다. */
fun cropFor(c: Comp, s: Subject?): Crop {
    val size = c.crop.coerceIn(.2f, 1f)
    if (!c.live || s == null) return Crop((1f - size) / 2f, (1f - size) / 2f, size)
    val (p, _) = nearestAnchor(c, s)
    val left = (s.cx - (p.x ?: .5f) * size).coerceIn(0f, 1f - size)
    val top = (s.cy - (p.y ?: .5f) * size).coerceIn(0f, 1f - size)
    return Crop(left, top, size)
}
