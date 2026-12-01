package com.gearvrreborn.home.ui

import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import com.gearvrreborn.home.MainActivity
import com.gearvrreborn.home.data.GalleryItem
import com.gearvrreborn.home.data.MediaMode
import com.gearvrreborn.home.engine.Panel
import com.gearvrreborn.home.engine.UIPainter
import com.gearvrreborn.home.engine.VRAction
import com.gearvrreborn.home.render.SceneRenderer
import com.gearvrreborn.home.render.VRRenderer
import java.util.Locale

/**
 * Plays a video from storage inside VR.
 *
 * MediaPlayer decodes into a SurfaceTexture; the GL thread pulls each frame into
 * an external-OES texture and draws it as a flat screen, as a 360 sphere, or
 * cropped per eye for side-by-side / over-under stereo footage.
 */
class VideoScreen(
    host: MainActivity,
    renderer: VRRenderer,
    private val item: GalleryItem
) : Screen(host, renderer) {

    private var player: MediaPlayer? = null
    private var surfaceTexture: SurfaceTexture? = null

    @Volatile private var prepared = false
    @Volatile private var playing = false
    @Volatile private var durationMs = 0
    @Volatile private var failure: String? = null

    private var aspect = 1.6f
    private var mode = MediaMode.guess(item.name, item.width, item.height)
    private var info: Panel? = null
    private var infoClock = 0f
    private var infoText = ""

    override fun onCreate() {
        title = item.name

        val placeholder = UIPainter.textBlock("Loading video", item.name, 0xFFFF8A65.toInt(), 900)
        val panel = Panel(placeholder)
        panel.width = 1.4f
        panel.height = 1.4f * placeholder.height / placeholder.width
        panel.x = 0f
        panel.y = 0f
        panel.z = -2.3f
        panel.interactive = false
        panels.add(panel)
        info = panel

        if (item.width > 0 && item.height > 0) {
            aspect = item.width.toFloat() / item.height.toFloat()
        }

        // The SurfaceTexture and its GL texture must be created on the GL thread.
        val st = renderer.scene.ensureVideoTarget()
        surfaceTexture = st
        host.onUi { startPlayback(st) }
    }

    private fun startPlayback(st: SurfaceTexture?) {
        if (st == null) {
            failure = "Video surface unavailable"
            return
        }
        runCatching {
            val mp = MediaPlayer()
            mp.setDataSource(host, item.uri)
            mp.setSurface(Surface(st))
            mp.isLooping = true
            mp.setOnPreparedListener { p ->
                prepared = true
                durationMs = p.duration.coerceAtLeast(0)
                if (p.videoWidth > 0 && p.videoHeight > 0) {
                    aspect = p.videoWidth.toFloat() / p.videoHeight.toFloat()
                }
                runCatching {
                    p.start()
                    playing = true
                }
            }
            mp.setOnErrorListener { _, what, extra ->
                failure = "Playback error ($what/$extra)"
                true
            }
            mp.prepareAsync()
            player = mp
        }.onFailure {
            failure = it.message ?: "Could not open video"
        }
    }

    override fun update(dt: Float) {
        super.update(dt)
        // Pull the newest decoded frame into the texture (GL thread).
        renderer.scene.updateVideoFrame()

        infoClock += dt
        if (infoClock >= 0.35f) {
            infoClock = 0f
            refreshInfo()
        }
    }

    private fun refreshInfo() {
        val text = if (failure != null) {
            "Could not play this file: $failure"
        } else if (!prepared) {
            "Preparing ${item.name}…"
        } else {
            val pos = runCatching { player?.currentPosition ?: 0 }.getOrDefault(0)
            val total = if (durationMs > 0) durationMs else item.durationMs.toInt()
            "Playing ${clock(pos)} / ${clock(total)} · ${mode.label}"
        }
        if (text == infoText) return
        infoText = text
        val bitmap = UIPainter.compactStatus(item.name, text, 0xFFFF8A65.toInt())
        info?.let { panel ->
            panel.replaceBitmap(bitmap)
            panel.width = 1.5f
            panel.height = panel.width * bitmap.height / bitmap.width
            panel.y = -1.08f
            panel.z = -2.2f
        }
    }

    private fun clock(ms: Int): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60)
    }

    override fun drawPanels(scene: SceneRenderer, view: FloatArray, proj: FloatArray) {
        when (mode) {
            MediaMode.PANO -> scene.drawVideoSphere(view, proj)
            MediaMode.SBS -> scene.drawVideoFlat(aspect / 2f, 1, view, proj)
            MediaMode.OU -> scene.drawVideoFlat(aspect * 2f, 2, view, proj)
            MediaMode.FLAT -> scene.drawVideoFlat(aspect, 0, view, proj)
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
                host.onUi {
                    val mp = player ?: return@onUi
                    runCatching {
                        if (mp.isPlaying) {
                            mp.pause(); playing = false
                        } else {
                            mp.start(); playing = true
                        }
                    }
                }
                infoClock = 1f
                return true
            }
            VRAction.UP, VRAction.LONG_PRESS -> {
                mode = mode.next()
                infoClock = 1f
                return true
            }
            VRAction.DOWN -> {
                host.onUi { runCatching { player?.seekTo(0) } }
                infoClock = 1f
                return true
            }
            VRAction.LEFT -> {
                host.onUi {
                    val mp = player ?: return@onUi
                    runCatching { mp.seekTo((mp.currentPosition - 10_000).coerceAtLeast(0)) }
                }
                infoClock = 1f
                return true
            }
            VRAction.RIGHT -> {
                host.onUi {
                    val mp = player ?: return@onUi
                    runCatching { mp.seekTo(mp.currentPosition + 10_000) }
                }
                infoClock = 1f
                return true
            }
            else -> return false
        }
    }

    override fun onDestroy() {
        host.onUi {
            runCatching { player?.stop() }
            runCatching { player?.release() }
            player = null
        }
        surfaceTexture = null
        renderer.scene.releaseVideoTarget()
        super.onDestroy()
    }
}
