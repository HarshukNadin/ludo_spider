"""Builds the 3D models of the spider board (CR-35) in Blender and exports them as OBJ files.

Run from the project folder (Blender 4 or newer):
    blender -b --factory-startup -P tools/blender/make_assets.py -- src/View/models
Add --preview FILE.png to also render all the models side by side, to check them by eye.

Everything is modelled in code here; nothing is downloaded. There is one OBJ per material, because the
game colors each part itself (a player's color for the body, black for the eyes, silk for the markings).

Units: one board square is 1 x 1. Blender is Z-up and the spider faces +Y. OBJ x, y, z = Blender x, z, -y.
"""
import math
import os
import sys

import bpy
from mathutils import Vector

ARGS = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else ["models"]
OUT = os.path.abspath(ARGS[0])
PREVIEW = os.path.abspath(ARGS[ARGS.index("--preview") + 1]) if "--preview" in ARGS else None
os.makedirs(OUT, exist_ok=True)

# The spider's measurements. All eight feet stay inside one square.
ABDOMEN_AT, ABDOMEN_R = Vector((0, -0.17, 0.23)), Vector((0.165, 0.205, 0.15))
HEAD_AT, HEAD_R = Vector((0, 0.105, 0.19)), Vector((0.12, 0.125, 0.085))
KNEE = Vector((0.17, 0, 0.13))      # from the hip
FOOT = Vector((0.17, 0, -0.30))     # from the knee
HIPS = [(0.075, 0.165, 52), (0.095, 0.125, 18), (0.095, 0.08, -16), (0.075, 0.035, -50)]  # x, y, yaw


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

def on_abdomen(v, phi, lift=1.02):
    """A point on the abdomen: v runs from back (-1) to front (1), phi goes around it from the top."""
    r = math.sqrt(max(0.0, 1 - v * v))
    n = Vector((r * math.sin(phi), v, r * math.cos(phi))) * lift
    return ABDOMEN_AT + Vector((n.x * ABDOMEN_R.x, n.y * ABDOMEN_R.y, n.z * ABDOMEN_R.z))


def spider_body():
    parts = [ball(ABDOMEN_AT, ABDOMEN_R, 28, 18), ball(HEAD_AT, HEAD_R, 24, 14),
             ball((0, -0.005, 0.195), (0.05, 0.06, 0.045), 12, 8),
             ball((0, -0.375, 0.215), (0.022, 0.035, 0.02), 8, 6)]            # the spinneret
    for s in (-1, 1):
        parts.append(tube([(0.035 * s, 0.205, 0.175), (0.042 * s, 0.245, 0.14), (0.03 * s, 0.245, 0.085)],
                          [0.027, 0.023, 0.005]))                              # fang
        parts.append(tube([(0.07 * s, 0.195, 0.17), (0.095 * s, 0.255, 0.19), (0.085 * s, 0.30, 0.12)],
                          [0.016, 0.015, 0.009], 6))                           # palp
    return join(parts, "spider_body")


def spider_marking():
    """Three chevrons on the abdomen, a little above its surface."""
    parts, steps = [], 14
    for v0, reach, width in ((0.42, 0.62, 0.13), (0.08, 0.80, 0.14), (-0.28, 0.66, 0.13)):
        verts, faces = [], []
        for i in range(steps + 1):
            t = 2 * i / steps - 1
            w = width * (1 - 0.75 * abs(t))
            mid = v0 - 0.26 * abs(t)
            verts += [on_abdomen(mid + w / 2, t * reach), on_abdomen(mid - w / 2, t * reach)]
        for i in range(steps):
            faces.append((2 * i, 2 * i + 1, 2 * i + 3, 2 * i + 2))
        o = mesh("chevron", verts, faces)
        if o.data.polygons[0].normal.z < 0:
            o.data.flip_normals()
        parts.append(o)
    return join(parts, "spider_marking")


