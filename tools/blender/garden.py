"""The queen's moonlit water garden around the board (CR-35): rocks, a shrine gate and paper lanterns.

Used by make_assets.py, with the same directions and units. The garden is made for the Easy board, whose
squares end 7.5 from the middle; the game makes it bigger for the other boards. The game itself draws the
water, the moon on it and the falling petals.
"""
import math

import bmesh
import bpy
from mathutils import Matrix, Vector, noise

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


def surface(x, y, top, radius, flat, t, a):
    """A point of a rock's skin: t from the bottom, 0, to the top, 1, and the direction a."""
    z = GROUND + (top - GROUND) * t
    w = radius * (1.25 - 0.3 * t if flat else 1.35 * (1 - t) ** 0.85 + 0.03)
    p = Vector((math.cos(a), math.sin(a), 0))
    rough = noise.noise(Vector((x + p.x * 1.3, y + p.y * 1.3, z * 0.55))) * 0.5 + noise.noise(Vector((x + p.x * 3, y + p.y * 3, z * 1.6))) * 0.22
    # Sharp ridges, as in broken stone.
    ridge = 1 - abs(noise.noise(Vector((x + p.x * 2.2, y + p.y * 2.2, z * 0.9 + 7)))) * 2.6
    crack = 1 - abs(noise.noise(Vector((x + p.x * 5, y + p.y * 5, z * 2.6)))) * 2.6
    rough = rough * 0.6 + 0.24 * ridge + 0.13 * crack - 0.14
    out = w * (1 + rough * (0.35 if flat and t > 0.9 else 1))
    return Vector((x + p.x * out + (0 if flat else 0.35 * math.sin(z * 0.7 + x)), y + p.y * out, z))


def grid(place):
    """Segments and rings of a rock: a big one gets more."""
    big = place[2] > 1.4
    return (15, 11) if big else (9, 6)


def rock(place, flat):
    segments, rings = grid(place)
    verts = [surface(*place, flat, r / rings, 2 * math.pi * s / segments) for r in range(rings + 1) for s in range(segments)]
    faces = [(r * segments + s, r * segments + (s + 1) % segments, (r + 1) * segments + (s + 1) % segments, (r + 1) * segments + s)
             for r in range(rings) for s in range(segments)]
    faces.append(tuple(range(rings * segments, (rings + 1) * segments)))
    return facets(queen.new_mesh("rock", verts, faces, [queen.DARK] * len(verts)))


def rocks():
    return queen.join([rock(r, False) for r in ROCKS] + [rock(s, True) for s in STUMPS], "rocks")


def cover(name, places, inside, lift):
    """Pieces of the rocks' own skin, a little outside it, where inside(place, t, a) says so."""
    verts, faces = [], []
    for place in places:
        segments, rings = grid(place)
        for r in range(rings):
            for s in range(segments):
                a, b = 2 * math.pi * s / segments, 2 * math.pi * (s + 1) / segments
                if not inside(place, (r + 0.5) / rings, (a + b) / 2):
                    continue
                pts = [surface(*place, False, t, d) for t, d in ((r / rings, a), (r / rings, b), ((r + 1) / rings, b), ((r + 1) / rings, a))]
                out = Vector((math.cos((a + b) / 2), math.sin((a + b) / 2), 0.35)) * lift
                verts += [p + out for p in pts]
                faces.append(tuple(range(len(verts) - 4, len(verts))))
    return facets(queen.new_mesh(name, verts, faces, [queen.DARK] * len(verts)))


HIGH = [r for r in ROCKS if r[2] > 1.4]


def snow():
    """Snow on the peaks; its lower edge goes up and down like drawn icicles."""
    return cover("snow", HIGH, lambda p, t, a: t > 0.66 + 0.15 * math.sin(3 * a + p[0]) + 0.08 * math.sin(7 * a + p[1]), 0.05)


