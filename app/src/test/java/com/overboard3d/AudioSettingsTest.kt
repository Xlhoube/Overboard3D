package com.overboard3d

import com.overboard3d.engine.AudioState
import com.overboard3d.game.Biome
import com.overboard3d.game.GamePhase
import com.overboard3d.game.GameWorld
import com.overboard3d.game.InputState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioSettingsTest {

    @Test
    fun audioStateComputesEffectiveGainsAndMuteProperly() {
        val def = AudioState()
        assertTrue(def.isAudible())
        assertTrue(def.effectiveMusicGain() in 0.25f..0.35f)
        assertEquals(AudioState.DEFAULT_SFX_VOLUME, def.effectiveSfxGain(), 0.001f)

        val muted = def.copy(masterMuted = true)
        assertFalse(muted.isAudible())
        assertEquals(0f, muted.effectiveMusicGain(), 0.0001f)
        assertEquals(0f, muted.effectiveSfxGain(), 0.0001f)

        val zeroed = AudioState(masterMuted = false, musicVolume = 0f, sfxVolume = 0f)
        assertFalse(zeroed.isAudible())

        val clamped = AudioState(musicVolume = 2.5f, sfxVolume = -0.5f).clamped()
        assertEquals(1f, clamped.musicVolume, 0.0001f)
        assertEquals(0f, clamped.sfxVolume, 0.0001f)
    }

    @Test
    fun pausedByUiFreezesSimulationCompletely() {
        val world = GameWorld(sound = null)
        world.startNewGame()
        val timeBefore = world.worldTime
        val zBefore = world.player.z

        world.pausedByUi = true
        repeat(20) { world.step(0.033f, InputState().apply { joyY = 1f }) }

        assertEquals(timeBefore, world.worldTime, 0.0001f)
        assertEquals(zBefore, world.player.z, 0.0001f)

        world.pausedByUi = false
        repeat(20) { world.step(0.033f, InputState().apply { joyY = 1f }) }
        assertTrue("Player should resume sailing after closing audio menu", world.player.z > zBefore + 2f)
    }

    @Test
    fun titlePreviewAndStartAtLevelSupportAllFourSeas() {
        val world = GameWorld(sound = null)
        world.previewLevel(3)
        assertEquals(GamePhase.TITLE, world.phase)
        assertEquals(3, world.levelIndex)
        assertEquals(Biome.VOLCANIC, world.biome)

        world.startAtLevel(4)
        assertEquals(GamePhase.PLAYING, world.phase)
        assertEquals(4, world.levelIndex)
        assertEquals(Biome.ARCTIC, world.biome)
    }
}
