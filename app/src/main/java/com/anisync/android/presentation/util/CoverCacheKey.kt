package com.anisync.android.presentation.util

import androidx.compose.runtime.Composable
import com.anisync.android.domain.LocalCoverQuality

/** [TransitionKeys.coverCacheKey] at the cover quality the viewer picked. */
@Composable
fun coverCacheKey(prefix: String, mediaId: Int, url: String?): String =
    TransitionKeys.coverCacheKey(prefix, mediaId, LocalCoverQuality.current.name, url)
