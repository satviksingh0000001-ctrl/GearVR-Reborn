package com.gearvrreborn.home.render

import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES20
import com.gearvrreborn.home.data.Theme
import com.gearvrreborn.home.engine.GLUtil
import com.gearvrreborn.home.engine.Mat4
import com.gearvrreborn.home.engine.Mesh
import com.gearvrreborn.home.engine.MeshFactory
import com.gearvrreborn.home.engine.Panel
import com.gearvrreborn.home.engine.Shaders
import com.gearvrreborn.home.engine.TextureJanitor
import com.gearvrreborn.home.engine.UIPainter
import kotlin.math.cos
import kotlin.math.sin

/**
 * Owns every GL program and mesh, and knows how to draw the themed environment,
 * textured panels and the final lens-distortion composite.
 */
class SceneRenderer {

    private var progLit = 0
    private var progTex = 0
    private var progSky = 0
    private var progGrid = 0
    private var progPost = 0
    private var progVideo = 0
    private var progPano = 0
    private var progPanoOes = 0
    private var uPanoMVP = -1
    private var uPanoTex = -1
    private var uPanoOesMVP = -1
    private var uPanoOesTex = -1
    private var uPanoOesMatrix = -1

    private var cube: Mesh? = null
    private var sphere: Mesh? = null
    private var quad: Mesh? = null
    private var floorPlane: Mesh? = null

    // Lodge environment textures (generated once per GL context).
    private var woodTex = 0
    private var ceilTex = 0
    private var winTex = 0
    private val rot = FloatArray(16)
    private val scl = FloatArray(16)

    var drawCalls = 0
        private set

    private val mvp = FloatArray(16)
    private val model = FloatArray(16)
    private val tmp = FloatArray(16)
    private val identity = Mat4.newIdentity()

    // Lit program uniforms
    private var uLitMVP = -1
    private var uLitModel = -1
    private var uLitColor = -1
    private var uLitLight = -1
    private var uLitAmbient = -1
    private var uLitFogColor = -1
    private var uLitFogDensity = -1
    private var uLitCamPos = -1
    private var uLitEmissive = -1

    // Textured program uniforms
    private var uTexMVP = -1
    private var uTexModel = -1
    private var uTexTex = -1
    private var uTexTint = -1
    private var uTexFade = -1
    private var uTexUvScale = -1
    private var uTexUvOffset = -1

    // External video (MediaPlayer -> SurfaceTexture)
    private var uVidMVP = -1
    private var uVidModel = -1
    private var uVidTex = -1
    private var uVidMatrix = -1
    private var uVidScale = -1
    private var uVidOffset = -1
    private var videoTex = 0
    private var videoSt: SurfaceTexture? = null
    private val videoMatrix = FloatArray(16).also { android.opengl.Matrix.setIdentityM(it, 0) }
    @Volatile private var videoFrameReady = false

    /** 0 = left eye (or mono), 1 = right eye. Set by the renderer per eye. */
    var eye: Int = 0

    // Sky
    private var uSkyMVP = -1
    private var uSkyTop = -1
    private var uSkyHorizon = -1
    private var uSkyBottom = -1
    private var uSkyStars = -1
    private var uSkyTime = -1

    // Grid
    private var uGridMVP = -1
    private var uGridFloor = -1
    private var uGridLine = -1
    private var uGridStrength = -1
    private var uGridFade = -1
    private var uGridOffset = -1

    // Post
    private var uPostTex = -1
    private var uPostCenter = -1
    private var uPostK1 = -1
    private var uPostK2 = -1
    private var uPostAberration = -1
    private var uPostVignette = -1

    val isReady: Boolean get() = progLit != 0 && cube != null