def strokes(name, lines, wide, lift=0.035):
    """Flat brush strokes that get thin at both ends; each line is a list of (point, outward direction)."""
    verts, faces = [], []
    for line in lines:
        for i, (p, out) in enumerate(line):
            along = (line[min(i + 1, len(line) - 1)][0] - line[max(i - 1, 0)][0]).normalized()
            side = along.cross(out).normalized() * wide * math.sin(math.pi * (i + 0.15) / (len(line) - 0.7))
            verts += [p + out * lift + side, p + out * lift - side]
            if i:
                n = len(verts)
                faces.append((n - 4, n - 3, n - 1, n - 2))
    o = queen.new_mesh(name, verts, faces, [queen.DARK] * len(verts))
    b = bmesh.new()
    b.from_mesh(o.data)
    n = 0
    for line in lines:
        for i in range(len(line) - 1):
            b.faces.ensure_lookup_table()
            if b.faces[n].normal.dot(line[i][1]) < 0:
                b.faces[n].normal_flip()
            n += 1
    b.to_mesh(o.data)
    b.free()
    return facets(o)


def cracks():
    """Ink strokes down and along the sides of the mountains that the players see."""
    lines = []
    for place in ROCKS:
        for k in range(9 if place[2] > 1.4 else 3):
            a = -math.pi / 2 + 2.3 * (noise.noise(Vector((place[0], k * 1.7, 0))) * 1.3)
            t = 0.16 + 0.07 * k
            down = k % 3 != 2
            line = []
            for i in range(6):
                u = i / 5
                tt, aa = (t + 0.17 * u, a + 0.16 * math.sin(4 * u + k)) if down else (t + 0.02 * math.sin(5 * u), a + 0.6 * u - 0.3)
                line.append((surface(*place, False, tt, aa), Vector((math.cos(aa), math.sin(aa), 0.3)).normalized()))
            lines.append(line)
    return strokes("cracks", lines, 0.035, 0.09)


# The waterfall runs down the front of this mountain, in this direction; Board3D.FALL is where it meets the water.
FALL_ROCK, FALL_WAY = ROCKS[1], -1.15


def fall():
    lines = []
    for n, (shift, begin) in enumerate(((-0.24, 0.62), (-0.08, 0.7), (0.09, 0.68), (0.25, 0.58))):
        line = []
        for i in range(11):
            t = begin * (1 - i / 10)
            a = FALL_WAY + shift * (1.2 - 0.5 * t)
            line.append((surface(*FALL_ROCK, False, t, a), Vector((math.cos(a), math.sin(a), 0.3)).normalized()))
        lines.append(line)
    return strokes("fall", lines, 0.13, 0.2)


# Small crooked pines on the mountains: which rock, how high, in which direction, and how big.
PINES = [(ROCKS[1], 0.5, -2.1, 1.0), (ROCKS[0], 0.5, -0.1, 0.9), (ROCKS[2], 0.78, -1.9, 0.8), (ROCKS[4], 0.5, -2.2, 1.1), (ROCKS[6], 0.75, -2.4, 0.8), (ROCKS[5], 0.8, -1.0, 0.7)]


def pine_places():
    for place, t, a, size in PINES:
        foot = surface(*place, False, t, a)
        yield foot, Vector((math.cos(a), math.sin(a), 0)), size


def pine_wood():
    return queen.join([queen.limb([foot - out * 0.1, foot + out * 0.35 * n + Vector((0, 0, 0.25 * n)), foot + out * 0.3 * n + Vector((0, 0, 0.7 * n)), foot + out * 0.75 * n + Vector((0, 0, 1.05 * n))],
                                  [0.09 * n, 0.075 * n, 0.06 * n, 0.02], lambda k: queen.DARK, 6, 2) for foot, out, n in pine_places()], "pine_wood")


def pine_leaves():
    """Flat clouds of needles, as on a bonsai."""
    parts = []
    for foot, out, n in pine_places():
        for go, up, r in ((0.75, 1.12, 0.52), (0.15, 0.86, 0.42), (0.95, 0.72, 0.34), (0.35, 1.38, 0.33)):
            bpy.ops.mesh.primitive_uv_sphere_add(segments=11, ring_count=5, radius=1)
            o = bpy.context.object
            for v in o.data.vertices:
                d = v.co.normalized()
                bump = 1 + 0.16 * math.sin(5 * math.atan2(d.y, d.x) + 9 * go)
                v.co = foot + out * go * n + Vector((d.x * r * bump, d.y * r * bump, up + d.z * r * (0.5 if d.z > 0 else 0.2))) * n
            for p in o.data.polygons:
                p.use_smooth = True
            parts.append(o)
    return queen.join(parts, "pine_leaves")


