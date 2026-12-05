package com.overboard3d.engine

import android.opengl.GLES30
import com.overboard3d.game.ArchStyle
import com.overboard3d.game.Biome
import com.overboard3d.game.CrewRole
import com.overboard3d.game.GarrisonArchetype
import com.overboard3d.game.WallStyle
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Interleaved vertex buffer mesh (pos: 3, normal: 3, color: 3) = 9 floats per vertex.
 */
class Mesh(private val vertices: FloatArray) {
    private var vboId: Int = 0
    private var vaoId: Int = 0
    val vertexCount: Int = vertices.size / 9

    fun upload() {
        val vaos = IntArray(1)
        val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)
        vaoId = vaos[0]
        vboId = vbos[0]

        val buffer: FloatBuffer = ByteBuffer.allocateDirect(vertices.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(vertices)
        buffer.position(0)

        GLES30.glBindVertexArray(vaoId)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertices.size * 4, buffer, GLES30.GL_STATIC_DRAW)

        val stride = 9 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, stride, 6 * 4)

        GLES30.glBindVertexArray(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    fun draw() {
        if (vaoId == 0) return
        GLES30.glBindVertexArray(vaoId)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, vertexCount)
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        if (vboId != 0) GLES30.glDeleteBuffers(1, intArrayOf(vboId), 0)
        if (vaoId != 0) GLES30.glDeleteVertexArrays(1, intArrayOf(vaoId), 0)
        vboId = 0
        vaoId = 0
    }
}

/**
 * Procedural low-poly 3D mesh builder with outward-facing CCW normals.
 */
class MeshBuilder {
    private val data = ArrayList<Float>(1024)

    fun addTriangle(a: Vec3, b: Vec3, c: Vec3, color: Vec3) {
        val n = (b - a).cross(c - a).normalized()
        pushVertex(a, n, color)
        pushVertex(b, n, color)
        pushVertex(c, n, color)
    }

    fun addQuad(a: Vec3, b: Vec3, c: Vec3, d: Vec3, color: Vec3) {
        addTriangle(a, b, c, color)
        addTriangle(a, c, d, color)
    }

    fun addBox(cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float, color: Vec3) {
        val hx = sx * 0.5f
        val hy = sy * 0.5f
        val hz = sz * 0.5f
        val p000 = Vec3(cx - hx, cy - hy, cz - hz)
        val p100 = Vec3(cx + hx, cy - hy, cz - hz)
        val p110 = Vec3(cx + hx, cy + hy, cz - hz)
        val p010 = Vec3(cx - hx, cy + hy, cz - hz)
        val p001 = Vec3(cx - hx, cy - hy, cz + hz)
        val p101 = Vec3(cx + hx, cy - hy, cz + hz)
        val p111 = Vec3(cx + hx, cy + hy, cz + hz)
        val p011 = Vec3(cx - hx, cy + hy, cz + hz)

        addQuad(p001, p101, p111, p011, color) // +Z
        addQuad(p100, p000, p010, p110, color) // -Z
        addQuad(p101, p100, p110, p111, color) // +X
        addQuad(p000, p001, p011, p010, color) // -X
        addQuad(p011, p111, p110, p010, color) // +Y
        addQuad(p000, p100, p101, p001, color) // -Y
    }

    /** Box rotated by yaw (Y), pitch (X), and roll (Z) in radians around its center. */
    fun addOrientedBox(
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        yaw: Float = 0f, pitch: Float = 0f, roll: Float = 0f,
        color: Vec3
    ) {
        val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
        val cyw = cos(yaw); val syw = sin(yaw)
        val cp = cos(pitch); val sp = sin(pitch)
        val cr = cos(roll); val sr = sin(roll)

        fun xf(lx: Float, ly: Float, lz: Float): Vec3 {
            // Roll (Z) -> Pitch (X) -> Yaw (Y)
            val rx = lx * cr - ly * sr
            val ry = lx * sr + ly * cr
            val px = rx
            val py = ry * cp - lz * sp
            val pz = ry * sp + lz * cp
            val yx = px * cyw + pz * syw
            val yz = -px * syw + pz * cyw
            return Vec3(cx + yx, cy + py, cz + yz)
        }

        val p000 = xf(-hx, -hy, -hz); val p100 = xf(hx, -hy, -hz)
        val p110 = xf(hx, hy, -hz);   val p010 = xf(-hx, hy, -hz)
        val p001 = xf(-hx, -hy, hz);  val p101 = xf(hx, -hy, hz)
        val p111 = xf(hx, hy, hz);    val p011 = xf(-hx, hy, hz)

        addQuad(p001, p101, p111, p011, color)
        addQuad(p100, p000, p010, p110, color)
        addQuad(p101, p100, p110, p111, color)
        addQuad(p000, p001, p011, p010, color)
        addQuad(p011, p111, p110, p010, color)
        addQuad(p000, p100, p101, p001, color)
    }

    /** Regular prism with outward-facing CCW triangles. */
    fun addPrism(
        cx: Float, cy: Float, cz: Float,
        bottomRadius: Float, topRadius: Float, height: Float,
        sides: Int, color: Vec3
    ) {
        val y0 = cy
        val y1 = cy + height
        val topCenter = Vec3(cx, y1, cz)
        val botCenter = Vec3(cx, y0, cz)

        for (i in 0 until sides) {
            val a0 = (2.0 * PI * i / sides).toFloat()
            val a1 = (2.0 * PI * (i + 1) / sides).toFloat()
            val b0 = Vec3(cx + cos(a0) * bottomRadius, y0, cz + sin(a0) * bottomRadius)
            val b1 = Vec3(cx + cos(a1) * bottomRadius, y0, cz + sin(a1) * bottomRadius)
            val t0 = Vec3(cx + cos(a0) * topRadius, y1, cz + sin(a0) * topRadius)
            val t1 = Vec3(cx + cos(a1) * topRadius, y1, cz + sin(a1) * topRadius)

            addQuad(b1, b0, t0, t1, color)
            if (topRadius > 0.001f) addTriangle(topCenter, t1, t0, color)
            if (bottomRadius > 0.001f) addTriangle(botCenter, b0, b1, color)
        }
    }

    /**
     * Irregular organic faceted prism with per-vertex radius factors so islands, cliffs,
     * volcanoes, and icebergs look sculpted instead of smooth geometric cones.
     */
    fun addOrganicPrism(
        cx: Float, cy: Float, cz: Float,
        bottomRadius: Float, topRadius: Float, height: Float,
        radialFactors: FloatArray,
        topColor: Vec3,
        sideColor: Vec3
    ) {
        val sides = radialFactors.size
        val y0 = cy
        val y1 = cy + height
        val topCenter = Vec3(cx, y1, cz)
        val botCenter = Vec3(cx, y0, cz)

        for (i in 0 until sides) {
            val next = (i + 1) % sides
            val a0 = (2.0 * PI * i / sides).toFloat()
            val a1 = (2.0 * PI * (i + 1) / sides).toFloat()
            val f0 = radialFactors[i]
            val f1 = radialFactors[next]
            val b0 = Vec3(cx + cos(a0) * bottomRadius * f0, y0, cz + sin(a0) * bottomRadius * f0)
            val b1 = Vec3(cx + cos(a1) * bottomRadius * f1, y0, cz + sin(a1) * bottomRadius * f1)
            val t0 = Vec3(cx + cos(a0) * topRadius * f0, y1, cz + sin(a0) * topRadius * f0)
            val t1 = Vec3(cx + cos(a1) * topRadius * f1, y1, cz + sin(a1) * topRadius * f1)

            val shade = if (i % 2 == 0) sideColor else sideColor * 0.92f
            addQuad(b1, b0, t0, t1, shade)
            if (topRadius > 0.001f) addTriangle(topCenter, t1, t0, topColor)
            if (bottomRadius > 0.001f) addTriangle(botCenter, b0, b1, sideColor * 0.7f)
        }
    }

    /** Gable roof house with warm glowing windows. */
    fun addCottage(
        cx: Float, cy: Float, cz: Float,
        w: Float, h: Float, d: Float,
        wallColor: Vec3, roofColor: Vec3, windowColor: Vec3
    ) {
        addBox(cx, cy + h * 0.5f, cz, w, h, d, wallColor)
        val ry = cy + h
        val ridgeH = h * 0.55f
        val hw = w * 0.56f
        val hd = d * 0.56f

        val fl = Vec3(cx - hw, ry, cz + hd)
        val fr = Vec3(cx + hw, ry, cz + hd)
        val bl = Vec3(cx - hw, ry, cz - hd)
        val br = Vec3(cx + hw, ry, cz - hd)
        val rf = Vec3(cx, ry + ridgeH, cz + hd)
        val rb = Vec3(cx, ry + ridgeH, cz - hd)

        addQuad(bl, fl, rf, rb, roofColor)
        addQuad(fr, br, rb, rf, roofColor * 0.90f)
        addTriangle(fl, fr, rf, wallColor * 0.9f)
        addTriangle(br, bl, rb, wallColor * 0.9f)

        // Glowing warm windows on front and side
        addBox(cx - w * 0.22f, cy + h * 0.52f, cz + d * 0.51f, w * 0.20f, h * 0.26f, 0.06f, windowColor)
        addBox(cx + w * 0.22f, cy + h * 0.52f, cz + d * 0.51f, w * 0.20f, h * 0.26f, 0.06f, windowColor)
        addBox(cx + w * 0.51f, cy + h * 0.52f, cz, 0.06f, h * 0.26f, d * 0.24f, windowColor)
    }