    fun init() {
        progLit = GLUtil.program(Shaders.LIT_VS, Shaders.LIT_FS)
        progTex = GLUtil.program(Shaders.TEX_VS, Shaders.TEX_FS)
        progSky = GLUtil.program(Shaders.SKY_VS, Shaders.SKY_FS)
        progGrid = GLUtil.program(Shaders.GRID_VS, Shaders.GRID_FS)
        progPost = GLUtil.program(Shaders.POST_VS, Shaders.POST_FS)
        progVideo = GLUtil.program(Shaders.TEX_VS, Shaders.OES_FS)
        progPano = GLUtil.program(Shaders.SKY_VS, Shaders.PANO_FS)
        progPanoOes = GLUtil.program(Shaders.SKY_VS, Shaders.PANO_OES_FS)

        uLitMVP = GLES20.glGetUniformLocation(progLit, "uMVP")
        uLitModel = GLES20.glGetUniformLocation(progLit, "uModel")
        uLitColor = GLES20.glGetUniformLocation(progLit, "uColor")
        uLitLight = GLES20.glGetUniformLocation(progLit, "uLightDir")
        uLitAmbient = GLES20.glGetUniformLocation(progLit, "uAmbient")
        uLitFogColor = GLES20.glGetUniformLocation(progLit, "uFogColor")
        uLitFogDensity = GLES20.glGetUniformLocation(progLit, "uFogDensity")
        uLitCamPos = GLES20.glGetUniformLocation(progLit, "uCamPos")
        uLitEmissive = GLES20.glGetUniformLocation(progLit, "uEmissive")

        uTexMVP = GLES20.glGetUniformLocation(progTex, "uMVP")
        uTexModel = GLES20.glGetUniformLocation(progTex, "uModel")
        uTexTex = GLES20.glGetUniformLocation(progTex, "uTex")
        uTexTint = GLES20.glGetUniformLocation(progTex, "uTint")
        uTexFade = GLES20.glGetUniformLocation(progTex, "uFade")
        uTexUvScale = GLES20.glGetUniformLocation(progTex, "uUvScale")
        uTexUvOffset = GLES20.glGetUniformLocation(progTex, "uUvOffset")

        uVidMVP = GLES20.glGetUniformLocation(progVideo, "uMVP")
        uVidModel = GLES20.glGetUniformLocation(progVideo, "uModel")
        uVidTex = GLES20.glGetUniformLocation(progVideo, "uTex")
        uVidMatrix = GLES20.glGetUniformLocation(progVideo, "uTexMatrix")
        uVidScale = GLES20.glGetUniformLocation(progVideo, "uUvScale")
        uVidOffset = GLES20.glGetUniformLocation(progVideo, "uUvOffset")

        uPanoMVP = GLES20.glGetUniformLocation(progPano, "uMVP")
        uPanoTex = GLES20.glGetUniformLocation(progPano, "uTex")
        uPanoOesMVP = GLES20.glGetUniformLocation(progPanoOes, "uMVP")
        uPanoOesTex = GLES20.glGetUniformLocation(progPanoOes, "uTex")
        uPanoOesMatrix = GLES20.glGetUniformLocation(progPanoOes, "uTexMatrix")

        uSkyMVP = GLES20.glGetUniformLocation(progSky, "uMVP")
        uSkyTop = GLES20.glGetUniformLocation(progSky, "uTop")
        uSkyHorizon = GLES20.glGetUniformLocation(progSky, "uHorizon")
        uSkyBottom = GLES20.glGetUniformLocation(progSky, "uBottom")
        uSkyStars = GLES20.glGetUniformLocation(progSky, "uStars")
        uSkyTime = GLES20.glGetUniformLocation(progSky, "uTime")

        uGridMVP = GLES20.glGetUniformLocation(progGrid, "uMVP")
        uGridFloor = GLES20.glGetUniformLocation(progGrid, "uFloor")
        uGridLine = GLES20.glGetUniformLocation(progGrid, "uLine")
        uGridStrength = GLES20.glGetUniformLocation(progGrid, "uGridStrength")
        uGridFade = GLES20.glGetUniformLocation(progGrid, "uFadeRadius")
        uGridOffset = GLES20.glGetUniformLocation(progGrid, "uOffset")

        uPostTex = GLES20.glGetUniformLocation(progPost, "uTex")
        uPostCenter = GLES20.glGetUniformLocation(progPost, "uCenter")
        uPostK1 = GLES20.glGetUniformLocation(progPost, "uK1")
        uPostK2 = GLES20.glGetUniformLocation(progPost, "uK2")
        uPostAberration = GLES20.glGetUniformLocation(progPost, "uAberration")
        uPostVignette = GLES20.glGetUniformLocation(progPost, "uVignette")

        cube = MeshFactory.cube()
        sphere = MeshFactory.sphere(20, 40)
        quad = MeshFactory.quad()
        floorPlane = MeshFactory.plane(160f)

        woodTex = GLUtil.textureFromBitmap(UIPainter.woodFloor(512, 512))
        ceilTex = GLUtil.textureFromBitmap(UIPainter.woodCeiling(256, 256))
        winTex = GLUtil.textureFromBitmap(UIPainter.windowView(512, 384))
        GLUtil.checkError("SceneRenderer.init")
    }

