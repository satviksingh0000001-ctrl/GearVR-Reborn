package com.gearvrreborn.home.engine

import android.graphics.Bitmap
import kotlin.math.cos
import kotlin.math.sin

/**
 * A textured quad floating in VR space. Panels carry their own Canvas-drawn
 * bitmap, so text stays crisp and every screen is built from the same primitive.
 */
class Panel(var bitmap: Bitmap? = null) {

    var tex: Int = 0
    var dirty: Boolean = true

    /** Size of [tex] in pixels, so live frames can reuse it when sizes match. */
    var texW: Int = 0
    var texH: Int = 0

    /**
     * Optional live video frame (tight-packed RGBA8888) drawn instead of
     * [bitmap]. Used by the VR browser, whose page comes from an ImageReader.
     * Uploaded once and then cleared; [onFrameConsumed] lets the producer reuse
     * its buffer.
     */
    var frameBuffer: java.nio.ByteBuffer? = null
    var frameW: Int = 0
    var frameH: Int = 0
    var onFrameConsumed: (() -> Unit)? = null

    var x: Float = 0f
    var y: Float = 0f
    var z: Float = -2f
    var yaw: Float = 0f
    var pitch: Float = 0f

    var width: Float = 1f
    var height: Float = 1f

    var visible: Boolean = true
    var interactive: Boolean = true
    var tint = floatArrayOf(1f, 1f, 1f, 1f)
    var alpha: Float = 1f

    /** Animated hover scale, driven by the screen each frame. */
    var hoverScale: Float = 1f

    var tag: String? = null
    var onSelect: (() -> Unit)? = null

    fun replaceBitmap(newBitmap: Bitmap?) {
        bitmap = newBitmap
        dirty = true
    }

    /** Local-space offsets applied in: T * Ry(yaw) * Rx(pitch) * S */
    fun modelMatrix(out: FloatArray) {
        val tmp = FloatArray(16)
        val rotY = FloatArray(16)
        val rotX = FloatArray(16)
        val scale = FloatArray(16)
        Mat4.translation(x, y, z, out)
        Mat4.rotationY(yaw, rotY)
        Mat4.multiply(out, rotY, tmp)
        Mat4.rotationX(pitch, rotX)
        Mat4.multiply(tmp, rotX, out)
        Mat4.scaling(width * hoverScale, height * hoverScale, 1f, scale)
        Mat4.multiply(out, scale, tmp)
        System.arraycopy(tmp, 0, out, 0, 16)
    }

    /**
     * Ray/quad intersection using a small angular tolerance so gaze selection
     * on a distant card does not require pixel-perfect aiming.
     */
    fun hit(
        origin: FloatArray,
        dir: FloatArray,
        extraX: Float = 0f,
        extraY: Float = 0f
    ): Boolean {
        if (!visible || !interactive) return false

        // Translate into panel space.
        var ox = origin[0] - x
        var oy = origin[1] - y
        var oz = origin[2] - z
        var dx = dir[0]
        var dy = dir[1]
        var dz = dir[2]

        // Inverse of Ry(yaw).
        val cy = cos(yaw.toDouble()).toFloat()
        val sy = sin(yaw.toDouble()).toFloat()
        var tx = cy * ox - sy * oz
        var tz = sy * ox + cy * oz
        ox = tx; oz = tz
        tx = cy * dx - sy * dz
        tz = sy * dx + cy * dz
        dx = tx; dz = tz

        // Inverse of Rx(pitch): rotate by -pitch.
        val cp = cos(-pitch.toDouble()).toFloat()
        val sp = sin(-pitch.toDouble()).toFloat()
        var ty = cp * oy - sp * oz
        tz = sp * oy + cp * oz
        oy = ty; oz = tz
        ty = cp * dy - sp * dz
        tz = sp * dy + cp * dz
        dy = ty; dz = tz

        if (dz >= -0.0001f) return false // pointing away from the panel face
        val t = -oz / dz
        if (t <= 0.05f) return false

        val px = ox + t * dx
        val py = oy + t * dy
        val hw = width * hoverScale * 0.5f + extraX
        val hh = height * hoverScale * 0.5f + extraY
        return px >= -hw && px <= hw && py >= -hh && py <= hh
    }

    /**
     * Normalised hit point of the gaze ray on this panel, or null when it misses.
     * u grows to the right, v grows downwards (screen/bitmap convention).
     */
    fun hitPoint(origin: FloatArray, dir: FloatArray): FloatArray? {
        if (!visible) return null
        var ox = origin[0] - x
        var oy = origin[1] - y
        var oz = origin[2] - z
        var dx = dir[0]
        var dy = dir[1]
        var dz = dir[2]

        val cy = cos(yaw.toDouble()).toFloat()
        val sy = sin(yaw.toDouble()).toFloat()
        var tx = cy * ox - sy * oz
        var tz = sy * ox + cy * oz
        ox = tx; oz = tz
        tx = cy * dx - sy * dz
        tz = sy * dx + cy * dz
        dx = tx; dz = tz

        val cp = cos(-pitch.toDouble()).toFloat()
        val sp = sin(-pitch.toDouble()).toFloat()
        var ty = cp * oy - sp * oz
        tz = sp * oy + cp * oz
        oy = ty; oz = tz
        ty = cp * dy - sp * dz
        tz = sp * dy + cp * dz
        dy = ty; dz = tz

        if (dz >= -0.0001f) return null
        val t = -oz / dz
        if (t <= 0.05f) return null

        val px = ox + t * dx
        val py = oy + t * dy
        val hw = width * hoverScale * 0.5f
        val hh = height * hoverScale * 0.5f
        if (px < -hw || px > hw || py < -hh || py > hh) return null
        return floatArrayOf((px + hw) / (2f * hw), (hh - py) / (2f * hh))
    }

    /** Frees the GPU texture on the next frame via the shared janitor. */
    fun release() {
        TextureJanitor.schedule(tex)
        tex = 0
        texW = 0
        texH = 0
        frameBuffer = null
        dirty = true
        if (bitmap != null && !bitmap!!.isRecycled) bitmap!!.recycle()
        bitmap = null
    }
}

/** Thread safe list of texture ids waiting to be deleted on the GL thread. */
object TextureJanitor {
    private val pending = ArrayList<Int>()

    @Synchronized
    fun schedule(id: Int) {
        if (id != 0) pending.add(id)
    }

    @Synchronized
    fun drain(): List<Int> {
        if (pending.isEmpty()) return emptyList()
        val copy = ArrayList(pending)
        pending.clear()
        return copy
    }
}
