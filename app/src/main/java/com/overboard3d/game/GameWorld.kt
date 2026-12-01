package com.overboard3d.game

import com.overboard3d.engine.Math3D
import com.overboard3d.engine.SoundEngine
import com.overboard3d.engine.Vec3
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure simulation of the Overboard 3D game world.
 * Runs on fixed/clamped delta steps and has no OpenGL dependencies so it can be unit-tested.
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
    var arenaHalfSize: Float = 110f
    var score: Int = 0
    var worldTime: Float = 0f
    var cameraShake: Float = 0f
    var levelTransitionTimer: Float = 0f
    var statusBanner: String = ""
    var statusBannerTimer: Float = 0f

    val player = PlayerShip()
    val islands = ArrayList<Island>()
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

    init {
        loadLevel(1, resetScore = true, targetPhase = GamePhase.TITLE)
    }

    fun startNewGame() {
        loadLevel(1, resetScore = true, targetPhase = GamePhase.PLAYING)
        showBanner("NÍVEL 1: $levelName", 2.5f)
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
        arenaHalfSize = spec.arenaHalfSize
        phase = targetPhase
        if (resetScore) {
            score = 0
            player.flameAmmo = 85
            player.mineAmmo = 10
            player.lightningAmmo = 5
            player.gold = 0
            player.xp = 0
            player.level = 1
            player.skillRanks.fill(0)
            player.maxHp = 100f
            pendingLevelUps = 0
            skillChoices.clear()
        } else {
            // Refill partial supplies between levels
            player.flameAmmo = (player.flameAmmo + 35).coerceAtMost(120)
            player.mineAmmo = (player.mineAmmo + 4).coerceAtMost(18)
            player.lightningAmmo = (player.lightningAmmo + 1).coerceAtMost(8)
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
        towers.clear(); towers.addAll(spec.towers)
        enemies.clear(); enemies.addAll(spec.enemies)
        monsters.clear(); monsters.addAll(spec.monsters)
        pickups.clear(); pickups.addAll(spec.pickups)
        projectiles.clear()
        mines.clear()
        lightningArcs.clear()
        particles.clear()
        cameraShake = 0f
    }

    fun showBanner(text: String, duration: Float = 2.0f) {
        statusBanner = text
        statusBannerTimer = duration
    }

    fun step(rawDt: Float, input: InputState) {
        val dt = Math3D.clamp(rawDt, 0f, 0.05f)
        worldTime += dt
        if (cameraShake > 0f) cameraShake = (cameraShake - dt * 2.8f).coerceAtLeast(0f)
        if (statusBannerTimer > 0f) statusBannerTimer = (statusBannerTimer - dt).coerceAtLeast(0f)

        if (phase == GamePhase.TITLE) {
            // Gentle idle camera/world animation on title screen
            updateMonsters(dt, passive = true)
            updateParticles(dt)
            return
        }

        if (phase == GamePhase.LEVEL_CLEAR) {
            levelTransitionTimer -= dt
            updateParticles(dt)
            if (levelTransitionTimer <= 0f) {
                if (levelIndex < LevelGenerator.TOTAL_LEVELS) {
                    loadLevel(levelIndex + 1, resetScore = false, targetPhase = GamePhase.PLAYING)
                    showBanner("NÍVEL $levelIndex: $levelName", 2.5f)
                } else {
                    phase = GamePhase.VICTORY
                }
            }
            return
        }

        if (phase != GamePhase.PLAYING) {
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
        updateProjectiles(dt)
        updateMines(dt)
        updateLightningArcs(dt)
        updatePickups(dt)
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

        // Check victory / level clear
        if (phase == GamePhase.PLAYING && isMissionComplete()) {
            phase = GamePhase.LEVEL_CLEAR
            levelTransitionTimer = 2.6f
            score += 500 * levelIndex
            showBanner(
                if (levelIndex < LevelGenerator.TOTAL_LEVELS) "MISSÃO CONCLUÍDA!" else "VITÓRIA DOS MARES!",
                2.5f
            )
            sound?.playPickup()
        }
    }

    fun isMissionComplete(): Boolean {
        val allCleared = enemies.isEmpty() && towers.isEmpty() && monsters.isEmpty()
        return when (missionType) {
            MissionType.TREASURE_HUNT -> treasuresCollected >= missionTarget || allCleared
            MissionType.DESTROY_FORTS -> towers.isEmpty()
            MissionType.SURVIVE_WAVES -> survivalTimer <= 0f
            MissionType.BOSS_HUNT -> enemies.none { it.type == EnemyType.ADMIRAL_BOSS }
        }
    }

    fun currentObjectiveText(): String = when (missionType) {
        MissionType.TREASURE_HUNT -> "TESOUROS: $treasuresCollected / $missionTarget"
        MissionType.DESTROY_FORTS -> "FORTALEZAS: ${towers.size} RESTANTES"
        MissionType.SURVIVE_WAVES -> "SOBREVIVER: ${survivalTimer.toInt()}s"
        MissionType.BOSS_HUNT -> if (enemies.any { it.type == EnemyType.ADMIRAL_BOSS }) {
            "DERROTAR O ALMIRANTE"
        } else {
            "ALMIRANTE DERROTADO!"
        }
    }

    private fun spawnReinforcementWave() {
        val edge = arenaHalfSize - 14f
        val types = listOf(EnemyType.FIRESHIP, EnemyType.SLOOP, EnemyType.MORTAR_FRIGATE)
        for (i in 0 until 2) {
            val angle = rng.nextFloat() * 6.28318f
            val sx = Math3D.clamp(player.x + cos(angle) * 52f, -edge, edge)
            val sz = Math3D.clamp(player.z + sin(angle) * 52f, -edge, edge)
            val type = types[rng.nextInt(types.size)]
            val hp = when (type) {
                EnemyType.FIRESHIP -> 35f
                EnemyType.MORTAR_FRIGATE -> 85f
                else -> 50f
            }
            enemies.add(EnemyShip(nextDynamicId++, type, sx, sz, angle + 3.14f, hp = hp, maxHp = hp))
        }
        showBanner("VAGA INIMIGA A CAMINHO!", 1.8f)
    }

    private fun updatePlayer(dt: Float, input: InputState) {
        player.portCooldown = (player.portCooldown - dt).coerceAtLeast(0f)
        player.starboardCooldown = (player.starboardCooldown - dt).coerceAtLeast(0f)
        player.specialCooldown = (player.specialCooldown - dt).coerceAtLeast(0f)
        player.hitFlash = (player.hitFlash - dt * 3.5f).coerceAtLeast(0f)
        flameSfxTimer = (flameSfxTimer - dt).coerceAtLeast(0f)

        // Virtual joystick steering: pushing stick turns ship smoothly toward desired direction
        // Note: screen up = +Z in world space (camera looks from -Z toward +Z), screen right = -X or +X
        // With camera at (px, py, pz - dist) looking at (px, 0, pz): +Z is UP on screen, -X is RIGHT on screen!
        // Let's keep world +X = RIGHT on screen by placing camera at (px, py, pz + dist) looking toward -Z, OR
        // let's map joyX directly: if camera is at (px, 24, pz - 18) looking at (px, 0, pz + 2), then:
        // forward (+Z) is UP on screen, and (-X) is RIGHT on screen.
        // So desired world vector for screen (joyX, joyY) where joyY = +1 is UP and joyX = +1 is RIGHT:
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

        // Keep inside arena and outside islands
        resolveArenaAndIslandCollision(player.radius, player.x, player.z) { nx, nz, collided ->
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

        // Fire Port (Left) Broadside
        if (input.firePort && player.portCooldown <= 0f) {
            fireBroadside(isStarboard = false)
            player.portCooldown = 0.52f * player.reloadMult
        }
        // Fire Starboard (Right) Broadside
        if (input.fireStarboard && player.starboardCooldown <= 0f) {
            fireBroadside(isStarboard = true)
            player.starboardCooldown = 0.52f * player.reloadMult
        }
        // Fire Special Weapon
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

        // 3 cannonballs along the ship's hull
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
            // Cannon smoke puff
            spawnParticle(
                sx, 1.0f, sz,
                sideX * 4f, 1.8f, sideZ * 4f,
                0.65f, Vec3(0.88f, 0.86f, 0.80f), 0.38f, gravity = -0.8f
            )
        }
        // Recoil roll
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
        val hitEnemyIds = HashSet<Int>()
        var hits = 0

        for (bounce in 0 until chains) {
            val falloff = Math.pow(Progression.LIGHTNING_FALLOFF.toDouble(), bounce.toDouble()).toFloat()
            val dmg = Progression.LIGHTNING_DAMAGE * dmgMult * falloff
            var bestDist = if (bounce == 0) Progression.LIGHTNING_RANGE else Progression.LIGHTNING_BOUNCE_RANGE
            var targetX = 0f
            var targetZ = 0f
            var applyHit: (() -> Unit)? = null

            for (e in enemies) {
                if (e.id in hitEnemyIds) continue
                val d = Math3D.distanceXZ(originX, originZ, e.x, e.z)
                if (d < bestDist) {
                    bestDist = d; targetX = e.x; targetZ = e.z
                    applyHit = { hitEnemyIds.add(e.id); damageEnemy(e, dmg) }
                }
            }
            for (t in towers) {
                if (t.id in hitEnemyIds) continue
                val d = Math3D.distanceXZ(originX, originZ, t.x, t.z)
                if (d < bestDist) {
                    bestDist = d; targetX = t.x; targetZ = t.z
                    applyHit = { hitEnemyIds.add(t.id); damageTower(t, dmg) }
                }
            }
            for (m in monsters) {
                if (m.id in hitEnemyIds) continue
                val d = Math3D.distanceXZ(originX, originZ, m.x, m.z)
                if (d < bestDist) {
                    bestDist = d; targetX = m.x; targetZ = m.z
                    applyHit = { hitEnemyIds.add(m.id); damageMonster(m, dmg) }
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
            // Crackling discharge ahead of the bow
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
            e.fireCooldown -= dt
            e.aiTimer -= dt
            if (e.aiTimer <= 0f) {
                e.aiTimer = 2.5f + rng.nextFloat() * 2.0f
                if (rng.nextFloat() < 0.4f) e.strafeDir = -e.strafeDir
            }

            val distToPlayer = Math3D.distanceXZ(e.x, e.z, player.x, player.z)
            val angleToPlayer = Math3D.angleXZ(e.x, e.z, player.x, player.z)

            // Desired heading based on enemy archetype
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

            // Island avoidance
            for (isl in islands) {
                val d = Math3D.distanceXZ(e.x, e.z, isl.x, isl.z)
                if (d < isl.radius + 7f) {
                    desiredYaw = Math3D.angleXZ(isl.x, isl.z, e.x, e.z)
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

            resolveArenaAndIslandCollision(e.radius, e.x, e.z) { nx, nz, _ ->
                e.x = nx; e.z = nz
            }

            // Fireship kamikaze ramming blast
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

            // Fire cannons / mortars if within range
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
            t.fireCooldown -= dt

            val dist = Math3D.distanceXZ(t.x, t.z, player.x, player.z)
            val targetAngle = Math3D.angleXZ(t.x, t.z, player.x, player.z)
            val diff = Math3D.angleDiff(t.turretYaw, targetAngle)
            t.turretYaw = Math3D.wrapAngle(t.turretYaw + Math3D.clamp(diff, -1.8f * dt, 1.8f * dt))

            if (dist < 32f && abs(diff) < 0.25f && t.fireCooldown <= 0f) {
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

            m.attackCooldown -= dt
            val dist = Math3D.distanceXZ(m.x, m.z, player.x, player.z)
            val angleToPlayer = Math3D.angleXZ(m.x, m.z, player.x, player.z)

            if (m.type == MonsterType.KRAKEN) {
                // Kraken slowly stalks player and attacks with tentacle slam + water boulders
                m.yaw = Math3D.wrapAngle(m.yaw + Math3D.clamp(Math3D.angleDiff(m.yaw, angleToPlayer), -1.2f * dt, 1.2f * dt))
                if (dist > 7.5f && dist < 38f) {
                    m.x += Math3D.forwardX(m.yaw) * 3.2f * dt
                    m.z += Math3D.forwardZ(m.yaw) * 3.2f * dt
                    resolveArenaAndIslandCollision(m.radius, m.x, m.z) { nx, nz, _ -> m.x = nx; m.z = nz }
                }
                if (dist < 6.2f && m.attackCooldown <= 0f) {
                    // Tentacle slam!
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
                // Sea Serpent weaves in an S-curve toward the player
                val weave = sin(m.animPhase * 0.9f) * 0.75f
                val targetYaw = Math3D.wrapAngle(angleToPlayer + weave)
                m.yaw = Math3D.wrapAngle(m.yaw + Math3D.clamp(Math3D.angleDiff(m.yaw, targetYaw), -2.4f * dt, 2.4f * dt))
                val spd = 8.4f
                m.x += Math3D.forwardX(m.yaw) * spd * dt
                m.z += Math3D.forwardZ(m.yaw) * spd * dt
                resolveArenaAndIslandCollision(m.radius, m.x, m.z) { nx, nz, _ -> m.x = nx; m.z = nz }

                // Update trailing body segments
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

            if (p.life <= 0f || abs(p.x) > arenaHalfSize + 10f || abs(p.z) > arenaHalfSize + 10f) {
                iter.remove()
                continue
            }

            // Water splash if cannonball drops below surface
            if (!p.isFlame && p.y <= 0f) {
                spawnSplash(p.x, p.z, 4)
                iter.remove()
                continue
            }

            // Hit islands (unless aiming at a tower on that island)
            var hitSolid = false
            if (p.fromPlayer) {
                for (t in towers) {
                    if (t.hp > 0f && Math3D.distanceXZ(p.x, p.z, t.x, t.z) < t.radius + p.radius) {
                        damageTower(t, p.damage)
                        hitSolid = true
                        break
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
            } else {
                if (Math3D.distanceXZ(p.x, p.z, player.x, player.z) < player.radius + p.radius) {
                    damagePlayer(p.damage)
                    hitSolid = true
                }
            }

            if (!hitSolid && !p.isFlame) {
                for (isl in islands) {
                    if (Math3D.distanceXZ(p.x, p.z, isl.x, isl.z) < isl.radius * 0.85f && p.y < isl.heightScale * 1.4f) {
                        spawnExplosion(p.x, p.y, p.z, 4)
                        hitSolid = true
                        break
                    }
                }
            }

            if (hitSolid) {
                iter.remove()
            }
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
            spawnExplosion(e.x, 1.2f, e.z, 18)
            spawnSplash(e.x, e.z, 10)
            maybeDropLoot(e.x, e.z)
            cameraShake = (cameraShake + 0.55f).coerceAtMost(1.0f)
            sound?.playExplosion()
        }
    }

    private fun damageTower(t: CoastalTower, amount: Float) {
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

    /** Grants gold and XP (scaled by the Scavenger skill) and queues level-ups. */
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
        showBanner(" NV ", 1.6f)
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
            // Weighted drops: lightning ammo is deliberately rare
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

    private inline fun resolveArenaAndIslandCollision(
        radius: Float,
        x: Float,
        z: Float,
        apply: (Float, Float, Boolean) -> Unit
    ) {
        var nx = Math3D.clamp(x, -arenaHalfSize + radius, arenaHalfSize - radius)
        var nz = Math3D.clamp(z, -arenaHalfSize + radius, arenaHalfSize - radius)
        var hit = (nx != x || nz != z)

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
        val blips = ArrayList<MinimapBlip>(islands.size + enemies.size + towers.size + monsters.size + pickups.size)
        for (isl in islands) blips.add(MinimapBlip(isl.x, isl.z, 0))
        for (e in enemies) blips.add(MinimapBlip(e.x, e.z, 1))
        for (t in towers) blips.add(MinimapBlip(t.x, t.z, 2))
        for (m in monsters) blips.add(MinimapBlip(m.x, m.z, 3))
        for (p in pickups) blips.add(MinimapBlip(p.x, p.z, 4))

        val boss = enemies.firstOrNull { it.type == EnemyType.ADMIRAL_BOSS }

        return HudSnapshot(
            phase = phase,
            levelIndex = levelIndex,
            totalLevels = LevelGenerator.TOTAL_LEVELS,
            levelName = levelName,
            biomeName = biome.labelPt,
            objectiveText = currentObjectiveText(),
            bossName = if (boss != null) "NAVIO-ALMIRANTE" else "",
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
            skillChoices = skillChoices.map { SkillChoiceInfo(it.labelPt, it.descPt, player.rank(it), it.maxRank) },
            playerX = player.x,
            playerZ = player.z,
            playerYaw = player.yaw,
            arenaHalfSize = arenaHalfSize,
            blips = blips,
            statusBanner = statusBanner,
            statusBannerTimer = statusBannerTimer
        )
    }
}
