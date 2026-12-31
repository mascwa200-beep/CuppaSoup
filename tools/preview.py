#!/usr/bin/env python3
"""
Offline renderer for the TARDIS console.

Loads the geometry and the *actual* game shaders dumped by the JVM tests and
renders them through Mesa on the CPU. This is the feedback loop that makes the
look iterable: no device, no emulator, just a PNG to look at.

    python3 tools/preview.py --out shot.png --shot hero
"""

import argparse
import math
import os
import struct
import sys

os.environ.setdefault("LIBGL_ALWAYS_SOFTWARE", "1")
os.environ.setdefault("EGL_PLATFORM", "surfaceless")
os.environ.setdefault("GALLIUM_DRIVER", "llvmpipe")
os.environ.setdefault("PYOPENGL_PLATFORM", "egl")

import moderngl
import numpy as np
from OpenGL import GL
from PIL import Image

PREVIEW_DIR = os.path.join("app", "build", "preview")


# --------------------------------------------------------------------- maths

def normalise(v):
    n = np.linalg.norm(v)
    return v / n if n > 1e-9 else v


def look_at(eye, target, up=(0.0, 1.0, 0.0)):
    eye = np.array(eye, dtype="f4")
    target = np.array(target, dtype="f4")
    f = normalise(target - eye)
    s = normalise(np.cross(f, np.array(up, dtype="f4")))
    u = np.cross(s, f)
    m = np.identity(4, dtype="f4")
    m[0, :3] = s
    m[1, :3] = u
    m[2, :3] = -f
    m[0, 3] = -np.dot(s, eye)
    m[1, 3] = -np.dot(u, eye)
    m[2, 3] = np.dot(f, eye)
    return m


def perspective(fovy_deg, aspect, near, far):
    f = 1.0 / math.tan(math.radians(fovy_deg) * 0.5)
    m = np.zeros((4, 4), dtype="f4")
    m[0, 0] = f / aspect
    m[1, 1] = f
    m[2, 2] = (far + near) / (near - far)
    m[2, 3] = (2 * far * near) / (near - far)
    m[3, 2] = -1.0
    return m


def ortho(l, r, b, t, n, f):
    m = np.identity(4, dtype="f4")
    m[0, 0] = 2 / (r - l)
    m[1, 1] = 2 / (t - b)
    m[2, 2] = -2 / (f - n)
    m[0, 3] = -(r + l) / (r - l)
    m[1, 3] = -(t + b) / (t - b)
    m[2, 3] = -(f + n) / (f - n)
    return m


# ---------------------------------------------------------------- geometry io

class Part:
    __slots__ = ("group", "matname", "params", "pattern", "vao", "dvao", "count",
                 "alpha", "emissive", "centroid", "model")


def load_console(ctx, prog, depth_prog, path):
    with open(path, "rb") as fh:
        data = fh.read()
    off = 0

    def u32():
        nonlocal off
        v = struct.unpack_from(">I", data, off)[0]
        off += 4
        return v

    def i32():
        nonlocal off
        v = struct.unpack_from(">i", data, off)[0]
        off += 4
        return v

    def f32():
        nonlocal off
        v = struct.unpack_from(">f", data, off)[0]
        off += 4
        return v

    def utf():
        nonlocal off
        n = struct.unpack_from(">H", data, off)[0]
        off += 2
        s = data[off:off + n].decode("utf-8")
        off += n
        return s

    magic = u32()
    assert magic == 0x54445331, f"bad magic {magic:08x}"
    n_parts = u32()
    parts = []
    for _ in range(n_parts):
        p = Part()
        p.group = utf()
        p.matname = utf()
        albedo = [f32(), f32(), f32()]
        metallic = f32(); roughness = f32(); reflectance = f32()
        emissive = [f32(), f32(), f32()]
        alpha = f32(); transmission = f32()
        clearcoat = f32(); ccrough = f32()
        aniso = f32(); nstrength = f32(); tiling = f32()
        pattern = i32()
        vc = u32(); ic = u32()

        pos = np.frombuffer(data, dtype=">f4", count=vc * 3, offset=off).astype("f4"); off += vc * 12
        nrm = np.frombuffer(data, dtype=">f4", count=vc * 3, offset=off).astype("f4"); off += vc * 12
        tan = np.frombuffer(data, dtype=">f4", count=vc * 4, offset=off).astype("f4"); off += vc * 16
        uv = np.frombuffer(data, dtype=">f4", count=vc * 2, offset=off).astype("f4"); off += vc * 8
        idx = np.frombuffer(data, dtype=">u4", count=ic, offset=off).astype("u4"); off += ic * 4

        inter = np.empty(vc * 12, dtype="f4")
        inter[0::12] = pos[0::3]; inter[1::12] = pos[1::3]; inter[2::12] = pos[2::3]
        inter[3::12] = nrm[0::3]; inter[4::12] = nrm[1::3]; inter[5::12] = nrm[2::3]
        inter[6::12] = tan[0::4]; inter[7::12] = tan[1::4]; inter[8::12] = tan[2::4]; inter[9::12] = tan[3::4]
        inter[10::12] = uv[0::2]; inter[11::12] = uv[1::2]

        vbo = ctx.buffer(inter.tobytes())
        ibo = ctx.buffer(idx.tobytes())
        p.vao = ctx.vertex_array(
            prog, [(vbo, "3f 3f 4f 2f", "aPos", "aNormal", "aTangent", "aUv")], ibo
        )
        # A second VAO bound to the depth-only program, for the shadow pass.
        # The depth program only declares aPos, so pad past the rest of the vertex.
        p.dvao = ctx.vertex_array(depth_prog, [(vbo, "3f 36x", "aPos")], ibo)
        p.count = ic
        p.params = dict(
            albedo=albedo, metallic=metallic, roughness=roughness, reflectance=reflectance,
            emissive=emissive, alpha=alpha, clearcoat=clearcoat, ccrough=ccrough,
            aniso=aniso, nstrength=nstrength, tiling=tiling,
        )
        p.pattern = pattern
        p.alpha = alpha
        p.emissive = emissive
        px = pos[0::3]; py = pos[1::3]; pz = pos[2::3]
        p.centroid = (float(px.mean()), float(py.mean()), float(pz.mean()))
        p.model = np.identity(4, dtype="f4")
        parts.append(p)
    return parts


