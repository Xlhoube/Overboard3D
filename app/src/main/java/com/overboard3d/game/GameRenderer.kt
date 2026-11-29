package com.overboard3d.game

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.overboard3d.engine.Math3D
import com.overboard3d.engine.Mesh
import com.overboard3d.engine.MeshFactory
import com.overboard3d.engine.Ps1Shader
import com.overboard3d.engine.Vec3
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * OpenGL ES 3.0 renderer recreating Overboard!'s 3D top-down PS1 aesthetic.
 */
class GameRenderer(
    private val world: GameWorld,
    private val input: InputState,
    private val onHudUpdated: (HudSnapshot) -> Unit
) : GLSurfaceView.Renderer {

    private lateinit var solidShader: Ps1Shader
    private lateinit var waterShader: Ps1Shader

    // Reusable low-poly 3D meshes
    private lateinit var waterMesh: Mesh
    private lateinit var playerShipMesh: Mesh
    private lateinit var sloopMesh: Mesh
    private lateinit var galleonMesh: Mesh
    private lateinit var towerMesh: Mesh
    private lateinit var turretMesh: Mesh
    private lateinit var islandMeshes: List<Mesh>
    private lateinit var krakenHeadMesh: Mesh
    private lateinit var tentacleMesh: Mesh
    private lateinit var serpentHeadMesh: Mesh
    private lateinit var serpentBodyMesh: Mesh
    private lateinit var mineMesh: Mesh
    private lateinit var repairCrateMesh: Mesh
    private lateinit var ammoCrateMesh: Mesh
    private lateinit var treasureCrateMesh: Mesh
    private lateinit var cannonballMesh: Mesh
    private lateinit var flameMesh: Mesh
    private lateinit var venomMesh: Mesh
    private lateinit var particleMesh: Mesh

    // Matrices
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    // Uniform locations (solid)
    private var uSolidMvp = 0
    private var uSolidModel = 0
    private var uSolidSunDir = 0
    private var uSolidTint = 0
    private var uSolidFlash = 0
    private var uSolidSnapRes = 0
    private var uSolidFogColor = 0
    private var uSolidFogStart = 0
    private var uSolidFogEnd = 0
    private var uSolidAlpha = 0

    // Uniform locations (water)
    private var uWaterMvp = 0
    private var uWaterModel = 0
    private var uWaterTime = 0
    private var uWaterSnapRes = 0
    private var uWaterFogColor = 0
    private var uWaterFogStart = 0
    private var uWaterFogEnd = 0
    private var uWaterAlpha = 0

    private var lastFrameNanos = 0L
    private var hudAccum = 0f
    private var camX = 0f
    private var camZ = -34f
    private val rng = Random(97)

    // PS1 retro resolution snap grid (authentic jitter without hurting playability)
    private val snapResX = 360f
    private val snapResY = 240f
    private val fogR = 0.08f
    private val fogG = 0.25f
    private val fogB = 0.44f

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(fogR, fogG, fogB, 1.0f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        solidShader = Ps1Shader(Ps1Shader.SOLID_VERTEX, Ps1Shader.SOLID_FRAGMENT)
        waterShader = Ps1Shader(Ps1Shader.WATER_VERTEX, Ps1Shader.SOLID_FRAGMENT)
        cacheUniforms()
        buildAndUploadMeshes()

        camX = world.player.x
        camZ = world.player.z
        lastFrameNanos = System.nanoTime()
    }

    private fun cacheUniforms() {
        uSolidMvp = solidShader.uniformLocation("uMvp")
        uSolidModel = solidShader.uniformLocation("uModel")
        uSolidSunDir = solidShader.uniformLocation("uSunDir")
        uSolidTint = solidShader.uniformLocation("uTint")
        uSolidFlash = solidShader.uniformLocation("uFlash")
        uSolidSnapRes = solidShader.uniformLocation("uSnapRes")
        uSolidFogColor = solidShader.uniformLocation("uFogColor")
        uSolidFogStart = solidShader.uniformLocation("uFogStart")
        uSolidFogEnd = solidShader.uniformLocation("uFogEnd")
        uSolidAlpha = solidShader.uniformLocation("uAlpha")

        uWaterMvp = waterShader.uniformLocation("uMvp")
        uWaterModel = waterShader.uniformLocation("uModel")
        uWaterTime = waterShader.uniformLocation("uTime")
        uWaterSnapRes = waterShader.uniformLocation("uSnapRes")
        uWaterFogColor = waterShader.uniformLocation("uFogColor")
        uWaterFogStart = waterShader.uniformLocation("uFogStart")
        uWaterFogEnd = waterShader.uniformLocation("uFogEnd")
        uWaterAlpha = waterShader.uniformLocation("uAlpha")
    }

    private fun buildAndUploadMeshes() {
        waterMesh = MeshFactory.createWaterGrid(110f, 52).also { it.upload() }
        playerShipMesh = MeshFactory.createPirateShip(
            hullColor = Vec3(0.56f, 0.30f, 0.14f),
            deckColor = Vec3(0.76f, 0.56f, 0.32f),
            sailColor = Vec3(0.95f, 0.92f, 0.84f),
            flagColor = Vec3(0.88f, 0.18f, 0.16f),
            scale = 1.0f
        ).also { it.upload() }

        sloopMesh = MeshFactory.createPirateShip(
            hullColor = Vec3(0.30f, 0.22f, 0.20f),
            deckColor = Vec3(0.46f, 0.35f, 0.28f),
            sailColor = Vec3(0.86f, 0.24f, 0.20f),
            flagColor = Vec3(0.12f, 0.12f, 0.14f),
            scale = 0.86f
        ).also { it.upload() }

        galleonMesh = MeshFactory.createPirateShip(
            hullColor = Vec3(0.24f, 0.16f, 0.26f),
            deckColor = Vec3(0.44f, 0.34f, 0.30f),
            sailColor = Vec3(0.18f, 0.18f, 0.22f),
            flagColor = Vec3(0.95f, 0.72f, 0.12f),
            scale = 1.32f
        ).also { it.upload() }

        towerMesh = MeshFactory.createCoastalTower().also { it.upload() }
        turretMesh = MeshFactory.createTowerTurret().also { it.upload() }
        islandMeshes = listOf(
            MeshFactory.createIsland(11).also { it.upload() },
            MeshFactory.createIsland(29).also { it.upload() },
            MeshFactory.createIsland(47).also { it.upload() }
        )

        krakenHeadMesh = MeshFactory.createKrakenHead().also { it.upload() }
        tentacleMesh = MeshFactory.createTentacle().also { it.upload() }
        serpentHeadMesh = MeshFactory.createSerpentSegment(isHead = true).also { it.upload() }
        serpentBodyMesh = MeshFactory.createSerpentSegment(isHead = false).also { it.upload() }

        mineMesh = MeshFactory.createSeaMine().also { it.upload() }
        repairCrateMesh = MeshFactory.createCrate(Vec3(0.20f, 0.75f, 0.30f), Vec3(0.95f, 0.95f, 0.95f)).also { it.upload() }
        ammoCrateMesh = MeshFactory.createCrate(Vec3(0.85f, 0.45f, 0.14f), Vec3(0.25f, 0.22f, 0.20f)).also { it.upload() }
        treasureCrateMesh = MeshFactory.createCrate(Vec3(0.96f, 0.78f, 0.16f), Vec3(0.54f, 0.30f, 0.12f)).also { it.upload() }

        cannonballMesh = MeshFactory.createCube(0.46f, Vec3(0.18f, 0.18f, 0.22f)).also { it.upload() }
        flameMesh = MeshFactory.createCube(0.76f, Vec3(1.0f, 0.48f, 0.08f)).also { it.upload() }
        venomMesh = MeshFactory.createCube(0.62f, Vec3(0.32f, 0.95f, 0.45f)).also { it.upload() }
        particleMesh = MeshFactory.createCube(1.0f, Vec3(1f, 1f, 1f)).also { it.upload() }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 48f, aspect, 1.0f, 160f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.05f)
        lastFrameNanos = now

        synchronized(world) {
            world.step(dt, input)
            renderScene(dt)
            hudAccum += dt
            if (hudAccum >= 0.05f) {
                hudAccum = 0f
                onHudUpdated(world.buildHudSnapshot())
            }
        }
    }

    private fun renderScene(dt: Float) {
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        // Smooth Overboard-style top-down angled camera
        if (world.phase == GamePhase.TITLE) {
            val orbit = world.worldTime * 0.25f
            Matrix.setLookAtM(
                viewMatrix, 0,
                sin(orbit) * 32f, 26f, cos(orbit) * 32f - 10f,
                0f, 0f, 0f,
                0f, 1f, 0f
            )
        } else {
            val targetX = world.player.x + Math3D.forwardX(world.player.yaw) * 2.5f
            val targetZ = world.player.z + Math3D.forwardZ(world.player.yaw) * 2.5f
            camX = Math3D.lerp(camX, targetX, (dt * 6f).coerceAtMost(1f))
            camZ = Math3D.lerp(camZ, targetZ, (dt * 6f).coerceAtMost(1f))

            val shakeX = (rng.nextFloat() - 0.5f) * world.cameraShake * 1.4f
            val shakeZ = (rng.nextFloat() - 0.5f) * world.cameraShake * 1.4f

            Matrix.setLookAtM(
                viewMatrix, 0,
                camX + shakeX, 27.5f, camZ - 18.5f + shakeZ,
                camX, 0f, camZ + 2.0f,
                0f, 1f, 0f
            )
        }
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        // 1. Animated PS1 ocean
        drawWater()

        // 2. Solid low-poly PS1 objects
        solidShader.use()
        GLES30.glUniform3f(uSolidSunDir, -0.45f, 0.82f, -0.35f)
        GLES30.glUniform2f(uSolidSnapRes, snapResX, snapResY)
        GLES30.glUniform3f(uSolidFogColor, fogR, fogG, fogB)
        GLES30.glUniform1f(uSolidFogStart, 52f)
        GLES30.glUniform1f(uSolidFogEnd, 118f)
        GLES30.glUniform1f(uSolidAlpha, 1.0f)

        // Islands
        for (isl in world.islands) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, isl.x, 0f, isl.z)
            Matrix.scaleM(modelMatrix, 0, isl.radius, isl.heightScale * 2.2f, isl.radius)
            drawSolid(islandMeshes[isl.meshVariant % islandMeshes.size], 0f)
        }

        // Coastal Cannon Towers
        for (t in world.towers) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, t.x, t.baseY, t.z)
            drawSolid(towerMesh, t.hitFlash)

            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, t.x, t.baseY + 2.9f, t.z)
            Matrix.rotateM(modelMatrix, 0, t.turretYaw * Math3D.RAD_TO_DEG, 0f, 1f, 0f)
            drawSolid(turretMesh, t.hitFlash)
        }

        // Player Pirate Ship
        if (world.phase != GamePhase.GAME_OVER) {
            val bob = sin(world.worldTime * 3.1f) * 0.16f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, world.player.x, bob, world.player.z)
            Matrix.rotateM(modelMatrix, 0, world.player.yaw * Math3D.RAD_TO_DEG, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, world.player.roll * Math3D.RAD_TO_DEG, 0f, 0f, 1f)
            drawSolid(playerShipMesh, world.player.hitFlash)
        }

        // Enemy Pirate Ships
        for (e in world.enemies) {
            val bob = sin(world.worldTime * 2.8f + e.id) * 0.16f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, e.x, bob, e.z)
            Matrix.rotateM(modelMatrix, 0, e.yaw * Math3D.RAD_TO_DEG, 0f, 1f, 0f)
            drawSolid(if (e.type == EnemyType.GALLEON) galleonMesh else sloopMesh, e.hitFlash)
        }

        // Sea Monsters (Kraken & Sea Serpent)
        for (m in world.monsters) {
            if (m.type == MonsterType.KRAKEN) {
                val bob = sin(m.animPhase) * 0.35f
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, m.x, bob, m.z)
                Matrix.rotateM(modelMatrix, 0, m.yaw * Math3D.RAD_TO_DEG, 0f, 1f, 0f)
                drawSolid(krakenHeadMesh, m.hitFlash)

                // 6 animated thrashing tentacles radiating around the Kraken
                for (i in 0 until 6) {
                    val baseAngle = m.yaw + (2.0 * PI * i / 6.0).toFloat()
                    val sway = sin(m.animPhase * 1.4f + i * 1.1f) * 26f
                    val tx = m.x + sin(baseAngle) * 2.4f
                    val tz = m.z + cos(baseAngle) * 2.4f
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, tx, -0.15f, tz)
                    Matrix.rotateM(modelMatrix, 0, baseAngle * Math3D.RAD_TO_DEG, 0f, 1f, 0f)
                    Matrix.rotateM(modelMatrix, 0, 22f + sway, 1f, 0f, 0f)
                    drawSolid(tentacleMesh, m.hitFlash)
                }
            } else {
                // Sea Serpent head + undulating body segments
                val headBob = sin(m.animPhase) * 0.35f
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, m.x, headBob, m.z)
                Matrix.rotateM(modelMatrix, 0, m.yaw * Math3D.RAD_TO_DEG, 0f, 1f, 0f)
                drawSolid(serpentHeadMesh, m.hitFlash)

                for (i in m.trailX.indices) {
                    val segBob = sin(m.animPhase - i * 0.75f) * 0.42f
                    val scale = 1.0f - i * 0.09f
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, m.trailX[i], segBob, m.trailZ[i])
                    Matrix.scaleM(modelMatrix, 0, scale, scale, scale)
                    drawSolid(serpentBodyMesh, m.hitFlash)
                }
            }
        }

        // Sea Mines
        for (mine in world.mines) {
            val bob = sin(world.worldTime * 3.5f + mine.x) * 0.14f
            val blink = if (sin(mine.blinkPhase) > 0.3f) 0.5f else 0f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, mine.x, bob, mine.z)
            Matrix.rotateM(modelMatrix, 0, world.worldTime * 28f, 0f, 1f, 0f)
            drawSolid(mineMesh, blink)
        }

        // Pickups / Crates
        for (pk in world.pickups) {
            val bob = sin(pk.bobPhase) * 0.22f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, pk.x, bob, pk.z)
            Matrix.rotateM(modelMatrix, 0, pk.bobPhase * 28f, 0f, 1f, 0f)
            val mesh = when (pk.type) {
                PickupType.REPAIR -> repairCrateMesh
                PickupType.TREASURE -> treasureCrateMesh
                else -> ammoCrateMesh
            }
            drawSolid(mesh, 0.1f)
        }

        // Projectiles
        for (p in world.projectiles) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, p.x, p.y, p.z)
            val mesh = when {
                p.isFlame -> flameMesh
                p.isVenom -> venomMesh
                else -> cannonballMesh
            }
            drawSolid(mesh, if (p.isFlame) 0.35f else 0f)
        }

        // Chain Lightning Bolts (segmented glowing arcs)
        for (arc in world.lightningArcs) {
            val segments = 6
            for (i in 0 until segments) {
                val t = (i + 0.5f) / segments
                val lx = Math3D.lerp(arc.x1, arc.x2, t) + (rng.nextFloat() - 0.5f) * 1.2f
                val lz = Math3D.lerp(arc.z1, arc.z2, t) + (rng.nextFloat() - 0.5f) * 1.2f
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, lx, 2.2f, lz)
                Matrix.scaleM(modelMatrix, 0, 0.45f, 0.45f, 1.8f)
                drawSolidTinted(particleMesh, Vec3(0.55f, 0.92f, 1.0f), 0.7f)
            }
        }

        // Particles (explosions, smoke, splashes, fire)
        for (pt in world.particles) {
            val frac = (pt.life / pt.maxLife).coerceIn(0f, 1f)
            val s = pt.size * (0.4f + frac * 0.6f)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, pt.x, pt.y, pt.z)
            Matrix.scaleM(modelMatrix, 0, s, s, s)
            drawSolidTinted(particleMesh, pt.color, 0.15f)
        }
    }

    private fun drawWater() {
        waterShader.use()
        Matrix.setIdentityM(modelMatrix, 0)
        // Follow player in quantized grid steps so water feels endless without sliding waves
        val snapX = (camX / 4f).toInt() * 4f
        val snapZ = (camZ / 4f).toInt() * 4f
        Matrix.translateM(modelMatrix, 0, snapX, 0f, snapZ)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES30.glUniformMatrix4fv(uWaterMvp, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(uWaterModel, 1, false, modelMatrix, 0)
        GLES30.glUniform1f(uWaterTime, world.worldTime)
        GLES30.glUniform2f(uWaterSnapRes, snapResX, snapResY)
        GLES30.glUniform3f(uWaterFogColor, fogR, fogG, fogB)
        GLES30.glUniform1f(uWaterFogStart, 52f)
        GLES30.glUniform1f(uWaterFogEnd, 118f)
        GLES30.glUniform1f(uWaterAlpha, 1.0f)

        waterMesh.draw()
    }

    private fun drawSolid(mesh: Mesh, flash: Float) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(uSolidMvp, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(uSolidModel, 1, false, modelMatrix, 0)
        GLES30.glUniform3f(uSolidTint, 1f, 1f, 1f)
        GLES30.glUniform1f(uSolidFlash, flash)
        mesh.draw()
    }

    private fun drawSolidTinted(mesh: Mesh, tint: Vec3, flash: Float) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(uSolidMvp, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(uSolidModel, 1, false, modelMatrix, 0)
        GLES30.glUniform3f(uSolidTint, tint.x, tint.y, tint.z)
        GLES30.glUniform1f(uSolidFlash, flash)
        mesh.draw()
    }
}
