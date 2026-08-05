package com.cuppasoup.tardis.gl

/**
 * Every shader in the game, as source.
 *
 * Kept as strings rather than assets so there is no file I/O on the render
 * thread and no chance of a shader going missing from the package. The bodies
 * are written without a `#version` line; the platform header is prepended at
 * compile time, which lets the exact same source be validated with
 * glslangValidator against ESSL 3.20 and rendered on desktop GL for previews.
 */
object Shaders {

    /** Mobile header: GLSL ES 3.00 with sensible default precision. */
    const val HEADER_ES = """#version 300 es
precision highp float;
precision highp int;
precision mediump sampler2DShadow;
"""

    /** Desktop header, used by the offline preview renderer. */
    const val HEADER_DESKTOP = """#version 330 core
#define highp
#define mediump
#define lowp
"""

    // =====================================================================
    //  Shared library: hashing, noise, and the procedural material system
    // =====================================================================

    const val LIB_NOISE = """
// ---------------------------------------------------------------- hashing
float hash11(float p) {
    p = fract(p * 0.1031);
    p *= p + 33.33;
    p *= p + p;
    return fract(p);
}

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

vec2 hash22(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
}

float hash13(vec3 p3) {
    p3 = fract(p3 * 0.1031);
    p3 += dot(p3, p3.zyx + 31.32);
    return fract((p3.x + p3.y) * p3.z);
}

// ------------------------------------------------------------------ noise
float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash12(i), hash12(i + vec2(1, 0)), u.x),
               mix(hash12(i + vec2(0, 1)), hash12(i + vec2(1, 1)), u.x), u.y);
}

float vnoise3(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    vec3 u = f * f * (3.0 - 2.0 * f);
    float n000 = hash13(i);
    float n100 = hash13(i + vec3(1, 0, 0));
    float n010 = hash13(i + vec3(0, 1, 0));
    float n110 = hash13(i + vec3(1, 1, 0));
    float n001 = hash13(i + vec3(0, 0, 1));
    float n101 = hash13(i + vec3(1, 0, 1));
    float n011 = hash13(i + vec3(0, 1, 1));
    float n111 = hash13(i + vec3(1, 1, 1));
    return mix(mix(mix(n000, n100, u.x), mix(n010, n110, u.x), u.y),
               mix(mix(n001, n101, u.x), mix(n011, n111, u.x), u.y), u.z);
}

float fbm(vec2 p, int octaves) {
    float a = 0.5;
    float s = 0.0;
    float n = 0.0;
    for (int i = 0; i < 8; i++) {
        if (i >= octaves) break;
        s += a * vnoise(p);
        n += a;
        a *= 0.5;
        p *= 2.03;
    }
    return s / max(n, 1e-4);
}

float fbm3(vec3 p, int octaves) {
    float a = 0.5;
    float s = 0.0;
    float n = 0.0;
    for (int i = 0; i < 8; i++) {
        if (i >= octaves) break;
        s += a * vnoise3(p);
        n += a;
        a *= 0.5;
        p *= 2.03;
    }
    return s / max(n, 1e-4);
}

/** Worley / cellular. x = distance to nearest, y = distance to second. */
vec2 worley(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    float d1 = 8.0;
    float d2 = 8.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec2 g = vec2(float(x), float(y));
            vec2 o = hash22(i + g);
            float d = length(g + o - f);
            if (d < d1) { d2 = d1; d1 = d; }
            else if (d < d2) { d2 = d; }
        }
    }
    return vec2(d1, d2);
}
"""

