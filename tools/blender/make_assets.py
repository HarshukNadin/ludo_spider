"""Builds the 3D models of the spider board (CR-35) in Blender and exports them as OBJ files.

Run from the project folder (Blender 4 or newer):
    blender -b --factory-startup -P tools/blender/make_assets.py -- src/View/models
These are the small things on the squares and the die; dark.py makes everything else.

Everything is modelled in code here; nothing is downloaded. There is one OBJ per material, because the
game colors each part itself, for example the eggs by the level of their question.

Units: one board square is 1 x 1. Blender is Z-up and the spider faces +Y. OBJ x, y, z = Blender x, z, -y.
"""
import math
import os
import sys

import bpy
from mathutils import Vector


ARGS = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else ["models"]
OUT = os.path.abspath(ARGS[0])
os.makedirs(OUT, exist_ok=True)


# ---------- helpers ----------

def clear():
    for o in list(bpy.data.objects):
        bpy.data.objects.remove(o, do_unlink=True)


def mesh(name, verts, faces):
    me = bpy.data.meshes.new(name)
    me.from_pydata([tuple(v) for v in verts], [], faces)
    me.update()
    o = bpy.data.objects.new(name, me)
    bpy.context.collection.objects.link(o)
    return shade(o)


def shade(o):
    for p in o.data.polygons:
        p.use_smooth = True
    return o


def ball(at, radii, segments=20, rings=12):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=segments, ring_count=rings, radius=1)
    o = bpy.context.object
    for v in o.data.vertices:
        v.co = Vector((v.co.x * radii[0], v.co.y * radii[1], v.co.z * radii[2])) + Vector(at)
    return shade(o)


def ring(radius, thick, z=0.0, segments=32, sides=5):
    bpy.ops.mesh.primitive_torus_add(major_radius=radius, minor_radius=thick, major_segments=segments,
                                     minor_segments=sides, location=(0, 0, z))
    return shade(bpy.context.object)


def tube(points, radii, sides=8):
    """A closed tube through the points, with its own radius at each one."""
    pts = [Vector(p) for p in points]
    verts, faces = [], []
    for i, p in enumerate(pts):
        d = (pts[min(i + 1, len(pts) - 1)] - pts[max(i - 1, 0)]).normalized()
        side = d.cross(Vector((0, 1, 0)))
        if side.length < 0.1:
            side = d.cross(Vector((0, 0, 1)))
        side.normalize()
        up = side.cross(d).normalized()
        for k in range(sides):
            a = 2 * math.pi * k / sides
            verts.append(p + (side * math.cos(a) + up * math.sin(a)) * radii[i])
    for i in range(len(pts) - 1):
        for k in range(sides):
            a, b = i * sides + k, i * sides + (k + 1) % sides
            faces.append((a, b, b + sides, a + sides))
    faces.append(tuple(reversed(range(sides))))
    faces.append(tuple(range(len(verts) - sides, len(verts))))
    o = mesh("tube", verts, faces)
    fix_normals(o)
    return o


def bent(points, radii, steps, sides=10):
    """A leg: a smooth curve through the points, with round ends."""
    pts = [2 * points[0] - points[1]] + points + [2 * points[-1] - points[-2]]
    line, thick = [], []
    for i in range(steps + 1):
        at = min(len(points) - 1.0001, i / steps * (len(points) - 1))
        n, t = int(at), at - int(at)
        a, b, c, d = pts[n:n + 4]
        line.append(0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3))
        thick.append(radii[n] + (radii[n + 1] - radii[n]) * t)
    first, last = (line[0] - line[1]).normalized(), (line[-1] - line[-2]).normalized()
    line = [line[0] + first * thick[0] * k for k in (0.95, 0.7)] + line + [line[-1] + last * thick[-1] * k for k in (0.7, 0.95)]
    thick = [thick[0] * 0.3, thick[0] * 0.72] + thick + [thick[-1] * 0.72, thick[-1] * 0.3]
    return tube(line, thick, sides)


def fix_normals(o):
    bpy.context.view_layer.objects.active = o
    bpy.ops.object.select_all(action="DESELECT")
    o.select_set(True)
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.mesh.normals_make_consistent(inside=False)
    bpy.ops.object.mode_set(mode="OBJECT")


def join(objs, name):
    bpy.ops.object.select_all(action="DESELECT")
    for o in objs:
        o.select_set(True)
    bpy.context.view_layer.objects.active = objs[0]
    bpy.ops.object.transform_apply(location=True, rotation=True, scale=True)
    bpy.ops.object.join()
    objs[0].name = name
    return objs[0]


def bevelled(size, width, segments, name):
    bpy.ops.mesh.primitive_cube_add(size=1)
    o = bpy.context.object
    o.name = name
    o.scale = size
    bpy.ops.object.transform_apply(scale=True)
    m = o.modifiers.new("round", "BEVEL")
    m.width, m.segments = width, segments
    bpy.ops.object.modifier_apply(modifier=m.name)
    return shade(o)


# ---------- the spider ----------


# ---------- the queen (queen.py) wears this ----------


# ---------- the board ----------


