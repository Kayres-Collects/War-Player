package com.warplayer.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import com.warplayer.app.data.local.db.MediaItemEntity
import com.warplayer.app.data.local.db.MediaSourceType
import com.warplayer.app.data.local.db.MediaType
import com.warplayer.app.data.local.db.TagEntity
import com.warplayer.app.player.EqualizerController
import com.warplayer.app.player.EqualizerState
import com.warplayer.app.player.PlaybackUiState
import com.warplayer.app.ui.theme.AccentOrange
import com.warplayer.app.ui.theme.AccentVault
import com.warplayer.app.ui.theme.BorderMedium
import com.warplayer.app.ui.theme.BorderSubtle
import com.warplayer.app.ui.theme.SurfaceCard
import com.warplayer.app.ui.theme.SurfaceElevated
import com.warplayer.app.ui.theme.TextPrimary
import com.warplayer.app.ui.theme.TextSecondary
import java.util.Locale

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        else -> String.format(Locale.US, "%.0f KB", kb)
    }
}

val TagColorPalette = listOf(
    0xFFFF6B2BL,
    0xFF38BDF8L,
    0xFF8B5CF6L,
    0xFF10B981L,
    0xFFEF4444L,
    0xFFF59E0BL,
    0xFFEC4899L,
    0xFF6366F1L
)

/**
 * Renders the true per-track embedded cover art for audio (never shared album_id art)
 * or an actual video frame thumbnail for videos, with a clean fallback icon when absent.
 */
@Composable
fun MediaThumbnail(
    item: MediaItemEntity,
    modifier: Modifier = Modifier,
    iconSize: Dp = 26.dp,
    videoFrameAtMs: Long? = null
) {
    val context = LocalContext.current
    val isPrivate = item.sourceType == MediaSourceType.VAULT_PRIVATE
    val tint = if (isPrivate) AccentVault else AccentOrange
    val fallbackIcon = when (item.mediaType) {
        MediaType.VIDEO -> Icons.Default.Videocam
        MediaType.AUDIO -> Icons.Default.Audiotrack
        MediaType.IMAGE -> Icons.Default.Videocam // replaced by Image below if needed
    }
    val frameMs = (videoFrameAtMs ?: 1_000L).coerceAtLeast(0L)
    val customCoverFile = remember(item.customCoverPath) {
        item.customCoverPath?.let { java.io.File(it) }?.takeIf { it.exists() }
    }

    val model: Any = remember(item.id, item.uri, item.filePath, item.mediaType, frameMs, customCoverFile?.absolutePath) {
        when {
            customCoverFile != null -> ImageRequest.Builder(context)
                .data(customCoverFile)
                .memoryCacheKey("custom_cover_${customCoverFile.absolutePath}")
                .build()
            item.mediaType == MediaType.IMAGE -> ImageRequest.Builder(context)
                .data(item.filePath?.let { java.io.File(it) }?.takeIf { it.exists() } ?: item.uri)
                .memoryCacheKey("img_${item.id}_${item.uri}")
                .build()
            item.mediaType == MediaType.AUDIO -> AudioCoverRequest(mediaId = item.id, uri = item.uri, filePath = item.filePath)
            else -> ImageRequest.Builder(context)
                .data(item.filePath?.let { java.io.File(it) } ?: item.uri)
                .videoFrameMillis(frameMs)
                .memoryCacheKey("vid_thumb_${item.id}_${item.uri}_$frameMs")
                .build()
        }
    }

    Box(
        modifier = modifier.background(SurfaceElevated),
        contentAlignment = Alignment.Center
    ) {
        if (item.sourceType == MediaSourceType.NETWORK && customCoverFile == null) {
            Icon(fallbackIcon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
        } else {
            SubcomposeAsyncImage(
                model = model,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(fallbackIcon, contentDescription = null, tint = tint.copy(alpha = 0.55f), modifier = Modifier.size(iconSize))
                    }
                },
                error = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(fallbackIcon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
                    }
                }
            )
        }
    }
}

/**
 * 54dp x 54dp square folder cover matching the exact size of audio covers.
 * Shows the custom folder cover image if set, otherwise an optional sample media thumbnail or clean folder icon.
 */
