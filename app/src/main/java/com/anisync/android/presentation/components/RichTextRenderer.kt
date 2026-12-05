package com.anisync.android.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.res.stringResource
import com.anisync.android.R
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.Stable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.SubcomposeAsyncImage
import coil3.svg.SvgDecoder
import coil3.request.ImageRequest
import com.anisync.android.domain.LinkPreview
import com.anisync.android.domain.parser.LinkPreviewKey
import com.anisync.android.domain.parser.ParsedRichText
import com.anisync.android.domain.parser.ParserConfig
import com.anisync.android.domain.parser.RichTextAlignment
import com.anisync.android.domain.parser.RichTextBlock
import com.anisync.android.domain.parser.RichTextFloat
import com.anisync.android.domain.parser.RichTextInline
import com.anisync.android.domain.parser.RichTextParser
import com.anisync.android.domain.parser.RichTextTextKind
import com.anisync.android.presentation.util.LocalLinkPreviewProvider
import com.anisync.android.presentation.util.rememberAniLinkRouter
import com.anisync.android.presentation.util.shimmerEffect

/**
 * Process-wide LRU cache (keyed by raw HTML) of parsed rich text. A status/message body re-enters
 * composition every time its card is recycled back into view in a lazy list; without caching, each
 * re-entry re-parses the HTML and flashes the estimate→content height change — which the card's
 * animateContentSize then replays as a "settling" wiggle on every scroll-back. Seeding from here
 * lets a revisited body render at full height on the first frame, so nothing animates, and skips the
 * repeat parse. Bounded to 200 entries; android.util.LruCache is internally synchronized.
 */
internal val LocalInlineYouTubePlaybackEnabled = staticCompositionLocalOf { true }

private object RichTextParseCache {
    private val cache = android.util.LruCache<String, ParsedRichText>(200)
    fun get(html: String): ParsedRichText? = cache.get(html)
    fun put(html: String, parsed: ParsedRichText) {
        cache.put(html, parsed)
    }
}

@Composable
fun AsyncRichTextRenderer(
    html: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = MaterialTheme.colorScheme.onSurface,
    linkColor: Color = MaterialTheme.colorScheme.primary,
    codeBackground: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    spoilerColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    compactAdjacentMediaLinks: Boolean = false
) {
    // Seeded from the parse cache, so a body re-entering composition (its card recycled back into
    // view) renders at full height immediately instead of re-parsing through the estimate→content
    // height change — which would otherwise replay the card's resize animation on every scroll-back.
    val parsedText = rememberParsedRichText(html)

    val estimatedMinHeight = remember(html) {
        val lineEstimate = (html.length / 50).coerceIn(1, 15)
        (lineEstimate * 20).dp
    }

    Box(
        modifier = modifier.then(
            if (parsedText == null) Modifier.heightIn(min = estimatedMinHeight) else Modifier
        )
    ) {
        parsedText?.let {
            RichTextRenderer(
                parsedData = it,
                style = style,
                color = color,
                linkColor = linkColor,
                codeBackground = codeBackground,
                spoilerColor = spoilerColor,
                compactAdjacentMediaLinks = compactAdjacentMediaLinks
            )
        }
    }
}

/**
 * Parses [html] off the main thread and returns the result, or null until it is ready. Shares the
 * process-wide [RichTextParseCache] with [AsyncRichTextRenderer], so a body already rendered once
 * comes back on the first frame. Screens that lay their body out themselves — see
 * [richTextItems] — need the blocks before they can build their list, which is why this is separate
 * from the renderer that usually owns the parse.
 */
@Composable
fun rememberParsedRichText(html: String?): ParsedRichText? {
    var parsed by remember(html) { mutableStateOf(html?.let(RichTextParseCache::get)) }
    LaunchedEffect(html) {
        if (html == null || parsed != null) return@LaunchedEffect
        val result = RichTextParser.parse(html, ParserConfig())
        RichTextParseCache.put(html, result)
        parsed = result
    }
    return parsed
}

/**
 * Everything a block needs in order to draw itself, bundled so the same rendering can be driven
 * either from a plain [Column] or from a `LazyColumn`'s items. Built by [RichTextHost], which owns
 * the parts that have to outlive any one block: the AniList link previews, the link router and the
 * full-screen image viewer.
 */
@Stable
class RichTextRenderScope internal constructor(
    internal val parsed: ParsedRichText,
    internal val style: TextStyle,
    internal val color: Color,
    internal val linkColor: Color,
    internal val codeBackground: Color,
    internal val spoilerColor: Color,
    internal val previews: Map<LinkPreviewKey, LinkPreview>,
    internal val onImageClick: (String) -> Unit,
    internal val onLinkClick: (String) -> Unit,
    internal val linkListener: LinkInteractionListener
)

/**
 * Sets up the shared state a rich text body needs and hands it to [content], which decides how the
 * blocks are laid out. [RichTextRenderer] draws them all at once; a long body such as a review
 * instead wraps its whole `LazyColumn` in this and emits [richTextItems], so only the blocks on
 * screen compose — and only those fetch their images.
 */
@Composable
fun RichTextHost(
    parsedData: ParsedRichText,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = MaterialTheme.colorScheme.onSurface,
    linkColor: Color = MaterialTheme.colorScheme.primary,
    codeBackground: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    spoilerColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    content: @Composable (RichTextRenderScope) -> Unit
) {
    var viewerInitialIndex by remember { mutableStateOf<Int?>(null) }
    var youtubeVideoId by remember { mutableStateOf<String?>(null) }
    var pendingExternalUrl by remember { mutableStateOf<String?>(null) }
    val linkRouter = rememberAniLinkRouter()
    val uriHandler = LocalUriHandler.current

    // Keep YouTube in the native embed and AniList links on the in-app router.
    // Other website links ask for confirmation before opening the system browser.
    val onLinkClick: (String) -> Unit = remember(linkRouter) {
        { rawUrl ->
            val videoId = youtubeVideoIdFromUrl(rawUrl)
            if (videoId != null) {
                youtubeVideoId = videoId
            } else {
                val uri = android.net.Uri.parse(rawUrl.trim())
                val host = uri.host.orEmpty().lowercase()
                val isAniList = host == "anilist.co" || host == "www.anilist.co"
                if (isAniList || host.isBlank()) {
                    linkRouter.navigate(rawUrl)
                } else if (uri.scheme.equals("http", ignoreCase = true) ||
                    uri.scheme.equals("https", ignoreCase = true)
                ) {
                    pendingExternalUrl = rawUrl
                } else {
                    linkRouter.navigate(rawUrl)
                }
            }
        }
    }

    val previewProvider = LocalLinkPreviewProvider.current
    val previews = remember { mutableStateMapOf<LinkPreviewKey, LinkPreview>() }
    LaunchedEffect(parsedData, previewProvider) {
        if (previewProvider == null) return@LaunchedEffect
        val anilistLinks = collectAnilistLinks(parsedData.blocks)
        if (anilistLinks.isEmpty()) return@LaunchedEffect
        val fetched = previewProvider.getPreviews(anilistLinks)
        previews.putAll(fetched)
    }

    // A single, stable click listener for every inline link. Built once per router
    // identity (the router is now remembered), so the AnnotatedString link annotations
    // keep stable identity across recompositions. Previously a per-recomposition
    // UriHandler override changed the LocalUriHandler value on every recomposition,
    // tearing down the Text link pointer-input node mid-gesture and dropping taps.
    val linkListener = remember(onLinkClick) {
        LinkInteractionListener { link ->
            if (link is LinkAnnotation.Clickable) onLinkClick(link.tag)
        }
    }

    // Remembered so a lazy list's item lambdas keep a stable capture and are not all invalidated on
    // every recomposition of the screen around them.
    val scope = remember(
        parsedData, style, color, linkColor, codeBackground, spoilerColor, linkListener
    ) {
        RichTextRenderScope(
            parsed = parsedData,
            style = style,
            color = color,
            linkColor = linkColor,
            codeBackground = codeBackground,
            spoilerColor = spoilerColor,
            previews = previews,
            onImageClick = { url ->
                val idx = parsedData.imageUrls.indexOf(url)
                if (idx >= 0) viewerInitialIndex = idx
            },
            onLinkClick = onLinkClick,
            linkListener = linkListener
        )
    }

    content(scope)

    pendingExternalUrl?.let { url ->
        val host = android.net.Uri.parse(url).host ?: "situs eksternal"
        AlertDialog(
            onDismissRequest = { pendingExternalUrl = null },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(
                    text = "Buka situs eksternal?",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Kamu akan meninggalkan AniSync dan membuka situs berikut:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = host,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            SelectionContainer {
                                Text(
                                    text = url,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    Text(
                        text = "Pastikan alamat situs ini tepercaya sebelum melanjutkan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingExternalUrl = null
                        runCatching { uriHandler.openUri(url) }
                    }
                ) {
                    Text("Buka situs")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingExternalUrl = null }) {
                    Text("Batal")
                }
            }
        )
    }

    viewerInitialIndex?.let { index ->
        ImageViewerDialog(
            imageUrls = parsedData.imageUrls,
            initialIndex = index,
            onDismiss = { viewerInitialIndex = null }
        )
    }

    youtubeVideoId?.let { videoId ->
        YouTubePlayerDialog(
            videoId = videoId,
            onDismiss = { youtubeVideoId = null }
        )
    }
}

