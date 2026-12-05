package com.overboard3d.game

import com.overboard3d.engine.Vec3

enum class CrewRole(
    val labelPt: String,
    val specialNamePt: String,
    val specialDescPt: String,
    val baseMaxHp: Int,
    val baseAtk: Int,
    val baseDef: Int,
    val recruitCost: Int
) {
    CAPTAIN("CAPITÃO", "TIRO CERTEIRO", "Disparo poderoso (+75% dano)", 120, 24, 6, 0),
    SWASHBUCKLER("ESPADACHIM", "GOLPE DUPLO", "Dois cortes rápidos no alvo", 100, 26, 4, 110),
    GUNNER("ARTILHEIRO", "BOMBA GERAL", "Atinge todos os inimigos", 95, 22, 4, 120),
    SURGEON("CIRURGIÃO", "ELIXIR DE RUM", "Cura toda a tripulação (+35%)", 95, 16, 5, 130),
    BRUISER("BRUTAMONTES", "QUEBRA-ESCUDOS", "Golpe pesado + atordoa 1 turno", 150, 25, 8, 145),
    PYRO("PIROMANTE", "CHUVA DE FOGO", "Explosão de fogo em área", 90, 24, 3, 155)
}

data class CrewMember(
    val id: Int,
    val name: String,
    val role: CrewRole,
    var maxHp: Int,
    var hp: Int,
    var atk: Int,
    var def: Int,
    var energy: Int = 1,
    val maxEnergy: Int = 3,
    var guarding: Boolean = false,
    var actedThisTurn: Boolean = false,
    var animProgress: Float = 0f,
    var hitFlash: Float = 0f
) {
    val isAlive: Boolean get() = hp > 0
}

enum class GarrisonArchetype(val labelPt: String, val isBoss: Boolean) {
    SOLDIER("SOLDADO", false),
    MUSKETEER("MOSQUETEIRO", false),
    BRUTE("BRUTAMONTES", false),
    PYROMANCER("PIROMANTE", false),
    COMMANDER_BOSS("COMANDANTE", true)
}

data class FortressEnemy(
    val id: Int,
    val name: String,
    val archetype: GarrisonArchetype,
    var maxHp: Int,
    var hp: Int,
    var atk: Int,
    var def: Int,
    var stunnedTurns: Int = 0,
    var animProgress: Float = 0f,
    var hitFlash: Float = 0f
) {
    val isAlive: Boolean get() = hp > 0
}

enum class TurnAction {
    ATTACK,
    SPECIAL,
    DEFEND
}

enum class BattleTurnPhase {
    PLAYER_INPUT,
    ANIMATING_PLAYER,
    ENEMY_TURN,
    VICTORY_DELAY,
    DEFEAT_DELAY
}

data class BattleProjectileFx(
    var x: Float,
    var y: Float,
    var z: Float,
    val tx: Float,
    val ty: Float,
    val tz: Float,
    var progress: Float = 0f,
    val color: Vec3,
    val size: Float = 0.48f
)

data class FortressBattleState(
    val levelIndex: Int,
    val fortressName: String,
    val enemies: ArrayList<FortressEnemy>,
    var turnPhase: BattleTurnPhase = BattleTurnPhase.PLAYER_INPUT,
    var turnNumber: Int = 1,
    var activeCrewIndex: Int = 0,
    var selectedTargetIndex: Int = 0,
    var activeEnemyIndex: Int = 0,
    var phaseTimer: Float = 0f,
    var combatLog: String = "ASSALTO À FORTALEZA! ESCOLHE A AÇÃO.",
    val fxList: ArrayList<BattleProjectileFx> = ArrayList()
)

data class RecruitOffer(
    val id: Int,
    val name: String,
    val role: CrewRole,
    val maxHp: Int,
    val atk: Int,
    val def: Int,
    val cost: Int,
    var purchased: Boolean = false
)

data class ShipUpgradeOffer(
    val skill: Skill,
    val cost: Int,
    var purchased: Boolean = false
)

