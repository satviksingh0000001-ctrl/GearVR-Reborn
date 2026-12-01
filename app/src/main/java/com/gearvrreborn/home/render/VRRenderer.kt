package com.gearvrreborn.home.render

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.util.Log
import com.gearvrreborn.home.MainActivity
import com.gearvrreborn.home.data.DeviceCompat
import com.gearvrreborn.home.data.Prefs
import com.gearvrreborn.home.data.Theme
import com.gearvrreborn.home.data.Themes
import com.gearvrreborn.home.engine.GLUtil
import com.gearvrreborn.home.engine.HeadTracker
import com.gearvrreborn.home.engine.Mat4
import com.gearvrreborn.home.engine.Panel
import com.gearvrreborn.home.engine.UIPainter
import com.gearvrreborn.home.engine.VRAction
import com.gearvrreborn.home.engine.VRInput
import com.gearvrreborn.home.ui.HomeScreen
import com.gearvrreborn.home.ui.Screen
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.atan
import kotlin.math.tan

/**
 * Stereo renderer: scene into one framebuffer per eye, then a barrel-distortion
 * composite to the screen halves. No Oculus, Cardboard or GearVRf runtime.
 */
class VRRenderer(
    val activity: MainActivity,
    val prefs: Prefs,
    val tracker: HeadTracker,
    val compat: DeviceCompat,
    val input: VRInput
) : GLSurfaceView.Renderer {

    val scene = SceneRenderer()
    private val screens = ArrayList<Screen>()

    var time = 0f
        private set
    private var lastNanos = 0L
    private var fpsTimer = 0f
    private var fpsFrames = 0
    var measuredFps = 0f
        private set

    private var surfaceW = 1
    private var surfaceH = 1
    private var eyeW = 1
    private var eyeH = 1
    private var targetsStereo = false

    private val fbo = IntArray(2)
    private val colorTex = IntArray(2)
    private val depthRb = IntArray(2)
    private var targetsReady = false

    private val view = FloatArray(16)
    private val viewTmp = FloatArray(16)
    private val eyeView = FloatArray(16)
    private val proj = FloatArray(16)
    private val eyeOffset = FloatArray(16)
    private val flip = FloatArray(16)

    private val rightVec = FloatArray(3)
    private val upVec = FloatArray(3)
    private val forwardVec = FloatArray(3)
    private val origin = floatArrayOf(0f, 0f, 0f)

    private val dotPanel = Panel()
    private val ringPanel = Panel()
    private var dwell = 0f
    private var selectCooldown = 0f
    private var lastDebugLog = 0f
    private val debuggable: Boolean =
        (activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
    @Volatile private var forceRealloc = false
    var lastGpuError: String = ""
        private set

    /** Gaze ray origin (the viewer) and direction, in world space. */
    fun gazeOrigin(): FloatArray = origin

    fun gazeDir(): FloatArray = forwardVec

    val screen: Screen? get() = screens.lastOrNull()
    val screenDepth: Int get() = screens.size
    val hardwareTouchpad: Boolean = false

    init {
        dotPanel.bitmap = UIPainter.reticle(128, 0f, 0xFFFFFFFF.toInt())
        ringPanel.bitmap = UIPainter.reticle(128, 1f, 0xFFFFFFFF.toInt())
        dotPanel.width = 0.022f
        dotPanel.height = 0.022f
        dotPanel.z = -1.4f
        ringPanel.width = 0.05f
        ringPanel.height = 0.05f
        ringPanel.z = -1.4f
        dotPanel.interactive = false
        ringPanel.interactive = false
    }

    // ---------------------------------------------------------------- lifecycle

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        try {
            scene.init()
        } catch (t: Throwable) {
            lastGpuError = t.message ?: "shader init failed"
            Log.e("GVR", "Scene init failed", t)
            return
        }
        if (screens.isEmpty()) {
            screens.add(HomeScreen(activity, this).also { it.onCreate() })
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceW = width.coerceAtLeast(2)
        surfaceH = height.coerceAtLeast(2)
        ensureTargets()
    }

    private fun ensureTargets() {
        val stereo = prefs.stereo
        val w = if (stereo) surfaceW / 2 else surfaceW
        val h = surfaceH
        if (targetsReady && w == eyeW && h == eyeH && stereo == targetsStereo) return

        deleteTargets()
        eyeW = w.coerceAtLeast(2)
        eyeH = h.coerceAtLeast(2)
        targetsStereo = stereo
        val count = if (stereo) 2 else 1

        for (i in 0 until count) {
            val texIds = IntArray(1)
            GLES20.glGenTextures(1, texIds, 0)
            colorTex[i] = texIds[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, colorTex[i])
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, eyeW, eyeH, 0,
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
            )
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

            val rbs = IntArray(1)
            GLES20.glGenRenderbuffers(1, rbs, 0)
            depthRb[i] = rbs[0]
            GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, depthRb[i])
            GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, eyeW, eyeH)

            val fbos = IntArray(1)
            GLES20.glGenFramebuffers(1, fbos, 0)
            fbo[i] = fbos[0]
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo[i])
            GLES20.glFramebufferTexture2D(
                GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
                GLES20.GL_TEXTURE_2D, colorTex[i], 0
            )
            GLES20.glFramebufferRenderbuffer(
                GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT,
                GLES20.GL_RENDERBUFFER, depthRb[i]
            )
            val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
            val depthBits = IntArray(1)
            GLES20.glGetIntegerv(GLES20.GL_DEPTH_BITS, depthBits, 0)
            Log.i(
                "GVR",
                "fbo[$i]=${fbo[i]} status=0x${Integer.toHexString(status)} depthBits=${depthBits[0]} " +
                    "size=${eyeW}x$eyeH"
            )
            if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
                lastGpuError = "framebuffer incomplete: 0x${Integer.toHexString(status)}"
                Log.e("GVR", lastGpuError)
            }
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, 0)
        targetsReady = true
    }

    private fun deleteTargets() {
        for (i in 0..1) {
            if (fbo[i] != 0) GLES20.glDeleteFramebuffers(1, intArrayOf(fbo[i]), 0)
            if (colorTex[i] != 0) GLES20.glDeleteTextures(1, intArrayOf(colorTex[i]), 0)
            if (depthRb[i] != 0) GLES20.glDeleteRenderbuffers(1, intArrayOf(depthRb[i]), 0)
            fbo[i] = 0; colorTex[i] = 0; depthRb[i] = 0
        }
        targetsReady = false
    }

    // ---------------------------------------------------------------- navigation

    fun push(next: Screen) {
        screens.add(next)
        next.onCreate()
        dwell = 0f
    }

    fun pop() {
        if (screens.size <= 1) return
        screens.removeAt(screens.size - 1).onDestroy()
        dwell = 0f
    }

    fun back() {
        if (screens.size > 1) pop() else activity.finish()
    }

    private fun logState(current: Screen?) {
        val panelCount = current?.panels?.size ?: 0
        val textured = current?.panels?.count { it.tex != 0 } ?: 0
        val zeroTexWithBitmap = current?.panels?.count { it.tex == 0 && it.bitmap != null } ?: 0
                val vp = IntArray(4)
        GLES20.glGetIntegerv(GLES20.GL_VIEWPORT, vp, 0)
        Log.i(
            "GVR",
            "screen=${current?.title} panels=$panelCount tex=$textured " +
                "eyes=${eyeW}x$eyeH/${if (targetsStereo) "stereo" else "mono"} surf=${surfaceW}x$surfaceH " +
                "fbo=${fbo[0]},${fbo[1]} vp=${vp[0]},${vp[1]},${vp[2]},${vp[3]} " +
                "proj=${String.format("%.3f", proj[0])}/${String.format("%.3f", proj[5])} " +
                "fps=${String.format("%.1f", measuredFps)} err=[$lastGpuError]"
        )
    }

    /** Forces the eye framebuffers to be rebuilt (stereo mode changes). */
    fun forceTargetRealloc() {
        forceRealloc = true
    }

    // ---------------------------------------------------------------- frame

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        var dt = if (lastNanos == 0L) 0.016f else (now - lastNanos) / 1_000_000_000f
        lastNanos = now
        dt = dt.coerceIn(0f, 0.1f)
        time += dt

        fpsTimer += dt
        fpsFrames++
        if (fpsTimer >= 0.5f) {
            measuredFps = fpsFrames / fpsTimer
            fpsTimer = 0f
            fpsFrames = 0
        }

        if (!scene.isReady) {
            GLES20.glViewport(0, 0, surfaceW, surfaceH)
            GLES20.glClearColor(0.02f, 0.02f, 0.02f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            return
        }

        scene.deletePendingTextures()
        if (forceRealloc) {
            forceRealloc = false
            deleteTargets()
        }
        if (surfaceW > 2 && (!targetsReady || prefs.stereo != targetsStereo)) ensureTargets()
        if (!targetsReady) return

        tracker.viewMatrix(activity.currentDisplayRotation(), view)
        if (prefs.flipTracking) {
            Mat4.rotationY(Math.PI.toFloat(), flip)
            Mat4.multiply(view, flip, viewTmp)
            System.arraycopy(viewTmp, 0, view, 0, 16)
        }
        tracker.basis(rightVec, upVec, forwardVec)

        handleInput(dt)

        val theme = Themes.byId(prefs.themeId)
        val current = screen
        selectCooldown = (selectCooldown - dt).coerceAtLeast(0f)

        current?.update(dt)
        updateHover(current, dt)
        projForEye()
        drawWorld(theme)
        composite(theme)

        if (debuggable && time - lastDebugLog > 3f) {
            lastDebugLog = time
            logState(current)
        }

        val err = GLES20.glGetError()
        if (err != GLES20.GL_NO_ERROR) {
            lastGpuError = "glError 0x${Integer.toHexString(err)}"
        }
    }

    private fun handleInput(dt: Float) {
        for (action in input.drain()) {
            if (action == VRAction.RECENTER) {
                tracker.recenter()
                continue
            }
            // MENU is offered to the current screen first (the browser uses it to
            // open the keyboard); Home keeps the global stereo toggle.
            if (action == VRAction.MENU && screen?.onAction(action) != true) {
                prefs.stereo = !prefs.stereo
                targetsStereo = !targetsStereo // force reallocation
                ensureTargets()
                continue
            }
            if (action == VRAction.MENU) continue
            if (selectCooldown > 0f && (action == VRAction.SELECT)) continue
            val handled = screen?.onAction(action) ?: false
            if (!handled) {
                when (action) {
                    VRAction.BACK -> back()
                    VRAction.SELECT -> selectHovered()
                    else -> Unit
                }
            }
            selectCooldown = 0.12f
        }
    }

    private fun updateHover(current: Screen?, dt: Float) {
        if (current == null) return
        val hit = current.hitTest(origin, forwardVec)
        if (hit !== current.hovered) {
            current.hovered = hit
            dwell = 0f
        }
        if (!prefs.showReticle) dwell = 0f
        if (hit != null && prefs.dwellSeconds > 0f) {
            dwell += dt / prefs.dwellSeconds
            if (dwell >= 1f) {
                dwell = 0f
                selectCooldown = 0.35f
                hit.onSelect?.invoke()
                if (current.hovered === hit) current.hovered = null
            }
        }
        if (hit == null) dwell = 0f
    }

    private fun selectHovered() {
        val current = screen ?: return
        val hit = current.hovered ?: current.defaultTarget() ?: return
        hit.onSelect?.invoke()
        current.hovered = null
        dwell = 0f
    }

    private fun projForEye(): FloatArray {
        val aspect = eyeW.toFloat() / eyeH.toFloat()
        val halfFov = Math.toRadians(prefs.halfFovDegrees.toDouble()).toFloat()
        val fovY = 2f * atan(tan(halfFov.toDouble()).toFloat() / aspect)
        Mat4.perspective(fovY, aspect, 0.05f, 140f, proj)
        return proj
    }

    private fun drawReticle(theme: Theme, view: FloatArray) {
        if (!prefs.showReticle) return
        val progress = dwell.coerceIn(0f, 1f)
        dotPanel.alpha = 0.55f
        ringPanel.alpha = if (progress > 0.02f) 0.35f + 0.65f * progress else 0f
        val s = 0.8f + 0.9f * progress
        ringPanel.hoverScale = s
        ringPanel.tint[0] = theme.accent[0]
        ringPanel.tint[1] = theme.accent[1]
        ringPanel.tint[2] = theme.accent[2]
        ringPanel.tint[3] = 1f
        scene.drawPanel(dotPanel, view, proj)
        scene.drawPanel(ringPanel, view, proj)
    }

    private fun composite(theme: Theme) {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        val k1 = prefs.distortion
        val k2 = prefs.distortion * 1.6f
        if (prefs.stereo) {
            scene.composite(0, 0, eyeW, eyeH, colorTex[0], 0.5f, 0.5f, k1, k2, 0.006f, prefs.vignette)
            scene.composite(eyeW, 0, eyeW, eyeH, colorTex[1], 0.5f, 0.5f, k1, k2, 0.006f, prefs.vignette)
        } else {
            scene.composite(0, 0, surfaceW, surfaceH, colorTex[0], 0.5f, 0.5f, k1 * 0.5f, k2 * 0.5f, 0.004f, prefs.vignette * 0.6f)
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    /** Renders both eyes into their targets. Called from Screen.draw via renderer.drawWorld. */
    fun drawWorld(theme: Theme) {
        val count = if (targetsStereo) 2 else 1
        for (eye in 0 until count) {
            scene.eye = eye
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo[eye])
            GLES20.glViewport(0, 0, eyeW, eyeH)
            GLES20.glDepthMask(true)
            GLES20.glClearColor(theme.skyBottom[0], theme.skyBottom[1], theme.skyBottom[2], 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

            if (targetsStereo) {
                val offset = if (eye == 0) -prefs.ipd * 0.5f else prefs.ipd * 0.5f
                Mat4.translation(offset, 0f, 0f, eyeOffset)
                Mat4.multiply(eyeOffset, view, eyeView)
                drawScene(theme, eyeView)
            } else {
                drawScene(theme, view)
            }
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    private fun drawScene(theme: Theme, eyeViewMatrix: FloatArray) {
        val current = screen
        scene.drawEnvironment(theme, eyeViewMatrix, proj, time)
        current?.drawPanels(scene, eyeViewMatrix, proj)
        drawReticle(theme, eyeViewMatrix)
    }
}
