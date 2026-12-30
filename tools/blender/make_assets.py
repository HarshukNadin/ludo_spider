"""Builds the 3D models of the spider board (CR-35) in Blender and exports them as OBJ files.

Run from the project folder (Blender 4 or newer):
    blender -b --factory-startup -P tools/blender/make_assets.py -- src/View/models
It also renders spider_hero.png, the picture for the main menu, in the same colors.

Everything is modelled in code here; nothing is downloaded. There is one OBJ per material, because the
game colors each part itself (a player's color for the body, black for the eyes, silk for the markings).

Units: one board square is 1 x 1. Blender is Z-up and the spider faces +Y. OBJ x, y, z = Blender x, z, -y.
"""
import math
import os
import sys

import bpy
from mathutils import Vector

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import garden
import queen

ARGS = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else ["models"]
OUT = os.path.abspath(ARGS[0])
os.makedirs(OUT, exist_ok=True)

# The spider's measurements. All eight feet stay inside one square.
ABDOMEN_AT, ABDOMEN_R = Vector((0, -0.175, 0.235)), Vector((0.180, 0.212, 0.168))
HEAD_AT, HEAD_R = Vector((0, 0.115, 0.215)), Vector((0.158, 0.140, 0.122))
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

def on_abdomen(v, phi, lift=1.02):
    """A point on the abdomen: v runs from back (-1) to front (1), phi goes around it from the top."""
    r = math.sqrt(max(0.0, 1 - v * v))
    n = Vector((r * math.sin(phi), v, r * math.cos(phi))) * lift
    return ABDOMEN_AT + Vector((n.x * ABDOMEN_R.x, n.y * ABDOMEN_R.y, n.z * ABDOMEN_R.z))


def big(o, size=1.32):
    """A big head on a small body, as manga draws something cute: everything on the head grows from the neck."""
    neck = Vector((0, 0.05, 0.165))
    for v in o.data.vertices:
        v.co = neck + (v.co - neck) * size
    return o


def spider_body():
    """Only the round parts: the light line goes around them."""
    return join([ball(ABDOMEN_AT, ABDOMEN_R, 32, 20), big(ball(HEAD_AT, HEAD_R, 32, 20))], "spider_body")


def spider_face():
    """The neck, two small fangs and two short feelers."""
    parts = [ball((0, -0.005, 0.195), (0.05, 0.06, 0.045), 12, 8)]
    for s in (-1, 1):
        parts.append(big(tube([(0.026 * s, 0.222, 0.155), (0.029 * s, 0.243, 0.135), (0.024 * s, 0.243, 0.112)],
                              [0.017, 0.014, 0.004])))
        parts.append(bent([Vector((0.10 * s, 0.215, 0.13)), Vector((0.120 * s, 0.285, 0.135)), Vector((0.105 * s, 0.315, 0.075))],
                          [0.026, 0.026, 0.022], 7, 8))
    return join(parts, "spider_face")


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
    """Two big anime eyes and two small ones above them, seen well from the board's camera."""
    parts = []
    for s in (-1, 1):
        parts.append(ball((0.074 * s, 0.176, 0.272), (0.066, 0.052, 0.072), 24, 16))
        parts.append(ball((0.042 * s, 0.105, 0.334), (0.020, 0.018, 0.016), 10, 6))
    return big(join(parts, "spider_eyes"))


def spider_iris():
    return big(join([ball((0.074 * s, 0.1865, 0.258), (0.053, 0.0475, 0.050), 22, 14) for s in (-1, 1)], "spider_iris"))


def spider_shine():
    parts = []
    for s in (-1, 1):
        parts.append(ball((0.074 * s + 0.020, 0.205, 0.308), (0.025, 0.019, 0.025), 16, 10))
        parts.append(ball((0.074 * s - 0.018, 0.225, 0.252), (0.012, 0.009, 0.012), 10, 8))
    head = big(join(parts, "spider_shine"))
    # A wet light on the abdomen, a long one and a drop next to it.
    long = [on_abdomen(v, -0.62 + 0.10 * abs(v - 0.2), 1.0) for v in (0.52, 0.38, 0.22, 0.06, -0.06)]
    parts = [head, tube(long, [0.004, 0.013, 0.016, 0.013, 0.004], 8), ball(on_abdomen(-0.26, -0.56, 1.0), (0.012, 0.014, 0.012), 10, 8)]
    return join(parts, "spider_shine")


