package com.overboard3d.game

import com.overboard3d.engine.Math3D
import com.overboard3d.engine.SoundEngine
import com.overboard3d.engine.Vec3
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure simulation of the Jojo Overboard game world:
 * - 1942-style rectangular vertical sea corridors ending at a coastal fortress dock
 * - Turn-based 3D fortress courtyard battles using the player's recruited crew
 * - Post-level Port Shipyard for crew recruitment, crew training, and ship upgrades
 */
class GameWorld(private val sound: SoundEngine? = null) {
    var phase: GamePhase = GamePhase.TITLE
    var levelIndex: Int = 1
    var levelName: String = "BAÍA DOS TESOUROS"
    var biome: Biome = Biome.TROPICAL
    var missionType: MissionType = MissionType.TREASURE_HUNT
    var missionTarget: Int = 5
    var treasuresCollected: Int = 0
    var survivalTimer: Float = 0f
    private var waveSpawnTimer: Float = 0f
    private var nextDynamicId: Int = 9000

    var arenaHalfX: Float = 44f
    var arenaMinZ: Float = -24f
    var arenaMaxZ: Float = 310f
    var arenaHalfSize: Float = 155f
    var scrollZ: Float = 0f
    var endFortress: EndFortress = LevelGenerator.createLevel(1).endFortress
    var sectionGates: List<Float> = listOf(120f, 224f)
    var currentSection: Int = 0
    var bossName: String = "CAPITÃO BARBA-NEGRA"
    var onLevelUnlocked: ((Int) -> Unit)? = null
    var dockProgress: Float = 0f
    var seaBonusAwarded: Boolean = false

    val activeBarrierZ: Float? get() = sectionGates.getOrNull(currentSection)
    val totalSections: Int get() = sectionGates.size + 1
    val fortressUnlocked: Boolean get() = enemies.isEmpty() && towers.isEmpty() && monsters.isEmpty()

    fun countSectionThreats(): Int {
        val maxZ = activeBarrierZ ?: endFortress.z
        return enemies.count { it.hp > 0f && it.z <= maxZ } +
            towers.count { it.hp > 0f && it.z <= maxZ } +
            monsters.count { it.hp > 0f && it.z <= maxZ }
    }

    var score: Int = 0
    var worldTime: Float = 0f
    var cameraShake: Float = 0f
    var stormFlash: Float = 0f
    var levelTransitionTimer: Float = 0f
    var statusBanner: String = ""
    var statusBannerTimer: Float = 0f
    @Volatile
    var pausedByUi: Boolean = false

    val player = PlayerShip()
    val crew = ArrayList<CrewMember>()
    var fortressBattle: FortressBattleState? = null
    var portState: PortState? = null

    val islands = ArrayList<Island>()
    val walls = ArrayList<SeaWall>()
    val arches = ArrayList<SeaArch>()
    val landmarks = ArrayList<Landmark>()
    val powderKegs = ArrayList<PowderKeg>()
    val barricades = ArrayList<Barricade>()
    val whirlpools = ArrayList<Whirlpool>()
    val sinkingWrecks = ArrayList<SinkingWreck>()
    val towers = ArrayList<CoastalTower>()
    val enemies = ArrayList<EnemyShip>()
    val monsters = ArrayList<SeaMonster>()
    val projectiles = ArrayList<Projectile>()
    val mines = ArrayList<SeaMine>()
    val lightningArcs = ArrayList<LightningArc>()
    val pickups = ArrayList<Pickup>()
    val particles = ArrayList<Particle>()

    val skillChoices = ArrayList<Skill>()
    private var pendingLevelUps = 0

    private val rng = Random(1997)
    private var wakeTimer = 0f
    private var flameSfxTimer = 0f
    private var weatherTimer = 0f
    private var nextStormFlashTimer = 6f
    private var whirlpoolDmgTimer = 0f

    init {
        loadLevel(1, resetScore = true, targetPhase = GamePhase.TITLE)
    }

    fun startNewGame() {
        startAtLevel(1)
    }

    fun startAtLevel(index: Int) {
        val target = index.coerceIn(1, LevelGenerator.TOTAL_LEVELS)
        loadLevel(target, resetScore = true, targetPhase = GamePhase.PLAYING)
        showBanner("NÍVEL $levelIndex: $levelName", 2.5f)
    }

    fun previewLevel(index: Int) {
        val target = index.coerceIn(1, LevelGenerator.TOTAL_LEVELS)
        loadLevel(target, resetScore = true, targetPhase = GamePhase.TITLE)
    }

    fun selectShipClass(shipClass: PlayerShipClass) {
        player.shipClass = shipClass
        player.maxHp = shipClass.baseHp + player.rank(Skill.HULL) * 20f
        player.hp = player.maxHp
        if (phase == GamePhase.TITLE) {
            player.flameAmmo = if (shipClass.bonusAmmo) 115 else 85
            player.mineAmmo = if (shipClass.bonusAmmo) 14 else 10
            player.lightningAmmo = if (shipClass.bonusAmmo) 8 else 5
        }
    }

    fun loadLevel(index: Int, resetScore: Boolean = false, targetPhase: GamePhase = GamePhase.PLAYING) {
        val spec = LevelGenerator.createLevel(index)
        levelIndex = spec.index
        levelName = spec.name
        biome = spec.biome
        missionType = spec.missionType
        missionTarget = spec.missionTarget
        treasuresCollected = 0
        survivalTimer = if (missionType == MissionType.SURVIVE_WAVES) missionTarget.toFloat() else 0f
        waveSpawnTimer = 11f
        arenaHalfX = spec.arenaHalfX
        arenaMinZ = spec.arenaMinZ
        arenaMaxZ = spec.arenaMaxZ
        arenaHalfSize = spec.arenaHalfSize
        endFortress = spec.endFortress
        sectionGates = spec.sectionGates
        currentSection = 0
        bossName = spec.bossName
        scrollZ = spec.playerStartZ
        dockProgress = 0f
        seaBonusAwarded = false
        fortressBattle = null
        portState = null
        phase = targetPhase

        if (resetScore) {
            score = 0
            player.flameAmmo = if (player.shipClass.bonusAmmo) 115 else 85
            player.mineAmmo = if (player.shipClass.bonusAmmo) 14 else 10
            player.lightningAmmo = if (player.shipClass.bonusAmmo) 8 else 5
            player.gold = 0
            player.xp = 0
            player.level = 1
            player.skillRanks.fill(0)
            player.maxHp = player.shipClass.baseHp
            pendingLevelUps = 0
            skillChoices.clear()
            crew.clear()
            crew.addAll(CrewFactory.createInitialCrew())
        } else {
            // Refill partial supplies between levels and restore crew health
            player.flameAmmo = (player.flameAmmo + 35).coerceAtMost(120)
            player.mineAmmo = (player.mineAmmo + 4).coerceAtMost(18)
            player.lightningAmmo = (player.lightningAmmo + 1).coerceAtMost(8)
            if (crew.isEmpty()) crew.addAll(CrewFactory.createInitialCrew())
            for (c in crew) {
                c.hp = c.maxHp
                c.energy = 1
                c.guarding = false
                c.actedThisTurn = false
            }
        }

        player.x = spec.playerStartX
        player.z = spec.playerStartZ
        player.yaw = 0f
        player.speed = 0f
        player.roll = 0f
        player.hp = player.maxHp
        player.portCooldown = 0f
        player.starboardCooldown = 0f
        player.specialCooldown = 0f
        player.hitFlash = 0f

        islands.clear(); islands.addAll(spec.islands)
        walls.clear(); walls.addAll(spec.walls)
        arches.clear(); arches.addAll(spec.arches)
        landmarks.clear(); landmarks.addAll(spec.landmarks)
        powderKegs.clear(); powderKegs.addAll(spec.powderKegs)
        barricades.clear(); barricades.addAll(spec.barricades)
        whirlpools.clear(); whirlpools.addAll(spec.whirlpools)
        sinkingWrecks.clear()
        towers.clear(); towers.addAll(spec.towers)
        enemies.clear(); enemies.addAll(spec.enemies)
        monsters.clear(); monsters.addAll(spec.monsters)
        pickups.clear(); pickups.addAll(spec.pickups)
        projectiles.clear()
        mines.clear()
        lightningArcs.clear()
        particles.clear()
        cameraShake = 0f
        stormFlash = 0f
    }

    fun showBanner(text: String, duration: Float = 2.0f) {
        statusBanner = text
        statusBannerTimer = duration
    }

    fun step(rawDt: Float, input: InputState) {
        if (pausedByUi) return
        val dt = Math3D.clamp(rawDt, 0f, 0.05f)
        worldTime += dt
        if (cameraShake > 0f) cameraShake = (cameraShake - dt * 2.8f).coerceAtLeast(0f)
        if (stormFlash > 0f) stormFlash = (stormFlash - dt * 3.2f).coerceAtLeast(0f)
        if (statusBannerTimer > 0f) statusBannerTimer = (statusBannerTimer - dt).coerceAtLeast(0f)

        for (w in whirlpools) w.phase += dt * 2.8f
        for (k in powderKegs) k.bobPhase += dt * 3.1f
        for (b in barricades) b.hitFlash = (b.hitFlash - dt * 3.5f).coerceAtLeast(0f)

        if (phase == GamePhase.TITLE) {
            updateMonsters(dt, passive = true)
            updateAmbientWeather(dt)
            updateParticles(dt)
            return
        }

        if (phase == GamePhase.FORTRESS_BATTLE) {
            updateFortressBattle(dt)
            updateParticles(dt)
            return
        }

        if (phase == GamePhase.PORT_UPGRADE) {
            updateParticles(dt)
            return
        }

        if (phase == GamePhase.LEVEL_CLEAR) {
            levelTransitionTimer -= dt
            updateSinkingWrecks(dt)
            updateAmbientWeather(dt)
            updateParticles(dt)
            if (levelTransitionTimer <= 0f) {
                if (levelIndex < LevelGenerator.TOTAL_LEVELS) {
                    openPortUpgrades()
                } else {
                    phase = GamePhase.VICTORY
                }
            }
            return
        }

        if (phase != GamePhase.PLAYING) {
            updateSinkingWrecks(dt)
            updateParticles(dt)
            return
        }

        if (input.cycleWeaponRequested) {
            input.cycleWeaponRequested = false
            player.selectedWeapon = player.selectedWeapon.next()
            showBanner("ARMA: ${player.selectedWeapon.labelPt}", 1.3f)
        }

        updatePlayer(dt, input)
        updateEnemies(dt)
        updateTowers(dt)
        updateMonsters(dt, passive = false)
        updateWhirlpools(dt)
        updateProjectiles(dt)
        updateMines(dt)
        updateLightningArcs(dt)
        updatePickups(dt)
        updateSinkingWrecks(dt)
        updateAmbientWeather(dt)
        updateParticles(dt)

        if (pendingLevelUps > 0 && phase == GamePhase.PLAYING) openSkillChoice()

        if (phase == GamePhase.PLAYING && missionType == MissionType.SURVIVE_WAVES) {
            survivalTimer = (survivalTimer - dt).coerceAtLeast(0f)
            waveSpawnTimer -= dt
            if (waveSpawnTimer <= 0f && survivalTimer > 4f && enemies.size < 9) {
                waveSpawnTimer = 14f
                spawnReinforcementWave()
            }
        }

        // Optional sea-corridor bonus objective reward (level completes by docking at EndFortress!)
        if (phase == GamePhase.PLAYING && !seaBonusAwarded && isMissionComplete()) {
            seaBonusAwarded = true
            awardKill(150, 40)
            score += 250
            showBanner("BÓNUS CONQUISTADO! SEGUE PARA A FORTALEZA!", 2.4f)
            sound?.playPickup()
        }

        // Section progression: must clear ALL threats in current section to open the next barrier
        while (activeBarrierZ != null && countSectionThreats() == 0) {
            currentSection++
            sound?.playPickup()
            if (activeBarrierZ == null) {
                showBanner("⚠ SECÇÃO FINAL ABERTA • CHEFE: $bossName!", 3.0f)
            } else {
                showBanner("✓ SECÇÃO $currentSection LIMPA! BARREIRA ABERTA!", 2.5f)
            }
        }

        if (phase == GamePhase.PLAYING) {
            updateFortressDocking(dt)
        }
    }

