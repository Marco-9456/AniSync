package com.anisync.android.domain

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/**
 * A character's or a staff member's height. [initial] is their height when first introduced, for
 * someone who grows later, and then [min] and [max] are absent. Otherwise equal ends are one height.
 */
@Immutable
@Serializable
data class PersonHeight(
    val initial: Value? = null,
    val min: Value? = null,
    val max: Value? = null
) {
    /** [metric] in centimetres, [imperial] already written out by AniList, like 5'7". */
    @Immutable
    @Serializable
    data class Value(val metric: Double, val imperial: String?)

    /** The two ends to show, the same one twice for a single height. Null when there is none. */
    val ends: Pair<Value, Value>?
        get() = initial?.let { it to it } ?: if (min != null && max != null) min to max else null

    val isInitial: Boolean get() = initial != null
}
