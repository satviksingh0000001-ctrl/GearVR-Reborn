package com.gearvrreborn.home.ui

import com.gearvrreborn.home.MainActivity
import com.gearvrreborn.home.engine.Panel
import com.gearvrreborn.home.engine.UIPainter
import com.gearvrreborn.home.engine.VRAction
import com.gearvrreborn.home.render.SceneRenderer
import com.gearvrreborn.home.render.VRRenderer

/**
 * One VR screen: a bag of floating panels plus action handling.
 * All lifecycle calls happen on the GL thread.
 */
abstract class Screen(protected val host: MainActivity, protected val renderer: VRRenderer) {

    val panels = ArrayList<Panel>()
    private val drawOrder = ArrayList<Panel>()
    var hovered: Panel? = null
    var title: String = ""

    open fun onCreate() {}

    open fun onDestroy() {
        for (panel in panels) panel.release()
        panels.clear()
        hovered = null
    }

    open fun update(dt: Float) {
        animateHover(dt)
    }

    private fun animateHover(dt: Float) {
        val k = minOf(1f, dt * 12f)
        for (panel in panels) {
            if (!panel.interactive) continue
            val scaleTarget = if (panel === hovered) 1.055f else 1f
            panel.hoverScale += (scaleTarget - panel.hoverScale) * k
            val brightTarget = if (panel === hovered) 1.18f else 1f
            panel.tint[0] += (brightTarget - panel.tint[0]) * k
            panel.tint[1] += (brightTarget - panel.tint[1]) * k
            panel.tint[2] += (brightTarget - panel.tint[2]) * k
        }
    }

    open fun onAction(action: VRAction): Boolean = false

    open fun defaultTarget(): Panel? = hovered

    /** Nearest panel along the gaze ray, with a small angular tolerance. */
    open fun hitTest(origin: FloatArray, dir: FloatArray): Panel? {
        for (i in panels.indices.reversed()) {
            val panel = panels[i]
            if (panel.hit(origin, dir, 0.025f, 0.025f)) return panel
        }
        return null
    }

    open fun drawPanels(scene: SceneRenderer, view: FloatArray, proj: FloatArray) {
        drawOrder.clear()
        drawOrder.addAll(panels)
        drawOrder.sortBy { it.z }
        for (panel in drawOrder) scene.drawPanel(panel, view, proj)
    }

    // ---------------------------------------------------------------- helpers

    protected fun addTextBlock(
        title: String?,
        body: String,
        accentColor: Int,
        widthMeters: Float,
        x: Float,
        y: Float,
        z: Float,
        pixelWidth: Int = 1100
    ): Panel {
        val bitmap = UIPainter.textBlock(title, body, accentColor, pixelWidth)
        val panel = Panel(bitmap)
        panel.width = widthMeters
        panel.height = widthMeters * bitmap.height.toFloat() / bitmap.width.toFloat()
        panel.x = x
        panel.y = y
        panel.z = z
        panel.interactive = false
        panels.add(panel)
        return panel
    }

    protected fun addCard(bitmap: android.graphics.Bitmap, widthMeters: Float): Panel {
        val panel = Panel(bitmap)
        panel.width = widthMeters
        panel.height = widthMeters * bitmap.height.toFloat() / bitmap.width.toFloat()
        panels.add(panel)
        return panel
    }
}
