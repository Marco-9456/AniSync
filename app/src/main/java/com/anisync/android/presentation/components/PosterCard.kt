package com.anisync.android.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.anisync.android.R
import com.anisync.android.data.TitleLanguage
import com.anisync.android.domain.url
import com.anisync.android.presentation.details.MediaHandoffs
import com.anisync.android.presentation.details.offerAsHandoff
import com.anisync.android.presentation.entryeditor.EntryHoldTipAnchor
import com.anisync.android.presentation.entryeditor.rememberEntryHold
import com.anisync.android.presentation.navigation.MorphCardHost
import com.anisync.android.presentation.navigation.Morphs
import com.anisync.android.presentation.navigation.coverFlight
import com.anisync.android.presentation.navigation.coverMorphCard
import com.anisync.android.presentation.util.AppMotion
import com.anisync.android.presentation.util.LocalLibraryStatuses
import com.anisync.android.presentation.util.LocalTitleLanguage
import com.anisync.android.presentation.util.TransitionKeys
import com.anisync.android.presentation.util.bouncyCombinedClickable
import com.anisync.android.presentation.util.coverCacheKey
import com.anisync.android.ui.theme.ExpressiveShapes
import com.anisync.android.util.getTitle

/**
 * A shared media card component that displays a poster image with a gradient overlay and title.
 * Used in Grids (SectionGridScreen) and horizontal lists (ProfileScreen).
 *
 * @param title Media title to display
 * @param coverUrl URL for the poster image
 * @param mediaId Unique ID for shared element transitions
 * @param onClick Click handler
 * @param sharedTransitionScope Scope for shared element animations
 * @param animatedVisibilityScope Scope for visibility animations
 * @param modifier Composable modifier
 * @param transitionPrefix Unique prefix for shared transition keys (e.g., "discover", "library") to avoid collisions
 * @param aspectRatio Aspect ratio of the card (default 0.7f for standard posters)
 * @param shape Shape of the card corners
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun PosterCard(
    item: com.anisync.android.domain.LibraryEntry,
    titleLanguage: TitleLanguage = LocalTitleLanguage.current,
    onClick: () -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    modifier: Modifier = Modifier,
    transitionPrefix: String = TransitionKeys.POSTER,
    aspectRatio: Float = 0.7f,
    shape: Shape = ExpressiveShapes.mediaCover
) {
    PrepareArtworkPalette(item.coverColor)
    val spatialSpec = AppMotion.rememberSlowSpatialSpec()
    val title = item.getTitle(titleLanguage)
    val listStatus = LocalLibraryStatuses.current[item.mediaId]
    val hold = rememberEntryHold(item.mediaId) { item }

    val coverKey = TransitionKeys.cover(transitionPrefix, item.mediaId)
    val coverData = item.cover.url() ?: item.coverUrl
    val cacheKey = coverCacheKey(transitionPrefix, item.mediaId, coverData)
    val context = LocalContext.current
    val imageRequest = remember(context, coverData, cacheKey) {
        ImageRequest.Builder(context)
            .data(coverData)
            .crossfade(true)
            .placeholderMemoryCacheKey(cacheKey)
            .memoryCacheKey(cacheKey)
            .build()
    }

    with(sharedTransitionScope) {
        MorphCardHost(modifier = modifier) {
            Card(
                shape = shape,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .bouncyCombinedClickable(
                        onClick = {
                            item.offerAsHandoff(onList = listStatus)
                            MediaHandoffs.offerCoverKey(item.mediaId, cacheKey)
                            onClick()
                        },
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.a11y_action_open_details, title),
                        onLongClickLabel = hold?.label,
                        clipShape = shape,
                        onLongClick = hold?.onHold
                    )
                    .then(coverMorphCard(Morphs.titleKey(transitionPrefix, item.mediaId), animatedVisibilityScope, shape))
            ) {
                // Keep artwork, gradient, badge and title inside the cover flight container so the
                // scrim and list indicator crossfade smoothly instead of stranding or popping.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(aspectRatio)
                        .coverFlight(coverKey, sharedTransitionScope, animatedVisibilityScope, shape, spec = spatialSpec)
                        .clip(shape)
                ) {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = stringResource(R.string.a11y_media_poster, title),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Gradient overlay at bottom for text readability
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.7f)
                                    )
                                )
                            )
                    )

                    // Top corner: this card prints its title over the bottom of the poster.
                    listStatus?.let { status ->
                        ListIndicator(
                            status = status,
                            type = item.type,
                            style = ListIndicatorStyle.Corner,
                            corner = ListIndicatorCorner.TopStart,
                            modifier = Modifier.align(Alignment.TopStart)
                        )
                    }

                    AverageScoreBadge(item.averageScore, Modifier.align(Alignment.TopEnd).padding(8.dp))

                    // Title at bottom
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                    )
                    EntryHoldTipAnchor(item.mediaId, transitionPrefix)
                }
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Preview
@Composable
private fun PosterCardPreview() {
    MaterialTheme {
        SharedTransitionLayout {
            AnimatedVisibility(visible = true) {
                val item = com.anisync.android.domain.LibraryEntry(
                    id = 1,
                    mediaId = 1,
                    titleRomaji = "Attack on Titan",
                    titleEnglish = "Attack on Titan",
                    titleNative = "Shingeki no Kyojin",
                    titleUserPreferred = "Attack on Titan",
                    coverUrl = null,
                    progress = 0,
                    totalEpisodes = 25,
                    totalChapters = null,
                    totalVolumes = null,
                    type = com.anisync.android.type.MediaType.ANIME,
                    format = com.anisync.android.type.MediaFormat.TV,
                    status = com.anisync.android.domain.LibraryStatus.CURRENT
                )
                PosterCard(
                    item = item,
                    onClick = {},
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this,
                    modifier = Modifier.width(150.dp)
                )
            }
        }
    }
}
