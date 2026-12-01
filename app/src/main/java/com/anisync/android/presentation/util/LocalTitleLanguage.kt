package com.anisync.android.presentation.util

import androidx.compose.runtime.staticCompositionLocalOf
import com.anisync.android.data.TitleLanguage

/** The account's title language, provided at the app root from `AppSettings.titleLanguage`. */
val LocalTitleLanguage = staticCompositionLocalOf { TitleLanguage.ROMAJI }
