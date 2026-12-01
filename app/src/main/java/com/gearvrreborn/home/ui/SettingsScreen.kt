package com.gearvrreborn.home.ui

import com.gearvrreborn.home.MainActivity
import com.gearvrreborn.home.data.Themes
import com.gearvrreborn.home.engine.Panel
import com.gearvrreborn.home.engine.UIPainter
import com.gearvrreborn.home.engine.VRAction
import com.gearvrreborn.home.render.VRRenderer
import kotlin.math.roundToInt

/**
 * Functional VR settings: environment, calibration, display, tracking status,
 * device info and reset. Every row does what its label says.
 */
class SettingsScreen(host: MainActivity, renderer: VRRenderer) : Screen(host, renderer) {

    private class Row(
        val label: String,
        val enabled: Boolean,
        val value: () -> String,
        val action: () -> Unit
    )

    private val rows = ArrayList<Row>()
    private val rowPanels = ArrayList<Panel>()
    private var header: Panel? = null
    private var backPanel: Panel? = null
    private var lastSignature: String = ""

    override fun onCreate() {
        title = "Settings"
        buildRows()
        buildHeader()
        buildBack()
        layoutRows()
    }

    private fun buildRows() {
        rows.clear()
        val prefs = renderer.prefs
        rows.add(Row("Environment", true, { Themes.byId(prefs.themeId).name }, {
            prefs.themeId = Themes.nextId(prefs.themeId)
        }))
        rows.add(Row("Stereo view", true, { if (prefs.stereo) "Split" else "Mono" }, {
            prefs.stereo = !prefs.stereo
            renderer.forceTargetRealloc()
        }))
        rows.add(Row("Lens distortion", true, {
            when {
                prefs.distortion <= 0.001f -> "Off"
                prefs.distortion < 0.24f -> "Soft"
                else -> "Strong"
            }
        }, {
            prefs.distortion = when {
                prefs.distortion <= 0.001f -> 0.18f
                prefs.distortion < 0.24f -> 0.32f
                else -> 0f
            }
        }))
        rows.add(Row("Eye spacing", true, { "${(prefs.ipd * 1000).roundToInt()} mm" }, {
            prefs.ipd = when {
                prefs.ipd < 0.060f -> 0.060f
                prefs.ipd < 0.064f -> 0.064f
                prefs.ipd < 0.067f -> 0.067f
                else -> 0.058f
            }
        }))
        rows.add(Row("Field of view", true, { "${(prefs.halfFovDegrees * 2).roundToInt()}°" }, {
            prefs.halfFovDegrees = when {
                prefs.halfFovDegrees < 42f -> 42f
                prefs.halfFovDegrees < 46f -> 46f
                prefs.halfFovDegrees < 50f -> 50f
                else -> 38f
            }
        }))
        rows.add(Row("Dwell select", true, {
            if (prefs.dwellSeconds <= 0.001f) "Off" else String.format("%.1f s", prefs.dwellSeconds)
        }, {
            prefs.dwellSeconds = when {
                prefs.dwellSeconds <= 0.001f -> 1.4f
                prefs.dwellSeconds < 1.2f -> 1.4f
                prefs.dwellSeconds < 1.8f -> 2.0f
                else -> 0f
            }
        }))
        rows.add(Row("Gaze reticle", true, { if (prefs.showReticle) "On" else "Off" }, {
            prefs.showReticle = !prefs.showReticle
        }))
        rows.add(Row("Flip tracking", true, { if (prefs.flipTracking) "On" else "Off" }, {
            prefs.flipTracking = !prefs.flipTracking
        }))
        rows.add(Row("Recentre view", true, { "Run" }, {
            renderer.tracker.recenter()
        }))
        rows.add(Row("Head tracking", false, {
            if (renderer.tracker.trackingAvailable) "Active" else "Unavailable"
        }, {}))
        rows.add(Row("Device info", true, { "Open" }, {
            renderer.push(
                InfoScreen(
                    host, renderer, "Device information",
                    renderer.compat.reportText() + "\n" + renderer.compat.compatibilityNotes()
                        .joinToString("\n\n")
                )
            )
        }))
        rows.add(Row("Reset settings", true, { "Run" }, {
            prefs.reset()
            renderer.forceTargetRealloc()
            rebuildRowBitmaps()
        }))
        rows.add(Row("Version", false, { MainActivity.VERSION_NAME }, {}))
    }

