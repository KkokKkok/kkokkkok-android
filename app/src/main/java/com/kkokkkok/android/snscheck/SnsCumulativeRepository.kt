package com.kkokkkok.android.snscheck

import com.kkokkkok.android.protection.ProtectionSource
import com.kkokkkok.android.protection.hasEditableClues
import android.content.Context
import android.net.Uri
import androidx.annotation.DrawableRes
import com.kkokkkok.android.analysis.ClueRisk
import com.kkokkkok.android.location.GeoPoint
import com.kkokkkok.android.network.InstallationIdentity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

data class SnsPlaceOption(
    val id: String,
    val name: String,
    val detail: String,
    val metadata: String,
    val kind: SnsPlaceKind,
    val radiusMeters: Int = 300,
    val address: String = "",
    /** The place's own point; the server gives it in login mode only. */
    val center: GeoPoint? = null,
)

enum class SnsPlaceKind { HOME, SCHOOL, OTHER }
enum class SnsPostPeriod { RECENT, THIS_YEAR }

data class SnsPostPreview(
    val id: String,
    @param:DrawableRes val thumbnail: Int = android.R.drawable.ic_menu_gallery,
    val period: SnsPostPeriod = SnsPostPeriod.THIS_YEAR,
    val initiallySelected: Boolean = false,
    val imageUri: Uri? = null,
    val title: String = "사진",
    val locationStatus: String = "unavailable",
    val createdAt: String = "",
    val capturedAt: String = "",
) {
    /** No EXIF GPS and no location entered yet: the user has to pick the capture address. */
    val needsManualLocation get() = locationStatus != "available" && locationStatus != "manual"
    /** Capture day the server knows (EXIF or entered before); null when unknown. */
    val capturedDate: LocalDate? get() = capturedAt.takeIf { it.length >= 10 }
        ?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
    /** No known capture date: the user has to pick one. */
    val needsManualDate get() = capturedDate == null
}

/** What the user entered for a saved photo missing its EXIF location and/or date. */
data class ManualCapture(
    /** Address text in the search field; only shown, never sent. */
    val address: String = "",
    /** Set when the user picks a search result; typing again clears it. */
    val point: GeoPoint? = null,
    val date: LocalDate? = null,
)

data class SnsExposureCue(val id: String, val title: String, val postCount: Int, val detail: String = "")
data class CumulativeGroupSummary(
    val id: String,
    val name: String,
    val photoCount: Int,
    val independentPhotoCount: Int,
    val visitDays: Int,
    val distanceBand: String,
    val evidence: List<String>,
    val assetIds: List<String> = emptyList(),
    /** The riskiest cue in the group, from the cue strengths the run reports. */
    val risk: ClueRisk? = null,
    /** Cue titles by how many photos show them, most first. */
    val cueTitles: List<GroupCue> = emptyList(),
    /** Photos in the group that show at least one cue. */
    val cueAssetIds: Set<String> = emptySet(),
    /** Where the group is; the server gives it in login mode only. */
    val map: GroupMap? = null,
    /** How far from its centre the run let the group's photos be. */
    val radiusMeters: Int = 100,
    /** Photos of the group the run found to show the same background (the run's same-spot check), one list per set. */
    val sameSpotSets: List<List<String>> = emptyList(),
    /** Combinations across the group's photos that the run counted on the map. */
    val mapCombinations: List<MapCombination> = emptyList(),
)

/**
 * A combination of things the photos show, counted on the map: [count] spots in [area] hold all of them
 * ([upperBound]: at most that many). [steps] is what was left after each thing was added, in the order counted.
 */
data class MapCombination(
    val members: List<String>,
    val assetIds: List<String>,
    val count: Int,
    val area: String,
    val upperBound: Boolean,
    val steps: List<MapStep> = emptyList(),
)

data class MapStep(val label: String, val count: Int)

data class GroupCue(val title: String, val photoCount: Int)

/** A group's centre, its distance to the place and where its photos were taken. */
data class GroupMap(val center: GeoPoint, val distanceMeters: Int, val photos: List<GeoPoint>)

/** "꼭 보호 편집이 필요한 사진": the few photos whose editing lowers the score most. */
data class ProtectionPriority(val scoreBefore: Int, val scoreAfter: Int, val photos: List<PriorityPhoto>)

