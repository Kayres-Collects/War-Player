package com.warplayer.app.ui.images

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.warplayer.app.data.local.db.MediaItemEntity
import com.warplayer.app.data.local.db.MediaSourceType
import com.warplayer.app.data.local.db.TagScope
import com.warplayer.app.data.repository.WarPlayerRepository
import com.warplayer.app.ui.components.TagPickerDialog
import com.warplayer.app.ui.components.formatFileSize
import com.warplayer.app.ui.theme.AccentOrange
import com.warplayer.app.ui.theme.AccentVault
import com.warplayer.app.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ImageViewerScreen(
    images: List<MediaItemEntity>,
    initialIndex: Int,
    repository: WarPlayerRepository,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    if (images.isEmpty()) {
        onBack()
        return
    }

    val safeInitial = initialIndex.coerceIn(0, images.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { images.size })
    val scope = rememberCoroutineScope()
    val currentItem = images.getOrNull(pagerState.currentPage) ?: images.first()
    val isPrivate = currentItem.sourceType == MediaSourceType.VAULT_PRIVATE
    val accent = if (isPrivate) AccentVault else AccentOrange
    val tagScope = if (isPrivate) TagScope.PRIVATE else TagScope.PUBLIC

    var showOverlay by remember { mutableStateOf(true) }
    var isCurrentPageZoomed by remember { mutableStateOf(false) }
    var showTagDialog by remember { mutableStateOf(false) }
    var favoriteMap by remember(images) {
        mutableStateOf(images.associate { it.id to it.isFavorite })
    }

    val availableTags by repository.observeTags(tagScope).collectAsState(initial = emptyList())
    val itemTags by remember(currentItem.id, tagScope) {
        repository.observeTagsForMedia(currentItem.id, tagScope)
    }.collectAsState(initial = emptyList())

    LaunchedEffect(pagerState.currentPage) {
        isCurrentPageZoomed = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !isCurrentPageZoomed,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val img = images[page]
            ZoomableImagePage(
                item = img,
                isCurrentPage = page == pagerState.currentPage,
                onZoomChanged = { zoomed ->
                    if (page == pagerState.currentPage) isCurrentPageZoomed = zoomed
                },
                onToggleOverlay = { showOverlay = !showOverlay }
            )
        }

        // Top translucent bar
        AnimatedVisibility(
            visible = showOverlay,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(220)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)))
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (isPrivate) {
                            Icon(Icons.Default.Lock, null, tint = AccentVault, modifier = Modifier.size(14.dp))
                        }
                        Text(
                            text = currentItem.title,
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "${pagerState.currentPage + 1} / ${images.size}",
                        color = Color.White.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                if (currentItem.sourceType != MediaSourceType.NETWORK) {
                    IconButton(onClick = { showTagDialog = true }) {
                        Icon(
                            Icons.AutoMirrored.Filled.Label,
                            contentDescription = "Tags",
                            tint = if (itemTags.isNotEmpty()) accent else Color.White
                        )
                    }
                    val isFav = favoriteMap[currentItem.id] == true
                    IconButton(
                        onClick = {
                            favoriteMap = favoriteMap + (currentItem.id to !isFav)
                            scope.launch { repository.toggleFavorite(currentItem) }
                        }
                    ) {
                        Icon(
                            imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (isFav) accent else Color.White
                        )
                    }
                }
            }
        }

        // Bottom info & tags strip
        AnimatedVisibility(
            visible = showOverlay,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(220)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.74f))))
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (itemTags.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        itemTags.take(5).forEach { tag ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(tag.colorHex).copy(alpha = 0.28f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text("#${tag.name}", color = Color(tag.colorHex), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                val meta = buildList {
                    if (currentItem.folderName.isNotBlank()) add(currentItem.folderName)
                    val sz = formatFileSize(currentItem.sizeBytes)
                    if (sz.isNotEmpty()) add(sz)
                }.joinToString(" • ")
                if (meta.isNotEmpty()) {
                    Text(meta, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    if (showTagDialog) {
        TagPickerDialog(
            title = if (isPrivate) "Private Tags" else "Image Tags",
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
private fun ZoomableImagePage(
    item: MediaItemEntity,
    isCurrentPage: Boolean,
    onZoomChanged: (Boolean) -> Unit,
    onToggleOverlay: () -> Unit
) {
    val context = LocalContext.current
    var scale by remember(item.id) { mutableFloatStateOf(1f) }
    var offset by remember(item.id) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage) {
            scale = 1f
            offset = Offset.Zero
        }
    }

    val model = remember(item.id, item.uri, item.filePath) {
        ImageRequest.Builder(context)
            .data(item.filePath?.let { File(it) }?.takeIf { it.exists() } ?: item.uri)
            .build()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(item.id) {
                detectTapGestures(
                    onTap = { onToggleOverlay() },
                    onDoubleTap = {
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                            onZoomChanged(false)
                        } else {
                            scale = 2.5f
                            onZoomChanged(true)
                        }
                    }
                )
            }
            .pointerInput(item.id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.count { it.pressed }
                        if (pointerCount >= 2 || scale > 1.05f) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val newScale = (scale * zoomChange).coerceIn(1f, 5f)
                            scale = newScale
                            if (newScale > 1.05f) {
                                val maxX = (size.width * (newScale - 1f)) / 2f
                                val maxY = (size.height * (newScale - 1f)) / 2f
                                offset = Offset(
                                    x = (offset.x + panChange.x).coerceIn(-maxX, maxX),
                                    y = (offset.y + panChange.y).coerceIn(-maxY, maxY)
                                )
                                onZoomChanged(true)
                                event.changes.forEach { it.consume() }
                            } else {
                                offset = Offset.Zero
                                onZoomChanged(false)
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        SubcomposeAsyncImage(
            model = model,
            contentDescription = item.title,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
        )
    }
}
