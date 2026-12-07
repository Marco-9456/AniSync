package com.anisync.android.presentation.components

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.font.FontWeight

/**
 * Shared native YouTube playback surface for both inline post thumbnails and trailer panels.
 * The caller decides the presentation: posts replace the thumbnail in-place; trailers keep
 * their existing dialog. Quality changes are applied to Media3's adaptive video track selector.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun YouTubePlaybackSurface(
    videoId: String,
    modifier: Modifier = Modifier,
    title: String? = null
) {
    var selectedQuality by remember(videoId) { mutableIntStateOf(480) }
    var resolved by remember(videoId, selectedQuality) {
        mutableStateOf<YouTubeStreamResolver.Resolved?>(null)
    }
    var error by remember(videoId, selectedQuality) { mutableStateOf<String?>(null) }
    var loading by remember(videoId, selectedQuality) { mutableStateOf(true) }

    LaunchedEffect(videoId, selectedQuality) {
        loading = true
        error = null
        resolved = null
        try {
            resolved = YouTubeStreamResolver.resolve(
                "https://www.youtube.com/watch?v=$videoId",
                preferredHeight = selectedQuality
            )
        } catch (failure: Throwable) {
            error = failure.message ?: "Video YouTube gagal dimuat."
        } finally {
            loading = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF101010)),
        contentAlignment = Alignment.Center
    ) {
        val stream = resolved
        when {
            stream != null -> VideoPlayer(
                url = stream.url,
                headers = stream.headers,
                modifier = Modifier.fillMaxSize(),
                containerCornerRadius = 8.dp,
                playerCache = null,
                httpClient = YouTubeStreamResolver.playbackHttpClient,
                mimeType = stream.mimeType,
                youtubeVideoId = videoId,
                preferredVideoHeight = selectedQuality,
                onPreferredVideoHeightChange = { selectedQuality = it },
                startMuted = false,
                loop = false,
                autoPlay = true,
                playbackSpeedOverride = 1f,
                forceContentFit = true
            )
            loading -> androidx.compose.material3.CircularProgressIndicator(color = Color.White)
            else -> Text(
                text = error ?: "Video YouTube tidak tersedia.",
                color = Color.White
            )
        }


    }
}