def spider_eyes():
    """Eight eyes, the front two large so the face can be read from the board's camera."""
    parts = []
    for s in (-1, 1):
        for at, r in (((0.038 * s, 0.205, 0.225), 0.034), ((0.085 * s, 0.17, 0.225), 0.02),
                      ((0.032 * s, 0.16, 0.262), 0.017), ((0.07 * s, 0.12, 0.257), 0.015)):
            parts.append(ball(at, (r, r, r), 10, 6))
    return join(parts, "spider_eyes")


def leg_upper():
    """Hip to knee, the hip at the origin."""
    return tube([(0, 0, 0), KNEE * 0.5 + Vector((0, 0, 0.025)), KNEE], [0.022, 0.024, 0.019])


def leg_lower():
    """Knee to foot, the knee at the origin, so the game can bend it."""
    return tube([(0, 0, 0), FOOT * 0.3 + Vector((0.035, 0, 0)), FOOT * 0.7 + Vector((0.025, 0, 0)), FOOT],
                [0.019, 0.017, 0.011, 0.004])


# ---------- the queen: she kicks captured spiders home ----------

QUEEN_ABDOMEN, QUEEN_R = Vector((0, -0.27, 0.31)), Vector((0.2, 0.28, 0.19))
QUEEN_KNEE, QUEEN_FOOT = Vector((0.24, 0, 0.2)), Vector((0.23, 0, -0.42))
QUEEN_HIPS = [(0.085, 0.18, 58), (0.105, 0.13, 20), (0.105, 0.075, -18), (0.085, 0.02, -54)]


def on_queen(v, phi, lift=1.015):
    r = math.sqrt(max(0.0, 1 - v * v))
    offset = Vector((r * math.sin(phi) * QUEEN_R.x, v * QUEEN_R.y, r * math.cos(phi) * QUEEN_R.z))
    return QUEEN_ABDOMEN + offset * lift


def queen_body():
    """Heavier than the others, with a row of thorns on each side of the abdomen and long fangs."""
    parts = [ball(QUEEN_ABDOMEN, QUEEN_R, 36, 22), ball((0, 0.1, 0.23), (0.135, 0.15, 0.095), 28, 16),
             ball((0, -0.03, 0.235), (0.06, 0.08, 0.055), 14, 8)]
    for s in (-1, 1):
        for v in (0.55, 0.2, -0.15, -0.5):
            foot, out = on_queen(v, s * 0.95, 0.97), on_queen(v, s * 0.95, 1.0) - QUEEN_ABDOMEN
            parts.append(tube([foot, foot + out.normalized() * 0.04, foot + out.normalized() * 0.075 + Vector((0, -0.02, 0.012))],
                              [0.022, 0.013, 0.002], 6))
        parts.append(tube([(0.042 * s, 0.215, 0.215), (0.052 * s, 0.275, 0.165), (0.03 * s, 0.27, 0.075)], [0.032, 0.028, 0.004]))
        parts.append(tube([(0.08 * s, 0.205, 0.21), (0.115 * s, 0.29, 0.235), (0.1 * s, 0.345, 0.14)], [0.018, 0.017, 0.009], 6))
    return join(parts, "queen_body")


def queen_marking():
    """A golden hourglass with a chevron in front of it and one behind."""
    def patch(rows):
        n, verts, faces = 12, [], []
        for v, half in rows:
            verts += [on_queen(v, half * (2 * i / n - 1)) for i in range(n + 1)]
        for r in range(len(rows) - 1):
            for i in range(n):
                a = r * (n + 1) + i
                faces.append((a, a + n + 1, a + n + 2, a + 1))
        o = mesh("patch", verts, faces)
        if o.data.polygons[0].normal.z < 0:
            o.data.flip_normals()
        return o

    parts = [patch([(0.34, 0.40), (0.24, 0.27), (0.12, 0.11), (0.05, 0.06), (-0.02, 0.11), (-0.14, 0.29), (-0.26, 0.44)])]
    for v0 in (0.66, -0.42):
        verts, faces, n = [], [], 16
        for i in range(n + 1):
            u = 2 * i / n - 1
            w = 0.1 * (1 - 0.7 * abs(u))
            verts += [on_queen(v0 - 0.22 * abs(u) + w / 2, u * 0.75), on_queen(v0 - 0.22 * abs(u) - w / 2, u * 0.75)]
        faces = [(2 * i, 2 * i + 1, 2 * i + 3, 2 * i + 2) for i in range(n)]
        o = mesh("chevron", verts, faces)
        if o.data.polygons[0].normal.z < 0:
            o.data.flip_normals()
        parts.append(o)
    return join(parts, "queen_marking")


