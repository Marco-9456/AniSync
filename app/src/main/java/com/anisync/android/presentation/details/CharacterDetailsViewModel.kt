package com.anisync.android.presentation.details

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anisync.android.domain.DetailsRepository
import com.anisync.android.domain.Result
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.anisync.android.presentation.util.RecentPages

@HiltViewModel
class CharacterDetailsViewModel @Inject constructor(
    private val detailsRepository: DetailsRepository,
    appSettings: com.anisync.android.data.AppSettings,
    private val accountStore: com.anisync.android.data.account.AccountStore,
    private val recentPages: RecentPages,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    val titleLanguage = appSettings.titleLanguage

    private val characterId: Int = checkNotNull(savedStateHandle["characterId"]) {
        "Character ID is required"
    }

    private fun ownerId(): Int = accountStore.activeAccount.value?.id ?: -1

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

    init {
        loadCharacterDetails()
    }

    fun loadCharacterDetails() {
        viewModelScope.launch {
            // A page already drawn stays up while the network answers, and keeps it on a failure.
            when (_uiState.value) {
                is CharacterDetailsUiState.Success, is CharacterDetailsUiState.Partial -> Unit
                else -> {
                    _uiState.value = CharacterDetailsUiState.Loading
                    currentPage = 1
                }
            }
            when (val result = detailsRepository.getCharacterDetails(characterId, 1)) {
                is Result.Success -> {
                    recentPages.characters.put(ownerId(), characterId, result.data)
                    val shown = (_uiState.value as? CharacterDetailsUiState.Success)?.details
                    // Pages the reader loaded meanwhile stay. Only the first one came back.
                    _uiState.value = CharacterDetailsUiState.Success(
                        if (shown != null && currentPage > 1) {
                            result.data.copy(media = shown.media, hasNextPage = shown.hasNextPage)
                        } else {
                            result.data
                        }
                    )
                }

                is Result.Error -> {
                    if (_uiState.value !is CharacterDetailsUiState.Success) {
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
            _uiState.value = currentState.copy(isLoadingMore = true)
            currentPage++
            when (val result = detailsRepository.getCharacterDetails(characterId, currentPage)) {
                is Result.Success -> {
                    val mergedMedia =
                        (currentState.details.media + result.data.media).distinctBy { it.id }
                    _uiState.value = CharacterDetailsUiState.Success(
                        currentState.details.copy(
                            media = mergedMedia,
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
                // Optimistic update
                _uiState.value = CharacterDetailsUiState.Success(
                    currentState.details.copy(isFavourite = newState)
                )
                when (detailsRepository.toggleCharacterFavourite(characterId, newState)) {
                    is Result.Success -> {
                        // Keep optimistic state. Mutation success is sufficient;
                        // the paged response payload cannot be trusted to derive the new flag.
                        recentPages.characters.get(ownerId(), characterId)?.let {
                            recentPages.characters.put(ownerId(), characterId, it.copy(isFavourite = newState))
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