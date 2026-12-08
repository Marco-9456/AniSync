package com.anisync.android.presentation.components

import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import okhttp3.OkHttpClient
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.anisync.android.ui.theme.AppTheme
import kotlinx.coroutines.delay

/**
 * Shared player state used by the inline player and its in-place fullscreen overlay.
 */
@OptIn(UnstableApi::class)
/**
 * Device-wide player preferences. Shared by inline and fullscreen playback, and retained across
 * episodes and app launches.
 */
internal object PlayerPreferences {
    private const val PREFS = "anisync_player_settings"
    private const val SPEED = "playback_speed"
    private const val MUTED = "muted"
    private const val DISPLAY_MODE = "display_mode"
    private const val AUTO_NEXT = "auto_next"
    private const val AUTO_SKIP_OPENING = "auto_skip_opening"
    private const val AUTO_SKIP_ENDING = "auto_skip_ending"
    private const val CINEMATIC_ENABLED = "cinematic_enabled"
    private const val CINEMATIC_INTENSITY = "cinematic_intensity"
    private const val CINEMATIC_BLUR = "cinematic_blur"
    private const val CINEMATIC_BRIGHTNESS = "cinematic_brightness"
    private const val CINEMATIC_VIGNETTE = "cinematic_vignette"
    private const val CINEMATIC_ZOOM = "cinematic_zoom"
    private const val CINEMATIC_RESOLUTION = "cinematic_resolution_percent"
    private const val STRETCH_SCALE = "stretch_scale"
    private const val REMEMBER_PLAYBACK_STATE = "remember_playback_state"
    private const val SUBTITLE_SIZE = "subtitle_size"
    private const val SUBTITLE_POSITION = "subtitle_position"
    private const val SUBTITLE_OUTLINE = "subtitle_outline"
    private const val SUBTITLE_OPACITY = "subtitle_opacity"
    private const val SUBTITLE_OUTLINE_OPACITY = "subtitle_outline_opacity"
    private const val SUBTITLE_BOLD = "subtitle_bold"

