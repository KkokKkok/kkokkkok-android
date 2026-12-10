package com.kkokkkok.android.snscheck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoreReasonsTest {
    @Test
    fun splitsTheCombinationSentenceIntoPlacesWordsAndTheSummary() {
        val parsed = parseScoreReasons(listOf(
            "'ROOT HAUS'의 'ROOT HAUS' 글자(으)로 장소를 특정할 수 있고, '메티스트수학'의 '메티스트' 글자 + 'PIZZA WAY' 글자 조합(으)로 " +
                "장소를 특정할 수 있고, 'THE BEAN MARKET'의 'THE BEAN MARKET' 글자(으)로 후보가 몇 곳으로 줄어요. " +
                "모두 등록한 장소 500m 안이라 함께 보면 생활권이 좁혀질 수 있어요.",
            "사진을 함께 읽는 분석이 진행 중이에요. 1~2분 뒤 다시 실행하면 결과가 더해져요.",
        ))

        assertEquals(listOf("ROOT HAUS", "메티스트수학", "THE BEAN MARKET"), parsed.clues.map { it.place })
        assertEquals(listOf(ClueWord("메티스트", "글자"), ClueWord("PIZZA WAY", "글자")), parsed.clues[1].words)
        assertEquals(listOf(true, true, false), parsed.clues.map { it.identifies })
        assertEquals(ScoreReasonSummary("모두 등록한 장소 500m 안이에요", "함께 보면 생활권이 좁혀질 수 있어요."), parsed.summary)
        assertEquals(1, parsed.notes.size)
        assertTrue(parsed.notes[0].pending)
        assertEquals("사진을 함께 읽는 분석이 진행 중이에요. 1~2분 뒤 다시 실행하면 결과가 더해져요.", parsed.notes[0].text)
    }

    @Test
    fun keepsSentencesItCannotReadAsNotes() {
        val repeat = "'G1' 사진 3장이 4일에 걸쳐 같은 장소로 반복돼요. 간판 단서(편의점)(으)로 장소를 특정할 수 있어, 자주 가는 곳으로 보일 수 있어요."
        val parsed = parseScoreReasons(listOf(repeat, "위치 단서가 없는 사진 2장은 계산에서 뺐어요."))

        assertTrue(parsed.clues.isEmpty())
        assertNull(parsed.summary)
        assertEquals(listOf(repeat, "위치 단서가 없는 사진 2장은 계산에서 뺐어요."), parsed.notes.map { it.text })
        assertFalse(parsed.notes.any { it.pending })
    }

    @Test
    fun readsASinglePlaceAndCluesThatAreNotText() {
        val parsed = parseScoreReasons(listOf("'우리 동네'의 간판 단서(편의점)(으)로 장소를 확인할 수 있어요."))

        assertEquals(1, parsed.clues.size)
        assertTrue(parsed.clues[0].identifies)
        assertEquals(listOf(ClueWord("간판 단서(편의점)")), parsed.clues[0].words)
    }

    @Test
    fun aPeriodInsideASignNameDoesNotSplitTheSentence() {
        val parsed = parseScoreReasons(listOf("'CAFE. CO'의 'CAFE. CO' 글자(으)로 장소를 특정할 수 있어요."))

        assertEquals(listOf("CAFE. CO"), parsed.clues.map { it.place })
        assertEquals(listOf(ClueWord("CAFE. CO", "글자")), parsed.clues[0].words)
    }

    @Test
    fun readsCuesNamedInKoreanByTheScoreService() {
        val parsed = parseScoreReasons(listOf(
            "'조명 켜진 돔 건물'의 조명 켜진 돔 건물(으)로 장소를 특정할 수 있고, '독특한 구조물이 보이는 곳'의 독특한 구조물 단서(으)로 후보가 몇 곳으로 줄어요.",
        ))
        assertEquals(listOf("조명 켜진 돔 건물", "독특한 구조물이 보이는 곳"), parsed.clues.map { it.place })
        assertEquals(listOf(listOf(ClueWord("조명 켜진 돔 건물")), listOf(ClueWord("독특한 구조물 단서"))), parsed.clues.map { it.words })
    }
}
