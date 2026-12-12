"""Generate the lightweight finance models used in the Android catalogue."""
import json
import runpy
from pathlib import Path

import bpy
from mathutils import Vector


TARGET = Path(__file__).resolve().parents[2] / "assets/3d/spielbrett"


def material(name, color, metallic=0.0):
    result = bpy.data.materials.new(name)
    result.use_nodes = True
    shader = result.node_tree.nodes["Principled BSDF"]
    shader.inputs["Base Color"].default_value = (*color, 1)
    shader.inputs["Metallic"].default_value = metallic
    shader.inputs["Roughness"].default_value = 0.42
    return result


def part(name, finish):
    obj = bpy.context.object
    obj.name = name
    obj.data.materials.append(finish)
    return obj


def disk(name, radius, depth, position, finish):
    bpy.ops.mesh.primitive_cylinder_add(vertices=32, radius=radius, depth=depth, location=position)
    return part(name, finish)


def box(name, dimensions, position, finish):
    bpy.ops.mesh.primitive_cube_add(size=1, location=position)
    obj = part(name, finish)
    obj.dimensions = dimensions
    return obj


def mark():
    board = runpy.run_path(
        str(Path(__file__).with_name("spielbrett_modelle.py")), init_globals={"LIBRARY_ONLY": True},
    )
    board["bank_materialien"]()
    # The band is 0.004 taller than the paper, so raise the bundle by 0.002.
    board["geldbuendel"](0, 0, 0.002, 3, 0)
    for part in board["parts"]:
        box(part.material, part.parameters["Size"], part.position, board["M"][part.material])


def anleihe():
    paper = material("Urkundenpapier", (0.90, 0.76, 0.50))
    ink = material("Urkundendruck", (0.14, 0.23, 0.20))
    wax = material("Siegellack", (0.47, 0.043, 0.039), 0.08)
    wax_detail = material("Siegelprägung", (0.69, 0.12, 0.074), 0.1)
    box("Urkunde", (0.82, 1.10, 0.045), (0, 0, 0.0225), paper)
    for y in (-0.47, 0.47):
        box("Zierrahmen", (0.70, 0.022, 0.012), (0, y, 0.048), ink)
    for x in (-0.34, 0.34):
        box("Zierrahmen", (0.022, 0.92, 0.012), (x, 0, 0.048), ink)
    for y, width, height in ((0.29, 0.45, 0.053), (0.14, 0.46, 0.025), (0.05, 0.50, 0.025), (-0.04, 0.39, 0.025)):
        box("Urkundentext", (width, height, 0.012), (0, y, 0.048), ink)
    disk("Siegel", 0.145, 0.036, (0.095, -0.25, 0.058), wax)
    disk("Siegelprägung", 0.084, 0.015, (0.095, -0.25, 0.076), wax_detail)


def export(identifier, create):
    bpy.ops.object.select_all(action="SELECT")
    bpy.ops.object.delete(use_global=False)
    create()
    bpy.context.view_layer.update()
    corners = [obj.matrix_world @ Vector(corner) for obj in bpy.context.scene.objects for corner in obj.bound_box]
    dimensions = [round(max(p[i] for p in corners) - min(p[i] for p in corners), 6) for i in range(3)]
    filename = f"{identifier.lower()}.glb"
    bpy.ops.export_scene.gltf(filepath=str(TARGET / "glb" / filename), export_format="GLB")
    return {"id": identifier, "file": filename, "dimensions_blender": dimensions}


assets = [export("KATALOG_MARK", mark), export("KATALOG_ANLEIHE", anleihe)]
(TARGET / "katalog_manifest.json").write_text(json.dumps({"assets": assets}, indent=2) + "\n")