    fun isMissionComplete(): Boolean {
        val allCleared = enemies.isEmpty() && towers.isEmpty() && monsters.isEmpty()
        return when (missionType) {
            MissionType.TREASURE_HUNT -> treasuresCollected >= missionTarget || allCleared
            MissionType.DESTROY_FORTS -> towers.isEmpty()
            MissionType.SURVIVE_WAVES -> survivalTimer <= 0f || allCleared
            MissionType.BOSS_HUNT -> enemies.none { it.type == EnemyType.ADMIRAL_BOSS }
        }
    }

    fun currentObjectiveText(): String {
        val threats = countSectionThreats()
        val secNum = currentSection + 1
        if (fortressUnlocked) {
            val distToDock = Math3D.distanceXZ(player.x, player.z, endFortress.dockX, endFortress.dockZ).toInt()
            return "⚓ FORTALEZA ABERTA! ENCOSTA EM ${endFortress.name} (${distToDock}m)"
        }
        val bossAlive = activeBarrierZ == null && enemies.any { it.type == EnemyType.ADMIRAL_BOSS && it.hp > 0f }
        return if (bossAlive) {
            "SECÇÃO $secNum/$totalSections • DERROTA $bossName ($threats ALVOS)"
        } else {
            "SECÇÃO $secNum/$totalSections • LIMPA TODOS OS ALVOS ($threats RESTANTES)"
        }
    }

    private fun updateFortressDocking(dt: Float) {
        val dist = Math3D.distanceXZ(player.x, player.z, endFortress.dockX, endFortress.dockZ)
        if (dist <= endFortress.dockRadius) {
            if (!fortressUnlocked) {
                dockProgress = 0f
                if (statusBannerTimer <= 0.1f) {
                    showBanner("⚠ ELIMINA O CHEFE E TODOS OS ALVOS PARA ATRACAR!", 1.4f)
                }
                return
            }
            dockProgress = (dockProgress + dt * 1.5f).coerceAtMost(1f)
            if (statusBannerTimer <= 0.1f) {
                showBanner("⚓ A ATRACAR EM ${endFortress.name}...", 0.6f)
            }
            if (dockProgress >= 1f) {
                enterFortressBattle()
            }
        } else {
            dockProgress = (dockProgress - dt * 1.8f).coerceAtLeast(0f)
        }
    }

    private fun spawnReinforcementWave() {
        val edgeX = arenaHalfX - 10f
        val types = listOf(EnemyType.FIRESHIP, EnemyType.SLOOP, EnemyType.MORTAR_FRIGATE)
        for (i in 0 until 2) {
            var sx = (rng.nextFloat() * 2f - 1f) * edgeX
            var sz = (scrollZ + 32f + rng.nextFloat() * 14f).coerceAtMost(endFortress.dockZ - 16f)
            resolveWorldCollision(2.2f, sx, sz) { nx, nz, _ -> sx = nx; sz = nz }
            val type = types[rng.nextInt(types.size)]
            val hp = when (type) {
                EnemyType.FIRESHIP -> 35f
                EnemyType.MORTAR_FRIGATE -> 85f
                else -> 50f
            }
            enemies.add(EnemyShip(nextDynamicId++, type, sx, sz, 3.14f, hp = hp, maxHp = hp))
        }
        showBanner("VAGA INIMIGA A CAMINHO!", 1.8f)
    }

    private fun updatePlayer(dt: Float, input: InputState) {
        player.portCooldown = (player.portCooldown - dt).coerceAtLeast(0f)
        player.starboardCooldown = (player.starboardCooldown - dt).coerceAtLeast(0f)
        player.specialCooldown = (player.specialCooldown - dt).coerceAtLeast(0f)
        player.hitFlash = (player.hitFlash - dt * 3.5f).coerceAtLeast(0f)
        flameSfxTimer = (flameSfxTimer - dt).coerceAtLeast(0f)

        val mag = hypot(input.joyX, input.joyY).coerceAtMost(1f)
        var targetRoll = 0f
        if (mag > 0.12f) {
            val desiredWorldX = -input.joyX
            val desiredWorldZ = input.joyY
            val targetYaw = atan2(desiredWorldX, desiredWorldZ)
            val diff = Math3D.angleDiff(player.yaw, targetYaw)
            val maxTurn = 2.95f * dt
            val turnStep = Math3D.clamp(diff, -maxTurn, maxTurn)
            player.yaw = Math3D.wrapAngle(player.yaw + turnStep)
            targetRoll = Math3D.clamp(-diff * 0.25f, -0.24f, 0.24f)

            val targetSpeed = 14.5f * player.speedMult * mag
            player.speed = Math3D.lerp(player.speed, targetSpeed, dt * 4.5f)
        } else {
            player.speed = Math3D.lerp(player.speed, 0f, dt * 2.8f)
        }
        player.roll = Math3D.lerp(player.roll, targetRoll, dt * 6f)

        player.x += Math3D.forwardX(player.yaw) * player.speed * dt
        player.z += Math3D.forwardZ(player.yaw) * player.speed * dt

        // Full free navigation across all unlocked sections (north, south, east, west)
        val maxUnlockedZ = activeBarrierZ?.let { it - player.radius - 2.6f } ?: (endFortress.z - 6f)
        player.x = Math3D.clamp(player.x, -arenaHalfX + player.radius + 4f, arenaHalfX - player.radius - 4f)
        if (activeBarrierZ != null && player.z > maxUnlockedZ) {
            player.z = maxUnlockedZ
            if (statusBannerTimer <= 0f) {
                showBanner("🔒 LIMPA A SECÇÃO ${currentSection + 1} (${countSectionThreats()} ALVOS) PARA PASSAR!", 1.4f)
            }
        }
        player.z = Math3D.clamp(player.z, arenaMinZ + player.radius + 4f, maxUnlockedZ)
        scrollZ = player.z

        // Resolve solid world collisions AFTER clamping so ship is never wedged against rear scroll edge
        resolveWorldCollision(player.radius, player.x, player.z) { nx, nz, collided ->
            player.x = nx
            player.z = nz
            if (collided) player.speed *= 0.65f
        }

        // Wake foam behind moving ship
        wakeTimer -= dt
        if (player.speed > 3.5f && wakeTimer <= 0f) {
            wakeTimer = 0.08f
            val bx = player.x - Math3D.forwardX(player.yaw) * 1.8f
            val bz = player.z - Math3D.forwardZ(player.yaw) * 1.8f
            spawnParticle(
                bx + (rng.nextFloat() - 0.5f) * 0.7f, 0.15f, bz + (rng.nextFloat() - 0.5f) * 0.7f,
                0f, 0.4f, 0f, 0.42f, Vec3(0.84f, 0.94f, 1.0f), 0.55f, gravity = 0.5f
            )
        }

        if (input.firePort && player.portCooldown <= 0f) {
            fireBroadside(isStarboard = false)
            player.portCooldown = 0.52f * player.reloadMult
        }
        if (input.fireStarboard && player.starboardCooldown <= 0f) {
            fireBroadside(isStarboard = true)
            player.starboardCooldown = 0.52f * player.reloadMult
        }
        if (input.fireSpecial && player.specialCooldown <= 0f) {
            fireSpecialWeapon()
        }
    }

    fun fireBroadside(isStarboard: Boolean) {
        val dirSign = if (isStarboard) 1f else -1f
        val sideX = Math3D.rightX(player.yaw) * dirSign
        val sideZ = Math3D.rightZ(player.yaw) * dirSign
        val fwdX = Math3D.forwardX(player.yaw)
        val fwdZ = Math3D.forwardZ(player.yaw)

        for (i in -1..1) {
            val offsetFwd = i * 0.85f
            val sx = player.x + fwdX * offsetFwd + sideX * 1.35f
            val sz = player.z + fwdZ * offsetFwd + sideZ * 1.35f
            val spread = (rng.nextFloat() - 0.5f) * 2.0f
            val speed = 28f
            projectiles.add(
                Projectile(
                    x = sx, y = 1.0f, z = sz,
                    vx = sideX * speed + fwdX * (player.speed * 0.25f + spread),
                    vy = 4.6f,
                    vz = sideZ * speed + fwdZ * (player.speed * 0.25f + spread),
                    damage = 24f * player.cannonDamageMult,
                    fromPlayer = true
                )
            )
            spawnParticle(
                sx, 1.0f, sz,
                sideX * 4f, 1.8f, sideZ * 4f,
                0.65f, Vec3(0.88f, 0.86f, 0.80f), 0.38f, gravity = -0.8f
            )
        }
        player.roll += if (isStarboard) -0.14f else 0.14f
        cameraShake = (cameraShake + 0.35f).coerceAtMost(1.0f)
        sound?.playCannon()
    }

    fun fireSpecialWeapon() {
        val fwdX = Math3D.forwardX(player.yaw)
        val fwdZ = Math3D.forwardZ(player.yaw)

        when (player.selectedWeapon) {
            WeaponType.FLAMETHROWER -> {
                if (player.flameAmmo <= 0) {
                    fireBowCannonFallback()
                    return
                }
                player.flameAmmo -= 1
                player.specialCooldown = 0.065f
                val bx = player.x + fwdX * 2.1f
                val bz = player.z + fwdZ * 2.1f
                val spread = (rng.nextFloat() - 0.5f) * 4.5f
                val rightX = Math3D.rightX(player.yaw)
                val rightZ = Math3D.rightZ(player.yaw)
                val spd = 19f + rng.nextFloat() * 4f
                projectiles.add(
                    Projectile(
                        x = bx, y = 1.05f, z = bz,
                        vx = fwdX * spd + rightX * spread,
                        vy = 0.4f,
                        vz = fwdZ * spd + rightZ * spread,
                        damage = 7.5f * player.flameDamageMult,
                        fromPlayer = true,
                        isFlame = true,
                        life = 0.62f
                    )
                )
                spawnParticle(
                    bx, 1.0f, bz,
                    fwdX * 9f + rightX * spread * 0.5f, 1.4f, fwdZ * 9f + rightZ * spread * 0.5f,
                    0.55f, Vec3(1.0f, 0.55f, 0.10f), 0.30f, gravity = -1.2f
                )
                if (flameSfxTimer <= 0f) {
                    sound?.playFlame()
                    flameSfxTimer = 0.16f
                }
            }

            WeaponType.SEA_MINES -> {
                if (player.mineAmmo <= 0) {
                    fireBowCannonFallback()
                    return
                }
                player.mineAmmo -= 1
                player.specialCooldown = 0.75f
                val mx = player.x - fwdX * 2.3f
                val mz = player.z - fwdZ * 2.3f
                mines.add(
                    SeaMine(
                        mx, mz,
                        blastRadius = 7.5f * player.mineRadiusMult,
                        damage = 65f * player.mineDamageMult
                    )
                )
                spawnSplash(mx, mz, 5)
                sound?.playMineDrop()
            }

            WeaponType.LIGHTNING -> {
                if (player.lightningAmmo <= 0) {
                    fireBowCannonFallback()
                    return
                }
                player.lightningAmmo -= 1
                player.specialCooldown = Progression.LIGHTNING_COOLDOWN
                castChainLightning()
            }
        }
    }