    /** Curved tropical palm tree with leaning trunk & fanning fronds. */
    fun addPalmTree(cx: Float, cy: Float, cz: Float, scale: Float, leanAngle: Float) {
        val trunk = Vec3(0.48f, 0.31f, 0.16f)
        val frond = Vec3(0.16f, 0.60f, 0.20f)
        val frondDark = Vec3(0.12f, 0.46f, 0.17f)
        val dx = cos(leanAngle) * 0.14f * scale
        val dz = sin(leanAngle) * 0.14f * scale

        addOrientedBox(cx + dx * 0.4f, cy + 0.22f * scale, cz + dz * 0.4f, 0.11f * scale, 0.45f * scale, 0.11f * scale, yaw = leanAngle, roll = -0.18f, color = trunk)
        addOrientedBox(cx + dx * 1.1f, cy + 0.60f * scale, cz + dz * 1.1f, 0.09f * scale, 0.42f * scale, 0.09f * scale, yaw = leanAngle, roll = -0.28f, color = trunk * 1.08f)

        val topX = cx + dx * 1.6f
        val topY = cy + 0.82f * scale
        val topZ = cz + dz * 1.6f
        for (i in 0 until 5) {
            val fa = leanAngle + (2.0 * PI * i / 5.0).toFloat()
            val fx = topX + cos(fa) * 0.24f * scale
            val fz = topZ + sin(fa) * 0.24f * scale
            addOrientedBox(
                fx, topY - 0.03f * scale, fz,
                0.48f * scale, 0.05f * scale, 0.16f * scale,
                yaw = -fa, roll = -0.32f,
                color = if (i % 2 == 0) frond else frondDark
            )
        }
    }

    private fun pushVertex(p: Vec3, n: Vec3, c: Vec3) {
        data.add(p.x); data.add(p.y); data.add(p.z)
        data.add(n.x); data.add(n.y); data.add(n.z)
        data.add(c.x); data.add(c.y); data.add(c.z)
    }

    fun build(): Mesh = Mesh(data.toFloatArray())
}

object MeshFactory {

    /**
     * Low-poly pirate ship facing +Z (bow at +Z, stern at -Z).
     */
    fun createPirateShip(
        hullColor: Vec3,
        deckColor: Vec3,
        sailColor: Vec3,
        flagColor: Vec3,
        scale: Float = 1.0f
    ): Mesh {
        val mb = MeshBuilder()
        val s = scale
        val darkWood = hullColor * 0.68f
        val cannonIron = Vec3(0.20f, 0.22f, 0.25f)
        val goldTrim = Vec3(0.86f, 0.68f, 0.22f)

        // Main hull body
        mb.addBox(0f, 0.35f * s, -0.1f * s, 1.55f * s, 0.72f * s, 2.35f * s, hullColor)
        // Lower keel
        mb.addBox(0f, -0.10f * s, -0.05f * s, 1.15f * s, 0.35f * s, 2.0f * s, darkWood)
        // Gunwale trim
        mb.addBox(-0.77f * s, 0.78f * s, -0.1f * s, 0.10f * s, 0.18f * s, 2.35f * s, darkWood)
        mb.addBox(0.77f * s, 0.78f * s, -0.1f * s, 0.10f * s, 0.18f * s, 2.35f * s, darkWood)
        // Deck planks
        mb.addBox(0f, 0.73f * s, -0.08f * s, 1.38f * s, 0.08f * s, 2.20f * s, deckColor)
        // Stern castle (quarterdeck) + stern lantern
        mb.addBox(0f, 1.02f * s, -0.95f * s, 1.48f * s, 0.56f * s, 0.75f * s, hullColor)
        mb.addBox(0f, 1.33f * s, -0.95f * s, 1.36f * s, 0.08f * s, 0.65f * s, deckColor)
        mb.addBox(0f, 1.52f * s, -1.32f * s, 0.24f * s, 0.28f * s, 0.24f * s, goldTrim)

        // Pointed bow wedge (+Z)
        val bowTipTop = Vec3(0f, 0.80f * s, 2.05f * s)
        val bowTipBot = Vec3(0f, -0.10f * s, 1.65f * s)
        val blTop = Vec3(-0.775f * s, 0.71f * s, 1.075f * s)
        val brTop = Vec3(0.775f * s, 0.71f * s, 1.075f * s)
        val blBot = Vec3(-0.575f * s, -0.20f * s, 0.95f * s)
        val brBot = Vec3(0.575f * s, -0.20f * s, 0.95f * s)

        mb.addQuad(blBot, bowTipBot, bowTipTop, blTop, hullColor)
        mb.addQuad(bowTipBot, brBot, brTop, bowTipTop, hullColor)
        mb.addTriangle(blTop, bowTipTop, brTop, deckColor)

        // Bowsprit spar
        mb.addBox(0f, 0.92f * s, 2.25f * s, 0.14f * s, 0.14f * s, 1.15f * s, darkWood)

        // Side broadside cannons (3 per side)
        for (i in -1..1) {
            val zOff = i * 0.62f * s
            mb.addBox(-0.88f * s, 0.62f * s, zOff, 0.36f * s, 0.16f * s, 0.16f * s, cannonIron)
            mb.addBox(0.88f * s, 0.62f * s, zOff, 0.36f * s, 0.16f * s, 0.16f * s, cannonIron)
        }

        // Main mast, crow's nest & yardarm
        mb.addBox(0f, 2.15f * s, 0.05f * s, 0.18f * s, 2.85f * s, 0.18f * s, darkWood)
        mb.addBox(0f, 2.65f * s, 0.12f * s, 2.05f * s, 0.12f * s, 0.12f * s, darkWood)
        mb.addBox(0f, 3.35f * s, 0.05f * s, 0.42f * s, 0.22f * s, 0.42f * s, darkWood)

        // Billowing main sail & stripe
        mb.addBox(0f, 2.05f * s, 0.28f * s, 1.85f * s, 1.12f * s, 0.12f * s, sailColor)
        mb.addBox(0f, 2.05f * s, 0.35f * s, 1.82f * s, 0.22f * s, 0.04f * s, flagColor * 0.9f)
        // Upper topsail
        mb.addBox(0f, 3.05f * s, 0.22f * s, 1.22f * s, 0.58f * s, 0.10f * s, sailColor * 0.94f)

        // Fore mast & smaller sail
        mb.addBox(0f, 1.75f * s, 0.95f * s, 0.14f * s, 2.0f * s, 0.14f * s, darkWood)
        mb.addBox(0f, 1.85f * s, 1.12f * s, 1.25f * s, 0.80f * s, 0.10f * s, sailColor * 0.92f)

        // Pirate pennant flag at top of main mast
        mb.addBox(0f, 3.66f * s, -0.22f * s, 0.08f * s, 0.36f * s, 0.72f * s, flagColor)

        return mb.build()
    }

    /** Stone coastal cannon tower bastion. */
    fun createCoastalTower(): Mesh {
        val mb = MeshBuilder()
        val stone = Vec3(0.56f, 0.55f, 0.50f)
        val darkStone = Vec3(0.38f, 0.37f, 0.35f)
        val trim = Vec3(0.70f, 0.64f, 0.54f)
        val flag = Vec3(0.84f, 0.18f, 0.16f)

        // Wide sloped foundation plinth
        mb.addPrism(0f, -0.6f, 0f, 2.25f, 1.92f, 0.95f, 8, darkStone)
        // Octagonal tower shaft
        mb.addPrism(0f, 0.35f, 0f, 1.9f, 1.55f, 2.25f, 8, stone)
        // Battlement parapet ring
        mb.addPrism(0f, 2.6f, 0f, 1.82f, 1.82f, 0.48f, 8, darkStone)
        // Merlons around the top
        for (i in 0 until 8) {
            val a = (2.0 * PI * i / 8.0).toFloat()
            mb.addBox(cos(a) * 1.50f, 3.24f, sin(a) * 1.50f, 0.48f, 0.44f, 0.48f, trim)
        }
        // Banner pole on edge
        mb.addBox(-1.35f, 4.1f, -0.95f, 0.10f, 1.6f, 0.10f, darkStone)
        mb.addBox(-1.35f, 4.6f, -1.30f, 0.08f, 0.45f, 0.72f, flag)
        return mb.build()
    }

