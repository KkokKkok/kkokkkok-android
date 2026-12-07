package com.kkokkkok.android.snscheck

import com.kkokkkok.android.protection.hasEditableClues
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.kkokkkok.android.location.GeoPoint
import java.time.LocalDate

data class SnsCumulativeState(
    val places: List<SnsPlaceOption> = emptyList(),
    val posts: List<SnsPostPreview> = emptyList(),
    val selectedPlaceId: String = "home",
    val selectedPostIds: Set<String> = emptySet(),
    val manualCaptures: Map<String, ManualCapture> = emptyMap(),
    val step: SnsCumulativeStep = SnsCumulativeStep.INTRO,
    val isLoading: Boolean = true,
    val hasError: Boolean = false,
    val result: SnsExposureResult? = null,
    val isAnalyzing: Boolean = false,
    val resultError: Boolean = false,
    val preparingProtection: Boolean = false,
    val protectionMessage: String? = null,
    /** Group shown in [SnsCumulativeStep.GROUP]. */
    val selectedGroupId: String? = null,
    val excludingGroup: Boolean = false,
    /** Groups answered "아니에요" in [SnsCumulativeStep.CONFIRM]. */
    val rejectedGroupIds: Set<String> = emptySet(),
) {
    val selectedPostCount get() = selectedPostIds.size
}

enum class SnsCumulativeStep { INTRO, PLACE, POSTS, CONFIRM, RESULT, GROUP }