    private fun prefs(context: android.content.Context) =
        context.applicationContext.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)

    fun isMuted(context: android.content.Context, defaultValue: Boolean = true) = prefs(context).getBoolean(MUTED, defaultValue)
    fun setMuted(context: android.content.Context, value: Boolean) {
        prefs(context).edit().putBoolean(MUTED, value).apply()
    }
    fun playbackSpeed(context: android.content.Context) = prefs(context).getFloat(SPEED, 1f).coerceIn(0.5f, 4f)
    fun setPlaybackSpeed(context: android.content.Context, value: Float) {
        prefs(context).edit().putFloat(SPEED, value.coerceIn(0.5f, 4f)).apply()
    }
    fun displayMode(context: android.content.Context) = prefs(context).getString(DISPLAY_MODE, "Fit") ?: "Fit"
    fun setDisplayMode(context: android.content.Context, value: String) {
        prefs(context).edit().putString(DISPLAY_MODE, value).apply()
    }
    fun autoNext(context: android.content.Context) = prefs(context).getBoolean(AUTO_NEXT, true)
    fun setAutoNext(context: android.content.Context, value: Boolean) {
        prefs(context).edit().putBoolean(AUTO_NEXT, value).apply()
    }
    fun autoSkipOpening(context: android.content.Context) = prefs(context).getBoolean(AUTO_SKIP_OPENING, false)
    fun setAutoSkipOpening(context: android.content.Context, value: Boolean) {
        prefs(context).edit().putBoolean(AUTO_SKIP_OPENING, value).apply()
    }
    fun autoSkipEnding(context: android.content.Context) = prefs(context).getBoolean(AUTO_SKIP_ENDING, false)
    fun setAutoSkipEnding(context: android.content.Context, value: Boolean) {
        prefs(context).edit().putBoolean(AUTO_SKIP_ENDING, value).apply()
    }
    fun cinematicEnabled(context: android.content.Context) = prefs(context).getBoolean(CINEMATIC_ENABLED, false)
    fun setCinematicEnabled(context: android.content.Context, value: Boolean) {
        prefs(context).edit().putBoolean(CINEMATIC_ENABLED, value).apply()
    }
    fun cinematicIntensity(context: android.content.Context) = prefs(context).getFloat(CINEMATIC_INTENSITY, 0.35f).coerceIn(0.05f, 0.8f)
    fun setCinematicIntensity(context: android.content.Context, value: Float) {
        prefs(context).edit().putFloat(CINEMATIC_INTENSITY, value.coerceIn(0.05f, 0.8f)).apply()
    }
    fun cinematicBlur(context: android.content.Context) = prefs(context).getFloat(CINEMATIC_BLUR, 18f).coerceIn(0f, 60f)
    fun setCinematicBlur(context: android.content.Context, value: Float) { prefs(context).edit().putFloat(CINEMATIC_BLUR, value.coerceIn(0f, 60f)).apply() }
    fun cinematicBrightness(context: android.content.Context) = prefs(context).getFloat(CINEMATIC_BRIGHTNESS, 0f).coerceIn(-1f, 1f)
    fun setCinematicBrightness(context: android.content.Context, value: Float) { prefs(context).edit().putFloat(CINEMATIC_BRIGHTNESS, value.coerceIn(-1f, 1f)).apply() }
    fun cinematicVignette(context: android.content.Context) = prefs(context).getFloat(CINEMATIC_VIGNETTE, 0f).coerceIn(0f, 1f)
    fun setCinematicVignette(context: android.content.Context, value: Float) { prefs(context).edit().putFloat(CINEMATIC_VIGNETTE, value.coerceIn(0f, 1f)).apply() }
    fun cinematicZoom(context: android.content.Context) = prefs(context).getFloat(CINEMATIC_ZOOM, 1.22f).coerceIn(1f, 1.8f)
    fun cinematicResolutionPercent(context: android.content.Context) = prefs(context).getFloat(CINEMATIC_RESOLUTION, 50f).coerceIn(0f, 100f)
    fun setCinematicResolutionPercent(context: android.content.Context, value: Float) { prefs(context).edit().putFloat(CINEMATIC_RESOLUTION, value.coerceIn(0f, 100f)).apply() }
    fun setCinematicZoom(context: android.content.Context, value: Float) { prefs(context).edit().putFloat(CINEMATIC_ZOOM, value.coerceIn(1f, 1.8f)).apply() }
    fun rememberPlaybackState(context: android.content.Context) = prefs(context).getBoolean(REMEMBER_PLAYBACK_STATE, true)
    fun setRememberPlaybackState(context: android.content.Context, value: Boolean) {
        prefs(context).edit().putBoolean(REMEMBER_PLAYBACK_STATE, value).apply()
    }
    fun subtitleSize(context: android.content.Context) = prefs(context).getFloat(SUBTITLE_SIZE, 5.5f).coerceIn(2.5f, 9f)
    fun setSubtitleSize(context: android.content.Context, value: Float) { prefs(context).edit().putFloat(SUBTITLE_SIZE, value.coerceIn(2.5f, 9f)).apply() }
    fun subtitlePosition(context: android.content.Context) = prefs(context).getFloat(SUBTITLE_POSITION, 0.08f).coerceIn(0.02f, 0.35f)
    fun setSubtitlePosition(context: android.content.Context, value: Float) { prefs(context).edit().putFloat(SUBTITLE_POSITION, value.coerceIn(0.02f, 0.35f)).apply() }
    fun subtitleOutline(context: android.content.Context) = prefs(context).getFloat(SUBTITLE_OUTLINE, 2f).coerceIn(0f, 4f)
    fun setSubtitleOutline(context: android.content.Context, value: Float) { prefs(context).edit().putFloat(SUBTITLE_OUTLINE, value.coerceIn(0f, 4f)).apply() }
    fun subtitleOpacity(context: android.content.Context) = prefs(context).getFloat(SUBTITLE_OPACITY, 1f).coerceIn(0.1f, 1f)
    fun setSubtitleOpacity(context: android.content.Context, value: Float) { prefs(context).edit().putFloat(SUBTITLE_OPACITY, value.coerceIn(0.1f, 1f)).apply() }
    fun subtitleOutlineOpacity(context: android.content.Context) = prefs(context).getFloat(SUBTITLE_OUTLINE_OPACITY, 1f).coerceIn(0f, 1f)
    fun setSubtitleOutlineOpacity(context: android.content.Context, value: Float) { prefs(context).edit().putFloat(SUBTITLE_OUTLINE_OPACITY, value.coerceIn(0f, 1f)).apply() }
    fun subtitleBold(context: android.content.Context) = prefs(context).getBoolean(SUBTITLE_BOLD, false)
    fun setSubtitleBold(context: android.content.Context, value: Boolean) { prefs(context).edit().putBoolean(SUBTITLE_BOLD, value).apply() }
    fun stretchScale(context: android.content.Context) = prefs(context).getFloat(STRETCH_SCALE, 1f).coerceIn(0.45f, 2.5f)
    fun setStretchScale(context: android.content.Context, value: Float) {
        prefs(context).edit().putFloat(STRETCH_SCALE, value.coerceIn(0.45f, 2.5f)).apply()
    }
}

