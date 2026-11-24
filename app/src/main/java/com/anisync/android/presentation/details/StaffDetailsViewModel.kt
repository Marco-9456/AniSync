package com.anisync.android.presentation.details

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anisync.android.domain.DetailsRepository
import com.anisync.android.domain.Result
import com.anisync.android.domain.StaffProductionMedia
import com.anisync.android.domain.VoicedCharacter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.anisync.android.presentation.util.RecentPages

@HiltViewModel
class StaffDetailsViewModel @Inject constructor(
    private val detailsRepository: DetailsRepository,
    appSettings: com.anisync.android.data.AppSettings,
    private val accountStore: com.anisync.android.data.account.AccountStore,
    private val recentPages: RecentPages,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    val titleLanguage = appSettings.titleLanguage

    private val staffId: Int = checkNotNull(savedStateHandle["staffId"]) {
        "Staff ID is required"
    }

    private fun ownerId(): Int = accountStore.activeAccount.value?.id ?: -1

    /** The page as it was last drawn, while the network is asked again. */
    private val _uiState = MutableStateFlow<StaffDetailsUiState>(
        recentPages.staff.get(ownerId(), staffId)
            ?.let { StaffDetailsUiState.Success(it) }
            ?: PersonHandoffs.take(PersonHandoffs.Kind.STAFF, staffId)
                ?.let { StaffDetailsUiState.Partial(it.toStaff(staffId)) }
            ?: StaffDetailsUiState.Loading
    )
    val uiState: StateFlow<StaffDetailsUiState> = _uiState.asStateFlow()

    private var currentPage = 1
    private var currentStaffMediaPage = 1
    private var isFetching = false
    private var isFetchingProduction = false

    init {
        loadStaffDetails()
    }

    fun loadStaffDetails() {
        viewModelScope.launch {
            // A page already drawn stays up while the network answers, and keeps it on a failure.
            when (_uiState.value) {
                is StaffDetailsUiState.Success, is StaffDetailsUiState.Partial -> Unit
                else -> {
                    _uiState.value = StaffDetailsUiState.Loading
                    currentPage = 1
                    currentStaffMediaPage = 1
                }
            }
            when (val result = detailsRepository.getStaffDetails(staffId, 1, 1)) {
                is Result.Success -> {
                    recentPages.staff.put(ownerId(), staffId, result.data)
                    val shown = (_uiState.value as? StaffDetailsUiState.Success)?.details
                    // Pages the reader loaded meanwhile stay. Only the first ones came back.
                    var page = result.data
                    if (shown != null && currentPage > 1) {
                        page = page.copy(voicedCharacters = shown.voicedCharacters, hasNextPage = shown.hasNextPage)
                    }
                    if (shown != null && currentStaffMediaPage > 1) {
                        page = page.copy(
                            productionMedia = shown.productionMedia,
                            productionMediaHasNextPage = shown.productionMediaHasNextPage
                        )
                    }
                    _uiState.value = StaffDetailsUiState.Success(page)
                }

                is Result.Error -> {
                    if (_uiState.value !is StaffDetailsUiState.Success) {
                        _uiState.value = StaffDetailsUiState.Error(result.message)
                    }
                }
            }
        }
    }

    fun loadMoreMedia() {
        val currentState = _uiState.value as? StaffDetailsUiState.Success ?: return
        if (isFetching || !currentState.details.hasNextPage) return

        viewModelScope.launch {
            isFetching = true
            _uiState.value = currentState.copy(isLoadingMore = true)
            currentPage++
            when (val result = detailsRepository.getStaffCharactersPage(staffId, currentPage)) {
                is Result.Success -> {
                    val newVoicedCharacters = mergeVoicedCharacters(
                        currentState.details.voicedCharacters,
                        result.data.characters
                    )
                    _uiState.value = StaffDetailsUiState.Success(
                        currentState.details.copy(
                            voicedCharacters = newVoicedCharacters,
                            hasNextPage = result.data.hasNextPage
                        )
                    )
                }

                is Result.Error -> {
                    currentPage--
                    _uiState.value = currentState.copy(isLoadingMore = false)
                }
            }
            isFetching = false
        }
    }

    fun loadMoreProductionMedia() {
        val currentState = _uiState.value as? StaffDetailsUiState.Success ?: return
        if (isFetchingProduction || !currentState.details.productionMediaHasNextPage) return

        viewModelScope.launch {
            isFetchingProduction = true
            _uiState.value = currentState.copy(isLoadingMore = true)
            currentStaffMediaPage++
            when (val result = detailsRepository.getStaffProductionPage(staffId, currentStaffMediaPage)) {
                is Result.Success -> {
                    val mergedProduction = mergeProductionMedia(
                        currentState.details.productionMedia,
                        result.data.media
                    )
                    _uiState.value = StaffDetailsUiState.Success(
                        currentState.details.copy(
                            productionMedia = mergedProduction,
                            productionMediaHasNextPage = result.data.hasNextPage
                        )
                    )
                }

                is Result.Error -> {
                    currentStaffMediaPage--
                    _uiState.value = currentState.copy(isLoadingMore = false)
                }
            }
            isFetchingProduction = false
        }
    }

    private fun mergeVoicedCharacters(
        oldList: List<VoicedCharacter>,
        newList: List<VoicedCharacter>
    ): List<VoicedCharacter> {
        val map = linkedMapOf<Int, VoicedCharacter>()
        oldList.forEach { map[it.characterId] = it }
        newList.forEach { newVc ->
            val existing = map[newVc.characterId]
            if (existing != null) {
                val mergedAppearances =
                    (existing.mediaAppearances + newVc.mediaAppearances).distinctBy { it.mediaId }
                map[newVc.characterId] = existing.copy(mediaAppearances = mergedAppearances)
            } else {
                map[newVc.characterId] = newVc
            }
        }
        return map.values.toList()
    }

    private fun mergeProductionMedia(
        oldList: List<StaffProductionMedia>,
        newList: List<StaffProductionMedia>
    ): List<StaffProductionMedia> {
        // Compose key with role: AniList returns one edge per (media, staffRole),
        // so the same mediaId can legitimately appear with different roles.
        val seen = oldList.mapTo(mutableSetOf()) { "${it.mediaId}_${it.staffRole.orEmpty()}" }
        return oldList + newList.filter { seen.add("${it.mediaId}_${it.staffRole.orEmpty()}") }
    }

    @Volatile private var isTogglingFavourite = false

    fun toggleFavourite() {
        // Drop taps while a toggle is in flight; favourite is eventually-consistent
        // on AniList, so stacking requests risks flip-flopping the state.
        if (isTogglingFavourite) return
        isTogglingFavourite = true
        viewModelScope.launch {
            try {
                val currentState =
                    _uiState.value as? StaffDetailsUiState.Success ?: return@launch
                val newState = !currentState.details.isFavourite
                // Optimistic update
                _uiState.value = StaffDetailsUiState.Success(
                    currentState.details.copy(isFavourite = newState)
                )
                when (detailsRepository.toggleStaffFavourite(staffId, newState)) {
                    is Result.Success -> {
                        // Keep optimistic state. Mutation success is sufficient;
                        // the paged response payload cannot be trusted to derive the new flag.
                        recentPages.staff.get(ownerId(), staffId)?.let {
                            recentPages.staff.put(ownerId(), staffId, it.copy(isFavourite = newState))
                        }
                    }

                    is Result.Error -> {
                        // Revert optimistic update
                        _uiState.value = currentState
                    }
                }
            } finally {
                isTogglingFavourite = false
            }
        }
    }
}