    private fun fireBowCannonFallback() {
        player.specialCooldown = 0.45f
        val fwdX = Math3D.forwardX(player.yaw)
        val fwdZ = Math3D.forwardZ(player.yaw)
        val bx = player.x + fwdX * 2.2f
        val bz = player.z + fwdZ * 2.2f
        projectiles.add(
            Projectile(
                x = bx, y = 1.1f, z = bz,
                vx = fwdX * 30f, vy = 4.0f, vz = fwdZ * 30f,
                damage = 20f * player.cannonDamageMult, fromPlayer = true
            )
        )
        sound?.playCannon()
    }

    private fun castChainLightning() {
        val chains = player.lightningChains
        val dmgMult = player.lightningDamageMult
        var originX = player.x
        var originZ = player.z
        val hitIds = HashSet<Int>()
        var hits = 0

        for (bounce in 0 until chains) {
            val falloff = Math.pow(Progression.LIGHTNING_FALLOFF.toDouble(), bounce.toDouble()).toFloat()
            val dmg = Progression.LIGHTNING_DAMAGE * dmgMult * falloff
            var bestDist = if (bounce == 0) Progression.LIGHTNING_RANGE else Progression.LIGHTNING_BOUNCE_RANGE
            var targetX = 0f
            var targetZ = 0f
            var applyHit: (() -> Unit)? = null

            for (e in enemies) {
                if (e.id in hitIds || e.hp <= 0f) continue
                val d = Math3D.distanceXZ(originX, originZ, e.x, e.z)
                if (d < bestDist) {
                    bestDist = d; targetX = e.x; targetZ = e.z
                    applyHit = { hitIds.add(e.id); damageEnemy(e, dmg) }
                }
            }
            for (t in towers) {
                if (t.id in hitIds || t.hp <= 0f) continue
                val d = Math3D.distanceXZ(originX, originZ, t.x, t.z)
                if (d < bestDist) {
                    bestDist = d; targetX = t.x; targetZ = t.z
                    applyHit = { hitIds.add(t.id); damageTower(t, dmg) }
                }
            }
            for (m in monsters) {
                if (m.id in hitIds || m.hp <= 0f) continue
                val d = Math3D.distanceXZ(originX, originZ, m.x, m.z)
                if (d < bestDist) {
                    bestDist = d; targetX = m.x; targetZ = m.z
                    applyHit = { hitIds.add(m.id); damageMonster(m, dmg) }
                }
            }
            for (keg in powderKegs.toList()) {
                if (keg.id in hitIds || keg.hp <= 0f) continue
                val d = Math3D.distanceXZ(originX, originZ, keg.x, keg.z)
                if (d < bestDist) {
                    bestDist = d; targetX = keg.x; targetZ = keg.z
                    applyHit = { hitIds.add(keg.id); detonatePowderKeg(keg) }
                }
            }

            if (applyHit != null) {
                lightningArcs.add(LightningArc(originX, originZ, targetX, targetZ))
                applyHit.invoke()
                for (k in 0 until 8) {
                    spawnParticle(
                        targetX, 1.5f, targetZ,
                        (rng.nextFloat() - 0.5f) * 9f, 2f + rng.nextFloat() * 5f, (rng.nextFloat() - 0.5f) * 9f,
                        0.45f, Vec3(0.45f, 0.85f, 1.0f), 0.35f, gravity = 4f
                    )
                }
                originX = targetX
                originZ = targetZ
                hits++
            } else {
                break
            }
        }

        if (hits == 0) {
            val tx = player.x + Math3D.forwardX(player.yaw) * 9f
            val tz = player.z + Math3D.forwardZ(player.yaw) * 9f
            lightningArcs.add(LightningArc(player.x, player.z, tx, tz))
        }
        cameraShake = (cameraShake + 0.5f).coerceAtMost(1.0f)
        sound?.playLightning()
    }

    private fun updateEnemies(dt: Float) {
        val toRemove = ArrayList<EnemyShip>()
        for (e in enemies) {
            if (e.hp <= 0f) {
                toRemove.add(e)
                continue
            }
            e.hitFlash = (e.hitFlash - dt * 3.5f).coerceAtLeast(0f)

            // 1942 corridor staging: enemies sleep until the player advances near them
            val gateZ = activeBarrierZ
            if (gateZ != null && e.z > gateZ) continue
            if (e.z > player.z + 75f || e.z < player.z - 65f) continue

            e.fireCooldown -= dt
            e.aiTimer -= dt
            if (e.aiTimer <= 0f) {
                e.aiTimer = 2.5f + rng.nextFloat() * 2.0f
                if (rng.nextFloat() < 0.4f) e.strafeDir = -e.strafeDir
            }

            val distToPlayer = Math3D.distanceXZ(e.x, e.z, player.x, player.z)
            val angleToPlayer = Math3D.angleXZ(e.x, e.z, player.x, player.z)

            val preferredDist = when (e.type) {
                EnemyType.FIRESHIP -> 0f
                EnemyType.MORTAR_FRIGATE -> 30f
                EnemyType.ADMIRAL_BOSS -> 20f
                EnemyType.GALLEON -> 16f
                EnemyType.SLOOP -> 12f
            }
            var desiredYaw = if (e.type == EnemyType.FIRESHIP) {
                angleToPlayer
            } else if (distToPlayer > preferredDist + 4f) {
                angleToPlayer
            } else if (distToPlayer < preferredDist - 3f) {
                Math3D.wrapAngle(angleToPlayer + 2.2f * e.strafeDir)
            } else {
                Math3D.wrapAngle(angleToPlayer + 1.45f * e.strafeDir)
            }

            for (isl in islands) {
                val d = Math3D.distanceXZ(e.x, e.z, isl.x, isl.z)
                if (d < isl.radius + 7f) {
                    desiredYaw = Math3D.angleXZ(isl.x, isl.z, e.x, e.z)
                }
            }
            for (w in walls) {
                val approxDist = Math3D.distanceXZ(e.x, e.z, w.x, w.z)
                if (approxDist < maxOf(w.halfW, w.halfL) + 6f) {
                    val push = computeObbPush(e.x, e.z, e.radius + 4.5f, w.x, w.z, w.halfW, w.halfL, w.yaw)
                    if (push != null) {
                        desiredYaw = atan2(push.first, push.second)
                    }
                }
            }

            val turnSpeed = when (e.type) {
                EnemyType.FIRESHIP -> 3.0f
                EnemyType.ADMIRAL_BOSS -> 1.0f
                EnemyType.GALLEON -> 1.35f
                EnemyType.MORTAR_FRIGATE -> 1.75f
                EnemyType.SLOOP -> 2.25f
            }
            val diff = Math3D.angleDiff(e.yaw, desiredYaw)
            e.yaw = Math3D.wrapAngle(e.yaw + Math3D.clamp(diff, -turnSpeed * dt, turnSpeed * dt))
            val maxSpd = when (e.type) {
                EnemyType.FIRESHIP -> 13.0f
                EnemyType.ADMIRAL_BOSS -> 5.4f
                EnemyType.GALLEON -> 6.5f
                EnemyType.MORTAR_FRIGATE -> 7.6f
                EnemyType.SLOOP -> 9.8f
            }
            e.speed = Math3D.lerp(e.speed, maxSpd, dt * 2.5f)

            e.x += Math3D.forwardX(e.yaw) * e.speed * dt
            e.z += Math3D.forwardZ(e.yaw) * e.speed * dt

            resolveWorldCollision(e.radius, e.x, e.z) { nx, nz, _ ->
                e.x = nx; e.z = nz
            }

            if (e.type == EnemyType.FIRESHIP) {
                if (distToPlayer < player.radius + e.radius + 1.1f) {
                    damagePlayer(24f)
                    spawnExplosion(e.x, 1.4f, e.z, 22)
                    e.hp = 0f
                    toRemove.add(e)
                    sound?.playExplosion()
                }
                continue
            }

            val fireRange = when (e.type) {
                EnemyType.MORTAR_FRIGATE -> 40f
                EnemyType.ADMIRAL_BOSS -> 34f
                else -> 26f
            }
            if (distToPlayer < fireRange && e.fireCooldown <= 0f) {
                val shots = when (e.type) {
                    EnemyType.ADMIRAL_BOSS -> 5
                    EnemyType.GALLEON -> 3
                    EnemyType.MORTAR_FRIGATE -> 2
                    else -> 1
                }
                val projSpeed = if (e.type == EnemyType.MORTAR_FRIGATE) 24f else 20f
                val projVy = if (e.type == EnemyType.MORTAR_FRIGATE) 8.5f else 4.2f
                val projLife = if (e.type == EnemyType.MORTAR_FRIGATE) 3.4f else 2.4f
                val aimX = (player.x - e.x) / distToPlayer.coerceAtLeast(0.1f)
                val aimZ = (player.z - e.z) / distToPlayer.coerceAtLeast(0.1f)
                for (s in 0 until shots) {
                    val spread = (s - (shots - 1) * 0.5f) * 2.2f
                    projectiles.add(
                        Projectile(
                            x = e.x, y = 1.1f, z = e.z,
                            vx = aimX * projSpeed - aimZ * spread,
                            vy = projVy,
                            vz = aimZ * projSpeed + aimX * spread,
                            damage = when (e.type) {
                                EnemyType.ADMIRAL_BOSS -> 13f
                                EnemyType.MORTAR_FRIGATE -> 14f
                                EnemyType.GALLEON -> 11f
                                else -> 8f
                            },
                            fromPlayer = false,
                            life = projLife
                        )
                    )
                }
                e.fireCooldown = when (e.type) {
                    EnemyType.ADMIRAL_BOSS -> 2.0f
                    EnemyType.MORTAR_FRIGATE -> 2.9f
                    EnemyType.GALLEON -> 2.2f
                    else -> 1.85f
                }
                sound?.playCannon()
            }
        }
        enemies.removeAll(toRemove.toSet())
    }

    private fun updateTowers(dt: Float) {
        val toRemove = ArrayList<CoastalTower>()
        for (t in towers) {
            if (t.hp <= 0f) {
                toRemove.add(t)
                continue
            }
            t.hitFlash = (t.hitFlash - dt * 3.5f).coerceAtLeast(0f)
            val gateZ = activeBarrierZ
            if (gateZ != null && t.z > gateZ) continue
            if (t.z > player.z + 75f || t.z < player.z - 65f) continue

            t.fireCooldown -= dt

            val dist = Math3D.distanceXZ(t.x, t.z, player.x, player.z)
            val targetAngle = Math3D.angleXZ(t.x, t.z, player.x, player.z)
            val diff = Math3D.angleDiff(t.turretYaw, targetAngle)
            t.turretYaw = Math3D.wrapAngle(t.turretYaw + Math3D.clamp(diff, -1.8f * dt, 1.8f * dt))

            if (dist < 34f && abs(diff) < 0.25f && t.fireCooldown <= 0f) {
                val aimX = Math3D.forwardX(t.turretYaw)
                val aimZ = Math3D.forwardZ(t.turretYaw)
                projectiles.add(
                    Projectile(
                        x = t.x + aimX * 1.9f,
                        y = t.baseY + 3.2f,
                        z = t.z + aimZ * 1.9f,
                        vx = aimX * 22f,
                        vy = 3.5f,
                        vz = aimZ * 22f,
                        damage = 12f,
                        fromPlayer = false
                    )
                )
                t.fireCooldown = 2.1f
                sound?.playCannon()
            }
        }
        towers.removeAll(toRemove.toSet())
    }

