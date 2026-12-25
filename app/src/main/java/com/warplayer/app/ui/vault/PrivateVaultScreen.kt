package com.warplayer.app.ui.vault

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.warplayer.app.data.local.db.MediaItemEntity
import com.warplayer.app.data.local.db.MediaType
import com.warplayer.app.data.local.db.PlaylistEntity
import com.warplayer.app.data.local.db.TagFilterEngine
import com.warplayer.app.data.local.db.TagMatchMode
import com.warplayer.app.data.local.db.TagScope
import com.warplayer.app.data.local.db.VaultFolderEntity
import com.warplayer.app.data.local.vault.VaultAuthManager
import com.warplayer.app.data.repository.WarPlayerRepository
import com.warplayer.app.ui.components.MediaItemRow
import com.warplayer.app.ui.components.SimpleTextInputDialog
import com.warplayer.app.ui.components.TagPickerDialog
import com.warplayer.app.ui.theme.AccentOrange
import com.warplayer.app.ui.theme.AccentVault
import com.warplayer.app.ui.theme.BgDark
import com.warplayer.app.ui.theme.DangerRed
import com.warplayer.app.ui.theme.SurfaceCard
import com.warplayer.app.ui.theme.SurfaceDark
import com.warplayer.app.ui.theme.SurfaceElevated
import com.warplayer.app.ui.theme.TextPrimary
import com.warplayer.app.ui.theme.TextSecondary
import com.warplayer.app.ui.video.SheetActionRow
import kotlinx.coroutines.launch

private enum class VaultSection(val label: String) {
    VIDEOS("Private Videos"),
    AUDIO("Private Audio"),
    IMAGES("Private Images"),
    BROWSER("Private Browser"),
    MOODS("Private Moods"),
    PLAYLISTS("Playlists")
}

@Composable
fun PrivateVaultScreen(
    repository: WarPlayerRepository,
    authManager: VaultAuthManager,
    initialMediaType: MediaType,
    isUnlocked: Boolean,
    onUnlockStateChange: (Boolean) -> Unit,
    onCloseVault: () -> Unit,
    onPlayVaultQueue: (List<MediaItemEntity>, Int, Boolean) -> Unit,
    onOpenVaultImages: (List<MediaItemEntity>, Int) -> Unit,
    onShowMessage: (String) -> Unit
) {
    if (!isUnlocked) {
        VaultLockGate(
            authManager = authManager,
            targetMediaType = initialMediaType,
            onUnlocked = { onUnlockStateChange(true) },
            onBack = onCloseVault
        )
    } else {
        UnlockedVaultContent(
            repository = repository,
            authManager = authManager,
            initialMediaType = initialMediaType,
            onLockNow = {
                onUnlockStateChange(false)
                onCloseVault()
            },
            onCloseVault = onCloseVault,
            onPlayVaultQueue = onPlayVaultQueue,
            onOpenVaultImages = onOpenVaultImages,
            onShowMessage = onShowMessage
        )
    }
}

