package com.warplayer.app.ui.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.TypedValue
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.mediarouter.app.MediaRouteButton
import com.google.android.gms.cast.framework.CastButtonFactory
import com.warplayer.app.data.local.db.MediaSourceType
import com.warplayer.app.data.local.db.TagScope
import com.warplayer.app.data.repository.WarPlayerRepository
import com.warplayer.app.player.PlayerController
import com.warplayer.app.player.VideoAspectMode
import com.warplayer.app.ui.components.EqualizerBottomSheet
import com.warplayer.app.ui.components.TagPickerDialog
import com.warplayer.app.ui.components.formatDuration
import com.warplayer.app.ui.theme.AccentOrange
import com.warplayer.app.ui.theme.SurfaceCard
import com.warplayer.app.ui.theme.TextPrimary
import com.warplayer.app.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoPlayerScreen(
    playerController: PlayerController,
    repository: WarPlayerRepository,
    isInPipMode: Boolean,
    onBack: () -> Unit,
    onEnterPip: () -> Unit,
    onSwitchToBackgroundAudio: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val activity = context as? Activity
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val scope = rememberCoroutineScope()

    val state by playerController.state.collectAsState()
    val eqState by playerController.equalizerController.state.collectAsState()
    val currentItem = state.currentItem

    var showControls by remember { mutableStateOf(true) }
    var isScreenLocked by remember { mutableStateOf(false) }
    var gestureHudText by remember { mutableStateOf<String?>(null) }
    var isScrubbingSlider by remember { mutableStateOf(false) }
    var lastInteractionTick by remember { mutableLongStateOf(0L) }
    val toolStripListState = rememberLazyListState()
    val isScrollingTools = toolStripListState.isScrollInProgress

    fun markInteraction() {
        lastInteractionTick = System.currentTimeMillis()
    }

    var showSpeedSheet by remember { mutableStateOf(false) }
    var showTracksSheet by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    var showTagDialog by remember { mutableStateOf(false) }

    // Enable sensor-driven auto-rotation (works on folded cover screens & unfolded screens)
    // and restore normal orientation + system bars when leaving the video player.
    DisposableEffect(activity) {
        val window = activity?.window
        if (activity != null && window != null) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val lp = window.attributes
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                window.attributes = lp
            }
            val insetsController = WindowCompat.getInsetsController(window, window.decorView)
            insetsController.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insetsController.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            val win = activity?.window
            if (activity != null && win != null) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val insetsController = WindowCompat.getInsetsController(win, win.decorView)
                insetsController.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Re-hide system bars whenever rotating into landscape or dismissing controls
    LaunchedEffect(isLandscape, showControls, isInPipMode) {
        val window = activity?.window ?: return@LaunchedEffect
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        insetsController.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (isLandscape || !showControls) {
            insetsController.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Auto-hide video controls after 3.5s ONLY when not interacting with slider, scrolling tools, or dialogs
    LaunchedEffect(
        showControls,
        state.isPlaying,
        isScrubbingSlider,
        isScrollingTools,
        lastInteractionTick,
        showSpeedSheet,
        showTracksSheet,
        showSleepDialog,
        showEqualizer,
        showTagDialog
    ) {
        if (showControls &&
            state.isPlaying &&
            !isScrubbingSlider &&
            !isScrollingTools &&
            !showSpeedSheet &&
            !showTracksSheet &&
            !showSleepDialog &&
            !showEqualizer &&
            !showTagDialog
        ) {
            delay(3_500L)
            showControls = false
        }
    }

    // Brightness / Volume / Seek drag tracking
    var dragMode by remember { mutableStateOf<String?>(null) }
    var startBrightness by remember { mutableFloatStateOf(0.5f) }
    var startVolume by remember { mutableFloatStateOf(0.5f) }
    var startSeekPos by remember { mutableLongStateOf(0L) }
    var accumulatedDragX by remember { mutableFloatStateOf(0f) }
    var accumulatedDragY by remember { mutableFloatStateOf(0f) }

    val tagScope = if (currentItem?.sourceType == MediaSourceType.VAULT_PRIVATE) TagScope.PRIVATE else TagScope.PUBLIC
    val availableTags by repository.observeTags(tagScope).collectAsState(initial = emptyList())
    val itemTags by remember(currentItem?.id, tagScope) {
        currentItem?.let { repository.observeTagsForMedia(it.id, tagScope) }
            ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    val subtitlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val name = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull() ?: "External Subtitle.srt"
            playerController.attachExternalSubtitle(uri, name)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Media3 Video Surface
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = playerController.exoPlayer
                    useController = false
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { view ->
                view.player = playerController.exoPlayer
                view.resizeMode = when (state.aspectMode) {
                    VideoAspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    VideoAspectMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                    VideoAspectMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    VideoAspectMode.RATIO_16_9 -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
                    VideoAspectMode.RATIO_4_3 -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT
                }
                view.subtitleView?.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, state.subtitleTextSizeSp)
            },
            modifier = Modifier.fillMaxSize()
        )

        // XPlayer Gesture Layer (hidden in PiP)
        if (!isInPipMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(isScreenLocked) {
                        detectTapGestures(
                            onTap = { showControls = !showControls },
                            onDoubleTap = { offset ->
                                if (isScreenLocked) return@detectTapGestures
                                if (offset.x < size.width / 2f) {
                                    playerController.seekBy(-10_000L)
                                    gestureHudText = "« 10s"
                                } else {
                                    playerController.seekBy(10_000L)
                                    gestureHudText = "10s »"
                                }
                            }
                        )
                    }
                    .pointerInput(isScreenLocked) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                if (isScreenLocked) return@detectDragGestures
                                dragMode = null
                                accumulatedDragX = 0f
                                accumulatedDragY = 0f
                                startSeekPos = state.positionMs
                                val curBright = activity?.window?.attributes?.screenBrightness ?: 0.5f
                                startBrightness = if (curBright < 0f) 0.5f else curBright
                                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                startVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol.toFloat()
                                if (offset.x < size.width / 2f) {
                                    dragMode = "LEFT_CANDIDATE"
                                } else {
                                    dragMode = "RIGHT_CANDIDATE"
                                }
                            },
                            onDrag = { change, dragAmount ->
                                if (isScreenLocked) return@detectDragGestures
                                change.consume()
                                accumulatedDragX += dragAmount.x
                                accumulatedDragY += dragAmount.y

                                if (dragMode == "LEFT_CANDIDATE" || dragMode == "RIGHT_CANDIDATE") {
                                    if (abs(accumulatedDragX) > 20f || abs(accumulatedDragY) > 20f) {
                                        dragMode = if (abs(accumulatedDragX) > abs(accumulatedDragY)) {
                                            "SEEK"
                                        } else if (dragMode == "LEFT_CANDIDATE") {
                                            "BRIGHTNESS"
                                        } else {
                                            "VOLUME"
                                        }
                                    }
                                }

                                when (dragMode) {
                                    "BRIGHTNESS" -> {
                                        val delta = -accumulatedDragY / (size.height * 0.65f)
                                        val next = (startBrightness + delta).coerceIn(0.02f, 1.0f)
                                        activity?.window?.let { win ->
                                            val lp = win.attributes
                                            lp.screenBrightness = next
                                            win.attributes = lp
                                        }
                                        gestureHudText = "Brightness: ${(next * 100).toInt()}%"
                                    }
                                    "VOLUME" -> {
                                        val delta = -accumulatedDragY / (size.height * 0.65f)
                                        val next = (startVolume + delta).coerceIn(0f, 1f)
                                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                        audioManager.setStreamVolume(
                                            AudioManager.STREAM_MUSIC,
                                            (next * maxVol).toInt(),
                                            0
                                        )
                                        gestureHudText = "Volume: ${(next * 100).toInt()}%"
                                    }
                                    "SEEK" -> {
                                        val deltaMs = (accumulatedDragX / size.width * 90_000f).toLong()
                                        val target = (startSeekPos + deltaMs).coerceIn(0L, state.durationMs.coerceAtLeast(0L))
                                        playerController.seekTo(target)
                                        val sign = if (deltaMs >= 0) "+" else "-"
                                        gestureHudText = "${formatDuration(target)} ($sign${formatDuration(abs(deltaMs))})"
                                    }
                                }
                            },
                            onDragEnd = {
                                dragMode = null
                                gestureHudText = null
                            },
                            onDragCancel = {
                                dragMode = null
                                gestureHudText = null
                            }
                        )
                    }
            )
        }

        // Center Gesture HUD glass pill
        gestureHudText?.let { hud ->
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.Black.copy(alpha = 0.68f))
                    .then(
                        Modifier.background(Color.Transparent)
                    )
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hud.startsWith("Brightness")) Icon(Icons.Default.Brightness6, null, tint = AccentOrange)
                    if (hud.startsWith("Volume")) Icon(Icons.AutoMirrored.Filled.VolumeUp, null, tint = AccentOrange)
                    Text(hud, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Controls Overlay with smooth fade-in / fade-out
        AnimatedVisibility(
            visible = !isInPipMode && showControls,
            enter = fadeIn(animationSpec = tween(durationMillis = 200)),
            exit = fadeOut(animationSpec = tween(durationMillis = 420)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
            if (isScreenLocked) {
                IconButton(
                    onClick = { isScreenLocked = false; markInteraction() },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(20.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.52f))
                ) {
                    Icon(Icons.Default.Lock, contentDescription = "Unlock Screen", tint = AccentOrange)
                }
            } else {
                // Top Bar (semi-transparent so it doesn't obstruct video)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.62f), Color.Transparent)))
                        .statusBarsPadding()
                        .alpha(0.86f)
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Text(
                        text = currentItem?.title ?: "Video Player",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    // Chromecast MediaRouteButton
                    AndroidView(
                        factory = { ctx ->
                            MediaRouteButton(ctx).also { btn ->
                                runCatching { CastButtonFactory.setUpMediaRouteButton(ctx, btn) }
                            }
                        },
                        modifier = Modifier.size(40.dp)
                    )
                    IconButton(onClick = onSwitchToBackgroundAudio) {
                        Icon(Icons.Default.Headphones, contentDescription = "Background Audio", tint = Color.White)
                    }
                    IconButton(onClick = onEnterPip) {
                        Icon(Icons.Default.PictureInPictureAlt, contentDescription = "PiP", tint = Color.White)
                    }
                    IconButton(onClick = { markInteraction(); showTracksSheet = true }) {
                        Icon(Icons.Default.ClosedCaption, contentDescription = "Tracks & Subtitles", tint = Color.White)
                    }
                    IconButton(onClick = { markInteraction(); showEqualizer = true }) {
                        Icon(Icons.Default.Equalizer, contentDescription = "Equalizer", tint = Color.White)
                    }
                }

                // Center Play/Pause + Skip buttons (frosted translucent glass circles)
                val playerView = androidx.compose.ui.platform.LocalView.current
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .alpha(0.78f),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            playerView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                            markInteraction()
                            playerController.seekBy(-10_000L)
                        },
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.36f))
                            .then(
                                Modifier.padding(1.dp)
                            )
                    ) {
                        Icon(Icons.Default.FastRewind, contentDescription = "-10s", tint = Color.White.copy(alpha = 0.92f), modifier = Modifier.size(28.dp))
                    }
                    IconButton(
                        onClick = {
                            playerView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                            markInteraction()
                            playerController.togglePlayPause()
                        },
                        modifier = Modifier
                            .size(66.dp)
                            .clip(CircleShape)
                            .background(AccentOrange.copy(alpha = 0.56f))
                    ) {
                        androidx.compose.animation.AnimatedContent(
                            targetState = state.isPlaying,
                            transitionSpec = {
                                androidx.compose.animation.ContentTransform(
                                    targetContentEnter = fadeIn(tween(140)) + androidx.compose.animation.scaleIn(initialScale = 0.8f, animationSpec = tween(140)),
                                    initialContentExit = fadeOut(tween(100)) + androidx.compose.animation.scaleOut(targetScale = 0.8f, animationSpec = tween(100))
                                )
                            },
                            label = "videoPlayPause"
                        ) { playing ->
                            Icon(
                                imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = Color.White.copy(alpha = 0.96f),
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            playerView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                            markInteraction()
                            playerController.seekBy(10_000L)
                        },
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.36f))
                    ) {
                        Icon(Icons.Default.FastForward, contentDescription = "+10s", tint = Color.White.copy(alpha = 0.92f), modifier = Modifier.size(28.dp))
                    }
                }

                // Bottom Bar + Tool Strip (semi-transparent)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.68f))))
                        .navigationBarsPadding()
                        .alpha(0.88f)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(formatDuration(state.positionMs), color = Color.White, style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = state.positionMs.toFloat(),
                            onValueChange = {
                                isScrubbingSlider = true
                                markInteraction()
                                playerController.seekTo(it.toLong())
                            },
                            onValueChangeFinished = {
                                isScrubbingSlider = false
                                markInteraction()
                            },
                            valueRange = 0f..state.durationMs.coerceAtLeast(1L).toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = AccentOrange,
                                activeTrackColor = AccentOrange.copy(alpha = 0.9f),
                                inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp)
                        )
                        Text(formatDuration(state.durationMs), color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }

                    val toolPillShape = RoundedCornerShape(20.dp)
                    val chipColors = FilterChipDefaults.filterChipColors(
                        containerColor = Color.Black.copy(alpha = 0.32f),
                        labelColor = Color.White.copy(alpha = 0.92f),
                        iconColor = Color.White.copy(alpha = 0.92f),
                        selectedContainerColor = AccentOrange.copy(alpha = 0.48f),
                        selectedLabelColor = Color.White,
                        selectedLeadingIconColor = Color.White
                    )
                    val chipBorder = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = false,
                        borderColor = Color.White.copy(alpha = 0.16f),
                        selectedBorderColor = AccentOrange.copy(alpha = 0.7f)
                    )

                    LazyRow(
                        state = toolStripListState,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            IconButton(onClick = { markInteraction(); isScreenLocked = true }) {
                                Icon(Icons.Default.LockOpen, contentDescription = "Lock Screen", tint = Color.White)
                            }
                        }
                        item {
                            IconButton(onClick = {
                                markInteraction()
                                activity?.requestedOrientation = if (isLandscape) {
                                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                                } else {
                                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                }
                            }) {
                                Icon(Icons.Default.ScreenRotation, contentDescription = "Rotate Screen", tint = Color.White)
                            }
                        }
                        item {
                            IconButton(onClick = { markInteraction(); playerController.previous() }) {
                                Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White)
                            }
                        }
                        item {
                            IconButton(onClick = { markInteraction(); playerController.next() }) {
                                Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White)
                            }
                        }
                        item {
                            FilterChip(
                                selected = state.playbackSpeed != 1.0f,
                                onClick = { markInteraction(); showSpeedSheet = true },
                                label = { Text("${state.playbackSpeed}x") },
                                leadingIcon = { Icon(Icons.Default.Speed, null, Modifier.size(16.dp)) },
                                shape = toolPillShape,
                                colors = chipColors,
                                border = chipBorder
                            )
                        }
                        item {
                            val abLabel = when {
                                state.abRepeatA == null -> "A-B"
                                state.abRepeatB == null -> "A: ${formatDuration(state.abRepeatA!!)}"
                                else -> "A-B Active"
                            }
                            FilterChip(
                                selected = state.abRepeatA != null,
                                onClick = { markInteraction(); playerController.toggleAbRepeatPoint() },
                                label = { Text(abLabel) },
                                leadingIcon = { Icon(Icons.Default.Repeat, null, Modifier.size(16.dp)) },
                                shape = toolPillShape,
                                colors = chipColors,
                                border = chipBorder
                            )
                        }
                        item {
                            FilterChip(
                                selected = state.aspectMode != VideoAspectMode.FIT,
                                onClick = { markInteraction(); playerController.cycleAspectMode() },
                                label = { Text(state.aspectMode.label) },
                                leadingIcon = { Icon(Icons.Default.AspectRatio, null, Modifier.size(16.dp)) },
                                shape = toolPillShape,
                                colors = chipColors,
                                border = chipBorder
                            )
                        }
                        item {
                            FilterChip(
                                selected = state.sleepTimerRemainingMs != null,
                                onClick = { markInteraction(); showSleepDialog = true },
                                label = {
                                    Text(
                                        state.sleepTimerRemainingMs?.let { formatDuration(it) } ?: "Timer"
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.Timer, null, Modifier.size(16.dp)) },
                                shape = toolPillShape,
                                colors = chipColors,
                                border = chipBorder
                            )
                        }
                        if (currentItem != null && currentItem.sourceType != MediaSourceType.NETWORK) {
                            item {
                                FilterChip(
                                    selected = itemTags.isNotEmpty(),
                                    onClick = { markInteraction(); showTagDialog = true },
                                    label = { Text(if (itemTags.isEmpty()) "Tag" else "Tags (${itemTags.size})") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Label, null, Modifier.size(16.dp)) },
                                    shape = toolPillShape,
                                    colors = chipColors,
                                    border = chipBorder
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }

    // --- Bottom Sheets & Dialogs ---
    if (showSpeedSheet) {
        val speeds = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f)
        ModalBottomSheet(onDismissRequest = { showSpeedSheet = false }, containerColor = SurfaceCard) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Playback Speed", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(speeds) { spd ->
                        FilterChip(
                            selected = state.playbackSpeed == spd,
                            onClick = { playerController.setPlaybackSpeed(spd) },
                            label = { Text("${spd}x") }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showTracksSheet) {
        ModalBottomSheet(onDismissRequest = { showTracksSheet = false }, containerColor = SurfaceCard) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Audio & Subtitles", style = MaterialTheme.typography.titleMedium, color = TextPrimary)

                Text("Audio Tracks", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                if (state.audioTracks.isEmpty()) {
                    Text("Default audio track", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.audioTracks) { tr ->
                            FilterChip(
                                selected = tr.isSelected,
                                onClick = { playerController.selectAudioTrack(tr) },
                                label = { Text(tr.label) }
                            )
                        }
                    }
                }

                Text("Subtitles", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = !state.subtitlesEnabled,
                            onClick = { playerController.selectSubtitleTrack(null) },
                            label = { Text("Off") }
                        )
                    }
                    items(state.subtitleTracks) { sub ->
                        FilterChip(
                            selected = state.subtitlesEnabled && sub.isSelected,
                            onClick = { playerController.selectSubtitleTrack(sub) },
                            label = { Text(sub.label) }
                        )
                    }
                }

                Button(
                    onClick = { subtitlePicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(state.externalSubtitleName?.let { "Loaded: $it (Change)" } ?: "Load Local Subtitle (.srt / .vtt / .ass)")
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Font Size: ${state.subtitleTextSizeSp.toInt()}sp", color = TextSecondary, modifier = Modifier.width(120.dp))
                    Slider(
                        value = state.subtitleTextSizeSp,
                        onValueChange = { playerController.setSubtitleTextSizeSp(it) },
                        valueRange = 12f..32f,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showSleepDialog) {
        SleepTimerDialog(
            onSelectMinutes = { mins ->
                playerController.setSleepTimerMinutes(mins)
                showSleepDialog = false
            },
            onDismiss = { showSleepDialog = false }
        )
    }

    if (showEqualizer) {
        EqualizerBottomSheet(
            eqState = eqState,
            controller = playerController.equalizerController,
            onDismiss = { showEqualizer = false }
        )
    }

    if (showTagDialog && currentItem != null) {
        TagPickerDialog(
            title = if (tagScope == TagScope.PRIVATE) "Private Tags" else "Mood & Tags",
            availableTags = availableTags,
            assignedTagIds = itemTags.map { it.id }.toSet(),
            onToggleTag = { tag, add ->
                scope.launch {
                    if (add) repository.assignTagToMedia(listOf(currentItem.id), tag.id)
                    else repository.removeTagFromMedia(currentItem.id, tag.id)
                }
            },
            onCreateTag = { name, color ->
                scope.launch {
                    val id = repository.createTag(name, color, tagScope)
                    if (id > 0) repository.assignTagToMedia(listOf(currentItem.id), id)
                }
            },
            onDismiss = { showTagDialog = false }
        )
    }
}

@Composable
internal fun SleepTimerDialog(
    onSelectMinutes: (Int?) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(null to "Off", 10 to "10 min", 15 to "15 min", 30 to "30 min", 45 to "45 min", 60 to "60 min")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sleep Timer", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                options.forEach { (mins, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(SurfaceCard)
                            .clickable { onSelectMinutes(mins) }
                            .padding(12.dp)
                    ) {
                        Text(label, color = TextPrimary)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
