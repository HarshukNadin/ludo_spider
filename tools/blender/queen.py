"""The queen spider (CR-35), after the Jorogumo, the spider queen of Japanese tales, colored like anime.

Used by make_assets.py. The body and the two leg parts each get a picture with a few flat colors and a
hard-edged shadow, baked in Blender. Directions and units are the same as in make_assets.py.
"""
import math
import os

import bpy
from mathutils import Vector

KNEE, FOOT = Vector((0.26, 0, 0.215)), Vector((0.24, 0, -0.435))   # hip to knee, knee to foot
HIP_HEIGHT = 0.22
HIPS = [(0.075, 0.185, 60), (0.092, 0.135, 22), (0.092, 0.075, -16), (0.075, 0.025, -56)]   # x, y, yaw
ABDOMEN = Vector((0, -0.29, 0.30))
DARK, BROWN, TAN, GOLD = (0.022, 0.006, 0.010), (0.075, 0.020, 0.024), (0.27, 0.13, 0.06), (0.50, 0.27, 0.07)


def mix(a, b, k):
    k = max(0.0, min(1.0, k))
    return tuple(x + (y - x) * k for x, y in zip(a, b))


def step(lo, hi, x):
    k = max(0.0, min(1.0, (x - lo) / (hi - lo)))
    return k * k * (3 - 2 * k)


def new_mesh(name, verts, faces, colors):
    me = bpy.data.meshes.new(name)
    me.from_pydata([tuple(v) for v in verts], [], faces)
    me.update()
    paint = me.color_attributes.new("skin", "FLOAT_COLOR", "POINT")
    for i, c in enumerate(colors):
        paint.data[i].color = (*c, 1)
    for p in me.polygons:
        p.use_smooth = True
    o = bpy.data.objects.new(name, me)
    bpy.context.collection.objects.link(o)
    return o


def lump(center, shape, color, segments, rings):
    """A closed round body; shape(v, phi) gives the point for v from back (-1) to front (1) around the y axis."""
    verts, faces, colors = [], [], []
    for r in range(rings + 1):
        v = -math.cos(math.pi * (0.02 + 0.96 * r / rings))
        for s in range(segments):
            phi = 2 * math.pi * s / segments - math.pi
            verts.append(Vector(center) + Vector(shape(v, phi)))
            colors.append(color(v, phi))
    for r in range(rings):
        for s in range(segments):
            a, b = r * segments + s, r * segments + (s + 1) % segments
            faces.append((a, a + segments, b + segments, b))
    faces.append(tuple(range(segments)))
    faces.append(tuple(reversed(range(rings * segments, (rings + 1) * segments))))
    return new_mesh("lump", verts, faces, colors)


def limb(points, radii, color, sides=10, fine=5):
    """A tapered limb through the points; color(k) gives the skin at k from 0 to 1 along it."""
    pts, rad = [], []
    n = len(points)
    for i in range(n - 1):
        p0, p1 = Vector(points[max(i - 1, 0)]), Vector(points[i])
        p2, p3 = Vector(points[i + 1]), Vector(points[min(i + 2, n - 1)])
        for j in range(fine):
            u = j / fine
            pts.append(0.5 * (2 * p1 + (p2 - p0) * u + (2 * p0 - 5 * p1 + 4 * p2 - p3) * u ** 2 + (3 * p1 - p0 - 3 * p2 + p3) * u ** 3))
            s = u * u * (3 - 2 * u)
            rad.append(radii[i] * (1 - s) + radii[i + 1] * s)
    pts.append(Vector(points[-1]))
    rad.append(radii[-1])
    verts, faces, colors = [], [], []
    for i, p in enumerate(pts):
        d = (pts[min(i + 1, len(pts) - 1)] - pts[max(i - 1, 0)]).normalized()
        side = d.cross(Vector((0, 1, 0)))
        side = d.cross(Vector((1, 0, 0))) if side.length < 0.2 else side
        side.normalize()
        up = side.cross(d).normalized()
        for k in range(sides):
            a = 2 * math.pi * k / sides
            verts.append(p + (side * math.cos(a) + up * math.sin(a)) * rad[i])
            colors.append(color(i / (len(pts) - 1)))
    for i in range(len(pts) - 1):
        for k in range(sides):
            a, b = i * sides + k, i * sides + (k + 1) % sides
            faces.append((a, b, b + sides, a + sides))
    faces.append(tuple(reversed(range(sides))))
    faces.append(tuple(range(len(verts) - sides, len(verts))))
    return new_mesh("limb", verts, faces, colors)