def queen_eyes():
    parts = []
    for s in (-1, 1):
        for at, r in (((0.045 * s, 0.225, 0.268), 0.036), ((0.098 * s, 0.185, 0.27), 0.022),
                      ((0.1 * s, 0.135, 0.295), 0.016)):
            parts.append(ball(at, (r, r, r), 14, 8))
    return join(parts, "queen_eyes")


def queen_crown():
    """A band with seven points, a pearl on each."""
    parts, n, at = [], 7, Vector((0, 0.1, 0.318))
    parts.append(ring(0.082, 0.011, 0, 28, 6))
    parts.append(ring(0.087, 0.008, 0.028, 28, 6))
    for i in range(n):
        a = 2 * math.pi * i / n + math.pi / 2
        c, s = math.cos(a), math.sin(a)
        parts.append(tube([(0.084 * c, 0.084 * s, 0), (0.09 * c, 0.09 * s, 0.05), (0.102 * c, 0.102 * s, 0.105)], [0.024, 0.017, 0.004], 6))
        parts.append(ball((0.103 * c, 0.103 * s, 0.112), (0.013, 0.013, 0.013), 8, 6))
    o = join(parts, "queen_crown")
    for v in o.data.vertices:
        v.co += at
    return o


def queen_upper():
    return tube([(0, 0, 0), QUEEN_KNEE * 0.5 + Vector((0, 0, 0.035)), QUEEN_KNEE], [0.028, 0.032, 0.024])


def queen_lower():
    return tube([(0, 0, 0), QUEEN_FOOT * 0.3 + Vector((0.05, 0, 0)), QUEEN_FOOT * 0.7 + Vector((0.035, 0, 0)), QUEEN_FOOT],
                [0.024, 0.022, 0.014, 0.004])


# ---------- the board ----------

def tile():
    o = bevelled((0.94, 0.94, 0.12), 0.035, 3, "tile")
    for v in o.data.vertices:
        v.co.z -= 0.06            # the top face is at height 0
    return o


def egg_sac():
    """Question square: an egg sac on a silk pad, held by threads."""
    sac = ball((0, 0, 0.2), (0.17, 0.17, 0.19), 24, 16)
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
    o = ball((0, 0, 0.17), (0.17, 0.17, 0.17), 24, 16)
    for v in o.data.vertices:
        k = max(0.0, (v.co.z - 0.17) / 0.17)
        v.co.x *= 1 - 0.55 * k * k
        v.co.y *= 1 - 0.55 * k * k
        v.co.z += 0.15 * k * k
    return o


def web(radius, spokes, turns, thick, name, bends=4):
    """An orb web: straight spokes, and threads that sag toward the middle between them."""
    parts = []
    for i in range(spokes):
        a = 2 * math.pi * i / spokes
        parts.append(tube([(0, 0, thick), (radius * math.cos(a), radius * math.sin(a), thick)], [thick, thick], 5))
    for t in range(1, turns + 1):
        r = radius * t / (turns + 0.35)
        for i in range(spokes):
            a, b = 2 * math.pi * i / spokes, 2 * math.pi * (i + 1) / spokes
            pts = []
            for j in range(bends + 1):
                k = j / bends
                sag = r * (1 - 0.16 * 4 * k * (1 - k))
                pts.append((sag * math.cos(a + (b - a) * k), sag * math.sin(a + (b - a) * k), thick))
            parts.append(tube(pts, [thick * 0.7] * len(pts), 4))
    return join(parts, name)


