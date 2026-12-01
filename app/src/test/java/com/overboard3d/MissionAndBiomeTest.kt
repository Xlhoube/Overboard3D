package com.overboard3d

import com.overboard3d.game.Biome
import com.overboard3d.game.EnemyShip
import com.overboard3d.game.EnemyType
import com.overboard3d.game.GamePhase
import com.overboard3d.game.GameWorld
import com.overboard3d.game.InputState
import com.overboard3d.game.LevelGenerator
import com.overboard3d.game.MissionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MissionAndBiomeTest {

    @Test
    fun fourLevelsHaveDistinctBiomesAndMissions() {
        val specs = (1..LevelGenerator.TOTAL_LEVELS).map { LevelGenerator.createLevel(it) }
        assertEquals(4, specs.size)
        assertEquals(4, specs.map { it.biome }.toSet().size)
        assertEquals(4, specs.map { it.missionType }.toSet().size)
        assertTrue("Maps should be larger than 100 units", specs.all { it.arenaHalfSize >= 110f })
    }

    @Test
    fun treasureHuntCompletesWhenAllTreasuresCollected() {
        val world = GameWorld(sound = null)
        world.loadLevel(1, resetScore = true, targetPhase = GamePhase.PLAYING)
        assertEquals(Biome.TROPICAL, world.biome)
        assertEquals(MissionType.TREASURE_HUNT, world.missionType)
        assertFalse(world.isMissionComplete())

        world.treasuresCollected = world.missionTarget
        world.step(0.033f, InputState())
        assertEquals(GamePhase.LEVEL_CLEAR, world.phase)
    }

    @Test
    fun survivalMissionCountsDownAndCompletesAtZero() {
        val world = GameWorld(sound = null)
        world.loadLevel(2, resetScore = true, targetPhase = GamePhase.PLAYING)
        assertEquals(Biome.STORM, world.biome)
        assertEquals(MissionType.SURVIVE_WAVES, world.missionType)

        world.survivalTimer = 0.02f
        world.step(0.05f, InputState())
        assertEquals(GamePhase.LEVEL_CLEAR, world.phase)
    }

    @Test
    fun fireshipExplodesOnPlayerContact() {
        val world = GameWorld(sound = null)
        world.startNewGame()
        world.enemies.clear()
        val fireship = EnemyShip(
            id = 777,
            type = EnemyType.FIRESHIP,
            x = world.player.x,
            z = world.player.z + 1.0f,
            yaw = 0f,
            hp = 35f,
            maxHp = 35f
        )
        world.enemies.add(fireship)
        val hpBefore = world.player.hp

        world.step(0.033f, InputState())
        assertTrue("Player should take ramming blast damage", world.player.hp < hpBefore)
        assertTrue("Fireship should be destroyed after exploding", world.enemies.isEmpty())
    }

    @Test
    fun bossHuntExposesBossHpAndCompletesWhenBossDefeated() {
        val world = GameWorld(sound = null)
        world.loadLevel(4, resetScore = true, targetPhase = GamePhase.PLAYING)
        assertEquals(Biome.ARCTIC, world.biome)
        assertEquals(MissionType.BOSS_HUNT, world.missionType)

        val hudBefore = world.buildHudSnapshot()
        assertTrue("Boss max HP should be exposed in HUD", hudBefore.bossMaxHp > 300f)

        world.enemies.removeAll { it.type == EnemyType.ADMIRAL_BOSS }
        world.step(0.033f, InputState())
        assertEquals(GamePhase.LEVEL_CLEAR, world.phase)
    }
}
