package com.anisync.android.domain

import com.anisync.android.domain.recap.parseProgress

/** The list update verbs that count episodes or chapters. AniList writes every verb in English. */
enum class ListUpdateVerb { WATCHED, REWATCHED, READ, REREAD }

/** A list update with its count, such as "watched episode" over "1 - 3". */
data class CountedListUpdate(val verb: ListUpdateVerb, val range: IntRange)

/** [status] and [progress] as a counted update, or null for a verb without a count, such as completed. */
fun countedListUpdate(status: String?, progress: String?): CountedListUpdate? {
    val verb = status?.trim()?.lowercase().orEmpty()
    val kind = when {
        verb.startsWith("rewatched episode") -> ListUpdateVerb.REWATCHED
        verb.startsWith("watched episode") -> ListUpdateVerb.WATCHED
        verb.startsWith("reread chapter") -> ListUpdateVerb.REREAD
        verb.startsWith("read chapter") -> ListUpdateVerb.READ
        else -> return null
    }
    return parseProgress(progress)?.let { CountedListUpdate(kind, it) }
}

/** AniList's own wording with its first letter raised, for updates the app has no phrase for. */
fun aniListWording(status: String?, progress: String?): String {
    val verb = status?.trim()?.lowercase().orEmpty().replaceFirstChar { it.titlecase() }
    return listOfNotNull(verb.takeIf { it.isNotBlank() }, progress?.takeIf { it.isNotBlank() }).joinToString(" ")
}
