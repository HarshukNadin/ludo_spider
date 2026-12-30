"""Builds the dark look of the game (CR-40) in Blender: black stone, gold, embers and spiders with bristles.

Run from the project folder (Blender 5):
    blender -b --factory-startup -P tools/blender/dark.py -- src/View/models [spiders] [queen] [boards] [floor] [props] [webs]
Without a part it builds everything. Everything is modelled in code; nothing is downloaded.

The game itself has only simple light, so the light is worked out here and saved in the pictures.
Units and directions are the same as in make_assets.py: one square is 1 x 1, Z is up, a spider faces +Y.
"""
import json
import math
import os
import random
import sys

import bpy
from mathutils import Matrix, Vector

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import queen as shapes

ARGS = sys.argv[sys.argv.index("--") + 1:]
OUT, PARTS = os.path.abspath(ARGS[0]), ARGS[1:]
GLOWS = {"red": "ff1f2e", "green": "16d07a", "yellow": "ff9d14", "blue": "2f7bff"}
APRON = 1.2     # the board is this much longer in front, where the die lies: Board3D.APRON
CORNERS = [(-1, 1), (1, 1), (1, -1), (-1, -1)]
LAMPS = [(-12.2, 9.5), (-12.6, -6.0), (13.0, -5.0)]
PILLARS = [(-15, 13, 16), (-6, 19, 17), (17, 16, 16), (6, 24, 18), (-19, 2, 14), (21, 3, 14), (-16, 26, 18), (16, 30, 18)]


def clear():
    for o in list(bpy.data.objects):
        bpy.data.objects.remove(o, do_unlink=True)


# ---------- materials ----------

def material(name, base, rough=0.5, metal=0.0, glow=None, power=0.0, bump=0.0, scale=8.0, vary=0.0, coat=0.0):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    nt = m.node_tree
    p = nt.nodes["Principled BSDF"]
    for key, v in (("Base Color", (*base, 1)), ("Roughness", rough), ("Metallic", metal), ("Coat Weight", coat), ("Coat Roughness", 0.12)):
        p.inputs[key].default_value = v
    if glow:
        p.inputs["Emission Color"].default_value = (*glow, 1)
        p.inputs["Emission Strength"].default_value = power
    if bump or vary:
        at, n = nt.nodes.new("ShaderNodeNewGeometry"), nt.nodes.new("ShaderNodeTexNoise")
        n.inputs["Scale"].default_value, n.inputs["Detail"].default_value, n.inputs["Roughness"].default_value = scale, 9, 0.62
        b, r = nt.nodes.new("ShaderNodeBump"), nt.nodes.new("ShaderNodeMapRange")
        b.inputs["Strength"].default_value, b.inputs["Distance"].default_value = bump, 0.05
        for key, v in (("From Min", 0.3), ("From Max", 0.7), ("To Min", max(0.05, rough - vary)), ("To Max", min(1, rough + vary))):
            r.inputs[key].default_value = v
        nt.links.new(at.outputs["Position"], n.inputs["Vector"])
        nt.links.new(n.outputs[0], b.inputs["Height"])
        nt.links.new(b.outputs[0], p.inputs["Normal"])
        nt.links.new(n.outputs[0], r.inputs["Value"])
        nt.links.new(r.outputs[0], p.inputs["Roughness"])
    return m


def chitin(name, glow, power, base):
    """Dark shell. Where shapes.py painted gold, it glows."""
    m = material(name, base, 0.36, bump=0.35, scale=60, vary=0.16, coat=0.35)
    nt = m.node_tree
    paint, split, r = nt.nodes.new("ShaderNodeVertexColor"), nt.nodes.new("ShaderNodeSeparateColor"), nt.nodes.new("ShaderNodeMapRange")
    paint.layer_name = "skin"
    for key, v in (("From Min", 0.17), ("From Max", 0.42), ("To Max", power)):
        r.inputs[key].default_value = v
    p = nt.nodes["Principled BSDF"]
    p.inputs["Emission Color"].default_value = (*glow, 1)
    nt.links.new(paint.outputs[0], split.inputs[0])
    nt.links.new(split.outputs[0], r.inputs["Value"])
    nt.links.new(r.outputs[0], p.inputs["Emission Strength"])
    return m


