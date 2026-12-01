package com.overboard3d.game

data class LevelSpec(
    val index: Int,
    val name: String,
    val biome: Biome,
    val missionType: MissionType,
    val missionTarget: Int, // treasures count, forts count, survival seconds, or boss count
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
    const val TOTAL_LEVELS = 4

    fun createLevel(levelIndex: Int): LevelSpec {
        return when (levelIndex) {
            1 -> buildLevel1()
            2 -> buildLevel2()
            3 -> buildLevel3()
            else -> buildLevel4()
        }
    }

    /**
     * Level 1: Tropical Archipelago — Treasure Hunt (collect 5 treasure chests in a larger map)
     */
    private fun buildLevel1(): LevelSpec {
        var nextId = 1
        val islands = listOf(
            Island(-45f, -38f, 9.0f, 1.15f, 0),
            Island(48f, -32f, 9.5f, 1.25f, 1),
            Island(-52f, 34f, 8.5f, 1.05f, 2),
            Island(44f, 42f, 10.0f, 1.30f, 0),
            Island(0f, 6f, 7.5f, 1.10f, 1),
            Island(-14f, 68f, 8.0f, 1.20f, 2),
            Island(68f, 8f, 8.5f, 1.15f, 0)
        )
        val towers = listOf(
            CoastalTower(nextId++, -45f, -38f, 1.7f),
            CoastalTower(nextId++, 44f, 42f, 1.9f),
            CoastalTower(nextId++, 0f, 6f, 1.6f)
        )
        val enemies = listOf(
            EnemyShip(nextId++, EnemyType.SLOOP, -22f, 30f, 3.1f, hp = 48f, maxHp = 48f),
            EnemyShip(nextId++, EnemyType.SLOOP, 28f, 24f, 2.5f, hp = 48f, maxHp = 48f),
            EnemyShip(nextId++, EnemyType.FIRESHIP, -55f, 0f, 1.5f, hp = 32f, maxHp = 32f),
            EnemyShip(nextId++, EnemyType.MORTAR_FRIGATE, 30f, -15f, -2.0f, hp = 78f, maxHp = 78f),
            EnemyShip(nextId++, EnemyType.GALLEON, 4f, 58f, 3.14f, hp = 115f, maxHp = 115f)
        )
        val monsters = listOf(
            SeaMonster(nextId++, MonsterType.SEA_SERPENT, 62f, -18f, -1.5f, hp = 100f, maxHp = 100f)
        )
        val pickups = listOf(
            // 5 Mission Treasure Chests spread across the archipelago
            Pickup(-65f, -55f, PickupType.TREASURE),
            Pickup(68f, -52f, PickupType.TREASURE),
            Pickup(-68f, 58f, PickupType.TREASURE),
            Pickup(65f, 62f, PickupType.TREASURE),
            Pickup(0f, 82f, PickupType.TREASURE),
            // Supplies
            Pickup(0f, -26f, PickupType.FLAME_AMMO),
            Pickup(-22f, -8f, PickupType.MINE_AMMO),
            Pickup(22f, -8f, PickupType.LIGHTNING_AMMO),
            Pickup(-34f, 16f, PickupType.REPAIR),
            Pickup(36f, 22f, PickupType.REPAIR)
        )
        return LevelSpec(
            index = 1,
            name = "BAÍA DOS TESOUROS",
            biome = Biome.TROPICAL,
            missionType = MissionType.TREASURE_HUNT,
            missionTarget = 5,
            arenaHalfSize = 110f,
            playerStartX = 0f,
            playerStartZ = -68f,
            islands = islands,
            towers = towers,
            enemies = enemies,
            monsters = monsters,
            pickups = pickups
        )
    }

    /**
     * Level 2: Storm Sea (Night) — Survive continuous waves for 75 seconds
     */
    private fun buildLevel2(): LevelSpec {
        var nextId = 100
        val islands = listOf(
            Island(-42f, -28f, 8.5f, 1.25f, 1),
            Island(42f, -28f, 8.5f, 1.25f, 2),
            Island(-48f, 36f, 9.5f, 1.30f, 0),
            Island(48f, 36f, 9.5f, 1.30f, 1),
            Island(0f, 68f, 10.5f, 1.40f, 2),
            Island(0f, -68f, 9.0f, 1.20f, 0)
        )
        val towers = listOf(
            CoastalTower(nextId++, -42f, -28f, 1.7f),
            CoastalTower(nextId++, 42f, -28f, 1.7f)
        )
        val enemies = listOf(
            EnemyShip(nextId++, EnemyType.FIRESHIP, -36f, 10f, 1.4f, hp = 35f, maxHp = 35f),
            EnemyShip(nextId++, EnemyType.FIRESHIP, 36f, 10f, -1.4f, hp = 35f, maxHp = 35f),
            EnemyShip(nextId++, EnemyType.MORTAR_FRIGATE, -18f, 48f, 2.8f, hp = 85f, maxHp = 85f),
            EnemyShip(nextId++, EnemyType.GALLEON, 18f, 48f, -2.8f, hp = 125f, maxHp = 125f)
        )
        val monsters = listOf(
            SeaMonster(nextId++, MonsterType.KRAKEN, 0f, 22f, 3.14f, hp = 165f, maxHp = 165f)
        )
        val pickups = listOf(
            Pickup(0f, -34f, PickupType.FLAME_AMMO),
            Pickup(-18f, -34f, PickupType.MINE_AMMO),
            Pickup(18f, -34f, PickupType.LIGHTNING_AMMO),
            Pickup(0f, 0f, PickupType.REPAIR),
            Pickup(-62f, 0f, PickupType.REPAIR),
            Pickup(62f, 0f, PickupType.TREASURE)
        )
        return LevelSpec(
            index = 2,
            name = "NOITE DA TEMPESTADE",
            biome = Biome.STORM,
            missionType = MissionType.SURVIVE_WAVES,
            missionTarget = 75,
            arenaHalfSize = 115f,
            playerStartX = 0f,
            playerStartZ = -42f,
            islands = islands,
            towers = towers,
            enemies = enemies,
            monsters = monsters,
            pickups = pickups
        )
    }

    /**
     * Level 3: Volcanic Caldera (Sunset) — Destroy all 5 Coastal Fortresses
     */
    private fun buildLevel3(): LevelSpec {
        var nextId = 200
        val islands = listOf(
            Island(-56f, -44f, 9.5f, 1.35f, 0),
            Island(56f, -44f, 9.5f, 1.35f, 1),
            Island(-60f, 44f, 10.0f, 1.40f, 2),
            Island(60f, 44f, 10.0f, 1.40f, 0),
            Island(0f, 0f, 11.5f, 1.55f, 1),
            Island(0f, 80f, 9.0f, 1.25f, 2)
        )
        val towers = listOf(
            CoastalTower(nextId++, -56f, -44f, 1.9f, hp = 90f, maxHp = 90f),
            CoastalTower(nextId++, 56f, -44f, 1.9f, hp = 90f, maxHp = 90f),
            CoastalTower(nextId++, -60f, 44f, 2.0f, hp = 95f, maxHp = 95f),
            CoastalTower(nextId++, 60f, 44f, 2.0f, hp = 95f, maxHp = 95f),
            CoastalTower(nextId++, 0f, 0f, 2.3f, hp = 120f, maxHp = 120f)
        )
        val enemies = listOf(
            EnemyShip(nextId++, EnemyType.FIRESHIP, -28f, -20f, 0.8f, hp = 38f, maxHp = 38f),
            EnemyShip(nextId++, EnemyType.FIRESHIP, 28f, -20f, -0.8f, hp = 38f, maxHp = 38f),
            EnemyShip(nextId++, EnemyType.MORTAR_FRIGATE, -36f, 28f, 2.2f, hp = 92f, maxHp = 92f),
            EnemyShip(nextId++, EnemyType.MORTAR_FRIGATE, 36f, 28f, -2.2f, hp = 92f, maxHp = 92f),
            EnemyShip(nextId++, EnemyType.GALLEON, 0f, 52f, 3.14f, hp = 135f, maxHp = 135f)
        )
        val monsters = listOf(
            SeaMonster(nextId++, MonsterType.SEA_SERPENT, -78f, 0f, 1.2f, hp = 120f, maxHp = 120f),
            SeaMonster(nextId++, MonsterType.SEA_SERPENT, 78f, 0f, -1.2f, hp = 120f, maxHp = 120f)
        )
        val pickups = listOf(
            Pickup(0f, -54f, PickupType.FLAME_AMMO),
            Pickup(-20f, -54f, PickupType.MINE_AMMO),
            Pickup(20f, -54f, PickupType.LIGHTNING_AMMO),
            Pickup(-34f, 0f, PickupType.REPAIR),
            Pickup(34f, 0f, PickupType.REPAIR),
            Pickup(0f, 36f, PickupType.TREASURE)
        )
        return LevelSpec(
            index = 3,
            name = "FORTALEZAS DE FOGO",
            biome = Biome.VOLCANIC,
            missionType = MissionType.DESTROY_FORTS,
            missionTarget = 5,
            arenaHalfSize = 125f,
            playerStartX = 0f,
            playerStartZ = -84f,
            islands = islands,
            towers = towers,
            enemies = enemies,
            monsters = monsters,
            pickups = pickups
        )
    }

    /**
     * Level 4: Arctic Sea — Boss Hunt (Defeat the Admiral Flagship)
     */
    private fun buildLevel4(): LevelSpec {
        var nextId = 300
        val islands = listOf(
            Island(-62f, -48f, 10.0f, 1.30f, 2),
            Island(62f, -48f, 10.0f, 1.30f, 0),
            Island(-66f, 48f, 10.5f, 1.35f, 1),
            Island(66f, 48f, 10.5f, 1.35f, 2),
            Island(-28f, 12f, 8.0f, 1.15f, 0),
            Island(28f, 12f, 8.0f, 1.15f, 1)
        )
        val towers = listOf(
            CoastalTower(nextId++, -62f, -48f, 1.9f, hp = 95f, maxHp = 95f),
            CoastalTower(nextId++, 62f, -48f, 1.9f, hp = 95f, maxHp = 95f)
        )
        val enemies = listOf(
            // Boss Admiral Flagship!
            EnemyShip(nextId++, EnemyType.ADMIRAL_BOSS, 0f, 62f, 3.14f, hp = 420f, maxHp = 420f),
            // Escort fleet
            EnemyShip(nextId++, EnemyType.MORTAR_FRIGATE, -26f, 52f, 3.14f, hp = 95f, maxHp = 95f),
            EnemyShip(nextId++, EnemyType.MORTAR_FRIGATE, 26f, 52f, 3.14f, hp = 95f, maxHp = 95f),
            EnemyShip(nextId++, EnemyType.FIRESHIP, -44f, 16f, 2.0f, hp = 40f, maxHp = 40f),
            EnemyShip(nextId++, EnemyType.FIRESHIP, 44f, 16f, -2.0f, hp = 40f, maxHp = 40f)
        )
        val monsters = listOf(
            SeaMonster(nextId++, MonsterType.KRAKEN, 0f, -12f, 3.14f, hp = 180f, maxHp = 180f)
        )
        val pickups = listOf(
            Pickup(0f, -60f, PickupType.FLAME_AMMO),
            Pickup(-18f, -60f, PickupType.MINE_AMMO),
            Pickup(18f, -60f, PickupType.LIGHTNING_AMMO),
            Pickup(-46f, -16f, PickupType.REPAIR),
            Pickup(46f, -16f, PickupType.REPAIR),
            Pickup(0f, 28f, PickupType.REPAIR),
            Pickup(-78f, 0f, PickupType.TREASURE),
            Pickup(78f, 0f, PickupType.TREASURE)
        )
        return LevelSpec(
            index = 4,
            name = "FROTA DO ALMIRANTE",
            biome = Biome.ARCTIC,
            missionType = MissionType.BOSS_HUNT,
            missionTarget = 1,
            arenaHalfSize = 135f,
            playerStartX = 0f,
            playerStartZ = -90f,
            islands = islands,
            towers = towers,
            enemies = enemies,
            monsters = monsters,
            pickups = pickups
        )
    }
}