def egg_sac():
    """Question square: an egg sac on a silk pad, held by threads."""
    sac = ball((0, 0, 0.2), (0.17, 0.17, 0.19), 16, 10)
    for v in sac.data.vertices:   # small bumps: the eggs inside
        a = math.atan2(v.co.y, v.co.x)
        k = 1 + 0.045 * math.sin(6 * a) * math.sin(v.co.z * 34)
        v.co.x *= k
        v.co.y *= k
    return sac


def egg_silk():
    parts = [ring(0.172, 0.009, 0.16), ring(0.155, 0.009, 0.27)]
    for i in range(6):
        a = math.pi * i / 3 + 0.3
        c, s = math.cos(a), math.sin(a)
        parts.append(tube([(0.10 * c, 0.10 * s, 0.35), (0.19 * c, 0.19 * s, 0.2), (0.36 * c, 0.36 * s, 0.01)],
                          [0.008, 0.009, 0.006], 5))
    return join(parts, "egg_silk")


def dewdrop():
    """Surprise square: a dew drop."""
    o = ball((0, 0, 0.17), (0.17, 0.17, 0.17), 16, 10)
    for v in o.data.vertices:
        k = max(0.0, (v.co.z - 0.17) / 0.17)
        v.co.x *= 1 - 0.55 * k * k
        v.co.y *= 1 - 0.55 * k * k
        v.co.z += 0.15 * k * k
    return o


def web(radius, spokes, turns, thick, name, bends=4):
    """An orb web: straight spokes, and threads that sag toward the middle between them. It is flat, as it is only seen from above."""
    verts, faces = [], []

    def thread(pts, wide):
        for k, p in enumerate(pts):
            a, b = pts[max(k - 1, 0)], pts[min(k + 1, len(pts) - 1)]
            d = (b - a).normalized()
            side = Vector((-d.y, d.x, 0)) * wide
            verts.extend((p + side, p - side))
            if k:
                n = len(verts)
                faces.append((n - 4, n - 3, n - 1, n - 2))

    for i in range(spokes):
        a = 2 * math.pi * i / spokes
        thread([Vector((0, 0, thick)), Vector((radius * math.cos(a), radius * math.sin(a), thick))], thick)
    for t in range(1, turns + 1):
        r = radius * t / (turns + 0.35)
        for i in range(spokes):
            a, b = 2 * math.pi * i / spokes, 2 * math.pi * (i + 1) / spokes
            pts = []
            for j in range(bends + 1):
                k = j / bends
                sag = r * (1 - 0.16 * 4 * k * (1 - k))
                pts.append(Vector((sag * math.cos(a + (b - a) * k), sag * math.sin(a + (b - a) * k), thick)))
            thread(pts, thick * 0.75)
    o = mesh(name, verts, faces)
    if o.data.polygons[0].normal.z < 0:
        o.data.flip_normals()
    return o


# ---------- the die: 1 up (+Z), 2 front (+Y), 3 right (+X); opposite faces add up to 7 ----------

Q = 0.24
SPOTS = {1: [(0, 0)], 2: [(-Q, -Q), (Q, Q)], 3: [(-Q, -Q), (0, 0), (Q, Q)],
         4: [(-Q, -Q), (-Q, Q), (Q, -Q), (Q, Q)], 5: [(-Q, -Q), (-Q, Q), (0, 0), (Q, -Q), (Q, Q)],
         6: [(-Q, -Q), (-Q, 0), (-Q, Q), (Q, -Q), (Q, 0), (Q, Q)]}
FACES = {1: (0, 0, 1), 6: (0, 0, -1), 2: (0, 1, 0), 5: (0, -1, 0), 3: (1, 0, 0), 4: (-1, 0, 0)}


def die_body():
    return bevelled((1, 1, 1), 0.13, 5, "die_body")


def die_pips():
    parts = []
    for face, normal in FACES.items():
        n = Vector(normal)
        u = Vector((1, 0, 0)) if abs(n.x) < 0.5 else Vector((0, 1, 0))
        w = n.cross(u)
        flat = [0.022 if abs(c) > 0.5 else 0.085 for c in n]
        for a, b in SPOTS[face]:
            parts.append(ball(n * 0.5 + u * a + w * b, flat, 10, 4))
    return join(parts, "die_pips")


# ---------- export ----------

MODELS = {
    "egg_sac": egg_sac, "egg_silk": egg_silk, "dewdrop": dewdrop,
    "web_small": lambda: web(0.40, 8, 3, 0.012, "web_small"),
    "die_body": die_body, "die_pips": die_pips,
}


def export(name):
    clear()
    write(name, MODELS[name]())


def write(name, o, textured=False):
    bpy.ops.object.select_all(action="DESELECT")
    o.select_set(True)
    bpy.context.view_layer.objects.active = o
    o.data.calc_loop_triangles()
    bpy.ops.wm.obj_export(filepath=os.path.join(OUT, name + ".obj"), export_selected_objects=True,
                          export_materials=False, export_uv=textured, export_normals=True,
                          export_triangulated_mesh=True, forward_axis="NEGATIVE_Z", up_axis="Y")
    print(f"MODEL {name}: {len(o.data.loop_triangles)} triangles, size "
          + " x ".join(f"{d:.2f}" for d in o.dimensions))


for model in MODELS:
    export(model)