    private fun updateMonsters(dt: Float, passive: Boolean) {
        val toRemove = ArrayList<SeaMonster>()
        for (m in monsters) {
            if (m.hp <= 0f) {
                toRemove.add(m)
                continue
            }
            m.hitFlash = (m.hitFlash - dt * 3.5f).coerceAtLeast(0f)
            m.animPhase += dt * (if (m.type == MonsterType.KRAKEN) 2.8f else 4.2f)
            if (passive) continue
            val gateZ = activeBarrierZ
            if (gateZ != null && m.z > gateZ) continue
            if (m.z > player.z + 75f || m.z < player.z - 65f) continue

            m.attackCooldown -= dt
            val dist = Math3D.distanceXZ(m.x, m.z, player.x, player.z)
            val angleToPlayer = Math3D.angleXZ(m.x, m.z, player.x, player.z)

            if (m.type == MonsterType.KRAKEN) {
                m.yaw = Math3D.wrapAngle(m.yaw + Math3D.clamp(Math3D.angleDiff(m.yaw, angleToPlayer), -1.2f * dt, 1.2f * dt))
                if (dist > 7.5f && dist < 38f) {
                    m.x += Math3D.forwardX(m.yaw) * 3.2f * dt
                    m.z += Math3D.forwardZ(m.yaw) * 3.2f * dt
                    resolveWorldCollision(m.radius, m.x, m.z) { nx, nz, _ -> m.x = nx; m.z = nz }
                }
                if (dist < 6.2f && m.attackCooldown <= 0f) {
                    damagePlayer(16f)
                    spawnSplash(player.x, player.z, 10)
                    m.attackCooldown = 1.6f
                } else if (dist < 28f && m.attackCooldown <= 0f) {
                    val ax = (player.x - m.x) / dist.coerceAtLeast(0.1f)
                    val az = (player.z - m.z) / dist.coerceAtLeast(0.1f)
                    projectiles.add(
                        Projectile(
                            x = m.x, y = 2.0f, z = m.z,
                            vx = ax * 18f, vy = 5.2f, vz = az * 18f,
                            damage = 14f, fromPlayer = false, isVenom = true
                        )
                    )
                    m.attackCooldown = 2.4f
                    sound?.playSplash()
                }
            } else {
                val weave = sin(m.animPhase * 0.9f) * 0.75f
                val targetYaw = Math3D.wrapAngle(angleToPlayer + weave)
                m.yaw = Math3D.wrapAngle(m.yaw + Math3D.clamp(Math3D.angleDiff(m.yaw, targetYaw), -2.4f * dt, 2.4f * dt))
                val spd = 8.4f
                m.x += Math3D.forwardX(m.yaw) * spd * dt
                m.z += Math3D.forwardZ(m.yaw) * spd * dt
                resolveWorldCollision(m.radius, m.x, m.z) { nx, nz, _ -> m.x = nx; m.z = nz }

                var prevX = m.x
                var prevZ = m.z
                for (i in m.trailX.indices) {
                    val dx = prevX - m.trailX[i]
                    val dz = prevZ - m.trailZ[i]
                    val segDist = hypot(dx, dz)
                    val desiredGap = 1.55f
                    if (segDist > desiredGap) {
                        val pull = (segDist - desiredGap) / segDist
                        m.trailX[i] += dx * pull
                        m.trailZ[i] += dz * pull
                    }
                    prevX = m.trailX[i]
                    prevZ = m.trailZ[i]
                }

                if (dist < 24f && m.attackCooldown <= 0f) {
                    val ax = (player.x - m.x) / dist.coerceAtLeast(0.1f)
                    val az = (player.z - m.z) / dist.coerceAtLeast(0.1f)
                    projectiles.add(
                        Projectile(
                            x = m.x, y = 1.2f, z = m.z,
                            vx = ax * 21f, vy = 2.8f, vz = az * 21f,
                            damage = 10f, fromPlayer = false, isVenom = true
                        )
                    )
                    m.attackCooldown = 2.0f
                    sound?.playSplash()
                }
                if (dist < m.radius + player.radius && m.attackCooldown <= 0.4f) {
                    damagePlayer(12f)
                    m.attackCooldown = 1.4f
                }
            }
        }
        monsters.removeAll(toRemove.toSet())
    }

    private fun updateWhirlpools(dt: Float) {
        whirlpoolDmgTimer = (whirlpoolDmgTimer - dt).coerceAtLeast(0f)
        for (w in whirlpools) {
            val pdx = w.x - player.x
            val pdz = w.z - player.z
            val pDist = hypot(pdx, pdz)
            if (pDist < w.outerRadius && pDist > 0.2f) {
                val strength = (1f - pDist / w.outerRadius) * w.pullStrength
                val rx = pdx / pDist
                val rz = pdz / pDist
                val tx = -rz
                val tz = rx
                player.x += (rx * 0.72f + tx * 0.68f) * strength * dt
                player.z += (rz * 0.72f + tz * 0.68f) * strength * dt
                player.roll = Math3D.clamp(player.roll + 0.35f * dt, -0.35f, 0.35f)
                if (pDist < w.coreRadius && whirlpoolDmgTimer <= 0f) {
                    damagePlayer(9f)
                    spawnSplash(player.x, player.z, 8)
                    whirlpoolDmgTimer = 0.75f
                }
            }

            for (e in enemies) {
                if (e.hp <= 0f) continue
                val edx = w.x - e.x
                val edz = w.z - e.z
                val eDist = hypot(edx, edz)
                if (eDist < w.outerRadius && eDist > 0.2f) {
                    val mult = if (e.type == EnemyType.ADMIRAL_BOSS) 0.35f else 1.0f
                    val strength = (1f - eDist / w.outerRadius) * w.pullStrength * mult
                    val rx = edx / eDist
                    val rz = edz / eDist
                    e.x += (rx * 0.72f - rz * 0.68f) * strength * dt
                    e.z += (rz * 0.72f + rx * 0.68f) * strength * dt
                    if (eDist < w.coreRadius) {
                        damageEnemy(e, 18f * dt)
                    }
                }
            }
        }
    }

    private fun updateProjectiles(dt: Float) {
        val iter = projectiles.iterator()
        while (iter.hasNext()) {
            val p = iter.next()
            p.life -= dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z += p.vz * dt
            if (!p.isFlame) {
                p.vy -= 11.5f * dt
            }

            if (p.life <= 0f || abs(p.x) > arenaHalfX + 12f || p.z < arenaMinZ - 12f || p.z > arenaMaxZ + 12f) {
                iter.remove()
                continue
            }

            if (!p.isFlame && p.y <= 0f) {
                spawnSplash(p.x, p.z, 4)
                iter.remove()
                continue
            }

            var hitSolid = false

            for (keg in powderKegs.toList()) {
                if (keg.hp > 0f && Math3D.distanceXZ(p.x, p.z, keg.x, keg.z) < keg.radius + p.radius + 0.35f) {
                    detonatePowderKeg(keg)
                    hitSolid = true
                    break
                }
            }

            if (!hitSolid && p.fromPlayer) {
                for (b in barricades.toList()) {
                    if (b.hp > 0f && computeObbPush(p.x, p.z, p.radius, b.x, b.z, b.halfW, b.halfL, b.yaw) != null) {
                        damageBarricade(b, p.damage)
                        hitSolid = true
                        break
                    }
                }
                if (!hitSolid) {
                    for (t in towers) {
                        if (t.hp > 0f && Math3D.distanceXZ(p.x, p.z, t.x, t.z) < t.radius + p.radius) {
                            damageTower(t, p.damage)
                            hitSolid = true
                            break
                        }
                    }
                }
                if (!hitSolid) {
                    for (e in enemies) {
                        if (e.hp > 0f && Math3D.distanceXZ(p.x, p.z, e.x, e.z) < e.radius + p.radius) {
                            damageEnemy(e, p.damage)
                            hitSolid = true
                            break
                        }
                    }
                }
                if (!hitSolid) {
                    for (m in monsters) {
                        if (m.hp > 0f && Math3D.distanceXZ(p.x, p.z, m.x, m.z) < m.radius + p.radius) {
                            damageMonster(m, p.damage)
                            hitSolid = true
                            break
                        }
                    }
                }
            } else if (!hitSolid) {
                if (Math3D.distanceXZ(p.x, p.z, player.x, player.z) < player.radius + p.radius) {
                    damagePlayer(p.damage)
                    hitSolid = true
                }
            }

            if (!hitSolid && !p.isFlame) {
                for (isl in islands) {
                    if (p.fromPlayer && towers.any { it.hp > 0f && Math3D.distanceXZ(it.x, it.z, isl.x, isl.z) <= isl.radius + 5.5f }) {
                        continue
                    }
                    if (Math3D.distanceXZ(p.x, p.z, isl.x, isl.z) < isl.radius * 0.85f && p.y < isl.heightScale * 1.4f) {
                        spawnExplosion(p.x, p.y, p.z, 4)
                        hitSolid = true
                        break
                    }
                }
            }
            if (!hitSolid && !p.isFlame) {
                for (w in walls) {
                    if (p.y < w.height && computeObbPush(p.x, p.z, p.radius, w.x, w.z, w.halfW, w.halfL, w.yaw) != null) {
                        spawnExplosion(p.x, p.y, p.z, 4)
                        hitSolid = true
                        break
                    }
                }
            }
            if (!hitSolid && !p.isFlame) {
                for (arch in arches) {
                    val c = cos(arch.yaw); val s = sin(arch.yaw)
                    for (sign in listOf(-1f, 1f)) {
                        val px = arch.x + sign * arch.spanHalf * c
                        val pz = arch.z - sign * arch.spanHalf * s
                        if (Math3D.distanceXZ(p.x, p.z, px, pz) < arch.pillarRadius + p.radius) {
                            spawnExplosion(p.x, p.y, p.z, 4)
                            hitSolid = true
                            break
                        }
                    }
                    if (hitSolid) break
                }
            }

            if (hitSolid) {
                iter.remove()
            }
        }
    }

    fun detonatePowderKeg(initialKeg: PowderKeg) {
        val queue = ArrayDeque<PowderKeg>()
        queue.add(initialKeg)

        while (queue.isNotEmpty()) {
            val keg = queue.removeFirst()
            if (keg.hp <= 0f) continue
            keg.hp = 0f
            powderKegs.remove(keg)

            for (e in enemies) {
                if (e.hp > 0f && Math3D.distanceXZ(keg.x, keg.z, e.x, e.z) <= keg.blastRadius + e.radius) {
                    damageEnemy(e, keg.damage)
                }
            }
            for (t in towers) {
                if (t.hp > 0f && Math3D.distanceXZ(keg.x, keg.z, t.x, t.z) <= keg.blastRadius + t.radius) {
                    damageTower(t, keg.damage)
                }
            }
            for (m in monsters) {
                if (m.hp > 0f && Math3D.distanceXZ(keg.x, keg.z, m.x, m.z) <= keg.blastRadius + m.radius) {
                    damageMonster(m, keg.damage)
                }
            }
            for (b in barricades.toList()) {
                if (b.hp > 0f && computeObbPush(keg.x, keg.z, keg.blastRadius, b.x, b.z, b.halfW, b.halfL, b.yaw) != null) {
                    damageBarricade(b, keg.damage)
                }
            }
            if (Math3D.distanceXZ(keg.x, keg.z, player.x, player.z) < 5.5f) {
                damagePlayer(14f)
            }
            for (other in powderKegs) {
                if (other.hp > 0f && Math3D.distanceXZ(keg.x, keg.z, other.x, other.z) <= keg.blastRadius) {
                    queue.add(other)
                }
            }

            spawnExplosion(keg.x, 1.1f, keg.z, 22)
            spawnSplash(keg.x, keg.z, 12)
            cameraShake = (cameraShake + 0.72f).coerceAtMost(1.0f)
            sound?.playExplosion()
        }
    }

