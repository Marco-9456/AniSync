package com.anisync.android.presentation.details

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anisync.android.data.account.AccountStore
import com.anisync.android.domain.CharacterDetails
import com.anisync.android.domain.DetailsRepository
import com.anisync.android.domain.Result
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
class CharacterDetailsViewModel @Inject constructor(
    private val detailsRepository: DetailsRepository,
    appSettings: com.anisync.android.data.AppSettings,
    private val accountStore: AccountStore,
    private val recentPages: RecentPages,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    val titleLanguage = appSettings.titleLanguage

    private val characterId: Int = checkNotNull(savedStateHandle["characterId"]) {
        "Character ID is required"
    }

    private fun ownerId(): Int = accountStore.activeOwnerId()

    /** The page as it was last drawn, while the network is asked again. */
    private val _uiState = MutableStateFlow<CharacterDetailsUiState>(
        recentPages.characters.get(ownerId(), characterId)
            ?.let { CharacterDetailsUiState.Success(it) }
            ?: PersonHandoffs.take(PersonHandoffs.Kind.CHARACTER, characterId)
                ?.let { CharacterDetailsUiState.Partial(it.toCharacter(characterId)) }
            ?: CharacterDetailsUiState.Loading
    )
    val uiState: StateFlow<CharacterDetailsUiState> = _uiState.asStateFlow()

    private var currentPage = 1
    private var isFetching = false

    /** The favourite the viewer set here, kept over a refresh that answers after it. */
    private var favourite: Boolean? = null

    init {
        loadPage(allowCached = true)
    }

    /** The retry on the error page, which asks the network. */
    fun loadCharacterDetails() = loadPage(allowCached = false)

    private fun loadPage(allowCached: Boolean) {
        viewModelScope.launch {
            // A page already drawn stays up while the network answers, and keeps it on a failure.
            when (_uiState.value) {
                is CharacterDetailsUiState.Success, is CharacterDetailsUiState.Partial -> Unit
                else -> {
                    _uiState.value = CharacterDetailsUiState.Loading
                    currentPage = 1
                }
            }
            when (val result = retryRateLimited { detailsRepository.getCharacterDetails(characterId, 1, allowCached) }) {
                is Result.Success -> {
                    val fresh = favourite?.let { result.data.copy(isFavourite = it) } ?: result.data
                    recentPages.characters.put(ownerId(), characterId, fresh)
                    _uiState.update { state ->
                        val shown = (state as? CharacterDetailsUiState.Success)?.details
                        CharacterDetailsUiState.Success(fresh.refreshedOver(shown, currentPage > 1))
                    }
                }

                is Result.Error -> {
                    // Only a page with nothing on it shows the error, and never for a rate limit.
                    if (_uiState.value is CharacterDetailsUiState.Loading && result.countdownSeconds == null) {
                        _uiState.value = CharacterDetailsUiState.Error(result.message)
                    }
                }
            }
        }
    }

    fun loadMoreMedia() {
        val currentState = _uiState.value as? CharacterDetailsUiState.Success ?: return
        if (isFetching || !currentState.details.hasNextPage) return

        viewModelScope.launch {
            isFetching = true
            val next = currentPage + 1
            val result = detailsRepository.getCharacterDetails(characterId, next)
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
                    _uiState.value as? CharacterDetailsUiState.Success ?: return@launch
                val newState = !currentState.details.isFavourite
                favourite = newState
                updateShown { it.copy(isFavourite = newState) }
                when (detailsRepository.toggleCharacterFavourite(characterId, newState)) {
                    is Result.Success -> {
                        // Keep optimistic state. Mutation success is sufficient;
                        // the paged response payload cannot be trusted to derive the new flag.
                        recentPages.characters.update(ownerId(), characterId) { it.copy(isFavourite = newState) }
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

    private fun updateShown(change: (CharacterDetails) -> CharacterDetails) = _uiState.update { state ->
        (state as? CharacterDetailsUiState.Success)?.let { CharacterDetailsUiState.Success(change(it.details)) } ?: state
    }
}

/** A refreshed first page over the page on screen, keeping the appearances paged in meanwhile. */
internal fun CharacterDetails.refreshedOver(shown: CharacterDetails?, pagedIn: Boolean): CharacterDetails =
    if (shown != null && pagedIn) copy(media = shown.media, hasNextPage = shown.hasNextPage) else this

/** A further page of appearances added to this page. */
internal fun CharacterDetails.withPage(page: CharacterDetails): CharacterDetails =
    copy(media = (media + page.media).distinctBy { it.id }, hasNextPage = page.hasNextPage)