def join(objs, name):
    bpy.ops.object.select_all(action="DESELECT")
    for o in objs:
        o.select_set(True)
    bpy.context.view_layer.objects.active = objs[0]
    bpy.ops.object.join()
    o = objs[0]
    o.name = name
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.mesh.normals_make_consistent(inside=False)
    bpy.ops.object.mode_set(mode="OBJECT")
    return o


# ---------- the parts ----------

def abdomen_shape(v, phi):
    """An egg, widest behind the middle, slightly flat below, with two rows of small dents on top."""
    r = math.sqrt(max(0, 1 - v * v)) * (1 - 0.16 * v)
    dent = 0
    for at in (0.45, 0.1, -0.25):
        for s in (-1, 1):
            dent += 0.045 * math.exp(-((v - at) / 0.06) ** 2 - ((phi - s * 0.36) / 0.09) ** 2)
    r *= 1 - dent
    z = r * math.cos(phi)
    return 0.225 * r * math.sin(phi), 0.30 * v, 0.215 * z * (1 if z > 0 else 0.82)


def abdomen_color(v, phi):
    a = abs(phi)
    c = mix(DARK, BROWN, 0.5 + 0.5 * math.sin(9 * v + 5 * a) * math.sin(7 * a))
    leaf = 0.62 + 0.16 * math.sin(v * 17) - 0.45 * max(0, -v - 0.2)          # the wavy edge of the leaf pattern
    c = mix(c, TAN, 0.8 * math.exp(-((a - leaf) / 0.05) ** 2) * step(-0.95, -0.7, v) * step(0.95, 0.75, v))
    c = mix(c, GOLD, step(0.17, 0.10, a * (1.2 - 0.6 * v)) * step(-0.05, 0.1, v) * step(0.95, 0.75, v))   # the heart line
    if v < 0.02:
        chevron = ((-v + 0.42 * a) * 3.9) % 1.0
        c = mix(c, GOLD, step(0.0, 0.1, chevron) * step(0.46, 0.34, chevron) * step(leaf, leaf - 0.12, a) * step(-0.97, -0.8, v))
    return mix(c, TAN, 0.35 * step(1.6, 2.4, a) * (0.5 + 0.5 * math.sin(40 * v) * math.sin(25 * a)))


def carapace_shape(v, phi):
    """The front body: a raised head, and grooves that run from a pit in the middle to the legs."""
    r = math.sqrt(max(0, 1 - v * v)) * (1 - 0.18 * step(0.2, 1, v))
    z = r * math.cos(phi)
    x = r * math.sin(phi)
    groove = 0.0
    if z > 0:
        a = math.atan2(v + 0.15, x)
        d = math.hypot(v + 0.15, x)
        groove = 0.07 * (0.5 + 0.5 * math.cos(8 * a)) * step(0.05, 0.3, d) * step(1.0, 0.6, d) + 0.14 * math.exp(-(d / 0.1) ** 2)
    head = 0.25 * math.exp(-((v - 0.55) / 0.3) ** 2) * max(0, math.cos(phi))
    return 0.145 * x, 0.165 * v, 0.085 * (z * (1 - groove) + head)


def carapace_color(v, phi):
    x = math.sqrt(max(0, 1 - v * v)) * math.sin(phi)
    a, d = math.atan2(v + 0.15, x), math.hypot(v + 0.15, x)
    c = mix(BROWN, TAN, 0.35 + 0.25 * math.cos(8 * a + math.pi) * step(0.1, 0.4, d))
    c = mix(c, DARK, 0.85 * math.exp(-(d / 0.14) ** 2))
    return mix(c, GOLD, 0.55 * step(0.86, 0.97, d) * (1 if abs(phi) < 1.6 else 0))


def leg_color(bands):
    def color(k):
        c = mix(DARK, BROWN, 0.45 + 0.3 * math.sin(20 * k))
        for at, width in bands:
            c = mix(c, GOLD, 0.8 * math.exp(-((k - at) / width) ** 2))
        return c
    return color


