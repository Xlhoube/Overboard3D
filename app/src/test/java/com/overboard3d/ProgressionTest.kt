package com.overboard3d

import com.overboard3d.game.EnemyShip
import com.overboard3d.game.EnemyType
import com.overboard3d.game.GamePhase
import com.overboard3d.game.GameWorld
import com.overboard3d.game.InputState
import com.overboard3d.game.Progression
import com.overboard3d.game.Skill
import com.overboard3d.game.WeaponType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressionTest {

    private fun freshWorld(): GameWorld {
        val world = GameWorld(sound = null)
        world.startNewGame()
        world.enemies.clear()
        world.towers.clear()
        world.monsters.clear()
        return world
    }

    private fun enemyAt(id: Int, x: Float, z: Float) =
        EnemyShip(id, EnemyType.GALLEON, x, z, 0f, hp = 500f, maxHp = 500f)

    @Test
    fun xpCurveGrowsWithLevel() {
        assertTrue(Progression.xpForNext(2) > Progression.xpForNext(1))
        assertTrue(Progression.xpForNext(10) > Progression.xpForNext(5))
    }

    @Test
    fun gainingEnoughXpOpensSkillChoiceAndPausesGame() {
        val world = freshWorld()
        world.awardKill(gold = 10, xp = Progression.xpForNext(1))
        world.step(0.033f, InputState())

        assertEquals(GamePhase.LEVEL_UP, world.phase)
        assertEquals(3, world.skillChoices.size)
        assertEquals(2, world.player.level)
        assertEquals(10, world.player.gold)
    }

    @Test
    fun choosingSkillAppliesItAndResumesPlay() {
        val world = freshWorld()
        world.awardKill(gold = 0, xp = Progression.xpForNext(1))
        world.step(0.033f, InputState())
        val chosen = world.skillChoices[0]

        world.chooseSkill(0)

        assertEquals(GamePhase.PLAYING, world.phase)
        assertEquals(1, world.player.rank(chosen))
    }

    @Test
    fun hullSkillRaisesMaxHull() {
        val world = freshWorld()
        val before = world.player.maxHp
        world.player.hp = 10f
        world.applySkill(Skill.HULL)
        assertEquals(before + 25f, world.player.maxHp, 0.001f)
        assertTrue(world.player.hp > 10f)
    }

    @Test
    fun multipleLevelUpsAreQueued() {
        val world = freshWorld()
        world.awardKill(gold = 0, xp = Progression.xpForNext(1) + Progression.xpForNext(2))
        world.step(0.033f, InputState())
        assertEquals(GamePhase.LEVEL_UP, world.phase)
        world.chooseSkill(0)
        assertEquals("Second level-up still pending", GamePhase.LEVEL_UP, world.phase)
        world.chooseSkill(0)
        assertEquals(GamePhase.PLAYING, world.phase)
    }

    @Test
    fun scavengerBoostsGoldAndXp() {
        val world = freshWorld()
        world.applySkill(Skill.SCAVENGER)
        world.awardKill(gold = 100, xp = 10)
        assertEquals(120, world.player.gold)
    }

    @Test
    fun newGameResetsProgression() {
        val world = freshWorld()
        world.awardKill(gold = 500, xp = 10)
        world.applySkill(Skill.HULL)
        world.startNewGame()
        assertEquals(0, world.player.gold)
        assertEquals(1, world.player.level)
        assertEquals(0, world.player.rank(Skill.HULL))
        assertEquals(100f, world.player.maxHp, 0.001f)
    }

    @Test
    fun lightningIgnoresTargetsBeyondNerfedRange() {
        val world = freshWorld()
        val far = enemyAt(1, world.player.x, world.player.z + 22f)
        world.enemies.add(far)
        world.player.selectedWeapon = WeaponType.LIGHTNING
        world.fireSpecialWeapon()
        assertEquals(500f, far.hp, 0.001f)
    }

    @Test
    fun lightningChainsAtMostTwoTargetsAtBaseRank() {
        val world = freshWorld()
        val a = enemyAt(1, world.player.x, world.player.z + 8f)
        val b = enemyAt(2, world.player.x, world.player.z + 12f)
        val c = enemyAt(3, world.player.x, world.player.z + 16f)
        world.enemies.addAll(listOf(a, b, c))
        world.player.selectedWeapon = WeaponType.LIGHTNING
        world.fireSpecialWeapon()
        val hit = listOf(a, b, c).count { it.hp < 500f }
        assertEquals(Progression.LIGHTNING_BASE_CHAINS, hit)
    }

    @Test
    fun lightningFirstHitIsModest() {
        val world = freshWorld()
        val a = enemyAt(1, world.player.x, world.player.z + 8f)
        world.enemies.add(a)
        world.player.selectedWeapon = WeaponType.LIGHTNING
        world.fireSpecialWeapon()
        val dmg = 500f - a.hp
        assertTrue("Damage was $dmg", dmg in 15f..25f)
    }

    @Test
    fun stormSkillAddsChainAndDamage() {
        val world = freshWorld()
        world.applySkill(Skill.STORM)
        val a = enemyAt(1, world.player.x, world.player.z + 8f)
        val b = enemyAt(2, world.player.x, world.player.z + 12f)
        val c = enemyAt(3, world.player.x, world.player.z + 16f)
        world.enemies.addAll(listOf(a, b, c))
        world.player.selectedWeapon = WeaponType.LIGHTNING
        world.fireSpecialWeapon()
        assertEquals(3, listOf(a, b, c).count { it.hp < 500f })
        assertTrue(500f - a.hp > Progression.LIGHTNING_DAMAGE)
    }

    @Test
    fun lightningCooldownIsLong() {
        val world = freshWorld()
        world.player.selectedWeapon = WeaponType.LIGHTNING
        world.fireSpecialWeapon()
        assertTrue(world.player.specialCooldown >= 1.2f)
    }
}
