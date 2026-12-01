package com.anisync.android.domain

import androidx.compose.runtime.Immutable
import com.anisync.android.domain.parser.LinkPreviewKey
import com.anisync.android.domain.parser.RichTextBlock

@Immutable
data class LinkPreview(
    val title: String,
    val imageUrl: String?,
    /** Average cover color as a `#RRGGBB` hex string (media only); used to tint the link card. */
    val coverColor: String? = null,
    /** Optional secondary line (media: format · year). */
    val subtitle: String? = null,
    /** A title's banner, and whether it is known, so the page it opens holds the right header height. */
    val bannerUrl: String? = null,
    val bannerKnown: Boolean = false,
    /** A character's or staff member's full and native names, for the page the card opens. */
    val fullName: String? = null,
    val nativeName: String? = null,
    /** A title's name in every language (media only), so the card follows the title language. */
    val titles: TitleSet? = null
)

interface LinkPreviewProvider {
    suspend fun getPreviews(links: List<RichTextBlock.AnilistLink>): Map<LinkPreviewKey, LinkPreview>
}
