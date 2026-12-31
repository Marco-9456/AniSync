package com.anisync.android.presentation.library.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.anisync.android.R
import com.anisync.android.data.TitleLanguage
import com.anisync.android.domain.ContentLimits
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryPriority
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.ScoreFormat
import com.anisync.android.domain.displayValue
import com.anisync.android.domain.max
import com.anisync.android.domain.sliderSteps
import com.anisync.android.domain.snap
import com.anisync.android.domain.url
import com.anisync.android.presentation.components.AppAlertDialog
import com.anisync.android.presentation.components.AppModalBottomSheet
import com.anisync.android.presentation.components.EmptyState
import com.anisync.android.presentation.components.alert.LocalToastManager
import com.anisync.android.presentation.components.alert.OverlayToastHost
import com.anisync.android.presentation.components.iconRes
import com.anisync.android.presentation.components.rememberControlledSliderState
import com.anisync.android.presentation.components.rememberSyncedTextFieldState
import com.anisync.android.presentation.components.toIndicatorKind
import com.anisync.android.presentation.util.LocalTitleLanguage
import com.anisync.android.presentation.util.rememberHapticFeedback
import com.anisync.android.presentation.util.toIconRes
import com.anisync.android.presentation.util.toLabel
import com.anisync.android.type.MediaType
import com.anisync.android.ui.theme.emphasis
import com.anisync.android.ui.theme.ListIndicatorKind
import com.anisync.android.ui.theme.listIndicatorColor
import com.anisync.android.util.getTitle
import java.text.DateFormat
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Date
import java.util.TimeZone
import kotlin.math.roundToInt

private val CardShape = RoundedCornerShape(20.dp)
private val ControlShape = RoundedCornerShape(16.dp)

