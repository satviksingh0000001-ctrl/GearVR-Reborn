package com.gearvrreborn.home.engine

import android.content.Context
import android.view.KeyEvent
import android.view.MotionEvent
import java.util.concurrent.ConcurrentLinkedQueue

/** Normalised VR actions, produced by any input source. */
enum class VRAction { SELECT, BACK, LEFT, RIGHT, UP, DOWN, LONG_PRESS, RECENTER, MENU }

/**
 * Turns raw touch and key events into VR actions.
 *
 * On a modern phone the Gear VR headset is not attached (Samsung dropped
 * support after the S10), so there is no hardware touchpad. The same action
 * set is produced by: the phone screen (tap / swipe), gaze dwell (handled by
 * the renderer), any Bluetooth remote or keyboard sending DPAD/ENTER, and a
 * gamepad's A/B buttons.
 */
class VRInput(context: Context) {

    private val queue = ConcurrentLinkedQueue<VRAction>()
    private val swipeThreshold = 70f * context.resources.displayMetrics.density
    private val longPressMs = 650L

    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private var longPressSent = false

    val simulated: Boolean = true

    fun post(action: VRAction) {
        queue.add(action)
    }

    fun drain(): List<VRAction> {
        if (queue.isEmpty()) return emptyList()
        val out = ArrayList<VRAction>(4)
        while (true) {
            val a = queue.poll() ?: break
            out.add(a)
        }
        return out
    }

    fun onTouch(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                downTime = System.currentTimeMillis()
                longPressSent = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!longPressSent && System.currentTimeMillis() - downTime > longPressMs) {
                    val dx = Math.abs(event.x - downX)
                    val dy = Math.abs(event.y - downY)
                    if (dx < swipeThreshold * 0.4f && dy < swipeThreshold * 0.4f) {
                        longPressSent = true
                        queue.add(VRAction.LONG_PRESS)
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                if (longPressSent) return
                val dx = event.x - downX
                val dy = event.y - downY
                val elapsed = System.currentTimeMillis() - downTime
                if (Math.abs(dx) < swipeThreshold && Math.abs(dy) < swipeThreshold) {
                    if (elapsed < 600) queue.add(VRAction.SELECT)
                } else if (Math.abs(dx) > Math.abs(dy)) {
                    queue.add(if (dx > 0) VRAction.RIGHT else VRAction.LEFT)
                } else {
                    queue.add(if (dy > 0) VRAction.DOWN else VRAction.UP)
                }
            }
            MotionEvent.ACTION_CANCEL -> longPressSent = true
        }
    }

    fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (event.repeatCount > 0) {
            return keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
                keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN
        }
        val action = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_SPACE,
            KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_BUTTON_X,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_HEADSETHOOK,
            KeyEvent.KEYCODE_NUMPAD_ENTER -> VRAction.SELECT

            KeyEvent.KEYCODE_BACK -> VRAction.BACK
            KeyEvent.KEYCODE_ESCAPE -> VRAction.BACK
            KeyEvent.KEYCODE_BUTTON_B -> VRAction.BACK

            KeyEvent.KEYCODE_DPAD_LEFT -> VRAction.LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> VRAction.RIGHT
            KeyEvent.KEYCODE_DPAD_UP -> VRAction.UP
            KeyEvent.KEYCODE_DPAD_DOWN -> VRAction.DOWN

            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_BUTTON_START -> VRAction.MENU
            KeyEvent.KEYCODE_R -> VRAction.RECENTER
            else -> null
        }
        return if (action != null) {
            queue.add(action)
            true
        } else {
            false
        }
    }
}
