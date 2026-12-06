package com.anisync.android.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** How eagerly the app refreshes what it shows, chosen in Settings. */
enum class RefreshMode {
    /** Refreshes what has gone old enough to matter. The default. */
    Automatic,

    /** The same, with each lifetime several times longer. */
    DataSaver,

    /** Refreshes only on a pull to refresh or an explicit button. */
    Manual,
}

object RefreshModes {
    /**
     * What the mode means right now. Automatic turns into Data saver while Android's own Data Saver
     * is on for the app, because the person already asked the phone to spend less data.
     */
    fun effective(chosen: RefreshMode, androidDataSaver: Boolean): RefreshMode =
        if (chosen == RefreshMode.Automatic && androidDataSaver) RefreshMode.DataSaver else chosen

    /** The mode in force as the setting and Android's Data Saver change, each change once. */
    fun follow(chosen: Flow<RefreshMode>, androidDataSaver: Flow<Boolean>): Flow<RefreshMode> =
        combine(chosen, androidDataSaver, ::effective).distinctUntilChanged()

    /** A stored name that no build knows reads as the default. */
    fun fromName(name: String?): RefreshMode = RefreshMode.entries.firstOrNull { it.name == name } ?: RefreshMode.Automatic
}
