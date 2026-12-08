package com.anisync.android.presentation.components

import androidx.compose.runtime.withFrameNanos
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.material.icons.filled.Brightness6
import android.provider.Settings as AndroidSettings
import android.media.AudioManager
import android.view.TextureView
import android.graphics.Matrix
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.ui.SubtitleView
import androidx.media3.ui.CaptionStyleCompat
import android.graphics.Typeface
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import okhttp3.OkHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.anisync.android.util.SubtitleTranslationUtils
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import com.anisync.android.R
import com.anisync.android.presentation.util.shimmerEffect
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay

/** Maps provider language names/codes to ISO-639-1 tags understood by Media3. */
internal fun normalizeSubtitleLanguage(value: String?): String {
    val raw = value.orEmpty().trim().lowercase()
    val normalized = raw.substringBefore('(').substringBefore('[').trim()
    return when {
        normalized == "id" || normalized == "in" || normalized == "ind" || normalized.startsWith("indones") || normalized.startsWith("bahasa indonesia") -> "id"
        normalized == "en" || normalized == "eng" || normalized.startsWith("english") -> "en"
        normalized == "ja" || normalized.startsWith("japan") || normalized.startsWith("日本") -> "ja"
        normalized == "ko" || normalized.startsWith("korean") -> "ko"
        normalized == "zh" || normalized.startsWith("chinese") || normalized.startsWith("mandarin") -> "zh"
        normalized == "und" || normalized.isBlank() -> "und"
        normalized.matches(Regex("^[a-z]{2,3}(-[a-z0-9]+)*$")) -> normalized.substringBefore('-')
        else -> "und"
    }
}

private fun preferredSubtitleLanguage(tracks: List<Map<String, Any?>>): String? {
    val available = tracks.mapNotNull { track ->
        val url = (track["url"] ?: track["file"] ?: track["src"])?.toString()
        if (url.isNullOrBlank()) null else normalizeSubtitleLanguage(
            (track["lang"] ?: track["language"] ?: track["label"])?.toString()
        )
    }
    return when {
        "id" in available -> "id"
        "en" in available -> "en"
        else -> null
    }
}

/** Visual state shared by the inline player and its fullscreen overlay. */
internal enum class PlayerState { Loading, Ready, Buffering, Error }

/**
 * Tallest aspect ratio (width/height) the inline frame will take. A portrait clip taller than
 * this (e.g. a 9:16 phone capture) is pillar-boxed inside a 4:5 frame instead of growing to
 * ~1.8× the screen width and shoving the rest of the post off-screen.
 */
private const val MIN_DISPLAY_ASPECT = 0.8f // 4:5

/** Widest aspect ratio the inline frame will take, so an ultrawide clip keeps a usable height. */
private const val MAX_DISPLAY_ASPECT = 2.4f // ~21:9

internal const val DEFAULT_VIDEO_ASPECT = 16f / 9f

internal fun VideoSize.displayAspectRatio(): Float {
    if (width <= 0 || height <= 0) return DEFAULT_VIDEO_ASPECT
    val raw = (width.toFloat() * pixelWidthHeightRatio) / height.toFloat()
    return if (unappliedRotationDegrees % 180 != 0) 1f / raw else raw
}

/** How long the controls linger after the last interaction before fading, while playing. */
private const val CONTROLS_HIDE_DELAY_MS = 3000L

/** Surface width past which the controls step up to tablet-sized touch targets. */
private val WIDE_CONTROLS_MIN_WIDTH = 600.dp

/**
 * An inline video player for the short, looping, user-embedded clips that appear in rich text
 * (activity posts, forum replies, bios). Built on Media3 [ExoPlayer] + [ContentFrame] with a fully
 * custom Material 3 overlay.
 *
 * UX:
 * - **Adaptive framing** — the frame's aspect ratio is clamped to a sane range and the video is
 *   letterboxed ([ContentScale.Fit]) inside themed bars, so odd-shaped, tiny, or huge clips all sit
 *   tidily in the feed instead of distorting or dominating the screen.
 * - **Auto-hiding controls** — controls appear on tap and fade [CONTROLS_HIDE_DELAY_MS] after the
 *   last interaction while playing; they stay put while paused. A single tap toggles them; the
 *   centre button (not the whole surface) controls playback, so there are no accidental pauses.
 * - **Real scrubber** — current/total time with drag-to-seek.
 * - **Fullscreen** — keeps the same player and composition in a fullscreen overlay on the
 *   existing Activity; the host handles orientation changes without launching another page.
 * - **Robust states** — loading skeleton, mid-playback buffering spinner, and a friendly retry card.
 *
 * @param url The URL of the video to play.
 * @param modifier Optional [Modifier] for the root container.
 * @param playerCache [ExoPlayerCache] for retaining player state across recomposition / scrolling.
 * Defaults to [LocalExoPlayerCache]. When `null`, the player is self-managed and released on dispose.
 * @param artwork Drawn in place of the picture, for a source that has none such as an audio file.
 */
