package com.gearvrreborn.home.ui

import com.gearvrreborn.home.MainActivity
import com.gearvrreborn.home.engine.Panel
import com.gearvrreborn.home.engine.UIPainter
import com.gearvrreborn.home.engine.VRAction
import com.gearvrreborn.home.render.VRRenderer

/** Paginated paragraph panel, used for info, device report and placeholders. */
class InfoScreen(
    host: MainActivity,
    renderer: VRRenderer,
    private val heading: String,
    private val body: String
) : Screen(host, renderer) {

    private val pages = ArrayList<Panel>()
    private var index = 0

    override fun onCreate() {
        title = heading
        val chunks = split(body)
        for ((i, chunk) in chunks.withIndex()) {
            val panel = addTextBlock(
                if (i == 0) heading else "$heading (${i + 1})",
                chunk,
                0xFFFFFFFF.toInt(),
                1.75f, 0f, 0.30f, -2.8f
            )
            panel.visible = i == 0
            pages.add(panel)
        }

        val back = UIPainter.appCard("Back", 0xFF90A4AE.toInt(), com.gearvrreborn.home.engine.Glyph.BACK, false)
        val backPanel = Panel(back)
        backPanel.width = 0.42f
        backPanel.height = 0.42f * back.height / back.width
        backPanel.x = -1.55f
        backPanel.y = -0.95f
        backPanel.z = -2.4f
        backPanel.yaw = 0.5f
        backPanel.onSelect = { renderer.back() }
        panels.add(backPanel)
    }

    private fun split(text: String): List<String> {
        if (text.length <= 820) return listOf(text)
        val out = ArrayList<String>()
        var rest = text
        while (rest.isNotEmpty()) {
            if (rest.length <= 820) {
                out.add(rest)
                break
            }
            var cut = rest.lastIndexOf('\n', 800)
            if (cut < 300) cut = 800
            out.add(rest.substring(0, cut).trim())
            rest = rest.substring(cut).trim()
        }
        return out
    }

    override fun onAction(action: VRAction): Boolean {
        when (action) {
            VRAction.BACK -> {
                renderer.back()
                return true
            }
            VRAction.UP, VRAction.LEFT -> {
                if (index > 0) {
                    pages[index].visible = false
                    index--
                    pages[index].visible = true
                }
                return true
            }
            VRAction.DOWN, VRAction.RIGHT -> {
                if (index < pages.size - 1) {
                    pages[index].visible = false
                    index++
                    pages[index].visible = true
                }
                return true
            }
            else -> return false
        }
    }
}