def spider_blush():
    return big(join([ball((0.122 * s, 0.186, 0.200), (0.029, 0.022, 0.015), 16, 10) for s in (-1, 1)], "spider_blush"))


def leg_upper():
    """Hip to knee, the hip at the origin."""
    return bent([Vector((0, 0, 0)), KNEE * 0.5 + Vector((0, 0, 0.032)), KNEE], [0.034, 0.039, 0.034], 7)


def leg_lower():
    """Knee to foot, the knee at the origin, so the game can bend it."""
    return bent([Vector((0, 0, 0)), FOOT * 0.3 + Vector((0.038, 0, 0)), FOOT * 0.7 + Vector((0.026, 0, 0)), FOOT],
                [0.034, 0.034, 0.027, 0.020], 10)


# ---------- the queen (queen.py) wears this ----------

def queen_crown():
    """A band with seven points, a pearl on each."""
    parts, n, at = [], 7, Vector((0, 0.115, 0.335))
    parts.append(ring(0.068, 0.008, 0, 20, 4))
    parts.append(ring(0.071, 0.006, 0.022, 20, 4))
    for i in range(n):
        a = 2 * math.pi * i / n + math.pi / 2
        c, s = math.cos(a), math.sin(a)
        parts.append(tube([(0.069 * c, 0.069 * s, 0), (0.075 * c, 0.075 * s, 0.045), (0.085 * c, 0.085 * s, 0.095)], [0.019, 0.013, 0.003], 6))
        parts.append(ball((0.086 * c, 0.086 * s, 0.1), (0.01, 0.01, 0.01), 6, 4))
    o = join(parts, "queen_crown")
    for v in o.data.vertices:
        v.co += at
    return o


# ---------- the board ----------

def tile():
    """Only the top, its sloped edge and the sides: a board has up to 225 of these, so every face counts."""
    verts, faces = [], []
    for half, z in ((0.435, 0.0), (0.47, -0.04), (0.47, -0.30)):
        verts += [(-half, -half, z), (half, -half, z), (half, half, z), (-half, half, z)]
    for ring_ in (0, 4):
        for k in range(4):
            a, b = ring_ + k, ring_ + (k + 1) % 4
            faces.append((a, a + 4, b + 4, b))
    o = mesh("tile", verts, [(0, 1, 2, 3)] + faces)
    for p in o.data.polygons:
        p.use_smooth = False      # hard edges, or the shadow of the side runs over the top
    return o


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


def nest():
    """A castle's wall: three strands of silk wound around each other."""
    parts, n = [], 44
    for k in range(3):
        pts = []
        for i in range(n + 1):
            a = 2 * math.pi * i / n
            twist = 9 * a + 2 * math.pi * k / 3
            r = 2.08 + 0.09 * math.cos(twist)
            pts.append((r * math.cos(a), r * math.sin(a), 0.14 + 0.08 * math.sin(twist)))
        parts.append(tube(pts, [0.09] * (n + 1), 4))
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
            parts.append(ball(n * 0.5 + u * a + w * b, flat, 10, 4))
    return join(parts, "die_pips")


# ---------- export ----------

