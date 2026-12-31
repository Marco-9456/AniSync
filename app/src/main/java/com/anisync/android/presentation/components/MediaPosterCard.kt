package com.anisync.android.presentation.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.anisync.android.R
import com.anisync.android.data.TitleLanguage
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.url
import com.anisync.android.presentation.details.MediaHandoffs
import com.anisync.android.presentation.details.offerAsHandoff
import com.anisync.android.presentation.entryeditor.EntryHoldTipAnchor
import com.anisync.android.presentation.entryeditor.rememberEntryHold
import com.anisync.android.presentation.navigation.LocalNavAnimatedScope
import com.anisync.android.presentation.navigation.LocalNavSharedScope
import com.anisync.android.presentation.navigation.MorphCardHost
import com.anisync.android.presentation.navigation.Morphs
import com.anisync.android.presentation.navigation.coverFlight
import com.anisync.android.presentation.navigation.coverMorphCard
import com.anisync.android.presentation.navigation.rememberMorphSource
import com.anisync.android.presentation.util.AppMotion
import com.anisync.android.presentation.util.LocalLibraryStatuses
import com.anisync.android.presentation.util.LocalTitleLanguage
import com.anisync.android.presentation.util.TransitionKeys
import com.anisync.android.presentation.util.bouncyCombinedClickable
import com.anisync.android.presentation.util.coverCacheKey
import com.anisync.android.presentation.util.toLabel
import com.anisync.android.ui.theme.ExpressiveShapes
import com.anisync.android.ui.theme.StarGold
import com.anisync.android.util.getTitle
import java.util.Locale

/** Poster aspect from the design: a 171dp card carries a 243dp cover. */
private const val PosterAspect = 171f / 243f

private val CoverShape = ExpressiveShapes.mediaCover

private val CoverToTextGap = 10.dp
private val TitleToMetaGap = 10.dp
private val TitleLineHeight = 20.sp
private val MetaLineHeight = 18.sp
private val StarSize = 15.dp

object MediaPosterCardDefaults {

    /**
     * The height a horizontal row of [MediaPosterCard]s should be pinned to.
     *
     * Cards are as tall as their own title needs, which is what keeps a one-line title from
     * leaving a hole above its meta row. In a `LazyRow` that would be a bug on its own: the row
     * takes its height from the tallest card currently composed, so a two-line title scrolling
     * into view would resize the whole row mid-scroll. Pinning the row to the tallest a card can
     * get removes the coupling, and the shorter cards simply sit at the top of it.
     *
     * Derived from the text styles rather than guessed, so it follows the font scale.
     */
    @Composable
    fun rowHeight(cardWidth: Dp): Dp = with(LocalDensity.current) {
        val coverHeight = cardWidth / PosterAspect
        val titleHeight = TitleLineHeight.toDp() * 2
        val metaHeight = maxOf(MetaLineHeight.toDp(), StarSize)
        coverHeight + CoverToTextGap + titleHeight + TitleToMetaGap + metaHeight
    }