    /** Rotating bronze/iron turret mounted atop a coastal tower (faces +Z). */
    fun createTowerTurret(): Mesh {
        val mb = MeshBuilder()
        val iron = Vec3(0.24f, 0.25f, 0.28f)
        val bronze = Vec3(0.68f, 0.50f, 0.24f)
        mb.addPrism(0f, 0f, 0f, 0.88f, 0.72f, 0.78f, 8, bronze)
        mb.addBox(0f, 0.48f, 0.95f, 0.34f, 0.34f, 1.68f, iron)
        mb.addBox(0f, 0.48f, 1.78f, 0.46f, 0.46f, 0.24f, bronze)
        return mb.build()
    }

    /**
     * Biome-tailored organic faceted island with irregular silhouette, shoreline surf foam ring,
     * stepped cliffs, and biome-authentic flora / lava / glacial formations.
     */
    fun createBiomeIsland(biome: Biome, seed: Int): Mesh {
        val mb = MeshBuilder()
        val rng = Random(seed + biome.ordinal * 997)
        val sides = 12
        val baseNoise = FloatArray(sides) { 0.82f + rng.nextFloat() * 0.34f }
        val midNoise = FloatArray(sides) { baseNoise[it] * (0.76f + rng.nextFloat() * 0.24f) }
        val peakNoise = FloatArray(sides) { midNoise[it] * (0.65f + rng.nextFloat() * 0.28f) }

        val foam = when (biome) {
            Biome.VOLCANIC -> Vec3(0.45f, 0.30f, 0.24f)
            Biome.STORM -> Vec3(0.55f, 0.66f, 0.76f)
            else -> Vec3(0.84f, 0.93f, 0.98f)
        }
        // Subtle shoreline surf skirt right at water level
        val foamNoise = FloatArray(sides) { baseNoise[it] * 1.07f }
        mb.addOrganicPrism(0f, -0.18f, 0f, 1.08f, 1.02f, 0.24f, foamNoise, foam, foam * 0.85f)

        when (biome) {
            Biome.TROPICAL -> {
                val sand = Vec3(0.88f, 0.78f, 0.50f)
                val cliff = Vec3(0.54f, 0.47f, 0.39f)
                val grass = Vec3(0.24f, 0.60f, 0.24f)
                val grassBright = Vec3(0.32f, 0.68f, 0.26f)

                mb.addOrganicPrism(0f, -0.30f, 0f, 1.02f, 0.90f, 0.56f, baseNoise, sand, sand * 0.88f)
                mb.addOrganicPrism(0.06f, 0.26f, -0.04f, 0.78f, 0.60f, 0.78f, midNoise, grass, cliff)
                mb.addOrganicPrism(-0.08f, 1.04f, 0.06f, 0.50f, 0.22f, 0.58f, peakNoise, grassBright, cliff * 0.9f)

                // Secondary rocky bluff lobe
                mb.addPrism(0.38f, 0.12f, 0.28f, 0.34f, 0.16f, 0.64f, 6, cliff * 0.95f)
                mb.addPrism(-0.34f, 0.10f, -0.32f, 0.28f, 0.12f, 0.42f, 5, cliff * 0.86f)

                // Curved multi-frond palm groves
                for (i in 0 until 4) {
                    val a = rng.nextFloat() * (2.0 * PI).toFloat()
                    val d = 0.22f + rng.nextFloat() * 0.32f
                    mb.addPalmTree(cos(a) * d, 1.02f + (if (d < 0.32f) 0.48f else 0.0f), sin(a) * d, 0.62f + rng.nextFloat() * 0.22f, a)
                }
            }

            Biome.STORM -> {
                val wetRock = Vec3(0.24f, 0.27f, 0.32f)
                val slate = Vec3(0.34f, 0.38f, 0.44f)
                val moss = Vec3(0.20f, 0.34f, 0.28f)

                mb.addOrganicPrism(0f, -0.32f, 0f, 1.02f, 0.86f, 0.66f, baseNoise, wetRock, wetRock * 0.82f)
                mb.addOrganicPrism(0.04f, 0.34f, 0.02f, 0.76f, 0.54f, 1.05f, midNoise, moss, slate)
                mb.addOrganicPrism(-0.10f, 1.38f, -0.05f, 0.44f, 0.10f, 0.92f, peakNoise, slate, wetRock)
                // Jagged sea stack needles
                mb.addPrism(0.42f, 0.15f, -0.26f, 0.26f, 0.05f, 1.25f, 5, slate * 0.9f)
                mb.addPrism(-0.36f, 0.15f, 0.34f, 0.24f, 0.06f, 0.95f, 5, wetRock * 1.1f)
            }

            Biome.VOLCANIC -> {
                val basalt = Vec3(0.18f, 0.16f, 0.18f)
                val ash = Vec3(0.30f, 0.25f, 0.24f)
                val lava = Vec3(1.15f, 0.42f, 0.08f) // bright molten magma for bloom

                mb.addOrganicPrism(0f, -0.32f, 0f, 1.04f, 0.88f, 0.62f, baseNoise, ash, basalt)
                mb.addOrganicPrism(0f, 0.30f, 0f, 0.78f, 0.56f, 0.98f, midNoise, basalt * 1.15f, basalt)
                mb.addOrganicPrism(0f, 1.28f, 0f, 0.48f, 0.28f, 0.76f, peakNoise, ash, basalt * 0.88f)
                // Glowing magma pool on summit & fissure vein down the flank
                mb.addPrism(0f, 1.98f, 0f, 0.22f, 0.24f, 0.12f, 7, lava)
                mb.addOrientedBox(0.34f, 1.05f, 0.18f, 0.12f, 1.15f, 0.16f, yaw = 0.5f, roll = 0.38f, color = lava)
                // Jagged basalt shards
                mb.addPrism(-0.44f, 0.12f, 0.22f, 0.24f, 0.05f, 0.92f, 5, basalt * 1.1f)
            }

            Biome.ARCTIC -> {
                val deepIce = Vec3(0.32f, 0.66f, 0.86f)
                val glacier = Vec3(0.68f, 0.88f, 0.97f)
                val snow = Vec3(0.94f, 0.97f, 1.00f)

                // Crystalline faceted glacial iceberg — zero palm trees!
                mb.addOrganicPrism(0f, -0.32f, 0f, 1.04f, 0.90f, 0.55f, baseNoise, glacier, deepIce)
                mb.addOrganicPrism(0.05f, 0.23f, -0.04f, 0.76f, 0.48f, 1.10f, midNoise, snow, glacier)
                mb.addOrganicPrism(-0.08f, 1.32f, 0.06f, 0.42f, 0.08f, 0.95f, peakNoise, snow, glacier * 0.96f)
                // Angular ice crystal shards
                mb.addPrism(0.40f, 0.12f, 0.30f, 0.28f, 0.04f, 1.20f, 5, glacier)
                mb.addPrism(-0.38f, 0.10f, -0.30f, 0.26f, 0.05f, 0.90f, 5, snow)
            }
        }

        return mb.build()
    }

