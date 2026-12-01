package com.gearvrreborn.home.data

import android.app.Activity
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import android.util.DisplayMetrics
import android.view.Display

/**
 * Device capability detection plus a human readable compatibility report.
 * Modern phones cannot talk to a Gear VR headset at all: Samsung dropped
 * support after the Galaxy S10 / Note 9, so headset touchpad events are not
 * physically available. This class records that and what we use instead.
 */
class DeviceCompat(context: Context) {

    val manufacturer: String = Build.MANUFACTURER
    val model: String = Build.MODEL
    val device: String = Build.DEVICE
    val androidRelease: String = Build.VERSION.RELEASE
    val sdkInt: Int = Build.VERSION.SDK_INT

    private val sensorManager =
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    val hasGyroscope: Boolean = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null
    val hasRotationVector: Boolean =
        sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null
    val hasGameRotationVector: Boolean =
        sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) != null
    val hasAccelerometer: Boolean =
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null

    /** Samsung VR Service / Gear VR system packages, when present. */
    val gearVrServiceInstalled: Boolean = runCatching {
        context.packageManager.getPackageInfo("com.samsung.android.hmt.vrsvc", 0)
        true
    }.getOrDefault(false)

    val samsungGearVrCapableModel: Boolean = runCatching {
        // Samsung's own guidance: compatibility ended with S10/Note 9 (2019).
        val m = model.uppercase()
        m.startsWith("SM-G9") || m.startsWith("SM-N9") || m.startsWith("SM-G96") ||
            m.startsWith("SM-G97") || m.startsWith("SM-N95") || m.startsWith("SM-G89") ||
            m.startsWith("SM-G93") || m.startsWith("SM-G95")
    }.getOrDefault(false)

    var screenWidth: Int = 0
    var screenHeight: Int = 0
    var screenDpi: Int = 0
    var refreshRate: Float = 60f

    fun readDisplay(activity: Activity) {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        activity.windowManager.defaultDisplay.getRealMetrics(metrics)
        screenWidth = metrics.widthPixels
        screenHeight = metrics.heightPixels
        screenDpi = metrics.densityDpi
        @Suppress("DEPRECATION")
        refreshRate = activity.windowManager.defaultDisplay.refreshRate
    }

    fun gyroStatus(): String = when {
        hasRotationVector -> "Rotation vector: available"
        hasGameRotationVector -> "Game rotation vector only (drift may occur)"
        hasGyroscope -> "Gyroscope raw only, no fused orientation"
        else -> "No gyroscope"
    }

    fun inputStatus(): String = "Gaze + tap keys / screen (no headset touchpad)"

    fun compatibilityNotes(): List<String> {
        val notes = ArrayList<String>()
        if (!hasRotationVector && !hasGameRotationVector) {
            notes.add(
                "No fused orientation sensor. Head tracking falls back to a fixed view; " +
                    "use screen drag to look around."
            )
        }
        if (samsungGearVrCapableModel && gearVrServiceInstalled) {
            notes.add(
                "This model is a legacy Gear VR capable device and Samsung VR Service is " +
                    "installed. The headset touchpad may deliver events while docked; " +
                    "this app accepts them as tap / swipe / back."
            )
        } else {
            notes.add(
                "Gear VR headset hardware (side touchpad, back key, proximity sensor) is not " +
                    "supported by this device. Samsung ended Gear VR compatibility after the " +
                    "Galaxy S10 / Note 9, so no dock or touchpad driver exists on Android " +
                    "${Build.VERSION.RELEASE}."
            )
            notes.add(
                "Selection therefore uses gaze + dwell, plus taps/keys from the phone screen, " +
                    "a Bluetooth remote or a keyboard. The VR UI is designed around that."
            )
        }
        if (screenDpi > 0 && screenWidth > 0) {
            notes.add(
                "Display: ${screenWidth}x${screenHeight} px, $screenDpi dpi, " +
                    "${"%.0f".format(refreshRate)} Hz."
            )
        }
        return notes
    }

    fun reportText(): String {
        val sb = StringBuilder()
        sb.append("Device: $manufacturer $model\n")
        sb.append("Android: $androidRelease (API $sdkInt)\n")
        sb.append("Gyroscope: ${if (hasGyroscope) "yes" else "no"}\n")
        sb.append("Rotation vector: ${if (hasRotationVector) "yes" else "no"}\n")
        sb.append("Game rotation vector: ${if (hasGameRotationVector) "yes" else "no"}\n")
        sb.append("Samsung VR Service: ${if (gearVrServiceInstalled) "installed" else "absent"}\n")
        sb.append("Legacy Gear VR compatible model: ${if (samsungGearVrCapableModel) "yes" else "no"}\n")
        return sb.toString()
    }
}
