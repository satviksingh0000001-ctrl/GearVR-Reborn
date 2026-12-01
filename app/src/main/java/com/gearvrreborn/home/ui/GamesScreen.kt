package com.gearvrreborn.home.ui

import com.gearvrreborn.home.MainActivity
import com.gearvrreborn.home.engine.Glyph
import com.gearvrreborn.home.engine.Panel
import com.gearvrreborn.home.engine.UIPainter
import com.gearvrreborn.home.engine.VRAction
import com.gearvrreborn.home.render.VRRenderer

/**
 * Games hub. One original playable demo ships in Phase 1; the rest of the
 * shelf is explicitly labelled as not included rather than faked.
 */
class GamesScreen(host: MainActivity, renderer: VRRenderer) : Screen(host, renderer) {

    override fun onCreate() {
        title = "VR Games"

        val headerBitmap = UIPainter.textBlock(
            "VR GAMES",
            "Original demos built on this app's own renderer. No third party game assets.",
            0xFFFFFFFF.toInt(), 1000
        )
        val header = Panel(headerBitmap)
        header.width = 1.4f
        header.height = 1.4f * headerBitmap.height / headerBitmap.width
        header.y = 0.9f
        header.z = -2.6f
        header.interactive = false
        panels.add(header)

        val playCard = Panel(UIPainter.appCard("Orbit Targets", 0xFFFF8A65.toInt(), Glyph.GAMES, false))
        playCard.width = 0.62f
        playCard.height = 0.62f * UIPainter.CARD_H / UIPainter.CARD_W
        playCard.x = -0.95f
        playCard.y = 0.05f
        playCard.z = -2.4f
        playCard.yaw = 0.36f
        playCard.onSelect = { renderer.push(GameScreen(host, renderer)) }
        panels.add(playCard)

        val note = addTextBlock(
            "Playable now",
            "Orbit Targets — look at a glowing sphere and dwell or tap to score. " +
                "60 second round, no score to save.\n\n" +
                "No commercial or Oculus Store games are bundled or redistributed here.",
            0xFFFFFFFF.toInt(),
            1.5f, 0.72f, 0.0f, -2.5f, 900
        )
        note.yaw = -0.26f

        val backBitmap = UIPainter.appCard("Back", 0xFF90A4AE.toInt(), Glyph.BACK, false)
        val back = Panel(backBitmap)
        back.width = 0.42f
        back.height = 0.42f * UIPainter.CARD_H / UIPainter.CARD_W
        back.x = -1.35f
        back.y = -0.95f
        back.z = -2.2f
        back.yaw = 0.55f
        back.onSelect = { renderer.back() }
        panels.add(back)
    }

    override fun onAction(action: VRAction): Boolean {
        when (action) {
            VRAction.BACK -> {
                renderer.back()
                return true
            }
            VRAction.SELECT -> {
                hovered?.onSelect?.invoke()
                return true
            }
            else -> return false
        }
    }
}
