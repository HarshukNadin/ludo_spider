"""Renders the scene behind the main menu (CR-40): the mother spider in front of her web, seen from close by.

Run from the project folder (Blender 5):
    blender -b --factory-startup -P tools/blender/menu_picture.py -- src/View/models [width] [samples]
It makes scene.jpg (the place) and three see-through pictures of the spider: her body and her two front legs,
which the game moves on their own. It prints where they belong and around which point the legs turn; that is in MenuScene.
"""
import json
import math
import os
import random
import sys

import bpy
from bpy_extras.object_utils import world_to_camera_view
from mathutils import Matrix, Vector

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import dark
import queen as shapes

WIDTH = int(dark.PARTS[0]) if dark.PARTS else 1920
SAMPLES = int(dark.PARTS[1]) if len(dark.PARTS) > 1 else 96
HEIGHT = round(WIDTH * 0.625)
rnd = random.Random(11)
place, body, legs = [], [], ([], [])


def put(o, m, group):
    o.data.materials.clear()
    o.data.materials.append(m)
    group.append(o)
    return o


def box(at, size, m, bevel=0.01, turn=0.0):
    bpy.ops.mesh.primitive_cube_add(size=1, location=at, rotation=(0, 0, turn))
    o = bpy.context.object
    o.scale = size
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    b = o.modifiers.new("bevel", "BEVEL")
    b.width, b.segments = bevel, 3
    return put(o, m, place)


def copy(o, m, at, group):
    c = o.copy()
    c.matrix_world = at
    c.data = o.data.copy()
    bpy.context.collection.objects.link(c)
    return put(c, m, group)


def strand(points, r, m):
    c = bpy.data.curves.new("strand", "CURVE")
    c.dimensions, c.bevel_depth, c.bevel_resolution = "3D", r, 1
    s = c.splines.new("POLY")
    s.points.add(len(points) - 1)
    for p, q in zip(s.points, points):
        p.co = (*q, 1)
    o = bpy.data.objects.new("strand", c)
    bpy.context.collection.objects.link(o)
    put(o, m, place)


def web(center, right, up, size, rings, spokes, r, m):
    """An old orb web: uneven threads that hang a little between the spokes, and some are gone."""
    ends = []
    for i in range(spokes):
        a = 2 * math.pi * (i + rnd.uniform(-0.18, 0.18)) / spokes
        ends.append((right * math.cos(a) + up * math.sin(a)) * size * rnd.uniform(0.9, 1.25))
        strand([center, center + ends[-1]], r * 1.3, m)
    for k in range(1, rings + 1):
        f = (k / rings) ** 0.85 * 0.9
        for i in range(spokes):
            if rnd.random() < 0.07:
                continue
            a, b = ends[i] * f, ends[(i + 1) % spokes] * f
            strand([center + a.lerp(b, t / 8) * (1 - 0.13 * math.sin(math.pi * t / 8)) for t in range(9)], r, m)


def mother(parts, eyes, skin, shine):
    """She faces the viewer, a little to the left, with her front legs raised."""
    at = Matrix.Rotation(math.radians(16), 4, "Z") @ Matrix.Translation((0, 0, 0.03)) @ Matrix.Rotation(math.radians(9), 4, "X")
    copy(parts["body"], skin, at, body)
    copy(eyes, shine, at, body)
    turns = {}
    for side in (1, -1):
        for i, (x, y, yaw) in enumerate(shapes.HIPS):
            a = yaw + rnd.uniform(-5, 5)
            lift = 34 if i == 0 else (6 if i == 1 else rnd.uniform(-4, 4))
            hip = at @ Matrix.Translation((x * side, y, shapes.HIP_HEIGHT)) @ Matrix.Rotation(math.radians(a if side > 0 else 180 - a), 4, "Z") \
                @ Matrix.Rotation(math.radians(-lift), 4, "Y")
            knee = hip @ Matrix.Translation(shapes.KNEE) @ Matrix.Rotation(math.radians(lift * (0.15 if i == 0 else 1)), 4, "Y")
            group = legs[side < 0] if i == 0 else body
            copy(parts["upper"], skin, hip, group)
            copy(parts["lower"], skin, knee, group)
            if i == 0:
                turns[side < 0] = hip.translation.copy()
    return turns


