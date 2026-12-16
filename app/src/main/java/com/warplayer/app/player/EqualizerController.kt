package com.warplayer.app.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class EqBand(
    val index: Short,
    val centerFreqHz: Int,
    val levelMb: Short
)

data class EqualizerState(
    val enabled: Boolean = false,
    val minLevelMb: Short = -1500,
    val maxLevelMb: Short = 1500,
    val bands: List<EqBand> = emptyList(),
    val presets: List<String> = emptyList(),
    val selectedPresetIndex: Int = -1,
    val bassBoostStrength: Short = 0, // 0..1000
    val virtualizerStrength: Short = 0 // 0..1000
)

class EqualizerController {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var attachedSessionId: Int = 0

    private val _state = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    fun attachToAudioSession(audioSessionId: Int) {
        if (audioSessionId == 0 || audioSessionId == attachedSessionId) return
        release()
        attachedSessionId = audioSessionId
        runCatching {
            val eq = Equalizer(0, audioSessionId).apply { enabled = _state.value.enabled }
            equalizer = eq
            bassBoost = runCatching {
                BassBoost(0, audioSessionId).apply { enabled = _state.value.enabled }
            }.getOrNull()
            virtualizer = runCatching {
                Virtualizer(0, audioSessionId).apply { enabled = _state.value.enabled }
            }.getOrNull()

            val range = eq.bandLevelRange
            val bandCount = eq.numberOfBands
            val bands = (0 until bandCount).map { i ->
                val idx = i.toShort()
                EqBand(
                    index = idx,
                    centerFreqHz = eq.getCenterFreq(idx) / 1000,
                    levelMb = eq.getBandLevel(idx)
                )
            }
            val presets = (0 until eq.numberOfPresets).map { eq.getPresetName(it.toShort()) }
            _state.value = _state.value.copy(
                minLevelMb = range[0],
                maxLevelMb = range[1],
                bands = bands,
                presets = presets
            )
        }
    }

    fun setEnabled(enabled: Boolean) {
        runCatching { equalizer?.enabled = enabled }
        runCatching { bassBoost?.enabled = enabled }
        runCatching { virtualizer?.enabled = enabled }
        _state.value = _state.value.copy(enabled = enabled)
    }

    fun setBandLevel(bandIndex: Short, levelMb: Short) {
        runCatching {
            equalizer?.setBandLevel(bandIndex, levelMb)
            val updated = _state.value.bands.map {
                if (it.index == bandIndex) it.copy(levelMb = levelMb) else it
            }
            _state.value = _state.value.copy(bands = updated, selectedPresetIndex = -1)
        }
    }

    fun applyPreset(presetIndex: Int) {
        val eq = equalizer ?: return
        runCatching {
            eq.usePreset(presetIndex.toShort())
            val bands = _state.value.bands.map {
                it.copy(levelMb = eq.getBandLevel(it.index))
            }
            _state.value = _state.value.copy(bands = bands, selectedPresetIndex = presetIndex)
        }
    }

    fun setBassBoost(strength: Short) {
        val clamped = strength.coerceIn(0, 1000)
        runCatching { bassBoost?.setStrength(clamped) }
        _state.value = _state.value.copy(bassBoostStrength = clamped)
    }

    fun setVirtualizer(strength: Short) {
        val clamped = strength.coerceIn(0, 1000)
        runCatching { virtualizer?.setStrength(clamped) }
        _state.value = _state.value.copy(virtualizerStrength = clamped)
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
        attachedSessionId = 0
    }
}