# ---------- shapes ----------

class Heap:
    """Many simple shapes in one mesh, which is much faster than an object for each."""

    def __init__(self):
        self.verts, self.faces = [], []

    def add(self, verts, faces, place=None):
        n = len(self.verts)
        self.verts += [tuple(place @ Vector(v)) if place else tuple(v) for v in verts]
        self.faces += [tuple(i + n for i in f) for f in faces]
        return self

    def box(self, x, y, z, sx, sy, sz, turn=0.0):
        v = [(a * sx / 2, b * sy / 2, c * sz / 2) for a in (-1, 1) for b in (-1, 1) for c in (-1, 1)]
        return self.add(v, [(0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)],
                        Matrix.Translation((x, y, z)) @ Matrix.Rotation(turn, 4, "Z"))

    def frame(self, x, y, r, z, w, h=0.02):
        for a, b, sx, sy in ((0, r, 2 * r + w, w), (0, -r, 2 * r + w, w), (r, 0, w, 2 * r - w), (-r, 0, w, 2 * r - w)):
            self.box(x + a, y + b, z, sx, sy, h)
        return self

    def tower(self, x, y, rings, sides=24):
        """A round body; rings are (height, radius)."""
        v = [(x + r * math.cos(2 * math.pi * k / sides), y + r * math.sin(2 * math.pi * k / sides), z) for z, r in rings for k in range(sides)]
        f = [(i * sides + k, i * sides + (k + 1) % sides, (i + 1) * sides + (k + 1) % sides, (i + 1) * sides + k) for i in range(len(rings) - 1) for k in range(sides)]
        return self.add(v, f + [tuple(range((len(rings) - 1) * sides, len(rings) * sides))])

    def hoop(self, x, y, z, radius, thick, segments=48):
        v = [(x + (radius + s * thick) * math.cos(2 * math.pi * k / segments), y + (radius + s * thick) * math.sin(2 * math.pi * k / segments), z)
             for s in (-1, 1) for k in range(segments)]
        return self.add(v, [(k, segments + k, segments + (k + 1) % segments, (k + 1) % segments) for k in range(segments)])

    def strand(self, a, b, w):
        """A thread from a to b."""
        a, b = Vector(a), Vector(b)
        d = b - a
        turn = d.to_track_quat("X", "Z").to_matrix().to_4x4()
        v = [(k * d.length, w * math.cos(2.094 * i), w * math.sin(2.094 * i)) for k in (0, 1) for i in range(3)]
        return self.add(v, [(i, (i + 1) % 3, 3 + (i + 1) % 3, 3 + i) for i in range(3)], Matrix.Translation(a) @ turn)

    def net(self, middle, ends, rings, w, seed, torn=0.05, sag=0.10):
        """A web: threads from the middle to the ends, and rings that hang between them. The order of the ends goes around."""
        rnd, middle = random.Random(seed), Vector(middle)
        ends = [Vector(e) for e in ends]
        for e in ends:
            self.strand(middle, e, w * 1.25)
        for ring in range(1, rings + 1):
            k = (ring / (rings + 0.6)) ** 1.12
            for a, b in zip(ends, ends[1:] + ends[:1]):
                if rnd.random() < torn * (1 + 2 * k):
                    continue
                p, q = middle.lerp(a, k * rnd.uniform(0.985, 1.015)), middle.lerp(b, k)
                low = (p + q) / 2
                low += (middle - low) * sag
                for i in range(4):
                    t, u = i / 4, (i + 1) / 4
                    self.strand((1 - t) ** 2 * p + 2 * t * (1 - t) * low + t * t * q, (1 - u) ** 2 * p + 2 * u * (1 - u) * low + u * u * q, w)
        return self

    def make(self, name, m, bevel=0.0):
        me = bpy.data.meshes.new(name)
        me.from_pydata(self.verts, [], self.faces)
        o = bpy.data.objects.new(name, me)
        bpy.context.collection.objects.link(o)
        o.data.materials.append(m)
        if bevel:
            b = o.modifiers.new("edge", "BEVEL")
            b.width, b.segments, b.limit_method = bevel, 3, "ANGLE"
        return o


