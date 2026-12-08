@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.anisync.android.presentation.discover.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.domain.ADULT_GENRES
import com.anisync.android.domain.ComparatorMode
import com.anisync.android.domain.IntComparatorFilter
import com.anisync.android.domain.IntRangeFilter
import com.anisync.android.domain.MediaTag
import com.anisync.android.domain.OriginCountry
import com.anisync.android.domain.ResultCategory
import com.anisync.android.domain.SearchFilters
import com.anisync.android.domain.SearchSort
import com.anisync.android.domain.SearchSortColumn
import com.anisync.android.presentation.components.filtersheet.FilterOptionGroup
import com.anisync.android.presentation.components.filtersheet.FilterSheetScaffold
import com.anisync.android.presentation.components.filtersheet.IncludeExcludeChip
import com.anisync.android.presentation.components.filtersheet.IncludeExcludeHint
import com.anisync.android.presentation.components.filtersheet.OptionPillGrid
import com.anisync.android.presentation.components.filtersheet.SegmentedChoice
import com.anisync.android.presentation.components.filtersheet.SheetFooterButton
import com.anisync.android.presentation.components.filtersheet.SheetSectionLabel
import com.anisync.android.presentation.components.filtersheet.TagChoice
import com.anisync.android.presentation.components.filtersheet.TagPickerSheet
import com.anisync.android.presentation.components.filtersheet.SortSheet
import com.anisync.android.presentation.components.filtersheet.TriState
import com.anisync.android.presentation.components.filtersheet.airingStatusTitle
import com.anisync.android.presentation.util.pluralStringResourceOrDefault
import com.anisync.android.presentation.util.toLabel
import com.anisync.android.type.MediaFormat
import com.anisync.android.type.MediaSeason
import com.anisync.android.type.MediaSource
import com.anisync.android.type.MediaStatus
import java.util.Calendar

enum class FilterId {
    ALL, SORT, GENRES, TAGS, FORMAT, STATUS, YEAR, MORE
}

/**
 * Every sheet the Discover filter bar opens. Edits stay in a draft until the viewer presses Apply.
 */
@Composable
fun SearchFilterSheetHost(
    openedFilter: FilterId?,
    filters: SearchFilters,
    category: ResultCategory,
    hasQuery: Boolean,
    matchingTitles: Int,
    scrollToBottomOnOpen: Boolean = false,
    genres: List<String>,
    tags: List<MediaTag>,
    showAdultContent: Boolean,
    onFiltersChange: (SearchFilters) -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    val footer: @Composable () -> Unit = {
        SheetFooterButton(
            text = "Terapkan",
            onClick = onApply
        )
    }
    when (openedFilter) {
        FilterId.ALL -> AnimeWStyleFilterSheet(
            filters = filters,
            category = category,
            hasQuery = hasQuery,
            matchingTitles = matchingTitles,
            scrollToBottomOnOpen = scrollToBottomOnOpen,
            genres = genres,
            tags = tags,
            showAdultContent = showAdultContent,
            onFiltersChange = onFiltersChange,
            onApply = onApply,
            onDismiss = onDismiss
        )
        FilterId.SORT -> SearchSortSheet(filters, category, hasQuery, onFiltersChange, onApply, onDismiss)
        FilterId.GENRES -> GenresSheet(filters, genres, showAdultContent, onFiltersChange, onDismiss, footer)
        FilterId.TAGS -> {
            val choices = remember(tags) {
                tags.map { TagChoice(name = it.name, category = it.category, isAdult = it.isAdult) }
            }
            TagPickerSheet(
                tags = choices,
                included = filters.tagsIncluded,
                excluded = filters.tagsExcluded,
                showAdult = showAdultContent,
                onSelectionChange = { included, excluded ->
                    onFiltersChange(filters.copy(tagsIncluded = included, tagsExcluded = excluded))
                },
                onDismiss = onDismiss,
                footer = footer
            )
        }
        FilterId.FORMAT -> FilterSheetScaffold(
            title = stringResource(R.string.library_filter_format),
            onDismiss = onDismiss,
            onReset = { onFiltersChange(filters.copy(formats = emptySet())) },
            resetEnabled = filters.formats.isNotEmpty(),
            footer = footer
        ) {
            OptionPillGrid(
                options = formatOptions(category),
                label = { it.toLabel() },
                isSelected = { it in filters.formats },
                onClick = { format -> onFiltersChange(filters.copy(formats = filters.formats.toggle(format))) },
                role = Role.Checkbox
            )
        }
        FilterId.STATUS -> FilterSheetScaffold(
            title = airingStatusTitle(manga = category == ResultCategory.MANGA),
            onDismiss = onDismiss,
            onReset = { onFiltersChange(filters.copy(statuses = emptySet())) },
            resetEnabled = filters.statuses.isNotEmpty(),
            footer = footer
        ) {
            OptionPillGrid(
                options = StatusOptions,
                label = { it.toLabel() },
                isSelected = { it in filters.statuses },
                onClick = { status -> onFiltersChange(filters.copy(statuses = filters.statuses.toggle(status))) },
                role = Role.Checkbox
            )
        }
        FilterId.YEAR -> YearAndSeasonSheet(filters, category, onFiltersChange, onDismiss, footer)
        FilterId.MORE -> MoreFiltersSheet(filters, category, onFiltersChange, onDismiss, footer)
        null -> Unit
    }
}


