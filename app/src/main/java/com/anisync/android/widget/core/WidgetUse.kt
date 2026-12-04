package com.anisync.android.widget.core

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import com.anisync.android.widget.AiringTodayWidgetProvider
import com.anisync.android.widget.TrendingWidgetProvider
import com.anisync.android.widget.UpNextWidgetProvider
import com.anisync.android.widget.WeeklyCalendarWidgetProvider

/**
 * Which widgets are placed on the home screen. Background work that only widgets read stays idle
 * without one, which costs AniList nothing for an install that has none.
 */
object WidgetUse {
    private val readAiring = listOf(
        UpNextWidgetProvider::class.java,
        AiringTodayWidgetProvider::class.java,
        WeeklyCalendarWidgetProvider::class.java,
    )
    private val readTrending = listOf(TrendingWidgetProvider::class.java)

    /** A widget that shows the airing schedule is placed. */
    fun airing(context: Context): Boolean = placed(context, readAiring)

    /** The trending widget is placed. */
    fun trending(context: Context): Boolean = placed(context, readTrending)

    private fun placed(context: Context, providers: List<Class<out AppWidgetProvider>>): Boolean {
        val manager = AppWidgetManager.getInstance(context) ?: return false
        return providers.any { manager.getAppWidgetIds(ComponentName(context, it)).isNotEmpty() }
    }
}