MODELS = {
    "spider_body": spider_body, "spider_face": spider_face, "spider_marking": spider_marking, "spider_eyes": spider_eyes,
    "spider_iris": spider_iris, "spider_shine": spider_shine, "spider_blush": spider_blush,
    "leg_upper": leg_upper, "leg_lower": leg_lower,
    "queen_crown": queen_crown, "gate": garden.gate, "gate_cap": garden.gate_cap,
    "rocks": garden.rocks, "trunk": garden.trunk, "blossom": garden.blossom, "flowers": garden.flowers,
    "snow": garden.snow, "cracks": garden.cracks, "fall": garden.fall, "pine_wood": garden.pine_wood, "pine_leaves": garden.pine_leaves, "reeds": garden.reeds,
    "bark": garden.bark, "blossom_light": garden.blossom_light, "blossom_shade": garden.blossom_shade, "flower_hearts": garden.flower_hearts, "island": garden.island, "grass": garden.grass,
    "koi": garden.koi, "koi_patch": garden.koi_patch, "koi_tail": garden.koi_tail,
    "lantern": garden.lantern, "lantern_caps": garden.lantern_caps,
    "tile": tile, "egg_sac": egg_sac, "egg_silk": egg_silk, "dewdrop": dewdrop, "nest": nest,
    "web_small": lambda: web(0.40, 8, 3, 0.012, "web_small"),
    "web_large": lambda: web(12.0, 24, 13, 0.03, "web_large"),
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


# ---------- the picture for the main menu, colored like the game ----------

def emission(name, build):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    m.node_tree.nodes.clear()
    end = m.node_tree.nodes.new("ShaderNodeOutputMaterial")
    m.node_tree.links.new(build(m.node_tree), end.inputs["Surface"])
    return m


def cel(code, shade="2a1038", flat=False):
    """A flat color with a hard-edged shadow, whatever the lamps do."""
    def build(nt):
        add, link = nt.nodes.new, nt.links.new
        glow = add("ShaderNodeEmission")
        c = queen.linear(code)
        if flat:
            glow.inputs["Color"].default_value = (*c, 1)
            return glow.outputs[0]
        shape, dot, ramp = add("ShaderNodeNewGeometry"), add("ShaderNodeVectorMath"), add("ShaderNodeValToRGB")
        dot.operation = "DOT_PRODUCT"
        dot.inputs[1].default_value = Vector((-0.45, 0.45, 0.8)).normalized()
        ramp.color_ramp.interpolation = "CONSTANT"
        ramp.color_ramp.elements.new(0.94)
        s = queen.linear(shade)
        for e, (at, col) in zip(ramp.color_ramp.elements, ((0, queen.mix(c, s, 0.55)), (0.30, c), (0.94, queen.mix(c, (1, 1, 1), 0.55)))):
            e.position, e.color = at, (*col, 1)
        link(shape.outputs["Normal"], dot.inputs[0])
        link(dot.outputs["Value"], ramp.inputs["Fac"])
        link(ramp.outputs["Color"], glow.inputs["Color"])
        return glow.outputs[0]
    return emission("cel " + code, build)


def ink():
    """The outline: a slightly bigger copy of which only the far side is seen."""
    def build(nt):
        add, link = nt.nodes.new, nt.links.new
        side, glow, clear_, both = add("ShaderNodeNewGeometry"), add("ShaderNodeEmission"), add("ShaderNodeBsdfTransparent"), add("ShaderNodeMixShader")
        glow.inputs["Color"].default_value = (*queen.linear("1a0a1e"), 1)
        link(side.outputs["Backfacing"], both.inputs[0])
        link(glow.outputs[0], both.inputs[1])
        link(clear_.outputs[0], both.inputs[2])
        return both.outputs[0]
    return emission("ink", build)


def drawn(o, mat, line=0.0):
    if mat:
        o.data.materials.clear()
        o.data.materials.append(mat)
    if line:
        o.data.materials.append(bpy.data.materials.get("ink") or ink())
        s = o.modifiers.new("line", "SOLIDIFY")
        s.thickness, s.offset, s.use_flip_normals, s.material_offset, s.use_rim = line, 1, True, 1, False
    return o


def group(parts, at, turn, size):
    root = bpy.data.objects.new("group", None)
    bpy.context.collection.objects.link(root)
    for p in parts:
        p.parent = root
    root.location, root.rotation_euler.z, root.scale = at, turn, (size, size, size)


def on_hips(hips, height, build):
    """Eight legs; build() gives the parts of one."""
    legs = []
    for side in (-1, 1):
        for x, y, yaw in hips:
            hip = bpy.data.objects.new("hip", None)
            bpy.context.collection.objects.link(hip)
            hip.location = (x * side, y, height)
            hip.rotation_euler.z = math.radians(yaw if side > 0 else 180 - yaw)
            for part, pos in build():
                part.location = pos
                part.parent = hip
            legs.append(hip)
    return legs


def sock(code):
    """The lower legs are darker, as Board3D draws them."""
    return "".join(f"{round(0.72 * int(code[i:i + 2], 16) + 0.28 * int('2a1038'[i:i + 2], 16)):02x}" for i in (0, 2, 4))


def little_spider(at, code, turn, size=1.0):
    skin = cel(code)
    parts = [drawn(spider_body(), skin, 0.012), drawn(spider_face(), skin, 0.010), drawn(spider_marking(), cel("fff1d6", flat=True)), drawn(spider_eyes(), cel("23102c", flat=True)),
             drawn(spider_iris(), cel("ffb648", flat=True)), drawn(spider_shine(), cel("ffffff", flat=True)), drawn(spider_blush(), cel("ff9aa0", flat=True))]
    parts += on_hips(HIPS, 0.17, lambda: ((drawn(leg_upper(), skin, 0.010), (0, 0, 0)), (drawn(leg_lower(), cel(sock(code)), 0.010), KNEE)))
    group(parts, at, turn, size)


def big_queen(parts, at, turn, size):
    def copy(name):
        o = parts[name].copy()
        o.data = parts[name].data.copy()
        bpy.context.collection.objects.link(o)
        return drawn(o, None, 0.0065)
    whole = [copy("queen_body"), drawn(parts["queen_eyes"], cel("ff3355")), drawn(parts["queen_shine"], cel("ffffff", flat=True)),
             drawn(queen_crown(), cel("ffd36b", "a0452e"), 0.004)]
    whole += on_hips(queen.HIPS, queen.HIP_HEIGHT, lambda: ((copy("queen_upper"), (0, 0, 0)), (copy("queen_lower"), queen.KNEE)))
    for name in ("queen_body", "queen_upper", "queen_lower"):
        parts[name].hide_render = True
    group(whole, at, turn, size)


def disc(at, radius, mat):
    bpy.ops.mesh.primitive_circle_add(vertices=96, radius=radius, fill_type="NGON", location=at, rotation=(-math.pi / 2, 0, 0))
    bpy.context.object.data.materials.append(mat)


def shoot(path, eye, target, lens, size, samples=32):
    bpy.ops.object.camera_add(location=eye)
    cam = bpy.context.object
    cam.data.lens = lens
    cam.rotation_euler = (Vector(target) - Vector(eye)).to_track_quat("-Z", "Y").to_euler()
    sc = bpy.context.scene
    sc.camera = cam
    sc.render.engine = "CYCLES"
    sc.cycles.samples = samples
    sc.cycles.transparent_max_bounces = 32
    sc.render.film_transparent = True
    sc.view_settings.view_transform = "Standard"
    sc.render.resolution_x, sc.render.resolution_y = size
    sc.render.image_settings.file_format = "PNG"
    sc.render.image_settings.color_mode = "RGBA"
    sc.render.filepath = path
    bpy.ops.render.render(write_still=True)
    print("PICTURE", path)


def hero(path, queen_parts):
    """The queen in front of the moon, and the four players' spiders on her web."""
    disc((0.1, -3.4, 2.0), 1.95, cel("fff0c8", flat=True))
    for x, z, r in ((-0.8, 2.95, 0.30), (1.1, 2.5, 0.22), (0.75, 3.35, 0.15), (-1.35, 2.1, 0.17)):
        disc((x, -3.38, z), r, cel("f6dca6", flat=True))
    big_queen(queen_parts, (0, -1.0, 0.0), 0.10, 3.1)
    drawn(web(3.3, 20, 11, 0.012, "web", 8), cel("e3b765", flat=True)).location = (0, 0.3, -0.03)
    for x, y, code, turn in ((-1.35, 1.25, "e23b45", -0.25), (-0.46, 1.75, "ffc52e", -0.05), (0.46, 1.75, "37b768", 0.08), (1.35, 1.25, "3d79ea", 0.28)):
        little_spider((x, y, 0), code, turn, 1.35)
    shoot(path, (0.5, 7.4, 3.1), (0, -0.2, 1.12), 41, (1200, 960))


for model in MODELS:
    export(model)
clear()
queen_parts = queen.make(OUT)
for part, obj in queen_parts.items():
    write(part, obj, part in ("queen_body", "queen_upper", "queen_lower"))
hero(os.path.join(OUT, "spider_hero.png"), queen_parts)