    /**
     * Unit-sized oriented sea wall (`X: -1..1`, `Z: -1..1`, `Y: 0..1`) scaled by `(halfW, height, halfL)`.
     */
    fun createSeaWall(style: WallStyle): Mesh {
        val mb = MeshBuilder()
        when (style) {
            WallStyle.STONE_FORT -> {
                val stone = Vec3(0.56f, 0.54f, 0.48f)
                val darkStone = Vec3(0.40f, 0.39f, 0.36f)
                val trim = Vec3(0.70f, 0.65f, 0.56f)
                // Main solid seawall block extending slightly below waterline
                mb.addBox(0f, 0.42f, 0f, 2.0f, 0.98f, 2.0f, stone)
                // Top parapet walkway ledge
                mb.addBox(0f, 0.94f, 0f, 2.06f, 0.12f, 2.06f, darkStone)
                // Crenellated merlons along length
                for (i in -2..2) {
                    val x = i * 0.42f
                    mb.addBox(x, 1.07f, 0.82f, 0.24f, 0.16f, 0.28f, trim)
                    mb.addBox(x, 1.07f, -0.82f, 0.24f, 0.16f, 0.28f, trim)
                }
            }

            WallStyle.WOOD_PIER -> {
                val plank = Vec3(0.64f, 0.44f, 0.24f)
                val piling = Vec3(0.38f, 0.24f, 0.12f)
                val crate = Vec3(0.78f, 0.58f, 0.30f)
                // Pier deck sitting just above waves
                mb.addBox(0f, 0.82f, 0f, 2.0f, 0.18f, 2.0f, plank)
                // Side edge beams
                mb.addBox(0f, 0.92f, 0.94f, 2.0f, 0.10f, 0.12f, piling)
                mb.addBox(0f, 0.92f, -0.94f, 2.0f, 0.10f, 0.12f, piling)
                // Support pilings plunging into sea + mooring bollards
                for (ix in -2..2) {
                    val px = ix * 0.45f
                    mb.addBox(px, 0.42f, 0.82f, 0.14f, 1.05f, 0.14f, piling)
                    mb.addBox(px, 0.42f, -0.82f, 0.14f, 1.05f, 0.14f, piling)
                }
                // Cargo crates resting on the pier
                mb.addBox(-0.45f, 1.05f, 0.25f, 0.26f, 0.26f, 0.38f, crate)
                mb.addBox(0.55f, 1.04f, -0.22f, 0.24f, 0.24f, 0.32f, crate * 0.88f)
            }

            WallStyle.CLIFF_RIDGE -> {
                val rock = Vec3(0.44f, 0.40f, 0.36f)
                val rockDark = Vec3(0.32f, 0.29f, 0.27f)
                val cap = Vec3(0.28f, 0.50f, 0.26f)
                // Stepped faceted coastal ridge
                mb.addBox(0f, 0.28f, 0f, 2.04f, 0.72f, 2.04f, rockDark)
                mb.addBox(0f, 0.68f, 0f, 1.82f, 0.42f, 1.66f, rock)
                mb.addBox(-0.35f, 0.94f, 0.08f, 0.92f, 0.32f, 1.24f, cap)
                mb.addBox(0.42f, 0.98f, -0.10f, 0.86f, 0.38f, 1.18f, rock * 1.08f)
            }

            WallStyle.VOLCANIC_WALL -> {
                val basalt = Vec3(0.18f, 0.16f, 0.18f)
                val ash = Vec3(0.30f, 0.24f, 0.23f)
                val lava = Vec3(1.10f, 0.38f, 0.08f)
                mb.addBox(0f, 0.38f, 0f, 2.02f, 0.92f, 2.02f, basalt)
                mb.addBox(0f, 0.86f, 0f, 1.72f, 0.34f, 1.54f, ash)
                // Glowing magma vein running along the basalt dike
                mb.addBox(0f, 0.52f, 0f, 1.90f, 0.10f, 2.06f, lava)
                mb.addBox(-0.45f, 1.06f, 0f, 0.56f, 0.26f, 0.95f, basalt * 1.15f)
                mb.addBox(0.45f, 1.10f, 0f, 0.58f, 0.32f, 0.88f, basalt * 1.15f)
            }

            WallStyle.ICE_RIDGE -> {
                val deepIce = Vec3(0.32f, 0.66f, 0.86f)
                val glacier = Vec3(0.68f, 0.88f, 0.98f)
                val snow = Vec3(0.94f, 0.98f, 1.00f)
                mb.addBox(0f, 0.32f, 0f, 2.02f, 0.80f, 2.02f, deepIce)
                mb.addBox(0f, 0.72f, 0f, 1.76f, 0.42f, 1.58f, glacier)
                mb.addBox(-0.42f, 1.02f, 0.06f, 0.76f, 0.38f, 1.12f, snow)
                mb.addBox(0.38f, 1.08f, -0.08f, 0.82f, 0.48f, 1.04f, glacier * 1.05f)
            }
        }
        return mb.build()
    }

    /**
     * Monumental bridge / sea-arch spanning X in [-1..+1] (scaled horizontally by spanHalf),
     * with solid end piers and high overhead arch deck so ships glide right underneath!
     */
    fun createSeaArch(style: ArchStyle): Mesh {
        val mb = MeshBuilder()
        val (primary, secondary, trim, lantern) = when (style) {
            ArchStyle.STONE_BRIDGE -> listOf(
                Vec3(0.60f, 0.56f, 0.48f), Vec3(0.42f, 0.40f, 0.36f),
                Vec3(0.74f, 0.68f, 0.56f), Vec3(1.10f, 0.82f, 0.25f)
            )
            ArchStyle.ROCK_ARCH -> listOf(
                Vec3(0.32f, 0.35f, 0.40f), Vec3(0.22f, 0.24f, 0.28f),
                Vec3(0.42f, 0.46f, 0.50f), Vec3(0.85f, 0.90f, 0.40f)
            )
            ArchStyle.IRON_BRIDGE -> listOf(
                Vec3(0.26f, 0.24f, 0.26f), Vec3(0.18f, 0.16f, 0.18f),
                Vec3(0.48f, 0.34f, 0.24f), Vec3(1.15f, 0.45f, 0.10f)
            )
            ArchStyle.ICE_ARCH -> listOf(
                Vec3(0.64f, 0.86f, 0.96f), Vec3(0.34f, 0.68f, 0.88f),
                Vec3(0.92f, 0.97f, 1.00f), Vec3(0.55f, 0.95f, 1.15f)
            )
        }

        // Left & right abutment piers at x = ±1.0 (world ±spanHalf)
        for (sign in listOf(-1f, 1f)) {
            val px = sign * 1.0f
            mb.addBox(px, 3.6f, 0f, 0.44f, 8.2f, 4.8f, primary)
            mb.addBox(px, 0.4f, 0f, 0.52f, 1.4f, 5.4f, secondary)
            // Pier cap + glowing lantern brazier
            mb.addBox(px, 8.0f, 0f, 0.50f, 0.7f, 5.2f, trim)
            mb.addBox(px, 8.9f, 1.8f, 0.14f, 1.1f, 0.9f, lantern)
            mb.addBox(px, 8.9f, -1.8f, 0.14f, 1.1f, 0.9f, lantern)
        }

        // Overhead curved arch deck (high enough for ship masts to pass under cleanly!)
        val segments = 7
        for (i in 0 until segments) {
            val t0 = -0.92f + (1.84f * i / segments)
            val t1 = -0.92f + (1.84f * (i + 1) / segments)
            val tm = (t0 + t1) * 0.5f
            val archRise = (1f - tm * tm) * 1.85f
            val y = 6.75f + archRise
            val segW = (t1 - t0) + 0.04f
            mb.addBox(tm, y, 0f, segW, 1.15f, 3.8f, primary)
            // Side parapets along bridge deck
            mb.addBox(tm, y + 0.82f, 1.75f, segW, 0.65f, 0.45f, trim)
            mb.addBox(tm, y + 0.82f, -1.75f, segW, 0.65f, 0.45f, trim)
        }

        // Arched supporting haunches near the piers
        mb.addOrientedBox(-0.74f, 5.75f, 0f, 0.42f, 1.25f, 3.4f, roll = 0.55f, color = secondary)
        mb.addOrientedBox(0.74f, 5.75f, 0f, 0.42f, 1.25f, 3.4f, roll = -0.55f, color = secondary)

        return mb.build()
    }

    /** Tall striped coastal lighthouse with glowing lantern room. */
    fun createLighthouse(): Mesh {
        val mb = MeshBuilder()
        val stone = Vec3(0.50f, 0.48f, 0.44f)
        val white = Vec3(0.95f, 0.93f, 0.88f)
        val red = Vec3(0.84f, 0.20f, 0.16f)
        val roof = Vec3(0.24f, 0.26f, 0.30f)
        val glow = Vec3(1.25f, 1.05f, 0.45f)

        mb.addPrism(0f, -0.5f, 0f, 2.6f, 2.2f, 1.5f, 8, stone)
        mb.addPrism(0f, 1.0f, 0f, 1.85f, 1.62f, 2.2f, 8, white)
        mb.addPrism(0f, 3.2f, 0f, 1.62f, 1.40f, 2.0f, 8, red)
        mb.addPrism(0f, 5.2f, 0f, 1.40f, 1.18f, 2.0f, 8, white)
        mb.addPrism(0f, 7.2f, 0f, 1.18f, 1.00f, 1.6f, 8, red)
        // Gallery balcony
        mb.addPrism(0f, 8.8f, 0f, 1.45f, 1.45f, 0.45f, 8, roof)
        // Glowing lantern chamber
        mb.addPrism(0f, 9.25f, 0f, 0.95f, 0.95f, 1.45f, 8, glow)
        // Conical dome cap
        mb.addPrism(0f, 10.7f, 0f, 1.25f, 0.12f, 1.35f, 8, roof)
        return mb.build()
    }

    /** Translucent rotating searchlight beam cone emanating from the lighthouse top (+Z). */
    fun createLighthouseBeam(): Mesh {
        val mb = MeshBuilder()
        val beamCol = Vec3(1.15f, 0.98f, 0.55f)
        val origin = Vec3(0f, 0f, 0f)
        val farL = Vec3(-3.8f, -3.5f, 24f)
        val farR = Vec3(3.8f, -3.5f, 24f)
        val farTop = Vec3(0f, -0.4f, 24f)
        mb.addTriangle(origin, farL, farR, beamCol)
        mb.addTriangle(origin, farR, farTop, beamCol)
        mb.addTriangle(origin, farTop, farL, beamCol)
        return mb.build()
    }

