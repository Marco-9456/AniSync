package com.anisync.android.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.anisync.android.util.TranslateUtils
import com.anisync.android.util.stripHtml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Automatically translates text to Indonesian. Until the translation is ready (or if it fails),
 * the original text remains visible. TranslateUtils caches successful translations locally.
 */
@Composable
fun rememberAutoTranslatedText(rawText: String?): String? {
    val context = LocalContext.current
    val source = remember(rawText) { rawText?.stripHtml()?.trim().orEmpty() }
    var translated by remember(source) { mutableStateOf<String?>(null) }

    LaunchedEffect(source) {
        if (source.isBlank()) {
            translated = null
            return@LaunchedEffect
        }
        translated = try {
            withContext(Dispatchers.IO) {
                TranslateUtils.translateToIndonesian(context, source)
            }
        } catch (_: Exception) {
            null
        }
    }

    return translated?.takeIf(String::isNotBlank)
}
