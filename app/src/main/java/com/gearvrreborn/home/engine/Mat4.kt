package com.gearvrreborn.home.engine

/**
 * Minimal column-major 4x4 matrix helpers (OpenGL convention).
 * Everything in this app uses raw FloatArray(16) to avoid dependencies.
 */
object Mat4 {

    fun identity(out: FloatArray): FloatArray {
        for (i in 0..15) out[i] = 0f
        out[0] = 1f; out[5] = 1f; out[10] = 1f; out[15] = 1f
        return out
    }

    fun newIdentity(): FloatArray = identity(FloatArray(16))

    /** out = a * b */
    fun multiply(a: FloatArray, b: FloatArray, out: FloatArray) {
        val t = FloatArray(16)
        for (c in 0..3) {
            for (r in 0..3) {
                var s = 0f
                for (k in 0..3) s += a[k * 4 + r] * b[c * 4 + k]
                t[c * 4 + r] = s
            }
        }
        System.arraycopy(t, 0, out, 0, 16)
    }

    fun perspective(fovYRadians: Float, aspect: Float, near: Float, far: Float, out: FloatArray) {
        val f = (1.0 / Math.tan(fovYRadians / 2.0)).toFloat()
        for (i in 0..15) out[i] = 0f
        out[0] = f / aspect
        out[5] = f
        out[10] = (far + near) / (near - far)
        out[11] = -1f
        out[14] = (2f * far * near) / (near - far)
    }

    fun translation(x: Float, y: Float, z: Float, out: FloatArray) {
        identity(out)
        out[12] = x; out[13] = y; out[14] = z
    }

    fun scaling(x: Float, y: Float, z: Float, out: FloatArray) {
        identity(out)
        out[0] = x; out[5] = y; out[10] = z
    }

    fun rotationX(rad: Float, out: FloatArray) {
        identity(out)
        val c = Math.cos(rad.toDouble()).toFloat()
        val s = Math.sin(rad.toDouble()).toFloat()
        out[5] = c; out[6] = s; out[9] = -s; out[10] = c
    }

    fun rotationY(rad: Float, out: FloatArray) {
        identity(out)
        val c = Math.cos(rad.toDouble()).toFloat()
        val s = Math.sin(rad.toDouble()).toFloat()
        out[0] = c; out[2] = -s; out[8] = s; out[10] = c
    }

    fun rotationZ(rad: Float, out: FloatArray) {
        identity(out)
        val c = Math.cos(rad.toDouble()).toFloat()
        val s = Math.sin(rad.toDouble()).toFloat()
        out[0] = c; out[1] = s; out[4] = -s; out[5] = c
    }

    fun transpose(m: FloatArray): FloatArray {
        val o = FloatArray(16)
        for (c in 0..3) for (r in 0..3) o[c * 4 + r] = m[r * 4 + c]
        return o
    }

    /** Inverts a rotation-only matrix (transpose) and leaves translation untouched. */
    fun rotationOnly(m: FloatArray): FloatArray {
        val o = m.copyOf()
        o[12] = 0f; o[13] = 0f; o[14] = 0f
        return transpose(o)
    }

    fun copy(src: FloatArray, dst: FloatArray) {
        System.arraycopy(src, 0, dst, 0, 16)
    }
}
