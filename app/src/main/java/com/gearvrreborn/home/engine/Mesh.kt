package com.gearvrreborn.home.engine

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Interleaved VBO+IBO mesh: position(3) normal(3) uv(2) => stride 32 bytes.
 * Attribute locations are fixed in [GLUtil] so every program can draw any mesh.
 */
class Mesh(private val vbo: Int, private val ibo: Int, val indexCount: Int) {

    fun draw() {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        GLES20.glEnableVertexAttribArray(GLUtil.ATTR_POS)
        GLES20.glVertexAttribPointer(GLUtil.ATTR_POS, 3, GLES20.GL_FLOAT, false, STRIDE, 0)
        GLES20.glEnableVertexAttribArray(GLUtil.ATTR_NORMAL)
        GLES20.glVertexAttribPointer(GLUtil.ATTR_NORMAL, 3, GLES20.GL_FLOAT, false, STRIDE, 12)
        GLES20.glEnableVertexAttribArray(GLUtil.ATTR_UV)
        GLES20.glVertexAttribPointer(GLUtil.ATTR_UV, 2, GLES20.GL_FLOAT, false, STRIDE, 24)

        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, indexCount, GLES20.GL_UNSIGNED_SHORT, 0)

        GLES20.glDisableVertexAttribArray(GLUtil.ATTR_POS)
        GLES20.glDisableVertexAttribArray(GLUtil.ATTR_NORMAL)
        GLES20.glDisableVertexAttribArray(GLUtil.ATTR_UV)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    companion object {
        const val STRIDE = 8 * 4
    }
}

/** Procedural geometry. All meshes are unit-ish and scaled by model matrices. */
object MeshFactory {

            private fun build(verts: FloatArray, indices: ShortArray): Mesh {
                val vb = ByteBuffer.allocateDirect(verts.size * 4)
                    .order(ByteOrder.nativeOrder()).asFloatBuffer()
                vb.put(verts).position(0)
                val vboIds = IntArray(1)
                GLES20.glGenBuffers(1, vboIds, 0)
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboIds[0])
                GLES20.glBufferData(
                    GLES20.GL_ARRAY_BUFFER, verts.size * 4, vb, GLES20.GL_STATIC_DRAW
                )