    private fun damageBarricade(b: Barricade, amount: Float) {
        b.hp -= amount
        b.hitFlash = 1f
        for (i in 0 until 6) {
            spawnParticle(
                b.x + (rng.nextFloat() - 0.5f) * 3f, 1.0f, b.z + (rng.nextFloat() - 0.5f) * 3f,
                (rng.nextFloat() - 0.5f) * 9f, 3f + rng.nextFloat() * 5f, (rng.nextFloat() - 0.5f) * 9f,
                0.45f, Vec3(0.60f, 0.36f, 0.16f), 0.55f, gravity = 11f
            )
        }
        if (b.hp <= 0f) {
            barricades.remove(b)
            score += 100
            spawnExplosion(b.x, 1.2f, b.z, 18)
            spawnSplash(b.x, b.z, 10)
            showBanner("BARRICADA DESTRUÍDA!", 1.5f)
            cameraShake = (cameraShake + 0.55f).coerceAtMost(1.0f)
            sound?.playExplosion()
        }
    }

    private fun updateMines(dt: Float) {
        val iter = mines.iterator()
        while (iter.hasNext()) {
            val mine = iter.next()
            mine.armTimer = (mine.armTimer - dt).coerceAtLeast(0f)
            mine.life -= dt
            mine.blinkPhase += dt * 5f
            if (mine.life <= 0f) {
                iter.remove()
                continue
            }
            if (mine.armTimer > 0f) continue

            var triggered = false
            for (e in enemies) {
                if (e.hp > 0f && Math3D.distanceXZ(mine.x, mine.z, e.x, e.z) < mine.triggerRadius + e.radius) {
                    triggered = true; break
                }
            }
            if (!triggered) {
                for (m in monsters) {
                    if (m.hp > 0f && Math3D.distanceXZ(mine.x, mine.z, m.x, m.z) < mine.triggerRadius + m.radius) {
                        triggered = true; break
                    }
                }
            }

            if (triggered) {
                detonateMine(mine)
                iter.remove()
            }
        }
    }

    private fun detonateMine(mine: SeaMine) {
        for (e in enemies) {
            if (Math3D.distanceXZ(mine.x, mine.z, e.x, e.z) <= mine.blastRadius + e.radius) {
                damageEnemy(e, mine.damage)
            }
        }
        for (m in monsters) {
            if (Math3D.distanceXZ(mine.x, mine.z, m.x, m.z) <= mine.blastRadius + m.radius) {
                damageMonster(m, mine.damage)
            }
        }
        for (t in towers) {
            if (Math3D.distanceXZ(mine.x, mine.z, t.x, t.z) <= mine.blastRadius + t.radius) {
                damageTower(t, mine.damage)
            }
        }
        for (b in barricades.toList()) {
            if (b.hp > 0f && computeObbPush(mine.x, mine.z, mine.blastRadius, b.x, b.z, b.halfW, b.halfL, b.yaw) != null) {
                damageBarricade(b, mine.damage)
            }
        }
        for (keg in powderKegs.toList()) {
            if (keg.hp > 0f && Math3D.distanceXZ(mine.x, mine.z, keg.x, keg.z) <= mine.blastRadius) {
                detonatePowderKeg(keg)
            }
        }
        spawnExplosion(mine.x, 0.8f, mine.z, 18)
        spawnSplash(mine.x, mine.z, 14)
        cameraShake = (cameraShake + 0.75f).coerceAtMost(1.0f)
        sound?.playExplosion()
    }

    private fun updateLightningArcs(dt: Float) {
        val iter = lightningArcs.iterator()
        while (iter.hasNext()) {
            val arc = iter.next()
            arc.life -= dt
            if (arc.life <= 0f) iter.remove()
        }
    }

    private fun updatePickups(dt: Float) {
        val iter = pickups.iterator()
        while (iter.hasNext()) {
            val pk = iter.next()
            pk.bobPhase += dt * 3.2f
            pk.life -= dt
            if (pk.life <= 0f) {
                iter.remove()
                continue
            }
            if (Math3D.distanceXZ(player.x, player.z, pk.x, pk.z) < player.radius + 1.4f) {
                when (pk.type) {
                    PickupType.REPAIR -> {
                        player.hp = (player.hp + 35f).coerceAtMost(player.maxHp)
                        showBanner("+35 CASCO REPARADO", 1.2f)
                    }
                    PickupType.FLAME_AMMO -> {
                        player.flameAmmo = (player.flameAmmo + 45).coerceAtMost(140)
                        showBanner("+45 LANÇA-CHAMAS", 1.2f)
                    }
                    PickupType.MINE_AMMO -> {
                        player.mineAmmo = (player.mineAmmo + 5).coerceAtMost(20)
                        showBanner("+5 MINAS AQUÁTICAS", 1.2f)
                    }
                    PickupType.LIGHTNING_AMMO -> {
                        player.lightningAmmo = (player.lightningAmmo + 2).coerceAtMost(10)
                        showBanner("+2 RELÂMPAGOS", 1.2f)
                    }
                    PickupType.TREASURE -> {
                        score += 250
                        treasuresCollected++
                        awardKill(Progression.GOLD_TREASURE, Progression.XP_TREASURE)
                        showBanner("+${(Progression.GOLD_TREASURE * player.rewardMult).toInt()} OURO PIRATA!", 1.2f)
                    }
                }
                sound?.playPickup()
                iter.remove()
            }
        }
    }

    private fun updateSinkingWrecks(dt: Float) {
        val iter = sinkingWrecks.iterator()
        while (iter.hasNext()) {
            val w = iter.next()
            w.timer += dt
            if (w.timer >= w.duration) {
                iter.remove()
                continue
            }
            if (rng.nextFloat() < dt * 8f) {
                spawnParticle(
                    w.x + (rng.nextFloat() - 0.5f) * 1.4f, 1.0f, w.z + (rng.nextFloat() - 0.5f) * 1.4f,
                    (rng.nextFloat() - 0.5f) * 1.2f, 2.2f, (rng.nextFloat() - 0.5f) * 1.2f,
                    0.55f, Vec3(0.24f, 0.24f, 0.26f), 0.7f, gravity = -0.6f
                )
            }
        }
    }

    private fun updateAmbientWeather(dt: Float) {
        weatherTimer -= dt
        if (biome == Biome.STORM) {
            nextStormFlashTimer -= dt
            if (nextStormFlashTimer <= 0f) {
                stormFlash = 0.85f
                nextStormFlashTimer = 5.5f + rng.nextFloat() * 7.5f
            }
        }
        if (weatherTimer > 0f || particles.size > 210) return

        when (biome) {
            Biome.STORM -> {
                weatherTimer = 0.04f
                for (i in 0 until 2) {
                    val rx = player.x + (rng.nextFloat() - 0.5f) * 44f
                    val rz = player.z + (rng.nextFloat() - 0.5f) * 44f
                    spawnParticle(
                        rx, 16f + rng.nextFloat() * 4f, rz,
                        -3.5f, -24f, -1.5f,
                        0.18f, Vec3(0.68f, 0.80f, 0.94f), 0.75f, gravity = 0f
                    )
                }
            }
            Biome.VOLCANIC -> {
                weatherTimer = 0.08f
                val rx = player.x + (rng.nextFloat() - 0.5f) * 48f
                val rz = player.z + (rng.nextFloat() - 0.5f) * 48f
                spawnParticle(
                    rx, 0.8f + rng.nextFloat() * 3f, rz,
                    (rng.nextFloat() - 0.5f) * 2.5f, 2.8f + rng.nextFloat() * 2.5f, (rng.nextFloat() - 0.5f) * 2.5f,
                    0.26f, Vec3(1.15f, 0.48f, 0.10f), 1.8f, gravity = -0.3f
                )
            }
            Biome.ARCTIC -> {
                weatherTimer = 0.06f
                val rx = player.x + (rng.nextFloat() - 0.5f) * 48f
                val rz = player.z + (rng.nextFloat() - 0.5f) * 48f
                spawnParticle(
                    rx, 15f + rng.nextFloat() * 4f, rz,
                    1.6f + (rng.nextFloat() - 0.5f) * 1.4f, -3.4f, -0.8f,
                    0.22f, Vec3(0.95f, 0.98f, 1.0f), 2.4f, gravity = 0f
                )
            }
            Biome.TROPICAL -> {
                weatherTimer = 0.25f
            }
        }
    }

    // =========================================================================
    // TURN-BASED FORTRESS BATTLE
    // =========================================================================

    /** Helper returning world position for crew slot [index] on screen-left (+X side). */
    fun crewBattlePos(index: Int, total: Int): Pair<Float, Float> {
        val spacing = 3.2f
        val z = (index - (total - 1) * 0.5f) * spacing
        return 6.2f to z
    }

    /** Helper returning world position for enemy slot [index] on screen-right (-X side). */
    fun enemyBattlePos(index: Int, total: Int): Pair<Float, Float> {
        val spacing = 3.4f
        val z = (index - (total - 1) * 0.5f) * spacing
        return -6.2f to z
    }

    fun enterFortressBattle() {
        if (crew.isEmpty()) crew.addAll(CrewFactory.createInitialCrew())
        for (c in crew) {
            c.hp = c.maxHp
            c.energy = 1
            c.guarding = false
            c.actedThisTurn = false
            c.animProgress = 0f
            c.hitFlash = 0f
        }
        val garrison = CrewFactory.createGarrisonForLevel(levelIndex)
        projectiles.clear()
        mines.clear()
        lightningArcs.clear()
        particles.clear()
        dockProgress = 0f
        fortressBattle = FortressBattleState(
            levelIndex = levelIndex,
            fortressName = endFortress.name,
            enemies = garrison,
            turnPhase = BattleTurnPhase.PLAYER_INPUT,
            turnNumber = 1,
            activeCrewIndex = 0,
            selectedTargetIndex = 0,
            combatLog = "INVASÃO A ${endFortress.name}! VEZ DE ${crew[0].name.uppercase()}."
        )
        phase = GamePhase.FORTRESS_BATTLE
        showBanner("⚔ BATALHA NA ${endFortress.name}!", 2.2f)
        sound?.playPickup()
    }

    fun selectBattleTarget(enemyIndex: Int) {
        val b = fortressBattle ?: return
        val e = b.enemies.getOrNull(enemyIndex) ?: return
        if (e.isAlive) {
            b.selectedTargetIndex = enemyIndex
        }
    }

