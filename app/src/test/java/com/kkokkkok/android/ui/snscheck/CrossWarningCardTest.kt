package com.kkokkkok.android.ui.snscheck

import com.kkokkkok.android.snscheck.CrossCombination
import com.kkokkkok.android.snscheck.CrossWarning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CrossWarningCardTest {
    private val subway = CrossCombination(
        label = "", assetIds = listOf("a", "b"), name = "지하철역(환승역) 모습 + 보이는 것 모습 조합",
        detail = listOf("두 노선 환승역 출구와 고유 문양을 단 매장이 100m 안에 함께 있는 곳은 한 곳으로 좁혀짐.",
            "지도에서 세어 보니 서울 안에서 '지하철역(환승역)'에 해당하는 곳은 최대 320곳이에요. (사진에 지역 단서가 없어 범위를 가정했어요)"),
    )

    @Test
    fun splitsTheCombinationNameIntoTokensWithoutTheTrailingWord() {
        assertEquals(listOf("지하철역(환승역) 모습", "+ 보이는 것 모습"), combinationTokens(subway))
        assertEquals(listOf("'HEIGHTS-STORE.COM' 글자", "+ 학교 모습"),
            combinationTokens(CrossCombination(label = "'HEIGHTS-STORE.COM' 글자 + 학교 모습 조합\n왜 좁혀지는지", assetIds = emptyList())))
    }

    @Test
    fun takesOneMapLinePreferringThePlacesItem() {
        val places = CrossCombination(label = "", assetIds = listOf("a"), kind = "places", name = "사진에 보이는 장소 전부",
            detail = listOf("지도에서 세어 보니 서울 마포구 합정동 안에서 초·중학교, 의류 매장 모두가 200m 안에 함께 있는 곳은 최대 2곳이에요."))
        assertEquals(places.detail[0], crossMapLine(CrossWarning("g", "몇 곳", "지점 하나", listOf(subway, places))))
        // Without a "places" item, the combination's own map sentence is used, without the bracketed note at the end.
        assertEquals("지도에서 세어 보니 서울 안에서 '지하철역(환승역)'에 해당하는 곳은 최대 320곳이에요.",
            crossMapLine(CrossWarning("g", "몇 곳", "지점 하나", listOf(subway))))
        assertNull(crossMapLine(CrossWarning("g", "몇 곳", "지점 하나", listOf(subway.copy(detail = subway.detail.take(1))))))
    }

    @Test
    fun keepsBracketsInTheMiddleAndJoinsLettersInsideWords() {
        assertEquals("'지하철역(환승역)'에 해당하는 곳", stripTrailingNote("'지하철역(환승역)'에 해당하는 곳"))
        assertEquals("모⁠습 조⁠합", keepAll("모습 조합"))
    }
}