    fun deletePendingTextures() {
        // Textures retired by screens must be deleted on the GL thread.
        val pending = com.gearvrreborn.home.engine.TextureJanitor.drain()
        for (id in pending) GLUtil.deleteTexture(id)
    }

    // ------------------------------------------------------------------ environment

    fun drawEnvironment(theme: Theme, view: FloatArray, proj: FloatArray, time: Float) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glDisable(GLES20.GL_BLEND)

        // Sky dome first, without depth so it always sits behind everything.
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(false)
        GLES20.glUseProgram(progSky)
        Mat4.scaling(60f, 60f, 60f, model)
        Mat4.multiply(view, model, tmp)
        Mat4.multiply(proj, tmp, mvp)
        GLES20.glUniformMatrix4fv(uSkyMVP, 1, false, mvp, 0)
        GLES20.glUniform3fv(uSkyTop, 1, theme.skyTop, 0)
        GLES20.glUniform3fv(uSkyHorizon, 1, theme.skyHorizon, 0)
        GLES20.glUniform3fv(uSkyBottom, 1, theme.skyBottom, 0)
        GLES20.glUniform1f(uSkyStars, theme.stars)
        GLES20.glUniform1f(uSkyTime, time)
        sphere?.draw()
        drawCalls++

        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(true)

        if (theme.lodge) {
            drawLodge(theme, view, proj)
            return
        }

        // Floor
        GLES20.glUseProgram(progGrid)
        Mat4.translation(0f, -1.65f, 0f, model)
        Mat4.multiply(view, model, tmp)
        Mat4.multiply(proj, tmp, mvp)
        GLES20.glUniformMatrix4fv(uGridMVP, 1, false, mvp, 0)
        GLES20.glUniform3fv(uGridFloor, 1, theme.floor, 0)
        GLES20.glUniform3fv(uGridLine, 1, theme.grid, 0)
        GLES20.glUniform1f(uGridStrength, if (theme.id == "living") 0.25f else 0.85f)
        GLES20.glUniform1f(uGridFade, 46f)
        GLES20.glUniform2f(uGridOffset, 0f, 0f)
        floorPlane?.draw()
        drawCalls++

        // Theme objects
        GLES20.glUseProgram(progLit)
        GLES20.glUniformMatrix4fv(uLitMVP, 1, false, mvp, 0)
        GLES20.glUniform3fv(uLitLight, 1, theme.lightDir, 0)
        GLES20.glUniform3fv(uLitAmbient, 1, theme.ambient, 0)
        GLES20.glUniform3fv(uLitFogColor, 1, theme.fog, 0)
        GLES20.glUniform1f(uLitFogDensity, theme.fogDensity)
        GLES20.glUniform3f(uLitCamPos, 0f, 0f, 0f)

        if (theme.pillars > 0) {
            for (i in 0 until theme.pillars) {
                val angle = (i.toFloat() / theme.pillars) * Math.PI.toFloat() * 2f
                val radius = 11f
                val px = cos(angle) * radius
                val pz = sin(angle) * radius
                val heightScale = 3.0f + (i % 3) * 1.6f
                Mat4.translation(px, -1.65f + heightScale, pz, model)
                Mat4.scaling(0.45f, heightScale, 0.45f, tmp)
                Mat4.multiply(model, tmp, model)
                Mat4.multiply(view, model, tmp)
                Mat4.multiply(proj, tmp, mvp)
                GLES20.glUniformMatrix4fv(uLitMVP, 1, false, mvp, 0)
                GLES20.glUniformMatrix4fv(uLitModel, 1, false, model, 0)
                GLES20.glUniform3f(uLitColor, theme.accent[0] * 0.22f, theme.accent[1] * 0.22f, theme.accent[2] * 0.22f)
                GLES20.glUniform1f(uLitEmissive, 0.10f)
                cube?.draw()
                drawCalls++
            }
        }

