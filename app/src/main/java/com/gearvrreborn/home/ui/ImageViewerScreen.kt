package com.gearvrreborn.home.ui

import android.graphics.Bitmap
import com.gearvrreborn.home.MainActivity
import com.gearvrreborn.home.data.GalleryItem
import com.gearvrreborn.home.data.GalleryLoader
import com.gearvrreborn.home.data.MediaMode
import com.gearvrreborn.home.engine.Panel
import com.gearvrreborn.home.engine.UIPainter
import com.gearvrreborn.home.engine.VRAction
import com.gearvrreborn.home.render.SceneRenderer
import com.gearvrreborn.home.render.VRRenderer

/**
 * Full screen image view with three layouts:
 *
 *  - Flat: an ordinary photo on a floating screen.
 *  - 360: an equirectangular photo projected on a sphere you can look around.
 *  - SBS / over-under: one half of the image is sent to each eye, so the photo
 *    is genuinely stereoscopic rather than two copies side by side.
 *
 * UP cycles the layout, so a file with an unexpected name can always be fixed.
 */
class ImageViewerScreen(
    host: MainActivity,
    renderer: VRRenderer,
    private val item: GalleryItem
) : Screen(host, renderer) {

    private var imagePanel: Panel? = null
    private var infoPanel: Panel? = null
    private var zoomed = false
    private var aspect = 1.5f
    private var mode = MediaMode.guess(item.name, item.width, item.height)

    @Volatile private var bitmap: Bitmap? = null
    @Volatile private var failed = false
    @Volatile private var loading = true

    override fun onCreate() {
        title = item.name
        val placeholder = UIPainter.textBlock("Loading", item.name, 0xFFFFFFFF.toInt(), 800)
        val panel = Panel(placeholder)
        panel.width = 1.4f
        panel.height = 1.4f * placeholder.height / placeholder.width
        panel.z = -2.4f
        panel.interactive = false
        panels.add(panel)
        imagePanel = panel

        infoPanel = addTextBlock(
            null,
            "UP: flat / 360 / SBS / over-under · tap: zoom · back: return",
            0xFFFFFFFF.toInt(),
            1.3f, 0f, -1.02f, -2.2f, 900
        )

        val worker = Thread {
            val loadedBitmap = GalleryLoader(host.contentResolver).fullImage(item, 1800)
            bitmap = loadedBitmap
            if (loadedBitmap == null) failed = true
            loading = false
        }
        worker.name = "image-load"
        worker.start()
    }

    override fun update(dt: Float) {
        super.update(dt)
        if (loading) return
        val bmp = bitmap ?: return
        val panel = imagePanel ?: return
        if (panel.bitmap === bmp && !needsLayout) return
        needsLayout = false

        aspect = bmp.width.toFloat() / bmp.height.toFloat()
        panel.replaceBitmap(bmp)
        layoutPanel(panel, bmp)
    }

    private var needsLayout = true

    private fun layoutPanel(panel: Panel, bmp: Bitmap) {
        val a = bmp.width.toFloat() / bmp.height.toFloat()
        when (mode) {
            MediaMode.PANO -> {
                panel.visible = false
                panel.interactive = false
            }
            MediaMode.SBS, MediaMode.OU -> {
                // Each eye sees half of the source, so the on-screen quad has the
                // aspect of a single view.
                val perEye = if (mode == MediaMode.SBS) a / 2f else a * 2f
                panel.visible = true
                panel.interactive = false
                panel.width = 1.9f
                panel.height = 1.9f / perEye.coerceAtLeast(0.2f)
                panel.z = -2.3f
            }
            MediaMode.FLAT -> {
                val maxWidth = if (zoomed) 2.6f else 1.9f
                panel.visible = true
                panel.interactive = false
                panel.width = maxWidth
                panel.height = maxWidth / a.coerceAtLeast(0.2f)
                panel.z = -2.3f
            }
        }
    }

    private fun split(): Int = when (mode) {
        MediaMode.SBS -> 1
        MediaMode.OU -> 2
        else -> 0
    }

    override fun drawPanels(scene: SceneRenderer, view: FloatArray, proj: FloatArray) {
        val panel = imagePanel
        // drawPanel uploads the bitmap on its first call, so it must be called even
        // while tex is still 0.
        if (panel != null) {
            if (mode == MediaMode.PANO) {
                scene.drawPanorama(panel, view, proj)
            } else {
                scene.drawPanel(panel, view, proj, split())
            }
        }
        // Draw everything else directly: the base implementation would draw the
        // image a second time, un-cropped, over the stereo version.
        for (p in panels) {
            if (p === panel) continue
            scene.drawPanel(p, view, proj)
        }
    }

    override fun onAction(action: VRAction): Boolean {
        when (action) {
            VRAction.BACK -> {
                renderer.back()
                return true
            }
            VRAction.UP, VRAction.LONG_PRESS -> {
                mode = mode.next()
                needsLayout = true
                imagePanel?.let { p -> bitmap?.let { b -> layoutPanel(p, b) } }
                refreshInfo()
                return true
            }
            VRAction.SELECT -> {
                if (failed) return true
                if (mode == MediaMode.FLAT) {
                    zoomed = !zoomed
                    imagePanel?.let { p -> bitmap?.let { b -> layoutPanel(p, b) } }
                }
                return true
            }
            else -> return false
        }
    }

    private fun refreshInfo() {
        val bitmapInfo = UIPainter.compactStatus(item.name, "${mode.label} view", 0xFF4FC3F7.toInt())
        infoPanel?.let { panel ->
            panel.replaceBitmap(bitmapInfo)
            panel.width = 1.4f
            panel.height = panel.width * bitmapInfo.height / bitmapInfo.width
        }
    }
}