def build():
    stone = dark.material("stone", (0.030, 0.028, 0.030), 0.34, bump=0.5, scale=5, vary=0.2)
    tile = dark.material("tile", (0.045, 0.041, 0.043), 0.26, bump=0.35, scale=9, vary=0.16)
    pillar = dark.material("pillar", (0.050, 0.043, 0.038), 0.75, bump=1.0, scale=4, vary=0.2)
    gold = dark.material("gold", shapes.linear("c99a4a"), 0.25, 1, bump=0.15, scale=40, vary=0.12)
    silk = dark.material("silk", (0.75, 0.75, 0.8), 0.4, glow=shapes.linear("a9b8e8"), power=0.45)
    # The board she stands on: black tiles with thin gold frames.
    for i in range(-9, 8):
        for j in range(-9, 5):
            x, y = i * 0.34 + 0.05, j * 0.34 + 0.1
            box((x, y, -0.03 + rnd.uniform(-0.004, 0.004)), (0.325, 0.325, 0.06), tile, 0.012)
            for a, b, w, h in ((0, 0.135, 0.274, 0.004), (0, -0.135, 0.274, 0.004), (0.135, 0, 0.004, 0.274), (-0.135, 0, 0.004, 0.274)):
                box((x + a, y + b, 0.0012), (w, h, 0.004), gold, 0.0008)
    # Pieces of the four colors behind her and a die in front.
    parts = dark.spider_parts(26000, 0.030)
    eyes = shapes.eyes()
    for (x, y, turn), code in zip(((0.62, -1.25, -10), (-1.02, -1.05, 25), (-0.62, -1.62, 5), (1.12, -1.75, -15)), dark.GLOWS.values()):
        glow = shapes.linear(code)
        skin = dark.chitin("piece" + code, glow, 2.2, tuple(0.02 + 0.34 * c for c in glow))
        at = Matrix.Translation((x, y, 0)) @ Matrix.Rotation(math.radians(turn), 4, "Z") @ Matrix.Scale(0.42, 4)
        copy(parts["body"], skin, at, place)
        for side in (1, -1):
            for hx, hy, yaw in shapes.HIPS:
                hip = at @ Matrix.Translation((hx * side, hy, shapes.HIP_HEIGHT)) @ Matrix.Rotation(math.radians(yaw if side > 0 else 180 - yaw), 4, "Z")
                copy(parts["upper"], skin, hip, place)
                copy(parts["lower"], skin, hip @ Matrix.Translation(shapes.KNEE), place)
    d = Matrix.Translation((0.52, 0.80, 0.085)) @ Matrix.Rotation(0.55, 4, "Z")
    o = box((0, 0, 0), (0.17, 0.17, 0.17), dark.material("die", (0.018, 0.016, 0.018), 0.16, bump=0.1, scale=30, vary=0.06, coat=0.6), 0.02)
    o.matrix_world = d
    pip = dark.material("pip", shapes.linear("ffcf7a"), 0.25, 1, shapes.linear("ffb040"), 1.4)
    for face, spots in (((0, 0, 1), ((-1, -1), (1, 1), (-1, 1), (1, -1), (-1, 0), (1, 0))), ((0, 1, 0), ((-1, 1), (1, -1), (0, 0))), ((1, 0, 0), ((-1, 1), (1, -1))), ((-1, 0, 0), ((-1, -1), (-1, 1), (0, 0), (1, -1), (1, 1)))):
        f = Vector(face)
        u = Vector((1, 0, 0)) if abs(f.x) < 0.5 else Vector((0, 1, 0))
        for a, b in spots:
            bpy.ops.mesh.primitive_uv_sphere_add(radius=0.011, location=d @ (f * 0.0775 + u * a * 0.043 + f.cross(u) * b * 0.043))
            put(bpy.context.object, pip, place)
    # The hall: pillars, lanterns and her web in the moonlight.
    for x, y in ((-2.6, -3.0), (2.5, -3.4), (-1.1, -5.6), (4.4, -5.4), (-4.6, -5.0), (1.2, -7.0)):
        bpy.ops.mesh.primitive_cylinder_add(vertices=48, radius=0.34, depth=6, location=(x, y, 2.6))
        put(bpy.context.object, pillar, place)
        for z in (0.05, 0.22):
            box((x, y, z), (0.98 - z, 0.98 - z, 0.17), pillar, 0.03)
    fire = dark.material("fire", (1, 0.4, 0.1), 0.5, glow=shapes.linear("ff8a2a"), power=30)
    for x, y, z in ((-1.28, -1.35, 0.62), (0.80, -2.05, 0.80)):
        box((x, y, z / 2 - 0.1), (0.13, 0.13, z), pillar, 0.02)
        box((x, y, z + 0.06), (0.12, 0.12, 0.16), fire, 0.02)
        for a, b in ((-1, -1), (-1, 1), (1, -1), (1, 1)):
            box((x + a * 0.075, y + b * 0.075, z + 0.06), (0.018, 0.018, 0.2), gold, 0.003)
        box((x, y, z + 0.18), (0.26, 0.26, 0.04), pillar, 0.012)
        lamp = bpy.data.lights.new("lamp", "POINT")
        lamp.energy, lamp.color, lamp.shadow_soft_size = 26, shapes.linear("ff9a45"), 0.08
        at = bpy.data.objects.new("lamp", lamp)
        bpy.context.collection.objects.link(at)
        at.location = (x, y + 0.22, z + 0.08)
    web(Vector((0.05, -1.75, 1.02)), Vector((1, 0, 0)), Vector((0, 0.08, 1)).normalized(), 1.75, 17, 21, 0.0010, silk)
    # Moonlight in the mist at the far end of the hall.
    bpy.ops.mesh.primitive_plane_add(size=40, location=(0, -14, 6), rotation=(math.radians(90), 0, 0))
    put(bpy.context.object, dark.material("mist", (0, 0, 0), 1, glow=shapes.linear("3a4f96"), power=0.045), place)
    dust = dark.material("ground", (0.02, 0.02, 0.023), 0.3, bump=0.7, scale=3, vary=0.2)
    bpy.ops.mesh.primitive_plane_add(size=60, location=(0, -8, -0.35))
    put(bpy.context.object, dust, place)
    turns = mother(parts, eyes, dark.chitin("mother", shapes.linear("ff2408"), 0.13, (0.030, 0.021, 0.019)),
                   dark.material("eyes", (0.05, 0.002, 0.001), 0.04, glow=shapes.linear("ff1a06"), power=0.10, coat=1))
    for o in [*parts.values(), eyes]:
        o.hide_render = True
    # Moon behind her, a warm lamp from the left, a little light on her face.
    dark.area((0.5, -3.2, 3.2), (0, -0.1, 0.3), 260, "8ea6ff", 1.4)
    dark.area((1.9, -0.6, 1.3), (0, 0, 0.3), 34, "7f9bff", 0.7)
    dark.area((-1.6, 1.2, 1.3), (0, 0.1, 0.25), 34, "ffb878", 0.6)
    dark.area((0.4, 2.2, 0.35), (0, 0.2, 0.28), 7, "ffd9b8", 0.6)
    return turns


