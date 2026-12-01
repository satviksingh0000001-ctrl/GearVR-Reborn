package com.gearvrreborn.home.data

import android.content.Context

/** Persistent user settings, backed by SharedPreferences. */
class Prefs(context: Context) {

    private val sp = context.getSharedPreferences("gearvr_reborn", Context.MODE_PRIVATE)

    var themeId: String
        get() = sp.getString("theme", Themes.LODGE.id) ?: Themes.LODGE.id
        set(value) = sp.edit().putString("theme", value).apply()

    /** Stereo split view. Off gives a single full screen view for phone testing. */
    var stereo: Boolean
        get() = sp.getBoolean("stereo", true)
        set(value) = sp.edit().putBoolean("stereo", value).apply()

    /** Lens distortion strength (k1). 0 disables the warp. */
    var distortion: Float
        get() = sp.getFloat("distortion", 0.18f)
        set(value) = sp.edit().putFloat("distortion", value).apply()

    /** Interpupillary distance in metres. */
    var ipd: Float
        get() = sp.getFloat("ipd", 0.064f)
        set(value) = sp.edit().putFloat("ipd", value).apply()

    /** Half field of view in degrees (per eye, horizontal). */
    var halfFovDegrees: Float
        get() = sp.getFloat("half_fov", 48f)
        set(value) = sp.edit().putFloat("half_fov", value).apply()

    /**
     * Gaze dwell time in seconds; 0 disables dwell selection. Off by default so
     * the launcher cannot select a card by itself while the phone is being
     * slipped into a headset; tap/ENTER is the primary input.
     */
    var dwellSeconds: Float
        get() = sp.getFloat("dwell", 0f)
        set(value) = sp.edit().putFloat("dwell", value).apply()

    var vignette: Float
        get() = sp.getFloat("vignette", 0.18f)
        set(value) = sp.edit().putFloat("vignette", value).apply()

    /** Flips the tracking basis 180 degrees for viewers that hold the phone upside down. */
    var flipTracking: Boolean
        get() = sp.getBoolean("flip_tracking", false)
        set(value) = sp.edit().putBoolean("flip_tracking", value).apply()

    var showReticle: Boolean
        get() = sp.getBoolean("reticle", true)
        set(value) = sp.edit().putBoolean("reticle", value).apply()

    var firstRun: Boolean
        get() = sp.getBoolean("first_run", true)
        set(value) = sp.edit().putBoolean("first_run", value).apply()

    var galleryPage: Int
        get() = sp.getInt("gallery_page", 0)
        set(value) = sp.edit().putInt("gallery_page", value).apply()

    fun reset() {
        sp.edit().clear().apply()
    }
}
