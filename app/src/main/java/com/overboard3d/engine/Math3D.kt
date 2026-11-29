package com.overboard3d.engine

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)

    fun length(): Float = sqrt(x * x + y * y + z * z)

    fun normalized(): Vec3 {
        val len = length()
        return if (len > 1e-6f) Vec3(x / len, y / len, z / len) else Vec3(0f, 1f, 0f)
    }

    fun cross(o: Vec3): Vec3 = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x
    )
}

object Math3D {
    const val DEG_TO_RAD = (PI / 180.0).toFloat()
    const val RAD_TO_DEG = (180.0 / PI).toFloat()

    fun wrapAngle(rad: Float): Float {
        var a = rad
        val twoPi = (2.0 * PI).toFloat()
        while (a > PI) a -= twoPi
        while (a < -PI) a += twoPi
        return a
    }

    fun angleDiff(from: Float, to: Float): Float = wrapAngle(to - from)

    fun distanceXZ(x1: Float, z1: Float, x2: Float, z2: Float): Float =
        hypot(x2 - x1, z2 - z1)

    fun angleXZ(fromX: Float, fromZ: Float, toX: Float, toZ: Float): Float =
        atan2(toX - fromX, toZ - fromZ)

    /** Forward unit vector on XZ plane for yaw angle (0 = +Z, PI/2 = +X). */
    fun forwardX(yaw: Float): Float = sin(yaw)
    fun forwardZ(yaw: Float): Float = cos(yaw)

    /** Starboard (right) unit vector on XZ plane relative to yaw. */
    fun rightX(yaw: Float): Float = -cos(yaw)
    fun rightZ(yaw: Float): Float = sin(yaw)

    fun clamp(v: Float, min: Float, max: Float): Float =
        if (v < min) min else if (v > max) max else v

    fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
