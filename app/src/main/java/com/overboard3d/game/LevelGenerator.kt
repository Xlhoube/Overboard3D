package com.overboard3d.game

import kotlin.math.PI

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
     * Builds an organic ring of sculpted cliffs / volcanic dikes / glacial ridges
     * framing the outer boundary so the map feels like a real cove, caldera, or fjord
     * rather than an invisible square in empty water.
     */
    private fun buildPerimeterCoastline(
        half: Float,
        style: WallStyle,
        cliffHeight: Float
    ): List<SeaWall> {
        val walls = ArrayList<SeaWall>()
        val edge = half - 2.0f
        val segCount = 5
        val span = (half * 2f) / segCount
        val segHalf = span * 0.56f

        for (i in 0 until segCount) {
            val offset = -half + span * (i + 0.5f)
            val wobble = if (i % 2 == 0) 0.08f else -0.08f
            val inset = if (i == 1 || i == 3) 4.2f else 1.0f
            // North & South coastlines
            walls.add(SeaWall(offset, edge - inset, segHalf, 5.5f, yaw = wobble, height = cliffHeight, style = style))
            walls.add(SeaWall(offset, -edge + inset, segHalf, 5.5f, yaw = -wobble, height = cliffHeight, style = style))
            // East & West coastlines
            walls.add(SeaWall(edge - inset, offset, 5.5f, segHalf, yaw = -wobble, height = cliffHeight, style = style))
            walls.add(SeaWall(-edge + inset, offset, 5.5f, segHalf, yaw = wobble, height = cliffHeight, style = style))
        }

        // Angled corner headlands to round off the square corners organically
        val corner = half - 14f
        val diag = (PI * 0.25).toFloat()
        walls.add(SeaWall(-corner, -corner, 16f, 6.5f, yaw = -diag, height = cliffHeight * 1.15f, style = style))
        walls.add(SeaWall(corner, -corner, 16f, 6.5f, yaw = diag, height = cliffHeight * 1.15f, style = style))
        walls.add(SeaWall(-corner, corner, 16f, 6.5f, yaw = diag, height = cliffHeight * 1.15f, style = style))
        walls.add(SeaWall(corner, corner, 16f, 6.5f, yaw = -diag, height = cliffHeight * 1.15f, style = style))
        return walls
    }

    /**
     * Level 1: Tropical Harbor & Smuggler Coves — Treasure Hunt (collect 5 treasure chests)
     */
    private fun buildLevel1(): LevelSpec {
        var nextId = 1
        val half = 110f

        val islands = emptyList<Island>()

        val walls = ArrayList<SeaWall>().apply {
            addAll(buildPerimeterCoastline(half, WallStyle.CLIFF_RIDGE, 7.2f))
            // Grand South Harbor breakwaters framing the player's starting bay (center lane X=0 stays wide open!)
            add(SeaWall(-30f, -56f, 14f, 2.8f, yaw = 0.14f, height = 4.2f, style = WallStyle.STONE_FORT))
            add(SeaWall(30f, -56f, 14f, 2.8f, yaw = -0.14f, height = 4.2f, style = WallStyle.STONE_FORT))
            // Wooden harbor piers & docks jutting into the starting cove
            add(SeaWall(-22f, -72f, 2.8f, 11f, yaw = 0.08f, height = 2.0f, style = WallStyle.WOOD_PIER))
            add(SeaWall(22f, -72f, 2.8f, 11f, yaw = -0.08f, height = 2.0f, style = WallStyle.WOOD_PIER))
            // Harbor dock beside eastern village
            add(SeaWall(58f, 10f, 8.5f, 2.4f, yaw = 0f, height = 2.0f, style = WallStyle.WOOD_PIER))
            // Stone seawall arms framing the northern bridge channel
            add(SeaWall(-29f, 36f, 12f, 3.0f, yaw = 0f, height = 4.6f, style = WallStyle.STONE_FORT))
            add(SeaWall(29f, 36f, 12f, 3.0f, yaw = 0f, height = 4.6f, style = WallStyle.STONE_FORT))
            // Smuggler cove cliff wall creating a secret west inlet
            add(SeaWall(-74f, 44f, 12f, 3.8f, yaw = 0.25f, height = 6.2f, style = WallStyle.CLIFF_RIDGE))
            // Labyrinth interior seawalls & fortress corridors
            add(SeaWall(-45f, -36f, 12f, 4.6f, yaw = 0f, height = 5.4f, style = WallStyle.CLIFF_RIDGE))
            add(SeaWall(48f, -34f, 11f, 3.8f, yaw = 0.1f, height = 5.6f, style = WallStyle.CLIFF_RIDGE))
            add(SeaWall(0f, 6f, 8.5f, 3.5f, yaw = 0f, height = 5.2f, style = WallStyle.STONE_FORT))
            add(SeaWall(46f, 42f, 11f, 3.8f, yaw = -0.1f, height = 5.6f, style = WallStyle.STONE_FORT))
            add(SeaWall(-54f, 20f, 3.6f, 14f, yaw = 0f, height = 5.8f, style = WallStyle.CLIFF_RIDGE))
            add(SeaWall(-16f, 70f, 12f, 3.6f, yaw = 0f, height = 5.6f, style = WallStyle.CLIFF_RIDGE))
            add(SeaWall(72f, 10f, 3.6f, 14f, yaw = 0f, height = 5.6f, style = WallStyle.CLIFF_RIDGE))
            add(SeaWall(0f, -14f, 16f, 3.2f, yaw = 0f, height = 5.0f, style = WallStyle.STONE_FORT))
        }

        // Navigable stone bridges & sea arches ships sail right underneath!
        val arches = listOf(
            SeaArch(0f, 36f, yaw = 0f, spanHalf = 14.5f, style = ArchStyle.STONE_BRIDGE),
            SeaArch(50f, -10f, yaw = (PI * 0.5).toFloat(), spanHalf = 13.5f, style = ArchStyle.STONE_BRIDGE)
        )

        val landmarks = listOf(
            // Tall striped lighthouse on the eastern harbor seawall
            Landmark(48f, -34f, y = 5.1f, yaw = 0f, scale = 1.05f, type = LandmarkType.LIGHTHOUSE),
            // Pirate harbor villages on labyrinth bastions
            Landmark(-50f, -36f, y = 4.9f, yaw = 0.6f, scale = 1.05f, type = LandmarkType.HARBOR_VILLAGE),
            Landmark(72f, 16f, y = 5.1f, yaw = -1.2f, scale = 0.95f, type = LandmarkType.HARBOR_VILLAGE),
            // Ancient mossy ruins overlooking the northern lagoon wall
            Landmark(-16f, 70f, y = 5.1f, yaw = 0.3f, scale = 1.0f, type = LandmarkType.RUIN_TEMPLE),
            // Half-sunken galleon shipwrecks in shallow water
            Landmark(68f, -30f, y = 0f, yaw = 0.7f, scale = 1.15f, type = LandmarkType.SHIPWRECK, solidRadius = 3.2f),
            Landmark(-68f, -26f, y = 0f, yaw = -0.9f, scale = 1.05f, type = LandmarkType.SHIPWRECK, solidRadius = 3.0f),
            // Channel navigation buoys guiding out of the harbor
            Landmark(-12f, -52f, type = LandmarkType.BUOY),
            Landmark(12f, -52f, type = LandmarkType.BUOY),
            Landmark(-12f, -22f, type = LandmarkType.BUOY),
            Landmark(12f, -22f, type = LandmarkType.BUOY)
        )

        val barricades = listOf(
            // Wooden sea-barricade guarding the Western Smuggler's Treasure Cove
            Barricade(nextId++, -52f, 52f, yaw = 0.55f, halfW = 7.5f, hp = 50f, maxHp = 50f),
            // Wooden barricade across the Southeast cove channel
            Barricade(nextId++, 56f, -48f, yaw = -0.45f, halfW = 7.0f, hp = 50f, maxHp = 50f)
        )

        val powderKegs = listOf(
            // Cluster right in front of the West Barricade (shoot to blast it open!)
            PowderKeg(nextId++, -48f, 47f),
            PowderKeg(nextId++, -53f, 46f),
            // Cluster near Southeast barricade
            PowderKeg(nextId++, 52f, -44f),
            PowderKeg(nextId++, 57f, -43f),
            // Tactical explosive barrels near Central Fort & Northern Bridge
            PowderKeg(nextId++, -14f, 8f),
            PowderKeg(nextId++, 14f, 8f),
            PowderKeg(nextId++, 6f, 28f),
            PowderKeg(nextId++, -6f, 28f)
        )

        val whirlpools = listOf(
            Whirlpool(-32f, 12f, outerRadius = 13.5f, coreRadius = 2.8f, pullStrength = 7.5f)
        )

        val towers = listOf(
            CoastalTower(nextId++, -40f, -36f, 4.9f),
            CoastalTower(nextId++, 46f, 42f, 5.1f),
            CoastalTower(nextId++, 0f, 6f, 4.7f)
        )

        val enemies = listOf(
            EnemyShip(nextId++, EnemyType.SLOOP, -24f, 22f, 3.1f, hp = 48f, maxHp = 48f),
            EnemyShip(nextId++, EnemyType.SLOOP, 28f, 20f, 2.5f, hp = 48f, maxHp = 48f),
            EnemyShip(nextId++, EnemyType.FIRESHIP, -55f, -4f, 1.5f, hp = 32f, maxHp = 32f),
            EnemyShip(nextId++, EnemyType.MORTAR_FRIGATE, 30f, -18f, -2.0f, hp = 78f, maxHp = 78f),
            EnemyShip(nextId++, EnemyType.GALLEON, 4f, 58f, 3.14f, hp = 115f, maxHp = 115f)
        )

        val monsters = listOf(
            SeaMonster(nextId++, MonsterType.SEA_SERPENT, 66f, -14f, -1.5f, hp = 100f, maxHp = 100f)
        )

        val pickups = listOf(
            // 5 Mission Treasure Chests tucked into harbors, behind barricades, and beyond the stone bridge
            Pickup(-66f, -58f, PickupType.TREASURE),
            Pickup(72f, -58f, PickupType.TREASURE),
            Pickup(-68f, 64f, PickupType.TREASURE),
            Pickup(68f, 62f, PickupType.TREASURE),
            Pickup(4f, 82f, PickupType.TREASURE),
            // Supplies along the main channels
            Pickup(0f, -34f, PickupType.FLAME_AMMO),
            Pickup(-22f, -12f, PickupType.MINE_AMMO),
            Pickup(22f, -12f, PickupType.LIGHTNING_AMMO),
            Pickup(-34f, 20f, PickupType.REPAIR),
            Pickup(36f, 22f, PickupType.REPAIR)
        )

        return LevelSpec(
            index = 1,
            name = "BAÍA DOS TESOUROS",
            biome = Biome.TROPICAL,
            missionType = MissionType.TREASURE_HUNT,
            missionTarget = 5,
            arenaHalfSize = half,
            playerStartX = 0f,
            playerStartZ = -68f,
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
     * Level 2: Storm Strait & Shipwreck Graveyard (Night) — Survive continuous waves for 75s
     */
    private fun buildLevel2(): LevelSpec {
        var nextId = 100
        val half = 115f

        val islands = emptyList<Island>()

        val walls = ArrayList<SeaWall>().apply {
            addAll(buildPerimeterCoastline(half, WallStyle.CLIFF_RIDGE, 8.8f))
            // Jagged storm gorge cliffs creating a dramatic labyrinth strait
            add(SeaWall(-26f, -14f, 11f, 3.6f, yaw = 0.12f, height = 6.5f, style = WallStyle.CLIFF_RIDGE))
            add(SeaWall(26f, -14f, 11f, 3.6f, yaw = -0.12f, height = 6.5f, style = WallStyle.CLIFF_RIDGE))
            add(SeaWall(-28f, 44f, 11f, 3.4f, yaw = -0.15f, height = 6.5f, style = WallStyle.CLIFF_RIDGE))
            add(SeaWall(28f, 44f, 11f, 3.4f, yaw = 0.15f, height = 6.5f, style = WallStyle.CLIFF_RIDGE))
            // Broken stone jetty piers
            add(SeaWall(-56f, -28f, 9.0f, 2.4f, yaw = 0f, height = 3.2f, style = WallStyle.STONE_FORT))
            add(SeaWall(56f, -28f, 9.0f, 2.4f, yaw = 0f, height = 3.2f, style = WallStyle.STONE_FORT))
            // Outer labyrinth storm walls
            add(SeaWall(-44f, -24f, 10f, 3.6f, yaw = 0f, height = 6.2f, style = WallStyle.CLIFF_RIDGE))
            add(SeaWall(44f, -24f, 10f, 3.6f, yaw = 0f, height = 6.2f, style = WallStyle.CLIFF_RIDGE))
            add(SeaWall(-50f, 38f, 11f, 3.8f, yaw = -0.1f, height = 6.4f, style = WallStyle.CLIFF_RIDGE))
            add(SeaWall(50f, 38f, 11f, 3.8f, yaw = 0.1f, height = 6.4f, style = WallStyle.CLIFF_RIDGE))
            add(SeaWall(0f, 72f, 16f, 3.8f, yaw = 0f, height = 6.6f, style = WallStyle.CLIFF_RIDGE))
            add(SeaWall(-78f, 6f, 3.8f, 18f, yaw = 0f, height = 6.4f, style = WallStyle.CLIFF_RIDGE))
            add(SeaWall(78f, 6f, 3.8f, 18f, yaw = 0f, height = 6.4f, style = WallStyle.CLIFF_RIDGE))
            add(SeaWall(0f, -74f, 16f, 3.8f, yaw = 0f, height = 6.0f, style = WallStyle.STONE_FORT))
        }

        val arches = listOf(
            // Two towering natural rock sea-arches over the stormy central strait
            SeaArch(0f, -14f, yaw = 0f, spanHalf = 14.0f, style = ArchStyle.ROCK_ARCH),
            SeaArch(0f, 44f, yaw = 0f, spanHalf = 14.5f, style = ArchStyle.ROCK_ARCH)
        )

        val landmarks = listOf(
            // Dual storm lighthouses sweeping golden beams through the night fog
            Landmark(-49f, -24f, y = 5.6f, yaw = 0f, scale = 1.1f, type = LandmarkType.LIGHTHOUSE),
            Landmark(50f, 38f, y = 5.8f, yaw = 1.8f, scale = 1.1f, type = LandmarkType.LIGHTHOUSE),
            // Haunted ruins atop northern labyrinth wall
            Landmark(0f, 72f, y = 6.0f, yaw = 0f, scale = 1.15f, type = LandmarkType.RUIN_TEMPLE),
            // Shipwreck graveyard jutting from stormy waves
            Landmark(-62f, -8f, y = 0f, yaw = 0.8f, scale = 1.2f, type = LandmarkType.SHIPWRECK, solidRadius = 3.2f),
            Landmark(62f, -10f, y = 0f, yaw = -1.1f, scale = 1.2f, type = LandmarkType.SHIPWRECK, solidRadius = 3.2f),
            Landmark(-22f, 68f, y = 0f, yaw = 2.2f, scale = 1.1f, type = LandmarkType.SHIPWRECK, solidRadius = 3.0f),
            // Storm channel buoys
            Landmark(-13f, -28f, type = LandmarkType.BUOY),
            Landmark(13f, -28f, type = LandmarkType.BUOY),
            Landmark(-13f, 26f, type = LandmarkType.BUOY),
            Landmark(13f, 26f, type = LandmarkType.BUOY)
        )

        val barricades = listOf(
            Barricade(nextId++, -48f, 6f, yaw = (PI * 0.5).toFloat(), halfW = 7.0f, hp = 55f, maxHp = 55f),
            Barricade(nextId++, 48f, 6f, yaw = (PI * 0.5).toFloat(), halfW = 7.0f, hp = 55f, maxHp = 55f)
        )

        val powderKegs = listOf(
            // Explosive traps near strait arches & whirlpools to obliterate Fireship waves
            PowderKeg(nextId++, -9f, -6f),
            PowderKeg(nextId++, 9f, -6f),
            PowderKeg(nextId++, -22f, 14f),
            PowderKeg(nextId++, 22f, 14f),
            PowderKeg(nextId++, -44f, 10f),
            PowderKeg(nextId++, 44f, 10f),
            PowderKeg(nextId++, -10f, 34f),
            PowderKeg(nextId++, 10f, 34f)
        )

        val whirlpools = listOf(
            Whirlpool(-32f, 12f, outerRadius = 15.5f, coreRadius = 3.2f, pullStrength = 9.5f),
            Whirlpool(32f, 12f, outerRadius = 15.5f, coreRadius = 3.2f, pullStrength = 9.5f)
        )

        val towers = listOf(
            CoastalTower(nextId++, -39f, -24f, 5.6f),
            CoastalTower(nextId++, 44f, -24f, 5.6f)
        )

        val enemies = listOf(
            EnemyShip(nextId++, EnemyType.FIRESHIP, -36f, 26f, 1.4f, hp = 35f, maxHp = 35f),
            EnemyShip(nextId++, EnemyType.FIRESHIP, 36f, 26f, -1.4f, hp = 35f, maxHp = 35f),
            EnemyShip(nextId++, EnemyType.MORTAR_FRIGATE, -20f, 56f, 2.8f, hp = 85f, maxHp = 85f),
            EnemyShip(nextId++, EnemyType.GALLEON, 20f, 56f, -2.8f, hp = 125f, maxHp = 125f)
        )

        val monsters = listOf(
            SeaMonster(nextId++, MonsterType.KRAKEN, 0f, 18f, 3.14f, hp = 165f, maxHp = 165f)
        )

        val pickups = listOf(
            Pickup(0f, -28f, PickupType.FLAME_AMMO),
            Pickup(-18f, -34f, PickupType.MINE_AMMO),
            Pickup(18f, -34f, PickupType.LIGHTNING_AMMO),
            Pickup(0f, 2f, PickupType.REPAIR),
            Pickup(-64f, 8f, PickupType.REPAIR),
            Pickup(64f, 8f, PickupType.TREASURE)
        )

        return LevelSpec(
            index = 2,
            name = "NOITE DA TEMPESTADE",
            biome = Biome.STORM,
            missionType = MissionType.SURVIVE_WAVES,
            missionTarget = 75,
            arenaHalfSize = half,
            playerStartX = 0f,
            playerStartZ = -42f,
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
     * Level 3: Volcanic Caldera & Iron Bastions (Sunset) — Destroy all 5 Coastal Fortresses
     */
    private fun buildLevel3(): LevelSpec {
        var nextId = 200
        val half = 125f

        val islands = emptyList<Island>()

        val walls = ArrayList<SeaWall>().apply {
            addAll(buildPerimeterCoastline(half, WallStyle.VOLCANIC_WALL, 9.2f))
            // Central Citadel outer seawall bastions forming a dramatic fortified moat
            add(SeaWall(-26f, -26f, 10f, 3.2f, yaw = 0.65f, height = 5.4f, style = WallStyle.STONE_FORT))
            add(SeaWall(26f, -26f, 10f, 3.2f, yaw = -0.65f, height = 5.4f, style = WallStyle.STONE_FORT))
            add(SeaWall(-26f, 26f, 10f, 3.2f, yaw = -0.65f, height = 5.4f, style = WallStyle.STONE_FORT))
            add(SeaWall(26f, 26f, 10f, 3.2f, yaw = 0.65f, height = 5.4f, style = WallStyle.STONE_FORT))
            // Fortified volcanic jetties flanking the outer corner fortresses
            add(SeaWall(-42f, -44f, 7.5f, 2.6f, yaw = 0f, height = 4.5f, style = WallStyle.STONE_FORT))
            add(SeaWall(42f, -44f, 7.5f, 2.6f, yaw = 0f, height = 4.5f, style = WallStyle.STONE_FORT))
            add(SeaWall(-46f, 44f, 7.5f, 2.6f, yaw = 0f, height = 4.5f, style = WallStyle.STONE_FORT))
            add(SeaWall(46f, 44f, 7.5f, 2.6f, yaw = 0f, height = 4.5f, style = WallStyle.STONE_FORT))
            // Volcanic canyon bastions & fortress walls
            add(SeaWall(-56f, -44f, 8.5f, 4.2f, yaw = 0f, height = 6.2f, style = WallStyle.VOLCANIC_WALL))
            add(SeaWall(56f, -44f, 8.5f, 4.2f, yaw = 0f, height = 6.2f, style = WallStyle.VOLCANIC_WALL))
            add(SeaWall(-60f, 44f, 8.5f, 4.2f, yaw = 0f, height = 6.2f, style = WallStyle.VOLCANIC_WALL))
            add(SeaWall(60f, 44f, 8.5f, 4.2f, yaw = 0f, height = 6.2f, style = WallStyle.VOLCANIC_WALL))
            add(SeaWall(0f, 0f, 10f, 5.0f, yaw = 0f, height = 6.8f, style = WallStyle.STONE_FORT))
            add(SeaWall(-84f, 2f, 4.5f, 18f, yaw = 0f, height = 6.6f, style = WallStyle.VOLCANIC_WALL))
            add(SeaWall(84f, 2f, 4.5f, 18f, yaw = 0f, height = 6.6f, style = WallStyle.VOLCANIC_WALL))
            add(SeaWall(0f, 82f, 16f, 4.2f, yaw = 0f, height = 6.4f, style = WallStyle.VOLCANIC_WALL))
        }

        val arches = listOf(
            // Iron fortress bridges spanning the north & south approaches to the central citadel
            SeaArch(0f, -34f, yaw = 0f, spanHalf = 15.0f, style = ArchStyle.IRON_BRIDGE),
            SeaArch(0f, 34f, yaw = 0f, spanHalf = 15.0f, style = ArchStyle.IRON_BRIDGE)
        )

        val landmarks = listOf(
            // 3 Towering smoking volcano vents glowing with molten magma atop volcanic bastions
            Landmark(-84f, 2f, y = 6.0f, yaw = 0f, scale = 1.25f, type = LandmarkType.VOLCANO_VENT),
            Landmark(84f, 2f, y = 6.0f, yaw = 1.2f, scale = 1.25f, type = LandmarkType.VOLCANO_VENT),
            Landmark(0f, 82f, y = 5.8f, yaw = 2.4f, scale = 1.30f, type = LandmarkType.VOLCANO_VENT),
            // Scorched shipwrecks & channel buoys
            Landmark(-34f, -68f, y = 0f, yaw = 0.5f, scale = 1.1f, type = LandmarkType.SHIPWRECK, solidRadius = 3.0f),
            Landmark(36f, 66f, y = 0f, yaw = -1.3f, scale = 1.15f, type = LandmarkType.SHIPWRECK, solidRadius = 3.0f),
            Landmark(-14f, -54f, type = LandmarkType.BUOY),
            Landmark(14f, -54f, type = LandmarkType.BUOY)
        )

        val barricades = listOf(
            // Destructible fortress channel booms guarding shortcuts into the inner ring
            Barricade(nextId++, -34f, 0f, yaw = (PI * 0.5).toFloat(), halfW = 7.5f, hp = 60f, maxHp = 60f),
            Barricade(nextId++, 34f, 0f, yaw = (PI * 0.5).toFloat(), halfW = 7.5f, hp = 60f, maxHp = 60f),
            Barricade(nextId++, 0f, -46f, yaw = 0f, halfW = 8.0f, hp = 55f, maxHp = 55f)
        )

        val powderKegs = listOf(
            // Chain-detonating gunpowder depots near fort walls & barricades
            PowderKeg(nextId++, -4f, -51f),
            PowderKeg(nextId++, 4f, -51f),
            PowderKeg(nextId++, -48f, -34f),
            PowderKeg(nextId++, 48f, -34f),
            PowderKeg(nextId++, -40f, 0f),
            PowderKeg(nextId++, 40f, 0f),
            PowderKeg(nextId++, -50f, 34f),
            PowderKeg(nextId++, 50f, 34f),
            PowderKeg(nextId++, -16f, -12f),
            PowderKeg(nextId++, 16f, 12f)
        )

        val whirlpools = listOf(
            Whirlpool(0f, 54f, outerRadius = 15.0f, coreRadius = 3.2f, pullStrength = 9.0f)
        )

        val towers = listOf(
            CoastalTower(nextId++, -56f, -44f, 5.7f, hp = 90f, maxHp = 90f),
            CoastalTower(nextId++, 56f, -44f, 5.7f, hp = 90f, maxHp = 90f),
            CoastalTower(nextId++, -60f, 44f, 5.7f, hp = 95f, maxHp = 95f),
            CoastalTower(nextId++, 60f, 44f, 5.7f, hp = 95f, maxHp = 95f),
            CoastalTower(nextId++, 0f, 0f, 6.3f, hp = 120f, maxHp = 120f)
        )

        val enemies = listOf(
            EnemyShip(nextId++, EnemyType.FIRESHIP, -28f, -14f, 0.8f, hp = 38f, maxHp = 38f),
            EnemyShip(nextId++, EnemyType.FIRESHIP, 28f, -14f, -0.8f, hp = 38f, maxHp = 38f),
            EnemyShip(nextId++, EnemyType.MORTAR_FRIGATE, -38f, 28f, 2.2f, hp = 92f, maxHp = 92f),
            EnemyShip(nextId++, EnemyType.MORTAR_FRIGATE, 38f, 28f, -2.2f, hp = 92f, maxHp = 92f),
            EnemyShip(nextId++, EnemyType.GALLEON, 22f, 56f, 3.14f, hp = 135f, maxHp = 135f)
        )

        val monsters = listOf(
            SeaMonster(nextId++, MonsterType.SEA_SERPENT, -72f, -18f, 1.2f, hp = 120f, maxHp = 120f),
            SeaMonster(nextId++, MonsterType.SEA_SERPENT, 72f, -18f, -1.2f, hp = 120f, maxHp = 120f)
        )

        val pickups = listOf(
            Pickup(0f, -64f, PickupType.FLAME_AMMO),
            Pickup(-20f, -64f, PickupType.MINE_AMMO),
            Pickup(20f, -64f, PickupType.LIGHTNING_AMMO),
            Pickup(-46f, 0f, PickupType.REPAIR),
            Pickup(46f, 0f, PickupType.REPAIR),
            Pickup(0f, 42f, PickupType.TREASURE)
        )

        return LevelSpec(
            index = 3,
            name = "FORTALEZAS DE FOGO",
            biome = Biome.VOLCANIC,
            missionType = MissionType.DESTROY_FORTS,
            missionTarget = 5,
            arenaHalfSize = half,
            playerStartX = 0f,
            playerStartZ = -84f,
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
     * Level 4: Frozen Fjord & Imperial Glacial Citadel — Boss Hunt (Defeat the Admiral Flagship)
     */
    private fun buildLevel4(): LevelSpec {
        var nextId = 300
        val half = 135f

        val islands = emptyList<Island>()

        val walls = ArrayList<SeaWall>().apply {
            addAll(buildPerimeterCoastline(half, WallStyle.ICE_RIDGE, 9.5f))
            // Glacial fjord walls funneling into the central ice canyon
            add(SeaWall(-34f, -48f, 13f, 3.8f, yaw = 0.16f, height = 7.4f, style = WallStyle.ICE_RIDGE))
            add(SeaWall(34f, -48f, 13f, 3.8f, yaw = -0.16f, height = 7.4f, style = WallStyle.ICE_RIDGE))
            // Wooden Arctic naval outpost docks
            add(SeaWall(-46f, -64f, 3.0f, 10f, yaw = 0.1f, height = 2.0f, style = WallStyle.WOOD_PIER))
            add(SeaWall(46f, -64f, 3.0f, 10f, yaw = -0.1f, height = 2.0f, style = WallStyle.WOOD_PIER))
            // Imperial Citadel fortified stone breakwater protecting the Admiral's northern basin
            add(SeaWall(-32f, 36f, 14f, 3.2f, yaw = -0.12f, height = 5.4f, style = WallStyle.STONE_FORT))
            add(SeaWall(32f, 36f, 14f, 3.2f, yaw = 0.12f, height = 5.4f, style = WallStyle.STONE_FORT))
            // Ice-channel labyrinth corridors
            add(SeaWall(-64f, -48f, 10f, 4.2f, yaw = 0f, height = 6.8f, style = WallStyle.ICE_RIDGE))
            add(SeaWall(64f, -48f, 10f, 4.2f, yaw = 0f, height = 6.8f, style = WallStyle.ICE_RIDGE))
            add(SeaWall(-68f, 48f, 10f, 4.2f, yaw = 0f, height = 6.8f, style = WallStyle.ICE_RIDGE))
            add(SeaWall(68f, 48f, 10f, 4.2f, yaw = 0f, height = 6.8f, style = WallStyle.ICE_RIDGE))
            add(SeaWall(-26f, 8f, 4.2f, 16f, yaw = 0f, height = 6.8f, style = WallStyle.ICE_RIDGE))
            add(SeaWall(26f, 8f, 4.2f, 16f, yaw = 0f, height = 6.8f, style = WallStyle.ICE_RIDGE))
            add(SeaWall(-86f, 0f, 4.5f, 18f, yaw = 0f, height = 7.2f, style = WallStyle.ICE_RIDGE))
            add(SeaWall(86f, 0f, 4.5f, 18f, yaw = 0f, height = 7.2f, style = WallStyle.ICE_RIDGE))
            add(SeaWall(-42f, 92f, 14f, 4.2f, yaw = 0f, height = 7.0f, style = WallStyle.ICE_RIDGE))
            add(SeaWall(42f, 92f, 14f, 4.2f, yaw = 0f, height = 7.0f, style = WallStyle.ICE_RIDGE))
        }

        val arches = listOf(
            // Shimmering crystalline Ice Arches spanning the Fjord & Citadel entrance
            SeaArch(0f, -48f, yaw = 0f, spanHalf = 15.5f, style = ArchStyle.ICE_ARCH),
            SeaArch(0f, 36f, yaw = 0f, spanHalf = 15.5f, style = ArchStyle.ICE_ARCH)
        )

        val landmarks = listOf(
            // Towering crystalline iceberg spires atop glacial labyrinth ridges
            Landmark(-86f, 0f, y = 6.5f, yaw = 0.4f, scale = 1.35f, type = LandmarkType.ICEBERG_SPIRE),
            Landmark(86f, 0f, y = 6.5f, yaw = -0.8f, scale = 1.35f, type = LandmarkType.ICEBERG_SPIRE),
            Landmark(-42f, 92f, y = 6.4f, yaw = 1.1f, scale = 1.30f, type = LandmarkType.ICEBERG_SPIRE),
            Landmark(42f, 92f, y = 6.4f, yaw = -1.4f, scale = 1.30f, type = LandmarkType.ICEBERG_SPIRE),
            // Arctic lighthouse & frozen outpost village
            Landmark(-68f, 48f, y = 6.2f, yaw = 0f, scale = 1.10f, type = LandmarkType.LIGHTHOUSE),
            Landmark(68f, 48f, y = 6.2f, yaw = -0.7f, scale = 1.05f, type = LandmarkType.HARBOR_VILLAGE),
            // Frozen wrecked ships in the ice fjord
            Landmark(52f, -24f, y = 0f, yaw = 0.9f, scale = 1.2f, type = LandmarkType.SHIPWRECK, solidRadius = 3.2f),
            Landmark(-54f, -20f, y = 0f, yaw = -0.6f, scale = 1.15f, type = LandmarkType.SHIPWRECK, solidRadius = 3.1f),
            // Channel beacons
            Landmark(-15f, -66f, type = LandmarkType.BUOY),
            Landmark(15f, -66f, type = LandmarkType.BUOY),
            Landmark(-15f, 20f, type = LandmarkType.BUOY),
            Landmark(15f, 20f, type = LandmarkType.BUOY)
        )

        val barricades = listOf(
            // Flanking naval booms along the outer ice passages
            Barricade(nextId++, -56f, 28f, yaw = 0.35f, halfW = 7.5f, hp = 60f, maxHp = 60f),
            Barricade(nextId++, 56f, 28f, yaw = -0.35f, halfW = 7.5f, hp = 60f, maxHp = 60f)
        )

        val powderKegs = listOf(
            PowderKeg(nextId++, -52f, 22f),
            PowderKeg(nextId++, 52f, 22f),
            PowderKeg(nextId++, -14f, 46f),
            PowderKeg(nextId++, 14f, 46f),
            PowderKeg(nextId++, -26f, 62f),
            PowderKeg(nextId++, 26f, 62f),
            PowderKeg(nextId++, -14f, -26f),
            PowderKeg(nextId++, 14f, -26f)
        )

        val whirlpools = listOf(
            Whirlpool(-54f, 6f, outerRadius = 15.0f, coreRadius = 3.2f, pullStrength = 9.0f),
            Whirlpool(54f, 6f, outerRadius = 15.0f, coreRadius = 3.2f, pullStrength = 9.0f)
        )

        val towers = listOf(
            CoastalTower(nextId++, -64f, -48f, 6.2f, hp = 95f, maxHp = 95f),
            CoastalTower(nextId++, 64f, -48f, 6.2f, hp = 95f, maxHp = 95f)
        )

        val enemies = listOf(
            // Boss Admiral Flagship patrolling the frozen citadel basin!
            EnemyShip(nextId++, EnemyType.ADMIRAL_BOSS, 0f, 68f, 3.14f, hp = 420f, maxHp = 420f),
            // Escort fleet
            EnemyShip(nextId++, EnemyType.MORTAR_FRIGATE, -28f, 56f, 3.14f, hp = 95f, maxHp = 95f),
            EnemyShip(nextId++, EnemyType.MORTAR_FRIGATE, 28f, 56f, 3.14f, hp = 95f, maxHp = 95f),
            EnemyShip(nextId++, EnemyType.FIRESHIP, -44f, -12f, 2.0f, hp = 40f, maxHp = 40f),
            EnemyShip(nextId++, EnemyType.FIRESHIP, 44f, -12f, -2.0f, hp = 40f, maxHp = 40f)
        )

        val monsters = listOf(
            SeaMonster(nextId++, MonsterType.KRAKEN, 0f, -12f, 3.14f, hp = 180f, maxHp = 180f)
        )

        val pickups = listOf(
            Pickup(0f, -66f, PickupType.FLAME_AMMO),
            Pickup(-18f, -66f, PickupType.MINE_AMMO),
            Pickup(18f, -66f, PickupType.LIGHTNING_AMMO),
            Pickup(-46f, -30f, PickupType.REPAIR),
            Pickup(46f, -30f, PickupType.REPAIR),
            Pickup(0f, 24f, PickupType.REPAIR),
            Pickup(-74f, 24f, PickupType.TREASURE),
            Pickup(74f, 24f, PickupType.TREASURE)
        )

        return LevelSpec(
            index = 4,
            name = "FROTA DO ALMIRANTE",
            biome = Biome.ARCTIC,
            missionType = MissionType.BOSS_HUNT,
            missionTarget = 1,
            arenaHalfSize = half,
            playerStartX = 0f,
            playerStartZ = -90f,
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
