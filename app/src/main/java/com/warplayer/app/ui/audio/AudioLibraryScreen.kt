package com.warplayer.app.ui.audio

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import com.warplayer.app.ui.components.MediaItemRow
import com.warplayer.app.ui.components.PrivateFolderTopButton
import com.warplayer.app.ui.components.SimpleTextInputDialog
import com.warplayer.app.ui.components.TagPickerDialog
import com.warplayer.app.ui.theme.AccentOrange
import com.warplayer.app.ui.theme.AccentVault
import com.warplayer.app.ui.theme.BgDark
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
    onRefresh: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val tracks by repository.observePublicAudio().collectAsState(initial = emptyList())
    val publicTags by repository.observeTags(TagScope.PUBLIC).collectAsState(initial = emptyList())
    val allCrossRefs by repository.observeAllTagCrossRefs().collectAsState(initial = emptyList())
    val playlists by repository.observePlaylists(TagScope.PUBLIC).collectAsState(initial = emptyList())

    var activeTab by remember { mutableStateOf(AudioSubTab.TRACKS) }
    var openedGroupName by remember { mutableStateOf<String?>(null) }
    var openedPlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }

    var actionItem by remember { mutableStateOf<MediaItemEntity?>(null) }
    var tagEditingItem by remember { mutableStateOf<MediaItemEntity?>(null) }
    var addToPlaylistItem by remember { mutableStateOf<MediaItemEntity?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }

    BackHandler(enabled = openedGroupName != null || openedPlaylist != null) {
        openedGroupName = null
        openedPlaylist = null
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
    ) {
        TopAppBar(
            title = {
                Text(
                    text = openedPlaylist?.name ?: openedGroupName ?: "Audio",
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            navigationIcon = {
                if (openedGroupName != null || openedPlaylist != null) {
                    IconButton(onClick = {
                        openedGroupName = null
                        openedPlaylist = null
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                }
            },
            actions = {
                PrivateFolderTopButton(
                    label = "Private",
                    onClick = onOpenPrivateAudio,
                    modifier = Modifier.padding(end = 4.dp)
                )
                if (filtered.isNotEmpty()) {
                    IconButton(onClick = { onPlayAudio(filtered, 0, true) }) {
                        Icon(Icons.Default.Shuffle, contentDescription = "Shuffle All", tint = AccentOrange)
                    }
                }
                IconButton(onClick = { showSearch = !showSearch }) {
                    Icon(Icons.Default.Search, contentDescription = "Search", tint = TextPrimary)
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
                placeholder = { Text("Search songs, artists, albums...") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }

        if (openedGroupName == null && openedPlaylist == null) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(AudioSubTab.entries) { tab ->
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        label = { Text(tab.label, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AccentOrange.copy(alpha = 0.22f),
                            selectedLabelColor = AccentOrange
                        )
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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
                                onClick = { onPlayAudio(playlistMedia, idx, false) },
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
                            onClick = { onPlayAudio(grouped, idx, false) },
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
                                onClick = { onPlayAudio(filtered, idx, false) },
                                onMenuClick = { actionItem = item }
                            )
                        }
                    }
                }
                activeTab == AudioSubTab.FOLDERS -> {
                    val groups = filtered.groupBy { it.folderName }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
                    items(groups.entries.toList(), key = { it.key }) { (name, list) ->
                        AudioGroupCard(Icons.Default.Folder, name, "${list.size} tracks") { openedGroupName = name }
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
                        AudioGroupCard(Icons.AutoMirrored.Filled.QueueMusic, playlist.name, "Playlist") {
                            openedPlaylist = playlist
                        }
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
                SheetActionRow(Icons.Default.PlayArrow, "Play Track", AccentOrange) {
                    actionItem = null
                    onPlayAudio(listOf(item), 0, false)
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
                    scope.launch {
                        val res = repository.movePublicItemToVault(item, targetVaultFolderId = null, deleteOriginal = true)
                        onShowMessage(
                            if (res.isSuccess) "Moved '${item.title}' to Private Audio"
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

    addToPlaylistItem?.let { item ->
        AlertDialog(
            onDismissRequest = { addToPlaylistItem = null },
            title = { Text("Add to Playlist", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (playlists.isEmpty()) {
                        Text("No playlists yet. Create one first.", color = TextSecondary)
                    } else {
                        playlists.forEach { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SurfaceDark)
                                    .clickable {
                                        scope.launch {
                                            repository.addMediaToPlaylist(pl.id, listOf(item.id))
                                            onShowMessage("Added to ${pl.name}")
                                        }
                                        addToPlaylistItem = null
                                    }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.AutoMirrored.Filled.QueueMusic, null, tint = AccentOrange)
                                Spacer(Modifier.width(10.dp))
                                Text(pl.name, color = TextPrimary)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { addToPlaylistItem = null }) { Text("Close") }
            }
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
