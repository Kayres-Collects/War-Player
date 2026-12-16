package com.warplayer.app

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.warplayer.app.data.local.db.MediaItemEntity
import com.warplayer.app.data.local.db.MediaSourceType
import com.warplayer.app.data.local.db.MediaType
import com.warplayer.app.ui.audio.AudioLibraryScreen
import com.warplayer.app.ui.components.MiniPlayerBar
import com.warplayer.app.ui.images.ImageViewerScreen
import com.warplayer.app.ui.images.ImagesLibraryScreen
import com.warplayer.app.ui.network.NetworkScreen
import com.warplayer.app.ui.player.AudioPlayerScreen
import com.warplayer.app.ui.player.VideoPlayerScreen
import com.warplayer.app.ui.tags.MoodTagsScreen
import com.warplayer.app.ui.theme.AccentOrange
import com.warplayer.app.ui.theme.BgDark
import com.warplayer.app.ui.theme.BorderSubtle
import com.warplayer.app.ui.theme.SurfaceDark
import com.warplayer.app.ui.theme.TextSecondary
import com.warplayer.app.ui.theme.WarPlayerTheme
import com.warplayer.app.ui.vault.PrivateVaultScreen
import com.warplayer.app.ui.video.VideoLibraryScreen
import androidx.compose.material.icons.filled.PhotoLibrary
import kotlinx.coroutines.launch

private enum class MainTab(val label: String, val icon: ImageVector) {
    VIDEO("Video", Icons.Default.VideoLibrary),
    AUDIO("Audio", Icons.Default.LibraryMusic),
    IMAGES("Images", Icons.Default.PhotoLibrary),
    MOOD("Mood", Icons.Default.Mood),
    NETWORK("Network", Icons.Default.Cloud)
}

private enum class ActiveOverlayPlayer {
    NONE,
    VIDEO,
    AUDIO,
    IMAGE
}

class MainActivity : AppCompatActivity() {

    private val isInPipModeState = mutableStateOf(false)
    private val isAppSwitcherOverlayActiveState = mutableStateOf(false)
    private val isVaultUnlockedState = mutableStateOf(false)
    private val privateVaultOpenForState = mutableStateOf<MediaType?>(null)
    private val activeOverlayPlayerState = mutableStateOf(ActiveOverlayPlayer.NONE)

    private val app: WarPlayerApp
        get() = application as WarPlayerApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        handleExternalIntent(intent)