def nest():
    """A castle's wall: three strands of silk wound around each other."""
    parts, n = [], 96
    for k in range(3):
        pts = []
        for i in range(n + 1):
            a = 2 * math.pi * i / n
            twist = 9 * a + 2 * math.pi * k / 3
            r = 2.08 + 0.09 * math.cos(twist)
            pts.append((r * math.cos(a), r * math.sin(a), 0.14 + 0.08 * math.sin(twist)))
        parts.append(tube(pts, [0.085] * (n + 1), 6))
    return join(parts, "nest")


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
            parts.append(ball(n * 0.5 + u * a + w * b, flat, 10, 6))
    return join(parts, "die_pips")


# ---------- export ----------

MODELS = {
    "spider_body": spider_body, "spider_marking": spider_marking, "spider_eyes": spider_eyes,
    "leg_upper": leg_upper, "leg_lower": leg_lower,
    "queen_body": queen_body, "queen_marking": queen_marking, "queen_eyes": queen_eyes, "queen_crown": queen_crown,
    "queen_upper": queen_upper, "queen_lower": queen_lower,
    "tile": tile, "egg_sac": egg_sac, "egg_silk": egg_silk, "dewdrop": dewdrop, "nest": nest,
    "web_small": lambda: web(0.40, 8, 3, 0.012, "web_small"),
    "web_large": lambda: web(12.0, 24, 13, 0.03, "web_large"),
    "die_body": die_body, "die_pips": die_pips,
}


def export(name):
    clear()
    o = MODELS[name]()
    bpy.ops.object.select_all(action="DESELECT")
    o.select_set(True)
    bpy.context.view_layer.objects.active = o
    o.data.calc_loop_triangles()
    bpy.ops.wm.obj_export(filepath=os.path.join(OUT, name + ".obj"), export_selected_objects=True,
                          export_materials=False, export_uv=False, export_normals=True,
                          export_triangulated_mesh=True, forward_axis="NEGATIVE_Z", up_axis="Y")
    print(f"MODEL {name}: {len(o.data.loop_triangles)} triangles, size "
          + " x ".join(f"{d:.2f}" for d in o.dimensions))


# ---------- pictures ----------

def material(name, rgb, rough=0.4, metal=0.0):
    def linear(c):
        c /= 255
        return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    p = next(n for n in m.node_tree.nodes if n.type == "BSDF_PRINCIPLED")
    p.inputs["Base Color"].default_value = (*[linear(c) for c in rgb], 1)
    p.inputs["Roughness"].default_value = rough
    p.inputs["Metallic"].default_value = metal
    return m


def place(o, at, mat, turn=0.0):
    o.location = Vector(at) + o.location
    o.rotation_euler.z = turn
    o.data.materials.clear()
    o.data.materials.append(mat)
    return o


def standing_spider(at, color, silk, black, turn=0.0):
    root = bpy.data.objects.new("spider", None)
    bpy.context.collection.objects.link(root)
    parts = [place(spider_body(), (0, 0, 0), color), place(spider_marking(), (0, 0, 0), silk),
             place(spider_eyes(), (0, 0, 0), black)]
    for side in (-1, 1):
        for x, y, yaw in HIPS:
            hip = bpy.data.objects.new("hip", None)
            bpy.context.collection.objects.link(hip)
            hip.location = (x * side, y, 0.17)
            hip.rotation_euler.z = math.radians(yaw if side > 0 else 180 - yaw)
            hip.parent = root
            for part, pos in ((leg_upper(), (0, 0, 0)), (leg_lower(), KNEE)):
                place(part, pos, color)
                part.parent = hip
    for p in parts:
        p.parent = root
    root.location = at
    root.rotation_euler.z = turn


def standing_queen(at, turn, size):
    root = bpy.data.objects.new("queen", None)
    bpy.context.collection.objects.link(root)
    dark, gold = material("queen", (58, 14, 34), 0.25), material("queen gold", (222, 178, 84), 0.3, 0.7)
    parts = [place(queen_body(), (0, 0, 0), dark), place(queen_marking(), (0, 0, 0), gold),
             place(queen_eyes(), (0, 0, 0), material("ruby", (200, 24, 40), 0.05)), place(queen_crown(), (0, 0, 0), gold)]
    for side in (-1, 1):
        for x, y, yaw in QUEEN_HIPS:
            hip = bpy.data.objects.new("hip", None)
            bpy.context.collection.objects.link(hip)
            hip.location = (x * side, y, 0.22)
            hip.rotation_euler.z = math.radians(yaw if side > 0 else 180 - yaw)
            hip.parent = root
            for part, pos in ((queen_upper(), (0, 0, 0)), (queen_lower(), QUEEN_KNEE)):
                place(part, pos, dark)
                part.parent = hip
    for p in parts:
        p.parent = root
    root.location, root.rotation_euler.z, root.scale = at, turn, (size, size, size)


