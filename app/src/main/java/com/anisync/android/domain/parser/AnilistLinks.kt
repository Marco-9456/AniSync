package com.anisync.android.domain.parser

/**
 * Every AniList link of [blocks] that is drawn as a card, in reading order, those inside spoilers,
 * quotes, lists and tables included.
 */
fun collectAnilistLinks(blocks: List<RichTextBlock>): List<RichTextBlock.AnilistLink> {
    val result = ArrayList<RichTextBlock.AnilistLink>()
    collectInto(blocks, result)
    return result
}

private fun collectInto(blocks: List<RichTextBlock>, out: MutableList<RichTextBlock.AnilistLink>) {
    for (block in blocks) {
        when (block) {
            is RichTextBlock.AnilistLink -> out.add(block)
            is RichTextBlock.Spoiler -> collectInto(block.children, out)
            is RichTextBlock.Blockquote -> collectInto(block.children, out)
            is RichTextBlock.ListBlock -> block.items.forEach { collectInto(it.children, out) }
            is RichTextBlock.Table -> block.rows.forEach { row ->
                row.cells.forEach { cell -> collectInto(cell.children, out) }
            }
            is RichTextBlock.InlineGroup -> block.children.forEach {
                if (it is RichTextBlock.AnilistLink) out.add(it)
            }
            else -> Unit
        }
    }
}
