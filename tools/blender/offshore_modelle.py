"""Export the offshore platform and deposit marker for the Android game board."""

import json
from pathlib import Path

import bpy
from mathutils import Vector

OUTPUT = Path(__file__).resolve().parents[2] / "assets/3d/spielbrett/glb"


def material(name, color):
    result = bpy.data.materials.new(name)
    result.diffuse_color = (*color, 1)
    result.use_nodes = True
    result.node_tree.nodes["Principled BSDF"].inputs["Base Color"].default_value = (*color, 1)
    return result


def box(name, location, size, surface):
    bpy.ops.mesh.primitive_cube_add(size=1, location=location)
    obj = bpy.context.object
    obj.name = name
    obj.dimensions = size
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    obj.data.materials.append(surface)
    return obj


def brace(start, end, size, surface):
    a, b = Vector(start), Vector(end)
    delta = b - a
    obj = box("Strebe", (a + b) / 2, (size, size, delta.length), surface)
    obj.rotation_euler = delta.to_track_quat("Z", "Y").to_euler()


def export(name, title, category):
    bpy.ops.export_scene.gltf(
        filepath=str(OUTPUT / f"{name}.glb"),
        export_format="GLB",
        export_animations=False,
    )
    corners = [
        obj.matrix_world @ Vector(corner)
        for obj in bpy.context.scene.objects
        if obj.type == "MESH"
        for corner in obj.bound_box
    ]
    return {
        "id": name.upper(),
        "name": title,
        "category": category,
        "file": f"glb/{name}.glb",
        "dimensions_blender": [
            round(max(p[axis] for p in corners) - min(p[axis] for p in corners), 6)
            for axis in range(3)
        ],
    }


bpy.ops.wm.read_factory_settings(use_empty=True)
steel = material("Blaugrauer Stahl", (0.13, 0.21, 0.27))
yellow = material("Signalgelb", (0.94, 0.53, 0.06))
white = material("Aufbauten", (0.8, 0.84, 0.81))
glass = material("Fenster", (0.06, 0.13, 0.2))

for x in (-0.38, 0.38):
    for y in (-0.31, 0.31):
        box("Stütze", (x, y, 0.23), (0.09, 0.09, 0.46), steel)
    brace((x, -0.31, 0.07), (x, 0.31, 0.43), 0.032, steel)
    brace((x, 0.31, 0.07), (x, -0.31, 0.43), 0.032, steel)
box("Deck", (0, 0, 0.46), (1.02, 0.84, 0.09), steel)
box("Deckkante", (0, 0, 0.515), (1.02, 0.84, 0.02), yellow)
box("Betriebsraum", (-0.24, 0.08, 0.63), (0.37, 0.36, 0.21), white)
box("Fensterband", (-0.24, -0.103, 0.67), (0.29, 0.018, 0.047), glass)
box("Dach", (-0.24, 0.08, 0.75), (0.4, 0.39, 0.04), steel)
for xmin, ymin in ((0.03, -0.16), (0.36, -0.16), (0.03, 0.17), (0.36, 0.17)):
    brace((xmin, ymin, 0.52), (0.2, 0, 1.24), 0.047, yellow)
for z, size in ((0.72, 0.25), (0.94, 0.16), (1.12, 0.085)):
    box("Masttraverse", (0.2, 0, z), (size, size, 0.027), steel)
box("Mastspitze", (0.2, 0, 1.25), (0.075, 0.075, 0.055), yellow)
platform = export("bohrinsel", "Bohrinsel", "Offshore")

bpy.ops.wm.read_factory_settings(use_empty=True)
blue = material("Wasseröl", (0.045, 0.30, 0.43))
orange = material("Boje", (0.98, 0.38, 0.08))
bpy.ops.mesh.primitive_cylinder_add(vertices=10, radius=0.22, depth=0.08, location=(0, 0, 0.04))
bpy.context.object.data.materials.append(blue)
bpy.ops.mesh.primitive_cone_add(vertices=8, radius1=0.105, radius2=0.045, depth=0.22, location=(0, 0, 0.18))
bpy.context.object.data.materials.append(orange)
deposit = export("vorkommen_wasseroel", "Wasseröl", "Vorkommen")
(OUTPUT.parent / "offshore_manifest.json").write_text(
    json.dumps({"assets": [platform, deposit]}, ensure_ascii=False, indent=2) + "\n",
    encoding="utf-8",
)
