package com.anisync.android.domain

/**
 * The tab order the Library stores holds more than custom lists. The status tabs and the synthetic
 * All tab sit in it too, and only the rest are lists on AniList, so only they may be sent there or
 * offered as a list an entry can join.
 */
object LibraryTabs {
    /** The synthetic, always-first All tab, the union of every status list. */
    const val ALL_ID = "all"

    /** Marks a tab that stands for a status, Favorites included. */
    const val STATUS_PREFIX = "status:"

    fun isCustomList(id: String): Boolean = id != ALL_ID && !id.startsWith(STATUS_PREFIX)

    /** The custom lists AniList should hold once [added] joins the stored [order], without the synthetic tabs. */
    fun customListsWith(order: List<String>, added: String): List<String> {
        val custom = order.filter(::isCustomList)
        return if (added in custom) custom else custom + added
    }
}
