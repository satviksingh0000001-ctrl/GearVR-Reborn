package com.gearvrreborn.home.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import com.gearvrreborn.home.MainActivity
import com.gearvrreborn.home.engine.Panel
import com.gearvrreborn.home.engine.UIPainter
import com.gearvrreborn.home.engine.VRAction
import com.gearvrreborn.home.render.VRRenderer
import java.net.URLEncoder

/**
 * A real web browser inside VR.
 *
 * The page is rendered by the platform WebView into an offscreen bitmap (a
 * software layer, so the pixels can be captured every frame), uploaded as a
 * texture and shown on a floating panel. Because the panel is an ordinary
 * textured quad, the page is automatically drawn twice when stereo is on,
 * which is exactly what each eye should see.
 *
 * Typing uses the system keyboard through a hidden EditText in MainActivity;
 * the gaze reticle doubles as the mouse pointer, and Select dispatches a real
 * touch at the point where the gaze crosses the page.
 */
class BrowserScreen(
    host: MainActivity,
    renderer: VRRenderer,
    private val startUrl: String = HOME_URL
) : Screen(host, renderer) {

    private class Button(val panel: Panel, val action: () -> Unit)

    private val lock = Any()

    @Volatile private var web: WebView? = null
    @Volatile private var url = startUrl
    @Volatile private var status = "Starting…"
    @Volatile private var frameReady = false
    @Volatile private var capturing = false

    /** Virtual-display capture: real hardware video layers reach this path. */
    @Volatile private var capture: WebCapture? = null
    @Volatile private var webRoot: FrameLayout? = null
    @Volatile private var fullscreenView: View? = null
    @Volatile private var customCallback: WebChromeClient.CustomViewCallback? = null
    @Volatile private var presentation: android.app.Presentation? = null
    @Volatile private var pendingPixels: java.nio.ByteBuffer? = null
    @Volatile private var pendingW = 0
    @Volatile private var pendingH = 0
    @Volatile private var pageFrames = 0L

    /** True when the virtual display produced nothing and we fell back to draw(). */
    @Volatile private var softwareMode = false
    private var noFrameClock = 0f
    private var frameLogClock = 0f

    private var front: Bitmap = UIPainter.newBitmap(PAGE_W, PAGE_H)
    private var back: Bitmap = UIPainter.newBitmap(PAGE_W, PAGE_H)

    private var pagePanel: Panel? = null
    private var barPanel: Panel? = null
    private var hintPanel: Panel? = null
    private var cursor: Panel? = null
    private var buttons = ArrayList<Button>()

    private var captureClock = 0f
    private var barClock = 0f
    private var barUrl = ""
    private var barStatus = ""
    private var editing = false
    private var lastAction = 0f

    override fun onCreate() {
        title = "Browser"

        val placeholder = UIPainter.browserPlaceholder("Loading browser…")
        val page = Panel(placeholder)
        page.width = PAGE_W_M
        page.height = PAGE_W_M * PAGE_H / PAGE_W
        page.x = 0f
        page.y = PAGE_Y
        page.z = PAGE_Z
        page.interactive = true
        page.tag = "page"
        page.onSelect = { clickAtGaze() }
        panels.add(page)
        pagePanel = page

        val bar = Panel(UIPainter.browserBar(startUrl, status, true))
        bar.width = PAGE_W_M
        bar.height = bar.width * BAR_H / BAR_W
        bar.x = 0f
        bar.y = BAR_Y
        bar.z = PAGE_Z
        bar.tag = "bar"
        bar.onSelect = { beginUrlEdit() }
        panels.add(bar)
        barPanel = bar

        addButton("◀", -1.20f) { onUi { web?.goBack() } }
        addButton("▶", -0.72f) { onUi { web?.goForward() } }
        addButton("Reload", -0.14f) { onUi { web?.reload() } }
        addButton("YouTube", 0.56f) { loadUrl(HOME_URL) }
        addButton("Exit", 1.24f) { renderer.back() }

        // Gaze cursor drawn on the page itself, so the pointer is visible against
        // any content (the centre reticle disappears on bright pages).
        val pointer = Panel(UIPainter.reticle(96, 0f, 0xFF4FC3F7.toInt()))
        pointer.width = 0.055f
        pointer.height = 0.055f
        pointer.x = 0f
        pointer.y = 0f
        pointer.z = PAGE_Z + 0.01f
        pointer.interactive = false
        pointer.alpha = 0.95f
        pointer.visible = false
        panels.add(pointer)
        cursor = pointer

        val hint = addTextBlock(
            null,
            "Look at the page and select to click · swipe up / down to scroll · " +
                "select the address bar to type · long press reloads",
            0xFFFFFFFF.toInt(),
            1.7f, 0f, -1.28f, -2.6f, 900
        )
        hint.interactive = false
        hintPanel = hint

        createWebView()
    }

    private fun addButton(label: String, x: Float, action: () -> Unit) {
        val bmp = UIPainter.pill(label, 0xFF4FC3F7.toInt(), false)
        val panel = Panel(bmp)
        panel.width = BUTTON_W
        panel.height = BUTTON_W * bmp.height / bmp.width
        panel.x = x
        panel.y = BUTTON_Y
        panel.z = PAGE_Z - 0.02f
        panel.onSelect = action
        panels.add(panel)
        buttons.add(Button(panel, action))
    }

    // ------------------------------------------------------------------ web view

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView() {
        host.onUi {
            val wv = WebView(host)
            wv.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                loadsImagesAutomatically = true
                useWideViewPort = true
                loadWithOverviewMode = true
                mediaPlaybackRequiresUserGesture = false
                builtInZoomControls = false
                setSupportZoom(false)
                cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
                userAgentString = userAgentString.replace("; wv", "")
            }
            wv.setBackgroundColor(0xFF0E1620.toInt())
            // Hardware accelerated: the browser (and its video layers) is
            // composited by SurfaceFlinger onto a private virtual display, which
            // we read back with an ImageReader.
            wv.setLayerType(View.LAYER_TYPE_HARDWARE, null)
            wv.isFocusable = true
            wv.isFocusableInTouchMode = true
            wv.visibility = View.VISIBLE
            wv.alpha = 1f
            wv.webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, address: String?, favicon: Bitmap?) {
                    url = address ?: url
                    status = "Loading…"
                }

                override fun onPageFinished(view: WebView?, address: String?) {
                    url = address ?: url
                    status = "Ready"
                }

                override fun onReceivedError(
                    view: WebView?,
                    errorCode: Int,
                    description: String?,
                    failingUrl: String?
                ) {
                    status = "Error: ${description ?: errorCode}"
                }
            }
            // Fullscreen video: the site's player replaces the page on the same
            // virtual display, so tapping fullscreen keeps working in VR.
            wv.webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    customCallback = callback
                    onUi {
                        val root = webRoot ?: return@onUi
                        (view.parent as? ViewGroup)?.removeView(view)
                        (root.getChildAt(0))?.let { root.removeView(it) }
                        root.addView(
                            view,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                        fullscreenView = view
                    }
                }

                override fun onHideCustomView() {
                    onUi {
                        val root = webRoot ?: return@onUi
                        val view = fullscreenView
                        if (view != null) {
                            root.removeView(view)
                            fullscreenView = null
                        }
                        val wv = web ?: return@onUi
                        if (wv.parent == null) {
                            root.addView(wv, FrameLayout.LayoutParams(PAGE_W, PAGE_H))
                        }
                        customCallback = null
                    }
                }
            }

            wv.measure(
                View.MeasureSpec.makeMeasureSpec(PAGE_W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(PAGE_H, View.MeasureSpec.EXACTLY)
            )
            wv.layout(0, 0, PAGE_W, PAGE_H)

            web = wv
            status = "Loading…"

            // Put the page on its own virtual display and read the composited
            // frames back. This is what makes video visible: a hardware video
            // layer never appears in View.draw(), but it is always part of the
            // display composition.
            val cap = WebCapture(host, PAGE_W, PAGE_H) { pixels, w, h ->
                pendingW = w
                pendingH = h
                pendingPixels = pixels
            }
            capture = cap
            val display = cap.start()
            if (display == null) {
                startSoftwareMode(wv)
            } else {
                try {
                    val pres = android.app.Presentation(host, display)
                    val root = FrameLayout(host)
                    root.addView(wv, FrameLayout.LayoutParams(PAGE_W, PAGE_H))
                    webRoot = root
                    pres.setContentView(root)
                    pres.show()
                    presentation = pres
                } catch (t: Throwable) {
                    android.util.Log.w("GVR", "presentation failed: $t")
                    startSoftwareMode(wv)
                }
            }

            wv.loadUrl(normalise(startUrl))
        }
    }

    /**
     * Legacy path: park the WebView in our own window on a software layer and
     * blit it into a bitmap. Keeps HTML/text pages working on devices where a
     * virtual display cannot be created, at the cost of video frames.
     */
    private fun startSoftwareMode(wv: WebView) {
        softwareMode = true
        onUi {
            wv.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            (wv.parent as? ViewGroup)?.removeView(wv)
            val params = FrameLayout.LayoutParams(PAGE_W, PAGE_H)
            (host.window.decorView as ViewGroup).addView(wv, params)
            wv.translationX = 6000f
            wv.measure(
                View.MeasureSpec.makeMeasureSpec(PAGE_W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(PAGE_H, View.MeasureSpec.EXACTLY)
            )
            wv.layout(0, 0, PAGE_W, PAGE_H)
            status = "Ready (no video)"
        }
    }

    private fun onUi(block: () -> Unit) = host.onUi(block)

    // ------------------------------------------------------------------ capture

    private fun requestCapture() {
        if (!softwareMode || web == null || capturing) return
        capturing = true
        onUi {
            try {
                val wv = web
                if (wv != null) {
                    val canvas = Canvas(back)
                    canvas.drawColor(0xFF0E1620.toInt())
                    wv.draw(canvas)
                    synchronized(lock) {
                        val swap = front
                        front = back
                        back = swap
                        frameReady = true
                    }
                }
            } catch (t: Throwable) {
                status = "Render error"
            } finally {
                capturing = false
            }
        }
    }

    // ------------------------------------------------------------------ lifecycle

    override fun update(dt: Float) {
        super.update(dt)
        lastAction += dt

        // Live frame from the virtual display: hand it to the panel, which
        // uploads it on this (GL) thread during draw, then frees the buffer.
        val pixels = pendingPixels
        val page = pagePanel
        if (pixels != null && page != null) {
            pendingPixels = null
            pageFrames++
            page.frameBuffer = pixels
            page.frameW = pendingW
            page.frameH = pendingH
            page.onFrameConsumed = { capture?.releaseFrame() }
            if (page.bitmap != null) {
                page.bitmap = null
                page.dirty = false
            }
            if (pageFrames == 1L) {
                android.util.Log.i("GVR", "browser live capture: ${pendingW}x${pendingH} via virtual display")
            }
        }

        frameLogClock += dt
        if (frameLogClock >= 5f) {
            frameLogClock = 0f
            android.util.Log.i(
                "GVR",
                "browser frames=${capture?.frames ?: -1} shown=$pageFrames software=$softwareMode"
            )
        }

        // If the virtual display never delivers anything, degrade to the old
        // software capture so pages still work (video will be blank).
        if (!softwareMode && pageFrames == 0L) {
            noFrameClock += dt
            if (noFrameClock > 4f) {
                android.util.Log.w("GVR", "virtual display gave no frames; software fallback")
                web?.let { wv -> startSoftwareMode(wv) }
            }
        }

        if (softwareMode) {
            if (frameReady) {
                frameReady = false
                val target = synchronized(lock) { front }
                if (page != null && page.bitmap !== target) {
                    val old = page.bitmap
                    page.bitmap = target
                    page.dirty = true
                    if (old != null && old !== front && old !== back && !old.isRecycled) old.recycle()
                }
            }
            captureClock += dt
            if (captureClock >= CAPTURE_INTERVAL) {
                captureClock = 0f
                requestCapture()
            }
        }

        // Park the gaze cursor on the page surface.
        cursor?.let { c ->
            val page = pagePanel
            val uv = page?.hitPoint(renderer.gazeOrigin(), renderer.gazeDir())
            if (page != null && uv != null) {
                c.visible = true
                c.x = page.x + (uv[0] - 0.5f) * page.width
                c.y = page.y + (0.5f - uv[1]) * page.height
                c.z = page.z + 0.01f
            } else {
                c.visible = false
            }
        }

        barClock += dt
        if (barClock >= 0.2f) {
            barClock = 0f
            val shortUrl = when {
                editing -> url
                url.length > 62 -> url.substring(0, 59) + "…"
                else -> url
            }
            if (shortUrl != barUrl || status != barStatus) {
                barUrl = shortUrl
                barStatus = status
                barPanel?.let { bar ->
                    val bitmap = UIPainter.browserBar(shortUrl, status, url.startsWith("https"))
                    bar.replaceBitmap(bitmap)
                    bar.height = bar.width * bitmap.height / bitmap.width
                }
            }
        }
    }

    override fun onDestroy() {
        pagePanel?.let {
            it.bitmap = null
            it.frameBuffer = null
            it.onFrameConsumed = null
        }
        barPanel?.let { it.bitmap = null }
        hintPanel?.let { it.bitmap = null }
        capture?.stop()
        capture = null
        onUi {
            val pres = presentation
            presentation = null
            try {
                pres?.dismiss()
            } catch (t: Throwable) {
                // already gone
            }
            val wv = web
            web = null
            if (wv != null) {
                wv.stopLoading()
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.destroy()
            }
        }
        super.onDestroy()
        if (!front.isRecycled) front.recycle()
        if (!back.isRecycled) back.recycle()
    }

    // ------------------------------------------------------------------ actions

    private fun clickAtGaze() {
        val page = pagePanel ?: return
        val uv = page.hitPoint(renderer.gazeOrigin(), renderer.gazeDir()) ?: return
        val px = (uv[0] * PAGE_W).coerceIn(1f, PAGE_W - 1f)
        val py = (uv[1] * PAGE_H).coerceIn(1f, PAGE_H - 1f)
        onUi {
            val wv = web ?: return@onUi
            val now = SystemClock.uptimeMillis()
            val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, px, py, 0)
            wv.dispatchTouchEvent(down)
            down.recycle()
            val up = MotionEvent.obtain(now, now + 40, MotionEvent.ACTION_UP, px, py, 0)
            wv.dispatchTouchEvent(up)
            up.recycle()
        }
    }

    private fun beginUrlEdit() {
        editing = true
        host.showTextInput(
            if (url.startsWith("http")) url else "https://$url",
            onChange = { text ->
                url = text
                barUrl = ""
            },
            onSubmit = { text ->
                editing = false
                if (text.isNotBlank()) loadUrl(text)
            }
        )
    }

    private fun loadUrl(text: String) {
        val target = normalise(text)
        url = target
        status = "Loading…"
        barClock = 1f // rebuild the bar now
        onUi { web?.loadUrl(target) }
    }

    private fun normalise(input: String): String {
        val text = input.trim()
        if (text.isEmpty()) return HOME_URL
        if (text.startsWith("http://") || text.startsWith("https://")) return text
        return if (text.contains(".") && !text.contains(" ")) {
            "https://$text"
        } else {
            "https://m.youtube.com/results?search_query=" +
                URLEncoder.encode(text, "UTF-8")
        }
    }

    override fun onAction(action: VRAction): Boolean {
        when (action) {
            VRAction.BACK -> {
                renderer.back()
                return true
            }
            VRAction.UP -> {
                if (lastAction > 0.2f) {
                    lastAction = 0f
                    onUi { web?.scrollBy(0, -PAGE_H / 2) }
                }
                return true
            }
            VRAction.DOWN -> {
                if (lastAction > 0.2f) {
                    lastAction = 0f
                    onUi { web?.scrollBy(0, PAGE_H / 2) }
                }
                return true
            }
            VRAction.LEFT -> {
                onUi { web?.goBack() }
                return true
            }
            VRAction.RIGHT -> {
                onUi { web?.goForward() }
                return true
            }
            VRAction.LONG_PRESS -> {
                onUi { web?.reload() }
                return true
            }
            VRAction.SELECT -> {
                val hit = hovered
                if (hit != null) {
                    hit.onSelect?.invoke()
                } else {
                    clickAtGaze()
                }
                return true
            }
            VRAction.MENU -> {
                // MENU is the typing shortcut: open the keyboard on the address bar.
                beginUrlEdit()
                return true
            }
            else -> return false
        }
    }

    override fun defaultTarget(): Panel? = hovered ?: barPanel

    companion object {
        /** Start page: YouTube, as the browser doubles as a YouTube client. */
        const val HOME_URL = "https://m.youtube.com/"

        private const val PAGE_W = 1024
        private const val PAGE_H = 640
        private const val PAGE_W_M = 2.6f
        private const val PAGE_Y = -0.30f
        private const val PAGE_Z = -3.1f
        private const val BAR_W = 1600f
        private const val BAR_H = 150f
        private const val BAR_Y = 0.90f
        private const val BUTTON_W = 0.46f
        private const val BUTTON_Y = 0.645f
        private const val CAPTURE_INTERVAL = 0.22f
    }
}
