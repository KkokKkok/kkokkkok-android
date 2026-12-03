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

/** Figma 3-4: groups where two or more photos show a cue, to confirm they belong to the place. */
fun groupsToConfirm(result: SnsExposureResult): List<GroupView> = groupViews(result).filter { it.group.cueAssetIds.size >= 2 }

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

/** Cues seen in two or more photos of the group; when none repeat, every cue. */
fun sharedCues(group: CumulativeGroupSummary): List<String> =
    group.cueTitles.filter { it.photoCount >= 2 }.ifEmpty { group.cueTitles }.map { it.title }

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

/**
 * "G1 그룹은 사진을 한 장씩 고치면 몇 곳까지 넓어지지만, 아래 사진을 함께 보면 다시 지점 하나로 좁혀져요."
 * The server's own sentence names photos by number, which the app does not show; the photos are shown instead.
 */
fun crossWarningText(warning: CrossWarning, groupLabel: String?): String =
    "${groupLabel?.let { "$it 그룹은" } ?: "이 그룹은"} 사진을 한 장씩 고치면 ${warning.unitAfterEdits}까지 넓어지지만, " +
        "아래 사진을 함께 보면 다시 ${warning.unitReadTogether}${directionParticle(warning.unitReadTogether)} 좁혀져요."

/** "로" after a vowel or ㄹ, "으로" after any other final consonant; "(으)로" when the word does not end in Hangul. */
internal fun directionParticle(word: String): String {
    val last = word.lastOrNull() ?: return "(으)로"
    if (last !in '가'..'힣') return "(으)로"
    val final = (last - '가') % 28
    return if (final == 0 || final == 8) "로" else "으로"
}

/** What to call the place in "집에서 500m 이내". */
fun SnsPlaceOption?.shortName(): String = when (this?.kind) {
    SnsPlaceKind.HOME -> "집"
    SnsPlaceKind.SCHOOL -> "학교"
    else -> "장소"
}
