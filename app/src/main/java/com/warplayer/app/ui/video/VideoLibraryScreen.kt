package com.warplayer.app.ui.video

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.warplayer.app.data.local.db.PlaylistEntity
import com.warplayer.app.data.local.db.TagScope
import com.warplayer.app.data.repository.WarPlayerRepository
import com.warplayer.app.ui.components.AddToPlaylistDialog
import com.warplayer.app.ui.components.MediaItemRow
import com.warplayer.app.ui.components.MediaThumbnail
import com.warplayer.app.ui.components.PickUpWhereYouLeftOffRail
import com.warplayer.app.ui.components.PrivateFolderTopButton
import com.warplayer.app.ui.components.SimpleTextInputDialog
import com.warplayer.app.ui.components.TagPickerDialog
import com.warplayer.app.ui.components.formatFileSize
import com.warplayer.app.ui.theme.AccentOrange
import com.warplayer.app.ui.theme.AccentVault
import com.warplayer.app.ui.theme.BgDark
import com.warplayer.app.ui.theme.DangerRed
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

private enum class VideoSubTab(val label: String) {
    FOLDERS("Folders"),
    ALL("All Videos"),
    PLAYLISTS("Playlists")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoLibraryScreen(
    repository: WarPlayerRepository,
    onPlayVideo: (List<MediaItemEntity>, Int, Boolean) -> Unit,
    onOpenPrivateVideos: () -> Unit,
    onRefresh: suspend () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val videos by repository.observePublicVideos().collectAsState(initial = emptyList())
    val recentVideos by repository.observeRecentlyPlayedPublicByType(MediaType.VIDEO).collectAsState(initial = emptyList())
    val publicTags by repository.observeTags(TagScope.PUBLIC).collectAsState(initial = emptyList())
    val allCrossRefs by repository.observeAllTagCrossRefs().collectAsState(initial = emptyList())
    val allPublicPlaylists by repository.observePlaylists(TagScope.PUBLIC).collectAsState(initial = emptyList())
    val folderCovers by repository.observeFolderCovers().collectAsState(initial = emptyList())
    val folderCoverMap = remember(folderCovers) { folderCovers.associate { it.folderKey to it.coverPath } }

    val videoPlaylists = remember(allPublicPlaylists) {
        allPublicPlaylists.filter { it.mediaType == null || it.mediaType == MediaType.VIDEO }
    }

    var activeTab by remember { mutableStateOf(VideoSubTab.FOLDERS) }
    var openedFolder by remember { mutableStateOf<String?>(null) }
    var openedPlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var sortBy by remember { mutableStateOf(VideoSort.DATE) }
    var showSortMenu by remember { mutableStateOf(false) }
    val screenContext = androidx.compose.ui.platform.LocalContext.current
    var isRefreshing by remember { mutableStateOf(false) }
    var videoColumns by remember { mutableStateOf(com.warplayer.app.ui.components.UiPreferences.getPublicVideoColumns(screenContext)) }
    var showViewMenu by remember { mutableStateOf(false) }

    // Multi-select state (tap cover/thumbnail to select, long-press to open Group Actions)
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var showGroupActionsSheet by remember { mutableStateOf(false) }
    var showGroupDeleteConfirm by remember { mutableStateOf(false) }
    var showGroupTagDialog by remember { mutableStateOf(false) }
    var showGroupPlaylistDialog by remember { mutableStateOf(false) }

    var actionItem by remember { mutableStateOf<MediaItemEntity?>(null) }
    var tagEditingItem by remember { mutableStateOf<MediaItemEntity?>(null) }
    var addToPlaylistItem by remember { mutableStateOf<MediaItemEntity?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var coverTargetItem by remember { mutableStateOf<MediaItemEntity?>(null) }
    var folderMenuTarget by remember { mutableStateOf<String?>(null) }
    var folderCoverTargetKey by remember { mutableStateOf<String?>(null) }
    var pendingFolderCrop by remember { mutableStateOf<Pair<String, Uri>?>(null) }
    var pendingItemCrop by remember { mutableStateOf<Pair<MediaItemEntity, Uri>?>(null) }
    var pendingDeleteItems by remember { mutableStateOf<List<MediaItemEntity>>(emptyList()) }
    var pendingDeleteWasVaultMove by remember { mutableStateOf(false) }
    var pendingAllFilesMoveItems by remember { mutableStateOf<List<MediaItemEntity>>(emptyList()) }

    val folderCoverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val key = folderCoverTargetKey
        folderCoverTargetKey = null
        if (uri != null && key != null) {
            pendingFolderCrop = key to uri
        }
    }

    val systemDeleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val items = pendingDeleteItems
        val wasVaultMove = pendingDeleteWasVaultMove
        pendingDeleteItems = emptyList()
        if (result.resultCode == android.app.Activity.RESULT_OK && items.isNotEmpty()) {
            scope.launch {
                repository.removePublicIdsFromDb(items.map { it.id })
                onShowMessage(
                    if (wasVaultMove) "Moved ${items.size} video(s) to Private Videos"
                    else "Deleted ${items.size} video(s)"
                )
            }
        } else if (wasVaultMove && items.isNotEmpty()) {
            onShowMessage("Copied to Private Videos (originals kept in public folder)")
        }
    }

