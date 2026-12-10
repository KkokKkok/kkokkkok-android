package com.kkokkkok.android.ui.snscheck

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import com.kkokkkok.android.R
import com.kkokkkok.android.snscheck.GroupView
import com.kkokkkok.android.snscheck.SAME_SPOT_NOTE
import com.kkokkkok.android.snscheck.sameSpotTitle
import com.kkokkkok.android.snscheck.SnsExposureResult
import com.kkokkkok.android.snscheck.SnsPlaceOption
import com.kkokkkok.android.snscheck.bandLabel
import com.kkokkkok.android.snscheck.approximateDistance
import com.kkokkkok.android.snscheck.groupViews
import com.kkokkkok.android.snscheck.groupZone
import com.kkokkkok.android.snscheck.sharedCues
import com.kkokkkok.android.snscheck.shortName
import com.kkokkkok.android.snscheck.wholeCueNames
import com.kkokkkok.android.ui.design.FigmaIcon
import com.kkokkkok.android.ui.design.KkokColors
import com.kkokkkok.android.ui.design.KkokText
import com.kkokkkok.android.ui.design.KkokTypography
import com.kkokkkok.android.ui.profile.ConfirmDialog

/**
 * Figma 3-7 그룹 상세. Swipe left or right to move between groups (1 / 3). The map is shown when the run gave
 * the group a position (login mode only).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GroupDetailScreen(
    result: SnsExposureResult,
    place: SnsPlaceOption?,
    groupId: String,
    onBack: () -> Unit,
    onSelectGroup: (String) -> Unit,
    onProtect: ((List<String>) -> Unit)?,
    onNotThisPlace: (String) -> Unit,
    preparingProtection: Boolean = false,
    excluding: Boolean = false,
    protectionMessage: String? = null,
) {
    val groups = groupViews(result)
    val index = groups.indexOfFirst { it.group.id == groupId }.coerceAtLeast(0)
    val group = groups.getOrNull(index) ?: return
    val photos = group.group.assetIds.mapNotNull { id -> result.posts.firstOrNull { it.id == id } }
        .sortedBy { it.capturedAt.ifBlank { it.createdAt } }
    var confirming by remember { mutableStateOf(false) }
    val busy = preparingProtection || excluding
    SnsFrame(
        title = "${group.label} 그룹", right = "${index + 1} / ${groups.size}", centerTitle = true, onBack = onBack,
        footer = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f).height(60.dp).clip(CircleShape).background(KkokColors.White)
                    .border(1.5.dp, KkokColors.Gray200, CircleShape)
                    .clickable(enabled = !busy && !result.isMock, role = Role.Button) { confirming = true },
                    contentAlignment = Alignment.Center) {
                    KkokText(if (excluding) "다시 계산 중…" else "이 장소 아님", style = KkokTypography.TitleLarge)
                }
                Box(Modifier.weight(1f).shadow(8.dp, CircleShape, ambientColor = KkokColors.Primary.copy(alpha = .32f),
                    spotColor = KkokColors.Primary.copy(alpha = .32f))) {
                    SnsPrimaryButton(if (preparingProtection) "확인 중…" else "${photos.size}장 보호 편집",
                        enabled = onProtect != null && !busy && !result.isMock && photos.isNotEmpty()) {
                        onProtect?.invoke(photos.map { it.id })
                    }
                }
            }
            protectionMessage?.let { KkokText(it, Modifier.padding(top = 8.dp), KkokTypography.BodySmall, KkokColors.Gray600) }
        },
    ) {
        if (group.group.map != null && place?.center != null) ExposureMap(result, place, Modifier.fillMaxWidth().aspectRatio(348f / 371f),
            selectedGroupId = group.group.id, chip = "${place.name} · 반경 ${radiusLabel(place.radiusMeters)}")
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(KkokColors.White)
            .pointerInput(groups, index) {
                var drag = 0f
                detectHorizontalDragGestures(onDragStart = { drag = 0f }, onDragEnd = {
                    val target = when {
                        drag < -80 -> groups.getOrNull(index + 1)
                        drag > 80 -> groups.getOrNull(index - 1)
                        else -> null
                    }
                    target?.let { onSelectGroup(it.group.id) }
                }) { _, amount -> drag += amount }
            }
            .padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GroupBadge(group, 32.dp)
                KkokText(wholeCueNames(group.title), Modifier.weight(1f), KkokTypography.TitleLarge.copy(lineBreak = LineBreak.Simple))
                group.group.risk?.let { RiskBadge(it) }
            }
            detailMeta(group, place)?.let { meta ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FigmaIcon(R.drawable.figma_location_pin)
                    KkokText(meta, style = KkokTypography.BodySmall, color = KkokColors.Ink.copy(alpha = .8f))
                }
            }
            val cues = sharedCues(group.group)
            if (cues.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                KkokText("공통으로 보이는 단서", style = KkokTypography.LabelLarge, color = KkokColors.Gray600)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    cues.forEach { cue ->
                        KkokText(cue, Modifier.background(KkokColors.Secondary, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
                            KkokTypography.LabelLarge)
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    KkokText("이 그룹 사진 ${photos.size}장", Modifier.weight(1f), KkokTypography.LabelLarge, KkokColors.Gray600)
                    KkokText("촬영일 순", style = KkokTypography.BodySmall, color = KkokColors.Gray400)
                }
                photos.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { photo ->
                            Box(Modifier.weight(1f).aspectRatio(99f / 96f)) { PostThumb(photo, 120.dp, 16.dp, Modifier.fillMaxWidth().aspectRatio(99f / 96f)) }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            // Photos of the group whose backgrounds the run's image matching found to be the same, a row per set.
            val spotSets = group.group.sameSpotSets.map { set -> set.mapNotNull { id -> photos.firstOrNull { it.id == id } } }.filter { it.size >= 2 }
            if (spotSets.isNotEmpty()) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(KkokColors.Secondary).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                KkokText(sameSpotTitle(spotSets.sumOf { it.size }), style = KkokTypography.LabelLarge)
                spotSets.forEach { set ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { set.take(6).forEach { PostThumb(it, 44.dp, 12.dp) } }
                }
                KkokText(SAME_SPOT_NOTE, style = KkokTypography.BodySmall.copy(lineBreak = LineBreak.Heading), color = KkokColors.Gray600)
            }
            // What the run found for this group when it read the photos together; the general note otherwise.
            val warning = result.crossWarnings.firstOrNull { it.groupId == group.group.id }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(KkokColors.Point.copy(alpha = .35f)).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FigmaIcon(R.drawable.figma_layers)
                if (warning != null) Box(Modifier.weight(1f)) { CrossWarningBody(warning, groupLabel = null, result.posts) }
                else KkokText("이 사진들은 한 장씩은 괜찮아도, 함께 보면 ${place.shortName()} 위치를 좁힐 수 있어요",
                    Modifier.weight(1f), KkokTypography.BodySmall.copy(lineBreak = LineBreak.Heading))
            }
            if (groups.size > 1) KkokText("옆으로 넘겨 다른 그룹을 볼 수 있어요", Modifier.fillMaxWidth()
                .semantics { contentDescription = "옆으로 넘겨 다른 그룹 보기" }, KkokTypography.LabelSmall, KkokColors.Gray400)
        }
    }
    if (confirming) ConfirmDialog(
        title = "${place?.name ?: "이 장소"}에서 찍은 사진이 아닌가요?",
        body = "${group.label} 사진 ${photos.size}장을 이 장소에서 빼고 다시 계산해요. 사진과 검사 기록은 그대로 남아요.",
        confirm = "장소에서 빼기",
        onDismiss = { confirming = false },
        onConfirm = { confirming = false; onNotThisPlace(group.group.id) },
    )
}

/** "보호 반경 300m 안 · 우리 집에서 약 80m" (Figma 3-7); the distance band alone when the run gave no position. */
internal fun detailMeta(group: GroupView, place: SnsPlaceOption?): String? {
    val name = place?.name ?: place.shortName()
    val map = group.group.map ?: return bandLabel(group.group.distanceBand)?.let { "${name}에서 $it" }
    val zone = groupZone(group.group, place)?.let { "보호 반경 ${radiusLabel(place?.radiusMeters ?: 300)} ${it.label.removePrefix("반경 ")}" }
    return listOfNotNull(zone, "${name}에서 ${approximateDistance(map.distanceMeters)}").joinToString(" · ")
}