@OptIn(UnstableApi::class)
internal object FullscreenVideoBridge {
    // Compose-observable reference to the active player, shared by the inline surface and overlay.
    private val activePlayer = mutableStateOf<ExoPlayer?>(null)
    var player: ExoPlayer?
        get() = activePlayer.value
        set(value) { activePlayer.value = value }
    private val fullscreenState = mutableStateOf(false)
    var isFullscreen: Boolean
        get() = fullscreenState.value
        set(value) { fullscreenState.value = value }
    // The sheet's VideoPlayer can be disposed while its parent fullscreen host remains mounted.
    // In that case the host temporarily owns the player until fullscreen is explicitly closed.
    var ownerDisposed: Boolean = false
    var requestCloseFullscreen: (() -> Unit)? = null
    val aspectRatio = mutableFloatStateOf(DEFAULT_VIDEO_ASPECT)
    var closeFullscreen: (() -> Unit)? = null
    var onPlaybackEnded: (() -> Unit)? = null
    var onAutoNextChange: ((Boolean) -> Unit)? = null
    var requestHeaders by mutableStateOf<Map<String, String>>(emptyMap())
    var requestHttpClient by mutableStateOf<OkHttpClient?>(null)
    var requestMimeType by mutableStateOf<String?>(null)
    var requestUseWsolaAudio by mutableStateOf(false)
    var requestAudioRenderer by mutableStateOf(EpisodeAudioRenderer.MEDIA3_SONIC)
    val cinematicIntensity = mutableFloatStateOf(0f)
    val cinematicBlur = mutableFloatStateOf(18f)
    val cinematicBrightness = mutableFloatStateOf(0f)
    val cinematicVignette = mutableFloatStateOf(0f)
    val cinematicZoom = mutableFloatStateOf(1.22f)
    val cinematicResolutionPercent = mutableFloatStateOf(50f)
    // Fractional volume position and the software gain used between Android stream steps.
    val volumePercent = mutableFloatStateOf(-1f)
    val volumeGain = mutableFloatStateOf(1f)
    val aniSkipSegments = mutableStateOf<List<AniSkipSegment>>(emptyList())
    val episodeLabel = mutableStateOf<String?>(null)
    // Popup requests are event-based rather than tied to the fullscreen composable lifetime.
    // This prevents a recreated fullscreen Dialog/player surface from replaying the same label.
    val episodePopupEventId = mutableIntStateOf(0)
    var handledEpisodePopupEventId: Int = 0
    val youtubeVideoId = mutableStateOf<String?>(null)
    val subtitleTracks = mutableStateOf<List<Map<String, Any?>>>(emptyList())
    val selectedSubtitleLanguage = mutableStateOf<String?>(null)
    val translatedSubtitleAvailable = mutableStateOf(false)
    val subtitleTranslationProgress = mutableFloatStateOf(-1f)
    val subtitleSize = mutableFloatStateOf(5.5f)
    val subtitlePosition = mutableFloatStateOf(0.08f)
    val subtitleOutline = mutableFloatStateOf(2f)
    val subtitleOpacity = mutableFloatStateOf(1f)
    val subtitleOutlineOpacity = mutableFloatStateOf(1f)
    val subtitleBold = mutableStateOf(false)
}

/**
 * Fullscreen overlay content: the same [player] rendered above the existing screen, without
 * launching or recreating an Activity. Tracks playback so controls stay live.
 */