    fun performBattleAction(action: TurnAction) {
        val b = fortressBattle ?: return
        if (b.turnPhase != BattleTurnPhase.PLAYER_INPUT) return
        val actor = crew.getOrNull(b.activeCrewIndex) ?: return
        if (!actor.isAlive) return

        // Ensure valid living target
        if (b.enemies.getOrNull(b.selectedTargetIndex)?.isAlive != true) {
            val firstAlive = b.enemies.indexOfFirst { it.isAlive }
            if (firstAlive >= 0) b.selectedTargetIndex = firstAlive
        }
        val target = b.enemies.getOrNull(b.selectedTargetIndex) ?: return
        val (ax, az) = crewBattlePos(b.activeCrewIndex, crew.size)

        when (action) {
            TurnAction.ATTACK -> {
                val rawDmg = (actor.atk - target.def / 2 + rng.nextInt(-2, 4)).coerceAtLeast(8)
                target.hp = (target.hp - rawDmg).coerceAtLeast(0)
                target.hitFlash = 1f
                actor.energy = (actor.energy + 1).coerceAtMost(actor.maxEnergy)
                actor.animProgress = 1f
                val (tx, tz) = enemyBattlePos(b.selectedTargetIndex, b.enemies.size)
                b.fxList.add(BattleProjectileFx(ax, 1.4f, az, tx, 1.4f, tz, 0f, Vec3(1.0f, 0.88f, 0.35f), 0.42f))
                spawnExplosion(tx, 1.4f, tz, 8)
                b.combatLog = "${actor.name} atacou ${target.name} (-$rawDmg HP)!"
                sound?.playSwordSlash()
            }

            TurnAction.SPECIAL -> {
                if (actor.energy < 2) {
                    b.combatLog = "${actor.name} precisa de 2⚡ para ${actor.role.specialNamePt}!"
                    return
                }
                actor.energy -= 2
                actor.animProgress = 1f
                when (actor.role) {
                    CrewRole.CAPTAIN -> {
                        val dmg = ((actor.atk * 1.75f).roundToInt() - target.def / 3).coerceAtLeast(18)
                        target.hp = (target.hp - dmg).coerceAtLeast(0)
                        target.hitFlash = 1f
                        val (tx, tz) = enemyBattlePos(b.selectedTargetIndex, b.enemies.size)
                        b.fxList.add(BattleProjectileFx(ax, 1.5f, az, tx, 1.5f, tz, 0f, Vec3(1.0f, 0.65f, 0.15f), 0.65f))
                        spawnExplosion(tx, 1.5f, tz, 14)
                        b.combatLog = "${actor.name} usou ${actor.role.specialNamePt} em ${target.name} (-$dmg HP)!"
                        sound?.playCannon()
                    }
                    CrewRole.SWASHBUCKLER -> {
                        val hit1 = (actor.atk - target.def / 3).coerceAtLeast(10)
                        val hit2 = (actor.atk - target.def / 3 + 2).coerceAtLeast(10)
                        val total = hit1 + hit2
                        target.hp = (target.hp - total).coerceAtLeast(0)
                        target.hitFlash = 1f
                        val (tx, tz) = enemyBattlePos(b.selectedTargetIndex, b.enemies.size)
                        b.fxList.add(BattleProjectileFx(ax, 1.5f, az, tx, 1.5f, tz, 0f, Vec3(0.95f, 0.98f, 1.0f), 0.55f))
                        spawnExplosion(tx, 1.5f, tz, 12)
                        b.combatLog = "${actor.name} desferiu Golpe Duplo (-$hit1 -$hit2 HP)!"
                        sound?.playSwordSlash()
                    }
                    CrewRole.GUNNER, CrewRole.PYRO -> {
                        var totalHits = 0
                        val col = if (actor.role == CrewRole.PYRO) Vec3(1.0f, 0.42f, 0.10f) else Vec3(1.0f, 0.72f, 0.20f)
                        for ((ei, e) in b.enemies.withIndex()) {
                            if (!e.isAlive) continue
                            val dmg = ((actor.atk * 0.95f).roundToInt() - e.def / 3).coerceAtLeast(10)
                            e.hp = (e.hp - dmg).coerceAtLeast(0)
                            e.hitFlash = 1f
                            totalHits++
                            val (tx, tz) = enemyBattlePos(ei, b.enemies.size)
                            b.fxList.add(BattleProjectileFx(ax, 1.5f, az, tx, 1.5f, tz, 0f, col, 0.58f))
                            spawnExplosion(tx, 1.4f, tz, 10)
                        }
                        b.combatLog = "${actor.name} usou ${actor.role.specialNamePt} ($totalHits alvos)!"
                        if (actor.role == CrewRole.PYRO) sound?.playFlame() else sound?.playExplosion()
                    }
                    CrewRole.SURGEON -> {
                        for ((ci, member) in crew.withIndex()) {
                            if (!member.isAlive) continue
                            val heal = (member.maxHp * 0.35f).roundToInt().coerceAtLeast(18)
                            member.hp = (member.hp + heal).coerceAtMost(member.maxHp)
                            val (cx, cz) = crewBattlePos(ci, crew.size)
                            spawnParticle(cx, 2.0f, cz, 0f, 3.2f, 0f, 0.55f, Vec3(0.32f, 0.95f, 0.45f), 0.65f, gravity = 0f)
                        }
                        b.combatLog = "${actor.name} curou toda a tripulação (+35% HP)!"
                        sound?.playHeal()
                    }
                    CrewRole.BRUISER -> {
                        val dmg = ((actor.atk * 1.35f).roundToInt() - target.def / 3).coerceAtLeast(15)
                        target.hp = (target.hp - dmg).coerceAtLeast(0)
                        target.hitFlash = 1f
                        target.stunnedTurns = 1
                        val (tx, tz) = enemyBattlePos(b.selectedTargetIndex, b.enemies.size)
                        b.fxList.add(BattleProjectileFx(ax, 1.4f, az, tx, 1.4f, tz, 0f, Vec3(0.85f, 0.85f, 1.0f), 0.65f))
                        spawnExplosion(tx, 1.4f, tz, 12)
                        b.combatLog = "${actor.name} esmagou e atordoou ${target.name} (-$dmg HP)!"
                        sound?.playExplosion()
                    }
                }
            }

            TurnAction.DEFEND -> {
                actor.guarding = true
                actor.energy = (actor.energy + 1).coerceAtMost(actor.maxEnergy)
                val heal = (actor.maxHp * 0.12f).roundToInt().coerceAtLeast(8)
                actor.hp = (actor.hp + heal).coerceAtMost(actor.maxHp)
                spawnParticle(ax, 1.9f, az, 0f, 2.5f, 0f, 0.48f, Vec3(0.35f, 0.85f, 1.0f), 0.5f, gravity = 0f)
                b.combatLog = "${actor.name} defendeu-se (+$heal HP, +1⚡)!"
                sound?.playHeal()
            }
        }

        actor.actedThisTurn = true
        if (b.enemies.none { it.isAlive }) {
            val bonusGold = ((180 + b.levelIndex * 75) * player.rewardMult).toInt()
            player.gold += bonusGold
            score += 500 * b.levelIndex
            b.turnPhase = BattleTurnPhase.VICTORY_DELAY
            b.phaseTimer = 1.35f
            b.combatLog = "FORTALEZA CONQUISTADA! +$bonusGold OURO!"
            sound?.playPickup()
        } else {
            b.turnPhase = BattleTurnPhase.ANIMATING_PLAYER
            b.phaseTimer = 0.55f
        }
    }

    private fun updateFortressBattle(dt: Float) {
        val b = fortressBattle ?: return

        for (c in crew) {
            if (c.animProgress > 0f) c.animProgress = (c.animProgress - dt * 2.8f).coerceAtLeast(0f)
            if (c.hitFlash > 0f) c.hitFlash = (c.hitFlash - dt * 3.5f).coerceAtLeast(0f)
        }
        for (e in b.enemies) {
            if (e.animProgress > 0f) e.animProgress = (e.animProgress - dt * 2.8f).coerceAtLeast(0f)
            if (e.hitFlash > 0f) e.hitFlash = (e.hitFlash - dt * 3.5f).coerceAtLeast(0f)
        }

        val fxIter = b.fxList.iterator()
        while (fxIter.hasNext()) {
            val fx = fxIter.next()
            fx.progress += dt * 2.6f
            if (fx.progress >= 1f) fxIter.remove()
        }

        when (b.turnPhase) {
            BattleTurnPhase.PLAYER_INPUT -> Unit

            BattleTurnPhase.ANIMATING_PLAYER -> {
                b.phaseTimer -= dt
                if (b.phaseTimer <= 0f) {
                    val nextCrewIdx = crew.indexOfFirst { it.isAlive && !it.actedThisTurn }
                    if (nextCrewIdx >= 0) {
                        b.activeCrewIndex = nextCrewIdx
                        if (b.enemies.getOrNull(b.selectedTargetIndex)?.isAlive != true) {
                            b.selectedTargetIndex = b.enemies.indexOfFirst { it.isAlive }.coerceAtLeast(0)
                        }
                        b.turnPhase = BattleTurnPhase.PLAYER_INPUT
                        b.combatLog = "VEZ DE ${crew[nextCrewIdx].name.uppercase()}."
                    } else {
                        val firstEnemy = b.enemies.indexOfFirst { it.isAlive }
                        if (firstEnemy >= 0) {
                            b.activeEnemyIndex = firstEnemy
                            b.turnPhase = BattleTurnPhase.ENEMY_TURN
                            b.phaseTimer = 0.45f
                        }
                    }
                }
            }

            BattleTurnPhase.ENEMY_TURN -> {
                b.phaseTimer -= dt
                if (b.phaseTimer > 0f) return

                while (b.activeEnemyIndex < b.enemies.size && !b.enemies[b.activeEnemyIndex].isAlive) {
                    b.activeEnemyIndex++
                }
                if (b.activeEnemyIndex >= b.enemies.size) {
                    // Start next player turn!
                    for (c in crew) {
                        c.actedThisTurn = false
                        c.guarding = false
                    }
                    b.turnNumber++
                    val firstAlive = crew.indexOfFirst { it.isAlive }.coerceAtLeast(0)
                    b.activeCrewIndex = firstAlive
                    b.turnPhase = BattleTurnPhase.PLAYER_INPUT
                    b.combatLog = "TURNO ${b.turnNumber}: VEZ DE ${crew[firstAlive].name.uppercase()}!"
                    return
                }

                val enemy = b.enemies[b.activeEnemyIndex]
                b.activeEnemyIndex++
                if (enemy.stunnedTurns > 0) {
                    enemy.stunnedTurns--
                    b.combatLog = "${enemy.name} está atordoado!"
                    b.phaseTimer = 0.50f
                } else {
                    val livingCrewIdx = crew.indices.filter { crew[it].isAlive }
                    if (livingCrewIdx.isNotEmpty()) {
                        val victimIdx = livingCrewIdx[rng.nextInt(livingCrewIdx.size)]
                        val victim = crew[victimIdx]
                        var dmg = (enemy.atk - victim.def / 2 + rng.nextInt(-2, 3)).coerceAtLeast(6)
                        if (victim.guarding) dmg = (dmg * 0.5f).roundToInt().coerceAtLeast(3)
                        victim.hp = (victim.hp - dmg).coerceAtLeast(0)
                        victim.hitFlash = 1f
                        enemy.animProgress = 1f
                        val (ex, ez) = enemyBattlePos(b.activeEnemyIndex - 1, b.enemies.size)
                        val (vx, vz) = crewBattlePos(victimIdx, crew.size)
                        b.fxList.add(BattleProjectileFx(ex, 1.4f, ez, vx, 1.4f, vz, 0f, Vec3(1.0f, 0.25f, 0.22f), 0.46f))
                        spawnExplosion(vx, 1.4f, vz, 7)
                        b.combatLog = "${enemy.name} atingiu ${victim.name} (-$dmg HP)!"
                        sound?.playCannon()
                        b.phaseTimer = 0.58f

                        if (crew.none { it.isAlive }) {
                            b.turnPhase = BattleTurnPhase.DEFEAT_DELAY
                            b.phaseTimer = 1.25f
                            b.combatLog = "TODA A TRIPULAÇÃO CAIU EM COMBATE!"
                        }
                    }
                }
            }

            BattleTurnPhase.VICTORY_DELAY -> {
                b.phaseTimer -= dt
                if (b.phaseTimer <= 0f) {
                    fortressBattle = null
                    if (levelIndex < LevelGenerator.TOTAL_LEVELS) {
                        openPortUpgrades()
                    } else {
                        phase = GamePhase.VICTORY
                    }
                }
            }

            BattleTurnPhase.DEFEAT_DELAY -> {
                b.phaseTimer -= dt
                if (b.phaseTimer <= 0f) {
                    fortressBattle = null
                    phase = GamePhase.GAME_OVER
                }
            }
        }
    }

