package com.kkokkkok.android.snscheck

/**
 * A short noun for a cue that has no card wording (`display.title`). Its title is then the rule sheet row the
 * analysis judged it by ("멀리 작게 보이는 랜드마크 하나"), the detector's English category on records from before
 * the rule step ("Bridge Structures"), or the read letters ("'ROOT HAUS' 글자"). Group titles and the shared cue
 * chips show two or more of these side by side, so each is cut to a few words.
 */
fun shortCueName(title: String): String {
    val trimmed = title.trim()
    WRITING.matchEntire(trimmed)?.let { match ->
        val text = match.groupValues[1].trim()
        return "'${if (text.length > MAX_WRITING) text.take(MAX_WRITING).trimEnd() + "…" else text}' 글자"
    }
    RULE_ROWS.firstOrNull { (start, _) -> trimmed.startsWith(start) }?.let { return it.second }
    if (!HANGUL.containsMatchIn(trimmed)) {
        val lower = trimmed.lowercase()
        ENGLISH_CATEGORIES.firstOrNull { (pattern, _) -> pattern.containsMatchIn(lower) }?.let { return it.second }
        return "기타 단서"
    }
    return trimmed.replace(PARENTHESES, "").trim().ifBlank { trimmed }
}

private const val MAX_WRITING = 12
private val WRITING = Regex("^'(.+)' 글자$")
private val HANGUL = Regex("[가-힣]")
private val PARENTHESES = Regex("\\s*\\([^)]*\\)")

/** The rows of the rule sheet (kkokkkok-rules, section 2), by how each starts, and what to call a cue judged by it. */
private val RULE_ROWS = listOf(
    "비체인 상호 전체가 읽힘" to "개인 상호 간판",
    "건물명, 아파트 단지명" to "건물·단지 이름",
    "주소판, 번지판" to "주소판",
    "지하철역명, 정류장명" to "역·정류장 이름",
    "학교, 교회, 병원 등 기관명" to "기관 이름",
    "흔한 이름의 상호" to "흔한 상호",
    "고유명이 일부만 읽힘" to "일부만 읽힌 이름",
    "도로명판만 있고" to "도로명판",
    "단지명 없는 아파트 동 번호" to "아파트 동 번호",
    "버스 노선 번호만" to "버스 노선 번호",
    "널리 알려진 랜드마크" to "랜드마크",
    "유일해 보이는 벽화" to "벽화·조형물",
    "특징적이지만 비슷한 것이" to "특징적인 외관",
    "표준 설계로 반복되는 구조물" to "표준형 구조물",
    "지점명이 함께 읽힘" to "체인 지점명",
    "매장 수가 적은 브랜드" to "소규모 체인",
    "전국 규모 브랜드" to "전국 체인",
    "공공기관·교통 운영사 로고" to "기관·교통 로고",
    "랜드마크가 크게" to "랜드마크 조망",
    "특징적인 산·강·해안선" to "산·강 윤곽",
    "멀리 작게 보이는 랜드마크" to "먼 랜드마크",
    "특징 없는 스카이라인" to "스카이라인",
    "높은 층 시점" to "높은 층 시점",
    "언어·문자, 도로 표시" to "지역 공통 양식",
    "매우 특이한 지형" to "특이한 지형",
    "특정 기후의 식생" to "식생·지형",
    "다른 단서를 종합한 추정 위치" to "추정 위치",
)

/** The detector's English categories, by the first word that matches; the more specific words come first. */
private val ENGLISH_CATEGORIES = listOf(
    Regex("landmark") to "랜드마크 건물", Regex("skyline|high-?rise") to "고층 건물", Regex("bridge|elevated") to "다리",
    Regex("embankment") to "제방", Regex("waterway|stream|river|water") to "하천·물가", Regex("sculpture|public art") to "조형물",
    Regex("flag") to "국기", Regex("phone") to "전화번호", Regex("opening hours|operating hours|operating notice") to "영업 안내",
    Regex("menu|price|currency") to "메뉴·가격", Regex("brand|franchise|chain|business name") to "상호·브랜드",
    Regex("financial") to "금융기관 간판", Regex("traffic|speed limit|road sign|directional|wayfinding|distance") to "교통 표지",
    Regex("enforcement|warning") to "경고 안내문", Regex("sign|banner|poster|notice|sticker|pictogram") to "간판·게시물",
    Regex("language|script|text") to "글자·언어", Regex("building number|numeric") to "건물 번호",
    Regex("storefront|facade|architecture|building") to "건물 외관", Regex("interior") to "실내 모습",
    Regex("vegetation|plant|tree") to "식생", Regex("wildlife|animal") to "동물", Regex("vehicle|transport|bus|car") to "차량",
    Regex("path|cycling|walking|pedestrian") to "산책로·자전거길", Regex("pavement|paving|road|street|surface|marking|ground") to "도로·바닥",
    Regex("furniture|utility|infrastructure|safety") to "거리 시설물", Regex("lighting|time of day|shadow") to "조명·시간대",
    Regex("weather|season|climate") to "날씨·계절", Regex("clothing") to "옷차림",
    Regex("food|cuisine|produce|packaging|stall|vendor|market") to "음식·시장", Regex("terrain|topograph") to "지형",
    Regex("location estimate|likely location") to "추정 위치", Regex("communit") to "동네 시설",
    Regex("cultur|media|decoration|product|appliance") to "생활 단서", Regex("urban|setting|layout|density") to "도시 환경",
)