def look():
    sc = dark.cycles(SAMPLES)
    sc.view_settings.exposure = 0.35
    data = bpy.data.cameras.new("eye")
    data.lens_unit, data.angle, data.shift_x, data.shift_y = "FOV", math.radians(47), -0.145, 0.03
    data.clip_start = 0.02
    data.dof.use_dof, data.dof.focus_distance, data.dof.aperture_fstop = True, 1.72, 4.0
    cam = bpy.data.objects.new("eye", data)
    bpy.context.collection.objects.link(cam)
    cam.location = (0.10, 1.98, 0.50)
    cam.rotation_euler = (Vector((0, 0, 0.30)) - cam.location).to_track_quat("-Z", "Y").to_euler()
    sc.camera = cam
    sc.render.resolution_x, sc.render.resolution_y = WIDTH, HEIGHT
    return sc, cam


def show(sc, seen, name, clear):
    """Only what is in seen can be looked at; the rest still throws light and shadows."""
    for o in [*place, *body, *legs[0], *legs[1]]:
        o.visible_camera = any(o is s for s in seen)
    sc.render.film_transparent = clear
    f = sc.render.image_settings
    if clear:
        f.file_format, f.color_mode = "PNG", "RGBA"
    else:
        f.file_format, f.color_mode, f.quality = "JPEG", "RGB", 92
    sc.render.filepath = os.path.join(dark.OUT, name)
    bpy.ops.render.render(write_still=True)
    print("PICTURE", name, flush=True)
    return trim(sc.render.filepath) if clear else None


def trim(path):
    """Cuts the empty edge off a see-through picture. Returns where the rest was: x, y and width, as parts of the whole."""
    import numpy as np
    whole = bpy.data.images.load(path)
    w, h = whole.size
    p = np.empty(w * h * 4, dtype=np.float32)
    whole.pixels.foreach_get(p)
    p = p.reshape(h, w, 4)
    ys, xs = np.where(p[:, :, 3] > 0.004)
    x0, x1, y0, y1 = xs.min(), xs.max() + 1, ys.min(), ys.max() + 1
    part = bpy.data.images.new("part", int(x1 - x0), int(y1 - y0), alpha=True)
    part.pixels.foreach_set(p[y0:y1, x0:x1].copy().ravel())
    part.filepath_raw, part.file_format = path, "PNG"
    part.save()
    return [round(float(v), 5) for v in (x0 / w, (h - y1) / h, (x1 - x0) / w)]


if __name__ == "__main__":
    dark.clear()
    hips = build()
    scene, eye = look()
    bpy.context.view_layer.update()
    turn = {}
    for i, name in ((False, "left"), (True, "right")):
        v = world_to_camera_view(scene, eye, hips[i])
        turn[name] = [round(v.x, 4), round(1 - v.y, 4)]
    if "one" in dark.PARTS:
        show(scene, [*place, *body, *legs[0], *legs[1]], "all.jpg", False)
    else:
        show(scene, place, "scene.jpg", False)
        at = {"body": show(scene, body, "scene_body.png", True)}
        at["left"] = show(scene, legs[0], "scene_left.png", True) + turn["left"]
        at["right"] = show(scene, legs[1], "scene_right.png", True) + turn["right"]
        print("PLACES for MenuScene:", json.dumps(at), flush=True)
