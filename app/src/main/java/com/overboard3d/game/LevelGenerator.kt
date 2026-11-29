package com.overboard3d.game

data class LevelSpec(
    val index: Int,
    val name: String,
    val arenaHalfSize: Float,
    val playerStartX: Float,
    val playerStartZ: Float,
    val islands: List<Island>,
    val towers: List<CoastalTower>,
    val enemies: List<EnemyShip>,
    val monsters: List<SeaMonster>,
    val pickups: List<Pickup>
)

object LevelGenerator {
    const val TOTAL_LEVELS = 3

    fun createLevel(levelIndex: Int): LevelSpec {
        return when (levelIndex) {
            1 -> buildLevel1()
            2 -> buildLevel2()
            else -> buildLevel3()
        }
    }

    private fun buildLevel1(): LevelSpec {
        var nextId = 1
        val islands = listOf(
            Island(-24f, -18f, 7.5f, 1.1f, 0),
            Island(26f, -20f, 8.0f, 1.2f, 1),
            Island(-28f, 24f, 7.0f, 1.0f, 2),
            Island(25f, 26f, 8.5f, 1.25f, 0)
        )
        val towers = listOf(
            CoastalTower(nextId++, -24f, -18f, 1.6f),
            CoastalTower(nextId++, 25f, 26f, 1.8f)
        )
        val enemies = listOf(
            EnemyShip(nextId++, EnemyType.SLOOP, -12f, 26f, 3.1f, hp = 45f, maxHp = 45f),
            EnemyShip(nextId++, EnemyType.SLOOP, 16f, 22f, 2.5f, hp = 45f, maxHp = 45f),
            EnemyShip(nextId++, EnemyType.SLOOP, -38f, 0f, 1.5f, hp = 45f, maxHp = 45f),
            EnemyShip(nextId++, EnemyType.GALLEON, 0f, 42f, 3.14f, hp = 110f, maxHp = 110f)
        )
        val monsters = listOf(
            SeaMonster(nextId++, MonsterType.SEA_SERPENT, 36f, 2f, -1.5f, hp = 95f, maxHp = 95f)
        )
        val pickups = listOf(
            Pickup(0f, -14f, PickupType.FLAME_AMMO),
            Pickup(-14f, 4f, PickupType.MINE_AMMO),
            Pickup(14f, -6f, PickupType.LIGHTNING_AMMO),
            Pickup(0f, 18f, PickupType.TREASURE),
            Pickup(-38f, -32f, PickupType.REPAIR)
        )
        return LevelSpec(
            index = 1,
            name = "BAÍA DOS PIRATAS",
            arenaHalfSize = 62f,
            playerStartX = 0f,
            playerStartZ = -34f,
            islands = islands,
            towers = towers,
            enemies = enemies,
            monsters = monsters,
            pickups = pickups
        )
    }

    private fun buildLevel2(): LevelSpec {
        var nextId = 100
        val islands = listOf(
            Island(-20f, -12f, 7.2f, 1.15f, 1),
            Island(20f, -12f, 7.2f, 1.15f, 2),
            Island(-24f, 20f, 8.0f, 1.2f, 0),
            Island(24f, 20f, 8.0f, 1.2f, 1),
            Island(0f, 42f, 9.0f, 1.35f, 2)
        )
        val towers = listOf(
            CoastalTower(nextId++, -20f, -12f, 1.6f),
            CoastalTower(nextId++, 20f, -12f, 1.6f),
            CoastalTower(nextId++, -24f, 20f, 1.8f),
            CoastalTower(nextId++, 24f, 20f, 1.8f)
        )
        val enemies = listOf(
            EnemyShip(nextId++, EnemyType.SLOOP, -38f, 4f, 1.4f, hp = 50f, maxHp = 50f),
            EnemyShip(nextId++, EnemyType.SLOOP, 38f, 4f, -1.4f, hp = 50f, maxHp = 50f),
            EnemyShip(nextId++, EnemyType.GALLEON, -12f, 34f, 2.8f, hp = 120f, maxHp = 120f),
            EnemyShip(nextId++, EnemyType.GALLEON, 12f, 34f, -2.8f, hp = 120f, maxHp = 120f)
        )
        val monsters = listOf(
            SeaMonster(nextId++, MonsterType.KRAKEN, 0f, 6f, 3.14f, hp = 160f, maxHp = 160f),
            SeaMonster(nextId++, MonsterType.SEA_SERPENT, -36f, -30f, 0.8f, hp = 105f, maxHp = 105f)
        )
        val pickups = listOf(
            Pickup(0f, -24f, PickupType.FLAME_AMMO),
            Pickup(-10f, -24f, PickupType.MINE_AMMO),
            Pickup(10f, -24f, PickupType.LIGHTNING_AMMO),
            Pickup(0f, 22f, PickupType.REPAIR),
            Pickup(38f, 36f, PickupType.TREASURE)
        )
        return LevelSpec(
            index = 2,
            name = "ESTREITO DOS CANHÕES",
            arenaHalfSize = 68f,
            playerStartX = 0f,
            playerStartZ = -42f,
            islands = islands,
            towers = towers,
            enemies = enemies,
            monsters = monsters,
            pickups = pickups
        )
    }