        setContent {
            WarPlayerTheme {
                WarPlayerRoot(
                    app = app,
                    isInPipMode = isInPipModeState.value,
                    isAppSwitcherOverlayActive = isAppSwitcherOverlayActiveState.value,
                    isVaultUnlocked = isVaultUnlockedState.value,
                    privateVaultOpenFor = privateVaultOpenForState.value,
                    activeOverlay = activeOverlayPlayerState.value,
                    onVaultUnlockChange = { unlocked ->
                        isVaultUnlockedState.value = unlocked
                        refreshSecureWindowFlag()
                    },
                    onOpenPrivateVault = { mediaType ->
                        privateVaultOpenForState.value = mediaType
                        refreshSecureWindowFlag()
                    },
                    onClosePrivateVault = {
                        privateVaultOpenForState.value = null
                        refreshSecureWindowFlag()
                    },
                    onPrivateSecurityChange = { secure ->
                        updateSecureWindowFlag(secure)
                    },
                    onOpenPlayer = { overlay -> activeOverlayPlayerState.value = overlay },
                    onEnterPip = { enterVideoPipMode() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleExternalIntent(intent)
    }

    private fun handleExternalIntent(intent: Intent?) {
        val uri: Uri = intent?.data ?: return
        if (intent.action == Intent.ACTION_VIEW) {
            val mime = intent.type ?: contentResolver.getType(uri)
            val isAudio = mime?.startsWith("audio/") == true
            val item = MediaItemEntity(
                id = "ext_${uri.toString().hashCode()}",
                title = uri.lastPathSegment ?: "External Media",
                uri = uri.toString(),
                mimeType = mime,
                mediaType = if (isAudio) MediaType.AUDIO else MediaType.VIDEO,
                sourceType = MediaSourceType.NETWORK,
                folderName = "External"
            )
            app.playerController.playSingle(item, audioOnlyBackground = isAudio)
            activeOverlayPlayerState.value = if (isAudio) ActiveOverlayPlayer.AUDIO else ActiveOverlayPlayer.VIDEO
        }
    }

    private fun isPrivateMediaLoaded(): Boolean =
        app.playerController.state.value.currentItem?.sourceType == MediaSourceType.VAULT_PRIVATE

    private fun refreshSecureWindowFlag() {
        val privateVaultVisible = isVaultUnlockedState.value && privateVaultOpenForState.value != null
        updateSecureWindowFlag(privateVaultVisible || isPrivateMediaLoaded())
    }

    private fun updateSecureWindowFlag(secure: Boolean) {
        if (secure) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun enterVideoPipMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Never auto-enter PiP when playing private vault video (keeps it hidden when switching apps)
        if (activeOverlayPlayerState.value == ActiveOverlayPlayer.VIDEO &&
            app.playerController.state.value.isPlaying &&
            !isPrivateMediaLoaded()
        ) {
            enterVideoPipMode()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState.value = isInPictureInPictureMode
    }

    override fun onPause() {
        super.onPause()
        if (!isInPictureInPictureMode) {
            isAppSwitcherOverlayActiveState.value = true
            refreshSecureWindowFlag()
        }
    }

    override fun onStop() {
        super.onStop()
        // Auto-lock and close Private Vault when app goes to background (unless in PiP)
        if (!isInPictureInPictureMode && (isVaultUnlockedState.value || privateVaultOpenForState.value != null)) {
            isVaultUnlockedState.value = false
            privateVaultOpenForState.value = null
        }
        // Keep FLAG_SECURE active if private video/audio is still loaded/playing
        refreshSecureWindowFlag()
    }

    override fun onResume() {
        super.onResume()
        isAppSwitcherOverlayActiveState.value = false
        refreshSecureWindowFlag()
        if (hasMediaPermissions()) {
            lifecycleScope.launch { app.repository.refreshPublicLibrary() }
        }
    }

    private fun hasMediaPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }
}

@Composable
private fun WarPlayerRoot(
    app: WarPlayerApp,
    isInPipMode: Boolean,
    isAppSwitcherOverlayActive: Boolean,
    isVaultUnlocked: Boolean,
    privateVaultOpenFor: MediaType?,
    activeOverlay: ActiveOverlayPlayer,
    onVaultUnlockChange: (Boolean) -> Unit,
    onOpenPrivateVault: (MediaType) -> Unit,
    onClosePrivateVault: () -> Unit,
    onPrivateSecurityChange: (Boolean) -> Unit,
    onOpenPlayer: (ActiveOverlayPlayer) -> Unit,
    onEnterPip: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val playbackState by app.playerController.state.collectAsState()
    var currentTab by remember { mutableStateOf(MainTab.VIDEO) }
    var viewerImages by remember { mutableStateOf<List<MediaItemEntity>>(emptyList()) }
    var viewerInitialIndex by remember { mutableStateOf(0) }

    val requiredPermissions = remember {
        buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.READ_MEDIA_VIDEO)
                add(Manifest.permission.READ_MEDIA_AUDIO)
                add(Manifest.permission.READ_MEDIA_IMAGES)
                add(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }.toTypedArray()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        scope.launch { app.repository.refreshPublicLibrary() }
    }

    // Automatic in-app update check against GitHub Releases
    val context = androidx.compose.ui.platform.LocalContext.current
    var availableUpdate by remember { mutableStateOf<com.warplayer.app.updater.AppUpdateInfo?>(null) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var downloadProgress by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var downloadedApkFile by remember { mutableStateOf<java.io.File?>(null) }
    var updateError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        permissionLauncher.launch(requiredPermissions)
        availableUpdate = com.warplayer.app.updater.AppUpdater.checkForUpdate()
    }

    availableUpdate?.let { update ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { if (!isDownloadingUpdate) availableUpdate = null },
            title = {
                Text(
                    "Update Available: ${update.releaseName}",
                    color = com.warplayer.app.ui.theme.TextPrimary
                )
            },
            text = {
                Column {
                    Text(
                        text = "Current: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})\nNew: ${update.tagName}",
                        color = TextSecondary
                    )
                    if (isDownloadingUpdate) {
                        androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 12.dp))
                        androidx.compose.material3.LinearProgressIndicator(
                            progress = { downloadProgress },
                            color = AccentOrange
                        )
                        Text(
                            "Downloading... ${(downloadProgress * 100).toInt()}%",
                            color = TextSecondary,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    if (downloadedApkFile != null && !isDownloadingUpdate) {
                        Text(
                            "Download ready! Tap Install Update to upgrade War-Player in place.",
                            color = AccentOrange,
                            modifier = Modifier.padding(top = 10.dp)
                        )
                    }
                    updateError?.let { err ->
                        Text(
                            err,
                            color = com.warplayer.app.ui.theme.DangerRed,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.Button(
                    enabled = !isDownloadingUpdate,
                    onClick = {
                        val readyFile = downloadedApkFile
                        if (readyFile != null && readyFile.exists()) {
                            if (com.warplayer.app.updater.AppUpdater.canInstallPackages(context)) {
                                com.warplayer.app.updater.AppUpdater.launchApkInstaller(context, readyFile)
                            } else {
                                com.warplayer.app.updater.AppUpdater.openInstallPermissionSettings(context)
                            }
                        } else {
                            isDownloadingUpdate = true
                            updateError = null
                            downloadProgress = 0f
                            scope.launch {
                                val res = com.warplayer.app.updater.AppUpdater.downloadApk(context, update) { p ->
                                    downloadProgress = p
                                }
                                isDownloadingUpdate = false
                                res.onSuccess { file ->
                                    downloadedApkFile = file
                                    if (com.warplayer.app.updater.AppUpdater.canInstallPackages(context)) {
                                        com.warplayer.app.updater.AppUpdater.launchApkInstaller(context, file)
                                    } else {
                                        com.warplayer.app.updater.AppUpdater.openInstallPermissionSettings(context)
                                    }
                                }.onFailure { e ->
                                    updateError = "Download failed: ${e.message}"
                                }
                            }
                        }
                    }
                ) {
                    Text(if (downloadedApkFile != null) "Install Update" else "Update Now")
                }
            },
            dismissButton = {
                if (!isDownloadingUpdate) {
                    androidx.compose.material3.TextButton(onClick = { availableUpdate = null }) {
                        Text("Later")
                    }
                }
            }
        )
    }

    val showMessage: (String) -> Unit = { msg ->
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    val playQueue: (List<MediaItemEntity>, Int, Boolean, Boolean) -> Unit = { items, startIdx, shuffle, forceAudioOnly ->
        if (items.isNotEmpty()) {
            val target = items[startIdx.coerceIn(0, items.lastIndex)]
            val audioOnly = forceAudioOnly || target.mediaType == MediaType.AUDIO
            app.playerController.playQueue(items, startIdx, shuffle = shuffle, audioOnlyBackground = audioOnly)
            onOpenPlayer(if (audioOnly) ActiveOverlayPlayer.AUDIO else ActiveOverlayPlayer.VIDEO)
        }
    }

    val openImageViewer: (List<MediaItemEntity>, Int) -> Unit = { list, idx ->
        if (list.isNotEmpty()) {
            viewerImages = list
            viewerInitialIndex = idx.coerceIn(0, list.lastIndex)
            onOpenPlayer(ActiveOverlayPlayer.IMAGE)
        }
    }

    val rootView = LocalView.current
    val activeScreenKey = when {
        activeOverlay == ActiveOverlayPlayer.VIDEO -> "overlay_video"
        activeOverlay == ActiveOverlayPlayer.AUDIO -> "overlay_audio"
        activeOverlay == ActiveOverlayPlayer.IMAGE -> "overlay_image"
        privateVaultOpenFor != null -> "overlay_vault"
        else -> "main_tabs"
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = activeScreenKey,
            transitionSpec = {
                when {
                    targetState == "overlay_audio" || targetState == "overlay_vault" -> {
                        (slideInVertically(tween(240)) { it / 8 } + fadeIn(tween(220))) togetherWith
                            fadeOut(tween(160))
                    }
                    initialState == "overlay_audio" || initialState == "overlay_vault" -> {
                        fadeIn(tween(200)) togetherWith
                            (slideOutVertically(tween(200)) { it / 8 } + fadeOut(tween(180)))
                    }
                    else -> {
                        fadeIn(tween(180)) togetherWith fadeOut(tween(160))
                    }
                }
            },
            label = "rootOverlayTransition"
        ) { screenKey ->
            when (screenKey) {
                "overlay_video" -> {
                    VideoPlayerScreen(
                        playerController = app.playerController,
                        repository = app.repository,
                        isInPipMode = isInPipMode,
                        onBack = { onOpenPlayer(ActiveOverlayPlayer.NONE) },
                        onEnterPip = onEnterPip,
                        onSwitchToBackgroundAudio = {
                            app.playerController.setAudioOnlyBackgroundMode(true)
                            onOpenPlayer(ActiveOverlayPlayer.AUDIO)
                        }
                    )
                }
                "overlay_audio" -> {
                    AudioPlayerScreen(
                        playerController = app.playerController,
                        repository = app.repository,
                        onCollapse = { onOpenPlayer(ActiveOverlayPlayer.NONE) },
                        onSwitchToVideo = {
                            app.playerController.setAudioOnlyBackgroundMode(false)
                            onOpenPlayer(ActiveOverlayPlayer.VIDEO)
                        }
                    )
                }
                "overlay_image" -> {
                    ImageViewerScreen(
                        images = viewerImages,
                        initialIndex = viewerInitialIndex,
                        repository = app.repository,
                        onBack = { onOpenPlayer(ActiveOverlayPlayer.NONE) }
                    )
                }
                "overlay_vault" -> {
                    val vaultMediaType = privateVaultOpenFor ?: MediaType.VIDEO
                    Scaffold(
                        containerColor = BgDark,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            AnimatedVisibility(
                                visible = playbackState.currentItem != null,
                                enter = slideInVertically(tween(220)) { it } + fadeIn(tween(200)),
                                exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(160))
                            ) {
                                MiniPlayerBar(
                                    playbackState = playbackState,
                                    onOpenPlayer = {
                                        val isVid = playbackState.currentItem?.mediaType == MediaType.VIDEO &&
                                            !playbackState.isAudioOnlyBackgroundMode
                                        onOpenPlayer(if (isVid) ActiveOverlayPlayer.VIDEO else ActiveOverlayPlayer.AUDIO)
                                    },
                                    onTogglePlayPause = { app.playerController.togglePlayPause() },
                                    onNext = { app.playerController.next() },
                                    onDismiss = { app.playerController.stopAndClear() },
                                    modifier = Modifier.navigationBarsPadding()
                                )
                            }
                        }
                    ) { innerPadding ->
                        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                            PrivateVaultScreen(
                                repository = app.repository,
                                authManager = app.vaultAuthManager,
                                initialMediaType = vaultMediaType,
                                isUnlocked = isVaultUnlocked,
                                onUnlockStateChange = onVaultUnlockChange,
                                onCloseVault = onClosePrivateVault,
                                onPlayVaultQueue = { list, idx, shuffle -> playQueue(list, idx, shuffle, false) },
                                onOpenVaultImages = openImageViewer,
                                onShowMessage = showMessage
                            )
                        }
                    }
                }
                else -> {
                    Scaffold(
                        containerColor = BgDark,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            Column {
                                AnimatedVisibility(
                                    visible = playbackState.currentItem != null,
                                    enter = slideInVertically(tween(220)) { it } + fadeIn(tween(200)),
                                    exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(160))
                                ) {
                                    MiniPlayerBar(
                                        playbackState = playbackState,
                                        onOpenPlayer = {
                                            val isVid = playbackState.currentItem?.mediaType == MediaType.VIDEO &&
                                                !playbackState.isAudioOnlyBackgroundMode
                                            onOpenPlayer(if (isVid) ActiveOverlayPlayer.VIDEO else ActiveOverlayPlayer.AUDIO)
                                        },
                                        onTogglePlayPause = { app.playerController.togglePlayPause() },
                                        onNext = { app.playerController.next() },
                                        onDismiss = { app.playerController.stopAndClear() }
                                    )
                                }
                                HorizontalDivider(thickness = 1.dp, color = BorderSubtle)
                                NavigationBar(
                                    containerColor = SurfaceDark,
                                    tonalElevation = 0.dp
                                ) {
                                    MainTab.entries.forEach { tab ->
                                        val selected = currentTab == tab
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = {
                                                if (currentTab != tab) {
                                                    rootView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                    currentTab = tab
                                                }
                                            },
                                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                                            label = { Text(tab.label, maxLines = 1) },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = AccentOrange,
                                                selectedTextColor = AccentOrange,
                                                indicatorColor = AccentOrange.copy(alpha = 0.16f),
                                                unselectedIconColor = TextSecondary,
                                                unselectedTextColor = TextSecondary
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            AnimatedContent(
                                targetState = currentTab,
                                transitionSpec = {
                                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                                },
                                label = "mainTabTransition"
                            ) { tab ->
                                when (tab) {
                                    MainTab.VIDEO -> VideoLibraryScreen(
                                        repository = app.repository,
                                        onPlayVideo = { list, idx, audioOnly -> playQueue(list, idx, false, audioOnly) },
                                        onOpenPrivateVideos = { onOpenPrivateVault(MediaType.VIDEO) },
                                        onRefresh = { app.repository.refreshPublicLibrary() },
                                        onShowMessage = showMessage
                                    )
                                    MainTab.AUDIO -> AudioLibraryScreen(
                                        repository = app.repository,
                                        onPlayAudio = { list, idx, shuffle -> playQueue(list, idx, shuffle, true) },
                                        onOpenPrivateAudio = { onOpenPrivateVault(MediaType.AUDIO) },
                                        onRefresh = { app.repository.refreshPublicLibrary() },
                                        onShowMessage = showMessage
                                    )
                                    MainTab.IMAGES -> ImagesLibraryScreen(
                                        repository = app.repository,
                                        onOpenImageViewer = openImageViewer,
                                        onOpenPrivateImages = { onOpenPrivateVault(MediaType.IMAGE) },
                                        onRefresh = { app.repository.refreshPublicLibrary() },
                                        onShowMessage = showMessage
                                    )
                                    MainTab.MOOD -> MoodTagsScreen(
                                        repository = app.repository,
                                        onPlayQueue = { list, idx, shuffle -> playQueue(list, idx, shuffle, false) }
                                    )
                                    MainTab.NETWORK -> NetworkScreen(
                                        repository = app.repository,
                                        networkBrowser = app.networkBrowser,
                                        onPlayNetworkItem = { item ->
                                            playQueue(listOf(item), 0, false, item.mediaType == MediaType.AUDIO)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        val isViewingPrivateImage = activeOverlay == ActiveOverlayPlayer.IMAGE &&
            viewerImages.any { it.sourceType == MediaSourceType.VAULT_PRIVATE }
        val isPrivateActive = (isVaultUnlocked && privateVaultOpenFor != null) ||
            playbackState.currentItem?.sourceType == MediaSourceType.VAULT_PRIVATE ||
            isViewingPrivateImage

        LaunchedEffect(isPrivateActive) {
            onPrivateSecurityChange(isPrivateActive)
        }

        // Solid grey privacy screen shown immediately when switching apps (3-lines Recents)
        // while viewing Private Vault, Private Images, or playing/viewing private video or audio
        if (isPrivateActive && isAppSwitcherOverlayActive && !isInPipMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(androidx.compose.ui.graphics.Color(0xFF2B2D31))
            )
        }
    }
}
