package com.warplayer.app.ui.images

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.warplayer.app.data.local.db.MediaItemEntity
import com.warplayer.app.data.local.db.TagScope
import com.warplayer.app.data.repository.WarPlayerRepository
import com.warplayer.app.ui.components.AllFilesAccessPromptDialog
import com.warplayer.app.ui.components.FolderCoverThumbnail
import com.warplayer.app.ui.components.MediaGridCard
import com.warplayer.app.ui.components.MediaItemRow
import com.warplayer.app.ui.components.PrivateFolderTopButton
import com.warplayer.app.ui.components.TagPickerDialog
import com.warplayer.app.ui.components.UiPreferences
import com.warplayer.app.ui.components.formatFileSize
import com.warplayer.app.ui.theme.AccentOrange
import com.warplayer.app.ui.theme.AccentVault
import com.warplayer.app.ui.theme.BgDark
import com.warplayer.app.ui.theme.BorderSubtle
import com.warplayer.app.ui.theme.DangerRed
import com.warplayer.app.ui.theme.SurfaceCard
import com.warplayer.app.ui.theme.SurfaceDark
import com.warplayer.app.ui.theme.TextPrimary
import com.warplayer.app.ui.theme.TextSecondary
import com.warplayer.app.ui.video.SheetActionRow
import kotlinx.coroutines.launch

private enum class ImageSort(val label: String) {
    DATE("Newest"),
    NAME("Name"),
    SIZE("Size")
}

