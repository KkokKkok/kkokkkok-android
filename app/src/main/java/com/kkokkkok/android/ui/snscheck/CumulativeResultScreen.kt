package com.kkokkkok.android.ui.snscheck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kkokkkok.android.R
import com.kkokkkok.android.analysis.ClueRisk
import com.kkokkkok.android.snscheck.GroupView
import com.kkokkkok.android.snscheck.SAME_SPOT_NOTE
import com.kkokkkok.android.snscheck.SAME_SPOT_PARTIAL_NOTE
import com.kkokkkok.android.snscheck.SAME_SPOT_RISK
import com.kkokkkok.android.snscheck.sameSpotTitle
import com.kkokkkok.android.snscheck.wholeCueNames
import com.kkokkkok.android.snscheck.MAP_COMBINATION_NOTE
import com.kkokkkok.android.snscheck.mapCombinationLine
import com.kkokkkok.android.snscheck.mapCombinationSteps
import com.kkokkkok.android.snscheck.mapCombinationTitle
import com.kkokkkok.android.snscheck.PriorityPhoto
import com.kkokkkok.android.snscheck.ProtectionPriority
import com.kkokkkok.android.snscheck.SnsExposureResult
import com.kkokkkok.android.snscheck.SnsPlaceKind
import com.kkokkkok.android.snscheck.SnsPlaceOption
import com.kkokkkok.android.snscheck.SnsPostPreview
import com.kkokkkok.android.snscheck.distanceFromPlace
import com.kkokkkok.android.snscheck.groupViews
import com.kkokkkok.android.snscheck.groupZone
import com.kkokkkok.android.snscheck.prioritySummary
import com.kkokkkok.android.snscheck.reductionLabel
import com.kkokkkok.android.snscheck.repeatedPostCount
import com.kkokkkok.android.ui.analysis.PhotoImage
import com.kkokkkok.android.ui.analysis.color
import com.kkokkkok.android.ui.analysis.rememberPhotoImage
import com.kkokkkok.android.ui.analysis.textColor
import com.kkokkkok.android.ui.design.FigmaIcon
import com.kkokkkok.android.ui.design.KkokColors
import com.kkokkkok.android.ui.design.KkokText
import com.kkokkkok.android.ui.design.KkokTypography

/**
 * Figma 3-5 누적 노출 결과. The map needs the positions a run gives in login mode only, and "꼭 보호 편집이 필요한
 * 사진" the photos a run chose; each is left out when the run has none. The score service's sentences
 * (이유 · 함께 보면 남는 위험) are not in Figma and follow the groups as plain cards. The removal order and the
 * score-basis notice are not shown.
 */
