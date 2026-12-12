"""Spielvarianten mit Wasserfugen; bestehende Editor-GLBs bleiben unverändert.

Aufruf: blender --background --python tools/blender/spiel_gelaende_modelle.py
Nach einer Neuerzeugung des Modellkatalogs erneut ausführen.
"""

import json
import math
from pathlib import Path

import bmesh
import bpy

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "assets/3d/spielbrett"
SCALE = 2 / 1.29  # gelaendeModellSkalierung: Weltmeter je Modellmeter
# Entspricht den GELAENDE_BEVEL-Konstanten des Android-Meshs.
WIDTH = .24 / SCALE
DEPTH = .10 / SCALE
HEIGHT = .08


def build(kind):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    bpy.ops.import_scene.gltf(filepath=str(OUT / "glb" / f"gelaende_{kind}.glb"))
    originals = [obj for obj in bpy.context.scene.objects if obj.type == "MESH"]
    base_material = None
    removed = 0
    for obj in originals:
        bpy.context.view_layer.objects.active = obj
        obj.select_set(True)
        bpy.ops.object.transform_apply(location=True, rotation=True, scale=True)
        obj.select_set(False)
        mesh = bmesh.new()
        mesh.from_mesh(obj.data)
        # glTF kann Eckpunkte an Normalen-/Materialgrenzen duplizieren. Deshalb
        # die Bodenflächen an ihrer Geometrie erkennen, nicht an Vertex-Indizes.
        floor = [face for face in mesh.faces if all(
            abs(math.hypot(v.co.x, v.co.y) - .86) < 1e-5
            and -1e-5 <= v.co.z <= HEIGHT + 1e-5 for v in face.verts)]
        if floor:
            base_material = obj.data.materials[floor[0].material_index]
            removed += len(floor)
            bmesh.ops.delete(mesh, geom=floor, context="FACES")
            bmesh.ops.delete(mesh, geom=[v for v in mesh.verts if not v.link_faces], context="VERTS")
        mesh.to_mesh(obj.data)
        mesh.free()
        if not obj.data.polygons:
            bpy.data.objects.remove(obj, do_unlink=True)
    assert base_material is not None and removed == 8, (kind, removed)

    outer = [(math.cos(a) * .86, math.sin(a) * .86) for a in
             (0, math.tau / 3, 2 * math.tau / 3)]
    inset = 1 - WIDTH / (.86 / 2)
    vertices = [(x, y, 0) for x, y in outer]
    vertices += [(x, y, HEIGHT - DEPTH) for x, y in outer]
    vertices += [(x * inset, y * inset, HEIGHT) for x, y in outer]
    faces = [(2, 1, 0), (6, 7, 8)]
    for i in range(3):
        j = (i + 1) % 3
        faces += [(i, j, j + 3, i + 3), (i + 3, j + 3, j + 6, i + 6)]
    floor = bpy.data.meshes.new("Wasserfugen_Boden")
    floor.from_pydata(vertices, [], faces)
    floor.materials.append(base_material)
    obj = bpy.data.objects.new("SPIEL_GELAENDE_" + kind.upper(), floor)
    bpy.context.scene.collection.objects.link(obj)
    bpy.ops.object.select_all(action="SELECT")
    bpy.ops.export_scene.gltf(
        filepath=str(OUT / "glb" / f"spiel_gelaende_{kind}.glb"),
        export_format="GLB", use_selection=True, export_yup=True,
        export_cameras=False, export_lights=False, export_apply=True,
    )


for kind in ("ebene", "wald", "gebirge", "wueste", "sumpf"):
    build(kind)

path = OUT / "manifest.json"
manifest = json.loads(path.read_text())
variants = []
for asset in list(manifest["assets"]):
    if asset["id"].startswith("GELAENDE_") and asset["id"] != "GELAENDE_WASSER":
        variant = dict(asset, id="SPIEL_" + asset["id"], category="SpielGelaende",
                       file="glb/spiel_" + Path(asset["file"]).name)
        # Spielvarianten werden aus den GLBs abgeleitet, nicht aus einem Node-Baum.
        for key in ("node_group", "nodes", "vertices", "triangles"):
            variant.pop(key, None)
        variants.append(variant)
(OUT / "spiel_gelaende_manifest.json").write_text(json.dumps({"assets": variants}, ensure_ascii=False, indent=2) + "\n")
print("FERTIG: fünf Geländevarianten mit Wasserfugen.")
