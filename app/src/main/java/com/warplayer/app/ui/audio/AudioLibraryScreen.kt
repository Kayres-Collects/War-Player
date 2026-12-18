package com.warplayer.app.ui.audio

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.warplayer.app.ui.components.PickUpWhereYouLeftOffRail
import com.warplayer.app.ui.components.PrivateFolderTopButton
import com.warplayer.app.ui.components.SimpleTextInputDialog
import com.warplayer.app.ui.components.TagPickerDialog
import com.warplayer.app.ui.theme.AccentOrange
import com.warplayer.app.ui.theme.AccentVault
import com.warplayer.app.ui.theme.BgDark
import com.warplayer.app.ui.theme.DangerRed
import com.warplayer.app.ui.theme.SurfaceCard
import com.warplayer.app.ui.theme.SurfaceDark
import com.warplayer.app.ui.theme.TextPrimary
import com.warplayer.app.ui.theme.TextSecondary
import com.warplayer.app.ui.video.SheetActionRow
import kotlinx.coroutines.launch

private enum class AudioSubTab(val label: String) {
    TRACKS("Tracks"),
    FOLDERS("Folders"),
    ARTISTS("Artists"),
    ALBUMS("Albums"),
    PLAYLISTS("Playlists")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioLibraryScreen(
    repository: WarPlayerRepository,
    onPlayAudio: (List<MediaItemEntity>, Int, Boolean) -> Unit,
    onOpenPrivateAudio: () -> Unit,
    onRefresh: suspend () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val tracks by repository.observePublicAudio().collectAsState(initial = emptyList())
    val recentAudios by repository.observeRecentlyPlayedPublicByType(MediaType.AUDIO).collectAsState(initial = emptyList())
    val publicTags by repository.observeTags(TagScope.PUBLIC).collectAsState(initial = emptyList())
    val allCrossRefs by repository.observeAllTagCrossRefs().collectAsState(initial = emptyList())
    val allPublicPlaylists by repository.observePlaylists(TagScope.PUBLIC).collectAsState(initial = emptyList())
    val folderCovers by repository.observeFolderCovers().collectAsState(initial = emptyList())
    val folderCoverMap = remember(folderCovers) { folderCovers.associate { it.folderKey to it.coverPath } }
    val playlists = remember(allPublicPlaylists) {
        allPublicPlaylists.filter { it.mediaType == null || it.mediaType == MediaType.AUDIO }
    }

    var activeTab by remember { mutableStateOf(AudioSubTab.TRACKS) }
    var openedGroupName by remember { mutableStateOf<String?>(null) }
    var openedPlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }

