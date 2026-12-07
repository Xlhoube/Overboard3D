package com.overboard3d.game

import com.overboard3d.engine.Vec3

enum class GamePhase {
    TITLE,
    PLAYING,
    FORTRESS_BATTLE,
    PORT_UPGRADE,
    LEVEL_CLEAR,
    LEVEL_UP,
    VICTORY,
    GAME_OVER
}

enum class WeaponType(val labelPt: String, val shortLabel: String) {
    FLAMETHROWER("LANÇA-CHAMAS", "CHAMAS"),
    SEA_MINES("MINAS AQUÁTICAS", "MINAS"),
    LIGHTNING("RELÂMPAGO", "RAIO");

    fun next(): WeaponType {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

enum class EnemyType {
    SLOOP,
    GALLEON,
    FIRESHIP,
    MORTAR_FRIGATE,
    ADMIRAL_BOSS
}

enum class MonsterType {
    KRAKEN,
    SEA_SERPENT
}

enum class PickupType {
    REPAIR,
    FLAME_AMMO,
    MINE_AMMO,
    LIGHTNING_AMMO,
    TREASURE
}

enum class WallStyle {
    STONE_FORT,
    WOOD_PIER,
    CLIFF_RIDGE,
    VOLCANIC_WALL,
    ICE_RIDGE
}

enum class ArchStyle {
    STONE_BRIDGE,
    ROCK_ARCH,
    IRON_BRIDGE,
    ICE_ARCH
}

enum class LandmarkType {
    LIGHTHOUSE,
    HARBOR_VILLAGE,
    SHIPWRECK,
    VOLCANO_VENT,
    ICEBERG_SPIRE,
    RUIN_TEMPLE,
    BUOY
}

data class Island(
    val x: Float,
    val z: Float,
    val radius: Float,
    val heightScale: Float,
    val meshVariant: Int
)

/**
 * Oriented solid structure in the sea: coastal cliffs, stone fortress seawalls,
 * wooden harbor docks, volcanic ridges, or glacial walls.
 */
data class SeaWall(
    val x: Float,
    val z: Float,
    val halfW: Float,
    val halfL: Float,
    val yaw: Float = 0f,
    val height: Float = 4.8f,
    val style: WallStyle = WallStyle.STONE_FORT
)

/**
 * Bridge or natural sea arch spanning a navigable channel.
 * Ships collide only with the two side pillars at ±spanHalf and sail right underneath the span.
 */
data class SeaArch(
    val x: Float,
    val z: Float,
    val yaw: Float = 0f,
    val spanHalf: Float = 10.5f,
    val pillarRadius: Float = 2.6f,
    val clearanceY: Float = 7.2f,
    val style: ArchStyle = ArchStyle.STONE_BRIDGE
)

/**
 * Architectural & environmental landmark set-piece (lighthouses, pirate villages,
 * shipwrecks, smoking volcanoes, glacial spires, ruins, navigation buoys).
 */
data class Landmark(
    val x: Float,
    val z: Float,
    val y: Float = 0f,
    val yaw: Float = 0f,
    val scale: Float = 1f,
    val type: LandmarkType,
    val solidRadius: Float = 0f
)

/**
 * Interactive floating explosive barrel. Shooting it triggers a huge blast and chain-detonates
 * neighboring kegs, damaging enemies, towers, monsters, and destructible barricades.
 */
data class PowderKeg(
    val id: Int,
    val x: Float,
    val z: Float,
    var hp: Float = 12f,
    var bobPhase: Float = 0f,
    val blastRadius: Float = 12.0f,
    val damage: Float = 78f,
    val radius: Float = 1.15f
)

/**
 * Destructible timber boom/barricade blocking a harbor shortcut or treasure cove.
 */
data class Barricade(
    val id: Int,
    val x: Float,
    val z: Float,
    val yaw: Float = 0f,
    val halfW: Float = 6.5f,
    val halfL: Float = 1.25f,
    var hp: Float = 55f,
    val maxHp: Float = 55f,
    var hitFlash: Float = 0f
)

/**
 * Swirling sea vortex that pulls nearby ships inward in a spiral and damages hulls near the core.
 */
data class Whirlpool(
    val x: Float,
    val z: Float,
    val outerRadius: Float = 15.5f,
    val coreRadius: Float = 3.4f,
    val pullStrength: Float = 9.5f,
    var phase: Float = 0f
)

/**
 * Brief sinking animation for defeated enemy vessels before disappearing beneath the waves.
 */
data class SinkingWreck(
    val type: EnemyType,
    val x: Float,
    val z: Float,
    val yaw: Float,
    var timer: Float = 0f,
    val duration: Float = 1.65f,
    val rollDir: Float = 1f
)

enum class PlayerShipClass(
    val labelPt: String,
    val statsPt: String,
    val baseHp: Float,
    val speedFactor: Float,
    val cannonFactor: Float,
    val reloadFactor: Float,
    val turnFactor: Float,
    val meshScale: Float,
    val bonusAmmo: Boolean = false
) {
    CARAVELA(
        labelPt = "CARAVELA JOJO",
        statsPt = "EQUILIBRADA • VEL ★★★ • DANO ★★★ • CASCO ★★★",
        baseHp = 100f,
        speedFactor = 1.00f,
        cannonFactor = 1.00f,
        reloadFactor = 1.00f,
        turnFactor = 1.00f,
        meshScale = 1.00f
    ),
    CORSAIR(
        labelPt = "CORSÁRIO VELOZ",
        statsPt = "ÁGIL • VEL ★★★★★ • RECARGA ★★★★ • CASCO ★★",
        baseHp = 85f,
        speedFactor = 1.24f,
        cannonFactor = 0.92f,
        reloadFactor = 0.82f,
        turnFactor = 1.22f,
        meshScale = 0.88f
    ),
    GALEAO(
        labelPt = "GALEÃO REAL",
        statsPt = "PESADO • CASCO ★★★★★ • DANO ★★★★★ • VEL ★★",
        baseHp = 145f,
        speedFactor = 0.86f,
        cannonFactor = 1.32f,
        reloadFactor = 1.12f,
        turnFactor = 0.88f,
        meshScale = 1.22f
    ),
    FANTASMA(
        labelPt = "NAVIO FANTASMA",
        statsPt = "ESPECTRAL • DANO ★★★★ • VEL ★★★★ • ARMAS+",
        baseHp = 110f,
        speedFactor = 1.10f,
        cannonFactor = 1.15f,
        reloadFactor = 0.92f,
        turnFactor = 1.08f,
        meshScale = 1.06f,
        bonusAmmo = true
    )
}

data class PlayerShip(
    var shipClass: PlayerShipClass = PlayerShipClass.CARAVELA,
    var x: Float = 0f,
    var z: Float = 0f,
    var yaw: Float = 0f,
    var speed: Float = 0f,
    var roll: Float = 0f,
    var hp: Float = 100f,
    var maxHp: Float = 100f,
    var portCooldown: Float = 0f,
    var starboardCooldown: Float = 0f,
    var specialCooldown: Float = 0f,
    var hitFlash: Float = 0f,
    var selectedWeapon: WeaponType = WeaponType.FLAMETHROWER,
    var flameAmmo: Int = 80,
    var mineAmmo: Int = 10,
    var lightningAmmo: Int = 5,
    var gold: Int = 0,
    var xp: Int = 0,
    var level: Int = 1,
    val skillRanks: IntArray = IntArray(Skill.entries.size),
    val radius: Float = 1.65f
) {
    fun rank(skill: Skill): Int = skillRanks[skill.ordinal]

    val cannonDamageMult: Float get() = (1f + 0.15f * rank(Skill.CANNONS)) * shipClass.cannonFactor
    val flameDamageMult: Float get() = (1f + 0.15f * rank(Skill.FIRE)) * shipClass.cannonFactor
    val reloadMult: Float get() = Math.pow(0.88, rank(Skill.RELOAD).toDouble()).toFloat() * shipClass.reloadFactor
    val speedMult: Float get() = (1f + 0.08f * rank(Skill.SAILS)) * shipClass.speedFactor
    val mineDamageMult: Float get() = 1f + 0.20f * rank(Skill.MINES)
    val mineRadiusMult: Float get() = 1f + 0.10f * rank(Skill.MINES)
    val lightningDamageMult: Float get() = 1f + 0.20f * rank(Skill.STORM)
    val lightningChains: Int get() = Progression.LIGHTNING_BASE_CHAINS + rank(Skill.STORM)
    val rewardMult: Float get() = 1f + 0.20f * rank(Skill.SCAVENGER)

    fun currentWeaponAmmo(): Int = when (selectedWeapon) {
        WeaponType.FLAMETHROWER -> flameAmmo
        WeaponType.SEA_MINES -> mineAmmo
        WeaponType.LIGHTNING -> lightningAmmo
    }
}

data class EnemyShip(
    val id: Int,
    val type: EnemyType,
    var x: Float,
    var z: Float,
    var yaw: Float,
    var speed: Float = 0f,
    var hp: Float,
    val maxHp: Float,
    var fireCooldown: Float = 1.5f,
    var hitFlash: Float = 0f,
    var aiTimer: Float = 0f,
    var strafeDir: Float = 1f,
    val radius: Float = when (type) {
        EnemyType.ADMIRAL_BOSS -> 3.0f
        EnemyType.GALLEON -> 2.1f
        EnemyType.MORTAR_FRIGATE -> 1.85f
        EnemyType.FIRESHIP -> 1.3f
        EnemyType.SLOOP -> 1.45f
    }
)

data class CoastalTower(
    val id: Int,
    val x: Float,
    val z: Float,
    val baseY: Float,
    var turretYaw: Float = 0f,
    var hp: Float = 75f,
    val maxHp: Float = 75f,
    var fireCooldown: Float = 2.0f,
    var hitFlash: Float = 0f,
    val radius: Float = 3.2f
)

data class SeaMonster(
    val id: Int,
    val type: MonsterType,
    var x: Float,
    var z: Float,
    var yaw: Float,
    var hp: Float,
    val maxHp: Float,
    var attackCooldown: Float = 2.0f,
    var animPhase: Float = 0f,
    var hitFlash: Float = 0f,
    val radius: Float = if (type == MonsterType.KRAKEN) 2.8f else 1.7f,
    val trailX: FloatArray = FloatArray(6) { x },
    val trailZ: FloatArray = FloatArray(6) { z }
)

data class Projectile(
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float,
    var vy: Float,
    var vz: Float,
    val damage: Float,
    val fromPlayer: Boolean,
    val isFlame: Boolean = false,
    val isVenom: Boolean = false,
    var life: Float = 2.4f,
    val radius: Float = if (isFlame) 0.95f else 0.45f
)

data class SeaMine(
    val x: Float,
    val z: Float,
    var armTimer: Float = 0.7f,
    var life: Float = 35f,
    var blinkPhase: Float = 0f,
    val triggerRadius: Float = 3.2f,
    val blastRadius: Float = 7.5f,
    val damage: Float = 65f
)

data class LightningArc(
    val x1: Float,
    val z1: Float,
    val x2: Float,
    val z2: Float,
    var life: Float = 0.28f
)

data class Pickup(
    val x: Float,
    val z: Float,
    val type: PickupType,
    var bobPhase: Float = 0f,
    var life: Float = 45f
)

data class Particle(
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float,
    var vy: Float,
    var vz: Float,
    var size: Float,
    val color: Vec3,
    var life: Float,
    val maxLife: Float,
    val gravity: Float = 9.5f
)

class InputState {
    @Volatile var joyX: Float = 0f
    @Volatile var joyY: Float = 0f
    @Volatile var firePort: Boolean = false
    @Volatile var fireStarboard: Boolean = false
    @Volatile var fireSpecial: Boolean = false
    @Volatile var cycleWeaponRequested: Boolean = false
}

data class MinimapBlip(
    val x: Float,
    val z: Float,
    val kind: Int, // 0=island, 1=enemy, 2=tower, 3=monster, 4=supply, 5=treasure, 6=keg, 7=whirlpool
    val radius: Float = 0f
)

data class MinimapBox(
    val x: Float,
    val z: Float,
    val halfW: Float,
    val halfL: Float,
    val yaw: Float,
    val kind: Int // 0=stone/cliff wall, 1=pier, 2=ice/volcanic wall, 3=arch bridge, 4=barricade
)

data class EndFortress(
    val name: String,
    val x: Float,
    val z: Float,
    val dockX: Float,
    val dockZ: Float,
    val dockRadius: Float = 11.0f,
    val width: Float = 36f
)

data class HudSnapshot(
    val phase: GamePhase = GamePhase.TITLE,
    val levelIndex: Int = 1,
    val totalLevels: Int = 4,
    val levelName: String = "BAÍA DOS TESOUROS",
    val biome: Biome = Biome.TROPICAL,
    val biomeName: String = Biome.TROPICAL.labelPt,
    val objectiveText: String = "",
    val bossName: String = "",
    val bossHp: Float = 0f,
    val bossMaxHp: Float = 0f,
    val hp: Float = 100f,
    val maxHp: Float = 100f,
    val score: Int = 0,
    val enemiesRemaining: Int = 0,
    val selectedWeapon: WeaponType = WeaponType.FLAMETHROWER,
    val flameAmmo: Int = 80,
    val mineAmmo: Int = 10,
    val lightningAmmo: Int = 5,
    val gold: Int = 0,
    val xp: Int = 0,
    val xpNext: Int = Progression.xpForNext(1),
    val playerLevel: Int = 1,
    val shipClass: PlayerShipClass = PlayerShipClass.CARAVELA,
    val skillChoices: List<SkillChoiceInfo> = emptyList(),
    val playerX: Float = 0f,
    val playerZ: Float = 0f,
    val playerYaw: Float = 0f,
    val arenaHalfSize: Float = 155f,
    val arenaHalfX: Float = 44f,
    val arenaMinZ: Float = -24f,
    val arenaMaxZ: Float = 310f,
    val fortressX: Float = 0f,
    val fortressZ: Float = 296f,
    val fortressName: String = "",
    val fortressUnlocked: Boolean = false,
    val currentSection: Int = 1,
    val totalSections: Int = 3,
    val sectionThreatsRemaining: Int = 0,
    val activeBarrierZ: Float? = null,
    val dockProgress: Float = 0f,
    val crewCount: Int = 3,
    val crewMax: Int = CrewFactory.MAX_CREW_SIZE,
    val battle: BattleHudSnapshot? = null,
    val port: PortHudSnapshot? = null,
    val blips: List<MinimapBlip> = emptyList(),
    val minimapBoxes: List<MinimapBox> = emptyList(),
    val statusBanner: String = "",
    val statusBannerTimer: Float = 0f,
    val worldTime: Float = 0f
)
