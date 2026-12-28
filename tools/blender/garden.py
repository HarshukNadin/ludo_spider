"""The queen's moonlit water garden around the board (CR-35): rocks, a shrine gate and paper lanterns.

Used by make_assets.py, with the same directions and units. The garden is made for the Easy board, whose
squares end 7.5 from the middle; the game makes it bigger for the other boards. The game itself draws the
water, the moon on it and the falling petals.
"""
import math

import bpy
from mathutils import Vector, noise

import queen

GROUND = -2.2
# x, y, height and radius of every rock. None is in front of the board, where it would hide squares.
ROCKS = [(-11.6, 11.0, 3.4, 1.5), (-9.9, 13.6, 4.6, 1.5), (-12.0, 6.6, 2.2, 1.2), (-11.9, 2.4, 1.0, 0.9),
         (13.6, 14.2, 4.6, 1.7), (6.3, 14.6, 1.6, 1.0), (12.7, 4.6, 1.8, 1.1), (12.3, 0.6, 0.7, 0.9)]
# Flat stones: x, y, height of the top, radius. Board3D.LANTERNS stand on them.
STUMPS = [(-9.4, 9.4, 0.3, 0.95), (3.4, 10.6, -0.4, 0.9)]
GATE_AT, GATE_TOP = (-4.4, 12.4), 2.6


def facets(o):
    """Hard edges between the faces, so that each gets one flat tone."""
    for p in o.data.polygons:
        p.use_smooth = False
    return o


def rock(x, y, top, radius, flat):
    segments, rings = 9, 7
    verts, faces = [], []
    for r in range(rings + 1):
        t = r / rings
        z = GROUND + (top - GROUND) * t
        w = radius * (1.25 - 0.3 * t if flat else 1.35 * (1 - t) ** 0.85 + 0.03)
        for s in range(segments):
            a = 2 * math.pi * s / segments
            p = Vector((math.cos(a), math.sin(a), 0))
            rough = noise.noise(Vector((x + p.x * 1.3, y + p.y * 1.3, z * 0.55))) * 0.5 + noise.noise(Vector((x + p.x * 3, y + p.y * 3, z * 1.6))) * 0.22
            # Sharp ridges, as in broken stone.
            ridge = 1 - abs(noise.noise(Vector((x + p.x * 2.2, y + p.y * 2.2, z * 0.9 + 7)))) * 2.6
            crack = 1 - abs(noise.noise(Vector((x + p.x * 5, y + p.y * 5, z * 2.6)))) * 2.6
            rough = rough * 0.6 + 0.20 * ridge + 0.08 * crack - 0.12
            out = w * (1 + rough * (0.35 if flat and t > 0.9 else 1))
            verts.append(Vector((x + p.x * out + (0 if flat else 0.35 * math.sin(z * 0.7 + x)), y + p.y * out, z)))
    for r in range(rings):
        for s in range(segments):
            a, b = r * segments + s, r * segments + (s + 1) % segments
            faces.append((a, b, b + segments, a + segments))
    faces.append(tuple(range(rings * segments, (rings + 1) * segments)))
    o = queen.new_mesh("rock", verts, faces, [queen.DARK] * len(verts))
    return facets(o)


def rocks():
    return queen.join([rock(*r, False) for r in ROCKS] + [rock(*s, True) for s in STUMPS], "rocks")


def beam(z, half, thick, deep, lift, segments=14):
    """A beam of the gate along x; its ends curve up."""
    verts, faces = [], []
    for i in range(segments + 1):
        k = 2 * i / segments - 1
        up = z + lift * k ** 4
        for dy, dz in ((-deep, -thick), (deep, -thick), (deep, thick), (-deep, thick)):
            verts.append(Vector((GATE_AT[0] + half * k * (1 + 0.03 * (dz > 0)), GATE_AT[1] + dy, up + dz)))
    for i in range(segments):
        for k in range(4):
            a, b = 4 * i + k, 4 * i + (k + 1) % 4
            faces.append((a, a + 4, b + 4, b))
    faces += [(0, 1, 2, 3), tuple(4 * segments + k for k in (3, 2, 1, 0))]
    o = queen.new_mesh("beam", verts, faces, [queen.GOLD] * len(verts))
    for p in o.data.polygons:
        p.use_smooth = False
    return o


def gate():
    x, y = GATE_AT
    posts = [queen.limb([(x + 2.1 * s, y, GROUND), (x + 1.95 * s, y, GATE_TOP - 0.2)], [0.27, 0.21], lambda k: queen.GOLD, 14, 2) for s in (-1, 1)]
    return queen.join(posts + [beam(GATE_TOP - 0.95, 2.6, 0.13, 0.12, 0), beam(GATE_TOP - 0.02, 3.0, 0.16, 0.2, 0.3)], "gate")