        if (theme.planet) {
            Mat4.translation(-9f, 4.5f, -20f, model)
            Mat4.scaling(4.2f, 4.2f, 4.2f, tmp)
            Mat4.multiply(model, tmp, model)
            Mat4.multiply(view, model, tmp)
            Mat4.multiply(proj, tmp, mvp)
            GLES20.glUniformMatrix4fv(uLitMVP, 1, false, mvp, 0)
            GLES20.glUniformMatrix4fv(uLitModel, 1, false, model, 0)
            GLES20.glUniform3f(uLitColor, 0.18f, 0.24f, 0.38f)
            GLES20.glUniform1f(uLitEmissive, 0.02f)
            sphere?.draw()
            drawCalls++

            // A soft accent ring behind the planet suggests an orbit.
            Mat4.translation(-9f, 4.5f, -20.5f, model)
            Mat4.scaling(7.2f, 0.06f, 7.2f, tmp)
            Mat4.multiply(model, tmp, model)
            Mat4.multiply(view, model, tmp)
            Mat4.multiply(proj, tmp, mvp)
            GLES20.glUniformMatrix4fv(uLitMVP, 1, false, mvp, 0)
            GLES20.glUniformMatrix4fv(uLitModel, 1, false, model, 0)
            GLES20.glUniform3fv(uLitColor, 1, theme.accent, 0)
            GLES20.glUniform1f(uLitEmissive, 0.45f)
            cube?.draw()
            drawCalls++
        }
    }

    /** Wooden lodge: plank floor, dark ceiling with beams, curved daylight window band. */
    private fun drawLodge(theme: Theme, view: FloatArray, proj: FloatArray) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDisable(GLES20.GL_CULL_FACE)

        // Floor (a large textured plane, seen from above)
        Mat4.translation(0f, -1.65f, 0f, model)
        Mat4.rotationX(-Math.PI.toFloat() / 2f, rot)
        Mat4.multiply(model, rot, tmp)
        Mat4.scaling(46f, 46f, 1f, scl)
        Mat4.multiply(tmp, scl, model)
        drawTexturedQuad(woodTex, model, view, proj, 1f, 0.96f, 0.92f, 1f)

        // Ceiling
        Mat4.translation(0f, 3.5f, 0f, model)
        Mat4.rotationX(Math.PI.toFloat() / 2f, rot)
        Mat4.multiply(model, rot, tmp)
        Mat4.scaling(46f, 46f, 1f, scl)
        Mat4.multiply(tmp, scl, model)
        drawTexturedQuad(ceilTex, model, view, proj, 1f, 1f, 1f, 1f)

        // Curved band of windows around the viewer (a full ring, so turning around
        // still shows daylight rather than an empty void).
        val radius = 8.6f
        val stepDeg = 20f
        val windowHalfW = 1.45f
        for (i in -8..8) {
            val angle = Math.toRadians((i * stepDeg).toDouble()).toFloat()
            Mat4.translation(sin(angle) * radius, 1.20f, -cos(angle) * radius, model)
            Mat4.rotationY(-angle, rot)
            Mat4.multiply(model, rot, tmp)
            Mat4.scaling(2.9f, 2.55f, 1f, scl)
            Mat4.multiply(tmp, scl, model)
            drawTexturedQuad(winTex, model, view, proj, 1.05f, 1.05f, 1.05f, 1f)
        }

        // Parapet below the glass, rail above it, both following the curve.
        for (i in -8..8) {
            val angle = Math.toRadians((i * stepDeg).toDouble()).toFloat()
            Mat4.translation(sin(angle) * radius, -0.93f, -cos(angle) * radius, model)
            Mat4.rotationY(-angle, rot)
            Mat4.multiply(model, rot, tmp)
            Mat4.scaling(windowHalfW * 2f + 0.1f, 1.45f, 1f, scl)
            Mat4.multiply(tmp, scl, model)
            drawTexturedQuad(woodTex, model, view, proj, 0.62f, 0.55f, 0.48f, 1f)

            Mat4.translation(sin(angle) * radius, 2.53f, -cos(angle) * radius, model)
            Mat4.rotationY(-angle, rot)
            Mat4.multiply(model, rot, tmp)
            Mat4.scaling(windowHalfW * 2f + 0.1f, 0.20f, 1f, scl)
            Mat4.multiply(tmp, scl, model)
            drawTexturedQuad(ceilTex, model, view, proj, 0.65f, 0.58f, 0.50f, 1f)
        }

        val frame = floatArrayOf(0.20f, 0.13f, 0.08f)
        // Thin mullions between the panes.
        for (i in -9..8) {
            val angle = Math.toRadians((i * stepDeg + stepDeg / 2f).toDouble()).toFloat()
            drawBox(
                sin(angle) * radius, 1.20f, -cos(angle) * radius,
                0.055f, 1.30f, 0.09f, frame, 0.03f, view, proj, theme
            )
        }

        // Ceiling beams
        for (i in 0 until 5) {
            drawBox(0f, 3.36f, -1.2f - i * 1.9f, 8.4f, 0.12f, 0.15f, frame, 0.03f, view, proj, theme)
        }

        // Warm floor lamp glow to anchor the room
        drawSphere(-5.2f, 0.55f, -4.2f, 0.22f, floatArrayOf(1.0f, 0.78f, 0.45f), 0.8f, view, proj, theme)
        drawBox(-5.2f, -0.85f, -4.2f, 0.22f, 0.80f, 0.22f, floatArrayOf(0.30f, 0.20f, 0.12f), 0.02f, view, proj, theme)
    }

    /** Draws the shared quad mesh with a texture and a tint. */
    private fun drawTexturedQuad(
        tex: Int,
        model: FloatArray,
        view: FloatArray,
        proj: FloatArray,
        r: Float,
        g: Float,
        b: Float,
        a: Float
    ) {
        if (tex == 0) return
        GLES20.glUseProgram(progTex)
        Mat4.multiply(view, model, tmp)
        Mat4.multiply(proj, tmp, mvp)
        GLES20.glUniformMatrix4fv(uTexMVP, 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(uTexModel, 1, false, model, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        GLES20.glUniform1i(uTexTex, 0)
        GLES20.glUniform4f(uTexTint, r, g, b, a)
        GLES20.glUniform1f(uTexFade, 1f)
        GLES20.glUniform2f(uTexUvScale, 1f, 1f)
        GLES20.glUniform2f(uTexUvOffset, 0f, 0f)
        quad?.draw()
        drawCalls++
    }

    // ------------------------------------------------------------------ panels

    fun drawPanel(panel: Panel, view: FloatArray, proj: FloatArray, split: Int = 0) {
        if (!panel.visible || panel.alpha <= 0.01f) return

        if (panel.dirty) {
            if (panel.tex != 0) {
                TextureJanitor.schedule(panel.tex)
                panel.tex = 0
            }
            panel.bitmap?.let { bmp ->
                if (!bmp.isRecycled) {
                    panel.tex = GLUtil.textureFromBitmap(bmp)
                    panel.texW = bmp.width
                    panel.texH = bmp.height
                    if (panel.tex == 0) {
                        android.util.Log.w("GVR", "texture upload failed for ${panel.tag}")
                    }
                }
            }
            panel.dirty = false
        }

        // Live frames (VR browser) are uploaded in place and never reallocated
        // unless their size changes.
        panel.frameBuffer?.let { buf ->
            val w = panel.frameW
            val h = panel.frameH
            if (w > 0 && h > 0) {
                if (panel.tex == 0 || panel.texW != w || panel.texH != h) {
                    if (panel.tex != 0) TextureJanitor.schedule(panel.tex)
                    panel.tex = GLUtil.textureFromPixels(buf, w, h)
                    panel.texW = w
                    panel.texH = h
                } else {
                    GLUtil.updateTexture(panel.tex, buf, w, h)
                }
            }
            panel.frameBuffer = null
            panel.onFrameConsumed?.invoke()
        }

        if (panel.tex == 0) return

        GLES20.glUseProgram(progTex)
        panel.modelMatrix(model)
        Mat4.multiply(view, model, tmp)
        Mat4.multiply(proj, tmp, mvp)
        GLES20.glUniformMatrix4fv(uTexMVP, 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(uTexModel, 1, false, model, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, panel.tex)
        GLES20.glUniform1i(uTexTex, 0)
        GLES20.glUniform4fv(uTexTint, 1, panel.tint, 0)
        GLES20.glUniform1f(uTexFade, panel.alpha)
        applyUvSplit(split, uTexUvScale, uTexUvOffset)

        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)
        quad?.draw()
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
        drawCalls++
    }

    /** Draws a solid emissive box, used by the games screen. */
    fun drawBox(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        color: FloatArray,
        emissive: Float,
        view: FloatArray,
        proj: FloatArray,
        theme: Theme
    ) {
        GLES20.glUseProgram(progLit)
        Mat4.translation(x, y, z, model)
        Mat4.scaling(sx, sy, sz, tmp)
        Mat4.multiply(model, tmp, model)
        Mat4.multiply(view, model, tmp)
        Mat4.multiply(proj, tmp, mvp)
        GLES20.glUniformMatrix4fv(uLitMVP, 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(uLitModel, 1, false, model, 0)
        GLES20.glUniform3fv(uLitLight, 1, theme.lightDir, 0)
        GLES20.glUniform3fv(uLitAmbient, 1, theme.ambient, 0)
        GLES20.glUniform3fv(uLitFogColor, 1, theme.fog, 0)
        GLES20.glUniform1f(uLitFogDensity, theme.fogDensity)
        GLES20.glUniform3f(uLitCamPos, 0f, 0f, 0f)
        GLES20.glUniform3fv(uLitColor, 1, color, 0)
        GLES20.glUniform1f(uLitEmissive, emissive)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        cube?.draw()
        drawCalls++
    }

    fun drawSphere(
        x: Float, y: Float, z: Float,
        radius: Float,
        color: FloatArray,
        emissive: Float,
        view: FloatArray,
        proj: FloatArray,
        theme: Theme
    ) {
        GLES20.glUseProgram(progLit)
        Mat4.translation(x, y, z, model)
        Mat4.scaling(radius, radius, radius, tmp)
        Mat4.multiply(model, tmp, model)
        Mat4.multiply(view, model, tmp)
        Mat4.multiply(proj, tmp, mvp)
        GLES20.glUniformMatrix4fv(uLitMVP, 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(uLitModel, 1, false, model, 0)
        GLES20.glUniform3fv(uLitColor, 1, color, 0)
        GLES20.glUniform1f(uLitEmissive, emissive)
        sphere?.draw()
        drawCalls++
    }

    /** Textured sphere for 360 photos (viewed from the inside). */
    fun drawPanorama(panel: Panel, view: FloatArray, proj: FloatArray, split: Int = 0) {
        if (panel.dirty) {
            if (panel.tex != 0) {
                TextureJanitor.schedule(panel.tex)
                panel.tex = 0
            }
            panel.bitmap?.let { if (!it.isRecycled) panel.tex = GLUtil.textureFromBitmap(it) }
            panel.dirty = false
        }
        if (panel.tex == 0) return
        // Exact equirectangular sampling straight from the view direction.
        GLES20.glUseProgram(progPano)
        Mat4.scaling(30f, 30f, 30f, model)
        Mat4.multiply(view, model, tmp)
        Mat4.multiply(proj, tmp, mvp)
        GLES20.glUniformMatrix4fv(uPanoMVP, 1, false, mvp, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, panel.tex)
        GLES20.glUniform1i(uPanoTex, 0)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        // The panorama surrounds the room, so it must not be depth-tested against
        // the environment geometry drawn before it.
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(false)
        sphere?.draw()
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        drawCalls++
    }

    // ------------------------------------------------------------------ video

    /**
     * Creates (once) the external texture + SurfaceTexture that MediaPlayer
     * renders into. Must be called on the GL thread.
     */
    fun ensureVideoTarget(): SurfaceTexture? {
        videoSt?.let { return it }
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        videoTex = ids[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, videoTex)
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE
        )
        val st = SurfaceTexture(videoTex)
        st.setOnFrameAvailableListener { videoFrameReady = true }
        videoSt = st
        return st
    }

    /** Pulls the newest decoded frame into the texture. GL thread only. */
    fun updateVideoFrame() {
        val st = videoSt ?: return
        if (!videoFrameReady) return
        videoFrameReady = false
        runCatching {
            st.updateTexImage()
            st.getTransformMatrix(videoMatrix)
        }
    }

    fun releaseVideoTarget() {
        runCatching { videoSt?.release() }
        videoSt = null
        if (videoTex != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(videoTex), 0)
            videoTex = 0
        }
    }

    /** Video on a flat screen in front of the viewer. */
    fun drawVideoFlat(aspect: Float, split: Int, view: FloatArray, proj: FloatArray) {
        if (videoTex == 0) return
        var w = 1.9f
        var h = w / aspect.coerceAtLeast(0.1f)
        if (h > 1.55f) {
            h = 1.55f
            w = h * aspect
        }
        Mat4.translation(0f, 0f, -2.5f, model)
        Mat4.scaling(w, h, 1f, scl)
        Mat4.multiply(model, scl, model)
        drawVideoQuad(split, view, proj, false)
    }

    /** Video wrapped around the viewer as a 360 sphere. */
    fun drawVideoSphere(view: FloatArray, proj: FloatArray) {
        if (videoTex == 0) return
        GLES20.glUseProgram(progPanoOes)
        Mat4.scaling(30f, 30f, 30f, model)
        Mat4.multiply(view, model, tmp)
        Mat4.multiply(proj, tmp, mvp)
        GLES20.glUniformMatrix4fv(uPanoOesMVP, 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(uPanoOesMatrix, 1, false, videoMatrix, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, videoTex)
        GLES20.glUniform1i(uPanoOesTex, 0)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(false)
        sphere?.draw()
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        drawCalls++
    }

    private fun drawVideoQuad(
        split: Int,
        view: FloatArray,
        proj: FloatArray,
        asSphere: Boolean
    ) {
        GLES20.glUseProgram(progVideo)
        Mat4.multiply(view, model, tmp)
        Mat4.multiply(proj, tmp, mvp)
        GLES20.glUniformMatrix4fv(uVidMVP, 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(uVidModel, 1, false, model, 0)
        GLES20.glUniformMatrix4fv(uVidMatrix, 1, false, videoMatrix, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, videoTex)
        GLES20.glUniform1i(uVidTex, 0)
        applyUvSplit(split, uVidScale, uVidOffset)

        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        if (asSphere) {
            GLES20.glDisable(GLES20.GL_DEPTH_TEST)
            GLES20.glDepthMask(false)
        }
        (if (asSphere) sphere else quad)?.draw()
        if (asSphere) {
            GLES20.glDepthMask(true)
            GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        }
        drawCalls++
    }

    /** Crops the sampled rectangle to one eye for side-by-side / over-under media. */
    private fun applyUvSplit(split: Int, scaleLoc: Int, offsetLoc: Int) {
        var sx = 1f
        var sy = 1f
        var ox = 0f
        var oy = 0f
        when (split) {
            1 -> {
                sx = 0.5f
                ox = if (eye == 0) 0f else 0.5f
            }
            2 -> {
                sy = 0.5f
                oy = if (eye == 0) 0f else 0.5f
            }
        }
        GLES20.glUniform2f(scaleLoc, sx, sy)
        GLES20.glUniform2f(offsetLoc, ox, oy)
    }

    fun composite(
        viewportX: Int,
        viewportY: Int,
        viewportW: Int,
        viewportH: Int,
        texture: Int,
        centerX: Float,
        centerY: Float,
        k1: Float,
        k2: Float,
        aberration: Float,
        vignette: Float
    ) {
        GLES20.glViewport(viewportX, viewportY, viewportW, viewportH)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(false)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glUseProgram(progPost)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
        GLES20.glUniform1i(uPostTex, 0)
        GLES20.glUniform2f(uPostCenter, centerX, centerY)
        GLES20.glUniform1f(uPostK1, k1)
        GLES20.glUniform1f(uPostK2, k2)
        GLES20.glUniform1f(uPostAberration, aberration)
        GLES20.glUniform1f(uPostVignette, vignette)
        quad?.draw()
        drawCalls++
        // glClear honours the depth write mask, so leaving it disabled here would
        // stop the next frame from clearing depth and hide the whole environment.
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    fun beginFrame() {
        drawCalls = 0
        GLES20.glViewport(0, 0, 1, 1) // overwritten by the caller
        GLES20.glDepthMask(true)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
    }
}
