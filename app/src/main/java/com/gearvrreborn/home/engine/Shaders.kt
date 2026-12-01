package com.gearvrreborn.home.engine

/** All GLSL ES 1.00 shader sources used by the renderer. */
object Shaders {

    const val LIT_VS = """
uniform mat4 uMVP;
uniform mat4 uModel;
attribute vec3 aPos;
attribute vec3 aNormal;
attribute vec2 aUV;
varying vec3 vN;
varying vec3 vWorld;
varying vec2 vUV;
void main() {
    mat3 rot = mat3(uModel[0].xyz, uModel[1].xyz, uModel[2].xyz);
    vN = rot * aNormal;
    vWorld = (uModel * vec4(aPos, 1.0)).xyz;
    vUV = aUV;
    gl_Position = uMVP * vec4(aPos, 1.0);
}
"""

    const val LIT_FS = """
precision mediump float;
uniform vec3 uColor;
uniform vec3 uLightDir;
uniform vec3 uAmbient;
uniform vec3 uFogColor;
uniform float uFogDensity;
uniform vec3 uCamPos;
uniform float uEmissive;
varying vec3 vN;
varying vec3 vWorld;
varying vec2 vUV;
void main() {
    vec3 n = normalize(vN);
    float diff = max(dot(n, normalize(uLightDir)), 0.0);
    vec3 col = uColor * (uAmbient + vec3(diff)) + uColor * uEmissive;
    float dist = length(vWorld - uCamPos);
    float fog = clamp(1.0 - exp(-dist * uFogDensity), 0.0, 1.0);
    col = mix(col, uFogColor, fog);
    gl_FragColor = vec4(col, 1.0);
}
"""

    /** Textured, unlit UI surface with tint and alpha. */
    const val TEX_VS = """
uniform mat4 uMVP;
uniform mat4 uModel;
attribute vec3 aPos;
attribute vec3 aNormal;
attribute vec2 aUV;
varying vec2 vUV;
varying vec3 vWorld;
void main() {
    vUV = aUV;
    vWorld = (uModel * vec4(aPos, 1.0)).xyz;
    gl_Position = uMVP * vec4(aPos, 1.0);
}
"""

    const val TEX_FS = """
precision mediump float;
uniform sampler2D uTex;
uniform vec4 uTint;
uniform float uFade;
// Sub-rectangle of the texture, used for stereo (SBS / over-under) sources.
uniform vec2 uUvScale;
uniform vec2 uUvOffset;
varying vec2 vUV;
varying vec3 vWorld;
void main() {
    // Bitmaps are uploaded top row first, so flip V for upright UI.
    vec2 uv = vec2(vUV.x, 1.0 - vUV.y) * uUvScale + uUvOffset;
    vec4 c = texture2D(uTex, uv);
    gl_FragColor = vec4(c.rgb * uTint.rgb, c.a * uTint.a * uFade);
}
"""

    /** Video frames arrive as an external OES texture that MediaPlayer fills. */
    const val OES_FS = """
#extension GL_OES_EGL_image_external : require
precision mediump float;
uniform samplerExternalOES uTex;
uniform mat4 uTexMatrix;
uniform vec2 uUvScale;
uniform vec2 uUvOffset;
varying vec2 vUV;
void main() {
    vec4 t = uTexMatrix * vec4(vec2(vUV.x, 1.0 - vUV.y), 0.0, 1.0);
    vec2 uv = t.xy * uUvScale + uUvOffset;
    gl_FragColor = vec4(texture2D(uTex, uv).rgb, 1.0);
}
"""

    /**
     * Equirectangular projection: the fragment is mapped straight from its view
     * direction, so 360 photos and videos are correct regardless of mesh UVs.
     */
    const val PANO_FS = """
precision mediump float;
uniform sampler2D uTex;
varying vec3 vDir;
const float PI = 3.14159265359;
void main() {
    vec3 d = normalize(vDir);
    float u = 0.5 + atan(d.x, -d.z) / (2.0 * PI);
    float v = acos(clamp(d.y, -1.0, 1.0)) / PI;
    gl_FragColor = vec4(texture2D(uTex, vec2(u, v)).rgb, 1.0);
}
"""