@Composable
internal fun CumulativeResultScreen(
    result: SnsExposureResult,
    place: SnsPlaceOption?,
    onBack: () -> Unit,
    onOtherPlace: () -> Unit,
    /** Opens the group detail; null where the detail is unavailable (saved history). */
    onOpenGroup: ((String) -> Unit)? = null,
    /** Edits the given photos; all result photos when null. */
    onProtect: ((List<String>?) -> Unit)? = null,
    preparingProtection: Boolean = false,
    protectionMessage: String? = null,
) {
    val groups = groupViews(result)
    val canEdit = onProtect != null && !result.isMock && result.posts.isNotEmpty()
    SnsFrame(
        title = "누적 노출 결과", centerTitle = true, onBack = onBack,
        footer = {
            Box(Modifier.shadow(8.dp, CircleShape, ambientColor = KkokColors.Primary.copy(alpha = .32f),
                spotColor = KkokColors.Primary.copy(alpha = .32f))) {
                SnsPrimaryButton(if (preparingProtection) "편집할 사진 확인 중…" else "${result.posts.size}장 한 번에 보호 편집",
                    enabled = canEdit && !preparingProtection) { onProtect?.invoke(null) }
            }
            protectionMessage?.let {
                KkokText(it, Modifier.padding(top = 8.dp), KkokTypography.BodySmall, KkokColors.Gray600)
            }
        },
    ) {
        Summary(result, place, onOtherPlace)
        result.priority?.let { priority ->
            val editOne: (String) -> Unit = { id -> onProtect?.invoke(listOf(id)) }
            PriorityCard(priority, result.posts, groups, place, onEdit = editOne.takeIf { canEdit && !preparingProtection })
        }
        if (groups.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                KkokText("그룹별 보기", Modifier.weight(1f).semantics { heading() }, KkokTypography.TitleLarge)
                KkokText("가까운 순", style = KkokTypography.LabelLarge, color = KkokColors.Gray500)
            }
            groups.forEach { group -> GroupCard(group, result.posts, place, onClick = onOpenGroup?.let { open -> { open(group.group.id) } }) }
        }
        if (result.reasons.isNotEmpty()) ScoreReasonsCard(result.reasons)
        result.sameSpot?.let { spot ->
            ResultCard {
                KkokText(sameSpotTitle(spot.photoCount), Modifier.semantics { heading() }, KkokTypography.TitleMedium)
                KkokText(SAME_SPOT_RISK, style = KkokTypography.BodySmall.copy(lineBreak = LineBreak.Simple), color = KkokColors.Ink)
                // The photos themselves, a row per set (a set is the photos the matching tied together).
                spot.sets.forEach { set ->
                    val photos = set.mapNotNull { id -> result.posts.firstOrNull { it.id == id } }
                    if (photos.size >= 2) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { photos.take(5).forEach { PostThumb(it, 52.dp, 14.dp) } }
                }
                KkokText(SAME_SPOT_NOTE + if (spot.setCount > 1) " 모음 ${spot.setCount}개예요." else "",
                    style = KkokTypography.LabelSmall, color = KkokColors.Gray600)
                if (spot.partial) KkokText(SAME_SPOT_PARTIAL_NOTE, style = KkokTypography.LabelSmall, color = KkokColors.Gray400)
            }
        }
        val combinations = groups.flatMap { it.group.mapCombinations }
        if (combinations.isNotEmpty()) ResultCard {
            KkokText(mapCombinationTitle(combinations.size), Modifier.semantics { heading() }, KkokTypography.TitleMedium)
            KkokText(MAP_COMBINATION_NOTE, style = KkokTypography.BodySmall.copy(lineBreak = LineBreak.Simple), color = KkokColors.Gray600)
            combinations.forEach { combination ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    KkokText(combination.members.joinToString(" + "), style = KkokTypography.LabelLarge.copy(lineBreak = LineBreak.Simple), color = KkokColors.Ink)
                    val photos = combination.assetIds.mapNotNull { id -> result.posts.firstOrNull { it.id == id } }
                    if (photos.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { photos.take(5).forEach { PostThumb(it, 52.dp, 14.dp) } }
                    mapCombinationSteps(combination)?.let { KkokText(it, style = KkokTypography.LabelSmall.copy(lineBreak = LineBreak.Simple), color = KkokColors.Gray600) }
                    KkokText(mapCombinationLine(combination), style = KkokTypography.BodySmall.copy(lineBreak = LineBreak.Simple), color = KkokColors.Ink)
                }
            }
        }
        if (result.crossWarnings.isNotEmpty()) CrossWarningCard(
            warnings = result.crossWarnings,
            groupLabelOf = { id -> groups.firstOrNull { it.group.id == id }?.label },
            posts = result.posts,
        )
    }
}

/** G-badge color: the group's riskiest cue. */
internal fun groupColor(group: GroupView): Color = group.group.risk?.color() ?: KkokColors.Gray400

internal fun onColor(color: Color): Color = if (color == KkokColors.Point) KkokColors.Ink else KkokColors.White

private fun scoreColor(score: Int?): Color = when {
    score == null -> KkokColors.Gray400
    score >= 70 -> KkokColors.High
    score >= 40 -> KkokColors.Point
    else -> KkokColors.Safe
}

@Composable
private fun Summary(result: SnsExposureResult, place: SnsPlaceOption?, onOtherPlace: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(KkokColors.White).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PlaceIcon(place?.kind)
            Column(Modifier.weight(1f).clickable(role = Role.Button, onClick = onOtherPlace)
                .semantics { contentDescription = "${place?.name ?: "선택 장소"}, 다른 장소 고르기" }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    KkokText(place?.name ?: "선택 장소", style = KkokTypography.TitleMedium)
                    Chevron(down = true, color = KkokColors.Gray500, size = 14.dp)
                }
                KkokText(listOf(place?.address.orEmpty(), "반경 ${radiusLabel(place?.radiusMeters ?: 300)}").filter(String::isNotBlank)
                    .joinToString(" · "), style = KkokTypography.LabelSmall, color = KkokColors.Gray500)
            }
            if (result.sampleScore != null) Badge(result.sampleRiskLabel, scoreColor(result.sampleScore))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                KkokText(result.sampleScore?.toString() ?: "—", style = KkokTypography.Score.copy(fontSize = KkokTypography.Score.fontSize * 44 / 48),
                    color = scoreColor(result.sampleScore))
                if (result.sampleScore != null) KkokText("/ 100", Modifier.padding(bottom = 6.dp), KkokTypography.LabelLarge, KkokColors.Gray400)
            }
            val repeated = repeatedPostCount(result)
            KkokText(if (repeated > 0) "게시물 ${result.selectedPostCount}개 중 ${repeated}개에\n이 장소의 단서가 반복돼요"
                else "게시물 ${result.selectedPostCount}개에서\n반복되는 단서는 없어요",
                Modifier.weight(1f), KkokTypography.TitleMedium.copy(lineBreak = LineBreak.Heading))
        }
        if (hasExposureMap(result, place)) {
            ExposureMap(result, place, Modifier.fillMaxWidth().aspectRatio(313f / 338f))
            ExposureMapLegend(offMap = mapGroups(result, place).count { it.distanceMeters > OVERVIEW_MAX_METERS })
        }
    }
}

