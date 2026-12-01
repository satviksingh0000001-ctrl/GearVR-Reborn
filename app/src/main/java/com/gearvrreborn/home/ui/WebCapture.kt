package com.gearvrreborn.home.ui

import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.Display
import java.nio.ByteBuffer

/**
 * Lives the WebView on a private virtual display and reads its composited
 * frames back through an [ImageReader].
 *
 * The old approach drew the WebView into a Bitmap with [android.view.View.draw],
 * which only ever sees software-layer content: HTML, CSS and images came
 * through, but decoded video lives on its own hardware layer that
 * SurfaceFlinger composites. Here the whole display — including those hardware
 * video layers — is composited into the ImageReader surface, so YouTube and
 * every other video site show real moving pictures.
 *
 * Frames arrive on a background thread as row-packed RGBA8888 in [onFrame]. The
 * same buffer is reused for every frame, so the consumer must call
 * [releaseFrame] once it has uploaded the pixels to the GPU.
 */
class WebCapture(
    private val context: Context,
    private val width: Int,
    private val height: Int,
    private val onFrame: (ByteBuffer, Int, Int) -> Unit
) {

    private val thread = HandlerThread("gvr-web-capture").apply { start() }
    private val handler = Handler(thread.looper)

    private val reader: ImageReader =
        ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 4)

    private val packed: ByteBuffer = ByteBuffer.allocateDirect(width * height * 4)

    private var virtual: VirtualDisplay? = null
    private var lastFrameAt = 0L

    /** True while the consumer still owns [packed]; frames are dropped meanwhile. */
    @Volatile
    private var busy = false

    @Volatile
    var frames: Long = 0L
        private set

    val densityDpi: Int = DENSITY

    fun start(): Display? {
        virtual = try {
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            dm.createVirtualDisplay(
                "gvr-web",
                width,
                height,
                DENSITY,
                reader.surface,
                0
            )
        } catch (t: Throwable) {
            Log.w(TAG, "virtual display failed: $t")
            null
        }
        reader.setOnImageAvailableListener({ r -> drain(r) }, handler)
        return virtual?.display
    }

    private fun drain(r: ImageReader) {
        val image = try {
            r.acquireLatestImage()
        } catch (t: Throwable) {
            Log.w(TAG, "acquire failed: $t")
            null
        } ?: return
        try {
            if (busy) return
            val now = SystemClock.uptimeMillis()
            if (now - lastFrameAt < MIN_FRAME_MS) return

            val plane = image.planes[0]
            val src = plane.buffer
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride
            val rowBytes = width * 4

            packed.clear()
            src.rewind()
            if (rowStride == rowBytes && pixelStride == 4) {
                if (src.remaining() < rowBytes * height) return
                src.position(0)
                src.limit(rowBytes * height)
                packed.put(src)
            } else {
                // Hardware strides rarely match the width; copy row by row.
                val row = ByteArray(rowStride.coerceAtLeast(rowBytes))
                for (y in 0 until height) {
                    val len = minOf(rowStride, src.remaining())
                    if (len < rowBytes) break
                    src.get(row, 0, len)
                    packed.put(row, 0, rowBytes)
                }
            }
            packed.flip()
            lastFrameAt = now
            frames++
            busy = true
            onFrame(packed, width, height)
        } catch (t: Throwable) {
            Log.w(TAG, "frame failed: $t")
            busy = false
        } finally {
            image.close()
        }
    }

    /** Called on the GL thread after the pixels have been uploaded. */
    fun releaseFrame() {
        busy = false
    }

    fun stop() {
        reader.setOnImageAvailableListener(null, null)
        try {
            virtual?.release()
        } catch (t: Throwable) {
            Log.w(TAG, "release failed: $t")
        }
        virtual = null
        try {
            reader.close()
        } catch (t: Throwable) {
            // already closed
        }
        thread.quitSafely()
    }

    companion object {
        private const val TAG = "GVR-CAP"
        private const val DENSITY = 240
        /** ~30 fps ceiling: enough for smooth video, light enough for the GL thread. */
        private const val MIN_FRAME_MS = 33L
    }
}
