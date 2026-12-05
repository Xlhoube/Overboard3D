package com.overboard3d

import com.overboard3d.game.ArchStyle
import com.overboard3d.game.Barricade
import com.overboard3d.game.EnemyShip
import com.overboard3d.game.EnemyType
import com.overboard3d.game.GameWorld
import com.overboard3d.game.InputState
import com.overboard3d.game.LevelGenerator
import com.overboard3d.game.PowderKeg
import com.overboard3d.game.SeaArch
import com.overboard3d.game.SeaWall
import com.overboard3d.game.WallStyle
import com.overboard3d.game.Whirlpool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorldSceneryTest {

    @Test
    fun allFourLevelsHaveRichSceneryArchitectureAndInteractiveHazards() {
        for (idx in 1..LevelGenerator.TOTAL_LEVELS) {
            val spec = LevelGenerator.createLevel(idx)
            assertTrue("Level $idx should have coastline/harbor seawalls", spec.walls.size >= 24)
            assertTrue("Level $idx should have navigable sea arches/bridges", spec.arches.size >= 2)
            assertTrue("Level $idx should have landmarks", spec.landmarks.size >= 5)
            assertTrue("Level $idx should have explosive powder kegs", spec.powderKegs.size >= 6)
            assertTrue("Level $idx should have destructible barricades", spec.barricades.size >= 2)
            assertTrue("Level $idx should have whirlpools", spec.whirlpools.isNotEmpty())
        }
    }

    @Test
    fun shipCollidesWithSeaWallButSailsFreelyUnderSeaArchCenter() {
        val world = GameWorld(sound = null)
        world.startNewGame()
        world.islands.clear()
        world.walls.clear()
        world.arches.clear()
        world.barricades.clear()
        world.landmarks.clear()
        world.whirlpools.clear()
        world.enemies.clear()
        world.monsters.clear()
        // Keep one distant tower so the level stays in PLAYING phase during movement test
        world.towers.clear()
        world.towers.add(com.overboard3d.game.CoastalTower(888, 30f, 95f, 1f))

        // Place a sea arch centered ahead of the ship — ship should pass straight under its center!
        world.arches.add(SeaArch(0f, 10f, yaw = 0f, spanHalf = 12f, style = ArchStyle.STONE_BRIDGE))
        world.player.x = 0f
        world.player.z = 0f
        world.player.yaw = 0f

        val forward = InputState().apply { joyY = 1f }
        repeat(60) { world.step(0.033f, forward) }
        assertTrue("Ship should sail right under bridge center (z=${world.player.z})", world.player.z > 18f)

        // Now place a solid stone wall blocking the path — ship must stop before penetrating!
        world.walls.add(SeaWall(0f, 28f, halfW = 10f, halfL = 2f, yaw = 0f, style = WallStyle.STONE_FORT))
        repeat(60) { world.step(0.033f, forward) }
        assertTrue(
            "Ship should be blocked by solid seawall (z=${world.player.z})",
            world.player.z <= 28f - 2f - world.player.radius + 0.1f
        )
    }

    @Test
    fun powderKegsChainDetonateAndDestroyNearbyBarricadeAndEnemy() {
        val world = GameWorld(sound = null)
        world.startNewGame()
        world.powderKegs.clear()
        world.barricades.clear()
        world.enemies.clear()
        world.towers.clear()
        world.monsters.clear()

        val keg1 = PowderKeg(901, 0f, 0f)
        val keg2 = PowderKeg(902, 7f, 0f)
        val barricade = Barricade(903, 12f, 0f, yaw = 1.57f, halfW = 5f, hp = 50f, maxHp = 50f)
        val enemy = EnemyShip(904, EnemyType.SLOOP, 10f, 2f, 0f, hp = 45f, maxHp = 45f)

        world.powderKegs.addAll(listOf(keg1, keg2))
        world.barricades.add(barricade)
        world.enemies.add(enemy)

        world.detonatePowderKeg(keg1)

        assertTrue("Both chained powder kegs should detonate", world.powderKegs.isEmpty())
        assertTrue("Barricade next to second keg should be destroyed", world.barricades.isEmpty())
        assertTrue("Enemy caught in chain blast should be destroyed", enemy.hp <= 0f)
        assertEquals("Destroyed enemy should leave a sinking wreck animation", 1, world.sinkingWrecks.size)
    }

    @Test
    fun whirlpoolPullsNearbyShipInward() {
        val world = GameWorld(sound = null)
        world.startNewGame()
        world.islands.clear()
        world.walls.clear()
        world.barricades.clear()
        world.whirlpools.clear()
        world.enemies.clear()
        world.monsters.clear()
        world.towers.clear()
        world.towers.add(com.overboard3d.game.CoastalTower(889, 30f, 95f, 1f))

        world.whirlpools.add(Whirlpool(0f, 0f, outerRadius = 20f, coreRadius = 3f, pullStrength = 12f))
        world.player.x = 12f
        world.player.z = 0f

        val distBefore = kotlin.math.hypot(world.player.x, world.player.z)
        repeat(20) { world.step(0.033f, InputState()) }
        val distAfter = kotlin.math.hypot(world.player.x, world.player.z)

        assertTrue("Whirlpool should pull ship closer (before=$distBefore, after=$distAfter)", distAfter < distBefore - 1.5f)
    }

    @Test
    fun allFourLevelsHaveClearPlayerSpawn() {
        val world = GameWorld(sound = null)
        for (idx in 1..LevelGenerator.TOTAL_LEVELS) {
            world.loadLevel(idx, resetScore = true)
            val startX = world.player.x
            val startZ = world.player.z
            world.step(0.016f, InputState())
            val drift = kotlin.math.hypot(world.player.x - startX, world.player.z - startZ)
            assertTrue("Level $idx spawn should not overlap any obstacle (drift=$drift)", drift < 0.05f)
        }
    }

    @Test
    fun hudSnapshotIncludesArchitecturalMinimapBoxes() {
        val world = GameWorld(sound = null)
        world.startNewGame()
        val hud = world.buildHudSnapshot()
        assertTrue("Minimap should expose walls, arches & barricades", hud.minimapBoxes.size >= 25)
    }
}