def gate_cap():
    """The dark roof beam and the feet of the posts."""
    x, y = GATE_AT
    feet = [queen.limb([(x + 2.1 * s, y, GROUND), (x + 2.09 * s, y, GROUND + 1.0)], [0.33, 0.31], lambda k: queen.DARK, 14, 2) for s in (-1, 1)]
    return queen.join(feet + [beam(GATE_TOP + 0.24, 3.3, 0.11, 0.27, 0.36)], "gate_cap")


def lantern():
    """A paper lantern, hanging from the origin."""
    def shape(v, phi):
        r = math.sqrt(max(0, 1 - v ** 4)) * (1 + 0.045 * math.cos(v * 24))
        return 0.40 * r * math.sin(phi), 0.46 * v, 0.40 * r * math.cos(phi)
    o = queen.lump((0, 0, 0), shape, lambda v, phi: queen.GOLD, 14, 18)
    for v in o.data.vertices:
        v.co = Vector((v.co.x, v.co.z, v.co.y - 0.72))
    return queen.join([o], "lantern")


def lantern_caps():
    def disc(z, r):
        return queen.limb([(0, 0, z), (0, 0, z + 0.09)], [r, r], lambda k: queen.DARK, 16, 1)
    return queen.join([disc(-0.33, 0.19), disc(-1.22, 0.19), queen.limb([(0, 0, -0.28), (0, 0, 0)], [0.015, 0.015], lambda k: queen.DARK, 5, 1),
                       queen.limb([(0, 0, -1.22), (0, 0, -1.5), (0, 0, -1.62)], [0.03, 0.045, 0.01], lambda k: queen.DARK, 7, 2)], "lantern_caps")


# ---------- a cherry tree, standing at the origin; the game plants it twice ----------

# Where the clouds of blossom are, and how big.
CLOUDS = [((0.2, 0.2, 4.0), 1.25), ((1.35, 0.1, 3.5), 1.0), ((-1.15, 0.3, 3.45), 1.05), ((0.6, -0.75, 3.35), 0.9),
          ((-0.5, -0.7, 3.2), 0.8), ((2.15, -0.25, 2.95), 0.65), ((-2.0, 0.0, 2.8), 0.62), ((0.3, 0.9, 3.5), 0.9)]


def trunk():
    def limb(points, radii):
        return queen.limb(points, radii, lambda k: queen.DARK, 8, 4)
    return queen.join([limb([(0.1, 0, GROUND), (-0.15, 0, -0.6), (0.25, 0.05, 1.0), (0.05, 0.1, 2.3), (0.2, 0.2, 3.6)], [0.52, 0.34, 0.27, 0.21, 0.08]),
                       limb([(0.2, 0, 1.0), (0.9, 0, 1.9), (1.4, 0.1, 3.1)], [0.2, 0.14, 0.06]),
                       limb([(0.1, 0.05, 1.6), (-0.7, 0.1, 2.3), (-1.4, 0.2, 3.0)], [0.18, 0.12, 0.05]),
                       limb([(0.9, 0, 1.9), (1.7, -0.1, 2.3), (2.2, -0.2, 2.8)], [0.12, 0.08, 0.04])], "trunk")


def puff(direction, size, seed):
    """How far the edge of a cloud is: round bumps, as anime draws leaves."""
    bumps = abs(noise.noise(direction * 2.3 + Vector((seed, 0, 0)))) + 0.5 * abs(noise.noise(direction * 4.6 + Vector((0, seed, 0))))
    return size * (0.82 + 0.55 * bumps)


def blossom():
    parts = []
    for n, (at, size) in enumerate(CLOUDS):
        bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=3, radius=1)
        o = bpy.context.object
        for v in o.data.vertices:
            d = v.co.normalized()
            v.co = Vector(at) + d * puff(d, size, 3.1 * n) * (0.8 if d.z < -0.2 else 1)
        for p in o.data.polygons:
            p.use_smooth = True
        parts.append(o)
    return queen.join(parts, "blossom")


def flowers():
    """Single flowers with five petals on the side of the clouds that the players see."""
    verts, faces = [], []
    for n, (at, size) in enumerate(CLOUDS):
        count = round(11 * size)
        for i in range(count):
            a, up = 2.399 * i + n, 0.98 - 0.95 * i / count
            r = math.sqrt(1 - up * up)
            d = Vector((r * math.cos(a), r * math.sin(a) * 0.9 - 0.25, up)).normalized()
            middle = Vector(at) + d * (puff(d, size, 3.1 * n) + 0.05)
            side = d.cross(Vector((0, 1, 0.3))).normalized()
            other = d.cross(side)
            first, big = len(verts), 0.12 + 0.05 * math.sin(5 * i + n)
            verts.append(middle + d * 0.02)
            for k in range(15):
                far = big * (1.0, 0.92, 0.42)[k % 3] if k % 3 else big * 1.0
                b = 2 * math.pi * k / 15 + a
                verts.append(middle + (side * math.cos(b) + other * math.sin(b)) * far)
            for k in range(15):
                faces.append((first, first + 1 + k, first + 1 + (k + 1) % 15))
    o = queen.new_mesh("flowers", verts, faces, [queen.DARK] * len(verts))
    return o
