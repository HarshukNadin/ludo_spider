"""The two dice: models for the board and the little pictures for the turn card.

Use: blender -b --factory-startup -P tools/blender/dice.py -- OUT_FOLDER [models|pictures]
"""
import math
import os
import sys

import bpy
from mathutils import Matrix, Vector

ARGS = sys.argv[sys.argv.index("--") + 1:]
OUT, WHAT = ARGS[0], ARGS[1:] or ["models", "pictures"]
FONT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "src", "View", "fonts", "hud.ttf")
# The value on each side, with z up. Opposite sides make 7; Board3D.faceUp turns a value to the top.
FACES = {1: (0, 0, 1), 6: (0, 0, -1), 2: (0, 1, 0), 5: (0, -1, 0), 3: (1, 0, 0), 4: (-1, 0, 0)}
R = 0.24
SPOTS = {1: [(0, 0)], 2: [(-R, -R), (R, R)], 3: [(-R, -R), (0, 0), (R, R)], 4: [(-R, -R), (-R, R), (R, -R), (R, R)],
         5: [(-R, -R), (-R, R), (0, 0), (R, -R), (R, R)], 6: [(-R, -R), (-R, 0), (-R, R), (R, -R), (R, 0), (R, R)]}


def clear():
    for o in list(bpy.data.objects):
        bpy.data.objects.remove(o, do_unlink=True)


def up(value):
    """The turn that brings a value to the top, the same as Board3D.faceUp. Signs then stand upright for the camera."""
    if value == 6:
        return Matrix.Rotation(math.pi, 4, "X")
    return Vector(FACES[value]).rotation_difference(Vector((0, 0, 1))).to_matrix().to_4x4()


def side(value):
    """The place of the plane z = 0 on one side of the die."""
    return up(value).inverted() @ Matrix.Translation((0, 0, 0.5))


def apply(o):
    bpy.context.view_layer.update()
    bpy.context.view_layer.objects.active = o
    for m in list(o.modifiers):
        bpy.ops.object.modifier_apply(modifier=m.name)
    return o


def cube():
    bpy.ops.mesh.primitive_cube_add(size=1)
    o = bpy.context.object
    b = o.modifiers.new("round", "BEVEL")
    b.width, b.segments = 0.11, 5
    return apply(o)


def joined(parts):
    bpy.ops.object.select_all(action="DESELECT")
    for p in parts:
        p.select_set(True)
    bpy.context.view_layer.objects.active = parts[0]
    bpy.ops.object.join()
    return bpy.context.object


def carved(body, cutters):
    """Cuts the shapes out of the body, and gives back the body and the inside of the cuts."""
    body.data.materials.append(bpy.data.materials.new("skin"))
    pit = bpy.data.materials.new("inside")
    for cut in cutters:
        cut.data.materials.clear()
        cut.data.materials.append(pit)
        for p in cut.data.polygons:
            p.material_index = 0
        m = body.modifiers.new("cut", "BOOLEAN")
        m.object, m.operation, m.solver, m.material_mode, m.use_self = cut, "DIFFERENCE", "EXACT", "TRANSFER", True
        apply(body)
        bpy.data.objects.remove(cut, do_unlink=True)
    inside = [i for i, s in enumerate(body.data.materials) if s and s.name.startswith("inside")]
    for p in body.data.polygons:
        p.use_smooth = True
    bpy.ops.object.select_all(action="DESELECT")
    body.select_set(True)
    bpy.context.view_layer.objects.active = body
    bpy.ops.object.shade_smooth_by_angle(angle=math.radians(35))
    apply(body)
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="DESELECT")
    bpy.ops.object.mode_set(mode="OBJECT")
    for p in body.data.polygons:
        p.select = p.material_index in inside
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.separate(type="SELECTED")
    bpy.ops.object.mode_set(mode="OBJECT")
    return body, next(o for o in bpy.context.selected_objects if o != body)


def dotted(most=6, fine=False):
    """The Boost die has 1 to 3 twice, the other dice 1 to 6."""
    holes = []
    for value in SPOTS:
        for a, b in SPOTS[value if value <= most else 7 - value]:
            bpy.ops.mesh.primitive_uv_sphere_add(segments=20 if fine else 12, ring_count=12 if fine else 8, radius=0.115)
            o = bpy.context.object
            o.matrix_world = side(value) @ Matrix.Translation((a, b, 0.045))
            holes.append(o)
    return carved(cube(), [joined(holes)])


def edge_uses(o):
    uses = {}
    for p in o.data.polygons:
        for k in p.edge_keys:
            uses[k] = uses.get(k, 0) + 1
    return uses.values()


def sign(text, value, size=0.6):
    c = bpy.data.curves.new("sign", "FONT")
    c.body, c.size, c.extrude = text, size, 0.05
    c.align_x, c.align_y = "CENTER", "CENTER"
    c.resolution_u = 2
    c.space_character = 1.22
    c.font = bpy.data.fonts.load(FONT, check_existing=True)
    o = bpy.data.objects.new("sign", c)
    bpy.context.collection.objects.link(o)
    o.matrix_world = side(value) @ Matrix.Translation((0, 0, 0))
    bpy.ops.object.select_all(action="DESELECT")
    o.select_set(True)
    bpy.context.view_layer.objects.active = o
    bpy.context.view_layer.update()
    bpy.ops.object.convert(target="MESH")
    o = bpy.context.object
    # The front, the back and the sides of the letters come as loose parts; only a closed shape can be cut out.
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.mesh.remove_doubles(threshold=0.0004)
    bpy.ops.mesh.normals_make_consistent(inside=False)
    bpy.ops.object.mode_set(mode="OBJECT")
    open_edges = sum(1 for e in edge_uses(o) if e != 2)
    print("SIGN", text, "open edges", open_edges)
    return o


