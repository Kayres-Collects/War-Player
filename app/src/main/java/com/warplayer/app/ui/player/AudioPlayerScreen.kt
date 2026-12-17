package com.warplayer.app.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import com.warplayer.app.data.local.db.MediaItemEntity
import com.warplayer.app.data.local.db.MediaSourceType
import com.warplayer.app.data.local.db.MediaType
import com.warplayer.app.data.local.db.TagScope
import com.warplayer.app.data.repository.WarPlayerRepository
import com.warplayer.app.player.PlayerController
import com.warplayer.app.ui.components.AudioCoverRequest
import com.warplayer.app.ui.components.EqualizerBottomSheet
import com.warplayer.app.ui.components.TagPickerDialog
import com.warplayer.app.ui.components.formatDuration
import com.warplayer.app.ui.theme.AccentOrange
import com.warplayer.app.ui.theme.AccentVault
import com.warplayer.app.ui.theme.SurfaceCard
import com.warplayer.app.ui.theme.SurfaceElevated
import com.warplayer.app.ui.theme.TextPrimary
import com.warplayer.app.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioPlayerScreen(
    playerController: PlayerController,
    repository: WarPlayerRepository,
    onCollapse: () -> Unit,
    onSwitchToVideo: () -> Unit
) {
    BackHandler { onCollapse() }

    val scope = rememberCoroutineScope()
    val state by playerController.state.collectAsState()
    val eqState by playerController.equalizerController.state.collectAsState()
    val currentItem = state.currentItem

    val isPrivate = currentItem?.sourceType == MediaSourceType.VAULT_PRIVATE
    val accent = if (isPrivate) AccentVault else AccentOrange
    val tagScope = if (isPrivate) TagScope.PRIVATE else TagScope.PUBLIC

    val availableTags by repository.observeTags(tagScope).collectAsState(initial = emptyList())
    val itemTags by remember(currentItem?.id, tagScope) {
        currentItem?.let { repository.observeTagsForMedia(it.id, tagScope) }
            ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    var isFavorite by remember(currentItem?.id) { mutableStateOf(currentItem?.isFavorite == true) }
    var showEqualizer by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showTagDialog by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    val bgTop = if (isPrivate) Color(0xFF2B1F42) else Color(0xFF2B2524)
    val bgMid = if (isPrivate) Color(0xFF1A1527) else Color(0xFF1C1E26)
    val bgBottom = if (isPrivate) Color(0xFF100D17) else Color(0xFF101218)
    val audioView = androidx.compose.ui.platform.LocalView.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgTop, bgMid, bgBottom)))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // XPlayer-style Top Bar: Back arrow on left; Video-switch (if video), Equalizer & More menu on right
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onCollapse) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            if (isPrivate) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(AccentVault.copy(alpha = 0.22f))
                        .border(1.dp, AccentVault.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Lock, null, tint = AccentVault, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Private Vault", style = MaterialTheme.typography.labelSmall, color = Color.White)
                }
            }
            Spacer(Modifier.weight(1f))
            if (currentItem?.mediaType == MediaType.VIDEO) {
                IconButton(onClick = onSwitchToVideo) {
                    Icon(Icons.Default.Videocam, contentDescription = "Switch to Video", tint = Color.White)
                }
            }
            IconButton(onClick = { showEqualizer = true }) {
                Icon(
                    Icons.Default.Tune,
                    contentDescription = "Equalizer",
                    tint = if (eqState.enabled) accent else Color.White
                )
            }
            Box {
                IconButton(onClick = { showMoreMenu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More", tint = Color.White)
                }
                DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                    if (currentItem != null && currentItem.sourceType != MediaSourceType.NETWORK) {
                        DropdownMenuItem(
                            text = { Text(if (isPrivate) "Edit Private Tags / Mood" else "Edit Mood / Tags") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Label, null) },
                            onClick = {
                                showMoreMenu = false
                                showTagDialog = true
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = {
                            Text(
                                when {
                                    state.abRepeatA == null -> "Set A-B Repeat Point A"
                                    state.abRepeatB == null -> "Set A-B Repeat Point B"
                                    else -> "Clear A-B Repeat"
                                }
                            )
                        },
                        leadingIcon = { Icon(Icons.Default.Repeat, null) },
                        onClick = {
                            showMoreMenu = false
                            playerController.toggleAbRepeatPoint()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(if (state.shuffleEnabled) "Shuffle: ON" else "Shuffle: OFF") },
                        leadingIcon = { Icon(Icons.Default.Shuffle, null) },
                        onClick = {
                            showMoreMenu = false
                            playerController.toggleShuffle()
                        }
                    )
                }
            }
        }

        Spacer(Modifier.weight(1f))

        // Center Circular Disc — displays custom cover, audio cover, video thumbnail, or vinyl disc fallback
        // Spin clockwise to fast-forward, counter-clockwise to rewind!
        CircularDiscArtwork(
            item = currentItem,
            isPlaying = state.isPlaying,
            positionMs = state.positionMs,
            durationMs = state.durationMs,
            onSeekTo = { playerController.seekTo(it) },
            ringColor = if (isPrivate) AccentVault.copy(alpha = 0.65f) else accent.copy(alpha = 0.55f)
        )

        Spacer(Modifier.weight(1f))

        // XPlayer-style Title Row: Sleep Timer (left) | Title + Artist (center) | Favorite Heart (right)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { showSleepDialog = true }) {
                Icon(
                    imageVector = Icons.Default.Timer,
                    contentDescription = "Sleep Timer",
                    tint = if (state.sleepTimerRemainingMs != null) accent else Color.White.copy(alpha = 0.72f)
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                PingPongScrollingText(
                    text = currentItem?.title ?: "Nothing Playing",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = currentItem?.artist?.ifBlank { null }
                        ?: currentItem?.folderName?.ifBlank { null }
                        ?: "<unknown>",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val favScale by androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (isFavorite) 1.16f else 1.0f,
                animationSpec = androidx.compose.animation.core.spring(
                    dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                    stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
                ),
                label = "favScale"
            )
            IconButton(
                onClick = {
                    if (currentItem != null && currentItem.sourceType != MediaSourceType.NETWORK) {
                        audioView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                        isFavorite = !isFavorite
                        scope.launch { repository.toggleFavorite(currentItem) }
                    }
                }
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (isFavorite) accent else Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.then(
                        Modifier.size((24f * favScale).dp)
                    )
                )
            }
        }

        // Compact Mood / Tags strip right under title
        if (currentItem != null && currentItem.sourceType != MediaSourceType.NETWORK) {
            Spacer(Modifier.height(6.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(itemTags, key = { it.id }) { tag ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(tag.colorHex).copy(alpha = 0.22f))
                            .border(1.dp, Color(tag.colorHex).copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                            .clickable { showTagDialog = true }
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text("#${tag.name}", color = Color(tag.colorHex), style = MaterialTheme.typography.labelSmall)
                    }
                }
                item {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.09f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                            .clickable { showTagDialog = true }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (itemTags.isEmpty()) "+ Mood / Tag" else "+ Tag",
                            color = Color.White.copy(alpha = 0.82f),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Inline Scrubber Row: 00:01  -----o---------  35:55
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatDuration(state.positionMs),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.78f),
                modifier = Modifier.width(46.dp)
            )
            Slider(
                value = state.positionMs.toFloat(),
                onValueChange = { playerController.seekTo(it.toLong()) },
                valueRange = 0f..state.durationMs.coerceAtLeast(1L).toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent,
                    inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                ),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
            )
            Text(
                text = formatDuration(state.durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.78f),
                textAlign = TextAlign.End,
                modifier = Modifier.width(46.dp)
            )
        }

        Spacer(Modifier.height(10.dp))

        // Primary 5-button Transport Row (exact XPlayer layout, modernized controls)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                audioView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                playerController.cycleRepeatMode()
            }) {
                Icon(
                    imageVector = if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                    contentDescription = "Repeat Mode",
                    tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) accent else Color.White.copy(alpha = 0.72f)
                )
            }
            IconButton(onClick = {
                audioView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                playerController.previous()
            }) {
                Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(34.dp))
            }
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.2f))
                    .border(2.dp, accent.copy(alpha = 0.9f), CircleShape)
                    .clickable {
                        audioView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                        playerController.togglePlayPause()
                    },
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.animation.AnimatedContent(
                    targetState = state.isPlaying,
                    transitionSpec = {
                        androidx.compose.animation.ContentTransform(
                            targetContentEnter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(140)) +
                                androidx.compose.animation.scaleIn(initialScale = 0.8f, animationSpec = androidx.compose.animation.core.tween(140)),
                            initialContentExit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(100)) +
                                androidx.compose.animation.scaleOut(targetScale = 0.8f, animationSpec = androidx.compose.animation.core.tween(100))
                        )
                    },
                    label = "audioPlayPause"
                ) { playing ->
                    Icon(
                        imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
            IconButton(onClick = {
                audioView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                playerController.next()
            }) {
                Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(34.dp))
            }
            IconButton(onClick = { showQueueSheet = true }) {
                Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Queue", tint = Color.White.copy(alpha = 0.82f))
            }
        }

        Spacer(Modifier.height(14.dp))

        // Bottom 3-control Row: -10s  |  [ 1.0X ]  |  +10s
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                audioView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                playerController.seekBy(-10_000L)
            }) {
                Icon(Icons.Default.Replay10, contentDescription = "Rewind 10s", tint = Color.White.copy(alpha = 0.82f), modifier = Modifier.size(28.dp))
            }
            val speedShape = RoundedCornerShape(20.dp)
            Box(
                modifier = Modifier
                    .clip(speedShape)
                    .background(if (state.playbackSpeed != 1.0f) accent.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f))
                    .border(1.2.dp, if (state.playbackSpeed != 1.0f) accent else Color.White.copy(alpha = 0.35f), speedShape)
                    .clickable { showSpeedSheet = true }
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text(
                    text = String.format(Locale.US, "%.1fX", state.playbackSpeed),
                    color = if (state.playbackSpeed != 1.0f) accent else Color.White.copy(alpha = 0.92f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            IconButton(onClick = {
                audioView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                playerController.seekBy(10_000L)
            }) {
                Icon(Icons.Default.Forward10, contentDescription = "Forward 10s", tint = Color.White.copy(alpha = 0.82f), modifier = Modifier.size(28.dp))
            }
        }
    }

    if (showEqualizer) {
        EqualizerBottomSheet(
            eqState = eqState,
            controller = playerController.equalizerController,
            onDismiss = { showEqualizer = false }
        )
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

    if (showSpeedSheet) {
        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        ModalBottomSheet(onDismissRequest = { showSpeedSheet = false }, containerColor = SurfaceCard) {
            Column(
                Modifier
                    .navigationBarsPadding()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showQueueSheet) {
        ModalBottomSheet(onDismissRequest = { showQueueSheet = false }, containerColor = SurfaceCard) {
            Column(
                Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text("Up Next (${state.queue.size})", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(8.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.height(340.dp)) {
                    itemsIndexed(state.queue) { idx, item ->
                        val isCurrent = idx == state.currentIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isCurrent) accent.copy(alpha = 0.2f) else SurfaceElevated)
                                .clickable { playerController.jumpToQueueIndex(idx) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.title,
                                    color = if (isCurrent) accent else TextPrimary,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(item.artist ?: item.folderName, color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                            }
                            IconButton(onClick = { playerController.removeFromQueue(idx) }) {
                                Icon(Icons.Default.Close, contentDescription = "Remove", tint = TextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTagDialog && currentItem != null) {
        TagPickerDialog(
            title = if (isPrivate) "Private Tags for ${currentItem.title}" else "Tags for ${currentItem.title}",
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

/**
 * XPlayer-style large circular disc that shows:
 * 1) Custom user-selected cover photo (if set), OR
 * 2) The audio file's embedded cover art, OR
 * 3) The video's frame thumbnail (when playing a video in listen mode), OR
 * 4) A sleek concentric vinyl disc with a center music note when no cover exists.
 *
 * Interactive Turntable Scrubbing:
 * Drag clockwise around the disc to fast-forward, counter-clockwise to rewind (360° = 30s).
 */
@Composable
private fun CircularDiscArtwork(
    item: MediaItemEntity?,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    ringColor: Color
) {
    val context = LocalContext.current
    var discAngle by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubHudText by remember { mutableStateOf<String?>(null) }

    androidx.compose.runtime.LaunchedEffect(item?.id) {
        discAngle = 0f
    }

    val latestPositionMs by androidx.compose.runtime.rememberUpdatedState(positionMs)
    val latestDurationMs by androidx.compose.runtime.rememberUpdatedState(durationMs)
    val latestOnSeekTo by androidx.compose.runtime.rememberUpdatedState(onSeekTo)

    // Gentle vinyl rotation while playing and not being manually spun
    androidx.compose.runtime.LaunchedEffect(item?.id, isPlaying, isScrubbing) {
        if (isPlaying && !isScrubbing) {
            var lastTime = System.nanoTime()
            while (true) {
                androidx.compose.runtime.withFrameNanos { now ->
                    val dtSec = ((now - lastTime) / 1_000_000_000f).coerceIn(0f, 0.1f)
                    lastTime = now
                    discAngle = (discAngle + dtSec * 20f) % 360f
                }
            }
        }
    }

    val customCoverFile = remember(item?.customCoverPath) {
        item?.customCoverPath?.let { File(it) }?.takeIf { it.exists() }
    }

    val model: Any? = remember(item?.id, item?.uri, item?.filePath, item?.mediaType, item?.sourceType, customCoverFile?.absolutePath) {
        when {
            customCoverFile != null -> ImageRequest.Builder(context)
                .data(customCoverFile)
                .memoryCacheKey("disc_custom_${customCoverFile.absolutePath}")
                .build()
            item == null || item.sourceType == MediaSourceType.NETWORK -> null
            item.mediaType == MediaType.AUDIO -> AudioCoverRequest(item.id, item.uri, item.filePath)
            else -> ImageRequest.Builder(context)
                .data(item.filePath?.let { File(it) } ?: item.uri)
                .videoFrameMillis(1_000L)
                .memoryCacheKey("listen_vid_${item.id}_${item.uri}")
                .build()
        }
    }

    Box(
        modifier = Modifier
            .size(272.dp)
            .pointerInput(item?.id) {
                var scrubStartPos = 0L
                var totalDeltaMs = 0L
                var lastPointerAngle = 0f

                detectDragGestures(
                    onDragStart = { startOffset ->
                        isScrubbing = true
                        scrubStartPos = latestPositionMs
                        totalDeltaMs = 0L
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        lastPointerAngle = Math.toDegrees(
                            kotlin.math.atan2((startOffset.y - cy).toDouble(), (startOffset.x - cx).toDouble())
                        ).toFloat()
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val pos = change.position
                        val curAngle = Math.toDegrees(
                            kotlin.math.atan2((pos.y - cy).toDouble(), (pos.x - cx).toDouble())
                        ).toFloat()

                        var deltaDeg = curAngle - lastPointerAngle
                        if (deltaDeg > 180f) deltaDeg -= 360f
                        if (deltaDeg < -180f) deltaDeg += 360f
                        lastPointerAngle = curAngle

                        discAngle = (discAngle + deltaDeg) % 360f
                        // 360° clockwise = +30 seconds, counter-clockwise = -30 seconds
                        val deltaMs = (deltaDeg / 360f * 30_000f).toLong()
                        totalDeltaMs += deltaMs

                        val maxDur = latestDurationMs.coerceAtLeast(0L)
                        val target = (scrubStartPos + totalDeltaMs).coerceIn(0L, maxDur)
                        latestOnSeekTo(target)

                        val prefix = if (totalDeltaMs >= 0L) "» +" else "« -"
                        scrubHudText = "$prefix${formatDuration(kotlin.math.abs(totalDeltaMs))}  •  ${formatDuration(target)}"
                    },
                    onDragEnd = {
                        isScrubbing = false
                        scrubHudText = null
                    },
                    onDragCancel = {
                        isScrubbing = false
                        scrubHudText = null
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        val haloAlpha by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (isPlaying || isScrubbing) 0.24f else 0.06f,
            animationSpec = androidx.compose.animation.core.tween(450),
            label = "discHaloAlpha"
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(ringColor.copy(alpha = haloAlpha), Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .size(258.dp)
                .rotate(discAngle)
                .clip(CircleShape)
                .background(Color(0xFF474948))
                .border(2.5.dp, ringColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (model == null) {
                VinylDiscFallback()
            } else {
                SubcomposeAsyncImage(
                    model = model,
                    contentDescription = item?.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    loading = { VinylDiscFallback() },
                    error = { VinylDiscFallback() }
                )
            }
        }

        // Translucent frosted scrub indicator pill while spinning the disc
        scrubHudText?.let { hud ->
            val hudShape = RoundedCornerShape(24.dp)
            Box(
                modifier = Modifier
                    .clip(hudShape)
                    .background(Color.Black.copy(alpha = 0.76f))
                    .border(1.dp, Color.White.copy(alpha = 0.2f), hudShape)
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            ) {
                Text(
                    text = hud,
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun VinylDiscFallback() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF4A4C4B)),
        contentAlignment = Alignment.Center
    ) {
        // Dark inner vinyl groove ring
        Box(
            modifier = Modifier
                .size(128.dp)
                .clip(CircleShape)
                .background(Color(0xFF333534)),
            contentAlignment = Alignment.Center
        ) {
            // Center disc label circle with music note
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF4A4C4B)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = Color(0xFF333534),
                    modifier = Modifier.size(38.dp)
                )
            }
        }
    }
}

@Composable
private fun PingPongScrollingText(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    fontWeight: FontWeight,
    color: Color,
    modifier: Modifier = Modifier
) {
    val scrollState = androidx.compose.foundation.rememberScrollState()

    androidx.compose.runtime.LaunchedEffect(text, scrollState.maxValue) {
        scrollState.scrollTo(0)
        val maxScroll = scrollState.maxValue
        if (maxScroll > 0) {
            val durationMs = (maxScroll * 18).coerceIn(2_000, 14_000)
            while (true) {
                kotlinx.coroutines.delay(1_400L)
                scrollState.animateScrollTo(
                    value = maxScroll,
                    animationSpec = androidx.compose.animation.core.tween(
                        durationMillis = durationMs,
                        easing = androidx.compose.animation.core.LinearEasing
                    )
                )
                kotlinx.coroutines.delay(1_400L)
                scrollState.animateScrollTo(
                    value = 0,
                    animationSpec = androidx.compose.animation.core.tween(
                        durationMillis = durationMs,
                        easing = androidx.compose.animation.core.LinearEasing
                    )
                )
            }
        }
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.horizontalScroll(scrollState, enabled = false)
        ) {
            Text(
                text = text,
                style = style,
                fontWeight = fontWeight,
                color = color,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

