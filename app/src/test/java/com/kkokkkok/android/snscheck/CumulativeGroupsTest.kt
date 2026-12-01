package com.kkokkkok.android.snscheck

import com.kkokkkok.android.analysis.ClueRisk
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Synthetic cumulative responses in the current API shape only. */
class CumulativeGroupsTest {
    private val posts = listOf("a", "b", "c", "d", "e", "f").map { SnsPostPreview(it, title = "합성 $it", locationStatus = "available") }

    private fun cue(asset: String, title: String, specificity: Double) =
        """{"assetId":"$asset","inspectionId":"i-$asset","cueId":"c","title":"$title","specificity":$specificity}"""

    private fun group(id: String, band: String, assets: List<String>, vararg cues: String) = """{"groupId":"$id","name":"$id",
        "assetIds":[${assets.joinToString(",") { "\"$it\"" }}],"photoCount":${assets.size},"independentPhotoCount":${assets.size},
        "visitDays":2,"locationGroupRadiusMeters":100,"placeDistanceBand":"$band","specificity":1.0,"repeatContribution":0.5,
        "evidence":[${cues.joinToString(",")}]}"""

    private val response = JSONObject("""{"score":78,"riskLevel":"high","scoreStatus":"calculated","algorithmVersion":"v1",
        "groups":[
          ${group("far", "within_1km", listOf("e", "f"), cue("e", "하천 산책로", 0.2))},
          ${group("near", "within_500m", listOf("a", "b", "c"), cue("a", "동 번호 101", 1.0), cue("b", "동 번호 101", 1.0),
              cue("a", "아파트 외벽", 0.6), cue("c", "단지 입구", 0.6))},
          ${group("edge", "within_500m", listOf("d"), cue("d", "편의점 간판", 0.6))}],
        "excluded":[]}""")

    @Test fun groupRiskAndCuesComeFromTheEvidence() {
        val groups = parseCumulativeResult(response, posts).groups.associateBy { it.id }
        assertEquals(ClueRisk.HIGH, groups.getValue("near").risk)
        assertEquals(ClueRisk.CAUTION, groups.getValue("edge").risk)
        assertEquals(ClueRisk.LOW, groups.getValue("far").risk)
        assertEquals(listOf(GroupCue("동 번호 101", 2), GroupCue("아파트 외벽", 1), GroupCue("단지 입구", 1)), groups.getValue("near").cueTitles)
        assertEquals(setOf("a", "b", "c"), groups.getValue("near").cueAssetIds)
    }

    @Test fun groupWithoutEvidenceHasNoRisk() {
        val bare = JSONObject(response.toString().replace(Regex("\"evidence\":\\[[^\\]]*\\]"), "\"evidence\":[]"))
        assertNull(parseCumulativeResult(bare, posts).groups.first().risk)
    }

    @Test fun groupsAreNumberedNearestBandFirstThenLarger() {
        val views = groupViews(parseCumulativeResult(response, posts))
        assertEquals(listOf("near", "edge", "far"), views.map { it.group.id })
        assertEquals(listOf("G1", "G2", "G3"), views.map { it.label })
        assertEquals("동 번호 101 · 아파트 외벽", views[0].title)
        assertEquals(listOf("동 번호 101"), sharedCues(views[0].group))
        assertEquals(listOf("편의점 간판"), sharedCues(views[1].group))
        assertEquals("500m 이내", bandLabel("within_500m"))
        assertNull(bandLabel("unknown"))
    }

    @Test fun countsCuePhotosInGroupsWhereTwoOrMorePhotosShowCues() {
        // "near" has three cue photos; "edge" one; "far" has two photos but only "e" shows a cue.
        assertEquals(3, repeatedPostCount(parseCumulativeResult(response, posts)))
    }

    @Test fun asksOnlyAboutGroupsWithCuesInTwoOrMorePhotos() {
        // "near" has three cue photos; "edge" has one photo and "far" only one cue photo.
        assertEquals(listOf("near"), groupsToConfirm(parseCumulativeResult(response, posts)).map { it.group.id })
    }
}