STRIP = 0.12


def bristles(o, n, length, seed):
    """Short stiff hairs that lean backward, one triangle each. They take the color of the skin below."""
    rnd, me = random.Random(seed), o.data
    skin = me.color_attributes["skin"].data
    verts, faces, colors = [], [], []
    for p in rnd.choices(list(me.polygons), [p.area for p in me.polygons], k=n):
        c = [me.vertices[i].co for i in p.vertices]
        a, b = rnd.random(), rnd.random()
        q = c[0].lerp(c[1], a).lerp(c[-1].lerp(c[2] if len(c) > 3 else c[1], a), b)
        d = (p.normal + Vector((rnd.uniform(-0.35, 0.35), rnd.uniform(-0.85, -0.25), rnd.uniform(-0.3, 0.3)))).normalized()
        size = length * rnd.uniform(0.5, 1.3)
        t = d.cross(Vector((0.3, 0.2, 1))).normalized() * size * 0.05
        i = len(verts)
        verts += [q - t, q + t, q + d * size]
        faces.append((i, i + 1, i + 2))
        colors += [tuple(skin[p.vertices[0]].color)[:3]] * 3
    o = shapes.new_mesh("bristles", verts, faces, colors)
    # The hairs share a narrow strip at the bottom of the picture; the rest belongs to the shell.
    place = o.data.uv_layers.new(name="UVMap").data
    across = max(1, math.ceil(math.sqrt(n / STRIP)))
    down = max(1, math.ceil(n / across))
    for i in range(n):
        x, y = i % across, i // across
        for k, (a, b) in enumerate(((0.1, 0.1), (0.9, 0.1), (0.5, 0.9))):
            place[3 * i + k].uv = ((x + a) / across, (y + b) / down * STRIP * 0.96)
    return o


# ---------- light, pictures and files ----------

def area(at, to, energy, color, size):
    data = bpy.data.lights.new("area", "AREA")
    data.energy, data.color, data.size = energy, shapes.linear(color), size
    o = bpy.data.objects.new("area", data)
    bpy.context.collection.objects.link(o)
    o.location = at
    o.rotation_euler = (Vector(to) - Vector(at)).to_track_quat("-Z", "Y").to_euler()


def cycles(samples):
    sc = bpy.context.scene
    sc.render.engine = "CYCLES"
    prefs = bpy.context.preferences.addons["cycles"].preferences
    prefs.compute_device_type = "METAL"
    prefs.get_devices()
    for d in prefs.devices:
        d.use = d.type == "METAL"
    sc.cycles.device, sc.cycles.samples, sc.cycles.use_denoising, sc.cycles.max_bounces = "GPU", samples, True, 4
    sc.cycles.use_auto_tile, sc.cycles.tile_size = True, 1024
    if sc.view_settings.view_transform != "Standard":
        sc.view_settings.view_transform, sc.view_settings.look = "AgX", "AgX - Medium High Contrast"
    sc.view_settings.exposure = 0.5
    sc.world = sc.world or bpy.data.worlds.new("night")
    sc.world.use_nodes = True
    sc.world.node_tree.nodes["Background"].inputs[0].default_value = (0.006, 0.007, 0.012, 1)
    return sc