    private fun buildLevel3(): LevelSpec {
        var nextId = 200
        val islands = listOf(
            Island(-28f, -22f, 8.0f, 1.2f, 0),
            Island(28f, -22f, 8.0f, 1.2f, 1),
            Island(-30f, 24f, 8.5f, 1.25f, 2),
            Island(30f, 24f, 8.5f, 1.25f, 0),
            Island(0f, 0f, 6.5f, 1.1f, 1)
        )
        val towers = listOf(
            CoastalTower(nextId++, -28f, -22f, 1.8f, hp = 90f, maxHp = 90f),
            CoastalTower(nextId++, 28f, -22f, 1.8f, hp = 90f, maxHp = 90f),
            CoastalTower(nextId++, -30f, 24f, 1.8f, hp = 90f, maxHp = 90f),
            CoastalTower(nextId++, 30f, 24f, 1.8f, hp = 90f, maxHp = 90f)
        )
        val enemies = listOf(
            EnemyShip(nextId++, EnemyType.SLOOP, -18f, 36f, 3.1f, hp = 55f, maxHp = 55f),
            EnemyShip(nextId++, EnemyType.SLOOP, 18f, 36f, 3.1f, hp = 55f, maxHp = 55f),
            EnemyShip(nextId++, EnemyType.GALLEON, 0f, 44f, 3.14f, hp = 140f, maxHp = 140f),
            EnemyShip(nextId++, EnemyType.GALLEON, -42f, 0f, 1.57f, hp = 135f, maxHp = 135f),
            EnemyShip(nextId++, EnemyType.GALLEON, 42f, 0f, -1.57f, hp = 135f, maxHp = 135f)
        )
        val monsters = listOf(
            SeaMonster(nextId++, MonsterType.KRAKEN, -16f, 12f, 2.5f, hp = 180f, maxHp = 180f),
            SeaMonster(nextId++, MonsterType.KRAKEN, 16f, 12f, -2.5f, hp = 180f, maxHp = 180f),
            SeaMonster(nextId++, MonsterType.SEA_SERPENT, 0f, 24f, 3.14f, hp = 120f, maxHp = 120f)
        )
        val pickups = listOf(
            Pickup(0f, -26f, PickupType.REPAIR),
            Pickup(-14f, -26f, PickupType.FLAME_AMMO),
            Pickup(14f, -26f, PickupType.MINE_AMMO),
            Pickup(0f, -14f, PickupType.LIGHTNING_AMMO),
            Pickup(-16f, -4f, PickupType.TREASURE),
            Pickup(16f, -4f, PickupType.TREASURE)
        )
        return LevelSpec(
            index = 3,
            name = "COVIL DO KRAKEN",
            arenaHalfSize = 72f,
            playerStartX = 0f,
            playerStartZ = -46f,
            islands = islands,
            towers = towers,
            enemies = enemies,
            monsters = monsters,
            pickups = pickups
        )
    }
}