    // =========================================================================
    // POST-LEVEL PORT: RECRUIT CREW & UPGRADE SHIP
    // =========================================================================

    fun openPortUpgrades() {
        onLevelUnlocked?.invoke((levelIndex + 1).coerceAtMost(LevelGenerator.TOTAL_LEVELS))
        for (c in crew) {
            c.hp = c.maxHp
            c.energy = 1
            c.guarding = false
            c.actedThisTurn = false
        }
        player.hp = player.maxHp
        portState = CrewFactory.createPortState(levelIndex, crew, player)
        phase = GamePhase.PORT_UPGRADE
        showBanner("⚓ PORTO SEGURO — RECRUTA E MELHORA O BARCO!", 2.4f)
    }

    fun buyRecruit(index: Int): Boolean {
        if (phase != GamePhase.PORT_UPGRADE) return false
        val port = portState ?: return false
        val offer = port.recruits.getOrNull(index) ?: return false
        if (offer.purchased) return false
        if (crew.size >= CrewFactory.MAX_CREW_SIZE) {
            showBanner("TRIPULAÇÃO COMPLETA (${CrewFactory.MAX_CREW_SIZE}/${CrewFactory.MAX_CREW_SIZE})!", 1.4f)
            return false
        }
        if (player.gold < offer.cost) {
            showBanner("OURO INSUFICIENTE (${offer.cost} OURO)!", 1.3f)
            return false
        }
        player.gold -= offer.cost
        offer.purchased = true
        crew.add(
            CrewMember(
                id = nextDynamicId++,
                name = offer.name,
                role = offer.role,
                maxHp = offer.maxHp,
                hp = offer.maxHp,
                atk = offer.atk,
                def = offer.def,
                energy = 1
            )
        )
        showBanner("${offer.name.uppercase()} JUNTOU-SE À TRIPULAÇÃO!", 1.6f)
        sound?.playPickup()
        return true
    }

    fun buyCrewTraining(): Boolean {
        if (phase != GamePhase.PORT_UPGRADE) return false
        val port = portState ?: return false
        if (player.gold < port.crewTrainCost) {
            showBanner("OURO INSUFICIENTE (${port.crewTrainCost} OURO)!", 1.3f)
            return false
        }
        player.gold -= port.crewTrainCost
        port.crewTrainCount++
        port.crewTrainCost += 45
        for (c in crew) {
            c.maxHp += 15
            c.hp = c.maxHp
            c.atk += 4
            c.def += 1
        }
        showBanner("TRIPULAÇÃO TREINADA! (+15 HP, +4 ATQ, +1 DEF)", 1.6f)
        sound?.playHeal()
        return true
    }

    fun buyShipUpgrade(index: Int): Boolean {
        if (phase != GamePhase.PORT_UPGRADE) return false
        val port = portState ?: return false
        val offer = port.shipUpgrades.getOrNull(index) ?: return false
        if (offer.purchased || player.rank(offer.skill) >= offer.skill.maxRank) return false
        if (player.gold < offer.cost) {
            showBanner("OURO INSUFICIENTE (${offer.cost} OURO)!", 1.3f)
            return false
        }
        player.gold -= offer.cost
        offer.purchased = true
        applySkill(offer.skill)
        showBanner("${offer.skill.labelPt} NV ${player.rank(offer.skill)}!", 1.5f)
        sound?.playPickup()
        return true
    }

    fun proceedFromPort() {
        if (phase != GamePhase.PORT_UPGRADE) return
        if (levelIndex < LevelGenerator.TOTAL_LEVELS) {
            loadLevel(levelIndex + 1, resetScore = false, targetPhase = GamePhase.PLAYING)
            showBanner("NÍVEL $levelIndex: $levelName", 2.5f)
        } else {
            phase = GamePhase.VICTORY
        }
    }

    private fun updateParticles(dt: Float) {
        val iter = particles.iterator()
        while (iter.hasNext()) {
            val pt = iter.next()
            pt.life -= dt
            if (pt.life <= 0f) {
                iter.remove()
                continue
            }
            pt.x += pt.vx * dt
            pt.y += pt.vy * dt
            pt.z += pt.vz * dt
            pt.vy -= pt.gravity * dt
        }
    }

    private fun damageEnemy(e: EnemyShip, amount: Float) {
        if (e.hp <= 0f) return
        e.hp -= amount
        e.hitFlash = 1f
        spawnExplosion(e.x, 1.2f, e.z, 5)
        if (e.hp <= 0f) {
            when (e.type) {
                EnemyType.ADMIRAL_BOSS -> {
                    score += 1200
                    awardKill(350, 250)
                }
                EnemyType.GALLEON -> {
                    score += 300
                    awardKill(Progression.GOLD_GALLEON, Progression.XP_GALLEON)
                }
                EnemyType.MORTAR_FRIGATE -> {
                    score += 220
                    awardKill(65, 50)
                }
                EnemyType.FIRESHIP -> {
                    score += 130
                    awardKill(35, 25)
                }
                EnemyType.SLOOP -> {
                    score += 150
                    awardKill(Progression.GOLD_SLOOP, Progression.XP_SLOOP)
                }
            }
            sinkingWrecks.add(SinkingWreck(e.type, e.x, e.z, e.yaw, rollDir = if (e.id % 2 == 0) 1f else -1f))
            spawnExplosion(e.x, 1.2f, e.z, 18)
            spawnSplash(e.x, e.z, 10)
            maybeDropLoot(e.x, e.z)
            cameraShake = (cameraShake + 0.55f).coerceAtMost(1.0f)
            sound?.playExplosion()
        }
    }

    private fun damageTower(t: CoastalTower, amount: Float) {
        if (t.hp <= 0f) return
        t.hp -= amount
        t.hitFlash = 1f
        spawnExplosion(t.x, t.baseY + 2.2f, t.z, 5)
        if (t.hp <= 0f) {
            score += 250
            awardKill(Progression.GOLD_TOWER, Progression.XP_TOWER)
            spawnExplosion(t.x, t.baseY + 2.0f, t.z, 20)
            cameraShake = (cameraShake + 0.6f).coerceAtMost(1.0f)
            sound?.playExplosion()
        }
    }

    private fun damageMonster(m: SeaMonster, amount: Float) {
        if (m.hp <= 0f) return
        m.hp -= amount
        m.hitFlash = 1f
        spawnExplosion(m.x, 1.5f, m.z, 6)
        if (m.hp <= 0f) {
            score += if (m.type == MonsterType.KRAKEN) 500 else 350
            if (m.type == MonsterType.KRAKEN) awardKill(Progression.GOLD_KRAKEN, Progression.XP_KRAKEN)
            else awardKill(Progression.GOLD_SERPENT, Progression.XP_SERPENT)
            spawnExplosion(m.x, 1.5f, m.z, 22)
            spawnSplash(m.x, m.z, 16)
            pickups.add(Pickup(m.x, m.z, PickupType.REPAIR))
            cameraShake = (cameraShake + 0.8f).coerceAtMost(1.0f)
            sound?.playExplosion()
        }
    }

    private fun damagePlayer(amount: Float) {
        player.hp = (player.hp - amount).coerceAtLeast(0f)
        player.hitFlash = 1f
        cameraShake = (cameraShake + 0.45f).coerceAtMost(1.0f)
        spawnExplosion(player.x, 1.1f, player.z, 6)
        if (player.hp <= 0f) {
            phase = GamePhase.GAME_OVER
            spawnExplosion(player.x, 1.2f, player.z, 24)
            sound?.playExplosion()
        }
    }

    fun awardKill(gold: Int, xp: Int) {
        val mult = player.rewardMult
        player.gold += (gold * mult).toInt()
        player.xp += (xp * mult).toInt()
        while (player.xp >= Progression.xpForNext(player.level)) {
            player.xp -= Progression.xpForNext(player.level)
            player.level++
            pendingLevelUps++
        }
    }

    private fun openSkillChoice() {
        val pool = Skill.entries.filter { player.rank(it) < it.maxRank }.shuffled(rng)
        skillChoices.clear()
        skillChoices.addAll(pool.take(3))
        if (skillChoices.isEmpty()) {
            pendingLevelUps = 0
            return
        }
        phase = GamePhase.LEVEL_UP
    }

    fun chooseSkill(index: Int) {
        if (phase != GamePhase.LEVEL_UP) return
        val skill = skillChoices.getOrNull(index) ?: return
        applySkill(skill)
        pendingLevelUps = (pendingLevelUps - 1).coerceAtLeast(0)
        skillChoices.clear()
        showBanner("${skill.labelPt} NV ${player.rank(skill)}", 1.6f)
        if (pendingLevelUps > 0) openSkillChoice() else phase = GamePhase.PLAYING
        sound?.playPickup()
    }

    fun applySkill(skill: Skill) {
        if (player.rank(skill) >= skill.maxRank) return
        player.skillRanks[skill.ordinal]++
        if (skill == Skill.HULL) {
            player.maxHp += 25f
            player.hp = (player.hp + player.maxHp * 0.30f).coerceAtMost(player.maxHp)
        }
    }

    private fun maybeDropLoot(x: Float, z: Float) {
        if (rng.nextFloat() < 0.65f) {
            val bag = listOf(
                PickupType.REPAIR, PickupType.REPAIR, PickupType.REPAIR,
                PickupType.FLAME_AMMO, PickupType.FLAME_AMMO, PickupType.FLAME_AMMO,
                PickupType.MINE_AMMO, PickupType.MINE_AMMO,
                PickupType.LIGHTNING_AMMO,
                PickupType.TREASURE, PickupType.TREASURE, PickupType.TREASURE
            )
            pickups.add(Pickup(x, z, bag[rng.nextInt(bag.size)]))
        }
    }

    internal fun computeObbPush(
        cx: Float, cz: Float, radius: Float,
        bx: Float, bz: Float, halfW: Float, halfL: Float, yaw: Float
    ): Pair<Float, Float>? {
        val c = cos(yaw)
        val s = sin(yaw)
        val dx = cx - bx
        val dz = cz - bz
        val lx = dx * c - dz * s
        val lz = dx * s + dz * c

        val clampedX = Math3D.clamp(lx, -halfW, halfW)
        val clampedZ = Math3D.clamp(lz, -halfL, halfL)
        val diffX = lx - clampedX
        val diffZ = lz - clampedZ
        val distSq = diffX * diffX + diffZ * diffZ
        if (distSq >= radius * radius) return null

        val localPushX: Float
        val localPushZ: Float
        if (distSq > 1e-6f) {
            val d = kotlin.math.sqrt(distSq)
            val overlap = radius - d
            localPushX = (diffX / d) * overlap
            localPushZ = (diffZ / d) * overlap
        } else {
            val penX = halfW - abs(lx) + radius
            val penZ = halfL - abs(lz) + radius
            if (penX < penZ) {
                localPushX = if (lx >= 0f) penX else -penX
                localPushZ = 0f
            } else {
                localPushX = 0f
                localPushZ = if (lz >= 0f) penZ else -penZ
            }
        }
        val wx = localPushX * c + localPushZ * s
        val wz = -localPushX * s + localPushZ * c
        return wx to wz
    }