    /**
     * Procedural surface synthesis.
     *
     * Returns a height field and per-pixel modulation of albedo, roughness and
     * ambient occlusion for each material pattern. There are no texture files
     * in this project — the brush direction on steel, the tarnish sitting in
     * the recesses of brass and the grain of oak are all evaluated here, which
     * is why 1,300 destinations' worth of surfaces cost nothing to ship.
     */
    const val LIB_PATTERN = """
struct Surface {
    float height;     // for derivative-based normal perturbation
    vec3  albedoMul;
    float roughMul;
    float ao;
    float metalAdd;
};

Surface surfaceDefault() {
    Surface s;
    s.height = 0.0;
    s.albedoMul = vec3(1.0);
    s.roughMul = 1.0;
    s.ao = 1.0;
    s.metalAdd = 0.0;
    return s;
}

/**
 * How much detail survives at this pixel's footprint.
 *
 * Procedural patterns have no mip chain, so they alias viciously at distance.
 * fwidth() gives the uv footprint of a pixel; once that approaches the feature
 * size the detail is faded to flat, which is exactly what a mip would do.
 */
float aaFade(vec2 uv, float featureFreq) {
    float w = length(fwidth(uv)) * featureFreq;
    return clamp(1.0 - w * 1.8, 0.0, 1.0);
}

Surface evalPattern(int pat, vec2 uv, vec3 wp) {
    Surface s = surfaceDefault();
    float freq = 1.0;

    if (pat == 1) {                     // BRUSHED
        freq = 190.0;
        float g = fbm(vec2(uv.x * 190.0, uv.y * 3.0), 3);
        float streak = fbm(vec2(uv.x * 520.0, uv.y * 1.5), 2);
        s.height = (g - 0.5) * 0.35 + (streak - 0.5) * 0.15;
        s.roughMul = 0.80 + g * 0.55;
        s.albedoMul = vec3(0.94 + g * 0.12);

    } else if (pat == 2) {              // MACHINED (concentric turning marks)
        freq = 95.0;
        vec2 c = uv - 0.5;
        float r = length(c) * 95.0;
        float rings = sin(r) * 0.5 + 0.5;
        float jitter = fbm(vec2(r * 0.08, atan(c.y, c.x) * 3.0), 2);
        s.height = (rings - 0.5) * 0.30 + (jitter - 0.5) * 0.12;
        s.roughMul = 0.78 + rings * 0.5 + jitter * 0.2;
        s.albedoMul = vec3(0.95 + rings * 0.10);

    } else if (pat == 3) {              // KNURLED
        freq = 46.0;
        vec2 k = uv * vec2(46.0, 46.0);
        float d = abs(fract(k.x + k.y) - 0.5) + abs(fract(k.x - k.y) - 0.5);
        s.height = (0.5 - d) * 1.4;
        s.ao = 0.55 + 0.45 * smoothstep(0.15, 0.6, 1.0 - d);
        s.roughMul = 0.9 + d * 0.5;

    } else if (pat == 4) {              // CAST
        freq = 60.0;
        float n = fbm(uv * 60.0, 4);
        vec2 w = worley(uv * 34.0);
        float pit = smoothstep(0.06, 0.0, w.x);
        s.height = (n - 0.5) * 0.5 - pit * 0.9;
        s.roughMul = 1.05 + n * 0.35 + pit * 0.5;
        s.ao = 1.0 - pit * 0.55;
        s.albedoMul = vec3(0.9 + n * 0.2);

    } else if (pat == 5) {              // HAMMERED
        freq = 22.0;
        vec2 w = worley(uv * 22.0);
        float dome = 1.0 - clamp(w.x * 2.4, 0.0, 1.0);
        s.height = dome * 1.2 - 0.4;
        s.ao = 0.7 + 0.3 * dome;
        s.roughMul = 0.85 + (1.0 - dome) * 0.5;

    } else if (pat == 6) {              // OAK
        freq = 82.0;
        float ring = fbm(vec2(uv.x * 5.0, uv.y * 82.0), 4);
        float grain = fract(ring * 7.0);
        float pore = smoothstep(0.72, 1.0, fbm(uv * vec2(190.0, 26.0), 3));
        s.height = (grain - 0.5) * 0.30 - pore * 0.55;
        float dark = smoothstep(0.35, 0.85, grain);
        s.albedoMul = mix(vec3(1.18, 1.10, 1.02), vec3(0.62, 0.54, 0.46), dark);
        s.roughMul = 0.85 + dark * 0.4 + pore * 0.5;
        s.ao = 1.0 - pore * 0.35;

    } else if (pat == 7) {              // LEATHER
        freq = 34.0;
        vec2 w = worley(uv * 34.0);
        float cell = smoothstep(0.0, 0.14, w.y - w.x);
        float fine = fbm(uv * 140.0, 3);
        s.height = -(1.0 - cell) * 0.8 + (fine - 0.5) * 0.25;
        s.ao = 0.65 + 0.35 * cell;
        s.roughMul = 0.95 + (1.0 - cell) * 0.35;
        s.albedoMul = vec3(0.86 + cell * 0.22);

    } else if (pat == 8) {              // BAKELITE
        freq = 30.0;
        float m = fbm(uv * 30.0, 4);
        float swirl = fbm(uv * 8.0 + m * 0.6, 3);
        s.height = (m - 0.5) * 0.10;
        s.albedoMul = vec3(0.88 + swirl * 0.26);
        s.roughMul = 0.92 + m * 0.22;

    } else if (pat == 9) {              // RUBBER
        freq = 90.0;
        float n = fbm(uv * 90.0, 3);
        s.height = (n - 0.5) * 0.25;
        s.roughMul = 1.0 + n * 0.15;
        s.albedoMul = vec3(0.92 + n * 0.16);

    } else if (pat == 10) {             // GLASS
        freq = 12.0;
        float n = fbm(uv * 12.0, 2);
        s.height = (n - 0.5) * 0.04;
        s.roughMul = 0.9 + n * 0.2;

    } else if (pat == 11) {             // CERAMIC
        freq = 18.0;
        float craze = smoothstep(0.02, 0.0, worley(uv * 18.0).y - worley(uv * 18.0).x);
        s.height = -craze * 0.35;
        s.roughMul = 0.9 + craze * 0.8;
        s.albedoMul = vec3(1.0 - craze * 0.12);

    } else if (pat == 12) {             // PAINT_WORN
        freq = 60.0;
        float wear = fbm(uv * 26.0, 4);
        float edge = smoothstep(0.62, 0.86, wear);
        float chip = smoothstep(0.80, 0.92, fbm(uv * 60.0, 3));
        s.height = -chip * 0.7;
        s.albedoMul = mix(vec3(1.0), vec3(0.55, 0.53, 0.50), max(edge * 0.5, chip));
        s.roughMul = 1.0 + edge * 0.5 + chip * 0.9;
        s.metalAdd = chip * 0.6;
        s.ao = 1.0 - chip * 0.3;

    } else if (pat == 13) {             // CORAL
        freq = 9.0;
        float bump = fbm3(wp * 7.0, 4);
        vec2 w = worley(uv * 9.0);
        float ridge = smoothstep(0.0, 0.22, w.y - w.x);
        s.height = (bump - 0.5) * 1.2 - (1.0 - ridge) * 0.6;
        s.ao = 0.55 + 0.45 * ridge;
        s.roughMul = 0.95 + (1.0 - ridge) * 0.45;
        s.albedoMul = mix(vec3(0.72, 0.66, 0.58), vec3(1.12, 1.06, 0.98), bump);

    } else if (pat == 14) {             // ROUNDEL
        freq = 4.0;
        vec2 g = fract(uv * vec2(4.0, 4.0)) - 0.5;
        float d = length(g);
        float disc = smoothstep(0.34, 0.30, d);
        float rim = smoothstep(0.30, 0.26, d) - smoothstep(0.26, 0.22, d);
        s.height = disc * 0.9 - rim * 0.4;
        s.ao = 0.72 + 0.28 * (1.0 - disc * 0.6);
        s.roughMul = 0.9 + disc * 0.2;
        s.albedoMul = vec3(1.0 + disc * 0.10);

    } else if (pat == 15) {             // GRATING
        freq = 12.0;
        vec2 g = fract(uv * 12.0) - 0.5;
        float hole = smoothstep(0.20, 0.16, length(g));
        s.height = -hole * 1.6;
        s.ao = 1.0 - hole * 0.85;
        s.roughMul = 1.0 + hole * 0.4;
        s.albedoMul = vec3(1.0 - hole * 0.45);

    } else if (pat == 16) {             // VERDIGRIS
        freq = 14.0;
        float t = fbm(uv * 14.0, 4);
        float rec = smoothstep(0.52, 0.80, t);
        s.height = (t - 0.5) * 0.35;
        s.albedoMul = mix(vec3(1.05, 1.0, 0.92), vec3(0.42, 0.70, 0.60), rec * 0.75);
        s.roughMul = 0.85 + rec * 0.85;
        s.metalAdd = -rec * 0.45;
        s.ao = 1.0 - rec * 0.22;
    }

    // Blend the whole result toward a flat surface as the footprint grows.
    float f = aaFade(uv, freq);
    s.height *= f;
    s.albedoMul = mix(vec3(1.0), s.albedoMul, f);
    s.roughMul = mix(1.0, s.roughMul, f);
    s.ao = mix(1.0, s.ao, f);
    s.metalAdd *= f;
    return s;
}
"""

