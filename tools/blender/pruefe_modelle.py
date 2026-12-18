"""Prüft die gespeicherten Geometry-Nodes-Assets und ihre GLB-Exporte.

blender --factory-startup --background --python tools/blender/pruefe_modelle.py
"""

import json
import math
import re
import struct
from pathlib import Path

import bpy

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "assets/3d/spielbrett"
bpy.ops.wm.open_mainfile(filepath=str(ASSETS / "spielbrett_geometry_nodes.blend"))
manifest = json.loads((ASSETS / "manifest.json").read_text())


def evaluate(obj):
    obj.update_tag()
    bpy.context.view_layer.update()
    evaluated = obj.evaluated_get(bpy.context.evaluated_depsgraph_get())
    temporary = evaluated.to_mesh()
    mesh = temporary.copy()
    evaluated.to_mesh_clear()
    mesh.calc_loop_triangles()
    return mesh


def spans(mesh):
    minimum = [min(v.co[axis] for v in mesh.vertices) for axis in range(3)]
    maximum = [max(v.co[axis] for v in mesh.vertices) for axis in range(3)]
    return minimum, maximum, [b-a for a, b in zip(minimum, maximum)]


def set_input(obj, name, value):
    modifier = obj.modifiers[0]
    interface = modifier.node_group.interface
    item = next(s for s in interface.items_tree if s.item_type == "SOCKET" and s.in_out == "INPUT" and s.name == name)
    # Blender 5.2 verwendet typisierte Modifier-Inputs; ältere Versionen ID-Properties.
    if hasattr(modifier, "properties"):
        getattr(modifier.properties.inputs, item.identifier).value = value
    else:
        modifier[item.identifier] = value


def check_solid(mesh, identifier):
    uses = {}
    directions = {}
    parents = list(range(len(mesh.vertices)))

    def find(index):
        while parents[index] != index:
            parents[index] = parents[parents[index]]
            index = parents[index]
        return index

    for face in mesh.polygons:
        vertices = list(face.vertices)
        for a, b in zip(vertices, vertices[1:]+vertices[:1]):
            edge = tuple(sorted((a, b)))
            uses[edge] = uses.get(edge, 0)+1
            directions[edge] = directions.get(edge, 0)+(1 if a < b else -1)
            parents[find(a)] = find(b)
    assert uses and all(n == 2 for n in uses.values()), (identifier, "offene oder nicht-mannigfaltige Kante")
    assert all(n == 0 for n in directions.values()), (identifier, "inkonsistente Flächennormalen")
    volumes = {}
    for triangle in mesh.loop_triangles:
        assert triangle.area > 1e-10, (identifier, "degenerierte Fläche")
        a, b, c = [mesh.vertices[i].co for i in triangle.vertices]
        component = find(triangle.vertices[0])
        volumes[component] = volumes.get(component, 0) + a.dot(b.cross(c))/6
    assert all(volume > 1e-10 for volume in volumes.values()), (identifier, "umgedrehte Normalen oder flacher Körper", volumes)


source = (ROOT/"core/domain/src/main/kotlin/de/teutonstudio/zentralbank/fachlogik/modell/SpielZustand.kt").read_text()
body = re.search(r"enum class Rohstoff\s*\{([^}]+)", source).group(1)
expected_resources = {"ROHSTOFF_"+("WEIZEN" if name == "GETREIDE" else name) for name in re.findall(r"^    ([A-Z][A-Z_]+),", body, re.M)}
actual_resources = {a["id"] for a in manifest["assets"] if a["category"] == "Rohstoff"}
assert actual_resources == expected_resources
bank_varianten = {asset["id"] for asset in manifest["assets"] if asset["category"] == "BankDarstellung"}
assert bank_varianten == {
    "GESCHAEFTSBANK_EINE_ANLEIHE", "GESCHAEFTSBANK_ZWEI_ANLEIHEN",
    "GESCHAEFTSBANK_VIELE_ANLEIHEN", "ZENTRALBANK",
}
assert len(manifest["assets"]) == 39 + len(expected_resources) + len(bank_varianten)
positions = {tuple(round(v, 2) for v in bpy.data.objects[a["id"]].location) for a in manifest["assets"]}
assert len(positions) == len(manifest["assets"]), "Mehrere Katalogmodelle am selben Platz"
for asset in manifest["assets"]:
    identifier = asset["id"]
    obj = bpy.data.objects[identifier]
    assert len(obj.data.vertices) == 0, (identifier, "kein leeres Träger-Mesh")
    assert len(obj.modifiers) == 1 and obj.modifiers[0].type == "NODES"
    assert obj.modifiers[0].node_group.name == asset["node_group"]
    if asset["category"] == "Rohstoff":
        assert (ROOT/asset["source_icon"]).is_file()
        assert obj["icon_vorlage"] == asset["source_icon"]
    mesh = evaluate(obj)
    low, high, dimensions = spans(mesh)
    assert abs(low[2]) < 1e-5, (identifier, "schwebender Boden")
    assert len(mesh.loop_triangles) == asset["triangles"] <= 600
    check_solid(mesh, identifier)
    bpy.data.meshes.remove(mesh)

    for name, axis, factor in [("Breite", 0, 1.6), ("Tiefe", 1, .7), ("Hoehe", 2, 1.8)]:
        set_input(obj, name, factor)
        mesh = evaluate(obj)
        low2, _, dimensions2 = spans(mesh)
        assert abs(low2[2]) < 1e-5
        for i in range(3):
            expected = dimensions[i] * (factor if i == axis else 1)
            assert math.isclose(dimensions2[i], expected, abs_tol=1e-5), (identifier, name, dimensions2, expected)
        bpy.data.meshes.remove(mesh)
        set_input(obj, name, 1)
    set_input(obj, "Drehung", math.pi/2)
    mesh = evaluate(obj)
    rotated = spans(mesh)[2]
    assert math.isclose(rotated[0], dimensions[1], abs_tol=1e-5)
    assert math.isclose(rotated[1], dimensions[0], abs_tol=1e-5)
    check_solid(mesh, identifier)
    bpy.data.meshes.remove(mesh)
    set_input(obj, "Drehung", 0)

    data = (ASSETS / asset["file"]).read_bytes()
    magic, version, total = struct.unpack_from("<III", data)
    assert magic == 0x46546C67 and version == 2 and total == len(data)
    length, kind = struct.unpack_from("<II", data, 12)
    assert kind == 0x4E4F534A
    gltf = json.loads(data[20:20+length])
    triangles = sum(gltf["accessors"][part["indices"]]["count"]//3
                    for mesh in gltf["meshes"] for part in mesh["primitives"])
    assert triangles == asset["triangles"], (identifier, "GLB-Geometrie abweichend")
    assert not gltf.get("cameras") and not gltf.get("textures")