def from_above(name, half, pixels, samples, front=0.0):
    """A picture of everything between -half and half, seen straight from above, and a little more in front."""
    sc = cycles(samples)
    data = bpy.data.cameras.new("above")
    data.type, data.ortho_scale, data.clip_end = "ORTHO", 2 * half + front, 200
    cam = bpy.data.objects.new("above", data)
    bpy.context.collection.objects.link(cam)
    cam.location = (0, -front / 2, 60)
    sc.camera = cam
    sc.render.resolution_x, sc.render.resolution_y = pixels, round(pixels * (2 * half + front) / (2 * half))
    sc.render.image_settings.file_format, sc.render.image_settings.quality = "JPEG", 91
    sc.render.filepath = os.path.join(OUT, name + ".jpg")
    bpy.ops.render.render(write_still=True)
    print("PICTURE", name)


def bake(o, name, pixels, samples):
    """Saves the finished colors of o, with light and shadow, and leaves the picture's name in the file list."""
    sc = cycles(samples)
    bpy.ops.object.select_all(action="DESELECT")
    o.select_set(True)
    bpy.context.view_layer.objects.active = o
    im = bpy.data.images.new(name, pixels, pixels)
    targets = []
    for m in o.data.materials:
        t = m.node_tree.nodes.new("ShaderNodeTexImage")
        t.image = im
        m.node_tree.nodes.active = t
        targets.append((m, t))
    sc.render.bake.margin = 6
    bpy.ops.object.bake(type="COMBINED")
    im.filepath_raw = os.path.join(OUT, name + ".png")
    im.file_format = "PNG"
    # save_render uses the same film look as the pictures from above.
    sc.render.image_settings.file_format = "PNG"
    im.save_render(os.path.join(OUT, name + ".png"))
    for m, t in targets:
        m.node_tree.nodes.remove(t)
    print("PICTURE", name)


def unwrap(o, strip=True):
    bpy.ops.object.select_all(action="DESELECT")
    o.select_set(True)
    bpy.context.view_layer.objects.active = o
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.uv.smart_project(angle_limit=math.radians(66), island_margin=0.004)
    bpy.ops.object.mode_set(mode="OBJECT")
    if strip:
        for loop in o.data.uv_layers.active.data:
            loop.uv.y = STRIP + (1 - STRIP) * loop.uv.y


def export(o, name):
    bpy.ops.object.select_all(action="DESELECT")
    o.select_set(True)
    bpy.context.view_layer.objects.active = o
    bpy.ops.wm.obj_export(filepath=os.path.join(OUT, name + ".obj"), export_selected_objects=True, export_materials=False,
                          export_triangulated_mesh=True, forward_axis="NEGATIVE_Z", up_axis="Y")
    print("MODEL", name, len(o.data.polygons))


# ---------- spiders ----------

def spider_parts(hairs, length):
    """Body and legs with their bristles, already unwrapped. The hairs share the pictures with the shell."""
    made = {}
    for i, (name, o, share) in enumerate((("body", shapes.body(), 1.0), ("upper", shapes.upper(), 0.10), ("lower", shapes.lower(), 0.10))):
        unwrap(o)
        o = shapes_join([o, bristles(o, int(hairs * share), length, i + 1)], name)
        for p in o.data.polygons:
            p.use_smooth = True
        made[name] = o
    return made


def shapes_join(objs, name):
    """Like shapes.join, but leaves the direction of the single triangles alone."""
    bpy.ops.object.select_all(action="DESELECT")
    for o in objs:
        o.select_set(True)
    bpy.context.view_layer.objects.active = objs[0]
    bpy.ops.object.join()
    objs[0].name = name
    return objs[0]


def spider_light():
    """From above and behind, warm, with a cold edge from the other side: as on the board."""
    area((-2.2, 2.0, 2.6), (0, 0, 0.2), 90, "ffd2a0", 1.2)
    area((2.4, 1.6, 1.6), (0, 0, 0.2), 80, "9fb2ff", 1.0)
    area((0, -2.6, 2.4), (0, 0, 0.2), 45, "ffe6cc", 2.0)