    /** GGX + Smith + Schlick, plus the analytic room environment used for IBL. */
    const val LIB_PBR = """
const float PI = 3.14159265359;

float D_GGX(float NoH, float a) {
    float a2 = a * a;
    float d = (NoH * a2 - NoH) * NoH + 1.0;
    return a2 / max(PI * d * d, 1e-7);
}

float V_SmithGGXCorrelated(float NoV, float NoL, float a) {
    float a2 = a * a;
    float gv = NoL * sqrt(NoV * NoV * (1.0 - a2) + a2);
    float gl = NoV * sqrt(NoL * NoL * (1.0 - a2) + a2);
    return 0.5 / max(gv + gl, 1e-7);
}

vec3 F_Schlick(float u, vec3 f0) {
    float f = pow(1.0 - u, 5.0);
    return f0 + (vec3(1.0) - f0) * f;
}

float F_Schlick1(float u, float f0, float f90) {
    return f0 + (f90 - f0) * pow(1.0 - u, 5.0);
}

/** Burley diffuse — noticeably better than Lambert on the rough cast iron. */
float Fd_Burley(float NoV, float NoL, float LoH, float rough) {
    float f90 = 0.5 + 2.0 * rough * LoH * LoH;
    float lightScatter = F_Schlick1(NoL, 1.0, f90);
    float viewScatter = F_Schlick1(NoV, 1.0, f90);
    return lightScatter * viewScatter * (1.0 / PI);
}

/** Analytic approximation of the split-sum BRDF LUT — no texture needed. */
vec3 envBRDFApprox(vec3 f0, float rough, float NoV) {
    const vec4 c0 = vec4(-1.0, -0.0275, -0.572, 0.022);
    const vec4 c1 = vec4(1.0, 0.0425, 1.04, -0.04);
    vec4 r = rough * c0 + c1;
    float a004 = min(r.x * r.x, exp2(-9.28 * NoV)) * r.x + r.y;
    vec2 ab = vec2(-1.04, 1.04) * a004 + r.zw;
    return f0 * ab.x + ab.y;
}
"""

