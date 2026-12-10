package com.kkokkkok.android.ui.snscheck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import com.kkokkkok.android.R
import com.kkokkkok.android.snscheck.CrossCombination
import com.kkokkkok.android.snscheck.CrossWarning
import com.kkokkkok.android.snscheck.SnsPostPreview
import com.kkokkkok.android.ui.design.FigmaIcon
import com.kkokkkok.android.ui.design.KkokColors
import com.kkokkkok.android.ui.design.KkokText
import com.kkokkkok.android.ui.design.KkokTypography

/**
 * "한 장씩 고쳐도 남는 위험" (design 2026-12-10): per group, "한 장씩 고치면 [몇 곳] → 함께 보면 [지점 하나]", the group's
 * photos once, one row per clue combination with why it narrows, and one map-count line.
 *
 * Left out on purpose: the per-group intro sentence (one guide line for the card instead), the photos repeated per
 * combination, the "places" combination as a row (its sentence becomes the map line), the map sentences in each
 * combination's detail (only used when there is no "places" item), a trailing "(…)" note and the trailing " 조합".
 */
@Composable
internal fun CrossWarningCard(
    warnings: List<CrossWarning>,
    groupLabelOf: (String) -> String?,
    posts: List<SnsPostPreview>,
) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(KkokColors.White).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(KkokColors.High.copy(alpha = .15f)), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.figma_layers), null, Modifier.size(16.dp), colorFilter = ColorFilter.tint(KkokColors.High))
            }
            KkokText("한 장씩 고쳐도 남는 위험", Modifier.weight(1f).semantics { heading() }, KkokTypography.TitleMedium, KkokColors.Ink)
            KkokText("그룹 ${warnings.size}개", style = KkokTypography.LabelMedium, color = KkokColors.Gray500)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            listOf("아래 사진들은 따로 고치면 부족해요.", "함께 보면 위치가 다시 좁혀지니 같이 고쳐 주세요.")
                .forEach { KkokText(keepAll(it), style = KkokTypography.BodySmall, color = KkokColors.Gray600) }
        }
        warnings.forEachIndexed { index, warning ->
            if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(KkokColors.Gray100))
            CrossWarningBody(warning, groupLabelOf(warning.groupId), posts)
        }
    }
}

/** Shared by the result screen and the group detail screen; without [groupLabel] (group detail) the badge is left out. */
@Composable
internal fun CrossWarningBody(warning: CrossWarning, groupLabel: String?, posts: List<SnsPostPreview>) {
    val combos = warning.combinations.filter { it.kind != "places" }
    val photos = warning.combinations.flatMap { it.assetIds }.distinct().mapNotNull { id -> posts.firstOrNull { it.id == id } }
    val mapLine = crossMapLine(warning)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (groupLabel != null) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(KkokColors.High), contentAlignment = Alignment.Center) {
                    KkokText(groupLabel, style = KkokTypography.LabelLarge, color = KkokColors.White)
                }
            }
            RangeFlow(after = warning.unitAfterEdits, together = warning.unitReadTogether)
        }
        if (photos.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            photos.take(5).forEach { PostThumb(it, 40.dp, 10.dp) }
            if (photos.size > 5) KkokText("+${photos.size - 5}", style = KkokTypography.LabelLarge, color = KkokColors.Gray500)
        }
        if (combos.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            combos.forEach { CombinationRow(it) }
        }
        if (!mapLine.isNullOrBlank()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.padding(top = 1.dp).size(14.dp), contentAlignment = Alignment.Center) { FigmaIcon(R.drawable.figma_reason_map, Modifier.size(14.dp)) }
            KkokText(keepAll(mapLine), Modifier.weight(1f), KkokTypography.BodySmall, KkokColors.Gray500)
        }
    }
}

@Composable
private fun RangeFlow(after: String, together: String) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            KkokText("한 장씩 고치면", style = KkokTypography.LabelSmall, color = KkokColors.Gray500)
            RangeChip(after, strong = false)
        }
        Arrow(Modifier.padding(bottom = 4.dp).size(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            KkokText("함께 보면", style = KkokTypography.LabelSmall, color = KkokColors.Gray500)
            RangeChip(together, strong = together == "지점 하나")
        }
    }
}

