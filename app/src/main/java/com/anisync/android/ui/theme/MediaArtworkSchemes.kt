package com.anisync.android.ui.theme

import android.content.Context
import android.content.res.Configuration
import androidx.compose.material3.ColorScheme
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
        val key = appSettings.artworkSchemeKey(coverColor, context.resources.configuration) ?: return
        if (key.isCached()) return
        withContext(Dispatchers.Default) { key.build() }
    }

    /** Whether a page wearing [coverColor] can draw now without building its scheme first. */
    fun isReady(coverColor: String?): Boolean =
        appSettings.artworkSchemeKey(coverColor, context.resources.configuration)?.isCached() ?: true
}

/** The scheme a title page in a cover colour draws in, keyed the way the scheme cache keys it. */
data class ArtworkSchemeKey(
    val seed: Color,
    val darkTheme: Boolean,
    val amoled: Boolean,
    val paletteStyle: PaletteStyle,
) {
    fun isCached(): Boolean = cachedSeededColorScheme(seed, darkTheme, amoled, paletteStyle) != null

    fun build(): ColorScheme = seededColorScheme(seed, darkTheme, amoled, paletteStyle)
}

/** Null when a page in [coverColor] keeps the app's colours, so there is nothing to build. */
fun AppSettings.artworkSchemeKey(coverColor: String?, configuration: Configuration): ArtworkSchemeKey? {
    if (!mediaArtworkTheming.value) return null
    val seed = mediaArtworkSeedColor(coverColor) ?: return null
    return ArtworkSchemeKey(
        seed = seed,
        darkTheme = themeMode.value.resolveDarkTheme(configuration),
        amoled = amoledEnabled.value,
        paletteStyle = paletteStyle.value,
    )
}