    /** Charming colonial coastal harbor village cluster (houses, red roofs, glowing windows). */
    fun createHarborVillage(): Mesh {
        val mb = MeshBuilder()
        val stucco1 = Vec3(0.92f, 0.87f, 0.74f)
        val stucco2 = Vec3(0.86f, 0.78f, 0.64f)
        val timber = Vec3(0.54f, 0.36f, 0.20f)
        val roofRed = Vec3(0.76f, 0.24f, 0.16f)
        val roofSlate = Vec3(0.32f, 0.38f, 0.46f)
        val winGlow = Vec3(1.15f, 0.88f, 0.32f)

        // Base stone terrace
        mb.addBox(0f, -0.1f, 0f, 7.2f, 0.9f, 5.6f, Vec3(0.52f, 0.50f, 0.45f))
        // 4 varied coastal houses
        mb.addCottage(-1.8f, 0.35f, -0.8f, 2.3f, 2.1f, 2.0f, stucco1, roofRed, winGlow)
        mb.addCottage(1.5f, 0.35f, -1.0f, 2.6f, 1.7f, 2.1f, stucco2, roofSlate, winGlow)
        mb.addCottage(-0.2f, 0.35f, 1.4f, 2.1f, 1.5f, 1.8f, timber, roofRed * 0.92f, winGlow)
        mb.addCottage(2.1f, 0.35f, 1.3f, 1.6f, 2.4f, 1.6f, stucco1 * 0.95f, roofRed, winGlow)
        return mb.build()
    }

    /** Dramatic half-submerged tilted pirate shipwreck jutting out of the sea. */
    fun createShipwreck(): Mesh {
        val mb = MeshBuilder()
        val hull = Vec3(0.32f, 0.22f, 0.15f)
        val dark = Vec3(0.20f, 0.14f, 0.10f)
        val sail = Vec3(0.76f, 0.72f, 0.62f)

        mb.addOrientedBox(0f, 0.45f, 0f, 2.4f, 1.35f, 5.2f, pitch = 0.26f, roll = 0.42f, color = hull)
        mb.addOrientedBox(-0.6f, 1.4f, 0.5f, 0.26f, 4.4f, 0.26f, pitch = 0.22f, roll = 0.52f, color = dark)
        mb.addOrientedBox(-1.1f, 2.4f, 0.7f, 2.2f, 0.22f, 0.22f, pitch = 0.15f, roll = 0.45f, color = dark)
        mb.addOrientedBox(-1.3f, 2.1f, 0.9f, 1.7f, 1.15f, 0.12f, pitch = 0.18f, roll = 0.45f, color = sail)
        // Exposed broken hull ribs
        for (i in -1..1) {
            mb.addOrientedBox(0.9f, 1.1f, i * 1.1f, 0.18f, 1.4f, 0.18f, roll = -0.35f, color = dark)
        }
        return mb.build()
    }

    /** Towering jagged smoking volcano vent with bright molten lava crater. */
    fun createVolcanoVent(): Mesh {
        val mb = MeshBuilder()
        val basalt = Vec3(0.18f, 0.15f, 0.17f)
        val rim = Vec3(0.32f, 0.22f, 0.20f)
        val lava = Vec3(1.30f, 0.42f, 0.08f)

        mb.addPrism(0f, -0.5f, 0f, 4.8f, 3.0f, 3.6f, 9, basalt)
        mb.addPrism(0f, 3.1f, 0f, 3.0f, 1.7f, 3.2f, 8, rim)
        // Bright glowing lava caldera on top
        mb.addPrism(0f, 6.22f, 0f, 1.38f, 1.45f, 0.35f, 8, lava)
        // Flowing lava tongues down the cone
        mb.addOrientedBox(1.55f, 4.2f, 0.4f, 0.45f, 3.8f, 0.45f, roll = 0.42f, color = lava)
        mb.addOrientedBox(-1.35f, 3.8f, -0.9f, 0.40f, 3.5f, 0.40f, roll = -0.45f, color = lava)
        return mb.build()
    }

    /** Dramatic towering crystalline glacial iceberg spire. */
    fun createIcebergSpire(): Mesh {
        val mb = MeshBuilder()
        val deepIce = Vec3(0.30f, 0.65f, 0.88f)
        val glacier = Vec3(0.68f, 0.88f, 0.98f)
        val snow = Vec3(0.95f, 0.98f, 1.00f)

        mb.addPrism(0f, -0.6f, 0f, 4.2f, 2.6f, 3.2f, 6, deepIce)
        mb.addPrism(-0.3f, 2.6f, 0.2f, 2.3f, 0.45f, 5.2f, 5, glacier)
        mb.addPrism(1.4f, 1.2f, -0.8f, 1.8f, 0.30f, 4.2f, 5, snow)
        mb.addPrism(-1.5f, 0.8f, -1.0f, 1.6f, 0.25f, 3.4f, 5, glacier * 0.95f)
        return mb.build()
    }

    /** Weathered ancient stone sea ruins with broken columns. */
    fun createRuinTemple(): Mesh {
        val mb = MeshBuilder()
        val stone = Vec3(0.48f, 0.50f, 0.46f)
        val moss = Vec3(0.28f, 0.46f, 0.32f)
        mb.addBox(0f, 0.2f, 0f, 5.8f, 1.2f, 5.8f, stone)
        mb.addBox(0f, 0.9f, 0f, 4.8f, 0.5f, 4.8f, moss)
        // Four corner columns (varying heights — broken & intact)
        mb.addPrism(-1.7f, 1.15f, -1.7f, 0.42f, 0.38f, 3.8f, 7, stone)
        mb.addPrism(1.7f, 1.15f, -1.7f, 0.42f, 0.38f, 3.8f, 7, stone)
        mb.addPrism(-1.7f, 1.15f, 1.7f, 0.42f, 0.38f, 2.1f, 7, stone)
        mb.addPrism(1.7f, 1.15f, 1.7f, 0.42f, 0.38f, 3.1f, 7, stone)
        // Remaining lintel beam across back two columns
        mb.addBox(0f, 5.15f, -1.7f, 4.4f, 0.65f, 0.85f, stone * 0.92f)
        return mb.build()
    }

    /** Floating channel navigation buoy with glowing top beacon. */
    fun createBuoy(): Mesh {
        val mb = MeshBuilder()
        val red = Vec3(0.88f, 0.20f, 0.16f)
        val white = Vec3(0.95f, 0.95f, 0.92f)
        val glow = Vec3(1.15f, 0.92f, 0.25f)
        mb.addPrism(0f, -0.25f, 0f, 0.85f, 0.72f, 0.75f, 8, red)
        mb.addPrism(0f, 0.50f, 0f, 0.46f, 0.30f, 1.25f, 6, white)
        mb.addBox(0f, 1.95f, 0f, 0.42f, 0.42f, 0.42f, glow)
        return mb.build()
    }

    /** Explosive floating red powder keg with iron hoops and yellow danger stripe. */
    fun createPowderKeg(): Mesh {
        val mb = MeshBuilder()
        val redWood = Vec3(0.86f, 0.16f, 0.12f)
        val iron = Vec3(0.20f, 0.22f, 0.25f)
        val warn = Vec3(1.00f, 0.82f, 0.14f)

        mb.addPrism(0f, -0.25f, 0f, 0.68f, 0.78f, 0.75f, 8, redWood)
        mb.addPrism(0f, 0.50f, 0f, 0.78f, 0.68f, 0.75f, 8, redWood)
        // Iron hoops & warning band
        mb.addPrism(0f, 0.08f, 0f, 0.77f, 0.77f, 0.14f, 8, iron)
        mb.addPrism(0f, 0.78f, 0f, 0.77f, 0.77f, 0.14f, 8, iron)
        mb.addPrism(0f, 0.42f, 0f, 0.81f, 0.81f, 0.18f, 8, warn)
        // Fuse spark on top
        mb.addBox(0f, 1.38f, 0f, 0.22f, 0.28f, 0.22f, warn)
        return mb.build()
    }

    /**
     * Destructible spiked wooden sea barricade (`X: -1..+1`, scaled by `halfW` along X).
     */
    fun createBarricade(): Mesh {
        val mb = MeshBuilder()
        val wood = Vec3(0.56f, 0.34f, 0.16f)
        val darkWood = Vec3(0.36f, 0.22f, 0.10f)
        val iron = Vec3(0.24f, 0.26f, 0.30f)
        val warn = Vec3(0.92f, 0.26f, 0.16f)

        // Heavy floating horizontal boom logs
        mb.addBox(0f, 0.35f, 0f, 2.0f, 0.72f, 0.78f, wood)
        mb.addBox(0f, 1.25f, 0f, 1.96f, 0.42f, 0.48f, darkWood)
        // Cross-braced spiked stakes jutting forward & back
        for (i in -3..3) {
            val sx = i * 0.28f
            mb.addOrientedBox(sx, 0.95f, 0f, 0.09f, 2.2f, 0.28f, pitch = 0.52f, color = darkWood)
            mb.addOrientedBox(sx, 0.95f, 0f, 0.09f, 2.2f, 0.28f, pitch = -0.52f, color = wood)
            mb.addBox(sx, 0.45f, 0f, 0.12f, 0.84f, 0.86f, iron)
        }
        // Bright red target plank in center so players immediately spot it's destructible!
        mb.addBox(0f, 1.55f, 0f, 0.32f, 0.65f, 0.65f, warn)
        return mb.build()
    }