@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FullscreenVideoContent(
    player: ExoPlayer,
    aspectRatio: Float,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isClosing by remember { mutableStateOf(false) }
    val closeFullscreenOnce: () -> Unit = remember {
        {
            if (!isClosing) {
                isClosing = true
                onClose()
            }
        }
    }

    DisposableEffect(Unit) {
        FullscreenVideoBridge.closeFullscreen = closeFullscreenOnce
        onDispose { FullscreenVideoBridge.closeFullscreen = null }
    }

    var isMuted by remember { mutableStateOf(player.volume == 0f) }
    var isPlaying by remember { mutableStateOf(player.isPlaying) }
    var positionMs by remember { mutableLongStateOf(player.currentPosition.coerceAtLeast(0)) }
    var durationMs by remember { mutableLongStateOf(player.duration.coerceAtLeast(0)) }
    var bufferedPositionMs by remember { mutableLongStateOf(player.bufferedPosition.coerceAtLeast(0)) }
    var isScrubbing by remember { mutableStateOf(false) }
    var playerState by remember {
        mutableStateOf(mapPlaybackState(player.playbackState, PlayerState.Loading))
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var stretchX by remember { mutableFloatStateOf(PlayerPreferences.stretchScale(context)) }
    var isStretching by remember { mutableStateOf(false) }
    var snappedRatio by remember { mutableStateOf<Float?>(null) }
    var cinematicIntensity by remember { mutableFloatStateOf(if (PlayerPreferences.cinematicEnabled(context)) PlayerPreferences.cinematicIntensity(context) else 0f) }
    LaunchedEffect(Unit) {
        FullscreenVideoBridge.cinematicIntensity.floatValue = cinematicIntensity
        FullscreenVideoBridge.cinematicBlur.floatValue = PlayerPreferences.cinematicBlur(context)
        FullscreenVideoBridge.cinematicBrightness.floatValue = PlayerPreferences.cinematicBrightness(context)
        FullscreenVideoBridge.cinematicVignette.floatValue = PlayerPreferences.cinematicVignette(context)
        FullscreenVideoBridge.cinematicZoom.floatValue = PlayerPreferences.cinematicZoom(context)
        FullscreenVideoBridge.cinematicResolutionPercent.floatValue = PlayerPreferences.cinematicResolutionPercent(context)
        FullscreenVideoBridge.subtitleSize.floatValue = PlayerPreferences.subtitleSize(context)
        FullscreenVideoBridge.subtitlePosition.floatValue = PlayerPreferences.subtitlePosition(context)
        FullscreenVideoBridge.subtitleOutline.floatValue = PlayerPreferences.subtitleOutline(context)
        FullscreenVideoBridge.subtitleOpacity.floatValue = PlayerPreferences.subtitleOpacity(context)
        FullscreenVideoBridge.subtitleOutlineOpacity.floatValue = PlayerPreferences.subtitleOutlineOpacity(context)
        FullscreenVideoBridge.subtitleBold.value = PlayerPreferences.subtitleBold(context)
    }
    var displayMode by remember { mutableStateOf(PlayerPreferences.displayMode(context)) }
    // Seeded from the launch extra, then corrected off the player itself, so the fitted box tracks
    // the real picture even when the inline player never reported a size before the handoff.
    var aspect by remember {
        mutableFloatStateOf(aspectRatio.takeIf { it > 0f } ?: DEFAULT_VIDEO_ASPECT)
    }
    var playbackEndHandled by remember(player) { mutableStateOf(false) }
    var mediaTransitionKey by remember(player) { mutableIntStateOf(0) }
    val episodeLabel by FullscreenVideoBridge.episodeLabel
    val episodePopupEventId by FullscreenVideoBridge.episodePopupEventId
    var episodePopupVisible by remember { mutableStateOf(false) }
    LaunchedEffect(episodePopupEventId) {
        // The fullscreen host can be recreated during Auto Next while retaining the same player.
        // Only consume each popup request once across those recreations.
        if (episodePopupEventId != FullscreenVideoBridge.handledEpisodePopupEventId) {
            FullscreenVideoBridge.handledEpisodePopupEventId = episodePopupEventId
            episodePopupVisible = !episodeLabel.isNullOrBlank()
            if (episodePopupVisible) delay(4_000L)
            episodePopupVisible = false
        } else {
            episodePopupVisible = false
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    aspect = videoSize.displayAspectRatio().toFloat()
                }
            }

            override fun onIsPlayingChanged(isPlayingNow: Boolean) {
                isPlaying = isPlayingNow
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                mediaTransitionKey++
                playbackEndHandled = false
                positionMs = 0L
                durationMs = 0L
                bufferedPositionMs = 0L
                errorMessage = null
                playerState = PlayerState.Loading
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED && !playbackEndHandled) {
                    playbackEndHandled = true
                    FullscreenVideoBridge.onPlaybackEnded?.invoke()
                }
                if (playbackState == Player.STATE_READY) {
                    val d = player.duration
                    if (d > 0) durationMs = d
                }
                playerState = mapPlaybackState(playbackState, playerState)
            }

            override fun onPlayerError(error: PlaybackException) {
                if (player.playbackState != Player.STATE_IDLE) return
                playerState = PlayerState.Error
                errorMessage = playbackErrorMessage(context, error)
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // Fallback for a processor that delays STATE_ENDED after the final video frame.
    LaunchedEffect(player, isPlaying, durationMs) {
        if (!player.playWhenReady || durationMs <= 0L || playbackEndHandled) return@LaunchedEffect
        while (player.playWhenReady && !playbackEndHandled) {
            if (player.playbackState == Player.STATE_READY &&
                player.currentPosition >= durationMs - 400L
            ) {
                delay(700L)
                if (!playbackEndHandled &&
                    player.playbackState != Player.STATE_BUFFERING &&
                    player.currentPosition >= durationMs - 250L
                ) {
                    playbackEndHandled = true
                    player.pause()
                    FullscreenVideoBridge.onPlaybackEnded?.invoke()
                    break
                }
            }
            delay(150L)
        }
    }

    // Keep the timeline and buffered range moving during playback and buffering.
// Media3 reports isPlaying=false while buffering; using it as the loop condition freezes
// the buffer bar exactly when it should continue tracking downloaded data.
    LaunchedEffect(player, isScrubbing) {
        while (!isScrubbing) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L)
            val d = player.duration
            if (d > 0) durationMs = d
            delay(250L)
        }
    }

    // Pause when this activity is backgrounded; resume if it was playing.
    DisposableEffect(lifecycleOwner, player) {
        var resumeAfterLifecyclePause = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    resumeAfterLifecyclePause = player.playWhenReady
                    if (player.isPlaying) player.pause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (resumeAfterLifecyclePause) player.play()
                    resumeAfterLifecyclePause = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(aspect) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var baseSpan = 0f
                    var baseStretch = stretchX
                    var pinched = false
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.filter { it.pressed }
                        if (fingers.size >= 2) {
                            val span = kotlin.math.abs(fingers[0].position.x - fingers[1].position.x)
                            if (baseSpan == 0f) {
                                baseSpan = span.coerceAtLeast(1f)
                                baseStretch = stretchX
                                pinched = true
                                isStretching = true
                            } else {
                                var next = (baseStretch * span / baseSpan).coerceIn(0.45f, 2.5f)
                                val targetAspect = aspect * next
                                val ratios = listOf(16f / 9f, 3f / 2f, 4f / 3f, 1f)
                                val nearest = ratios.minByOrNull { kotlin.math.abs(targetAspect - it) }
                                val distancePx = nearest?.let { kotlin.math.abs(targetAspect - it) * size.height } ?: Float.MAX_VALUE
                                if (nearest != null && distancePx <= 18.dp.toPx()) {
                                    next = (nearest / aspect).coerceIn(0.45f, 2.5f)
                                    snappedRatio = nearest
                                } else snappedRatio = null
                                stretchX = next
                                PlayerPreferences.setStretchScale(context, next)
                            }
                            fingers.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                    if (pinched) {
                        isStretching = false
                        snappedRatio = null
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Fit a box to the clip rather than letting the surface letterbox itself inside the whole
        // window. On a phone the two are the same box; on a tablet — especially in portrait, where
        // a wide clip fills a band across the middle — it keeps the controls on the video instead
        // of stranding the scrubber at the bottom of the screen, far from the picture.
        val videoModifier = Modifier.fillMaxSize()

        Box(videoModifier) {
            if (playerState != PlayerState.Error) {
                PlayerSurface(
                    exoPlayer = player,
                    active = true,
                    requestHeaders = FullscreenVideoBridge.requestHeaders,
                    requestHttpClient = FullscreenVideoBridge.requestHttpClient,
                    requestMimeType = FullscreenVideoBridge.requestMimeType,
                    useWsolaAudio = FullscreenVideoBridge.requestUseWsolaAudio,
                    audioRenderer = FullscreenVideoBridge.requestAudioRenderer,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = when (displayMode) {
                        "Isi layar" -> ContentScale.Crop
                        "Stretch" -> ContentScale.FillBounds
                        else -> ContentScale.Fit
                    },
                    stretchScaleX = stretchX
                )
            }
        }
        if (isStretching) {
            val snapGuideColor = MaterialTheme.colorScheme.primary
            Canvas(Modifier.fillMaxSize()) {
                val guideRatios = listOf(16f / 9f, 3f / 2f, 4f / 3f, 1f)
                guideRatios.forEach { ratio ->
                    val guideWidth = minOf(size.width, size.height * ratio)
                    val guideHeight = guideWidth / ratio
                    val isActive = snappedRatio == ratio
                    drawRect(
                        color = if (isActive) snapGuideColor else Color.White.copy(alpha = 0.48f),
                        topLeft = Offset((size.width - guideWidth) / 2f, (size.height - guideHeight) / 2f),
                        size = Size(guideWidth, guideHeight),
                        style = Stroke(width = if (isActive) 3.dp.toPx() else 1.dp.toPx())
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = episodePopupVisible && !episodeLabel.isNullOrBlank(),
            enter = fadeIn(animationSpec = tween(220)),
            exit = fadeOut(animationSpec = tween(180)),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 18.dp)
        ) {
            androidx.compose.material3.Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.Black.copy(alpha = 0.78f),
                contentColor = Color.White,
                tonalElevation = 6.dp
            ) {
                androidx.compose.material3.Text(
                    episodeLabel.orEmpty(),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    style = MaterialTheme.typography.titleSmall
                )
            }
        }

        PlayerStatusVisuals(
            isLoading = playerState == PlayerState.Loading,
            isBuffering = playerState == PlayerState.Buffering,
            errorMessage = if (playerState == PlayerState.Error) errorMessage else null,
            showShimmer = false,
            onRetry = {
                playerState = PlayerState.Loading
                errorMessage = null
                player.prepare()
            }
        )

        if (playerState == PlayerState.Ready || playerState == PlayerState.Buffering || playerState == PlayerState.Loading) {
            VideoControlsOverlay(
                modifier = videoModifier,
                isPlaying = isPlaying,
                isBuffering = playerState == PlayerState.Buffering || playerState == PlayerState.Loading,
                isMuted = isMuted,
                positionMs = positionMs,
                durationMs = durationMs,
                bufferedPositionMs = bufferedPositionMs,
                skipSegments = FullscreenVideoBridge.aniSkipSegments.value,
                isFullscreen = true,
                onPlayPause = { if (player.isPlaying) player.pause() else player.play() },
                onToggleMute = {
                    isMuted = !isMuted
                    PlayerPreferences.setMuted(context, isMuted)
                    player.volume = if (isMuted) 0f else FullscreenVideoBridge.volumeGain.floatValue
                },
                onSetVolumeGain = { gain ->
                    FullscreenVideoBridge.volumeGain.floatValue = gain
                    if (!isMuted) player.volume = gain
                },
                onSeek = { fraction ->
                    isScrubbing = true
                    val d = durationMs
                    if (d > 0) {
                        positionMs = (fraction * d).toLong()
                        player.seekTo(positionMs)
                    }
                },
                onSeekBy = { delta ->
                    val target = (player.currentPosition + delta).coerceIn(0L, durationMs.coerceAtLeast(0L))
                    player.seekTo(target)
                    positionMs = target
                },
                onSeekFinished = { isScrubbing = false },
                onSetPlaybackSpeed = { player.setPlaybackParameters(androidx.media3.common.PlaybackParameters(it, 1f)) },
                sourceOptions = emptyList(),
                onSelectSource = {},
                onAutoNextChange = { FullscreenVideoBridge.onAutoNextChange?.invoke(it) },
                onCinematicLightingChange = { intensity ->
                    cinematicIntensity = intensity
                    PlayerPreferences.setCinematicEnabled(context, intensity > 0f)
                    if (intensity > 0f) PlayerPreferences.setCinematicIntensity(context, intensity)
                    FullscreenVideoBridge.cinematicIntensity.floatValue = intensity
                },
                onResetStretch = { stretchX = 1f; PlayerPreferences.setStretchScale(context, 1f) },
                displayMode = displayMode,
                onDisplayModeChange = { displayMode = it; PlayerPreferences.setDisplayMode(context, it) },
                onToggleFullscreen = closeFullscreenOnce,
                onBack = closeFullscreenOnce,
                openInYouTubeVideoId = FullscreenVideoBridge.youtubeVideoId.value,
                controlsTransitionKey = mediaTransitionKey,
                subtitleTracks = FullscreenVideoBridge.subtitleTracks.value,
                onSelectSubtitle = { language ->
                    FullscreenVideoBridge.selectedSubtitleLanguage.value = language
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, language == null)
                        .apply { if (language != null) setPreferredTextLanguage(language) }
                        .build()
                }
            )
        }
    }
}
