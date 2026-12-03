package com.anisync.android.presentation.details

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anisync.android.data.account.AccountStore
import com.anisync.android.domain.DetailsRepository
import com.anisync.android.domain.Result
import com.anisync.android.domain.StaffDetails
import com.anisync.android.domain.StaffProductionMedia
import com.anisync.android.domain.VoicedCharacter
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
class StaffDetailsViewModel @Inject constructor(
    private val detailsRepository: DetailsRepository,
    appSettings: com.anisync.android.data.AppSettings,
    private val accountStore: AccountStore,
    private val recentPages: RecentPages,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    val titleLanguage = appSettings.titleLanguage

    private val staffId: Int = checkNotNull(savedStateHandle["staffId"]) {
        "Staff ID is required"
    }

    private fun ownerId(): Int = accountStore.activeOwnerId()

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

    /** The favourite the viewer set here, kept over a refresh that answers after it. */
    private var favourite: Boolean? = null

    init {
        loadPage(allowCached = true)
    }

    /** The retry on the error page, which asks the network. */
    fun loadStaffDetails() = loadPage(allowCached = false)

    private fun loadPage(allowCached: Boolean) {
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
            when (val result = retryRateLimited { detailsRepository.getStaffDetails(staffId, 1, 1, allowCached) }) {
                is Result.Success -> {
                    val fresh = favourite?.let { result.data.copy(isFavourite = it) } ?: result.data
                    recentPages.staff.put(ownerId(), staffId, fresh)
                    _uiState.update { state ->
                        val shown = (state as? StaffDetailsUiState.Success)?.details
                        StaffDetailsUiState.Success(
                            fresh.refreshedOver(
                                shown,
                                charactersPagedIn = currentPage > 1,
                                creditsPagedIn = currentStaffMediaPage > 1
                            )
                        )
                    }
                }

                is Result.Error -> {
                    // Only a page with nothing on it shows the error, and never for a rate limit.
                    if (_uiState.value is StaffDetailsUiState.Loading && result.countdownSeconds == null) {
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
            val next = currentPage + 1
            val result = detailsRepository.getStaffCharactersPage(staffId, next)
            if (result is Result.Success) {
                currentPage = next
                // Into the page as it is now, which a refresh may have replaced meanwhile.
                updateShown {
                    it.copy(
                        voicedCharacters = mergeVoicedCharacters(it.voicedCharacters, result.data.characters),
                        hasNextPage = result.data.hasNextPage
                    )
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
            val next = currentStaffMediaPage + 1
            val result = detailsRepository.getStaffProductionPage(staffId, next)
            if (result is Result.Success) {
                currentStaffMediaPage = next
                updateShown {
                    it.copy(
                        productionMedia = mergeProductionMedia(it.productionMedia, result.data.media),
                        productionMediaHasNextPage = result.data.hasNextPage
                    )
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
                favourite = newState
                updateShown { it.copy(isFavourite = newState) }
                when (detailsRepository.toggleStaffFavourite(staffId, newState)) {
                    is Result.Success -> {
                        // Keep optimistic state. Mutation success is sufficient;
                        // the paged response payload cannot be trusted to derive the new flag.
                        recentPages.staff.update(ownerId(), staffId) { it.copy(isFavourite = newState) }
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

    private fun updateShown(change: (StaffDetails) -> StaffDetails) = _uiState.update { state ->
        (state as? StaffDetailsUiState.Success)?.let { StaffDetailsUiState.Success(change(it.details)) } ?: state
    }
}

/** A refreshed first page over the page on screen, keeping what was paged in meanwhile. */
internal fun StaffDetails.refreshedOver(
    shown: StaffDetails?,
    charactersPagedIn: Boolean,
    creditsPagedIn: Boolean,
): StaffDetails {
    if (shown == null) return this
    var page = this
    if (charactersPagedIn) page = page.copy(voicedCharacters = shown.voicedCharacters, hasNextPage = shown.hasNextPage)
    if (creditsPagedIn) {
        page = page.copy(
            productionMedia = shown.productionMedia,
            productionMediaHasNextPage = shown.productionMediaHasNextPage
        )
    }
    return page
}