data class PriorityPhoto(
    val assetId: String,
    val groupId: String,
    /** This photo's part of the drop when all the photos are edited, in whole points. */
    val scoreReduction: Int,
    /** The same before rounding: near 100 a photo's part can be under a point. */
    val scoreReductionExact: Double,
    val topCueTitle: String,
    val cueCount: Int,
    val risk: ClueRisk?,
)

/**
 * What the run's same-spot check found over all groups: photos taken close together whose backgrounds
 * an image-matching model (ALIKED + LightGlue, no language model) found to be the same.
 * [partial]: the run ran out of time; running again adds the rest.
 */
data class SameSpotSummary(val setCount: Int, val photoCount: Int, val partial: Boolean, val sets: List<List<String>> = emptyList())

/** One step of the score service's edit order: what to erase and what it changes, as a sentence. */
data class EditSuggestion(val text: String, val warning: String = "")

/** A group that edits made photo by photo leave narrowed, because photos read together still give it away. */
data class CrossWarning(
    val groupId: String,
    val unitAfterEdits: String,
    val unitReadTogether: String,
    val combinations: List<CrossCombination>,
)

/**
 * One combination that narrows the group again. [kind] is "combination" (clues across photos) or "places" (every kind
 * of place the photos show, counted on the map); [name] names it, [detail] says why it narrows and what the map count
 * found; [label] is name and detail as one text.
 */
data class CrossCombination(
    val label: String,
    val assetIds: List<String>,
    val kind: String = "combination",
    val name: String = "",
    val detail: List<String> = emptyList(),
)

data class SnsExposureResult(
    val sampleScore: Int?,
    val sampleRiskLabel: String,
    val selectedPostCount: Int,
    val cues: List<SnsExposureCue>,
    val posts: List<SnsPostPreview>,
    val isMock: Boolean,
    val algorithmVersion: String,
    val scoreStatus: String,
    val notice: String,
    val groups: List<CumulativeGroupSummary> = emptyList(),
    val excluded: List<String> = emptyList(),
    val priority: ProtectionPriority? = null,
    /** Why the score is what it is, as sentences (score service only). */
    val reasons: List<String> = emptyList(),
    /** The edit order the score service suggests (score service only). */
    val edits: List<EditSuggestion> = emptyList(),
    val crossWarnings: List<CrossWarning> = emptyList(),
    /** Null when the run made no same-spot check or it found nothing. */
    val sameSpot: SameSpotSummary? = null,
)

interface SnsCumulativeRepository {
    suspend fun getProtectionSources(posts: List<SnsPostPreview>): List<ProtectionSource> = emptyList()
    suspend fun getPlaceOptions(): List<SnsPlaceOption>
    suspend fun getPostPreviews(placeId: String): List<SnsPostPreview>
    suspend fun getLinkedAssetIds(placeId: String): Set<String>
    /** "이 장소 아님": the photos are no longer linked to the place. */
    suspend fun unlinkAssets(placeId: String, assetIds: Collection<String>) {}
    suspend fun getExposureResult(
        placeId: String,
        selectedPostIds: Set<String>,
        manualCaptures: Map<String, ManualCapture>,
    ): SnsExposureResult
}

