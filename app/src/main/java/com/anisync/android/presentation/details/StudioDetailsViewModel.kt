package com.anisync.android.presentation.details

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anisync.android.domain.DetailsRepository
import com.anisync.android.domain.Result
import com.anisync.android.domain.StudioMediaEntry
import com.anisync.android.data.TitleLanguage
import com.anisync.android.type.MediaSort
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class StudioDetailsViewModel @Inject constructor(
    private val detailsRepository: DetailsRepository,
    appSettings: com.anisync.android.data.AppSettings,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    val titleLanguage = appSettings.titleLanguage

    private val studioId: Int = checkNotNull(savedStateHandle["studioId"]) {
        "Studio ID is required"
    }

    private val _uiState = MutableStateFlow<StudioDetailsUiState>(StudioDetailsUiState.Loading)
    val uiState: StateFlow<StudioDetailsUiState> = _uiState.asStateFlow()

    private var currentPage = 1
    private var currentSortIndex = 1
    private var isFetching = false
    private var requestGeneration = 0

    init {
        loadStudioDetails()
    }

    fun loadStudioDetails() {
        val generation = ++requestGeneration
        val requestedSort = apiSort()
        isFetching = false
        currentPage = 1
        viewModelScope.launch {
            _uiState.value = StudioDetailsUiState.Loading
            when (val result = detailsRepository.getStudioDetails(studioId, 1, requestedSort)) {
                is Result.Success -> {
                    if (generation == requestGeneration) {
                        _uiState.value = StudioDetailsUiState.Success(result.data)
                    }
                }

                is Result.Error -> {
                    if (generation == requestGeneration) {
                        _uiState.value = StudioDetailsUiState.Error(result.message)
                    }
                }
            }
        }
    }

    fun setSortIndex(index: Int) {
        if (currentSortIndex == index) return
        currentSortIndex = index
        loadStudioDetails()
    }

    private fun apiSort(): MediaSort = when (currentSortIndex) {
        0 -> MediaSort.POPULARITY_DESC
        1 -> MediaSort.START_DATE_DESC
        2 -> MediaSort.SCORE_DESC
        else -> when (titleLanguage.value) {
            TitleLanguage.ENGLISH -> MediaSort.TITLE_ENGLISH
            TitleLanguage.NATIVE -> MediaSort.TITLE_NATIVE
            TitleLanguage.ROMAJI -> MediaSort.TITLE_ROMAJI
        }
    }

    fun loadMoreMedia() {
        val currentState = _uiState.value as? StudioDetailsUiState.Success ?: return
        if (isFetching || !currentState.details.hasNextPage) return

        val generation = requestGeneration
        val requestedPage = currentPage + 1
        val requestedSort = apiSort()
        currentPage = requestedPage
        isFetching = true

        viewModelScope.launch {
            try {
                when (val result = detailsRepository.getStudioDetails(studioId, requestedPage, requestedSort)) {
                    is Result.Success -> {
                        if (generation == requestGeneration) {
                            val latestState = _uiState.value as? StudioDetailsUiState.Success
                            if (latestState != null) {
                                val merged = mergeMedia(latestState.details.media, result.data.media)
                                _uiState.value = StudioDetailsUiState.Success(
                                    latestState.details.copy(
                                        media = merged,
                                        hasNextPage = result.data.hasNextPage
                                    )
                                )
                            }
                        }
                    }

                    is Result.Error -> {
                        if (generation == requestGeneration) currentPage--
                    }
                }
            } finally {
                if (generation == requestGeneration) isFetching = false
            }
        }
    }

    private fun mergeMedia(
        oldList: List<StudioMediaEntry>,
        newList: List<StudioMediaEntry>
    ): List<StudioMediaEntry> {
        val seen = oldList.mapTo(mutableSetOf()) { it.mediaId }
        return oldList + newList.filter { seen.add(it.mediaId) }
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
                    _uiState.value as? StudioDetailsUiState.Success ?: return@launch
                val newState = !currentState.details.isFavourite
                _uiState.value = StudioDetailsUiState.Success(
                    currentState.details.copy(isFavourite = newState)
                )
                when (detailsRepository.toggleStudioFavourite(studioId, newState)) {
                    is Result.Success -> {
                        // Keep optimistic state. Mutation success is sufficient;
                        // the paged response payload cannot be trusted to derive the new flag.
                    }

                    is Result.Error -> {
                        _uiState.value = currentState
                    }
                }
            } finally {
                isTogglingFavourite = false
            }
        }
    }

    fun shareStudio(context: android.content.Context) {
        val details = (_uiState.value as? StudioDetailsUiState.Success)?.details ?: return
        com.anisync.android.util.ShareUtils.shareStudio(context, details.name, studioId)
    }
}
