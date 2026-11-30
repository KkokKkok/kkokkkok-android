package com.kkokkkok.android.ui.analysis

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kkokkkok.android.R
import com.kkokkkok.android.analysis.*
import com.kkokkkok.android.ui.design.*

internal fun ClueRisk.color(): Color = when (this) {
    ClueRisk.HIGH -> KkokColors.High
    ClueRisk.CAUTION -> KkokColors.Point
    ClueRisk.LOW -> KkokColors.Safe
}
internal fun ClueRisk.textColor(): Color = if (this == ClueRisk.CAUTION) KkokColors.Ink else KkokColors.White

internal fun ClueRisk.labelRes(): Int = when (this) {
    ClueRisk.HIGH -> R.string.result_high
    ClueRisk.CAUTION -> R.string.result_caution
    ClueRisk.LOW -> R.string.result_low
}

@Composable
private fun RiskBadge(risk: ClueRisk) {
    KkokText(stringResource(risk.labelRes()), Modifier.background(risk.color(), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
        KkokTypography.LabelLarge, risk.textColor())
}

@Composable
private fun ProgressTrack(percent: Int, color: Color, height: Int) {
    Box(Modifier.fillMaxWidth().height(height.dp).clip(CircleShape).background(KkokColors.Gray100)
        .semantics { progressBarRangeInfo = ProgressBarRangeInfo(percent / 100f, 0f..1f) }) {
        Box(Modifier.fillMaxWidth(percent / 100f).fillMaxHeight().background(color, CircleShape))
    }
}

@Composable
internal fun AnalysisRunningScreen(
    photo: PhotoImage, state: AnalysisState.Running, onCancel: () -> Unit,
    batchPage: Int? = null, batchCount: Int = 0, finishedCount: Int = 0,
    onPreviousPage: () -> Unit = {}, onNextPage: () -> Unit = {},
) {
    AnalysisFrame(stringResource(R.string.analysis_title), onCancel, showMockLabel = false,
        footer = {
            if (batchPage != null && batchCount > 1) {
                if (finishedCount > 0) KkokText(
                    stringResource(R.string.analysis_batch_finished, finishedCount, batchCount),
                    style = KkokTypography.BodySmall, color = KkokColors.Gray600,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    AnalysisButton("이전 사진", Modifier.weight(1f), compact = true, enabled = batchPage > 0, onClick = onPreviousPage)
                    KkokText("사진 ${batchPage + 1} / $batchCount", Modifier.weight(1f), KkokTypography.LabelLarge, KkokColors.Gray600)
                    AnalysisButton("다음 사진", Modifier.weight(1f), compact = true, enabled = batchPage < batchCount - 1, onClick = onNextPage)
                }
            }
            AnalysisButton(stringResource(R.string.analysis_cancel), onClick = onCancel)
        }) {
        PhotoPreview(photo, scan = state.percent)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            FigmaIcon(R.drawable.figma_analysis_mascot)
            Column(Modifier.weight(1f).background(KkokColors.White, RoundedCornerShape(20.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                KkokText(stringResource(R.string.analysis_message), style = KkokTypography.TitleLarge)
                KkokText(stringResource(R.string.analysis_notice), style = KkokTypography.BodySmall, color = KkokColors.Gray600)
            }
        }
        Column(Modifier.fillMaxWidth().background(KkokColors.White, RoundedCornerShape(24.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AnalysisStep.entries.forEach { step ->
                val done = step.ordinal < state.step.ordinal
                val active = step == state.step
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    when {
                        done -> Box(Modifier.size(24.dp).background(KkokColors.Safe, CircleShape), contentAlignment = Alignment.Center) {
                            FigmaIcon(R.drawable.figma_analysis_check)
                        }
                        active -> FigmaIcon(R.drawable.figma_analysis_dot)
                        else -> Box(Modifier.size(24.dp).background(KkokColors.Gray100, CircleShape))
                    }
                    val label = when (step) {
                        AnalysisStep.METADATA -> R.string.analysis_metadata
                        AnalysisStep.TEXT -> R.string.analysis_text
                        AnalysisStep.SIGNS -> R.string.analysis_signs
                        AnalysisStep.BUILDINGS -> R.string.analysis_buildings
                    }
                    KkokText(stringResource(label), Modifier.weight(1f), KkokTypography.BodyMedium,
                        if (done || active) KkokColors.Ink else KkokColors.Gray400)
                    KkokText(stringResource(if (done) R.string.analysis_done else if (active) R.string.analysis_active else R.string.analysis_waiting),
                        style = KkokTypography.LabelMedium, color = if (active) KkokColors.Primary else KkokColors.Gray500)
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row {
                KkokText(stringResource(R.string.analysis_progress), Modifier.weight(1f), KkokTypography.BodyMedium, KkokColors.Gray600)
                KkokText("${state.percent}%", style = KkokTypography.LabelLarge, color = KkokColors.Primary)
            }
            ProgressTrack(state.percent, KkokColors.Primary, 10)
        }
    }
}

@Composable
internal fun AnalysisResultScreen(
    photo: PhotoImage,
    result: AnalysisResult,
    onBack: () -> Unit,
    onProtect: () -> Unit = {},
    batchPage: Int? = null,
    batchCount: Int = 0,
    onPreviousPage: () -> Unit = {},
    onNextPage: () -> Unit = {},
    onFinish: () -> Unit = onBack,
) {
    val risk = result.score?.let { if (it >= 70) ClueRisk.HIGH else if (it >= 40) ClueRisk.CAUTION else ClueRisk.LOW }
    // The analysis server rates the photo with a level, not a score: the level and the clue counts take its place.
    val level = result.level.takeIf { result.score == null && !result.isMock }
    val visibleClues = result.clues.filter { it.risk == ClueRisk.CAUTION || it.risk == ClueRisk.HIGH }
    // Low cues (weather, vegetation, generic signage) rarely narrow a location; they are counted, not listed.
    val lowClueCount = if (result.isMock) 0 else result.clues.count { it.risk == ClueRisk.LOW }
    AnalysisFrame(stringResource(R.string.result_title), onBack, showMockLabel = result.isMock, footer = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (batchPage != null && batchCount > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                AnalysisButton("이전 사진", Modifier.weight(1f), compact = true, enabled = batchPage > 0, onClick = onPreviousPage)
                KkokText("사진 ${batchPage + 1} / $batchCount", Modifier.weight(1f), KkokTypography.LabelLarge, KkokColors.Gray600)
                AnalysisButton("다음 사진", Modifier.weight(1f), compact = true, enabled = batchPage < batchCount - 1, onClick = onNextPage)
            }
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AnalysisButton(stringResource(R.string.result_finish), Modifier.weight(1f).fillMaxHeight(), compact = true, onClick = onFinish)
            AnalysisButton(stringResource(R.string.result_edit), Modifier.weight(1f).fillMaxHeight(), compact = true, primary = true, onClick = onProtect)
            }
        }
    }) {
        Column(Modifier.fillMaxWidth().background(KkokColors.White, RoundedCornerShape(28.dp)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (level != null) {
                KkokText(stringResource(R.string.result_level_title), style = KkokTypography.BodyMedium, color = KkokColors.Gray500)
                KkokText(stringResource(level.labelRes()), style = KkokTypography.Score, color = level.color())
                KkokText(result.riskCounts().summary(), style = KkokTypography.TitleMedium, color = KkokColors.Gray600)
                KkokText(stringResource(R.string.result_level_note), style = KkokTypography.BodySmall, color = KkokColors.Gray600)
            } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                KkokText(
                    stringResource(if (result.isMock) R.string.result_score_title else R.string.result_score_title_live),
                    Modifier.weight(1f), KkokTypography.BodyMedium, KkokColors.Gray500,
                )
                risk?.let { RiskBadge(it) }
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KkokText(
                    result.score?.toString() ?: stringResource(R.string.result_score_unassessed),
                    style = if (result.score == null) KkokTypography.TitleLarge else KkokTypography.Score,
                    color = risk?.color() ?: KkokColors.Gray600,
                )
                if (result.score != null) {
                    KkokText("/ 100", Modifier.padding(bottom = 6.dp), KkokTypography.TitleMedium, KkokColors.Gray400)
                }
            }
            if (result.score != null) {
                ProgressTrack(result.score, risk!!.color(), 12)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf(R.string.result_gauge_low, R.string.result_gauge_caution, R.string.result_gauge_high, R.string.result_gauge_max).forEach {
                        KkokText(stringResource(it), style = KkokTypography.LabelSmall, color = KkokColors.Gray500)
                    }
                }
            } else {
                KkokText(
                    stringResource(R.string.result_score_unassessed_note),
                    style = KkokTypography.BodySmall,
                    color = KkokColors.Gray600,
                )
            }
            }
            KkokText(
                if (!result.isMock && visibleClues.isEmpty()) stringResource(R.string.result_count_none_live)
                else stringResource(if (result.isMock) R.string.result_count else R.string.result_count_live, visibleClues.size),
                style = KkokTypography.TitleLarge,
            )
            if (lowClueCount > 0) {
                KkokText(
                    stringResource(R.string.result_low_excluded, lowClueCount),
                    style = KkokTypography.BodySmall, color = KkokColors.Gray600,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FigmaIcon(R.drawable.figma_info)
                KkokText(
                    stringResource(if (result.isMock) R.string.result_notice else R.string.result_notice_live),
                    style = KkokTypography.BodySmall, color = KkokColors.Gray500,
                )
            }
            if (result.isPartial) {
                KkokText(
                    stringResource(R.string.result_partial_notice),
                    style = KkokTypography.BodySmall,
                    color = KkokColors.Primary,
                )
            }
        }
        // Tapping a clue shows its areas alone on the photo; tapping it again shows every clue's.
        var focusedClueId by remember(result) { mutableStateOf<String?>(null) }
        PhotoPreview(photo, visibleClues, isMock = result.isMock, focusedClueId = focusedClueId)
        KkokText(stringResource(if (result.isMock) R.string.result_risks else R.string.result_risks_live), style = KkokTypography.TitleLarge)
        if (visibleClues.isEmpty()) {
            KkokText("주의 또는 높음으로 분류된 단서가 없어요.", color = KkokColors.Gray600)
        }
        visibleClues.forEachIndexed { index, clue ->
            val clueColor = clue.risk?.color() ?: KkokColors.Gray500
            val clueTextColor = clue.risk?.textColor() ?: KkokColors.White
            val focused = clue.id == focusedClueId
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(KkokColors.White)
                .then(if (focused) Modifier.border(2.dp, clueColor, RoundedCornerShape(20.dp)) else Modifier)
                .clickable(onClickLabel = if (focused) "모든 단서 보기" else "이 단서만 보기") {
                    focusedClueId = if (focused) null else clue.id
                }
                .semantics { selected = focused }.testTag("result-clue-${clue.id}").padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(26.dp).background(clueColor, CircleShape), contentAlignment = Alignment.Center) {
                    KkokText("${index + 1}", style = KkokTypography.LabelLarge, color = clueTextColor)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KkokText(clue.title, Modifier.weight(1f), KkokTypography.TitleMedium)
                        clue.risk?.let { RiskBadge(it) }
                    }
                    val category = when (clue.kind) {
                        ClueKind.TEXT -> R.string.result_text_category
                        ClueKind.BUILDING -> R.string.result_building_category
                        ClueKind.OBJECT -> R.string.result_object_category
                        ClueKind.METADATA -> R.string.result_metadata_category
                    }
                    KkokText(stringResource(category), style = KkokTypography.LabelMedium, color = KkokColors.Primary)
                    KkokText(clue.description, style = KkokTypography.BodySmall, color = KkokColors.Gray600)
                }
            }
        }
    }
}