def tuft(x, y, z, size, seed, count=7):
    """Blades of grass that bend outward."""
    lines = []
    for i in range(count):
        a = 2 * math.pi * i / count + seed
        out = Vector((math.cos(a), math.sin(a), 0))
        high = size * (0.7 + 0.3 * math.sin(3 * i + seed))
        foot = Vector((x, y, z)) + out * 0.08 * size
        lines.append([foot, foot + out * 0.12 * size + Vector((0, 0, 0.6 * high)), foot + out * 0.42 * size + Vector((0, 0, high))])
    return [queen.limb(l, [0.05 * size, 0.04 * size, 0.004], lambda k: queen.DARK, 4, 2) for l in lines]


def reeds():
    parts = []
    for n, place in enumerate(ROCKS):
        for a in (-2.3, -1.2, -0.3):
            p = surface(*place, False, 0.02, a + 0.3 * math.sin(n))
            parts += tuft(p.x, p.y, GROUND + 0.1, 0.8 + 0.25 * math.sin(2 * n + a), n + a, 5)
    return queen.join(parts, "reeds")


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
CLOUDS = [((0.2, 0.2, 4.15), 1.15), ((1.3, 0.15, 3.65), 0.92), ((-1.1, 0.3, 3.6), 0.95), ((0.65, -0.75, 3.35), 0.8),
          ((-0.5, -0.75, 3.25), 0.74), ((2.2, -0.2, 3.0), 0.62), ((-2.05, 0.0, 2.85), 0.6), ((0.3, 0.9, 3.6), 0.85),
          ((-0.55, 0.0, 4.55), 0.6), ((1.0, 0.1, 4.45), 0.58), ((1.75, -0.65, 2.55), 0.42), ((-1.6, -0.6, 2.45), 0.44),
          ((2.75, 0.0, 2.55), 0.34), ((-2.6, -0.1, 2.35), 0.33)]


def trunk():
    def limb(points, radii, fine=4):
        return queen.limb(points, radii, lambda k: queen.DARK, 8, fine)
    parts = [limb([(0.1, 0, GROUND), (-0.18, 0, -0.7), (0.28, 0.05, 0.9), (0.0, 0.1, 2.2), (0.2, 0.2, 3.7)], [0.5, 0.34, 0.27, 0.2, 0.08], 5),
             limb([(0.24, 0, 1.0), (0.9, 0, 1.9), (1.4, 0.1, 3.2)], [0.2, 0.14, 0.06]),
             limb([(0.15, 0.05, 1.5), (-0.7, 0.1, 2.2), (-1.4, 0.2, 3.1)], [0.18, 0.12, 0.05]),
             limb([(0.9, 0, 1.9), (1.7, -0.1, 2.2), (2.6, -0.1, 2.5)], [0.12, 0.08, 0.03]),
             limb([(-0.7, 0.1, 2.2), (-1.5, -0.1, 2.25), (-2.4, -0.1, 2.35)], [0.10, 0.07, 0.03]),
             limb([(0.05, 0, 1.9), (0.3, -0.5, 2.5), (0.6, -0.7, 3.1)], [0.12, 0.08, 0.04]),
             limb([(1.2, -0.05, 2.05), (1.5, -0.5, 2.1), (1.75, -0.65, 2.45)], [0.07, 0.05, 0.02], 3)]
    # Roots that hold on to the ground.
    for a in (-2.6, -1.7, -0.7, 0.4, 2.2):
        d = Vector((math.cos(a), math.sin(a), 0))
        parts.append(limb([Vector((0, 0, -1.35)) + d * 0.2, Vector((0.05, 0, -1.8)) + d * 0.55, Vector((0.05, 0, -2.05)) + d * 1.05], [0.2, 0.14, 0.03], 3))
    return queen.join(parts, "trunk")


