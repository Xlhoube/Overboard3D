package com.overboard3d.game

import kotlin.math.PI

data class LevelSpec(
    val index: Int,
    val name: String,
    val biome: Biome,
    val missionType: MissionType,
    val missionTarget: Int,
    val arenaHalfX: Float,
    val arenaMinZ: Float,
    val arenaMaxZ: Float,
    val playerStartX: Float,
    val playerStartZ: Float,
    val endFortress: EndFortress,
    val sectionGates: List<Float>,
    val bossName: String,
    val islands: List<Island>,
    val walls: List<SeaWall>,
    val arches: List<SeaArch>,
    val landmarks: List<Landmark>,
    val powderKegs: List<PowderKeg>,
    val barricades: List<Barricade>,
    val whirlpools: List<Whirlpool>,
    val towers: List<CoastalTower>,
    val enemies: List<EnemyShip>,
    val monsters: List<SeaMonster>,
    val pickups: List<Pickup>
) {
    val arenaHalfSize: Float get() = arenaMaxZ * 0.5f
}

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
     * Builds sculpted East/West coastal walls along a 1942-style vertical rectangle
     * from [minZ] to [maxZ], plus southern start headland and northern wing walls
     * flanking the EndFortress at [fortressZ].
     */
    private fun buildCorridorCoastlines(
        halfX: Float,
        minZ: Float,
        maxZ: Float,
        fortressZ: Float,
        fortressHalfW: Float,
        style: WallStyle,
        cliffHeight: Float
    ): List<SeaWall> {
        val walls = ArrayList<SeaWall>()
        val length = maxZ - minZ
        val segCount = 9
        val segSpan = length / segCount
        val segHalfL = segSpan * 0.56f

        for (i in 0 until segCount) {
            val z = minZ + segSpan * (i + 0.5f)
            val wobble = if (i % 2 == 0) 0.08f else -0.08f
            val insetL = when (i % 3) {
                0 -> 1.2f
                1 -> 4.2f
                else -> 2.4f
            }
            val insetR = when ((i + 1) % 3) {
                0 -> 1.4f
                1 -> 4.4f
                else -> 2.2f
            }
            // West (+X) & East (-X) corridor walls
            walls.add(SeaWall(-halfX + insetL, z, 4.5f, segHalfL, yaw = wobble, height = cliffHeight, style = style))
            walls.add(SeaWall(halfX - insetR, z, 4.5f, segHalfL, yaw = -wobble, height = cliffHeight, style = style))
        }

        // Southern harbor closure behind player spawn (z = minZ)
        walls.add(SeaWall(-halfX * 0.5f, minZ + 1.5f, halfX * 0.55f, 4.2f, yaw = 0.04f, height = cliffHeight, style = style))
        walls.add(SeaWall(halfX * 0.5f, minZ + 1.5f, halfX * 0.55f, 4.2f, yaw = -0.04f, height = cliffHeight, style = style))

        // Northern wing seawalls framing the EndFortress flanks
        val wingHalfW = ((halfX - fortressHalfW) * 0.55f).coerceAtLeast(6f)
        val wingCenter = fortressHalfW + wingHalfW - 2f
        walls.add(SeaWall(-wingCenter, fortressZ, wingHalfW, 5.2f, yaw = 0f, height = cliffHeight * 1.1f, style = WallStyle.STONE_FORT))
        walls.add(SeaWall(wingCenter, fortressZ, wingHalfW, 5.2f, yaw = 0f, height = cliffHeight * 1.1f, style = WallStyle.STONE_FORT))

        return walls
    }

    /**
     * Level 1: Tropical Archipelago 1942 Corridor — Dock at Forte da Baía
     */
    private fun buildLevel1(): LevelSpec {
        var nextId = 1
        val halfX = 44f
        val minZ = -24f
        val maxZ = 310f
        val fortressZ = 296f
        val fortress = EndFortress(
            name = "FORTE DA BAÍA",
            x = 0f,
            z = fortressZ,
            dockX = 0f,
            dockZ = 281f,
            dockRadius = 11.5f,
            width = 36f
        )

        val islands = listOf(
            Island(-26f, 22f, 7.5f, 1.15f, 0),   // South harbor village headland
            Island(28f, 34f, 8.0f, 1.25f, 1),    // East lighthouse rock
            Island(-24f, 88f, 7.5f, 1.15f, 2),   // Mid-south smuggler bluff
            Island(24f, 146f, 8.0f, 1.20f, 0),   // Mid-channel eastern village isle
            Island(-26f, 198f, 7.5f, 1.15f, 1),  // North ruins outcrop
            Island(-26f, 252f, 7.0f, 1.20f, 2),  // West fortress guard isle
            Island(26f, 252f, 7.0f, 1.20f, 0)    // East fortress guard isle
        )

        val walls = ArrayList<SeaWall>().apply {
            addAll(buildCorridorCoastlines(halfX, minZ, maxZ, fortressZ, 17f, WallStyle.CLIFF_RIDGE, 7.2f))
            // Harbor departure piers flanking spawn (0, 0) cleanly
            add(SeaWall(-15f, 6f, 2.2f, 9.5f, yaw = 0.04f, height = 2.0f, style = WallStyle.WOOD_PIER))
            add(SeaWall(15f, 6f, 2.2f, 9.5f, yaw = -0.04f, height = 2.0f, style = WallStyle.WOOD_PIER))
            // Stone seawall arms framing the two navigable bridges at z=120 and z=224
            add(SeaWall(-26f, 120f, 10.5f, 2.8f, yaw = 0f, height = 4.6f, style = WallStyle.STONE_FORT))
            add(SeaWall(26f, 120f, 10.5f, 2.8f, yaw = 0f, height = 4.6f, style = WallStyle.STONE_FORT))
            add(SeaWall(-26f, 224f, 10.5f, 2.8f, yaw = 0f, height = 4.6f, style = WallStyle.STONE_FORT))
            add(SeaWall(26f, 224f, 10.5f, 2.8f, yaw = 0f, height = 4.6f, style = WallStyle.STONE_FORT))
        }

        val arches = listOf(
            SeaArch(0f, 120f, yaw = 0f, spanHalf = 14.5f, style = ArchStyle.STONE_BRIDGE),
            SeaArch(0f, 224f, yaw = 0f, spanHalf = 14.5f, style = ArchStyle.STONE_BRIDGE)
        )

        val landmarks = listOf(
            Landmark(28f, 34f, y = 2.5f, yaw = 0f, scale = 1.05f, type = LandmarkType.LIGHTHOUSE),
            Landmark(-26f, 22f, y = 2.3f, yaw = 0.5f, scale = 1.0f, type = LandmarkType.HARBOR_VILLAGE),
            Landmark(24f, 146f, y = 2.3f, yaw = -0.9f, scale = 0.95f, type = LandmarkType.HARBOR_VILLAGE),
            Landmark(-26f, 198f, y = 2.2f, yaw = 0.2f, scale = 1.0f, type = LandmarkType.RUIN_TEMPLE),
            Landmark(-30f, 58f, y = 0f, yaw = 0.7f, scale = 1.1f, type = LandmarkType.SHIPWRECK, solidRadius = 3.0f),
            Landmark(31f, 182f, y = 0f, yaw = -0.8f, scale = 1.1f, type = LandmarkType.SHIPWRECK, solidRadius = 3.0f),
            Landmark(-9f, 20f, type = LandmarkType.BUOY),
            Landmark(9f, 20f, type = LandmarkType.BUOY),
            Landmark(-9f, 274f, type = LandmarkType.BUOY),
            Landmark(9f, 274f, type = LandmarkType.BUOY)
        )

        val barricades = listOf(
            Barricade(nextId++, 0f, 70f, yaw = 0f, halfW = 7.5f, hp = 50f, maxHp = 50f),
            Barricade(nextId++, -14f, 174f, yaw = 0.3f, halfW = 7.0f, hp = 50f, maxHp = 50f)
        )

        val powderKegs = listOf(
            PowderKeg(nextId++, -4f, 65f),
            PowderKeg(nextId++, 4f, 65f),
            PowderKeg(nextId++, -14f, 168f),
            PowderKeg(nextId++, -9f, 168f),
            PowderKeg(nextId++, 10f, 108f),
            PowderKeg(nextId++, -10f, 210f),
            PowderKeg(nextId++, -14f, 248f),
            PowderKeg(nextId++, 14f, 248f)
        )

        val whirlpools = listOf(
            Whirlpool(14f, 168f, outerRadius = 12.5f, coreRadius = 2.6f, pullStrength = 7.5f)
        )

        val towers = listOf(
            CoastalTower(nextId++, -16f, 88f, 0.25f),
            CoastalTower(nextId++, -17f, 250f, 0.25f),
            CoastalTower(nextId++, 17f, 250f, 0.25f)
        )

        val enemies = listOf(
            EnemyShip(nextId++, EnemyType.SLOOP, -14f, 46f, 3.14f, hp = 48f, maxHp = 48f),
            EnemyShip(nextId++, EnemyType.SLOOP, 16f, 52f, 3.14f, hp = 48f, maxHp = 48f),
            EnemyShip(nextId++, EnemyType.FIRESHIP, 0f, 100f, 3.14f, hp = 32f, maxHp = 32f),
            EnemyShip(nextId++, EnemyType.MORTAR_FRIGATE, -12f, 146f, 3.14f, hp = 75f, maxHp = 75f),
            EnemyShip(nextId++, EnemyType.SLOOP, 16f, 195f, 3.14f, hp = 50f, maxHp = 50f),
            EnemyShip(nextId++, EnemyType.ADMIRAL_BOSS, 0f, 258f, 3.14f, hp = 210f, maxHp = 210f)
        )

        val monsters = listOf(
            SeaMonster(nextId++, MonsterType.SEA_SERPENT, 8f, 186f, 3.14f, hp = 95f, maxHp = 95f)
        )

        val pickups = listOf(
            Pickup(-18f, 58f, PickupType.TREASURE),
            Pickup(18f, 98f, PickupType.TREASURE),
            Pickup(-22f, 178f, PickupType.TREASURE),
            Pickup(20f, 210f, PickupType.TREASURE),
            Pickup(0f, 266f, PickupType.TREASURE),
            Pickup(0f, 26f, PickupType.FLAME_AMMO),
            Pickup(-12f, 134f, PickupType.MINE_AMMO),
            Pickup(12f, 134f, PickupType.LIGHTNING_AMMO),
            Pickup(-14f, 200f, PickupType.REPAIR),
            Pickup(14f, 240f, PickupType.REPAIR)
        )

        return LevelSpec(
            index = 1,
            name = "BAÍA DOS TESOUROS",
            biome = Biome.TROPICAL,
            missionType = MissionType.TREASURE_HUNT,
            missionTarget = 5,
            arenaHalfX = halfX,
            arenaMinZ = minZ,
            arenaMaxZ = maxZ,
            playerStartX = 0f,
            playerStartZ = 0f,
            endFortress = fortress,
            sectionGates = listOf(120f, 224f),
            bossName = "CAPITÃO BARBA-NEGRA",
            islands = islands,
            walls = walls,
            arches = arches,
            landmarks = landmarks,
            powderKegs = powderKegs,
            barricades = barricades,
            whirlpools = whirlpools,
            towers = towers,
            enemies = enemies,
            monsters = monsters,
            pickups = pickups
        )
    }

    /**
     * Level 2: Storm Strait 1942 Corridor (Night) — Dock at Bastião da Tempestade
     */
    private fun buildLevel2(): LevelSpec {
        var nextId = 100
        val halfX = 46f
        val minZ = -24f
        val maxZ = 340f
        val fortressZ = 326f
        val fortress = EndFortress(
            name = "BASTIÃO DA TEMPESTADE",
            x = 0f,
            z = fortressZ,
            dockX = 0f,
            dockZ = 311f,
            dockRadius = 11.5f,
            width = 36f
        )

        val islands = listOf(
            Island(-28f, 36f, 8.0f, 1.35f, 1),
            Island(28f, 76f, 8.5f, 1.35f, 2),
            Island(-26f, 152f, 8.5f, 1.40f, 0),
            Island(26f, 198f, 8.5f, 1.40f, 1),
            Island(-28f, 272f, 7.5f, 1.30f, 2),
            Island(28f, 272f, 7.5f, 1.30f, 0)
        )

        val walls = ArrayList<SeaWall>().apply {
            addAll(buildCorridorCoastlines(halfX, minZ, maxZ, fortressZ, 17f, WallStyle.CLIFF_RIDGE, 8.5f))
            add(SeaWall(-28f, 114f, 11f, 3.2f, yaw = 0.08f, height = 6.5f, style = WallStyle.CLIFF_RIDGE))
            add(SeaWall(28f, 114f, 11f, 3.2f, yaw = -0.08f, height = 6.5f, style = WallStyle.CLIFF_RIDGE))
            add(SeaWall(-28f, 236f, 11f, 3.2f, yaw = -0.08f, height = 6.5f, style = WallStyle.CLIFF_RIDGE))
            add(SeaWall(28f, 236f, 11f, 3.2f, yaw = 0.08f, height = 6.5f, style = WallStyle.CLIFF_RIDGE))
        }

        val arches = listOf(
            SeaArch(0f, 114f, yaw = 0f, spanHalf = 14.5f, style = ArchStyle.ROCK_ARCH),
            SeaArch(0f, 236f, yaw = 0f, spanHalf = 14.5f, style = ArchStyle.ROCK_ARCH)
        )

        val landmarks = listOf(
            Landmark(-28f, 36f, y = 2.7f, yaw = 0f, scale = 1.1f, type = LandmarkType.LIGHTHOUSE),
            Landmark(26f, 198f, y = 2.7f, yaw = 1.6f, scale = 1.1f, type = LandmarkType.LIGHTHOUSE),
            Landmark(-26f, 152f, y = 2.6f, yaw = 0f, scale = 1.1f, type = LandmarkType.RUIN_TEMPLE),
            Landmark(29f, 44f, y = 0f, yaw = 0.8f, scale = 1.15f, type = LandmarkType.SHIPWRECK, solidRadius = 3.0f),
            Landmark(-30f, 188f, y = 0f, yaw = -1.1f, scale = 1.15f, type = LandmarkType.SHIPWRECK, solidRadius = 3.0f),
            Landmark(24f, 292f, y = 0f, yaw = 2.1f, scale = 1.1f, type = LandmarkType.SHIPWRECK, solidRadius = 3.0f),
            Landmark(-10f, 22f, type = LandmarkType.BUOY),
            Landmark(10f, 22f, type = LandmarkType.BUOY),
            Landmark(-10f, 298f, type = LandmarkType.BUOY),
            Landmark(10f, 298f, type = LandmarkType.BUOY)
        )

        val barricades = listOf(
            Barricade(nextId++, -14f, 84f, yaw = 0.25f, halfW = 7.0f, hp = 55f, maxHp = 55f),
            Barricade(nextId++, 14f, 214f, yaw = -0.25f, halfW = 7.0f, hp = 55f, maxHp = 55f)
        )

        val powderKegs = listOf(
            PowderKeg(nextId++, -12f, 78f),
            PowderKeg(nextId++, -17f, 78f),
            PowderKeg(nextId++, 0f, 102f),
            PowderKeg(nextId++, 12f, 166f),
            PowderKeg(nextId++, -12f, 166f),
            PowderKeg(nextId++, 14f, 208f),
            PowderKeg(nextId++, -14f, 278f),
            PowderKeg(nextId++, 14f, 278f)
        )

        val whirlpools = listOf(
            Whirlpool(-16f, 146f, outerRadius = 13.5f, coreRadius = 2.8f, pullStrength = 8.5f),
            Whirlpool(16f, 258f, outerRadius = 13.5f, coreRadius = 2.8f, pullStrength = 8.5f)
        )

        val towers = listOf(
            CoastalTower(nextId++, -18f, 36f, 0.25f),
            CoastalTower(nextId++, 18f, 76f, 0.25f),
            CoastalTower(nextId++, -18f, 272f, 0.25f),
            CoastalTower(nextId++, 18f, 272f, 0.25f)
        )

        val enemies = listOf(
            EnemyShip(nextId++, EnemyType.FIRESHIP, -14f, 54f, 3.14f, hp = 35f, maxHp = 35f),
            EnemyShip(nextId++, EnemyType.FIRESHIP, 14f, 64f, 3.14f, hp = 35f, maxHp = 35f),
            EnemyShip(nextId++, EnemyType.SLOOP, 0f, 134f, 3.14f, hp = 52f, maxHp = 52f),
            EnemyShip(nextId++, EnemyType.MORTAR_FRIGATE, -12f, 184f, 3.14f, hp = 85f, maxHp = 85f),
            EnemyShip(nextId++, EnemyType.FIRESHIP, 16f, 220f, 3.14f, hp = 38f, maxHp = 38f),
            EnemyShip(nextId++, EnemyType.ADMIRAL_BOSS, 0f, 286f, 3.14f, hp = 280f, maxHp = 280f)
        )

        val monsters = listOf(
            SeaMonster(nextId++, MonsterType.KRAKEN, 0f, 260f, 3.14f, hp = 165f, maxHp = 165f)
        )

        val pickups = listOf(
            Pickup(0f, 28f, PickupType.FLAME_AMMO),
            Pickup(-14f, 96f, PickupType.MINE_AMMO),
            Pickup(14f, 132f, PickupType.LIGHTNING_AMMO),
            Pickup(0f, 180f, PickupType.REPAIR),
            Pickup(-18f, 228f, PickupType.TREASURE),
            Pickup(18f, 286f, PickupType.REPAIR)
        )

        return LevelSpec(
            index = 2,
            name = "NOITE DA TEMPESTADE",
            biome = Biome.STORM,
            missionType = MissionType.SURVIVE_WAVES,
            missionTarget = 75,
            arenaHalfX = halfX,
            arenaMinZ = minZ,
            arenaMaxZ = maxZ,
            playerStartX = 0f,
            playerStartZ = 0f,
            endFortress = fortress,
            sectionGates = listOf(114f, 236f),
            bossName = "SENHOR DA TEMPESTADE",
            islands = islands,
            walls = walls,
            arches = arches,
            landmarks = landmarks,
            powderKegs = powderKegs,
            barricades = barricades,
            whirlpools = whirlpools,
            towers = towers,
            enemies = enemies,
            monsters = monsters,
            pickups = pickups
        )
    }

    /**
     * Level 3: Volcanic Caldera 1942 Corridor (Sunset) — Dock at Cidadela de Magma
     */
    private fun buildLevel3(): LevelSpec {
        var nextId = 200
        val halfX = 48f
        val minZ = -24f
        val maxZ = 360f
        val fortressZ = 346f
        val fortress = EndFortress(
            name = "CIDADELA DE MAGMA",
            x = 0f,
            z = fortressZ,
            dockX = 0f,
            dockZ = 331f,
            dockRadius = 11.5f,
            width = 36f
        )

        val islands = listOf(
            Island(-30f, 44f, 8.5f, 1.40f, 0),
            Island(30f, 84f, 9.0f, 1.45f, 1),
            Island(-28f, 164f, 9.0f, 1.45f, 2),
            Island(28f, 212f, 9.0f, 1.45f, 0),
            Island(-28f, 292f, 8.5f, 1.40f, 1),
            Island(28f, 292f, 8.5f, 1.40f, 2)
        )

        val walls = ArrayList<SeaWall>().apply {
            addAll(buildCorridorCoastlines(halfX, minZ, maxZ, fortressZ, 17f, WallStyle.VOLCANIC_WALL, 9.0f))
            add(SeaWall(-29f, 125f, 11.5f, 3.2f, yaw = 0f, height = 5.4f, style = WallStyle.STONE_FORT))
            add(SeaWall(29f, 125f, 11.5f, 3.2f, yaw = 0f, height = 5.4f, style = WallStyle.STONE_FORT))
            add(SeaWall(-29f, 250f, 11.5f, 3.2f, yaw = 0f, height = 5.4f, style = WallStyle.STONE_FORT))
            add(SeaWall(29f, 250f, 11.5f, 3.2f, yaw = 0f, height = 5.4f, style = WallStyle.STONE_FORT))
        }

        val arches = listOf(
            SeaArch(0f, 125f, yaw = 0f, spanHalf = 15.0f, style = ArchStyle.IRON_BRIDGE),
            SeaArch(0f, 250f, yaw = 0f, spanHalf = 15.0f, style = ArchStyle.IRON_BRIDGE)
        )

        val landmarks = listOf(
            Landmark(30f, 84f, y = 2.6f, yaw = 0f, scale = 1.2f, type = LandmarkType.VOLCANO_VENT),
            Landmark(-28f, 164f, y = 2.6f, yaw = 1.1f, scale = 1.25f, type = LandmarkType.VOLCANO_VENT),
            Landmark(28f, 212f, y = 2.6f, yaw = 2.2f, scale = 1.2f, type = LandmarkType.VOLCANO_VENT),
            Landmark(26f, 38f, y = 0f, yaw = 0.5f, scale = 1.1f, type = LandmarkType.SHIPWRECK, solidRadius = 3.0f),
            Landmark(-28f, 218f, y = 0f, yaw = -1.3f, scale = 1.1f, type = LandmarkType.SHIPWRECK, solidRadius = 3.0f),
            Landmark(-11f, 24f, type = LandmarkType.BUOY),
            Landmark(11f, 24f, type = LandmarkType.BUOY),
            Landmark(-11f, 316f, type = LandmarkType.BUOY),
            Landmark(11f, 316f, type = LandmarkType.BUOY)
        )

        val barricades = listOf(
            Barricade(nextId++, 0f, 92f, yaw = 0f, halfW = 8.0f, hp = 60f, maxHp = 60f),
            Barricade(nextId++, 0f, 206f, yaw = 0f, halfW = 8.0f, hp = 60f, maxHp = 60f)
        )

        val powderKegs = listOf(
            PowderKeg(nextId++, -4f, 86f),
            PowderKeg(nextId++, 4f, 86f),
            PowderKeg(nextId++, -14f, 144f),
            PowderKeg(nextId++, 14f, 144f),
            PowderKeg(nextId++, -4f, 200f),
            PowderKeg(nextId++, 4f, 200f),
            PowderKeg(nextId++, -16f, 274f),
            PowderKeg(nextId++, 16f, 274f)
        )

        val whirlpools = listOf(
            Whirlpool(0f, 166f, outerRadius = 14.0f, coreRadius = 3.0f, pullStrength = 9.0f)
        )

        val towers = listOf(
            CoastalTower(nextId++, -19f, 44f, 0.25f, hp = 90f, maxHp = 90f),
            CoastalTower(nextId++, 19f, 84f, 0.25f, hp = 90f, maxHp = 90f),
            CoastalTower(nextId++, -18f, 164f, 0.25f, hp = 95f, maxHp = 95f),
            CoastalTower(nextId++, -18f, 292f, 0.25f, hp = 100f, maxHp = 100f),
            CoastalTower(nextId++, 18f, 292f, 0.25f, hp = 100f, maxHp = 100f)
        )

        val enemies = listOf(
            EnemyShip(nextId++, EnemyType.FIRESHIP, -14f, 60f, 3.14f, hp = 38f, maxHp = 38f),
            EnemyShip(nextId++, EnemyType.FIRESHIP, 14f, 68f, 3.14f, hp = 38f, maxHp = 38f),
            EnemyShip(nextId++, EnemyType.MORTAR_FRIGATE, -14f, 148f, 3.14f, hp = 92f, maxHp = 92f),
            EnemyShip(nextId++, EnemyType.MORTAR_FRIGATE, 14f, 192f, 3.14f, hp = 92f, maxHp = 92f),
            EnemyShip(nextId++, EnemyType.ADMIRAL_BOSS, 0f, 282f, 3.14f, hp = 350f, maxHp = 350f)
        )

        val monsters = listOf(
            SeaMonster(nextId++, MonsterType.SEA_SERPENT, -12f, 224f, 3.14f, hp = 120f, maxHp = 120f),
            SeaMonster(nextId++, MonsterType.SEA_SERPENT, 12f, 304f, 3.14f, hp = 125f, maxHp = 125f)
        )

        val pickups = listOf(
            Pickup(0f, 30f, PickupType.FLAME_AMMO),
            Pickup(-14f, 108f, PickupType.MINE_AMMO),
            Pickup(14f, 108f, PickupType.LIGHTNING_AMMO),
            Pickup(-18f, 186f, PickupType.REPAIR),
            Pickup(18f, 236f, PickupType.REPAIR),
            Pickup(0f, 266f, PickupType.TREASURE)
        )

        return LevelSpec(
            index = 3,
            name = "FORTALEZAS DE FOGO",
            biome = Biome.VOLCANIC,
            missionType = MissionType.DESTROY_FORTS,
            missionTarget = 5,
            arenaHalfX = halfX,
            arenaMinZ = minZ,
            arenaMaxZ = maxZ,
            playerStartX = 0f,
            playerStartZ = 0f,
            endFortress = fortress,
            sectionGates = listOf(125f, 250f),
            bossName = "DRAGÃO DE FERRO",
            islands = islands,
            walls = walls,
            arches = arches,
            landmarks = landmarks,
            powderKegs = powderKegs,
            barricades = barricades,
            whirlpools = whirlpools,
            towers = towers,
            enemies = enemies,
            monsters = monsters,
            pickups = pickups
        )
    }

    /**
     * Level 4: Frozen Fjord 1942 Corridor — Defeat Admiral Flagship & Dock at Fortaleza Glacial
     */
    private fun buildLevel4(): LevelSpec {
        var nextId = 300
        val halfX = 50f
        val minZ = -24f
        val maxZ = 390f
        val fortressZ = 376f
        val fortress = EndFortress(
            name = "FORTALEZA GLACIAL",
            x = 0f,
            z = fortressZ,
            dockX = 0f,
            dockZ = 361f,
            dockRadius = 11.5f,
            width = 36f
        )

        val islands = listOf(
            Island(-30f, 44f, 9.0f, 1.35f, 2),
            Island(30f, 88f, 9.0f, 1.35f, 0),
            Island(-30f, 176f, 9.5f, 1.40f, 1),
            Island(30f, 224f, 9.5f, 1.40f, 2),
            Island(-30f, 314f, 9.0f, 1.40f, 0),
            Island(30f, 314f, 9.0f, 1.40f, 1)
        )

        val walls = ArrayList<SeaWall>().apply {
            addAll(buildCorridorCoastlines(halfX, minZ, maxZ, fortressZ, 17f, WallStyle.ICE_RIDGE, 9.5f))
            add(SeaWall(-30f, 134f, 12f, 3.6f, yaw = 0.08f, height = 7.4f, style = WallStyle.ICE_RIDGE))
            add(SeaWall(30f, 134f, 12f, 3.6f, yaw = -0.08f, height = 7.4f, style = WallStyle.ICE_RIDGE))
            add(SeaWall(-30f, 266f, 12f, 3.2f, yaw = 0f, height = 5.4f, style = WallStyle.STONE_FORT))
            add(SeaWall(30f, 266f, 12f, 3.2f, yaw = 0f, height = 5.4f, style = WallStyle.STONE_FORT))
            // Outpost wooden piers near starting fjord
            add(SeaWall(-18f, 12f, 2.4f, 9.5f, yaw = 0.05f, height = 2.0f, style = WallStyle.WOOD_PIER))
            add(SeaWall(18f, 12f, 2.4f, 9.5f, yaw = -0.05f, height = 2.0f, style = WallStyle.WOOD_PIER))
        }

        val arches = listOf(
            SeaArch(0f, 134f, yaw = 0f, spanHalf = 15.5f, style = ArchStyle.ICE_ARCH),
            SeaArch(0f, 266f, yaw = 0f, spanHalf = 15.5f, style = ArchStyle.ICE_ARCH)
        )

        val landmarks = listOf(
            Landmark(-30f, 44f, y = 2.4f, yaw = 0.4f, scale = 1.3f, type = LandmarkType.ICEBERG_SPIRE),
            Landmark(30f, 88f, y = 2.4f, yaw = -0.8f, scale = 1.3f, type = LandmarkType.ICEBERG_SPIRE),
            Landmark(-30f, 176f, y = 2.7f, yaw = 0f, scale = 1.1f, type = LandmarkType.LIGHTHOUSE),
            Landmark(30f, 224f, y = 2.4f, yaw = -0.7f, scale = 1.0f, type = LandmarkType.HARBOR_VILLAGE),
            Landmark(-30f, 314f, y = 2.4f, yaw = 1.0f, scale = 1.3f, type = LandmarkType.ICEBERG_SPIRE),
            Landmark(30f, 314f, y = 2.4f, yaw = -1.2f, scale = 1.3f, type = LandmarkType.ICEBERG_SPIRE),
            Landmark(26f, 52f, y = 0f, yaw = 0.9f, scale = 1.2f, type = LandmarkType.SHIPWRECK, solidRadius = 3.1f),
            Landmark(-28f, 232f, y = 0f, yaw = -0.6f, scale = 1.15f, type = LandmarkType.SHIPWRECK, solidRadius = 3.1f),
            Landmark(-12f, 24f, type = LandmarkType.BUOY),
            Landmark(12f, 24f, type = LandmarkType.BUOY),
            Landmark(-12f, 344f, type = LandmarkType.BUOY),
            Landmark(12f, 344f, type = LandmarkType.BUOY)
        )

        val barricades = listOf(
            Barricade(nextId++, -14f, 102f, yaw = 0.25f, halfW = 7.5f, hp = 60f, maxHp = 60f),
            Barricade(nextId++, 14f, 236f, yaw = -0.25f, halfW = 7.5f, hp = 60f, maxHp = 60f)
        )

        val powderKegs = listOf(
            PowderKeg(nextId++, -14f, 96f),
            PowderKeg(nextId++, -9f, 96f),
            PowderKeg(nextId++, 12f, 160f),
            PowderKeg(nextId++, 14f, 230f),
            PowderKeg(nextId++, 9f, 230f),
            PowderKeg(nextId++, -14f, 296f),
            PowderKeg(nextId++, 14f, 296f)
        )

        val whirlpools = listOf(
            Whirlpool(-16f, 178f, outerRadius = 14.0f, coreRadius = 3.0f, pullStrength = 9.0f),
            Whirlpool(16f, 292f, outerRadius = 14.0f, coreRadius = 3.0f, pullStrength = 9.0f)
        )

        val towers = listOf(
            CoastalTower(nextId++, -19f, 314f, 0.25f, hp = 100f, maxHp = 100f),
            CoastalTower(nextId++, 19f, 314f, 0.25f, hp = 100f, maxHp = 100f)
        )

        val enemies = listOf(
            EnemyShip(nextId++, EnemyType.FIRESHIP, -14f, 64f, 3.14f, hp = 40f, maxHp = 40f),
            EnemyShip(nextId++, EnemyType.FIRESHIP, 14f, 72f, 3.14f, hp = 40f, maxHp = 40f),
            EnemyShip(nextId++, EnemyType.MORTAR_FRIGATE, -14f, 162f, 3.14f, hp = 95f, maxHp = 95f),
            EnemyShip(nextId++, EnemyType.MORTAR_FRIGATE, 14f, 250f, 3.14f, hp = 95f, maxHp = 95f),
            EnemyShip(nextId++, EnemyType.ADMIRAL_BOSS, 0f, 326f, 3.14f, hp = 420f, maxHp = 420f)
        )

        val monsters = listOf(
            SeaMonster(nextId++, MonsterType.KRAKEN, 0f, 212f, 3.14f, hp = 180f, maxHp = 180f)
        )

        val pickups = listOf(
            Pickup(0f, 32f, PickupType.FLAME_AMMO),
            Pickup(-14f, 118f, PickupType.MINE_AMMO),
            Pickup(14f, 118f, PickupType.LIGHTNING_AMMO),
            Pickup(0f, 194f, PickupType.REPAIR),
            Pickup(0f, 278f, PickupType.REPAIR),
            Pickup(-18f, 340f, PickupType.TREASURE),
            Pickup(18f, 340f, PickupType.TREASURE)
        )

        return LevelSpec(
            index = 4,
            name = "FROTA DO ALMIRANTE",
            biome = Biome.ARCTIC,
            missionType = MissionType.BOSS_HUNT,
            missionTarget = 1,
            arenaHalfX = halfX,
            arenaMinZ = minZ,
            arenaMaxZ = maxZ,
            playerStartX = 0f,
            playerStartZ = 0f,
            endFortress = fortress,
            sectionGates = listOf(134f, 266f),
            bossName = "ALMIRANTE GLACIAL",
            islands = islands,
            walls = walls,
            arches = arches,
            landmarks = landmarks,
            powderKegs = powderKegs,
            barricades = barricades,
            whirlpools = whirlpools,
            towers = towers,
            enemies = enemies,
            monsters = monsters,
            pickups = pickups
        )
    }
}
