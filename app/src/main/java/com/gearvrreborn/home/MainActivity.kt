package com.gearvrreborn.home

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.Surface
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import com.gearvrreborn.home.data.DeviceCompat
import com.gearvrreborn.home.data.Prefs
import com.gearvrreborn.home.engine.HeadTracker
import com.gearvrreborn.home.engine.VRInput
import com.gearvrreborn.home.render.VRRenderer

class MainActivity : Activity() {

    lateinit var prefs: Prefs
    lateinit var compat: DeviceCompat
    lateinit var tracker: HeadTracker
    lateinit var input: VRInput
    lateinit var renderer: VRRenderer
    lateinit var surface: VRSurfaceView

    /** Bumped whenever a media permission request completes, so screens can react. */
    @Volatile
    var permissionVersion: Int = 0
        private set

    @Volatile
    var mediaPermissionGranted: Boolean = false
        private set

    private var pendingPermissionCallback: (() -> Unit)? = null

    /** Offscreen text field used to raise the system keyboard for VR typing. */
    private var textField: EditText? = null
    private var textWatcher: TextWatcher? = null

    /** Pending system file-picker result for the gallery importer. */
    private var pickCallback: ((List<Uri>) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_FULLSCREEN,
            WindowManager.LayoutParams.FLAG_FULLSCREEN
        )

        prefs = Prefs(this)
        compat = DeviceCompat(this)
        compat.readDisplay(this)
        tracker = HeadTracker(this)
        if (intent?.getBooleanExtra(EXTRA_NO_TRACKING, false) == true) {
            tracker.ignoreSensors = true
        }
        input = VRInput(this)
        renderer = VRRenderer(this, prefs, tracker, compat, input)
        surface = VRSurfaceView(this, renderer, input)
        setContentView(surface)
        mediaPermissionGranted = hasMediaPermission()
        hideSystemBars()

        // Debug hook: open the VR browser on a specific page, which makes
        // automated tests of page and video playback deterministic.
        intent?.getStringExtra(EXTRA_OPEN_URL)?.let { url ->
            if (url.isNotBlank()) {
                renderer.push(
                    com.gearvrreborn.home.ui.BrowserScreen(this, renderer, url)
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        surface.onResume()
        tracker.start()
        hideSystemBars()
    }

    override fun onPause() {
        hideTextInput()
        tracker.stop()
        surface.onPause()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.let {
                it.hide(android.view.WindowInsets.Type.systemBars())
                it.systemBarsBehavior =
                    android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
        }
    }

    // ------------------------------------------------------------ media import

    /** Opens the system document picker so the user can bring in photos/videos. */
    fun pickMedia(video: Boolean, onPicked: (List<Uri>) -> Unit) {
        pickCallback = onPicked
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = if (video) "video/*" else "image/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        runCatching { startActivityForResult(intent, REQUEST_PICK) }
            .onFailure {
                pickCallback = null
                onPicked(emptyList())
            }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_PICK) return
        val callback = pickCallback ?: return
        pickCallback = null
        val uris = ArrayList<Uri>()
        if (resultCode == RESULT_OK && data != null) {
            val clip = data.clipData
            if (clip != null) {
                for (i in 0 until clip.itemCount) clip.getItemAt(i)?.uri?.let { uris.add(it) }
            }
            if (uris.isEmpty()) data.data?.let { uris.add(it) }
        }
        callback(uris)
    }

    // ------------------------------------------------------------ text input

    private fun ensureTextField(): EditText {
        textField?.let { return it }
        val et = EditText(this)
        et.isSingleLine = true
        et.alpha = 0.02f
        et.setTextColor(Color.TRANSPARENT)
        et.setBackgroundColor(Color.TRANSPARENT)
        et.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        et.imeOptions = EditorInfo.IME_ACTION_GO
        et.isFocusableInTouchMode = true
        (findViewById<ViewGroup>(android.R.id.content)).addView(
            et, FrameLayout.LayoutParams(2, 2, Gravity.TOP or Gravity.START)
        )
        textField = et
        return et
    }

    /** Opens the system keyboard; every keystroke is forwarded to [onChange]. */
    fun showTextInput(initial: String, onChange: (String) -> Unit, onSubmit: (String) -> Unit) {
        onUi {
            val et = ensureTextField()
            textWatcher?.let { et.removeTextChangedListener(it) }
            et.setText(initial)
            // Select everything so the first keystroke replaces the old URL.
            et.setSelection(0, et.text.length)
            val watcher = object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) { onChange(s?.toString() ?: "") }
            }
            textWatcher = watcher
            et.addTextChangedListener(watcher)
            et.setOnEditorActionListener { view, actionId, event ->
                val enter = event != null && event.keyCode == KeyEvent.KEYCODE_ENTER &&
                    event.action == KeyEvent.ACTION_DOWN
                if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE || enter) {
                    onSubmit(view.text.toString())
                    hideTextInput()
                    true
                } else {
                    false
                }
            }
            et.requestFocus()
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(et, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    fun hideTextInput() {
        onUi {
            val et = textField ?: return@onUi
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(et.windowToken, 0)
            et.clearFocus()
            et.setOnEditorActionListener(null)
            surface.requestFocus()
        }
    }

    /** Runs [block] on the UI thread; screens live on the GL thread. */
    fun onUi(block: () -> Unit) {
        if (Thread.currentThread() === mainLooper.thread) block() else runOnUiThread(block)
    }

    fun currentDisplayRotation(): Int {
        return if (Build.VERSION.SDK_INT >= 30) {
            display?.rotation ?: Surface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.rotation
        }
    }

    // ------------------------------------------------------------ permissions

    private fun mediaPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= 33) {
        arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun hasMediaPermission(): Boolean {
        val perms = mediaPermissions()
        return perms.any { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    }

    fun requestMediaPermission(onDone: (() -> Unit)? = null) {
        val missing = mediaPermissions().filter {
            checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            mediaPermissionGranted = true
            permissionVersion++
            onDone?.invoke()
            return
        }
        pendingPermissionCallback = onDone
        requestPermissions(missing.toTypedArray(), REQUEST_MEDIA)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_MEDIA) {
            mediaPermissionGranted = grantResults.any { it == PackageManager.PERMISSION_GRANTED }
            permissionVersion++
            pendingPermissionCallback?.invoke()
            pendingPermissionCallback = null
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event != null && input.onKeyDown(keyCode, event)) return true
        return super.onKeyDown(keyCode, event)
    }

    companion object {
        private const val REQUEST_MEDIA = 4711
        private const val REQUEST_PICK = 4712
        const val VERSION_NAME = "1.0-phase1"

        /** adb shell am start -n com.gearvrreborn.home/.MainActivity --ez no_tracking true */
        const val EXTRA_NO_TRACKING = "no_tracking"

        /** adb shell am start -n com.gearvrreborn.home/.MainActivity --es open_url https://… */
        const val EXTRA_OPEN_URL = "open_url"
    }
}
