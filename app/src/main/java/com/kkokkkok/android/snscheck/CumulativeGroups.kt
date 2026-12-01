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

/** What to call the place in "집에서 500m 이내". */
fun SnsPlaceOption?.shortName(): String = when (this?.kind) {
    SnsPlaceKind.HOME -> "집"
    SnsPlaceKind.SCHOOL -> "학교"
    else -> "장소"
}
