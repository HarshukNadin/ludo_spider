"""Renders the opening of the game (CR-46): the mother spider wakes in the dark hall and comes up to the screen.

Run from the project folder (Blender 5):
    blender -b --factory-startup -P tools/blender/opening.py -- OUT [width] [samples] [first] [last] [step]
On a computer with 8 GB set CYCLES_CONCURRENT_STATES_FACTOR=0.2 first, and render some pictures at a time.
It writes OUT/f000.jpg and so on, 24 pictures a second. The game plays them itself: View/Opening.java.
"""
import math
import os
import random
import sys

import bpy
from mathutils import Matrix, Vector

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import dark
import queen as shapes

A = [int(x) for x in dark.PARTS]
WIDTH, SAMPLES, FIRST, LAST, STEP = (A + [1920, 32, 0, 167, 1][len(A):])[:5]
FPS, STRIDE, STANCE = 24, 0.46, 0.62
MOON = (420, 90)
rnd = random.Random(4)
UP, LOW = shapes.KNEE.length, shapes.FOOT.length
UP_AT, LOW_AT = math.atan2(shapes.KNEE.z, shapes.KNEE.x), math.atan2(shapes.FOOT.z, shapes.FOOT.x)
# Seconds and how far down the hall she is: she waits, walks, listens, walks on, creeps closer and leaps.
WAY = [(0, -5.6), (1.35, -5.6), (3.05, -2.5), (3.55, -2.42), (5.15, 0.55), (6.35, 1.02), (6.85, 1.40), (7, 1.42)]


def ease(t, table):
    for (a, x), (b, y) in zip(table, table[1:]):
        if t <= b:
            k = max(0, (t - a) / (b - a))
            return x + (y - x) * k * k * (3 - 2 * k)
    return table[-1][1]


def link(mesh, m):
    o = bpy.data.objects.new("part", mesh)
    bpy.context.collection.objects.link(o)
    o.data.materials.clear()
    o.data.materials.append(m)
    return o


class Mother:
    def __init__(self):
        parts, eyes = dark.spider_parts(26000, 0.030), shapes.eyes()
        skin = dark.chitin("mother", shapes.linear("ff2408"), 0.16, (0.030, 0.021, 0.019))
        self.look = dark.material("eyes", (0.05, 0.002, 0.001), 0.04, glow=shapes.linear("ff1a06"), power=0, coat=1)
        self.body = [link(parts["body"].data, skin), link(eyes.data, self.look)]
        self.legs = [(side, i, link(parts["upper"].data, skin), link(parts["lower"].data, skin)) for side in (1, -1) for i in range(4)]
        for o in [*parts.values(), eyes]:
            bpy.data.objects.remove(o)

    def pose(self, t):
        y = ease(t, WAY)
        rear = ease(t, [(0, 0), (5.2, 0), (6.1, 1), (6.4, 1.05), (6.8, 1.3)])
        breath = 0.006 * math.sin(t * 4)
        high = 0.03 + breath + 0.03 * rear + ease(t, [(0, -0.06), (0.9, -0.06), (1.35, 0)])
        at = Matrix.Translation((0.03 * math.sin(y * 2.2), y, high)) @ Matrix.Rotation(math.radians(3 * math.sin(y * 3)), 4, "Z") @ Matrix.Rotation(math.radians(3 + 1.5 * rear), 4, "X")
        for o in self.body:
            o.matrix_world = at
        for side, i, upper, lower in self.legs:
            x, hy, yaw = shapes.HIPS[i]
            a = math.radians(yaw)
            hip = at @ Vector((x * side, hy, shapes.HIP_HEIGHT))
            phase = (y / STRIDE + (0.5 if (i + (side > 0)) % 2 else 0) + 0.07 * i) % 1
            if phase < STANCE:
                along, lift = STRIDE * (STANCE / 2 - phase), 0
            else:
                k = (phase - STANCE) / (1 - STANCE)
                along, lift = STRIDE * STANCE * (k * k * (3 - 2 * k) - 0.5), 0.13 * math.sin(math.pi * k)
            foot = Vector((side * (x + 0.50 * math.cos(a)), y + hy + 0.50 * math.sin(a) + along, lift))
            if i == 0 and rear > 0:
                # The front legs leave the floor and feel for the screen.
                wave = math.sin(t * 7 + side)
                foot = foot.lerp(Vector((side * (0.36 + 0.05 * wave), y + 0.62 + 0.10 * rear, 0.52 + 0.06 * wave)), min(1, rear))
            self.leg(hip, foot, upper, lower)

    @staticmethod
    def leg(hip, foot, upper, lower):
        d = foot - hip
        flat = math.hypot(d.x, d.y)
        far = min(math.hypot(flat, d.z), (UP + LOW) * 0.985)
        far = max(far, LOW - UP + 0.02)
        down = math.atan2(d.z, flat)
        first = down + math.acos(max(-1, min(1, (UP * UP + far * far - LOW * LOW) / (2 * UP * far))))
        bend = math.acos(max(-1, min(1, (UP * UP + LOW * LOW - far * far) / (2 * UP * LOW))))
        second = first - (math.pi - bend)
        base = Matrix.Translation(hip) @ Matrix.Rotation(math.atan2(d.y, d.x), 4, "Z")
        upper.matrix_world = base @ Matrix.Rotation(-(first - UP_AT), 4, "Y")
        knee = base @ Vector((UP * math.cos(first), 0, UP * math.sin(first)))
        lower.matrix_world = Matrix.Translation(knee) @ Matrix.Rotation(math.atan2(d.y, d.x), 4, "Z") @ Matrix.Rotation(-(second - LOW_AT), 4, "Y")


