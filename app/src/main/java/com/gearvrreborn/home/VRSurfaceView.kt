package com.gearvrreborn.home

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.KeyEvent
import android.view.MotionEvent
import com.gearvrreborn.home.engine.VRInput
import com.gearvrreborn.home.render.VRRenderer

/** GL surface that forwards touch and key input into [VRInput]. */
class VRSurfaceView(
    context: Context,
    renderer: VRRenderer,
    private val input: VRInput
) : GLSurfaceView(context) {

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 0, 16, 0)
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
        isFocusable = true
        isFocusableInTouchMode = true
        requestFocus()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        input.onTouch(event)
        return true
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (input.onKeyDown(keyCode, event)) return true
        return super.onKeyDown(keyCode, event)
    }
}
