package com.warplayer.app.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Videocam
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.warplayer.app.data.local.db.MediaSourceType
import com.warplayer.app.data.local.db.MediaType
import com.warplayer.app.data.local.db.TagScope
import com.warplayer.app.data.repository.WarPlayerRepository
import com.warplayer.app.player.PlayerController
import com.warplayer.app.ui.components.EqualizerBottomSheet
import com.warplayer.app.ui.components.MediaThumbnail
import com.warplayer.app.ui.components.TagPickerDialog
import com.warplayer.app.ui.components.formatDuration
import com.warplayer.app.ui.theme.AccentOrange
import com.warplayer.app.ui.theme.AccentVault
import com.warplayer.app.ui.theme.BgDark
import com.warplayer.app.ui.theme.SurfaceCard
import com.warplayer.app.ui.theme.SurfaceElevated
import com.warplayer.app.ui.theme.TextPrimary
import com.warplayer.app.ui.theme.TextSecondary
import kotlinx.coroutines.launch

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

    var showEqualizer by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showTagDialog by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.24f), BgDark, BgDark)))
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onCollapse) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Collapse", tint = TextPrimary, modifier = Modifier.size(30.dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isPrivate) {
                        Icon(Icons.Default.Lock, null, tint = AccentVault, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = if (isPrivate) "PRIVATE AUDIO VAULT" else "NOW PLAYING",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = currentItem?.folderName ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (currentItem?.mediaType == MediaType.VIDEO) {
                IconButton(onClick = onSwitchToVideo) {
                    Icon(Icons.Default.Videocam, contentDescription = "Switch to Video", tint = TextPrimary)
                }
            } else {
                IconButton(onClick = { showQueueSheet = true }) {
                    Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Queue", tint = TextPrimary)
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        // Artwork Card (true per-track embedded cover art)
        Box(
            modifier = Modifier
                .size(260.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(SurfaceCard),
            contentAlignment = Alignment.Center
        ) {
            if (currentItem != null) {
                MediaThumbnail(
                    item = currentItem,
                    modifier = Modifier.fillMaxSize(),
                    iconSize = 96.dp
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Audiotrack,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(96.dp)
                )
            }
        }

        Spacer(Modifier.height(22.dp))

        // Title & Artist
        Text(
            text = currentItem?.title ?: "Nothing Playing",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = currentItem?.artist ?: currentItem?.album ?: if (isPrivate) "Private Vault" else "Local Audio",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        // Active mood tags strip + quick tag button
        if (currentItem != null && currentItem.sourceType != MediaSourceType.NETWORK) {
            Spacer(Modifier.height(10.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(itemTags, key = { it.id }) { tag ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(tag.colorHex).copy(alpha = 0.22f))
                            .clickable { showTagDialog = true }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("#${tag.name}", color = Color(tag.colorHex), style = MaterialTheme.typography.labelSmall)
                    }
                }
                item {
                    FilterChip(
                        selected = false,
                        onClick = { showTagDialog = true },
                        label = { Text(if (itemTags.isEmpty()) "+ Mood / Tag" else "+ Tag") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.Label, null, Modifier.size(14.dp)) }
                    )
                }
            }
        }

        Spacer(Modifier.weight(1f))

        // Scrubber
        Slider(
            value = state.positionMs.toFloat(),
            onValueChange = { playerController.seekTo(it.toLong()) },
            valueRange = 0f..state.durationMs.coerceAtLeast(1L).toFloat(),
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
            modifier = Modifier.fillMaxWidth()
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDuration(state.positionMs), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(formatDuration(state.durationMs), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }

        Spacer(Modifier.height(12.dp))

        // Primary Transport Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { playerController.toggleShuffle() }) {
                Icon(
                    Icons.Default.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (state.shuffleEnabled) accent else TextSecondary
                )
            }
            IconButton(onClick = { playerController.previous() }) {
                Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = TextPrimary, modifier = Modifier.size(34.dp))
            }
            IconButton(
                onClick = { playerController.togglePlayPause() },
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(accent)
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = "Play/Pause",
                    tint = Color.White,
                    modifier = Modifier.size(36.dp)
                )
            }
            IconButton(onClick = { playerController.next() }) {
                Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = TextPrimary, modifier = Modifier.size(34.dp))
            }
            IconButton(onClick = { playerController.cycleRepeatMode() }) {
                Icon(
                    imageVector = if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                    contentDescription = "Repeat",
                    tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) accent else TextSecondary
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // Utility Row: Speed, A-B Repeat, Sleep Timer, Equalizer, Queue
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceElevated)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { showSpeedSheet = true }) {
                Icon(Icons.Default.Speed, contentDescription = "Speed", tint = if (state.playbackSpeed != 1.0f) accent else TextPrimary)
            }
            IconButton(onClick = { playerController.toggleAbRepeatPoint() }) {
                Icon(Icons.Default.Repeat, contentDescription = "A-B Repeat", tint = if (state.abRepeatA != null) accent else TextPrimary)
            }
            IconButton(onClick = { showSleepDialog = true }) {
                Icon(Icons.Default.Timer, contentDescription = "Sleep Timer", tint = if (state.sleepTimerRemainingMs != null) accent else TextPrimary)
            }
            IconButton(onClick = { showEqualizer = true }) {
                Icon(Icons.Default.Equalizer, contentDescription = "Equalizer", tint = if (eqState.enabled) accent else TextPrimary)
            }
            IconButton(onClick = { showQueueSheet = true }) {
                Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Queue", tint = TextPrimary)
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

    if (showQueueSheet) {
        ModalBottomSheet(onDismissRequest = { showQueueSheet = false }, containerColor = SurfaceCard) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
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