data class PortState(
    val completedLevel: Int,
    val recruits: ArrayList<RecruitOffer>,
    val shipUpgrades: ArrayList<ShipUpgradeOffer>,
    var crewTrainCost: Int = 100,
    var crewTrainCount: Int = 0
)

// HUD snapshot DTOs
data class CrewHudInfo(
    val id: Int,
    val name: String,
    val role: CrewRole,
    val hp: Int,
    val maxHp: Int,
    val atk: Int,
    val def: Int,
    val energy: Int,
    val maxEnergy: Int,
    val guarding: Boolean,
    val acted: Boolean,
    val isActive: Boolean
)

data class EnemyHudInfo(
    val id: Int,
    val name: String,
    val archetype: GarrisonArchetype,
    val hp: Int,
    val maxHp: Int,
    val stunned: Boolean,
    val isSelected: Boolean
)

data class BattleHudSnapshot(
    val fortressName: String,
    val turnPhase: BattleTurnPhase,
    val turnNumber: Int,
    val activeCrewIndex: Int,
    val selectedTargetIndex: Int,
    val combatLog: String,
    val crew: List<CrewHudInfo>,
    val enemies: List<EnemyHudInfo>
)

data class RecruitOfferHud(
    val name: String,
    val role: CrewRole,
    val maxHp: Int,
    val atk: Int,
    val def: Int,
    val cost: Int,
    val purchased: Boolean
)

data class ShipUpgradeOfferHud(
    val skill: Skill,
    val currentRank: Int,
    val maxRank: Int,
    val cost: Int,
    val purchased: Boolean
)

data class PortHudSnapshot(
    val completedLevel: Int,
    val nextLevel: Int,
    val crewCount: Int,
    val crewMax: Int,
    val crewTrainCost: Int,
    val crewTrainCount: Int,
    val recruits: List<RecruitOfferHud>,
    val shipUpgrades: List<ShipUpgradeOfferHud>
)

object CrewFactory {
    const val MAX_CREW_SIZE = 5
    private var nextOfferId = 5000

    fun createInitialCrew(): ArrayList<CrewMember> = arrayListOf(
        CrewMember(
            id = 1,
            name = "Capitão Jojo",
            role = CrewRole.CAPTAIN,
            maxHp = CrewRole.CAPTAIN.baseMaxHp,
            hp = CrewRole.CAPTAIN.baseMaxHp,
            atk = CrewRole.CAPTAIN.baseAtk,
            def = CrewRole.CAPTAIN.baseDef,
            energy = 1
        ),
        CrewMember(
            id = 2,
            name = "Vasco",
            role = CrewRole.SWASHBUCKLER,
            maxHp = CrewRole.SWASHBUCKLER.baseMaxHp,
            hp = CrewRole.SWASHBUCKLER.baseMaxHp,
            atk = CrewRole.SWASHBUCKLER.baseAtk,
            def = CrewRole.SWASHBUCKLER.baseDef,
            energy = 1
        ),
        CrewMember(
            id = 3,
            name = "Brás",
            role = CrewRole.GUNNER,
            maxHp = CrewRole.GUNNER.baseMaxHp,
            hp = CrewRole.GUNNER.baseMaxHp,
            atk = CrewRole.GUNNER.baseAtk,
            def = CrewRole.GUNNER.baseDef,
            energy = 1
        )
    )