/** Uses saved photos, their latest single-analysis results, and the provisional cumulative API. */
class BackendSnsCumulativeRepository(
    context: Context,
    baseUrl: String,
) : SnsCumulativeRepository {
    private val appContext = context.applicationContext
    private val baseUrl = baseUrl.trimEnd('/')
    private val identity = InstallationIdentity(appContext)
    private val previewCache = File(appContext.cacheDir, "cumulative-previews")

    override suspend fun getPlaceOptions(): List<SnsPlaceOption> = withContext(Dispatchers.IO) {
        val places = getArray("/api/places")
        (0 until places.length()).mapNotNull { index ->
            val place = places.optJSONObject(index) ?: return@mapNotNull null
            val category = place.optString("category")
            val radius = place.optInt("radiusMeters", 300)
            SnsPlaceOption(
                id = place.optString("placeId"),
                name = place.optString("name"),
                detail = "보호 반경 ${if (radius == 1_000) "1km" else "${radius}m"}",
                metadata = "등록한 민감 장소",
                kind = when (category) {
                    "home" -> SnsPlaceKind.HOME
                    "school" -> SnsPlaceKind.SCHOOL
                    else -> SnsPlaceKind.OTHER
                },
                radiusMeters = radius,
                address = if (place.isNull("address")) "" else place.optString("address"),
                center = place.geoPoint(),
            )
        }
    }

    override suspend fun getPostPreviews(placeId: String): List<SnsPostPreview> = withContext(Dispatchers.IO) {
        val assets = getArray("/api/assets")
        buildList {
            for (index in 0 until assets.length()) {
                val asset = assets.optJSONObject(index) ?: continue
                if (asset.optString("assetRole", "original") != "original") continue
                if (asset.optBoolean("mock", false)) continue
                val id = asset.optString("assetId").takeIf(String::isNotBlank) ?: continue
                val createdAt = asset.optString("createdAt")
                val image = runCatching { cachePhoto(id) }.getOrNull()
                val labels = asset.optJSONArray("labels").stringItems()
                add(SnsPostPreview(
                    id = id,
                period = if (runCatching { java.time.Instant.parse(createdAt).isAfter(java.time.Instant.now().minusSeconds(90L * 24 * 60 * 60)) }.getOrDefault(false)) SnsPostPeriod.RECENT else SnsPostPeriod.THIS_YEAR,
                    imageUri = image,
                    title = labels.firstOrNull() ?: "저장된 사진",
                    locationStatus = asset.optString("locationStatus", "unavailable"),
                    createdAt = createdAt,
                    capturedAt = if (asset.isNull("capturedAt")) "" else asset.optString("capturedAt"),
                ))
            }
        }
    }

    override suspend fun getProtectionSources(posts: List<SnsPostPreview>): List<ProtectionSource> = withContext(Dispatchers.IO) {
        buildList {
            for (post in posts.distinctBy { it.id }) {
                val rows = getArray("/api/inspections?assetId=${post.id}")
                val completed = rows.objects().firstOrNull { it.optString("status") == "completed" } ?: continue
                val connection = openConnection("/api/inspections/${completed.getString("inspectionId")}", false)
                val json = try { JSONObject(readResponse(connection)) } finally { connection.disconnect() }
                val result = (com.kkokkkok.android.analysis.parseInspectionState(json)
                    as? com.kkokkkok.android.analysis.AnalysisState.Completed)?.result ?: continue
                if (result.hasEditableClues()) add(ProtectionSource(post.id, cachePhoto(post.id), result))
            }
        }
    }

    override suspend fun getLinkedAssetIds(placeId: String): Set<String> = withContext(Dispatchers.IO) {
        val assets = getArray("/api/places/$placeId/assets")
        (0 until assets.length()).mapNotNull { assets.optJSONObject(it)?.optString("assetId")?.takeIf(String::isNotBlank) }.toSet()
    }

    override suspend fun unlinkAssets(placeId: String, assetIds: Collection<String>) = withContext(Dispatchers.IO) {
        for (id in assetIds) {
            val connection = openConnection("/api/places/$placeId/assets/$id", installationScoped = true, method = "DELETE")
            try {
                val code = com.kkokkkok.android.pilot.PilotCredentials.responseCode(connection)
                if (code !in 200..299 && code != 404) throw IOException("장소 연결을 풀지 못했어요.")
            } finally { connection.disconnect() }
        }
    }

    override suspend fun getExposureResult(
        placeId: String,
        selectedPostIds: Set<String>,
        manualCaptures: Map<String, ManualCapture>,
    ): SnsExposureResult = withContext(Dispatchers.IO) {
        if (selectedPostIds.isEmpty()) throw IOException("사진을 한 장 이상 선택해 주세요.")
        val allPhotos = getPostPreviews(placeId)
        val selected = allPhotos.filter { it.id in selectedPostIds }
        for (photo in selected) {
            val manual = manualCaptures[photo.id]
            if (photo.needsManualLocation) {
                // Only the point of the address the user picked is sent; the address text stays on the device.
                val point = manual?.point ?: throw IOException("${photo.title}: 촬영 주소를 검색해 골라 주세요.")
                requestJson("/api/assets/${photo.id}/capture-location", "PUT",
                    JSONObject().put("latitude", point.latitude).put("longitude", point.longitude).put("source", "manual"),
                    installationScoped = false)
            }
            // The date field is prefilled with the known date; it is sent only when missing or changed.
            val date = manual?.date
            if (photo.needsManualDate && date == null) throw IOException("${photo.title}: 촬영 날짜를 선택해 주세요.")
            if (date != null && date != photo.capturedDate) {
                requestJson("/api/assets/${photo.id}/captured-date", "PUT",
                    JSONObject().put("capturedDate", date.toString()), installationScoped = false)
            }
        }
        selectedPostIds.forEach { id ->
            requestJson("/api/places/$placeId/assets", "POST", JSONObject().put("assetId", id), installationScoped = true)
        }
        val response = requestJson("/api/cumulative-runs", "POST",
            JSONObject().put("placeId", placeId).put("assetIds", JSONArray(selectedPostIds.toList())), installationScoped = true)
        parseResult(response, selected)
    }

    internal fun parseResult(response: JSONObject, selected: List<SnsPostPreview>): SnsExposureResult =
        parseCumulativeResult(response, selected)

    private fun cachePhoto(assetId: String): Uri {
        previewCache.mkdirs()
        val target = File(previewCache, "$assetId.image")
        if (!target.isFile || target.length() == 0L) {
            val connection = openConnection("/api/assets/$assetId/content", installationScoped = false)
            try {
                if (com.kkokkkok.android.pilot.PilotCredentials.responseCode(connection) !in 200..299) throw IOException("사진을 불러오지 못했어요.")
                val temporary = File(previewCache, "$assetId.tmp")
                connection.inputStream.use { input -> temporary.outputStream().use(input::copyTo) }
                if (!temporary.renameTo(target)) {
                    temporary.copyTo(target, overwrite = true)
                    temporary.delete()
                }
            } finally { connection.disconnect() }
        }
        return Uri.fromFile(target)
    }

    private fun getArray(path: String): JSONArray {
        val connection = openConnection(path, installationScoped = path.startsWith("/api/places"))
        try { return JSONArray(readResponse(connection)) } finally { connection.disconnect() }
    }

    private fun requestJson(path: String, method: String, body: JSONObject, installationScoped: Boolean): JSONObject {
        val connection = openConnection(path, installationScoped, method)
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        connection.doOutput = true
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            return JSONObject(readResponse(connection))
        } finally { connection.disconnect() }
    }

    private fun openConnection(path: String, installationScoped: Boolean, method: String = "GET") =
        (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = if (path == "/api/cumulative-runs") 90_000 else 20_000
            com.kkokkkok.android.pilot.PilotCredentials.authorize(this)
            setRequestProperty("Accept", "application/json, image/*")
            if (installationScoped) setRequestProperty("X-Installation-Id", identity.get())
        }

    private fun readResponse(connection: HttpURLConnection): String {
        val code = com.kkokkkok.android.pilot.PilotCredentials.responseCode(connection)
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        if (code !in 200..299) {
            val message = runCatching { JSONObject(body).getJSONObject("error").getString("message") }.getOrNull()
            throw IOException(message ?: "누적 분석 서버와 통신하지 못했어요.")
        }
        return body
    }

}

