package com.overboard3d.engine

import android.content.Context

/**
 * Pure audio state with normalized volumes (0f..1f) and global mute.
 * Separated from Android Context so it can be unit-tested directly.
 */
data class AudioState(
    val masterMuted: Boolean = false,
    val musicVolume: Float = DEFAULT_MUSIC_VOLUME,
    val sfxVolume: Float = DEFAULT_SFX_VOLUME
) {
    fun clamped(): AudioState = copy(
        musicVolume = musicVolume.coerceIn(0f, 1f),
        sfxVolume = sfxVolume.coerceIn(0f, 1f)
    )

    /** Effective AudioTrack gain for ambient background music. */
    fun effectiveMusicGain(): Float =
        if (masterMuted) 0f else (musicVolume.coerceIn(0f, 1f) * MAX_MUSIC_GAIN)

    /** Effective master multiplier for sound effects. */
    fun effectiveSfxGain(): Float =
        if (masterMuted) 0f else sfxVolume.coerceIn(0f, 1f)

    /** True if any audio output is currently audible. */
    fun isAudible(): Boolean =
        !masterMuted && (musicVolume > 0.005f || sfxVolume > 0.005f)

    companion object {
        const val DEFAULT_MUSIC_VOLUME = 0.70f
        const val DEFAULT_SFX_VOLUME = 0.85f
        const val MAX_MUSIC_GAIN = 0.42f
    }
}

/**
 * Persists audio preferences in SharedPreferences and applies them live
 * to [SoundEngine] and [AmbientMusicEngine].
 */
class AudioController(
    context: Context,
    private val soundEngine: SoundEngine,
    private val ambientMusic: AmbientMusicEngine
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    var state: AudioState = load()
        private set

    init {
        applyToEngines()
    }

    private fun load(): AudioState = AudioState(
        masterMuted = prefs.getBoolean(KEY_MUTED, false),
        musicVolume = prefs.getFloat(KEY_MUSIC_VOL, AudioState.DEFAULT_MUSIC_VOLUME),
        sfxVolume = prefs.getFloat(KEY_SFX_VOL, AudioState.DEFAULT_SFX_VOLUME)
    ).clamped()

    private fun save(newState: AudioState) {
        prefs.edit()
            .putBoolean(KEY_MUTED, newState.masterMuted)
            .putFloat(KEY_MUSIC_VOL, newState.musicVolume)
            .putFloat(KEY_SFX_VOL, newState.sfxVolume)
            .apply()
    }

    fun update(newState: AudioState) {
        state = newState.clamped()
        save(state)
        applyToEngines()
    }

    fun toggleMute(): AudioState {
        val next = state.copy(masterMuted = !state.masterMuted)
        update(next)
        return state
    }

    fun setMusicVolume(volume: Float) {
        val v = volume.coerceIn(0f, 1f)
        update(state.copy(musicVolume = v, masterMuted = if (v > 0f) false else state.masterMuted))
    }

    fun setSfxVolume(volume: Float) {
        val v = volume.coerceIn(0f, 1f)
        update(state.copy(sfxVolume = v, masterMuted = if (v > 0f) false else state.masterMuted))
    }

    fun previewSfx() {
        soundEngine.playCannon()
    }

    private fun applyToEngines() {
        val s = state
        soundEngine.muted = s.masterMuted || s.sfxVolume <= 0.005f
        soundEngine.masterVolume = s.effectiveSfxGain()
        ambientMusic.muted = s.masterMuted || s.musicVolume <= 0.005f
        ambientMusic.volume = s.effectiveMusicGain()
    }

    companion object {
        private const val PREFS_NAME = "overboard3d_audio"
        private const val KEY_MUTED = "master_muted"
        private const val KEY_MUSIC_VOL = "music_volume"
        private const val KEY_SFX_VOL = "sfx_volume"
    }
}
