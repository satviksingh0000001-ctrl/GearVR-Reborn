package com.gearvrreborn.home.ui

import com.gearvrreborn.home.MainActivity
import com.gearvrreborn.home.data.GalleryLoader
import com.gearvrreborn.home.data.Themes
import com.gearvrreborn.home.engine.Glyph
import com.gearvrreborn.home.engine.Panel
import com.gearvrreborn.home.engine.UIPainter
import com.gearvrreborn.home.engine.VRAction
import com.gearvrreborn.home.render.VRRenderer
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.min

/**
 * The home environment: a curved carousel of floating app cards in a 3D
 * room, navigated by gaze plus swipe/tap. Rebuilt from scratch, no Oculus
 * assets or services.
 */
class HomeScreen(host: MainActivity, renderer: VRRenderer) : Screen(host, renderer) {

    private class Entry(val id: String, val label: String, val glyph: Glyph, val accent: Int)

    private val entries = listOf(
        Entry("gallery", "Gallery", Glyph.GALLERY, 0xFF4FC3F7.toInt()),
        Entry("settings", "Settings", Glyph.SETTINGS, 0xFFB0BEC5.toInt()),
        Entry("games", "VR Games", Glyph.GAMES, 0xFFFF8A65.toInt()),
        Entry("video", "Video Player", Glyph.VIDEO, 0xFFBA68C8.toInt()),
        Entry("browser", "Browser", Glyph.BROWSER, 0xFF81C784.toInt()),
        Entry("apps", "Applications", Glyph.APPS, 0xFFFFD54F.toInt())
    )

    private val cards = ArrayList<Panel>()
    private var selected = 0
    private var carousel = 0f
    private var header: Panel? = null
    private var hint: Panel? = null

    override fun onCreate() {
        title = "Home"
        for (entry in entries) {
            val panel = Panel(UIPainter.appCard(entry.label, entry.accent, entry.glyph, false))
            panel.width = CARD_W
            panel.height = CARD_H
            panel.tag = entry.id
            panel.onSelect = { open(entry.id) }
            panels.add(panel)
            cards.add(panel)
        }
        layoutCards()

        val theme = Themes.byId(renderer.prefs.themeId)
        header = addTextBlock(
            "GEARVR REBORN",
            "Phase 1 · ${theme.name}\nLook at a card, then tap or press ENTER. Swipe left or right for more. " +
                "Dwell is in Settings.",
            0xFFFFFFFF.toInt(),
            1.75f, 0f, 0.72f, -2.6f
        )
        hint = addTextBlock(
            null,
            "Back: exit · Long press or R: recentre view · Menu / M: toggle stereo",
            0xFFFFFFFF.toInt(),
            1.55f, 0f, -0.62f, -2.2f, 900
        )
    }

    private fun layoutCards() {
        for (i in cards.indices) {
            val rel = i - carousel
            if (abs(rel) > 2.9f) {
                cards[i].visible = false
                continue
            }
            cards[i].visible = true
            val angle = Math.toRadians((rel * ANGLE_STEP_DEG).toDouble()).toFloat()
            cards[i].x = sin(angle) * RADIUS
            cards[i].z = -cos(angle) * RADIUS
            cards[i].y = 0.02f
            cards[i].yaw = -angle
            cards[i].alpha = 1f - min(0.72f, abs(rel) * 0.34f)
        }
    }

    override fun update(dt: Float) {
        super.update(dt)
        val target = selected.toFloat()
        carousel += (target - carousel) * min(1f, dt * 7f)
        layoutCards()

        val theme = Themes.byId(renderer.prefs.themeId)
        header?.let {
            if (it.tag != theme.id) {
                it.tag = theme.id
                val bitmap = UIPainter.textBlock(
                    "GEARVR REBORN",
                    "Phase 1 · ${theme.name}\nLook at a card, then tap or press ENTER. Swipe left or right for more. " +
                        "Dwell is in Settings.",
                    0xFFFFFFFF.toInt()
                )
                it.replaceBitmap(bitmap)
                it.height = it.width * bitmap.height.toFloat() / bitmap.width.toFloat()
            }
        }
    }

    override fun onAction(action: VRAction): Boolean {
        when (action) {
            VRAction.LEFT -> {
                selected = (selected - 1 + entries.size) % entries.size
                return true
            }
            VRAction.RIGHT -> {
                selected = (selected + 1) % entries.size
                return true
            }
            VRAction.SELECT -> {
                val target = hovered ?: cards.getOrNull(selected)
                target?.onSelect?.invoke()
                return true
            }
            VRAction.LONG_PRESS, VRAction.RECENTER -> {
                renderer.tracker.recenter()
                return true
            }
            VRAction.BACK -> {
                host.finish()
                return true
            }
            VRAction.MENU -> {
                renderer.prefs.stereo = !renderer.prefs.stereo
                renderer.forceTargetRealloc()
                return true
            }
            else -> return false
        }
    }

    override fun defaultTarget(): Panel? = hovered ?: cards.getOrNull(selected)

    private fun open(id: String) {
        when (id) {
            "gallery" -> renderer.push(GalleryScreen(host, renderer, GalleryLoader.MODE_IMAGES))
            "video" -> renderer.push(GalleryScreen(host, renderer, GalleryLoader.MODE_VIDEOS))
            "settings" -> renderer.push(SettingsScreen(host, renderer))
            "games" -> renderer.push(GamesScreen(host, renderer))
            "browser" -> renderer.push(BrowserScreen(host, renderer))
            else -> renderer.push(
                InfoScreen(
                    host, renderer, "Not in Phase 1",
                    "The ${entries.first { it.id == id }.label} app is intentionally a placeholder " +
                        "in this build. Phase 1 ships the VR home environment, the gallery, settings, " +
                        "a playable demo and the input layer. Nothing here pretends to work."
                )
            )
        }
    }

    companion object {
        private const val RADIUS = 2.5f
        private const val ANGLE_STEP_DEG = 15f
        private const val CARD_W = 0.66f
        private const val CARD_H = 0.80f
    }
}
