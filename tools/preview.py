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

import moderngl
import numpy as np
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
                 "alpha", "emissive", "centroid")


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


# ---------------------------------------------------------------------- shots

SHOTS = {
    # eye, target, fov
    "hero":      ((2.45, 2.25, 2.70), (0.0, 1.32, 0.0), 52.0),
    "low":       ((1.75, 0.72, 2.15), (0.0, 1.40, 0.0), 54.0),
    "panel":     ((0.35, 1.72, 1.55), (0.05, 1.02, 0.62), 34.0),
    "lever":     ((-0.62, 1.48, 1.20), (-0.30, 1.16, 0.72), 28.0),
    "rotor":     ((1.10, 2.55, 1.10), (0.0, 2.30, 0.0), 46.0),
    "top":       ((0.05, 4.20, 0.05), (0.0, 1.0, 0.0), 50.0),
    "orbit":     ((2.9, 1.75, 0.0), (0.0, 1.25, 0.0), 40.0),
    "wide":      ((3.45, 2.95, 3.55), (0.0, 1.35, 0.0), 66.0),
    "door":      ((0.0, 1.75, 2.2), (0.0, 1.70, 6.4), 66.0),
}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default="console.png")
    ap.add_argument("--shot", default="hero")
    ap.add_argument("--width", type=int, default=1600)
    ap.add_argument("--height", type=int, default=900)
    ap.add_argument("--exposure", type=float, default=1.25)
    ap.add_argument("--samples", type=int, default=2, help="supersampling factor")
    args = ap.parse_args()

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

    parts = load_console(ctx, prog, depth_prog, os.path.join(PREVIEW_DIR, "console.bin"))
    print(f"loaded {len(parts)} parts, {sum(p.count for p in parts)//3} triangles")

    # Shadow map.
    SH = 2048
    shadow_tex = ctx.depth_texture((SH, SH))
    shadow_tex.compare_func = ""
    shadow_tex.repeat_x = False
    shadow_tex.repeat_y = False
    shadow_fbo = ctx.framebuffer(depth_attachment=shadow_tex)

    # HDR target with a velocity attachment, matching the mobile pipeline.
    hdr = ctx.texture((W, H), 4, dtype="f2")
    vel = ctx.texture((W, H), 2, dtype="f2")
    depth = ctx.depth_renderbuffer((W, H))
    fbo = ctx.framebuffer(color_attachments=[hdr, vel], depth_attachment=depth)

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

    eye, target, fov = SHOTS.get(args.shot, SHOTS["hero"])
    view = look_at(eye, target)
    proj = perspective(fov, W / H, 0.05, 120.0)
    viewproj = (proj @ view).astype("f4")

    # --- lighting rig
    # Key: the rotor itself, a bright cyan column at the centre.
    # Fill: warm practicals in the wall alcoves.
    # Rim: a cool source high and behind.
    # The rotor is the key light of the room; everything else is practicals
    # loaded straight out of the room build, so the preview and the game agree.
    lights = [
        (0.0, 2.30, 0.0, 11.0, 6.0, 15.0, 20.0, 1.0),
        (0.0, 1.42, 0.0, 5.5, 3.6, 9.0, 12.0, 1.0),
        (0.0, 3.10, 0.0, 8.0, 2.4, 6.0, 8.0, 1.0),
    ]
    lights_path = os.path.join(PREVIEW_DIR, "lights.txt")
    if os.path.exists(lights_path):
        with open(lights_path) as fh:
            for line in fh:
                v = [float(x) for x in line.split()]
                if len(v) == 8:
                    lights.append((v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7]))
    lights = lights[:24]
    n_lights = len(lights)
    pos_range = np.zeros((24, 4), dtype="f4")
    colours = np.zeros((24, 4), dtype="f4")
    for i, L in enumerate(lights):
        pos_range[i] = (L[0], L[1], L[2], L[3])
        colours[i] = (L[4], L[5], L[6], L[7])

    # Shadow camera looks down the key light direction.
    light_dir = normalise(np.array([-0.40, -0.62, -0.30], dtype="f4"))
    centre = np.array([0.0, 1.4, 0.0], dtype="f4")
    lp = centre - light_dir * 8.0
    lview = look_at(lp, centre)
    lproj = ortho(-5.0, 5.0, -5.0, 5.0, 0.5, 22.0)
    lvp = (lproj @ lview).astype("f4")

    model = np.identity(4, dtype="f4")
    nmat = np.identity(3, dtype="f4")

    # --- shadow pass
    shadow_fbo.use()
    ctx.clear(depth=1.0)
    ctx.enable(moderngl.DEPTH_TEST)
    depth_prog["uViewProj"].write(lvp.T.tobytes())
    depth_prog["uModel"].write(model.T.tobytes())
    for p in parts:
        if p.alpha < 0.9:
            continue
        p.dvao.render()

    # --- main pass
    fbo.use()
    ctx.clear(0.008, 0.010, 0.016, 1.0, depth=1.0)
    ctx.enable(moderngl.DEPTH_TEST)

    shadow_tex.use(0)
    prog["uShadowMap"] = 0
    prog["uViewProj"].write(viewproj.T.tobytes())
    prog["uModel"].write(model.T.tobytes())
    prog["uPrevModelViewProj"].write(viewproj.T.tobytes())
    prog["uNormalMat"].write(nmat.T.tobytes())
    prog["uCameraPos"].value = tuple(eye)
    prog["uLightCount"].value = n_lights
    prog["uLightPosRange"].write(pos_range.tobytes())
    prog["uLightColour"].write(colours.tobytes())
    prog["uLightViewProj"].write(lvp.T.tobytes())
    prog["uShadowTexel"].value = 1.0 / SH
    prog["uShadowStrength"].value = 0.75

    # Environment description — the room lit by its own rotor.
    prog["uEnvRotorColour"].value = (0.30, 0.70, 0.94)
    prog["uEnvRotorIntensity"].value = 1.15
    prog["uEnvWallColour"].value = (0.155, 0.115, 0.072)
    prog["uEnvFloorColour"].value = (0.030, 0.026, 0.022)
    prog["uEnvCeilColour"].value = (0.075, 0.062, 0.048)
    prog["uEnvExposure"].value = 1.0

    def draw(p):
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

    opaque = [p for p in parts if p.alpha >= 0.999]
    trans = [p for p in parts if p.alpha < 0.999]
    for p in opaque:
        draw(p)

    # Transparency: back to front, depth write off.
    ctx.enable(moderngl.BLEND)
    ctx.blend_func = moderngl.SRC_ALPHA, moderngl.ONE_MINUS_SRC_ALPHA
    ctx.depth_mask = False
    eye_np = np.array(eye, dtype="f4")
    trans.sort(key=lambda p: -np.linalg.norm(np.array(p.centroid, dtype="f4") - eye_np))
    for p in trans:
        draw(p)
    ctx.depth_mask = True
    ctx.disable(moderngl.BLEND)

    # --- bloom
    ctx.disable(moderngl.DEPTH_TEST)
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
    post_prog["uBloomAmount"].value = 0.22
    post_prog["uVignette"].value = 0.38
    post_prog["uGrain"].value = 0.005
    post_prog["uChroma"].value = 0.018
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
