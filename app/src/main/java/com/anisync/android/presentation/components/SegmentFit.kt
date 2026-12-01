package com.anisync.android.presentation.components

import kotlin.math.ceil
import kotlin.math.floor

/**
 * The look an equal-width segmented group settles on. [fontSize] is in sp and shared by every
 * label. [weights] is null while the buttons share the width equally, otherwise each button's share.
 */
internal data class SegmentFit(
    val icons: Boolean,
    val compact: Boolean,
    val fontSize: Float,
    val weights: List<Float>? = null,
)

/**
 * Settles an equal-width group on the first look in which every label fits at [comfortSize] or
 * larger: icons with the caller's padding, icons with compact padding, then the same two without
 * icons. When none fits that well, the group takes the larger of two sizes, down to [floorSize]:
 * the one the last look fits, and the one at which widths that follow the labels fit them all.
 * Only when neither fits does a label end in an ellipsis. One look and one size for the whole
 * group keep its buttons alike.
 *
 * [widthAt] gives label `index`'s single-line width in pixels at a size in sp. [space] is the
 * pixels the buttons share, without the gaps between them. Sizes below [maxSize] are steps of
 * [step] up from [floorSize].
 */
internal fun fitSegments(
    hasIcon: List<Boolean>,
    hasBadge: List<Boolean>,
    widthAt: (index: Int, size: Float) -> Float,
    space: Float,
    padding: Float,
    compactPadding: Float,
    iconSpace: Float,
    badgeSpace: Float,
    maxSize: Float,
    comfortSize: Float,
    floorSize: Float,
    step: Float,
): SegmentFit {
    val floorSize = floorSize.coerceAtMost(maxSize)
    val comfortSize = comfortSize.coerceIn(floorSize, maxSize)
    val indices = hasIcon.indices
    // A row hands its weighted children whole pixels, so an equal share is at least the floor of it.
    val share = floor(space / hasIcon.size)
    // The most steps that stay under maxSize, which is only used when every label fits it.
    val topSteps = ceil((maxSize - floorSize) / step - 1e-4f).toInt() - 1
    fun sizeAt(steps: Int) = floorSize + steps * step
    fun badge(index: Int) = if (hasBadge[index]) badgeSpace else 0f

    // The most steps up to [ceiling] at which [overflow] is at most zero, null when the floor overflows.
    // Text is hinted to whole pixels, so a straight line between the two ends is only a first guess.
    fun stepsFitting(ceiling: Int, overflow: (steps: Int) -> Float): Int? {
        val high = overflow(ceiling)
        if (high <= 0f) return ceiling
        val low = overflow(0)
        if (low > 0f) return null
        var steps = floor(-low / (high - low) * ceiling).toInt().coerceIn(0, ceiling - 1)
        while (steps > 0 && overflow(steps) > 0f) steps--
        while (steps + 1 < ceiling && overflow(steps + 1) <= 0f) steps++
        return steps
    }

    fun groupSize(look: SegmentFit): Float? {
        val rooms = indices.map { index ->
            share -
                (if (look.compact) compactPadding else padding) -
                (if (look.icons && hasIcon[index]) iconSpace else 0f) -
                badge(index)
        }
        if (indices.all { widthAt(it, maxSize) <= rooms[it] }) return maxSize
        var steps = topSteps
        if (steps < 0) return null
        for (index in indices) {
            steps = stepsFitting(steps) { widthAt(index, sizeAt(it)) - rooms[index] } ?: return null
        }
        return sizeAt(steps)
    }

    // A pixel each for the rounding of the shares, so a button never falls short of its label.
    fun needs(size: Float) = indices.map { widthAt(it, size) + compactPadding + badge(it) + 1f }
    fun proportionalSize(): Float? {
        if (needs(maxSize).sum() <= space) return maxSize
        if (topSteps < 0) return null
        return stepsFitting(topSteps) { needs(sizeAt(it)).sum() - space }?.let(::sizeAt)
    }

    val looks = buildList {
        for (icons in listOf(true, false)) {
            if (icons && hasIcon.none { it }) continue
            add(SegmentFit(icons, compact = false, fontSize = maxSize))
            if (compactPadding < padding) add(SegmentFit(icons, compact = true, fontSize = maxSize))
        }
    }
    var size: Float? = null
    for (look in looks) {
        size = groupSize(look)
        if (size != null && size >= comfortSize) return look.copy(fontSize = size)
    }
    // Widths that follow the labels only differ much from equal ones when one label is far longer,
    // which is when they keep every label larger.
    val proportional = proportionalSize()
    if (proportional != null && (size == null || proportional > size)) {
        return looks.last().copy(compact = true, fontSize = proportional, weights = needs(proportional))
    }
    return looks.last().copy(fontSize = size ?: floorSize)
}