/** One consolidated Discover filter panel styled after AnimeW's single-sheet layout. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnimeWStyleFilterSheet(
    filters: SearchFilters,
    category: ResultCategory,
    hasQuery: Boolean,
    matchingTitles: Int,
    scrollToBottomOnOpen: Boolean,
    genres: List<String>,
    tags: List<MediaTag>,
    showAdultContent: Boolean,
    onFiltersChange: (SearchFilters) -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val footer: @Composable () -> Unit = {
        SheetFooterButton(text = "Terapkan", onClick = onApply)
    }
    FilterSheetScaffold(
        title = "Filter",
        onDismiss = onDismiss,
        onReset = { onFiltersChange(SearchFilters()) },
        resetEnabled = filters != SearchFilters(),
        scrollToBottomOnOpen = scrollToBottomOnOpen,
        footer = footer
    ) {
        // 1. Urutkan
        SheetSectionLabel("Urutkan")
        FilterChoiceChipGroup(
            options = sortColumns(category, hasQuery),
            label = { it.label() },
            isSelected = { it == filters.sort.column.on(category) },
            onClick = { onFiltersChange(filters.copy(sort = SearchSort(it, filters.sort.descending))) },
            singleSelection = true
        )

        Spacer(Modifier.height(18.dp))
        // 2. Tipe
        SheetSectionLabel("Tipe")
        FilterChoiceChipGroup(
            options = formatOptions(category),
            label = { format -> when (format) {
                MediaFormat.TV -> "TV"
                MediaFormat.MOVIE -> "Film"
                MediaFormat.ONA -> "ONA"
                MediaFormat.OVA -> "OVA"
                MediaFormat.TV_SHORT -> "TV Pendek"
                MediaFormat.SPECIAL -> "Special"
                MediaFormat.MUSIC -> "Musik"
                MediaFormat.MANGA -> "Manga"
                MediaFormat.NOVEL -> "Novel"
                MediaFormat.ONE_SHOT -> "Oneshot"
                else -> format.toLabel()
            } },
            isSelected = { it in filters.formats },
            onClick = { onFiltersChange(filters.copy(formats = filters.formats.toggle(it))) }
        )

        Spacer(Modifier.height(18.dp))
        // 3. Status
        SheetSectionLabel("Status")
        FilterChoiceChipGroup(
            options = StatusOptions,
            label = { it.toLabel() },
            isSelected = { it in filters.statuses },
            onClick = { onFiltersChange(filters.copy(statuses = filters.statuses.toggle(it))) }
        )

        Spacer(Modifier.height(18.dp))
        // 4. Negara
        SheetSectionLabel("Negara")
        FilterChoiceChipGroup(
            options = OriginCountry.entries,
            label = { country -> when (country) {
                OriginCountry.JAPAN -> "Jepang"
                OriginCountry.CHINA -> "Tiongkok"
                OriginCountry.SOUTH_KOREA -> "Korea Selatan"
                OriginCountry.TAIWAN -> "Taiwan"
            } },
            isSelected = { it == filters.country },
            onClick = { onFiltersChange(filters.copy(country = it.takeIf { it != filters.country })) },
            singleSelection = true
        )

        Spacer(Modifier.height(18.dp))
        // 5. Slider tahun rilis
        SheetSectionLabel("Tahun rilis")
        val startYear = (filters.yearRange.min ?: 1990).coerceIn(1990, currentYear)
        val endYear = (filters.yearRange.max ?: currentYear).coerceIn(startYear, currentYear)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(startYear.toString(), style = MaterialTheme.typography.titleMedium)
            Text(endYear.toString(), style = MaterialTheme.typography.titleMedium)
        }
        androidx.compose.material3.RangeSlider(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            value = startYear.toFloat()..endYear.toFloat(),
            onValueChange = { range ->
                val from = range.start.toInt()
                val to = range.endInclusive.toInt()
                onFiltersChange(filters.copy(
                    yearRange = if (from == 1990 && to == currentYear) IntRangeFilter()
                    else IntRangeFilter(from, to)
                ))
            },
            valueRange = 1990f..currentYear.toFloat()
        )

        // 6. Slider episode (batas minimum dan maksimum)
        if (category != ResultCategory.MANGA) {
            Spacer(Modifier.height(18.dp))
            SheetSectionLabel("Episode")
            val episodeMin = when (filters.episodes.mode) {
                ComparatorMode.AT_LEAST -> filters.episodes.value ?: 0
                ComparatorMode.EXACTLY -> filters.episodes.value ?: 0
                else -> 0
            }.coerceIn(0, 200)
            val episodeMax = (filters.episodes.maxValue
                ?: (if (filters.episodes.mode == ComparatorMode.AT_MOST) filters.episodes.value else null)
                ?: 200).coerceIn(episodeMin, 200)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(episodeMin.toString(), style = MaterialTheme.typography.titleMedium)
                Text(episodeMax.toString(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            androidx.compose.material3.RangeSlider(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                value = episodeMin.toFloat()..episodeMax.toFloat(),
                onValueChange = { range ->
                    val min = range.start.toInt()
                    val max = range.endInclusive.toInt()
                    onFiltersChange(filters.copy(episodes = if (min == 0 && max == 200) {
                        IntComparatorFilter()
                    } else {
                        IntComparatorFilter(
                            mode = if (min > 0) ComparatorMode.AT_LEAST else ComparatorMode.ANY,
                            value = min.takeIf { it > 0 },
                            maxValue = max.takeIf { it < 200 }
                        )
                    }))
                },
                valueRange = 0f..200f
            )
        }

        // 7. Slider skor (batas minimum dan maksimum)
        Spacer(Modifier.height(18.dp))
        SheetSectionLabel("Skor")
        val scoreMin = when (filters.score.mode) {
            ComparatorMode.AT_LEAST, ComparatorMode.EXACTLY -> filters.score.value ?: 0
            else -> 0
        }.coerceIn(0, 100)
        val scoreMax = (filters.score.maxValue
            ?: (if (filters.score.mode == ComparatorMode.AT_MOST) filters.score.value else null)
            ?: 100).coerceIn(scoreMin, 100)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("$scoreMin%", style = MaterialTheme.typography.titleMedium)
            Text("$scoreMax%", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
        androidx.compose.material3.RangeSlider(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            value = scoreMin.toFloat()..scoreMax.toFloat(),
            onValueChange = { range ->
                val min = range.start.toInt()
                val max = range.endInclusive.toInt()
                onFiltersChange(filters.copy(score = if (min == 0 && max == 100) {
                    IntComparatorFilter()
                } else {
                    IntComparatorFilter(
                        mode = if (min > 0) ComparatorMode.AT_LEAST else ComparatorMode.ANY,
                        value = min.takeIf { it > 0 },
                        maxValue = max.takeIf { it < 100 }
                    )
                }))
            },
            valueRange = 0f..100f
        )

        // 8. Chip tahun — terpisah dari slider tahun
        Spacer(Modifier.height(18.dp))
        SheetSectionLabel("Tahun")
        var showOlderYearChips by rememberSaveable {
            mutableStateOf((filters.yearRange.min ?: currentYear) < 2012)
        }
        val yearChips = if (showOlderYearChips) (1990..currentYear).toList().reversed()
            else (2012..currentYear).toList().reversed()
        FlowRow(
            modifier = Modifier.padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            yearChips.forEach { year ->
                IncludeExcludeChip(
                    label = year.toString(),
                    state = if (year == filters.yearRange.min && year == filters.yearRange.max)
                        TriState.INCLUDED else TriState.OFF,
                    onStateChange = { next ->
                        if (next != TriState.EXCLUDED) {
                            onFiltersChange(filters.copy(
                                yearRange = if (filters.yearRange.min == year && filters.yearRange.max == year)
                                    IntRangeFilter() else IntRangeFilter(year, year)
                            ))
                        }
                    }
                )
            }
            if (currentYear > 2012) {
                IncludeExcludeChip(
                    label = if (showOlderYearChips) "Tampilkan lebih sedikit"
                    else "Selengkapnya (+22)",
                    state = TriState.OFF,
                    onStateChange = { showOlderYearChips = !showOlderYearChips }
                )
            }
        }

        // 9. Musim
        if (category != ResultCategory.MANGA) {
            Spacer(Modifier.height(18.dp))
            SheetSectionLabel("Musim")
            FilterChoiceChipGroup(
                options = Seasons,
                label = { season -> when (season) {
                    MediaSeason.WINTER -> "Winter"
                    MediaSeason.SPRING -> "Spring"
                    MediaSeason.SUMMER -> "Summer"
                    MediaSeason.FALL -> "Fall"
                    else -> ""
                } },
                isSelected = { it == filters.season },
                onClick = { season -> onFiltersChange(filters.copy(season = season.takeIf { it != filters.season })) },
                singleSelection = true
            )
        }

        // 10. Genre
        Spacer(Modifier.height(18.dp))
        SheetSectionLabel("Genre")
        val visibleGenres = if (showAdultContent) genres else genres.filterNot { it in ADULT_GENRES }
        Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                visibleGenres.forEach { genre ->
                    IncludeExcludeChip(
                        label = genre,
                        state = when (genre) {
                            in filters.genresIncluded -> TriState.INCLUDED
                            in filters.genresExcluded -> TriState.EXCLUDED
                            else -> TriState.OFF
                        },
                        onStateChange = { selected ->
                            onFiltersChange(filters.copy(
                                genresIncluded = filters.genresIncluded.with(genre, selected == TriState.INCLUDED),
                                genresExcluded = filters.genresExcluded.with(genre, selected == TriState.EXCLUDED)
                            ))
                        }
                    )
                }
            }
        }

        // 11. Tags
        Spacer(Modifier.height(18.dp))
        SheetSectionLabel("Tags")
        Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Persentase minimum", style = MaterialTheme.typography.titleSmall)
                Text(
                    "${filters.minimumTagRank}%",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = filters.minimumTagRank.toFloat(),
                onValueChange = { value ->
                    onFiltersChange(filters.copy(minimumTagRank = value.toInt().coerceIn(0, 100)))
                },
                valueRange = 0f..100f
            )
            var showAllTags by rememberSaveable { mutableStateOf(false) }
            val visibleTags = if (showAllTags) tags else tags.take(16)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                visibleTags.forEach { tag ->
                    IncludeExcludeChip(
                        label = tag.name,
                        state = when (tag.name) {
                            in filters.tagsIncluded -> TriState.INCLUDED
                            in filters.tagsExcluded -> TriState.EXCLUDED
                            else -> TriState.OFF
                        },
                        onStateChange = { selected ->
                            onFiltersChange(filters.copy(
                                tagsIncluded = filters.tagsIncluded.with(tag.name, selected == TriState.INCLUDED),
                                tagsExcluded = filters.tagsExcluded.with(tag.name, selected == TriState.EXCLUDED)
                            ))
                        }
                    )
                }
                if (tags.size > 16) {
                    IncludeExcludeChip(
                        label = if (showAllTags) "Tampilkan lebih sedikit" else "Selengkapnya (+${tags.size - 16})",
                        state = TriState.OFF,
                        onStateChange = { showAllTags = !showAllTags }
                    )
                }
            }
        }

        // 12. Sumber
        Spacer(Modifier.height(18.dp))
        SheetSectionLabel("Sumber")
        FilterChoiceChipGroup(
            options = SourceOptions,
            label = { it.toLabel().orEmpty() },
            isSelected = { it in filters.sources },
            onClick = { onFiltersChange(filters.copy(sources = filters.sources.toggle(it))) }
        )

        // Hide My Anime selalu berada di bagian paling bawah.
        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text("Hide My Anime", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Sembunyikan anime yang sudah ada di daftar AniList kamu",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = filters.hideMyAnime,
                onCheckedChange = { onFiltersChange(filters.copy(hideMyAnime = it)) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> FilterChoiceChipGroup(
    options: List<T>,
    label: @Composable (T) -> String,
    isSelected: (T) -> Boolean,
    onClick: (T) -> Unit,
    singleSelection: Boolean = false
) {
    if (singleSelection) {
        // Material 3 segmented controls are used for mutually exclusive choices.
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
        ) {
            options.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = isSelected(option),
                    onClick = { onClick(option) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                    label = { Text(label(option), maxLines = 1) }
                )
            }
        }
    } else {
        // FilterChip communicates that several values can be active at once.
        FlowRow(
            modifier = Modifier.padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { option ->
                val selected = isSelected(option)
                FilterChip(
                    selected = selected,
                    onClick = { onClick(option) },
                    label = { Text(label(option)) },
                    leadingIcon = if (selected) {
                        { androidx.compose.material3.Icon(
                            imageVector = androidx.compose.material.icons.Icons.Default.Check,
                            contentDescription = null
                        ) }
                    } else null,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                )
            }
        }
    }
}

// =============================================================================
// SORT
// =============================================================================

/** These AniList sort modes are always shown and requested newest/highest first. */
private val DESCENDING_ONLY_SORTS = setOf(
    SearchSortColumn.POPULARITY,
    SearchSortColumn.RELEASE_DATE,
    SearchSortColumn.TRENDING,
    SearchSortColumn.SCORE
)

