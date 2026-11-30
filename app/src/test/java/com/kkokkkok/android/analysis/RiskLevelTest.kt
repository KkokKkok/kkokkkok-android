package com.kkokkkok.android.analysis

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Synthetic analysis responses only. The analysis server sends a level and per-clue risks, never a score. */
class RiskLevelTest {
    private fun response(level: String, vararg risks: String) = JSONObject("""{"status":"completed",
        "riskSummary":{"score":null,"level":"$level"},
        "riskFactors":[${risks.mapIndexed { i, risk -> """{"id":"c$i","type":"text","modelRisk":"$risk"}""" }.joinToString(",")}]}""")

    @Test fun levelAndCountsComeFromTheResponse() {
        val result = parseAnalysisResult(response("high", "high", "high", "medium", "low", "low", "low"))
        assertNull(result.score)
        assertEquals(ClueRisk.HIGH, result.level)
        assertEquals(RiskCounts(high = 2, caution = 1, low = 3), result.riskCounts())
        assertEquals("높음 2 · 주의 1 · 낮음 3", result.riskCounts().summary())
        assertEquals(3, result.riskCounts().shown)
    }

    @Test fun pendingOrUnassessedLevelIsNotShownAsALevel() {
        assertNull(parseAnalysisResult(response("pending")).level)
        assertNull(parseAnalysisResult(response("not_assessed")).level)
        assertEquals("단서 없음", parseAnalysisResult(response("low")).riskCounts().summary())
    }

    @Test fun editChangeListsTheLevelsThatHadClues() {
        assertEquals("높음 2 → 0 · 주의 1 → 1", riskChange(RiskCounts(2, 1, 4), RiskCounts(0, 1, 5)))
        assertEquals("주의 1 → 0", riskChange(RiskCounts(0, 1, 0), RiskCounts(0, 0, 2)))
        assertEquals("높음·주의 단서 없음", riskChange(RiskCounts(0, 0, 3), RiskCounts(0, 0, 1)))
    }
}
