package com.kkokkkok.android.ui.snscheck

import com.kkokkkok.android.snscheck.ClueWord
import com.kkokkkok.android.snscheck.ScoreClue
import org.junit.Assert.assertEquals
import org.junit.Test

class ScoreReasonsLineTest {
    @Test
    fun writesTextCluesWithOneSuffixAndCombinationsWithPlus() {
        assertEquals("'ROOT HAUS' 글자", wordsLine(ScoreClue("ROOT HAUS", listOf(ClueWord("ROOT HAUS", "글자")), true)))
        assertEquals("'메티스트' + 'PIZZA WAY' 글자 조합",
            wordsLine(ScoreClue("메티스트수학", listOf(ClueWord("메티스트", "글자"), ClueWord("PIZZA WAY", "글자")), true)))
    }

    @Test
    fun writesACueThatIsNotTextAsTheServerNamedIt() {
        assertEquals("간판 단서(편의점) + 'CU' 글자 조합",
            wordsLine(ScoreClue("우리 동네", listOf(ClueWord("간판 단서(편의점)"), ClueWord("CU", "글자")), true)))
    }
}