/**
 * What to call one kind of cue. Writing keeps its letters ("'ROOT HAUS' 글자"); any other cue takes the Korean card
 * wording its photos' inspections gave it (`display.title`, the most common one), because its own title can be the
 * detector's English ("Commercial Signage"). Without any wording the title is kept.
 */
internal fun cueName(title: String, rows: List<JSONObject>): String {
    if (WRITING_TITLE.matches(title)) return shortCueName(title)
    return rows.mapNotNull { row -> row.optJSONObject("display")?.optString("title")?.trim()?.takeIf(String::isNotBlank) }
        .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: shortCueName(title)
}

private val WRITING_TITLE = Regex("^'.+' 글자$")

/** Parses a cumulative run; photos the run excluded drop out of [SnsExposureResult.posts]. */
internal fun parseCumulativeResult(response: JSONObject, selected: List<SnsPostPreview>): SnsExposureResult {
    val groups = response.optJSONArray("groups").objects().mapIndexed { index, group ->
        val evidence = group.optJSONArray("evidence").objects()
        // Rows of one kind of cue share a title; they are shown by the Korean card wording of their photos.
        val cueTitles = evidence.groupBy { it.optString("title") }.filterKeys(String::isNotBlank)
            .map { (title, rows) -> GroupCue(cueName(title, rows), rows.map { it.optString("assetId") }.distinct().size) }
            .sortedByDescending { it.photoCount }
        CumulativeGroupSummary(
            id = group.optString("groupId", "group-$index"),
            name = group.optString("name", "장소 묶음"),
            photoCount = group.optInt("photoCount"),
            independentPhotoCount = group.optInt("independentPhotoCount"),
            visitDays = group.optInt("visitDays"),
            distanceBand = group.optString("placeDistanceBand"),
            evidence = evidence.map { it.optString("title") }.distinct()
                .map { title -> cueName(title, evidence.filter { it.optString("title") == title }) }.distinct(),
            assetIds = group.optJSONArray("assetIds").stringItems(),
            // The run's own level when it gives one; older runs only have the cue strengths.
            risk = if (group.has("riskLevel")) group.optString("riskLevel").toClueRisk()
                else evidence.maxOfOrNull { it.optDouble("specificity", 0.0) }?.toClueRisk(),
            cueTitles = cueTitles,
            cueAssetIds = evidence.map { it.optString("assetId") }.filter(String::isNotBlank).toSet(),
            map = group.optJSONObject("map")?.toGroupMap(),
            radiusMeters = group.optInt("locationGroupRadiusMeters", 100),
            sameSpotSets = group.optJSONArray("sameSpotSets").arrays().map { it.stringItems() },
            // Only a combination the map gave a count for; one the run could not count says nothing here.
            mapCombinations = group.optJSONArray("crossCombinations").objects().mapNotNull { item ->
                val check = item.optJSONObject("mapCheck")?.takeIf { !it.isNull("count") } ?: return@mapNotNull null
                val members = item.optJSONArray("members").stringItems().filter(String::isNotBlank)
                if (members.isEmpty()) return@mapNotNull null
                MapCombination(
                    members = members,
                    assetIds = item.optJSONArray("assetIds").stringItems(),
                    count = check.optInt("count"),
                    area = check.optString("area").takeIf { it.isNotBlank() && !check.isNull("area") } ?: "",
                    upperBound = check.optBoolean("upperBound", false),
                    steps = check.optJSONArray("steps").objects().filter { !it.optBoolean("skipped") && !it.isNull("count") }
                        .map { MapStep(it.optString("label"), it.optInt("count")) },
                )
            },
        )
    }
    val excludedRows = response.optJSONArray("excluded").objects()
    val excluded = excludedRows.map { item ->
        val title = selected.firstOrNull { it.id == item.optString("assetId") }?.title ?: "사진"
        "$title · ${item.optString("reason")}"
    }
    val excludedIds = excludedRows.mapTo(mutableSetOf()) { it.optString("assetId") }
    val cues = groups.filter { it.evidence.isNotEmpty() && it.independentPhotoCount >= 2 }.map {
        SnsExposureCue(it.id, it.name, it.independentPhotoCount, "${it.visitDays}일 방문 · ${it.evidence.joinToString(" · ")}")
    }
    val posts = selected.filterNot { it.id in excludedIds }
    // A set keeps the photos this result still shows; one photo alone is no set.
    val shown = posts.mapTo(mutableSetOf()) { it.id }
    val keep = { sets: List<List<String>> -> sets.map { set -> set.filter { it in shown }.distinct() }.filter { it.size >= 2 } }
    val spot = response.optJSONObject("sameSpot")
    val spotSets = keep(spot?.optJSONArray("sets").objects().map { it.optJSONArray("assetIds").stringItems() })
    return SnsExposureResult(
        sampleScore = if (response.isNull("score")) null else response.optInt("score"),
        sampleRiskLabel = when (response.optString("riskLevel")) {
            "high" -> "높음"
            "caution" -> "주의"
            "low" -> "낮음"
            else -> "미산정"
        },
        selectedPostCount = selected.size,
        cues = cues,
        posts = posts,
        isMock = response.optBoolean("mock", false),
        algorithmVersion = response.optString("algorithmVersion"),
        scoreStatus = response.optString("scoreStatus"),
        notice = response.optString("scoreNotice"),
        groups = groups.map { it.copy(sameSpotSets = keep(it.sameSpotSets)) },
        excluded = excluded,
        priority = response.optJSONObject("protectionPriority")?.toPriority(posts.mapTo(mutableSetOf()) { it.id }),
        reasons = response.optJSONArray("reasons").stringItems().filter(String::isNotBlank),
        edits = response.optJSONArray("edits").objects().map { EditSuggestion(it.optString("text"), it.optString("warning")) }
            .filter { it.text.isNotBlank() },
        crossWarnings = response.optJSONArray("crossWarnings").objects().map { warning ->
            CrossWarning(
                groupId = warning.optString("groupId"),
                unitAfterEdits = warning.optString("unitAfterEdits"),
                unitReadTogether = warning.optString("unitReadTogether"),
                combinations = warning.optJSONArray("combinations").objects().map {
                    CrossCombination(
                        label = it.optString("label"),
                        assetIds = it.optJSONArray("assetIds").stringItems(),
                        kind = it.optString("kind").ifBlank { "combination" },
                        name = if (it.isNull("name")) "" else it.optString("name"),
                        detail = it.optJSONArray("detail").stringItems().filter(String::isNotBlank),
                    )
                },
            )
        }.filter { warning -> groups.any { it.id == warning.groupId } },
        sameSpot = if (spot == null || spotSets.isEmpty()) null
            else SameSpotSummary(spotSets.size, spotSets.sumOf { it.size }, spot.optString("status") == "partial", spotSets),
    )
}

