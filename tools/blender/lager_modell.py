"""Erzeugt das Lagerhaus mit zwei Rolltoren für das Spielbrett."""
import json
from pathlib import Path

import bpy

ASSETS = Path(__file__).resolve().parents[2] / "assets" / "3d" / "spielbrett"
bpy.ops.object.select_all(action="SELECT")
bpy.ops.object.delete(use_global=False)


def material(name, rgb):
    result = bpy.data.materials.new(name)
    result.diffuse_color = (*rgb, 1)
    result.use_nodes = True
    result.node_tree.nodes["Principled BSDF"].inputs["Base Color"].default_value = (*rgb, 1)
    return result


def block(name, x, y, z, width, depth, height, surface):
    bpy.ops.mesh.primitive_cube_add(size=1, location=(x, y, z))
    obj = bpy.context.object
    obj.name = name
    obj.scale = (width, depth, height)
    obj.data.materials.append(surface)


foundation = material("Beton", (0.32, 0.38, 0.37))
walls = material("Fassade", (0.52, 0.50, 0.36))
roof = material("Stahlblech", (0.09, 0.20, 0.18))
door = material("Rolltor", (0.20, 0.26, 0.27))
trim = material("Rahmen", (0.62, 0.57, 0.39))
block("Sockel", 0, 0, .04, 1.36, 1.02, .08, foundation)
block("Halle", 0, .02, .35, 1.18, .79, .58, walls)
block("Dach", 0, 0, .66, 1.30, .92, .08, roof)
for x in (-.31, .31):
    block("Torrahmen", x, -.388, .31, .44, .03, .44, trim)
    block("Rolltor", x, -.41, .31, .36, .03, .36, door)
    for z in (.19, .25, .31, .37, .43):
        block("Torlamelle", x, -.426, z, .35, .008, .015, foundation)
for x in (-.48, -.24, 0, .24, .48):
    block("Dachfalz", x, 0, .706, .015, .88, .012, door)
bpy.ops.export_scene.gltf(filepath=str(ASSETS / "glb" / "lager.glb"), export_format="GLB")
(ASSETS / "lager_manifest.json").write_text(json.dumps({
    "assets": [{"id": "LAGER", "category": "Wirtschaftsregion", "dimensions_blender": [1.36, 1.02, .712]}]
}, indent=2) + "\n")
