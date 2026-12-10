package com.kkokkkok.android.snscheck

/** A group as the result screen shows it: G-number in display order and a title from its shared cues. */
data class GroupView(
    val label: String,
    val group: CumulativeGroupSummary,
    val title: String,
)

private val BAND_ORDER = listOf("within_500m", "within_1km", "within_3km", "over_3km")

/** Groups nearest the place first (Figma "가까운 순", by the run's distance band), then the larger groups. */
fun groupViews(result: SnsExposureResult): List<GroupView> =
    result.groups.sortedWith(compareBy<CumulativeGroupSummary> { BAND_ORDER.indexOf(it.distanceBand).let { i -> if (i < 0) BAND_ORDER.size else i } }
        .thenByDescending { it.photoCount })
        .mapIndexed { index, group -> GroupView("G${index + 1}", group, groupTitle(group)) }

/** "500m 이내" for the run's distance band from the place. */
fun bandLabel(band: String): String? = when (band) {
    "within_500m" -> "500m 이내"
    "within_1km" -> "1km 이내"
    "within_3km" -> "3km 이내"
    "over_3km" -> "3km 밖"
    else -> null
}

/** The two cues most photos in the group share (Figma "아파트 외벽 · 동 번호"). */
fun groupTitle(group: CumulativeGroupSummary): String =
    group.cueTitles.take(2).joinToString(" · ") { it.title }.ifBlank { "위치 단서 없는 묶음" }

/**
 * The title as it is drawn: the first line is filled as far as it goes, and a line breaks only between
 * words, never inside one ("'합정 Hapjeong' 글자" is not cut into "글" and "자"). Each word's letters are held
 * together with word joiners; the "글자" after read letters stays with them.
 */
fun wholeCueNames(title: String): String =
    title.replace("' 글자", "'\u00A0글자").split(' ').joinToString(" ") { word -> word.toList().joinToString("\u2060") }

/** Cues seen in two or more photos of the group; when none repeat, every cue. */
fun sharedCues(group: CumulativeGroupSummary): List<String> =
    group.cueTitles.filter { it.photoCount >= 2 }.ifEmpty { group.cueTitles }.map { it.title }

/** The same-spot card's wording (user's, 2026-12-10): the title counts the photos, the note says a model judged it, without naming it. */
fun sameSpotTitle(photoCount: Int): String = "비슷한 배경이 반복되는 사진 ${photoCount}장"

const val SAME_SPOT_NOTE = "모델이 일치한다고 판단했어요."
/** Why repeated backgrounds matter (user's pick, 2026-12-11); shown on the result screen's card. */
const val SAME_SPOT_RISK = "같은 배경이 여러 사진에 반복되면, 사진을 이어 보는 것만으로 자주 가는 곳이 드러날 수 있어요."
const val SAME_SPOT_PARTIAL_NOTE = "일부만 확인했어요. 다시 실행하면 더해져요."

/** The map-combination card's wording (mine, 2026-12-11; the user asked for the combinations to be shown). */
fun mapCombinationTitle(count: Int): String = "함께 보면 좁혀지는 조합 ${count}개"

const val MAP_COMBINATION_NOTE = "사진에 보이는 것들이 함께 있는 곳을 지도에서 세어 봤어요."

/** "서울에서 이런 곳은 53곳이에요." / "서울 가나구 다라동에서 이런 곳은 최대 2곳이에요." */
fun mapCombinationLine(combination: MapCombination): String =
    (if (combination.area.isBlank()) "" else "${combination.area}에서 ") +
        "이런 곳은 ${if (combination.upperBound) "최대 " else ""}${combination.count}곳이에요."

/** "치킨집 274곳 → 카페 57곳 → 편의점 53곳"; null when there was nothing to narrow step by step. */
fun mapCombinationSteps(combination: MapCombination): String? =
    combination.steps.takeIf { it.size >= 2 }?.joinToString(" → ") { "${it.label} ${it.count}곳" }

/** Photos showing a cue in groups where two or more photos show one (Figma "게시물 10개 중 8개"). */
fun repeatedPostCount(result: SnsExposureResult): Int =
    result.groups.filter { it.cueAssetIds.size >= 2 }.flatMap { it.cueAssetIds }.distinct().size

/** Where a group lies against the place's protection radius (Figma 3-5 범례: 반경 안 · 경계 · 반경 밖). */
enum class RadiusZone(val label: String) { INSIDE("반경 안"), EDGE("경계"), OUTSIDE("반경 밖") }

/**
 * The group as the map draws it is a circle of [groupRadiusMeters] around its centre: inside when the
 * whole circle is within the protection radius, outside when none of it is, on the edge otherwise.
 */
fun radiusZone(distanceMeters: Int, groupRadiusMeters: Int, placeRadiusMeters: Int): RadiusZone = when {
    distanceMeters + groupRadiusMeters <= placeRadiusMeters -> RadiusZone.INSIDE
    distanceMeters - groupRadiusMeters >= placeRadiusMeters -> RadiusZone.OUTSIDE
    else -> RadiusZone.EDGE
}

/** Null when the run gave no position for the group (not login mode, or no located photo left). */
fun groupZone(group: CumulativeGroupSummary, place: SnsPlaceOption?): RadiusZone? =
    group.map?.let { radiusZone(it.distanceMeters, group.radiusMeters, place?.radiusMeters ?: return null) }

/** "약 80m", "약 1.2km": to the nearest 10m, as the map cannot say more of a group's centre. */
fun approximateDistance(meters: Int): String = when {
    meters < 10 -> "10m 이내"
    meters < 1_000 -> "약 ${(meters + 5) / 10 * 10}m"
    else -> "약 ${"%.1f".format(java.util.Locale.ROOT, meters / 1_000.0)}km"
}

/** "집에서 약 80m" when the run gave the distance, else its band ("집에서 500m 이내"). */
fun distanceFromPlace(group: CumulativeGroupSummary, place: SnsPlaceOption?): String? =
    (group.map?.let { approximateDistance(it.distanceMeters) } ?: bandLabel(group.distanceBand))?.let { "${place.shortName()}에서 $it" }

/** "이 3장만 고쳐도 위험 점수가 78 → 31로 내려가요"; near 100 the rounded score may not move. */
fun prioritySummary(priority: ProtectionPriority): String {
    val count = priority.photos.size
    return if (priority.scoreAfter < priority.scoreBefore)
        "이 ${count}장만 고쳐도 위험 점수가 ${priority.scoreBefore} → ${priority.scoreAfter}로 내려가요"
    else "이 ${count}장부터 고치는 게 가장 효과가 커요. 다만 드러난 장소가 많아 점수는 1점 미만으로 내려가요"
}

/** "수정 시 -24점"; a part under a point is not shown as "-0점". */
fun reductionLabel(photo: PriorityPhoto): String =
    if (photo.scoreReduction > 0) "수정 시 -${photo.scoreReduction}점" else "수정 시 -1점 미만"

/** What to call the place in "집에서 500m 이내". */
fun SnsPlaceOption?.shortName(): String = when (this?.kind) {
    SnsPlaceKind.HOME -> "집"
    SnsPlaceKind.SCHOOL -> "학교"
    else -> "장소"
}
