package com.anisync.android.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember

/**
 * A card's half of a morph: the key it shares with the page it opens, and the offer its tap makes so
 * that page grows out of it. One value carries both, so a card names its kind, id and source once.
 */
@Immutable
class MorphSource internal constructor(
    private val kind: String,
    private val id: Any,
    private val source: String,
    /** The key the card and the page it opens share. */
    val key: String,
) {
    /** Called as the card is tapped, see [Morphs.offer]. */
    fun offer() = Morphs.offer(kind, id, source)
}

/**
 * The morph of a card that opens the [kind] of page [id] from [source], or null where no page grows
 * out of it: off a page of the navigation host, for a source that slides its page in, or when
 * [enabled] is false, such as the later rows of a title in a list where only its first row morphs.
 */
@Composable
fun rememberMorphSource(kind: String, id: Any, source: String?, enabled: Boolean = true): MorphSource? {
    val here = canMorphHere()
    return remember(kind, id, source, enabled, here) {
        val key = when {
            !here || !enabled || source == null -> null
            kind == Morphs.TITLE -> Morphs.titleKey(source, id as Int)
            else -> Morphs.pageKey(source, kind, id)
        }
        key?.let { MorphSource(kind, id, source!!, it) }
    }
}