def asking():
    return carved(cube(), [sign("?", v) for v in FACES])


def write(name, o):
    bpy.ops.object.select_all(action="DESELECT")
    o.select_set(True)
    bpy.context.view_layer.objects.active = o
    o.data.calc_loop_triangles()
    bpy.ops.wm.obj_export(filepath=os.path.join(OUT, name + ".obj"), export_selected_objects=True, export_materials=False,
                          export_uv=False, export_normals=True, export_triangulated_mesh=True, forward_axis="NEGATIVE_Z", up_axis="Y")
    print(f"MODEL {name}: {len(o.data.loop_triangles)} triangles")


# ---------- pictures ----------

SIZE, TURNS = 144, 8


def skin(name, color, rough, metal=0.0, glow=None, clear_coat=0.0, under=0.0):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    b = m.node_tree.nodes["Principled BSDF"]
    b.inputs["Base Color"].default_value = (*color, 1)
    b.inputs["Roughness"].default_value = rough
    b.inputs["Metallic"].default_value = metal
    b.inputs["Coat Weight"].default_value = clear_coat
    b.inputs["Subsurface Weight"].default_value = under
    if glow:
        b.inputs["Emission Color"].default_value = (*glow, 1)
        b.inputs["Emission Strength"].default_value = 0.7
    return m


def lamp(at, power, color, size):
    bpy.ops.object.light_add(type="AREA", location=at)
    o = bpy.context.object
    o.data.energy, o.data.color, o.data.size = power, color, size
    o.rotation_euler = (-Vector(at)).to_track_quat("-Z", "Y").to_euler()


def pictures():
    clear()
    scene = bpy.context.scene
    scene.render.engine = "CYCLES"
    scene.cycles.samples, scene.cycles.use_denoising = 48, True
    scene.render.resolution_x = scene.render.resolution_y = SIZE
    scene.render.film_transparent = True
    scene.view_settings.view_transform = "Standard"
    world = bpy.data.worlds.new("dark")
    world.use_nodes = True
    world.node_tree.nodes["Background"].inputs[0].default_value = (0.10, 0.09, 0.12, 1)
    scene.world = world
    lamp((-2.4, -1.6, 4.2), 190, (1, 0.86, 0.68), 1.6)
    lamp((3.2, 2.2, 1.6), 110, (0.55, 0.7, 1), 1.2)
    lamp((0.5, -4, 0.8), 28, (1, 0.62, 0.35), 2)
    bpy.ops.object.camera_add(location=Vector((0.55, -1.75, 3.1)) * 1.42)
    cam = bpy.context.object
    cam.rotation_euler = (-cam.location).to_track_quat("-Z", "Y").to_euler()
    cam.data.lens = 88
    scene.camera = cam
    ivory, pit = skin("ivory", (0.78, 0.68, 0.50), 0.32, clear_coat=0.5, under=0.12), skin("pit", (0.05, 0.008, 0.01), 0.35)
    glass, dot = skin("glass", (0.016, 0.017, 0.034), 0.16, clear_coat=1.0), skin("dot", (0.75, 0.72, 0.66), 0.4, glow=(1, 0.92, 0.78))
    kinds = {"bone": (lambda: dotted(fine=True), ivory, pit), "ask_bone": (asking, ivory, pit),
             "boost": (lambda: dotted(fine=True), glass, dot), "ask_boost": (asking, glass, dot)}
    for kind, (make, outer, inner) in kinds.items():
        body, inside = make()
        for o, m in ((body, outer), (inside, inner)):
            o.data.materials.clear()
            o.data.materials.append(m)
            for p in o.data.polygons:
                p.material_index = 0
        jobs = {"0": up(1)} if kind.startswith("ask") else {str(v): up(v) for v in FACES}
        if not kind.startswith("ask"):
            for i in range(TURNS):
                a = 2 * math.pi * i / TURNS
                jobs[f"t{i}"] = Matrix.Rotation(a, 4, Vector((1, 0.35, 0.5)).normalized()) @ Matrix.Rotation(0.6, 4, "Y")
        for name, turn in jobs.items():
            body.matrix_world = inside.matrix_world = turn
            scene.render.filepath = os.path.join(OUT, f"pic_{kind.replace('ask_', '')}_{name}.png")
            bpy.ops.render.render(write_still=True)
        for o in (body, inside):
            bpy.data.objects.remove(o, do_unlink=True)
        print("PICTURES", kind, len(jobs))


if "models" in WHAT:
    for prefix, most in (("die", 6), ("boost", 3)):
        clear()
        outside, holes = dotted(most)
        write(prefix + "_body", outside)
        write(prefix + "_inside", holes)
if "pictures" in WHAT:
    pictures()
if "pictures" in WHAT or "sheet" in WHAT:
    # dice.png: a line for each die with the question mark, 1 to 6 and the turns, which DiceFace reads.
    import numpy
    names = ["0", *map(str, range(1, 7)), *(f"t{i}" for i in range(TURNS))]
    sheet = numpy.zeros((SIZE * 2, SIZE * len(names), 4), numpy.float32)
    for y, kind in enumerate(("boost", "bone")):   # Blender counts lines from below
        for x, name in enumerate(names):
            picture = bpy.data.images.load(os.path.join(OUT, f"pic_{kind}_{name}.png"))
            sheet[y * SIZE:(y + 1) * SIZE, x * SIZE:(x + 1) * SIZE] = numpy.array(picture.pixels[:]).reshape(SIZE, SIZE, 4)
    out = bpy.data.images.new("dice", SIZE * len(names), SIZE * 2, alpha=True)
    out.pixels = sheet.ravel()
    out.filepath_raw, out.file_format = os.path.join(OUT, "dice.png"), "PNG"
    out.save()