@Composable
private fun SearchSortSheet(
    filters: SearchFilters,
    category: ResultCategory,
    hasQuery: Boolean,
    onFiltersChange: (SearchFilters) -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    val sort = filters.sort
    SortSheet(
        columns = sortColumns(category, hasQuery),
        label = { it.label() },
        selected = sort.column.on(category),
        isAscending = sort.column !in DESCENDING_ONLY_SORTS && !sort.descending,
        hasDirection = sort.column.hasDirection && sort.column !in DESCENDING_ONLY_SORTS,
        onColumnPick = { column ->
            onFiltersChange(
                filters.copy(
                    sort = SearchSort(
                        column,
                        descending = column in DESCENDING_ONLY_SORTS || column.naturallyDescending
                    )
                )
            )
        },
        onDirectionChange = { ascending ->
            if (sort.column !in DESCENDING_ONLY_SORTS) {
                onFiltersChange(filters.copy(sort = sort.copy(descending = !ascending)))
            }
        },
        onReset = { onFiltersChange(filters.copy(sort = SearchSort())) },
        resetEnabled = sort != SearchSort(),
        onDismiss = onDismiss,
        footer = { SheetFooterButton(text = "Terapkan", onClick = onApply) }
    )
}

/**
 * Best match joins while a query is typed. Length columns only make sense for one type at a time,
 * so All leaves them out.
 */