    fun requestPublicDeletion(items: List<MediaItemEntity>, wasVaultMove: Boolean) {
        if (items.isEmpty()) return
        val sender = repository.createPublicDeleteIntentSender(items.map { Uri.parse(it.uri) })
        if (sender != null) {
            pendingDeleteItems = items
            pendingDeleteWasVaultMove = wasVaultMove
            systemDeleteLauncher.launch(androidx.activity.result.IntentSenderRequest.Builder(sender).build())
        } else {
            scope.launch {
                val n = repository.deletePublicItems(items)
                onShowMessage(
                    if (wasVaultMove) "Moved $n video(s) to Private Videos"
                    else "Deleted $n video(s)"
                )
            }
        }
    }

    fun executeVaultMove(items: List<MediaItemEntity>) {
        scope.launch {
            val (moved, pendingOriginals) = repository.movePublicItemsToVault(items, targetVaultFolderId = null)
            if (pendingOriginals.isNotEmpty()) {
                requestPublicDeletion(pendingOriginals, wasVaultMove = true)
            } else if (moved > 0) {
                onShowMessage("Moved $moved video(s) to Private Videos")
            } else {
                onShowMessage("Failed to move to Private Videos")
            }
        }
    }

    fun startVaultMove(items: List<MediaItemEntity>) {
        if (items.isEmpty()) return
        if (!repository.hasAllFilesAccess()) {
            pendingAllFilesMoveItems = items
        } else {
            executeVaultMove(items)
        }
    }

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val target = coverTargetItem
        coverTargetItem = null
        if (uri != null && target != null) {
            pendingItemCrop = target to uri
        }
    }

    BackHandler(enabled = selectedIds.isNotEmpty() || openedFolder != null || openedPlaylist != null) {
        when {
            selectedIds.isNotEmpty() -> selectedIds = emptySet()
            else -> {
                openedFolder = null
                openedPlaylist = null
            }
        }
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

    val playlistMedia by remember(openedPlaylist?.id) {
        openedPlaylist?.let { repository.observePlaylistMedia(it.id) }
            ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    val visibleVideos = remember(openedPlaylist, openedFolder, activeTab, playlistMedia, folderGroups, filteredSorted) {
        when {
            openedPlaylist != null -> playlistMedia
            openedFolder != null -> folderGroups[openedFolder].orEmpty()
            activeTab == VideoSubTab.ALL -> filteredSorted
            else -> emptyList()
        }
    }

    val selectedItems = remember(videos, selectedIds) {
        videos.filter { it.id in selectedIds }
    }

    fun toggleSelect(id: String) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
    ) {
        TopAppBar(
            title = {
                Text(
                    text = when {
                        selectedIds.isNotEmpty() -> "${selectedIds.size} selected"
                        openedPlaylist != null -> openedPlaylist!!.name
                        openedFolder != null -> openedFolder!!
                        else -> "Videos"
                    },
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            navigationIcon = {
                when {
                    selectedIds.isNotEmpty() -> {
                        IconButton(onClick = { selectedIds = emptySet() }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear Selection", tint = TextPrimary)
                        }
                    }
                    openedFolder != null || openedPlaylist != null -> {
                        IconButton(onClick = {
                            openedFolder = null
                            openedPlaylist = null
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                        }
                    }
                }
            },
            actions = {
                if (selectedIds.isNotEmpty()) {
                    if (visibleVideos.isNotEmpty()) {
                        val allVisibleSelected = visibleVideos.all { it.id in selectedIds }
                        TextButton(
                            onClick = {
                                selectedIds = if (allVisibleSelected) {
                                    emptySet()
                                } else {
                                    visibleVideos.map { it.id }.toSet()
                                }
                            }
                        ) {
                            Text(
                                text = if (allVisibleSelected) "Clear" else "Select All",
                                color = AccentOrange,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    IconButton(onClick = { showGroupActionsSheet = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Group Actions", tint = AccentOrange)
                    }
                } else {
                    if (openedFolder != null || openedPlaylist != null || activeTab == VideoSubTab.ALL) {
                        Box {
                            IconButton(onClick = { showViewMenu = true }) {
                                Icon(
                                    imageVector = if (videoColumns > 1) Icons.Default.GridView else Icons.AutoMirrored.Filled.ViewList,
                                    contentDescription = "View Layout",
                                    tint = if (videoColumns > 1) AccentOrange else TextPrimary
                                )
                            }
                            DropdownMenu(expanded = showViewMenu, onDismissRequest = { showViewMenu = false }) {
                                listOf(
                                    1 to "List View",
                                    2 to "Grid (2 across)",
                                    3 to "Grid (3 across)",
                                    4 to "Grid (4 across)"
                                ).forEach { (cols, label) ->
                                    val isCurrent = videoColumns == cols
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = label,
                                                color = if (isCurrent) AccentOrange else TextPrimary,
                                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (cols == 1) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                                                contentDescription = null,
                                                tint = if (isCurrent) AccentOrange else TextSecondary
                                            )
                                        },
                                        onClick = {
                                            videoColumns = cols
                                            com.warplayer.app.ui.components.UiPreferences.setPublicVideoColumns(screenContext, cols)
                                            showViewMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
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
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceDark)
        )

        androidx.compose.animation.AnimatedVisibility(
            visible = showSearch && selectedIds.isEmpty(),
            enter = androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(200)) +
                androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180)),
            exit = androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(180)) +
                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(140))
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search videos or folders...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextSecondary) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear", tint = TextSecondary)
                        }
                    }
                },
                shape = RoundedCornerShape(24.dp),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }

        if (openedFolder == null && openedPlaylist == null) {
            val pillShape = RoundedCornerShape(20.dp)
            androidx.compose.foundation.lazy.LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    FilterChip(
                        selected = activeTab == VideoSubTab.FOLDERS,
                        onClick = { activeTab = VideoSubTab.FOLDERS },
                        label = { Text("Folders (${folderGroups.size})") },
                        shape = pillShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AccentOrange.copy(alpha = 0.22f),
                            selectedLabelColor = AccentOrange
                        )
                    )
                }
                item {
                    FilterChip(
                        selected = activeTab == VideoSubTab.ALL,
                        onClick = { activeTab = VideoSubTab.ALL },
                        label = { Text("All (${filteredSorted.size})") },
                        shape = pillShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AccentOrange.copy(alpha = 0.22f),
                            selectedLabelColor = AccentOrange
                        )
                    )
                }
                item {
                    FilterChip(
                        selected = activeTab == VideoSubTab.PLAYLISTS,
                        onClick = { activeTab = VideoSubTab.PLAYLISTS },
                        label = { Text("Playlists") },
                        shape = pillShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AccentOrange.copy(alpha = 0.22f),
                            selectedLabelColor = AccentOrange
                        )
                    )
                }
                item {
                    PrivateFolderTopButton(
                        label = "Private",
                        onClick = onOpenPrivateVideos
                    )
                }
            }
            androidx.compose.material3.HorizontalDivider(
                thickness = 1.dp,
                color = com.warplayer.app.ui.theme.BorderSubtle
            )
        }

        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                scope.launch {
                    isRefreshing = true
                    onRefresh()
                    kotlinx.coroutines.delay(450L)
                    isRefreshing = false
                }
            },
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (openedFolder == null && openedPlaylist == null && recentVideos.isNotEmpty() && searchQuery.isBlank() && activeTab != VideoSubTab.PLAYLISTS) {
                    item(key = "pickup_video_rail") {
                        PickUpWhereYouLeftOffRail(
                            items = recentVideos,
                            onItemClick = { list, idx -> onPlayVideo(list, idx, false) }
                        )
                    }
                }
            when {
                openedPlaylist != null -> {
                    if (playlistMedia.isEmpty()) {
                        item {
                            Text("Playlist is empty. Tap the 3-dot menu on any video to add it here.", color = TextSecondary)
                        }
                    } else if (videoColumns > 1) {
                        val gridSpacing = if (videoColumns >= 4) 6.dp else 8.dp
                        items(playlistMedia.chunked(videoColumns), key = { row -> "grid_pl_${videoColumns}_${row.first().id}" }) { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(gridSpacing)
                            ) {
                                rowItems.forEach { item ->
                                    val idx = playlistMedia.indexOf(item)
                                    com.warplayer.app.ui.components.MediaGridCard(
                                        item = item,
                                        tags = tagsByMediaId[item.id].orEmpty(),
                                        selected = item.id in selectedIds,
                                        columns = videoColumns,
                                        onClick = {
                                            if (selectedIds.isNotEmpty()) toggleSelect(item.id)
                                            else onPlayVideo(playlistMedia, idx, false)
                                        },
                                        onThumbnailClick = { toggleSelect(item.id) },
                                        onLongClick = {
                                            if (item.id !in selectedIds) selectedIds = selectedIds + item.id
                                            showGroupActionsSheet = true
                                        },
                                        onMenuClick = { actionItem = item },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(videoColumns - rowItems.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    } else {
                        itemsIndexed(playlistMedia, key = { _, it -> it.id }) { idx, item ->
                            MediaItemRow(
                                item = item,
                                tags = tagsByMediaId[item.id].orEmpty(),
                                selected = item.id in selectedIds,
                                onClick = {
                                    if (selectedIds.isNotEmpty()) toggleSelect(item.id)
                                    else onPlayVideo(playlistMedia, idx, false)
                                },
                                onThumbnailClick = { toggleSelect(item.id) },
                                onLongClick = {
                                    if (item.id !in selectedIds) selectedIds = selectedIds + item.id
                                    showGroupActionsSheet = true
                                },
                                onMenuClick = { actionItem = item }
                            )
                        }
                    }
                }
                openedFolder != null -> {
                    val folderVideos = folderGroups[openedFolder].orEmpty()
                    if (videoColumns > 1) {
                        val gridSpacing = if (videoColumns >= 4) 6.dp else 8.dp
                        items(folderVideos.chunked(videoColumns), key = { row -> "grid_f_${videoColumns}_${row.first().id}" }) { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(gridSpacing)
                            ) {
                                rowItems.forEach { item ->
                                    val idx = folderVideos.indexOf(item)
                                    com.warplayer.app.ui.components.MediaGridCard(
                                        item = item,
                                        tags = tagsByMediaId[item.id].orEmpty(),
                                        selected = item.id in selectedIds,
                                        columns = videoColumns,
                                        onClick = {
                                            if (selectedIds.isNotEmpty()) toggleSelect(item.id)
                                            else onPlayVideo(folderVideos, idx, false)
                                        },
                                        onThumbnailClick = { toggleSelect(item.id) },
                                        onLongClick = {
                                            if (item.id !in selectedIds) selectedIds = selectedIds + item.id
                                            showGroupActionsSheet = true
                                        },
                                        onMenuClick = { actionItem = item },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(videoColumns - rowItems.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    } else {
                        itemsIndexed(folderVideos, key = { _, it -> it.id }) { idx, item ->
                            MediaItemRow(
                                item = item,
                                tags = tagsByMediaId[item.id].orEmpty(),
                                selected = item.id in selectedIds,
                                onClick = {
                                    if (selectedIds.isNotEmpty()) toggleSelect(item.id)
                                    else onPlayVideo(folderVideos, idx, false)
                                },
                                onThumbnailClick = { toggleSelect(item.id) },
                                onLongClick = {
                                    if (item.id !in selectedIds) selectedIds = selectedIds + item.id
                                    showGroupActionsSheet = true
                                },
                                onMenuClick = { actionItem = item }
                            )
                        }
                    }
                }
                activeTab == VideoSubTab.PLAYLISTS -> {
                    item {
                        Button(
                            onClick = { showCreatePlaylist = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Add, null)
                            Spacer(Modifier.width(8.dp))
                            Text("New Video Playlist")
                        }
                    }
                    items(videoPlaylists, key = { it.id }) { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceCard)
                                .clickable { openedPlaylist = pl }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Filled.QueueMusic, null, tint = AccentOrange, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(pl.name, color = TextPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            IconButton(onClick = { scope.launch { repository.deletePlaylist(pl) } }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete Playlist", tint = DangerRed)
                            }
                        }
                    }
                }
                activeTab == VideoSubTab.FOLDERS -> {
                    if (folderGroups.isEmpty()) {
                        item { EmptyVideoPlaceholder() }
                    } else {
                        items(folderGroups.entries.toList(), key = { it.key }) { (folderName, list) ->
                            val totalSize = list.sumOf { it.sizeBytes }
                            val folderKey = "pub_v_$folderName"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SurfaceCard)
                                    .clickable { openedFolder = folderName }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                com.warplayer.app.ui.components.FolderCoverThumbnail(
                                    customCoverPath = folderCoverMap[folderKey],
                                    fallbackSample = list.firstOrNull(),
                                    accentColor = AccentOrange
                                )
                                Spacer(Modifier.width(12.dp))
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
                                IconButton(onClick = { folderMenuTarget = folderName }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Folder Options", tint = TextSecondary)
                                }
                            }
                        }
                    }
                }
                else -> {
                    if (filteredSorted.isEmpty()) {
                        item { EmptyVideoPlaceholder() }
                    } else if (videoColumns > 1) {
                        val gridSpacing = if (videoColumns >= 4) 6.dp else 8.dp
                        items(filteredSorted.chunked(videoColumns), key = { row -> "grid_all_${videoColumns}_${row.first().id}" }) { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(gridSpacing)
                            ) {
                                rowItems.forEach { item ->
                                    val idx = filteredSorted.indexOf(item)
                                    com.warplayer.app.ui.components.MediaGridCard(
                                        item = item,
                                        tags = tagsByMediaId[item.id].orEmpty(),
                                        selected = item.id in selectedIds,
                                        columns = videoColumns,
                                        onClick = {
                                            if (selectedIds.isNotEmpty()) toggleSelect(item.id)
                                            else onPlayVideo(filteredSorted, idx, false)
                                        },
                                        onThumbnailClick = { toggleSelect(item.id) },
                                        onLongClick = {
                                            if (item.id !in selectedIds) selectedIds = selectedIds + item.id
                                            showGroupActionsSheet = true
                                        },
                                        onMenuClick = { actionItem = item },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(videoColumns - rowItems.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    } else {
                        itemsIndexed(filteredSorted, key = { _, it -> it.id }) { idx, item ->
                            MediaItemRow(
                                item = item,
                                tags = tagsByMediaId[item.id].orEmpty(),
                                selected = item.id in selectedIds,
                                onClick = {
                                    if (selectedIds.isNotEmpty()) toggleSelect(item.id)
                                    else onPlayVideo(filteredSorted, idx, false)
                                },
                                onThumbnailClick = { toggleSelect(item.id) },
                                onLongClick = {
                                    if (item.id !in selectedIds) selectedIds = selectedIds + item.id
                                    showGroupActionsSheet = true
                                },
                                onMenuClick = { actionItem = item }
                            )
                        }
                    }
                }
            }
            }
        }
    }

    // Group Actions Bottom Sheet (Long-press on any selected item or top-bar menu)
    if (showGroupActionsSheet && selectedItems.isNotEmpty()) {
        ModalBottomSheet(onDismissRequest = { showGroupActionsSheet = false }, containerColor = SurfaceCard) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    "${selectedItems.size} Videos Selected",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                SheetActionRow(Icons.Default.PlayArrow, "Play Selected (${selectedItems.size})", AccentOrange) {
                    val toPlay = selectedItems
                    showGroupActionsSheet = false
                    selectedIds = emptySet()
                    onPlayVideo(toPlay, 0, false)
                }
                SheetActionRow(Icons.Default.Lock, "Move All to Private Video Vault", AccentVault) {
                    val toMove = selectedItems
                    showGroupActionsSheet = false
                    selectedIds = emptySet()
                    startVaultMove(toMove)
                }
                SheetActionRow(Icons.AutoMirrored.Filled.PlaylistAdd, "Add Selected to Playlist", AccentOrange) {
                    showGroupActionsSheet = false
                    showGroupPlaylistDialog = true
                }
                SheetActionRow(Icons.AutoMirrored.Filled.Label, "Tag Selected", AccentOrange) {
                    showGroupActionsSheet = false
                    showGroupTagDialog = true
                }
                SheetActionRow(Icons.Default.Delete, "Delete Selected (${selectedItems.size})", DangerRed) {
                    showGroupActionsSheet = false
                    showGroupDeleteConfirm = true
                }
            }
        }
    }

    if (showGroupDeleteConfirm && selectedItems.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showGroupDeleteConfirm = false },
            title = { Text("Delete ${selectedItems.size} Video(s)?", color = TextPrimary) },
            text = { Text("This will permanently remove the selected video files from your device.", color = TextSecondary) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                    onClick = {
                        val toDelete = selectedItems
                        showGroupDeleteConfirm = false
                        selectedIds = emptySet()
                        requestPublicDeletion(toDelete, wasVaultMove = false)
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showGroupDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showGroupPlaylistDialog && selectedItems.isNotEmpty()) {
        AddToPlaylistDialog(
            title = "Add ${selectedItems.size} Videos to Playlist",
            playlists = videoPlaylists,
            accentColor = AccentOrange,
            onSelectPlaylist = { pl ->
                val ids = selectedItems.map { it.id }
                showGroupPlaylistDialog = false
                selectedIds = emptySet()
                scope.launch {
                    repository.addMediaToPlaylist(pl.id, ids)
                    onShowMessage("Added ${ids.size} videos to ${pl.name}")
                }
            },
            onCreateAndAdd = { name ->
                val ids = selectedItems.map { it.id }
                showGroupPlaylistDialog = false
                selectedIds = emptySet()
                scope.launch {
                    val plId = repository.createPlaylist(name, TagScope.PUBLIC, MediaType.VIDEO)
                    repository.addMediaToPlaylist(plId, ids)
                    onShowMessage("Created '$name' with ${ids.size} videos")
                }
            },
            onDismiss = { showGroupPlaylistDialog = false }
        )
    }

    if (showGroupTagDialog && selectedItems.isNotEmpty()) {
        val batchAssigned = remember(selectedItems, tagsByMediaId) {
            selectedItems.map { item -> tagsByMediaId[item.id].orEmpty().map { it.id }.toSet() }
                .reduceOrNull { acc, set -> acc.intersect(set) }
                .orEmpty()
        }
        TagPickerDialog(
            title = "Tag ${selectedItems.size} Selected Videos",
            availableTags = publicTags,
            assignedTagIds = batchAssigned,
            onToggleTag = { tag, add ->
                val ids = selectedItems.map { it.id }
                scope.launch {
                    if (add) {
                        repository.assignTagToMedia(ids, tag.id)
                        onShowMessage("Tagged ${ids.size} videos with #${tag.name}")
                    } else {
                        repository.removeTagFromMediaBatch(ids, tag.id)
                        onShowMessage("Removed #${tag.name} from ${ids.size} videos")
                    }
                }
            },
            onCreateTag = { name, color ->
                val ids = selectedItems.map { it.id }
                scope.launch {
                    val id = repository.createTag(name, color, TagScope.PUBLIC)
                    if (id > 0) {
                        repository.assignTagToMedia(ids, id)
                        onShowMessage("Tagged ${ids.size} videos with #$name")
                    }
                }
            },
            onDismiss = {
                showGroupTagDialog = false
                selectedIds = emptySet()
            }
        )
    }

    // Single-Item 3-Dot Action Sheet
    actionItem?.let { item ->
        ModalBottomSheet(onDismissRequest = { actionItem = null }, containerColor = SurfaceCard) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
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
                SheetActionRow(Icons.Default.Image, "Change Cover Photo", AccentOrange) {
                    actionItem = null
                    coverTargetItem = item
                    coverPicker.launch("image/*")
                }
                if (!item.customCoverPath.isNullOrBlank()) {
                    SheetActionRow(Icons.Default.Restore, "Reset Cover Photo", TextSecondary) {
                        actionItem = null
                        scope.launch {
                            repository.clearCustomCover(item)
                            onShowMessage("Reset cover photo")
                        }
                    }
                }
                SheetActionRow(Icons.AutoMirrored.Filled.PlaylistAdd, "Add to Playlist", AccentOrange) {
                    actionItem = null
                    addToPlaylistItem = item
                }
                SheetActionRow(Icons.AutoMirrored.Filled.Label, "Edit Mood / Tags", AccentOrange) {
                    actionItem = null
                    tagEditingItem = item
                }
                SheetActionRow(Icons.Default.Lock, "Move to Private Video Vault", AccentVault) {
                    actionItem = null
                    startVaultMove(listOf(item))
                }
                SheetActionRow(Icons.Default.Delete, "Delete Video", DangerRed) {
                    actionItem = null
                    selectedIds = setOf(item.id)
                    showGroupDeleteConfirm = true
                }
            }
        }
    }

    folderMenuTarget?.let { folderName ->
        val folderKey = "pub_v_$folderName"
        ModalBottomSheet(onDismissRequest = { folderMenuTarget = null }, containerColor = SurfaceCard) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    folderName,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                SheetActionRow(Icons.Default.Image, "Change Folder Cover", AccentOrange) {
                    folderMenuTarget = null
                    folderCoverTargetKey = folderKey
                    folderCoverPicker.launch("image/*")
                }
                if (folderCoverMap.containsKey(folderKey)) {
                    SheetActionRow(Icons.Default.Restore, "Reset Folder Cover", TextSecondary) {
                        folderMenuTarget = null
                        scope.launch {
                            repository.clearFolderCover(folderKey)
                            onShowMessage("Reset folder cover")
                        }
                    }
                }
            }
        }
    }

    if (pendingAllFilesMoveItems.isNotEmpty()) {
        val itemsToMove = pendingAllFilesMoveItems
        com.warplayer.app.ui.components.AllFilesAccessPromptDialog(
            onGrantClick = {
                pendingAllFilesMoveItems = emptyList()
                repository.openAllFilesAccessSettings()
                onShowMessage("Enable 'Allow access to manage all files', then tap Move again for instant silent moves")
            },
            onFallbackClick = {
                pendingAllFilesMoveItems = emptyList()
                executeVaultMove(itemsToMove)
            },
            onDismiss = { pendingAllFilesMoveItems = emptyList() }
        )
    }

    addToPlaylistItem?.let { item ->
        AddToPlaylistDialog(
            title = "Add to Video Playlist",
            playlists = videoPlaylists,
            accentColor = AccentOrange,
            onSelectPlaylist = { pl ->
                scope.launch {
                    repository.addMediaToPlaylist(pl.id, listOf(item.id))
                    onShowMessage("Added to ${pl.name}")
                }
                addToPlaylistItem = null
            },
            onCreateAndAdd = { name ->
                scope.launch {
                    val plId = repository.createPlaylist(name, TagScope.PUBLIC, MediaType.VIDEO)
                    repository.addMediaToPlaylist(plId, listOf(item.id))
                    onShowMessage("Created '$name' & added video")
                }
                addToPlaylistItem = null
            },
            onDismiss = { addToPlaylistItem = null }
        )
    }

    if (showCreatePlaylist) {
        SimpleTextInputDialog(
            title = "Create Video Playlist",
            label = "Playlist name",
            confirmLabel = "Create",
            onConfirm = { name ->
                scope.launch { repository.createPlaylist(name, TagScope.PUBLIC, MediaType.VIDEO) }
                showCreatePlaylist = false
            },
            onDismiss = { showCreatePlaylist = false }
        )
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

    pendingFolderCrop?.let { (key, uri) ->
        com.warplayer.app.ui.components.CoverCropDialog(
            imageUri = uri,
            title = "Adjust Folder Cover",
            defaultAspect = com.warplayer.app.ui.components.CoverAspectPreset.SQUARE,
            onConfirm = { cropRect, rotation ->
                pendingFolderCrop = null
                scope.launch {
                    val res = repository.setFolderCover(key, uri, cropRect, rotation)
                    onShowMessage(if (res.isSuccess) "Updated folder cover" else "Failed to set folder cover")
                }
            },
            onDismiss = { pendingFolderCrop = null }
        )
    }

    pendingItemCrop?.let { (target, uri) ->
        com.warplayer.app.ui.components.CoverCropDialog(
            imageUri = uri,
            title = "Adjust Video Cover",
            defaultAspect = com.warplayer.app.ui.components.CoverAspectPreset.VIDEO,
            onConfirm = { cropRect, rotation ->
                pendingItemCrop = null
                scope.launch {
                    val res = repository.setCustomCover(target, uri, cropRect, rotation)
                    onShowMessage(if (res.isSuccess) "Updated cover photo for '${target.title}'" else "Failed to set cover photo")
                }
            },
            onDismiss = { pendingItemCrop = null }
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