    /** Same projection for a 360 video fed by MediaPlayer. */
    const val PANO_OES_FS = """
#extension GL_OES_EGL_image_external : require
precision mediump float;
uniform samplerExternalOES uTex;
uniform mat4 uTexMatrix;
varying vec3 vDir;
const float PI = 3.14159265359;
void main() {
    vec3 d = normalize(vDir);
    float u = 0.5 + atan(d.x, -d.z) / (2.0 * PI);
    float v = acos(clamp(d.y, -1.0, 1.0)) / PI;
    vec2 uv = (uTexMatrix * vec4(u, v, 0.0, 1.0)).xy;
    gl_FragColor = vec4(texture2D(uTex, uv).rgb, 1.0);
}
"""

    /** Background dome with vertical gradient plus optional procedural stars. */
    const val SKY_VS = """
uniform mat4 uMVP;
attribute vec3 aPos;
attribute vec3 aNormal;
attribute vec2 aUV;
varying vec3 vDir;
void main() {
    vDir = normalize(aPos);
    gl_Position = uMVP * vec4(aPos, 1.0);
}
"""

    const val SKY_FS = """
precision mediump float;
uniform vec3 uTop;
uniform vec3 uHorizon;
uniform vec3 uBottom;
uniform float uStars;
uniform float uTime;
varying vec3 vDir;

float hash(vec3 p) {
    return fract(sin(dot(p, vec3(12.9898, 78.233, 45.164))) * 43758.5453);
}

void main() {
    float h = vDir.y;
    vec3 col;
    if (h > 0.0) {
        col = mix(uHorizon, uTop, pow(clamp(h, 0.0, 1.0), 0.75));
    } else {
        col = mix(uHorizon, uBottom, pow(clamp(-h, 0.0, 1.0), 0.6));
    }
    if (uStars > 0.001) {
        vec3 p = floor(vDir * 220.0);
        float s = hash(p);
        float star = step(0.9975, s) * uStars;
        float twinkle = 0.75 + 0.25 * sin(uTime * 2.0 + s * 50.0);
        col += vec3(star * twinkle);
    }
    gl_FragColor = vec4(col, 1.0);
}
"""

    /** Floor with procedural grid lines and distance fade. */
    const val GRID_VS = """
uniform mat4 uMVP;
attribute vec3 aPos;
attribute vec3 aNormal;
attribute vec2 aUV;
varying vec3 vWorld;
void main() {
    vWorld = aPos;
    gl_Position = uMVP * vec4(aPos, 1.0);
}
"""

    const val GRID_FS = """
precision mediump float;
uniform vec3 uFloor;
uniform vec3 uLine;
uniform float uGridStrength;
uniform float uFadeRadius;
uniform vec2 uOffset;
varying vec3 vWorld;

void main() {
    vec2 p = vWorld.xz + uOffset;
    vec2 g = abs(fract(p * 0.5) - 0.5);
    float d = min(g.x, g.y);
    float dist = length(vWorld.xz);
    float width = 0.012 + dist * 0.0012;
    float line = 1.0 - smoothstep(0.0, width, d);
    float fade = clamp(1.0 - dist / uFadeRadius, 0.0, 1.0);
    vec3 col = mix(uFloor, uLine, line * uGridStrength);
    col = mix(uFloor * 0.30, col, fade);
    gl_FragColor = vec4(col, 1.0);
}
"""

    /** Full screen quad used for the lens-distortion composite pass. */
    const val POST_VS = """
attribute vec3 aPos;
attribute vec3 aNormal;
attribute vec2 aUV;
varying vec2 vUV;
void main() {
    vUV = aUV;
    // The quad mesh is 1x1 centred at the origin; clip space needs -1..1.
    gl_Position = vec4(aPos.xy * 2.0, 0.0, 1.0);
}
"""

    const val POST_FS = """
precision mediump float;
uniform sampler2D uTex;
uniform vec2 uCenter;
uniform float uK1;
uniform float uK2;
uniform float uAberration;
uniform float uVignette;
varying vec2 vUV;

void main() {
    vec2 d = vUV - uCenter;
    float r2 = dot(d, d);
    vec2 off = d * (1.0 + uK1 * r2 + uK2 * r2 * r2);
    float ab = uAberration * r2;
    vec3 col;
    col.r = texture2D(uTex, uCenter + off * (1.0 + ab)).r;
    col.g = texture2D(uTex, uCenter + off).g;
    col.b = texture2D(uTex, uCenter + off * (1.0 - ab)).b;
    float v = 1.0 - uVignette * r2;
    col *= clamp(v, 0.0, 1.0);
    gl_FragColor = vec4(col, 1.0);
}
"""
}