def lamp(x, y, z, pillar, gold):
    """A lantern on a post. Returns its light and its fire, which are lit later."""
    fire = dark.material("fire", (0.2, 0.06, 0.01), 0.5, glow=shapes.linear("ff8a2a"), power=0)
    dark.Heap().box(x, y, z / 2 - 0.1, 0.13, 0.13, z).box(x, y, z + 0.18, 0.26, 0.26, 0.04).make("post", pillar, 0.012)
    dark.Heap().box(x, y, z + 0.06, 0.11, 0.11, 0.16).make("fire", fire)
    bars = dark.Heap()
    for a, b in ((-1, -1), (-1, 1), (1, -1), (1, 1)):
        bars.box(x + a * 0.075, y + b * 0.075, z + 0.06, 0.018, 0.018, 0.2)
    bars.make("bars", gold, 0.003)
    data = bpy.data.lights.new("lamp", "POINT")
    data.color, data.shadow_soft_size = shapes.linear("ff9a45"), 0.08
    o = bpy.data.objects.new("lamp", data)
    bpy.context.collection.objects.link(o)
    o.location = (x * 0.86, y + 0.12, z + 0.1)
    return data, fire


def hall():
    tile = dark.material("tile", (0.045, 0.041, 0.043), 0.24, bump=0.35, scale=9, vary=0.16)
    pillar = dark.material("pillar", (0.050, 0.043, 0.038), 0.75, bump=1.0, scale=4, vary=0.2)
    gold = dark.material("gold", shapes.linear("c99a4a"), 0.25, 1, bump=0.15, scale=40, vary=0.12)
    silk = dark.material("silk", (0.75, 0.75, 0.8), 0.4, glow=shapes.linear("a9b8e8"), power=0.35)
    floor, lines = dark.Heap(), dark.Heap()
    for i in range(-9, 10):
        for j in range(-26, 7):
            x, y = i * 0.5, j * 0.5
            floor.box(x, y, -0.03 + rnd.uniform(-0.005, 0.005), 0.485, 0.485, 0.06)
            if abs(i) == 2:
                lines.frame(x, y, 0.2, 0.001, 0.006, 0.004)
    floor.make("floor", tile, 0.012)
    lines.make("lines", gold)
    columns = dark.Heap()
    for y in (-1.2, -3.6, -6.0, -8.6, -11.4):
        for s in (-1, 1):
            columns.tower(s * 1.75, y, [(0, 0.42), (0.16, 0.42), (0.2, 0.34), (0.32, 0.34), (0.4, 0.27), (4.6, 0.25)], 40)
    columns.make("columns", pillar, 0.01)
    # Her web fills the end of the hall, old webs hang between the columns.
    ends = [(2.1 * math.cos(a) * rnd.uniform(0.95, 1.2), -6.4 + 0.1 * math.sin(3 * a), 1.45 + 1.75 * math.sin(a) * rnd.uniform(0.95, 1.2)) for a in (2 * math.pi * i / 22 for i in range(22))]
    dark.Heap().net((0.1, -6.55, 1.35), ends, 17, 0.0032, 3, 0.05).make("web", silk)
    for s, y, k in ((-1, -2.4, 5), (1, -1.3, 6), (-1, -4.8, 7), (1, -4.9, 8)):
        corner = [(s * 1.6, y - 1.1, 2.5), (s * 1.6, y - 1.15, 1.6), (s * 1.6, y + 0.2, 2.6), (s * 0.7, y - 0.4, 2.7), (s * 0.9, y - 1.0, 2.4)]
        dark.Heap().net((s * 1.4, y - 0.7, 2.25), corner, 9, 0.0016, k, 0.08).make("corner", silk)
    bpy.ops.mesh.primitive_plane_add(size=40, location=(0, -15, 6), rotation=(math.radians(90), 0, 0))
    bpy.context.object.data.materials.append(dark.material("mist", (0, 0, 0), 1, glow=shapes.linear("3a4f96"), power=0.07))
    dark.area((0, -8.2, 3.6), (0, -4.5, 0.2), MOON[0], "8ea6ff", 1.6)
    dark.area((1.2, -3.4, 3.2), (0, -1.4, 0.1), MOON[1], "8ea6ff", 1.0)
    return [(*lamp(x, y, 0.62, pillar, gold), when) for x, y, when in ((-1.12, -4.4, 1.9), (1.12, -3.0, 2.6), (-1.12, -1.5, 3.95), (1.12, -0.3, 4.5))]


