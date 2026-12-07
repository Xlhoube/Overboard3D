package com.overboard3d

import com.overboard3d.game.BattleTurnPhase
import com.overboard3d.game.CrewFactory
import com.overboard3d.game.CrewMember
import com.overboard3d.game.CrewRole
import com.overboard3d.game.GamePhase
import com.overboard3d.game.GameWorld
import com.overboard3d.game.InputState
import com.overboard3d.game.TurnAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FortressTurnBattleTest {

    @Test
    fun initialCrewStartsWithThreeMembersAndEntersBattleOnDocking() {
        val world = GameWorld(sound = null)
        world.startNewGame()

        assertEquals(3, world.crew.size)
        assertEquals("Capitão Jojo", world.crew[0].name)
        assertEquals(CrewRole.CAPTAIN, world.crew[0].role)

        world.enemies.clear()
        world.towers.clear()
        world.monsters.clear()
        world.step(0.05f, InputState())
        assertTrue("Clearing all threats should unlock the fortress dock", world.fortressUnlocked)

        world.player.x = world.endFortress.dockX
        world.player.z = world.endFortress.dockZ
        repeat(30) { world.step(0.05f, InputState()) }

        assertEquals(GamePhase.FORTRESS_BATTLE, world.phase)
        val battle = world.fortressBattle!!
        assertEquals(world.endFortress.name, battle.fortressName)
        assertTrue("Garrison should have at least 3 enemies", battle.enemies.size >= 3)
        assertEquals(BattleTurnPhase.PLAYER_INPUT, battle.turnPhase)
    }

    @Test
    fun sectionBarrierBlocksPassageUntilSectionClearedAndAllLevelsHaveBoss() {
        for (lvl in 1..4) {
            val world = GameWorld(sound = null)
            world.startAtLevel(lvl)
            assertEquals(3, world.totalSections)
            assertTrue(
                "Level $lvl should contain a Naval Boss",
                world.enemies.any { it.type == com.overboard3d.game.EnemyType.ADMIRAL_BOSS }
            )
            val gate1 = world.activeBarrierZ!!
            // Attempt to sail past closed barrier 1 -> clamped behind gate1
            world.player.z = gate1 + 10f
            world.step(0.05f, InputState())
            assertTrue("Player should be blocked behind closed section 1 barrier", world.player.z < gate1)

            // Clear Section 1 threats -> barrier 1 opens and currentSection advances to 1
            world.enemies.removeAll { it.z <= gate1 }
            world.towers.removeAll { it.z <= gate1 }
            world.monsters.removeAll { it.z <= gate1 }
            world.step(0.05f, InputState())
            assertEquals(1, world.currentSection)
        }
    }

    @Test
    fun turnCycleSupportsAttackDefendSpecialAndEnemyCounterattack() {
        val world = GameWorld(sound = null)
        world.startNewGame()
        world.enterFortressBattle()
        val battle = world.fortressBattle!!

        val firstEnemy = battle.enemies[0]
        val enemyHpBefore = firstEnemy.hp
        val actor0 = world.crew[0]

        // 1. Crew 0 attacks -> damages target and gains +1 energy
        world.performBattleAction(TurnAction.ATTACK)
        assertTrue("Attack should reduce enemy HP", firstEnemy.hp < enemyHpBefore)
        assertEquals(2, actor0.energy)
        assertEquals(BattleTurnPhase.ANIMATING_PLAYER, battle.turnPhase)

        // Advance past player animation delay to Crew 1
        repeat(20) { world.step(0.05f, InputState()) }
        assertEquals(BattleTurnPhase.PLAYER_INPUT, battle.turnPhase)
        assertEquals(1, battle.activeCrewIndex)

        // 2. Crew 1 defends -> sets guarding & gains +1 energy
        val actor1 = world.crew[1]
        actor1.hp = actor1.maxHp - 20
        world.performBattleAction(TurnAction.DEFEND)
        assertTrue(actor1.guarding)
        assertTrue(actor1.hp > actor1.maxHp - 20)
        assertEquals(2, actor1.energy)

        // Advance to Crew 2
        repeat(20) { world.step(0.05f, InputState()) }
        assertEquals(2, battle.activeCrewIndex)

        // 3. Crew 2 (Gunner) builds energy to 2 and fires AoE special
        val allEnemyHpBefore = battle.enemies.sumOf { it.hp }
        world.crew[2].energy = 2
        world.performBattleAction(TurnAction.SPECIAL)
        val allEnemyHpAfter = battle.enemies.sumOf { it.hp }
        assertTrue("Gunner special should damage multiple enemies", allEnemyHpAfter < allEnemyHpBefore - 20)

        // Advance through enemy turn back to Turn 2 Player Input
        repeat(80) { world.step(0.05f, InputState()) }
        assertEquals(2, battle.turnNumber)
        assertEquals(BattleTurnPhase.PLAYER_INPUT, battle.turnPhase)
    }

    @Test
    fun surgeonHealsPartyAndBruiserStunsEnemy() {
        val world = GameWorld(sound = null)
        world.startNewGame()
        world.crew.clear()
        world.crew.add(CrewMember(1, "Cirurgiã", CrewRole.SURGEON, 100, 50, 18, 5, energy = 2))
        world.crew.add(CrewMember(2, "Brutamontes", CrewRole.BRUISER, 150, 150, 25, 8, energy = 2))
        world.enterFortressBattle()
        world.crew[0].hp = 40
        world.crew[0].energy = 2
        world.crew[1].energy = 2

        world.performBattleAction(TurnAction.SPECIAL)
        assertTrue("Surgeon special should heal crew", world.crew[0].hp > 40)

        repeat(20) { world.step(0.05f, InputState()) }
        val target = world.fortressBattle!!.enemies[0]
        world.performBattleAction(TurnAction.SPECIAL)
        assertTrue("Bruiser special should stun target", target.stunnedTurns > 0)
    }

    @Test
    fun winningFortressOpensPortToRecruitTrainAndUpgradeShipForNextLevel() {
        val world = GameWorld(sound = null)
        world.startNewGame()
        world.enterFortressBattle()
        val battle = world.fortressBattle!!

        // Leave last enemy at 1 HP and finish it off
        for (i in 1 until battle.enemies.size) battle.enemies[i].hp = 0
        battle.enemies[0].hp = 1

        val goldBefore = world.player.gold
        world.performBattleAction(TurnAction.ATTACK)
        assertEquals(BattleTurnPhase.VICTORY_DELAY, battle.turnPhase)
        assertTrue("Conquering fortress should grant Gold", world.player.gold > goldBefore)

        // Advance victory delay -> opens PORT_UPGRADE
        repeat(40) { world.step(0.05f, InputState()) }
        assertEquals(GamePhase.PORT_UPGRADE, world.phase)
        assertEquals(3, world.portState!!.recruits.size)

        // Give plenty of gold to test recruiting, crew training, and ship upgrades
        world.player.gold = 1000
        val crewCountBefore = world.crew.size
        assertTrue(world.buyRecruit(0))
        assertEquals(crewCountBefore + 1, world.crew.size)

        val atkBefore = world.crew[0].atk
        assertTrue(world.buyCrewTraining())
        assertTrue("Crew training should boost crew ATK", world.crew[0].atk > atkBefore)

        val offerSkill = world.portState!!.shipUpgrades[0].skill
        val rankBefore = world.player.rank(offerSkill)
        assertTrue(world.buyShipUpgrade(0))
        assertEquals(rankBefore + 1, world.player.rank(offerSkill))

        // Sail into Level 2 preserving recruited crew and ship upgrades!
        world.proceedFromPort()
        assertEquals(GamePhase.PLAYING, world.phase)
        assertEquals(2, world.levelIndex)
        assertEquals(crewCountBefore + 1, world.crew.size)
        assertEquals(rankBefore + 1, world.player.rank(offerSkill))
    }

    @Test
    fun winningLevel4FortressGrantsCampaignVictoryAndLosingCrewTriggersGameOver() {
        val world = GameWorld(sound = null)
        world.loadLevel(4, resetScore = true, targetPhase = GamePhase.PLAYING)
        world.enterFortressBattle()
        val b4 = world.fortressBattle!!
        for (i in 1 until b4.enemies.size) b4.enemies[i].hp = 0
        b4.enemies[0].hp = 1
        world.performBattleAction(TurnAction.ATTACK)
        repeat(40) { world.step(0.05f, InputState()) }
        assertEquals(GamePhase.VICTORY, world.phase)

        // Now verify defeat triggers GAME_OVER
        world.startNewGame()
        world.enterFortressBattle()
        for (i in 1 until world.crew.size) world.crew[i].hp = 0
        world.crew[0].hp = 1
        world.performBattleAction(TurnAction.ATTACK)
        // Enemy turn wipes remaining crew member (1 HP)
        repeat(60) { world.step(0.05f, InputState()) }
        assertEquals(GamePhase.GAME_OVER, world.phase)
    }

    @Test
    fun crewCannotExceedMaxSize() {
        val world = GameWorld(sound = null)
        world.startNewGame()
        world.openPortUpgrades()
        world.player.gold = 5000
        assertTrue(world.buyRecruit(0))
        assertTrue(world.buyRecruit(1))
        assertEquals(CrewFactory.MAX_CREW_SIZE, world.crew.size)
        // 3rd recruit should be rejected once at MAX_CREW_SIZE (5)
        assertEquals(false, world.buyRecruit(2))
    }
}