def bark():
    """The short marks across the bark that every cherry tree has."""
    path = [Vector(p) for p in ((-0.16, 0, -0.9), (-0.02, 0.01, -0.2), (0.2, 0.03, 0.5), (0.27, 0.05, 1.0), (0.14, 0.08, 1.6), (0.03, 0.1, 2.1))]
    lines = []
    for i in range(13):
        k = i / 12 * (len(path) - 1)
        n = min(int(k), len(path) - 2)
        p, r = path[n].lerp(path[n + 1], k - n), 0.36 - 0.012 * i
        a = -math.pi / 2 + 0.75 * math.sin(2.4 * i)
        lines.append([(p + Vector((math.cos(a + b), math.sin(a + b), 0.03 * math.sin(3 * b))) * r, Vector((math.cos(a + b), math.sin(a + b), 0))) for b in (-0.45, -0.15, 0.15, 0.45)])
    return strokes("bark", lines, 0.034)


def puff(direction, size, seed):
    """How far the edge of a cloud is: round bumps, as anime draws leaves."""
    bumps = abs(noise.noise(direction * 2.3 + Vector((seed, 0, 0)))) + 0.5 * abs(noise.noise(direction * 4.6 + Vector((0, seed, 0))))
    return size * (0.82 + 0.6 * bumps)


def clouds(name, keep, lift):
    """The clouds of blossom, or the parts of them for which keep(direction, seed) is true, a little outside."""
    verts, faces = [], []
    bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=3, radius=1)
    ball = bpy.context.object
    round_ = [v.co.normalized() for v in ball.data.vertices]
    for n, (at, size) in enumerate(CLOUDS):
        place = [Vector(at) + d * (puff(d, size, 3.1 * n) * (0.8 if d.z < -0.2 else 1) + lift) for d in round_]
        names = {}
        for p in ball.data.polygons:
            if not keep(sum((round_[v] for v in p.vertices), Vector()).normalized(), n):
                continue
            face = []
            for v in p.vertices:
                if v not in names:
                    names[v] = len(verts)
                    verts.append(place[v])
                face.append(names[v])
            faces.append(tuple(face))
    bpy.data.objects.remove(ball)
    o = queen.new_mesh(name, verts, faces, [queen.DARK] * len(verts))
    for p in o.data.polygons:
        p.use_smooth = True
    return o


def blossom():
    return clouds("blossom", lambda d, n: True, 0)


def blossom_light():
    """Bunches in the moonlight on top of every cloud."""
    return clouds("blossom_light", lambda d, n: d.z - 0.45 * d.x > 0.62 + 0.75 * noise.noise(d * 3.2 + Vector((n, 0, 0))), 0.03)


def blossom_shade():
    """Darker bunches under the clouds."""
    return clouds("blossom_shade", lambda d, n: d.z - 0.3 * d.x < -0.12 + 0.8 * noise.noise(d * 3.2 + Vector((0, n, 0))), 0.03)


def bloom(name, wide, lift, corners):
    """Single flowers on the side of the clouds that the players see; the same places for petals and hearts."""
    verts, faces = [], []
    for n, (at, size) in enumerate(CLOUDS):
        count = round(13 * size)
        for i in range(count):
            a, up = 2.399 * i + n, 0.98 - 0.95 * i / count
            r = math.sqrt(1 - up * up)
            d = Vector((r * math.cos(a), r * math.sin(a) * 0.9 - 0.25, up)).normalized()
            if any(m != n and (Vector(at) + d * size - Vector(c)).length < q * 0.8 for m, (c, q) in enumerate(CLOUDS)):
                continue   # inside another cloud
            middle = Vector(at) + d * (puff(d, size, 3.1 * n) + lift)
            side = d.cross(Vector((0, 1, 0.3))).normalized()
            other = d.cross(side)
            first, big = len(verts), wide * (1 + 0.4 * math.sin(5 * i + n))
            verts.append(middle + d * 0.02)
            for k in range(corners):
                far = big * ((1.0, 0.92, 0.42)[k % 3] if corners == 15 else 1)
                b = 2 * math.pi * k / corners + a
                verts.append(middle + (side * math.cos(b) + other * math.sin(b)) * far)
            for k in range(corners):
                faces.append((first, first + 1 + k, first + 1 + (k + 1) % corners))
    return queen.new_mesh(name, verts, faces, [queen.DARK] * len(verts))