/**
 * Empty paragraphs emitted between adjacent HTML blocks are parser artifacts, not visible content.
 * Remove only interior whitespace-only blocks so the normal block spacing is the sole gap between
 * text and link previews in every renderer path.
 */
private fun trimTrailingInlineWhitespace(inlines: List<RichTextInline>): List<RichTextInline> {
    val result = inlines.toMutableList()
    while (result.isNotEmpty()) {
        when (val last = result.last()) {
            RichTextInline.LineBreak -> result.removeAt(result.lastIndex)
            is RichTextInline.Text -> {
                val trimmed = last.value.trimEnd()
                if (trimmed.isEmpty()) {
                    result.removeAt(result.lastIndex)
                } else {
                    result[result.lastIndex] = last.copy(value = trimmed)
                    break
                }
            }
            is RichTextInline.Bold -> {
                val children = trimTrailingInlineWhitespace(last.children)
                if (children.isEmpty()) result.removeAt(result.lastIndex)
                else {
                    result[result.lastIndex] = last.copy(children = children)
                    break
                }
            }
            is RichTextInline.Italic -> {
                val children = trimTrailingInlineWhitespace(last.children)
                if (children.isEmpty()) result.removeAt(result.lastIndex)
                else {
                    result[result.lastIndex] = last.copy(children = children)
                    break
                }
            }
            is RichTextInline.BoldItalic -> {
                val children = trimTrailingInlineWhitespace(last.children)
                if (children.isEmpty()) result.removeAt(result.lastIndex)
                else {
                    result[result.lastIndex] = last.copy(children = children)
                    break
                }
            }
            is RichTextInline.Strikethrough -> {
                val children = trimTrailingInlineWhitespace(last.children)
                if (children.isEmpty()) result.removeAt(result.lastIndex)
                else {
                    result[result.lastIndex] = last.copy(children = children)
                    break
                }
            }
            is RichTextInline.Link -> {
                val children = trimTrailingInlineWhitespace(last.children)
                if (children.isEmpty()) result.removeAt(result.lastIndex)
                else {
                    result[result.lastIndex] = last.copy(children = children)
                    break
                }
            }
            is RichTextInline.Spoiler -> {
                val children = trimTrailingInlineWhitespace(last.children)
                if (children.isEmpty()) result.removeAt(result.lastIndex)
                else {
                    result[result.lastIndex] = last.copy(children = children)
                    break
                }
            }
            else -> break
        }
    }
    return result
}

/**
 * AniList previews are sometimes wrapped in an InlineGroup by the parser (for example when the
 * source URL follows a line break). Treat that wrapper as the preview itself when deciding whether
 * the preceding text needs the normal block gap.
 */
private fun RichTextBlock.isAniListPreviewBlock(): Boolean = when (this) {
    is RichTextBlock.AnilistLink -> true
    is RichTextBlock.InlineGroup -> children.any { it.isAniListPreviewBlock() }
    else -> false
}

/** True when a block (including a parser-generated wrapper) contains ordinary text. */
private fun RichTextBlock.containsTextContent(): Boolean = when (this) {
    is RichTextBlock.Text -> true
    is RichTextBlock.InlineGroup -> children.any { it.containsTextContent() }
    else -> false
}

/**
 * Trim a line break or spaces at the end of text immediately before a media preview.
 * Parser-generated InlineGroup wrappers must be traversed too; otherwise their trailing newline
 * survives and creates a visible gap even though the top-level block is not a Text block.
 */
private fun RichTextBlock.trimTrailingPreviewWhitespace(): RichTextBlock = when (this) {
    is RichTextBlock.Text -> copy(inlines = trimTrailingInlineWhitespace(inlines))
    is RichTextBlock.InlineGroup -> {
        val trimmedChildren = children.toMutableList()
        val lastIndex = trimmedChildren.indexOfLast { it is RichTextBlock.Text || it is RichTextBlock.InlineGroup }
        if (lastIndex >= 0) {
            trimmedChildren[lastIndex] = trimmedChildren[lastIndex].trimTrailingPreviewWhitespace()
        }
        copy(children = trimmedChildren)
    }
    else -> this
}

/**
 * Removes leading line breaks and whitespace from text immediately after an AniList preview.
 * The parser can preserve the newline after a URL as the first inline of the following text
 * block; without trimming it, the preview-to-text gap remains even when the blocks are adjacent.
 */
private fun trimLeadingInlineWhitespace(inlines: List<RichTextInline>): List<RichTextInline> {
    val result = inlines.toMutableList()
    while (result.isNotEmpty()) {
        when (val first = result.first()) {
            RichTextInline.LineBreak -> result.removeAt(0)
            is RichTextInline.Text -> {
                val trimmed = first.value.trimStart()
                if (trimmed.isEmpty()) result.removeAt(0)
                else {
                    result[0] = first.copy(value = trimmed)
                    break
                }
            }
            is RichTextInline.Bold -> {
                val children = trimLeadingInlineWhitespace(first.children)
                if (children.isEmpty()) result.removeAt(0)
                else {
                    result[0] = first.copy(children = children)
                    break
                }
            }
            is RichTextInline.Italic -> {
                val children = trimLeadingInlineWhitespace(first.children)
                if (children.isEmpty()) result.removeAt(0)
                else {
                    result[0] = first.copy(children = children)
                    break
                }
            }
            is RichTextInline.BoldItalic -> {
                val children = trimLeadingInlineWhitespace(first.children)
                if (children.isEmpty()) result.removeAt(0)
                else {
                    result[0] = first.copy(children = children)
                    break
                }
            }
            is RichTextInline.Strikethrough -> {
                val children = trimLeadingInlineWhitespace(first.children)
                if (children.isEmpty()) result.removeAt(0)
                else {
                    result[0] = first.copy(children = children)
                    break
                }
            }
            is RichTextInline.Link -> {
                val children = trimLeadingInlineWhitespace(first.children)
                if (children.isEmpty()) result.removeAt(0)
                else {
                    result[0] = first.copy(children = children)
                    break
                }
            }
            is RichTextInline.Spoiler -> {
                val children = trimLeadingInlineWhitespace(first.children)
                if (children.isEmpty()) result.removeAt(0)
                else {
                    result[0] = first.copy(children = children)
                    break
                }
            }
            else -> break
        }
    }
    return result
}

private fun RichTextBlock.trimLeadingPreviewWhitespace(): RichTextBlock = when (this) {
    is RichTextBlock.Text -> copy(inlines = trimLeadingInlineWhitespace(inlines))
    is RichTextBlock.InlineGroup -> {
        val trimmedChildren = children.toMutableList()
        val firstIndex = trimmedChildren.indexOfFirst {
            it is RichTextBlock.Text || it is RichTextBlock.InlineGroup
        }
        if (firstIndex >= 0) {
            trimmedChildren[firstIndex] = trimmedChildren[firstIndex].trimLeadingPreviewWhitespace()
        }
        copy(children = trimmedChildren)
    }
    else -> this
}