/**
 * The edit sheet for one library entry.
 *
 * Ordered by what the sheet is actually opened for: progress leads, Save is pinned to the top bar
 * so it never scrolls out of reach, and the fields that are rarely touched fold away behind More
 * options. Remove lives at the bottom of that fold rather than beside Save.
 *
 * An [entry] with id 0 is a title on no list yet. The sheet then reads Add to list and Save is ready
 * as it opens, while closing it untouched still adds nothing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditLibraryEntrySheet(
    entry: LibraryEntry,
    titleLanguage: TitleLanguage = LocalTitleLanguage.current,
    scoreFormat: ScoreFormat = ScoreFormat.POINT_100,
    availableCustomLists: List<String> = emptyList(),
    advancedScoringCategories: List<String> = emptyList(),
    /** AniList is still being asked for the entry. Every control waits as a placeholder. */
    loading: Boolean = false,
    /** The entry could not be loaded, and the controls give way to the error block. */
    loadFailed: Boolean = false,
    /** A save is on its way. */
    saving: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (LibraryEntry) -> Unit,
    onDelete: () -> Unit,
    onRetry: () -> Unit = {}
) {
    // The form starts over from the entry AniList sent once it arrives, whatever the placeholder held.
    var status by rememberSaveable(entry.id, loading) { mutableStateOf(entry.status) }
    var progress by rememberSaveable(entry.id, loading) { mutableIntStateOf(entry.progress) }
    var progressVolumes by rememberSaveable(entry.id, loading) { mutableIntStateOf(entry.progressVolumes ?: 0) }
    var score by rememberSaveable(entry.id, loading) { mutableDoubleStateOf(entry.score ?: 0.0) }
    var notes by rememberSaveable(entry.id, loading) { mutableStateOf(entry.notes.orEmpty()) }
    var startedAt by rememberSaveable(entry.id, loading) { mutableStateOf(entry.startedAt) }
    var completedAt by rememberSaveable(entry.id, loading) { mutableStateOf(entry.completedAt) }
    var rewatches by rememberSaveable(entry.id, loading) { mutableIntStateOf(entry.rewatches) }
    // Raw, not the level: an untouched foreign 3..255 has to survive, and the repository decides
    // whether to send the field by comparing it to what was there before.
    var priority by rememberSaveable(entry.id, loading) { mutableIntStateOf(entry.priority) }
    var isPrivate by rememberSaveable(entry.id, loading) { mutableStateOf(entry.isPrivate) }
    var hiddenFromStatusLists by rememberSaveable(entry.id, loading) { mutableStateOf(entry.hiddenFromStatusLists) }
    var selectedCustomLists by remember(entry.id, loading) { mutableStateOf(entry.customLists.toSet()) }
    var advancedScores by remember(entry.id, loading) { mutableStateOf(entry.advancedScores) }

    var finishPromptDismissed by rememberSaveable(entry.id, loading) { mutableStateOf(false) }
    var moreExpanded by rememberSaveable { mutableStateOf(false) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    var showStartPicker by rememberSaveable { mutableStateOf(false) }
    var showCompletedPicker by rememberSaveable { mutableStateOf(false) }
    var numberPrompt by remember { mutableStateOf<NumberPrompt?>(null) }

    val isAnime = entry.type != MediaType.MANGA
    val total = if (isAnime) entry.totalEpisodes else entry.totalChapters
    val isNew = entry.id == 0
    val haptics = rememberHapticFeedback()
    val placeholder = if (loading) rememberPlaceholder() else null

    val hasChanges by remember(entry, loading) {
        derivedStateOf {
            status != entry.status ||
                progress != entry.progress ||
                progressVolumes != (entry.progressVolumes ?: 0) ||
                score != (entry.score ?: 0.0) ||
                notes != entry.notes.orEmpty() ||
                startedAt != entry.startedAt ||
                completedAt != entry.completedAt ||
                rewatches != entry.rewatches ||
                priority != entry.priority ||
                isPrivate != entry.isPrivate ||
                hiddenFromStatusLists != entry.hiddenFromStatusLists ||
                selectedCustomLists != entry.customLists.toSet() ||
                advancedScores != entry.advancedScores
        }
    }

    // The gate reads a plain holder rather than the derived state: confirmValueChange is captured
    // once when the sheet state is created and would otherwise keep answering for a clean entry.
    val dirty = remember { mutableStateOf(false) }
    LaunchedEffect(hasChanges) { dirty.value = hasChanges }

    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        confirmValueChange = { target ->
            if (target == SheetValue.Hidden && dirty.value) {
                showDiscardDialog = true
                false
            } else {
                true
            }
        }
    )

    fun edited() = entry.copy(
        status = status,
        progress = progress,
        progressVolumes = progressVolumes.takeIf { entry.type == MediaType.MANGA },
        score = score.takeIf { it > 0 },
        // The raw text goes out, empty string included: collapsing it to null makes the repository
        // send Optional.absent(), which leaves the old note on AniList instead of clearing it.
        notes = notes,
        startedAt = startedAt,
        completedAt = completedAt,
        rewatches = rewatches,
        priority = priority,
        customLists = selectedCustomLists.toList(),
        advancedScores = advancedScores,
        isPrivate = isPrivate,
        hiddenFromStatusLists = hiddenFromStatusLists
    )

    AppModalBottomSheet(
        onDismissRequest = { if (dirty.value) showDiscardDialog = true else onDismiss() },
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        confirmDismiss = {
            if (dirty.value) {
                showDiscardDialog = true
                false
            } else {
                true
            }
        }
    ) {
        // Hosted inside the sheet so a failed save renders above the sheet's scrim. The global host
        // sits in the app window, behind it, and a save that failed with nothing on screen is worse
        // than the silence it replaced: the spinner clears and the sheet just sits there.
        OverlayToastHost(toastManager = LocalToastManager.current)

        Column(modifier = Modifier.fillMaxWidth().imePadding()) {
            EditEntryTopBar(
                title = stringResource(if (isNew) R.string.edit_entry_add_title else R.string.edit_entry),
                saveEnabled = !loading && !loadFailed && !saving && (isNew || hasChanges),
                onClose = { if (hasChanges) showDiscardDialog = true else onDismiss() },
                onSave = {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onSave(edited())
                }
            )

            val loadingLabel = stringResource(R.string.a11y_edit_entry_loading)
            if (loadFailed) {
                LoadFailedBody(entry = entry, titleLanguage = titleLanguage, onRetry = onRetry)
            } else Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, bottom = 20.dp)
                    .navigationBarsPadding()
                    .then(
                        // The controls hold no entry yet, so a screen reader hears them as one line.
                        if (loading) Modifier.clearAndSetSemantics { contentDescription = loadingLabel } else Modifier
                    ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MediaRow(entry = entry, titleLanguage = titleLanguage)

                ProgressCard(
                    progress = progress,
                    total = total,
                    isAnime = isAnime,
                    volumes = if (isAnime) null else progressVolumes,
                    totalVolumes = entry.totalVolumes,
                    placeholder = placeholder,
                    onProgressChange = {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        progress = it.coerceIn(0, total ?: Int.MAX_VALUE)
                    },
                    onVolumesChange = {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        progressVolumes = it.coerceIn(0, entry.totalVolumes ?: Int.MAX_VALUE)
                    },
                    onTypeRequest = {
                        numberPrompt = NumberPrompt.Progress(progress, total)
                    }
                )

                val atTheEnd = total != null && total > 0 && progress >= total
                AnimatedVisibility(
                    visible = !loading && atTheEnd && status != LibraryStatus.COMPLETED && !finishPromptDismissed
                ) {
                    FinishPrompt(
                        isAnime = isAnime,
                        onDismiss = { finishPromptDismissed = true },
                        onConfirm = {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            status = LibraryStatus.COMPLETED
                            // A rewatch keeps the dates of the first time through.
                            val rewatching = entry.status == LibraryStatus.REPEATING || rewatches > entry.rewatches
                            if (completedAt == null && !rewatching) completedAt = todayUtcMillis()
                            finishPromptDismissed = true
                        }
                    )
                }

                StatusGrid(
                    status = status,
                    isAnime = isAnime,
                    placeholder = placeholder,
                    onSelect = {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        status = it
                    }
                )

                PriorityRow(
                    priority = LibraryPriority.of(priority),
                    placeholder = placeholder,
                    onSelect = {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        priority = it.raw
                    }
                )

                if (availableCustomLists.isNotEmpty()) {
                    CustomListsRow(
                        available = availableCustomLists,
                        selectedLists = selectedCustomLists,
                        placeholder = placeholder,
                        onToggle = { name ->
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            selectedCustomLists = if (name in selectedCustomLists) {
                                selectedCustomLists - name
                            } else {
                                selectedCustomLists + name
                            }
                        }
                    )
                }

                ScoreCard(
                    score = score,
                    scoreFormat = scoreFormat,
                    categories = advancedScoringCategories,
                    advancedScores = advancedScores,
                    onScoreChange = { score = it },
                    onClear = {
                        score = 0.0
                        advancedScores = emptyMap()
                    },
                    onCategoryChange = { name, value ->
                        val next = advancedScores.toMutableMap()
                        if (value <= 0.0) next.remove(name) else next[name] = value
                        advancedScores = next
                        // AniList treats the overall score as the average of the rated categories.
                        val rated = next.values.filter { it > 0.0 }
                        if (rated.isNotEmpty()) score = scoreFormat.snap(rated.average())
                    },
                    onTypeRequest = { numberPrompt = NumberPrompt.Score(score, scoreFormat) },
                    placeholder = placeholder
                )

                DateChips(
                    startedAt = startedAt,
                    completedAt = completedAt,
                    placeholder = placeholder,
                    onPickStart = { showStartPicker = true },
                    onPickCompleted = { showCompletedPicker = true },
                    onClearStart = { startedAt = null },
                    onClearCompleted = { completedAt = null }
                )

                MoreOptionsRow(
                    expanded = moreExpanded,
                    isAnime = isAnime,
                    placeholder = placeholder,
                    onToggle = { moreExpanded = !moreExpanded }
                )

                AnimatedVisibility(visible = moreExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        RewatchRow(
                            rewatches = rewatches,
                            isAnime = isAnime,
                            onChange = {
                                rewatches = it.coerceIn(ContentLimits.Rewatches.min, ContentLimits.Rewatches.max)
                            }
                        )

                        NotesField(notes = notes, onNotesChange = { notes = it })

                        PrivacyToggles(
                            isPrivate = isPrivate,
                            hiddenFromStatusLists = hiddenFromStatusLists,
                            onPrivateChange = { isPrivate = it },
                            onHiddenChange = { hiddenFromStatusLists = it }
                        )

                        // A title on no list has nothing to remove.
                        if (!isNew) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            RemoveRow(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    showDeleteDialog = true
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    numberPrompt?.let { prompt ->
        NumberPromptDialog(
            prompt = prompt,
            onDismiss = { numberPrompt = null },
            onConfirm = { value ->
                when (prompt) {
                    is NumberPrompt.Progress -> progress = value.roundToInt().coerceIn(0, total ?: Int.MAX_VALUE)
                    is NumberPrompt.Score -> score = value.coerceIn(0.0, scoreFormat.max)
                }
                numberPrompt = null
            }
        )
    }

    if (showDeleteDialog) {
        DeleteConfirmationDialog(
            onConfirm = {
                showDeleteDialog = false
                onDelete()
            },
            onDismiss = { showDeleteDialog = false }
        )
    }

    if (showDiscardDialog) {
        DiscardConfirmationDialog(
            onConfirm = {
                showDiscardDialog = false
                onDismiss()
            },
            onDismiss = { showDiscardDialog = false }
        )
    }

    if (showStartPicker) {
        DatePickerSheet(
            initialDate = startedAt,
            title = stringResource(R.string.start_date),
            onDateSelected = { startedAt = it },
            onDismiss = { showStartPicker = false }
        )
    }

    if (showCompletedPicker) {
        DatePickerSheet(
            initialDate = completedAt,
            title = stringResource(R.string.completed_date),
            onDateSelected = { completedAt = it },
            onDismiss = { showCompletedPicker = false }
        )
    }
}

/**
 * Asked once an entry has just been finished through a quick action (the last + or the Completed
 * status) and still has no score. It is the score half of [EditLibraryEntrySheet], built from the
 * same parts, so a score set here reads and behaves exactly like one set in the full sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScoreOnCompleteSheet(
    entry: LibraryEntry,
    titleLanguage: TitleLanguage,
    scoreFormat: ScoreFormat,
    advancedScoringCategories: List<String>,
    onDismiss: () -> Unit,
    onSave: (score: Double, advancedScores: Map<String, Double>, notes: String) -> Unit
) {
    var score by rememberSaveable(entry.mediaId) { mutableDoubleStateOf(0.0) }
    var notes by rememberSaveable(entry.mediaId) { mutableStateOf(entry.notes.orEmpty()) }
    var advancedScores by remember(entry.mediaId) { mutableStateOf(emptyMap<String, Double>()) }
    var typingScore by remember { mutableStateOf(false) }
    val haptics = rememberHapticFeedback()
    val isAnime = entry.type != MediaType.MANGA

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
        ),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        OverlayToastHost(toastManager = LocalToastManager.current)

        Column(modifier = Modifier.fillMaxWidth().imePadding()) {
            EditEntryTopBar(
                title = stringResource(
                    if (isAnime) R.string.score_prompt_title_anime else R.string.score_prompt_title_manga
                ),
                saveEnabled = score > 0 || notes != entry.notes.orEmpty(),
                onClose = onDismiss,
                onSave = {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onSave(score, advancedScores, notes)
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, bottom = 20.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MediaRow(entry = entry, titleLanguage = titleLanguage)

                ScoreCard(
                    score = score,
                    scoreFormat = scoreFormat,
                    categories = advancedScoringCategories,
                    advancedScores = advancedScores,
                    onScoreChange = { score = it },
                    onClear = {
                        score = 0.0
                        advancedScores = emptyMap()
                    },
                    onCategoryChange = { name, value ->
                        val next = advancedScores.toMutableMap()
                        if (value <= 0.0) next.remove(name) else next[name] = value
                        advancedScores = next
                        // AniList treats the overall score as the average of the rated categories.
                        val rated = next.values.filter { it > 0.0 }
                        if (rated.isNotEmpty()) score = scoreFormat.snap(rated.average())
                    },
                    onTypeRequest = { typingScore = true }
                )

                NotesField(notes = notes, onNotesChange = { notes = it })
            }
        }
    }

    if (typingScore) {
        NumberPromptDialog(
            prompt = NumberPrompt.Score(score, scoreFormat),
            onDismiss = { typingScore = false },
            onConfirm = { value ->
                score = value.coerceIn(0.0, scoreFormat.max)
                typingScore = false
            }
        )
    }
}

// ================== TOP BAR ==================

@Composable
private fun EditEntryTopBar(
    title: String,
    saveEnabled: Boolean,
    onClose: () -> Unit,
    onSave: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        IconButton(onClick = onClose) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.cancel),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )

        Button(
            onClick = onSave,
            enabled = saveEnabled,
            modifier = Modifier.height(40.dp),
            shape = RoundedCornerShape(20.dp),
            contentPadding = ButtonDefaults.ContentPadding
        ) {
            Text(
                text = stringResource(R.string.save),
                style = MaterialTheme.typography.labelLarge.emphasis()
            )
        }
    }
}

// ================== MEDIA ==================

@Composable
private fun MediaRow(entry: LibraryEntry, titleLanguage: TitleLanguage) {
    val title = entry.getTitle(titleLanguage)
    val isAnime = entry.type != MediaType.MANGA
    val total = if (isAnime) entry.totalEpisodes else entry.totalChapters
    val unit = stringResource(if (isAnime) R.string.stat_episodes else R.string.stat_chapters)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(entry.cover.url() ?: entry.coverUrl)
                .crossfade(200)
                .build(),
            contentDescription = stringResource(R.string.content_description_cover),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(width = 40.dp, height = 56.dp)
                .clip(RoundedCornerShape(10.dp))
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = listOfNotNull(
                    if (isAnime) stringResource(R.string.media_type_anime) else stringResource(R.string.media_type_manga),
                    total?.let { "$it $unit" }
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ================== PROGRESS ==================

@Composable
private fun ProgressCard(
    progress: Int,
    total: Int?,
    isAnime: Boolean,
    volumes: Int?,
    totalVolumes: Int?,
    onProgressChange: (Int) -> Unit,
    onVolumesChange: (Int) -> Unit,
    onTypeRequest: () -> Unit,
    placeholder: Placeholder? = null
) {
    val remaining = total?.let { (it - progress).coerceAtLeast(0) }
    val progressDescription = stringResource(
        R.string.a11y_progress_of,
        progress.toString(),
        total?.toString() ?: stringResource(R.string.unknown)
    )

    Surface(shape = CardShape, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp)
                .semantics(mergeDescendants = false) { contentDescription = progressDescription },
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    SectionLabel(
                        text = stringResource(
                            if (isAnime) R.string.edit_entry_episodes_watched else R.string.edit_entry_chapters_read
                        ),
                        modifier = Modifier.placeholder(placeholder, barHeight = LabelBarHeight)
                    )
                }
                if (remaining != null) {
                    Text(
                        text = if (remaining == 0) {
                            stringResource(if (isAnime) R.string.edit_entry_all_watched else R.string.edit_entry_all_read)
                        } else {
                            stringResource(R.string.edit_entry_remaining, remaining)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.placeholder(placeholder, barHeight = LabelBarHeight)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StepperButton(
                    icon = Icons.Default.Remove,
                    contentDescription = stringResource(R.string.cd_decrease_progress),
                    enabled = progress > 0,
                    onClick = { onProgressChange(progress - 1) },
                    placeholder = placeholder
                )

                ValueField(
                    value = progress.toString(),
                    suffix = total?.let { stringResource(R.string.edit_entry_of_total, it) },
                    onClick = onTypeRequest,
                    modifier = Modifier.weight(1f),
                    placeholder = placeholder
                )

                StepperButton(
                    icon = Icons.Default.Add,
                    contentDescription = stringResource(R.string.cd_increase_progress),
                    enabled = total == null || progress < total,
                    onClick = { onProgressChange(progress + 1) },
                    placeholder = placeholder
                )
            }

            if (volumes != null) {
                VolumesRow(
                    volumes = volumes,
                    totalVolumes = totalVolumes,
                    onChange = onVolumesChange,
                    placeholder = placeholder
                )
            }

            if (total != null && total > 0) {
                LinearProgressIndicator(
                    progress = { progress.toFloat() / total.toFloat() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .placeholder(placeholder),
                    // The default track is a container tone, which at zero progress reads as a
                    // full bar. This one has to read as empty at a glance.
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    strokeCap = StrokeCap.Round
                )
            }
        }
    }
}

/** Manga carry a second count AniList tracks separately, so volumes get their own row. */
@Composable
private fun VolumesRow(
    volumes: Int,
    totalVolumes: Int?,
    onChange: (Int) -> Unit,
    placeholder: Placeholder? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(modifier = Modifier.weight(1f)) {
            SectionLabel(
                text = stringResource(R.string.edit_entry_volumes_read),
                modifier = Modifier.placeholder(placeholder, barHeight = LabelBarHeight)
            )
        }
        FilledTonalIconButton(
            onClick = { onChange(volumes - 1) },
            enabled = volumes > 0 && placeholder == null,
            modifier = Modifier.size(36.dp).placeholder(placeholder, CircleShape)
        ) {
            Icon(
                imageVector = Icons.Default.Remove,
                contentDescription = stringResource(R.string.cd_decrease_progress),
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = if (totalVolumes != null) {
                stringResource(R.string.edit_entry_score_of_max, volumes, totalVolumes)
            } else {
                volumes.toString()
            },
            style = MaterialTheme.typography.titleSmall,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.width(64.dp).placeholder(placeholder, barHeight = LabelBarHeight)
        )
        FilledTonalIconButton(
            onClick = { onChange(volumes + 1) },
            enabled = (totalVolumes == null || volumes < totalVolumes) && placeholder == null,
            modifier = Modifier.size(36.dp).placeholder(placeholder, CircleShape)
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = stringResource(R.string.cd_increase_progress),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun StepperButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    placeholder: Placeholder? = null
) {
    FilledTonalIconButton(
        onClick = onClick,
        enabled = enabled && placeholder == null,
        modifier = Modifier.size(48.dp).placeholder(placeholder, CircleShape)
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription)
    }
}

/** The value doubles as the tap target for typing one in, which is the only sane way past 100. */
@Composable
private fun ValueField(
    value: String,
    suffix: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    stretch: Boolean = true,
    emphasised: Boolean = true,
    placeholder: Placeholder? = null
) {
    Surface(
        onClick = onClick,
        enabled = placeholder == null,
        modifier = modifier.height(48.dp).placeholder(placeholder, ControlShape),
        shape = ControlShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = if (stretch) Modifier.fillMaxWidth() else Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = value,
                style = if (emphasised) {
                    MaterialTheme.typography.headlineSmall
                } else {
                    MaterialTheme.typography.titleMedium
                },
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            if (suffix != null) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = suffix,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Reaching the last episode is the moment the entry is finished, so the sheet offers the two edits
 * that always follow rather than leaving them to be found separately.
 */
@Composable
private fun FinishPrompt(
    isAnime: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ControlShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Column(
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(
                            if (isAnime) R.string.edit_entry_finish_title_anime else R.string.edit_entry_finish_title_manga
                        ),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        text = stringResource(R.string.edit_entry_finish_body),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(R.string.edit_entry_finish_dismiss))
                }
                TextButton(onClick = onConfirm) {
                    Text(
                        text = stringResource(R.string.edit_entry_finish_apply),
                        style = MaterialTheme.typography.labelLarge.emphasis()
                    )
                }
            }
        }
    }
}

// ================== STATUS ==================

@Composable
private fun StatusGrid(
    status: LibraryStatus,
    isAnime: Boolean,
    onSelect: (LibraryStatus) -> Unit,
    placeholder: Placeholder? = null
) {
    val rows = listOf(
        listOf(LibraryStatus.CURRENT, LibraryStatus.REPEATING, LibraryStatus.COMPLETED),
        listOf(LibraryStatus.PLANNING, LibraryStatus.PAUSED, LibraryStatus.DROPPED)
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel(
            text = stringResource(R.string.filter_status),
            modifier = Modifier.placeholder(placeholder, barHeight = LabelBarHeight)
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    row.forEach { option ->
                        StatusCell(
                            status = option,
                            isAnime = isAnime,
                            isSelected = option == status,
                            onClick = { onSelect(option) },
                            modifier = Modifier.weight(1f),
                            placeholder = placeholder
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusCell(
    status: LibraryStatus,
    isAnime: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: Placeholder? = null
) {
    val kind = status.toIndicatorKind()
    val listColors = listIndicatorColor(kind)
    val label = stringResource(status.labelRes(isAnime))

    Surface(
        onClick = onClick,
        enabled = placeholder == null,
        modifier = modifier
            .height(64.dp)
            .placeholder(placeholder, ControlShape)
            .semantics { selected = isSelected },
        shape = ControlShape,
        color = if (isSelected) listColors.container else MaterialTheme.colorScheme.surfaceContainer,
        contentColor = if (isSelected) listColors.content else MaterialTheme.colorScheme.onSurfaceVariant,
        // Colour alone would carry the selection, so the ring gives it a second cue.
        border = if (isSelected) BorderStroke(1.5.dp, listColors.content) else null
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(kind.iconRes()),
                contentDescription = null,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun LibraryStatus.labelRes(isAnime: Boolean): Int = when (this) {
    LibraryStatus.CURRENT -> if (isAnime) R.string.status_watching else R.string.status_reading
    LibraryStatus.REPEATING -> if (isAnime) R.string.status_rewatching else R.string.status_rereading
    LibraryStatus.COMPLETED -> R.string.status_completed
    LibraryStatus.PLANNING -> R.string.status_planning
    LibraryStatus.PAUSED -> R.string.status_paused
    LibraryStatus.DROPPED -> R.string.status_dropped
    LibraryStatus.UNKNOWN -> R.string.filter_status
}

// ================== PRIORITY ==================

/**
 * Low / Medium / High, in the status grid's cell language one row shorter.
 *
 * AniList stores this as a 0..255 Int with no documented levels, so the three cells are the whole
 * vocabulary this client writes. Low is also what an entry that has never been touched reads as,
 * which is why nothing else in the app marks it.
 */
@Composable
private fun PriorityRow(
    priority: LibraryPriority,
    onSelect: (LibraryPriority) -> Unit,
    placeholder: Placeholder? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel(
            text = stringResource(R.string.priority),
            modifier = Modifier.placeholder(placeholder, barHeight = LabelBarHeight)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LibraryPriority.entries.forEach { level ->
                PriorityCell(
                    level = level,
                    isSelected = level == priority,
                    onClick = { onSelect(level) },
                    modifier = Modifier.weight(1f),
                    placeholder = placeholder
                )
            }
        }
    }
}

@Composable
private fun PriorityCell(
    level: LibraryPriority,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: Placeholder? = null
) {
    Surface(
        onClick = onClick,
        enabled = placeholder == null,
        modifier = modifier
            .height(56.dp)
            .placeholder(placeholder, ControlShape)
            .semantics { selected = isSelected },
        shape = ControlShape,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        contentColor = if (isSelected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        border = if (isSelected) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.onPrimary)
        } else {
            null
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(level.toIconRes()),
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = level.toLabel(),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ================== CUSTOM LISTS ==================

@Composable
private fun CustomListsRow(
    available: List<String>,
    selectedLists: Set<String>,
    onToggle: (String) -> Unit,
    placeholder: Placeholder? = null
) {
    val listColors = listIndicatorColor(ListIndicatorKind.CUSTOM)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel(
            text = stringResource(R.string.custom_lists),
            modifier = Modifier.placeholder(placeholder, barHeight = LabelBarHeight)
        )
        // Custom lists are user defined and unbounded, so they scroll rather than wrap the sheet
        // taller with every list the viewer owns.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            available.forEach { name ->
                val isSelected = name in selectedLists
                FilterChip(
                    selected = isSelected,
                    onClick = { onToggle(name) },
                    enabled = placeholder == null,
                    label = { Text(name) },
                    shape = RoundedCornerShape(10.dp),
                    leadingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else null,
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        selectedContainerColor = listColors.container,
                        selectedLabelColor = listColors.content,
                        selectedLeadingIconColor = listColors.content
                    ),
                    border = if (isSelected) null else {
                        FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = false,
                            borderColor = MaterialTheme.colorScheme.outlineVariant
                        )
                    },
                    modifier = Modifier
                        .placeholder(placeholder, RoundedCornerShape(10.dp))
                        .semantics { selected = isSelected }
                )
            }
        }
    }
}

// ================== SCORE ==================

@Composable
private fun ScoreCard(
    score: Double,
    scoreFormat: ScoreFormat,
    categories: List<String>,
    advancedScores: Map<String, Double>,
    onScoreChange: (Double) -> Unit,
    onClear: () -> Unit,
    onCategoryChange: (String, Double) -> Unit,
    onTypeRequest: () -> Unit,
    placeholder: Placeholder? = null
) {
    Surface(shape = CardShape, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // POINT_5 and POINT_3 are glyph scales on AniList, so they get their glyphs as targets
            // rather than a track cut into five or three.
            val glyphFormat = scoreFormat == ScoreFormat.POINT_5 || scoreFormat == ScoreFormat.POINT_3

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    SectionLabel(
                        text = stringResource(R.string.stat_score),
                        modifier = Modifier.placeholder(placeholder, barHeight = LabelBarHeight)
                    )
                }

                if (glyphFormat) {
                    Text(
                        text = if (score > 0) {
                            stringResource(R.string.edit_entry_score_of_max, score.toInt(), scoreFormat.max.toInt())
                        } else {
                            stringResource(R.string.no_score)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.placeholder(placeholder, barHeight = LabelBarHeight)
                    )
                } else {
                    ValueField(
                        value = if (score > 0) scoreFormat.displayValue(score) else stringResource(R.string.no_score),
                        suffix = if (score > 0) stringResource(R.string.edit_entry_of_total, scoreFormat.max.toInt()) else null,
                        onClick = onTypeRequest,
                        stretch = false,
                        emphasised = score > 0,
                        placeholder = placeholder
                    )
                }

                if (score > 0) {
                    TextButton(
                        onClick = onClear,
                        enabled = placeholder == null,
                        modifier = Modifier.placeholder(placeholder, barHeight = LabelBarHeight)
                    ) {
                        Text(text = stringResource(R.string.edit_entry_clear_score))
                    }
                }
            }

            when (scoreFormat) {
                ScoreFormat.POINT_5 -> StarRow(
                    score = score.toInt(),
                    onScoreChange = { onScoreChange(it.toDouble()) },
                    placeholder = placeholder
                )
                ScoreFormat.POINT_3 -> SmileyRow(
                    score = score.toInt(),
                    onScoreChange = { onScoreChange(it.toDouble()) },
                    placeholder = placeholder
                )
                else -> Slider(
                    state = rememberControlledSliderState(
                        value = score.toFloat().coerceIn(0f, scoreFormat.max.toFloat()),
                        valueRange = 0f..scoreFormat.max.toFloat(),
                        steps = scoreFormat.sliderSteps
                    ),
                    onValueChange = { onScoreChange(scoreFormat.snap(it.toDouble())) },
                    enabled = placeholder == null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .placeholder(placeholder, barHeight = TrackBarHeight)
                )
            }

            if (categories.isNotEmpty()) {
                CategoryScores(
                    categories = categories,
                    scores = advancedScores,
                    scoreFormat = scoreFormat,
                    onCategoryChange = onCategoryChange,
                    placeholder = placeholder
                )
            }
        }
    }
}

/**
 * AniList's advanced scoring: the viewer names the categories, rates any of them, and the overall
 * score follows their average. A category left at zero is unrated and stays out of that average.
 */
@Composable
private fun CategoryScores(
    categories: List<String>,
    scores: Map<String, Double>,
    scoreFormat: ScoreFormat,
    onCategoryChange: (String, Double) -> Unit,
    placeholder: Placeholder? = null
) {
    Surface(
        shape = ControlShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.placeholder(placeholder, ControlShape)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SectionLabel(text = stringResource(R.string.edit_entry_by_category))
            Text(
                text = stringResource(R.string.edit_entry_by_category_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            categories.forEach { category ->
                val value = scores[category] ?: 0.0
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = category,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (value > 0) scoreFormat.displayValue(value) else "–",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (value > 0) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Slider(
                        state = rememberControlledSliderState(
                            value = value.toFloat().coerceIn(0f, scoreFormat.max.toFloat()),
                            valueRange = 0f..scoreFormat.max.toFloat(),
                            steps = scoreFormat.sliderSteps
                        ),
                        onValueChange = { onCategoryChange(category, scoreFormat.snap(it.toDouble())) },
                        enabled = placeholder == null,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

/** Tapping the star that is already the score clears it, which is the only way back to unrated. */
@Composable
private fun StarRow(score: Int, onScoreChange: (Int) -> Unit, placeholder: Placeholder? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        (1..5).forEach { star ->
            IconButton(
                onClick = { onScoreChange(if (score == star) 0 else star) },
                enabled = placeholder == null,
                modifier = Modifier.placeholder(placeholder, CircleShape)
            ) {
                Icon(
                    imageVector = if (star <= score) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = stringResource(R.string.edit_entry_score_of_max, star, 5),
                    modifier = Modifier.size(32.dp),
                    tint = if (star <= score) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

/** The same three faces [formatScore] prints, sized as targets instead of thirds of a track. */
@Composable
private fun SmileyRow(score: Int, onScoreChange: (Int) -> Unit, placeholder: Placeholder? = null) {
    val faces = listOf(1 to ":(", 2 to ":|", 3 to ":)")

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        faces.forEach { (value, glyph) ->
            val selected = score == value
            Surface(
                onClick = { onScoreChange(if (selected) 0 else value) },
                enabled = placeholder == null,
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .placeholder(placeholder, ControlShape),
                shape = ControlShape,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                contentColor = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = glyph,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

// ================== DATES ==================

@Composable
private fun DateChips(
    startedAt: Long?,
    completedAt: Long?,
    onPickStart: () -> Unit,
    onPickCompleted: () -> Unit,
    onClearStart: () -> Unit,
    onClearCompleted: () -> Unit,
    placeholder: Placeholder? = null
) {
    // Fuzzy-date millis are UTC anchored (see DataMappers, issue #85), so the formatter has to read
    // them in UTC or it renders the day before for anyone behind the line.
    val formatter = remember {
        DateFormat.getDateInstance(DateFormat.MEDIUM).apply { timeZone = TimeZone.getTimeZone("UTC") }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DateChip(
            label = stringResource(R.string.edit_entry_started),
            date = startedAt?.let { formatter.format(Date(it)) },
            onClick = onPickStart,
            onClear = onClearStart,
            modifier = Modifier.weight(1f),
            placeholder = placeholder
        )
        DateChip(
            label = stringResource(R.string.edit_entry_finished),
            date = completedAt?.let { formatter.format(Date(it)) },
            onClick = onPickCompleted,
            onClear = onClearCompleted,
            modifier = Modifier.weight(1f),
            placeholder = placeholder
        )
    }
}

@Composable
private fun DateChip(
    label: String,
    date: String?,
    onClick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: Placeholder? = null
) {
    Surface(
        onClick = onClick,
        enabled = placeholder == null,
        modifier = modifier.height(56.dp).placeholder(placeholder, ControlShape),
        shape = ControlShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = if (date == null) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.DateRange,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (date != null) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        IconButton(onClick = onClear, modifier = Modifier.size(20.dp)) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.cd_clear_date),
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            Text(
                text = date ?: stringResource(R.string.edit_entry_add_date),
                style = MaterialTheme.typography.bodyMedium,
                color = if (date != null) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ================== MORE OPTIONS ==================

@Composable
private fun MoreOptionsRow(
    expanded: Boolean,
    isAnime: Boolean,
    onToggle: () -> Unit,
    placeholder: Placeholder? = null
) {
    Surface(
        onClick = onToggle,
        enabled = placeholder == null,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .placeholder(placeholder, ControlShape),
        shape = ControlShape,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.more_options),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f)
            )
            if (!expanded) {
                Text(
                    text = stringResource(
                        if (isAnime) R.string.edit_entry_more_summary_anime else R.string.edit_entry_more_summary_manga
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Default.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rotate(if (expanded) 180f else 0f)
            )
        }
    }
}

@Composable
private fun RewatchRow(
    rewatches: Int,
    isAnime: Boolean,
    onChange: (Int) -> Unit
) {
    val label = stringResource(if (isAnime) R.string.times_rewatched else R.string.times_reread)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        shape = ControlShape,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            modifier = Modifier
                .padding(start = 16.dp, end = 10.dp)
                .semantics(mergeDescendants = true) { contentDescription = "$label: $rewatches" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f)
            )
            FilledTonalIconButton(
                onClick = { onChange(rewatches - 1) },
                enabled = rewatches > 0,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Remove,
                    contentDescription = stringResource(R.string.cd_decrease_progress),
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = rewatches.toString(),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.width(26.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            FilledTonalIconButton(
                onClick = { onChange(rewatches + 1) },
                enabled = rewatches < ContentLimits.Rewatches.max,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.cd_increase_progress),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun NotesField(notes: String, onNotesChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel(text = stringResource(R.string.notes))
        OutlinedTextField(
            state = rememberSyncedTextFieldState(notes) { onNotesChange(ContentLimits.cap(it, ContentLimits.ListNotes.max)) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 92.dp),
            placeholder = { Text(text = stringResource(R.string.notes_placeholder)) },
            shape = ControlShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
            ),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Default
            ),
            lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 3, maxHeightInLines = 6)
        )
    }
}

@Composable
private fun PrivacyToggles(
    isPrivate: Boolean,
    hiddenFromStatusLists: Boolean,
    onPrivateChange: (Boolean) -> Unit,
    onHiddenChange: (Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionLabel(text = stringResource(R.string.privacy))
        ToggleRow(
            title = stringResource(R.string.private_entry),
            subtitle = stringResource(R.string.private_entry_desc),
            checked = isPrivate,
            onCheckedChange = onPrivateChange
        )
        ToggleRow(
            title = stringResource(R.string.hide_from_status_lists),
            subtitle = stringResource(R.string.hide_from_status_lists_desc),
            checked = hiddenFromStatusLists,
            onCheckedChange = onHiddenChange
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.labelLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun RemoveRow(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        shape = ControlShape,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.error
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = stringResource(R.string.edit_entry_remove),
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

// ================== DIALOGS ==================

/** The two values that are worth typing rather than dragging. */
private sealed interface NumberPrompt {
    data class Progress(val current: Int, val total: Int?) : NumberPrompt
    data class Score(val current: Double, val format: ScoreFormat) : NumberPrompt
}

@Composable
private fun NumberPromptDialog(
    prompt: NumberPrompt,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit
) {
    val decimals = prompt is NumberPrompt.Score && prompt.format == ScoreFormat.POINT_10_DECIMAL
    val initial = when (prompt) {
        is NumberPrompt.Progress -> prompt.current.toString()
        is NumberPrompt.Score -> if (prompt.current <= 0.0) "" else prompt.format.displayValue(prompt.current)
    }
    val textState = rememberTextFieldState(initial)
    val parsed = textState.text.toString().toDoubleOrNull()

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(
                    when (prompt) {
                        is NumberPrompt.Progress -> R.string.edit_entry_set_progress
                        is NumberPrompt.Score -> R.string.edit_entry_set_score
                    }
                )
            )
        },
        text = {
            OutlinedTextField(
                state = textState,
                inputTransformation = remember(decimals) {
                    InputTransformation {
                        val kept = asCharSequence().filter { it.isDigit() || (decimals && it == '.') }
                        if (kept.length != length) replace(0, length, kept)
                    }
                },
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (decimals) KeyboardType.Decimal else KeyboardType.Number,
                    imeAction = ImeAction.Done
                ),
                suffix = when (prompt) {
                    is NumberPrompt.Progress -> prompt.total?.let { { Text(stringResource(R.string.edit_entry_of_total, it)) } }
                    is NumberPrompt.Score -> {
                        { Text(stringResource(R.string.edit_entry_of_total, prompt.format.max.toInt())) }
                    }
                }
            )
        },
        confirmButton = {
            TextButton(
                onClick = { parsed?.let(onConfirm) },
                enabled = parsed != null
            ) {
                Text(text = stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
private fun DeleteConfirmationDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text(text = stringResource(R.string.action_remove)) },
        text = { Text(text = stringResource(R.string.delete_entry_confirm)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Text(text = stringResource(R.string.action_remove))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
private fun DiscardConfirmationDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.edit_entry_discard_title)) },
        text = { Text(text = stringResource(R.string.edit_entry_discard_body)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Text(text = stringResource(R.string.edit_entry_discard_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.edit_entry_keep_editing))
            }
        }
    )
}

@Composable
private fun DatePickerSheet(
    initialDate: Long?,
    title: String,
    onDateSelected: (Long?) -> Unit,
    onDismiss: () -> Unit
) {
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = initialDate,
        initialDisplayedMonthMillis = initialDate
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    onDateSelected(datePickerState.selectedDateMillis)
                    onDismiss()
                }
            ) {
                Text(text = stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.cancel))
            }
        }
    ) {
        CalendarAfterKeyboard(datePickerState) { pickerState ->
            DatePicker(
                state = pickerState,
                title = {
                    Text(
                        text = title,
                        modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp),
                        style = MaterialTheme.typography.labelLarge
                    )
                },
                headline = null
            )
        }
    }
}

// ================== SHARED ==================

@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        letterSpacing = 0.6.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.semantics { heading() }
    )
}

/** Fuzzy dates are UTC anchored, so "today" has to be UTC midnight and not the local one. */
private fun todayUtcMillis(): Long = LocalDate.now(ZoneOffset.UTC).toEpochDay() * 86_400_000L

// ================== LOADING ==================

private val LabelBarHeight = 12.dp
private val TrackBarHeight = 16.dp
private val PillShape = RoundedCornerShape(50)
private const val ShimmerSpan = 500f

/**
 * One shimmer for every control while the sheet waits for AniList. [placeholder] draws it in each
 * control's own bounds, so the sheet keeps its layout and nothing moves when the entry arrives.
 */
@Stable
private class Placeholder(private val colors: List<Color>, private val travel: State<Float>) {
    // Read while drawing, so the shimmer redraws the placeholders without recomposing the sheet.
    val brush: Brush
        get() {
            val at = travel.value
            return Brush.linearGradient(
                colors = colors,
                start = Offset(at - ShimmerSpan, at - ShimmerSpan),
                end = Offset(at, at)
            )
        }
}

@Composable
private fun rememberPlaceholder(): Placeholder {
    val scheme = MaterialTheme.colorScheme
    val colors = remember(scheme.surfaceContainerHighest, scheme.surfaceContainerHigh) {
        listOf(scheme.surfaceContainerHighest, scheme.surfaceContainerHigh, scheme.surfaceContainerHighest)
    }
    // The pace and sweep of shimmerEffect, which the other skeletons use.
    val travel = rememberInfiniteTransition(label = "placeholder").animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1200, easing = LinearEasing)),
        label = "placeholderTravel"
    )
    return remember(colors, travel) { Placeholder(colors, travel) }
}

/**
 * Draws [placeholder] in place of this control, filling [shape] or, with a [barHeight], as a bar across
 * the middle for a line of text or a track. With no placeholder the control draws as it always does.
 */
private fun Modifier.placeholder(
    placeholder: Placeholder?,
    shape: Shape = PillShape,
    barHeight: Dp? = null
): Modifier = if (placeholder == null) this else drawWithCache {
    val height = barHeight?.toPx()?.coerceAtMost(size.height) ?: size.height
    val outline = shape.createOutline(Size(size.width, height), layoutDirection, this)
    val top = (size.height - height) / 2f
    onDrawWithContent {
        translate(top = top) { drawOutline(outline, placeholder.brush) }
    }
}

/** In place of the controls when the entry could not be loaded, since a blank form would save over it. */
@Composable
private fun LoadFailedBody(entry: LibraryEntry, titleLanguage: TitleLanguage, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, bottom = 20.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MediaRow(entry = entry, titleLanguage = titleLanguage)
        EmptyState(
            icon = Icons.Default.CloudOff,
            title = stringResource(R.string.edit_entry_load_failed_title),
            description = stringResource(R.string.edit_entry_load_failed_desc),
            actionLabel = stringResource(R.string.edit_entry_retry),
            actionIcon = Icons.Default.Refresh,
            onAction = onRetry,
            emblemShape = RoundedCornerShape(22.dp)
        )
    }
}