    /** One piece of the line under the title, the value emphasised and its label in the quieter colour. */
    @Composable
    fun MetaText(text: String, emphasized: Boolean = false) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            fontSize = 13.sp,
            lineHeight = MetaLineHeight,
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.SemiBold,
            color = if (emphasized) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

/**
 * The browsing card for Discover and the search grid: a clean cover with the title, type and score
 * underneath.
 *
 * The cover carries nothing but the artwork and, when the title is already tracked, the list
 * indicator fused into its bottom-right corner. Keeping the text off the art is what lets a long
 * title and the score stay readable, which is the whole reason this variant exists.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun MediaPosterCard(
    item: LibraryEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    titleLanguage: TitleLanguage = LocalTitleLanguage.current,
    transitionPrefix: String = TransitionKeys.DISCOVER,
    listStatus: LibraryStatus? = LocalLibraryStatuses.current[item.mediaId],
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    /** Replaces the type and average score under the title, laid out with [MediaPosterCardDefaults.MetaText]. */
    meta: (@Composable RowScope.() -> Unit)? = null
) {
    PrepareArtworkPalette(item.coverColor)
    val title = item.getTitle(titleLanguage)
    val hold = rememberEntryHold(item.mediaId) { item }
    // A card that is not handed the scopes flies and morphs in the page it sits on.
    val sharedTransitionScope = sharedTransitionScope ?: LocalNavSharedScope.current
    val animatedVisibilityScope = animatedVisibilityScope ?: LocalNavAnimatedScope.current
    val spatialSpec = if (sharedTransitionScope != null) AppMotion.rememberSlowSpatialSpec() else null

    val coverData = item.cover.url() ?: item.coverUrl
    val cacheKey = coverCacheKey(transitionPrefix, item.mediaId, coverData)
    val context = LocalContext.current
    val imageRequest = remember(context, coverData, cacheKey) {
        ImageRequest.Builder(context)
            .data(coverData)
            .crossfade(200)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .placeholderMemoryCacheKey(cacheKey)
            .memoryCacheKey(cacheKey)
            .build()
    }

    val coverModifier = if (
        sharedTransitionScope != null && animatedVisibilityScope != null && spatialSpec != null
    ) {
        Modifier.coverFlight(TransitionKeys.cover(transitionPrefix, item.mediaId), sharedTransitionScope, animatedVisibilityScope, CoverShape, spec = spatialSpec)
    } else {
        Modifier
    }

    val morph = rememberMorphSource(
        Morphs.TITLE, item.mediaId, transitionPrefix,
        enabled = sharedTransitionScope != null && animatedVisibilityScope != null,
    )
    val morphModifier = if (morph != null && sharedTransitionScope != null && animatedVisibilityScope != null) {
        with(sharedTransitionScope) { coverMorphCard(morph.key, animatedVisibilityScope, CoverShape) }
    } else {
        Modifier
    }

    MorphCardHost(modifier = modifier) {
    Column(
        modifier = Modifier
            .bouncyCombinedClickable(
                onClick = {
                    item.offerAsHandoff(onList = listStatus)
                    MediaHandoffs.offerCoverKey(item.mediaId, cacheKey)
                    morph?.offer()
                    onClick()
                },
                role = Role.Button,
                onClickLabel = stringResource(R.string.a11y_action_open_details, title),
                onLongClickLabel = hold?.label,
                onLongClick = hold?.onHold
            )
            .then(morphModifier),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = coverModifier
                .fillMaxWidth()
                .aspectRatio(PosterAspect)
                .clip(CoverShape)
        ) {
            AsyncImage(
                model = imageRequest,
                contentDescription = stringResource(R.string.a11y_media_poster, title),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth()
            )

            listStatus?.let { status ->
                ListIndicator(
                    status = status,
                    type = item.type,
                    style = ListIndicatorStyle.Corner,
                    modifier = Modifier.align(Alignment.BottomEnd)
                )
            }
            EntryHoldTipAnchor(item.mediaId, transitionPrefix)
        }

        // Sized to what the title actually needs, so a short title keeps its meta row directly
        // underneath. Cards are therefore not all the same height: a horizontal row of these must
        // fix its own height with [MediaPosterCardDefaults.rowHeight] rather than let the tallest
        // visible card decide it.
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (meta != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    content = meta
                )
            } else Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item.format?.let { format -> MediaPosterCardDefaults.MetaText(format.toLabel()) }

                item.averageScore?.let { score ->
                    if (item.format != null) {
                        Text(
                            text = "·",
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 13.sp,

                            lineHeight = MetaLineHeight,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = StarGold,
                        modifier = Modifier.size(15.dp)
                    )
                    MediaPosterCardDefaults.MetaText(String.format(Locale.US, "%.1f", score / 10.0), emphasized = true)
                }
            }
        }
    }
    }
}
