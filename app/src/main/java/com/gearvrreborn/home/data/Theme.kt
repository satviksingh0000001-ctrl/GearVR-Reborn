package com.gearvrreborn.home.data

/** Colour palette and atmosphere for one home environment. */
class Theme(
    val id: String,
    val name: String,
    val subtitle: String,
    val skyTop: FloatArray,
    val skyHorizon: FloatArray,
    val skyBottom: FloatArray,
    val floor: FloatArray,
    val grid: FloatArray,
    val accent: FloatArray,
    val ambient: FloatArray,
    val lightDir: FloatArray,
    val fog: FloatArray,
    val fogDensity: Float,
    val stars: Float,
    val pillars: Int,
    val planet: Boolean,
    /** True for the daylight lodge: wood floor/ceiling and a curved window band. */
    val lodge: Boolean = false
)

object Themes {

    /** Daylight wooden lodge with a curved window band — the default home. */
    val LODGE: Theme = Theme(
        id = "lodge",
        name = "Lodge",
        subtitle = "Daylight cabin: wood floor, window band, floating panels",
        skyTop = floatArrayOf(0.22f, 0.47f, 0.80f),
        skyHorizon = floatArrayOf(0.62f, 0.78f, 0.94f),
        skyBottom = floatArrayOf(0.14f, 0.18f, 0.22f),
        floor = floatArrayOf(0.30f, 0.20f, 0.13f),
        grid = floatArrayOf(0.30f, 0.20f, 0.13f),
        accent = floatArrayOf(1.00f, 0.72f, 0.40f),
        ambient = floatArrayOf(0.72f, 0.68f, 0.62f),
        lightDir = floatArrayOf(0.25f, 1.0f, 0.45f),
        fog = floatArrayOf(0.30f, 0.26f, 0.22f),
        fogDensity = 0.012f,
        stars = 0.0f,
        pillars = 0,
        planet = false,
        lodge = true
    )

    val OCULUS: Theme = Theme(
        id = "home",
        name = "Classic Home",
        subtitle = "Deep blue dome, soft rim light, floating carousel",
        skyTop = floatArrayOf(0.015f, 0.017f, 0.035f),
        skyHorizon = floatArrayOf(0.075f, 0.085f, 0.16f),
        skyBottom = floatArrayOf(0.010f, 0.010f, 0.018f),
        floor = floatArrayOf(0.030f, 0.032f, 0.055f),
        grid = floatArrayOf(0.22f, 0.30f, 0.55f),
        accent = floatArrayOf(0.36f, 0.62f, 1.00f),
        ambient = floatArrayOf(0.34f, 0.38f, 0.52f),
        lightDir = floatArrayOf(0.35f, 1.0f, 0.25f),
        fog = floatArrayOf(0.035f, 0.040f, 0.070f),
        fogDensity = 0.030f,
        stars = 0.55f,
        pillars = 8,
        planet = false
    )

    val NEON: Theme = Theme(
        id = "neon",
        name = "Neon Grid",
        subtitle = "Minimal futuristic horizon with cyan guide lines",
        skyTop = floatArrayOf(0.004f, 0.012f, 0.020f),
        skyHorizon = floatArrayOf(0.020f, 0.090f, 0.120f),
        skyBottom = floatArrayOf(0.002f, 0.006f, 0.010f),
        floor = floatArrayOf(0.010f, 0.030f, 0.040f),
        grid = floatArrayOf(0.15f, 0.95f, 0.95f),
        accent = floatArrayOf(0.20f, 1.00f, 0.95f),
        ambient = floatArrayOf(0.25f, 0.45f, 0.50f),
        lightDir = floatArrayOf(-0.3f, 1.0f, 0.4f),
        fog = floatArrayOf(0.010f, 0.045f, 0.060f),
        fogDensity = 0.022f,
        stars = 0.15f,
        pillars = 12,
        planet = false
    )

    val LIVING_ROOM: Theme = Theme(
        id = "living",
        name = "Living Room",
        subtitle = "Warm lamplight, wood tones, cosy evening mood",
        skyTop = floatArrayOf(0.075f, 0.065f, 0.058f),
        skyHorizon = floatArrayOf(0.260f, 0.200f, 0.155f),
        skyBottom = floatArrayOf(0.090f, 0.070f, 0.055f),
        floor = floatArrayOf(0.165f, 0.120f, 0.085f),
        grid = floatArrayOf(0.28f, 0.21f, 0.15f),
        accent = floatArrayOf(1.00f, 0.70f, 0.38f),
        ambient = floatArrayOf(0.55f, 0.45f, 0.38f),
        lightDir = floatArrayOf(0.20f, 0.90f, 0.55f),
        fog = floatArrayOf(0.180f, 0.140f, 0.110f),
        fogDensity = 0.040f,
        stars = 0.0f,
        pillars = 6,
        planet = false
    )

    val SPACE: Theme = Theme(
        id = "space",
        name = "Orbital",
        subtitle = "Star field, distant planet, absolute silence",
        skyTop = floatArrayOf(0.000f, 0.002f, 0.006f),
        skyHorizon = floatArrayOf(0.010f, 0.016f, 0.040f),
        skyBottom = floatArrayOf(0.000f, 0.001f, 0.004f),
        floor = floatArrayOf(0.010f, 0.012f, 0.022f),
        grid = floatArrayOf(0.35f, 0.45f, 0.75f),
        accent = floatArrayOf(0.55f, 0.75f, 1.00f),
        ambient = floatArrayOf(0.22f, 0.26f, 0.38f),
        lightDir = floatArrayOf(0.6f, 0.7f, 0.3f),
        fog = floatArrayOf(0.004f, 0.006f, 0.014f),
        fogDensity = 0.010f,
        stars = 1.0f,
        pillars = 0,
        planet = true
    )

    val ABYSS: Theme = Theme(
        id = "abyss",
        name = "Abyss",
        subtitle = "Dark futuristic chamber, ember accent, heavy fog",
        skyTop = floatArrayOf(0.006f, 0.004f, 0.006f),
        skyHorizon = floatArrayOf(0.050f, 0.018f, 0.022f),
        skyBottom = floatArrayOf(0.004f, 0.002f, 0.004f),
        floor = floatArrayOf(0.018f, 0.012f, 0.014f),
        grid = floatArrayOf(0.55f, 0.14f, 0.12f),
        accent = floatArrayOf(1.00f, 0.30f, 0.24f),
        ambient = floatArrayOf(0.26f, 0.18f, 0.18f),
        lightDir = floatArrayOf(-0.2f, 0.8f, -0.5f),
        fog = floatArrayOf(0.020f, 0.008f, 0.010f),
        fogDensity = 0.055f,
        stars = 0.20f,
        pillars = 10,
        planet = false
    )

    val ALL: List<Theme> = listOf(LODGE, OCULUS, NEON, LIVING_ROOM, SPACE, ABYSS)

    fun byId(id: String?): Theme = ALL.firstOrNull { it.id == id } ?: LODGE

    fun nextId(current: String?): String {
        val index = ALL.indexOfFirst { it.id == current }.let { if (it < 0) 0 else it }
        return ALL[(index + 1) % ALL.size].id
    }
}
