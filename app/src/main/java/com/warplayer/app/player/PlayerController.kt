package com.warplayer.app.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.warplayer.app.data.local.db.MediaItemEntity
import com.warplayer.app.data.local.db.MediaSourceType
import com.warplayer.app.data.local.db.MediaType
import com.warplayer.app.data.local.vault.VaultAuthManager
import com.warplayer.app.data.network.WarPlayerDataSourceFactory
import com.warplayer.app.data.repository.WarPlayerRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class VideoAspectMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    ZOOM("Zoom"),
    RATIO_16_9("16:9"),
    RATIO_4_3("4:3")
}

data class TrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String?,
    val isSelected: Boolean
)

data class PlaybackUiState(
    val currentItem: MediaItemEntity? = null,
    val queue: List<MediaItemEntity> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val shuffleEnabled: Boolean = false,
    val abRepeatA: Long? = null,
    val abRepeatB: Long? = null,
    val sleepTimerRemainingMs: Long? = null,
    val aspectMode: VideoAspectMode = VideoAspectMode.FIT,
    val isAudioOnlyBackgroundMode: Boolean = false,
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val subtitlesEnabled: Boolean = true,
    val subtitleTextSizeSp: Float = 18f,
    val externalSubtitleName: String? = null
)

@OptIn(UnstableApi::class)
class PlayerController(
    private val context: Context,
    private val repository: WarPlayerRepository,
    private val vaultAuthManager: VaultAuthManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val equalizerController = EqualizerController()

    val exoPlayer: ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(WarPlayerDataSourceFactory(context)))
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .setUsage(C.USAGE_MEDIA)
                .build(),
            true
        )
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .build()

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private var positionTickerJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var lastSavedPosMs: Long = -1L
    private var mediaControllerFuture: com.google.common.util.concurrent.ListenableFuture<androidx.media3.session.MediaController>? = null

    private fun ensureMediaSessionConnected() {
        val existing = mediaControllerFuture
        if (existing != null && !existing.isCancelled) return
        runCatching {
            val token = androidx.media3.session.SessionToken(
                context,
                android.content.ComponentName(context, PlaybackService::class.java)
            )
            mediaControllerFuture = androidx.media3.session.MediaController.Builder(context, token).buildAsync()
        }
    }

    init {
        exoPlayer.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.value = _state.value.copy(isPlaying = isPlaying)
                if (!isPlaying) {
                    persistCurrentPosition()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val buffering = playbackState == Player.STATE_BUFFERING
                val dur = exoPlayer.duration.takeIf { it > 0 } ?: _state.value.currentItem?.durationMs ?: 0L
                _state.value = _state.value.copy(isBuffering = buffering, durationMs = dur)
                if (playbackState == Player.STATE_READY) {
                    equalizerController.attachToAudioSession(exoPlayer.audioSessionId)
                }
                if (playbackState == Player.STATE_ENDED) {
                    persistCurrentPosition(resetToZero = true)
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // Playlist replacement is handled directly by playQueue() after state is updated
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) return
                val idx = exoPlayer.currentMediaItemIndex
                val queue = _state.value.queue
                val current = queue.getOrNull(idx)
                lastSavedPosMs = -1L
                _state.value = _state.value.copy(
                    currentIndex = idx,
                    currentItem = current,
                    abRepeatA = null,
                    abRepeatB = null,
                    externalSubtitleName = null,
                    durationMs = exoPlayer.duration.takeIf { it > 0 } ?: current?.durationMs ?: 0L
                )
                if (current != null && current.sourceType != MediaSourceType.NETWORK) {
                    scope.launch(Dispatchers.IO) {
                        repository.savePlaybackProgress(current.id, current.lastPositionMs, incrementPlayCount = true)
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                extractTracks(tracks)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                _state.value = _state.value.copy(repeatMode = repeatMode)
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                _state.value = _state.value.copy(shuffleEnabled = shuffleModeEnabled)
            }
        })

        startPositionTicker()
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = scope.launch {
            while (true) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration.takeIf { it > 0 } ?: _state.value.currentItem?.durationMs ?: 0L
                val st = _state.value

                // A-B Repeat loop check
                val a = st.abRepeatA
                val b = st.abRepeatB
                if (a != null && b != null && b > a && pos >= b) {
                    exoPlayer.seekTo(a)
                }

                _state.value = st.copy(positionMs = pos, durationMs = dur)

                // Periodically save resume position every 2 seconds while playing
                if (st.isPlaying && kotlin.math.abs(pos - lastSavedPosMs) >= 2_000L) {
                    persistCurrentPosition()
                }
                delay(300L)
            }
        }
    }

    fun playQueue(
        items: List<MediaItemEntity>,
        startIndex: Int = 0,
        shuffle: Boolean = false,
        audioOnlyBackground: Boolean = false
    ) {
        if (items.isEmpty()) return

        // Save the outgoing track's exact position BEFORE switching tracks
        persistCurrentPosition()

        val safeIndex = startIndex.coerceIn(0, items.lastIndex)
        val started = items[safeIndex]
        val mediaItems = items.map { toMedia3Item(it) }

        // Update state BEFORE setMediaItems so listeners always see the new queue/item
        lastSavedPosMs = -1L
        _state.value = _state.value.copy(
            queue = items,
            currentIndex = safeIndex,
            currentItem = started,
            shuffleEnabled = shuffle,
            isAudioOnlyBackgroundMode = audioOnlyBackground || started.mediaType == MediaType.AUDIO,
            abRepeatA = null,
            abRepeatB = null
        )

        exoPlayer.shuffleModeEnabled = shuffle
        exoPlayer.setMediaItems(mediaItems, safeIndex, started.lastPositionMs.coerceAtLeast(0L))
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true

        if (started.sourceType != MediaSourceType.NETWORK) {
            scope.launch(Dispatchers.IO) {
                repository.savePlaybackProgress(started.id, started.lastPositionMs, incrementPlayCount = true)
            }
        }

        // Bind & activate MediaSessionService so Bluetooth earbud controls, lockscreen & notifications work
        ensureMediaSessionConnected()
        runCatching {
            context.startService(Intent(context, PlaybackService::class.java))
        }
    }

    fun stopAndClear() {
        val itemToSave = _state.value.currentItem
        val posToSave = exoPlayer.currentPosition.takeIf { it > 0L } ?: _state.value.positionMs
        // Clear state FIRST so ExoPlayer pause/clear callbacks cannot overwrite with 0L
        _state.value = PlaybackUiState()
        lastSavedPosMs = -1L
        sleepTimerJob?.cancel()
        exoPlayer.pause()
        exoPlayer.clearMediaItems()
        if (itemToSave != null && itemToSave.sourceType != MediaSourceType.NETWORK && posToSave > 0L) {
            scope.launch(Dispatchers.IO) {
                repository.savePlaybackProgress(itemToSave.id, posToSave, incrementPlayCount = false)
            }
        }
    }

    fun playSingle(item: MediaItemEntity, audioOnlyBackground: Boolean = false) {
        playQueue(listOf(item), 0, shuffle = false, audioOnlyBackground = audioOnlyBackground)
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L))
        exoPlayer.seekTo(clamped)
        _state.value = _state.value.copy(positionMs = clamped)
        persistCurrentPosition()
    }

    fun seekBy(deltaMs: Long) {
        seekTo(exoPlayer.currentPosition + deltaMs)
    }

    fun next() {
        if (exoPlayer.hasNextMediaItem()) {
            exoPlayer.seekToNextMediaItem()
        }
    }

    fun previous() {
        if (exoPlayer.currentPosition > 3_000L) {
            exoPlayer.seekTo(0L)
        } else if (exoPlayer.hasPreviousMediaItem()) {
            exoPlayer.seekToPreviousMediaItem()
        } else {
            exoPlayer.seekTo(0L)
        }
    }

    fun jumpToQueueIndex(index: Int) {
        if (index in _state.value.queue.indices) {
            exoPlayer.seekToDefaultPosition(index)
            exoPlayer.play()
        }
    }

    fun removeFromQueue(index: Int) {
        if (index !in _state.value.queue.indices) return
        val updated = _state.value.queue.toMutableList().also { it.removeAt(index) }
        exoPlayer.removeMediaItem(index)
        _state.value = _state.value.copy(
            queue = updated,
            currentIndex = exoPlayer.currentMediaItemIndex,
            currentItem = updated.getOrNull(exoPlayer.currentMediaItemIndex)
        )
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 4.0f)
        exoPlayer.playbackParameters = PlaybackParameters(clamped)
        _state.value = _state.value.copy(playbackSpeed = clamped)
    }

    fun cycleRepeatMode() {
        val nextMode = when (exoPlayer.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        exoPlayer.repeatMode = nextMode
    }

    fun toggleShuffle() {
        exoPlayer.shuffleModeEnabled = !exoPlayer.shuffleModeEnabled
    }

    fun cycleAspectMode() {
        val modes = VideoAspectMode.entries
        val next = modes[(modes.indexOf(_state.value.aspectMode) + 1) % modes.size]
        _state.value = _state.value.copy(aspectMode = next)
    }

    fun setAudioOnlyBackgroundMode(enabled: Boolean) {
        _state.value = _state.value.copy(isAudioOnlyBackgroundMode = enabled)
    }

    // --- A-B Repeat ---
    fun toggleAbRepeatPoint() {
        val st = _state.value
        val pos = exoPlayer.currentPosition
        when {
            st.abRepeatA == null -> _state.value = st.copy(abRepeatA = pos, abRepeatB = null)
            st.abRepeatB == null -> {
                if (pos > st.abRepeatA) {
                    _state.value = st.copy(abRepeatB = pos)
                    exoPlayer.seekTo(st.abRepeatA)
                } else {
                    _state.value = st.copy(abRepeatA = pos, abRepeatB = st.abRepeatA)
                }
            }
            else -> _state.value = st.copy(abRepeatA = null, abRepeatB = null)
        }
    }

    fun clearAbRepeat() {
        _state.value = _state.value.copy(abRepeatA = null, abRepeatB = null)
    }

    // --- Sleep Timer ---
    fun setSleepTimerMinutes(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _state.value = _state.value.copy(sleepTimerRemainingMs = null)
            return
        }
        var remaining = minutes * 60_000L
        _state.value = _state.value.copy(sleepTimerRemainingMs = remaining)
        sleepTimerJob = scope.launch {
            while (remaining > 0L) {
                delay(1_000L)
                remaining -= 1_000L
                _state.value = _state.value.copy(sleepTimerRemainingMs = remaining.coerceAtLeast(0L))
            }
            exoPlayer.pause()
            _state.value = _state.value.copy(sleepTimerRemainingMs = null)
        }
    }

    // --- Audio & Subtitle Tracks ---
    fun selectAudioTrack(option: TrackOption) {
        val group = exoPlayer.currentTracks.groups.getOrNull(option.groupIndex) ?: return
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            .build()
    }

    fun selectSubtitleTrack(option: TrackOption?) {
        if (option == null) {
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
            _state.value = _state.value.copy(subtitlesEnabled = false)
            return
        }
        val group = exoPlayer.currentTracks.groups.getOrNull(option.groupIndex) ?: return
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            .build()
        _state.value = _state.value.copy(subtitlesEnabled = true)
    }

    fun setSubtitleTextSizeSp(sizeSp: Float) {
        _state.value = _state.value.copy(subtitleTextSizeSp = sizeSp.coerceIn(12f, 34f))
    }

    fun attachExternalSubtitle(subtitleUri: Uri, displayName: String) {
        val current = _state.value.currentItem ?: return
        val pos = exoPlayer.currentPosition
        val wasPlaying = exoPlayer.isPlaying
        val mime = when {
            displayName.endsWith(".vtt", ignoreCase = true) -> MimeTypes.TEXT_VTT
            displayName.endsWith(".ass", ignoreCase = true) ||
                displayName.endsWith(".ssa", ignoreCase = true) -> MimeTypes.TEXT_SSA
            else -> MimeTypes.APPLICATION_SUBRIP
        }
        val subtitleConfig = MediaItem.SubtitleConfiguration.Builder(subtitleUri)
            .setMimeType(mime)
            .setLanguage("en")
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .setLabel(displayName)
            .build()

        val updatedMediaItem = toMedia3Item(current).buildUpon()
            .setSubtitleConfigurations(listOf(subtitleConfig))
            .build()

        val idx = exoPlayer.currentMediaItemIndex
        if (idx >= 0) {
            exoPlayer.replaceMediaItem(idx, updatedMediaItem)
            exoPlayer.seekTo(idx, pos)
            exoPlayer.playWhenReady = wasPlaying
            _state.value = _state.value.copy(
                subtitlesEnabled = true,
                externalSubtitleName = displayName
            )
        }
    }

    private fun extractTracks(tracks: Tracks) {
        val audio = mutableListOf<TrackOption>()
        val subs = mutableListOf<TrackOption>()
        tracks.groups.forEachIndexed { gIdx, group ->
            for (tIdx in 0 until group.length) {
                if (!group.isTrackSupported(tIdx)) continue
                val fmt = group.getTrackFormat(tIdx)
                val label = fmt.label?.ifBlank { null }
                    ?: fmt.language?.uppercase()
                    ?: "Track ${tIdx + 1}"
                val option = TrackOption(
                    groupIndex = gIdx,
                    trackIndex = tIdx,
                    label = label,
                    language = fmt.language,
                    isSelected = group.isTrackSelected(tIdx)
                )
                when (group.type) {
                    C.TRACK_TYPE_AUDIO -> audio += option
                    C.TRACK_TYPE_TEXT -> subs += option
                }
            }
        }
        _state.value = _state.value.copy(audioTracks = audio, subtitleTracks = subs)
    }

    private fun toMedia3Item(item: MediaItemEntity): MediaItem {
        val hidePrivateMeta = item.sourceType == MediaSourceType.VAULT_PRIVATE &&
            vaultAuthManager.isPrivateNotificationHidden()

        val metadata = MediaMetadata.Builder()
            .setTitle(if (hidePrivateMeta) "Private Media" else item.title)
            .setArtist(if (hidePrivateMeta) "War-Player Vault" else item.artist)
            .setAlbumTitle(if (hidePrivateMeta) null else item.album)
            .setArtworkUri(if (hidePrivateMeta) null else item.artworkUri?.let(Uri::parse))
            .build()

        return MediaItem.Builder()
            .setMediaId(item.id)
            .setUri(Uri.parse(item.uri))
            .setMediaMetadata(metadata)
            .build()
    }

    private fun persistCurrentPosition(resetToZero: Boolean = false) {
        val item = _state.value.currentItem ?: return
        if (item.sourceType == MediaSourceType.NETWORK) return
        if (!resetToZero && exoPlayer.playbackState == Player.STATE_IDLE) return
        val pos = if (resetToZero) 0L else exoPlayer.currentPosition.coerceAtLeast(0L)
        if (!resetToZero && pos == 0L && _state.value.positionMs > 0L) return
        lastSavedPosMs = pos
        scope.launch(Dispatchers.IO) {
            repository.savePlaybackProgress(item.id, pos, incrementPlayCount = false)
        }
    }

    fun release() {
        persistCurrentPosition()
        positionTickerJob?.cancel()
        sleepTimerJob?.cancel()
        equalizerController.release()
        exoPlayer.release()
    }
}
