package com.anisync.android.presentation.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anisync.android.data.network.requestSource
import com.anisync.android.domain.AiringEpisode
import com.anisync.android.domain.CalendarRepository
import com.anisync.android.domain.DiscoverRepository
import com.anisync.android.domain.DetailsRepository
import com.anisync.android.domain.DiscoverSection
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.Result
import com.anisync.android.domain.map
import com.anisync.android.type.MediaType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject
import com.anisync.android.domain.MainTab
import com.anisync.android.domain.observeTab

@HiltViewModel
class DiscoverViewModel @Inject constructor(
    private val discoverRepository: DiscoverRepository,
    private val calendarRepository: CalendarRepository,
    private val detailsRepository: DetailsRepository,
    private val appSettings: com.anisync.android.data.AppSettings,
    private val tabReselectBus: com.anisync.android.domain.TabReselectBus
) : ViewModel() {

    val titleLanguage = appSettings.titleLanguage

    private val _uiState = MutableStateFlow(
        appSettings.discoverMediaType.value.let { type ->
            DiscoverUiState(
                mediaType = type,
                sectionOrder = visibleSections(type),
                hiddenSections = hiddenSections(type)
            )
        }
    )
    val uiState: StateFlow<DiscoverUiState> = _uiState.asStateFlow()

    /** What each rail was asked for and when, so only what is unknown or old goes to AniList. */
    private val rails = DiscoverRailMemory()

    /** The other tab's rails, kept so switching back inside their lifetime asks for nothing. */
    private val parked = HashMap<MediaType, DiscoverFeeds>()

    init {
        observeSectionOrder()
        loadRails(rails.dueOnOpen(_uiState.value.mediaType, _uiState.value.sectionOrder), keepOnError = true)
        observeTabReselect()
    }

    /** The bottom bar's reselect gestures: scroll back to the top, or open the search overlay. */
    private fun observeTabReselect() {
        tabReselectBus.observeTab(
            tab = MainTab.DISCOVER,
            scope = viewModelScope,
            onScrollToTop = { _uiState.update { s -> s.copy(scrollToTopRequest = s.scrollToTopRequest + 1) } },
            onSearch = { _uiState.update { s -> s.copy(searchOverlayRequest = s.searchOverlayRequest + 1) } }
        )
    }

    fun onAction(action: DiscoverAction) {
        when (action) {
            is DiscoverAction.OnMediaTypeChange -> onMediaTypeChange(action.type)
            is DiscoverAction.Refresh -> refresh()
            is DiscoverAction.ReorderSections -> reorderSections(action.order)
            is DiscoverAction.SetSectionVisible -> setSectionVisible(action.section, action.visible)
            is DiscoverAction.ResetSectionOrder -> resetSectionOrder()
            is DiscoverAction.AddToPlanning -> addToPlanning(action.media)
            is DiscoverAction.RetrySection -> retrySection(action.section)
            is DiscoverAction.RailVisible -> railVisible(action.section)
        }
    }

    private fun onMediaTypeChange(type: MediaType) {
        val current = _uiState.value
        if (current.mediaType == type) return
        appSettings.setDiscoverMediaType(type)
        // The tabs do not share a rail set, so the order changes with the tab. The rails do not
        // start over: the tab being left is parked and the other one comes back as it was.
        parked[current.mediaType] = current.feeds
        _uiState.update {
            it.copy(
                mediaType = type,
                feeds = parked.remove(type) ?: DiscoverFeeds(),
                sectionOrder = visibleSections(type),
                hiddenSections = hiddenSections(type)
            )
        }
        loadRails(rails.dueOnOpen(type, _uiState.value.sectionOrder), keepOnError = true)
    }

    private fun refresh() {
        val state = _uiState.value
        loadRails(rails.dueOnPull(state.mediaType, state.sectionOrder), keepOnError = false, isRefresh = true)
    }

    /** The list reached a rail nobody has asked for yet, or one whose answer is older than its lifetime. */
    private fun railVisible(section: DiscoverSection) {
        val type = _uiState.value.mediaType
        loadRails(rails.dueWhenSeen(type, listOf(section)), keepOnError = true)
    }

    /**
     * Asks for [sections] and lets each land on its own.
     *
     * The old version awaited all five media requests and, if any one of them failed, replaced the
     * whole screen with a single error. Each rail now writes only its own slice of the state, so a
     * failed request costs that rail and nothing else. Only the rails the viewer can see are asked
     * for, which is what [DiscoverRailMemory] decides: the airing timeline is anime only,
     * Releasing now is manga only, and a hidden rail never costs a request.
     *
     * [keepOnError] is for asks the viewer did not make. A rail that already shows something keeps
     * it when such an ask fails, while a pull or a Retry replaces it with the error.
     */
    private fun loadRails(
        sections: List<DiscoverSection>,
        keepOnError: Boolean,
        isRefresh: Boolean = false
    ) {
        val type = _uiState.value.mediaType
        val begun = sections.filter { rails.begin(type, it) }
        if (isRefresh) _uiState.update { it.copy(isRefreshing = true) }
        if (begun.isNotEmpty()) {
            publish(type) { feeds -> begun.fold(feeds) { f, section -> f.markLoading(section) } }
        }
        viewModelScope.launch(requestSource("discover.rails")) {
            val startTime = System.currentTimeMillis()
            begun.map { section -> launch { loadRail(type, section, keepOnError, isRefresh) } }.forEach { it.join() }

            if (isRefresh) {
                // The pull-to-refresh spinner reads as a glitch if it vanishes instantly.
                val elapsed = System.currentTimeMillis() - startTime
                if (elapsed < MIN_REFRESH_SPINNER_MS) delay(MIN_REFRESH_SPINNER_MS - elapsed)
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }

    /**
     * Writes a change to [type]'s rails. A tab switch mid-flight must not write the old tab's rail
     * over the new one, so an answer for the tab that is not showing lands in its parked rails.
     */
    private fun publish(type: MediaType, change: (DiscoverFeeds) -> DiscoverFeeds) {
        var showing = false
        _uiState.update { state ->
            showing = state.mediaType == type
            if (showing) state.copy(feeds = change(state.feeds)) else state
        }
        if (!showing) parked[type] = change(parked[type] ?: DiscoverFeeds())
    }

    private suspend fun loadRail(
        type: MediaType,
        section: DiscoverSection,
        keepOnError: Boolean,
        isRefresh: Boolean
    ) {
        when (section) {
            DiscoverSection.TRENDING -> settle(
                type, section, discoverRepository.getTrending(type), keepOnError,
                { it.trending }, { f, v -> f.copy(trending = v) }
            )
            DiscoverSection.POPULAR -> settle(
                type, section, discoverRepository.getPopular(type), keepOnError,
                { it.popular }, { f, v -> f.copy(popular = v) }
            )
            DiscoverSection.NOT_YET_RELEASED -> settle(
                type, section, discoverRepository.getNotYetReleased(type), keepOnError,
                { it.notYetReleased }, { f, v -> f.copy(notYetReleased = v) }
            )
            DiscoverSection.NEWLY_ADDED -> settle(
                type, section, discoverRepository.getNewlyAdded(type), keepOnError,
                { it.newlyAdded }, { f, v -> f.copy(newlyAdded = v) }
            )
            DiscoverSection.RELEASING_NOW -> settle(
                type, section, discoverRepository.getReleasing(type), keepOnError,
                { it.releasing }, { f, v -> f.copy(releasing = v) }
            )
            DiscoverSection.AIRING_TODAY -> settle(
                type, section, airingToday(isRefresh), keepOnError,
                { it.airingToday }, { f, v -> f.copy(airingToday = v) }
            )
            DiscoverSection.REVIEWS -> settle(
                type, section,
                discoverRepository.getRecentReviews(mediaType = type, page = 1, refresh = isRefresh).map { it.reviews },
                keepOnError,
                { it.reviews }, { f, v -> f.copy(reviews = v) }
            )
        }
    }

    /** Fold one rail's outcome into its own slot and tell the memory it is done. */
    private fun <T> settle(
        type: MediaType,
        section: DiscoverSection,
        result: Result<List<T>>,
        keepOnError: Boolean,
        read: (DiscoverFeeds) -> SectionFeed<T>,
        write: (DiscoverFeeds, SectionFeed<T>) -> DiscoverFeeds
    ) {
        rails.end(type, section, succeeded = result is Result.Success)
        publish(type) { feeds -> write(feeds, read(feeds).settled(result, keepOnError)) }
    }

    /**
     * Today's airing schedule, in the device's own day. `airingSchedules` is sorted by TIME, so the
     * list arrives in the order the timeline draws it. Manga has no counterpart, which is why this
     * only runs on the Anime tab. A window shown within the last hour comes from memory unless the
     * viewer pulled.
     */
    private suspend fun airingToday(isRefresh: Boolean): Result<List<AiringEpisode>> {
        val dayStart = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis / 1000
        return calendarRepository.getWeekSchedule(dayStart, dayStart + DAY_SECONDS, refresh = isRefresh)
    }

    /**
     * Add the spotlight title to Planning.
     *
     * No result handling beyond the request itself: the mutation writes through to Room, and the
     * card's own list indicator is fed by [com.anisync.android.presentation.util.LocalLibraryStatuses],
     * so a success shows up as the status chip replacing the button. The card gives the new row its
     * title half, so the save needs no details fetch.
     */
    private fun addToPlanning(media: LibraryEntry) {
        viewModelScope.launch(requestSource("discover.planning")) {
            detailsRepository.updateMediaListEntry(media.mediaId, LibraryStatus.PLANNING, card = media)
        }
    }

    /**
     * Re-run one rail's request.
     *
     * Reloading the whole screen to recover a single failed section would throw away six
     * responses that already arrived, and spend six requests against the rate limit to do it.
     */
    private fun retrySection(section: DiscoverSection) {
        val mediaType = _uiState.value.mediaType
        if (!section.supports(mediaType)) return
        loadRails(listOf(section), keepOnError = false)
    }

    /** Mirror the persisted rail order and hidden set into the state for the active tab. */
    private fun observeSectionOrder() {
        viewModelScope.launch {
            combine(
                appSettings.discoverAnimeSectionOrder,
                appSettings.discoverMangaSectionOrder,
                appSettings.hiddenDiscoverAnimeSections,
                appSettings.hiddenDiscoverMangaSections
            ) { _, _, _, _ -> Unit }.collect {
                _uiState.update { state ->
                    state.copy(
                        sectionOrder = visibleSections(state.mediaType),
                        hiddenSections = hiddenSections(state.mediaType)
                    )
                }
            }
        }
    }

    /** The stored order for [type], hidden rails removed. */
    private fun visibleSections(type: MediaType): List<DiscoverSection> {
        val hidden = hiddenSections(type)
        return orderedSections(type).filterNot { it in hidden }
    }

    /** The stored order for [type], hidden rails included, which is what the reorder sheet lists. */
    private fun orderedSections(type: MediaType): List<DiscoverSection> = DiscoverSection.resolveOrder(
        type,
        if (type == MediaType.ANIME) appSettings.discoverAnimeSectionOrder.value
        else appSettings.discoverMangaSectionOrder.value
    )

    private fun hiddenSections(type: MediaType): Set<DiscoverSection> =
        (
            if (type == MediaType.ANIME) appSettings.hiddenDiscoverAnimeSections.value
            else appSettings.hiddenDiscoverMangaSections.value
            )
            .mapNotNull(DiscoverSection::fromId)
            .toSet()

    /** Full order for the reorder sheet, hidden rails still in place. */
    fun sectionsForReorder(): List<DiscoverSection> = orderedSections(_uiState.value.mediaType)

    private fun reorderSections(order: List<DiscoverSection>) {
        appSettings.setDiscoverSectionOrder(_uiState.value.mediaType, order.map { it.id })
    }

    private fun setSectionVisible(section: DiscoverSection, visible: Boolean) {
        val type = _uiState.value.mediaType
        val hidden = hiddenSections(type)
        val next = if (visible) hidden - section else hidden + section
        appSettings.setHiddenDiscoverSections(type, next.map { it.id }.toSet())
    }

    private fun resetSectionOrder() {
        val type = _uiState.value.mediaType
        appSettings.setDiscoverSectionOrder(type, emptyList())
        appSettings.setHiddenDiscoverSections(type, emptySet())
    }
}

/** How long the refresh spinner stays up even when the network beats it. */
private const val MIN_REFRESH_SPINNER_MS = 800L

private const val DAY_SECONDS = 24L * 60 * 60
