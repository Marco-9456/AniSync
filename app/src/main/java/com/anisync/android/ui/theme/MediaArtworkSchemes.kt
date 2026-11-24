package com.anisync.android.ui.theme

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.anisync.android.data.AppSettings
import com.materialkolor.PaletteStyle
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Builds a title's artwork scheme on a background thread before the page that wears it draws, from
 * the same settings the artwork override reads. The first themed frame then finds the scheme cached
 * instead of stalling on it.
 */
class MediaArtworkSchemes @Inject constructor(
    private val appSettings: AppSettings,
    @ApplicationContext private val context: Context,
) {
    /** Returns once the scheme for [coverColor] is cached, or straight away when none applies. */
    suspend fun prepare(coverColor: String?) {
        val key = schemeKey(coverColor) ?: return
        if (key.isCached()) return
        withContext(Dispatchers.Default) {
            seededColorScheme(key.seed, key.darkTheme, key.amoled, key.paletteStyle)
        }
    }

    /** Whether a page wearing [coverColor] can draw now without building its scheme first. */
    fun isReady(coverColor: String?): Boolean = schemeKey(coverColor)?.isCached() ?: true

    private fun schemeKey(coverColor: String?): Key? {
        if (!appSettings.mediaArtworkTheming.value) return null
        val seed = mediaArtworkSeedColor(coverColor) ?: return null
        return Key(
            seed = seed,
            darkTheme = appSettings.themeMode.value.resolveDarkTheme(context.resources.configuration),
            amoled = appSettings.amoledEnabled.value,
            paletteStyle = appSettings.paletteStyle.value,
        )
    }

    private data class Key(
        val seed: Color,
        val darkTheme: Boolean,
        val amoled: Boolean,
        val paletteStyle: PaletteStyle,
    ) {
        fun isCached() = cachedSeededColorScheme(seed, darkTheme, amoled, paletteStyle) != null
    }
}