# Unabhängige Maßprüfung: Gerade ungleiche Breite/Tiefe deckt die alte
# fehlerhafte Extrusion mit konstanter Länge auf. Beide Dächer müssen mittig sitzen.
for name, volume_factor in [("GN_Form_Satteldach", .5), ("GN_Form_Turmdach", 1/3)]:
    probe = bpy.data.objects.new("Dach_Pruefung", bpy.data.meshes.new("Leer"))
    bpy.context.scene.collection.objects.link(probe)
    modifier = probe.modifiers.new("Pruefung", "NODES")
    modifier.node_group = bpy.data.node_groups[name]
    for w, d, h, overhang in [(1.30, .45, .23, .04), (.41, .88, .39, .08)]:
        for key, value in [("Breite", w), ("Tiefe", d), ("Dachhoehe", h), ("Ueberstand", overhang)]:
            set_input(probe, key, value)
        mesh = evaluate(probe)
        low, high, dims = spans(mesh)
        expected = (w+2*overhang, d+2*overhang, h)
        assert all(math.isclose(a, b, abs_tol=1e-5) for a, b in zip(dims, expected)), (name, dims, expected)
        assert abs(low[0]+high[0]) < 1e-5 and abs(low[1]+high[1]) < 1e-5
        assert abs(low[2]) < 1e-5
        check_solid(mesh, name)
        volume = sum(mesh.vertices[t.vertices[0]].co.dot(
            mesh.vertices[t.vertices[1]].co.cross(mesh.vertices[t.vertices[2]].co))/6
            for t in mesh.loop_triangles)
        assert math.isclose(volume, expected[0]*expected[1]*h*volume_factor, abs_tol=1e-6)
        bpy.data.meshes.remove(mesh)
    bpy.data.objects.remove(probe, do_unlink=True)

# Gebäude: Ein geänderter Grundriss muss das sichtbare Dach tatsächlich mitnehmen.
probe = bpy.data.objects.new("Gebaeude_Pruefung", bpy.data.meshes.new("Leer"))
bpy.context.scene.collection.objects.link(probe)
probe.modifiers.new("Pruefung", "NODES").node_group = bpy.data.node_groups["GN_Modul_Gebaeude_rundum"]
for w, d, h, roof_h, eave in [(1.30, .50, .60, .23, .04), (.46, .72, .38, .31, .07)]:
    for key, value in [("Breite", w), ("Tiefe", d), ("Wandhoehe", h),
                       ("Dachhoehe", roof_h), ("Ueberstand", eave)]:
        set_input(probe, key, value)
    mesh = evaluate(probe)
    roof_vertices = {i for poly in mesh.polygons
                     if mesh.materials[poly.material_index].name == "Dach"
                     for i in poly.vertices}
    low = [min(mesh.vertices[i].co[axis] for i in roof_vertices) for axis in range(3)]
    high = [max(mesh.vertices[i].co[axis] for i in roof_vertices) for axis in range(3)]
    expected_low = (-w/2-eave, -d/2-eave, h)
    expected_high = (w/2+eave, d/2+eave, h+roof_h)
    assert all(math.isclose(a, b, abs_tol=1e-5) for a, b in zip(low, expected_low)), ("Dachunterkante", low)
    assert all(math.isclose(a, b, abs_tol=1e-5) for a, b in zip(high, expected_high)), ("Dachoberkante", high)
    check_solid(mesh, "Gebaeude mit geändertem Grundriss")
    bpy.data.meshes.remove(mesh)
bpy.data.objects.remove(probe, do_unlink=True)

for group in bpy.data.node_groups:
    if group.bl_idname == "GeometryNodeTree":
        assert not any(n.bl_idname == "GeometryNodeObjectInfo" for n in group.nodes), group.name

print(f"VERIFIZIERT: {len(manifest['assets'])} prozedurale Modelle einschließlich {len(expected_resources)} Rohstoffen,")
print("geschlossene Körper, äußere Normalen, Skalierung, Drehung, passende Dächer und GLB-Exporte.")
