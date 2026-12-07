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
 * OpenGL ES 3.0 renderer recreating Overboard!'s 3D top-down maritime worlds with modern
 * lighting, shadows, bloom, handcrafted biome architecture, bridges, lighthouses, and hazards.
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

    // Core & ship meshes
    private lateinit var waterMesh: Mesh
    private val playerShipMeshes = LinkedHashMap<PlayerShipClass, Mesh>()
    private lateinit var sloopMesh: Mesh
    private lateinit var galleonMesh: Mesh
    private lateinit var fireshipMesh: Mesh
    private lateinit var frigateMesh: Mesh
    private lateinit var admiralBossMesh: Mesh
    private lateinit var towerMesh: Mesh
    private lateinit var turretMesh: Mesh

    // Biome-specific organic islands & architectural world meshes
    private lateinit var biomeIslandMeshes: Map<Biome, List<Mesh>>
    private lateinit var wallMeshes: Map<WallStyle, Mesh>
    private lateinit var archMeshes: Map<ArchStyle, Mesh>
    private lateinit var endFortressMeshes: Map<Biome, Mesh>
    private lateinit var courtyardMeshes: Map<Biome, Mesh>
    private lateinit var crewRoleMeshes: Map<CrewRole, Mesh>
    private lateinit var garrisonMeshes: Map<GarrisonArchetype, Mesh>
    private lateinit var dockRingMesh: Mesh
    private lateinit var lighthouseMesh: Mesh
    private lateinit var lighthouseBeamMesh: Mesh
    private lateinit var harborVillageMesh: Mesh
    private lateinit var shipwreckMesh: Mesh
    private lateinit var volcanoVentMesh: Mesh
    private lateinit var icebergSpireMesh: Mesh
    private lateinit var ruinTempleMesh: Mesh
    private lateinit var buoyMesh: Mesh
    private lateinit var powderKegMesh: Mesh
    private lateinit var barricadeMesh: Mesh
    private lateinit var whirlpoolMesh: Mesh
    private lateinit var seagullMesh: Mesh

    // Monsters, pickups, weapons, particles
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
    private var uSolidEmissive = 0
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
    private var camZ = -68f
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
        uSolidEmissive = solidShader.uniformLocation("uEmissive")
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
        waterMesh = MeshFactory.createWaterGrid(145f, 62).also { it.upload() }
        playerShipMeshes.clear()
        playerShipMeshes[PlayerShipClass.CARAVELA] = MeshFactory.createPirateShip(
            hullColor = Vec3(0.56f, 0.30f, 0.14f),
            deckColor = Vec3(0.76f, 0.56f, 0.32f),
            sailColor = Vec3(0.95f, 0.92f, 0.84f),
            flagColor = Vec3(0.88f, 0.18f, 0.16f),
            scale = PlayerShipClass.CARAVELA.meshScale
        ).also { it.upload() }
        playerShipMeshes[PlayerShipClass.CORSAIR] = MeshFactory.createPirateShip(
            hullColor = Vec3(0.14f, 0.32f, 0.38f),
            deckColor = Vec3(0.52f, 0.44f, 0.34f),
            sailColor = Vec3(0.92f, 0.96f, 0.98f),
            flagColor = Vec3(0.96f, 0.76f, 0.16f),
            scale = PlayerShipClass.CORSAIR.meshScale
        ).also { it.upload() }
        playerShipMeshes[PlayerShipClass.GALEAO] = MeshFactory.createPirateShip(
            hullColor = Vec3(0.46f, 0.12f, 0.14f),
            deckColor = Vec3(0.68f, 0.48f, 0.24f),
            sailColor = Vec3(0.98f, 0.88f, 0.62f),
            flagColor = Vec3(0.98f, 0.82f, 0.18f),
            scale = PlayerShipClass.GALEAO.meshScale
        ).also { it.upload() }
        playerShipMeshes[PlayerShipClass.FANTASMA] = MeshFactory.createPirateShip(
            hullColor = Vec3(0.12f, 0.26f, 0.34f),
            deckColor = Vec3(0.18f, 0.44f, 0.48f),
            sailColor = Vec3(0.48f, 0.92f, 0.86f),
            flagColor = Vec3(0.24f, 1.00f, 0.72f),
            scale = PlayerShipClass.FANTASMA.meshScale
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

        // Distinct organic islands per biome (3 sculpted variants each)
        biomeIslandMeshes = Biome.entries.associateWith { biome ->
            listOf(
                MeshFactory.createBiomeIsland(biome, 11).also { it.upload() },
                MeshFactory.createBiomeIsland(biome, 29).also { it.upload() },
                MeshFactory.createBiomeIsland(biome, 47).also { it.upload() }
            )
        }

        // Architectural & coastal world meshes
        wallMeshes = WallStyle.entries.associateWith { style ->
            MeshFactory.createSeaWall(style).also { it.upload() }
        }
        archMeshes = ArchStyle.entries.associateWith { style ->
            MeshFactory.createSeaArch(style).also { it.upload() }
        }
        endFortressMeshes = Biome.entries.associateWith { biome ->
            MeshFactory.createEndFortress(biome).also { it.upload() }
        }
        courtyardMeshes = Biome.entries.associateWith { biome ->
            MeshFactory.createFortressCourtyard(biome).also { it.upload() }
        }
        crewRoleMeshes = CrewRole.entries.associateWith { role ->
            MeshFactory.createCrewFigure(role).also { it.upload() }
        }
        garrisonMeshes = GarrisonArchetype.entries.associateWith { arch ->
            MeshFactory.createGarrisonFigure(arch).also { it.upload() }
        }
        dockRingMesh = MeshFactory.createDockRing().also { it.upload() }
        lighthouseMesh = MeshFactory.createLighthouse().also { it.upload() }
        lighthouseBeamMesh = MeshFactory.createLighthouseBeam().also { it.upload() }
        harborVillageMesh = MeshFactory.createHarborVillage().also { it.upload() }
        shipwreckMesh = MeshFactory.createShipwreck().also { it.upload() }
        volcanoVentMesh = MeshFactory.createVolcanoVent().also { it.upload() }
        icebergSpireMesh = MeshFactory.createIcebergSpire().also { it.upload() }
        ruinTempleMesh = MeshFactory.createRuinTemple().also { it.upload() }
        buoyMesh = MeshFactory.createBuoy().also { it.upload() }
        powderKegMesh = MeshFactory.createPowderKeg().also { it.upload() }
        barricadeMesh = MeshFactory.createBarricade().also { it.upload() }
        whirlpoolMesh = MeshFactory.createWhirlpoolMesh().also { it.upload() }
        seagullMesh = MeshFactory.createSeagull().also { it.upload() }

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
        Matrix.perspectiveM(projMatrix, 0, 48f, aspect, 1.0f, 185f)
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
        val isBattle = (world.phase == GamePhase.FORTRESS_BATTLE)
        var lightCx = 0f
        var lightCz = 0f

        when (world.phase) {
            GamePhase.TITLE -> {
                val (focusX, focusZ, orbitR, camH) = when (world.biome) {
                    Biome.TROPICAL -> listOf(0f, 18f, 36f, 21f)
                    Biome.STORM -> listOf(0f, 30f, 38f, 23f)
                    Biome.VOLCANIC -> listOf(0f, 36f, 40f, 24f)
                    Biome.ARCTIC -> listOf(0f, 28f, 40f, 23f)
                }
                val orbit = world.worldTime * 0.20f
                camWorldX = focusX + sin(orbit) * orbitR
                camWorldY = camH
                camWorldZ = focusZ + cos(orbit) * orbitR
                lightCx = focusX
                lightCz = focusZ
                Matrix.setLookAtM(
                    viewMatrix, 0,
                    camWorldX, camWorldY, camWorldZ,
                    focusX, 2.2f, focusZ,
                    0f, 1f, 0f
                )
                camX = focusX
                camZ = focusZ
            }

            GamePhase.FORTRESS_BATTLE -> {
                camX = 0f
                camZ = 0f
                camWorldX = 0f
                camWorldY = 14.5f
                camWorldZ = -18.5f
                lightCx = 0f
                lightCz = 1.0f
                Matrix.setLookAtM(
                    viewMatrix, 0,
                    camWorldX, camWorldY, camWorldZ,
                    0f, 2.0f, 0.5f,
                    0f, 1f, 0f
                )
            }

            GamePhase.PORT_UPGRADE -> {
                val fx = world.endFortress.dockX
                val fz = world.endFortress.dockZ
                val orbit = world.worldTime * 0.18f
                camWorldX = fx + sin(orbit) * 28f
                camWorldY = 18f
                camWorldZ = fz - 12f + cos(orbit) * 16f
                lightCx = fx
                lightCz = fz + 6f
                camX = fx
                camZ = fz
                Matrix.setLookAtM(
                    viewMatrix, 0,
                    camWorldX, camWorldY, camWorldZ,
                    fx, 2.5f, fz + 8f,
                    0f, 1f, 0f
                )
            }

            else -> {
                // Rectangular Sea Corridor Camera — freely follows player north, south, east, and west
                val maxCamX = (world.arenaHalfX - 12f).coerceAtLeast(8f)
                val targetX = Math3D.clamp(world.player.x * 0.80f, -maxCamX, maxCamX)
                val targetZ = Math3D.clamp(
                    world.player.z + 4f,
                    world.arenaMinZ + 6f,
                    world.endFortress.z - 12f
                )
                camX = Math3D.lerp(camX, targetX, (dt * 8f).coerceAtMost(1f))
                camZ = Math3D.lerp(camZ, targetZ, (dt * 8f).coerceAtMost(1f))

                val shakeX = (rng.nextFloat() - 0.5f) * world.cameraShake * 1.4f
                val shakeZ = (rng.nextFloat() - 0.5f) * world.cameraShake * 1.4f
                camWorldX = camX + shakeX; camWorldY = 29.5f; camWorldZ = camZ - 20.5f + shakeZ
                lightCx = camX; lightCz = camZ + 2.0f

                Matrix.setLookAtM(
                    viewMatrix, 0,
                    camWorldX, camWorldY, camWorldZ,
                    camX, 0f, camZ + 2.0f,
                    0f, 1f, 0f
                )
            }
        }
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        // Sun shadow map
        val b = world.biome
        val sx = b.sunDir.x; val sy = b.sunDir.y; val sz = b.sunDir.z
        Matrix.setLookAtM(
            lightView, 0,
            lightCx + sx * 75f, sy * 75f, lightCz + sz * 75f,
            lightCx, 0f, lightCz,
            0f, 1f, 0f
        )
        val shadowHalf = if (isBattle) 22f else 54f
        Matrix.orthoM(lightProj, 0, -shadowHalf, shadowHalf, -shadowHalf, shadowHalf, 1f, 165f)
        Matrix.multiplyMM(lightVP, 0, lightProj, 0, lightView, 0)

        shadowPassActive = true
        shadowMap.begin()
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_BLEND)
        depthShader.use()
        if (isBattle) drawFortressBattleObjects(true) else drawObjects(true)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glEnable(GLES30.GL_BLEND)
        shadowPassActive = false

        val flash = world.stormFlash
        val fogRCur = (b.fogColor.x + flash * 0.45f).coerceAtMost(1f)
        val fogGCur = (b.fogColor.y + flash * 0.52f).coerceAtMost(1f)
        val fogBCur = (b.fogColor.z + flash * 0.65f).coerceAtMost(1f)
        val sunRCur = b.sunColor.x + flash * 0.85f
        val sunGCur = b.sunColor.y + flash * 0.90f
        val sunBCur = b.sunColor.z + flash * 1.05f

        post.beginScene()
        GLES30.glClearColor(fogRCur, fogGCur, fogBCur, 1.0f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        shadowMap.bind(1)

        if (!isBattle) {
            drawWater(fogRCur, fogGCur, fogBCur, sunRCur, sunGCur, sunBCur)
        }

        solidShader.use()
        GLES30.glUniform3f(uSolidSunDir, b.sunDir.x, b.sunDir.y, b.sunDir.z)
        GLES30.glUniform3f(uSolidSunColor, sunRCur, sunGCur, sunBCur)
        GLES30.glUniform3f(uSolidCamPos, camWorldX, camWorldY, camWorldZ)
        GLES30.glUniformMatrix4fv(uSolidLightVP, 1, false, lightVP, 0)
        GLES30.glUniform1i(uSolidShadowMap, 1)
        GLES30.glUniform1f(uSolidShadowTexel, 1f / shadowMap.size)
        GLES30.glUniform3f(uSolidFogColor, fogRCur, fogGCur, fogBCur)
        GLES30.glUniform1f(uSolidFogStart, 58f)
        GLES30.glUniform1f(uSolidFogEnd, 138f)
        GLES30.glUniform1f(uSolidAlpha, 1.0f)
        GLES30.glUniform1f(uSolidEmissive, 0f)
        if (isBattle) drawFortressBattleObjects(false) else drawObjects(false)

        post.endScene()
    }

    /** Draws all scene objects. In the shadow pass only opaque casters are drawn. */
    private fun drawObjects(shadow: Boolean) {
        val currentBiomeIslands = biomeIslandMeshes[world.biome] ?: biomeIslandMeshes.values.first()

        // 1. Biome-Specific Organic Islands (with shoreline foam skirts)
        for (isl in world.islands) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, isl.x, 0f, isl.z)
            Matrix.scaleM(modelMatrix, 0, isl.radius, isl.heightScale * 2.2f, isl.radius)
            val mesh = currentBiomeIslands[isl.meshVariant % currentBiomeIslands.size]
            if (shadow) drawDepth(mesh) else drawSolid(mesh, 0f)
        }

        // 2. Sculpted Perimeter Coastlines, Stone Fortress Seawalls, Wooden Piers & Glacial Ridges
        val cliffTint = if (world.biome == Biome.STORM) Vec3(0.62f, 0.68f, 0.78f) else Vec3(1f, 1f, 1f)
        for (w in world.walls) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, w.x, 0f, w.z)
            Matrix.rotateM(modelMatrix, 0, w.yaw * Math3D.RAD_TO_DEG, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, w.halfW, w.height, w.halfL)
            val mesh = wallMeshes[w.style] ?: continue
            if (shadow) drawDepth(mesh)
            else if (w.style == WallStyle.CLIFF_RIDGE) drawSolidTinted(mesh, cliffTint, 0f)
            else drawSolid(mesh, 0f)
        }

        // 3. Monumental Bridges & Sea-Arches (cast dramatic overhead shadows on ships sailing under!)
        for (a in world.arches) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, a.x, 0f, a.z)
            Matrix.rotateM(modelMatrix, 0, a.yaw * Math3D.RAD_TO_DEG, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, a.spanHalf, 1f, 1f)
            val mesh = archMeshes[a.style] ?: continue
            if (shadow) drawDepth(mesh) else drawSolid(mesh, 0f)
        }

        // 3b. End-of-Corridor 3D Fortress & Docking Pier
        val fortMesh = endFortressMeshes[world.biome]
        if (fortMesh != null) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, world.endFortress.x, 0f, world.endFortress.z)
            if (shadow) drawDepth(fortMesh) else drawSolid(fortMesh, 0f)
        }

        // 4. Handcrafted Landmarks (Lighthouses, Harbor Villages, Shipwrecks, Volcano Vents, Ice Spires, Ruins, Buoys)
        for (lm in world.landmarks) {
            val bob = if (lm.type == LandmarkType.BUOY) sin(world.worldTime * 3.0f + lm.x) * 0.22f else 0f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, lm.x, lm.y + bob, lm.z)
            Matrix.rotateM(modelMatrix, 0, lm.yaw * Math3D.RAD_TO_DEG, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, lm.scale, lm.scale, lm.scale)
            val mesh = when (lm.type) {
                LandmarkType.LIGHTHOUSE -> lighthouseMesh
                LandmarkType.HARBOR_VILLAGE -> harborVillageMesh
                LandmarkType.SHIPWRECK -> shipwreckMesh
                LandmarkType.VOLCANO_VENT -> volcanoVentMesh
                LandmarkType.ICEBERG_SPIRE -> icebergSpireMesh
                LandmarkType.RUIN_TEMPLE -> ruinTempleMesh
                LandmarkType.BUOY -> buoyMesh
            }
            if (shadow) {
                drawDepth(mesh)
            } else {
                val emissive = when (lm.type) {
                    LandmarkType.VOLCANO_VENT -> 0.14f
                    LandmarkType.BUOY -> if (sin(world.worldTime * 4.5f + lm.x) > 0.2f) 0.35f else 0.05f
                    else -> 0f
                }
                drawSolid(mesh, 0f, emissive)
            }
        }

        // 5. Destructible Timber Sea-Barricades
        for (bar in world.barricades) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, bar.x, 0f, bar.z)
            Matrix.rotateM(modelMatrix, 0, bar.yaw * Math3D.RAD_TO_DEG, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, bar.halfW, 1.35f, bar.halfL)
            if (shadow) drawDepth(barricadeMesh) else drawSolid(barricadeMesh, bar.hitFlash)
        }

        // 6. Floating Explosive Powder Kegs
        for (keg in world.powderKegs) {
            val bob = sin(keg.bobPhase) * 0.16f
            val tilt = cos(keg.bobPhase * 0.8f) * 8f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, keg.x, bob, keg.z)
            Matrix.rotateM(modelMatrix, 0, tilt, 0f, 0f, 1f)
            Matrix.rotateM(modelMatrix, 0, keg.bobPhase * 12f, 0f, 1f, 0f)
            if (shadow) drawDepth(powderKegMesh) else drawSolid(powderKegMesh, 0f, emissive = 0.08f)
        }

        // 7. Coastal Cannon Towers
        for (t in world.towers) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, t.x, t.baseY, t.z)
            drawSolid(towerMesh, t.hitFlash)

            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, t.x, t.baseY + 2.9f, t.z)
            Matrix.rotateM(modelMatrix, 0, t.turretYaw * Math3D.RAD_TO_DEG, 0f, 1f, 0f)
            drawSolid(turretMesh, t.hitFlash)
        }

        // 8. Player Pirate Ship
        if (world.phase != GamePhase.GAME_OVER) {
            val bob = sin(world.worldTime * 3.1f) * 0.16f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, world.player.x, bob, world.player.z)
            Matrix.rotateM(modelMatrix, 0, world.player.yaw * Math3D.RAD_TO_DEG, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, world.player.roll * Math3D.RAD_TO_DEG, 0f, 0f, 1f)
            val shipMesh = playerShipMeshes[world.player.shipClass] ?: playerShipMeshes.values.first()
            val shipEmissive = if (world.player.shipClass == PlayerShipClass.FANTASMA) 0.22f else 0f
            if (shadow) drawDepth(shipMesh) else drawSolid(shipMesh, world.player.hitFlash, emissive = shipEmissive)
        }

        // 9. Enemy Pirate Ships
        for (e in world.enemies) {
            val bob = sin(world.worldTime * 2.8f + e.id) * 0.16f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, e.x, bob, e.z)
            Matrix.rotateM(modelMatrix, 0, e.yaw * Math3D.RAD_TO_DEG, 0f, 1f, 0f)
            drawSolid(shipMeshFor(e.type), e.hitFlash)
        }

        // 10. Sinking Defeated Enemy Wrecks
        for (sw in world.sinkingWrecks) {
            val frac = (sw.timer / sw.duration).coerceIn(0f, 1f)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, sw.x, -frac * 3.8f, sw.z)
            Matrix.rotateM(modelMatrix, 0, sw.yaw * Math3D.RAD_TO_DEG, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, frac * 78f * sw.rollDir, 0f, 0f, 1f)
            Matrix.rotateM(modelMatrix, 0, frac * 26f, 1f, 0f, 0f)
            drawSolid(shipMeshFor(sw.type), 0f)
        }

        // 11. Sea Monsters (Kraken & Sea Serpent)
        for (m in world.monsters) {
            if (m.type == MonsterType.KRAKEN) {
                val bob = sin(m.animPhase) * 0.35f
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, m.x, bob, m.z)
                Matrix.rotateM(modelMatrix, 0, m.yaw * Math3D.RAD_TO_DEG, 0f, 1f, 0f)
                drawSolid(krakenHeadMesh, m.hitFlash)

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

        // 12. Sea Mines
        for (mine in world.mines) {
            val bob = sin(world.worldTime * 3.5f + mine.x) * 0.14f
            val blink = if (sin(mine.blinkPhase) > 0.3f) 0.5f else 0f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, mine.x, bob, mine.z)
            Matrix.rotateM(modelMatrix, 0, world.worldTime * 28f, 0f, 1f, 0f)
            drawSolid(mineMesh, blink)
        }

        // 13. Pickups / Crates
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
            val em = if (pk.type == PickupType.TREASURE) 0.25f else 0.05f
            drawSolid(mesh, 0.1f, emissive = em)
        }

        if (shadow) return

        // 14. Swirling 3D Whirlpools on ocean surface
        for (wp in world.whirlpools) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, wp.x, 0.26f, wp.z)
            Matrix.rotateM(modelMatrix, 0, -wp.phase * 52f, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, wp.outerRadius, 1.0f, wp.outerRadius)
            drawSolid(whirlpoolMesh, 0f, emissive = 0.12f)
        }

        // 14b. Glowing Docking Zone Ring at EndFortress Pier (gold when open, crimson when locked)
        val dockPulse = 0.88f + 0.14f * sin(world.worldTime * 3.8f)
        val dockR = world.endFortress.dockRadius * dockPulse
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, world.endFortress.dockX, 0.35f, world.endFortress.dockZ)
        Matrix.rotateM(modelMatrix, 0, world.worldTime * 22f, 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, dockR, 1f, dockR)
        if (world.fortressUnlocked) {
            drawSolidTinted(dockRingMesh, Vec3(1.1f, 0.92f, 0.25f), 0f, emissive = 0.85f)
        } else {
            drawSolidTinted(dockRingMesh, Vec3(1.05f, 0.22f, 0.20f), 0f, emissive = 0.45f)
        }

        // 14c. Active Section Naval Barrier (blocks passage until all threats in section are cleared)
        val barrierZ = world.activeBarrierZ
        if (barrierZ != null) {
            val bPulse = 0.55f + 0.30f * sin(world.worldTime * 5.2f)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, 0f, 0.45f, barrierZ)
            Matrix.scaleM(modelMatrix, 0, 15.5f, 1.1f, 0.65f)
            drawSolidTinted(barricadeMesh, Vec3(1.15f, 0.18f, 0.16f), 0f, emissive = bPulse)

            for (bx in floatArrayOf(-12f, -4f, 4f, 12f)) {
                val bob = sin(world.worldTime * 4.0f + bx) * 0.22f
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, bx, 0.25f + bob, barrierZ)
                Matrix.scaleM(modelMatrix, 0, 1.2f, 1.2f, 1.2f)
                drawSolidTinted(buoyMesh, Vec3(1.2f, 0.28f, 0.22f), 0f, emissive = bPulse)
            }
        }

        // 15. Circling Seagulls in Tropical skies
        if (world.biome == Biome.TROPICAL && world.islands.isNotEmpty()) {
            for (i in 0 until 6) {
                val isl = world.islands[i % world.islands.size]
                val ang = world.worldTime * (0.55f + (i % 3) * 0.12f) + i * 1.15f
                val orbitR = isl.radius + 7.5f + (i % 2) * 4.5f
                val gx = isl.x + cos(ang) * orbitR
                val gz = isl.z + sin(ang) * orbitR
                val gy = 11.5f + sin(world.worldTime * 1.8f + i) * 1.4f
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, gx, gy, gz)
                Matrix.rotateM(modelMatrix, 0, (-ang) * Math3D.RAD_TO_DEG, 0f, 1f, 0f)
                Matrix.scaleM(modelMatrix, 0, 1.35f, 1.35f, 1.35f)
                drawSolid(seagullMesh, 0f)
            }
        }

        // 16. Projectiles
        for (p in world.projectiles) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, p.x, p.y, p.z)
            val mesh = when {
                p.isFlame -> flameMesh
                p.isVenom -> venomMesh
                else -> cannonballMesh
            }
            val em = when {
                p.isFlame -> 0.85f
                p.isVenom -> 0.55f
                else -> 0f
            }
            drawSolid(mesh, if (p.isFlame) 0.35f else 0f, emissive = em)
        }

        // 17. Chain Lightning Bolts (emissive electric arcs)
        for (arc in world.lightningArcs) {
            val segments = 6
            for (i in 0 until segments) {
                val t = (i + 0.5f) / segments
                val lx = Math3D.lerp(arc.x1, arc.x2, t) + (rng.nextFloat() - 0.5f) * 1.2f
                val lz = Math3D.lerp(arc.z1, arc.z2, t) + (rng.nextFloat() - 0.5f) * 1.2f
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, lx, 2.2f, lz)
                Matrix.scaleM(modelMatrix, 0, 0.45f, 0.45f, 1.8f)
                drawSolidTinted(particleMesh, Vec3(0.55f, 0.92f, 1.0f), 0.7f, emissive = 1.0f)
            }
        }

        // 18. Particles (explosions, smoke, splashes, fire, rain, snow, volcanic embers)
        for (pt in world.particles) {
            val frac = (pt.life / pt.maxLife).coerceIn(0f, 1f)
            val s = pt.size * (0.4f + frac * 0.6f)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, pt.x, pt.y, pt.z)
            Matrix.scaleM(modelMatrix, 0, s, s, s)
            val bright = if (pt.color.x > 0.9f && pt.color.y > 0.3f) 0.65f else 0.1f
            drawSolidTinted(particleMesh, pt.color, 0.15f, emissive = bright)
        }

        // 19. Floating 3D Health Bars above damaged enemies, towers, monsters & barricades
        for (e in world.enemies) {
            if (e.hp > 0f && e.hp < e.maxHp && e.type != EnemyType.ADMIRAL_BOSS) {
                drawWorldHealthBar(e.x, 4.9f, e.z, e.hp / e.maxHp, 3.2f)
            }
        }
        for (t in world.towers) {
            if (t.hp > 0f && t.hp < t.maxHp) {
                drawWorldHealthBar(t.x, t.baseY + 5.2f, t.z, t.hp / t.maxHp, 3.6f)
            }
        }
        for (m in world.monsters) {
            if (m.hp > 0f && m.hp < m.maxHp) {
                drawWorldHealthBar(m.x, 4.4f, m.z, m.hp / m.maxHp, 4.2f)
            }
        }
        for (bar in world.barricades) {
            if (bar.hp > 0f && bar.hp < bar.maxHp) {
                drawWorldHealthBar(bar.x, 3.3f, bar.z, bar.hp / bar.maxHp, 3.8f)
            }
        }

        // 20. Translucent Rotating Golden Lighthouse Searchlight Beams (depth-write off)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glUniform1f(uSolidAlpha, 0.24f)
        for (lm in world.landmarks) {
            if (lm.type != LandmarkType.LIGHTHOUSE) continue
            val beamYaw = (world.worldTime * 0.72f + lm.yaw) * Math3D.RAD_TO_DEG
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, lm.x, lm.y + 9.9f * lm.scale, lm.z)
            Matrix.rotateM(modelMatrix, 0, beamYaw, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, lm.scale, lm.scale, lm.scale)
            drawSolid(lighthouseBeamMesh, 0f, emissive = 1.0f)
        }
        GLES30.glUniform1f(uSolidAlpha, 1.0f)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)
    }

    /**
     * Renders the 3D Fortress Courtyard interior turn-based battle stage:
     * - Crew stands on screen-left (+X side), facing -X (-90°)
     * - Garrison enemies stand on screen-right (-X side), facing +X (+90°)
     */
    private fun drawFortressBattleObjects(shadow: Boolean) {
        val courtyard = courtyardMeshes[world.biome]
        if (courtyard != null) {
            Matrix.setIdentityM(modelMatrix, 0)
            drawSolid(courtyard, 0f)
        }

        val battle = world.fortressBattle ?: return

        // Player Crew on screen-left (+X), facing right (-X => yaw -90 deg)
        val totalCrew = world.crew.size
        for ((idx, member) in world.crew.withIndex()) {
            if (!member.isAlive) continue
            val (bx, bz) = world.crewBattlePos(idx, totalCrew)
            val lunge = sin(member.animProgress * PI.toFloat()) * 2.2f
            val idleBob = sin(world.worldTime * 3.0f + idx * 0.9f) * 0.08f
            val px = bx - lunge
            val pz = bz

            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, px, idleBob, pz)
            Matrix.rotateM(modelMatrix, 0, -90f, 0f, 1f, 0f)
            val mesh = crewRoleMeshes[member.role] ?: continue
            drawSolid(mesh, member.hitFlash)

            if (!shadow) {
                // Active crew golden highlight ring
                if (battle.turnPhase == BattleTurnPhase.PLAYER_INPUT && idx == battle.activeCrewIndex) {
                    val pulse = 1.45f + 0.14f * sin(world.worldTime * 5.2f)
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, px, 0.08f, pz)
                    Matrix.rotateM(modelMatrix, 0, world.worldTime * 48f, 0f, 1f, 0f)
                    Matrix.scaleM(modelMatrix, 0, pulse, 1f, pulse)
                    drawSolidTinted(dockRingMesh, Vec3(1.1f, 0.92f, 0.25f), 0f, emissive = 0.9f)
                }
                if (member.guarding) {
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, px, 0.08f, pz)
                    Matrix.scaleM(modelMatrix, 0, 1.35f, 1f, 1.35f)
                    drawSolidTinted(dockRingMesh, Vec3(0.32f, 0.78f, 1.05f), 0f, emissive = 0.7f)
                }
                drawWorldHealthBar(px, 3.65f, pz, member.hp.toFloat() / member.maxHp.coerceAtLeast(1), 2.1f)
            }
        }

        // Garrison Enemies on screen-right (-X), facing left (+X => yaw +90 deg)
        val totalEnemies = battle.enemies.size
        for ((idx, enemy) in battle.enemies.withIndex()) {
            if (!enemy.isAlive) continue
            val (bx, bz) = world.enemyBattlePos(idx, totalEnemies)
            val lunge = sin(enemy.animProgress * PI.toFloat()) * 2.2f
            val idleBob = sin(world.worldTime * 2.7f + idx * 1.1f) * 0.08f
            val px = bx + lunge
            val pz = bz
            val scale = if (enemy.archetype.isBoss) 1.32f else 1.0f

            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, px, idleBob, pz)
            Matrix.rotateM(modelMatrix, 0, 90f, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, scale, scale, scale)
            val mesh = garrisonMeshes[enemy.archetype] ?: continue
            drawSolid(mesh, enemy.hitFlash)

            if (!shadow) {
                if (idx == battle.selectedTargetIndex) {
                    val pulse = (1.45f * scale) + 0.14f * sin(world.worldTime * 6.0f)
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, px, 0.08f, pz)
                    Matrix.rotateM(modelMatrix, 0, -world.worldTime * 54f, 0f, 1f, 0f)
                    Matrix.scaleM(modelMatrix, 0, pulse, 1f, pulse)
                    drawSolidTinted(dockRingMesh, Vec3(1.15f, 0.25f, 0.22f), 0f, emissive = 0.95f)
                }
                drawWorldHealthBar(px, 3.65f * scale + 0.2f, pz, enemy.hp.toFloat() / enemy.maxHp.coerceAtLeast(1), 2.4f * scale)
            }
        }

        if (shadow) return

        // Turn-based projectile FX arcs
        for (fx in battle.fxList) {
            val t = fx.progress.coerceIn(0f, 1f)
            val px = Math3D.lerp(fx.x, fx.tx, t)
            val pz = Math3D.lerp(fx.z, fx.tz, t)
            val py = Math3D.lerp(fx.y, fx.ty, t) + sin(t * PI.toFloat()) * 1.8f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, px, py, pz)
            Matrix.scaleM(modelMatrix, 0, fx.size, fx.size, fx.size)
            drawSolidTinted(particleMesh, fx.color, 0.3f, emissive = 1.0f)
        }

        // Particles inside courtyard
        for (pt in world.particles) {
            val frac = (pt.life / pt.maxLife).coerceIn(0f, 1f)
            val s = pt.size * (0.4f + frac * 0.6f)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, pt.x, pt.y, pt.z)
            Matrix.scaleM(modelMatrix, 0, s, s, s)
            drawSolidTinted(particleMesh, pt.color, 0.15f, emissive = 0.65f)
        }
    }

    private fun drawWorldHealthBar(x: Float, y: Float, z: Float, fracRaw: Float, width: Float) {
        val frac = fracRaw.coerceIn(0f, 1f)
        // Dark background bar
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.scaleM(modelMatrix, 0, width, 0.26f, 0.26f)
        drawSolidTinted(particleMesh, Vec3(0.14f, 0.08f, 0.08f), 0f, emissive = 0.4f)

        // Colored fill bar
        val fillW = (width * frac).coerceAtLeast(0.15f)
        val fillColor = when {
            frac > 0.5f -> Vec3(0.24f, 0.88f, 0.42f)
            frac > 0.25f -> Vec3(0.98f, 0.78f, 0.14f)
            else -> Vec3(0.98f, 0.24f, 0.20f)
        }
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x + (width - fillW) * 0.5f, y + 0.06f, z)
        Matrix.scaleM(modelMatrix, 0, fillW, 0.28f, 0.30f)
        drawSolidTinted(particleMesh, fillColor, 0f, emissive = 0.85f)
    }

    private fun shipMeshFor(type: EnemyType): Mesh = when (type) {
        EnemyType.ADMIRAL_BOSS -> admiralBossMesh
        EnemyType.GALLEON -> galleonMesh
        EnemyType.MORTAR_FRIGATE -> frigateMesh
        EnemyType.FIRESHIP -> fireshipMesh
        EnemyType.SLOOP -> sloopMesh
    }

    private fun drawWater(
        fogR: Float, fogG: Float, fogB: Float,
        sunR: Float, sunG: Float, sunB: Float
    ) {
        waterShader.use()
        Matrix.setIdentityM(modelMatrix, 0)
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
        GLES30.glUniform3f(uWaterSunColor, sunR, sunG, sunB)
        GLES30.glUniform3f(uWaterDeep, b.waterDeep.x, b.waterDeep.y, b.waterDeep.z)
        GLES30.glUniform3f(uWaterShallow, b.waterShallow.x, b.waterShallow.y, b.waterShallow.z)
        GLES30.glUniform3f(uWaterCamPos, camWorldX, camWorldY, camWorldZ)
        GLES30.glUniformMatrix4fv(uWaterLightVP, 1, false, lightVP, 0)
        GLES30.glUniform1i(uWaterShadowMap, 1)
        GLES30.glUniform1f(uWaterShadowTexel, 1f / shadowMap.size)
        GLES30.glUniform3f(uWaterFogColor, fogR, fogG, fogB)
        GLES30.glUniform1f(uWaterFogStart, 58f)
        GLES30.glUniform1f(uWaterFogEnd, 138f)

        waterMesh.draw()
    }

    private fun drawSolid(mesh: Mesh, flash: Float, emissive: Float = 0f) {
        if (shadowPassActive) { drawDepth(mesh); return }
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(uSolidMvp, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(uSolidModel, 1, false, modelMatrix, 0)
        GLES30.glUniform3f(uSolidTint, 1f, 1f, 1f)
        GLES30.glUniform1f(uSolidFlash, flash)
        GLES30.glUniform1f(uSolidEmissive, emissive)
        mesh.draw()
    }

    private fun drawDepth(mesh: Mesh) {
        Matrix.multiplyMM(mvpMatrix, 0, lightVP, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(uDepthMvp, 1, false, mvpMatrix, 0)
        mesh.draw()
    }

    private fun drawSolidTinted(mesh: Mesh, tint: Vec3, flash: Float, emissive: Float = 0f) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(uSolidMvp, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(uSolidModel, 1, false, modelMatrix, 0)
        GLES30.glUniform3f(uSolidTint, tint.x, tint.y, tint.z)
        GLES30.glUniform1f(uSolidFlash, flash)
        GLES30.glUniform1f(uSolidEmissive, emissive)
        mesh.draw()
    }
}