def spiders():
    clear()
    cycles(1).view_settings.view_transform = "Standard"
    spider_light()
    parts = spider_parts(700, 0.05)
    for name, o in parts.items():
        export(o, "small_" + name)
    for color, code in GLOWS.items():
        glow = shapes.linear(code)
        skin = chitin("skin " + color, glow, 1.5, tuple(0.02 + 0.34 * c for c in glow))
        for name, o in parts.items():
            o.data.materials.clear()
            o.data.materials.append(skin)
            for other in parts.values():
                other.hide_render = other is not o
            bake(o, f"small_{name}_{color}", 512 if name == "body" else 128, 48)


def queen():
    clear()
    spider_light()
    parts = spider_parts(7000, 0.034)
    skin = chitin("queen", shapes.linear("ff3a12"), 1.7, (0.034, 0.024, 0.023))
    for name, o in parts.items():
        export(o, "queen_" + name)
        o.data.materials.clear()
        o.data.materials.append(skin)
        for other in parts.values():
            other.hide_render = other is not o
        bake(o, "queen_" + name + "_skin", 1024 if name == "body" else 256, 32)


# ---------- the place ----------

def night_light(s):
    area((-13 * s, 16 * s, 17), (0, 0, 0), 5200 * s * s, "ffc78a", 5)
    area((15 * s, 17 * s, 10), (3, 3, 1), 6500 * s * s, "8fa4ff", 5)
    area((2, -17 * s, 13), (0, -1, 0), 1300 * s * s, "ffd9b8", 9)


def lamp_light(s):
    for x, y in LAMPS:
        data = bpy.data.lights.new("lamp", "POINT")
        data.energy, data.color, data.shadow_soft_size = 420 * s * s, shapes.linear("ff9a45"), 0.4
        o = bpy.data.objects.new("lamp", data)
        o.location = (x * s * 0.94, y * s * 0.94, 1.9)
        bpy.context.collection.objects.link(o)