    private fun buildHeader() {
        val bitmap = UIPainter.textBlock(
            "SETTINGS",
            "Look at a row and dwell or tap to change it. Values save immediately.",
            0xFFFFFFFF.toInt(), 1000
        )
        val panel = Panel(bitmap)
        panel.width = 1.4f
        panel.height = 1.4f * bitmap.height / bitmap.width
        panel.x = 0f
        panel.y = 1.02f
        panel.z = -2.9f
        panel.interactive = false
        panels.add(panel)
        header = panel
    }

    private fun buildBack() {
        val bitmap = UIPainter.appCard("Back", 0xFF90A4AE.toInt(), com.gearvrreborn.home.engine.Glyph.BACK, false)
        val panel = Panel(bitmap)
        panel.width = 0.42f
        panel.height = 0.42f * bitmap.height / bitmap.width
        panel.x = -1.7f
        panel.y = -1.05f
        panel.z = -2.5f
        panel.yaw = 0.45f
        panel.onSelect = { renderer.back() }
        panels.add(panel)
        backPanel = panel
    }

    private fun layoutRows() {
        for (panel in rowPanels) {
            panels.remove(panel)
            panel.release()
        }
        rowPanels.clear()

        for ((index, row) in rows.withIndex()) {
            val column = index % 2
            val rowIndex = index / 2
            val bitmap = UIPainter.row(row.label, row.value(), 0xFF4FC3F7.toInt(), false, row.enabled)
            val panel = Panel(bitmap)
            panel.width = 1.02f
            panel.height = 1.02f * UIPainter.ROW_H / UIPainter.ROW_W
            val angle = Math.toRadians(if (column == 0) -11.0 else 11.0).toFloat()
            panel.x = Math.sin(angle.toDouble()).toFloat() * 3.1f
            panel.z = -Math.cos(angle.toDouble()).toFloat() * 3.1f
            panel.y = 0.60f - rowIndex * 0.285f
            panel.yaw = -angle
            panel.interactive = row.enabled
            panel.onSelect = {
                if (row.enabled) {
                    row.action()
                    rebuildRowBitmaps()
                }
            }
            panels.add(panel)
            rowPanels.add(panel)
        }
        lastSignature = signature()
    }

    private fun signature(): String = rows.joinToString("|") { "${it.label}=${it.value()}" }

    private fun rebuildRowBitmaps() {
        val sig = signature()
        if (sig == lastSignature) return
        lastSignature = sig
        for ((index, row) in rows.withIndex()) {
            val panel = rowPanels.getOrNull(index) ?: continue
            panel.replaceBitmap(
                UIPainter.row(row.label, row.value(), 0xFF4FC3F7.toInt(), false, row.enabled)
            )
        }
    }

    override fun update(dt: Float) {
        super.update(dt)
        rebuildRowBitmaps()
        header?.let { h ->
            val themeName = Themes.byId(renderer.prefs.themeId).name
            if (h.tag != themeName) {
                h.tag = themeName
                val bitmap = UIPainter.textBlock(
                    "SETTINGS",
                    "Environment: $themeName · look at a row and dwell or tap to change it.",
                    0xFFFFFFFF.toInt(), 1000
                )
                h.replaceBitmap(bitmap)
                h.height = h.width * bitmap.height / bitmap.width
            }
        }
    }

    override fun onAction(action: VRAction): Boolean {
        when (action) {
            VRAction.BACK -> {
                renderer.back()
                return true
            }
            VRAction.SELECT -> {
                val target = hovered ?: backPanel
                target?.onSelect?.invoke()
                return true
            }
            else -> return false
        }
    }
}
