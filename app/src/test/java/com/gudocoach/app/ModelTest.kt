package com.gudocoach.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelTest {
    @Test fun thirtyCompositionsWithUniqueIds() {
        assertEquals(30, COMPS.size)
        assertEquals(30, COMPS.map { it.id }.toSet().size)
        Scene.entries.forEach { sc -> sc.suggest.forEach { id -> assertEquals(id, comp(id).id) } }
    }

    @Test fun subjectOnThirdPointIsOk() {
        val adv = advise(comp("third"), Subject(1f / 3f, 1f / 3f, .3f), 0f)
        assertTrue(adv.ok)
    }

    @Test fun subjectLeftOfTargetMeansPanLeft() {
        // 주인공이 왼쪽 끝에 있다. 삼분할 점(1/3)으로 보내려면 주인공이 오른쪽으로 가야 하므로 폰은 왼쪽으로.
        val adv = advise(comp("third"), Subject(.05f, 1f / 3f, .3f), 0f)
        assertFalse(adv.ok)
        assertTrue(adv.text, adv.text.contains("왼쪽"))
    }

    @Test fun subjectAboveTargetMeansTiltUp() {
        val adv = advise(comp("center"), Subject(.5f, .1f, .3f), 0f)
        assertTrue(adv.text, adv.text.contains("위로"))
    }

    @Test fun tiltedPhoneGetsLevelAdviceFirstExceptDiagonal() {
        val s = Subject(1f / 3f, 1f / 3f, .3f)
        assertTrue(advise(comp("third"), s, 6f).text.contains("수평"))
        assertFalse(advise(comp("diag"), Subject(.67f, .33f, .3f), 6f).text.contains("수평"))
    }

    @Test fun closeNeedsBigSubjectAndTinyNeedsSmall() {
        assertTrue(advise(comp("close"), Subject(.5f, .45f, .2f), 0f).text.contains("다가가"))
        assertTrue(advise(comp("tiny"), Subject(.5f, .55f, .6f), 0f).text.contains("물러나"))
    }

    @Test fun mirrorPicksTheNearSide() {
        val (p, mirrored) = nearestAnchor(comp("edge"), Subject(.8f, .45f, .3f))
        assertTrue(mirrored)
        assertEquals(.85f, p.x!!, .001f)
    }

    @Test fun noSubjectAsksForOne() {
        assertTrue(advise(comp("third"), null, 0f).text.contains("주인공"))
        assertEquals(comp("frame").how, advise(comp("frame"), null, 0f).text)
    }

    @Test fun cropStaysInsideFrameAndPutsSubjectOnAnchor() {
        COMPS.forEach { c ->
            listOf(Subject(.1f, .1f, .3f), Subject(.9f, .9f, .3f), Subject(.5f, .5f, .3f), null).forEach { s ->
                val r = cropFor(c, s)
                assertTrue(r.left >= 0f && r.top >= 0f && r.left + r.size <= 1.0001f && r.top + r.size <= 1.0001f)
            }
        }
        val r = cropFor(comp("third"), Subject(.5f, .5f, .3f))
        assertEquals(1f / 3f, (.5f - r.left) / r.size, .34f)
    }

    @Test fun moodMatrixIdentityAtZeroAndForOriginal() {
        assertTrue(moodMatrix(MOODS[2], 0f).contentEquals(IDENTITY))
        val o = moodMatrix(MOODS[0], 1f)
        for (i in 0 until 20) assertEquals(IDENTITY[i], o[i], .0001f)
    }

    @Test fun monochromeMakesChannelsEqual() {
        val m = moodMatrix(MOODS[6], 1f)
        fun ch(row: Int, r: Float, g: Float, b: Float) = m[row * 5] * r + m[row * 5 + 1] * g + m[row * 5 + 2] * b + m[row * 5 + 4]
        assertEquals(ch(0, 200f, 40f, 90f), ch(1, 200f, 40f, 90f), .01f)
        assertEquals(ch(1, 200f, 40f, 90f), ch(2, 200f, 40f, 90f), .01f)
    }
}