@Composable
fun FolderCoverThumbnail(
    customCoverPath: String?,
    fallbackSample: MediaItemEntity? = null,
    accentColor: Color = AccentOrange,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val customFile = remember(customCoverPath) {
        customCoverPath?.let { java.io.File(it) }?.takeIf { it.exists() }
    }

    Box(
        modifier = modifier
            .size(54.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceElevated)
            .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        when {
            customFile != null -> {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(customFile)
                        .memoryCacheKey("folder_cover_${customFile.absolutePath}")
                        .build(),
                    contentDescription = "Folder Cover",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            fallbackSample != null -> {
                MediaThumbnail(item = fallbackSample, modifier = Modifier.fillMaxSize(), iconSize = 24.dp)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Videocam,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
            else -> {
                Icon(
                    imageVector = Icons.Default.Lock.takeIf { accentColor == AccentVault } ?: Icons.Default.Audiotrack,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

@Composable
fun AllFilesAccessPromptDialog(
    onGrantClick: () -> Unit,
    onFallbackClick: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Enable Direct File Move", color = TextPrimary) },
        text = {
            Text(
                "Grant War-Player 'All files access' once so moving videos & audio into your Private Vault happens silently and automatically—without Android asking to 'delete' files every time.",
                color = TextSecondary
            )
        },
        confirmButton = {
            Button(onClick = onGrantClick) { Text("Enable Once") }
        },
        dismissButton = {
            TextButton(onClick = onFallbackClick) { Text("Move Anyway") }
        }
    )
}

/**
 * XPlayer-style Private Folder pill button placed right in the filter chip row of Video and Audio screens.
 */
@Composable
fun PrivateFolderTopButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pillShape = RoundedCornerShape(20.dp)
    Row(
        modifier = modifier
            .clip(pillShape)
            .background(
                Brush.horizontalGradient(
                    listOf(AccentVault.copy(alpha = 0.24f), AccentVault.copy(alpha = 0.14f))
                )
            )
            .border(1.dp, AccentVault.copy(alpha = 0.5f), pillShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Lock,
            contentDescription = label,
            tint = AccentVault,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun MediaItemRow(
    item: MediaItemEntity,
    tags: List<TagEntity>,
    selected: Boolean = false,
    onClick: () -> Unit,
    onThumbnailClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onMenuClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val isPrivate = item.sourceType == MediaSourceType.VAULT_PRIVATE
    val selAccent = if (isPrivate) AccentVault else AccentOrange
    val cardShape = RoundedCornerShape(14.dp)
    val bg by animateColorAsState(
        targetValue = if (selected) selAccent.copy(alpha = 0.18f) else SurfaceCard,
        animationSpec = tween(180),
        label = "rowBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) selAccent.copy(alpha = 0.72f) else BorderSubtle,
        animationSpec = tween(180),
        label = "rowBorder"
    )
    val isVideo = item.mediaType == MediaType.VIDEO

    val handleLongClick: (() -> Unit)? = onLongClick?.let { cb ->
        {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            cb()
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(bg)
            .border(1.dp, borderColor, cardShape)
            .let { mod ->
                if (handleLongClick != null) {
                    mod.combinedClickable(
                        onClick = onClick,
                        onLongClick = handleLongClick
                    )
                } else {
                    mod.clickable(onClick = onClick)
                }
            }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(width = if (isVideo) 110.dp else 54.dp, height = if (isVideo) 64.dp else 54.dp)
                .clip(RoundedCornerShape(10.dp))
                .let { mod ->
                    when {
                        onThumbnailClick != null && handleLongClick != null -> mod.combinedClickable(
                            onClick = onThumbnailClick,
                            onLongClick = handleLongClick
                        )
                        onThumbnailClick != null -> mod.clickable(onClick = onThumbnailClick)
                        else -> mod
                    }
                }
        ) {
            MediaThumbnail(
                item = item,
                modifier = Modifier.fillMaxSize(),
                iconSize = if (isVideo) 28.dp else 24.dp
            )
            if (!selected) {
                if (item.durationMs > 0L && isVideo) {
                    Text(
                        text = formatDuration(item.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .background(Color.Black.copy(alpha = 0.76f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                if (item.lastPositionMs > 2_000L && item.durationMs > 0L) {
                    val frac = (item.lastPositionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { frac },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(3.dp),
                        color = selAccent,
                        trackColor = Color.White.copy(alpha = 0.2f)
                    )
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = selected,
                enter = fadeIn(tween(140)) + scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)),
                exit = fadeOut(tween(120)) + scaleOut(tween(120)),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.48f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(selAccent)
                            .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Selected",
                            tint = Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = if (isVideo) 2 else 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            val subtitle = buildList {
                if (!item.artist.isNullOrBlank()) add(item.artist)
                if (item.durationMs > 0L && !isVideo) add(formatDuration(item.durationMs))
                val sz = formatFileSize(item.sizeBytes)
                if (sz.isNotEmpty()) add(sz)
            }.joinToString(" • ")
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (tags.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    tags.take(3).forEach { tag ->
                        Box(
                            modifier = Modifier
                                .background(Color(tag.colorHex).copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "#${tag.name}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(tag.colorHex)
                            )
                        }
                    }
                    if (tags.size > 3) {
                        Text(
                            text = "+${tags.size - 3}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        if (onMenuClick != null) {
            IconButton(onClick = onMenuClick) {
                Icon(Icons.Default.MoreVert, contentDescription = "Options", tint = TextSecondary)
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun MediaGridCard(
    item: MediaItemEntity,
    tags: List<TagEntity>,
    selected: Boolean = false,
    columns: Int = 2,
    onClick: () -> Unit,
    onThumbnailClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onMenuClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val isPrivate = item.sourceType == MediaSourceType.VAULT_PRIVATE
    val selAccent = if (isPrivate) AccentVault else AccentOrange
    val isCompact = columns >= 3
    val isUltraCompact = columns >= 4
    val cornerRadius = if (isUltraCompact) 10.dp else 14.dp
    val thumbHeight = when {
        columns >= 4 -> 66.dp
        columns == 3 -> 84.dp
        else -> 108.dp
    }
    val cardShape = RoundedCornerShape(cornerRadius)
    val bg by animateColorAsState(
        targetValue = if (selected) selAccent.copy(alpha = 0.18f) else SurfaceCard,
        animationSpec = tween(180),
        label = "gridBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) selAccent.copy(alpha = 0.72f) else BorderSubtle,
        animationSpec = tween(180),
        label = "gridBorder"
    )

    val handleLongClick: (() -> Unit)? = onLongClick?.let { cb ->
        {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            cb()
        }
    }

    Column(
        modifier = modifier
            .clip(cardShape)
            .background(bg)
            .border(1.dp, borderColor, cardShape)
            .let { mod ->
                if (handleLongClick != null) {
                    mod.combinedClickable(onClick = onClick, onLongClick = handleLongClick)
                } else {
                    mod.clickable(onClick = onClick)
                }
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(thumbHeight)
                .clip(RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius))
                .let { mod ->
                    when {
                        onThumbnailClick != null && handleLongClick != null -> mod.combinedClickable(
                            onClick = onThumbnailClick,
                            onLongClick = handleLongClick
                        )
                        onThumbnailClick != null -> mod.clickable(onClick = onThumbnailClick)
                        else -> mod
                    }
                }
        ) {
            MediaThumbnail(
                item = item,
                modifier = Modifier.fillMaxSize(),
                iconSize = if (isUltraCompact) 22.dp else if (isCompact) 28.dp else 34.dp
            )
            if (!selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(if (isUltraCompact) 24.dp else 34.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.58f))))
                )
                if (isUltraCompact && onMenuClick != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(3.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .clickable(onClick = onMenuClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = "Options",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                if (item.durationMs > 0L) {
                    Text(
                        text = formatDuration(item.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(if (isUltraCompact) 3.dp else 6.dp)
                            .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(if (isUltraCompact) 4.dp else 6.dp))
                            .padding(horizontal = if (isUltraCompact) 4.dp else 6.dp, vertical = 1.dp)
                    )
                }
                if (item.lastPositionMs > 2_000L && item.durationMs > 0L) {
                    val frac = (item.lastPositionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { frac },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(2.5.dp),
                        color = selAccent,
                        trackColor = Color.White.copy(alpha = 0.2f)
                    )
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = selected,
                enter = fadeIn(tween(140)) + scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)),
                exit = fadeOut(tween(120)) + scaleOut(tween(120)),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.48f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (isUltraCompact) 24.dp else 30.dp)
                            .clip(CircleShape)
                            .background(selAccent)
                            .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = "Selected",
                            tint = Color.White,
                            modifier = Modifier.size(if (isUltraCompact) 14.dp else 18.dp)
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (isUltraCompact) 5.dp else if (isCompact) 7.dp else 9.dp,
                    end = if (isUltraCompact) 5.dp else 2.dp,
                    top = if (isUltraCompact) 4.dp else 6.dp,
                    bottom = if (isUltraCompact) 5.dp else 7.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = if (isUltraCompact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!isCompact) {
                    val meta = buildList {
                        val sz = formatFileSize(item.sizeBytes)
                        if (sz.isNotEmpty()) add(sz)
                        if (tags.isNotEmpty()) add("#${tags.first().name}")
                    }.joinToString(" • ")
                    if (meta.isNotEmpty()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (onMenuClick != null && !isUltraCompact) {
                IconButton(
                    onClick = onMenuClick,
                    modifier = Modifier.size(if (isCompact) 24.dp else 30.dp)
                ) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "Options",
                        tint = TextSecondary,
                        modifier = Modifier.size(if (isCompact) 15.dp else 18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagPickerDialog(
    title: String,
    availableTags: List<TagEntity>,
    assignedTagIds: Set<Long>,
    onToggleTag: (TagEntity, Boolean) -> Unit,
    onCreateTag: (name: String, colorHex: Long) -> Unit,
    onDismiss: () -> Unit
) {
    var newTagName by remember { mutableStateOf("") }
    var selectedColor by remember { mutableLongStateOf(TagColorPalette.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (availableTags.isEmpty()) {
                    Text("No tags yet. Create your first mood or custom tag below.", color = TextSecondary)
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableTags.forEach { tag ->
                            val isSelected = tag.id in assignedTagIds
                            FilterChip(
                                selected = isSelected,
                                onClick = { onToggleTag(tag, !isSelected) },
                                label = { Text(tag.name) },
                                leadingIcon = if (isSelected) {
                                    { Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }
                                } else null,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(tag.colorHex).copy(alpha = 0.28f),
                                    selectedLabelColor = Color(tag.colorHex)
                                )
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newTagName,
                        onValueChange = { newTagName = it },
                        label = { Text("New tag / mood") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (newTagName.isNotBlank()) {
                                onCreateTag(newTagName.trim(), selectedColor)
                                newTagName = ""
                            }
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Create Tag", tint = AccentOrange)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TagColorPalette.forEach { colorHex ->
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(colorHex))
                                .then(
                                    if (selectedColor == colorHex) Modifier.border(2.dp, Color.White, CircleShape)
                                    else Modifier
                                )
                                .clickable { selectedColor = colorHex }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (newTagName.isNotBlank()) {
                        onCreateTag(newTagName.trim(), selectedColor)
                        newTagName = ""
                    }
                    onDismiss()
                }
            ) { Text("Done", color = AccentOrange) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MiniPlayerBar(
    playbackState: PlaybackUiState,
    onOpenPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val item = playbackState.currentItem ?: return
    val rawProgress = if (playbackState.durationMs > 0L) {
        (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val progress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(220),
        label = "miniProgress"
    )
    val accent = if (item.sourceType == MediaSourceType.VAULT_PRIVATE) AccentVault else AccentOrange
    val barShape = RoundedCornerShape(16.dp)

    val dismissState = androidx.compose.material3.rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == androidx.compose.material3.SwipeToDismissBoxValue.StartToEnd ||
                value == androidx.compose.material3.SwipeToDismissBoxValue.EndToStart
            ) {
                onDismiss()
                true
            } else {
                false
            }
        }
    )

    androidx.compose.material3.SwipeToDismissBox(
        state = dismissState,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        enableDismissFromStartToEnd = true,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Transparent)
            )
        }
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(barShape)
                .border(1.dp, BorderMedium, barShape)
                .clickable(onClick = onOpenPlayer),
            shape = barShape,
            color = SurfaceElevated,
            shadowElevation = 8.dp,
            tonalElevation = 6.dp
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MediaThumbnail(
                        item = item,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp)),
                        iconSize = 22.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.artist ?: if (item.sourceType == MediaSourceType.VAULT_PRIVATE) "Private Vault" else item.folderName,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.18f))
                    ) {
                        AnimatedContent(
                            targetState = playbackState.isPlaying,
                            transitionSpec = {
                                (fadeIn(tween(140)) + scaleIn(initialScale = 0.8f, animationSpec = tween(140))) togetherWith
                                    (fadeOut(tween(100)) + scaleOut(targetScale = 0.8f, animationSpec = tween(100)))
                            },
                            label = "miniPlayPause"
                        ) { playing ->
                            Icon(
                                imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = accent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(2.dp))
                    IconButton(onClick = onNext) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = TextPrimary)
                    }
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp),
                    color = accent,
                    trackColor = Color.White.copy(alpha = 0.1f)
                )
            }
        }
    }
}

/**
 * Horizontal square carousel showing up to the last 5 recently played videos (with last saved still frame)
 * or audio tracks (with embedded cover art), ready to swipe through and tap to resume.
 */
@Composable
fun PickUpWhereYouLeftOffRail(
    items: List<MediaItemEntity>,
    onItemClick: (List<MediaItemEntity>, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Text(
            text = "Pick up where you left off",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = TextSecondary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(items.take(5), key = { _, it -> "recent_${it.id}" }) { idx, media ->
                val frac = if (media.durationMs > 0L) {
                    (media.lastPositionMs.toFloat() / media.durationMs.toFloat()).coerceIn(0f, 1f)
                } else 0f
                val isVideo = media.mediaType == MediaType.VIDEO
                val cardShape = RoundedCornerShape(14.dp)

                Column(
                    modifier = Modifier
                        .width(120.dp)
                        .clip(cardShape)
                        .background(SurfaceCard)
                        .border(1.dp, BorderSubtle, cardShape)
                        .clickable { onItemClick(items, idx) }
                ) {
                    Box(
                        modifier = Modifier
                            .size(120.dp)
                            .clip(if (isVideo) cardShape else RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    ) {
                        MediaThumbnail(
                            item = media,
                            modifier = Modifier.fillMaxSize(),
                            iconSize = 36.dp,
                            videoFrameAtMs = if (isVideo) media.lastPositionMs.coerceAtLeast(1_000L) else null
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(38.dp)
                                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.62f))))
                        )
                        // Subtle frosted corner play pill
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(7.dp)
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.56f))
                                .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Resume",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = formatDuration(media.lastPositionMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(bottom = 6.dp, end = 6.dp)
                                .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                        LinearProgressIndicator(
                            progress = { frac },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(3.dp),
                            color = AccentOrange,
                            trackColor = Color.White.copy(alpha = 0.22f)
                        )
                    }
                    if (!isVideo) {
                        Text(
                            text = media.title,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Shared Add-to-Playlist dialog with inline "+ Create New Playlist" support,
 * usable in Public Video, Public Audio, and Private Vaults.
 */
@Composable
fun AddToPlaylistDialog(
    title: String,
    playlists: List<com.warplayer.app.data.local.db.PlaylistEntity>,
    accentColor: Color = AccentOrange,
    onSelectPlaylist: (com.warplayer.app.data.local.db.PlaylistEntity) -> Unit,
    onCreateAndAdd: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("New playlist name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (newName.isNotBlank()) {
                                onCreateAndAdd(newName.trim())
                                newName = ""
                            }
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Create & Add", tint = accentColor)
                    }
                }
                if (playlists.isEmpty()) {
                    Text("Type a name above and tap + to create your first playlist.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                } else {
                    playlists.forEach { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(SurfaceElevated)
                                .clickable { onSelectPlaylist(pl) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.PlayArrow, null, tint = accentColor, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(pl.name, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = accentColor) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerBottomSheet(
    eqState: EqualizerState,
    controller: EqualizerController,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SurfaceCard) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Equalizer, null, tint = AccentOrange)
                    Spacer(Modifier.width(8.dp))
                    Text("Audio Equalizer", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                }
                Switch(checked = eqState.enabled, onCheckedChange = { controller.setEnabled(it) })
            }

            if (eqState.presets.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(eqState.presets) { idx, name ->
                        FilterChip(
                            selected = eqState.selectedPresetIndex == idx,
                            onClick = { controller.applyPreset(idx) },
                            label = { Text(name) }
                        )
                    }
                }
            }

            if (eqState.bands.isEmpty()) {
                Text(
                    "Start playing audio or video to initialize the device equalizer bands.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            } else {
                eqState.bands.forEach { band ->
                    val label = if (band.centerFreqHz >= 1000) "${band.centerFreqHz / 1000} kHz" else "${band.centerFreqHz} Hz"
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(label, modifier = Modifier.width(64.dp), style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        Slider(
                            value = band.levelMb.toFloat(),
                            onValueChange = { controller.setBandLevel(band.index, it.toInt().toShort()) },
                            valueRange = eqState.minLevelMb.toFloat()..eqState.maxLevelMb.toFloat(),
                            enabled = eqState.enabled,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "${band.levelMb / 100} dB",
                            modifier = Modifier.width(48.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Bass Boost", modifier = Modifier.width(84.dp), style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Slider(
                    value = eqState.bassBoostStrength.toFloat(),
                    onValueChange = { controller.setBassBoost(it.toInt().toShort()) },
                    valueRange = 0f..1000f,
                    enabled = eqState.enabled,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Virtualizer", modifier = Modifier.width(84.dp), style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Slider(
                    value = eqState.virtualizerStrength.toFloat(),
                    onValueChange = { controller.setVirtualizer(it.toInt().toShort()) },
                    valueRange = 0f..1000f,
                    enabled = eqState.enabled,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun SimpleTextInputDialog(
    title: String,
    label: String,
    initialValue: String = "",
    confirmLabel: String = "Save",
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, color = TextPrimary) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = { if (value.isNotBlank()) onConfirm(value.trim()) }) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