# ------------------------------------------------------------------- shaders

POST_VERT = """
#version 330 core
out vec2 vUv;
void main() {
    vec2 p = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
    vUv = p;
    gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
}
"""

# ACES (Stephen Hill fit) + bloom composite + grain + vignette + CA.
POST_FRAG = """
#version 330 core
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

    // Lateral chromatic aberration, strongest at the corners.
    vec2 off = d * uChroma * r2;
    vec3 hdr;
    hdr.r = texture(uHdr, uv + off).r;
    hdr.g = texture(uHdr, uv).g;
    hdr.b = texture(uHdr, uv - off).b;

    hdr += texture(uBloom, uv).rgb * uBloomAmount;
    hdr *= uExposure;

    vec3 col = acesFitted(hdr);

    float vig = 1.0 - uVignette * r2 * 2.0;
    col *= clamp(vig, 0.0, 1.0);

    float g = hash(uv * 1024.0 + uTime) - 0.5;
    col += g * uGrain;

    // Linear -> sRGB.
    col = mix(col * 12.92, 1.055 * pow(max(col, 1e-5), vec3(1.0 / 2.4)) - 0.055,
              step(0.0031308, col));
    oColour = vec4(clamp(col, 0.0, 1.0), 1.0);
}
"""

BRIGHT_FRAG = """
#version 330 core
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

BLUR_FRAG = """
#version 330 core
in vec2 vUv;
out vec4 oColour;
uniform sampler2D uTex;
uniform vec2 uDir;
void main() {
    // 9-tap Gaussian.
    float w[5] = float[](0.227027, 0.194594, 0.121621, 0.054054, 0.016216);
    vec3 c = texture(uTex, vUv).rgb * w[0];
    for (int i = 1; i < 5; i++) {
        c += texture(uTex, vUv + uDir * float(i)).rgb * w[i];
        c += texture(uTex, vUv - uDir * float(i)).rgb * w[i];
    }
    oColour = vec4(c, 1.0);
}
"""


def read_shader(name):
    with open(os.path.join(PREVIEW_DIR, name), "r") as fh:
        return fh.read()


# --------------------------------------------------------------------- portal

class Portal:
    """The offline twin of render/Portal.kt.

    Same construction, same convention: the normal is the direction of travel
    *through* the doorway. It is rebuilt here from the dumped numbers rather
    than hand-typed, so the preview cannot quietly disagree with the game about
    where the doorway is.
    """

    def __init__(self, name, pos, normal, w, h):
        self.name = name
        self.position = np.array(pos, dtype="f4")
        self.normal = normalise(np.array(normal, dtype="f4"))
        self.width = w
        self.height = h
        f = self.normal
        up = np.array([0.0, 1.0, 0.0], dtype="f4")
        r = normalise(np.cross(up, f))
        u = normalise(np.cross(f, r))
        b = np.identity(4, dtype="f4")
        b[:3, 0] = r
        b[:3, 1] = u
        b[:3, 2] = f
        b[:3, 3] = self.position
        self.basis = b
        self.inv = np.linalg.inv(b).astype("f4")
        self.linked = None

    def link(self, other):
        self.linked = other
        other.linked = self

    def transform(self):
        """Change of basis from this portal's space into its partner's."""
        return (self.linked.basis @ self.inv).astype("f4")

    def corners(self):
        hw, hh = self.width * 0.5, self.height * 0.5
        local = [(-hw, -hh), (hw, -hh), (hw, hh), (-hw, hh)]
        out = []
        for x, y in local:
            p = self.basis @ np.array([x, y, 0.0, 1.0], dtype="f4")
            out.append(p[:3])
        return out


def oblique_near_clip(proj, view, plane_point, plane_normal):
    """Lengyel's oblique near-plane clip, in numpy row-major.

    Folds the projection's near plane onto the portal so nothing between the
    virtual camera and the far doorway can be shaded. Index mapping mirrors
    Portal.applyObliqueNearClip; the Kotlin side is column-major, so its m[2]
    is this proj[2, 0].
    """
    n = normalise((view[:3, :3] @ plane_normal).astype("f4"))
    p = (view @ np.array([*plane_point, 1.0], dtype="f4"))[:3]
    d = -float(np.dot(n, p))
    c = np.array([n[0], n[1], n[2], d], dtype="f4")
    if c[2] > 0.0:
        c = -c
    q = np.array([
        (math.copysign(1.0, c[0]) - proj[0, 2]) / proj[0, 0],
        (math.copysign(1.0, c[1]) - proj[1, 2]) / proj[1, 1],
        -1.0,
        (1.0 + proj[2, 2]) / proj[2, 3],
    ], dtype="f4")
    dot = float(np.dot(c, q))
    if abs(dot) < 1e-9:
        return proj
    s = 2.0 / dot
    out = proj.copy()
    out[2, 0] = c[0] * s
    out[2, 1] = c[1] * s
    out[2, 2] = c[2] * s + 1.0
    out[2, 3] = c[3] * s
    return out.astype("f4")


def load_portals(name="portal.txt"):
    path = os.path.join(PREVIEW_DIR, name)
    if not os.path.exists(path):
        return None, None
    ends = []
    with open(path) as fh:
        for line in fh:
            f = line.split()
            if len(f) != 9:
                continue
            ends.append(Portal(f[0], [float(x) for x in f[1:4]],
                               [float(x) for x in f[4:7]], float(f[7]), float(f[8])))
    if len(ends) != 2:
        return None, None
    ends[0].link(ends[1])
    return ends[0], ends[1]


# ---------------------------------------------------------------------- space

class Space:
    """One of the two places, with its own lights, ambient and shadow camera."""

    def __init__(self, name, clear, env, near, far, shadow_centre, shadow_extent,
                 shadow_dist, sun):
        self.name = name
        self.clear = clear
        self.env = env
        self.near = near
        self.far = far
        self.shadow_centre = np.array(shadow_centre, dtype="f4")
        self.shadow_extent = shadow_extent
        self.shadow_dist = shadow_dist
        self.sun = normalise(np.array(sun, dtype="f4"))
        self.opaque = []
        self.trans = []
        self.lights = []
        self.portal = None

    def packed_lights(self):
        pos_range = np.zeros((24, 4), dtype="f4")
        colours = np.zeros((24, 4), dtype="f4")
        for i, L in enumerate(self.lights[:24]):
            pos_range[i] = (L[0], L[1], L[2], L[3])
            colours[i] = (L[4], L[5], L[6], L[7])
        return pos_range, colours, min(len(self.lights), 24)

    def shadow_vp(self):
        lp = self.shadow_centre - self.sun * self.shadow_dist
        lview = look_at(lp, self.shadow_centre)
        e = self.shadow_extent
        lproj = ortho(-e, e, -e, e, 0.5, self.shadow_dist * 2.0 + e)
        return (lproj @ lview).astype("f4")


def rotate_y(a):
    c, sn = math.cos(a), math.sin(a)
    m = np.identity(4, dtype="f4")
    m[0, 0] = c; m[0, 2] = sn; m[2, 0] = -sn; m[2, 2] = c
    return m


def leaf_models(open_amount, name="doors.txt"):
    """Hinge transforms for the two door leaves, matching PoliceBoxModel."""
    out = {}
    path = os.path.join(PREVIEW_DIR, name)
    if not os.path.exists(path):
        return out
    with open(path) as fh:
        for line in fh:
            f = line.split()
            if len(f) != 6:
                continue
            name, hx, hy, hz, sign, swing = f[0], *[float(x) for x in f[1:]]
            t = np.identity(4, dtype="f4"); t[:3, 3] = (hx, hy, hz)
            ti = np.identity(4, dtype="f4"); ti[:3, 3] = (-hx, -hy, -hz)
            out[name] = (t @ rotate_y(sign * open_amount * swing) @ ti).astype("f4")
    return out


def read_lights(name):
    out = []
    path = os.path.join(PREVIEW_DIR, name)
    if not os.path.exists(path):
        return out
    with open(path) as fh:
        for line in fh:
            v = [float(x) for x in line.split()]
            if len(v) == 8:
                out.append(tuple(v))
    return out


# ---------------------------------------------------------------------- shots

# eye, target, fov, space
SHOTS = {
    "hero":      ((2.45, 2.25, 2.70), (0.0, 1.32, 0.0), 52.0, "interior"),
    "low":       ((1.75, 0.72, 2.15), (0.0, 1.40, 0.0), 54.0, "interior"),
    "panel":     ((0.35, 1.72, 1.55), (0.05, 1.02, 0.62), 34.0, "interior"),
    "lever":     ((-0.62, 1.48, 1.20), (-0.30, 1.16, 0.72), 28.0, "interior"),
    "rotor":     ((1.10, 2.55, 1.10), (0.0, 2.30, 0.0), 46.0, "interior"),
    "top":       ((0.05, 4.20, 0.05), (0.0, 1.0, 0.0), 50.0, "interior"),
    "orbit":     ((2.9, 1.75, 0.0), (0.0, 1.25, 0.0), 40.0, "interior"),
    "wide":      ((3.45, 2.95, 3.55), (0.0, 1.35, 0.0), 66.0, "interior"),
    "door":      ((0.0, 1.75, 2.2), (0.0, 1.70, 6.4), 66.0, "interior"),

    # Straight down the doorway from inside: the shot the whole phase is for.
    "portal":    ((0.0, 1.55, 3.4), (0.0, 1.10, 6.7), 55.0, "interior"),
    # Raking light across the door face — the shot that shows whether the
    # panelling has real depth or is drawn on.
    "boxrake":   ((1.55, 1.30, -417.9), (0.0, 1.25, -419.6), 34.0, "exterior"),
    "boxlow":    ((0.9, 0.42, -417.2), (0.0, 1.30, -419.7), 52.0, "exterior"),
    # The Doctor at the console: the shot step 9 exists for.
    "doctor":    ((1.85, 1.62, -2.35), (0.05, 1.05, -1.05), 42.0, "interior"),
    "doctor_wide": ((2.9, 2.05, -3.3), (0.0, 1.15, -0.9), 46.0, "interior"),
    "doctor_legs": ((1.30, 0.72, -2.30), (0.0, 0.45, -1.30), 40.0, "interior"),
    # Off to one side, to catch a seam at a grazing angle if there is one.
    "portal_off": ((1.9, 1.60, 3.9), (0.0, 1.05, 6.7), 52.0, "interior"),
    # Right at the threshold.
    "threshold": ((0.0, 1.45, 5.75), (0.0, 1.20, 6.9), 70.0, "interior"),

    # And from the other side: the box in its landscape, doors open.
    "outside":   ((3.6, 1.9, -414.6), (0.0, 1.5, -420.0), 46.0, "exterior"),
    # Square on to the doors, doors shut: the shot that judges the joinery.
    "boxface":   ((0.0, 1.55, -415.9), (0.0, 1.55, -420.0), 42.0, "exterior"),
    # Close on the sign band, to read the lettering at the size it will be seen.
    "boxsign":   ((0.0, 2.42, -417.5), (0.0, 2.32, -420.0), 26.0, "exterior"),
    # Close on the left door: telephone notice, handle, window.
    "boxdoor2":  ((-0.55, 1.35, -417.4), (-0.30, 1.25, -420.0), 30.0, "exterior"),
    # Close on the right door: St John badge and lock.
    "boxbadge":  ((0.55, 1.35, -417.4), (0.30, 1.25, -420.0), 30.0, "exterior"),
    # Three-quarter, to judge the roof stack and lamp against the sky.
    "boxtop":    ((2.2, 3.3, -417.4), (0.0, 2.55, -420.0), 40.0, "exterior"),
    "boxdoor":   ((0.0, 1.30, -417.6), (0.0, 1.05, -420.0), 55.0, "exterior"),
    "landscape": ((14.0, 6.5, -404.0), (0.0, 1.6, -420.0), 44.0, "exterior"),
}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default="console.png")
    ap.add_argument("--shot", default="hero")
    ap.add_argument("--width", type=int, default=1600)
    ap.add_argument("--height", type=int, default=900)
    ap.add_argument("--exposure", type=float, default=1.25)
    ap.add_argument("--samples", type=int, default=2, help="supersampling factor")
    ap.add_argument("--doors", type=float, default=1.0, help="0 shut, 1 open")
    ap.add_argument("--no-portal", action="store_true")
    ap.add_argument("--set", default="console",
                    help="which dump to load: 'console' (the game scene) or 'planbox' "
                         "(the police box rebuilt from the measured plans, exterior only)")
    ap.add_argument("--eye", help="camera position x,y,z, overriding the shot")
    ap.add_argument("--target", help="look-at point x,y,z, overriding the shot")
    ap.add_argument("--fov", type=float, help="vertical field of view in degrees")
    ap.add_argument("--space", choices=["interior", "exterior"], help="which space the camera is in")
    ap.add_argument("--ortho", type=float, default=0.0,
                    help="orthographic view this many metres tall instead of a perspective one; "
                         "for laying an elevation over a drawing")
    ap.add_argument("--flat", action="store_true",
                    help="no vignette, grain, bloom or chromatic aberration: a measuring render")
    args = ap.parse_args()

    names = {
        "console": ("console.bin", "doors.txt", "portal.txt", "lights_exterior.txt"),
        "planbox": ("planbox.bin", "planbox_doors.txt", "planbox_portal.txt", "planbox_lights.txt"),
    }[args.set]

    ss = max(1, args.samples)
    W, H = args.width * ss, args.height * ss

    ctx = moderngl.create_context(standalone=True, backend="egl", require=330)
    ctx.enable(moderngl.DEPTH_TEST)

    prog = ctx.program(
        vertex_shader=read_shader("pbr.vert.gl"),
        fragment_shader=read_shader("pbr.frag.gl"),
    )
    depth_prog = ctx.program(
        vertex_shader="""