    // Multi-select state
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
                    if (wasVaultMove) "Moved ${items.size} audio file(s) to Private Audio"
                    else "Deleted ${items.size} audio file(s)"
                )
            }
        } else if (wasVaultMove && items.isNotEmpty()) {
            onShowMessage("Copied to Private Audio (originals kept in public folder)")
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
                    if (wasVaultMove) "Moved $n audio file(s) to Private Audio"
                    else "Deleted $n audio file(s)"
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
                onShowMessage("Moved $moved audio file(s) to Private Audio")
            } else {
                onShowMessage("Failed to move to Private Audio")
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

    BackHandler(enabled = selectedIds.isNotEmpty() || openedGroupName != null || openedPlaylist != null) {
        when {
            selectedIds.isNotEmpty() -> selectedIds = emptySet()
            else -> {
                openedGroupName = null
                openedPlaylist = null
            }
        }
    }

    val tagsByMediaId = remember(publicTags, allCrossRefs) {
        val map = publicTags.associateBy { it.id }
        allCrossRefs.groupBy({ it.mediaId }, { map[it.tagId] }).mapValues { it.value.filterNotNull() }
    }

    val filtered = remember(tracks, searchQuery) {
        if (searchQuery.isBlank()) tracks else {
            val q = searchQuery.trim().lowercase()
            tracks.filter {
                it.title.lowercase().contains(q) ||
                    (it.artist?.lowercase()?.contains(q) == true) ||
                    (it.album?.lowercase()?.contains(q) == true)
            }
        }
    }

    val playlistMedia by remember(openedPlaylist?.id) {
        openedPlaylist?.let { repository.observePlaylistMedia(it.id) }
            ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    val visibleTracks = remember(openedPlaylist, openedGroupName, activeTab, playlistMedia, filtered) {
        when {
            openedPlaylist != null -> playlistMedia
            openedGroupName != null -> when (activeTab) {
                AudioSubTab.FOLDERS -> filtered.filter { it.folderName == openedGroupName }
                AudioSubTab.ARTISTS -> filtered.filter { (it.artist ?: "Unknown Artist") == openedGroupName }
                AudioSubTab.ALBUMS -> filtered.filter { (it.album ?: "Unknown Album") == openedGroupName }
                else -> filtered
            }
            activeTab == AudioSubTab.TRACKS -> filtered
            else -> emptyList()
        }
    }

    val selectedItems = remember(tracks, selectedIds) {
        tracks.filter { it.id in selectedIds }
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
                        openedGroupName != null -> openedGroupName!!
                        else -> "Audio"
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
                    openedGroupName != null || openedPlaylist != null -> {
                        IconButton(onClick = {
                            openedGroupName = null
                            openedPlaylist = null
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                        }
                    }
                }
            },
            actions = {
                if (selectedIds.isNotEmpty()) {
                    if (visibleTracks.isNotEmpty()) {
                        val allVisibleSelected = visibleTracks.all { it.id in selectedIds }
                        TextButton(
                            onClick = {
                                selectedIds = if (allVisibleSelected) {
                                    emptySet()
                                } else {
                                    visibleTracks.map { it.id }.toSet()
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
                    if (filtered.isNotEmpty()) {
                        IconButton(onClick = { onPlayAudio(filtered, 0, true) }) {
                            Icon(Icons.Default.Shuffle, contentDescription = "Shuffle All", tint = AccentOrange)
                        }
                    }
                    IconButton(onClick = { showSearch = !showSearch }) {
                        Icon(Icons.Default.Search, contentDescription = "Search", tint = TextPrimary)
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
                placeholder = { Text("Search songs, artists, albums...") },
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

        if (openedGroupName == null && openedPlaylist == null) {
            val pillShape = RoundedCornerShape(20.dp)
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(AudioSubTab.entries) { tab ->
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        label = { Text(tab.label, maxLines = 1) },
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
                        onClick = onOpenPrivateAudio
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
                if (openedGroupName == null && openedPlaylist == null && recentAudios.isNotEmpty() && searchQuery.isBlank() && activeTab != AudioSubTab.PLAYLISTS) {
                    item(key = "pickup_audio_rail") {
                        PickUpWhereYouLeftOffRail(
                            items = recentAudios,
                            onItemClick = { list, idx -> onPlayAudio(list, idx, false) }
                        )
                    }
                }
            when {
                openedPlaylist != null -> {
                    if (playlistMedia.isEmpty()) {
                        item {
                            Text("Playlist is empty. Tap the 3-dot menu on any track to add it here.", color = TextSecondary)
                        }
                    } else {
                        itemsIndexed(playlistMedia, key = { _, it -> it.id }) { idx, item ->
                            MediaItemRow(
                                item = item,
                                tags = tagsByMediaId[item.id].orEmpty(),
                                selected = item.id in selectedIds,
                                onClick = {
                                    if (selectedIds.isNotEmpty()) toggleSelect(item.id)
                                    else onPlayAudio(playlistMedia, idx, false)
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
                openedGroupName != null -> {
                    val grouped = when (activeTab) {
                        AudioSubTab.FOLDERS -> filtered.filter { it.folderName == openedGroupName }
                        AudioSubTab.ARTISTS -> filtered.filter { (it.artist ?: "Unknown Artist") == openedGroupName }
                        AudioSubTab.ALBUMS -> filtered.filter { (it.album ?: "Unknown Album") == openedGroupName }
                        else -> filtered
                    }
                    itemsIndexed(grouped, key = { _, it -> it.id }) { idx, item ->
                        MediaItemRow(
                            item = item,
                            tags = tagsByMediaId[item.id].orEmpty(),
                            selected = item.id in selectedIds,
                            onClick = {
                                if (selectedIds.isNotEmpty()) toggleSelect(item.id)
                                else onPlayAudio(grouped, idx, false)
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
                activeTab == AudioSubTab.TRACKS -> {
                    if (filtered.isEmpty()) {
                        item { EmptyAudioPlaceholder() }
                    } else {
                        itemsIndexed(filtered, key = { _, it -> it.id }) { idx, item ->
                            MediaItemRow(
                                item = item,
                                tags = tagsByMediaId[item.id].orEmpty(),
                                selected = item.id in selectedIds,
                                onClick = {
                                    if (selectedIds.isNotEmpty()) toggleSelect(item.id)
                                    else onPlayAudio(filtered, idx, false)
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
                activeTab == AudioSubTab.FOLDERS -> {
                    val groups = filtered.groupBy { it.folderName }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
                    items(groups.entries.toList(), key = { it.key }) { (name, list) ->
                        val folderKey = "pub_a_$name"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceCard)
                                .clickable { openedGroupName = name }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            com.warplayer.app.ui.components.FolderCoverThumbnail(
                                customCoverPath = folderCoverMap[folderKey],
                                fallbackSample = null,
                                accentColor = AccentOrange
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(name, color = TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${list.size} tracks", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { folderMenuTarget = name }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Folder Options", tint = TextSecondary)
                            }
                        }
                    }
                }
                activeTab == AudioSubTab.ARTISTS -> {
                    val groups = filtered.groupBy { it.artist ?: "Unknown Artist" }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
                    items(groups.entries.toList(), key = { it.key }) { (name, list) ->
                        AudioGroupCard(Icons.Default.Person, name, "${list.size} tracks") { openedGroupName = name }
                    }
                }
                activeTab == AudioSubTab.ALBUMS -> {
                    val groups = filtered.groupBy { it.album ?: "Unknown Album" }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
                    items(groups.entries.toList(), key = { it.key }) { (name, list) ->
                        AudioGroupCard(Icons.Default.Album, name, "${list.size} tracks") { openedGroupName = name }
                    }
                }
                activeTab == AudioSubTab.PLAYLISTS -> {
                    item {
                        Button(
                            onClick = { showCreatePlaylist = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Add, null)
                            Spacer(Modifier.width(8.dp))
                            Text("New Audio Playlist")
                        }
                    }
                    items(playlists, key = { it.id }) { playlist ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceCard)
                                .clickable { openedPlaylist = playlist }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Filled.QueueMusic, null, tint = AccentOrange, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(playlist.name, color = TextPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            IconButton(onClick = { scope.launch { repository.deletePlaylist(playlist) } }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete Playlist", tint = DangerRed)
                            }
                        }
                    }
                }
            }
            }
        }
    }

    // Group Actions Bottom Sheet
    if (showGroupActionsSheet && selectedItems.isNotEmpty()) {
        ModalBottomSheet(onDismissRequest = { showGroupActionsSheet = false }, containerColor = SurfaceCard) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    "${selectedItems.size} Audio Tracks Selected",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                SheetActionRow(Icons.Default.PlayArrow, "Play Selected (${selectedItems.size})", AccentOrange) {
                    val toPlay = selectedItems
                    showGroupActionsSheet = false
                    selectedIds = emptySet()
                    onPlayAudio(toPlay, 0, false)
                }
                SheetActionRow(Icons.Default.Shuffle, "Shuffle Selected", AccentOrange) {
                    val toPlay = selectedItems
                    showGroupActionsSheet = false
                    selectedIds = emptySet()
                    onPlayAudio(toPlay, 0, true)
                }
                SheetActionRow(Icons.Default.Lock, "Move All to Private Audio Vault", AccentVault) {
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
            title = { Text("Delete ${selectedItems.size} Audio File(s)?", color = TextPrimary) },
            text = { Text("This will permanently remove the selected audio files from your device.", color = TextSecondary) },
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
            title = "Add ${selectedItems.size} Tracks to Playlist",
            playlists = playlists,
            accentColor = AccentOrange,
            onSelectPlaylist = { pl ->
                val ids = selectedItems.map { it.id }
                showGroupPlaylistDialog = false
                selectedIds = emptySet()
                scope.launch {
                    repository.addMediaToPlaylist(pl.id, ids)
                    onShowMessage("Added ${ids.size} tracks to ${pl.name}")
                }
            },
            onCreateAndAdd = { name ->
                val ids = selectedItems.map { it.id }
                showGroupPlaylistDialog = false
                selectedIds = emptySet()
                scope.launch {
                    val plId = repository.createPlaylist(name, TagScope.PUBLIC, MediaType.AUDIO)
                    repository.addMediaToPlaylist(plId, ids)
                    onShowMessage("Created '$name' with ${ids.size} tracks")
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
            title = "Tag ${selectedItems.size} Selected Tracks",
            availableTags = publicTags,
            assignedTagIds = batchAssigned,
            onToggleTag = { tag, add ->
                val ids = selectedItems.map { it.id }
                scope.launch {
                    if (add) {
                        repository.assignTagToMedia(ids, tag.id)
                        onShowMessage("Tagged ${ids.size} tracks with #${tag.name}")
                    } else {
                        repository.removeTagFromMediaBatch(ids, tag.id)
                        onShowMessage("Removed #${tag.name} from ${ids.size} tracks")
                    }
                }
            },
            onCreateTag = { name, color ->
                val ids = selectedItems.map { it.id }
                scope.launch {
                    val id = repository.createTag(name, color, TagScope.PUBLIC)
                    if (id > 0) {
                        repository.assignTagToMedia(ids, id)
                        onShowMessage("Tagged ${ids.size} tracks with #$name")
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
                SheetActionRow(Icons.Default.PlayArrow, "Play Track", AccentOrange) {
                    actionItem = null
                    onPlayAudio(listOf(item), 0, false)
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
                SheetActionRow(Icons.AutoMirrored.Filled.Label, "Edit Mood / Tags", AccentOrange) {
                    actionItem = null
                    tagEditingItem = item
                }
                SheetActionRow(Icons.AutoMirrored.Filled.PlaylistAdd, "Add to Playlist", AccentOrange) {
                    actionItem = null
                    addToPlaylistItem = item
                }
                SheetActionRow(Icons.Default.Lock, "Move to Private Audio Vault", AccentVault) {
                    actionItem = null
                    startVaultMove(listOf(item))
                }
                SheetActionRow(Icons.Default.Delete, "Delete Audio", DangerRed) {
                    actionItem = null
                    selectedIds = setOf(item.id)
                    showGroupDeleteConfirm = true
                }
            }
        }
    }

    folderMenuTarget?.let { folderName ->
        val folderKey = "pub_a_$folderName"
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

    addToPlaylistItem?.let { item ->
        AddToPlaylistDialog(
            title = "Add to Audio Playlist",
            playlists = playlists,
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
                    val plId = repository.createPlaylist(name, TagScope.PUBLIC, MediaType.AUDIO)
                    repository.addMediaToPlaylist(plId, listOf(item.id))
                    onShowMessage("Created '$name' & added track")
                }
                addToPlaylistItem = null
            },
            onDismiss = { addToPlaylistItem = null }
        )
    }

    if (showCreatePlaylist) {
        SimpleTextInputDialog(
            title = "Create Playlist",
            label = "Playlist name",
            confirmLabel = "Create",
            onConfirm = { name ->
                scope.launch { repository.createPlaylist(name, TagScope.PUBLIC, MediaType.AUDIO) }
                showCreatePlaylist = false
            },
            onDismiss = { showCreatePlaylist = false }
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
            title = "Adjust Audio Cover",
            defaultAspect = com.warplayer.app.ui.components.CoverAspectPreset.SQUARE,
            showCircleGuide = true,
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
private fun AudioGroupCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceCard)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = AccentOrange, modifier = Modifier.size(30.dp))
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun EmptyAudioPlaceholder() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.LibraryMusic, null, tint = TextSecondary, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(12.dp))
        Text("No audio files found", color = TextPrimary, fontWeight = FontWeight.SemiBold)
        Text("Grant audio permission or tap Refresh to scan your music & podcasts.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
    }
}
