package com.anisync.android.presentation.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.anisync.android.R
import com.anisync.android.data.TitleLanguage
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.parser.RichTextPlainText
import com.anisync.android.domain.url
import com.anisync.android.presentation.components.EmptyStateWithAction
import com.anisync.android.presentation.components.SearchField
import com.anisync.android.presentation.components.navigation.BackTrailButton
import com.anisync.android.presentation.details.offerAsHandoff
import com.anisync.android.presentation.navigation.DetailPanePlaceholder
import com.anisync.android.presentation.navigation.MediaListDetailScaffold
import com.anisync.android.presentation.navigation.MorphCardHost
import com.anisync.android.presentation.navigation.Morphs
import com.anisync.android.presentation.navigation.morphCard
import com.anisync.android.presentation.profile.util.formatProfileRelativeTime
import com.anisync.android.presentation.util.LocalAdaptiveInfo
import com.anisync.android.presentation.util.bouncyClickable
import com.anisync.android.presentation.util.selectedPaneItem
import com.anisync.android.presentation.util.toLabel
import com.anisync.android.util.getTitle

/**
 * The Notes journal, a searchable diary of every entry the viewer has annotated (#75).
 * Expanded and wider windows host the tapped media beside the notes list in a two-pane scaffold.
 */
@Composable
fun NotesJournalScreen(
    onBackClick: () -> Unit,
    onMediaClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    navController: NavHostController? = null,
    viewModel: NotesJournalViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedMediaId by rememberSaveable { mutableStateOf<Int?>(null) }

    if (LocalAdaptiveInfo.current.supportsTwoPane && navController != null) {
        val listIcon = ImageVector.vectorResource(R.drawable.ic_note_stack_24px)
        MediaListDetailScaffold(
            navController = navController,
            listIcon = listIcon,
            listLabel = R.string.notes_journal_title,
            modifier = modifier,
            selectedMediaId = selectedMediaId,
            onSelectedMediaIdChange = { selectedMediaId = it },
            gutterPadding = PaddingValues(16.dp),
            placeholderPane = {
                DetailPanePlaceholder(
                    icon = listIcon,
                    text = stringResource(R.string.notes_journal_title),
                )
            },
            listPane = { selectedId, onSelect ->
                NotesJournalListContent(
                    uiState = uiState,
                    onBackClick = onBackClick,
                    onQueryChange = viewModel::onQueryChange,
                    onMediaClick = onSelect,
                    selectedMediaId = selectedId,
                )
            },
        )
        return
    }

    NotesJournalListContent(
        uiState = uiState,
        onBackClick = onBackClick,
        onQueryChange = viewModel::onQueryChange,
        onMediaClick = onMediaClick,
        selectedMediaId = null,
        modifier = modifier,
    )
}

@Composable
private fun NotesJournalListContent(
    uiState: NotesJournalUiState,
    onBackClick: () -> Unit,
    onQueryChange: (String) -> Unit,
    onMediaClick: (Int) -> Unit,
    selectedMediaId: Int?,
    modifier: Modifier = Modifier,
) {
    val adaptive = LocalAdaptiveInfo.current
    val pageColor = MaterialTheme.colorScheme.surfaceContainer

    Scaffold(
        modifier = modifier,
        containerColor = pageColor,
        topBar = {
            Column(modifier = Modifier.background(pageColor)) {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.notes_journal_title),
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        BackTrailButton(
                            onClick = onBackClick,
                            contentDescription = stringResource(R.string.navigate_back)
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = pageColor)
                )
                if (uiState.totalCount > 0) {
                    SearchField(
                        query = uiState.query,
                        onQueryChange = onQueryChange,
                        placeholder = stringResource(R.string.notes_journal_search_hint),
                        modifier = Modifier.padding(
                            horizontal = dimensionResource(R.dimen.spacing_medium),
                            vertical = dimensionResource(R.dimen.spacing_small)
                        )
                    )
                }
            }
        }
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val sideInset = if (!adaptive.isPaneScoped && !adaptive.supportsTwoPane && adaptive.contentMaxWidth != Dp.Unspecified) {
                ((maxWidth - adaptive.contentMaxWidth) / 2).coerceAtLeast(0.dp)
            } else {
                0.dp
            }
            when {
                uiState.isLoading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                uiState.totalCount == 0 -> {
                    EmptyStateWithAction(
                        icon = ImageVector.vectorResource(R.drawable.ic_note_stack_24px),
                        title = stringResource(R.string.notes_journal_empty_title),
                        description = stringResource(R.string.notes_journal_empty_subtitle),
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                uiState.entries.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.notes_journal_no_results),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(dimensionResource(R.dimen.spacing_large))
                    )
                }

                else -> {
                    val basePadding = dimensionResource(R.dimen.spacing_medium)
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = basePadding + sideInset,
                            end = basePadding + sideInset,
                            top = basePadding,
                            bottom = basePadding,
                        ),
                        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.spacing_normal))
                    ) {
                        items(uiState.entries, key = { it.mediaId }) { entry ->
                            NoteJournalCard(
                                entry = entry,
                                titleLanguage = uiState.titleLanguage,
                                selected = entry.mediaId == selectedMediaId,
                                onClick = {
                                    entry.offerAsHandoff(isViewerEntry = true)
                                    onMediaClick(entry.mediaId)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteJournalCard(
    entry: LibraryEntry,
    titleLanguage: TitleLanguage,
    onClick: () -> Unit,
    selected: Boolean = false,
    modifier: Modifier = Modifier
) {
    val title = entry.getTitle(titleLanguage)
    val snippet = remember(entry.notes) { RichTextPlainText.markdownExcerpt(entry.notes.orEmpty()) }
        .ifEmpty { stringResource(R.string.notes) }
    val edited = entry.updatedAt?.takeIf { it > 0L }?.let { formatProfileRelativeTime(it) }
    val coverShape = RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp)

    MorphCardHost(modifier = modifier) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .selectedPaneItem(selected = selected)
            .bouncyClickable(
                onClick = onClick,
                role = Role.Button,
                onClickLabel = stringResource(R.string.a11y_action_open_details, title),
                clipShape = RoundedCornerShape(16.dp)
            )
            .morphCard(Morphs.titleKey(Morphs.NOTES, entry.mediaId), RoundedCornerShape(16.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(88.dp)
                    .aspectRatio(0.7f)
                    .clip(coverShape)
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(entry.cover.url() ?: entry.coverUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 20.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = snippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 18.sp
                )

                Spacer(modifier = Modifier.weight(1f))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = entry.status.toLabel(entry.type),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    if (edited != null) {
                        Text(
                            text = edited,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
    }
}