    /** Multi-tiered swirling 3D whirlpool funnel & foam spiral rings (unit radius 1.0). */
    fun createWhirlpoolMesh(): Mesh {
        val mb = MeshBuilder()
        val darkCore = Vec3(0.03f, 0.12f, 0.22f)
        val swirl = Vec3(0.16f, 0.48f, 0.68f)
        val foam = Vec3(0.84f, 0.95f, 1.00f)

        // Dark central depression disk
        mb.addPrism(0f, -0.10f, 0f, 0.32f, 0.28f, 0.14f, 12, darkCore)

        // 3 concentric spiral foam arcs
        val arms = 3
        val steps = 10
        for (arm in 0 until arms) {
            val armOffset = (2.0 * PI * arm / arms).toFloat()
            for (s in 0 until steps) {
                val t = s.toFloat() / steps
                val r = 0.24f + t * 0.72f
                val ang = armOffset + t * 3.8f
                val cx = cos(ang) * r
                val cz = sin(ang) * r
                val col = if (s % 2 == 0) foam else swirl
                mb.addOrientedBox(cx, 0.14f + t * 0.10f, cz, 0.16f, 0.12f, 0.09f + t * 0.08f, yaw = -ang, color = col)
            }
        }
        return mb.build()
    }

    /** Low-poly white seagull for Tropical harbor skies. */
    fun createSeagull(): Mesh {
        val mb = MeshBuilder()
        val white = Vec3(0.96f, 0.97f, 0.98f)
        val tip = Vec3(0.32f, 0.34f, 0.38f)
        mb.addBox(0f, 0f, 0f, 0.22f, 0.16f, 0.65f, white)
        mb.addOrientedBox(-0.48f, 0.10f, 0f, 0.85f, 0.06f, 0.24f, roll = 0.25f, color = white)
        mb.addOrientedBox(0.48f, 0.10f, 0f, 0.85f, 0.06f, 0.24f, roll = -0.25f, color = white)
        mb.addOrientedBox(-0.92f, 0.18f, -0.04f, 0.24f, 0.06f, 0.18f, roll = -0.15f, color = tip)
        mb.addOrientedBox(0.92f, 0.18f, -0.04f, 0.24f, 0.06f, 0.18f, roll = 0.15f, color = tip)
        return mb.build()
    }

    /** Menacing Kraken mantle with glowing eyes. */
    fun createKrakenHead(): Mesh {
        val mb = MeshBuilder()
        val body = Vec3(0.54f, 0.16f, 0.44f)
        val darkBody = Vec3(0.36f, 0.10f, 0.30f)
        val eye = Vec3(1.15f, 1.00f, 0.20f)

        mb.addPrism(0f, -0.4f, 0f, 1.45f, 1.85f, 1.6f, 8, body)
        mb.addPrism(0f, 1.2f, 0f, 1.85f, 0.75f, 1.4f, 8, darkBody)
        mb.addPrism(0f, 2.6f, 0f, 0.75f, 0.1f, 0.6f, 6, body)

        // Glowing eyes
        mb.addBox(-0.65f, 1.05f, 1.38f, 0.42f, 0.36f, 0.32f, eye)
        mb.addBox(0.65f, 1.05f, 1.38f, 0.42f, 0.36f, 0.32f, eye)
        return mb.build()
    }

    /** Tapered tentacle segment for animated Kraken tentacles. */
    fun createTentacle(): Mesh {
        val mb = MeshBuilder()
        val outer = Vec3(0.58f, 0.18f, 0.46f)
        val sucker = Vec3(0.84f, 0.48f, 0.62f)
        mb.addPrism(0f, 0f, 0f, 0.44f, 0.28f, 1.5f, 6, outer)
        mb.addPrism(0f, 1.5f, 0f, 0.28f, 0.08f, 1.2f, 6, sucker)
        return mb.build()
    }

    /** Sea Serpent head or body segment. */
    fun createSerpentSegment(isHead: Boolean): Mesh {
        val mb = MeshBuilder()
        val scaleCol = Vec3(0.12f, 0.62f, 0.48f)
        val finCol = Vec3(0.86f, 0.28f, 0.22f)
        val eyeCol = Vec3(1.10f, 1.00f, 0.25f)

        if (isHead) {
            mb.addBox(0f, 0.4f, 0.2f, 1.15f, 0.95f, 1.75f, scaleCol)
            mb.addBox(0f, 1.15f, -0.1f, 0.22f, 0.65f, 1.15f, finCol)
            mb.addBox(-0.48f, 0.68f, 0.75f, 0.28f, 0.26f, 0.26f, eyeCol)
            mb.addBox(0.48f, 0.68f, 0.75f, 0.28f, 0.26f, 0.26f, eyeCol)
        } else {
            mb.addPrism(0f, -0.2f, 0f, 0.68f, 0.68f, 0.95f, 7, scaleCol)
            mb.addBox(0f, 0.92f, 0f, 0.16f, 0.45f, 0.65f, finCol)
        }
        return mb.build()
    }

    /** Floating spiked naval mine. */
    fun createSeaMine(): Mesh {
        val mb = MeshBuilder()
        val iron = Vec3(0.22f, 0.24f, 0.28f)
        val spike = Vec3(0.45f, 0.45f, 0.48f)
        val beacon = Vec3(1.10f, 0.20f, 0.14f)

        mb.addBox(0f, 0.1f, 0f, 0.85f, 0.85f, 0.85f, iron)
        mb.addBox(0f, 0.1f, 0f, 1.45f, 0.16f, 0.16f, spike)
        mb.addBox(0f, 0.1f, 0f, 0.16f, 0.16f, 1.45f, spike)
        mb.addBox(0f, 0.68f, 0f, 0.26f, 0.26f, 0.26f, beacon)
        return mb.build()
    }

    /** Floating wooden supply / treasure crate. */
    fun createCrate(primaryColor: Vec3, bandColor: Vec3): Mesh {
        val mb = MeshBuilder()
        mb.addBox(0f, 0.25f, 0f, 0.95f, 0.95f, 0.95f, primaryColor)
        mb.addBox(0f, 0.25f, 0f, 1.02f, 0.20f, 1.02f, bandColor)
        mb.addBox(0f, 0.25f, 0f, 0.20f, 1.02f, 1.02f, bandColor)
        return mb.build()
    }

    /** Low-poly cube for cannonballs, particles, flames, health bars, and lightning bolts. */
    fun createCube(size: Float, color: Vec3): Mesh {
        val mb = MeshBuilder()
        mb.addBox(0f, 0f, 0f, size, size, size, color)
        return mb.build()
    }

    /** Subdivided ocean grid for vertex-displaced waves. */
    fun createWaterGrid(halfSize: Float, divisions: Int): Mesh {
        val mb = MeshBuilder()
        val step = (halfSize * 2f) / divisions
        val waterColor = Vec3(0.10f, 0.38f, 0.58f)

        for (ix in 0 until divisions) {
            for (iz in 0 until divisions) {
                val x0 = -halfSize + ix * step
                val x1 = x0 + step
                val z0 = -halfSize + iz * step
                val z1 = z0 + step

                val p00 = Vec3(x0, 0f, z0)
                val p10 = Vec3(x1, 0f, z0)
                val p11 = Vec3(x1, 0f, z1)
                val p01 = Vec3(x0, 0f, z1)
                mb.addQuad(p00, p01, p11, p10, waterColor)
            }
        }
        return mb.build()
    }

