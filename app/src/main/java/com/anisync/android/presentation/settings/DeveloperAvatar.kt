package com.anisync.android.presentation.settings

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import java.util.concurrent.atomic.AtomicBoolean

/** The developer's GitHub picture, behind About's easter egg and on Support AniSync. */
private const val DEVELOPER_AVATAR_URL = "https://avatars.githubusercontent.com/u/41828058?v=4"

/**
 * The image loader serves a disk cached image for as long as the cache holds it, and this picture
 * changes under the same URL whenever the developer changes it on GitHub. So the first screen to
 * show it in a process fetches it again, and every copy that arrives starts a new generation with
 * its own memory cache key.
 */
private object DeveloperAvatar {
    private val fetching = AtomicBoolean(false)
    val generation = mutableIntStateOf(0)

    fun memoryKey(generation: Int) = "$DEVELOPER_AVATAR_URL#$generation"

    fun refresh(context: Context) {
        if (!fetching.compareAndSet(false, true)) return
        context.imageLoader.enqueue(
            ImageRequest.Builder(context)
                .data(DEVELOPER_AVATAR_URL)
                .memoryCachePolicy(CachePolicy.DISABLED)
                .diskCachePolicy(CachePolicy.WRITE_ONLY)
                .listener(
                    onCancel = { fetching.set(false) },
                    onError = { _, _ -> fetching.set(false) },
                    onSuccess = { _, _ -> generation.intValue++ },
                )
                .build()
        )
    }
}

/**
 * The developer's avatar for an [coil3.compose.AsyncImage]. A new generation keeps the previous
 * copy on screen until the fetched one is decoded, so the swap never passes through an empty frame.
 */
@Composable
internal fun rememberDeveloperAvatar(): ImageRequest {
    val context = LocalContext.current
    LaunchedEffect(Unit) { DeveloperAvatar.refresh(context.applicationContext) }
    val generation = DeveloperAvatar.generation.intValue
    return remember(context, generation) {
        ImageRequest.Builder(context)
            .data(DEVELOPER_AVATAR_URL)
            .memoryCacheKey(DeveloperAvatar.memoryKey(generation))
            .placeholderMemoryCacheKey(
                if (generation > 0) DeveloperAvatar.memoryKey(generation - 1) else null
            )
            .crossfade(true)
            .build()
    }
}