internal fun sortColumns(category: ResultCategory, hasQuery: Boolean): List<SearchSortColumn> = listOf(
    SearchSortColumn.POPULARITY,
    SearchSortColumn.TRENDING,
    SearchSortColumn.SCORE,
    SearchSortColumn.TITLE,
    SearchSortColumn.RELEASE_DATE,
    SearchSortColumn.RANDOM
)

/** A length column named the way [category] reads it: Chapters on manga, Episodes on anime. */
internal fun SearchSortColumn.on(category: ResultCategory): SearchSortColumn = when (category) {
    ResultCategory.ANIME -> when (this) {
        SearchSortColumn.CHAPTERS -> SearchSortColumn.EPISODES
        SearchSortColumn.VOLUMES -> SearchSortColumn.DURATION
        else -> this
    }
    ResultCategory.MANGA -> when (this) {
        SearchSortColumn.EPISODES -> SearchSortColumn.CHAPTERS
        SearchSortColumn.DURATION -> SearchSortColumn.VOLUMES
        else -> this
    }
    else -> this
}

@Composable
internal fun SearchSortColumn.label(): String = stringResource(
    when (this) {
        SearchSortColumn.BEST_MATCH -> R.string.search_sort_best_match
        SearchSortColumn.RANDOM -> R.string.search_sort_random
        SearchSortColumn.POPULARITY -> R.string.search_sort_popularity
        SearchSortColumn.SCORE -> R.string.search_sort_score
        SearchSortColumn.TRENDING -> return "Trending"
        SearchSortColumn.FAVOURITES -> R.string.search_sort_favourites
        SearchSortColumn.RELEASE_DATE -> return "Terbaru"
        SearchSortColumn.UPDATED -> R.string.search_sort_updated
        SearchSortColumn.TITLE -> R.string.search_sort_title
        SearchSortColumn.EPISODES -> R.string.search_sort_episodes
        SearchSortColumn.DURATION -> R.string.search_sort_duration
        SearchSortColumn.CHAPTERS -> R.string.search_sort_chapters
        SearchSortColumn.VOLUMES -> R.string.search_sort_volumes
    }
)