    /**
     * The console room's environment, evaluated analytically.
     *
     * A captured cubemap would be more general, but this room is lit almost
     * entirely by its own rotor: a cyan column at the centre, warm bounce off
     * the brass, a dark floor and glowing roundels on the walls. Describing
     * that in closed form gives correct-looking reflections at every roughness
     * with no cubemap to generate, sample or keep resident.
     */
    const val LIB_ENV = """
uniform vec3  uEnvRotorColour;
uniform float uEnvRotorIntensity;
uniform vec3  uEnvWallColour;
uniform vec3  uEnvFloorColour;
uniform vec3  uEnvCeilColour;
uniform float uEnvExposure;

vec3 envRadiance(vec3 d, float rough) {
    // Vertical gradient: floor below, walls at the horizon, ceiling above.
    float up = d.y;
    vec3 base = mix(uEnvFloorColour, uEnvWallColour, smoothstep(-0.75, -0.02, up));
    base = mix(base, uEnvCeilColour, smoothstep(0.10, 0.85, up));

    // The rotor: a bright vertical column at the origin. Its contribution is a
    // band around the horizon that tightens as roughness falls.
    float horiz = 1.0 - abs(up);
    float tight = mix(6.0, 60.0, 1.0 - rough);
    float column = pow(clamp(horiz, 0.0, 1.0), tight * 0.16);
    base += uEnvRotorColour * uEnvRotorIntensity * column * 0.5;

    // Glowing roundels read as a ring of soft sources just above the horizon.
    float ring = exp(-pow((up - 0.22) * 5.5, 2.0));
    base += uEnvWallColour * ring * 0.35;

    return base * uEnvExposure;
}

vec3 envIrradiance(vec3 n) {
    vec3 base = mix(uEnvFloorColour, uEnvWallColour, smoothstep(-0.9, 0.15, n.y));
    base = mix(base, uEnvCeilColour, smoothstep(0.05, 1.0, n.y));
    base += uEnvRotorColour * uEnvRotorIntensity * 0.22 * (1.0 - abs(n.y));
    return base * uEnvExposure;
}
"""

