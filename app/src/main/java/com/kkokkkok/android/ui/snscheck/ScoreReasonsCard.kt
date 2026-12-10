package com.kkokkkok.android.ui.snscheck

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kkokkkok.android.R
import com.kkokkkok.android.snscheck.ScoreClue
import com.kkokkkok.android.snscheck.ScoreReasonSummary
import com.kkokkkok.android.snscheck.parseScoreReasons
import com.kkokkkok.android.ui.design.FigmaIcon
import com.kkokkkok.android.ui.design.KkokColors
import com.kkokkkok.android.ui.design.KkokText
import com.kkokkkok.android.ui.design.KkokTypography

/**
 * "이 점수가 나온 이유" as a timeline (design 2026-12-10): one dot per place clue, the conclusion as the last pin.
 * By design, sentences that are neither (repeats, excluded photos, map counts, "진행 중") are not shown, and the card
 * is left out when nothing is left. The shared [ResultCard] stays as it is.
 */
@Composable
internal fun ScoreReasonsCard(reasons: List<String>) {
    val parsed = remember(reasons) { parseScoreReasons(reasons) }
    if (parsed.clues.isEmpty() && parsed.summary == null) return
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(KkokColors.White).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(KkokColors.Secondary), contentAlignment = Alignment.Center) {
                FigmaIcon(R.drawable.figma_reason_bulb, Modifier.size(16.dp))
            }
            KkokText("이 점수가 나온 이유", Modifier.weight(1f).semantics { heading() }, KkokTypography.TitleMedium)
            if (parsed.clues.isNotEmpty()) {
                KkokText("단서 ${parsed.clues.size}개", style = KkokTypography.LabelMedium, color = KkokColors.Gray500)
            }
        }
        Column {
            parsed.clues.forEachIndexed { index, clue ->
                ClueNode(clue, showLine = index < parsed.clues.lastIndex || parsed.summary != null)
            }
            parsed.summary?.let { ConclusionNode(it) }
        }
    }
}

/** Left rail 22dp wide: the marker, then a 2dp Gray200 line down to the next node; 12dp to the content. */
@Composable
private fun TimelineRow(
    marker: @Composable () -> Unit,
    topSpace: Dp,
    showLine: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.width(22.dp).fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (topSpace > 0.dp) Spacer(Modifier.height(topSpace))
            marker()
            if (showLine) Box(Modifier.width(2.dp).weight(1f).background(KkokColors.Gray200))
        }
        Column(
            Modifier.weight(1f).padding(bottom = if (showLine) 16.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            content = content,
        )
    }
}

@Composable
private fun ClueNode(clue: ScoreClue, showLine: Boolean) {
    val color = if (clue.identifies) KkokColors.High else KkokColors.Point
    val outcome = if (clue.identifies) "장소 특정" else "몇 곳으로 좁혀짐"
    val words = wordsLine(clue)
    TimelineRow(
        marker = { Box(Modifier.size(12.dp).clip(CircleShape).background(color).border(2.dp, KkokColors.White, CircleShape)) },
        topSpace = 2.dp,
        showLine = showLine,
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "${clue.place}, $outcome, $words" },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KkokText(clue.place, Modifier.weight(1f), KkokTypography.TitleMedium, KkokColors.Ink)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                KkokText(outcome, style = KkokTypography.LabelLarge, color = KkokColors.Gray600)
            }
        }
        // A cue named by its own wording ("조명 켜진 돔 건물") would only repeat the title.
        if (words != clue.place) {
            BasicText(highlightQuoted(words), style = KkokTypography.BodyMedium.copy(lineBreak = LineBreak.Simple, color = KkokColors.Gray600))
        }
    }
}

@Composable
private fun ConclusionNode(summary: ScoreReasonSummary) {
    TimelineRow(
        marker = {
            Box(Modifier.size(22.dp).clip(CircleShape).background(KkokColors.Primary), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.figma_location_pin), null, Modifier.size(13.dp),
                    colorFilter = ColorFilter.tint(KkokColors.White))
            }
        },
        topSpace = 0.dp,
        showLine = false,
    ) {
        KkokText(summary.head, style = KkokTypography.TitleMedium, color = KkokColors.Primary)
        summary.sub?.let {
            KkokText(it, style = KkokTypography.BodyMedium.copy(lineBreak = LineBreak.Simple), color = KkokColors.Gray600)
        }
    }
}

/**
 * `'ROOT HAUS' 글자`, `'메티스트' + 'PIZZA WAY' 글자 조합`. A clue that is not text (e.g. "간판 단서(편의점)") is written
 * as the server named it, without quotes.
 */
internal fun wordsLine(clue: ScoreClue): String {
    val combined = if (clue.words.size > 1) " 조합" else ""
    return if (clue.words.isNotEmpty() && clue.words.all { it.suffix == "글자" }) {
        clue.words.joinToString(" + ") { "'${it.text}'" } + " 글자" + combined
    } else {
        clue.words.joinToString(" + ") { word -> word.suffix?.let { "'${word.text}' $it" } ?: word.text } + combined
    }
}

/** The quoted words in Ink, the rest in the paragraph's grey. */
private fun highlightQuoted(text: String): AnnotatedString = buildAnnotatedString {
    append(text)
    Regex("'[^']+'").findAll(text).forEach { addStyle(SpanStyle(color = KkokColors.Ink), it.range.first, it.range.last + 1) }
}
