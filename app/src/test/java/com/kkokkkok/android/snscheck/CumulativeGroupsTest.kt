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

    /** The response with a card wording (`display`) put on the first "near" evidence row: photo a's "동 번호 101". */
    private fun worded(display: JSONObject) = JSONObject(response.toString()).apply {
        val groups = getJSONArray("groups")
        val near = (0 until groups.length()).map(groups::getJSONObject).first { it.getString("groupId") == "near" }
        near.getJSONArray("evidence").getJSONObject(0).put("display", display)
    }

    @Test fun cuesAreShownByTheCardWordingAndStillCountedByTitle() {
        // "동 번호 101" is read in photos a and b; only a's inspection worded it. "아파트 외벽" has no wording.
        val wording = "아파트 외벽 동 번호 \"101\""
        val views = groupViews(parseCumulativeResult(worded(JSONObject().put("title", wording).put("reason", "동 번호 판독")), posts))
        val near = views.first { it.group.id == "near" }
        assertEquals(listOf(GroupCue(wording, 2), GroupCue("아파트 외벽", 1), GroupCue("단지 입구", 1)), near.group.cueTitles)
        assertEquals("$wording · 아파트 외벽", near.title)
        assertEquals(listOf(wording), sharedCues(near.group))
        assertEquals(listOf(wording, "아파트 외벽", "단지 입구"), near.group.evidence)
        // A wording without a title falls back to the title.
        for (empty in listOf(JSONObject().put("title", JSONObject.NULL), JSONObject().put("title", " "), JSONObject()))
            assertEquals(GroupCue("동 번호 101", 2), parseCumulativeResult(worded(empty), posts).groups.first { it.id == "near" }.cueTitles.first())
    }

    @Test fun priorityPhotoIsNamedByItsCardWordingWhenTheRunHasOne() {
        val wordedPick = JSONObject(pick("a", 32, 31.6)).put("topCueDisplay", JSONObject().put("title", "아파트 외벽 동 번호 \"101\"")).toString()
        val result = parseCumulativeResult(extended(fields = priority(78, 31, wordedPick, pick("b", 15, 15.4))), posts)
        assertEquals(listOf("아파트 외벽 동 번호 \"101\"", "동 번호 101"), result.priority!!.photos.map { it.topCueTitle })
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

    /** The response with one group's fields and top-level fields added, as the server adds them. */
    private fun extended(groupId: String = "near", groupFields: String = "", fields: String = "") = JSONObject(response.toString()).apply {
        val groups = getJSONArray("groups")
        for (index in 0 until groups.length()) groups.getJSONObject(index).takeIf { it.getString("groupId") == groupId }?.let { group ->
            JSONObject("{$groupFields}").let { extra -> extra.keys().forEach { group.put(it, extra.get(it)) } }
        }
        JSONObject("{$fields}").let { extra -> extra.keys().forEach { put(it, extra.get(it)) } }
    }

    @Test fun groupLevelComesFromTheRunWhenGiven() {
        // "near" would be HIGH from its cues; the run's own level wins, and "not_assessed" is no level.
        assertEquals(ClueRisk.CAUTION, parseCumulativeResult(extended(groupFields = """"riskLevel":"caution""""), posts)
            .groups.first { it.id == "near" }.risk)
        assertNull(parseCumulativeResult(extended(groupFields = """"riskLevel":"not_assessed""""), posts).groups.first { it.id == "near" }.risk)
    }

    @Test fun groupMapGivesDistanceAndZone() {
        val result = parseCumulativeResult(extended(groupFields = """"map":{"center":{"latitude":37.5,"longitude":127.0},"distanceMeters":84,
            "photos":[{"assetId":"a","latitude":37.5001,"longitude":127.0001},{"assetId":"b","latitude":null,"longitude":127.0}]}"""), posts)
        val near = result.groups.first { it.id == "near" }
        val place = SnsPlaceOption("p", "합성 집", "", "", SnsPlaceKind.HOME, radiusMeters = 300)
        assertEquals(84, near.map?.distanceMeters)
        assertEquals(1, near.map?.photos?.size)
        assertEquals(RadiusZone.INSIDE, groupZone(near, place))
        assertEquals("집에서 약 80m", distanceFromPlace(near, place))
        // Without a position the band is all there is.
        val far = result.groups.first { it.id == "far" }
        assertNull(far.map)
        assertNull(groupZone(far, place))
        assertEquals("집에서 1km 이내", distanceFromPlace(far, place))
    }

    @Test fun zoneComparesTheGroupCircleWithTheProtectionRadius() {
        assertEquals(RadiusZone.INSIDE, radiusZone(200, 100, 300))
        assertEquals(RadiusZone.EDGE, radiusZone(270, 100, 300))
        assertEquals(RadiusZone.EDGE, radiusZone(399, 100, 300))
        assertEquals(RadiusZone.OUTSIDE, radiusZone(400, 100, 300))
        assertEquals("10m 이내", approximateDistance(4))
        assertEquals("약 270m", approximateDistance(268))
        assertEquals("약 1.2km", approximateDistance(1_240))
    }

    private fun priority(before: Int, after: Int, vararg photos: String) =
        """"protectionPriority":{"scoreBefore":$before,"scoreAfter":$after,"photos":[${photos.joinToString(",")}]}"""

    private fun pick(asset: String, reduction: Int, exact: Double) = """{"assetId":"$asset","inspectionId":"i-$asset","groupId":"near",
        "scoreReduction":$reduction,"scoreReductionExact":$exact,"topCueTitle":"동 번호 101","cueCount":2,"riskLevel":"high"}"""

    @Test fun priorityPhotosKeepTheirOrderAndParts() {
        val result = parseCumulativeResult(extended(fields = priority(78, 31, pick("a", 32, 31.6), pick("b", 15, 15.4))), posts)
        val priority = result.priority!!
        assertEquals(listOf("a", "b"), priority.photos.map { it.assetId })
        assertEquals(ClueRisk.HIGH, priority.photos[0].risk)
        assertEquals("이 2장만 고쳐도 위험 점수가 78 → 31로 내려가요", prioritySummary(priority))
        assertEquals("수정 시 -32점", reductionLabel(priority.photos[0]))
    }

    @Test fun priorityNearAHundredDoesNotClaimAWholePoint() {
        val priority = parseCumulativeResult(extended(fields = priority(100, 100, pick("a", 0, 0.31))), posts).priority!!
        assertEquals("수정 시 -1점 미만", reductionLabel(priority.photos[0]))
        assertEquals("이 1장부터 고치는 게 가장 효과가 커요. 다만 드러난 장소가 많아 점수는 1점 미만으로 내려가요", prioritySummary(priority))
    }

    @Test fun noPriorityWithoutPhotosOrWhenAChosenPhotoIsGone() {
        assertNull(parseCumulativeResult(response, posts).priority)
        assertNull(parseCumulativeResult(extended(fields = priority(78, 78)), posts).priority)
        assertNull(parseCumulativeResult(extended(fields = priority(78, 31, pick("gone", 47, 47.0))), posts).priority)
    }

    @Test fun scoreServiceSentencesAndWarnings() {
        val result = parseCumulativeResult(extended(fields = """"reasons":["'합성 간판' 글자(으)로 장소를 확인할 수 있어요.",""],
            "edits":[{"step":1,"text":"'합성 간판' 사진 2장에서 글자을(를) 지우면 점수 91 → 70","warning":"다만 사진 1·2을(를) 함께 보면 여전히 좁혀져요."},{"step":2}],
            "crossWarnings":[{"groupId":"near","groupName":"합성 간판","unitAfterEdits":"몇 곳","unitReadTogether":"지점 하나",
              "combinations":[{"label":"간판과 건물 모양","assetIds":["a","b"]}],"text":"합성 문장"},
              {"groupId":"unknown","unitAfterEdits":"몇 곳","unitReadTogether":"지점 하나","combinations":[]}]"""), posts)
        assertEquals(listOf("'합성 간판' 글자(으)로 장소를 확인할 수 있어요."), result.reasons)
        assertEquals(listOf(EditSuggestion("'합성 간판' 사진 2장에서 글자을(를) 지우면 점수 91 → 70", "다만 사진 1·2을(를) 함께 보면 여전히 좁혀져요.")), result.edits)
        assertEquals(listOf(CrossWarning("near", "몇 곳", "지점 하나", listOf(CrossCombination("간판과 건물 모양", listOf("a", "b"))))), result.crossWarnings)
    }

    @Test fun crossWarningSentenceNamesTheGroupNotPhotoNumbers() {
        val warning = CrossWarning("near", "몇 곳", "지점 하나", emptyList())
        assertEquals("G1 그룹은 사진을 한 장씩 고치면 몇 곳까지 넓어지지만, 아래 사진을 함께 보면 다시 지점 하나로 좁혀져요.", crossWarningText(warning, "G1"))
        assertEquals("으로", directionParticle("몇 곳"))
        assertEquals("로", directionParticle("도시·구"))
        assertEquals("로", directionParticle("서울"))
        assertEquals("(으)로", directionParticle("A"))
    }

    @Test fun provisionalRunHasNoSentences() {
        val result = parseCumulativeResult(response, posts)
        assertEquals(emptyList<String>(), result.reasons)
        assertEquals(emptyList<EditSuggestion>(), result.edits)
        assertEquals(emptyList<CrossWarning>(), result.crossWarnings)
    }
}
