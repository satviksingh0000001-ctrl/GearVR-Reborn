package com.gearvrreborn.home.ui

import com.gearvrreborn.home.MainActivity
import com.gearvrreborn.home.data.Themes
import com.gearvrreborn.home.engine.Panel
import com.gearvrreborn.home.engine.UIPainter
import com.gearvrreborn.home.engine.VRAction
import com.gearvrreborn.home.render.SceneRenderer
import com.gearvrreborn.home.render.VRRenderer
import java.util.Random
import kotlin.math.cos
import kotlin.math.sin

/**
 * "Orbit Targets": an original first person demo. Spheres orbit the viewer;
 * gaze at one and dwell or tap to score. Runs entirely on this renderer.
 */
class GameScreen(host: MainActivity, renderer: VRRenderer) : Screen(host, renderer) {

    private class Target(
        val panel: Panel,
        var angle: Float,
        var radius: Float,
        var height: Float,
        var radiusMeters: Float,
        var alive: Boolean = true,
        var respawnIn: Float = 0f
    )

    private val targets = ArrayList<Target>()
    private val random = Random()
    private var score = 0
    private var remaining = 60f
    private var finished = false
    private var hud: Panel? = null
    private var hudText = ""
    private var result: Panel? = null

    override fun onCreate() {
        title = "Orbit Targets"
        for (i in 0 until 7) {
            val panel = Panel()
            panel.alpha = 0f // invisible: pure hit target, the sphere is drawn in 3D
            panel.interactive = true
            panel.tag = "target$i"
            panel.onSelect = { onTargetHit(panel) }
            panels.add(panel)
            targets.add(
                Target(panel, Math.toRadians(-34.0 + i * 11.0).toFloat(), 2.4f, 0f, 0.11f)
            )
        }
        respawnAll()

        if (hud == null) {
            val bitmap = UIPainter.textBlock(null, hudString(), 0xFFFFFFFF.toInt(), 900)
            val panel = Panel(bitmap)
            panel.width = 1.1f
            panel.height = 1.1f * bitmap.height / bitmap.width
            panel.y = 0.78f
            panel.z = -2.0f
            panel.interactive = false
            panels.add(panel)
            hud = panel
            hudText = hudString()
        }
    }

    private fun hudString(): String {
        val seconds = remaining.toInt().coerceAtLeast(0)
        return "Score $score   ·   ${seconds}s left   ·   look and dwell to hit"
    }

    private fun respawnAll() {
        for (target in targets) {
            target.alive = true
            target.angle = Math.toRadians((random.nextFloat() * 70f - 35f).toDouble()).toFloat()
            target.radius = 2.2f + random.nextFloat() * 1.1f
            target.height = -0.45f + random.nextFloat() * 1.05f
            target.radiusMeters = 0.09f + random.nextFloat() * 0.045f
            place(target)
        }
    }

    private fun place(target: Target) {
        val x = sin(target.angle.toDouble()).toFloat() * target.radius
        val z = -cos(target.angle.toDouble()).toFloat() * target.radius
        target.panel.x = x
        target.panel.y = target.height
        target.panel.z = z
        target.panel.width = target.radiusMeters * 2.4f
        target.panel.height = target.radiusMeters * 2.4f
    }

    private fun onTargetHit(panel: Panel) {
        if (finished) return
        val target = targets.firstOrNull { it.panel === panel } ?: return
        if (!target.alive) return
        target.alive = false
        panel.interactive = false
        panel.visible = false
        score++
        // Respawn shortly after
        target.respawnIn = 0.6f
    }

    override fun update(dt: Float) {
        super.update(dt)
        if (finished) return
        remaining -= dt
        for (target in targets) {
            if (!target.alive) {
                target.respawnIn -= dt
                if (target.respawnIn <= 0f) {
                    target.alive = true
                    target.panel.interactive = true
                    target.panel.visible = true
                    target.angle = Math.toRadians((random.nextFloat() * 70f - 35f).toDouble()).toFloat()
                    target.radius = 2.2f + random.nextFloat() * 1.1f
                    target.height = -0.45f + random.nextFloat() * 1.05f
                    place(target)
                }
            } else {
                // slow orbit
                target.angle += dt * 0.12f
                place(target)
            }
        }
        val text = hudString()
        if (text != hudText) {
            hudText = text
            val bitmap = UIPainter.textBlock(null, text, 0xFFFFFFFF.toInt(), 900)
            hud?.replaceBitmap(bitmap)
            hud?.let { it.height = it.width * bitmap.height / bitmap.width }
        }
        if (remaining <= 0f) {
            finished = true
            showResult()
        }
    }

    private fun showResult() {
        for (target in targets) {
            target.panel.visible = false
            target.panel.interactive = false
        }
        val bitmap = UIPainter.textBlock(
            "Round over",
            "You hit $score target${if (score == 1) "" else "s"} in 60 seconds.\n\n" +
                "Select to play again, back to leave.",
            0xFFFFFFFF.toInt(), 900
        )
        val panel = Panel(bitmap)
        panel.width = 1.3f
        panel.height = 1.3f * bitmap.height / bitmap.width
        panel.x = 0f
        panel.y = 0.15f
        panel.z = -2.0f
        panel.onSelect = { restart() }
        panels.add(panel)
        result = panel
    }

    private fun restart() {
        result?.let {
            panels.remove(it)
            it.release()
        }
        result = null
        score = 0
        remaining = 60f
        finished = false
        respawnAll()
        hudText = ""
    }

    override fun drawPanels(scene: SceneRenderer, view: FloatArray, proj: FloatArray) {
        val theme = Themes.byId(renderer.prefs.themeId)
        for (target in targets) {
            if (!target.alive) continue
            val x = target.panel.x
            val y = target.panel.y
            val z = target.panel.z
            val hovered = hovered === target.panel
            val color = if (hovered) {
                floatArrayOf(
                    theme.accent[0] * 1.1f + 0.2f,
                    theme.accent[1] * 1.0f + 0.15f,
                    theme.accent[2] * 1.0f + 0.15f
                )
            } else {
                floatArrayOf(0.30f, 0.55f, 0.85f)
            }
            scene.drawSphere(x, y, z, target.radiusMeters, color, if (hovered) 0.8f else 0.35f, view, proj, theme)
        }
        super.drawPanels(scene, view, proj)
    }

    override fun onAction(action: VRAction): Boolean {
        when (action) {
            VRAction.BACK -> {
                renderer.back()
                return true
            }
            VRAction.SELECT -> {
                val target = hovered
                if (target != null) {
                    target.onSelect?.invoke()
                    return true
                }
                return finished
            }
            else -> return false
        }
    }
}