def body():
    plain = leg_color([])
    parts = [lump(ABDOMEN, abdomen_shape, abdomen_color, 40, 26), lump((0, 0.105, 0.235), carapace_shape, carapace_color, 36, 20),
             limb([(0, -0.09, 0.235), (0, -0.035, 0.235), (0, 0.0, 0.235)], [0.045, 0.028, 0.045], plain, 10, 3),
             lump((0, 0.10, 0.185), lambda v, p: (0.085 * math.sqrt(1 - v * v) * math.sin(p), 0.12 * v, 0.04 * math.sqrt(1 - v * v) * math.cos(p)),
                  lambda v, p: DARK, 20, 10)]
    for s in (-1, 1):
        parts.append(limb([(0.036 * s, 0.225, 0.235), (0.044 * s, 0.275, 0.205), (0.043 * s, 0.283, 0.155), (0.036 * s, 0.27, 0.12)],
                          [0.026, 0.037, 0.034, 0.02], leg_color([(0.15, 0.1)]), 12))                    # jaw
        parts.append(limb([(0.038 * s, 0.275, 0.125), (0.036 * s, 0.283, 0.09), (0.02 * s, 0.262, 0.062)], [0.013, 0.009, 0.001],
                          lambda k: mix((0.10, 0.01, 0.01), (0.01, 0.004, 0.004), k * 2), 8))             # fang
        parts.append(limb([(0.07 * s, 0.215, 0.205), (0.11 * s, 0.275, 0.265), (0.13 * s, 0.335, 0.245), (0.13 * s, 0.36, 0.16),
                           (0.118 * s, 0.36, 0.105)], [0.017, 0.02, 0.016, 0.019, 0.006], leg_color([(0.45, 0.05), (0.72, 0.04)]), 9, 4))
        parts.append(limb([(0.022 * s, -0.575, 0.285), (0.026 * s, -0.615, 0.285), (0.022 * s, -0.645, 0.30)], [0.017, 0.012, 0.004], plain, 8, 3))
    return join(parts, "queen_body")


def upper():
    """Hip, thigh and the short piece before the knee."""
    k = KNEE
    return join([limb([(-0.02, 0, 0), k * 0.10, k * 0.2, k * 0.5 + Vector((-0.012, 0, 0.022)), k * 0.84 + Vector((-0.004, 0, 0.008)),
                       k * 0.9, k * 1.0], [0.027, 0.03, 0.021, 0.034, 0.024, 0.019, 0.025],
                      leg_color([(0.32, 0.03), (0.82, 0.035)]), 9, 3)], "queen_upper")


def lower():
    """From the knee down: shin, foot and a claw, each thinner than the one before."""
    f = FOOT
    return join([limb([(0, 0, 0), f * 0.12 + Vector((0.035, 0, 0.012)), f * 0.36 + Vector((0.052, 0, 0)), f * 0.52 + Vector((0.047, 0, 0)),
                       f * 0.56 + Vector((0.045, 0, 0)), f * 0.80 + Vector((0.022, 0, 0)), f * 0.84 + Vector((0.018, 0, 0)), f * 0.97, f * 1.0],
                      [0.025, 0.027, 0.023, 0.017, 0.0145, 0.0125, 0.0105, 0.008, 0.002],
                      leg_color([(0.1, 0.03), (0.47, 0.035), (0.76, 0.03)]), 9, 3)], "queen_lower")


def eyes():
    parts = []
    for s in (-1, 1):
        for x, y, z, r in ((0.030, 0.246, 0.290, 0.0290), (0.071, 0.222, 0.288, 0.017), (0.030, 0.222, 0.318, 0.012), (0.068, 0.205, 0.302, 0.011)):
            bpy.ops.mesh.primitive_uv_sphere_add(segments=14, ring_count=8, radius=r, location=(x * s, y, z))
            parts.append(bpy.context.object)
    bpy.ops.object.select_all(action="DESELECT")
    for o in parts:
        o.select_set(True)
    bpy.context.view_layer.objects.active = parts[0]
    bpy.ops.object.transform_apply(location=True)
    o = join(parts, "queen_eyes")
    for p in o.data.polygons:
        p.use_smooth = True
    return o


def shine():
    """White lights in the two big eyes."""
    parts = []
    for s in (-1, 1):
        for dx, dy, dz, r in ((0.010, 0.019, 0.016, 0.0095), (-0.010, 0.025, -0.006, 0.0045)):
            bpy.ops.mesh.primitive_uv_sphere_add(segments=10, ring_count=6, radius=r, location=(0.030 * s + dx, 0.246 + dy, 0.290 + dz))
            parts.append(bpy.context.object)
    bpy.ops.object.select_all(action="DESELECT")
    for o in parts:
        o.select_set(True)
    bpy.context.view_layer.objects.active = parts[0]
    bpy.ops.object.transform_apply(location=True)
    return join(parts, "queen_shine")