class SnsCumulativeViewModel(
    private val repository: SnsCumulativeRepository = PreviewSnsCumulativeRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SnsCumulativeState())
    val state = mutableState.asStateFlow()
    private var resultJob: Job? = null
    private var protectionJob: Job? = null
    private var placesJob: Job? = null

    fun cancelProtectionPreparation() {
        protectionJob?.cancel()
        mutableState.value = mutableState.value.copy(preparingProtection = false, protectionMessage = null)
    }

    /** Opens the edit flow for [assetIds] (a priority photo, a group or the priority set); all posts when null. */
    fun prepareProtection(
        result: SnsExposureResult? = mutableState.value.result,
        assetIds: List<String>? = null,
        onReady: (List<com.kkokkkok.android.protection.ProtectionSource>) -> Unit,
    ) {
        if (mutableState.value.preparingProtection || result == null || result.isMock) return
        val posts = if (assetIds == null) result.posts
            else assetIds.distinct().mapNotNull { id -> result.posts.firstOrNull { it.id == id } }
        if (posts.isEmpty()) return
        placesJob?.cancel()
        mutableState.value = mutableState.value.copy(isLoading = false, preparingProtection = true, protectionMessage = null)
        protectionJob = viewModelScope.launch {
            try {
                val prepared = repository.getProtectionSources(posts)
                val byId = prepared.filter { it.result.hasEditableClues() }.associateBy { it.assetId }
                val ordered = posts.distinctBy { it.id }.mapNotNull { byId[it.id] }
                val message = when {
                    ordered.isEmpty() -> "편집할 단서가 없어요. 완료된 실제 사진 검사와 단서 영역이 필요해요."
                    ordered.size < posts.size -> "${posts.size}장 중 편집 가능한 ${ordered.size}장을 순서대로 열어요. 나머지는 완료된 검사나 편집할 단서 영역이 없어요."
                    else -> null
                }
                mutableState.value = mutableState.value.copy(preparingProtection = false, protectionMessage = message)
                if (ordered.isNotEmpty()) onReady(ordered)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                mutableState.value = mutableState.value.copy(preparingProtection = false,
                    protectionMessage = "편집할 사진 정보를 불러오지 못했어요. 다시 눌러 시도해 주세요.")
            }
        }
    }

    fun setStep(step: SnsCumulativeStep) {
        cancelProtectionPreparation()
        resultJob?.cancel()
        mutableState.value = mutableState.value.copy(step = step, isAnalyzing = false, resultError = false, excludingGroup = false)
    }

    fun openGroup(groupId: String) {
        if (mutableState.value.result?.groups?.none { it.id == groupId } != false) return
        cancelProtectionPreparation()
        mutableState.value = mutableState.value.copy(step = SnsCumulativeStep.GROUP, selectedGroupId = groupId)
    }

    /** 3-4 "이 장소 단서인가요?" answer for one group. */
    fun answerGroup(groupId: String, belongs: Boolean) {
        val state = mutableState.value
        mutableState.value = state.copy(rejectedGroupIds = if (belongs) state.rejectedGroupIds - groupId else state.rejectedGroupIds + groupId)
    }

    /** 3-4 "누적 위험 확인하기": groups answered "아니에요" leave the place before the result. */
    fun confirmGroups(onFailed: (String) -> Unit = {}) {
        val rejected = mutableState.value.rejectedGroupIds
        if (rejected.isEmpty()) setStep(SnsCumulativeStep.RESULT) else excludeGroups(rejected, onFailed)
    }

    /** "이 장소 아님": unlinks the group's photos from the place, drops them from the selection and runs again. */
    fun excludeGroup(groupId: String, onFailed: (String) -> Unit = {}) = excludeGroups(setOf(groupId), onFailed)

    private fun excludeGroups(groupIds: Set<String>, onFailed: (String) -> Unit) {
        val snapshot = mutableState.value
        val assetIds = snapshot.result?.groups?.filter { it.id in groupIds }?.flatMap { it.assetIds }?.toSet() ?: return
        if (assetIds.isEmpty() || snapshot.excludingGroup || snapshot.isAnalyzing) return
        cancelProtectionPreparation()
        mutableState.value = snapshot.copy(excludingGroup = true)
        resultJob = viewModelScope.launch {
            try {
                repository.unlinkAssets(snapshot.selectedPlaceId, assetIds)
                val remaining = mutableState.value.selectedPostIds - assetIds
                mutableState.value = mutableState.value.copy(selectedPostIds = remaining, excludingGroup = false,
                    selectedGroupId = null, rejectedGroupIds = emptySet(),
                    step = if (remaining.isEmpty()) SnsCumulativeStep.POSTS else SnsCumulativeStep.RESULT)
                if (remaining.isNotEmpty()) showResult(confirm = false)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                mutableState.value = mutableState.value.copy(excludingGroup = false)
                onFailed("장소에서 빼지 못했어요. 연결을 확인하고 다시 시도해 주세요.")
            }
        }
    }

    init { load() }

    fun selectPlace(id: String) {
        if (mutableState.value.places.none { it.id == id } || mutableState.value.selectedPlaceId == id) return
        mutableState.value = mutableState.value.copy(
            selectedPlaceId = id, posts = emptyList(), selectedPostIds = emptySet(),
            manualCaptures = emptyMap(), isLoading = true, hasError = false,
        )
        placesJob?.cancel()
        placesJob = viewModelScope.launch { loadPosts(id) }
    }

    fun refreshPlaces() = load()

    fun beginForPlace(placeId: String) {
        mutableState.value = mutableState.value.copy(step = SnsCumulativeStep.PLACE, selectedPlaceId = placeId)
        load()
    }

    /** Typing in the address field drops the point picked before, so only a chosen result is sent. */
    fun updateManualAddress(id: String, value: String) = updateManualCapture(id) { it.copy(address = value, point = null) }

    fun pickManualLocation(id: String, point: GeoPoint, label: String) =
        updateManualCapture(id) { it.copy(address = label.ifBlank { it.address }, point = point) }

    fun updateManualDate(id: String, date: LocalDate) = updateManualCapture(id) { it.copy(date = date) }

    private fun updateManualCapture(id: String, change: (ManualCapture) -> ManualCapture) {
        val captures = mutableState.value.manualCaptures
        mutableState.value = mutableState.value.copy(manualCaptures = captures + (id to change(captures[id] ?: ManualCapture())))
    }

    /** First selected photo still missing a picked address or a date, with what to ask for; null when complete. */
    fun missingManualCapture(): String? {
        val state = mutableState.value
        for (post in state.posts.filter { it.id in state.selectedPostIds }) {
            val manual = state.manualCaptures[post.id]
            if (post.needsManualLocation && manual?.point == null) return "${post.title}: 촬영 주소를 검색해 골라 주세요."
            if (post.needsManualDate && manual?.date == null) return "${post.title}: 촬영 날짜를 선택해 주세요."
        }
        return null
    }

    fun togglePost(id: String) {
        val state = mutableState.value
        if (state.posts.none { it.id == id }) return
        if (id !in state.selectedPostIds && state.selectedPostIds.size >= 100) return
        mutableState.value = state.copy(
            selectedPostIds = if (id in state.selectedPostIds) state.selectedPostIds - id
            else state.selectedPostIds + id,
        )
    }

    fun selectAllVisible(postIds: List<String>) {
        val state = mutableState.value
        val selected = state.selectedPostIds.toMutableSet()
        val allVisibleSelected = postIds.isNotEmpty() && postIds.all { it in selected }
        if (allVisibleSelected) selected.removeAll(postIds.toSet())
        else postIds.filterNot { it in selected }.take((100 - selected.size).coerceAtLeast(0)).forEach(selected::add)
        mutableState.value = state.copy(selectedPostIds = selected)
    }

    /** Runs the cumulative analysis; with [confirm], groups to check go through 3-4 before the result. */
    fun showResult(confirm: Boolean = true) {
        val snapshot = mutableState.value
        if (snapshot.isAnalyzing || snapshot.selectedPostIds.isEmpty()) return
        resultJob = viewModelScope.launch {
            mutableState.value = snapshot.copy(isAnalyzing = true, resultError = false, result = null, rejectedGroupIds = emptySet())
            try {
                val result = repository.getExposureResult(
                    placeId = snapshot.selectedPlaceId,
                    selectedPostIds = snapshot.selectedPostIds,
                    manualCaptures = snapshot.manualCaptures,
                )
                mutableState.value = mutableState.value.copy(
                    result = result, isAnalyzing = false,
                    step = if (confirm && groupsToConfirm(result).isNotEmpty()) SnsCumulativeStep.CONFIRM else SnsCumulativeStep.RESULT,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.value = mutableState.value.copy(
                    step = SnsCumulativeStep.RESULT,
                    isAnalyzing = false,
                    resultError = true,
                )
            }
        }
    }

    fun retry() = load()

    private fun load() {
        cancelProtectionPreparation()
        placesJob?.cancel()
        placesJob = viewModelScope.launch {
            val currentStep = mutableState.value.step
            mutableState.value = mutableState.value.copy(isLoading = true, hasError = false)
            try {
                val places = repository.getPlaceOptions()
                val selectedPlace = mutableState.value.selectedPlaceId.takeIf { id -> places.any { it.id == id } }
                    ?: places.firstOrNull()?.id.orEmpty()
                mutableState.value = SnsCumulativeState(
                    places = places,
                    posts = emptyList(),
                    step = currentStep,
                    selectedPlaceId = selectedPlace,
                    isLoading = selectedPlace.isNotBlank(),
                )
                if (selectedPlace.isNotBlank()) loadPosts(selectedPlace)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.value = mutableState.value.copy(isLoading = false, hasError = true)
            }
        }
    }

    private suspend fun loadPosts(placeId: String) {
        try {
            val posts = repository.getPostPreviews(placeId)
            val linked = repository.getLinkedAssetIds(placeId)
            mutableState.value = mutableState.value.copy(
                posts = posts,
                selectedPostIds = linked,
                isLoading = false,
                hasError = false,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            mutableState.value = mutableState.value.copy(isLoading = false, hasError = true)
        }
    }
}

internal class SnsCumulativeViewModelFactory(
    private val repository: SnsCumulativeRepository,
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (!modelClass.isAssignableFrom(SnsCumulativeViewModel::class.java)) {
            throw IllegalArgumentException("Unsupported ViewModel: ${modelClass.name}")
        }
        @Suppress("UNCHECKED_CAST")
        return SnsCumulativeViewModel(repository) as T
    }
}

/** Empty fallback for isolated UI previews and tests. MainActivity injects the backend repository. */
private object PreviewSnsCumulativeRepository : SnsCumulativeRepository {
    override suspend fun getPlaceOptions() = emptyList<SnsPlaceOption>()
    override suspend fun getPostPreviews(placeId: String) = emptyList<SnsPostPreview>()
    override suspend fun getLinkedAssetIds(placeId: String) = emptySet<String>()
    override suspend fun getExposureResult(
        placeId: String,
        selectedPostIds: Set<String>,
        manualCaptures: Map<String, ManualCapture>,
    ): SnsExposureResult = throw IllegalStateException("Preview repository cannot run analysis")
}