/**
 * Removes parser-generated empty separators and trailing line breaks immediately before an
 * AniList media preview. The latter matters when the URL is on the next source line: the newline
 * belongs to the preceding text block, not to the gap between the text and its preview. This
 * normalization is shared by eager, async, and LazyColumn rich-text renderers.
 */
private fun withoutInteriorWhitespaceSeparators(blocks: List<RichTextBlock>): List<RichTextBlock> {
    fun isWhitespaceSeparator(candidate: RichTextBlock): Boolean =
        candidate is RichTextBlock.Text && candidate.inlines.all { inline ->
            (inline is RichTextInline.Text && inline.value.isBlank()) ||
                inline is RichTextInline.LineBreak
        }

    val filtered = blocks.filterIndexed { index, block ->
        if (!isWhitespaceSeparator(block)) {
            true
        } else {
            val hasPreviousContent = blocks.subList(0, index)
                .any { candidate -> !isWhitespaceSeparator(candidate) }
            val hasNextContent = blocks.drop(index + 1)
                .any { candidate -> !isWhitespaceSeparator(candidate) }
            !(hasPreviousContent && hasNextContent)
        }
    }

    return filtered.mapIndexed { index, block ->
        var normalized = block
        if (filtered.getOrNull(index + 1)?.isAniListPreviewBlock() == true) {
            normalized = normalized.trimTrailingPreviewWhitespace()
        }
        if (filtered.getOrNull(index - 1)?.isAniListPreviewBlock() == true) {
            normalized = normalized.trimLeadingPreviewWhitespace()
        }
        normalized
    }
}

/**
 * Emits one lazy item per top-level block. [itemModifier] is applied to each, which is where a
 * screen puts the horizontal padding its other content already has.
 *
 * Selection is per block rather than across the whole body: a `SelectionContainer` spanning the
 * list would have to hold every block composed, which is the cost this exists to avoid.
 */
