package com.kkokkkok.android.snscheck

/**
 * Splits the score's reason sentences (`reasons`, plain Korean text from the score service) into the parts the
 * "이 점수가 나온 이유" card draws. The service sends no structure, so this reads its sentence templates:
 *
 * - `'<장소>'의 <단서>(으)로 장소를 특정할 수 있고, …` → one [ScoreClue] per place
 * - `모두 등록한 장소 500m 안이라 함께 보면 생활권이 좁혀질 수 있어요.` → the [ScoreReasonSummary] box
 * - anything else (repeats, "진행 중", excluded photos, map counts) → a note, unchanged
 *
 * A sentence it cannot read is never dropped: it falls through to the notes as the server wrote it.
 */
data class ScoreClue(
    val place: String,
    val words: List<ClueWord>,
    val identifies: Boolean,
)

/** One part of a clue label: `'ROOT HAUS' 글자` is text "ROOT HAUS" with suffix "글자"; other cues have no suffix. */
data class ClueWord(val text: String, val suffix: String? = null)

data class ScoreReasonSummary(val head: String, val sub: String?)

data class ScoreReasonNote(val text: String, val pending: Boolean)

data class ScoreReasons(
    val clues: List<ScoreClue>,
    val summary: ScoreReasonSummary?,
    val notes: List<ScoreReasonNote>,
)

private val ClueClause = Regex("^'([^']+)'의 (.+?)\\(으\\)로 (장소를 특정할 수 있|장소를 확인할 수 있|후보가 몇 곳으로 줄)")
private val QuotedWord = Regex("^'([^']+)'\\s*(\\S+)?$")

fun parseScoreReasons(reasons: List<String>): ScoreReasons {
    val clues = mutableListOf<ScoreClue>()
    var summary: ScoreReasonSummary? = null
    val notes = mutableListOf<ScoreReasonNote>()
    for (reason in reasons) {
        val leftover = mutableListOf<String>()
        for (sentence in splitOutsideQuotes(reason.trim(), ". ", keep = ".")) {
            // Only a sentence that starts with a quoted place is a chain of clue clauses.
            val clauses = if (sentence.startsWith("'")) splitOutsideQuotes(sentence, "고, ", keep = "고") else listOf(sentence)
            val parsed = clauses.map { ClueClause.find(it) }
            if (parsed.all { it != null }) {
                parsed.forEach { match ->
                    val (place, label, outcome) = match!!.destructured
                    clues += ScoreClue(place, clueWords(label), identifies = !outcome.startsWith("후보"))
                }
                continue
            }
            val split = sentence.indexOf("이라 ")
            if (summary == null && split > 0 && sentence.startsWith("모두 등록한 장소")) {
                summary = ScoreReasonSummary(
                    head = sentence.substring(0, split) + "이에요",
                    sub = sentence.substring(split + 3).trim().ifBlank { null },
                )
            } else leftover += sentence
        }
        if (leftover.isNotEmpty()) {
            val text = leftover.joinToString(" ")
            notes += ScoreReasonNote(text, pending = "진행 중" in text)
        }
    }
    return ScoreReasons(clues, summary, notes)
}

/** `'메티스트' 글자 + 'PIZZA WAY' 글자 조합` → two words; a trailing "조합" or "(검증 전)" is dropped. */
private fun clueWords(label: String): List<ClueWord> =
    splitOutsideQuotes(label.removeSuffix("(검증 전)").trim().removeSuffix(" 조합"), " + ", keep = "")
        .map { part ->
            QuotedWord.find(part.trim())?.let { ClueWord(it.groupValues[1], it.groupValues[2].ifBlank { null }) }
                ?: ClueWord(part.trim())
        }
        .filter { it.text.isNotBlank() }

/** Splits on [separator] outside single quotes, so a sign like 'CAFE. CO' stays whole; [keep] stays on the left part. */
private fun splitOutsideQuotes(text: String, separator: String, keep: String): List<String> {
    val parts = mutableListOf<String>()
    var quoted = false
    var start = 0
    var i = 0
    while (i < text.length) {
        if (text[i] == '\'') quoted = !quoted
        if (!quoted && text.startsWith(separator, i)) {
            parts += text.substring(start, i) + keep
            i += separator.length
            start = i
            continue
        }
        i++
    }
    parts += text.substring(start)
    return parts.map(String::trim).filter(String::isNotEmpty)
}
