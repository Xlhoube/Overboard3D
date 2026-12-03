package com.overboard3d

import com.overboard3d.game.Biome
import com.overboard3d.game.GamePhase
import com.overboard3d.game.GameWorld
import com.overboard3d.game.InputState
import com.overboard3d.game.LevelGenerator
import com.overboard3d.game.SeaWall
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class LabyrinthLevelTest {

    private fun overlapsSeaWall(x: Float, z: Float, radius: Float, w: SeaWall): Boolean {
        val dx = x - w.x
        val dz = z - w.z
        val c = cos(-w.yaw)
        val s = sin(-w.yaw)
        val localX = dx * c - dz * s
        val localZ = dx * s + dz * c
        return abs(localX) < w.halfW + radius && abs(localZ) < w.halfL + radius
    }

    @Test
    fun allFourLevelsUseLabyrinthSeawallsInsteadOfLooseIslands() {
        for (lvl in 1..LevelGenerator.TOTAL_LEVELS) {
            val spec = LevelGenerator.createLevel(lvl)
            assertTrue("Level $lvl should have no loose islands", spec.islands.isEmpty())
            assertTrue("Level $lvl should have >= 30 labyrinth seawalls (found ${spec.walls.size})", spec.walls.size >= 30)

            for (wall in spec.walls) {
                assertFalse(
                    "Player spawn in level $lvl overlaps seawall $wall",
                    overlapsSeaWall(spec.playerStartX, spec.playerStartZ, 1.8f, wall)
                )
            }
        }
    }

    @Test
    fun allLevelsStepAndBuildHudWithEmptyIslandsAndTropicalHasLandmarks() {
        val world = GameWorld(sound = null)
        for (lvl in 1..LevelGenerator.TOTAL_LEVELS) {
            world.loadLevel(lvl, resetScore = (lvl == 1), targetPhase = GamePhase.TITLE)
            world.step(0.033f, InputState())
            val hud = world.buildHudSnapshot()
            assertTrue("Level $lvl HUD should carry minimap boxes", hud.minimapBoxes.isNotEmpty())
            if (world.biome == Biome.TROPICAL) {
                assertTrue("Tropical level should provide landmarks for seagull anchors", world.landmarks.isNotEmpty())
            }
        }
    }
}