    // =====================================================================
    //  Main opaque/PBR pass
    // =====================================================================

    const val PBR_VERT = """
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec4 aTangent;
layout(location = 3) in vec2 aUv;

uniform mat4 uModel;
uniform mat4 uViewProj;
uniform mat4 uPrevModelViewProj;
uniform mat3 uNormalMat;

out vec3 vWorldPos;
out vec3 vNormal;
out vec4 vTangent;
out vec2 vUv;
out vec4 vClip;
out vec4 vPrevClip;

void main() {
    vec4 wp = uModel * vec4(aPos, 1.0);
    vWorldPos = wp.xyz;
    vNormal = normalize(uNormalMat * aNormal);
    vTangent = vec4(normalize(uNormalMat * aTangent.xyz), aTangent.w);
    vUv = aUv;
    vClip = uViewProj * wp;
    vPrevClip = uPrevModelViewProj * vec4(aPos, 1.0);
    gl_Position = vClip;
}
"""

    const val PBR_FRAG_BODY = """
in vec3 vWorldPos;
in vec3 vNormal;
in vec4 vTangent;
in vec2 vUv;
in vec4 vClip;
in vec4 vPrevClip;

layout(location = 0) out vec4 oColour;
layout(location = 1) out vec2 oVelocity;

#define MAX_LIGHTS 24

uniform vec3  uCameraPos;
uniform vec3  uAlbedo;
uniform float uMetallic;
uniform float uRoughness;
uniform float uReflectance;
uniform vec3  uEmissive;
uniform float uAlpha;
uniform float uClearCoat;
uniform float uClearCoatRough;
uniform float uAnisotropy;
uniform float uNormalStrength;
uniform float uTiling;
uniform int   uPattern;

uniform int   uLightCount;
uniform vec4  uLightPosRange[MAX_LIGHTS];   // xyz position, w range
uniform vec4  uLightColour[MAX_LIGHTS];     // rgb radiance, a = 1 point / 0 directional

uniform sampler2D uShadowMap;
uniform mat4  uLightViewProj;
uniform float uShadowTexel;
uniform float uShadowStrength;

/** 3x3 PCF. Cheap, and at this scene scale the softness is enough. */
float sampleShadow(vec3 wp, float NoL) {
    vec4 lc = uLightViewProj * vec4(wp, 1.0);
    vec3 p = lc.xyz / max(lc.w, 1e-5);
    p = p * 0.5 + 0.5;
    if (p.z > 1.0 || p.x < 0.0 || p.x > 1.0 || p.y < 0.0 || p.y > 1.0) return 1.0;
    float bias = max(0.0025 * (1.0 - NoL), 0.0006);
    float sum = 0.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            float d = texture(uShadowMap, p.xy + vec2(float(x), float(y)) * uShadowTexel).r;
            sum += (p.z - bias) > d ? 0.0 : 1.0;
        }
    }
    return mix(1.0, sum / 9.0, uShadowStrength);
}

void main() {
    vec2 uv = vUv * uTiling;
    Surface surf = evalPattern(uPattern, uv, vWorldPos);

    // Normal perturbation from the pattern's height field, via screen-space
    // derivatives — no tangent-space normal texture required.
    vec3 N = normalize(vNormal);
    vec3 T = normalize(vTangent.xyz - N * dot(N, vTangent.xyz));
    vec3 B = cross(N, T) * vTangent.w;
    float hx = dFdx(surf.height);
    float hy = dFdy(surf.height);
    // Convert screen-space height gradient into a tangent-space slope.
    vec2 duvdx = dFdx(uv);
    vec2 duvdy = dFdy(uv);
    float det = duvdx.x * duvdy.y - duvdy.x * duvdx.y;
    vec2 grad = vec2(0.0);
    if (abs(det) > 1e-12) {
        grad = vec2(hx * duvdy.y - hy * duvdx.y, hy * duvdx.x - hx * duvdy.x) / det;
    }
    N = normalize(N - (T * grad.x + B * grad.y) * uNormalStrength * 0.06);

    vec3 albedo = uAlbedo * surf.albedoMul;
    float metallic = clamp(uMetallic + surf.metalAdd, 0.0, 1.0);
    float rough = clamp(uRoughness * surf.roughMul, 0.035, 1.0);
    float a = rough * rough;
    float ao = surf.ao;

    vec3 V = normalize(uCameraPos - vWorldPos);
    float NoV = clamp(abs(dot(N, V)) + 1e-5, 1e-4, 1.0);

    // Dielectric F0 from the reflectance remap; metals take their tint from albedo.
    vec3 f0 = mix(vec3(0.16 * uReflectance * uReflectance), albedo, metallic);
    vec3 diffuseColour = albedo * (1.0 - metallic);

    vec3 Lo = vec3(0.0);
    for (int i = 0; i < MAX_LIGHTS; i++) {
        if (i >= uLightCount) break;
        vec3 posRange = uLightPosRange[i].xyz;
        float range = uLightPosRange[i].w;
        vec4 col = uLightColour[i];

        vec3 L;
        float atten = 1.0;
        if (col.a > 0.5) {
            vec3 d = posRange - vWorldPos;
            float dist2 = dot(d, d);
            float dist = sqrt(max(dist2, 1e-8));
            L = d / dist;
            // Inverse-square with a smooth window so lights end cleanly.
            float f = clamp(1.0 - pow(dist / max(range, 1e-3), 4.0), 0.0, 1.0);
            atten = (f * f) / max(dist2, 1e-4);
        } else {
            L = normalize(-posRange);
        }

        float NoL = clamp(dot(N, L), 0.0, 1.0);
        if (NoL <= 0.0 || atten <= 0.0) continue;

        vec3 H = normalize(V + L);
        float NoH = clamp(dot(N, H), 0.0, 1.0);
        float LoH = clamp(dot(L, H), 0.0, 1.0);

        float D = D_GGX(NoH, a);
        float Vis = V_SmithGGXCorrelated(NoV, NoL, a);
        vec3 F = F_Schlick(LoH, f0);

        vec3 spec = D * Vis * F;
        vec3 diff = diffuseColour * Fd_Burley(NoV, NoL, LoH, rough);

        float shadow = (i == 0) ? sampleShadow(vWorldPos, NoL) : 1.0;
        Lo += (diff + spec) * col.rgb * (NoL * atten * shadow);
    }

    // ------------------------------------------------------------ ambient
    vec3 R = reflect(-V, N);
    // Stretch the reflection vector for brushed metal.
    if (uAnisotropy > 0.001) {
        vec3 aniDir = B;
        vec3 aniT = cross(aniDir, V);
        vec3 aniN = cross(aniT, aniDir);
        vec3 bentN = normalize(mix(N, aniN, uAnisotropy * 0.75));
        R = reflect(-V, bentN);
    }
    vec3 irradiance = envIrradiance(N);
    vec3 prefiltered = envRadiance(R, rough);
    vec3 specAmbient = prefiltered * envBRDFApprox(f0, rough, NoV);
    vec3 diffAmbient = irradiance * diffuseColour;
    vec3 ambient = (diffAmbient + specAmbient) * ao;

    vec3 colour = Lo + ambient + uEmissive;

    // -------------------------------------------------------- clear coat
    if (uClearCoat > 0.001) {
        float ccRough = clamp(uClearCoatRough, 0.02, 1.0);
        float cca = ccRough * ccRough;
        vec3 ccR = reflect(-V, normalize(vNormal));
        float Fc = F_Schlick1(NoV, 0.04, 1.0) * uClearCoat;
        colour *= (1.0 - Fc);
        colour += envRadiance(ccR, ccRough) * Fc;
    }

    oColour = vec4(colour, uAlpha);

    // Velocity for motion blur and temporal AA.
    vec2 cur = vClip.xy / max(vClip.w, 1e-5);
    vec2 prv = vPrevClip.xy / max(vPrevClip.w, 1e-5);
    oVelocity = (cur - prv) * 0.5;
}
"""

