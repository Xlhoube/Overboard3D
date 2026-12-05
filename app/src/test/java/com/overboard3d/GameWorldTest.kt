package com.overboard3d

import com.overboard3d.game.EnemyShip
import com.overboard3d.game.EnemyType
import com.overboard3d.game.GamePhase
import com.overboard3d.game.GameWorld
import com.overboard3d.game.InputState
import com.overboard3d.game.WeaponType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameWorldTest {

    @Test
    fun playerShipSteersAndAcceleratesWithJoystick() {
        val world = GameWorld(sound = null)
        world.startNewGame()
        val startZ = world.player.z
        val input = InputState().apply { joyY = 1.0f }

        repeat(30) { world.step(0.033f, input) }

        assertTrue("Ship should move forward (+Z)", world.player.z > startZ + 5f)
        assertTrue("Ship should build speed", world.player.speed > 8f)
    }

    @Test
    fun broadsidesFireThreeCannonballsPerSide() {
        val world = GameWorld(sound = null)
        world.startNewGame()
        world.fireBroadside(isStarboard = true)
        assertEquals(3, world.projectiles.size)

        world.fireBroadside(isStarboard = false)
        assertEquals(6, world.projectiles.size)
    }

    @Test
    fun specialArsenalWorksForFlamethrowerMinesAndLightning() {
        val world = GameWorld(sound = null)
        world.startNewGame()

        // 1. Flamethrower
        world.player.selectedWeapon = WeaponType.FLAMETHROWER
        val initialFlame = world.player.flameAmmo
        world.fireSpecialWeapon()
        assertEquals(initialFlame - 1, world.player.flameAmmo)
        assertTrue(world.projectiles.any { it.isFlame })

        // 2. Sea Mines
        world.player.selectedWeapon = WeaponType.SEA_MINES
        val initialMines = world.player.mineAmmo
        world.fireSpecialWeapon()
        assertEquals(initialMines - 1, world.player.mineAmmo)
        assertEquals(1, world.mines.size)

        // 3. Chain Lightning hits nearby enemy
        world.enemies.clear()
        val enemy = EnemyShip(999, EnemyType.SLOOP, world.player.x, world.player.z + 10f, 0f, hp = 80f, maxHp = 80f)
        world.enemies.add(enemy)
        world.player.selectedWeapon = WeaponType.LIGHTNING
        val initialLightning = world.player.lightningAmmo
        world.fireSpecialWeapon()
        assertEquals(initialLightning - 1, world.player.lightningAmmo)
        assertTrue("Lightning should damage nearby enemy", enemy.hp < 80f)
        assertTrue("Lightning arc should be created", world.lightningArcs.isNotEmpty())
    }

    @Test
    fun seaMineDetonatesOnEnemyContact() {
        val world = GameWorld(sound = null)
        world.startNewGame()
        world.enemies.clear()
        world.towers.clear()
        world.monsters.clear()

        world.player.selectedWeapon = WeaponType.SEA_MINES
        world.fireSpecialWeapon()
        val mine = world.mines.first()
        mine.armTimer = 0f

        val enemy = EnemyShip(500, EnemyType.SLOOP, mine.x, mine.z, 0f, hp = 40f, maxHp = 40f)
        world.enemies.add(enemy)

        world.step(0.033f, InputState())
        assertTrue("Mine should detonate and be removed", world.mines.isEmpty())
        assertTrue("Enemy should be destroyed by mine blast", enemy.hp <= 0f)
    }

    @Test
    fun clearingAllThreatsAwardsBonusAndDockingEntersFortress() {
        val world = GameWorld(sound = null)
        world.startNewGame()
        world.enemies.clear()
        world.towers.clear()
        world.monsters.clear()

        world.step(0.033f, InputState())
        assertTrue("Clearing sea threats should award bonus", world.seaBonusAwarded)
        assertEquals(GamePhase.PLAYING, world.phase)

        // Sail up to the fortress dock at north end
        world.player.x = world.endFortress.dockX
        world.player.z = world.endFortress.dockZ
        repeat(30) { world.step(0.05f, InputState()) }
        assertEquals(GamePhase.FORTRESS_BATTLE, world.phase)
    }
}