def shoot(path, eye, target, lens, size, samples=48):
    bpy.ops.object.camera_add(location=eye)
    cam = bpy.context.object
    cam.data.lens = lens
    cam.rotation_euler = (Vector(target) - Vector(eye)).to_track_quat("-Z", "Y").to_euler()
    sc = bpy.context.scene
    sc.camera = cam
    for at, power, width in (((2.5, 3, 4), 420, 2.0), ((-3, 1, 2.5), 160, 2.5), ((0, -3.5, 3), 200, 1.5)):
        bpy.ops.object.light_add(type="AREA", location=at)
        light = bpy.context.object
        light.data.energy, light.data.size = power, width
        light.rotation_euler = (Vector(target) - Vector(at)).to_track_quat("-Z", "Y").to_euler()
    sc.render.engine = "CYCLES"
    sc.cycles.samples = samples
    sc.render.film_transparent = True
    sc.view_settings.view_transform = "Standard"
    sc.render.resolution_x, sc.render.resolution_y = size
    sc.render.image_settings.file_format = "PNG"
    sc.render.image_settings.color_mode = "RGBA"
    sc.render.filepath = path
    bpy.ops.render.render(write_still=True)
    print("PICTURE", path)


def preview(path):
    """All the models on dark tiles, seen from about where the game's camera is."""
    clear()
    black, silk = material("black", (18, 14, 18), 0.08), material("silk", (240, 228, 200), 0.5)
    stone, gold = material("stone", (74, 58, 66), 0.7), material("gold", (201, 162, 75), 0.35, 0.6)
    colors = [material(n, c, 0.35) for n, c in (("red", (196, 40, 52)), ("green", (46, 150, 88)),
                                                ("yellow", (232, 176, 40)), ("blue", (48, 104, 200)))]
    for i in range(4):
        for j in range(2):
            place(tile(), (i - 1.5, 0.5 - j, 0), stone)
    standing_queen((0, 2.6, 0), math.pi * 1.06, 2.9)
    for i, turn in enumerate((math.pi, math.pi * 0.8, math.pi * 1.25, 0)):
        standing_spider((i - 1.5, 0.5, 0), colors[i], silk, black, turn)
    place(egg_sac(), (-1.5, -0.5, 0), colors[1])
    place(egg_silk(), (-1.5, -0.5, 0), silk)
    place(dewdrop(), (-0.5, -0.5, 0), material("dew", (142, 91, 208), 0.05))
    place(MODELS["web_small"](), (0.5, -0.5, 0), gold)
    for part, mat in ((die_body(), silk), (die_pips(), black)):
        part.scale = (0.55, 0.55, 0.55)
        place(part, (1.5, -0.5, 0.28), mat, 0.5)
    shoot(path, (0, -5.4, 5.6), (0, 0.9, 0.2), 42, (1200, 900))


def hero(path):
    """The picture for the main menu."""
    clear()
    standing_spider((0, 0, 0), material("wine", (122, 28, 48), 0.3), material("gold", (214, 176, 92), 0.35, 0.5),
                    material("black", (18, 14, 18), 0.06), 0)
    place(web(2.2, 18, 11, 0.006, "web", 8), (0, 0, -0.01), material("silk", (201, 170, 110), 0.4, 0.4))
    shoot(path, (0.95, 1.5, 0.95), (0, 0.03, 0.09), 46, (900, 600), 96)


for model in MODELS:
    export(model)
hero(os.path.join(OUT, "spider_hero.png"))
if PREVIEW:
    preview(PREVIEW)
