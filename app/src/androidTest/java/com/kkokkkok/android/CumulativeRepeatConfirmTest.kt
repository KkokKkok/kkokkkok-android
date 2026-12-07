package com.kkokkkok.android

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kkokkkok.android.analysis.ClueRisk
import com.kkokkkok.android.snscheck.*
import com.kkokkkok.android.ui.snscheck.SnsCumulativeFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Figma 3-4 with synthetic groups: "아니에요" unlinks that group's photos and the run starts again. */
@RunWith(AndroidJUnit4::class)
class CumulativeRepeatConfirmTest {
    @get:Rule val compose = createComposeRule()

    private val posts = listOf("a", "b", "c", "d").map { SnsPostPreview(it, title = "합성 $it", locationStatus = "available") }
    private fun group(id: String, cue: String, assets: List<String>) = CumulativeGroupSummary(id, id, assets.size, assets.size, 1,
        "within_500m", listOf(cue), assets, ClueRisk.HIGH, listOf(GroupCue(cue, assets.size)), assets.toSet())

    @Test fun rejectedGroupLeavesThePlaceBeforeTheResult() {
        val unlinked = mutableListOf<String>()
        val runs = mutableListOf<Set<String>>()
        val repository = object : SnsCumulativeRepository {
            override suspend fun getPlaceOptions() = listOf(SnsPlaceOption("place", "합성 장소", "반경 300m", "합성", SnsPlaceKind.HOME))
            override suspend fun getPostPreviews(placeId: String) = posts
            override suspend fun getLinkedAssetIds(placeId: String) = posts.map { it.id }.toSet()
            override suspend fun unlinkAssets(placeId: String, assetIds: Collection<String>) { unlinked += assetIds }
            override suspend fun getExposureResult(placeId: String, selectedPostIds: Set<String>,
                manualCaptures: Map<String, com.kkokkkok.android.snscheck.ManualCapture>): SnsExposureResult {
                runs += selectedPostIds
                val groups = listOf(group("g1", "합성 간판", listOf("a", "b")), group("g2", "합성 산책로", listOf("c", "d")))
                    .filter { it.assetIds.all(selectedPostIds::contains) }
                return SnsExposureResult(70, "높음", selectedPostIds.size, emptyList(), posts.filter { it.id in selectedPostIds },
                    false, "synthetic", "calculated", "합성 결과", groups)
            }
        }
        compose.setContent { SnsCumulativeFlow(SnsCumulativeViewModel(repository), onClose = {}, onAddPlace = {}, onMessage = {}) }
        compose.onNodeWithText("시작하기").performClick()
        compose.onNodeWithText("다음 · 게시물 올리기").performClick()
        compose.onNodeWithText("4개 누적 분석하기").performClick()
        compose.onNodeWithText("반복 단서 확인").assertIsDisplayed()
        compose.onNodeWithText("‘합성 장소’ 게시물에서 반복된 단서예요").assertIsDisplayed()
        compose.onNodeWithContentDescription("합성 산책로, 이 장소 단서 아니에요").performClick()
        compose.onNodeWithText("누적 위험 확인하기").performClick()
        compose.waitUntil(5_000) { runs.size == 2 }
        compose.onNodeWithText("누적 노출 결과").assertIsDisplayed()
        assertEquals(listOf("c", "d"), unlinked.sorted())
        assertEquals(setOf("a", "b"), runs.last())
        compose.onNodeWithText("합성 간판").assertIsDisplayed()
    }

    @Test fun allConfirmedGoesStraightToTheResult() {
        var runCount = 0
        val repository = object : SnsCumulativeRepository {
            override suspend fun getPlaceOptions() = listOf(SnsPlaceOption("place", "합성 장소", "반경 300m", "합성", SnsPlaceKind.HOME))
            override suspend fun getPostPreviews(placeId: String) = posts
            override suspend fun getLinkedAssetIds(placeId: String) = posts.map { it.id }.toSet()
            override suspend fun unlinkAssets(placeId: String, assetIds: Collection<String>) = error("nothing to unlink")
            override suspend fun getExposureResult(placeId: String, selectedPostIds: Set<String>,
                manualCaptures: Map<String, com.kkokkkok.android.snscheck.ManualCapture>): SnsExposureResult {
                runCount++
                return SnsExposureResult(70, "높음", 4, emptyList(), posts, false, "synthetic", "calculated", "합성 결과",
                    listOf(group("g1", "합성 간판", listOf("a", "b"))))
            }
        }
        compose.setContent { SnsCumulativeFlow(SnsCumulativeViewModel(repository), onClose = {}, onAddPlace = {}, onMessage = {}) }
        compose.onNodeWithText("시작하기").performClick()
        compose.onNodeWithText("다음 · 게시물 올리기").performClick()
        compose.onNodeWithText("4개 누적 분석하기").performClick()
        compose.onNodeWithText("누적 위험 확인하기").performClick()
        compose.onNodeWithText("누적 노출 결과").assertIsDisplayed()
        assertEquals(1, runCount)
    }
}
