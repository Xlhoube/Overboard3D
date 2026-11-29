package com.overboard3d.engine

import android.opengl.GLES30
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
 * Procedural low-poly 3D mesh builder in classic PS1 style (flat-shaded faceted geometry).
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

            addQuad(b0, b1, t1, t0, color)
            if (topRadius > 0.001f) addTriangle(topCenter, t0, t1, color)
            if (bottomRadius > 0.001f) addTriangle(botCenter, b1, b0, color)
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
     * Low-poly PS1 pirate ship facing +Z (bow at +Z, stern at -Z).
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

        // Main hull body
        mb.addBox(0f, 0.35f * s, -0.1f * s, 1.55f * s, 0.72f * s, 2.35f * s, hullColor)
        // Lower keel
        mb.addBox(0f, -0.10f * s, -0.05f * s, 1.15f * s, 0.35f * s, 2.0f * s, darkWood)
        // Deck planks
        mb.addBox(0f, 0.73f * s, -0.08f * s, 1.38f * s, 0.08f * s, 2.20f * s, deckColor)
        // Stern castle (quarterdeck)
        mb.addBox(0f, 1.02f * s, -0.95f * s, 1.48f * s, 0.56f * s, 0.75f * s, hullColor)
        mb.addBox(0f, 1.33f * s, -0.95f * s, 1.36f * s, 0.08f * s, 0.65f * s, deckColor)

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

        // Main mast & yardarm
        mb.addBox(0f, 2.15f * s, 0.05f * s, 0.18f * s, 2.85f * s, 0.18f * s, darkWood)
        mb.addBox(0f, 2.65f * s, 0.12f * s, 2.05f * s, 0.12f * s, 0.12f * s, darkWood)

        // Billowing main sail (angled slightly forward)
        mb.addBox(0f, 2.05f * s, 0.28f * s, 1.85f * s, 1.12f * s, 0.12f * s, sailColor)
        // Upper topsail
        mb.addBox(0f, 3.05f * s, 0.22f * s, 1.22f * s, 0.58f * s, 0.10f * s, sailColor * 0.94f)

        // Fore mast & smaller sail
        mb.addBox(0f, 1.75f * s, 0.95f * s, 0.14f * s, 2.0f * s, 0.14f * s, darkWood)
        mb.addBox(0f, 1.85f * s, 1.12f * s, 1.25f * s, 0.80f * s, 0.10f * s, sailColor * 0.92f)

        // Pirate pennant flag at top of main mast
        mb.addBox(0f, 3.66f * s, -0.22f * s, 0.08f * s, 0.36f * s, 0.72f * s, flagColor)

        return mb.build()
    }

    /** Stone coastal cannon tower base. */
    fun createCoastalTower(): Mesh {
        val mb = MeshBuilder()
        val stone = Vec3(0.56f, 0.55f, 0.50f)
        val darkStone = Vec3(0.40f, 0.39f, 0.36f)
        val trim = Vec3(0.68f, 0.62f, 0.52f)

        // Octagonal tower base
        mb.addPrism(0f, 0f, 0f, 1.9f, 1.55f, 2.6f, 8, stone)
        // Battlement parapet ring
        mb.addPrism(0f, 2.6f, 0f, 1.78f, 1.78f, 0.45f, 8, darkStone)
        // Merlons around the top
        for (i in 0 until 8) {
            val a = (2.0 * PI * i / 8.0).toFloat()
            mb.addBox(cos(a) * 1.48f, 3.22f, sin(a) * 1.48f, 0.48f, 0.42f, 0.48f, trim)
        }
        return mb.build()
    }

    /** Rotating bronze/iron turret mounted atop a coastal tower (faces +Z). */
    fun createTowerTurret(): Mesh {
        val mb = MeshBuilder()
        val iron = Vec3(0.24f, 0.25f, 0.28f)
        val bronze = Vec3(0.68f, 0.50f, 0.24f)
        mb.addPrism(0f, 0f, 0f, 0.85f, 0.72f, 0.75f, 8, bronze)
        mb.addBox(0f, 0.48f, 0.95f, 0.34f, 0.34f, 1.65f, iron)
        mb.addBox(0f, 0.48f, 1.75f, 0.44f, 0.44f, 0.22f, bronze)
        return mb.build()
    }

    /** Low-poly faceted tropical/rocky island. */
    fun createIsland(seed: Int): Mesh {
        val mb = MeshBuilder()
        val rng = Random(seed)
        val sand = Vec3(0.84f, 0.76f, 0.50f)
        val rock = Vec3(0.46f, 0.42f, 0.38f)
        val grass = Vec3(0.24f, 0.56f, 0.24f)

        // Base sandy beach (unit radius ~1.0, scaled by island.radius at render time)
        mb.addPrism(0f, -0.35f, 0f, 1.05f, 0.92f, 0.65f, 10, sand)
        // Rocky mid-tier
        mb.addPrism(0f, 0.30f, 0f, 0.82f, 0.58f, 0.85f, 9, rock)
        // Grassy peak
        mb.addPrism(0f, 1.15f, 0f, 0.55f, 0.18f, 0.65f, 7, grass)

        // Add 2–3 low-poly palm/rock accents
        val trunkColor = Vec3(0.48f, 0.32f, 0.18f)
        val leafColor = Vec3(0.18f, 0.62f, 0.22f)
        for (i in 0 until 3) {
            val a = rng.nextFloat() * (2.0 * PI).toFloat()
            val d = 0.25f + rng.nextFloat() * 0.25f
            val px = cos(a) * d
            val pz = sin(a) * d
            mb.addBox(px, 1.55f, pz, 0.08f, 0.55f, 0.08f, trunkColor)
            mb.addPrism(px, 1.80f, pz, 0.24f, 0.04f, 0.22f, 5, leafColor)
        }
        return mb.build()
    }

    /** Menacing Kraken mantle with glowing eyes. */
    fun createKrakenHead(): Mesh {
        val mb = MeshBuilder()
        val body = Vec3(0.54f, 0.16f, 0.44f)
        val darkBody = Vec3(0.36f, 0.10f, 0.30f)
        val eye = Vec3(1.0f, 0.92f, 0.18f)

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
        val eyeCol = Vec3(1.0f, 0.95f, 0.25f)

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
        val beacon = Vec3(0.95f, 0.18f, 0.14f)

        mb.addBox(0f, 0.1f, 0f, 0.85f, 0.85f, 0.85f, iron)
        // Spikes along axes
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

    /** Low-poly cube for cannonballs, particles, flames, and lightning bolts. */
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
}
