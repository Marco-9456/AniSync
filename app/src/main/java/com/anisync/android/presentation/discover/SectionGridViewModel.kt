package com.anisync.android.presentation.discover

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anisync.android.domain.DiscoverRepository
import com.anisync.android.domain.PageSchedule
import com.anisync.android.domain.Result
import com.anisync.android.type.MediaFormat
import com.anisync.android.type.MediaType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SectionGridViewModel @Inject constructor(
    private val discoverRepository: DiscoverRepository,
    savedStateHandle: SavedStateHandle,
    private val appSettings: com.anisync.android.data.AppSettings
) : ViewModel() {

    val titleLanguage = appSettings.titleLanguage

    // Section type passed via navigation: "trending", "popular", "upcoming", "tba"
    private val sectionType: String = savedStateHandle["sectionType"] ?: "trending"

    // Media type passed via navigation, defaults to ANIME
    private val initialMediaType: MediaType = savedStateHandle.get<String>("mediaType")?.let {
        if (it == "MANGA") MediaType.MANGA else MediaType.ANIME
    } ?: MediaType.ANIME

    private val _uiState = MutableStateFlow(SectionGridUiState(mediaType = initialMediaType))
    val uiState: StateFlow<SectionGridUiState> = _uiState.asStateFlow()

    init {
        loadInitialData()
    }

    fun onAction(action: SectionGridAction) {
        when (action) {
            is SectionGridAction.LoadNextPage -> loadNextPage()
            is SectionGridAction.SetFormatFilter -> setFormatFilter(action.format)
            is SectionGridAction.SetMediaType -> setMediaType(action.type)
            is SectionGridAction.Retry -> retry()
        }
    }

    private fun loadInitialData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            val currentState = _uiState.value
            val request = PageSchedule.request(1)

            when (val result = discoverRepository.getPaginatedSection(
                sectionType = sectionType,
                type = currentState.mediaType,
                page = request.page,
                format = currentState.selectedFormat,
                perPage = request.perPage
            )) {
                is Result.Success -> {
                    val initialKnownIds = result.data.items.map { it.mediaId }.toSet()

                    _uiState.update {
                        it.copy(
                            items = result.data.items,
                            knownIds = initialKnownIds,
                            hasNextPage = result.data.hasNextPage,
                            pagesLoaded = 1,
                            isLoading = false
                        )
                    }
                }

                is Result.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = result.message
                        )
                    }
                }
            }
        }
    }

    private fun loadNextPage() {
        val currentState = _uiState.value
        if (currentState.isLoadingMore || !currentState.hasNextPage) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }

            val step = currentState.pagesLoaded + 1
            val request = PageSchedule.request(step)

            when (val result = discoverRepository.getPaginatedSection(
                sectionType = sectionType,
                type = currentState.mediaType,
                page = request.page,
                format = currentState.selectedFormat,
                perPage = request.perPage
            )) {
                is Result.Success -> {
                    val newItems = result.data.items.filter { it.mediaId !in currentState.knownIds }
                    val updatedKnownIds = currentState.knownIds + newItems.map { it.mediaId }

                    _uiState.update {
                        it.copy(
                            items = it.items + newItems,
                            knownIds = updatedKnownIds,
                            hasNextPage = result.data.hasNextPage,
                            pagesLoaded = step,
                            isLoadingMore = false
                        )
                    }
                }

                is Result.Error -> {
                    _uiState.update { it.copy(isLoadingMore = false) }
                }
            }
        }
    }

    private fun setFormatFilter(format: MediaFormat?) {
        if (_uiState.value.selectedFormat == format) return

        _uiState.update {
            it.copy(
                selectedFormat = format,
                items = emptyList(),
                knownIds = emptySet(),
                pagesLoaded = 1
            )
        }
        loadInitialData()
    }

    private fun setMediaType(type: MediaType) {
        if (_uiState.value.mediaType == type) return

        _uiState.update {
            it.copy(
                mediaType = type,
                selectedFormat = null,
                items = emptyList(),
                knownIds = emptySet(),
                pagesLoaded = 1
            )
        }
        loadInitialData()
    }

    fun getAvailableFormats(): List<MediaFormat> {
        return when (_uiState.value.mediaType) {
            MediaType.ANIME -> listOf(
                MediaFormat.TV,
                MediaFormat.MOVIE,
                MediaFormat.OVA,
                MediaFormat.SPECIAL,
                MediaFormat.ONA
            )

            MediaType.MANGA -> listOf(
                MediaFormat.MANGA,
                MediaFormat.NOVEL,
                MediaFormat.ONE_SHOT
            )

            else -> emptyList()
        }
    }

    private fun retry() {
        loadInitialData()
    }
}