private enum class ImageSubTab(val label: String) {
    FOLDERS("Folders"),
    ALL("All Images")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImagesLibraryScreen(
    repository: WarPlayerRepository,
    onOpenImageViewer: (List<MediaItemEntity>, Int) -> Unit,
    onOpenPrivateImages: () -> Unit,
    onRefresh: suspend () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val images by repository.observePublicImages().collectAsState(initial = emptyList())
    val publicTags by repository.observeTags(TagScope.PUBLIC).collectAsState(initial = emptyList())
    val allCrossRefs by repository.observeAllTagCrossRefs().collectAsState(initial = emptyList())
    val folderCovers by repository.observeFolderCovers().collectAsState(initial = emptyList())
    val folderCoverMap = remember(folderCovers) { folderCovers.associate { it.folderKey to it.coverPath } }

    var activeTab by remember { mutableStateOf(ImageSubTab.FOLDERS) }
    var openedFolder by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var sortBy by remember { mutableStateOf(ImageSort.DATE) }
    var showSortMenu by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var imageColumns by remember { mutableStateOf(UiPreferences.getPublicImageColumns(context)) }
    var showViewMenu by remember { mutableStateOf(false) }

    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var showGroupActionsSheet by remember { mutableStateOf(false) }
    var showGroupDeleteConfirm by remember { mutableStateOf(false) }
    var showGroupTagDialog by remember { mutableStateOf(false) }

    var actionItem by remember { mutableStateOf<MediaItemEntity?>(null) }
    var tagEditingItem by remember { mutableStateOf<MediaItemEntity?>(null) }
    var folderMenuTarget by remember { mutableStateOf<String?>(null) }
    var folderCoverTargetKey by remember { mutableStateOf<String?>(null) }
    var pendingFolderCrop by remember { mutableStateOf<Pair<String, Uri>?>(null) }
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
                    if (wasVaultMove) "Moved ${items.size} image(s) to Private Images"
                    else "Deleted ${items.size} image(s)"
                )
            }
        } else if (wasVaultMove && items.isNotEmpty()) {
            onShowMessage("Copied to Private Images (originals kept in public folder)")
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
                    if (wasVaultMove) "Moved $n image(s) to Private Images"
                    else "Deleted $n image(s)"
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
                onShowMessage("Moved $moved image(s) to Private Images")
            } else {
                onShowMessage("Failed to move to Private Images")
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

    BackHandler(enabled = selectedIds.isNotEmpty() || openedFolder != null) {
        when {
            selectedIds.isNotEmpty() -> selectedIds = emptySet()
            else -> openedFolder = null
        }
    }

    val tagsByMediaId = remember(publicTags, allCrossRefs) {
        val map = publicTags.associateBy { it.id }
        allCrossRefs.groupBy({ it.mediaId }, { map[it.tagId] }).mapValues { it.value.filterNotNull() }
    }

    val filteredSorted = remember(images, searchQuery, sortBy) {
        val base = if (searchQuery.isBlank()) images else {
            val q = searchQuery.trim().lowercase()
            images.filter { it.title.lowercase().contains(q) || it.folderName.lowercase().contains(q) }
        }
        when (sortBy) {
            ImageSort.DATE -> base.sortedByDescending { it.dateAddedSec }
            ImageSort.NAME -> base.sortedBy { it.title.lowercase() }
            ImageSort.SIZE -> base.sortedByDescending { it.sizeBytes }
        }
    }

    val folderGroups = remember(filteredSorted) {
        filteredSorted.groupBy { it.folderName }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
    }

    val visibleImages = remember(openedFolder, activeTab, folderGroups, filteredSorted) {
        when {
            openedFolder != null -> folderGroups[openedFolder].orEmpty()
            activeTab == ImageSubTab.ALL -> filteredSorted
            else -> emptyList()
        }
    }

    val selectedItems = remember(images, selectedIds) {
        images.filter { it.id in selectedIds }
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
                        openedFolder != null -> openedFolder!!
                        else -> "Images"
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
                    openedFolder != null -> {
                        IconButton(onClick = { openedFolder = null }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                        }
                    }
                }
            },
            actions = {
                if (selectedIds.isNotEmpty()) {
                    if (visibleImages.isNotEmpty()) {
                        val allVisSelected = visibleImages.all { it.id in selectedIds }
                        TextButton(
                            onClick = {
                                selectedIds = if (allVisSelected) emptySet() else visibleImages.map { it.id }.toSet()
                            }
                        ) {
                            Text(
                                text = if (allVisSelected) "Clear" else "Select All",
                                color = AccentOrange,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    IconButton(onClick = { showGroupActionsSheet = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Group Actions", tint = AccentOrange)
                    }
                } else {
                    if (openedFolder != null || activeTab == ImageSubTab.ALL) {
                        Box {
                            IconButton(onClick = { showViewMenu = true }) {
                                Icon(
                                    imageVector = if (imageColumns > 1) Icons.Default.GridView else Icons.AutoMirrored.Filled.ViewList,
                                    contentDescription = "View Layout",
                                    tint = if (imageColumns > 1) AccentOrange else TextPrimary
                                )
                            }
                            DropdownMenu(expanded = showViewMenu, onDismissRequest = { showViewMenu = false }) {
                                listOf(
                                    1 to "List View",
                                    2 to "Grid (2 across)",
                                    3 to "Grid (3 across)",
                                    4 to "Grid (4 across)"
                                ).forEach { (cols, label) ->
                                    val isCurrent = imageColumns == cols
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
                                            imageColumns = cols
                                            UiPreferences.setPublicImageColumns(context, cols)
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
                            ImageSort.entries.forEach { option ->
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

        AnimatedVisibility(
            visible = showSearch && selectedIds.isEmpty(),
            enter = expandVertically(tween(200)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search images or folders...") },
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

        if (openedFolder == null) {
            val pillShape = RoundedCornerShape(20.dp)
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    FilterChip(
                        selected = activeTab == ImageSubTab.FOLDERS,
                        onClick = { activeTab = ImageSubTab.FOLDERS },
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
                        selected = activeTab == ImageSubTab.ALL,
                        onClick = { activeTab = ImageSubTab.ALL },
                        label = { Text("All (${filteredSorted.size})") },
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
                        onClick = onOpenPrivateImages
                    )
                }
            }
            HorizontalDivider(thickness = 1.dp, color = BorderSubtle)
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
                verticalArrangement = Arrangement.spacedBy(if (imageColumns >= 4 && (openedFolder != null || activeTab == ImageSubTab.ALL)) 6.dp else 8.dp)
            ) {
                when {
                    openedFolder != null -> {
                        val folderImages = folderGroups[openedFolder].orEmpty()
                        if (imageColumns > 1) {
                            val gridSpacing = if (imageColumns >= 4) 6.dp else 8.dp
                            items(
                                folderImages.chunked(imageColumns),
                                key = { row -> "igrid_f_${imageColumns}_${row.first().id}" }
                            ) { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(gridSpacing)
                                ) {
                                    rowItems.forEach { item ->
                                        val idx = folderImages.indexOf(item)
                                        MediaGridCard(
                                            item = item,
                                            tags = tagsByMediaId[item.id].orEmpty(),
                                            selected = item.id in selectedIds,
                                            columns = imageColumns,
                                            onClick = {
                                                if (selectedIds.isNotEmpty()) toggleSelect(item.id)
                                                else onOpenImageViewer(folderImages, idx)
                                            },
                                            onThumbnailClick = null,
                                            onLongClick = {
                                                if (selectedIds.isEmpty()) {
                                                    selectedIds = setOf(item.id)
                                                } else {
                                                    if (item.id !in selectedIds) selectedIds = selectedIds + item.id
                                                    showGroupActionsSheet = true
                                                }
                                            },
                                            onMenuClick = { actionItem = item },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    repeat(imageColumns - rowItems.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        } else {
                            itemsIndexed(folderImages, key = { _, it -> it.id }) { idx, item ->
                                MediaItemRow(
                                    item = item,
                                    tags = tagsByMediaId[item.id].orEmpty(),
                                    selected = item.id in selectedIds,
                                    onClick = {
                                        if (selectedIds.isNotEmpty()) toggleSelect(item.id)
                                        else onOpenImageViewer(folderImages, idx)
                                    },
                                    onThumbnailClick = null,
                                    onLongClick = {
                                        if (selectedIds.isEmpty()) {
                                            selectedIds = setOf(item.id)
                                        } else {
                                            if (item.id !in selectedIds) selectedIds = selectedIds + item.id
                                            showGroupActionsSheet = true
                                        }
                                    },
                                    onMenuClick = { actionItem = item }
                                )
                            }
                        }
                    }
                    activeTab == ImageSubTab.FOLDERS -> {
                        if (folderGroups.isEmpty()) {
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 64.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Default.Image, null, tint = TextSecondary, modifier = Modifier.size(56.dp))
                                    Spacer(Modifier.height(12.dp))
                                    Text("No images found", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "Grant photo permissions or pull down to refresh.",
                                        color = TextSecondary,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        } else {
                            items(folderGroups.entries.toList(), key = { "img_folder_${it.key}" }) { (folderName, list) ->
                                val folderKey = "pub_i_$folderName"
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(SurfaceCard)
                                        .clickable { openedFolder = folderName }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FolderCoverThumbnail(
                                        customCoverPath = folderCoverMap[folderKey],
                                        fallbackSample = list.firstOrNull(),
                                        accentColor = AccentOrange
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(folderName, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "${list.size} image(s) • ${formatFileSize(list.sumOf { it.sizeBytes })}",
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
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 64.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Default.Image, null, tint = TextSecondary, modifier = Modifier.size(56.dp))
                                    Spacer(Modifier.height(12.dp))
                                    Text("No images found", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        } else if (imageColumns > 1) {
                            val gridSpacing = if (imageColumns >= 4) 6.dp else 8.dp
                            items(
                                filteredSorted.chunked(imageColumns),
                                key = { row -> "igrid_all_${imageColumns}_${row.first().id}" }
                            ) { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(gridSpacing)
                                ) {
                                    rowItems.forEach { item ->
                                        val idx = filteredSorted.indexOf(item)
                                        MediaGridCard(
                                            item = item,
                                            tags = tagsByMediaId[item.id].orEmpty(),
                                            selected = item.id in selectedIds,
                                            columns = imageColumns,
                                            onClick = {
                                                if (selectedIds.isNotEmpty()) toggleSelect(item.id)
                                                else onOpenImageViewer(filteredSorted, idx)
                                            },
                                            onThumbnailClick = null,
                                            onLongClick = {
                                                if (selectedIds.isEmpty()) {
                                                    selectedIds = setOf(item.id)
                                                } else {
                                                    if (item.id !in selectedIds) selectedIds = selectedIds + item.id
                                                    showGroupActionsSheet = true
                                                }
                                            },
                                            onMenuClick = { actionItem = item },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    repeat(imageColumns - rowItems.size) { Spacer(Modifier.weight(1f)) }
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
                                        else onOpenImageViewer(filteredSorted, idx)
                                    },
                                    onThumbnailClick = null,
                                    onLongClick = {
                                        if (selectedIds.isEmpty()) {
                                            selectedIds = setOf(item.id)
                                        } else {
                                            if (item.id !in selectedIds) selectedIds = selectedIds + item.id
                                            showGroupActionsSheet = true
                                        }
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

    // Group Actions Bottom Sheet
    if (showGroupActionsSheet && selectedItems.isNotEmpty()) {
        ModalBottomSheet(onDismissRequest = { showGroupActionsSheet = false }, containerColor = SurfaceCard) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    "${selectedItems.size} Images Selected",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                SheetActionRow(Icons.Default.Lock, "Move All to Private Images", AccentVault) {
                    val toMove = selectedItems
                    showGroupActionsSheet = false
                    selectedIds = emptySet()
                    startVaultMove(toMove)
                }
                SheetActionRow(Icons.AutoMirrored.Filled.Label, "Tag Selected", AccentOrange) {
                    showGroupActionsSheet = false
                    showGroupTagDialog = true
                }
                SheetActionRow(Icons.Default.Delete, "Delete Selected from Device", DangerRed) {
                    showGroupActionsSheet = false
                    showGroupDeleteConfirm = true
                }
            }
        }
    }

    if (showGroupDeleteConfirm && selectedItems.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showGroupDeleteConfirm = false },
            title = { Text("Delete ${selectedItems.size} image(s)?", color = TextPrimary) },
            text = { Text("This will permanently delete the selected images from your device.", color = TextSecondary) },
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

    if (showGroupTagDialog && selectedItems.isNotEmpty()) {
        val groupAssignedIds = remember(selectedItems, tagsByMediaId) {
            selectedItems.flatMap { tagsByMediaId[it.id].orEmpty() }.map { it.id }.toSet()
        }
        TagPickerDialog(
            title = "Tag ${selectedItems.size} Selected Images",
            availableTags = publicTags,
            assignedTagIds = groupAssignedIds,
            onToggleTag = { tag, add ->
                scope.launch {
                    val ids = selectedItems.map { it.id }
                    if (add) {
                        repository.assignTagToMedia(ids, tag.id)
                        onShowMessage("Added #${tag.name} to ${ids.size} image(s)")
                    } else {
                        repository.removeTagFromMediaBatch(ids, tag.id)
                        onShowMessage("Removed #${tag.name} from ${ids.size} image(s)")
                    }
                }
            },
            onCreateTag = { name, color ->
                scope.launch {
                    val id = repository.createTag(name, color, TagScope.PUBLIC)
                    if (id > 0) {
                        repository.assignTagToMedia(selectedItems.map { it.id }, id)
                        onShowMessage("Created & applied #$name")
                    }
                }
            },
            onDismiss = { showGroupTagDialog = false }
        )
    }

    // Folder cover options
    folderMenuTarget?.let { folderName ->
        val folderKey = "pub_i_$folderName"
        val hasCustomFolderCover = !folderCoverMap[folderKey].isNullOrBlank()
        ModalBottomSheet(onDismissRequest = { folderMenuTarget = null }, containerColor = SurfaceCard) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    folderName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                SheetActionRow(Icons.Default.Image, "Change Folder Cover", AccentOrange) {
                    folderCoverTargetKey = folderKey
                    folderMenuTarget = null
                    folderCoverPicker.launch("image/*")
                }
                if (hasCustomFolderCover) {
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

    // Single-item 3-dot Action Sheet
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
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                SheetActionRow(Icons.Default.Visibility, "View Fullscreen", AccentOrange) {
                    actionItem = null
                    val list = visibleImages.ifEmpty { listOf(item) }
                    val idx = list.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                    onOpenImageViewer(list, idx)
                }
                SheetActionRow(Icons.Default.Lock, "Move to Private Images", AccentVault) {
                    actionItem = null
                    startVaultMove(listOf(item))
                }
                SheetActionRow(Icons.AutoMirrored.Filled.Label, "Manage Tags / Mood", AccentOrange) {
                    actionItem = null
                    tagEditingItem = item
                }
                SheetActionRow(Icons.Default.Delete, "Delete from Device", DangerRed) {
                    actionItem = null
                    requestPublicDeletion(listOf(item), wasVaultMove = false)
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

    if (pendingAllFilesMoveItems.isNotEmpty()) {
        val itemsToMove = pendingAllFilesMoveItems
        AllFilesAccessPromptDialog(
            onGrantClick = {
                pendingAllFilesMoveItems = emptyList()
                repository.openAllFilesAccessSettings()
                onShowMessage("Enable 'All files access', then tap Move to Private Images again")
            },
            onFallbackClick = {
                pendingAllFilesMoveItems = emptyList()
                executeVaultMove(itemsToMove)
            },
            onDismiss = { pendingAllFilesMoveItems = emptyList() }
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
}