// =============================================================================
// GENRES
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenresSheet(
    filters: SearchFilters,
    genres: List<String>,
    showAdult: Boolean,
    onFiltersChange: (SearchFilters) -> Unit,
    onDismiss: () -> Unit,
    footer: @Composable () -> Unit
) {
    val visibleGenres = remember(genres, showAdult) {
        if (showAdult) genres else genres.filterNot { it in ADULT_GENRES }
    }
    FilterSheetScaffold(
        title = stringResource(R.string.filter_genres),
        onDismiss = onDismiss,
        onReset = {
            onFiltersChange(filters.copy(genresIncluded = emptySet(), genresExcluded = emptySet()))
        },
        resetEnabled = filters.genresIncluded.isNotEmpty() || filters.genresExcluded.isNotEmpty(),
        footer = footer
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IncludeExcludeHint(counts = null)
            if (visibleGenres.isEmpty()) {
                Text(
                    text = stringResource(R.string.filter_loading_genres),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    visibleGenres.forEach { genre ->
                        IncludeExcludeChip(
                            label = genre,
                            state = when (genre) {
                                in filters.genresIncluded -> TriState.INCLUDED
                                in filters.genresExcluded -> TriState.EXCLUDED
                                else -> TriState.OFF
                            },
                            onStateChange = { state ->
                                onFiltersChange(
                                    filters.copy(
                                        genresIncluded = filters.genresIncluded.with(genre, state == TriState.INCLUDED),
                                        genresExcluded = filters.genresExcluded.with(genre, state == TriState.EXCLUDED)
                                    )
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

// =============================================================================
// FORMAT and STATUS
// =============================================================================

private val AnimeFormats = listOf(
    MediaFormat.TV, MediaFormat.MOVIE, MediaFormat.ONA, MediaFormat.OVA,
    MediaFormat.TV_SHORT, MediaFormat.SPECIAL, MediaFormat.MUSIC
)
private val MangaFormats = listOf(MediaFormat.MANGA, MediaFormat.NOVEL, MediaFormat.ONE_SHOT)

private fun formatOptions(category: ResultCategory): List<MediaFormat> = when (category) {
    ResultCategory.ANIME -> AnimeFormats
    ResultCategory.MANGA -> MangaFormats
    else -> AnimeFormats + MangaFormats
}

/** The order the Library lists them in, running before finished before not yet out. */
private val StatusOptions = listOf(
    MediaStatus.RELEASING,
    MediaStatus.FINISHED,
    MediaStatus.NOT_YET_RELEASED
)

// =============================================================================
// YEAR AND SEASON
// =============================================================================

private val Seasons = listOf(MediaSeason.WINTER, MediaSeason.SPRING, MediaSeason.SUMMER, MediaSeason.FALL)

/**
 * The season sits with the year it belongs to. It is anime only, so manga opens on the years.
 */
@Composable
private fun YearAndSeasonSheet(
    filters: SearchFilters,
    category: ResultCategory,
    onFiltersChange: (SearchFilters) -> Unit,
    onDismiss: () -> Unit,
    footer: @Composable () -> Unit
) {
    val showSeason = category != ResultCategory.MANGA
    FilterSheetScaffold(
        title = stringResource(R.string.filter_year_and_season),
        onDismiss = onDismiss,
        onReset = { onFiltersChange(filters.copy(season = null, yearRange = IntRangeFilter())) },
        resetEnabled = filters.season != null || filters.yearRange.isActive,
        scrollableBody = false,
        footer = footer
    ) {
        SheetSectionLabel(stringResource(R.string.filter_year))
        Spacer(Modifier.height(10.dp))
        YearPickerBody(filters, onFiltersChange)
        if (showSeason) {
            Spacer(Modifier.height(10.dp))
            SheetSectionLabel(stringResource(R.string.filter_season))
            Spacer(Modifier.height(10.dp))
            FilterChoiceChipGroup(
                options = Seasons,
                label = { it.toLabel().orEmpty() },
                isSelected = { it == filters.season },
                onClick = { season ->
                    onFiltersChange(filters.copy(season = season.takeIf { it != filters.season }))
                }
            )
        }
    }
}

/**
 * A year grid in the style of Material 3's own year picker, restricted to years. M3 keeps its year
 * picker private, so this mirrors its spec: 3 columns, bodyLarge, circular cells, primary-filled
 * endpoints, secondaryContainer in between, and a 1dp outline on this year when it is unpicked.
 *
 * Taps edit the [IntRangeFilter] (`min == max` is a single year):
 *   - empty, tap Y                → (Y, Y)
 *   - (A, A), tap A               → empty
 *   - (A, A), tap Y ≠ A           → (min(A, Y), max(A, Y))
 *   - (A, B), tap A or B          → the other endpoint alone
 *   - (A, B), tap any other Y     → (Y, Y)
 */
@Composable
private fun YearPickerBody(
    filters: SearchFilters,
    onFiltersChange: (SearchFilters) -> Unit
) {
    val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val maxYear = currentYear + 1
    val minYear = 1990
    var showOlderYears by rememberSaveable { mutableStateOf((filters.yearRange.min ?: currentYear) < 2012) }
    val years = remember(maxYear, showOlderYears) {
        if (showOlderYears) (minYear..maxYear).toList().reversed()
        else (2012..maxYear).toList().reversed()
    }

    val from = filters.yearRange.min
    val to = filters.yearRange.max
    val isRange = from != null && to != null && from != to
    val isSingle = from != null && to != null && from == to

    val onYearTap: (Int) -> Unit = { year ->
        val newRange = when {
            from == null || to == null -> IntRangeFilter(min = year, max = year)
            from == to && year == from -> IntRangeFilter()
            from == to -> IntRangeFilter(min = minOf(from, year), max = maxOf(from, year))
            year == from -> IntRangeFilter(min = to, max = to)
            year == to -> IntRangeFilter(min = from, max = from)
            else -> IntRangeFilter(min = year, max = year)
        }
        onFiltersChange(filters.copy(yearRange = newRange))
    }

    // Open on the picked start, else this year, with one row of context above it.
    val initialIdx = remember(maxYear) {
        val target = from ?: currentYear
        val itemIdx = (maxYear - target).coerceIn(0, years.size - 1)
        ((itemIdx / 3) - 1).coerceAtLeast(0) * 3
    }
    val gridState = rememberLazyGridState(initialFirstVisibleItemIndex = initialIdx)

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(
                when {
                    isRange -> R.string.year_picker_hint_range
                    isSingle -> R.string.year_picker_hint_single
                    else -> R.string.year_picker_hint_empty
                }
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
        Spacer(Modifier.height(10.dp))
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(3),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(items = years, key = { it }) { year ->
                val isEndpoint = year == from || year == to
                YearCell(
                    year = year,
                    isEndpoint = isEndpoint,
                    inRange = from != null && to != null && from != to && year > from && year < to,
                    isToday = year == currentYear && !isEndpoint,
                    onClick = { onYearTap(year) }
                )
            }
        }
        if (currentYear > 2012) {
            Surface(
                onClick = { showOlderYears = !showOlderYears },
                shape = MaterialTheme.shapes.small,
                color = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.padding(top = 10.dp)
            ) {
                Text(
                    if (showOlderYears) "Tampilkan lebih sedikit" else "Selengkapnya (+22)",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelLarge
                )
            }
            if (showOlderYears) {
                Text(
                    "Tahun lama ditampilkan",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 4.dp, top = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun YearCell(
    year: Int,
    isEndpoint: Boolean,
    inRange: Boolean,
    isToday: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = when {
            isEndpoint -> MaterialTheme.colorScheme.primary
            inRange -> MaterialTheme.colorScheme.secondaryContainer
            else -> Color.Transparent
        },
        contentColor = when {
            isEndpoint -> MaterialTheme.colorScheme.onPrimary
            inRange -> MaterialTheme.colorScheme.onSecondaryContainer
            isToday -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        border = if (isToday) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
    ) {
        Box(
            modifier = Modifier.padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(text = year.toString(), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

// =============================================================================
// MORE
// =============================================================================

/** The filters too rare for a chip of their own, as groups that open in place, one at a time. */
@Composable
private fun MoreFiltersSheet(
    filters: SearchFilters,
    category: ResultCategory,
    onFiltersChange: (SearchFilters) -> Unit,
    onDismiss: () -> Unit,
    footer: @Composable () -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    fun toggle(key: String) {
        expanded = if (expanded == key) null else key
    }
    val any = stringResource(R.string.filter_any)
    val groupPill = MaterialTheme.colorScheme.surfaceContainerHighest

    FilterSheetScaffold(
        title = stringResource(R.string.filter_more_title),
        onDismiss = onDismiss,
        onReset = {
            onFiltersChange(
                filters.copy(
                    sources = emptySet(),
                    country = null,
                    score = IntComparatorFilter(),
                    episodes = IntComparatorFilter(),
                    hideMyAnime = false
                )
            )
        },
        resetEnabled = filters.sources.isNotEmpty() || filters.country != null ||
            filters.score.isActive || filters.episodes.isActive || filters.hideMyAnime,
        footer = footer
    ) {
        SheetSectionLabel(stringResource(R.string.filter_source))
        Spacer(Modifier.height(10.dp))
        OptionPillGrid(
            options = SourceOptions,
            label = { it.toLabel().orEmpty() },
            isSelected = { it in filters.sources },
            onClick = { source -> onFiltersChange(filters.copy(sources = filters.sources.toggle(source))) },
            horizontalPadding = 0.dp,
            idleColor = groupPill,
            role = Role.Checkbox
        )
        Spacer(Modifier.height(18.dp))

        FilterOptionGroup(
            label = stringResource(R.string.filter_country),
            summary = filters.country?.toLabel() ?: any,
            expanded = expanded == "country",
            onToggle = { toggle("country") }
        ) {
            OptionPillGrid(
                options = OriginCountry.entries,
                label = { it.toLabel() },
                isSelected = { it == filters.country },
                onClick = { country ->
                    onFiltersChange(filters.copy(country = country.takeIf { it != filters.country }))
                },
                horizontalPadding = 0.dp,
                idleColor = groupPill
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SheetSectionLabel(stringResource(R.string.filter_mean_score))
            val minimumScore = if (filters.score.mode == ComparatorMode.AT_LEAST) {
                filters.score.value ?: 0
            } else {
                0
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$minimumScore%",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = minimumScore.toFloat(),
                onValueChange = { value ->
                    val score = value.toInt()
                    onFiltersChange(
                        filters.copy(
                            score = if (score == 0) IntComparatorFilter()
                            else IntComparatorFilter(ComparatorMode.AT_LEAST, score)
                        )
                    )
                },
                valueRange = 0f..100f,
                steps = 99
            )
        }

        if (category != ResultCategory.MANGA) {
            FilterOptionGroup(
                label = stringResource(R.string.filter_episodes),
                summary = filters.episodes.summary() ?: any,
                expanded = expanded == "episodes",
                onToggle = { toggle("episodes") }
            ) {
                ThresholdBody(
                    filter = filters.episodes,
                    values = (1..200).toList(),
                    defaultValue = 12,
                    onChange = { onFiltersChange(filters.copy(episodes = it)) }
                )
            }
        }


    }
}

private val SourceOptions = MediaSource.entries.filter { it != MediaSource.UNKNOWN__ }

/**
 * A threshold's mode on the connected selector, then its value on the wheel. The wheel only shows
 * once there is a value to pick.
 */
@Composable
private fun ThresholdBody(
    filter: IntComparatorFilter,
    values: List<Int>,
    defaultValue: Int,
    onChange: (IntComparatorFilter) -> Unit,
    suffix: String = ""
) {
    val modes = ComparatorMode.entries
    SegmentedChoice(
        labels = modes.map { it.label() },
        selectedIndex = modes.indexOf(filter.mode),
        onSelect = { index ->
            val mode = modes[index]
            onChange(
                IntComparatorFilter(
                    mode = mode,
                    value = if (mode == ComparatorMode.ANY) null else filter.value ?: defaultValue
                )
            )
        },
        idleColor = MaterialTheme.colorScheme.surfaceContainerHighest
    )
    if (filter.mode != ComparatorMode.ANY) {
        val labels = remember(values, suffix) { values.map { "$it$suffix" } }
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .padding(top = 12.dp)
                .fillMaxWidth()
        ) {
            WheelPicker(
                items = labels,
                selectedIndex = values.indexOf(filter.value ?: defaultValue).coerceAtLeast(0),
                onSelectedIndexChange = { index -> onChange(filter.copy(value = values[index])) },
                itemHeight = 32.dp
            )
        }
    }
}

@Composable
private fun ComparatorMode.label(): String = stringResource(
    when (this) {
        ComparatorMode.ANY -> R.string.filter_any
        ComparatorMode.AT_LEAST -> R.string.filter_at_least
        ComparatorMode.AT_MOST -> R.string.filter_at_most
        ComparatorMode.EXACTLY -> R.string.filter_exactly
    }
)

/** "At least 75%". Null while the threshold is off. */
@Composable
private fun IntComparatorFilter.summary(suffix: String = ""): String? {
    val shown = value?.let { "$it$suffix" } ?: return null
    return when (mode) {
        ComparatorMode.ANY -> null
        ComparatorMode.AT_LEAST -> stringResource(R.string.filter_at_least_value, shown)
        ComparatorMode.AT_MOST -> stringResource(R.string.filter_at_most_value, shown)
        ComparatorMode.EXACTLY -> stringResource(R.string.filter_exactly_value, shown)
    }
}

private fun <T> Set<T>.toggle(item: T): Set<T> = if (item in this) this - item else this + item

private fun Set<String>.with(item: String, present: Boolean): Set<String> =
    if (present) this + item else this - item
