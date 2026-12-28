"""The cave around the board (CR-35): dark rocks behind it, stumps with candles, and the candle parts.

Used by make_assets.py, with the same directions and units. The cave is made for the Easy board, whose
squares end 7.5 from the middle; the game makes it bigger for the other boards. The rocks get dark toward
the ground, so they fade into the dark room.
"""
import math

from mathutils import Vector, noise

import queen

GROUND = -2.2
NIGHT, STONE, LIGHT = (0.010, 0.004, 0.009), (0.040, 0.026, 0.040), (0.150, 0.110, 0.125)
# x, y, height and radius of every rock. None is in front of the board, where it would hide squares.
ROCKS = [(-10.4, 11.4, 4.6, 1.5), (-8.3, 13.0, 6.6, 1.7), (-6.0, 13.4, 3.4, 1.2), (-2.5, 13.4, 5.2, 1.4), (-0.4, 12.6, 2.4, 1.0),
         (2.0, 13.6, 3.7, 1.2), (4.6, 14.2, 5.4, 1.4), (13.2, 14.0, 6.2, 1.7), (-11.6, 7.2, 3.0, 1.2), (-11.9, 3.0, 1.7, 1.0),
         (12.6, 4.8, 2.3, 1.1), (12.2, 0.4, 1.3, 0.9)]
# Flat stumps: x, y, height of the top, radius. Board3D.CANDLES has the same places.
STUMPS = [(-9.4, 9.4, 0.9, 0.95), (-6.6, 10.6, 1.5, 0.9), (-4.0, 10.4, 0.6, 0.85)]


def rock(x, y, top, radius, flat):
    segments, rings = 24, 22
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


def ground():
    """The uneven floor under everything; it gets dark away from the board."""
    segments, rings, wide = 56, 26, 46.0
    verts, faces, colors = [], [], []
    for r in range(rings + 1):
        far = wide * (0.01 + (r / rings) ** 1.4)
        for s in range(segments):
            a = 2 * math.pi * s / segments
            x, y = far * math.cos(a), far * math.sin(a)
            h = noise.noise(Vector((x * 0.28, y * 0.28, 3))) * 0.8 + noise.noise(Vector((x * 0.9, y * 0.9, 5))) * 0.25
            verts.append(Vector((x, y, GROUND + h)))
            colors.append(queen.mix(queen.mix(STONE, LIGHT, 0.25 + h * 0.5), NIGHT, queen.step(9, 21, far)))
    for r in range(rings):
        for s in range(segments):
            a, b = r * segments + s, r * segments + (s + 1) % segments
            faces.append((a, a + segments, b + segments, b))        # seen from above
    return queen.new_mesh("ground", verts, faces, colors)


def cave():
    return queen.join([rock(*r, False) for r in ROCKS] + [rock(*s, True) for s in STUMPS], "cave")


def candle():
    """The wax, with a melted edge and three drips; it stands at the origin."""
    wax = [queen.limb([(0, 0, 0), (0, 0, 0.45), (0, 0, 0.8), (0, 0, 0.84)], [0.23, 0.19, 0.185, 0.15], lambda k: queen.TAN, 14, 3)]
    for a, low in ((0.5, 0.35), (2.7, 0.5), (4.4, 0.22)):
        c, s = math.cos(a) * 0.19, math.sin(a) * 0.19
        wax.append(queen.limb([(c * 0.9, s * 0.9, 0.82), (c, s, (low + 0.8) / 2), (c * 1.08, s * 1.08, low)], [0.03, 0.035, 0.045], lambda k: queen.TAN, 7, 3))
    return queen.join(wax, "candle")


def flame():
    return queen.join([queen.limb([(0, 0, 0), (0, 0, 0.07), (0, 0, 0.17), (0, 0, 0.30), (0, 0, 0.42)], [0.012, 0.06, 0.075, 0.04, 0.003],
                                  lambda k: queen.GOLD, 10, 3)], "flame")
