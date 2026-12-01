package com.gearvrreborn.home.engine

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface

/**
 * Head tracking from the device rotation vector.
 *
 * The camera looks out of the back of the phone ("into" the screen), which is
 * the direction the wearer faces when the phone is clipped into a viewer.
 * The display rotation is folded into the basis so landscape use is correct
 * without relying on SensorManager.remapCoordinateSystem guesswork.
 */
class HeadTracker(context: Context) : SensorEventListener {

    private val sensorManager =
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val packageManager = context.packageManager

    private val sensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)

    val hasGyroscope: Boolean =
        packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_GYROSCOPE)
    val hasAccelerometer: Boolean =
        packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_ACCELEROMETER)
    val trackingAvailable: Boolean get() = sensor != null
    val sensorName: String get() = sensor?.name ?: "none (no rotation vector)"
    val usingGameRotationVector: Boolean
        get() = sensor?.type == Sensor.TYPE_GAME_ROTATION_VECTOR

    /**
     * Test hook: ignores the sensors and keeps the camera level. Used by
     * automated verification on emulators whose virtual sensors report a
     * face-down pose. Enabled with the "no_tracking" launch extra.
     */
    var ignoreSensors: Boolean = false

    private val rotation = FloatArray(9)
    @Volatile private var haveSample = false
    @Volatile private var yawRecenter = 0f
    @Volatile var lastSampleNanos = 0L
        private set

    // Smoothed display basis, to take the edge off sensor jitter.
    private val right = floatArrayOf(1f, 0f, 0f)
    private val up = floatArrayOf(0f, 1f, 0f)
    private val back = floatArrayOf(0f, 0f, 1f)
    private var smoothing = 0.35f

    fun start() {
        sensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
        if (sensor == null) {
            // No rotation vector: level the horizon so the user still gets a scene.
            right[0] = 1f; right[1] = 0f; right[2] = 0f
            up[0] = 0f; up[1] = 1f; up[2] = 0f
            back[0] = 0f; back[1] = 0f; back[2] = 1f
        }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.values.size >= 3) {
            SensorManager.getRotationMatrixFromVector(rotation, event.values)
            haveSample = true
            lastSampleNanos = System.nanoTime()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    /** Re-centres yaw so the current view direction becomes "forward". */
    fun recenter() {
        if (!haveSample) return
        val f = floatArrayOf(-back[0], -back[1], -back[2])
        yawRecenter = Math.atan2(f[0].toDouble(), (-f[2]).toDouble()).toFloat()
    }

    fun setSmoothing(value: Float) {
        smoothing = value.coerceIn(0f, 1f)
    }

    /**
     * Writes a rotation-only view matrix (column-major) into [out].
     * @param displayRotation one of Surface.ROTATION_*
     */
    fun viewMatrix(displayRotation: Int, out: FloatArray) {
        if (!haveSample || ignoreSensors) {
            Mat4.identity(out)
            return
        }
        // Device axes expressed in world space (columns of the rotation matrix).
        val ex0 = rotation[0]; val ex1 = rotation[3]; val ex2 = rotation[6]
        val ey0 = rotation[1]; val ey1 = rotation[4]; val ey2 = rotation[7]
        val ez0 = rotation[2]; val ez1 = rotation[5]; val ez2 = rotation[8]

        var rx: Float; var ry: Float; var rz: Float
        var ux: Float; var uy: Float; var uz: Float
        when (displayRotation) {
            Surface.ROTATION_90 -> {
                rx = -ey0; ry = -ey1; rz = -ey2
                ux = ex0; uy = ex1; uz = ex2
            }
            Surface.ROTATION_180 -> {
                rx = -ex0; ry = -ex1; rz = -ex2
                ux = -ey0; uy = -ey1; uz = -ey2
            }
            Surface.ROTATION_270 -> {
                rx = ey0; ry = ey1; rz = ey2
                ux = -ex0; uy = -ex1; uz = -ex2
            }
            else -> {
                rx = ex0; ry = ex1; rz = ex2
                ux = ey0; uy = ey1; uz = ey2
            }
        }
        var bx = ez0; var by = ez1; var bz = ez2

        // Yaw recentre around world up.
        if (yawRecenter != 0f) {
            val c = Math.cos(yawRecenter.toDouble()).toFloat()
            val s = Math.sin(yawRecenter.toDouble()).toFloat()
            val nrx = c * rx + s * rz; val nrz = -s * rx + c * rz; rx = nrx; rz = nrz
            val nux = c * ux + s * uz; val nuz = -s * ux + c * uz; ux = nux; uz = nuz
            val nbx = c * bx + s * bz; val nbz = -s * bx + c * bz; bx = nbx; bz = nbz
        }

        // Temporal smoothing (skipped when smoothing is 0).
        if (smoothing > 0f) {
            val a = 1f - smoothing
            right[0] += (rx - right[0]) * a; right[1] += (ry - right[1]) * a; right[2] += (rz - right[2]) * a
            up[0] += (ux - up[0]) * a; up[1] += (uy - up[1]) * a; up[2] += (uz - up[2]) * a
            back[0] += (bx - back[0]) * a; back[1] += (by - back[1]) * a; back[2] += (bz - back[2]) * a
        } else {
            right[0] = rx; right[1] = ry; right[2] = rz
            up[0] = ux; up[1] = uy; up[2] = uz
            back[0] = bx; back[1] = by; back[2] = bz
        }

        // Columns are the camera axes in world space; the view matrix is the transpose.
        out[0] = right[0]; out[4] = right[1]; out[8] = right[2]; out[12] = 0f
        out[1] = up[0]; out[5] = up[1]; out[9] = up[2]; out[13] = 0f
        out[2] = back[0]; out[6] = back[1]; out[10] = back[2]; out[14] = 0f
        out[3] = 0f; out[7] = 0f; out[11] = 0f; out[15] = 1f
    }

    /** World-space forward direction of the wearer. */
    fun forward(out: FloatArray) {
        out[0] = -back[0]; out[1] = -back[1]; out[2] = -back[2]
    }

    fun basis(outRight: FloatArray, outUp: FloatArray, outForward: FloatArray) {
        if (ignoreSensors) {
            outRight[0] = 1f; outRight[1] = 0f; outRight[2] = 0f
            outUp[0] = 0f; outUp[1] = 1f; outUp[2] = 0f
            outForward[0] = 0f; outForward[1] = 0f; outForward[2] = -1f
            return
        }
        outRight[0] = right[0]; outRight[1] = right[1]; outRight[2] = right[2]
        outUp[0] = up[0]; outUp[1] = up[1]; outUp[2] = up[2]
        outForward[0] = -back[0]; outForward[1] = -back[1]; outForward[2] = -back[2]
    }
}