fun LazyListScope.richTextItems(
    scope: RichTextRenderScope,
    itemModifier: Modifier = Modifier
) {
    val blocks = withoutInteriorWhitespaceSeparators(scope.parsed.blocks)
    // A float image wraps everything that follows it, so those blocks are one layout and cannot be
    // split across items. Bodies built around a float are short by nature.
    val hasFloat = blocks.indexOfFirst {
        it is RichTextBlock.Image && it.floatSide != RichTextFloat.None
    } in 0 until blocks.lastIndex

    if (hasFloat) {
        item(key = "richtext-float") {
            SelectionContainer(modifier = itemModifier) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RenderBlocks(
                        blocks, scope.style, scope.color, scope.linkColor, scope.codeBackground,
                        scope.spoilerColor, scope.previews, scope.onImageClick, scope.onLinkClick,
                        scope.linkListener
                    )
                }
            }
        }
        return
    }

    // Keep a text block and its immediately following AniList preview in the same lazy item.
    // LazyColumn's verticalArrangement adds spacing BETWEEN items, which item padding cannot
    // cancel; rendering this pair together prevents that extra gap when the URL follows the text
    // directly. An explicit trailing line break keeps the blocks separate.
    val groupedBlocks = buildList {
        var index = 0
        while (index < blocks.size) {
            val current = blocks[index]
            val next = blocks.getOrNull(index + 1)
            // Keep the explicit line break inside the text block, but still group
            // the following preview in the same lazy item. A line break must not add
            // the LazyColumn's separate 8dp inter-item gap on top of the newline.
            if (current is RichTextBlock.Text && next?.isAniListPreviewBlock() == true) {
                add(listOf(current, next))
                index += 2
            } else if (current.isAniListPreviewBlock() && next is RichTextBlock.Text) {
                // Also keep prose immediately AFTER an AniList preview in the same lazy item.
                // Otherwise LazyColumn's 8dp item spacing creates an oversized gap when
                // the source text is URL-first (preview then "this is my recommendation").
                add(listOf(current, next))
                index += 2
            } else {
                add(listOf(current))
                index++
            }
        }
    }

    items(count = groupedBlocks.size, key = { "richtext-group-$it" }) { index ->
        val group = groupedBlocks[index]
        SelectionContainer(
            modifier = itemModifier.padding(top = if (index == 0) 0.dp else 8.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                group.forEach { block ->
                    RenderSingleBlock(
                        block, scope.style, scope.color, scope.linkColor, scope.codeBackground,
                        scope.spoilerColor, scope.previews, scope.onImageClick, scope.onLinkClick,
                        scope.linkListener
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RichTextRenderer(
    parsedData: ParsedRichText,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = MaterialTheme.colorScheme.onSurface,
    linkColor: Color = MaterialTheme.colorScheme.primary,
    codeBackground: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    spoilerColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    compactAdjacentMediaLinks: Boolean = false
) {
    RichTextHost(parsedData, style, color, linkColor, codeBackground, spoilerColor) { scope ->
        SelectionContainer(modifier = modifier) {
            val blocks = withoutInteriorWhitespaceSeparators(scope.parsed.blocks)
            val hasFloat = blocks.indexOfFirst {
                it is RichTextBlock.Image && it.floatSide != RichTextFloat.None
            } in 0 until blocks.lastIndex
            if (!compactAdjacentMediaLinks || hasFloat) {
                if (hasFloat) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        RenderBlocks(
                            blocks = blocks,
                            style = scope.style,
                            color = scope.color,
                            linkColor = scope.linkColor,
                            codeBackground = scope.codeBackground,
                            spoilerColor = scope.spoilerColor,
                            previews = scope.previews,
                            onImageClick = scope.onImageClick,
                            onLinkClick = scope.onLinkClick,
                            linkListener = scope.linkListener
                        )
                    }
                } else {
                    Column {
                        blocks.forEachIndexed { index, block ->
                            if (index > 0) {
                                val previous = blocks[index - 1]
                                val textBeforePreview = block.isAniListPreviewBlock() &&
                                    previous.containsTextContent()
                                val textAfterPreview = previous.isAniListPreviewBlock() &&
                                    block.containsTextContent()
                                if (!textBeforePreview && !textAfterPreview) {
                                    androidx.compose.foundation.layout.Spacer(
                                        Modifier.height(8.dp)
                                    )
                                }
                            }
                            RenderSingleBlock(
                                block, scope.style, scope.color, scope.linkColor,
                                scope.codeBackground, scope.spoilerColor, scope.previews,
                                scope.onImageClick, scope.onLinkClick, scope.linkListener
                            )
                        }
                    }
                }
            } else {
                // Whitespace-only paragraph blocks were removed before branching, so both
                // normal and compact renderers now use the same true content boundaries.
                val compactBlocks = blocks
                Column {
                    compactBlocks.forEachIndexed { index, block ->
                        if (index > 0) {
                            val previous = compactBlocks[index - 1]
                            val textBeforePreview = block.isAniListPreviewBlock() &&
                                previous.containsTextContent()
                            // A preview followed immediately by ordinary text is also an
                            // adjacent pair. Do not insert a second block gap here: the preview
                            // card already owns its visual bottom spacing. An explicit blank
                            // paragraph remains a separate parser block and keeps its own gap.
                            val textAfterPreview = previous.isAniListPreviewBlock() &&
                                block.containsTextContent()
                            if (!textBeforePreview && !textAfterPreview) {
                                androidx.compose.foundation.layout.Spacer(
                                    Modifier.height(8.dp)
                                )
                            }
                        }
                        RenderSingleBlock(
                            block, scope.style, scope.color, scope.linkColor,
                            scope.codeBackground, scope.spoilerColor, scope.previews,
                            scope.onImageClick, scope.onLinkClick, scope.linkListener
                        )
                    }
                }
            }
        }
    }
}

private fun collectAnilistLinks(blocks: List<RichTextBlock>): List<RichTextBlock.AnilistLink> {
    val result = ArrayList<RichTextBlock.AnilistLink>()
    collectAnilistLinksInto(blocks, result)
    return result
}

private fun collectAnilistLinksInto(
    blocks: List<RichTextBlock>,
    out: MutableList<RichTextBlock.AnilistLink>
) {
    for (block in blocks) {
        when (block) {
            is RichTextBlock.AnilistLink -> out.add(block)
            is RichTextBlock.Spoiler -> collectAnilistLinksInto(block.children, out)
            is RichTextBlock.Blockquote -> collectAnilistLinksInto(block.children, out)
            is RichTextBlock.ListBlock -> block.items.forEach { collectAnilistLinksInto(it.children, out) }
            is RichTextBlock.Table -> block.rows.forEach { row ->
                row.cells.forEach { cell -> collectAnilistLinksInto(cell.children, out) }
            }
            is RichTextBlock.InlineGroup -> block.children.forEach {
                if (it is RichTextBlock.AnilistLink) out.add(it)
            }
            else -> Unit
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun RenderBlocks(
    blocks: List<RichTextBlock>,
    style: TextStyle,
    color: Color,
    linkColor: Color,
    codeBackground: Color,
    spoilerColor: Color,
    previews: Map<LinkPreviewKey, LinkPreview>,
    onImageClick: (String) -> Unit,
    onLinkClick: (String) -> Unit,
    linkListener: LinkInteractionListener
) {
    // A floated image (HTML <img align="left|right">) lets the blocks after it wrap alongside it.
    // Render the blocks before the float normally, then hand the float image + the remaining blocks
    // to RichFloatLayout: it places the wrap content beside the image and lets later content reflow
    // to full width once it clears the image's bottom.
    val floatIndex = blocks.indexOfFirst {
        it is RichTextBlock.Image && it.floatSide != RichTextFloat.None
    }
    if (floatIndex in 0 until blocks.lastIndex) {
        for (i in 0 until floatIndex) {
            RenderSingleBlock(
                blocks[i], style, color, linkColor, codeBackground, spoilerColor,
                previews, onImageClick, onLinkClick, linkListener
            )
        }
        val floatImg = blocks[floatIndex] as RichTextBlock.Image
        RichFloatLayout(
            floatSide = floatImg.floatSide,
            image = { RichImage(floatImg, onImageClick, onLinkClick) },
            flowContent = blocks.subList(floatIndex + 1, blocks.size).map { child ->
                @Composable {
                    RenderSingleBlock(
                        child, style, color, linkColor, codeBackground, spoilerColor,
                        previews, onImageClick, onLinkClick, linkListener
                    )
                }
            }
        )
        return
    }

    for (block in blocks) {
        RenderSingleBlock(
            block, style, color, linkColor, codeBackground, spoilerColor,
            previews, onImageClick, onLinkClick, linkListener
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun RenderSingleBlock(
    block: RichTextBlock,
    style: TextStyle,
    color: Color,
    linkColor: Color,
    codeBackground: Color,
    spoilerColor: Color,
    previews: Map<LinkPreviewKey, LinkPreview>,
    onImageClick: (String) -> Unit,
    onLinkClick: (String) -> Unit,
    linkListener: LinkInteractionListener
) {
    run {
        val blockAlignment = when (block.align.toTextAlign()) {
            TextAlign.Center -> Alignment.CenterHorizontally
            TextAlign.Right -> Alignment.End
            else -> Alignment.Start
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = blockAlignment,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (block) {
                is RichTextBlock.Text -> {
                    // A centered heading/line that ends with inline image(s) — e.g. an emoji after
                    // "…the Heavens" — can't stay centered through Compose text layout: a wrapped
                    // line holding only inline content gets left-aligned and won't sit on the
                    // previous line. For that case, peel the trailing images off and render them in
                    // a row the parent Column centers. Internal inline images stay in the text.
                    val trailingImages = block.inlines.takeLastWhile { it is RichTextInline.Image }
                    val peel = block.align == RichTextAlignment.Center &&
                        trailingImages.isNotEmpty() &&
                        trailingImages.size < block.inlines.size
                    val textInlines = if (peel) block.inlines.dropLast(trailingImages.size) else block.inlines

                    val render = textInlines.toRichInlineText(
                        baseStyle = style,
                        baseColor = color,
                        linkColor = linkColor,
                        codeBackground = codeBackground,
                        headingKind = block.kind,
                        linkListener = linkListener,
                        spoilers = rememberInlineSpoilers(block, spoilerColor)
                    )
                    val textStyle = block.kind.withHeadingLineHeight(style).copy(color = color)
                    Text(
                        text = render.text,
                        inlineContent = render.inlineContent,
                        style = if (block.monospace) {
                            textStyle.copy(fontFamily = FontFamily.Monospace)
                        } else {
                            textStyle
                        },
                        textAlign = block.align.toTextAlign(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (peel) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            trailingImages.forEach { inline ->
                                val emoji = inline as RichTextInline.Image
                                val side = (emoji.width ?: 24).coerceIn(14, 72)
                                AsyncImage(
                                    model = emoji.url,
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(side.dp)
                                )
                            }
                        }
                    }
                }

                is RichTextBlock.Image -> {
                    RichImage(block, onImageClick, onLinkClick)
                }

                is RichTextBlock.InlineGroup -> {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = when (block.align.toTextAlign()) {
                            TextAlign.Center -> Arrangement.spacedBy(
                                8.dp,
                                Alignment.CenterHorizontally
                            )

                            TextAlign.Right -> Arrangement.spacedBy(8.dp, Alignment.End)
                            else -> Arrangement.spacedBy(8.dp, Alignment.Start)
                        },
                        // Parser-generated InlineGroups can wrap text and an AniList preview
                        // when the URL follows a newline. Keep those rows tight, matching the
                        // adjacent-block renderer used by forum comments and thread bodies.
                        verticalArrangement = Arrangement.spacedBy(
                            if (block.children.any { it.isAniListPreviewBlock() }) 0.dp else 8.dp,
                            Alignment.CenterVertically
                        )
                    ) {
                        block.children.forEach { child ->
                            when (child) {
                                is RichTextBlock.Text -> {
                                    val render = child.inlines.toRichInlineText(
                                        baseStyle = style,
                                        baseColor = color,
                                        linkColor = linkColor,
                                        codeBackground = codeBackground,
                                        headingKind = child.kind,
                                        linkListener = linkListener,
                                        spoilers = rememberInlineSpoilers(child, spoilerColor)
                                    )
                                    Text(
                                        text = render.text,
                                        inlineContent = render.inlineContent,
                                        style = child.kind.withHeadingLineHeight(style).copy(color = color),
                                        textAlign = child.align.toTextAlign(),
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    )
                                }

                                is RichTextBlock.Image -> {
                                    RichImage(child, onImageClick, onLinkClick)
                                }

                                is RichTextBlock.AnilistLink -> {
                                    AniListLinkCard(
                                        block = child,
                                        preview = previews[child.previewKey],
                                        style = style,
                                        onLinkClick = onLinkClick
                                    )
                                }

                                else -> Unit
                            }
                        }
                    }
                }

                is RichTextBlock.AnilistLink -> {
                    AniListLinkCard(
                        block = block,
                        preview = previews[block.previewKey],
                        style = style,
                        onLinkClick = onLinkClick
                    )
                }

                is RichTextBlock.ListBlock -> {
                    Column(
                        modifier = Modifier.padding(start = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        block.items.forEach { item ->
                            Row(modifier = Modifier.fillMaxWidth()) {
                                if (item.bullet != null) {
                                    Text(
                                        text = item.bullet,
                                        style = style.copy(
                                            color = color,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        modifier = Modifier.padding(end = 8.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    RenderBlocks(
                                        blocks = item.children,
                                        style = style,
                                        color = color,
                                        linkColor = linkColor,
                                        codeBackground = codeBackground,
                                        spoilerColor = spoilerColor,
                                        previews = previews,
                                        onImageClick = onImageClick,
                                        onLinkClick = onLinkClick,
                                        linkListener = linkListener
                                    )
                                }
                            }
                        }
                    }
                }

                is RichTextBlock.Table -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                            .drawBehind {
                                drawRoundRect(
                                    color = spoilerColor.copy(alpha = 0.2f),
                                    size = size,
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx())
                                )
                            }
                    ) {
                        block.rows.forEachIndexed { rowIndex, row ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .drawBehind {
                                        if (rowIndex < block.rows.size - 1) {
                                            drawLine(
                                                color = spoilerColor.copy(alpha = 0.2f),
                                                start = Offset(0f, size.height),
                                                end = Offset(size.width, size.height),
                                                strokeWidth = 1.dp.toPx()
                                            )
                                        }
                                    }
                            ) {
                                row.cells.forEachIndexed { cellIndex, cell ->
                                    val cellHorizontalAlignment = when (cell.align) {
                                        RichTextAlignment.Center -> Alignment.Center
                                        RichTextAlignment.End -> Alignment.CenterEnd
                                        else -> Alignment.CenterStart
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .drawBehind {
                                                if (cellIndex < row.cells.size - 1) {
                                                    drawLine(
                                                        color = spoilerColor.copy(alpha = 0.2f),
                                                        start = Offset(size.width, 0f),
                                                        end = Offset(size.width, size.height),
                                                        strokeWidth = 1.dp.toPx()
                                                    )
                                                }
                                            }
                                            .background(
                                                if (cell.isHeader) spoilerColor.copy(alpha = 0.05f)
                                                else Color.Transparent
                                            )
                                            .padding(8.dp),
                                        contentAlignment = cellHorizontalAlignment
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            RenderBlocks(
                                                blocks = cell.children,
                                                style = style.copy(
                                                    fontWeight = if (cell.isHeader) FontWeight.Bold else FontWeight.Normal
                                                ),
                                                color = color,
                                                linkColor = linkColor,
                                                codeBackground = codeBackground,
                                                spoilerColor = spoilerColor,
                                                previews = previews,
                                                onImageClick = onImageClick,
                                                onLinkClick = onLinkClick,
                                                linkListener = linkListener
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                is RichTextBlock.CodeBlock -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(codeBackground)
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp)
                    ) {
                        Text(
                            text = block.code,
                            style = style.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                color = if (codeBackground.luminance() > 0.5f) Color.Black else Color.White
                            )
                        )
                    }
                }

                is RichTextBlock.Spoiler -> {
                    var revealed by remember { mutableStateOf(false) }
                    val shape = RoundedCornerShape(8.dp)
                    val label = block.label ?: stringResource(R.string.richtext_format_spoiler)
                    val angle by animateFloatAsState(
                        targetValue = if (revealed) 180f else 0f,
                        label = "spoiler_chevron"
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(spoilerColor.copy(alpha = if (revealed) 0.05f else 0.15f))
                            .then(
                                // Open, the box keeps an edge so it is clear where the spoiler ends.
                                if (revealed) Modifier.border(1.dp, spoilerColor.copy(alpha = 0.2f), shape)
                                else Modifier
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = stringResource(
                                        if (revealed) R.string.cd_richtext_spoiler_hide
                                        else R.string.cd_richtext_spoiler_show
                                    )
                                ) { revealed = !revealed }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (revealed) label else stringResource(R.string.richtext_spoiler_hidden, label),
                                style = style.copy(
                                    color = spoilerColor.copy(alpha = 0.8f),
                                    fontStyle = FontStyle.Italic,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = spoilerColor.copy(alpha = 0.8f),
                                modifier = Modifier
                                    .size(20.dp)
                                    .graphicsLayer { rotationZ = angle }
                            )
                        }
                        AnimatedVisibility(
                            visible = revealed,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            Column(
                                modifier = Modifier.padding(
                                    start = 12.dp,
                                    end = 12.dp,
                                    bottom = 12.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RenderBlocks(
                                    blocks = block.children,
                                    style = style,
                                    color = color,
                                    linkColor = linkColor,
                                    codeBackground = codeBackground,
                                    spoilerColor = spoilerColor,
                                    previews = previews,
                                    onImageClick = onImageClick,
                                    onLinkClick = onLinkClick,
                                    linkListener = linkListener
                                )
                            }
                        }
                    }
                }

                is RichTextBlock.Blockquote -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
                            .background(spoilerColor.copy(alpha = 0.05f))
                            .drawBehind {
                                drawLine(
                                    color = spoilerColor.copy(alpha = 0.4f),
                                    start = Offset(4.dp.toPx(), 0f),
                                    end = Offset(4.dp.toPx(), size.height),
                                    strokeWidth = 3.dp.toPx()
                                )
                            }
                            .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RenderBlocks(
                            blocks = block.children,
                            style = style.copy(fontStyle = FontStyle.Italic),
                            color = color,
                            linkColor = linkColor,
                            codeBackground = codeBackground,
                            spoilerColor = spoilerColor,
                            previews = previews,
                            onImageClick = onImageClick,
                            onLinkClick = onLinkClick,
                            linkListener = linkListener
                        )
                    }
                }

                is RichTextBlock.HorizontalRule -> {
                    val mod = if (block.widthPercent != null) {
                        Modifier.fillMaxWidth(block.widthPercent / 100f)
                    } else {
                        Modifier.fillMaxWidth()
                    }
                    HorizontalDivider(
                        modifier = mod.padding(vertical = 8.dp),
                        color = spoilerColor.copy(alpha = 0.3f),
                        thickness = 1.dp
                    )
                }

                is RichTextBlock.YouTube -> {
                    val videoId = remember(block.videoIdOrUrl) {
                        youtubeVideoIdFromUrl(block.videoIdOrUrl)
                    }
                    val inlineYouTubeEnabled = LocalInlineYouTubePlaybackEnabled.current
                    var inlineYouTubePlaying by remember(videoId) { mutableStateOf(false) }

                    if (videoId != null) {
                        if (inlineYouTubeEnabled && inlineYouTubePlaying) {
                            YouTubeInlineEmbed(
                                videoId = videoId,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        if (inlineYouTubeEnabled) {
                                            inlineYouTubePlaying = true
                                        } else {
                                            onLinkClick("https://www.youtube.com/watch?v=$videoId")
                                        }
                                    }
                            ) {
                                SubcomposeAsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data("https://img.youtube.com/vi/$videoId/hqdefault.jpg")
                                                                                .build(),
                                    contentDescription = stringResource(R.string.cd_youtube_thumbnail),
                                    contentScale = ContentScale.Crop,
                                    loading = {
                                        ImageLoadingSkeleton(Modifier.fillMaxWidth())
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(48.dp)
                                        .background(Color.Black.copy(alpha = 0.6f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = stringResource(R.string.cd_play_video),
                                        tint = Color.White,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                is RichTextBlock.Video -> {
                    VideoPlayer(
                        url = block.url,
                        modifier = Modifier.fillMaxWidth(),
                        startMuted = false,
                        playbackSpeedOverride = 1f
                    )
                }
            }
        }
    }
}

/**
 * Upper bound for an explicit image width from AniList markdown. Malformed markup such as
 * `img2147483647(url)` parses into a huge [RichTextBlock.Image.width]; feeding that straight
 * into [Modifier.widthIn] overflows Compose's `Constraints` (max ~262143 px) and crashes the
 * whole layout pass. 3000 dp is far past any real screen yet safe at every density.
 */
private const val MAX_RICH_IMAGE_WIDTH_DP = 3000

/**
 * AniList's own `.markdown img` rule is `max-width: 100%; max-height: 800px` and nothing else, so a
 * very tall image is scaled down rather than left to run off the screen. Applied only where the
 * width is free to shrink with it, which is every case but an explicit percent width.
 */
private const val MAX_RICH_IMAGE_HEIGHT_DP = 800

/** Pixel size of a decoded raster source, read off the drawable once Coil has it. */
private data class RichImageSource(val width: Int, val height: Int) {
    val aspectRatio: Float? =
        if (width > 0 && height > 0) width.toFloat() / height.toFloat() else null
}

/**
 * Whether this image has to be measured before it can be laid out. Only a width-less one does: a
 * declared width — absolute or percent — already pins the box, while AniList sizes a width-less
 * `<img>` from the source itself. Reading the size costs a relayout of the whole body, and a long
 * review holds over a hundred images, so it is worth asking for only where it changes the answer.
 */
private fun RichTextBlock.Image.needsSourceSize(fillWidth: Boolean): Boolean =
    !fillWidth && width == null

/**
 * Sizes a raster image the way a browser sizes `<img>` under AniList's stylesheet: the declared
 * width wins, a width-less image keeps the source's own pixel size read as dp, and both are capped
 * to the container — plus, where the width is free to shrink with it, to
 * [MAX_RICH_IMAGE_HEIGHT_DP] of height.
 *
 * Coil never upsamples, so a source smaller than the box comes back at its true size; a larger one
 * comes back at least as wide as the box, which the container cap clamps anyway. Until the source
 * has loaded there is nothing to measure, so a width-less image fills the row the skeleton already
 * occupies and settles once the size is known.
 */
private fun rasterModifier(
    img: RichTextBlock.Image,
    fillWidth: Boolean,
    source: RichImageSource?
): Modifier {
    if (fillWidth) return Modifier.fillMaxWidth()

    if (img.isPercent && img.width != null) {
        return Modifier.fillMaxWidth((img.width / 100f).coerceIn(0f, 1f))
    }

    img.width?.let { declared ->
        // widthIn caps the incoming constraint first, so fillMaxWidth settles on the declared
        // width, not the row's — a 242 dp thumbnail stays 242 dp inside a FlowRow. Without it the
        // box stays loose and the layout falls back to the decoded bitmap's pixel size, which is
        // whatever Coil happened to hand back: two images declared the same width came out at
        // different sizes and staggered.
        return Modifier
            .widthIn(max = declared.coerceIn(1, MAX_RICH_IMAGE_WIDTH_DP).dp)
            .fillMaxWidth()
    }

    val aspectRatio = source?.aspectRatio ?: return Modifier.fillMaxWidth()
    // aspectRatio drives the layout from here, so the width does not need fillMaxWidth to be
    // definite — and leaving it loose is what lets the height cap shrink the width with it.
    return Modifier
        .widthIn(max = source.width.coerceIn(1, MAX_RICH_IMAGE_WIDTH_DP).dp)
        .heightIn(max = MAX_RICH_IMAGE_HEIGHT_DP.dp)
        .aspectRatio(aspectRatio)
}

/**
 * Lays out a floated image with the following content wrapping beside it, then reflowing to full
 * width once it clears the image's bottom — a block-granular approximation of CSS `float` (Compose
 * text can't reflow around a float mid-paragraph, but per-block width switching matches AniList for
 * the short captions/headings that typically sit beside a profile image).
 */
@Composable
private fun RichFloatLayout(
    floatSide: RichTextFloat,
    image: @Composable () -> Unit,
    flowContent: List<@Composable () -> Unit>,
    modifier: Modifier = Modifier,
    gap: Dp = 8.dp
) {
    SubcomposeLayout(modifier = modifier.fillMaxWidth()) { constraints ->
        val totalWidth = constraints.maxWidth
        val gapPx = gap.roundToPx()

        val imagePlaceable = subcompose("float-image", image).firstOrNull()
            ?.measure(Constraints(maxWidth = totalWidth))
        val iw = imagePlaceable?.width ?: 0
        val ih = imagePlaceable?.height ?: 0

        val reducedWidth = (totalWidth - iw - gapPx).coerceAtLeast(1)
        val besideX = if (floatSide == RichTextFloat.End) 0 else iw + gapPx
        val imageX = if (floatSide == RichTextFloat.End) (totalWidth - iw).coerceAtLeast(0) else 0

        val placeables = ArrayList<Placeable>(flowContent.size)
        val xs = ArrayList<Int>(flowContent.size)
        val ys = ArrayList<Int>(flowContent.size)

        var y = 0
        var index = 0
        // Beside phase: wrap items in the narrowed column until they pass the image's bottom.
        while (index < flowContent.size && y < ih) {
            if (index > 0) y += gapPx
            val p = subcompose(index, flowContent[index]).first()
                .measure(Constraints(maxWidth = reducedWidth))
            placeables.add(p); xs.add(besideX); ys.add(y)
            y += p.height
            index++
        }
        // Below phase: the rest clears the image and spans the full width.
        var belowY = maxOf(y, ih)
        while (index < flowContent.size) {
            if (index > 0) belowY += gapPx
            val p = subcompose(index, flowContent[index]).first()
                .measure(Constraints(maxWidth = totalWidth))
            placeables.add(p); xs.add(0); ys.add(belowY)
            belowY += p.height
            index++
        }

        val height = maxOf(belowY, ih, y)
        layout(totalWidth, height) {
            imagePlaceable?.place(imageX, 0)
            for (k in placeables.indices) placeables[k].place(xs[k], ys[k])
        }
    }
}

@Composable
private fun RichImage(
    img: RichTextBlock.Image,
    onClick: (String) -> Unit,
    onLinkClick: (String) -> Unit,
    fillWidth: Boolean = false
) {
    val inlineYouTubeEnabled = LocalInlineYouTubePlaybackEnabled.current
    val linkedYouTubeId = remember(img.linkUrl) { img.linkUrl?.let(::youtubeVideoIdFromUrl) }
    var inlineYouTubePlaying by remember(img.url) { mutableStateOf(false) }

    if (inlineYouTubeEnabled && linkedYouTubeId != null && inlineYouTubePlaying) {
        YouTubeInlineEmbed(videoId = linkedYouTubeId, modifier = Modifier.fillMaxWidth())
        return
    }

    // Pixel size of the decoded source, learned once it loads. AniList sizes a width-less image
    // from the source itself, so the app cannot do the same until it has one to measure.
    var source by remember(img.url) { mutableStateOf<RichImageSource?>(null) }

    // Width for the states that have nothing to measure yet — the SVG probe and its skeleton.
    val mod = rasterModifier(img, fillWidth, source = null)

    // Resolve whether this URL is actually an SVG (by content type — badge/widget services serve
    // image/svg+xml from extension-less URLs). SVGs are routed to a WebView because Coil's
    // AndroidSVG backend can't render foreignObject/CSS-animated widgets or nested-SVG logos.
    val initialKind = remember(img.url) { RichSvgResolver.quickKind(img.url) }
    val kind by produceState(initialKind, img.url) {
        if (value is RichImgKind.Loading) value = RichSvgResolver.resolve(img.url)
    }

    when (val resolved = kind) {
        is RichImgKind.Svg -> {
            // Size the WebView to the badge's natural width (capped) so a small badge isn't
            // stretched to full width; the centered Column then centers it and the tap target
            // matches the badge instead of spanning the row. An explicit width/percent on the
            // source still wins; only width-less SVGs fall back to the intrinsic width.
            val svgMod = when {
                fillWidth -> Modifier.fillMaxWidth()
                img.isPercent && img.width != null ->
                    Modifier.fillMaxWidth((img.width / 100f).coerceIn(0f, 1f))
                img.width != null ->
                    Modifier.widthIn(max = img.width.coerceIn(0, MAX_RICH_IMAGE_WIDTH_DP).dp)
                        .fillMaxWidth()
                resolved.naturalWidthDp != null ->
                    Modifier.widthIn(
                        max = resolved.naturalWidthDp
                            .coerceIn(1f, MAX_RICH_IMAGE_WIDTH_DP.toFloat()).dp
                    ).fillMaxWidth()
                else -> Modifier.fillMaxWidth()
            }
            RichSvgView(
                svg = resolved,
                linkUrl = img.linkUrl,
                onLinkClick = onLinkClick,
                modifier = svgMod
                    .aspectRatio(resolved.aspectRatio)
                    .clip(RoundedCornerShape(8.dp))
            )
        }

        RichImgKind.Loading -> {
            ImageLoadingSkeleton(modifier = mod, aspectRatio = null)
        }

        RichImgKind.Raster -> {
            val placeholderAspectRatio =
                if (img.width != null && img.height != null && img.height > 0) {
                    img.width.toFloat() / img.height.toFloat()
                } else {
                    null
                }
            val isSmallUnknown = img.width == null && !fillWidth
            val needsSourceSize = img.needsSourceSize(fillWidth)

            SubcomposeAsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(img.url)
                                        // Kept as an offline-safe fallback: if the SVG probe failed (e.g. no network)
                    // a simple SVG still decodes here. No-op for raster sources.
                    .decoderFactory(SvgDecoder.Factory())
                    .build(),
                contentDescription = null,
                // The box already carries the width the markup asked for, so scale the source to
                // fill it: a browser upscales an `<img width=220>` whose source is 166 px wide, and
                // Fit does not — it leaves the source centred in a wider box, which is what made two
                // thumbnails declared the same width draw at different sizes. Inside only applies
                // while a width-less image has no measured source yet, so a small one does not flash
                // across the whole row before settling.
                contentScale = if (img.width == null && source == null && !fillWidth) {
                    ContentScale.Inside
                } else {
                    ContentScale.FillWidth
                },
                loading = {
                    ImageLoadingSkeleton(
                        modifier = if (isSmallUnknown) Modifier.size(48.dp) else Modifier.fillMaxWidth(),
                        aspectRatio = if (isSmallUnknown) null else placeholderAspectRatio
                    )
                },
                onSuccess = if (!needsSourceSize) null else { state ->
                    val image = state.result.image
                    if (image.width > 0 && image.height > 0) {
                        source = RichImageSource(image.width, image.height)
                    }
                },
                modifier = rasterModifier(img, fillWidth, source)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        if (inlineYouTubeEnabled && linkedYouTubeId != null) {
                            inlineYouTubePlaying = true
                        } else if (img.linkUrl != null) {
                            onLinkClick(img.linkUrl)
                        } else {
                            onClick(img.url)
                        }
                    }
            )
        }
    }
}

@Composable
private fun ImageLoadingSkeleton(
    modifier: Modifier = Modifier,
    aspectRatio: Float? = 16f / 9f
) {
    val sizedModifier = if (aspectRatio != null) {
        modifier.aspectRatio(aspectRatio)
    } else {
        modifier.heightIn(min = 120.dp)
    }
    // The animated shimmer already communicates loading; an extra spinner only adds visual noise.
    Box(
        modifier = sizedModifier
            .clip(RoundedCornerShape(8.dp))
            .shimmerEffect()
    )
}

private fun RichTextAlignment.toTextAlign(): TextAlign = when (this) {
    RichTextAlignment.Start -> TextAlign.Start
    RichTextAlignment.Center -> TextAlign.Center
    RichTextAlignment.End -> TextAlign.Right
    RichTextAlignment.Justify -> TextAlign.Justify
}

private class RichInlineText(
    val text: AnnotatedString,
    val inlineContent: Map<String, InlineTextContent>
)

/**
 * Make the space immediately before an inline [RichTextInline.Image] non-breaking, so a trailing
 * emoji stays on the same line as the word it follows (e.g. "Heavens 🙂") instead of wrapping to a
 * line of its own — which, when it contains only inline content, fails to honor center alignment.
 */
private fun List<RichTextInline>.bindInlineImagesToText(): List<RichTextInline> {
    val result = ArrayList<RichTextInline>(size)
    for (inline in this) {
        val processed = when (inline) {
            is RichTextInline.Bold -> RichTextInline.Bold(inline.children.bindInlineImagesToText())
            is RichTextInline.Italic -> RichTextInline.Italic(inline.children.bindInlineImagesToText())
            is RichTextInline.BoldItalic -> RichTextInline.BoldItalic(inline.children.bindInlineImagesToText())
            is RichTextInline.Strikethrough -> RichTextInline.Strikethrough(inline.children.bindInlineImagesToText())
            is RichTextInline.Link -> RichTextInline.Link(inline.url, inline.children.bindInlineImagesToText())
            is RichTextInline.Spoiler -> RichTextInline.Spoiler(inline.label, inline.children.bindInlineImagesToText())
            else -> inline
        }
        if (processed is RichTextInline.Image && result.isNotEmpty()) {
            result[result.lastIndex] = result.last().withNonBreakingTrailingSpace()
        }
        result.add(processed)
    }
    return result
}

private fun RichTextInline.withNonBreakingTrailingSpace(): RichTextInline = when (this) {
    is RichTextInline.Text ->
        if (value.endsWith(' ')) RichTextInline.Text(value.dropLast(1) + ' ') else this
    is RichTextInline.Bold ->
        if (children.isEmpty()) this
        else RichTextInline.Bold(children.dropLast(1) + children.last().withNonBreakingTrailingSpace())
    is RichTextInline.Italic ->
        if (children.isEmpty()) this
        else RichTextInline.Italic(children.dropLast(1) + children.last().withNonBreakingTrailingSpace())
    is RichTextInline.BoldItalic ->
        if (children.isEmpty()) this
        else RichTextInline.BoldItalic(children.dropLast(1) + children.last().withNonBreakingTrailingSpace())
    is RichTextInline.Strikethrough ->
        if (children.isEmpty()) this
        else RichTextInline.Strikethrough(children.dropLast(1) + children.last().withNonBreakingTrailingSpace())
    is RichTextInline.Link ->
        if (children.isEmpty()) this
        else RichTextInline.Link(url, children.dropLast(1) + children.last().withNonBreakingTrailingSpace())
    else -> this
}

/**
 * Which inline spoilers of one text block are open, and how both states look. They are numbered in
 * reading order while the text is built, hidden ones' nested spoilers included, so a number keeps
 * pointing at the same spoiler whatever opens around it.
 */
private class InlineSpoilers(
    private val open: SnapshotStateMap<Int, Boolean>,
    val hiddenStyle: SpanStyle,
    val shownStyle: SpanStyle,
    val hideTint: Color,
    val defaultLabel: String,
    val hideLabel: String
) {
    private var next = 0

    fun claim(): Int = next++

    fun isOpen(index: Int): Boolean = open[index] == true

    fun toggle(index: Int) {
        open[index] = !isOpen(index)
    }

    /** Numbers the spoilers inside one that stays shut, without drawing them. */
    fun skip(inlines: List<RichTextInline>) {
        for (inline in inlines) {
            when (inline) {
                is RichTextInline.Spoiler -> {
                    claim()
                    skip(inline.children)
                }
                is RichTextInline.Bold -> skip(inline.children)
                is RichTextInline.Italic -> skip(inline.children)
                is RichTextInline.BoldItalic -> skip(inline.children)
                is RichTextInline.Strikethrough -> skip(inline.children)
                is RichTextInline.Link -> skip(inline.children)
                else -> Unit
            }
        }
    }
}

@Composable
private fun rememberInlineSpoilers(key: Any, spoilerColor: Color): InlineSpoilers {
    val open = remember(key) { mutableStateMapOf<Int, Boolean>() }
    return InlineSpoilers(
        open = open,
        hiddenStyle = SpanStyle(
            color = spoilerColor.copy(alpha = 0.8f),
            background = spoilerColor.copy(alpha = 0.15f),
            fontStyle = FontStyle.Italic,
            fontWeight = FontWeight.SemiBold
        ),
        shownStyle = SpanStyle(background = spoilerColor.copy(alpha = 0.05f)),
        hideTint = spoilerColor.copy(alpha = 0.8f),
        defaultLabel = stringResource(R.string.richtext_format_spoiler),
        hideLabel = stringResource(R.string.cd_richtext_spoiler_hide)
    )
}

private fun List<RichTextInline>.toRichInlineText(
    baseStyle: TextStyle,
    baseColor: Color,
    linkColor: Color,
    codeBackground: Color,
    headingKind: RichTextTextKind,
    linkListener: LinkInteractionListener,
    spoilers: InlineSpoilers
): RichInlineText {
    val inlineContent = LinkedHashMap<String, InlineTextContent>()
    val prepared = bindInlineImagesToText()
    val text = buildAnnotatedString {
        withStyle(headingKind.toSpanStyle(baseStyle)) {
            appendInlines(
                inlines = prepared,
                baseColor = baseColor,
                linkColor = linkColor,
                codeBackground = codeBackground,
                linkListener = linkListener,
                inlineContent = inlineContent,
                spoilers = spoilers
            )
        }
    }
    return RichInlineText(text, inlineContent)
}

private fun AnnotatedString.Builder.appendInlines(
    inlines: List<RichTextInline>,
    baseColor: Color,
    linkColor: Color,
    codeBackground: Color,
    linkListener: LinkInteractionListener,
    inlineContent: MutableMap<String, InlineTextContent>,
    spoilers: InlineSpoilers
) {
    for (inline in inlines) {
        when (inline) {
            is RichTextInline.Text -> append(inline.value)
            is RichTextInline.LineBreak -> append("\n")
            is RichTextInline.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                appendInlines(inline.children, baseColor, linkColor, codeBackground, linkListener, inlineContent, spoilers)
            }

            is RichTextInline.Italic -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                appendInlines(inline.children, baseColor, linkColor, codeBackground, linkListener, inlineContent, spoilers)
            }

            is RichTextInline.BoldItalic -> withStyle(
                SpanStyle(
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic
                )
            ) {
                appendInlines(inline.children, baseColor, linkColor, codeBackground, linkListener, inlineContent, spoilers)
            }

            is RichTextInline.Strikethrough -> withStyle(
                SpanStyle(textDecoration = TextDecoration.LineThrough)
            ) {
                appendInlines(inline.children, baseColor, linkColor, codeBackground, linkListener, inlineContent, spoilers)
            }

            is RichTextInline.Spoiler -> {
                val index = spoilers.claim()
                if (spoilers.isOpen(index)) {
                    withStyle(spoilers.shownStyle) {
                        appendInlines(inline.children, baseColor, linkColor, codeBackground, linkListener, inlineContent, spoilers)
                    }
                    // A tap on the open text belongs to its links, so shutting it again gets a mark of its own.
                    val id = "spoiler-hide-$index"
                    inlineContent[id] = InlineTextContent(
                        Placeholder(
                            width = 18.sp,
                            height = 18.sp,
                            placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = spoilers.hideLabel,
                            tint = spoilers.hideTint,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .clickable(role = Role.Button) { spoilers.toggle(index) }
                                .padding(2.dp)
                        )
                    }
                    appendInlineContent(id, " ")
                } else {
                    spoilers.skip(inline.children)
                    pushLink(
                        LinkAnnotation.Clickable(
                            tag = "spoiler-$index",
                            styles = TextLinkStyles(style = spoilers.hiddenStyle),
                            linkInteractionListener = { spoilers.toggle(index) }
                        )
                    )
                    append(" ${inline.label ?: spoilers.defaultLabel} ")
                    pop()
                }
            }

            is RichTextInline.Link -> {
                // Clickable annotation with a stable listener — the tap is delivered by the
                // annotation itself rather than via a global LocalUriHandler override, so
                // recompositions never tear down the link's gesture node. The url rides along
                // as the annotation tag and is routed by AniLinkRouter on click.
                pushLink(
                    LinkAnnotation.Clickable(
                        tag = inline.url,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline
                            ),
                            pressedStyle = SpanStyle(
                                color = linkColor.copy(alpha = 0.6f),
                                textDecoration = TextDecoration.Underline
                            )
                        ),
                        linkInteractionListener = linkListener
                    )
                )
                appendInlines(inline.children, baseColor, linkColor, codeBackground, linkListener, inlineContent, spoilers)
                pop()
            }

            is RichTextInline.InlineCode -> {
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBackground,
                        color = if (codeBackground.luminance() > 0.5f) Color.Black else Color.White,
                        fontSize = 13.sp
                    )
                ) {
                    append(inline.code)
                }
            }

            is RichTextInline.Image -> {
                // Emoji-sized inline image: register an InlineTextContent box sized to the
                // requested px (≈sp) so it flows with the surrounding text on the same line.
                val id = "inline-img-${inlineContent.size}"
                val side = (inline.width ?: 24).coerceIn(14, 72)
                inlineContent[id] = InlineTextContent(
                    Placeholder(
                        width = side.sp,
                        height = side.sp,
                        placeholderVerticalAlign = PlaceholderVerticalAlign.Center
                    )
                ) {
                    // Plain AsyncImage (not SubcomposeAsyncImage): a SubcomposeLayout inside text
                    // inline content can mis-measure and drop the box out of the line flow.
                    AsyncImage(
                        model = inline.url,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                // Use a non-breaking space as the placeholder char so the line breaker never
                // inserts a break before the emoji box — it stays on its preceding word's line
                // (and thus honors the heading's center alignment) instead of wrapping alone.
                appendInlineContent(id, " ")
            }
        }
    }
}

private fun RichTextTextKind.toSpanStyle(base: TextStyle): SpanStyle = when (this) {
    RichTextTextKind.Paragraph -> SpanStyle()
    RichTextTextKind.Heading1 -> SpanStyle(fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
    RichTextTextKind.Heading2 -> SpanStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold)
    RichTextTextKind.Heading3 -> SpanStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold)
    RichTextTextKind.Heading4 -> SpanStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    RichTextTextKind.Heading5 -> SpanStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
}

/**
 * Heading font sizes are applied per-span via [toSpanStyle], but a paragraph's [lineHeight] stays
 * at the base body style (~20sp). A 28sp heading in a 20sp line box overlaps when it wraps and even
 * overflows into the next block. Scale the line height to the heading size (≈1.2×) so wrapped
 * headings lay out cleanly. Paragraphs keep the base line height.
 */
private fun RichTextTextKind.withHeadingLineHeight(base: TextStyle): TextStyle = when (this) {
    RichTextTextKind.Paragraph -> base
    RichTextTextKind.Heading1 -> base.copy(lineHeight = 34.sp)
    RichTextTextKind.Heading2 -> base.copy(lineHeight = 30.sp)
    RichTextTextKind.Heading3 -> base.copy(lineHeight = 26.sp)
    RichTextTextKind.Heading4 -> base.copy(lineHeight = 24.sp)
    RichTextTextKind.Heading5 -> base.copy(lineHeight = 22.sp)
}

@Composable
private fun YouTubeInlineEmbed(videoId: String, modifier: Modifier = Modifier) {
    YouTubePlaybackSurface(videoId = videoId, modifier = modifier)
}

private fun youtubeVideoIdFromUrl(value: String): String? {
    val rawUrl = value.trim()
    val normalizedUrl = if (rawUrl.startsWith("http://", true) ||
        rawUrl.startsWith("https://", true)
    ) rawUrl else "https://$rawUrl"
    val uri = runCatching { android.net.Uri.parse(normalizedUrl) }.getOrNull() ?: return null
    val host = uri.host?.lowercase() ?: return null
    val isYouTube = host == "youtube.com" || host == "www.youtube.com" ||
        host == "m.youtube.com" || host == "music.youtube.com" ||
        host == "youtube-nocookie.com" || host == "www.youtube-nocookie.com" ||
        host == "youtu.be" || host == "www.youtu.be"
    if (!isYouTube) return null

    val segments = uri.pathSegments
    val candidate = when {
        host == "youtu.be" || host == "www.youtu.be" -> segments.firstOrNull()
        uri.path.equals("/watch", ignoreCase = true) -> uri.getQueryParameter("v")
        segments.size >= 2 && segments[0].lowercase() in setOf("shorts", "live", "embed", "v") ->
            segments[1]
        else -> null
    } ?: return null

    return candidate.takeIf { it.matches(Regex("[a-zA-Z0-9_-]{11}")) }
}