# ---------- baking the skin ----------

PALETTE = [(0.0, "2a1038"), (0.040, "5c1440"), (0.068, "8e1f45"), (0.20, "ffcf70")]


def linear(code):
    """An "rrggbb" color as Blender counts it."""
    parts = [int(code[i:i + 2], 16) / 255 for i in (0, 2, 4)]
    return tuple(c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4 for c in parts)


def flat_skin(o, size, out, palette):
    """Bakes a skin like an anime drawing: the painted colors become a few flat ones, with a hard shadow and light."""
    bpy.ops.object.select_all(action="DESELECT")
    o.select_set(True)
    bpy.context.view_layer.objects.active = o
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.uv.smart_project(angle_limit=math.radians(66), island_margin=0.012)
    bpy.ops.object.mode_set(mode="OBJECT")
    m = bpy.data.materials.new(o.name)
    m.use_nodes = True
    nt = m.node_tree
    nt.nodes.clear()
    add, link = nt.nodes.new, nt.links.new

    def steps(source, stops):
        r = add("ShaderNodeValToRGB")
        r.color_ramp.interpolation = "CONSTANT"
        while len(r.color_ramp.elements) < len(stops):
            r.color_ramp.elements.new(0.5)
        for e, (at, c) in zip(r.color_ramp.elements, stops):
            e.position, e.color = at, (*c, 1)
        link(source, r.inputs["Fac"])
        return r.outputs["Color"]

    paint, split, shape, dot = add("ShaderNodeVertexColor"), add("ShaderNodeSeparateColor"), add("ShaderNodeNewGeometry"), add("ShaderNodeVectorMath")
    paint.layer_name = "skin"
    link(paint.outputs["Color"], split.inputs[0])
    dot.operation = "DOT_PRODUCT"
    dot.inputs[1].default_value = Vector((-0.30, 0.25, 0.92)).normalized()
    link(shape.outputs["Normal"], dot.inputs[0])
    half = add("ShaderNodeMath")
    half.operation = "MULTIPLY_ADD"
    half.inputs[1].default_value = half.inputs[2].default_value = 0.5
    link(dot.outputs["Value"], half.inputs[0])
    flat = steps(split.outputs[0], [(at, linear(c)) for at, c in palette])
    light = steps(half.outputs[0], [(0.0, (0.36, 0.28, 0.55)), (0.60, (1, 1, 1)), (0.965, (1.0, 1.0, 1.0))])
    both, glow, end, target = add("ShaderNodeVectorMath"), add("ShaderNodeEmission"), add("ShaderNodeOutputMaterial"), add("ShaderNodeTexImage")
    both.operation = "MULTIPLY"
    link(flat, both.inputs[0])
    link(light, both.inputs[1])
    link(both.outputs[0], glow.inputs["Color"])
    link(glow.outputs[0], end.inputs["Surface"])
    o.data.materials.clear()
    o.data.materials.append(m)
    sc = bpy.context.scene
    sc.render.engine = "CYCLES"
    sc.cycles.samples = 16
    sc.render.bake.margin = 8
    im = bpy.data.images.new(o.name + "_skin", size, size)
    target.image = im
    nt.nodes.active = target
    bpy.ops.object.bake(type="EMIT")
    im.filepath_raw = os.path.join(out, o.name + "_skin.png")
    im.file_format = "PNG"
    im.save()
    nt.nodes.clear()
    glow, end, t = add("ShaderNodeEmission"), add("ShaderNodeOutputMaterial"), add("ShaderNodeTexImage")
    t.image = im
    link(t.outputs[0], glow.inputs["Color"])
    link(glow.outputs[0], end.inputs["Surface"])


def make(out):
    """@return every part by its file name; the caller adds the crown and exports them"""
    parts = {"queen_body": body(), "queen_upper": upper(), "queen_lower": lower(), "queen_eyes": eyes(), "queen_shine": shine()}
    flat_skin(parts["queen_body"], 1024, out, PALETTE)
    flat_skin(parts["queen_upper"], 256, out, PALETTE)
    flat_skin(parts["queen_lower"], 256, out, PALETTE)
    return parts
