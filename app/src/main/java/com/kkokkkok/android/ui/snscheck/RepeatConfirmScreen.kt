package com.kkokkkok.android.ui.snscheck

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import com.kkokkkok.android.R
import com.kkokkkok.android.snscheck.GroupView
import com.kkokkkok.android.snscheck.SnsExposureResult
import com.kkokkkok.android.snscheck.SnsPlaceOption
import com.kkokkkok.android.snscheck.groupsToConfirm
import com.kkokkkok.android.ui.design.KkokColors
import com.kkokkkok.android.ui.design.KkokText
import com.kkokkkok.android.ui.design.KkokTypography

/** Figma 3-4 반복 단서 확인: is each repeated cue group really this place? */
@Composable
internal fun RepeatConfirmScreen(
    result: SnsExposureResult,
    place: SnsPlaceOption?,
    rejected: Set<String>,
    excluding: Boolean,
    onBack: () -> Unit,
    onAnswer: (groupId: String, belongs: Boolean) -> Unit,
    onConfirm: () -> Unit,
) {
    val groups = groupsToConfirm(result)
    SnsFrame(
        title = "반복 단서 확인", right = "3 / 3", centerTitle = true, onBack = onBack,
        footer = {
            Box(Modifier.shadow(8.dp, CircleShape, ambientColor = KkokColors.Primary.copy(alpha = .32f),
                spotColor = KkokColors.Primary.copy(alpha = .32f))) {
                SnsPrimaryButton(if (excluding) "다시 계산 중…" else "누적 위험 확인하기", enabled = !excluding, onClick = onConfirm)
            }
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Image(painterResource(R.drawable.figma_mascot), contentDescription = null, modifier = Modifier.size(44.dp))
            Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(KkokColors.White)
                .padding(horizontal = 12.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                KkokText("‘${place?.name ?: "이 장소"}’ 게시물에서 반복된 단서예요",
                    style = KkokTypography.TitleMedium.copy(lineBreak = LineBreak.Heading))
                KkokText("이 장소의 단서가 맞는지 확인해 주세요", style = KkokTypography.BodySmall, color = KkokColors.Gray600)
            }
        }
        groups.forEach { group -> ConfirmCard(group, result, belongs = group.group.id !in rejected, enabled = !excluding,
            onAnswer = { onAnswer(group.group.id, it) }) }
    }
}

@Composable
private fun ConfirmCard(group: GroupView, result: SnsExposureResult, belongs: Boolean, enabled: Boolean, onAnswer: (Boolean) -> Unit) {
    val photos = group.group.assetIds.mapNotNull { id -> result.posts.firstOrNull { it.id == id } }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(KkokColors.White).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            KkokText(group.title, Modifier.weight(1f), KkokTypography.TitleMedium.copy(lineBreak = LineBreak.Heading))
            KkokText("사진 ${group.group.photoCount}장", style = KkokTypography.BodySmall, color = KkokColors.Gray500)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            photos.take(5).forEach { PostThumb(it, 56.dp, 16.dp) }
        }
        Row(Modifier.fillMaxWidth().selectableGroup(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            KkokText("이 장소 단서인가요?", Modifier.weight(1f), KkokTypography.LabelLarge, KkokColors.Gray600)
            AnswerChip("맞아요", selected = belongs, selectedColor = KkokColors.Primary, enabled = enabled,
                description = "${group.title}, 이 장소 단서 맞아요") { onAnswer(true) }
            AnswerChip("아니에요", selected = !belongs, selectedColor = KkokColors.Ink, enabled = enabled,
                description = "${group.title}, 이 장소 단서 아니에요") { onAnswer(false) }
        }
    }
}

@Composable
private fun AnswerChip(label: String, selected: Boolean, selectedColor: androidx.compose.ui.graphics.Color, enabled: Boolean,
                       description: String, onClick: () -> Unit) {
    KkokText(label, Modifier.clip(CircleShape)
        .then(if (selected) Modifier.background(selectedColor) else Modifier.background(KkokColors.White).border(1.5.dp, KkokColors.Gray200, CircleShape))
        .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
        .semantics { contentDescription = description }
        .padding(horizontal = 12.dp, vertical = 6.dp), KkokTypography.LabelLarge, if (selected) KkokColors.White else KkokColors.Gray600)
}