    /** Depth-only pass for the shadow map. */
    const val DEPTH_VERT = """
layout(location = 0) in vec3 aPos;
uniform mat4 uModel;
uniform mat4 uViewProj;
void main() { gl_Position = uViewProj * uModel * vec4(aPos, 1.0); }
"""

    const val DEPTH_FRAG = """
void main() { }
"""

    /** Assembles the full PBR fragment shader for a given platform header. */
    fun pbrFragment(header: String): String =
        header + LIB_NOISE + LIB_PATTERN + LIB_PBR + LIB_ENV + PBR_FRAG_BODY

    fun pbrVertex(header: String): String = header + PBR_VERT

    /** Pattern ids must match Material.Pattern's ordinal ordering. */
    fun patternId(p: com.cuppasoup.tardis.render.Material.Pattern): Int = p.ordinal
}

/**
 * The post-processing chain.
 *
 * Separate from [Shaders] only for readability — same rules apply: no version
 * line, so the platform header is prepended at compile time and the sources
 * stay validatable against ESSL 3.20.
 */
object PostShaders {

    /** Full-screen triangle generated from gl_VertexID; no vertex buffer needed. */
    const val FULLSCREEN_VERT = """
out vec2 vUv;
void main() {
    vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
    vUv = p;
    gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
}
"""