def boards():
    """One picture of the board for each level, as the level decides which squares there are."""
    layouts = json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "boards.json")))
    for rings, level in enumerate(("easy", "medium", "hard")):
        clear()
        half = 7.5 + rings
        s = half / 7.5
        night_light(s)
        lamp_light(s)
        rnd = random.Random(rings)
        stone = material("stone", (0.026, 0.024, 0.027), 0.30, bump=0.35, scale=1.8, vary=0.16)
        tile = material("tile", (0.092, 0.084, 0.088), 0.38, bump=0.28, scale=3.5, vary=0.18)
        gold = material("gold", shapes.linear("c99a4a"), 0.28, 1.0, bump=0.15, scale=30, vary=0.12)
        Heap().box(0, -APRON / 2, -0.10, 2 * half + 1.0, 2 * half + 1.0 + APRON, 0.12).make("slab", stone, 0.05)
        lines, squares = Heap(), Heap()
        lines.frame(0, 0, half + 0.36, -0.02, 0.05)
        lines.frame(0, 0, half + 0.24, -0.03, 0.015)
        for x, y in layouts[level]:
            dz = rnd.uniform(-0.012, 0.012)
            squares.box(x - 7, 7 - y, 0.02 + dz, 0.93, 0.93, 0.12, rnd.uniform(-0.006, 0.006))
            lines.frame(x - 7, 7 - y, 0.40, 0.082 + dz, 0.012)
        plates = Heap()
        for (sx, sy), code in zip(CORNERS, GLOWS.values()):
            x, y = 4.5 * sx, 4.5 * sy
            plates.box(x, y, 0.02, 4.0, 4.0, 0.12)
            lines.frame(x, y, 1.74, 0.085, 0.014)
            light = Heap().frame(x, y, 1.88, 0.09, 0.035)
            for a, b in CORNERS:
                Heap().tower(x + 0.85 * a, y + 0.85 * b, [(0.0, 0.68), (0.10, 0.68), (0.115, 0.66)], 48).make("seat", tile)
                light.hoop(x + 0.85 * a, y + 0.85 * b, 0.121, 0.62, 0.016)
            light.make("light", material("light", (0, 0, 0), 0.4, glow=shapes.linear(code), power=5))
        # The middle, where every way ends: a web of gold in the stone.
        for k in range(8):
            lines.box(0, 0, 0.09, 2.6, 0.016, 0.02, k * math.pi / 8)
        for r in (0.3, 0.58, 0.88, 1.2):
            ring = [(r * math.cos(k * math.pi / 8), r * math.sin(k * math.pi / 8)) for k in range(16)]
            for (ax, ay), (bx, by) in zip(ring, ring[1:] + ring[:1]):
                lines.box((ax + bx) / 2, (ay + by) / 2, 0.09, math.hypot(bx - ax, by - ay), 0.016, 0.02, math.atan2(by - ay, bx - ax))
        silk = Heap()
        edge = half + 0.42
        for i, (sx, sy) in enumerate(CORNERS):
            low = -edge - (APRON if sy < 0 else 0)
            y = edge if sy > 0 else low
            size = 2.6 if (sx, sy) != (1, 1) else 4.6     # the mother spider sits behind the corner with the biggest web
            ends = [(sx * edge - sx * size * rnd.uniform(0.8, 1.1) * math.cos(a * math.pi / 12), y - sy * size * rnd.uniform(0.8, 1.1) * math.sin(a * math.pi / 12), 0.115) for a in range(7)]
            web = Heap().net((sx * edge, y, 0.115), ends, 7, 0.010, i, 0.10)
            silk.add(web.verts, web.faces)
        silk.make("silk", material("silk", (0.75, 0.70, 0.60), 0.4, glow=shapes.linear("e8dcc0"), power=0.30))
        squares.make("squares", tile, 0.035)
        plates.make("plates", stone, 0.04)
        lines.make("lines", gold)
        from_above("board_" + level, half + 0.5, 1536, 24, APRON)


def floor():
    clear()
    night_light(1)
    lamp_light(1)
    Heap().box(0, 10, -1.55, 120, 120, 1.0).make("floor", material("floor", (0.020, 0.019, 0.022), 0.62, bump=0.8, scale=0.8, vary=0.2))
    seams = Heap()
    for k in range(-9, 10):
        seams.box(4.5 * k, 0, -1.045, 0.035, 90, 0.012)
        seams.box(0, 4.5 * k, -1.045, 90, 0.035, 0.012)
    seams.make("seams", material("seams", (0.002, 0.002, 0.003), 0.9))
    # The mother spider's web covers the floor and goes under the board.
    rnd, silk = random.Random(9), Heap()
    middle = (9.6, 11.0, -1.03)
    ends = [(middle[0] + rnd.uniform(20, 31) * math.cos(2 * math.pi * k / 22), middle[1] + rnd.uniform(20, 31) * math.sin(2 * math.pi * k / 22), -1.03) for k in range(22)]
    silk.net(middle, ends, 24, 0.022, 2, 0.05)
    silk.net((-14, -4, -1.03), [(-14 + 6 * math.cos(k * math.pi / 7), -4 + 6 * math.sin(k * math.pi / 7), -1.03) for k in range(14)], 9, 0.015, 3, 0.08)
    silk.make("silk", material("silk", (0.75, 0.70, 0.60), 0.4, glow=shapes.linear("e8dcc0"), power=0.07))
    from_above("floor", 34, 2048, 24)


