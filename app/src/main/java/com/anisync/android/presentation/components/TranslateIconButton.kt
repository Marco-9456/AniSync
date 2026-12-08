package com.anisync.android.presentation.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.util.TranslateUtils
import com.anisync.android.util.stripHtml
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Toggles translated text in the caller's existing content area. */
@Composable
fun TranslateIconButton(
    text: String?,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    tint: Color = LocalContentColor.current,
    onTranslationChange: (String?) -> Unit = {},
    autoTranslate: Boolean = false
) {
    val context = LocalContext.current
    val sourceMarkup = text.orEmpty()
    val plainText = remember(text) { text?.stripHtml()?.trim().orEmpty() }
    var translatedText by remember(sourceMarkup) { mutableStateOf<String?>(null) }
    var isLoading by remember(sourceMarkup) { mutableStateOf(false) }
    var requestToken by remember(sourceMarkup) { mutableIntStateOf(if (autoTranslate) 1 else 0) }
    var isTranslated by remember(sourceMarkup) { mutableStateOf(false) }

    LaunchedEffect(requestToken) {
        if (requestToken > 0 && !isLoading) {
            isLoading = true
            try {
                val result = withContext(Dispatchers.IO) {
                    TranslateUtils.translateMarkupToIndonesian(context, sourceMarkup)
                }
                translatedText = result?.takeIf { it.isNotBlank() }
                if (translatedText != null) {
                    isTranslated = true
                    onTranslationChange(translatedText)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A failed request must return the button to its idle state so it can be retried.
                translatedText = null
                isTranslated = false
            } finally {
                isLoading = false
            }
        }
    }

    IconButton(
        onClick = {
            if (isTranslated) {
                isTranslated = false
                onTranslationChange(null)
            } else if (!isLoading && plainText.isNotBlank()) {
                if (translatedText != null) {
                    isTranslated = true
                    onTranslationChange(translatedText)
                } else {
                    requestToken++
                }
            }
        },
        enabled = plainText.isNotBlank() && !isLoading,
        modifier = modifier
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(iconSize * 0.72f),
                strokeWidth = 2.dp,
                color = tint
            )
        } else {
            Icon(
                imageVector = Icons.Default.Translate,
                contentDescription = stringResource(R.string.translate),
                tint = tint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}