    /**
     * Fullscreen triangle pinned to the far plane.
     *
     * Drawn through the portal's stencil mask with depth writes on and the
     * depth test forced to pass, so the depth the near space left behind
     * inside the doorway is pushed back to infinity. Without it the far space
     * would be depth-tested against the room it is being seen through and
     * mostly rejected.
     */
    const val FAR_DEPTH_VERT = """
void main() {
    vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
    gl_Position = vec4(p * 2.0 - 1.0, 1.0, 1.0);
}
"""

    const val FAR_DEPTH_FRAG = """
void main() { }
"""

    const val BRIGHT_FRAG = """
in vec2 vUv;
out vec4 oColour;
uniform sampler2D uTex;
uniform float uThreshold;
void main() {
    vec3 c = texture(uTex, vUv).rgb;
    float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
    float k = max(l - uThreshold, 0.0) / max(l, 1e-4);
    oColour = vec4(c * k, 1.0);
}
"""

    const val BLUR_FRAG = """
in vec2 vUv;
out vec4 oColour;
uniform sampler2D uTex;
uniform vec2 uDir;
void main() {
    float w0 = 0.227027, w1 = 0.194594, w2 = 0.121621, w3 = 0.054054, w4 = 0.016216;
    vec3 c = texture(uTex, vUv).rgb * w0;
    c += (texture(uTex, vUv + uDir).rgb + texture(uTex, vUv - uDir).rgb) * w1;
    c += (texture(uTex, vUv + uDir * 2.0).rgb + texture(uTex, vUv - uDir * 2.0).rgb) * w2;
    c += (texture(uTex, vUv + uDir * 3.0).rgb + texture(uTex, vUv - uDir * 3.0).rgb) * w3;
    c += (texture(uTex, vUv + uDir * 4.0).rgb + texture(uTex, vUv - uDir * 4.0).rgb) * w4;
    oColour = vec4(c, 1.0);
}
"""

