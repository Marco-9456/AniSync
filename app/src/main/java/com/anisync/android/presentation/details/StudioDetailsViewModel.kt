package com.anisync.android.presentation.details

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anisync.android.data.account.AccountStore
import com.anisync.android.domain.DetailsRepository
import com.anisync.android.domain.Result
import com.anisync.android.domain.StudioDetails
import com.anisync.android.presentation.util.RecentPages
import com.anisync.android.presentation.util.retryRateLimited
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class StudioDetailsViewModel @Inject constructor(
    private val detailsRepository: DetailsRepository,
    appSettings: com.anisync.android.data.AppSettings,
    private val accountStore: AccountStore,
    private val recentPages: RecentPages,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    val titleLanguage = appSettings.titleLanguage

    private val studioId: Int = checkNotNull(savedStateHandle["studioId"]) {
        "Studio ID is required"
    }

    private fun ownerId(): Int = accountStore.activeOwnerId()

    /** The page as it was last drawn, while the network is asked again. */
    private val _uiState = MutableStateFlow<StudioDetailsUiState>(
        recentPages.studios.get(ownerId(), studioId)
            ?.let { StudioDetailsUiState.Success(it) }
            ?: StudioDetailsUiState.Loading
    )
    val uiState: StateFlow<StudioDetailsUiState> = _uiState.asStateFlow()

    private var currentPage = 1
    private var isFetching = false

    /** The favourite the viewer set here, kept over a refresh that answers after it. */
    private var favourite: Boolean? = null

    init {
        loadPage(allowCached = true)
    }

    /** The retry on the error page, which asks the network. */
    fun loadStudioDetails() = loadPage(allowCached = false)

    private fun loadPage(allowCached: Boolean) {
        viewModelScope.launch {
            // A page already drawn stays up while the network answers, and keeps it on a failure.
            if (_uiState.value !is StudioDetailsUiState.Success) {
                _uiState.value = StudioDetailsUiState.Loading
                currentPage = 1
            }
            when (val result = retryRateLimited { detailsRepository.getStudioDetails(studioId, 1, allowCached) }) {
                is Result.Success -> {
                    val fresh = favourite?.let { result.data.copy(isFavourite = it) } ?: result.data
                    recentPages.studios.put(ownerId(), studioId, fresh)
                    _uiState.update { state ->
                        val shown = (state as? StudioDetailsUiState.Success)?.details
                        StudioDetailsUiState.Success(fresh.refreshedOver(shown, currentPage > 1))
                    }
                }

                is Result.Error -> {
                    // Only a page with nothing on it shows the error, and never for a rate limit.
                    if (_uiState.value is StudioDetailsUiState.Loading && result.countdownSeconds == null) {
                        _uiState.value = StudioDetailsUiState.Error(result.message)
                    }
                }
            }
        }
    }

    fun loadMoreMedia() {
        val currentState = _uiState.value as? StudioDetailsUiState.Success ?: return
        if (isFetching || !currentState.details.hasNextPage) return

        viewModelScope.launch {
            isFetching = true
            val next = currentPage + 1
            val result = detailsRepository.getStudioDetails(studioId, next)
            if (result is Result.Success) {
                currentPage = next
                // Into the page as it is now, which a refresh may have replaced meanwhile.
                updateShown { it.withPage(result.data) }
            }
            isFetching = false
        }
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
                favourite = newState
                updateShown { it.copy(isFavourite = newState) }
                when (detailsRepository.toggleStudioFavourite(studioId, newState)) {
                    is Result.Success -> {
                        // Keep optimistic state. Mutation success is sufficient;
                        // the paged response payload cannot be trusted to derive the new flag.
                        recentPages.studios.update(ownerId(), studioId) { it.copy(isFavourite = newState) }
                    }

                    is Result.Error -> {
                        favourite = null
                        updateShown { it.copy(isFavourite = !newState) }
                    }
                }
            } finally {
                isTogglingFavourite = false
            }
        }
    }

    private fun updateShown(change: (StudioDetails) -> StudioDetails) = _uiState.update { state ->
        (state as? StudioDetailsUiState.Success)?.let { StudioDetailsUiState.Success(change(it.details)) } ?: state
    }

    fun shareStudio(context: android.content.Context) {
        val details = (_uiState.value as? StudioDetailsUiState.Success)?.details ?: return
        com.anisync.android.util.ShareUtils.shareStudio(context, details.name, studioId)
    }
}

/** A refreshed first page over the page on screen, keeping the titles paged in meanwhile. */
internal fun StudioDetails.refreshedOver(shown: StudioDetails?, pagedIn: Boolean): StudioDetails =
    if (shown != null && pagedIn) copy(media = shown.media, hasNextPage = shown.hasNextPage) else this

/** A further page of titles added to this page. */
internal fun StudioDetails.withPage(page: StudioDetails): StudioDetails {
    val seen = media.mapTo(mutableSetOf()) { it.mediaId }
    return copy(media = media + page.media.filter { seen.add(it.mediaId) }, hasNextPage = page.hasNextPage)
}