@Composable
internal fun AnalysisFailureScreen(
    onRetry: () -> Unit, onBack: () -> Unit, onHome: () -> Unit,
    batchPage: Int? = null, batchCount: Int = 0,
    onPreviousPage: () -> Unit = {}, onNextPage: () -> Unit = {},
) {
    AnalysisFrame(stringResource(R.string.analysis_title), onBack, footer = {
        if (batchPage != null && batchCount > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            AnalysisButton("이전 사진", Modifier.weight(1f), compact = true, enabled = batchPage > 0, onClick = onPreviousPage)
            KkokText("사진 ${batchPage + 1} / $batchCount", Modifier.weight(1f), KkokTypography.LabelLarge, KkokColors.Gray600)
            AnalysisButton("다음 사진", Modifier.weight(1f), compact = true, enabled = batchPage < batchCount - 1, onClick = onNextPage)
        }
        AnalysisButton(stringResource(R.string.analysis_retry), primary = true, onClick = onRetry)
        AnalysisButton(stringResource(R.string.analysis_home), onClick = onHome)
    }) {
        Column(Modifier.fillMaxWidth().heightIn(min = 440.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)) {
            FigmaIcon(R.drawable.figma_sad_mascot)
            KkokText(stringResource(R.string.analysis_failure_title), style = KkokTypography.HeadlineSmall.copy(textAlign = TextAlign.Center))
            KkokText(stringResource(R.string.analysis_failure_description), style = KkokTypography.BodyMedium.copy(textAlign = TextAlign.Center),
                color = KkokColors.Gray600)
        }
    }
}
