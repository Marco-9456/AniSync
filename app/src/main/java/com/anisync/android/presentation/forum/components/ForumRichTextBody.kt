package com.anisync.android.presentation.forum.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.anisync.android.domain.parser.ParsedRichText
import com.anisync.android.presentation.components.AsyncRichTextRenderer
import com.anisync.android.presentation.components.RichTextRenderer

/**
 * Shared forum rich-text entry point.
 *
 * Raw HTML and already-parsed thread/comment bodies use the same renderer defaults as the
 * Edit → Preview pane, including typography, block spacing, AniList preview layout and links.
 */
@Composable
internal fun ForumRichTextBody(
    modifier: Modifier = Modifier,
    html: String? = null,
    parsedData: ParsedRichText? = null
) {
    when {
        parsedData != null -> RichTextRenderer(parsedData = parsedData, modifier = modifier)
        !html.isNullOrBlank() -> AsyncRichTextRenderer(html = html, modifier = modifier)
    }
}
