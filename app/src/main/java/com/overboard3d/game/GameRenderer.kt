package com.overboard3d.game

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.overboard3d.engine.Math3D
import com.overboard3d.engine.Mesh
import com.overboard3d.engine.MeshFactory
import com.overboard3d.engine.PostProcess
import com.overboard3d.engine.ShaderProgram
import com.overboard3d.engine.ShadowMap
import com.overboard3d.engine.Shaders
import com.overboard3d.engine.Vec3
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * OpenGL ES 3.0 renderer recreating Overboard!'s 3D top-down aesthetic with modern lighting, shadows and bloom.
 */
class GameRenderer(
    private val world: GameWorld,
    private val input: InputState,
    private val onHudUpdated: (HudSnapshot) -> Unit
) : GLSurfaceView.Renderer {

    private lateinit var solidShader: ShaderProgram
    private lateinit var waterShader: ShaderProgram
    private lateinit var depthShader: ShaderProgram
    private lateinit var post: PostProcess
    private val shadowMap = ShadowMap(2048)
    private var shadowPassActive = false
    private val lightView = FloatArray(16)
    private val lightProj = FloatArray(16)
    private val lightVP = FloatArray(16)
    private var camWorldX = 0f
    private var camWorldY = 0f
    private var camWorldZ = 0f
    private var uDepthMvp = 0

    // Reusable low-poly 3D meshes
    private lateinit var waterMesh: Mesh
    private lateinit var playerShipMesh: Mesh
    private lateinit var sloopMesh: Mesh
    private lateinit var galleonMesh: Mesh
    private lateinit var fireshipMesh: Mesh
    private lateinit var frigateMesh: Mesh
    private lateinit var admiralBossMesh: Mesh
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
    private var uSolidSunColor = 0
    private var uSolidTint = 0
    private var uSolidFlash = 0
    private var uSolidCamPos = 0
    private var uSolidLightVP = 0
    private var uSolidShadowMap = 0
    private var uSolidShadowTexel = 0
    private var uSolidFogColor = 0
    private var uSolidFogStart = 0
    private var uSolidFogEnd = 0
    private var uSolidAlpha = 0

    // Uniform locations (water)
    private var uWaterMvp = 0
    private var uWaterModel = 0
    private var uWaterTime = 0
    private var uWaterWaveScale = 0
    private var uWaterSunDir = 0
    private var uWaterSunColor = 0
    private var uWaterDeep = 0
    private var uWaterShallow = 0
    private var uWaterCamPos = 0
    private var uWaterLightVP = 0
    private var uWaterShadowMap = 0
    private var uWaterShadowTexel = 0
    private var uWaterFogColor = 0
    private var uWaterFogStart = 0
    private var uWaterFogEnd = 0

    private var lastFrameNanos = 0L
    private var hudAccum = 0f
    private var camX = 0f
    private var camZ = -34f
    private val rng = Random(97)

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

        solidShader = ShaderProgram(Shaders.SOLID_VERTEX, Shaders.SOLID_FRAGMENT)
        waterShader = ShaderProgram(Shaders.WATER_VERTEX, Shaders.WATER_FRAGMENT)
        depthShader = ShaderProgram(Shaders.DEPTH_VERTEX, Shaders.DEPTH_FRAGMENT)
        post = PostProcess()
        shadowMap.create()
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
        uSolidSunColor = solidShader.uniformLocation("uSunColor")
        uSolidTint = solidShader.uniformLocation("uTint")
        uSolidFlash = solidShader.uniformLocation("uFlash")
        uSolidCamPos = solidShader.uniformLocation("uCamPos")
        uSolidLightVP = solidShader.uniformLocation("uLightVP")
        uSolidShadowMap = solidShader.uniformLocation("uShadowMap")
        uSolidShadowTexel = solidShader.uniformLocation("uShadowTexel")
        uDepthMvp = depthShader.uniformLocation("uMvp")
        uSolidFogColor = solidShader.uniformLocation("uFogColor")
        uSolidFogStart = solidShader.uniformLocation("uFogStart")
        uSolidFogEnd = solidShader.uniformLocation("uFogEnd")
        uSolidAlpha = solidShader.uniformLocation("uAlpha")

        uWaterMvp = waterShader.uniformLocation("uMvp")
        uWaterModel = waterShader.uniformLocation("uModel")
        uWaterTime = waterShader.uniformLocation("uTime")
        uWaterWaveScale = waterShader.uniformLocation("uWaveScale")
        uWaterSunDir = waterShader.uniformLocation("uSunDir")
        uWaterSunColor = waterShader.uniformLocation("uSunColor")
        uWaterDeep = waterShader.uniformLocation("uWaterDeep")
        uWaterShallow = waterShader.uniformLocation("uWaterShallow")
        uWaterCamPos = waterShader.uniformLocation("uCamPos")
        uWaterLightVP = waterShader.uniformLocation("uLightVP")
        uWaterShadowMap = waterShader.uniformLocation("uShadowMap")
        uWaterShadowTexel = waterShader.uniformLocation("uShadowTexel")
        uWaterFogColor = waterShader.uniformLocation("uFogColor")
        uWaterFogStart = waterShader.uniformLocation("uFogStart")
        uWaterFogEnd = waterShader.uniformLocation("uFogEnd")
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

        fireshipMesh = MeshFactory.createPirateShip(
            hullColor = Vec3(0.55f, 0.16f, 0.08f),
            deckColor = Vec3(0.85f, 0.36f, 0.10f),
            sailColor = Vec3(0.98f, 0.45f, 0.12f),
            flagColor = Vec3(1.00f, 0.85f, 0.15f),
            scale = 0.78f
        ).also { it.upload() }

        frigateMesh = MeshFactory.createPirateShip(
            hullColor = Vec3(0.16f, 0.24f, 0.34f),
            deckColor = Vec3(0.36f, 0.42f, 0.48f),
            sailColor = Vec3(0.75f, 0.85f, 0.94f),
            flagColor = Vec3(0.20f, 0.72f, 0.95f),
            scale = 1.12f
        ).also { it.upload() }

        admiralBossMesh = MeshFactory.createPirateShip(
            hullColor = Vec3(0.14f, 0.10f, 0.16f),
            deckColor = Vec3(0.58f, 0.44f, 0.16f),
            sailColor = Vec3(0.78f, 0.12f, 0.14f),
            flagColor = Vec3(1.00f, 0.84f, 0.18f),
            scale = 1.85f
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
        post.resize(width, height)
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
        var lightCx = 0f
        var lightCz = 0f
        // Smooth Overboard-style top-down angled camera
        if (world.phase == GamePhase.TITLE) {
            val orbit = world.worldTime * 0.25f
            camWorldX = sin(orbit) * 32f; camWorldY = 26f; camWorldZ = cos(orbit) * 32f - 10f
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
            camWorldX = camX + shakeX; camWorldY = 27.5f; camWorldZ = camZ - 18.5f + shakeZ
            lightCx = camX; lightCz = camZ + 2.0f

            Matrix.setLookAtM(
                viewMatrix, 0,
                camX + shakeX, 27.5f, camZ - 18.5f + shakeZ,
                camX, 0f, camZ + 2.0f,
                0f, 1f, 0f
            )
        }
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        // Sun shadow map (orthographic, centred on the visible area)
        val b = world.biome
        val sx = b.sunDir.x; val sy = b.sunDir.y; val sz = b.sunDir.z
        Matrix.setLookAtM(
            lightView, 0,
            lightCx + sx * 70f, sy * 70f, lightCz + sz * 70f,
            lightCx, 0f, lightCz,
            0f, 1f, 0f
        )
        Matrix.orthoM(lightProj, 0, -44f, 44f, -44f, 44f, 1f, 150f)
        Matrix.multiplyMM(lightVP, 0, lightProj, 0, lightView, 0)

        shadowPassActive = true
        shadowMap.begin()
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_BLEND)
        depthShader.use()
        drawObjects(true)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glEnable(GLES30.GL_BLEND)
        shadowPassActive = false

        // Main pass (4x MSAA offscreen target)
        post.beginScene()
        GLES30.glClearColor(b.fogColor.x, b.fogColor.y, b.fogColor.z, 1.0f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        shadowMap.bind(1)

        drawWater()

        solidShader.use()
        GLES30.glUniform3f(uSolidSunDir, b.sunDir.x, b.sunDir.y, b.sunDir.z)
        GLES30.glUniform3f(uSolidSunColor, b.sunColor.x, b.sunColor.y, b.sunColor.z)
        GLES30.glUniform3f(uSolidCamPos, camWorldX, camWorldY, camWorldZ)
        GLES30.glUniformMatrix4fv(uSolidLightVP, 1, false, lightVP, 0)
        GLES30.glUniform1i(uSolidShadowMap, 1)
        GLES30.glUniform1f(uSolidShadowTexel, 1f / shadowMap.size)
        GLES30.glUniform3f(uSolidFogColor, b.fogColor.x, b.fogColor.y, b.fogColor.z)
        GLES30.glUniform1f(uSolidFogStart, 52f)
        GLES30.glUniform1f(uSolidFogEnd, 118f)
        GLES30.glUniform1f(uSolidAlpha, 1.0f)
        drawObjects(false)

        // Bloom + tone mapping + composite to screen
        post.endScene()
    }

    /** Draws all scene objects. In the shadow pass only opaque casters are drawn. */
    private fun drawObjects(shadow: Boolean) {
        // Islands
        val islTint = world.biome.islandTint
        for (isl in world.islands) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, isl.x, 0f, isl.z)
            Matrix.scaleM(modelMatrix, 0, isl.radius, isl.heightScale * 2.2f, isl.radius)
            if (shadow) drawDepth(islandMeshes[isl.meshVariant % islandMeshes.size])
            else drawSolidTinted(islandMeshes[isl.meshVariant % islandMeshes.size], islTint, 0f)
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
            val mesh = when (e.type) {
                EnemyType.ADMIRAL_BOSS -> admiralBossMesh
                EnemyType.GALLEON -> galleonMesh
                EnemyType.MORTAR_FRIGATE -> frigateMesh
                EnemyType.FIRESHIP -> fireshipMesh
                EnemyType.SLOOP -> sloopMesh
            }
            drawSolid(mesh, e.hitFlash)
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

        if (shadow) return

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

        val b = world.biome
        GLES30.glUniformMatrix4fv(uWaterMvp, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(uWaterModel, 1, false, modelMatrix, 0)
        GLES30.glUniform1f(uWaterTime, world.worldTime)
        GLES30.glUniform1f(uWaterWaveScale, b.waveScale)
        GLES30.glUniform3f(uWaterSunDir, b.sunDir.x, b.sunDir.y, b.sunDir.z)
        GLES30.glUniform3f(uWaterSunColor, b.sunColor.x, b.sunColor.y, b.sunColor.z)
        GLES30.glUniform3f(uWaterDeep, b.waterDeep.x, b.waterDeep.y, b.waterDeep.z)
        GLES30.glUniform3f(uWaterShallow, b.waterShallow.x, b.waterShallow.y, b.waterShallow.z)
        GLES30.glUniform3f(uWaterCamPos, camWorldX, camWorldY, camWorldZ)
        GLES30.glUniformMatrix4fv(uWaterLightVP, 1, false, lightVP, 0)
        GLES30.glUniform1i(uWaterShadowMap, 1)
        GLES30.glUniform1f(uWaterShadowTexel, 1f / shadowMap.size)
        GLES30.glUniform3f(uWaterFogColor, b.fogColor.x, b.fogColor.y, b.fogColor.z)
        GLES30.glUniform1f(uWaterFogStart, 52f)
        GLES30.glUniform1f(uWaterFogEnd, 118f)

        waterMesh.draw()
    }

    private fun drawSolid(mesh: Mesh, flash: Float) {
        if (shadowPassActive) { drawDepth(mesh); return }
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(uSolidMvp, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(uSolidModel, 1, false, modelMatrix, 0)
        GLES30.glUniform3f(uSolidTint, 1f, 1f, 1f)
        GLES30.glUniform1f(uSolidFlash, flash)
        mesh.draw()
    }

    private fun drawDepth(mesh: Mesh) {
        Matrix.multiplyMM(mvpMatrix, 0, lightVP, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(uDepthMvp, 1, false, mvpMatrix, 0)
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

    companion object {
        private const val SUN_X = -0.45f
        private const val SUN_Y = 0.82f
        private const val SUN_Z = -0.35f
    }
}
