package com.anisync.android.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anisync.android.R
import com.anisync.android.util.TranslateUtils
import com.anisync.android.util.stripHtml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Translates synopsis/review text inside AniSync instead of handing it to another app.
 * The original content is left untouched; the translated result is shown in an in-app dialog.
 */
@Composable
fun TranslateIconButton(
    text: String?,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    tint: Color = LocalContentColor.current,
) {
    val context = LocalContext.current
    val plainText = remember(text) { text?.stripHtml()?.trim().orEmpty() }
    var showDialog by remember { mutableStateOf(false) }
    var translatedText by remember(plainText) { mutableStateOf<String?>(null) }
    var isLoading by remember(plainText) { mutableStateOf(false) }
    var error by remember(plainText) { mutableStateOf(false) }
    var retryToken by remember(plainText) { mutableStateOf(0) }

    IconButton(
        onClick = { showDialog = true },
        enabled = plainText.isNotBlank(),
        modifier = modifier,
    ) {
        Icon(
            imageVector = Icons.Default.Translate,
            contentDescription = stringResource(R.string.translate),
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }

    if (showDialog) {
        LaunchedEffect(plainText, retryToken) {
            if (translatedText == null && !isLoading) {
                isLoading = true
                error = false
                try {
                    translatedText = withContext(Dispatchers.IO) {
                        TranslateUtils.translateToIndonesian(context, plainText)
                    }
                    error = translatedText.isNullOrBlank()
                } catch (_: Exception) {
                    error = true
                } finally {
                    isLoading = false
                }
            }
        }

        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("Terjemahan Indonesia") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center
                ) {
                    when {
                        isLoading -> Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.size(12.dp))
                            Text("Menerjemahkan…", style = MaterialTheme.typography.bodyMedium)
                        }
                        translatedText != null -> Text(
                            text = translatedText.orEmpty(),
                            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        error -> Text(
                            text = "Terjemahan gagal. Periksa koneksi internet lalu coba lagi.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                if (error && !isLoading) {
                    TextButton(onClick = {
                        translatedText = null
                        error = false
                        retryToken++
                    }) { Text("Coba lagi") }
                }
                TextButton(onClick = { showDialog = false }) {
                    Text(stringResource(android.R.string.ok))
                }
            }
        )
    }
}