/** Null when no photo was chosen, or when a chosen photo is no longer among [shown]: the scores then describe other photos. */
private fun JSONObject.toPriority(shown: Set<String>): ProtectionPriority? {
    if (isNull("scoreBefore") || isNull("scoreAfter")) return null
    val photos = optJSONArray("photos").objects().map { photo ->
        PriorityPhoto(
            assetId = photo.optString("assetId"),
            groupId = photo.optString("groupId"),
            scoreReduction = photo.optInt("scoreReduction"),
            scoreReductionExact = photo.optDouble("scoreReductionExact", photo.optInt("scoreReduction").toDouble()),
            topCueTitle = if (photo.isNull("topCueTitle")) "" else photo.optString("topCueTitle"),
            cueCount = photo.optInt("cueCount"),
            risk = photo.optString("riskLevel").toClueRisk(),
        )
    }
    if (photos.isEmpty() || photos.any { it.assetId !in shown }) return null
    return ProtectionPriority(optInt("scoreBefore"), optInt("scoreAfter"), photos)
}

private fun JSONObject.toGroupMap(): GroupMap? {
    val center = optJSONObject("center")?.geoPoint() ?: return null
    return GroupMap(center, optInt("distanceMeters"), optJSONArray("photos").objects().mapNotNull { it.geoPoint() })
}