@ExperimentalMaterial3Api
@OptIn(UnstableApi::class, ExperimentalMaterial3Api::class)
@Composable
fun VideoPlayer(
    url: String,
    modifier: Modifier = Modifier,
    headers: Map<String, String> = emptyMap(),
    httpClient: OkHttpClient? = null,
    mimeType: String? = null,
    playerCache: ExoPlayerCache? = LocalExoPlayerCache.current,
    startMuted: Boolean = true,
    loop: Boolean = true,
    autoPlay: Boolean = false,
    useWsolaAudio: Boolean = false,
    artwork: (@Composable () -> Unit)? = null,
    sourceOptions: List<String> = emptyList(),
    onSelectSource: (Int) -> Unit = {},
    onPlaybackEnded: () -> Unit = {},
    onAutoNextChange: (Boolean) -> Unit = {},
    autoEnterFullscreen: Boolean = false,
    onFullscreenEntered: () -> Unit = {},
    onFullscreenExited: () -> Unit = {},
    onCinematicLightingChange: (Float) -> Unit = {},
    preloadUrl: String? = null,
    preloadHeaders: Map<String, String> = emptyMap(),
    onBufferComplete: () -> Unit = {},
    aniskipMalId: Int? = null,
    aniskipEpisodeNumber: Int? = null,
    youtubeVideoId: String? = null,
    preferredVideoHeight: Int? = null,
    onPreferredVideoHeightChange: (Int) -> Unit = {},
    containerCornerRadius: Dp = 24.dp,
    playbackSpeedOverride: Float? = null,
    forceContentFit: Boolean = false,
    initialPositionMs: Long = 0L,
    onPlaybackPositionChange: (Long, Long) -> Unit = { _, _ -> },
    subtitleTracks: List<Map<String, Any?>> = emptyList()
) {
    val context = LocalContext.current
    val hostActivity = remember(context) {
        var current: Context = context
        while (current !is Activity && current is ContextWrapper) current = current.baseContext
        current as? Activity
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(youtubeVideoId) {
        FullscreenVideoBridge.youtubeVideoId.value = youtubeVideoId
    }
    LaunchedEffect(subtitleTracks) {
        FullscreenVideoBridge.subtitleTracks.value = subtitleTracks
        FullscreenVideoBridge.translatedSubtitleAvailable.value = false
        FullscreenVideoBridge.subtitleTranslationProgress.floatValue = -1f
        // Prefer native Indonesian, then English while an automatic translation is prepared.
        FullscreenVideoBridge.selectedSubtitleLanguage.value = preferredSubtitleLanguage(subtitleTracks)
    }
    LaunchedEffect(Unit) {
        FullscreenVideoBridge.subtitleSize.floatValue = PlayerPreferences.subtitleSize(context)
        FullscreenVideoBridge.subtitlePosition.floatValue = PlayerPreferences.subtitlePosition(context)
        FullscreenVideoBridge.subtitleOutline.floatValue = PlayerPreferences.subtitleOutline(context)
        FullscreenVideoBridge.subtitleOpacity.floatValue = PlayerPreferences.subtitleOpacity(context)
        FullscreenVideoBridge.subtitleOutlineOpacity.floatValue = PlayerPreferences.subtitleOutlineOpacity(context)
        FullscreenVideoBridge.subtitleBold.value = PlayerPreferences.subtitleBold(context)
    }

    var isMuted by remember { mutableStateOf(startMuted) }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var bufferedPositionMs by remember { mutableLongStateOf(0L) }
    var aniSkipSegments by remember(url, aniskipMalId, aniskipEpisodeNumber) { mutableStateOf<List<AniSkipSegment>>(emptyList()) }
    var isScrubbing by remember { mutableStateOf(false) }
    var videoAspectRatio by remember { mutableFloatStateOf(DEFAULT_VIDEO_ASPECT) }
    var displayMode by remember(url) { mutableStateOf(PlayerPreferences.displayMode(context)) }
    var playerState by remember { mutableStateOf(PlayerState.Loading) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    // The inline surface detaches while the same player is rendered in a fullscreen Popup
    // inside this Activity. No Activity launch or player handoff occurs.
    var handedOff by remember { mutableStateOf(false) }
    var fullscreenOverlayVisible by remember { mutableStateOf(false) }
    val originalRequestedOrientation = remember(hostActivity) {
        hostActivity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
    val isHandedOff by rememberUpdatedState(handedOff)
    val currentOnPlaybackEnded by rememberUpdatedState(onPlaybackEnded)
    val currentOnAutoNextChange by rememberUpdatedState(onAutoNextChange)
    val currentOnBufferComplete by rememberUpdatedState(onBufferComplete)
    val currentOnPlaybackPositionChange by rememberUpdatedState(onPlaybackPositionChange)
    var bufferCompletionNotified by remember(url) { mutableStateOf(false) }
    var previousVideoUrl by remember { mutableStateOf(url) }
    var inlineMediaTransitionKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(url) {
        if (previousVideoUrl != url) {
            inlineMediaTransitionKey++
            previousVideoUrl = url
        }
    }
    LaunchedEffect(url, aniskipMalId, aniskipEpisodeNumber, durationMs) {
        aniSkipSegments = emptyList()
        FullscreenVideoBridge.aniSkipSegments.value = emptyList()
        val id = aniskipMalId
        val number = aniskipEpisodeNumber
        if (id != null && id > 0 && number != null && number > 0 && durationMs > 0L) {
            val segments = AniSkipRepository.getSegments(id, number, durationMs)
            aniSkipSegments = segments
            FullscreenVideoBridge.aniSkipSegments.value = segments
        }
    }
    var playbackEndHandled by remember(url) { mutableStateOf(false) }
    var selectedAudioRenderer by remember(useWsolaAudio) {
        mutableStateOf(
            if (useWsolaAudio) EpisodeAudioRendererPreferences.get(context)
            else EpisodeAudioRenderer.MEDIA3_SONIC
        )
    }
    var pendingRendererResumeMs by remember(url) { mutableLongStateOf(0L) }

    LaunchedEffect(headers, httpClient, mimeType, useWsolaAudio, selectedAudioRenderer) {
        FullscreenVideoBridge.requestHeaders = headers
        FullscreenVideoBridge.requestHttpClient = httpClient
        FullscreenVideoBridge.requestMimeType = mimeType
        FullscreenVideoBridge.requestUseWsolaAudio = useWsolaAudio
        FullscreenVideoBridge.requestAudioRenderer = selectedAudioRenderer
    }

    // Recreate only episode players when the selected audio path changes; retain the playhead.
    val exoPlayer = if (playerCache != null && !useWsolaAudio && httpClient == null) {
        remember(url, headers) { playerCache.getOrCreate(url, headers) }
    } else {
        // Keep the same ExoPlayer instance while the episode URL changes. The media-item
        // effect below performs the transition in-place, which is essential while the fullscreen
        // Dialog owns the decoder surface; recreating the player here can strand fullscreen on
        // the old surface until a rotation forces it to reconnect.
        remember(headers, httpClient, mimeType, useWsolaAudio, selectedAudioRenderer, startMuted, loop, autoPlay) {
            buildVideoExoPlayer(
                context.applicationContext,
                url,
                startMuted,
                loop,
                autoPlay,
                headers = headers,
                httpClient = httpClient,
                mimeType = mimeType,
                useWsolaAudio = useWsolaAudio,
                audioRenderer = selectedAudioRenderer
            )
        }
    }

    LaunchedEffect(exoPlayer) {
        val resumeAt = pendingRendererResumeMs
        if (resumeAt > 0L) {
            exoPlayer.seekTo(resumeAt)
            pendingRendererResumeMs = 0L
        }
    }

    // YouTube adaptive manifests expose separate video renditions. Cap the selected
    // track height so the quality menu changes the actual Media3 track without restarting
    // playback or losing the current position.
    LaunchedEffect(exoPlayer, preferredVideoHeight) {
        val maxHeight = preferredVideoHeight ?: Int.MAX_VALUE
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setMaxVideoSize(Int.MAX_VALUE, maxHeight)
            .build()
    }

    // Keep one player instance for the lifetime of this episode panel. When Auto Next changes
    // the source, the fullscreen overlay follows the replacement player without an Activity handoff.
    LaunchedEffect(exoPlayer, url, mimeType, subtitleTracks) {
        val currentUri = exoPlayer.currentMediaItem?.localConfiguration?.uri?.toString()
        if (currentUri != url || exoPlayer.currentMediaItem?.localConfiguration?.subtitleConfigurations?.size != subtitleTracks.size) {
            playbackEndHandled = false
            positionMs = 0L
            durationMs = 0L
            bufferedPositionMs = 0L
            errorMessage = null
            playerState = PlayerState.Loading
            val subtitleConfigurations = subtitleTracks.mapNotNull { subtitle ->
                val subtitleUrl = (subtitle["url"] ?: subtitle["file"] ?: subtitle["src"])?.toString()?.takeIf { it.startsWith("http://") || it.startsWith("https://") } ?: return@mapNotNull null
                val rawLanguage = (subtitle["lang"] ?: subtitle["language"] ?: subtitle["label"])?.toString()?.takeIf(String::isNotBlank) ?: "und"
                val language = normalizeSubtitleLanguage(rawLanguage)
                val lowerUrl = subtitleUrl.substringBefore('?').lowercase()
                val subtitleMime = when {
                    lowerUrl.endsWith(".vtt") -> "text/vtt"
                    lowerUrl.endsWith(".srt") -> "application/x-subrip"
                    lowerUrl.endsWith(".ass") || lowerUrl.endsWith(".ssa") -> "text/x-ssa"
                    lowerUrl.endsWith(".ttml") || lowerUrl.endsWith(".xml") -> "application/ttml+xml"
                    else -> (subtitle["mimeType"] ?: subtitle["mime_type"])?.toString() ?: "text/vtt"
                }
                MediaItem.SubtitleConfiguration.Builder(android.net.Uri.parse(subtitleUrl))
                    .setMimeType(subtitleMime)
                    .setLanguage(language)
                    .setLabel(rawLanguage)
                    .setSelectionFlags(0)
                    .build()
            }
            FullscreenVideoBridge.translatedSubtitleAvailable.value = false
            FullscreenVideoBridge.subtitleTranslationProgress.floatValue = -1f
            val selectedLanguage = preferredSubtitleLanguage(subtitleTracks)
            FullscreenVideoBridge.selectedSubtitleLanguage.value = selectedLanguage
            exoPlayer.setMediaItem(
                MediaItem.Builder()
                    .setUri(url)
                    .setMimeType(mimeType)
                    .setSubtitleConfigurations(subtitleConfigurations)
                    .build()
            )
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, selectedLanguage.isNullOrBlank())
                .apply { if (!selectedLanguage.isNullOrBlank()) setPreferredTextLanguage(selectedLanguage) }
                .build()
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true

            // If the provider has English but no Indonesian track, translate it in the background.
            val hasNativeIndonesian = subtitleTracks.any { sub ->
                normalizeSubtitleLanguage((sub["lang"] ?: sub["language"] ?: sub["label"])?.toString()) == "id" &&
                    ((sub["url"] ?: sub["file"] ?: sub["src"])?.toString()?.startsWith("http") == true)
            }
            val englishTrack = subtitleTracks.firstOrNull { sub ->
                normalizeSubtitleLanguage((sub["lang"] ?: sub["language"] ?: sub["label"])?.toString()) == "en" &&
                    ((sub["url"] ?: sub["file"] ?: sub["src"])?.toString()?.startsWith("http") == true)
            }
            if (!hasNativeIndonesian && englishTrack != null) {
                val englishUrl = (englishTrack["url"] ?: englishTrack["file"] ?: englishTrack["src"]).toString()
                FullscreenVideoBridge.translatedSubtitleAvailable.value = false
                FullscreenVideoBridge.subtitleTranslationProgress.floatValue = 0f
                val translatedFile = runCatching {
                    withContext(Dispatchers.IO) {
                        SubtitleTranslationUtils.translateEnglishSubtitle(
                            context = context,
                            url = englishUrl,
                            headers = headers,
                            httpClient = httpClient
                        ) { percent ->
                            FullscreenVideoBridge.subtitleTranslationProgress.floatValue = percent.toFloat()
                        }
                    }
                }.getOrNull()

                if (translatedFile != null &&
                    exoPlayer.currentMediaItem?.localConfiguration?.uri?.toString() == url
                ) {
                    val translatedMime = if (translatedFile.extension.equals("vtt", true)) "text/vtt" else "application/x-subrip"
                    val translatedConfiguration = MediaItem.SubtitleConfiguration.Builder(android.net.Uri.fromFile(translatedFile))
                        .setMimeType(translatedMime)
                        .setLanguage("id")
                        .setLabel("Indonesia (otomatis)")
                        .setSelectionFlags(0)
                        .build()
                    val resumePosition = exoPlayer.currentPosition.coerceAtLeast(0L)
                    val shouldResume = exoPlayer.playWhenReady
                    exoPlayer.setMediaItem(
                        MediaItem.Builder()
                            .setUri(url)
                            .setMimeType(mimeType)
                            .setSubtitleConfigurations(subtitleConfigurations + translatedConfiguration)
                            .build(),
                        resumePosition
                    )
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = shouldResume
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .setPreferredTextLanguage("id")
                        .build()
                    FullscreenVideoBridge.selectedSubtitleLanguage.value = "id"
                    FullscreenVideoBridge.translatedSubtitleAvailable.value = true
                }
                delay(500L)
                FullscreenVideoBridge.subtitleTranslationProgress.floatValue = -1f
            }
        }
        // Restore after Media3 is ready; the player may already have been created with this URL.
        if (initialPositionMs > 0L) {
            var attempts = 0
            while (exoPlayer.playbackState != Player.STATE_READY && attempts < 120) {
                delay(100L)
                attempts++
            }
            if (exoPlayer.playbackState == Player.STATE_READY) exoPlayer.seekTo(initialPositionMs)
        }
    }

    LaunchedEffect(exoPlayer, handedOff) {
        if (handedOff && FullscreenVideoBridge.isFullscreen &&
            FullscreenVideoBridge.player !== exoPlayer
        ) {
            val previousPlayer = FullscreenVideoBridge.player
            exoPlayer.playWhenReady = true
            FullscreenVideoBridge.player = exoPlayer
            // Give the fullscreen overlay time to attach the replacement surface before
            // disposing the previous decoder. Cached players remain owned by their cache.
            delay(150L)
            if (previousPlayer != null && previousPlayer !== exoPlayer &&
                FullscreenVideoBridge.player === exoPlayer
            ) {
                if (playerCache == null || useWsolaAudio) previousPlayer.release()
                else previousPlayer.pause()
            }
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoAspectRatio = videoSize.displayAspectRatio()
                }
            }

            override fun onIsPlayingChanged(isPlayingNow: Boolean) {
                isPlaying = isPlayingNow
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY &&
                    exoPlayer.playWhenReady && !exoPlayer.isPlaying
                ) {
                    exoPlayer.play()
                }
                if (playbackState == Player.STATE_ENDED && !isHandedOff && !playbackEndHandled) {
                    playbackEndHandled = true
                    currentOnPlaybackEnded()
                }
                if (playbackState == Player.STATE_READY) {
                    val d = exoPlayer.duration
                    if (d > 0) durationMs = d
                }
                playerState = mapPlaybackState(playbackState, playerState)
            }

            override fun onPlayerError(error: PlaybackException) {
                // Already being retried by the player itself, see buildVideoExoPlayer.
                if (exoPlayer.playbackState != Player.STATE_IDLE) return
                android.util.Log.e(
                    "VideoPlayer",
                    "Playback error for URL: $url, code: ${error.errorCode}, message: ${error.message}",
                    error
                )
                playerState = PlayerState.Error
                errorMessage = playbackErrorMessage(context, error)
            }
        }

        // Sync initial state from an already-prepared cached player.
        if (exoPlayer.playbackState == Player.STATE_READY) {
            playerState = PlayerState.Ready
            if (exoPlayer.duration > 0) durationMs = exoPlayer.duration
            bufferedPositionMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
        }
        if (exoPlayer.videoSize.width > 0 && exoPlayer.videoSize.height > 0) {
            videoAspectRatio = exoPlayer.videoSize.displayAspectRatio()
        }
        isPlaying = exoPlayer.isPlaying
        exoPlayer.setPlaybackParameters(PlaybackParameters(playbackSpeedOverride ?: PlayerPreferences.playbackSpeed(context), 1f))
        exoPlayer.volume = if (PlayerPreferences.isMuted(context, startMuted)) 0f else FullscreenVideoBridge.volumeGain.floatValue
        isMuted = exoPlayer.volume == 0f
        exoPlayer.addListener(listener)

        onDispose {
            exoPlayer.removeListener(listener)
            // This composable owns self-managed episode players. If its episode sheet is removed
            // during a rotation, a fullscreen dialog hosted inside that sheet is removed too;
            // retaining the bridge reference would leave an audio-only orphan playing underneath
            // the next episode. Auto Next replaces the bridge player before the old effect disposes,
            // so the previous player still follows the normal release path.
            if (FullscreenVideoBridge.player === exoPlayer && isHandedOff) {
                // The fullscreen host lives outside the episode sheet. If rotation disposes the
                // sheet window, keep the decoder alive for that host instead of orphaning playback.
                FullscreenVideoBridge.ownerDisposed = true
            } else {
                if (FullscreenVideoBridge.player === exoPlayer) {
                    FullscreenVideoBridge.player = null
                    FullscreenVideoBridge.isFullscreen = false
                }
                if (playerCache == null || useWsolaAudio) exoPlayer.release() else exoPlayer.pause()
            }
        }
    }

    // Start warming the next source as soon as its URL is resolved. Waiting for the
    // current episode's large forward buffer delayed this work until playback was nearly over,
    // which made Auto Next visibly pause between episodes.
    LaunchedEffect(exoPlayer, preloadUrl, preloadHeaders) {
        val nextUrl = preloadUrl?.takeIf { it.isNotBlank() && it != url } ?: return@LaunchedEffect
        val nextPlayer = buildVideoExoPlayer(
            context.applicationContext,
            nextUrl,
            muted = true,
            loop = false,
            autoPlay = false,
            headers = preloadHeaders,
            useWsolaAudio = useWsolaAudio,
            audioRenderer = selectedAudioRenderer
        )
        try {
            // prepare() starts reading the opening segment into the shared disk cache.
            awaitCancellation()
        } finally {
            nextPlayer.release()
        }
    }

    // Some audio processors can delay Media3's STATE_ENDED callback after the video reaches
    // its final timestamp. Stop at the real media duration and dispatch auto-next exactly once.
    LaunchedEffect(exoPlayer, isPlaying, isHandedOff, durationMs) {
        if (!exoPlayer.playWhenReady || isHandedOff || durationMs <= 0L || playbackEndHandled) return@LaunchedEffect
        while (exoPlayer.playWhenReady && !isHandedOff && !playbackEndHandled) {
            if (exoPlayer.playbackState == Player.STATE_READY &&
                exoPlayer.currentPosition >= durationMs - 400L
            ) {
                delay(700L)
                if (!playbackEndHandled &&
                    exoPlayer.playbackState != Player.STATE_BUFFERING &&
                    exoPlayer.currentPosition >= durationMs - 250L
                ) {
                    playbackEndHandled = true
                    exoPlayer.pause()
                    currentOnPlaybackEnded()
                    break
                }
            }
            delay(150L)
        }
    }

    // Keep the timeline and buffered range moving during both playback and buffering.
    // isPlaying becomes false while Media3 is buffering, so gating this loop on isPlaying
    // freezes the buffer bar precisely when it needs to show progress.
    LaunchedEffect(exoPlayer, isScrubbing) {
        while (!isScrubbing) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            currentOnPlaybackPositionChange(positionMs, exoPlayer.duration.takeIf { it > 0L } ?: durationMs)
            bufferedPositionMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
            val d = exoPlayer.duration
            if (d > 0) durationMs = d
            delay(250L)
        }
    }

    // Resolve the next episode only when the current episode is fully buffered.
    // This avoids network/provider work during normal playback.
    LaunchedEffect(url, bufferedPositionMs, durationMs, bufferCompletionNotified) {
        if (!bufferCompletionNotified &&
            durationMs > 0L &&
            bufferedPositionMs >= durationMs
        ) {
            bufferCompletionNotified = true
            currentOnBufferComplete()
        }
    }

    // Pause on background, resume on foreground (only if it was playing). Skipped while the
    // fullscreen overlay is active; its playback observer owns foreground/background handling.
    DisposableEffect(lifecycleOwner, exoPlayer) {
        var resumeAfterLifecyclePause = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    if (!isHandedOff) {
                        resumeAfterLifecyclePause = exoPlayer.isPlaying
                        if (resumeAfterLifecyclePause) exoPlayer.pause()
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (resumeAfterLifecyclePause && !isHandedOff) exoPlayer.play()
                    resumeAfterLifecyclePause = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(exoPlayer) {
        FullscreenVideoBridge.onPlaybackEnded = {
            // Auto Next changes the media item while the fullscreen overlay remains mounted.
            currentOnPlaybackEnded()
        }
        FullscreenVideoBridge.onAutoNextChange = { currentOnAutoNextChange(it) }
        onDispose {
            // The parent fullscreen host may outlive the sheet's platform window during rotation.
            // Keep callbacks alive for the handed-off player until fullscreen actually exits.
            if (!isHandedOff) {
                FullscreenVideoBridge.onPlaybackEnded = null
                FullscreenVideoBridge.onAutoNextChange = null
            }
        }
    }

    val onPlayPause: () -> Unit = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() }
    val onToggleMute: () -> Unit = {
        isMuted = !isMuted
        PlayerPreferences.setMuted(context, isMuted)
        exoPlayer.volume = if (isMuted) 0f else FullscreenVideoBridge.volumeGain.floatValue
    }
    val onSeek: (Float) -> Unit = { fraction ->
        isScrubbing = true
        val d = durationMs
        if (d > 0) {
            positionMs = (fraction * d).toLong()
            exoPlayer.seekTo(positionMs)
        }
    }
    val onSeekFinished: () -> Unit = { isScrubbing = false }
    val onRetry: () -> Unit = {
        playerState = PlayerState.Loading
        errorMessage = null
        // The failed source stays set, so preparing again retries it with whatever extractor
        // settings the player last chose for this file.
        exoPlayer.prepare()
    }
    val closeFullscreen: () -> Unit = {
        fullscreenOverlayVisible = false
        handedOff = false
        FullscreenVideoBridge.isFullscreen = false
        FullscreenVideoBridge.player = null
        FullscreenVideoBridge.requestCloseFullscreen = null
        hostActivity?.requestedOrientation = originalRequestedOrientation
        if (FullscreenVideoBridge.ownerDisposed) {
            FullscreenVideoBridge.ownerDisposed = false
            FullscreenVideoBridge.onPlaybackEnded = null
            FullscreenVideoBridge.onAutoNextChange = null
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                { exoPlayer.release() },
                180L
            )
        }
        onFullscreenExited()
    }
    val onEnterFullscreen: () -> Unit = {
        if (!fullscreenOverlayVisible && !FullscreenVideoBridge.isFullscreen) {
            FullscreenVideoBridge.player = exoPlayer
            FullscreenVideoBridge.aspectRatio.floatValue = videoAspectRatio
            FullscreenVideoBridge.ownerDisposed = false
            FullscreenVideoBridge.requestCloseFullscreen = closeFullscreen
            FullscreenVideoBridge.isFullscreen = true
            handedOff = true
            fullscreenOverlayVisible = true
            // Keep the existing fullscreen orientation behavior unchanged.
            hostActivity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            onFullscreenEntered()
        }
    }

    // System bars follow the actual display orientation, not just the fullscreen flag.
    // MainActivity handles orientation changes without being recreated, so include the
    // current configuration in the effect keys and re-apply immersive mode after each rotation.
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    LaunchedEffect(fullscreenOverlayVisible, hostActivity, isLandscape) {
        val window = hostActivity?.window ?: return@LaunchedEffect
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        if (fullscreenOverlayVisible && isLandscape) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Never leave the Activity in immersive mode if the player composition is removed.
    DisposableEffect(hostActivity) {
        onDispose {
            hostActivity?.window?.let { window ->
                WindowInsetsControllerCompat(window, window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    LaunchedEffect(
        playerState,
        autoEnterFullscreen,
        handedOff,
        FullscreenVideoBridge.isFullscreen
    ) {
        // The fullscreen host survives the sheet's window being recreated on rotation. A fresh
        // inline composition must not interpret its Ready state as a new auto-fullscreen request.
        if (autoEnterFullscreen &&
            playerState == PlayerState.Ready &&
            !handedOff &&
            !FullscreenVideoBridge.isFullscreen
        ) {
            onEnterFullscreen()
        }
    }

    // Keep the source's real aspect ratio: the frame always takes the full available width,
    // then grows vertically for portrait video instead of cropping it into a fixed 4:5 box.
    val displayAspect = videoAspectRatio.coerceAtLeast(0.1f)

    Box(
        modifier = (if (forceContentFit) {
            // Fixed-frame embeds (such as YouTube's 16:9 player) must use the parent's
            // full bounds; PlayerSurface then fits the source video inside that frame.
            modifier.fillMaxSize()
        } else {
            modifier.fillMaxWidth().aspectRatio(displayAspect)
        })
            .clip(RoundedCornerShape(containerCornerRadius))
            // Black, not a surface tint: any letterboxing a clip's aspect leaves should read as
            // part of the picture rather than a pale frame around it.
            .background(Color.Black)
    ) {
        if (playerState != PlayerState.Error) {
            PlayerSurface(
                exoPlayer = exoPlayer,
                active = !handedOff,
                sourceUrl = url,
                requestHeaders = headers,
                requestHttpClient = httpClient,
                requestMimeType = mimeType,
                useWsolaAudio = useWsolaAudio,
                audioRenderer = selectedAudioRenderer,
                modifier = Modifier.fillMaxSize(),
                contentScale = if (forceContentFit) ContentScale.Fit else when (displayMode) {
                    "Isi layar" -> ContentScale.Crop
                    "Stretch" -> ContentScale.FillBounds
                    else -> ContentScale.Fit
                }
            )
            if (artwork != null) {
                Box(Modifier.fillMaxSize()) { artwork() }
            }
        }

        PlayerStatusVisuals(
            isLoading = playerState == PlayerState.Loading,
            isBuffering = playerState == PlayerState.Buffering,
            errorMessage = if (playerState == PlayerState.Error) errorMessage else null,
            showShimmer = true,
            onRetry = onRetry
        )

        if (playerState == PlayerState.Ready || playerState == PlayerState.Buffering || playerState == PlayerState.Loading || playerState == PlayerState.Error) {
            VideoControlsOverlay(
                isPlaying = isPlaying,
                isBuffering = playerState == PlayerState.Buffering || playerState == PlayerState.Loading,
                isMuted = isMuted,
                positionMs = positionMs,
                durationMs = durationMs,
                bufferedPositionMs = bufferedPositionMs,
                skipSegments = aniSkipSegments,
                isFullscreen = false,
                onPlayPause = onPlayPause,
                onToggleMute = onToggleMute,
                onSetVolumeGain = { gain ->
                    FullscreenVideoBridge.volumeGain.floatValue = gain
                    if (!isMuted) exoPlayer.volume = gain
                },
                onSeek = onSeek,
                onSeekBy = { delta ->
                    val target = (exoPlayer.currentPosition + delta).coerceIn(0L, durationMs.coerceAtLeast(0L))
                    exoPlayer.seekTo(target)
                    positionMs = target
                },
                onSeekFinished = onSeekFinished,
                onSetPlaybackSpeed = { exoPlayer.setPlaybackParameters(PlaybackParameters(it, 1f)) },
                playbackSpeedOverride = playbackSpeedOverride,
                audioRenderer = if (useWsolaAudio) selectedAudioRenderer else null,
                onSelectAudioRenderer = { renderer ->
                    pendingRendererResumeMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                    playerState = PlayerState.Loading
                    EpisodeAudioRendererPreferences.set(context, renderer)
                    selectedAudioRenderer = renderer
                },
                sourceOptions = sourceOptions,
                onSelectSource = onSelectSource,
                onAutoNextChange = onAutoNextChange,
                onCinematicLightingChange = { intensity -> FullscreenVideoBridge.cinematicIntensity.floatValue = intensity },
                displayMode = displayMode,
                onDisplayModeChange = { mode ->
                    displayMode = mode
                    PlayerPreferences.setDisplayMode(context, mode)
                },
                onToggleFullscreen = onEnterFullscreen,
                onBack = null,
                openInYouTubeVideoId = youtubeVideoId,
                youtubeQuality = preferredVideoHeight.takeIf { !youtubeVideoId.isNullOrBlank() },
                onYouTubeQualityChange = onPreferredVideoHeightChange,
                streamQuality = preferredVideoHeight.takeIf { youtubeVideoId.isNullOrBlank() },
                onStreamQualityChange = onPreferredVideoHeightChange,
                controlsTransitionKey = inlineMediaTransitionKey,
                subtitleTracks = subtitleTracks,
                onSelectSubtitle = { language ->
                    val languageCode = language?.let(::normalizeSubtitleLanguage)
                    FullscreenVideoBridge.selectedSubtitleLanguage.value = languageCode
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, languageCode == null)
                        .apply { if (languageCode != null) setPreferredTextLanguage(languageCode) }
                        .build()
                }
            )
        }
    }


}

/**
 * Activity-composition sibling for episode sheets. Keeping this Dialog outside the
 * ModalBottomSheet's platform window prevents a rotation from disposing the fullscreen player
 * together with the sheet. The sheet can remain visually/modal underneath without owning this
 * window or its decoder surface.
 */
@OptIn(UnstableApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun FullscreenVideoHost() {
    val player = FullscreenVideoBridge.player
    if (!FullscreenVideoBridge.isFullscreen || player == null) return

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
            dismissOnBackPress = false
        )
    ) {
        BackHandler(enabled = true) {
            FullscreenVideoBridge.requestCloseFullscreen?.invoke()
        }
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        val dialogConfiguration = LocalConfiguration.current
        val dialogIsLandscape = dialogConfiguration.orientation == Configuration.ORIENTATION_LANDSCAPE
        DisposableEffect(dialogWindow, dialogIsLandscape) {
            val window = dialogWindow
            if (window != null && dialogIsLandscape) {
                val controller = WindowInsetsControllerCompat(window, window.decorView)
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else if (window != null) {
                WindowInsetsControllerCompat(window, window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
            onDispose {
                if (window != null) {
                    WindowInsetsControllerCompat(window, window.decorView)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
        LaunchedEffect(dialogWindow, dialogIsLandscape) {
            val window = dialogWindow ?: return@LaunchedEffect
            if (dialogIsLandscape) {
                repeat(4) {
                    WindowInsetsControllerCompat(window, window.decorView)
                        .hide(WindowInsetsCompat.Type.systemBars())
                    delay(250L)
                }
            }
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            FullscreenVideoContent(
                player = player,
                aspectRatio = FullscreenVideoBridge.aspectRatio.floatValue,
                onClose = { FullscreenVideoBridge.requestCloseFullscreen?.invoke() }
            )
        }
    }
}

/** Maps an ExoPlayer playback-state int to a [PlayerState], preserving the buffering/loading nuance. */
internal fun mapPlaybackState(playbackState: Int, current: PlayerState): PlayerState = when (playbackState) {
    Player.STATE_READY -> PlayerState.Ready
    Player.STATE_BUFFERING ->
        if (current == PlayerState.Ready || current == PlayerState.Buffering) PlayerState.Buffering
        else PlayerState.Loading
    Player.STATE_ENDED -> PlayerState.Ready
    Player.STATE_IDLE -> current
    else -> current
}

/** Friendly, user-facing copy for a playback failure. */
internal fun playbackErrorMessage(context: Context, error: PlaybackException): String {
    val status = error.httpStatusCode()
    val messageRes = when {
        status == HTTP_TOO_MANY_REQUESTS -> R.string.player_error_rate_limited
        status != null && status >= 500 -> R.string.player_error_server
        status == HTTP_NOT_FOUND || status == HTTP_GONE -> R.string.player_error_missing

        else -> when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                R.string.player_error_network

            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> R.string.player_error_missing

            // The host answered with something that is not video, which in practice is an
            // error page from a struggling CDN rather than a dead file.
            PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> R.string.player_error_server

            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED -> R.string.player_error_format

            else -> R.string.player_error_generic
        }
    }
    return context.getString(messageRes)
}

/**
 * The HTTP status behind a playback failure, when there was one.
 *
 * Media3 reports a 503 and a 404 under codes that read alike, so the status is what separates
 * "the host is down, wait" from "this file is gone, do not bother waiting". It sits on the
 * cause chain rather than the exception itself.
 */
private fun PlaybackException.httpStatusCode(): Int? {
    var cause: Throwable? = this
    while (cause != null) {
        if (cause is InvalidResponseCodeException) return cause.responseCode
        cause = cause.cause
    }
    return null
}

private const val HTTP_TOO_MANY_REQUESTS = 429
private const val HTTP_NOT_FOUND = 404
private const val HTTP_GONE = 410

/**
 * Tracks the one TextureView currently allowed to own an ExoPlayer output.
 *
 * During the inline/fullscreen handoff, Compose can dispose the old view after the new view has
 * already attached. A blind clear from that stale view would then clear the new output too,
 * leaving audio running over a black picture. Detach is therefore conditional on the view still
 * being the registered owner.
 */
@OptIn(UnstableApi::class)
private object PlayerSurfaceRegistry {
    private data class AttachedSurface(
        val view: TextureView,
        val surfaceTexture: android.graphics.SurfaceTexture?
    )
    private val attachedViews = java.util.WeakHashMap<ExoPlayer, AttachedSurface>()

    @Synchronized
    fun attach(player: ExoPlayer, view: TextureView, force: Boolean = false) {
        if (!view.isAttachedToWindow || !view.isAvailable) return
        val currentSurface = view.surfaceTexture
        val attached = attachedViews[player]
        // Normally keep the decoder output untouched. After returning from fullscreen or a
        // display rotation, however, Android can keep the same TextureView/SurfaceTexture object
        // while Media3's output has been detached internally. Force one explicit rebind then.
        if (attached?.view === view && attached.surfaceTexture === currentSurface && !force) return
        if (force && attached?.view === view) {
            player.clearVideoTextureView(view)
            attachedViews.remove(player)
        }
        player.setVideoTextureView(view)
        attachedViews[player] = AttachedSurface(view, currentSurface)
    }

    @Synchronized
    fun detach(player: ExoPlayer, view: TextureView) {
        if (attachedViews[player]?.view !== view) return
        player.clearVideoTextureView(view)
        attachedViews.remove(player)
    }
}

private class CinematicBackdropView(context: Context) : android.view.View(context) {
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
    private var frame: android.graphics.Bitmap? = null
    private var frameWidth = 0
    private var frameHeight = 0
    private var zoom = 1.22f

    fun capture(source: TextureView, blurDp: Float, zoomFactor: Float, resolutionPercent: Float) {
        if (!source.isAvailable || source.width <= 0 || source.height <= 0) return
        val scale = resolutionPercent.coerceIn(0f, 100f) / 100f
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        if (frame == null || frameWidth != width || frameHeight != height) {
            frame?.recycle()
            frame = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
            frameWidth = width
            frameHeight = height
        }
        try {
            val targetFrame = frame ?: return
            source.getBitmap(targetFrame)
            zoom = zoomFactor.coerceIn(1f, 1.8f)
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                val radius = blurDp * resources.displayMetrics.density
                setRenderEffect(if (radius > 0f) android.graphics.RenderEffect.createBlurEffect(radius, radius, android.graphics.Shader.TileMode.CLAMP) else null)
            }
            invalidate()
        } catch (_: Throwable) {
            // Surface recreation during rotation is transient; the next capture refreshes it.
        }
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val bitmap = frame ?: return
        val scale = maxOf(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height) * zoom
        val drawWidth = bitmap.width * scale
        val drawHeight = bitmap.height * scale
        val left = (width - drawWidth) / 2f
        val top = (height - drawHeight) / 2f
        canvas.drawBitmap(bitmap, null, android.graphics.RectF(left, top, left + drawWidth, top + drawHeight), paint)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        frame?.recycle()
        frame = null
        frameWidth = 0
        frameHeight = 0
    }
}


/**
 * The native video surface. [active] hands the shared [exoPlayer] to exactly one surface at a time
 * (inline vs. fullscreen activity), so the two never fight over it. [ContentScale.Fit] letterboxes
 * the real video inside whatever frame it's given. A TextureView rather than a SurfaceView, so the
 * video respects Compose clipping and z-order in animated and bottom-sheet containers.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun PlayerSurface(
    exoPlayer: ExoPlayer,
    active: Boolean,
    sourceUrl: String? = exoPlayer.currentMediaItem?.localConfiguration?.uri?.toString(),
    requestHeaders: Map<String, String> = emptyMap(),
    requestHttpClient: OkHttpClient? = null,
    requestMimeType: String? = null,
    useWsolaAudio: Boolean = false,
    audioRenderer: EpisodeAudioRenderer = EpisodeAudioRenderer.MEDIA3_SONIC,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    stretchScaleX: Float = 1f
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var textureView by remember(exoPlayer) { mutableStateOf<TextureView?>(null) }
    var subtitleView by remember(exoPlayer) { mutableStateOf<SubtitleView?>(null) }
    var videoSize by remember(exoPlayer) { mutableStateOf(exoPlayer.videoSize) }
    val cinematicEnabled = PlayerPreferences.cinematicEnabled(context)
    val latestContentScale by rememberUpdatedState(contentScale)
    val latestStretchScaleX by rememberUpdatedState(stretchScaleX)
    val latestActive by rememberUpdatedState(active)
    fun updateTextureTransform(view: TextureView) {
        val width = view.width.toFloat()
        val height = view.height.toFloat()
        val sourceWidth = videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio
        val sourceHeight = videoSize.height.toFloat()
        if (width <= 0f || height <= 0f || sourceWidth <= 0f || sourceHeight <= 0f) return
        val sourceAspect = videoSize.displayAspectRatio()
        val targetAspect = width / height
        var scaleX = 1f
        var scaleY = 1f
        when (latestContentScale) {
            ContentScale.Fit -> if (sourceAspect > targetAspect) scaleY = targetAspect / sourceAspect else scaleX = sourceAspect / targetAspect
            ContentScale.Crop -> if (sourceAspect > targetAspect) scaleX = sourceAspect / targetAspect else scaleY = targetAspect / sourceAspect
            else -> Unit
        }
        val matrix = Matrix().apply {
            setRotate(videoSize.unappliedRotationDegrees.toFloat(), width / 2f, height / 2f)
            postScale(scaleX, scaleY, width / 2f, height / 2f)
        }
        view.setTransform(matrix)
    }
    DisposableEffect(exoPlayer, subtitleView) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(size: VideoSize) { videoSize = size }
            override fun onCues(cueGroup: CueGroup) { subtitleView?.setCues(cueGroup.cues) }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }
    val cinematicIntensity = FullscreenVideoBridge.cinematicIntensity.floatValue
    val blur = FullscreenVideoBridge.cinematicBlur.floatValue
    val brightness = FullscreenVideoBridge.cinematicBrightness.floatValue
    val vignette = FullscreenVideoBridge.cinematicVignette.floatValue
    val zoom = FullscreenVideoBridge.cinematicZoom.floatValue
    val resolutionPercent = FullscreenVideoBridge.cinematicResolutionPercent.floatValue
    var cinematicBackdrop by remember(exoPlayer) { mutableStateOf<CinematicBackdropView?>(null) }
    LaunchedEffect(exoPlayer, active, textureView) {
        val view = textureView ?: return@LaunchedEffect
        if (active) {
            if (exoPlayer.playbackState == Player.STATE_IDLE) exoPlayer.prepare()
            // Wait only for the initial TextureView surface. Rotation and surface recreation are
            // handled by the view's attach/layout callbacks below, not by perpetual polling.
            while (!view.isAvailable) delay(16L)
            PlayerSurfaceRegistry.attach(exoPlayer, view, force = true)
        } else {
            PlayerSurfaceRegistry.detach(exoPlayer, view)
        }
    }
    DisposableEffect(exoPlayer, textureView) {
        onDispose {
            textureView?.let { PlayerSurfaceRegistry.detach(exoPlayer, it) }
        }
    }
    // Do not forcibly clear/rebind the output after STATE_READY or a media transition.
    // This can detach the decoder while the next episode's audio continues, producing
    // the frozen-picture/audio-only state. Reattach only when the owning surface actually changes.
    DisposableEffect(exoPlayer, textureView, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                textureView?.let { view ->
                    view.post {
                        if (latestActive && view.isAttachedToWindow && view.isAvailable) {
                            PlayerSurfaceRegistry.attach(exoPlayer, view, force = true)
                            updateTextureTransform(view)
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val cinematicActive = active && cinematicEnabled && cinematicIntensity > 0f
    // One ExoPlayer/decoder feeds the sharp TextureView. The ambient layer mirrors frames from
    // that same output at reduced resolution; it never creates or synchronizes a second player.
    LaunchedEffect(exoPlayer, textureView, cinematicBackdrop, cinematicActive, blur, zoom, resolutionPercent) {
        val source = textureView
        val backdrop = cinematicBackdrop
        if (!cinematicActive || source == null || backdrop == null) return@LaunchedEffect
        // Capture once per display vsync instead of polling at 12 fps. The mirrored
        // layer therefore updates at the same presentation cadence as the TextureView output.
        while (true) {
            withFrameNanos { }
            if (source.isAttachedToWindow && source.isAvailable) {
                backdrop.capture(source, blur, zoom, resolutionPercent)
            }
        }
    }

    Box(modifier) {
        if (cinematicActive) {
            // Keep all cinematic color overlays inside the duplicated backdrop layer.
            // The foreground TextureView below must remain completely untouched.
            Box(Modifier.fillMaxSize()) {
                AndroidView(
                    factory = { ctx -> CinematicBackdropView(ctx).also { cinematicBackdrop = it } },
                    update = { view -> if (cinematicBackdrop !== view) cinematicBackdrop = view },
                    modifier = Modifier.fillMaxSize()
                )
                if (brightness < 0f) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = -brightness * 0.75f)))
                }
                if (brightness > 0f) {
                    Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = brightness * 0.45f)))
                }
                if (vignette > 0f) {
                    Box(Modifier.fillMaxSize().background(
                        Brush.radialGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = vignette * 0.9f)),
                            radius = 900f
                        )
                    ))
                }
            }
        }
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).also { view ->
                    textureView = view
                    view.addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
                        override fun onViewAttachedToWindow(attachedView: android.view.View) {
                            attachedView.post {
                                val texture = attachedView as TextureView
                                if (latestActive && texture.isAvailable) {
                                    PlayerSurfaceRegistry.attach(exoPlayer, texture, force = true)
                                    updateTextureTransform(texture)
                                }
                            }
                        }
                        override fun onViewDetachedFromWindow(detachedView: android.view.View) = Unit
                    })
                    view.addOnLayoutChangeListener { changed, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
                        val texture = changed as TextureView
                        updateTextureTransform(texture)
                        // Reattach when rotation recreates the underlying SurfaceTexture
                        // without replacing the Compose TextureView instance.
                        val sizeChanged = (right - left) != (oldRight - oldLeft) ||
                            (bottom - top) != (oldBottom - oldTop)
                        if (latestActive && texture.isAvailable && sizeChanged) {
                            PlayerSurfaceRegistry.attach(exoPlayer, texture, force = true)
                        }
                    }
                }
            },
            update = { view ->
                // AndroidView keeps its TextureView instance when the surrounding player changes
                // (server switch or Auto Next). The TextureView must be registered again for the
                // new ExoPlayer; otherwise audio advances while the old final frame stays visible
                // until a rotation happens to recreate the AndroidView.
                if (textureView !== view) textureView = view
                view.scaleX = latestStretchScaleX
                updateTextureTransform(view)
            },
            // Keep the foreground video sharp and at its original scale. Only the
            // duplicated background surface receives cinematic zoom and blur.
            modifier = Modifier.fillMaxSize()
        )
        AndroidView(
            factory = { ctx -> SubtitleView(ctx).also { view ->
                subtitleView = view
                view.setApplyEmbeddedStyles(false)
                view.setApplyEmbeddedFontSizes(false)
            } },
            update = { view ->
                val opacity = FullscreenVideoBridge.subtitleOpacity.floatValue.coerceIn(0.1f, 1f)
                val outlineOpacity = FullscreenVideoBridge.subtitleOutlineOpacity.floatValue.coerceIn(0f, 1f)
                val foreground = android.graphics.Color.argb((opacity * 255).toInt(), 255, 255, 255)
                val edge = android.graphics.Color.argb((outlineOpacity * 255).toInt(), 0, 0, 0)
                val edgeType = if (FullscreenVideoBridge.subtitleOutline.floatValue > 0f) CaptionStyleCompat.EDGE_TYPE_OUTLINE else CaptionStyleCompat.EDGE_TYPE_NONE
                val typeface = Typeface.create("sans-serif", if (FullscreenVideoBridge.subtitleBold.value) Typeface.BOLD else Typeface.NORMAL)
                view.setStyle(CaptionStyleCompat(foreground, android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT, edgeType, edge, typeface))
                view.setFractionalTextSize((FullscreenVideoBridge.subtitleSize.floatValue / 100f).coerceIn(0.025f, 0.09f))
                view.setBottomPaddingFraction(FullscreenVideoBridge.subtitlePosition.floatValue.coerceIn(0.02f, 0.35f))
            },
            modifier = Modifier.fillMaxSize()
        )
        val translationProgress = FullscreenVideoBridge.subtitleTranslationProgress.floatValue
        if (translationProgress >= 0f) {
            Surface(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp),
                shape = RoundedCornerShape(14.dp),
                color = Color.Black.copy(alpha = 0.78f),
                contentColor = Color.White
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(17.dp), strokeWidth = 2.dp)
                    Text("Menerjemahkan subtitle… ${translationProgress.toInt()}%")
                }
            }
        }
    }
}

/**
 * Non-interactive (except retry) status layer: loading skeleton, mid-playback buffering spinner, and
 * error card. Shared by the inline and fullscreen presentations.
 */
@Composable
internal fun PlayerStatusVisuals(
    isLoading: Boolean,
    isBuffering: Boolean,
    errorMessage: String?,
    showShimmer: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Keep the loading timer alive when Media3 transitions from initial Loading to Buffering.
    // The player continues buffering immediately; only the visual indicator is delayed.
    var showLoadingIndicator by remember { mutableStateOf(false) }
    val loadingActive = isLoading || isBuffering
    LaunchedEffect(loadingActive) {
        showLoadingIndicator = false
        if (loadingActive) {
            delay(1_000L)
            showLoadingIndicator = true
        }
    }

    Box(modifier.fillMaxSize()) {
        AnimatedVisibility(visible = isLoading, enter = fadeIn(), exit = fadeOut()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (showShimmer) Modifier.shimmerEffect() else Modifier.background(Color.Black)),
                contentAlignment = Alignment.Center
            ) {
                // Keep the loading background responsive, but only show the spinner after
                // one uninterrupted second of loading or buffering.
                if (showLoadingIndicator) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(36.dp),
                        color = Color.White,
                        strokeWidth = 3.dp
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = isBuffering && !isLoading && errorMessage == null && showLoadingIndicator,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.48f),
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(30.dp),
                            color = Color.White,
                            strokeWidth = 3.dp
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = errorMessage != null, enter = fadeIn(), exit = fadeOut()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                // The player is locked to the clip's aspect ratio, so this column has to fit a
                // box it does not control. It scrolls rather than clipping, which is what used
                // to cut the retry button in half once a message ran to two lines.
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.BrokenImage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Text(
                        text = errorMessage ?: stringResource(R.string.player_error_generic),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(10.dp))

                    FilledTonalButton(
                        onClick = onRetry,
                        shape = RoundedCornerShape(100),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = stringResource(R.string.retry),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LevelGestureHud(
    percent: Int,
    accentColor: Color,
    contentColor: Color,
    icon: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = accentColor,
        contentColor = contentColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            icon()
            Box(
                Modifier.width(104.dp).height(5.dp).clip(CircleShape)
                    .background(contentColor.copy(alpha = 0.24f))
            ) {
                Box(
                    Modifier.fillMaxWidth(percent.coerceIn(0, 100) / 100f)
                        .height(5.dp).clip(CircleShape)
                        .background(contentColor)
                )
            }
        }
    }
}

/**
 * The auto-hiding control surface drawn over the video. Owns its own visibility so the inline and
 * fullscreen instances hide independently. A single tap on empty space toggles the controls; the
 * centre button — not the whole surface — toggles playback, which avoids accidental pauses.
 *
 * @param onBack When non-null, a back affordance is shown (used by fullscreen to close).
 */
@Composable
internal fun VideoControlsOverlay(
    isPlaying: Boolean,
    isBuffering: Boolean,
    isMuted: Boolean,
    positionMs: Long,
    durationMs: Long,
    bufferedPositionMs: Long = 0L,
    skipSegments: List<AniSkipSegment> = emptyList(),
    isFullscreen: Boolean,
    onPlayPause: () -> Unit,
    onToggleMute: () -> Unit,
    onSetVolumeGain: (Float) -> Unit = {},
    onSeek: (Float) -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeekFinished: () -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    audioRenderer: EpisodeAudioRenderer? = null,
    onSelectAudioRenderer: (EpisodeAudioRenderer) -> Unit = {},
    sourceOptions: List<String>,
    onSelectSource: (Int) -> Unit,
    onAutoNextChange: (Boolean) -> Unit = {},
    onCinematicLightingChange: (Float) -> Unit = {},
    onResetStretch: () -> Unit = {},
    displayMode: String = "Fit",
    onDisplayModeChange: (String) -> Unit = {},
    onToggleFullscreen: () -> Unit,
    onBack: (() -> Unit)?,
    openInYouTubeVideoId: String? = null,
    youtubeQuality: Int? = null,
    onYouTubeQualityChange: (Int) -> Unit = {},
    streamQuality: Int? = null,
    onStreamQualityChange: (Int) -> Unit = {},
    controlsTransitionKey: Int? = null,
    playbackSpeedOverride: Float? = null,
    subtitleTracks: List<Map<String, Any?>> = emptyList(),
    onSelectSubtitle: (String?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hostWindow = remember(context) {
        var current = context
        while (current !is android.app.Activity && current is ContextWrapper) current = current.baseContext
        (current as? android.app.Activity)?.window
    }
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val originalWindowBrightness = remember(hostWindow) { hostWindow?.attributes?.screenBrightness ?: -1f }
    var brightnessLevel by remember(hostWindow) {
        mutableFloatStateOf(
            if (originalWindowBrightness >= 0f) originalWindowBrightness
            else (AndroidSettings.System.getInt(context.contentResolver, AndroidSettings.System.SCREEN_BRIGHTNESS, 128) / 255f)
        )
    }
    var volumeLevel by remember(audioManager) {
        mutableFloatStateOf(
            FullscreenVideoBridge.volumePercent.floatValue.takeIf { it >= 0f }
                ?: audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() /
                    audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        )
    }
    var levelHud by remember { mutableStateOf<String?>(null) }
    var levelHudRevision by remember { mutableIntStateOf(0) }
    var controlsVisible by remember { mutableStateOf(true) }
    var suppressPauseReveal by remember { mutableStateOf(false) }
    var lastControlsTransitionKey by remember { mutableStateOf(controlsTransitionKey) }
    // Bumped on every interaction to restart the auto-hide countdown.
    var interactions by remember { mutableIntStateOf(0) }
    var seekFeedback by remember { mutableStateOf<String?>(null) }
    // Keep the label through AnimatedVisibility's exit transition so text and pill fade together.
    var seekFeedbackText by remember { mutableStateOf<String?>(null) }
    var seekFeedbackForward by remember { mutableStateOf(true) }
    var accumulatedSeekMs by remember { mutableLongStateOf(0L) }
    var quickSettingsExpanded by remember { mutableStateOf(false) }
    var playerSettingsExpanded by remember { mutableStateOf(false) }
    var selectedSpeed by remember { mutableFloatStateOf(playbackSpeedOverride ?: PlayerPreferences.playbackSpeed(context)) }
    var temporarySpeedActive by remember { mutableStateOf(false) }
    var autoNextEnabled by remember { mutableStateOf(PlayerPreferences.autoNext(context)) }
    var rememberPlaybackStateEnabled by remember { mutableStateOf(PlayerPreferences.rememberPlaybackState(context)) }
    var autoSkipOpeningEnabled by remember { mutableStateOf(PlayerPreferences.autoSkipOpening(context)) }
    var autoSkipEndingEnabled by remember { mutableStateOf(PlayerPreferences.autoSkipEnding(context)) }
    var skipNotice by remember { mutableStateOf<String?>(null) }
    // Retain the label until AnimatedVisibility finishes fading out the pill.
    var skipNoticeText by remember { mutableStateOf<String?>(null) }
    var lastAutoSkippedSegment by remember { mutableStateOf<String?>(null) }
    var cinematicEnabled by remember { mutableStateOf(PlayerPreferences.cinematicEnabled(context)) }
    var cinematicSettingsExpanded by remember { mutableStateOf(false) }
    var cinematicIntensity by remember { mutableFloatStateOf(PlayerPreferences.cinematicIntensity(context)) }
    var cinematicBlur by remember { mutableFloatStateOf(PlayerPreferences.cinematicBlur(context)) }
    var cinematicBrightness by remember { mutableFloatStateOf(PlayerPreferences.cinematicBrightness(context)) }
    var cinematicVignette by remember { mutableFloatStateOf(PlayerPreferences.cinematicVignette(context)) }
    var cinematicZoom by remember { mutableFloatStateOf(PlayerPreferences.cinematicZoom(context)) }
    var cinematicResolutionPercent by remember { mutableFloatStateOf(PlayerPreferences.cinematicResolutionPercent(context)) }
    LaunchedEffect(Unit) {
        FullscreenVideoBridge.cinematicIntensity.floatValue = if (cinematicEnabled) cinematicIntensity else 0f
        FullscreenVideoBridge.cinematicBlur.floatValue = cinematicBlur
        FullscreenVideoBridge.cinematicBrightness.floatValue = cinematicBrightness
        FullscreenVideoBridge.cinematicVignette.floatValue = cinematicVignette
        FullscreenVideoBridge.cinematicZoom.floatValue = cinematicZoom
        FullscreenVideoBridge.cinematicResolutionPercent.floatValue = cinematicResolutionPercent
    }

    // Restore the window's original brightness when this player surface is disposed.
    DisposableEffect(hostWindow) {
        onDispose {
            hostWindow?.let { window ->
                window.attributes = window.attributes.apply {
                    screenBrightness = originalWindowBrightness
                }
            }
        }
    }
    LaunchedEffect(levelHud, levelHudRevision) {
        if (levelHud != null) {
            delay(1100)
            levelHud = null
        }
    }

    // Push the saved preference to the host player so auto-next behaves consistently after reopening.
    LaunchedEffect(Unit) { onAutoNextChange(autoNextEnabled) }

    // Auto-hide while playing; idle countdown restarts whenever an interaction bumps [interactions].
    LaunchedEffect(controlsVisible, isPlaying, isBuffering, interactions) {
        if (controlsVisible && isPlaying && !isBuffering) {
            delay(CONTROLS_HIDE_DELAY_MS)
            controlsVisible = false
        }
    }
    // A new media item (Auto Next) starts with controls hidden. Suppress the
    // normal pause-reveal behavior during the brief transition between items.
    LaunchedEffect(controlsTransitionKey) {
        if (controlsTransitionKey != null && lastControlsTransitionKey != controlsTransitionKey) {
            controlsVisible = false
            suppressPauseReveal = true
            lastControlsTransitionKey = controlsTransitionKey
        }
    }
    LaunchedEffect(isPlaying, suppressPauseReveal) {
        if (isPlaying && suppressPauseReveal) suppressPauseReveal = false
    }

    // Always reveal controls when playback pauses or stalls.
    LaunchedEffect(isPlaying, isBuffering) {
        if (isBuffering) controlsVisible = false
        else if (!isPlaying && !suppressPauseReveal) controlsVisible = true
    }

    val poke: () -> Unit = { interactions++ }
    LaunchedEffect(seekFeedback) {
        if (seekFeedback != null) {
            delay(850)
            seekFeedback = null
        } else {
            // Wait for AnimatedVisibility's fade-out before clearing the retained label.
            delay(240)
            seekFeedbackText = null
            accumulatedSeekMs = 0L
        }
    }
    val fraction = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val bufferedFraction = if (durationMs > 0) (bufferedPositionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val activeSkipSegment = skipSegments.firstOrNull { positionMs >= it.startMs && positionMs < it.endMs }

    LaunchedEffect(activeSkipSegment?.startMs, activeSkipSegment?.endMs, durationMs, autoSkipOpeningEnabled, autoSkipEndingEnabled) {
        val segment = activeSkipSegment
        if (segment == null) {
            lastAutoSkippedSegment = null
            return@LaunchedEffect
        }
        val segmentKey = "${segment.label}:${segment.startMs}:${segment.endMs}"
        if (lastAutoSkippedSegment == segmentKey) return@LaunchedEffect
        val shouldSkip = when (segment.label) {
            "Opening" -> autoSkipOpeningEnabled
            "Ending" -> autoSkipEndingEnabled
            else -> false
        }
        if (shouldSkip && durationMs > 0L) {
            // Mark before seeking so a quick recomposition cannot trigger a second seek.
            lastAutoSkippedSegment = segmentKey
            onSeek((segment.endMs.toFloat() / durationMs).coerceIn(0f, 1f))
            onSeekFinished()
            skipNoticeText = "${segment.label} dilewati"
            skipNotice = skipNoticeText
            controlsVisible = false
        }
    }
    LaunchedEffect(skipNotice) {
        if (skipNotice != null) {
            delay(1400L)
            skipNotice = null
        } else {
            // Keep the text alive during the pill's fade-out, just like seek feedback.
            delay(260L)
            skipNoticeText = null
        }
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        // Controls are laid out against the surface they sit on, not the device: a tablet's
        // fullscreen video is two to three times the width of a phone's, and phone-sized touch
        // targets look stranded on it.
        val wide = maxWidth >= WIDE_CONTROLS_MIN_WIDTH
        val buttonSize = if (wide) 56.dp else 40.dp
        val buttonIconSize = if (wide) 28.dp else 20.dp
        val playSize = when {
            wide -> 96.dp
            isFullscreen -> 72.dp
            else -> 64.dp
        }
        val playIconSize = when {
            wide -> 48.dp
            isFullscreen -> 36.dp
            else -> 30.dp
        }
        val edgePadding = if (wide) 20.dp else 12.dp
        val timeStyle = if (wide) MaterialTheme.typography.titleSmall
        else MaterialTheme.typography.labelSmall

        // Single tap reveals/hides controls. Double tap: left/right seeks cumulatively,
        // while the centre pauses or resumes instead of seeking.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    // detectTapGestures waits for the double-tap window before firing onTap.
                    // This prevents the first tap from briefly revealing controls when the user
                    // is actually performing a double-tap seek/play-pause gesture.
                    detectTapGestures(
                        onPress = {
                            tryAwaitRelease()
                            if (temporarySpeedActive) {
                                temporarySpeedActive = false
                                onSetPlaybackSpeed(selectedSpeed)
                            }
                        },
                        onLongPress = {
                            temporarySpeedActive = true
                            onSetPlaybackSpeed(2f)
                            controlsVisible = false
                        },
                        onTap = {
                            suppressPauseReveal = false
                            controlsVisible = !controlsVisible
                            poke()
                        },
                        onDoubleTap = { offset ->
                            val xFraction = offset.x / size.width.toFloat().coerceAtLeast(1f)
                            when {
                                xFraction < 0.35f || xFraction > 0.65f -> {
                                    val forward = xFraction > 0.65f
                                    val step = if (forward) 10_000L else -10_000L
                                    accumulatedSeekMs = if (seekFeedback != null && seekFeedbackForward == forward) {
                                        accumulatedSeekMs + step
                                    } else {
                                        step
                                    }
                                    seekFeedbackForward = forward
                                    onSeekBy(step)
                                    val seconds = kotlin.math.abs(accumulatedSeekMs / 1000L)
                                    seekFeedbackText = (if (forward) "+" else "-") + "$seconds detik"
                                    seekFeedback = seekFeedbackText
                                }
                                else -> {
                                    accumulatedSeekMs = 0L
                                    seekFeedback = null
                                    suppressPauseReveal = true
                                    onPlayPause()
                                }
                            }
                            controlsVisible = false
                        }
                    )
                }
                .pointerInput(hostWindow, audioManager) {
                    var brightnessGesture = false
                    var gestureEnabled = false
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            val horizontalDeadZone = 36.dp.toPx()
                            val verticalDeadZone = 36.dp.toPx()
                            gestureEnabled = offset.x >= horizontalDeadZone &&
                                offset.x <= size.width - horizontalDeadZone &&
                                offset.y >= verticalDeadZone &&
                                offset.y <= size.height - verticalDeadZone
                            if (!gestureEnabled) {
                                levelHud = null
                                return@detectVerticalDragGestures
                            }
                            brightnessGesture = offset.x < size.width / 2f
                            if (!brightnessGesture) {
                                val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                volumeLevel = FullscreenVideoBridge.volumePercent.floatValue.takeIf { it >= 0f }
                                    ?: audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume
                            }
                            levelHud = if (brightnessGesture) "brightness" else "volume"
                            controlsVisible = false
                        },
                        onVerticalDrag = { change, dragAmount ->
                            if (!gestureEnabled) return@detectVerticalDragGestures
                            change.consume()
                            val delta = -dragAmount / size.height.coerceAtLeast(1).toFloat() * 1.6f
                            if (brightnessGesture) {
                                brightnessLevel = (brightnessLevel + delta).coerceIn(0.01f, 1f)
                                hostWindow?.let { window ->
                                    window.attributes = window.attributes.apply {
                                        screenBrightness = brightnessLevel
                                    }
                                }
                            } else {
                                val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                // Keep the gesture's full 0–100% range. Select the next
                                // higher system step, then attenuate it slightly in ExoPlayer.
                                // This fills the gaps without requiring gain above 1.0.
                                volumeLevel = (volumeLevel + delta).coerceIn(0f, 1f)
                                FullscreenVideoBridge.volumePercent.floatValue = volumeLevel
                                val upperStep = kotlin.math.ceil(volumeLevel * maxVolume)
                                    .toInt().coerceIn(0, maxVolume)
                                val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                if (upperStep != current) {
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, upperStep, 0)
                                }
                                val upperLevel = upperStep.toFloat() / maxVolume
                                val gain = if (upperStep == 0) 0f
                                    else (volumeLevel / upperLevel).coerceIn(0f, 1f)
                                onSetVolumeGain(gain)
                            }
                            levelHudRevision++
                        },
                        onDragEnd = { gestureEnabled = false },
                        onDragCancel = { gestureEnabled = false }
                    )
                }
        )

        AnimatedVisibility(
            visible = levelHud == "brightness",
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = edgePadding)
        ) {
            LevelGestureHud(
                percent = (brightnessLevel * 100).roundToInt(),
                accentColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Filled.Brightness6, contentDescription = null) }
            )
        }
        AnimatedVisibility(
            visible = levelHud == "volume",
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = edgePadding)
        ) {
            LevelGestureHud(
                percent = (volumeLevel * 100).roundToInt(),
                accentColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null) }
            )
        }

        AnimatedVisibility(
            visible = seekFeedback != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(if (seekFeedbackForward) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(horizontal = edgePadding)
        ) {
            Surface(shape = RoundedCornerShape(24.dp), color = Color.Black.copy(alpha = 0.72f), contentColor = Color.White) {
                Text(
                    text = seekFeedbackText.orEmpty(),
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        AnimatedVisibility(
            visible = skipNotice != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = edgePadding)
        ) {
            Surface(
                shape = RoundedCornerShape(50.dp),
                color = Color.Black.copy(alpha = 0.76f),
                contentColor = Color.White
            ) {
                Text(
                    text = skipNoticeText.orEmpty(),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // The visible controls layer sits above the video tap surface. Let taps
                    // on its empty areas dismiss the controls; child buttons keep their clicks.
            ) {
                // Back (fullscreen only).
                if (onBack != null) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.5f),
                        contentColor = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(edgePadding)
                            .size(buttonSize)
                    ) {
                        IconButton(onClick = { poke(); onBack() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.back),
                                modifier = Modifier.size(buttonIconSize)
                            )
                        }
                    }
                }

                // Quick Settings (top-end), replacing the old mute shortcut.
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.5f),
                    contentColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(edgePadding)
                        .size(buttonSize)
                ) {
                    IconButton(onClick = { poke(); quickSettingsExpanded = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Pengaturan pemutar", modifier = Modifier.size(buttonIconSize))
                    }
                }
                if (playerSettingsExpanded) {
                    if (!openInYouTubeVideoId.isNullOrBlank()) {
                        AlertDialog(
                            onDismissRequest = { playerSettingsExpanded = false },
                            title = { Text("Pengaturan pemutar") },
                            text = {
                                Column(
                                    modifier = Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Pencahayaan sinematik")
                                        androidx.compose.material3.Switch(
                                            checked = cinematicEnabled,
                                            onCheckedChange = { enabled ->
                                                cinematicEnabled = enabled
                                                PlayerPreferences.setCinematicEnabled(context, enabled)
                                                onCinematicLightingChange(if (enabled) cinematicIntensity else 0f)
                                            }
                                        )
                                    }
                                    TextButton(onClick = {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com/watch?v=$openInYouTubeVideoId"))
                                        )
                                        playerSettingsExpanded = false
                                        poke()
                                    }) { Text("Buka di YouTube") }
                                }
                            },
                            confirmButton = {
                                TextButton(onClick = { playerSettingsExpanded = false }) { Text("Selesai") }
                            }
                        )
                    } else {
                    if (playerSettingsExpanded) {
                        AlertDialog(
                            onDismissRequest = { playerSettingsExpanded = false },
                            title = { Text("Pengaturan pemutar") },
                            text = {
                                Column(
                                    modifier = Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (openInYouTubeVideoId.isNullOrBlank()) {
                                        Text("Resolusi maksimum")
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            listOf(0, 1080, 720, 480, 360).forEach { height ->
                                                TextButton(onClick = { onStreamQualityChange(height); poke() }) {
                                                    val label = if (height == 0) "Auto" else "${height}p"
                                                    Text(if ((streamQuality ?: 0) == height) "✓ $label" else label)
                                                }
                                            }
                                        }
                                    }
                                    Text("Mode tampilan")
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("Fit", "Isi layar", "Stretch").forEach { mode ->
                                            TextButton(onClick = { onDisplayModeChange(mode); poke() }) {
                                                Text(if (displayMode == mode) "✓ $mode" else mode)
                                            }
                                        }
                                    }
                                    Text("Kecepatan pemutaran · ${selectedSpeed}x")
                                    Slider(
                                        value = selectedSpeed,
                                        onValueChange = { selectedSpeed = it; if (playbackSpeedOverride == null) PlayerPreferences.setPlaybackSpeed(context, it); onSetPlaybackSpeed(it) },
                                        valueRange = 0.5f..4f,
                                        steps = 13
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Ingat server, waktu, dan resolusi")
                                        androidx.compose.material3.Switch(
                                            checked = rememberPlaybackStateEnabled,
                                            onCheckedChange = { enabled ->
                                                rememberPlaybackStateEnabled = enabled
                                                PlayerPreferences.setRememberPlaybackState(context, enabled)
                                                poke()
                                            }
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Putar episode berikutnya otomatis")
                                        androidx.compose.material3.Switch(
                                            checked = autoNextEnabled,
                                            onCheckedChange = { autoNextEnabled = it; PlayerPreferences.setAutoNext(context, it); onAutoNextChange(it); poke() }
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Lewati Opening otomatis")
                                        androidx.compose.material3.Switch(
                                            checked = autoSkipOpeningEnabled,
                                            onCheckedChange = {
                                                autoSkipOpeningEnabled = it
                                                PlayerPreferences.setAutoSkipOpening(context, it)
                                            }
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Lewati Ending otomatis")
                                        androidx.compose.material3.Switch(
                                            checked = autoSkipEndingEnabled,
                                            onCheckedChange = {
                                                autoSkipEndingEnabled = it
                                                PlayerPreferences.setAutoSkipEnding(context, it)
                                            }
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(if (isMuted) "Suara mati" else "Suara aktif")
                                        androidx.compose.material3.Switch(
                                            checked = !isMuted,
                                            onCheckedChange = { onToggleMute(); poke() }
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Pencahayaan sinematik")
                                        androidx.compose.material3.Switch(
                                            checked = cinematicEnabled,
                                            onCheckedChange = { enabled ->
                                                cinematicEnabled = enabled
                                                PlayerPreferences.setCinematicEnabled(context, enabled)
                                                onCinematicLightingChange(if (enabled) cinematicIntensity else 0f)
                                            }
                                        )
                                    }
                                    if (subtitleTracks.isNotEmpty()) {
                                        Text("Subtitle")
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            TextButton(onClick = { onSelectSubtitle(null); poke() }) { Text(if (FullscreenVideoBridge.selectedSubtitleLanguage.value == null) "✓ Mati" else "Mati") }
                                            if (FullscreenVideoBridge.translatedSubtitleAvailable.value) {
                                                TextButton(onClick = { onSelectSubtitle("id"); poke() }) {
                                                    Text(if (FullscreenVideoBridge.selectedSubtitleLanguage.value == "id") "✓ Indonesia (otomatis)" else "Indonesia (otomatis)")
                                                }
                                            }
                                            subtitleTracks.mapNotNull { sub ->
                                                val label = (sub["label"] ?: sub["lang"] ?: sub["language"])?.toString()?.takeIf(String::isNotBlank)
                                                val lang = normalizeSubtitleLanguage((sub["lang"] ?: sub["language"] ?: sub["label"])?.toString())
                                                if (label == null || lang == "und") null else lang to label
                                            }.distinctBy { it.first }.forEach { (lang, label) ->
                                                TextButton(onClick = { onSelectSubtitle(lang); poke() }) { Text(if (FullscreenVideoBridge.selectedSubtitleLanguage.value == lang) "✓ $label" else label) }
                                            }
                                        }
                                        Text("Ukuran teks · ${FullscreenVideoBridge.subtitleSize.floatValue.toInt()}%")
                                        Slider(value = FullscreenVideoBridge.subtitleSize.floatValue, onValueChange = { FullscreenVideoBridge.subtitleSize.floatValue = it; PlayerPreferences.setSubtitleSize(context, it) }, valueRange = 3f..9f)
                                        Text("Posisi vertikal · ${FullscreenVideoBridge.subtitlePosition.floatValue.toInt()}%")
                                        Slider(value = FullscreenVideoBridge.subtitlePosition.floatValue * 100f, onValueChange = { val value = it / 100f; FullscreenVideoBridge.subtitlePosition.floatValue = value; PlayerPreferences.setSubtitlePosition(context, value) }, valueRange = 2f..35f)
                                        Text("Ketebalan outline")
                                        Slider(value = FullscreenVideoBridge.subtitleOutline.floatValue, onValueChange = { FullscreenVideoBridge.subtitleOutline.floatValue = it; PlayerPreferences.setSubtitleOutline(context, it) }, valueRange = 0f..4f)
                                        Text("Transparansi teks")
                                        Slider(value = FullscreenVideoBridge.subtitleOpacity.floatValue, onValueChange = { FullscreenVideoBridge.subtitleOpacity.floatValue = it; PlayerPreferences.setSubtitleOpacity(context, it) }, valueRange = 0.1f..1f)
                                        Text("Transparansi outline")
                                        Slider(value = FullscreenVideoBridge.subtitleOutlineOpacity.floatValue, onValueChange = { FullscreenVideoBridge.subtitleOutlineOpacity.floatValue = it; PlayerPreferences.setSubtitleOutlineOpacity(context, it) }, valueRange = 0f..1f)
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                            Text("Teks tebal")
                                            androidx.compose.material3.Switch(checked = FullscreenVideoBridge.subtitleBold.value, onCheckedChange = { FullscreenVideoBridge.subtitleBold.value = it; PlayerPreferences.setSubtitleBold(context, it) })
                                        }
                                    }
                                    TextButton(onClick = { onResetStretch(); poke() }) { Text("Reset Stretch") }
                                    Text(
                                        "Cubit layar dengan dua jari untuk mengatur lebar video. Garis rasio dan snap akan muncul selama pengaturan.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (!openInYouTubeVideoId.isNullOrBlank()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Buka video di aplikasi YouTube")
                                            TextButton(onClick = {
                                                val intent = Intent(
                                                    Intent.ACTION_VIEW,
                                                    android.net.Uri.parse("https://www.youtube.com/watch?v=$openInYouTubeVideoId")
                                                )
                                                context.startActivity(intent)
                                                playerSettingsExpanded = false
                                                poke()
                                            }) {
                                                Text("Buka di YouTube")
                                            }
                                        }
                                    }
                                }
                            },
                            confirmButton = {
                                TextButton(onClick = { playerSettingsExpanded = false }) { Text("Selesai") }
                            }
                        )
                    }
                    }
                }

                if (cinematicSettingsExpanded) {
                    AlertDialog(
                        onDismissRequest = { cinematicSettingsExpanded = false },
                        title = { Text("Pencahayaan sinematik") },
                        text = {
                            val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
                            DisposableEffect(dialogWindow) {
                                val previousDimAmount = dialogWindow?.attributes?.dimAmount ?: 0f
                                dialogWindow?.setDimAmount(0f)
                                onDispose { dialogWindow?.setDimAmount(previousDimAmount) }
                            }
                            Column(
                                modifier = Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text("Aktifkan pencahayaan")
                                    androidx.compose.material3.Switch(checked = cinematicEnabled, onCheckedChange = { enabled -> cinematicEnabled = enabled; PlayerPreferences.setCinematicEnabled(context, enabled); onCinematicLightingChange(if (enabled) cinematicIntensity else 0f) })
                                }
                                Text("Resolusi background")
                                Slider(value = cinematicResolutionPercent, onValueChange = { cinematicResolutionPercent = it; FullscreenVideoBridge.cinematicResolutionPercent.floatValue = it }, onValueChangeFinished = { PlayerPreferences.setCinematicResolutionPercent(context, cinematicResolutionPercent) }, valueRange = 0f..100f, enabled = cinematicEnabled)
                                Text("Blur")
                                Slider(value = cinematicBlur, onValueChange = { cinematicBlur = it; FullscreenVideoBridge.cinematicBlur.floatValue = it }, onValueChangeFinished = { PlayerPreferences.setCinematicBlur(context, cinematicBlur) }, valueRange = 0f..60f, enabled = cinematicEnabled)
                                Text("Kecerahan")
                                Slider(value = cinematicBrightness, onValueChange = { cinematicBrightness = it; FullscreenVideoBridge.cinematicBrightness.floatValue = it }, onValueChangeFinished = { PlayerPreferences.setCinematicBrightness(context, cinematicBrightness) }, valueRange = -1f..1f, enabled = cinematicEnabled)
                                Text("Vignette")
                                Slider(value = cinematicVignette, onValueChange = { cinematicVignette = it; FullscreenVideoBridge.cinematicVignette.floatValue = it }, onValueChangeFinished = { PlayerPreferences.setCinematicVignette(context, cinematicVignette) }, valueRange = 0f..1f, enabled = cinematicEnabled)
                                Text("Zoom")
                                Slider(value = cinematicZoom, onValueChange = { cinematicZoom = it; FullscreenVideoBridge.cinematicZoom.floatValue = it }, onValueChangeFinished = { PlayerPreferences.setCinematicZoom(context, cinematicZoom) }, valueRange = 1f..1.8f, enabled = cinematicEnabled)
                                Text("Video utama tetap tajam; efek hanya diterapkan ke background.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        },
                        confirmButton = { TextButton(onClick = { cinematicSettingsExpanded = false }) { Text("Selesai") } }
                    )
                }

                DropdownMenu(expanded = quickSettingsExpanded, onDismissRequest = { quickSettingsExpanded = false }) {
                    if (youtubeQuality != null && !openInYouTubeVideoId.isNullOrBlank()) {
                        listOf(1080, 720, 480, 360).forEach { height ->
                            DropdownMenuItem(
                                text = { Text("${if (youtubeQuality == height) "✓ " else ""}${height}p") },
                                onClick = {
                                    onYouTubeQualityChange(height)
                                    quickSettingsExpanded = false
                                    poke()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Pencahayaan sinematik") },
                            onClick = {
                                quickSettingsExpanded = false
                                cinematicSettingsExpanded = true
                                poke()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Buka di YouTube") },
                            onClick = {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com/watch?v=$openInYouTubeVideoId"))
                                )
                                quickSettingsExpanded = false
                                poke()
                            }
                        )
                    } else {
                        listOf(0.5f, 1f, 2f, 3f, 4f).forEach { speed ->
                            DropdownMenuItem(
                                text = { Text("${if (selectedSpeed == speed) "✓ " else ""}${speed}x") },
                                onClick = {
                                    selectedSpeed = speed
                                    if (playbackSpeedOverride == null) PlayerPreferences.setPlaybackSpeed(context, speed)
                                    onSetPlaybackSpeed(speed)
                                    quickSettingsExpanded = false
                                    poke()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("${if (autoNextEnabled) "✓ " else ""}Putar episode berikutnya otomatis") },
                            onClick = {
                                autoNextEnabled = !autoNextEnabled
                                PlayerPreferences.setAutoNext(context, autoNextEnabled)
                                onAutoNextChange(autoNextEnabled)
                                quickSettingsExpanded = false
                                poke()
                            }
                        )
                        val autoSkipBothEnabled = autoSkipOpeningEnabled && autoSkipEndingEnabled
                        DropdownMenuItem(
                            text = { Text("${if (autoSkipBothEnabled) "✓ " else ""}Lewati opening & ending otomatis") },
                            onClick = {
                                val enabled = !autoSkipBothEnabled
                                autoSkipOpeningEnabled = enabled
                                autoSkipEndingEnabled = enabled
                                PlayerPreferences.setAutoSkipOpening(context, enabled)
                                PlayerPreferences.setAutoSkipEnding(context, enabled)
                                quickSettingsExpanded = false
                                poke()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Pencahayaan sinematik") },
                            onClick = {
                                quickSettingsExpanded = false
                                cinematicSettingsExpanded = true
                                poke()
                            }
                        )
                    }
                }

                // Centre play / pause (hidden while buffering — the spinner shows instead).
                if (!isBuffering) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.6f),
                        contentColor = Color.White,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(playSize)
                    ) {
                        IconButton(onClick = { poke(); onPlayPause() }, modifier = Modifier.fillMaxSize()) {
                            Crossfade(targetState = isPlaying, label = "playpause_crossfade") { playing ->
                                Icon(
                                    imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (playing) stringResource(R.string.cd_pause) else stringResource(R.string.cd_play),
                                    modifier = Modifier.size(playIconSize)
                                )
                            }
                        }
                    }
                }

                // Bottom bar: elapsed · scrubber · duration · fullscreen toggle.
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                                                .padding(start = edgePadding, end = edgePadding / 3, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatTime(positionMs),
                        style = timeStyle,
                        color = Color.White
                    )

                    val seekState = remember { SliderState(fraction) }
                    seekState.value = fraction
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = if (wide) 12.dp else 8.dp)
                            .height(if (wide) 40.dp else 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        // One integrated, pill-shaped track: buffered and played portions share
                        // the exact same thickness and rounded geometry instead of stacking a thin line.
                        val seekTrackColor = MaterialTheme.colorScheme.primary
                        androidx.compose.foundation.Canvas(
                            modifier = Modifier.fillMaxWidth().height(40.dp)
                        ) {
                            val trackHeight = 8.dp.toPx()
                            val top = (size.height - trackHeight) / 2f
                            val radius = androidx.compose.ui.geometry.CornerRadius(trackHeight / 2f)
                            val playedX = size.width * fraction
                            val bufferedX = size.width * bufferedFraction
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.30f),
                                topLeft = androidx.compose.ui.geometry.Offset(0f, top),
                                size = androidx.compose.ui.geometry.Size(size.width, trackHeight),
                                cornerRadius = radius
                            )
                            if (bufferedX > 0f) {
                                drawRoundRect(
                                    color = seekTrackColor.copy(alpha = 0.42f),
                                    topLeft = androidx.compose.ui.geometry.Offset(0f, top),
                                    size = androidx.compose.ui.geometry.Size(bufferedX.coerceAtMost(size.width), trackHeight),
                                    cornerRadius = radius
                                )
                            }
                            if (playedX > 0f) {
                                drawRoundRect(
                                    color = seekTrackColor,
                                    topLeft = androidx.compose.ui.geometry.Offset(0f, top),
                                    size = androidx.compose.ui.geometry.Size(playedX.coerceAtMost(size.width), trackHeight),
                                    cornerRadius = radius
                                )
                            }
                            // AniSkip OP/ED markers stay visible but use the exact same track thickness.
                            skipSegments.forEach { segment ->
                                val start = (segment.startMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f) * size.width
                                val end = (segment.endMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f) * size.width
                                if (end > start) {
                                    drawRoundRect(
                                        color = Color(0xFFFFD54F),
                                        topLeft = androidx.compose.ui.geometry.Offset(start, top),
                                        size = androidx.compose.ui.geometry.Size(end - start, trackHeight),
                                        cornerRadius = radius
                                    )
                                }
                            }
                            // Use a clean circular playhead instead of Material's default
                            // expressive slider thumb, which can render as a short vertical bar.
                            drawCircle(
                                color = Color.White,
                                radius = 7.dp.toPx(),
                                center = androidx.compose.ui.geometry.Offset(
                                    playedX.coerceIn(7.dp.toPx(), (size.width - 7.dp.toPx()).coerceAtLeast(7.dp.toPx())),
                                    size.height / 2f
                                )
                            )
                        }
                        Slider(
                            state = seekState,
                            onValueChange = { poke(); onSeek(it) },
                            onValueChangeFinished = onSeekFinished,
                            modifier = Modifier.fillMaxSize(),
                            colors = SliderDefaults.colors(
                                thumbColor = Color.Transparent,
                                activeTrackColor = Color.Transparent,
                                inactiveTrackColor = Color.Transparent,
                                activeTickColor = Color.Transparent,
                                inactiveTickColor = Color.Transparent
                            )
                        )
                    }

                    Text(
                        text = formatTime(durationMs),
                        style = timeStyle,
                        color = Color.White
                    )

                    Spacer(Modifier.width(4.dp))

                    if (openInYouTubeVideoId.isNullOrBlank()) {
                        IconButton(onClick = { poke(); onToggleFullscreen() }) {
                            Icon(
                                imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                contentDescription = if (isFullscreen) stringResource(R.string.cd_exit_fullscreen) else stringResource(R.string.cd_fullscreen),
                                tint = Color.White,
                                modifier = Modifier.size(if (wide) 28.dp else 22.dp)
                            )
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = temporarySpeedActive,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 18.dp)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.78f),
                contentColor = Color.White,
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = "2x",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                )
            }
        }
        // Keep the skip action available even while the normal controls are hidden.
        AnimatedVisibility(
            visible = activeSkipSegment != null && durationMs > 0L,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = edgePadding, bottom = if (controlsVisible) 58.dp else 18.dp)
        ) {
            val segment = activeSkipSegment
            if (segment != null) {
                Surface(
                    onClick = {
                        onSeek((segment.endMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f))
                        onSeekFinished()
                        skipNoticeText = "${segment.label} dilewati"
            skipNotice = skipNoticeText
                        controlsVisible = false
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ) {
                    Text(
                        text = if (segment.label == "Opening") "Lewati Opening" else "Lewati Ending",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

/** Formats a millisecond position as m:ss, or h:mm:ss for durations of an hour or more. */
internal fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1_000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}