/** Figma 3-5 "꼭 보호 편집이 필요한 사진": the photos to edit first, each with its part of the drop. */
@Composable
private fun PriorityCard(
    priority: ProtectionPriority,
    posts: List<SnsPostPreview>,
    groups: List<GroupView>,
    place: SnsPlaceOption?,
    /** Opens the edit for one photo; null while editing is unavailable. */
    onEdit: ((String) -> Unit)?,
) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(KkokColors.White)
        .border(1.5.dp, KkokColors.High, RoundedCornerShape(24.dp)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FigmaIcon(R.drawable.figma_sns_result_shield)
            KkokText("꼭 보호 편집이 필요한 사진", Modifier.semantics { heading() }, KkokTypography.TitleLarge.copy(
                fontSize = KkokTypography.TitleLarge.fontSize * 20 / 22))
        }
        KkokText(prioritySummary(priority), style = KkokTypography.BodySmall.copy(lineBreak = LineBreak.Simple), color = KkokColors.Gray600)
        priority.photos.forEachIndexed { index, photo ->
            if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(KkokColors.Gray100))
            PriorityRow(index, photo, posts.firstOrNull { it.id == photo.assetId }, groups.firstOrNull { it.group.id == photo.groupId }, place, onEdit)
        }
    }
}

@Composable
private fun PriorityRow(index: Int, photo: PriorityPhoto, post: SnsPostPreview?, group: GroupView?, place: SnsPlaceOption?, onEdit: ((String) -> Unit)?) {
    val title = photo.topCueTitle.ifBlank { "위치 단서" }
    // Kept whole on one line each: on a narrow phone the line breaks between the two, not inside them.
    val meta = listOfNotNull(group?.let { distanceFromPlace(it.group, place) }, "단서 ${photo.cueCount}개")
        .joinToString("\u00A0· ") { it.replace(' ', '\u00A0') }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(24.dp).background(if (index == 0) KkokColors.High else KkokColors.Gray100, CircleShape), contentAlignment = Alignment.Center) {
            KkokText("${index + 1}", style = KkokTypography.LabelLarge, color = if (index == 0) KkokColors.White else KkokColors.Gray600)
        }
        Box {
            PostThumb(post, 60.dp, 16.dp)
            if (group != null) {
                val tint = groupColor(group)
                KkokText(group.label, Modifier.padding(4.dp).background(tint, RoundedCornerShape(8.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
                    KkokTypography.LabelSmall, onColor(tint))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            // A cue's title can be a whole sign as read; Figma's examples take two lines.
            BasicText(title, style = KkokTypography.TitleMedium.copy(lineBreak = LineBreak.Simple), maxLines = 2, overflow = TextOverflow.Ellipsis)
            KkokText(meta, style = KkokTypography.BodySmall.copy(lineBreak = LineBreak.Simple), color = KkokColors.Gray500)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                photo.risk?.let { RiskBadge(it) }
                KkokText(reductionLabel(photo), style = KkokTypography.LabelLarge, color = KkokColors.Safe)
            }
        }
        Box(Modifier.clip(CircleShape).background(if (onEdit != null) KkokColors.Secondary else KkokColors.Gray100)
            .clickable(enabled = onEdit != null, role = Role.Button) { onEdit?.invoke(photo.assetId) }
            .semantics { contentDescription = "${index + 1}번 사진 $title, 보호 편집" }
            .padding(horizontal = 12.dp, vertical = 12.dp)) {
            KkokText("편집", style = KkokTypography.TitleMedium, color = if (onEdit != null) KkokColors.Primary else KkokColors.Gray500)
        }
    }
}

