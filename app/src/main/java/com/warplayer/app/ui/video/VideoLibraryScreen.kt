package com.warplayer.app.ui.video

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.warplayer.app.data.local.db.MediaItemEntity
import com.warplayer.app.data.local.db.MediaType
import com.warplayer.app.data.local.db.TagScope
import com.warplayer.app.data.repository.WarPlayerRepository
import com.warplayer.app.ui.components.MediaItemRow
import com.warplayer.app.ui.components.MediaThumbnail
import com.warplayer.app.ui.components.PrivateFolderTopButton
import com.warplayer.app.ui.components.TagPickerDialog
import com.warplayer.app.ui.components.formatDuration
import com.warplayer.app.ui.components.formatFileSize
import com.warplayer.app.ui.theme.AccentOrange
import com.warplayer.app.ui.theme.AccentVault
import com.warplayer.app.ui.theme.BgDark
import com.warplayer.app.ui.theme.SurfaceCard
import com.warplayer.app.ui.theme.SurfaceDark
import com.warplayer.app.ui.theme.TextPrimary
import com.warplayer.app.ui.theme.TextSecondary
import kotlinx.coroutines.launch

private enum class VideoSort(val label: String) {
    DATE("Newest"),
    NAME("Name"),
    DURATION("Duration"),
    SIZE("Size")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoLibraryScreen(
    repository: WarPlayerRepository,
    onPlayVideo: (List<MediaItemEntity>, Int, Boolean) -> Unit,
    onOpenPrivateVideos: () -> Unit,
    onRefresh: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val videos by repository.observePublicVideos().collectAsState(initial = emptyList())
    val recent by repository.observeRecentlyPlayedPublic().collectAsState(initial = emptyList())
    val publicTags by repository.observeTags(TagScope.PUBLIC).collectAsState(initial = emptyList())
    val allCrossRefs by repository.observeAllTagCrossRefs().collectAsState(initial = emptyList())

    var viewByFolders by remember { mutableStateOf(true) }
    var openedFolder by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var sortBy by remember { mutableStateOf(VideoSort.DATE) }
    var showSortMenu by remember { mutableStateOf(false) }

    var actionItem by remember { mutableStateOf<MediaItemEntity?>(null) }
    var tagEditingItem by remember { mutableStateOf<MediaItemEntity?>(null) }

    BackHandler(enabled = openedFolder != null) {
        openedFolder = null
    }

    val tagsByMediaId = remember(publicTags, allCrossRefs) {
        val map = publicTags.associateBy { it.id }
        allCrossRefs.groupBy({ it.mediaId }, { map[it.tagId] }).mapValues { it.value.filterNotNull() }
    }

    val filteredSorted = remember(videos, searchQuery, sortBy) {
        val base = if (searchQuery.isBlank()) videos else {
            val q = searchQuery.trim().lowercase()
            videos.filter { it.title.lowercase().contains(q) || it.folderName.lowercase().contains(q) }
        }
        when (sortBy) {
            VideoSort.DATE -> base.sortedByDescending { it.dateAddedSec }
            VideoSort.NAME -> base.sortedBy { it.title.lowercase() }
            VideoSort.DURATION -> base.sortedByDescending { it.durationMs }
            VideoSort.SIZE -> base.sortedByDescending { it.sizeBytes }
        }
    }

    val folderGroups = remember(filteredSorted) {
        filteredSorted.groupBy { it.folderName }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
    ) {
        TopAppBar(
            title = {
                Text(
                    text = openedFolder ?: "Videos",
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            navigationIcon = {
                if (openedFolder != null) {
                    IconButton(onClick = { openedFolder = null }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                }
            },
            actions = {
                PrivateFolderTopButton(
                    label = "Private",
                    onClick = onOpenPrivateVideos,
                    modifier = Modifier.padding(end = 4.dp)
                )
                IconButton(onClick = { showSearch = !showSearch }) {
                    Icon(Icons.Default.Search, contentDescription = "Search", tint = TextPrimary)
                }
                Box {
                    IconButton(onClick = { showSortMenu = true }) {
                        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort", tint = TextPrimary)
                    }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        VideoSort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                onClick = {
                                    sortBy = option
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = TextPrimary)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceDark)
        )

        if (showSearch) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search videos or folders...") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }

        if (openedFolder == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = viewByFolders,
                    onClick = { viewByFolders = true },
                    label = { Text("Folders (${folderGroups.size})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AccentOrange.copy(alpha = 0.22f),
                        selectedLabelColor = AccentOrange
                    )
                )
                FilterChip(
                    selected = !viewByFolders,
                    onClick = { viewByFolders = false },
                    label = { Text("All Videos (${filteredSorted.size})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AccentOrange.copy(alpha = 0.22f),
                        selectedLabelColor = AccentOrange
                    )
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val recentVideos = recent.filter { it.mediaType == MediaType.VIDEO }
            if (openedFolder == null && recentVideos.isNotEmpty() && searchQuery.isBlank()) {
                item {
                    Text(
                        "Continue Watching",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = TextSecondary,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        itemsIndexed(recentVideos) { idx, vid ->
                            val frac = if (vid.durationMs > 0L) {
                                (vid.lastPositionMs.toFloat() / vid.durationMs.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            Column(
                                modifier = Modifier
                                    .width(156.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SurfaceCard)
                                    .clickable { onPlayVideo(recentVideos, idx, false) }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(86.dp)
                                ) {
                                    MediaThumbnail(item = vid, modifier = Modifier.fillMaxSize())
                                    Text(
                                        text = formatDuration(vid.durationMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(4.dp)
                                            .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                    LinearProgressIndicator(
                                        progress = { frac },
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .height(3.dp),
                                        color = AccentOrange,
                                        trackColor = Color.White.copy(alpha = 0.25f)
                                    )
                                }
                                Text(
                                    vid.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = TextPrimary,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }

            if (openedFolder != null) {
                val folderVideos = folderGroups[openedFolder].orEmpty()
                itemsIndexed(folderVideos, key = { _, it -> it.id }) { idx, item ->
                    MediaItemRow(
                        item = item,
                        tags = tagsByMediaId[item.id].orEmpty(),
                        onClick = { onPlayVideo(folderVideos, idx, false) },
                        onMenuClick = { actionItem = item }
                    )
                }
            } else if (viewByFolders) {
                if (folderGroups.isEmpty()) {
                    item { EmptyVideoPlaceholder() }
                } else {
                    items(folderGroups.entries.toList(), key = { it.key }) { (folderName, list) ->
                        val totalSize = list.sumOf { it.sizeBytes }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceCard)
                                .clickable { openedFolder = folderName }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // XPlayer-style folder preview tile with first video frame + folder badge
                            Box(
                                modifier = Modifier
                                    .size(width = 76.dp, height = 56.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            ) {
                                list.firstOrNull()?.let { sample ->
                                    MediaThumbnail(item = sample, modifier = Modifier.fillMaxSize())
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(4.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color.Black.copy(alpha = 0.72f))
                                        .padding(3.dp)
                                ) {
                                    Icon(Icons.Default.Folder, contentDescription = null, tint = AccentOrange, modifier = Modifier.size(14.dp))
                                }
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(folderName, color = TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(2.dp))
                                val sizeStr = formatFileSize(totalSize)
                                Text(
                                    text = if (sizeStr.isNotEmpty()) "${list.size} videos • $sizeStr" else "${list.size} videos",
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            } else {
                if (filteredSorted.isEmpty()) {
                    item { EmptyVideoPlaceholder() }
                } else {
                    itemsIndexed(filteredSorted, key = { _, it -> it.id }) { idx, item ->
                        MediaItemRow(
                            item = item,
                            tags = tagsByMediaId[item.id].orEmpty(),
                            onClick = { onPlayVideo(filteredSorted, idx, false) },
                            onMenuClick = { actionItem = item }
                        )
                    }
                }
            }
        }
    }

    actionItem?.let { item ->
        ModalBottomSheet(onDismissRequest = { actionItem = null }, containerColor = SurfaceCard) {
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                SheetActionRow(Icons.Default.PlayArrow, "Play Video", AccentOrange) {
                    actionItem = null
                    onPlayVideo(listOf(item), 0, false)
                }
                SheetActionRow(Icons.Default.Headphones, "Play as Background Audio", AccentOrange) {
                    actionItem = null
                    onPlayVideo(listOf(item), 0, true)
                }
                SheetActionRow(Icons.AutoMirrored.Filled.Label, "Edit Mood / Tags", AccentOrange) {
                    actionItem = null
                    tagEditingItem = item
                }
                SheetActionRow(Icons.Default.Lock, "Move to Private Video Vault", AccentVault) {
                    actionItem = null
                    scope.launch {
                        val res = repository.movePublicItemToVault(item, targetVaultFolderId = null, deleteOriginal = true)
                        onShowMessage(
                            if (res.isSuccess) "Moved '${item.title}' to Private Videos"
                            else "Failed to move to vault: ${res.exceptionOrNull()?.message}"
                        )
                    }
                }
            }
        }
    }

    tagEditingItem?.let { item ->
        val assigned = tagsByMediaId[item.id].orEmpty().map { it.id }.toSet()
        TagPickerDialog(
            title = "Tags for ${item.title}",
            availableTags = publicTags,
            assignedTagIds = assigned,
            onToggleTag = { tag, add ->
                scope.launch {
                    if (add) repository.assignTagToMedia(listOf(item.id), tag.id)
                    else repository.removeTagFromMedia(item.id, tag.id)
                }
            },
            onCreateTag = { name, color ->
                scope.launch {
                    val id = repository.createTag(name, color, TagScope.PUBLIC)
                    if (id > 0) repository.assignTagToMedia(listOf(item.id), id)
                }
            },
            onDismiss = { tagEditingItem = null }
        )
    }
}

@Composable
private fun EmptyVideoPlaceholder() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.VideoLibrary, null, tint = TextSecondary, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(12.dp))
        Text("No videos found", color = TextPrimary, fontWeight = FontWeight.SemiBold)
        Text("Grant storage permission or tap Refresh to scan your device.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun SheetActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint)
        Spacer(Modifier.width(16.dp))
        Text(label, color = TextPrimary, style = MaterialTheme.typography.bodyLarge)
    }
}
