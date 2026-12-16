package com.warplayer.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import com.warplayer.app.data.local.db.TagScope
import com.warplayer.app.data.local.db.WarPlayerDatabase
import com.warplayer.app.data.local.scanner.MediaStoreScanner
import com.warplayer.app.data.local.vault.VaultAuthManager
import com.warplayer.app.data.local.vault.VaultFileManager
import com.warplayer.app.data.network.NetworkBrowser
import com.warplayer.app.data.repository.WarPlayerRepository
import com.warplayer.app.player.PlayerController
import com.warplayer.app.ui.components.AudioCoverFetcher
import com.warplayer.app.ui.components.AudioCoverKeyer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class WarPlayerApp : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(AudioCoverKeyer())
                add(AudioCoverFetcher.Factory(applicationContext))
                add(VideoFrameDecoder.Factory())
            }
            .crossfade(true)
            .build()
    }

    lateinit var database: WarPlayerDatabase
        private set
    lateinit var vaultAuthManager: VaultAuthManager
        private set
    lateinit var vaultFileManager: VaultFileManager
        private set
    lateinit var repository: WarPlayerRepository
        private set
    lateinit var networkBrowser: NetworkBrowser
        private set
    lateinit var playerController: PlayerController
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        database = WarPlayerDatabase.getInstance(this)
        vaultAuthManager = VaultAuthManager(this)
        vaultFileManager = VaultFileManager(this)
        repository = WarPlayerRepository(
            db = database,
            scanner = MediaStoreScanner(this),
            vaultFileManager = vaultFileManager
        )
        networkBrowser = NetworkBrowser()
        playerController = PlayerController(
            context = this,
            repository = repository,
            vaultAuthManager = vaultAuthManager
        )

        // Seed default mood tags independently for Public and Private scopes
        appScope.launch {
            repository.seedDefaultMoodTagsIfNeeded(TagScope.PUBLIC)
            repository.seedDefaultMoodTagsIfNeeded(TagScope.PRIVATE)
        }
    }
}
