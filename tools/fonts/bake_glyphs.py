#!/usr/bin/env python3
"""
Bakes glyph outlines from open-licensed typefaces into triangles the game can
draw, and writes them out as Kotlin.

The game ships no font files and draws no text through Android: every letter on
the police box is geometry, like the rest of it. This turns a typeface's real
outlines into that geometry once, at author time, so the signs carry proper
letterforms rather than ones improvised out of rectangles.

    python3 tools/fonts/bake_glyphs.py

Needs fontTools and mapbox_earcut (pip), and the typefaces installed from the
distribution's packages (fonts-cabin, fonts-liberation). Each face is used
under the SIL Open Font License; see licenses/.

For each character the output holds its advance and a triangle list, with
coordinates scaled so that the capital height is 1.
"""
import os
import sys

import numpy as np
import mapbox_earcut as earcut
from fontTools.pens.recordingPen import DecomposingRecordingPen
from fontTools.ttLib import TTFont

FACES = [
    # name in Kotlin, font file
    ("SANS_BOLD", "/usr/share/fonts/opentype/cabin/Cabin-Bold.otf"),
    ("SERIF", "/usr/share/fonts/truetype/liberation/LiberationSerif-Regular.ttf"),
]
CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789&.,-':!?/()"
OUT = os.path.join("app", "src", "main", "java", "com", "cuppasoup", "tardis", "world", "GlyphTables.kt")

# Curves are flattened until no chord strays further than this from its arc,
# as a fraction of the capital height. On a 72 mm capital that is 0.15 mm.
TOLERANCE = 0.002
# Coordinates are stored as integers in units of 1/QUANT of the capital height.
QUANT = 4000


def flatten_quad(p0, p1, p2, tol, out):
    # Subdivide on flatness.
    d = abs((p0[0] - 2 * p1[0] + p2[0])) + abs((p0[1] - 2 * p1[1] + p2[1]))
    n = max(1, int(np.ceil(np.sqrt(d / (4 * tol)))))
    for i in range(1, n + 1):
        t = i / n
        a = (1 - t) ** 2; b = 2 * t * (1 - t); c = t * t
        out.append((a * p0[0] + b * p1[0] + c * p2[0], a * p0[1] + b * p1[1] + c * p2[1]))


def flatten_cubic(p0, p1, p2, p3, tol, out):
    d = max(abs(p0[0] - 2 * p1[0] + p2[0]) + abs(p0[1] - 2 * p1[1] + p2[1]),
            abs(p1[0] - 2 * p2[0] + p3[0]) + abs(p1[1] - 2 * p2[1] + p3[1]))
    n = max(1, int(np.ceil(np.sqrt(3 * d / (4 * tol)))))
    for i in range(1, n + 1):
        t = i / n
        a = (1 - t) ** 3; b = 3 * t * (1 - t) ** 2; c = 3 * t * t * (1 - t); e = t ** 3
        out.append((a * p0[0] + b * p1[0] + c * p2[0] + e * p3[0],
                    a * p0[1] + b * p1[1] + c * p2[1] + e * p3[1]))


def contours_of(font, glyph_name, scale):
    glyph_set = font.getGlyphSet()
    pen = DecomposingRecordingPen(glyph_set)
    glyph_set[glyph_name].draw(pen)
    tol = TOLERANCE / scale
    contours, cur, start = [], [], None
    for op, args in pen.value:
        if op == "moveTo":
            if cur: contours.append(cur)
            cur = [args[0]]; start = args[0]
        elif op == "lineTo":
            cur.append(args[0])
        elif op == "qCurveTo":
            pts = list(args)
            # TrueType: a run of off-curve points with implied on-curve midpoints.
            p0 = cur[-1]
            for i in range(len(pts) - 1):
                c = pts[i]
                if i < len(pts) - 2:
                    nxt = ((c[0] + pts[i + 1][0]) / 2, (c[1] + pts[i + 1][1]) / 2)
                else:
                    nxt = pts[-1]
                flatten_quad(p0, c, nxt, tol, cur)
                p0 = nxt
        elif op == "curveTo":
            flatten_cubic(cur[-1], args[0], args[1], args[2], tol, cur)
        elif op in ("closePath", "endPath"):
            if cur:
                if len(cur) > 1 and abs(cur[0][0] - cur[-1][0]) < 1e-6 and abs(cur[0][1] - cur[-1][1]) < 1e-6:
                    cur.pop()
                contours.append(cur)
            cur = []
    if cur: contours.append(cur)
    return [[(x * scale, y * scale) for x, y in c] for c in contours if len(c) >= 3]


def area(c):
    s = 0.0
    for i in range(len(c)):
        x0, y0 = c[i]; x1, y1 = c[(i + 1) % len(c)]
        s += x0 * y1 - x1 * y0
    return s * 0.5


def inside(pt, c):
    x, y = pt; hit = False
    for i in range(len(c)):
        x0, y0 = c[i]; x1, y1 = c[(i + 1) % len(c)]
        if (y0 > y) != (y1 > y) and x < (x1 - x0) * (y - y0) / (y1 - y0) + x0:
            hit = not hit
    return hit