@Composable
private fun RangeChip(text: String, strong: Boolean) {
    KkokText(
        text,
        Modifier.clip(CircleShape).background(if (strong) KkokColors.High else KkokColors.Gray100).padding(horizontal = 10.dp, vertical = 3.dp),
        KkokTypography.LabelLarge,
        if (strong) KkokColors.White else KkokColors.Gray600,
    )
}

/** Right arrow, Gray400. */
@Composable
private fun Arrow(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height; val stroke = 1.8.dp.toPx()
        drawLine(KkokColors.Gray400, Offset(w * .18f, h * .5f), Offset(w * .82f, h * .5f), stroke, StrokeCap.Round)
        drawLine(KkokColors.Gray400, Offset(w * .55f, h * .25f), Offset(w * .82f, h * .5f), stroke, StrokeCap.Round)
        drawLine(KkokColors.Gray400, Offset(w * .55f, h * .75f), Offset(w * .82f, h * .5f), stroke, StrokeCap.Round)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CombinationRow(combo: CrossCombination) {
    val tokens = combinationTokens(combo)
    val why = combo.detail.firstOrNull()
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.size(24.dp).clip(CircleShape).background(KkokColors.White).border(1.dp, KkokColors.Gray200, CircleShape),
            contentAlignment = Alignment.Center,
        ) { FigmaIcon(R.drawable.figma_link, Modifier.size(13.dp)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    tokens.forEach { token ->
                        BasicText(tokenText(token), style = KkokTypography.LabelLarge.copy(color = KkokColors.Gray600), softWrap = false)
                    }
                }
                if (combo.assetIds.isNotEmpty()) {
                    KkokText("사진 ${combo.assetIds.size}장", Modifier.padding(top = 2.dp), KkokTypography.LabelSmall, KkokColors.Gray500)
                }
            }
            if (!why.isNullOrBlank()) KkokText(keepAll(why), style = KkokTypography.BodySmall, color = KkokColors.Gray600)
        }
    }
}

/** "A + B 조합" → ["A", "+ B"]; the first line of [CrossCombination.label] when the server gave no name. */
internal fun combinationTokens(combo: CrossCombination): List<String> =
    combo.name.ifBlank { combo.label.lineSequence().firstOrNull().orEmpty() }
        .trim().removeSuffix("조합").trim()
        .split(" + ").map(String::trim).filter(String::isNotBlank)
        .mapIndexed { index, token -> if (index == 0) token else "+ $token" }

/** The "places" item's sentence, or else the first map sentence among the combinations; without a trailing "(…)" note. */
internal fun crossMapLine(warning: CrossWarning): String? =
    (warning.combinations.firstOrNull { it.kind == "places" }?.detail?.firstOrNull()
        ?: warning.combinations.filter { it.kind != "places" }.flatMap { it.detail.drop(1) }.firstOrNull())
        ?.let(::stripTrailingNote)

/** Drops only a note in brackets at the very end: "…320곳이에요. (사진에 지역 단서가 없어 …)" → "…320곳이에요." */
internal fun stripTrailingNote(text: String): String = text.replace(Regex("\\s*\\([^()]*\\)\\s*$"), "").trim()

/** Quoted words in Ink and a leading "+" in Gray400; the rest keeps the style's Gray600. */
private fun tokenText(token: String): AnnotatedString = buildAnnotatedString {
    append(token)
    Regex("'[^']+'").findAll(token).forEach { addStyle(SpanStyle(color = KkokColors.Ink), it.range.first, it.range.last + 1) }
    if (token.startsWith("+")) addStyle(SpanStyle(color = KkokColors.Gray400), 0, 1)
}

/** Lines break only at spaces: a WORD JOINER (U+2060) between the letters of each word keeps Korean words whole. */
internal fun keepAll(text: String): String =
    text.split(' ').joinToString(" ") { word -> word.codePoints().toArray().joinToString("⁠") { String(Character.toChars(it)) } }