    /**
     * Grand 3D end-of-level coastal fortress citadel (~34 wide, ~12 deep, ~10 tall)
     * with twin corner towers, dark central arched gate, glowing lanterns, banners,
     * and a wooden docking pier extending toward -Z.
     */
    fun createEndFortress(biome: Biome): Mesh {
        val mb = MeshBuilder()
        val (wallCol, darkCol, trimCol, bannerCol) = when (biome) {
            Biome.TROPICAL -> listOf(
                Vec3(0.76f, 0.70f, 0.54f), Vec3(0.50f, 0.45f, 0.36f),
                Vec3(0.88f, 0.80f, 0.62f), Vec3(0.88f, 0.18f, 0.16f)
            )
            Biome.STORM -> listOf(
                Vec3(0.34f, 0.37f, 0.44f), Vec3(0.20f, 0.22f, 0.28f),
                Vec3(0.48f, 0.52f, 0.58f), Vec3(0.26f, 0.48f, 0.88f)
            )
            Biome.VOLCANIC -> listOf(
                Vec3(0.22f, 0.18f, 0.20f), Vec3(0.14f, 0.11f, 0.12f),
                Vec3(0.42f, 0.24f, 0.18f), Vec3(1.15f, 0.42f, 0.08f)
            )
            Biome.ARCTIC -> listOf(
                Vec3(0.68f, 0.86f, 0.96f), Vec3(0.32f, 0.62f, 0.84f),
                Vec3(0.92f, 0.96f, 1.00f), Vec3(0.18f, 0.52f, 0.88f)
            )
        }
        val glow = Vec3(1.20f, 0.92f, 0.28f)
        val wood = Vec3(0.58f, 0.38f, 0.18f)
        val darkWood = Vec3(0.36f, 0.22f, 0.10f)
        val gateDark = Vec3(0.06f, 0.06f, 0.08f)

        // Left and right main fortress curtain wings flanking the central gatehouse
        mb.addBox(-10.5f, 3.8f, 2.0f, 12.0f, 8.2f, 10.5f, wallCol)
        mb.addBox(10.5f, 3.8f, 2.0f, 12.0f, 8.2f, 10.5f, wallCol)
        // Upper gatehouse bridge linking wings above the dark gate portal
        mb.addBox(0f, 6.2f, 2.0f, 9.2f, 3.8f, 10.2f, darkCol)
        mb.addBox(0f, 2.2f, 3.6f, 8.8f, 5.2f, 5.4f, gateDark) // dark deep gate recess

        // Twin flanking bastion corner towers
        for (sx in listOf(-15.5f, 15.5f)) {
            mb.addBox(sx, 5.2f, -1.5f, 5.6f, 11.0f, 6.0f, wallCol * 0.95f)
            mb.addBox(sx, 11.0f, -1.5f, 6.2f, 0.8f, 6.6f, trimCol)
            mb.addBox(sx, 13.4f, -1.5f, 0.24f, 4.2f, 0.24f, darkWood)
            mb.addBox(sx, 14.6f, -2.5f, 0.14f, 1.4f, 2.2f, bannerCol)
        }

        // Battlement merlons along the front parapet
        for (i in -6..6) {
            mb.addBox(i * 2.4f, 8.5f, -3.0f, 1.4f, 1.2f, 1.1f, trimCol)
        }

        // Warm glowing lanterns flanking the entrance gate
        mb.addBox(-4.8f, 4.2f, -3.4f, 0.8f, 1.1f, 0.8f, glow)
        mb.addBox(4.8f, 4.2f, -3.4f, 0.8f, 1.1f, 0.8f, glow)

        // Wooden docking pier jutting south toward -Z where the ship pulls alongside!
        mb.addBox(0f, 0.72f, -9.5f, 7.6f, 0.45f, 12.5f, wood)
        for (pz in listOf(-5.5f, -10.0f, -14.5f)) {
            mb.addBox(-3.4f, 0.2f, pz, 0.6f, 1.9f, 0.6f, darkWood)
            mb.addBox(3.4f, 0.2f, pz, 0.6f, 1.9f, 0.6f, darkWood)
        }
        mb.addBox(-3.3f, 1.45f, -14.8f, 0.5f, 1.2f, 0.5f, glow)
        mb.addBox(3.3f, 1.45f, -14.8f, 0.5f, 1.2f, 0.5f, glow)

        return mb.build()
    }

    /** Glowing octagonal ring (unit radius 1.0) used for docking zone & turn-battle highlights. */
    fun createDockRing(): Mesh {
        val mb = MeshBuilder()
        val ringCol = Vec3(1.15f, 0.92f, 0.26f)
        val sides = 16
        for (i in 0 until sides) {
            val a = (2.0 * PI * i / sides).toFloat()
            val cx = cos(a) * 0.94f
            val cz = sin(a) * 0.94f
            mb.addOrientedBox(cx, 0.08f, cz, 0.14f, 0.14f, 0.36f, yaw = -a, color = ringCol)
        }
        return mb.build()
    }

    /**
     * 3D interior Fortress Courtyard stage (30 wide x 20 deep) for turn-based battles.
     */
    fun createFortressCourtyard(biome: Biome): Mesh {
        val mb = MeshBuilder()
        val (floorCol, floorAlt, wallCol, trimCol) = when (biome) {
            Biome.TROPICAL -> listOf(
                Vec3(0.68f, 0.62f, 0.48f), Vec3(0.58f, 0.52f, 0.40f),
                Vec3(0.74f, 0.68f, 0.54f), Vec3(0.86f, 0.78f, 0.62f)
            )
            Biome.STORM -> listOf(
                Vec3(0.28f, 0.31f, 0.38f), Vec3(0.22f, 0.24f, 0.30f),
                Vec3(0.36f, 0.40f, 0.48f), Vec3(0.50f, 0.54f, 0.62f)
            )
            Biome.VOLCANIC -> listOf(
                Vec3(0.22f, 0.18f, 0.19f), Vec3(0.32f, 0.20f, 0.18f),
                Vec3(0.24f, 0.18f, 0.20f), Vec3(0.95f, 0.36f, 0.10f)
            )
            Biome.ARCTIC -> listOf(
                Vec3(0.62f, 0.80f, 0.92f), Vec3(0.48f, 0.68f, 0.84f),
                Vec3(0.72f, 0.88f, 0.97f), Vec3(0.92f, 0.96f, 1.00f)
            )
        }
        val brazierIron = Vec3(0.22f, 0.24f, 0.28f)
        val fireGlow = Vec3(1.25f, 0.68f, 0.16f)
        val crateCol = Vec3(0.56f, 0.36f, 0.18f)

        // Checkered paved stone courtyard floor
        for (ix in -4..4) {
            for (iz in -3..3) {
                val tile = if ((ix + iz) % 2 == 0) floorCol else floorAlt
                mb.addBox(ix * 3.4f, -0.3f, iz * 3.0f, 3.35f, 0.6f, 2.95f, tile)
            }
        }

        // Back battlement fortress wall (+Z) with central arch alcove & banners
        mb.addBox(0f, 4.2f, 10.5f, 32.0f, 8.4f, 2.2f, wallCol)
        mb.addBox(0f, 2.6f, 9.6f, 6.5f, 5.2f, 1.2f, Vec3(0.08f, 0.08f, 0.10f))
        for (i in -5..5) {
            mb.addBox(i * 2.8f, 8.9f, 10.5f, 1.6f, 1.2f, 2.4f, trimCol)
        }

        // Side colonnade pillars
        for (sx in listOf(-14.0f, 14.0f)) {
            for (pz in listOf(-5.5f, 1.5f, 8.5f)) {
                mb.addBox(sx, 3.6f, pz, 2.0f, 7.2f, 2.0f, wallCol * 0.92f)
                mb.addBox(sx, 7.4f, pz, 2.4f, 0.6f, 2.4f, trimCol)
            }
        }

        // Corner glowing fire braziers
        for (bx in listOf(-10.5f, 10.5f)) {
            for (bz in listOf(-6.8f, 7.6f)) {
                mb.addPrism(bx, 0f, bz, 0.65f, 0.85f, 1.1f, 6, brazierIron)
                mb.addBox(bx, 1.45f, bz, 0.72f, 0.78f, 0.72f, fireGlow)
            }
        }

        // Decorative courtyard wooden supply crates along back corners
        mb.addBox(-7.5f, 0.65f, 8.0f, 1.3f, 1.3f, 1.3f, crateCol)
        mb.addBox(7.5f, 0.65f, 8.0f, 1.3f, 1.3f, 1.3f, crateCol)

        return mb.build()
    }