def triangulate(contours):
    """Outer contours with the holes that sit in them; returns (vertices, indices)."""
    # A contour is a hole when it lies inside an odd number of the others.
    depth = []
    for i, c in enumerate(contours):
        d = sum(1 for k, o in enumerate(contours) if k != i and inside(c[0], o))
        depth.append(d)
    verts, tris = [], []
    for i, c in enumerate(contours):
        if depth[i] % 2 == 1:
            continue
        holes = [contours[k] for k in range(len(contours))
                 if depth[k] == depth[i] + 1 and inside(contours[k][0], c)]
        ring = list(c)
        if area(ring) < 0: ring.reverse()
        pts = list(ring); ends = [len(ring)]
        for h in holes:
            hh = list(h)
            if area(hh) > 0: hh.reverse()
            pts += hh; ends.append(len(pts))
        arr = np.array(pts, dtype=np.float64).reshape(-1, 2)
        idx = earcut.triangulate_float64(arr, np.array(ends, dtype=np.uint32))
        base = len(verts)
        verts += pts
        # Every triangle counter-clockwise with y up, so the game can take the
        # facing from the winding; slivers with no area are dropped.
        for t in range(0, len(idx), 3):
            a, b, c = int(idx[t]), int(idx[t + 1]), int(idx[t + 2])
            ax, ay = pts[a]; bx, by = pts[b]; cx, cy = pts[c]
            z = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax)
            if abs(z) < 1e-9:
                continue
            if z < 0:
                b, c = c, b
            tris += [base + a, base + b, base + c]
    return verts, tris


def b36(n):
    n = int(n)
    if n == 0: return "0"
    neg = n < 0; n = abs(n); s = ""
    while n:
        s = "0123456789abcdefghijklmnopqrstuvwxyz"[n % 36] + s; n //= 36
    return ("-" if neg else "") + s


def bake(face_name, path):
    font = TTFont(path)
    cmap = font.getBestCmap()
    cap = None
    if "OS/2" in font and getattr(font["OS/2"], "sCapHeight", 0):
        cap = font["OS/2"].sCapHeight
    if not cap:
        # Measure a flat-topped capital.
        cs = contours_of(font, cmap[ord("H")], 1.0)
        cap = max(y for c in cs for _, y in c)
    scale = 1.0 / cap
    hmtx = font["hmtx"]
    rows = {}
    for ch in CHARS + " ":
        if ord(ch) not in cmap:
            continue
        g = cmap[ord(ch)]
        adv = hmtx[g][0] * scale
        if ch == " ":
            rows[ch] = (adv, [], [])
            continue
        verts, tris = triangulate(contours_of(font, g, scale))
        rows[ch] = (adv, verts, tris)
    # Pair kerning for capitals, where the face has it in a plain kern table.
    return rows


def encode(adv, verts, tris):
    parts = [b36(round(adv * QUANT)), b36(len(verts))]
    parts += [b36(round(v * QUANT)) for p in verts for v in p]
    parts += [b36(t) for t in tris]
    return " ".join(parts)


def main():
    lines = []
    lines.append("package com.cuppasoup.tardis.world")
    lines.append("")
    lines.append("/**")
    lines.append(" * Letterforms, as triangles.")
    lines.append(" *")
    lines.append(" * GENERATED by tools/fonts/bake_glyphs.py from the outlines of open-licensed")
    lines.append(" * typefaces. Do not edit by hand: change the script and run it again.")
    lines.append(" *")
    lines.append(" * SANS_BOLD is derived from Cabin Bold, copyright the Cabin Project Authors;")
    lines.append(" * SERIF from Liberation Serif, copyright Red Hat and Google. Both are used")
    lines.append(" * under the SIL Open Font License 1.1, reproduced in licenses/. The tables")
    lines.append(" * remain under that licence.")
    lines.append(" *")
    lines.append(" * One string per character: advance, vertex count, the vertices as x y")
    lines.append(f" * pairs, then triangle indices. Numbers are base 36; lengths are in units of")
    lines.append(f" * 1/{QUANT} of the capital height, so a capital is exactly {QUANT} tall.")
    lines.append(" */")
    lines.append("internal object GlyphTables {")
    lines.append("")
    lines.append(f"    const val UNITS_PER_CAP = {QUANT}")
    total_tris = 0
    for face_name, path in FACES:
        rows = bake(face_name, path)
        lines.append("")
        lines.append(f"    val {face_name}: Map<Char, String> = mapOf(")
        for ch in sorted(rows):
            adv, verts, tris = rows[ch]
            total_tris += len(tris) // 3
            key = "'\\''" if ch == "'" else ("'\\\\'" if ch == "\\" else f"'{ch}'")
            lines.append(f"        {key} to \"{encode(adv, verts, tris)}\",")
        lines.append("    )")
        print(f"{face_name}: {len(rows)} glyphs from {os.path.basename(path)}")
    lines.append("}")
    lines.append("")
    with open(OUT, "w") as fh:
        fh.write("\n".join(lines))
    print(f"wrote {OUT}: {os.path.getsize(OUT) // 1024} KB, {total_tris} triangles in all")


if __name__ == "__main__":
    sys.exit(main())