    /**
     * Final composite: bloom, ACES, vignette, grain and a touch of lateral
     * chromatic aberration.
     *
     * The ACES fit here is Stephen Hill's, with the real input/output matrices
     * rather than the luminance-only approximation — this scene is almost
     * entirely bright specular highlights on brass and glass, which is exactly
     * where the cheap fit oversaturates into orange.
     */
    const val COMPOSITE_FRAG = """
in vec2 vUv;
out vec4 oColour;
uniform sampler2D uHdr;
uniform sampler2D uBloom;
uniform float uExposure;
uniform float uBloomAmount;
uniform float uVignette;
uniform float uGrain;
uniform float uChroma;
uniform float uTime;

const mat3 ACESInput = mat3(
    0.59719, 0.07600, 0.02840,
    0.35458, 0.90834, 0.13383,
    0.04823, 0.01566, 0.83777);
const mat3 ACESOutput = mat3(
     1.60475, -0.10208, -0.00327,
    -0.53108,  1.10813, -0.07276,
    -0.07367, -0.00605,  1.07602);

vec3 RRTAndODTFit(vec3 v) {
    vec3 a = v * (v + 0.0245786) - 0.000090537;
    vec3 b = v * (0.983729 * v + 0.4329510) + 0.238081;
    return a / b;
}

vec3 acesFitted(vec3 c) {
    c = ACESInput * c;
    c = RRTAndODTFit(c);
    c = ACESOutput * c;
    return clamp(c, 0.0, 1.0);
}

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

void main() {
    vec2 uv = vUv;
    vec2 d = uv - 0.5;
    float r2 = dot(d, d);

    vec2 off = d * uChroma * r2;
    vec3 hdr;
    hdr.r = texture(uHdr, uv + off).r;
    hdr.g = texture(uHdr, uv).g;
    hdr.b = texture(uHdr, uv - off).b;

    hdr += texture(uBloom, uv).rgb * uBloomAmount;
    hdr *= uExposure;

    vec3 col = acesFitted(hdr);
    col *= clamp(1.0 - uVignette * r2 * 2.0, 0.0, 1.0);
    col += (hash(uv * 1024.0 + uTime) - 0.5) * uGrain;

    // Linear to sRGB. The default framebuffer is not sRGB-encoded here, so
    // this has to be done by hand or everything comes out washed and pale.
    col = mix(col * 12.92,
              1.055 * pow(max(col, vec3(1e-5)), vec3(1.0 / 2.4)) - 0.055,
              step(vec3(0.0031308), col));
    oColour = vec4(clamp(col, 0.0, 1.0), 1.0);
}
"""
}