def flowers():
    return bloom("flowers", 0.125, 0.07, 15)


def flower_hearts():
    return bloom("flower_hearts", 0.038, 0.1, 5)


def island():
    """The small island under a tree."""
    bpy.ops.mesh.primitive_uv_sphere_add(segments=13, ring_count=7, radius=1)
    o = bpy.context.object
    for v in o.data.vertices:
        d = v.co.normalized()
        wide = 1.45 * (1 + 0.35 * noise.noise(d * 1.9))
        v.co = Vector((0.1 + d.x * wide, d.y * wide, -2.1 + d.z * 0.5))
    return queen.join([facets(o)], "island")


def grass():
    parts = []
    for i in range(9):
        a = 0.7 * i + 0.4
        parts += tuft(0.1 + 1.0 * math.cos(a), 1.0 * math.sin(a), -1.66, 0.55 + 0.15 * math.sin(5 * i), i, 5)
    return queen.join(parts, "grass")


def shell(name, rings, sides=10):
    """A closed skin around rings of (y, half width, half height), from the front to the back."""
    verts = [(w * math.cos(2 * math.pi * k / sides), y, h * math.sin(2 * math.pi * k / sides)) for y, w, h in rings for k in range(sides)]
    faces = [(r * sides + k, r * sides + (k + 1) % sides, (r + 1) * sides + (k + 1) % sides, (r + 1) * sides + k)
             for r in range(len(rings) - 1) for k in range(sides)]
    faces += [tuple(range(sides)), tuple(range((len(rings) - 1) * sides, len(rings) * sides))]
    m = bpy.data.meshes.new(name)
    m.from_pydata(verts, [], faces)
    m.uv_layers.new()
    o = bpy.data.objects.new(name, m)
    bpy.context.collection.objects.link(o)
    b = bmesh.new()
    b.from_mesh(m)
    bmesh.ops.recalc_face_normals(b, faces=b.faces)
    b.to_mesh(m)
    b.free()
    for p in m.polygons:
        p.use_smooth = True
    return o


KOI = [(0.78, 0.03, 0.03), (0.70, 0.11, 0.08), (0.52, 0.18, 0.13), (0.25, 0.22, 0.16), (-0.05, 0.19, 0.14), (-0.35, 0.11, 0.09), (-0.58, 0.05, 0.06)]


def koi():
    """A koi seen from above; it swims toward +Y. The tail is its own model, so that it can beat."""
    parts = [shell("koi", KOI)]
    for s in (-1, 1):
        fin = shell("fin", [(0.0, 0.03, 0.012), (-0.14, 0.08, 0.012), (-0.28, 0.10, 0.012), (-0.34, 0.05, 0.012)], 6)
        fin.matrix_world = Matrix.Translation((0.17 * s, 0.38, -0.02)) @ Matrix.Rotation(0.95 * s, 4, "Z")
        parts.append(fin)
    bpy.context.view_layer.update()
    bpy.ops.object.select_all(action="DESELECT")
    for o in parts:
        o.select_set(True)
    bpy.context.view_layer.objects.active = parts[0]
    bpy.ops.object.transform_apply(location=True, rotation=True, scale=True)
    return queen.join(parts, "koi")


def koi_patch():
    """Its colored patches: pieces of the same skin, a little bigger."""
    def piece(a, b):
        def at(y):
            for p, q in zip(KOI, KOI[1:]):
                if p[0] >= y >= q[0]:
                    k = (p[0] - y) / (p[0] - q[0])
                    return y, (p[1] + (q[1] - p[1]) * k) * 1.05, (p[2] + (q[2] - p[2]) * k) * 1.05
        return shell("patch", [at(a + (b - a) * i / 4) for i in range(5)])
    return queen.join([piece(0.69, 0.44), piece(0.2, -0.12), piece(-0.3, -0.45)], "koi_patch")


def koi_tail():
    return queen.join([shell("koi_tail", [(0.04, 0.03, 0.03), (-0.12, 0.08, 0.02), (-0.32, 0.20, 0.014), (-0.46, 0.26, 0.012), (-0.50, 0.12, 0.012)], 8)], "koi_tail")