def props():
    """Pillars and lanterns in one model with one picture."""
    clear()
    night_light(1)
    lamp_light(1)
    rough = material("pillar", (0.040, 0.034, 0.031), 0.7, bump=0.9, scale=1.4, vary=0.2)
    fire = material("fire", (1, 0.4, 0.1), 0.5, glow=shapes.linear("ff8a2a"), power=9)
    solid, lit = Heap(), Heap()
    for x, y, h in PILLARS:
        solid.box(x, y, -0.5, 3.4, 3.4, 1.2).box(x, y, 0.25, 2.9, 2.9, 0.3)
        solid.tower(x, y, [(0.4, 1.3), (0.7, 1.3), (0.9, 1.15), (h * 0.5, 1.08), (h, 1.0)], 20)
    for x, y in LAMPS:
        solid.box(x, y, 0.0, 0.9, 0.9, 2.0).box(x, y, 1.95, 1.5, 1.5, 0.18).box(x, y, 2.12, 0.9, 0.9, 0.16).box(x, y, 1.06, 1.15, 1.15, 0.12)
        for a, b in CORNERS:
            solid.box(x + 0.38 * a, y + 0.38 * b, 1.48, 0.09, 0.09, 0.76)
        lit.box(x, y, 1.48, 0.62, 0.62, 0.7)
    a, b = solid.make("solid", rough), lit.make("lit", fire)
    o = shapes_join([a, b], "props")
    unwrap(o, False)
    export(o, "props")
    bake(o, "props_skin", 1024, 24)


def webs():
    """Torn webs between the pillars, from the pillars to the lanterns and over the mother spider's corner. The game draws them in one color."""
    clear()
    h = Heap()
    w = 0.028
    h.net((-10.6, 16.0, 5.2), [(-14, 13.4, 9.6), (-10.4, 16.2, 10.4), (-7, 18.5, 9.4), (-6.9, 18.6, 5.4), (-7, 18.5, 1.4), (-10.5, 16, 0.2), (-14, 13.4, 1.0), (-14, 13.5, 5.2)], 9, w, 1, 0.07)
    h.net((11.6, 19.8, 6.0), [(7, 23.4, 10.6), (11.6, 20, 11.4), (16, 16.8, 10.4), (16, 16.7, 6), (16, 16.8, 1.6), (11.6, 19.8, 0.6), (7, 23.4, 1.4), (7, 23.5, 6)], 9, w, 2, 0.07)
    h.net((19.2, 9.6, 4.6), [(17.2, 15, 8.8), (19, 9.8, 9.6), (21, 4.1, 8.4), (21, 4.1, 4.4), (21, 4.1, 0.8), (19, 9.6, -0.6), (17.2, 15, 0.8), (17.1, 15, 4.8)], 9, w, 3, 0.07)
    h.net((-17.2, 7.6, 4.2), [(-18.8, 3.1, 8.2), (-17, 7.6, 9), (-15.2, 12, 8.6), (-15.1, 12, 4.4), (-15.2, 12, 0.6), (-17, 7.6, -0.6), (-18.8, 3.1, 0.6), (-18.9, 3.1, 4.2)], 9, w, 4, 0.07)
    for x, y in LAMPS:
        side = 1 if x < 0 else -1
        h.net((x + side * 0.35, y - 0.4, 1.05), [(x + side * 0.7, y - 0.7, 1.9), (x + side * 2.4, y - 1.4, -1.0), (x + side * 0.4, y - 2.2, -1.0), (x - side * 0.7, y - 0.75, 1.9)], 6, 0.013, 5, 0.05)
    # Long threads from the dark to the board, on which nothing hangs yet.
    for a, b in (((-6, 19, 12), (-8, 8, 0)), ((17, 16, 11), (9.4, 8.4, 0)), ((6, 24, 13), (8.2, 9.4, 0)), ((21, 3, 9), (8.6, 7.4, 0)), ((-19, 2, 9), (-8, -4, 0))):
        h.strand(a, b, 0.018)
    export(h.make("webs", material("silk", (1, 1, 1))), "webs")


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    for part in (spiders, queen, boards, floor, props, webs):
        if not PARTS or part.__name__ in PARTS:
            part()