def main():
    dark.clear()
    lamps, mother = hall(), Mother()
    moon = [(o.data, o.data.energy) for o in bpy.data.objects if o.type == "LIGHT" and o.data.type == "AREA"]
    face = bpy.data.lights.new("face", "AREA")
    face.color, face.size = shapes.linear("ffb486"), 0.6
    front = bpy.data.objects.new("face", face)
    bpy.context.collection.objects.link(front)
    sc = dark.cycles(SAMPLES)
    sc.render.use_persistent_data = False   # kept between the pictures, everything grows to 11 GB
    sc.cycles.tile_size = 512
    data = bpy.data.cameras.new("eye")
    data.lens_unit, data.clip_start = "FOV", 0.01
    data.dof.use_dof, data.dof.aperture_fstop = True, 5.6
    cam = bpy.data.objects.new("eye", data)
    bpy.context.collection.objects.link(cam)
    sc.camera = cam
    sc.render.resolution_x, sc.render.resolution_y = WIDTH, WIDTH * 9 // 16
    f = sc.render.image_settings
    f.file_format, f.color_mode, f.quality = "JPEG", "RGB", 76
    for n in range(FIRST, LAST + 1, STEP):
        t = n / FPS
        mother.pose(t)
        y = ease(t, WAY)
        for light, full in moon:   # a cloud leaves the moon
            light.energy = full * ease(t, [(0, 0.01), (0.7, 0.03), (2.4, 0.85), (3, 1)])
        mother.look.node_tree.nodes["Principled BSDF"].inputs["Emission Strength"].default_value = ease(t, [(0, 0), (0.35, 0), (0.8, 7), (1.4, 3.5), (5, 1.2), (5.6, 0.16), (6.4, 0.12), (6.8, 0.9)])
        for k, (light, fire, when) in enumerate(lamps):
            on = max(0, min(1, (t - when) / 0.3)) * (0.86 + 0.14 * math.sin(t * 23 + k) * math.sin(t * 9 + 2 * k))
            light.energy = 24 * on
            fire.node_tree.nodes["Principled BSDF"].inputs["Emission Strength"].default_value = 26 * on
        face.energy = ease(t, [(0, 0), (4.2, 0), (5.5, 9), (7, 9)])
        front.location = (-0.7, y + 1.0, 0.75)
        front.rotation_euler = (Vector((0, y + 0.2, 0.25)) - front.location).to_track_quat("-Z", "Y").to_euler()
        # The camera creeps toward her, close to the floor, and trembles when she is near.
        shake = ease(t, [(0, 0), (4.6, 0), (6.3, 0.004), (6.8, 0.016)])
        cam.location = (0.16 - 0.10 * t / 7 + shake * math.sin(t * 61), 2.35 - 0.05 * t, 0.36 + 0.02 * math.sin(t) + shake * math.sin(t * 47))
        data.angle = math.radians(ease(t, [(0, 38), (5, 50), (7, 58)]))
        aim = Vector((0, min(y, 0.9), ease(t, [(0, 0.55), (3, 0.42), (5.2, 0.30), (6.4, 0.31), (6.9, 0.33)])))
        cam.rotation_euler = (aim - cam.location).to_track_quat("-Z", "Y").to_euler()
        data.dof.focus_distance = max(0.25, cam.location.y - y - 0.32)
        sc.view_settings.exposure = 0.45
        sc.render.filepath = os.path.join(dark.OUT, f"f{n:03d}.jpg")
        bpy.ops.render.render(write_still=True)
        print("PICTURE", n, flush=True)


if __name__ == "__main__":
    main()