#version 330 core
layout(location=0) in vec3 aPos;
uniform mat4 uModel; uniform mat4 uViewProj;
void main(){ gl_Position = uViewProj * uModel * vec4(aPos,1.0); }
""",
        fragment_shader="#version 330 core\nvoid main(){}\n",
    )
    # Fullscreen triangle pinned to the far plane, for resetting depth inside
    # the portal mask. Same shader as the game's FAR_DEPTH pair.
    far_depth_prog = ctx.program(
        vertex_shader="""
#version 330 core
void main(){
    vec2 p = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
    gl_Position = vec4(p * 2.0 - 1.0, 1.0, 1.0);
}
""",
        fragment_shader="#version 330 core\nvoid main(){}\n",
    )
    far_depth_vao = ctx.vertex_array(far_depth_prog, [])

    parts = load_console(ctx, prog, depth_prog, os.path.join(PREVIEW_DIR, names[0]))
    print(f"loaded {len(parts)} parts, {sum(p.count for p in parts)//3} triangles")

    # --- the two spaces
    interior = Space(
        "interior", (0.006, 0.008, 0.013),
        dict(key=(0.30, 0.70, 0.94), key_i=1.15, wall=(0.155, 0.115, 0.072),
             floor=(0.030, 0.026, 0.022), ceil=(0.075, 0.062, 0.048)),
        0.05, 90.0, (0.0, 1.4, 0.0), 5.0, 8.0, (-0.40, -0.62, -0.30),
    )
    exterior = Space(
        "exterior", (1.10, 1.28, 1.60),
        dict(key=(0.70, 0.82, 1.05), key_i=1.0, wall=(0.72, 0.74, 0.80),
             floor=(0.30, 0.27, 0.22), ceil=(0.95, 1.05, 1.30)),
        0.05, 900.0, (0.0, 1.3, -420.0), 6.5, 14.0, (-0.42, -0.58, -0.34),
    )
    leaves = leaf_models(args.doors, names[1])
    leaf_parts = []
    for p in parts:
        if p.group in leaves:
            p.model = leaves[p.group]
            leaf_parts.append(p)
            continue
        s = exterior if p.group.startswith("ext:") else interior
        (s.opaque if p.alpha >= 0.999 else s.trans).append(p)

    interior.lights = [
        (0.0, 2.30, 0.0, 11.0, 6.0, 15.0, 20.0, 1.0),
        (0.0, 1.42, 0.0, 5.5, 3.6, 9.0, 12.0, 1.0),
        (0.0, 3.10, 0.0, 8.0, 2.4, 6.0, 8.0, 1.0),
    ] + read_lights("lights.txt")
    exterior.lights = read_lights(names[3])

    inside_portal, outside_portal = load_portals(names[2])
    interior.portal = inside_portal
    exterior.portal = outside_portal
    print(f"interior: {len(interior.opaque)}+{len(interior.trans)} parts, "
          f"{len(interior.lights)} lights; exterior: "
          f"{len(exterior.opaque)}+{len(exterior.trans)} parts, {len(exterior.lights)} lights")

    # --- targets
    SH = 2048
    shadow_tex = ctx.depth_texture((SH, SH))
    shadow_tex.compare_func = ""
    shadow_tex.repeat_x = False
    shadow_tex.repeat_y = False
    shadow_fbo = ctx.framebuffer(depth_attachment=shadow_tex)

    hdr = ctx.texture((W, H), 4, dtype="f2")
    vel = ctx.texture((W, H), 2, dtype="f2")
    fbo = ctx.framebuffer(color_attachments=[hdr, vel])
    # moderngl has no packed depth-stencil, and the portal needs one. Attach it
    # by hand — the same GL_DEPTH24_STENCIL8 the game asks GlTarget for.
    GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, fbo.glo)
    ds_rb = GL.glGenRenderbuffers(1)
    GL.glBindRenderbuffer(GL.GL_RENDERBUFFER, ds_rb)
    GL.glRenderbufferStorage(GL.GL_RENDERBUFFER, GL.GL_DEPTH24_STENCIL8, W, H)
    GL.glFramebufferRenderbuffer(GL.GL_FRAMEBUFFER, GL.GL_DEPTH_STENCIL_ATTACHMENT,
                                 GL.GL_RENDERBUFFER, ds_rb)
    assert GL.glCheckFramebufferStatus(GL.GL_FRAMEBUFFER) == GL.GL_FRAMEBUFFER_COMPLETE, \
        "depth-stencil framebuffer incomplete"

    bw, bh = W // 2, H // 2
    bright = ctx.texture((bw, bh), 4, dtype="f2")
    blur_a = ctx.texture((bw, bh), 4, dtype="f2")
    blur_b = ctx.texture((bw, bh), 4, dtype="f2")
    for t in (bright, blur_a, blur_b):
        t.repeat_x = False
        t.repeat_y = False
    bright_fbo = ctx.framebuffer([bright])
    blur_a_fbo = ctx.framebuffer([blur_a])
    blur_b_fbo = ctx.framebuffer([blur_b])

    out_tex = ctx.texture((W, H), 4)
    out_fbo = ctx.framebuffer([out_tex])

    bright_prog = ctx.program(vertex_shader=POST_VERT, fragment_shader=BRIGHT_FRAG)
    blur_prog = ctx.program(vertex_shader=POST_VERT, fragment_shader=BLUR_FRAG)
    post_prog = ctx.program(vertex_shader=POST_VERT, fragment_shader=POST_FRAG)
    quad = ctx.vertex_array(post_prog, [])
    quad_bright = ctx.vertex_array(bright_prog, [])
    quad_blur = ctx.vertex_array(blur_prog, [])

    # The door leaves sit on the portal itself, so they belong to whichever
    # space the camera is standing in — lit by that world, never seen through
    # the doorway from the far side. Mirrors what SceneRenderer does.
    shot = list(SHOTS.get(args.shot, SHOTS["hero"]))
    if args.eye:
        shot[0] = tuple(float(v) for v in args.eye.split(","))
    if args.target:
        shot[1] = tuple(float(v) for v in args.target.split(","))
    if args.fov:
        shot[2] = args.fov
    if args.space:
        shot[3] = args.space
    shot_space = shot[3]
    if leaf_parts:
        home = exterior if shot_space == "exterior" else interior
        if shot_space == "exterior" and inside_portal is not None:
            t = inside_portal.transform()
            for p in leaf_parts:
                p.model = (t @ p.model).astype("f4")
        for p in leaf_parts:
            (home.opaque if p.alpha >= 0.999 else home.trans).append(p)

    eye, target, fov, space_name = shot
    current = interior if space_name == "interior" else exterior
    far_space = exterior if current is interior else interior

    eye_np = np.array(eye, dtype="f4")
    view = look_at(eye, target)
    if args.ortho > 0.0:
        hh = args.ortho * 0.5
        hw = hh * W / H
        proj = ortho(-hw, hw, -hh, hh, 0.05, 200.0)
    else:
        proj = perspective(fov, W / H, current.near, current.far)
    viewproj = (proj @ view).astype("f4")

    model = np.identity(4, dtype="f4")
    nmat = np.identity(3, dtype="f4")

    # --- the aperture quad, for the stencil mask
    aperture_vao = None
    if current.portal is not None:
        c = current.portal.corners()
        verts = np.array([
            *c[0], *c[1], *c[2],
            *c[0], *c[2], *c[3],
        ], dtype="f4")
        aperture_vao = ctx.vertex_array(
            depth_prog, [(ctx.buffer(verts.tobytes()), "3f", "aPos")]
        )

    def render_shadow(space):
        shadow_fbo.use()
        GL.glViewport(0, 0, SH, SH)
        GL.glDisable(GL.GL_STENCIL_TEST)
        GL.glDepthMask(True)
        GL.glEnable(GL.GL_DEPTH_TEST)
        GL.glClear(GL.GL_DEPTH_BUFFER_BIT)
        GL.glEnable(GL.GL_CULL_FACE)
        GL.glCullFace(GL.GL_FRONT)
        depth_prog["uViewProj"].write(space.shadow_vp().T.tobytes())
        for p in space.opaque:
            depth_prog["uModel"].write(p.model.T.tobytes())
            p.dvao.render()
        GL.glCullFace(GL.GL_BACK)

    def begin_space(space, vp, eye_pos):
        shadow_tex.use(0)
        prog["uShadowMap"] = 0
        prog["uViewProj"].write(vp.T.tobytes())
        prog["uModel"].write(model.T.tobytes())
        prog["uPrevModelViewProj"].write(vp.T.tobytes())
        prog["uNormalMat"].write(nmat.T.tobytes())
        prog["uCameraPos"].value = tuple(float(x) for x in eye_pos)
        pr, cl, n = space.packed_lights()
        prog["uLightCount"].value = n
        prog["uLightPosRange"].write(pr.tobytes())
        prog["uLightColour"].write(cl.tobytes())
        prog["uLightViewProj"].write(space.shadow_vp().T.tobytes())
        prog["uShadowTexel"].value = 1.0 / SH
        prog["uShadowStrength"].value = 0.75
        e = space.env
        prog["uEnvRotorColour"].value = e["key"]
        prog["uEnvRotorIntensity"].value = e["key_i"]
        prog["uEnvWallColour"].value = e["wall"]
        prog["uEnvFloorColour"].value = e["floor"]
        prog["uEnvCeilColour"].value = e["ceil"]
        prog["uEnvExposure"].value = 1.0

    def draw(p):
        prog["uModel"].write(p.model.T.tobytes())
        prog["uNormalMat"].write(np.linalg.inv(p.model[:3, :3]).astype("f4").tobytes())
        prog["uAlbedo"].value = tuple(p.params["albedo"])
        prog["uMetallic"].value = p.params["metallic"]
        prog["uRoughness"].value = p.params["roughness"]
        prog["uReflectance"].value = p.params["reflectance"]
        prog["uEmissive"].value = tuple(p.params["emissive"])
        prog["uAlpha"].value = p.params["alpha"]
        prog["uClearCoat"].value = p.params["clearcoat"]
        prog["uClearCoatRough"].value = p.params["ccrough"]
        prog["uAnisotropy"].value = p.params["aniso"]
        prog["uNormalStrength"].value = p.params["nstrength"]
        prog["uTiling"].value = p.params["tiling"]
        prog["uPattern"].value = p.pattern
        p.vao.render()

    def draw_space(space, eye_pos):
        for p in space.opaque:
            draw(p)
        ctx.enable(moderngl.BLEND)
        ctx.blend_func = moderngl.SRC_ALPHA, moderngl.ONE_MINUS_SRC_ALPHA
        GL.glDepthMask(False)
        ep = np.array(eye_pos, dtype="f4")
        for p in sorted(space.trans,
                        key=lambda q: -float(np.linalg.norm(np.array(q.centroid, dtype="f4") - ep))):
            draw(p)
        GL.glDepthMask(True)
        ctx.disable(moderngl.BLEND)

    # --- near space
    render_shadow(current)

    fbo.use()
    GL.glViewport(0, 0, W, H)
    GL.glClearColor(*current.clear, 1.0)
    GL.glClearDepth(1.0)
    GL.glClearStencil(0)
    GL.glDisable(GL.GL_STENCIL_TEST)
    GL.glDepthMask(True)
    GL.glEnable(GL.GL_DEPTH_TEST)
    GL.glClear(GL.GL_COLOR_BUFFER_BIT | GL.GL_DEPTH_BUFFER_BIT | GL.GL_STENCIL_BUFFER_BIT)
    begin_space(current, viewproj, eye_np)
    draw_space(current, eye_np)

    # --- portal pass
    near_portal = current.portal
    far_portal = near_portal.linked if near_portal is not None else None
    if near_portal is not None and far_portal is not None and not args.no_portal and args.doors > 0.02:
        # 1. Mask the aperture, depth-tested so the doorway is only unmasked
        #    where it is genuinely visible.
        GL.glEnable(GL.GL_STENCIL_TEST)
        GL.glStencilFunc(GL.GL_ALWAYS, 1, 0xFF)
        GL.glStencilOp(GL.GL_KEEP, GL.GL_KEEP, GL.GL_REPLACE)
        GL.glStencilMask(0xFF)
        GL.glColorMask(False, False, False, False)
        GL.glDepthMask(False)
        GL.glDisable(GL.GL_CULL_FACE)
        depth_prog["uViewProj"].write(viewproj.T.tobytes())
        depth_prog["uModel"].write(model.T.tobytes())
        aperture_vao.render()
        GL.glEnable(GL.GL_CULL_FACE)
        GL.glColorMask(True, True, True, True)

        # 2. Push depth inside the mask back to infinity.
        GL.glStencilFunc(GL.GL_EQUAL, 1, 0xFF)
        GL.glStencilMask(0x00)
        GL.glDepthMask(True)
        GL.glDepthFunc(GL.GL_ALWAYS)
        far_depth_vao.render(moderngl.TRIANGLES, 3)
        GL.glDepthFunc(GL.GL_LESS)

        # 3. The far space, from the virtual camera.
        t = near_portal.transform()
        pview = (view @ np.linalg.inv(t)).astype("f4")
        pproj = perspective(fov, W / H, far_space.near, far_space.far)
        pproj = oblique_near_clip(pproj, pview, far_portal.position, far_portal.normal)
        pvp = (pproj @ pview).astype("f4")
        veye = (t @ np.array([*eye, 1.0], dtype="f4"))[:3]

        render_shadow(far_space)

        fbo.use()
        GL.glViewport(0, 0, W, H)
        GL.glEnable(GL.GL_STENCIL_TEST)
        GL.glStencilFunc(GL.GL_EQUAL, 1, 0xFF)
        GL.glStencilMask(0x00)
        GL.glEnable(GL.GL_DEPTH_TEST)
        GL.glDepthMask(True)
        begin_space(far_space, pvp, veye)
        draw_space(far_space, veye)

        GL.glDisable(GL.GL_STENCIL_TEST)
        GL.glStencilMask(0xFF)
        print(f"portal: {current.name} -> {far_space.name}, virtual eye "
              f"({veye[0]:.2f}, {veye[1]:.2f}, {veye[2]:.2f})")

    # --- bloom
    GL.glDisable(GL.GL_DEPTH_TEST)
    GL.glDisable(GL.GL_STENCIL_TEST)
    bright_fbo.use()
    hdr.use(0)
    bright_prog["uTex"] = 0
    bright_prog["uThreshold"].value = 1.6
    quad_bright.render(moderngl.TRIANGLES, 3)

    src = bright
    for radius in (1.0, 2.0, 3.5):
        blur_a_fbo.use()
        src.use(0)
        blur_prog["uTex"] = 0
        blur_prog["uDir"].value = (radius / bw, 0.0)
        quad_blur.render(moderngl.TRIANGLES, 3)
        blur_b_fbo.use()
        blur_a.use(0)
        blur_prog["uDir"].value = (0.0, radius / bh)
        quad_blur.render(moderngl.TRIANGLES, 3)
        src = blur_b

    # --- composite
    out_fbo.use()
    hdr.use(0)
    src.use(1)
    post_prog["uHdr"] = 0
    post_prog["uBloom"] = 1
    post_prog["uExposure"].value = args.exposure
    post_prog["uBloomAmount"].value = 0.0 if args.flat else 0.22
    post_prog["uVignette"].value = 0.0 if args.flat else 0.38
    post_prog["uGrain"].value = 0.0 if args.flat else 0.005
    post_prog["uChroma"].value = 0.0 if args.flat else 0.018
    post_prog["uTime"].value = 0.0
    quad.render(moderngl.TRIANGLES, 3)

    raw = out_fbo.read(components=3, alignment=1)
    img = Image.frombytes("RGB", (W, H), raw).transpose(Image.FLIP_TOP_BOTTOM)
    if ss > 1:
        img = img.resize((args.width, args.height), Image.LANCZOS)
    img.save(args.out)
    print("wrote", args.out)


if __name__ == "__main__":
    main()