private fun JSONObject.geoPoint(): GeoPoint? {
    if (isNull("latitude") || isNull("longitude")) return null
    return runCatching { GeoPoint(getDouble("latitude"), getDouble("longitude")) }.getOrNull()
}

/** A level as the run names it; "not_assessed" and anything unknown are no level. */
private fun String.toClueRisk(): ClueRisk? = when (this) {
    "high" -> ClueRisk.HIGH
    "caution" -> ClueRisk.CAUTION
    "low" -> ClueRisk.LOW
    else -> null
}

/** The cumulative run's cue strengths (1.0 지점, 0.6 주의, 0.2 낮음) as the single-photo levels. */
private fun Double.toClueRisk(): ClueRisk? = when {
    this >= 1.0 -> ClueRisk.HIGH
    this >= 0.6 -> ClueRisk.CAUTION
    this > 0 -> ClueRisk.LOW
    else -> null
}

private fun JSONArray?.objects(): List<JSONObject> = this?.let { array ->
    (0 until array.length()).mapNotNull { array.optJSONObject(it) }
}.orEmpty()

private fun JSONArray?.arrays(): List<JSONArray> = this?.let { array ->
    (0 until array.length()).mapNotNull { array.optJSONArray(it) }
}.orEmpty()

private fun JSONArray?.stringItems(): List<String> = this?.let { array ->
    (0 until array.length()).mapNotNull { array.optString(it).takeIf(String::isNotBlank) }
}.orEmpty()