/** A cross warning as a sentence and, per combination, what gives the place away and the photos that do. */
/** Figma Group/G1 card. */
@Composable
private fun GroupCard(group: GroupView, posts: List<SnsPostPreview>, place: SnsPlaceOption?, onClick: (() -> Unit)?) {
    val photos = group.group.assetIds.mapNotNull { id -> posts.firstOrNull { it.id == id } }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(KkokColors.White)
        .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "${group.label} 그룹, ${group.title}, 자세히 보기" } else Modifier)
        .padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GroupBadge(group, 28.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                KkokText(wholeCueNames(group.title), style = KkokTypography.TitleMedium.copy(lineBreak = LineBreak.Simple))
                KkokText(groupMeta(group, place), style = KkokTypography.BodySmall, color = KkokColors.Gray500)
            }
            group.group.risk?.let { RiskBadge(it) }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            photos.take(4).forEach { PostThumb(it, 52.dp, 16.dp) }
            if (group.group.photoCount > 4) KkokText("+${group.group.photoCount - 4}", style = KkokTypography.LabelLarge, color = KkokColors.Gray500)
            Spacer(Modifier.weight(1f))
            if (onClick != null) Chevron(down = false, color = KkokColors.Gray400, size = 18.dp)
        }
    }
}

/** "사진 5장 · 집에서 약 80m · 반경 안"; the distance band alone when the run gave no position. */
internal fun groupMeta(group: GroupView, place: SnsPlaceOption?): String = listOfNotNull(
    "사진 ${group.group.photoCount}장",
    distanceFromPlace(group.group, place),
    groupZone(group.group, place)?.label,
).joinToString(" · ")

@Composable
internal fun GroupBadge(group: GroupView, size: Dp) {
    val tint = groupColor(group)
    Box(Modifier.size(size).background(tint, CircleShape), contentAlignment = Alignment.Center) {
        KkokText(group.label, style = KkokTypography.LabelLarge, color = onColor(tint))
    }
}

@Composable
internal fun RiskBadge(risk: ClueRisk) = Badge(when (risk) {
    ClueRisk.HIGH -> "높음"
    ClueRisk.CAUTION -> "주의"
    ClueRisk.LOW -> "낮음"
}, risk.color(), risk.textColor())

@Composable
private fun Badge(label: String, color: Color, textColor: Color = onColor(color)) {
    KkokText(label, Modifier.background(color, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp), KkokTypography.LabelLarge, textColor)
}

@Composable
internal fun PlaceIcon(kind: SnsPlaceKind?, size: Dp = 40.dp) {
    Box(Modifier.size(size).background(if (kind == SnsPlaceKind.SCHOOL) KkokColors.Primary else KkokColors.Secondary, CircleShape),
        contentAlignment = Alignment.Center) {
        FigmaIcon(when (kind) {
            SnsPlaceKind.SCHOOL -> R.drawable.figma_place_school
            SnsPlaceKind.OTHER -> R.drawable.figma_scan
            else -> R.drawable.figma_sns_result_home
        })
    }
}

@Composable
internal fun PostThumb(post: SnsPostPreview?, size: Dp, corner: Dp, modifier: Modifier = Modifier) {
    val image = post?.imageUri?.let { rememberPhotoImage(it, 0) }
    if (image is PhotoImage.Loaded) Image(image.bitmap, contentDescription = post.title,
        modifier = modifier.size(size).clip(RoundedCornerShape(corner)), contentScale = ContentScale.Crop)
    else Box(modifier.size(size).clip(RoundedCornerShape(corner)).background(KkokColors.Gray100))
}

/** Simple chevron (Figma icon/chev, icon/down). */
@Composable
internal fun Chevron(down: Boolean, color: Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height; val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        val path = androidx.compose.ui.graphics.Path().apply {
            if (down) { moveTo(w * .25f, h * .38f); lineTo(w * .5f, h * .62f); lineTo(w * .75f, h * .38f) }
            else { moveTo(w * .38f, h * .25f); lineTo(w * .62f, h * .5f); lineTo(w * .38f, h * .75f) }
        }
        drawPath(path, color, style = stroke)
    }
}

internal fun radiusLabel(meters: Int) = if (meters >= 1_000) "${meters / 1_000}km" else "${meters}m"

@Composable
internal fun ResultCard(
    background: Color = KkokColors.White,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(background).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}