@Composable
private fun VaultLockGate(
    authManager: VaultAuthManager,
    targetMediaType: MediaType,
    onUnlocked: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val isSetup = remember { !authManager.isPinConfigured() }
    var setupStep by remember { mutableStateOf(0) } // 0 = enter new PIN, 1 = confirm PIN
    var firstPin by remember { mutableStateOf("") }
    var enteredPin by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val canBiometric = remember { !isSetup && authManager.isBiometricEnabled() && authManager.canUseBiometrics() }

    LaunchedEffect(canBiometric) {
        if (canBiometric) {
            (context as? FragmentActivity)?.let { act ->
                authManager.promptBiometric(
                    activity = act,
                    onSuccess = onUnlocked,
                    onError = { errorText = it }
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .systemBarsPadding()
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(AccentVault.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = AccentVault, modifier = Modifier.size(36.dp))
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = when {
                    isSetup && setupStep == 0 -> "Create Private Vault PIN"
                    isSetup && setupStep == 1 -> "Confirm Vault PIN"
                    targetMediaType == MediaType.VIDEO -> "Unlock Private Videos"
                    targetMediaType == MediaType.IMAGE -> "Unlock Private Images"
                    else -> "Unlock Private Audio"
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )

        Spacer(Modifier.height(6.dp))
        Text(
            text = "Protects Private Videos, Audio & Images with isolated tags",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        Spacer(Modifier.height(24.dp))

        val pinView = androidx.compose.ui.platform.LocalView.current
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(4) { idx ->
                val filled = idx < enteredPin.length
                val dotSize by androidx.compose.animation.core.animateDpAsState(
                    targetValue = if (filled) 17.dp else 13.dp,
                    animationSpec = androidx.compose.animation.core.spring(
                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                        stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
                    ),
                    label = "pinDotSize"
                )
                val dotColor by androidx.compose.animation.animateColorAsState(
                    targetValue = if (filled) AccentVault else SurfaceElevated,
                    animationSpec = androidx.compose.animation.core.tween(140),
                    label = "pinDotColor"
                )
                Box(
                    modifier = Modifier.size(18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(dotSize)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
            }
        }

        if (errorText != null) {
            Spacer(Modifier.height(12.dp))
            Text(errorText!!, color = DangerRed, style = MaterialTheme.typography.bodySmall)
        }

        Spacer(Modifier.height(28.dp))

        val digits = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("BIO", "0", "DEL")
        )

        digits.forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.padding(vertical = 6.dp)
            ) {
                row.forEach { key ->
                    Box(
                        modifier = Modifier
                            .size(70.dp)
                            .clip(CircleShape)
                            .background(SurfaceCard)
                            .then(
                                Modifier.background(
                                    color = Color.Transparent,
                                    shape = CircleShape
                                )
                            )
                            .clickable {
                                pinView.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                                errorText = null
                                when (key) {
                                    "DEL" -> if (enteredPin.isNotEmpty()) enteredPin = enteredPin.dropLast(1)
                                    "BIO" -> {
                                        if (canBiometric) {
                                            (context as? FragmentActivity)?.let { act ->
                                                authManager.promptBiometric(
                                                    activity = act,
                                                    onSuccess = onUnlocked,
                                                    onError = { errorText = it }
                                                )
                                            }
                                        }
                                    }
                                    else -> {
                                        if (enteredPin.length < 4) {
                                            enteredPin += key
                                            if (enteredPin.length == 4) {
                                                if (isSetup) {
                                                    if (setupStep == 0) {
                                                        firstPin = enteredPin
                                                        enteredPin = ""
                                                        setupStep = 1
                                                    } else {
                                                        if (enteredPin == firstPin) {
                                                            authManager.setPin(enteredPin)
                                                            onUnlocked()
                                                        } else {
                                                            errorText = "PINs didn't match. Try again."
                                                            enteredPin = ""
                                                            firstPin = ""
                                                            setupStep = 0
                                                        }
                                                    }
                                                } else {
                                                    if (authManager.verifyPin(enteredPin)) {
                                                        onUnlocked()
                                                    } else {
                                                        errorText = "Incorrect PIN"
                                                        enteredPin = ""
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        when (key) {
                            "DEL" -> Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Delete", tint = TextPrimary)
                            "BIO" -> Icon(
                                Icons.Default.Fingerprint,
                                contentDescription = "Biometric",
                                tint = if (canBiometric) AccentVault else TextSecondary.copy(alpha = 0.3f),
                                modifier = Modifier.size(30.dp)
                            )
                            else -> Text(key, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                        }
                    }
                }
            }
        }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun UnlockedVaultContent(
    repository: WarPlayerRepository,
    authManager: VaultAuthManager,
    initialMediaType: MediaType,
    onLockNow: () -> Unit,
    onCloseVault: () -> Unit,
    onPlayVaultQueue: (List<MediaItemEntity>, Int, Boolean) -> Unit,
    onOpenVaultImages: (List<MediaItemEntity>, Int) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    // Keep the Private Browser session (live WebView, current page, scroll, history,
    // detected videos & active downloads) alive while switching between tabs inside
    // the Private Vault. Destroy & wipe cookies/cache/storage as soon as the user
    // leaves or locks the Private Vault.
    val browserSession = remember { com.warplayer.app.ui.vault.browser.PrivateBrowserSession() }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            browserSession.destroyAndWipe()
        }
    }

    var activeSection by remember(initialMediaType) {
        mutableStateOf(
            when (initialMediaType) {
                MediaType.VIDEO -> VaultSection.VIDEOS
                MediaType.IMAGE -> VaultSection.IMAGES
                MediaType.AUDIO -> VaultSection.AUDIO
            }
        )
    }
    var currentVideoFolderId by remember { mutableStateOf<Long?>(null) }
    var currentAudioFolderId by remember { mutableStateOf<Long?>(null) }
    var currentImageFolderId by remember { mutableStateOf<Long?>(null) }

    val activeMediaType = when (activeSection) {
        VaultSection.VIDEOS -> MediaType.VIDEO
        VaultSection.IMAGES -> MediaType.IMAGE
        else -> MediaType.AUDIO
    }
    val currentFolderId = when (activeMediaType) {
        MediaType.VIDEO -> currentVideoFolderId
        MediaType.IMAGE -> currentImageFolderId
        MediaType.AUDIO -> currentAudioFolderId
    }

    val allFoldersForType by repository.observeAllVaultFolders(activeMediaType).collectAsState(initial = emptyList())
    val childFolders by repository.observeVaultFolders(activeMediaType, currentFolderId).collectAsState(initial = emptyList())
    val itemsInFolder by repository.observeVaultItemsInFolder(activeMediaType, currentFolderId).collectAsState(initial = emptyList())
    val allItemsForType by repository.observeAllVaultItems(activeMediaType).collectAsState(initial = emptyList())

    val allVaultMedia by repository.observeAllVaultMedia().collectAsState(initial = emptyList())
    val allPrivateImages by repository.observeAllVaultItems(MediaType.IMAGE).collectAsState(initial = emptyList())
    val privateTags by repository.observeTags(TagScope.PRIVATE).collectAsState(initial = emptyList())
    val crossRefs by repository.observeAllTagCrossRefs().collectAsState(initial = emptyList())
    val privatePlaylists by repository.observePlaylists(TagScope.PRIVATE).collectAsState(initial = emptyList())
    val folderCovers by repository.observeFolderCovers().collectAsState(initial = emptyList())
    val folderCoverMap = remember(folderCovers) { folderCovers.associate { it.folderKey to it.coverPath } }

    // View mode (Folders vs flat All Items hiding folders), persisted list/grid columns (1=List, 2/3/4=Grid), & inline search
    val vaultContext = LocalContext.current
    var hideFoldersShowAll by remember { mutableStateOf(false) }
    var videoColumns by remember { mutableStateOf(com.warplayer.app.ui.components.UiPreferences.getVaultVideoColumns(vaultContext)) }
    var imageColumns by remember { mutableStateOf(com.warplayer.app.ui.components.UiPreferences.getVaultImageColumns(vaultContext)) }
    var showTopOverflowMenu by remember { mutableStateOf(false) }
    var showVaultSearch by remember { mutableStateOf(false) }
    var vaultSearchQuery by remember { mutableStateOf("") }
    var vaultSelectedTagIds by remember { mutableStateOf(setOf<Long>()) }

    // Multi-select for batch organizing inside vault
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var showCreateFolder by remember { mutableStateOf(false) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showBatchTagDialog by remember { mutableStateOf(false) }
    var showSecurityDialog by remember { mutableStateOf(false) }
    var showGroupActionsSheet by remember { mutableStateOf(false) }
    var showGroupDeleteConfirm by remember { mutableStateOf(false) }
    var coverTargetItem by remember { mutableStateOf<MediaItemEntity?>(null) }
    var folderCoverTargetKey by remember { mutableStateOf<String?>(null) }
    var pendingFolderCrop by remember { mutableStateOf<Pair<String, Uri>?>(null) }
    var pendingItemCrop by remember { mutableStateOf<Pair<MediaItemEntity, Uri>?>(null) }
    var coverSourceChoiceForFolderKey by remember { mutableStateOf<String?>(null) }
    var coverSourceChoiceForItem by remember { mutableStateOf<MediaItemEntity?>(null) }
    var privateImageGridForFolderKey by remember { mutableStateOf<String?>(null) }
    var privateImageGridForItem by remember { mutableStateOf<MediaItemEntity?>(null) }

    val folderCoverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val key = folderCoverTargetKey
        folderCoverTargetKey = null
        if (uri != null && key != null) {
            pendingFolderCrop = key to uri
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

    var folderActionTarget by remember { mutableStateOf<VaultFolderEntity?>(null) }
    var renamingFolder by remember { mutableStateOf<VaultFolderEntity?>(null) }
    var itemActionTarget by remember { mutableStateOf<MediaItemEntity?>(null) }
    var renamingItem by remember { mutableStateOf<MediaItemEntity?>(null) }
    var tagEditingItem by remember { mutableStateOf<MediaItemEntity?>(null) }
    var addToPlaylistItem by remember { mutableStateOf<MediaItemEntity?>(null) }
    var openedPlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }

    // Private Mood search state (strictly isolated to TagScope.PRIVATE)
    var moodSelectedTagIds by remember { mutableStateOf(setOf<Long>()) }
    var moodMatchMode by remember { mutableStateOf(TagMatchMode.AND) }
    var moodTypeFilter by remember { mutableStateOf<MediaType?>(null) }
    var moodQuery by remember { mutableStateOf("") }

    val tagsByMediaId = remember(privateTags, crossRefs) {
        val map = privateTags.associateBy { it.id }
        crossRefs.groupBy({ it.mediaId }, { map[it.tagId] }).mapValues { it.value.filterNotNull() }
    }

    val breadcrumbs = remember(allFoldersForType, currentFolderId) {
        TagFilterEngine.buildBreadcrumbs(allFoldersForType, currentFolderId)
    }

    val isMediaFolderSection = activeSection == VaultSection.VIDEOS ||
        activeSection == VaultSection.AUDIO ||
        activeSection == VaultSection.IMAGES

    val handleBack: () -> Unit = {
        when {
            selectedIds.isNotEmpty() -> selectedIds = emptySet()
            openedPlaylist != null -> openedPlaylist = null
            isMediaFolderSection && currentFolderId != null -> {
                val parentId = breadcrumbs.dropLast(1).lastOrNull()?.id
                when (activeMediaType) {
                    MediaType.VIDEO -> currentVideoFolderId = parentId
                    MediaType.IMAGE -> currentImageFolderId = parentId
                    MediaType.AUDIO -> currentAudioFolderId = parentId
                }
            }
            else -> onCloseVault()
        }
    }

    BackHandler { handleBack() }

    val importPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                var okCount = 0
                uris.forEach { uri ->
                    val res = repository.importDocumentToVault(uri, activeMediaType, currentFolderId)
                    if (res.isSuccess) okCount++
                }
                val kind = when (activeMediaType) {
                    MediaType.VIDEO -> "video"
                    MediaType.IMAGE -> "image"
                    MediaType.AUDIO -> "audio"
                }
                onShowMessage("Imported $okCount $kind file(s) into Private Vault")
            }
        }
    }

    val playlistMedia by remember(openedPlaylist?.id) {
        openedPlaylist?.let { repository.observePlaylistMedia(it.id) }
            ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    Scaffold(
        containerColor = BgDark,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        topBar = {
            if (activeSection != VaultSection.BROWSER) {
                TopAppBar(
                    windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
                    title = {
                        Text(
                            text = when {
                                selectedIds.isNotEmpty() -> "${selectedIds.size} selected"
                                activeSection == VaultSection.VIDEOS -> "Private Videos"
                                activeSection == VaultSection.AUDIO -> "Private Audio"
                                activeSection == VaultSection.IMAGES -> "Private Images"
                                activeSection == VaultSection.MOODS -> "Private Moods"
                                else -> "Private Playlists"
                            },
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = handleBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                        }
                    },
                    actions = {
                        if (selectedIds.isNotEmpty()) {
                            val visibleForSelectAll = when {
                                openedPlaylist != null -> playlistMedia
                                hideFoldersShowAll || vaultSearchQuery.isNotBlank() || vaultSelectedTagIds.isNotEmpty() -> {
                                    TagFilterEngine.filterMedia(
                                        items = allItemsForType,
                                        crossRefs = crossRefs,
                                        tags = privateTags,
                                        allowedScope = TagScope.PRIVATE,
                                        selectedTagIds = vaultSelectedTagIds,
                                        matchMode = TagMatchMode.AND,
                                        mediaTypeFilter = activeMediaType,
                                        searchQuery = vaultSearchQuery
                                    )
                                }
                                else -> itemsInFolder
                            }
                            if (visibleForSelectAll.isNotEmpty()) {
                                val allVisSelected = visibleForSelectAll.all { it.id in selectedIds }
                                TextButton(
                                    onClick = {
                                        selectedIds = if (allVisSelected) emptySet() else visibleForSelectAll.map { it.id }.toSet()
                                    }
                                ) {
                                    Text(
                                        text = if (allVisSelected) "Clear" else "Select All",
                                        color = AccentVault,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            IconButton(onClick = { showMoveDialog = true }) {
                                Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = "Move", tint = AccentVault)
                            }
                            IconButton(onClick = { showBatchTagDialog = true }) {
                                Icon(Icons.AutoMirrored.Filled.Label, contentDescription = "Tag Selected", tint = AccentOrange)
                            }
                            IconButton(onClick = { showGroupActionsSheet = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Group Actions", tint = AccentVault)
                            }
                        } else {
                            if (isMediaFolderSection) {
                                IconButton(onClick = { showVaultSearch = !showVaultSearch }) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = "Search & Filter by Tags",
                                        tint = if (showVaultSearch || vaultSelectedTagIds.isNotEmpty() || vaultSearchQuery.isNotBlank()) AccentVault else TextPrimary
                                    )
                                }
                            }
                            Box {
                                IconButton(onClick = { showTopOverflowMenu = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "More Options", tint = TextPrimary)
                                }
                                androidx.compose.material3.DropdownMenu(
                                    expanded = showTopOverflowMenu,
                                    onDismissRequest = { showTopOverflowMenu = false }
                                ) {
                                    if (activeSection == VaultSection.VIDEOS || activeSection == VaultSection.IMAGES) {
                                        val isImgSection = activeSection == VaultSection.IMAGES
                                        val activeCols = if (isImgSection) imageColumns else videoColumns
                                        listOf(
                                            1 to "List View",
                                            2 to "Grid (2 across)",
                                            3 to "Grid (3 across)",
                                            4 to "Grid (4 across)"
                                        ).forEach { (cols, label) ->
                                            val isCurrent = activeCols == cols
                                            androidx.compose.material3.DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = label,
                                                        color = if (isCurrent) AccentVault else TextPrimary,
                                                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = if (cols == 1) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                                                        contentDescription = null,
                                                        tint = if (isCurrent) AccentVault else TextSecondary
                                                    )
                                                },
                                                trailingIcon = if (isCurrent) {
                                                    { Icon(Icons.Default.Check, null, tint = AccentVault, modifier = Modifier.size(18.dp)) }
                                                } else null,
                                                onClick = {
                                                    if (isImgSection) {
                                                        imageColumns = cols
                                                        com.warplayer.app.ui.components.UiPreferences.setVaultImageColumns(vaultContext, cols)
                                                    } else {
                                                        videoColumns = cols
                                                        com.warplayer.app.ui.components.UiPreferences.setVaultVideoColumns(vaultContext, cols)
                                                    }
                                                    showTopOverflowMenu = false
                                                }
                                            )
                                        }
                                        androidx.compose.material3.HorizontalDivider(color = com.warplayer.app.ui.theme.BorderSubtle)
                                    }
                                    if (isMediaFolderSection) {
                                        androidx.compose.material3.DropdownMenuItem(
                                            text = { Text("New Subfolder") },
                                            leadingIcon = { Icon(Icons.Default.CreateNewFolder, null, tint = AccentVault) },
                                            onClick = {
                                                showTopOverflowMenu = false
                                                showCreateFolder = true
                                            }
                                        )
                                    }
                                    androidx.compose.material3.DropdownMenuItem(
                                        text = { Text("Vault Security") },
                                        leadingIcon = { Icon(Icons.Default.Security, null, tint = TextPrimary) },
                                        onClick = {
                                            showTopOverflowMenu = false
                                            showSecurityDialog = true
                                        }
                                    )
                                    androidx.compose.material3.DropdownMenuItem(
                                        text = { Text("Lock Vault") },
                                        leadingIcon = { Icon(Icons.Default.LockOpen, null, tint = AccentVault) },
                                        onClick = {
                                            showTopOverflowMenu = false
                                            onLockNow()
                                        }
                                    )
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceDark)
                )
            }
        },
        floatingActionButton = {
            if (isMediaFolderSection) {
                FloatingActionButton(
                    onClick = {
                        val mime = when (activeSection) {
                            VaultSection.VIDEOS -> arrayOf("video/*")
                            VaultSection.IMAGES -> arrayOf("image/*")
                            else -> arrayOf("audio/*")
                        }
                        importPicker.launch(mime)
                    },
                    containerColor = AccentVault,
                    contentColor = Color.White
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Import into Private Folder")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val vaultPillShape = RoundedCornerShape(20.dp)
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(VaultSection.entries) { section ->
                    FilterChip(
                        selected = activeSection == section,
                        onClick = {
                            activeSection = section
                            selectedIds = emptySet()
                            openedPlaylist = null
                        },
                        label = { Text(section.label) },
                        shape = vaultPillShape,
                        leadingIcon = {
                            Icon(
                                imageVector = when (section) {
                                    VaultSection.VIDEOS -> Icons.Default.Videocam
                                    VaultSection.AUDIO -> Icons.Default.Audiotrack
                                    VaultSection.IMAGES -> Icons.Default.Image
                                    VaultSection.BROWSER -> Icons.Default.Search
                                    VaultSection.MOODS -> Icons.Default.Mood
                                    VaultSection.PLAYLISTS -> Icons.AutoMirrored.Filled.QueueMusic
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AccentVault.copy(alpha = 0.28f),
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }
            androidx.compose.material3.HorizontalDivider(
                thickness = 1.dp,
                color = com.warplayer.app.ui.theme.BorderSubtle
            )

            when (activeSection) {
                VaultSection.BROWSER -> {
                    com.warplayer.app.ui.vault.browser.PrivateBrowserScreen(
                        session = browserSession,
                        repository = repository,
                        onShowMessage = onShowMessage
                    )
                }
                VaultSection.VIDEOS, VaultSection.AUDIO, VaultSection.IMAGES -> {
                    // Toggle between Folder view and flat All Items view (hiding all folders)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = !hideFoldersShowAll,
                            onClick = { hideFoldersShowAll = false },
                            label = { Text("Folders") },
                            shape = vaultPillShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentVault.copy(alpha = 0.25f),
                                selectedLabelColor = Color.White
                            )
                        )
                        FilterChip(
                            selected = hideFoldersShowAll,
                            onClick = { hideFoldersShowAll = true },
                            label = { Text("All Items (${allItemsForType.size})") },
                            shape = vaultPillShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentVault.copy(alpha = 0.25f),
                                selectedLabelColor = Color.White
                            )
                        )
                        if (vaultSelectedTagIds.isNotEmpty() || vaultSearchQuery.isNotBlank()) {
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = {
                                vaultSelectedTagIds = emptySet()
                                vaultSearchQuery = ""
                            }) {
                                Text("Clear filter", color = AccentVault)
                            }
                        }
                    }

                    // Inline Private Search & Tag Filter bar
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showVaultSearch || vaultSelectedTagIds.isNotEmpty(),
                        enter = androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(200)) +
                            androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180)),
                        exit = androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(180)) +
                            androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(140))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = vaultSearchQuery,
                                onValueChange = { vaultSearchQuery = it },
                                placeholder = { Text("Search private files or tag names...") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextSecondary) },
                                shape = RoundedCornerShape(24.dp),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (privateTags.isNotEmpty()) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(privateTags, key = { "vtag_${it.id}" }) { tag ->
                                        val isSel = tag.id in vaultSelectedTagIds
                                        FilterChip(
                                            selected = isSel,
                                            onClick = {
                                                vaultSelectedTagIds = if (isSel) vaultSelectedTagIds - tag.id else vaultSelectedTagIds + tag.id
                                            },
                                            label = { Text("#${tag.name}") },
                                            leadingIcon = if (isSel) {
                                                { Icon(Icons.Default.Check, null, Modifier.size(15.dp)) }
                                            } else null,
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = Color(tag.colorHex).copy(alpha = 0.28f),
                                                selectedLabelColor = Color(tag.colorHex)
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    val isFiltering = vaultSearchQuery.isNotBlank() || vaultSelectedTagIds.isNotEmpty()
                    val showFlatList = hideFoldersShowAll || isFiltering

                    val displayedItems = remember(
                        showFlatList,
                        allItemsForType,
                        itemsInFolder,
                        crossRefs,
                        privateTags,
                        vaultSelectedTagIds,
                        vaultSearchQuery,
                        activeMediaType
                    ) {
                        if (!showFlatList) {
                            itemsInFolder
                        } else {
                            TagFilterEngine.filterMedia(
                                items = allItemsForType,
                                crossRefs = crossRefs,
                                tags = privateTags,
                                allowedScope = TagScope.PRIVATE,
                                selectedTagIds = vaultSelectedTagIds,
                                matchMode = TagMatchMode.AND,
                                mediaTypeFilter = activeMediaType,
                                searchQuery = vaultSearchQuery
                            )
                        }
                    }

                    // Breadcrumb navigation only when viewing nested folders
                    if (!showFlatList) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item {
                                Text(
                                    text = when (activeMediaType) {
                                        MediaType.VIDEO -> "Private Videos"
                                        MediaType.IMAGE -> "Private Images"
                                        MediaType.AUDIO -> "Private Audio"
                                    },
                                    color = if (currentFolderId == null) AccentVault else TextSecondary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            when (activeMediaType) {
                                                MediaType.VIDEO -> currentVideoFolderId = null
                                                MediaType.IMAGE -> currentImageFolderId = null
                                                MediaType.AUDIO -> currentAudioFolderId = null
                                            }
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                            items(breadcrumbs, key = { it.id }) { crumb ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.ChevronRight, null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = crumb.name,
                                        color = if (crumb.id == currentFolderId) AccentVault else TextSecondary,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable {
                                                when (activeMediaType) {
                                                    MediaType.VIDEO -> currentVideoFolderId = crumb.id
                                                    MediaType.IMAGE -> currentImageFolderId = crumb.id
                                                    MediaType.AUDIO -> currentAudioFolderId = crumb.id
                                                }
                                            }
                                            .padding(horizontal = 6.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    val activeGridCols = when (activeSection) {
                        VaultSection.VIDEOS -> videoColumns
                        VaultSection.IMAGES -> imageColumns
                        else -> 1
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(if (activeGridCols >= 4) 6.dp else 8.dp)
                    ) {
                        if (!showFlatList) {
                            items(childFolders, key = { "folder_${it.id}" }) { folder ->
                                val folderKey = "vault_f_${folder.id}"
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(SurfaceCard)
                                        .clickable {
                                            when (activeMediaType) {
                                                MediaType.VIDEO -> currentVideoFolderId = folder.id
                                                MediaType.IMAGE -> currentImageFolderId = folder.id
                                                MediaType.AUDIO -> currentAudioFolderId = folder.id
                                            }
                                        }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    com.warplayer.app.ui.components.FolderCoverThumbnail(
                                        customCoverPath = folderCoverMap[folderKey],
                                        fallbackSample = null,
                                        accentColor = AccentVault
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(folder.name, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                        Text("Private Subfolder", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                                    }
                                    IconButton(onClick = { folderActionTarget = folder }) {
                                        Icon(Icons.Default.MoreVert, contentDescription = "Folder Options", tint = TextSecondary)
                                    }
                                }
                            }
                        }

                        if ((showFlatList || childFolders.isEmpty()) && displayedItems.isEmpty()) {
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = when (activeMediaType) {
                                            MediaType.VIDEO -> Icons.Default.Videocam
                                            MediaType.IMAGE -> Icons.Default.Image
                                            MediaType.AUDIO -> Icons.Default.Audiotrack
                                        },
                                        contentDescription = null,
                                        tint = AccentVault.copy(alpha = 0.6f),
                                        modifier = Modifier.size(52.dp)
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    val folderTypeName = when (activeMediaType) {
                                        MediaType.VIDEO -> "Private Video"
                                        MediaType.IMAGE -> "Private Images"
                                        MediaType.AUDIO -> "Private Audio"
                                    }
                                    Text(
                                        text = if (isFiltering) "No matching private items"
                                        else "Empty $folderTypeName folder",
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = if (isFiltering) "Try clearing a tag filter or search term."
                                        else "Tap + to import files here, or open the 3-dot menu to create nested subfolders.",
                                        color = TextSecondary,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        } else if ((activeSection == VaultSection.VIDEOS || activeSection == VaultSection.IMAGES) && activeGridCols > 1) {
                            val gridSpacing = if (activeGridCols >= 4) 6.dp else 8.dp
                            items(
                                displayedItems.chunked(activeGridCols),
                                key = { row -> "vgrid_${activeSection.name}_${activeGridCols}_${row.first().id}" }
                            ) { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(gridSpacing)
                                ) {
                                    rowItems.forEach { item ->
                                        val idx = displayedItems.indexOf(item)
                                        val isSelected = item.id in selectedIds
                                        com.warplayer.app.ui.components.MediaGridCard(
                                            item = item,
                                            tags = tagsByMediaId[item.id].orEmpty(),
                                            selected = isSelected,
                                            columns = activeGridCols,
                                            onClick = {
                                                if (selectedIds.isNotEmpty()) {
                                                    selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                                } else if (item.mediaType == MediaType.IMAGE) {
                                                    onOpenVaultImages(displayedItems, idx)
                                                } else {
                                                    onPlayVaultQueue(displayedItems, idx, false)
                                                }
                                            },
                                            onThumbnailClick = if (item.mediaType == MediaType.IMAGE) null else {
                                                { selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id }
                                            },
                                            onLongClick = {
                                                if (item.mediaType == MediaType.IMAGE && selectedIds.isEmpty()) {
                                                    selectedIds = setOf(item.id)
                                                } else {
                                                    if (!isSelected) selectedIds = selectedIds + item.id
                                                    showGroupActionsSheet = true
                                                }
                                            },
                                            onMenuClick = { itemActionTarget = item },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    repeat(activeGridCols - rowItems.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        } else {
                            itemsIndexed(displayedItems, key = { _, it -> it.id }) { idx, item ->
                                val isSelected = item.id in selectedIds
                                MediaItemRow(
                                    item = item,
                                    tags = tagsByMediaId[item.id].orEmpty(),
                                    selected = isSelected,
                                    onClick = {
                                        if (selectedIds.isNotEmpty()) {
                                            selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                        } else if (item.mediaType == MediaType.IMAGE) {
                                            onOpenVaultImages(displayedItems, idx)
                                        } else {
                                            onPlayVaultQueue(displayedItems, idx, false)
                                        }
                                    },
                                    onThumbnailClick = if (item.mediaType == MediaType.IMAGE) null else {
                                        { selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id }
                                    },
                                    onLongClick = {
                                        if (item.mediaType == MediaType.IMAGE && selectedIds.isEmpty()) {
                                            selectedIds = setOf(item.id)
                                        } else {
                                            if (!isSelected) selectedIds = selectedIds + item.id
                                            showGroupActionsSheet = true
                                        }
                                    },
                                    onMenuClick = { itemActionTarget = item }
                                )
                            }
                        }
                    }
                }

                VaultSection.MOODS -> {
                    val filteredMoodItems = remember(allVaultMedia, crossRefs, privateTags, moodSelectedTagIds, moodMatchMode, moodTypeFilter, moodQuery) {
                        TagFilterEngine.filterMedia(
                            items = allVaultMedia,
                            crossRefs = crossRefs,
                            tags = privateTags,
                            allowedScope = TagScope.PRIVATE,
                            selectedTagIds = moodSelectedTagIds,
                            matchMode = moodMatchMode,
                            mediaTypeFilter = moodTypeFilter,
                            searchQuery = moodQuery
                        )
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            OutlinedTextField(
                                value = moodQuery,
                                onValueChange = { moodQuery = it },
                                placeholder = { Text("Search private audio & videos by mood or tag...") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(SurfaceCard)
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Isolated Private Tags", color = AccentVault, fontWeight = FontWeight.SemiBold)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    privateTags.forEach { tag ->
                                        val sel = tag.id in moodSelectedTagIds
                                        FilterChip(
                                            selected = sel,
                                            onClick = {
                                                moodSelectedTagIds = if (sel) moodSelectedTagIds - tag.id else moodSelectedTagIds + tag.id
                                            },
                                            label = { Text("#${tag.name}") },
                                            leadingIcon = if (sel) {
                                                { Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }
                                            } else null,
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = Color(tag.colorHex).copy(alpha = 0.28f),
                                                selectedLabelColor = Color(tag.colorHex)
                                            )
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(selected = moodMatchMode == TagMatchMode.AND, onClick = { moodMatchMode = TagMatchMode.AND }, label = { Text("ALL") })
                                    FilterChip(selected = moodMatchMode == TagMatchMode.OR, onClick = { moodMatchMode = TagMatchMode.OR }, label = { Text("ANY") })
                                    Spacer(Modifier.weight(1f))
                                    FilterChip(selected = moodTypeFilter == null, onClick = { moodTypeFilter = null }, label = { Text("All") })
                                    FilterChip(selected = moodTypeFilter == MediaType.AUDIO, onClick = { moodTypeFilter = MediaType.AUDIO }, label = { Text("Audio") })
                                    FilterChip(selected = moodTypeFilter == MediaType.VIDEO, onClick = { moodTypeFilter = MediaType.VIDEO }, label = { Text("Video") })
                                }
                            }
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = { onPlayVaultQueue(filteredMoodItems, 0, false) },
                                    enabled = filteredMoodItems.isNotEmpty(),
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentVault),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.PlayArrow, null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Play (${filteredMoodItems.size})")
                                }
                                OutlinedButton(
                                    onClick = { onPlayVaultQueue(filteredMoodItems, 0, true) },
                                    enabled = filteredMoodItems.isNotEmpty(),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Shuffle, null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Shuffle")
                                }
                            }
                        }
                        itemsIndexed(filteredMoodItems, key = { _, it -> it.id }) { idx, item ->
                            MediaItemRow(
                                item = item,
                                tags = tagsByMediaId[item.id].orEmpty(),
                                onClick = {
                                    if (item.mediaType == MediaType.IMAGE) {
                                        val imgs = filteredMoodItems.filter { it.mediaType == MediaType.IMAGE }
                                        val imgIdx = imgs.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                                        onOpenVaultImages(imgs, imgIdx)
                                    } else {
                                        onPlayVaultQueue(filteredMoodItems, idx, false)
                                    }
                                },
                                onMenuClick = { tagEditingItem = item }
                            )
                        }
                    }
                }

                VaultSection.PLAYLISTS -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (openedPlaylist == null) {
                            item {
                                Button(
                                    onClick = { showCreatePlaylist = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentVault),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Add, null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("New Private Playlist")
                                }
                            }
                            items(privatePlaylists, key = { it.id }) { pl ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(SurfaceCard)
                                        .clickable { openedPlaylist = pl }
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.QueueMusic, null, tint = AccentVault)
                                    Spacer(Modifier.width(12.dp))
                                    Text(pl.name, color = TextPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { scope.launch { repository.deletePlaylist(pl) } }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = DangerRed)
                                    }
                                }
                            }
                        } else {
                            item {
                                TextButton(onClick = { openedPlaylist = null }) {
                                    Text("← Back to Private Playlists", color = AccentVault)
                                }
                            }
                            itemsIndexed(playlistMedia, key = { _, it -> it.id }) { idx, item ->
                                MediaItemRow(
                                    item = item,
                                    tags = tagsByMediaId[item.id].orEmpty(),
                                    onClick = { onPlayVaultQueue(playlistMedia, idx, false) },
                                    onMenuClick = { itemActionTarget = item }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // --- Dialogs & Action Sheets ---

    if (showCreateFolder) {
        SimpleTextInputDialog(
            title = "New ${if (activeMediaType == MediaType.VIDEO) "Private Video" else "Private Audio"} Subfolder",
            label = "Folder name",
            confirmLabel = "Create",
            onConfirm = { name ->
                scope.launch {
                    repository.createVaultFolder(name, activeMediaType, currentFolderId)
                    onShowMessage("Created folder '$name'")
                }
                showCreateFolder = false
            },
            onDismiss = { showCreateFolder = false }
        )
    }

    if (showCreatePlaylist) {
        SimpleTextInputDialog(
            title = "New Private Playlist",
            label = "Playlist name",
            confirmLabel = "Create",
            onConfirm = { name ->
                scope.launch { repository.createPlaylist(name, TagScope.PRIVATE) }
                showCreatePlaylist = false
            },
            onDismiss = { showCreatePlaylist = false }
        )
    }

    folderActionTarget?.let { folder ->
        val folderKey = "vault_f_${folder.id}"
        ModalBottomSheet(onDismissRequest = { folderActionTarget = null }, containerColor = SurfaceCard) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                Text(folder.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                SheetActionRow(Icons.Default.Image, "Change Folder Cover", AccentVault) {
                    folderActionTarget = null
                    coverSourceChoiceForFolderKey = folderKey
                }
                if (folderCoverMap.containsKey(folderKey)) {
                    SheetActionRow(Icons.Default.Restore, "Reset Folder Cover", TextSecondary) {
                        folderActionTarget = null
                        scope.launch {
                            repository.clearFolderCover(folderKey)
                            onShowMessage("Reset private folder cover")
                        }
                    }
                }
                SheetActionRow(Icons.Default.Edit, "Rename Subfolder", AccentVault) {
                    folderActionTarget = null
                    renamingFolder = folder
                }
                SheetActionRow(Icons.Default.Delete, "Delete Subfolder (keeps files)", DangerRed) {
                    folderActionTarget = null
                    scope.launch {
                        repository.deleteVaultFolder(folder)
                        onShowMessage("Deleted folder '${folder.name}' (files moved up)")
                    }
                }
            }
        }
    }

    renamingFolder?.let { folder ->
        SimpleTextInputDialog(
            title = "Rename Subfolder",
            label = "New name",
            initialValue = folder.name,
            onConfirm = { newName ->
                scope.launch { repository.renameVaultFolder(folder.id, newName) }
                renamingFolder = null
            },
            onDismiss = { renamingFolder = null }
        )
    }

    itemActionTarget?.let { item ->
        ModalBottomSheet(onDismissRequest = { itemActionTarget = null }, containerColor = SurfaceCard) {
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
                SheetActionRow(Icons.Default.Image, "Change Cover Photo", AccentVault) {
                    itemActionTarget = null
                    coverSourceChoiceForItem = item
                }
                if (!item.customCoverPath.isNullOrBlank()) {
                    SheetActionRow(Icons.Default.Restore, "Reset Cover Photo", TextSecondary) {
                        itemActionTarget = null
                        scope.launch {
                            repository.clearCustomCover(item)
                            onShowMessage("Reset cover photo")
                        }
                    }
                }
                SheetActionRow(Icons.AutoMirrored.Filled.Label, "Edit Private Tags / Mood", AccentVault) {
                    itemActionTarget = null
                    tagEditingItem = item
                }
                SheetActionRow(Icons.AutoMirrored.Filled.DriveFileMove, "Move to Subfolder", AccentVault) {
                    itemActionTarget = null
                    selectedIds = setOf(item.id)
                    showMoveDialog = true
                }
                SheetActionRow(Icons.AutoMirrored.Filled.PlaylistAdd, "Add to Private Playlist", AccentVault) {
                    itemActionTarget = null
                    addToPlaylistItem = item
                }
                SheetActionRow(Icons.Default.Edit, "Rename", TextPrimary) {
                    itemActionTarget = null
                    renamingItem = item
                }
                SheetActionRow(Icons.Default.Unarchive, "Restore to Public Storage", AccentOrange) {
                    itemActionTarget = null
                    scope.launch {
                        val res = repository.restoreVaultItemToPublic(item)
                        onShowMessage(if (res.isSuccess) "Restored '${item.title}' to public storage" else "Restore failed")
                    }
                }
                SheetActionRow(Icons.Default.Delete, "Delete Permanently", DangerRed) {
                    itemActionTarget = null
                    scope.launch {
                        repository.deleteVaultItemPermanently(item)
                        onShowMessage("Deleted '${item.title}'")
                    }
                }
            }
        }
    }

    val selectedVaultItems = remember(allVaultMedia, selectedIds) {
        allVaultMedia.filter { it.id in selectedIds }
    }

    if (showGroupActionsSheet && selectedVaultItems.isNotEmpty()) {
        ModalBottomSheet(onDismissRequest = { showGroupActionsSheet = false }, containerColor = SurfaceCard) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    "${selectedVaultItems.size} Private Item(s) Selected",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                val allSelectedImages = selectedVaultItems.all { it.mediaType == MediaType.IMAGE }
                SheetActionRow(
                    icon = if (allSelectedImages) Icons.Default.Image else Icons.Default.PlayArrow,
                    label = if (allSelectedImages) "View Selected (${selectedVaultItems.size})" else "Play Selected (${selectedVaultItems.size})",
                    tint = AccentVault
                ) {
                    val toOpen = selectedVaultItems
                    showGroupActionsSheet = false
                    selectedIds = emptySet()
                    if (allSelectedImages) onOpenVaultImages(toOpen, 0)
                    else onPlayVaultQueue(toOpen.filter { it.mediaType != MediaType.IMAGE }, 0, false)
                }
                SheetActionRow(Icons.AutoMirrored.Filled.DriveFileMove, "Move Selected to Subfolder", AccentVault) {
                    showGroupActionsSheet = false
                    showMoveDialog = true
                }
                SheetActionRow(Icons.AutoMirrored.Filled.Label, "Tag Selected", AccentVault) {
                    showGroupActionsSheet = false
                    showBatchTagDialog = true
                }
                SheetActionRow(Icons.Default.Unarchive, "Restore All to Public Storage", AccentOrange) {
                    val toRestore = selectedVaultItems
                    showGroupActionsSheet = false
                    selectedIds = emptySet()
                    scope.launch {
                        var ok = 0
                        toRestore.forEach { if (repository.restoreVaultItemToPublic(it).isSuccess) ok++ }
                        onShowMessage("Restored $ok item(s) to public storage")
                    }
                }
                SheetActionRow(Icons.Default.Delete, "Delete Selected Permanently", DangerRed) {
                    showGroupActionsSheet = false
                    showGroupDeleteConfirm = true
                }
            }
        }
    }

    if (showGroupDeleteConfirm && selectedVaultItems.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showGroupDeleteConfirm = false },
            title = { Text("Delete ${selectedVaultItems.size} Private Item(s)?", color = TextPrimary) },
            text = { Text("This will permanently delete the selected files from your Private Vault.", color = TextSecondary) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                    onClick = {
                        val toDelete = selectedVaultItems
                        showGroupDeleteConfirm = false
                        selectedIds = emptySet()
                        scope.launch {
                            toDelete.forEach { repository.deleteVaultItemPermanently(it) }
                            onShowMessage("Deleted ${toDelete.size} item(s)")
                        }
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showGroupDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    renamingItem?.let { item ->
        SimpleTextInputDialog(
            title = "Rename File",
            label = "Title",
            initialValue = item.title,
            onConfirm = { newTitle ->
                scope.launch { repository.renameMedia(item.id, newTitle) }
                renamingItem = null
            },
            onDismiss = { renamingItem = null }
        )
    }

    tagEditingItem?.let { item ->
        val assigned = tagsByMediaId[item.id].orEmpty().map { it.id }.toSet()
        TagPickerDialog(
            title = "Private Tags for ${item.title}",
            availableTags = privateTags,
            assignedTagIds = assigned,
            onToggleTag = { tag, add ->
                scope.launch {
                    if (add) repository.assignTagToMedia(listOf(item.id), tag.id)
                    else repository.removeTagFromMedia(item.id, tag.id)
                }
            },
            onCreateTag = { name, color ->
                scope.launch {
                    val id = repository.createTag(name, color, TagScope.PRIVATE)
                    if (id > 0) repository.assignTagToMedia(listOf(item.id), id)
                }
            },
            onDismiss = { tagEditingItem = null }
        )
    }

    if (showBatchTagDialog && selectedIds.isNotEmpty()) {
        val batchAssigned = remember(selectedIds, tagsByMediaId) {
            selectedIds.map { id -> tagsByMediaId[id].orEmpty().map { it.id }.toSet() }
                .reduceOrNull { acc, set -> acc.intersect(set) }
                .orEmpty()
        }
        TagPickerDialog(
            title = "Private Tags (${selectedIds.size} items)",
            availableTags = privateTags,
            assignedTagIds = batchAssigned,
            onToggleTag = { tag, add ->
                val ids = selectedIds.toList()
                scope.launch {
                    if (add) {
                        repository.assignTagToMedia(ids, tag.id)
                        onShowMessage("Tagged ${ids.size} items with #${tag.name}")
                    } else {
                        repository.removeTagFromMediaBatch(ids, tag.id)
                        onShowMessage("Removed #${tag.name} from ${ids.size} items")
                    }
                }
            },
            onCreateTag = { name, color ->
                val ids = selectedIds.toList()
                scope.launch {
                    val id = repository.createTag(name, color, TagScope.PRIVATE)
                    if (id > 0) {
                        repository.assignTagToMedia(ids, id)
                        onShowMessage("Tagged ${ids.size} items with #$name")
                    }
                }
            },
            onDismiss = {
                showBatchTagDialog = false
                selectedIds = emptySet()
            }
        )
    }

    if (showMoveDialog && selectedIds.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showMoveDialog = false },
            title = { Text("Move to Vault Folder", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(SurfaceDark)
                            .clickable {
                                scope.launch {
                                    repository.moveVaultItemsToFolder(selectedIds.toList(), null)
                                    onShowMessage("Moved to Vault Root")
                                    selectedIds = emptySet()
                                    showMoveDialog = false
                                }
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Folder, null, tint = AccentVault)
                        Spacer(Modifier.width(10.dp))
                        Text("Vault Root", color = TextPrimary)
                    }
                    allFoldersForType.forEach { folder ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(SurfaceDark)
                                .clickable {
                                    scope.launch {
                                        repository.moveVaultItemsToFolder(selectedIds.toList(), folder.id)
                                        onShowMessage("Moved to '${folder.name}'")
                                        selectedIds = emptySet()
                                        showMoveDialog = false
                                    }
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Folder, null, tint = AccentVault)
                            Spacer(Modifier.width(10.dp))
                            Text(folder.name, color = TextPrimary)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMoveDialog = false }) { Text("Cancel") }
            }
        )
    }

    addToPlaylistItem?.let { item ->
        com.warplayer.app.ui.components.AddToPlaylistDialog(
            title = "Add to Private Playlist",
            playlists = privatePlaylists,
            accentColor = AccentVault,
            onSelectPlaylist = { pl ->
                scope.launch {
                    repository.addMediaToPlaylist(pl.id, listOf(item.id))
                    onShowMessage("Added to ${pl.name}")
                }
                addToPlaylistItem = null
            },
            onCreateAndAdd = { name ->
                scope.launch {
                    val plId = repository.createPlaylist(name, TagScope.PRIVATE, item.mediaType)
                    repository.addMediaToPlaylist(plId, listOf(item.id))
                    onShowMessage("Created '$name' & added item")
                }
                addToPlaylistItem = null
            },
            onDismiss = { addToPlaylistItem = null }
        )
    }

    if (showSecurityDialog) {
        var bioEnabled by remember { mutableStateOf(authManager.isBiometricEnabled()) }
        var secureFlag by remember { mutableStateOf(authManager.isSecureFlagEnabled()) }
        var hideNotif by remember { mutableStateOf(authManager.isPrivateNotificationHidden()) }
        AlertDialog(
            onDismissRequest = { showSecurityDialog = false },
            title = { Text("Vault Privacy Settings", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Biometric Unlock", color = TextPrimary)
                        Switch(checked = bioEnabled, onCheckedChange = {
                            bioEnabled = it
                            authManager.setBiometricEnabled(it)
                        })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Block Screenshots in Vault", color = TextPrimary)
                        Switch(checked = secureFlag, onCheckedChange = {
                            secureFlag = it
                            authManager.setSecureFlagEnabled(it)
                        })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Hide Titles on Lock Screen", color = TextPrimary)
                        Switch(checked = hideNotif, onCheckedChange = {
                            hideNotif = it
                            authManager.setPrivateNotificationHidden(it)
                        })
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSecurityDialog = false }) { Text("Done", color = AccentVault) } }
        )
    }

    pendingFolderCrop?.let { (key, uri) ->
        com.warplayer.app.ui.components.CoverCropDialog(
            imageUri = uri,
            title = "Adjust Private Folder Cover",
            defaultAspect = com.warplayer.app.ui.components.CoverAspectPreset.SQUARE,
            accentColor = AccentVault,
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
            title = "Adjust Private Cover",
            defaultAspect = if (target.mediaType == MediaType.VIDEO) {
                com.warplayer.app.ui.components.CoverAspectPreset.VIDEO
            } else {
                com.warplayer.app.ui.components.CoverAspectPreset.SQUARE
            },
            showCircleGuide = target.mediaType == MediaType.AUDIO,
            accentColor = AccentVault,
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

    // Cover source choice sheet for Private Folders
    coverSourceChoiceForFolderKey?.let { folderKey ->
        ModalBottomSheet(onDismissRequest = { coverSourceChoiceForFolderKey = null }, containerColor = SurfaceCard) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    "Choose Folder Cover From",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                SheetActionRow(
                    Icons.Default.Lock,
                    "Private Images (${allPrivateImages.size})",
                    AccentVault
                ) {
                    coverSourceChoiceForFolderKey = null
                    privateImageGridForFolderKey = folderKey
                }
                SheetActionRow(Icons.Default.Image, "Device Gallery", TextPrimary) {
                    coverSourceChoiceForFolderKey = null
                    folderCoverTargetKey = folderKey
                    folderCoverPicker.launch("image/*")
                }
            }
        }
    }

    // Cover source choice sheet for Private Audio / Video items
    coverSourceChoiceForItem?.let { item ->
        ModalBottomSheet(onDismissRequest = { coverSourceChoiceForItem = null }, containerColor = SurfaceCard) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    "Choose Cover Photo From",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                SheetActionRow(
                    Icons.Default.Lock,
                    "Private Images (${allPrivateImages.size})",
                    AccentVault
                ) {
                    coverSourceChoiceForItem = null
                    privateImageGridForItem = item
                }
                SheetActionRow(Icons.Default.Image, "Device Gallery", TextPrimary) {
                    coverSourceChoiceForItem = null
                    coverTargetItem = item
                    coverPicker.launch("image/*")
                }
            }
        }
    }

    // In-app Private Images grid picker (never leaves the Private Vault)
    val pickingForFolder = privateImageGridForFolderKey
    val pickingForItem = privateImageGridForItem
    if (pickingForFolder != null || pickingForItem != null) {
        ModalBottomSheet(
            onDismissRequest = {
                privateImageGridForFolderKey = null
                privateImageGridForItem = null
            },
            containerColor = SurfaceCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    "Pick a Private Image",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Spacer(Modifier.height(10.dp))
                if (allPrivateImages.isEmpty()) {
                    Text(
                        "No private images in your vault yet. Move or import images into Private Images first, or pick from Device Gallery.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(380.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(allPrivateImages.chunked(3), key = { row -> "priv_pick_${row.first().id}" }) { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowItems.forEach { img ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(104.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(SurfaceElevated)
                                            .clickable {
                                                val imgUri = img.filePath
                                                    ?.takeIf { it.isNotBlank() }
                                                    ?.let { Uri.fromFile(java.io.File(it)) }
                                                    ?: Uri.parse(img.uri)
                                                if (pickingForFolder != null) {
                                                    pendingFolderCrop = pickingForFolder to imgUri
                                                    privateImageGridForFolderKey = null
                                                } else if (pickingForItem != null) {
                                                    pendingItemCrop = pickingForItem to imgUri
                                                    privateImageGridForItem = null
                                                }
                                            }
                                    ) {
                                        com.warplayer.app.ui.components.MediaThumbnail(
                                            item = img,
                                            modifier = Modifier.fillMaxSize(),
                                            iconSize = 26.dp
                                        )
                                    }
                                }
                                repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