    fun createGarrisonForLevel(levelIndex: Int): ArrayList<FortressEnemy> = when (levelIndex) {
        1 -> arrayListOf(
            FortressEnemy(101, "Soldado Real", GarrisonArchetype.SOLDIER, 65, 65, 13, 3),
            FortressEnemy(102, "Mosqueteiro", GarrisonArchetype.MUSKETEER, 55, 55, 16, 2),
            FortressEnemy(103, "Cmdt. Barba-Ruiva", GarrisonArchetype.COMMANDER_BOSS, 115, 115, 20, 5)
        )
        2 -> arrayListOf(
            FortressEnemy(201, "Corsário Sombrio", GarrisonArchetype.SOLDIER, 80, 80, 16, 4),
            FortressEnemy(202, "Mosqueteiro Sombrio", GarrisonArchetype.MUSKETEER, 70, 70, 19, 3),
            FortressEnemy(203, "Brutamontes Negro", GarrisonArchetype.BRUTE, 95, 95, 20, 6),
            FortressEnemy(204, "Cap. Tempestade", GarrisonArchetype.COMMANDER_BOSS, 145, 145, 24, 6)
        )
        3 -> arrayListOf(
            FortressEnemy(301, "Guarda de Basalto", GarrisonArchetype.BRUTE, 95, 95, 19, 6),
            FortressEnemy(302, "Piromante Real", GarrisonArchetype.PYROMANCER, 85, 85, 22, 3),
            FortressEnemy(303, "Guarda de Basalto", GarrisonArchetype.SOLDIER, 95, 95, 18, 5),
            FortressEnemy(304, "General Magma", GarrisonArchetype.COMMANDER_BOSS, 185, 185, 26, 7)
        )
        else -> arrayListOf(
            FortressEnemy(401, "Guarda Glacial", GarrisonArchetype.BRUTE, 110, 110, 21, 7),
            FortressEnemy(402, "Granadeiro Ártico", GarrisonArchetype.PYROMANCER, 95, 95, 24, 4),
            FortressEnemy(403, "Elite Imperial", GarrisonArchetype.MUSKETEER, 115, 115, 23, 5),
            FortressEnemy(404, "Almirante Supremo", GarrisonArchetype.COMMANDER_BOSS, 240, 240, 30, 8)
        )
    }

    fun createPortState(
        completedLevel: Int,
        currentCrew: List<CrewMember>,
        player: PlayerShip
    ): PortState {
        val existingRoles = currentCrew.map { it.role }.toSet()
        val preferredOrder = listOf(
            CrewRole.SURGEON,
            CrewRole.BRUISER,
            CrewRole.PYRO,
            CrewRole.SWASHBUCKLER,
            CrewRole.GUNNER
        )
        val sortedRoles = preferredOrder.sortedBy { if (it in existingRoles) 1 else 0 }.take(3)

        val nameByRole = mapOf(
            CrewRole.SURGEON to listOf("Dra. Beatriz", "Mestre Duarte"),
            CrewRole.BRUISER to listOf("Goliath", "Trovão"),
            CrewRole.PYRO to listOf("Faísca", "Cinder"),
            CrewRole.SWASHBUCKLER to listOf("Inês", "Mateus"),
            CrewRole.GUNNER to listOf("Bomba", "Salazar")
        )

        val hpBonus = (completedLevel - 1) * 15
        val atkBonus = (completedLevel - 1) * 3
        val defBonus = (completedLevel - 1)

        val recruits = ArrayList<RecruitOffer>(3)
        sortedRoles.forEachIndexed { idx, role ->
            val pool = nameByRole[role] ?: listOf("Marujo")
            val chosenName = pool[(completedLevel + idx) % pool.size]
            recruits.add(
                RecruitOffer(
                    id = nextOfferId++,
                    name = chosenName,
                    role = role,
                    maxHp = role.baseMaxHp + hpBonus,
                    atk = role.baseAtk + atkBonus,
                    def = role.baseDef + defBonus,
                    cost = role.recruitCost + (completedLevel - 1) * 20
                )
            )
        }

        val availableSkills = Skill.entries.filter { player.rank(it) < it.maxRank }.take(4)
        val shipUpgrades = ArrayList<ShipUpgradeOffer>(availableSkills.size)
        for (sk in availableSkills) {
            val rank = player.rank(sk)
            shipUpgrades.add(ShipUpgradeOffer(skill = sk, cost = 80 + rank * 45))
        }

        return PortState(
            completedLevel = completedLevel,
            recruits = recruits,
            shipUpgrades = shipUpgrades,
            crewTrainCost = 95 + (completedLevel - 1) * 35
        )
    }
}