    /** Stylized low-poly 3D crew pirate figure facing +Z. */
    fun createCrewFigure(role: CrewRole): Mesh {
        val mb = MeshBuilder()
        val skin = Vec3(0.92f, 0.75f, 0.60f)
        val boots = Vec3(0.20f, 0.14f, 0.10f)
        val pants = Vec3(0.22f, 0.24f, 0.30f)
        val steel = Vec3(0.78f, 0.82f, 0.88f)
        val wood = Vec3(0.46f, 0.28f, 0.14f)

        val (coatCol, hatCol, accentCol) = when (role) {
            CrewRole.CAPTAIN -> Triple(Vec3(0.84f, 0.18f, 0.18f), Vec3(0.16f, 0.14f, 0.16f), Vec3(0.98f, 0.82f, 0.24f))
            CrewRole.SWASHBUCKLER -> Triple(Vec3(0.18f, 0.56f, 0.82f), Vec3(0.88f, 0.22f, 0.20f), Vec3(0.94f, 0.90f, 0.80f))
            CrewRole.GUNNER -> Triple(Vec3(0.86f, 0.48f, 0.14f), Vec3(0.24f, 0.24f, 0.28f), Vec3(0.96f, 0.82f, 0.24f))
            CrewRole.SURGEON -> Triple(Vec3(0.18f, 0.72f, 0.44f), Vec3(0.92f, 0.94f, 0.92f), Vec3(0.92f, 0.24f, 0.24f))
            CrewRole.BRUISER -> Triple(Vec3(0.56f, 0.32f, 0.20f), Vec3(0.36f, 0.38f, 0.42f), Vec3(0.88f, 0.72f, 0.28f))
            CrewRole.PYRO -> Triple(Vec3(0.78f, 0.22f, 0.42f), Vec3(0.98f, 0.52f, 0.14f), Vec3(1.15f, 0.78f, 0.20f))
        }

        val bulk = if (role == CrewRole.BRUISER) 1.18f else 1.0f

        // Legs & boots
        mb.addBox(-0.26f * bulk, 0.45f, 0f, 0.30f * bulk, 0.90f, 0.32f, boots)
        mb.addBox(0.26f * bulk, 0.45f, 0f, 0.30f * bulk, 0.90f, 0.32f, boots)
        mb.addBox(0f, 0.98f, 0f, 0.86f * bulk, 0.32f, 0.44f, pants)

        // Torso coat & belt
        mb.addBox(0f, 1.56f, 0f, 0.96f * bulk, 0.96f * bulk, 0.52f * bulk, coatCol)
        mb.addBox(0f, 1.18f, 0f, 1.00f * bulk, 0.18f, 0.56f * bulk, accentCol)

        // Arms
        mb.addBox(-0.62f * bulk, 1.52f, 0.12f, 0.26f, 0.76f, 0.28f, coatCol)
        mb.addBox(0.62f * bulk, 1.52f, 0.26f, 0.26f, 0.76f, 0.28f, coatCol)

        // Head
        mb.addBox(0f, 2.34f, 0f, 0.62f, 0.62f, 0.62f, skin)

        // Role-specific headgear & weapon pointing +Z
        when (role) {
            CrewRole.CAPTAIN -> {
                mb.addBox(0f, 2.72f, 0f, 1.15f, 0.18f, 0.92f, hatCol)
                mb.addBox(0f, 2.90f, -0.05f, 0.72f, 0.32f, 0.65f, hatCol)
                mb.addBox(0.28f, 3.05f, -0.15f, 0.18f, 0.32f, 0.45f, accentCol)
                mb.addBox(0.64f, 1.48f, 0.76f, 0.16f, 0.24f, 0.88f, wood)
                mb.addBox(0.64f, 1.54f, 1.05f, 0.12f, 0.14f, 0.52f, steel)
            }
            CrewRole.SWASHBUCKLER -> {
                mb.addBox(0f, 2.68f, 0f, 0.68f, 0.22f, 0.68f, hatCol)
                mb.addBox(0.64f, 1.78f, 0.86f, 0.10f, 0.16f, 1.35f, steel)
            }
            CrewRole.GUNNER -> {
                mb.addBox(0f, 2.68f, 0f, 0.72f, 0.26f, 0.72f, hatCol)
                mb.addBox(0.62f, 1.48f, 0.86f, 0.24f, 0.24f, 1.25f, wood)
                mb.addBox(0.62f, 1.50f, 1.45f, 0.32f, 0.32f, 0.24f, steel)
            }
            CrewRole.SURGEON -> {
                mb.addBox(0f, 2.74f, 0f, 0.70f, 0.30f, 0.70f, hatCol)
                mb.addBox(0.64f, 1.58f, 0.62f, 0.36f, 0.44f, 0.36f, Vec3(0.32f, 1.05f, 0.52f))
            }
            CrewRole.BRUISER -> {
                mb.addBox(0f, 2.72f, 0f, 0.74f, 0.36f, 0.74f, hatCol)
                mb.addBox(0.72f, 1.68f, 0.78f, 0.16f, 0.16f, 1.30f, wood)
                mb.addBox(0.72f, 1.72f, 1.28f, 0.46f, 0.52f, 0.38f, steel)
            }
            CrewRole.PYRO -> {
                mb.addBox(0f, 2.76f, 0f, 0.68f, 0.40f, 0.68f, hatCol)
                mb.addBox(0.64f, 1.62f, 0.82f, 0.14f, 0.14f, 1.35f, wood)
                mb.addBox(0.64f, 1.68f, 1.48f, 0.36f, 0.36f, 0.36f, accentCol)
            }
        }

        return mb.build()
    }

    /** Stylized low-poly 3D fortress garrison enemy figure facing +Z. */
    fun createGarrisonFigure(archetype: GarrisonArchetype): Mesh {
        val mb = MeshBuilder()
        val skin = Vec3(0.86f, 0.70f, 0.58f)
        val boots = Vec3(0.16f, 0.14f, 0.14f)
        val steel = Vec3(0.66f, 0.70f, 0.76f)
        val wood = Vec3(0.42f, 0.24f, 0.14f)

        val (armorCol, helmCol, accentCol) = when (archetype) {
            GarrisonArchetype.SOLDIER -> Triple(Vec3(0.24f, 0.32f, 0.56f), Vec3(0.58f, 0.62f, 0.68f), Vec3(0.84f, 0.22f, 0.20f))
            GarrisonArchetype.MUSKETEER -> Triple(Vec3(0.26f, 0.42f, 0.34f), Vec3(0.18f, 0.22f, 0.20f), Vec3(0.92f, 0.80f, 0.26f))
            GarrisonArchetype.BRUTE -> Triple(Vec3(0.32f, 0.28f, 0.34f), Vec3(0.46f, 0.48f, 0.52f), Vec3(0.88f, 0.36f, 0.16f))
            GarrisonArchetype.PYROMANCER -> Triple(Vec3(0.44f, 0.16f, 0.20f), Vec3(0.22f, 0.14f, 0.18f), Vec3(1.20f, 0.48f, 0.10f))
            GarrisonArchetype.COMMANDER_BOSS -> Triple(Vec3(0.18f, 0.14f, 0.24f), Vec3(0.86f, 0.18f, 0.22f), Vec3(1.05f, 0.84f, 0.22f))
        }

        val bulk = if (archetype == GarrisonArchetype.BRUTE || archetype == GarrisonArchetype.COMMANDER_BOSS) 1.2f else 1.0f

        mb.addBox(-0.26f * bulk, 0.45f, 0f, 0.30f * bulk, 0.90f, 0.32f, boots)
        mb.addBox(0.26f * bulk, 0.45f, 0f, 0.30f * bulk, 0.90f, 0.32f, boots)
        mb.addBox(0f, 0.98f, 0f, 0.88f * bulk, 0.32f, 0.44f, armorCol * 0.72f)

        mb.addBox(0f, 1.58f, 0f, 0.98f * bulk, 0.98f * bulk, 0.54f * bulk, armorCol)
        mb.addBox(0f, 1.22f, 0f, 1.02f * bulk, 0.18f, 0.58f * bulk, accentCol)

        mb.addBox(-0.64f * bulk, 1.54f, 0.12f, 0.28f, 0.78f, 0.28f, armorCol)
        mb.addBox(0.64f * bulk, 1.54f, 0.26f, 0.28f, 0.78f, 0.28f, armorCol)

        mb.addBox(0f, 2.36f, 0f, 0.62f, 0.62f, 0.62f, skin)
        mb.addBox(0f, 2.74f, 0f, 0.80f * bulk, 0.34f, 0.80f * bulk, helmCol)
        if (archetype == GarrisonArchetype.COMMANDER_BOSS) {
            // Plumed Commander crest + gold epaulets
            mb.addBox(-0.66f, 2.08f, 0f, 0.36f, 0.22f, 0.48f, accentCol)
            mb.addBox(0.66f, 2.08f, 0f, 0.36f, 0.22f, 0.48f, accentCol)
            mb.addBox(0f, 3.06f, -0.15f, 0.22f, 0.42f, 0.65f, accentCol)
        }

        // Weapon pointing +Z
        when (archetype) {
            GarrisonArchetype.MUSKETEER -> {
                mb.addBox(0.64f, 1.52f, 0.95f, 0.18f, 0.20f, 1.55f, wood)
                mb.addBox(0.64f, 1.58f, 1.30f, 0.12f, 0.12f, 1.00f, steel)
            }
            GarrisonArchetype.PYROMANCER -> {
                mb.addBox(0.66f, 1.62f, 0.82f, 0.16f, 0.16f, 1.40f, wood)
                mb.addBox(0.66f, 1.68f, 1.48f, 0.38f, 0.38f, 0.38f, accentCol)
            }
            else -> {
                mb.addBox(0.68f * bulk, 1.72f, 0.88f, 0.14f, 0.18f, 1.42f, steel)
            }
        }

        return mb.build()
    }
}
