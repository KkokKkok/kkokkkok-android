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

    @Test fun cuesAreNamedByTheirKoreanWordingNotTheDetectorsEnglish() {
        fun row(asset: String, title: String, display: String?) = JSONObject(
            """{"assetId":"$asset","title":"$title"${display?.let { ",\"display\":{\"title\":\"$it\"}" } ?: ""}}""")
        assertEquals("편의점 간판", cueName("Commercial Signage",
            listOf(row("a", "Commercial Signage", "편의점 간판"), row("b", "Commercial Signage", "편의점 간판"), row("c", "Commercial Signage", "가게 간판"))))
        // Writing keeps its letters, and a cue without any wording keeps its title.
        assertEquals("'ROOT HAUS' 글자", cueName("'ROOT HAUS' 글자", listOf(row("a", "'ROOT HAUS' 글자", "루트하우스 간판"))))
        assertEquals("다리", cueName("Bridge Structures", listOf(row("a", "Bridge Structures", null))))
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
              "combinations":[{"label":"간판과 건물 모양","assetIds":["a","b"]},
                {"kind":"places","name":"사진에 보이는 장소 전부","detail":["지도에서 세어 보니 2곳이에요."],"label":"사진에 보이는 장소를 모두 겹치면: 지도에서 세어 보니 2곳이에요.","assetIds":["a"]}],"text":"합성 문장"},
              {"groupId":"unknown","unitAfterEdits":"몇 곳","unitReadTogether":"지점 하나","combinations":[]}]"""), posts)
        assertEquals(listOf("'합성 간판' 글자(으)로 장소를 확인할 수 있어요."), result.reasons)
        assertEquals(listOf(EditSuggestion("'합성 간판' 사진 2장에서 글자을(를) 지우면 점수 91 → 70", "다만 사진 1·2을(를) 함께 보면 여전히 좁혀져요.")), result.edits)
        assertEquals(listOf(CrossWarning("near", "몇 곳", "지점 하나", listOf(
            CrossCombination("간판과 건물 모양", listOf("a", "b")),
            CrossCombination("사진에 보이는 장소를 모두 겹치면: 지도에서 세어 보니 2곳이에요.", listOf("a"), "places",
                "사진에 보이는 장소 전부", listOf("지도에서 세어 보니 2곳이에요.")),
        ))), result.crossWarnings)
    }

    @Test fun provisionalRunHasNoSentences() {
        val result = parseCumulativeResult(response, posts)
        assertEquals(emptyList<String>(), result.reasons)
        assertEquals(emptyList<EditSuggestion>(), result.edits)
        assertEquals(emptyList<CrossWarning>(), result.crossWarnings)
    }

    @Test fun sameSpotSetsComeWithTheirGroupAndAsOneSummary() {
        val json = JSONObject(response.toString())
        json.getJSONArray("groups").getJSONObject(1).put("sameSpotSets", org.json.JSONArray("[[\"a\",\"b\",\"c\"]]"))
        json.put("sameSpot", JSONObject("""{"status":"partial","pairsLeft":2,"sets":[{"assetIds":["a","b","c"],"groupId":"near"},
            {"assetIds":["d","e"],"groupId":null},{"assetIds":["f","gone"],"groupId":null}]}"""))
        val result = parseCumulativeResult(json, posts)
        assertEquals(listOf(listOf("a", "b", "c")), result.groups.first { it.id == "near" }.sameSpotSets)
        assertEquals(emptyList<List<String>>(), result.groups.first { it.id == "far" }.sameSpotSets)
        // A photo the result does not show drops out, and with it a set of one.
        assertEquals(SameSpotSummary(setCount = 2, photoCount = 5, partial = true, sets = listOf(listOf("a", "b", "c"), listOf("d", "e"))), result.sameSpot)
        assertEquals("비슷한 배경이 반복되는 사진 5장", sameSpotTitle(result.sameSpot!!.photoCount))
        // A run without the check, or one that found nothing: no summary, no sets.
        assertNull(parseCumulativeResult(response, posts).sameSpot)
        assertNull(parseCumulativeResult(JSONObject(response.toString()).put("sameSpot", JSONObject("""{"status":"done","sets":[]}""")), posts).sameSpot)
    }

    @Test fun cuesWithoutWordingAreNamedByAShortNoun() {
        assertEquals("먼 랜드마크", shortCueName("멀리 작게 보이는 랜드마크 하나"))
        assertEquals("개인 상호 간판", shortCueName("비체인 상호 전체가 읽힘 (흔하지 않은 이름)"))
        assertEquals("추정 위치", shortCueName("다른 단서를 종합한 추정 위치 요약"))
        assertEquals("교통 표지", shortCueName("Traffic Signage"))
        assertEquals("기타 단서", shortCueName("Something Unheard"))
        // A rule-less Korean wording keeps its words, without the parentheses.
        assertEquals("조명 켜진 돔 건물", shortCueName("조명 켜진 돔 건물 (야간)"))
        // Long letters are cut; short ones stay.
        assertEquals("'자전거길 인증센터 여의' 글자", shortCueName("'자전거길 인증센터 여의도 1.0km 전방' 글자").replace("…", ""))
        assertEquals("'ROOT HAUS' 글자", shortCueName("'ROOT HAUS' 글자"))
    }

    @Test fun titleBreaksOnlyBetweenWords() {
        val drawn = wholeCueNames("랜드마크 · '잠실, 광나루 한강공원' 글자")
        assertEquals("랜드마크 · '잠실, 광나루 한강공원' 글자", drawn.replace("\u2060", "").replace('\u00A0', ' '))
        // Breaks are left at the spaces between words; "글자" stays with its letters.
        assertEquals(listOf("랜드마크", "·", "'잠실,", "광나루", "한강공원'\u00A0글자"), drawn.replace("\u2060", "").split(' '))
    }

    @Test fun combinationsCountedOnTheMapComeWithTheirGroup() {
        val json = JSONObject(response.toString())
        json.getJSONArray("groups").getJSONObject(1).put("crossCombinations", org.json.JSONArray("""[
            {"members":["카페 간판","치킨집 간판","편의점 간판"],"assetIds":["a","b"],"mapCheck":{"count":53,"area":"서울","upperBound":false,
              "steps":[{"label":"치킨집","count":274,"skipped":false},{"label":"카페","count":57,"skipped":false},{"label":"편의점","count":53,"skipped":false}]}},
            {"members":["가게 글자","학교 모습"],"assetIds":["c"],"mapCheck":{"count":2,"area":"서울 가나구 다라동","upperBound":true,
              "steps":[{"label":"가게","count":null,"skipped":true},{"label":"학교","count":2,"skipped":false}]}},
            {"members":["세지 못한 조합"],"assetIds":["a"]}]"""))
        val found = parseCumulativeResult(json, posts).groups.first { it.id == "near" }.mapCombinations
        assertEquals(2, found.size)
        assertEquals("서울에서 이런 곳은 53곳이에요.", mapCombinationLine(found[0]))
        assertEquals("치킨집 274곳 → 카페 57곳 → 편의점 53곳", mapCombinationSteps(found[0]))
        assertEquals("서울 가나구 다라동에서 이런 곳은 최대 2곳이에요.", mapCombinationLine(found[1]))
        assertNull(mapCombinationSteps(found[1]))
        assertEquals("함께 보면 좁혀지는 조합 2개", mapCombinationTitle(found.size))
        assertEquals(emptyList<MapCombination>(), parseCumulativeResult(response, posts).groups.first { it.id == "near" }.mapCombinations)
    }
}
