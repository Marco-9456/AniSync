package com.anisync.android.presentation.entryeditor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anisync.android.R
import com.anisync.android.data.AppSettings
import com.anisync.android.data.account.AccountStore
import com.anisync.android.data.network.requestSource
import com.anisync.android.domain.DetailsRepository
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryRepository
import com.anisync.android.domain.LibraryTabs
import com.anisync.android.domain.Result
import com.anisync.android.domain.ScoreFormat
import com.anisync.android.domain.titleOnly
import com.anisync.android.presentation.components.alert.ToastManager
import com.anisync.android.presentation.components.alert.ToastType
import com.anisync.android.type.MediaType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The entry editor a held cover opens, one for the whole app. */
@HiltViewModel
class EntryEditorViewModel @Inject constructor(
    private val loader: EntryEditorLoader,
    private val libraryRepository: LibraryRepository,
    private val detailsRepository: DetailsRepository,
    private val toastManager: ToastManager,
    accountStore: AccountStore,
    appSettings: AppSettings,
    val holdTip: EntryHoldTip,
) : ViewModel() {

    private data class Sheet(
        val entry: LibraryEntry? = null,
        val loading: Boolean = false,
        val loadFailed: Boolean = false,
        val saving: Boolean = false,
    )

    private data class Settings(
        val scoreFormat: ScoreFormat,
        val animeLists: List<String>,
        val mangaLists: List<String>,
        val animeScoring: List<String>,
        val mangaScoring: List<String>,
    )

    private val sheet = MutableStateFlow(Sheet())
    private var card: LibraryEntry? = null
    private var loadJob: Job? = null

    private val settings = combine(
        appSettings.userScoreFormat,
        appSettings.animeListOrder.map { order -> order.filter(LibraryTabs::isCustomList) },
        appSettings.mangaListOrder.map { order -> order.filter(LibraryTabs::isCustomList) },
        combine(appSettings.animeAdvancedScoring, appSettings.animeAdvancedScoringEnabled) { categories, on ->
            if (on) categories else emptyList()
        },
        combine(appSettings.mangaAdvancedScoring, appSettings.mangaAdvancedScoringEnabled) { categories, on ->
            if (on) categories else emptyList()
        },
        ::Settings
    )

    val uiState: StateFlow<EntryEditorUiState> = combine(sheet, settings) { sheet, settings ->
        val manga = sheet.entry?.type == MediaType.MANGA
        EntryEditorUiState(
            entry = sheet.entry,
            loading = sheet.loading,
            loadFailed = sheet.loadFailed,
            saving = sheet.saving,
            scoreFormat = settings.scoreFormat,
            customLists = if (manga) settings.mangaLists else settings.animeLists,
            advancedScoring = if (manga) settings.mangaScoring else settings.animeScoring,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EntryEditorUiState())

    /** Holding a cover does nothing without an account to keep the entry on. */
    val canHold: StateFlow<Boolean> = accountStore.activeAccount
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, accountStore.activeAccount.value != null)

    init {
        // The app-wide host outlives an account switch, and a sheet opened under one account must
        // not save under the next.
        viewModelScope.launch {
            accountStore.activeAccount.map { it?.id }.distinctUntilChanged().drop(1).collect { close() }
        }
    }

    fun onAction(action: EntryEditorAction) {
        when (action) {
            is EntryEditorAction.Open -> open(action.card)
            EntryEditorAction.Retry -> card?.let(::load)
            is EntryEditorAction.Save -> save(action.entry)
            EntryEditorAction.Delete -> delete()
            EntryEditorAction.Dismiss -> close()
        }
    }

    private fun open(card: LibraryEntry) {
        if (sheet.value.entry != null) return
        holdTip.noteHeld()
        this.card = card
        load(card)
    }

    private fun load(card: LibraryEntry) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            // The heading tells a title on a list from one on none while the controls still wait.
            val row = libraryRepository.getEntry(card.mediaId)
            sheet.value = Sheet(entry = row ?: card.titleOnly(), loading = true)
            sheet.value = when (val draft = loader.load(card, SOURCE_OPEN)) {
                is EntryDraft.Ready -> Sheet(entry = draft.entry)
                is EntryDraft.Failed -> sheet.value.copy(loading = false, loadFailed = true)
            }
        }
    }

    private fun save(edited: LibraryEntry) {
        val current = sheet.value
        val baseline = current.entry?.takeIf { it.mediaId == edited.mediaId } ?: return
        if (current.loading || current.saving) return
        sheet.value = current.copy(saving = true)
        viewModelScope.launch(requestSource(SOURCE_SAVE)) {
            val result = libraryRepository.updateEntry(edited, baseline)
            // The sheet may have been closed while saving, and another opened since.
            val stillOpen = sheet.value.entry?.mediaId == baseline.mediaId
            when (result) {
                is Result.Success -> {
                    if (stillOpen) close()
                    // A new entry shows up as the mark on its cover, a change to one has nowhere to show.
                    if (baseline.id != 0) toastManager.showToast(ToastType.SUCCESS, R.string.edit_entry_updated)
                }
                // The sheet stays open with the edits in it, to try again.
                is Result.Error -> {
                    if (stillOpen) sheet.update { it.copy(saving = false) }
                    toastManager.showResultError(result)
                }
            }
        }
    }

    private fun delete() {
        val entry = sheet.value.entry?.takeIf { it.id != 0 } ?: return
        close()
        viewModelScope.launch(requestSource(SOURCE_DELETE)) {
            when (val result = detailsRepository.deleteMediaListEntry(entry.id, entry.mediaId)) {
                is Result.Success -> toastManager.showToast(ToastType.SUCCESS, R.string.entry_deleted)
                is Result.Error -> toastManager.showResultError(result)
            }
        }
    }

    private fun close() {
        loadJob?.cancel()
        card = null
        sheet.value = Sheet()
    }

    private companion object {
        const val SOURCE_OPEN = "editor.open"
        const val SOURCE_SAVE = "editor.save"
        const val SOURCE_DELETE = "editor.delete"
    }
}