    private inline fun resolveWorldCollision(
        radius: Float,
        x: Float,
        z: Float,
        apply: (Float, Float, Boolean) -> Unit
    ) {
        var nx = Math3D.clamp(x, -arenaHalfX + radius, arenaHalfX - radius)
        var nz = Math3D.clamp(z, arenaMinZ + radius, arenaMaxZ - radius)
        var hit = (nx != x || nz != z)

        // EndFortress solid stone citadel body (leaving the wooden dock apron clear to pull alongside!)
        val fortPush = computeObbPush(
            nx, nz, radius,
            endFortress.x, endFortress.z + 2f,
            endFortress.width * 0.5f, 6.5f, 0f
        )
        if (fortPush != null) {
            nx += fortPush.first
            nz += fortPush.second
            hit = true
        }

        // Islands
        for (isl in islands) {
            val dx = nx - isl.x
            val dz = nz - isl.z
            val d = hypot(dx, dz)
            val minDist = isl.radius + radius
            if (d < minDist) {
                val push = if (d > 0.001f) minDist / d else 1f
                nx = isl.x + dx * push
                nz = isl.z + dz * push
                hit = true
            }
        }

        // Coastal Tower sea bastions
        for (t in towers) {
            if (t.hp <= 0f) continue
            val dx = nx - t.x
            val dz = nz - t.z
            val d = hypot(dx, dz)
            val minDist = t.radius * 0.8f + radius
            if (d < minDist) {
                val push = if (d > 0.001f) minDist / d else 1f
                nx = t.x + dx * push
                nz = t.z + dz * push
                hit = true
            }
        }

        // Oriented seawalls, piers, coastal cliffs & glacial ridges
        for (w in walls) {
            val push = computeObbPush(nx, nz, radius, w.x, w.z, w.halfW, w.halfL, w.yaw)
            if (push != null) {
                nx += push.first
                nz += push.second
                hit = true
            }
        }

        // Destructible timber barricades
        for (b in barricades) {
            if (b.hp <= 0f) continue
            val push = computeObbPush(nx, nz, radius, b.x, b.z, b.halfW, b.halfL, b.yaw)
            if (push != null) {
                nx += push.first
                nz += push.second
                hit = true
            }
        }

        // Bridge / Sea-arch pillars only (center span is open so ships sail underneath!)
        for (arch in arches) {
            val c = cos(arch.yaw)
            val s = sin(arch.yaw)
            for (sign in listOf(-1f, 1f)) {
                val px = arch.x + sign * arch.spanHalf * c
                val pz = arch.z - sign * arch.spanHalf * s
                val dx = nx - px
                val dz = nz - pz
                val d = hypot(dx, dz)
                val minDist = arch.pillarRadius + radius
                if (d < minDist) {
                    val push = if (d > 0.001f) minDist / d else 1f
                    nx = px + dx * push
                    nz = pz + dz * push
                    hit = true
                }
            }
        }

        // Solid water landmarks (e.g., shipwrecks jutting out of open sea)
        for (lm in landmarks) {
            if (lm.solidRadius <= 0f) continue
            val dx = nx - lm.x
            val dz = nz - lm.z
            val d = hypot(dx, dz)
            val minDist = lm.solidRadius + radius
            if (d < minDist) {
                val push = if (d > 0.001f) minDist / d else 1f
                nx = lm.x + dx * push
                nz = lm.z + dz * push
                hit = true
            }
        }

        apply(nx, nz, hit)
    }

    private fun spawnExplosion(x: Float, y: Float, z: Float, count: Int) {
        for (i in 0 until count) {
            val col = if (i % 3 == 0) Vec3(1.0f, 0.85f, 0.25f)
            else if (i % 3 == 1) Vec3(0.95f, 0.35f, 0.12f)
            else Vec3(0.32f, 0.28f, 0.25f)
            spawnParticle(
                x, y, z,
                (rng.nextFloat() - 0.5f) * 10f,
                3f + rng.nextFloat() * 7f,
                (rng.nextFloat() - 0.5f) * 10f,
                0.45f + rng.nextFloat() * 0.45f,
                col,
                0.45f + rng.nextFloat() * 0.45f,
                gravity = 11f
            )
        }
    }

    private fun spawnSplash(x: Float, z: Float, count: Int) {
        for (i in 0 until count) {
            spawnParticle(
                x, 0.3f, z,
                (rng.nextFloat() - 0.5f) * 7f,
                3.5f + rng.nextFloat() * 5.5f,
                (rng.nextFloat() - 0.5f) * 7f,
                0.38f + rng.nextFloat() * 0.32f,
                Vec3(0.82f, 0.94f, 1.0f),
                0.45f + rng.nextFloat() * 0.35f,
                gravity = 13f
            )
        }
    }

    private fun spawnParticle(
        x: Float, y: Float, z: Float,
        vx: Float, vy: Float, vz: Float,
        size: Float, color: Vec3, life: Float, gravity: Float
    ) {
        if (particles.size > 260) return
        particles.add(Particle(x, y, z, vx, vy, vz, size, color, life, life, gravity))
    }

    fun buildHudSnapshot(): HudSnapshot {
        val blips = ArrayList<MinimapBlip>(
            islands.size + enemies.size + towers.size + monsters.size + pickups.size + powderKegs.size + whirlpools.size
        )
        for (isl in islands) blips.add(MinimapBlip(isl.x, isl.z, 0, isl.radius))
        for (w in whirlpools) blips.add(MinimapBlip(w.x, w.z, 7, w.outerRadius))
        for (k in powderKegs) blips.add(MinimapBlip(k.x, k.z, 6))
        for (e in enemies) blips.add(MinimapBlip(e.x, e.z, 1))
        for (t in towers) blips.add(MinimapBlip(t.x, t.z, 2))
        for (m in monsters) blips.add(MinimapBlip(m.x, m.z, 3))
        for (p in pickups) {
            blips.add(MinimapBlip(p.x, p.z, if (p.type == PickupType.TREASURE) 5 else 4))
        }

        val boxes = ArrayList<MinimapBox>(walls.size + arches.size + barricades.size)
        for (w in walls) {
            val k = when (w.style) {
                WallStyle.WOOD_PIER -> 1
                WallStyle.ICE_RIDGE, WallStyle.VOLCANIC_WALL -> 2
                else -> 0
            }
            boxes.add(MinimapBox(w.x, w.z, w.halfW, w.halfL, w.yaw, k))
        }
        for (a in arches) {
            boxes.add(MinimapBox(a.x, a.z, a.spanHalf, 2.2f, a.yaw, 3))
        }
        for (b in barricades) {
            boxes.add(MinimapBox(b.x, b.z, b.halfW, b.halfL, b.yaw, 4))
        }

        val boss = enemies.firstOrNull {
            it.type == EnemyType.ADMIRAL_BOSS && it.hp > 0f && (activeBarrierZ == null || it.z <= activeBarrierZ!!)
        }

        val battleSnap = fortressBattle?.let { b ->
            BattleHudSnapshot(
                fortressName = b.fortressName,
                turnPhase = b.turnPhase,
                turnNumber = b.turnNumber,
                activeCrewIndex = b.activeCrewIndex,
                selectedTargetIndex = b.selectedTargetIndex,
                combatLog = b.combatLog,
                crew = crew.mapIndexed { idx, c ->
                    CrewHudInfo(
                        id = c.id, name = c.name, role = c.role,
                        hp = c.hp, maxHp = c.maxHp, atk = c.atk, def = c.def,
                        energy = c.energy, maxEnergy = c.maxEnergy,
                        guarding = c.guarding, acted = c.actedThisTurn,
                        isActive = (b.turnPhase == BattleTurnPhase.PLAYER_INPUT && idx == b.activeCrewIndex)
                    )
                },
                enemies = b.enemies.mapIndexed { idx, e ->
                    EnemyHudInfo(
                        id = e.id, name = e.name, archetype = e.archetype,
                        hp = e.hp, maxHp = e.maxHp,
                        stunned = e.stunnedTurns > 0,
                        isSelected = (idx == b.selectedTargetIndex)
                    )
                }
            )
        }

        val portSnap = portState?.let { p ->
            PortHudSnapshot(
                completedLevel = p.completedLevel,
                nextLevel = (p.completedLevel + 1).coerceAtMost(LevelGenerator.TOTAL_LEVELS),
                crewCount = crew.size,
                crewMax = CrewFactory.MAX_CREW_SIZE,
                crewTrainCost = p.crewTrainCost,
                crewTrainCount = p.crewTrainCount,
                recruits = p.recruits.map { r ->
                    RecruitOfferHud(
                        name = r.name, role = r.role,
                        maxHp = r.maxHp, atk = r.atk, def = r.def,
                        cost = r.cost, purchased = r.purchased
                    )
                },
                shipUpgrades = p.shipUpgrades.map { u ->
                    ShipUpgradeOfferHud(
                        skill = u.skill,
                        currentRank = player.rank(u.skill),
                        maxRank = u.skill.maxRank,
                        cost = u.cost,
                        purchased = u.purchased
                    )
                }
            )
        }

        return HudSnapshot(
            phase = phase,
            levelIndex = levelIndex,
            totalLevels = LevelGenerator.TOTAL_LEVELS,
            levelName = levelName,
            biome = biome,
            biomeName = biome.labelPt,
            objectiveText = currentObjectiveText(),
            bossName = if (boss != null) bossName else "",
            bossHp = boss?.hp ?: 0f,
            bossMaxHp = boss?.maxHp ?: 0f,
            hp = player.hp,
            maxHp = player.maxHp,
            score = score,
            enemiesRemaining = enemies.size + towers.size + monsters.size,
            selectedWeapon = player.selectedWeapon,
            flameAmmo = player.flameAmmo,
            mineAmmo = player.mineAmmo,
            lightningAmmo = player.lightningAmmo,
            gold = player.gold,
            xp = player.xp,
            xpNext = Progression.xpForNext(player.level),
            playerLevel = player.level,
            shipClass = player.shipClass,
            skillChoices = skillChoices.map { SkillChoiceInfo(it.labelPt, it.descPt, player.rank(it), it.maxRank) },
            playerX = player.x,
            playerZ = player.z,
            playerYaw = player.yaw,
            arenaHalfSize = arenaHalfSize,
            arenaHalfX = arenaHalfX,
            arenaMinZ = arenaMinZ,
            arenaMaxZ = arenaMaxZ,
            fortressX = endFortress.x,
            fortressZ = endFortress.z,
            fortressName = endFortress.name,
            fortressUnlocked = fortressUnlocked,
            currentSection = currentSection + 1,
            totalSections = totalSections,
            sectionThreatsRemaining = countSectionThreats(),
            activeBarrierZ = activeBarrierZ,
            dockProgress = dockProgress,
            crewCount = crew.size,
            crewMax = CrewFactory.MAX_CREW_SIZE,
            battle = battleSnap,
            port = portSnap,
            blips = blips,
            minimapBoxes = boxes,
            statusBanner = statusBanner,
            statusBannerTimer = statusBannerTimer,
            worldTime = worldTime
        )
    }
}
