"""The queen's moonlit water garden around the board (CR-35): rocks, a shrine gate and paper lanterns.

Used by make_assets.py, with the same directions and units. The garden is made for the Easy board, whose
squares end 7.5 from the middle; the game makes it bigger for the other boards. The game itself draws the
water, the moon on it and the falling petals.
"""
import math

from mathutils import Vector, noise

import queen

GROUND = -2.2
NIGHT, STONE, LIGHT = (0.010, 0.004, 0.009), (0.040, 0.026, 0.040), (0.150, 0.110, 0.125)
# The four flat colors of the stone, from dark to light, and up to which red value each is used.
PALETTE = [(0.0, "1d1433"), (0.022, "30234f"), (0.060, "493668"), (0.105, "6b5488")]
# x, y, height and radius of every rock. None is in front of the board, where it would hide squares.
ROCKS = [(-11.6, 11.0, 3.4, 1.5), (-9.9, 13.6, 4.6, 1.5), (-12.0, 6.6, 2.2, 1.2), (-11.9, 2.4, 1.0, 0.9),
         (13.6, 14.2, 4.6, 1.7), (6.3, 14.6, 1.6, 1.0), (12.7, 4.6, 1.8, 1.1), (12.3, 0.6, 0.7, 0.9)]
# Flat stones: x, y, height of the top, radius. Board3D.LANTERNS stand on them.
STUMPS = [(-9.4, 9.4, 0.3, 0.95), (3.4, 10.6, -0.4, 0.9)]
GATE_AT, GATE_TOP = (-4.4, 12.4), 2.6


def rock(x, y, top, radius, flat):
    segments, rings = 15, 12
    verts, faces, colors = [], [], []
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
            colors.append(queen.mix(NIGHT, queen.mix(STONE, LIGHT, 0.25 + 1.6 * rough), queen.step(-2.4, 1.6, z)))
    for r in range(rings):
        for s in range(segments):
            a, b = r * segments + s, r * segments + (s + 1) % segments
            faces.append((a, b, b + segments, a + segments))
    faces.append(tuple(range(rings * segments, (rings + 1) * segments)))
    return queen.new_mesh("rock", verts, faces, colors)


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
    o = queen.lump((0, 0, 0), shape, lambda v, phi: queen.GOLD, 22, 30)
    for v in o.data.vertices:
        v.co = Vector((v.co.x, v.co.z, v.co.y - 0.72))
    return queen.join([o], "lantern")


def lantern_caps():
    def disc(z, r):
        return queen.limb([(0, 0, z), (0, 0, z + 0.09)], [r, r], lambda k: queen.DARK, 16, 1)
    return queen.join([disc(-0.33, 0.19), disc(-1.22, 0.19), queen.limb([(0, 0, -0.28), (0, 0, 0)], [0.015, 0.015], lambda k: queen.DARK, 5, 1),
                       queen.limb([(0, 0, -1.22), (0, 0, -1.5), (0, 0, -1.62)], [0.03, 0.045, 0.01], lambda k: queen.DARK, 7, 2)], "lantern_caps")