                val ib = ByteBuffer.allocateDirect(indices.size * 2)
                    .order(ByteOrder.nativeOrder()).asShortBuffer()
                ib.put(indices).position(0)
                val iboIds = IntArray(1)
                GLES20.glGenBuffers(1, iboIds, 0)
                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, iboIds[0])
                GLES20.glBufferData(
                    GLES20.GL_ELEMENT_ARRAY_BUFFER, indices.size * 2, ib, GLES20.GL_STATIC_DRAW
                )
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
                return Mesh(vboIds[0], iboIds[0], indices.size)
            }

            /** Axis aligned cube from -1..1. */
            fun cube(): Mesh {
                val faces = arrayOf(
                    // normal, then 4 corners
                    floatArrayOf(0f, 0f, 1f),
                    floatArrayOf(0f, 0f, -1f),
                    floatArrayOf(1f, 0f, 0f),
                    floatArrayOf(-1f, 0f, 0f),
                    floatArrayOf(0f, 1f, 0f),
                    floatArrayOf(0f, -1f, 0f)
                )
                val corners = arrayOf(
                    arrayOf(floatArrayOf(-1f, -1f, 1f), floatArrayOf(1f, -1f, 1f), floatArrayOf(1f, 1f, 1f), floatArrayOf(-1f, 1f, 1f)),
                    arrayOf(floatArrayOf(1f, -1f, -1f), floatArrayOf(-1f, -1f, -1f), floatArrayOf(-1f, 1f, -1f), floatArrayOf(1f, 1f, -1f)),
                    arrayOf(floatArrayOf(1f, -1f, 1f), floatArrayOf(1f, -1f, -1f), floatArrayOf(1f, 1f, -1f), floatArrayOf(1f, 1f, 1f)),
                    arrayOf(floatArrayOf(-1f, -1f, -1f), floatArrayOf(-1f, -1f, 1f), floatArrayOf(-1f, 1f, 1f), floatArrayOf(-1f, 1f, -1f)),
                    arrayOf(floatArrayOf(-1f, 1f, 1f), floatArrayOf(1f, 1f, 1f), floatArrayOf(1f, 1f, -1f), floatArrayOf(-1f, 1f, -1f)),
                    arrayOf(floatArrayOf(-1f, -1f, -1f), floatArrayOf(1f, -1f, -1f), floatArrayOf(1f, -1f, 1f), floatArrayOf(-1f, -1f, 1f))
                )
                val uvs = arrayOf(
                    floatArrayOf(0f, 0f), floatArrayOf(1f, 0f), floatArrayOf(1f, 1f), floatArrayOf(0f, 1f)
                )
                val v = FloatArray(24 * 8)
                val idx = ShortArray(36)
                var vi = 0
                for (f in 0..5) {
                    val n = faces[f]
                    for (c in 0..3) {
                        val p = corners[f][c]
                        v[vi++] = p[0]; v[vi++] = p[1]; v[vi++] = p[2]
                        v[vi++] = n[0]; v[vi++] = n[1]; v[vi++] = n[2]
                        v[vi++] = uvs[c][0]; v[vi++] = uvs[c][1]
                    }
                    val b = f * 4
                    val o = f * 6
                    idx[o] = b.toShort(); idx[o + 1] = (b + 1).toShort(); idx[o + 2] = (b + 2).toShort()
                    idx[o + 3] = b.toShort(); idx[o + 4] = (b + 2).toShort(); idx[o + 5] = (b + 3).toShort()
                }
                return build(v, idx)
            }

            /** Unit radius UV sphere. */
            fun sphere(rings: Int = 24, segments: Int = 48): Mesh {
                val verts = ArrayList<Float>()
                val idx = ArrayList<Short>()
                for (r in 0..rings) {
                    val phi = Math.PI * r / rings
                    for (s in 0..segments) {
                        val theta = 2.0 * Math.PI * s / segments
                        val x = (Math.sin(phi) * Math.cos(theta)).toFloat()
                        val y = Math.cos(phi).toFloat()
                        val z = (Math.sin(phi) * Math.sin(theta)).toFloat()
                        verts.add(x); verts.add(y); verts.add(z)
                        verts.add(x); verts.add(y); verts.add(z)
                        verts.add(s.toFloat() / segments); verts.add(r.toFloat() / rings)
                    }
                }
                val rowLen = segments + 1
                for (r in 0 until rings) {
                    for (s in 0 until segments) {
                        val a = (r * rowLen + s).toShort()
                        val b = (a + 1).toShort()
                        val c = ((r + 1) * rowLen + s).toShort()
                        val d = (c + 1).toShort()
                        idx.add(a); idx.add(c); idx.add(b)
                        idx.add(b); idx.add(c); idx.add(d)
                    }
                }
                return build(verts.toFloatArray(), idx.toShortArray())
            }

            /** Quad in the XY plane, 1x1 centred at origin, facing +Z. */
            fun quad(): Mesh {
                val v = floatArrayOf(
                    -0.5f, -0.5f, 0f, 0f, 0f, 1f, 0f, 0f,
                    0.5f, -0.5f, 0f, 0f, 0f, 1f, 1f, 0f,
                    0.5f, 0.5f, 0f, 0f, 0f, 1f, 1f, 1f,
                    -0.5f, 0.5f, 0f, 0f, 0f, 1f, 0f, 1f
                )
                val i = shortArrayOf(0, 1, 2, 0, 2, 3)
                return build(v, i)
            }

            /** XZ floor plane of arbitrary size centred at origin. */
            fun plane(size: Float, uvRepeat: Float = 1f): Mesh {
                val h = size / 2f
                val v = floatArrayOf(
                    -h, 0f, -h, 0f, 1f, 0f, 0f, 0f,
                    h, 0f, -h, 0f, 1f, 0f, uvRepeat, 0f,
                    h, 0f, h, 0f, 1f, 0f, uvRepeat, uvRepeat,
                    -h, 0f, h, 0f, 1f, 0f, 0f, uvRepeat
                )
                val i = shortArrayOf(0, 2, 1, 0, 3, 2)
                return build(v, i)
            }
}
