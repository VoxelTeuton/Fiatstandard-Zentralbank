"""Prozedurale Geometry-Nodes-Assets. blender --background --python <diese Datei>.

Keine Add-ons, Texturen oder Fremd-Assets erforderlich. Alle Exporte werden relativ
zu dieser Datei unter assets/3d/spielbrett erzeugt. Blender Z-up, glTF Y-up.
"""

import json
import math
import re
import sys
from dataclasses import dataclass, field
from pathlib import Path

import bpy
from mathutils import Euler, Vector

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "assets/3d/spielbrett"
OUT.mkdir(parents=True, exist_ok=True)
(OUT / "glb").mkdir(exist_ok=True)
LIBRARY_ONLY = globals().get("LIBRARY_ONLY", False)
NUR_BANKEN = not LIBRARY_ONLY and "--nur-banken" in sys.argv
if NUR_BANKEN:
    bpy.ops.wm.open_mainfile(filepath=str(OUT / "spielbrett_geometry_nodes.blend"))
elif not LIBRARY_ONLY:
    bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene
scene.unit_settings.system = "METRIC"
bpy.context.preferences.filepaths.save_version = 0


def material(name, rgb):
    mat = bpy.data.materials.new(name)
    mat.diffuse_color = (*rgb, 1)
    mat.use_nodes = True
    mat.use_backface_culling = True
    shader = mat.node_tree.nodes.get("Principled BSDF")
    shader.inputs["Base Color"].default_value = (*rgb, 1)
    shader.inputs["Roughness"].default_value = 0.85
    return mat


M = {name: bpy.data.materials.get(name) or material(name, color) for name, color in {
    "Beton": (.66, .70, .68), "Spielerfarbe": (.19, .40, .52),
    "Dach": (.68, .27, .16), "Holz": (.43, .26, .12),
    "Metall": (.21, .26, .29), "Dunkel": (.055, .075, .08),
    "Wasser": (.11, .48, .62), "Ebene": (.49, .67, .28),
    "Wald": (.14, .36, .17), "Fels": (.43, .47, .48),
    "Sand": (.79, .61, .33), "Sumpf": (.31, .40, .15),
    "Signal": (.96, .66, .17), "Erz": (.52, .26, .14),
    "Papier": (.91, .87, .73), "Militaer": (.30, .39, .24),
}.items()}
parts = []


@dataclass
class Primitive:
    kind: str
    position: tuple
    parameters: dict
    material: str
    rotation_euler: Euler = field(default_factory=lambda: Euler((0, 0, 0)))
    scale: tuple = (1, 1, 1)


def primitive(kind, pos, params, mat, rot=0):
    part = Primitive(kind, tuple(pos), params, mat, Euler((0, 0, rot)))
    parts.append(part)
    return part


def box(pos, size, mat="Beton", rot=0):
    return primitive("CUBE", pos, {"Size": size}, mat, rot)


def cone(pos, r1, r2, depth, mat, sides=6, rot=0):
    return primitive("CONE", pos, {"Vertices": sides, "Radius Bottom": r1,
                                  "Radius Top": r2, "Depth": depth}, mat, rot)


def cyl(pos, radius, depth, mat, sides=8):
    return cone(pos, radius, radius, depth, mat, sides)


def beam(a, b, width=.06, mat="Metall"):
    mid = (Vector(a) + Vector(b)) / 2
    obj = box(mid, (width, width, (Vector(b) - Vector(a)).length), mat)
    obj.rotation_euler = (Vector(b) - Vector(a)).to_track_quat("Z", "Y").to_euler()



def roof(x, y, z, w, d, h, mat="Dach", pyramid=False):
    return primitive("PYRAMID" if pyramid else "ROOF", (x, y, z),
                     {"width": w, "depth": d, "height": h}, mat)


def socket(group, name, kind="NodeSocketFloat", value=None, output=False):
    s = group.interface.new_socket(name=name, in_out="OUTPUT" if output else "INPUT", socket_type=kind)
    if value is not None:
        s.default_value = value
    return s


def new_group(name):
    g = bpy.data.node_groups.new(name, "GeometryNodeTree")
    socket(g, "Geometry", "NodeSocketGeometry", output=True)
    return g


def node(g, kind, x=0, y=0, label="", parent=None):
    n = g.nodes.new(kind)
    n.parent = parent
    n.location = (x, y)
    n.label = label
    n.width = 175
    return n


def link(g, source, target):
    g.links.new(source, target)


def math_node(g, operation, a, b, x, y):
    n = node(g, "ShaderNodeMath", x, y)
    n.operation = operation
    for i, value in enumerate([a, b]):
        if isinstance(value, (float, int)):
            n.inputs[i].default_value = value
        else:
            link(g, value, n.inputs[i])
    return n.outputs[0]


def vector_node(g, values, x, y):
    n = node(g, "ShaderNodeCombineXYZ", x, y)
    for axis, value in zip("XYZ", values):
        if isinstance(value, (float, int)):
            n.inputs[axis].default_value = value
        else:
            link(g, value, n.inputs[axis])
    return n.outputs["Vector"]


def assign_material(g, geometry, material, x, y):
    n = node(g, "GeometryNodeSetMaterial", x, y)
    link(g, geometry, n.inputs["Geometry"])
    if isinstance(material, str):
        n.inputs["Material"].default_value = M[material]
    else:
        link(g, material, n.inputs["Material"])
    return n.outputs["Geometry"]


def transform_geometry(g, geometry, translation, x, y, rotation=None, scale=None):
    n = node(g, "GeometryNodeTransform", x, y)
    link(g, geometry, n.inputs["Geometry"])
    for name, value in [("Translation", translation), ("Rotation", rotation), ("Scale", scale)]:
        if value is None:
            continue
        if isinstance(value, (tuple, list, Vector, Euler)):
            n.inputs[name].default_value = value
        else:
            link(g, value, n.inputs[name])
    return n.outputs["Geometry"]


def roof_group(pyramid=False):
    g = new_group("GN_Form_Turmdach" if pyramid else "GN_Form_Satteldach")
    for name, value in [("Breite", .65), ("Tiefe", .5), ("Dachhoehe", .2), ("Ueberstand", .035)]:
        s = socket(g, name, value=value)
        s.min_value = 0 if name == "Ueberstand" else .01
    controls = node(g, "NodeGroupInput", -1000, 200)
    cube = node(g, "GeometryNodeMeshCube", -1000, -100, "Geschlossener Würfel als Dachkörper")
    cube.inputs["Size"].default_value = (1, 1, 1)
    for axis in "XYZ":
        cube.inputs["Vertices "+axis].default_value = 2
    position = node(g, "GeometryNodeInputPosition", -1000, -400)
    separate = node(g, "ShaderNodeSeparateXYZ", -790, -400)
    link(g, position.outputs["Position"], separate.inputs["Vector"])
    top = math_node(g, "GREATER_THAN", separate.outputs["Z"], 0, -580, -400)
    ridge = node(g, "ShaderNodeVectorMath", -790, -650, "Oberkante zum First / zur Spitze")
    ridge.operation = "MULTIPLY"
    link(g, position.outputs["Position"], ridge.inputs[0])
    ridge.inputs[1].default_value = (0, 0, 1) if pyramid else (1, 0, 1)
    deform = node(g, "GeometryNodeSetPosition", -350, -100, "First entlang der Gebäude-Längsachse")
    link(g, cube.outputs["Mesh"], deform.inputs["Geometry"])
    link(g, top, deform.inputs["Selection"])
    link(g, ridge.outputs["Vector"], deform.inputs["Position"])
    weld = node(g, "GeometryNodeMergeByDistance", -100, -100, "Geschlossene Firstkante")
    weld.inputs["Distance"].default_value = .00001
    link(g, deform.outputs["Geometry"], weld.inputs["Geometry"])
    twice = math_node(g, "MULTIPLY", controls.outputs["Ueberstand"], 2, -790, 220)
    w = math_node(g, "ADD", controls.outputs["Breite"], twice, -560, 300)
    d = math_node(g, "ADD", controls.outputs["Tiefe"], twice, -560, 100)
    dims = vector_node(g, (w, d, controls.outputs["Dachhoehe"]), -100, 300)
    half = math_node(g, "MULTIPLY", controls.outputs["Dachhoehe"], .5, -100, 520)
    offset = vector_node(g, (0, 0, half), 140, 450)
    geo = transform_geometry(g, weld.outputs["Geometry"], offset, 380, 100, scale=dims)
    out = node(g, "NodeGroupOutput", 630, 100)
    link(g, geo, out.inputs["Geometry"])
    return g


ROOF_GROUP = bpy.data.node_groups.get("GN_Form_Satteldach") or roof_group()
TOWER_ROOF_GROUP = bpy.data.node_groups.get("GN_Form_Turmdach") or roof_group(True)


def building_group():
    g = new_group("GN_Modul_Gebaeude_rundum")
    for name, value in [("Breite", .65), ("Tiefe", .5), ("Wandhoehe", .4),
                         ("Dachhoehe", .2), ("Ueberstand", .035)]:
        socket(g, name, value=value)
    socket(g, "Fassade", "NodeSocketMaterial", M["Beton"])
    socket(g, "Dach", "NodeSocketMaterial", M["Dach"])
    socket(g, "Dach aktiv", "NodeSocketBool", True)
    inputs = node(g, "NodeGroupInput", -1200, 300)
    w, d, h = [inputs.outputs[n] for n in ["Breite", "Tiefe", "Wandhoehe"]]
    dims = vector_node(g, (w, d, h), -930, 400)
    half = math_node(g, "MULTIPLY", h, .5, -930, 150)
    center = vector_node(g, (0, 0, half), -700, 150)
    cube = node(g, "GeometryNodeMeshCube", -700, 430, "Grundriss = Breite × Tiefe")
    link(g, dims, cube.inputs["Size"])
    walls = transform_geometry(g, cube.outputs["Mesh"], center, -450, 430)
    walls = assign_material(g, walls, inputs.outputs["Fassade"], -190, 430)
    roof_node = node(g, "GeometryNodeGroup", -700, 800, "Dachmaße aus demselben Grundriss")
    roof_node.node_tree = ROOF_GROUP
    for name in ["Breite", "Tiefe", "Dachhoehe", "Ueberstand"]:
        link(g, inputs.outputs[name], roof_node.inputs[name])
    roof_offset = vector_node(g, (0, 0, h), -700, 1040)
    roof_geo = transform_geometry(g, roof_node.outputs["Geometry"], roof_offset, -450, 800)
    roof_geo = assign_material(g, roof_geo, inputs.outputs["Dach"], -190, 800)
    join = node(g, "GeometryNodeJoinGeometry", 1050, 500, "Vier gestaltete Fassaden + passendes Dach")
    link(g, walls, join.inputs["Geometry"])
    roof_switch = node(g, "GeometryNodeSwitch", 550, 800, "Optionaler Dachkörper")
    roof_switch.input_type = "GEOMETRY"
    link(g, inputs.outputs["Dach aktiv"], roof_switch.inputs["Switch"])
    link(g, roof_geo, roof_switch.inputs["True"])
    link(g, roof_switch.outputs["Output"], join.inputs["Geometry"])
    # Vier Fassaden, sechs Fenster; die Türen bleiben zwischen den Fenstern frei.
    for i, (axis, sign, along) in enumerate([(0, -1, 0), (0, 1, 0),
                                             (1, -1, -.28), (1, -1, .28),
                                             (1, 1, -.28), (1, 1, .28)]):
        y = -i*330-200
        reach = math_node(g, "MULTIPLY", w if axis == 0 else d, sign*.5, -930, y)
        reach = math_node(g, "ADD", reach, sign*.008, -700, y)
        height = math_node(g, "MULTIPLY", h, .63, -930, y-150)
        tangent = math_node(g, "MULTIPLY", w, along, -700, y-150)
        pos = vector_node(g, (reach if axis == 0 else tangent, reach if axis == 1 else 0, height), -450, y)
        window = node(g, "GeometryNodeMeshCube", -190, y, "Fenster an Fassade "+str(i+1))
        window.inputs["Size"].default_value = (.018, .10, .075) if axis == 0 else (.075, .018, .075)
        geo = transform_geometry(g, window.outputs["Mesh"], pos, 70, y)
        geo = assign_material(g, geo, "Dunkel", 320, y)
        link(g, geo, join.inputs["Geometry"])
    # Zwei Türen verbinden Vorder- und Rückseite mit dem Boden.
    for i, sign in enumerate([-1, 1]):
        y = -2300-i*330
        reach = math_node(g, "MULTIPLY", d, sign*.5, -930, y)
        reach = math_node(g, "ADD", reach, sign*.009, -700, y)
        dh = math_node(g, "MULTIPLY", h, .52, -930, y-150)
        cz = math_node(g, "MULTIPLY", dh, .5, -700, y-150)
        pos = vector_node(g, (0, reach, cz), -450, y)
        dims = vector_node(g, (.105, .018, dh), -450, y-150)
        door = node(g, "GeometryNodeMeshCube", -190, y)
        link(g, dims, door.inputs["Size"])
        geo = transform_geometry(g, door.outputs["Mesh"], pos, 70, y)
        geo = assign_material(g, geo, "Dunkel", 320, y)
        link(g, geo, join.inputs["Geometry"])
    output = node(g, "NodeGroupOutput", 1310, 500)
    link(g, join.outputs["Geometry"], output.inputs["Geometry"])
    return g


BUILDING_GROUP = bpy.data.node_groups.get("GN_Modul_Gebaeude_rundum") or building_group()


def geometry_nodes(obj, identifier):
    group = new_group("GN_"+identifier)
    group.is_modifier = True
    for name in ["Breite", "Tiefe", "Hoehe"]:
        s = socket(group, name, value=1)
        s.min_value, s.max_value = .1, 5
        s.description = "Skalierungsfaktor; alle Bauteile bleiben zusammenpassend"
    angle = socket(group, "Drehung", value=0)
    angle.subtype = "ANGLE"
    socket(group, "Spielerfarbe", "NodeSocketMaterial", M["Spielerfarbe"])
    has_roof = any(p.kind in {"ROOF", "PYRAMID", "BUILDING"} for p in parts)
    if has_roof:
        socket(group, "Dachhoehe", value=1).min_value = .1
        s = socket(group, "Dachueberstand", value=.035)
        s.min_value, s.max_value = 0, .15
    controls = node(group, "NodeGroupInput", -450, 400, "Gemeinsame Parameter")
    join = node(group, "GeometryNodeJoinGeometry", 2700, 100, "Alle geschlossenen Bauteile")
    for index, part in enumerate(parts):
        frame = node(group, "NodeFrame", (index % 3)*900, -(index//3)*800)
        frame.label = f"{index+1:02d} / {part.kind} / {part.material}"
        def n(kind, x, y=0, label=""):
            return node(group, kind, x, y, label, frame)
        if part.kind in {"ROOF", "PYRAMID", "BUILDING"}:
            source = n("GeometryNodeGroup", 0, label="Grundriss und Dach gekoppelt")
            source.node_tree = BUILDING_GROUP if part.kind == "BUILDING" else (TOWER_ROOF_GROUP if part.kind == "PYRAMID" else ROOF_GROUP)
            for name, key in [("Breite", "width"), ("Tiefe", "depth")]:
                source.inputs[name].default_value = part.parameters[key]
            if part.kind == "BUILDING":
                source.inputs["Wandhoehe"].default_value = part.parameters["height"]
                source.inputs["Fassade"].default_value = M[part.material]
                source.inputs["Dach"].default_value = M[part.parameters["roof_material"]]
                source.inputs["Dach aktiv"].default_value = part.parameters.get("roof_enabled", True)
                if part.material == "Spielerfarbe":
                    link(group, controls.outputs["Spielerfarbe"], source.inputs["Fassade"])
                rh = part.parameters["roof_height"]
            else:
                rh = part.parameters["height"]
            height = n("ShaderNodeMath", 0, -430, "Dachneigung")
            height.operation = "MULTIPLY"
            height.inputs[1].default_value = rh
            link(group, controls.outputs["Dachhoehe"], height.inputs[0])
            link(group, height.outputs[0], source.inputs["Dachhoehe"])
            link(group, controls.outputs["Dachueberstand"], source.inputs["Ueberstand"])
            geometry = source.outputs["Geometry"]
        elif part.kind == "ICOSPHERE":
            source = n("GeometryNodeMeshIcoSphere", 0, label="Facettierter Rohstoffkörper")
            source.inputs["Radius"].default_value = part.parameters["Radius"]
            source.inputs["Subdivisions"].default_value = 1
            geometry = source.outputs["Mesh"]
        elif part.kind == "TORUS":
            path = n("GeometryNodeCurvePrimitiveCircle", 0, label="Geschlossener Rand")
            path.inputs["Resolution"].default_value = 8
            path.inputs["Radius"].default_value = part.parameters["Radius"]
            profile = n("GeometryNodeCurvePrimitiveCircle", 0, -240, "Vierseitiger Randquerschnitt")
            profile.inputs["Resolution"].default_value = 4
            profile.inputs["Radius"].default_value = part.parameters["Thickness"]
            source = n("GeometryNodeCurveToMesh", 250, -240)
            source.inputs["Fill Caps"].default_value = True
            link(group, path.outputs["Curve"], source.inputs["Curve"])
            link(group, profile.outputs["Curve"], source.inputs["Profile Curve"])
            geometry = source.outputs["Mesh"]
        else:
            source = n("GeometryNodeMeshCube" if part.kind == "CUBE" else "GeometryNodeMeshCone", 0)
            for name, value in part.parameters.items():
                if name != "Cap Material":
                    source.inputs[name].default_value = value
            if part.kind == "CUBE":
                for axis in "XYZ":
                    source.inputs["Vertices "+axis].default_value = 2
                geometry = source.outputs["Mesh"]
            else:
                source.fill_type = "NGON"
                source.inputs["Side Segments"].default_value = 1
                source.inputs["Fill Segments"].default_value = 1
                center = n("GeometryNodeTransform", 230, -300, "Kegel um lokale Mitte zentrieren")
                center.inputs["Translation"].default_value = (0, 0, -part.parameters["Depth"]/2)
                link(group, source.outputs["Mesh"], center.inputs["Geometry"])
                geometry = center.outputs["Geometry"]
        transform = n("GeometryNodeTransform", 260, 70, "Bauteil im dreidimensionalen Modell")
        transform.inputs["Translation"].default_value = part.position
        transform.inputs["Rotation"].default_value = tuple(part.rotation_euler)
        transform.inputs["Scale"].default_value = part.scale
        link(group, geometry, transform.inputs["Geometry"])
        geometry = transform.outputs["Geometry"]
        if part.kind != "BUILDING":
            mat = n("GeometryNodeSetMaterial", 490, 70, part.material)
            mat.inputs["Material"].default_value = M[part.material]
            if part.material == "Spielerfarbe":
                link(group, controls.outputs["Spielerfarbe"], mat.inputs["Material"])
            link(group, geometry, mat.inputs["Geometry"])
            geometry = mat.outputs["Geometry"]
            if "Cap Material" in part.parameters:
                caps = n("FunctionNodeBooleanMath", 490, -230, "Beide Stirnflächen")
                caps.operation = "OR"
                link(group, source.outputs["Top"], caps.inputs[0])
                link(group, source.outputs["Bottom"], caps.inputs[1])
                end_material = n("GeometryNodeSetMaterial", 710, 70, "Helles Stirnholz auf beiden Seiten")
                end_material.inputs["Material"].default_value = M[part.parameters["Cap Material"]]
                link(group, geometry, end_material.inputs["Geometry"])
                link(group, caps.outputs[0], end_material.inputs["Selection"])
                geometry = end_material.outputs["Geometry"]
        link(group, geometry, join.inputs["Geometry"])
    bounds = node(group, "GeometryNodeBoundBox", 2950, -220)
    link(group, join.outputs["Geometry"], bounds.inputs["Geometry"])
    split = node(group, "ShaderNodeSeparateXYZ", 3170, -220)
    link(group, bounds.outputs["Min"], split.inputs["Vector"])
    low = math_node(group, "MULTIPLY", split.outputs["Z"], -1, 3390, -220)
    offset = vector_node(group, (0, 0, low), 3610, -220)
    geometry = transform_geometry(group, join.outputs["Geometry"], offset, 3830, 100)
    scale = vector_node(group, tuple(controls.outputs[k] for k in ["Breite", "Tiefe", "Hoehe"]), 3610, 450)
    rot = vector_node(group, (0, 0, controls.outputs["Drehung"]), 3830, 450)
    geometry = transform_geometry(group, geometry, (0, 0, 0), 4060, 100, rotation=rot, scale=scale)
    flat = node(group, "GeometryNodeSetShadeSmooth", 4300, 100, "Lesbare Flächen aus allen Richtungen")
    flat.domain = "FACE"
    flat.inputs["Shade Smooth"].default_value = False
    link(group, geometry, flat.inputs["Geometry"])
    output = node(group, "NodeGroupOutput", 4540, 100)
    link(group, flat.outputs["Geometry"], output.inputs["Geometry"])
    modifier = obj.modifiers.new("Prozedurales Spielbrett-Modell", "NODES")
    modifier.node_group = group
    return group


def house(x=0, y=0, w=.65, d=.5, h=.4, mat="Beton", base=0, roof_material="Dach"):
    return primitive("BUILDING", (x, y, base),
                     {"width": w, "depth": d, "height": h,
                      "roof_height": min(w, d)*.38, "roof_material": roof_material}, mat)


def tree(x, y, scale=1):
    cyl((x, y, .16*scale), .055*scale, .32*scale, "Holz", 5)
    cone((x, y, .49*scale), .25*scale, 0, .58*scale, "Wald", 5)


def rail(y=0, length=1.4):
    for i in range(6):
        box((-length/2 + length*(i+.5)/6, y, .035), (.09, .42, .07), "Holz")
    for offset in [-.14, .14]:
        box((0, y+offset, .09), (length, .045, .055), "Metall")


def station(kind):
    box((0, .04, .055), (1.35, .77, .11))
    house(w=.65 if kind == 0 else 1.05, d=.5, h=.4 if kind == 0 else .5, base=.11)
    rail(-.60, 1.5)
    if kind >= 1:
        box((-.42, .14, .56), (.24, .28, .90), "Spielerfarbe")
        roof(-.42, .14, 1.01, .24, .28, .19, pyramid=True)
        for y in [-.007, .287]:
            box((-.42, y, .88), (.13, .016, .13), "Papier")
        for x in [-.547, -.293]:
            box((x, .14, .88), (.016, .13, .13), "Papier")
    if kind == 2:
        box((.30, .08, .83), (.12, .12, .78), "Signal")
        box((.30, .08, 1.15), (.36, .16, .14), "Signal")


def crane(x=0, y=0):
    box((x, y, .11), (.20, .20, .12), "Metall")
    box((x, y, .47), (.10, .10, .72), "Signal")
    box((x+.22, y, .84), (.65, .09, .09), "Signal")
    beam((x, y, .44), (x+.39, y, .80), .04, "Signal")
    beam((x+.49, y, .81), (x+.49, y, .48), .025)


def harbor(big=False):
    box((0, 0, .06), (1.3, .85, .12))
    house(-.35, .13, .42, .4, .28, base=.12)
    crane(.19, .12)
    for x in [-.45, .35]:
        box((x, -.53, .065), (.22, .55, .13), "Holz")
        for y in [-.50, -.74]:
            cyl((x, y, .16), .035, .11, "Metall", 6)
    if big:
        crane(-.46, -.26)
        box((.39, -.17, .22), (.35, .24, .32), "Spielerfarbe")


def ship(war=False):
    # Sechseckiger Rumpf mit flachem Deck, nach unten schmaler; Aufbauten sitzen auf.
    hull = cone((0, 0, .12), .46, .64, .24, "Militaer" if war else "Spielerfarbe", 6)
    hull.scale = (1.30, .52, 1)
    deck = cyl((0, 0, .255), .64, .03, "Metall", 6)
    deck.scale = (1.30, .52, 1)
    box((-.34, 0, .395), (.27, .27, .25), "Beton")
    for y in [-.142, .142]:
        box((-.34, y, .44), (.18, .016, .065), "Dunkel")
    cyl((-.38, 0, .59), .06, .14, "Dunkel", 6)
    if war:
        cyl((.22, 0, .36), .15, .18, "Militaer", 6)
        beam((.22, 0, .41), (.68, 0, .45), .065)
        beam((-.11, 0, .27), (-.11, 0, .76), .035)
    else:
        for x, mat in [(-.02, "Dach"), (.30, "Signal")]:
            box((x, 0, .37), (.27, .28, .20), mat)


def bank_materialien():
    for name, color in {
        "Bank_Kalkstein": (.76, .82, .79),
        "Bank_Glas": (.025, .24, .24),
        "Bank_Gold": (.94, .53, .13),
        "Bank_Mint": (.16, .83, .39),
        "Bank_Banderole": (.98, .93, .66),
        "Zentralbank_Lapis": (.05, .13, .32),
        "Zentralbank_Sockel": (.23, .32, .39),
    }.items():
        M[name] = bpy.data.materials.get(name) or material(name, color)


def bank_medaillon(x, y, z, radius):
    sign = cyl((x, y, z), radius, .033, "Bank_Gold", 8)
    sign.rotation_euler.x = math.pi / 2


def geldbuendel(x, y, basis, lagen, winkel):
    hoehe = .071 * lagen
    z = basis + hoehe / 2
    box((x, y, z), (.21, .134, hoehe), "Bank_Mint", winkel)
    box((x, y, z), (.054, .142, hoehe + .004), "Bank_Banderole", winkel)
    if lagen == 3:
        box((x, y, basis + .071), (.209, .135, .009), "Bank_Glas", winkel)


def bank(fuellstand=0):
    bank_materialien()
    stein, glas, gold = "Bank_Kalkstein", "Bank_Glas", "Bank_Gold"
    box((0, 0, .055), (1.34, 1.07, .11), "Metall")
    box((0, 0, .133), (1.25, 1.00, .046), stein)
    box((0, 0, .44), (1.05, .72, .57), glas)
    box((0, 0, .75), (1.22, .90, .08), stein)
    box((0, 0, .805), (1.16, .86, .032), gold)
    box((0, 0, 1.015), (.57, .47, .39), glas)
    box((0, 0, 1.245), (.65, .56, .07), stein)
    box((0, 0, 1.306), (.50, .40, .052), "Spielerfarbe")
    for y in (-.356, .356):
        for x in (-.49, -.28, .28, .49):
            box((x, y, .44), (.058, .104, .57), stein)
        bank_medaillon(0, y * .72, 1.05, .102)
    for x in (-.525, .525):
        box((x, 0, .48), (.026, .74, .040), gold)
    for x in (-.288, .288):
        box((x, 0, 1.02), (.04, .48, .39), "Spielerfarbe")

    # Zuerst die beiden Dachterrassen, danach Stapel an den Eingängen.
    stapel = [
        (-.42, -.15, .821, 2, -.19), (.42, .15, .821, 2, -.19),
        (.40, -.21, .821, 3, .18), (-.40, .21, .821, 3, .18),
        (-.25, -.435, .156, 2, .14), (.25, .435, .156, 2, .14),
        (.33, -.44, .156, 3, -.20), (-.33, .44, .156, 3, -.20),
        (.04, -.344, .821, 2, -.09), (-.04, .344, .821, 2, -.09),
    ]
    for eintrag in stapel[:(0, 2, 4, 10)[fuellstand]]:
        geldbuendel(*eintrag)


def zentralbank():
    bank_materialien()
    stein, blau, gold = "Bank_Kalkstein", "Zentralbank_Lapis", "Bank_Gold"
    sockel = "Zentralbank_Sockel"
    box((0, 0, .07), (1.94, 1.53, .14), sockel)
    box((0, 0, .18), (1.82, 1.42, .08), stein)
    box((0, 0, .46), (1.42, .93, .48), blau)
    box((0, 0, .72), (1.63, 1.19, .10), stein)
    box((0, 0, .79), (1.57, 1.14, .04), gold)
    box((0, 0, 1.02), (.97, .80, .42), stein)
    box((0, 0, 1.25), (1.06, .87, .07), sockel)
    cyl((0, 0, 1.36), .40, .16, gold, 8)
    cone((0, 0, 1.58), .40, .185, .29, blau, 8)
    cyl((0, 0, 1.73), .188, .048, gold, 8)
    cone((0, 0, 1.825), .055, .0, .14, gold, 8)
    for x in (-.61, .61):
        box((x, 0, .91), (.34, .86, .20), blau)
        box((x, 0, 1.02), (.38, .90, .038), stein)
    for y in (-.51, .51):
        for x in (-.64, -.42, .42, .64):
            box((x, y, .46), (.083, .117, .48), stein)
        bank_medaillon(0, y * .80, 1.04, .17)
        box((0, y * 1.09, .27), (.46, .22, .10), sockel)
        box((0, y * 1.14, .235), (.53, .25, .054), stein)


BANK_VARIANTEN = [
    ("GESCHAEFTSBANK_EINE_ANLEIHE", "Geschäftsbank · Stufe 2", lambda: bank(1)),
    ("GESCHAEFTSBANK_ZWEI_ANLEIHEN", "Geschäftsbank · Stufe 3", lambda: bank(2)),
    ("GESCHAEFTSBANK_VIELE_ANLEIHEN", "Geschäftsbank · Stufe 4", lambda: bank(3)),
    ("ZENTRALBANK", "Zentralbank", zentralbank),
]


def farm():
    house(-.25, .15, .55, .45, .36, "Dach")
    for y in [-.41, -.10]:
        box((.31, y, .18), (.66, .045, .08), "Holz")
    for x in [0, .62]:
        box((x, -.255, .18), (.045, .35, .08), "Holz")
        for y in [-.41, -.10]:
            box((x, y, .13), (.055, .055, .26), "Holz")
    box((.31, -.26, .16), (.26, .12, .14), "Papier")
    for x in [.23, .39]:
        box((x, -.26, .05), (.045, .12, .10), "Dunkel")
    box((.47, -.26, .21), (.10, .12, .12), "Papier")


def fisher():
    for x in [-.35, 0, .35]:
        box((x, -.09, .055), (.31, .70, .11), "Holz")
    house(-.18, .10, .40, .38, .29, "Spielerfarbe", base=.11)
    beam((.32, -.15, .09), (.58, -.15, .63), .03, "Holz")
    beam((.58, -.15, .63), (.65, -.15, .08), .012)


def factory(kind):
    house(-.20, .05, .82, .59, .36)
    cyl((.38, .19, .46), .10, .92, "Dach", 6)
    if kind == "ZIEGELBRENNER":
        for i in range(3):
            box((.34, -.30, .06+i*.10), (.42, .18, .09), "Dach")
    else:
        box((.31, -.28, .19), (.42, .23, .38), "Metall")
        cyl((-.34, .08, .60), .09, .60, "Dach", 6)


def mine(kind):
    color = {"LEHMINE": "Dach", "KOHLEMINE": "Dunkel", "EISENMINE": "Erz"}[kind]
    cone((-.20, .12, .25), .49, .22, .50, "Fels", 5)
    box((-.20, -.245, .16), (.25, .035, .31), "Dunkel")
    beam((-.41, -.29, 0), (-.41, -.29, .39), .07, "Holz")
    beam((.01, -.29, 0), (.01, -.29, .39), .07, "Holz")
    beam((-.45, -.29, .36), (.05, -.29, .36), .07, "Holz")
    cone((.39, -.06, .13), .24, .07, .26, color, 5)
    # Fördergerüst mit Tiefe statt einer einzelnen flachen Front.
    for y in [-.29, .11]:
        for x in [-.41, .01]:
            if y > 0:
                beam((x, y, 0), (x, y, .39), .07, "Holz")
    for x in [-.41, .01]:
        beam((x, -.29, .36), (x, .11, .36), .07, "Holz")


def forester():
    house(-.24, -.10, .5, .42, .31, "Holz")
    tree(.35, .19, .9)
    for i in range(2):
        log = cyl((.23+i*.15, -.32, .07), .07, .36, "Holz", 6)
        log.rotation_euler.x = math.pi/2


def derrick():
    box((0, 0, .05), (.73, .65, .10), "Metall")
    for x in [-.27, .27]:
        for y in [-.22, .22]:
            beam((x, y, .10), (x*.28, y*.28, 1.07), .065, "Signal")
    box((0, 0, .61), (.39, .33, .055), "Signal")
    box((0, 0, 1.08), (.25, .23, .07), "Metall")
    for y in [-.17, .17]:
        beam((-.23, y, .20), (.14, y*.4, .74), .035, "Metall")
    for x in [-.20, .20]:
        beam((x, -.19, .20), (x*.4, .13, .74), .035, "Metall")


def refinery(synthetic=False):
    box((0, 0, .04), (1.18, .78, .08))
    for x, radius, height in [(-.37, .18, .42), (.04, .16, .65), (.39, .11, .95)]:
        cyl((x, .10, .08+height/2), radius, height, "Metall", 8)
        beam((x, .10, .22), (x, -.25, .22), .06, "Signal")
    beam((-.37, -.25, .22), (.39, -.25, .22), .06, "Signal")
    beam((-.37, .28, .22), (.39, .28, .22), .06, "Signal")
    if synthetic:
        box((-.25, -.26, .37), (.37, .28, .31), "Dunkel")


def tank():
    for y in [-.25, .25]:
        box((0, y, .15), (.97, .17, .30), "Dunkel")
    box((0, 0, .26), (.86, .43, .24), "Militaer")
    cyl((-.06, 0, .46), .22, .21, "Militaer", 6)
    beam((.02, 0, .48), (.70, 0, .48), .085, "Militaer")
    box((-.31, 0, .40), (.21, .28, .05), "Metall")


def extractor():
    box((0, 0, .09), (.65, .5, .18), "Metall")
    box((-.18, 0, .32), (.19, .33, .36), "Signal")
    beam((-.17, 0, .47), (.27, 0, .68), .095, "Signal")
    beam((.27, 0, .68), (.46, 0, .30), .075, "Signal")
    box((.47, 0, .23), (.22, .29, .16), "Metall")
    for y in [-.19, .19]:
        beam((-.27, y, .18), (-.10, y, .45), .045, "Signal")


def marker():
    cyl((0, 0, .045), .36, .09, "Signal", 12)
    beam((0, 0, .08), (0, 0, .69), .04)
    box((.18, 0, .56), (.36, .045, .22), "Spielerfarbe")


def terrain(kind):
    color = {"EBENE": "Ebene", "WALD": "Wald", "GEBIRGE": "Fels",
             "WUESTE": "Sand", "SUMPF": "Sumpf", "WASSER": "Wasser"}[kind]
    cone((0, 0, .04), .86, .86, .08, color, 3)
    if kind == "WALD":
        tree(-.20, -.16, .75)
        tree(.22, -.14, .60)
        tree(0, .28, .80)
    elif kind == "GEBIRGE":
        cone((-.13, .08, .33), .28, 0, .50, "Fels", 5)
        cone((.23, -.13, .24), .23, 0, .32, "Beton", 4)
    elif kind == "WUESTE":
        cone((-.11, .12, .16), .30, 0, .16, "Sand", 4)
    elif kind == "SUMPF":
        cyl((0, -.10, .085), .22, .012, "Wasser", 8)
        for x in [-.24, -.16, .29]:
            beam((x, .10, .08), (x, .10, .30), .024, "Wald")


def pond():
    cyl((0, 0, .04), .87, .08, "Ebene", 6)
    cyl((0, 0, .085), .57, .012, "Wasser", 12)


def deposit(kind):
    color = {"ROHOEL": "Dunkel", "EISENERZ": "Erz", "KOHLE": "Dunkel", "LEHM": "Dach"}[kind]
    if kind == "ROHOEL":
        cyl((0, 0, .018), .34, .036, color, 8)
        cone((.05, .05, .13), .09, .04, .20, color, 6)
    else:
        for x, y, radius, height in [(-.18, .06, .22, .24), (.15, .10, .20, .32), (0, -.18, .18, .19)]:
            cone((x, y, height/2), radius, radius*.35, height, color, 5)


assets = []
library = bpy.data.collections.get("SPIELBRETT_MODELLE")
if library is None:
    library = bpy.data.collections.new("SPIELBRETT_MODELLE")
    scene.collection.children.link(library)


def add(identifier, label, category, build, parent=None, position=None):
    parts.clear()
    build()
    bpy.ops.object.select_all(action="DESELECT")
    # Leeres Träger-Mesh: sämtliche sichtbare Geometrie entsteht erst im Node-Baum.
    obj = bpy.data.objects.new(identifier, bpy.data.meshes.new(identifier+"_Leer"))
    collection = bpy.data.collections.new(identifier)
    (parent or library).children.link(collection)
    collection.objects.link(obj)
    obj.select_set(True)
    bpy.context.view_layer.objects.active = obj
    group = geometry_nodes(obj, identifier)
    obj["spiel_typ"] = identifier
    obj["bezeichnung"] = label
    obj["kategorie"] = category
    bpy.context.view_layer.update()
    evaluated = obj.evaluated_get(bpy.context.evaluated_depsgraph_get())
    mesh = evaluated.to_mesh()
    mesh.calc_loop_triangles()
    triangles, vertices = len(mesh.loop_triangles), len(mesh.vertices)
    assert 0 < triangles <= 600, (identifier, triangles)
    assert abs(min(v.co.z for v in mesh.vertices)) < 1e-5, identifier
    # Alle Grundkörper sind geschlossene Volumen, ohne offene Dachunterseiten.
    uses = {}
    for poly in mesh.polygons:
        for a, b in poly.edge_keys:
            edge = tuple(sorted((a, b)))
            uses[edge] = uses.get(edge, 0)+1
    assert all(n == 2 for n in uses.values()), (identifier, "offene Geometrie")
    evaluated.to_mesh_clear()
    bpy.ops.export_scene.gltf(filepath=str(OUT / "glb" / (identifier.lower()+".glb")),
                              export_format="GLB", use_selection=True, use_active_scene=True, export_yup=True,
                              export_cameras=False, export_lights=False, export_apply=True)
    assets.append({"id": identifier, "name": label, "category": category,
                   "file": "glb/"+identifier.lower()+".glb",
                   "node_group": group.name, "nodes": len(group.nodes),
                   "vertices": vertices, "triangles": triangles,
                   "dimensions_blender": list(obj.dimensions)})
    # Nur in der Blender-Katalogansicht verteilt; die GLBs bleiben am Ursprung.
    index = len(assets)-1
    obj.location = position if position is not None else ((index % 6 - 2.5)*2.5, -(index//6)*3.6, 0)
    return assets[-1]


def build_catalog():

    for identifier, label, build in [
        ("HAUPTBAHNHOF", "Hauptbahnhof", lambda: station(2)),
        ("BAHNHOF", "Bahnhof", lambda: station(0)),
        ("GROSSBAHNHOF", "Großbahnhof", lambda: station(1)),
        ("HAFEN", "Hafen", lambda: harbor(False)),
        ("GROSSHAFEN", "Großhafen", lambda: harbor(True)),
        ("EISENBAHNLINIE", "Eisenbahnlinie", rail),
        ("FRACHTSCHIFF", "Frachtschiff", ship),
        ("GESCHAEFTSBANK", "Geschäftsbank", bank),
        ("VIEHHOF", "Viehhof", farm),
        ("ANGLER", "Angler", fisher),
        ("ZIEGELBRENNER", "Ziegelbrenner", lambda: factory("ZIEGELBRENNER")),
        ("LEHMINE", "Lehmine", lambda: mine("LEHMINE")),
        ("FOERSTER", "Förster", forester),
        ("BOHRTURM", "Bohrturm", derrick),
        ("RAFFINERIE", "Raffinerie", refinery),
        ("SYNTHETIK_RAFFINERIE", "Synthetik-Raffinerie", lambda: refinery(True)),
        ("KOHLEMINE", "Kohlemine", lambda: mine("KOHLEMINE")),
        ("STAHLFABRIK", "Stahlfabrik", lambda: factory("STAHLFABRIK")),
        ("EISENMINE", "Eisenmine", lambda: mine("EISENMINE")),
    ]:
        add(identifier, label, "BauteilTyp", build)
    add("PANZER", "Panzer", "KriegsEinheitTyp", tank)
    add("KRIEGSSCHIFF", "Kriegsschiff", "KriegsEinheitTyp", lambda: ship(True))
    add("ABBAUEINHEIT", "Abbaueinheit", "SpielObjektForm", extractor)
    add("MARKIERUNG", "Markierung", "SpielObjektForm", marker)
    add("TEICH", "Teich · Sonderfeld", "SpezialfeldTyp", pond)
    for kind, label in [("EBENE", "Ebene"), ("WALD", "Wald"), ("GEBIRGE", "Gebirge"),
                        ("WUESTE", "Wüste"), ("SUMPF", "Sumpf"), ("WASSER", "Wasser")]:
        add("GELAENDE_"+kind, label, "GelaendeTyp" if kind != "WASSER" else "Wasser", lambda k=kind: terrain(k))
    for kind, label in [("ROHOEL", "Rohöl"), ("EISENERZ", "Eisenerz"), ("KOHLE", "Kohle"), ("LEHM", "Lehm")]:
        add("VORKOMMEN_"+kind, label+" · Vorkommen", "VorkommensArt", lambda k=kind: deposit(k))
    for identifier, label, build in BANK_VARIANTEN:
        add(identifier, label, "BankDarstellung", build)

    # Abgleich mit den tatsächlichen Domänen-Enums statt einer zweiten Typenliste.
    for filename, enum, category, prefix in [
        ("Bauteile.kt", "BauteilTyp", "BauteilTyp", ""),
        ("KartenBelegung.kt", "KriegsEinheitTyp", "KriegsEinheitTyp", ""),
        ("Spielkarte.kt", "GelaendeTyp", "GelaendeTyp", "GELAENDE_"),
        ("Spielkarte.kt", "VorkommensArt", "VorkommensArt", "VORKOMMEN_"),
        ("Spielkarte.kt", "SpezialfeldTyp", "SpezialfeldTyp", ""),
    ]:
        path = ROOT / "core/domain/src/main/kotlin/de/teutonstudio/zentralbank/fachlogik/modell" / filename
        source = path.read_text()
        body = re.search(r"enum class " + enum + r"\b[^{}]*\{([^}]+)", source).group(1)
        expected = {prefix + name for name in re.findall(r"^    ([A-Z][A-Z_]+)\s*[,\(]", body, re.M)}
        actual = {a["id"] for a in assets if a["category"] == category}
        assert expected and expected == actual, (enum, expected, actual)

    manifest = {"format": 3, "revision": "Rundum-Ansicht und gekoppelte Dachgrundrisse", "procedural": "Geometry Nodes", "blender_up": "Z", "gltf_up": "Y", "forward_blender": "+X",
                "origin": "Bodenmitte", "units": "meter", "aliases": {"SCHIENE": "EISENBAHNLINIE"},
                "assets": assets}
    (OUT / "manifest.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2)+"\n")

    # Präsentationshilfen sind separat und gelangen nicht in die Einzel-Exporte.
    presentation = bpy.data.collections.new("PRAESENTATION_nicht_exportieren")
    scene.collection.children.link(presentation)


    def present(obj):
        for old in list(obj.users_collection):
            old.objects.unlink(obj)
        presentation.objects.link(obj)
        return obj


    ink = material("Beschriftung", (.025, .04, .05))
    background = material("Hintergrund", (.76, .80, .77))
    for i, asset in enumerate(assets):
        x, y = ((i % 6 - 2.5)*2.5, -(i//6)*3.6)
        bpy.ops.object.text_add(location=(x, y-1.20, .015))
        label = present(bpy.context.object)
        label.name = "Label_"+asset["id"]
        label.data.body = asset["name"]
        label.data.align_x = "CENTER"
        label.data.size = .18 if len(asset["name"]) < 19 else .145
        label.data.materials.append(ink)
        bpy.ops.object.text_add(location=(x, y-1.43, .015))
        stat = present(bpy.context.object)
        stat.name = "Stats_"+asset["id"]
        stat.data.body = str(asset["triangles"])+" Dreiecke"
        stat.data.size = .105
        stat.data.align_x = "CENTER"
        stat.data.materials.append(ink)

    bpy.ops.object.text_add(location=(0, 1.9, .015))
    title = present(bpy.context.object)
    title.data.body = "FIATSTANDARD / SPIELBRETT"
    title.data.size = .43
    title.data.align_x = "CENTER"
    title.data.materials.append(ink)
    bpy.ops.object.text_add(location=(0, 1.42, .015))
    subtitle = present(bpy.context.object)
    subtitle.data.body = "34 Geometry-Nodes-Modelle  /  prozedural  /  keine Texturen"
    subtitle.data.size = .18
    subtitle.data.align_x = "CENTER"
    subtitle.data.materials.append(ink)

    bpy.ops.mesh.primitive_plane_add(size=200, location=(0, -8.7, -.025))
    plane = present(bpy.context.object)
    plane.name = "Katalog_Hintergrund"
    plane.data.materials.append(background)
    bpy.ops.object.camera_add(location=(0, -34, 25))
    camera = present(bpy.context.object)
    target = Vector((0, -8.7, 0))
    camera.rotation_euler = (target-camera.location).to_track_quat("-Z", "Y").to_euler()
    camera.data.type = "ORTHO"
    camera.data.ortho_scale = 20.5
    scene.camera = camera
    for location, energy, size in [((-6, -3, 14), 900, 9), ((8, -1, 10), 600, 8)]:
        bpy.ops.object.light_add(type="AREA", location=location)
        light = present(bpy.context.object)
        light.data.energy = energy
        light.data.shape = "DISK"
        light.data.size = size
    scene.world = bpy.data.worlds.new("Studio")
    scene.world.use_nodes = True
    scene.world.node_tree.nodes["Background"].inputs["Color"].default_value = (.76, .80, .82, 1)
    scene.world.node_tree.nodes["Background"].inputs["Strength"].default_value = .35
    scene.render.engine = "CYCLES"
    scene.cycles.samples = 24
    scene.cycles.use_denoising = True
    scene.render.resolution_x = 2400
    scene.render.resolution_y = 2200
    scene.render.resolution_percentage = 100
    scene.view_settings.view_transform = "Standard"
    scene.render.image_settings.file_format = "PNG"
    scene.render.filepath = str(OUT / "vorschau.png")
    for asset in assets:
        bpy.data.objects[asset["id"]].rotation_euler.z = math.radians(35)
    # Startansicht in Blender zeigt die Modelle mit ihren Materialfarben.
    bpy.ops.object.select_all(action="DESELECT")
    selected = bpy.data.objects["HAUPTBAHNHOF"]
    selected.select_set(True)
    bpy.context.view_layer.objects.active = selected
    for screen in bpy.data.screens:
        for area in screen.areas:
            if area.type == "VIEW_3D":
                area.spaces.active.shading.type = "MATERIAL"
                area.spaces.active.region_3d.view_perspective = "CAMERA"
    bpy.ops.wm.save_as_mainfile(filepath=str(OUT / "spielbrett_geometry_nodes.blend"))
    if "--skip-render" not in sys.argv:
        bpy.ops.render.render(write_still=True)
        (OUT / "ansichten").mkdir(exist_ok=True)
        for label, angle in [("vorne_links", 35), ("hinten_links", 125),
                             ("hinten_rechts", 215), ("vorne_rechts", 305)]:
            if angle == 35:
                (OUT / "ansichten" / (label+".png")).write_bytes((OUT / "vorschau.png").read_bytes())
                continue
            for asset in assets:
                bpy.data.objects[asset["id"]].rotation_euler.z = math.radians(angle)
            scene.render.filepath = str(OUT / "ansichten" / (label+".png"))
            bpy.ops.render.render(write_still=True)
    print("FERTIG:", len(assets), "Modelle, maximal", max(a["triangles"] for a in assets), "Dreiecke.")


def aktualisiere_banken():
    manifest_path = OUT / "manifest.json"
    manifest = json.loads(manifest_path.read_text())
    bankmodelle = [("GESCHAEFTSBANK", "Geschäftsbank", bank), *BANK_VARIANTEN]
    alte_asset_daten = {asset["id"]: asset for asset in manifest["assets"]}
    presentation = bpy.data.collections["PRAESENTATION_nicht_exportieren"]
    for index, (identifier, label, build) in enumerate(bankmodelle):
        alt = bpy.data.objects.get(identifier)
        position = alt.location.copy() if alt else ((index - 2.5) * 2.5, -21.6, 0)
        if alt:
            collection = alt.users_collection[0]
            group = alt.modifiers[0].node_group
            mesh = alt.data
            bpy.data.objects.remove(alt, do_unlink=True)
            bpy.data.collections.remove(collection)
            bpy.data.node_groups.remove(group)
            bpy.data.meshes.remove(mesh)
        category = "BauteilTyp" if index == 0 else "BankDarstellung"
        asset = add(identifier, label, category, build, position=position)
        alte_asset_daten[identifier] = asset
        bpy.data.objects[identifier].rotation_euler.z = math.radians(35)
        for prefix, text, y, size in [
            ("Label_", label, -1.20, .145),
            ("Stats_", f"{asset['triangles']} Dreiecke", -1.43, .105),
        ]:
            name = prefix + identifier
            obj = bpy.data.objects.get(name)
            label_position = Vector((position[0], position[1] + y, .015))
            if obj is None and prefix == "Stats_":
                obj = next((o for o in presentation.objects if o.type == "FONT"
                            and (o.location - label_position).length < .001), None)
            if obj is None:
                obj = bpy.data.objects.new(name, bpy.data.curves.new(name, "FONT"))
                presentation.objects.link(obj)
                obj.data.materials.append(bpy.data.materials["Beschriftung"])
            obj.name = name
            obj.location = label_position
            obj.data.body, obj.data.align_x, obj.data.size = text, "CENTER", size
    manifest["assets"] = list(alte_asset_daten.values())
    manifest_path.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n")
    bpy.ops.wm.save_as_mainfile(filepath=str(OUT / "spielbrett_geometry_nodes.blend"))


if NUR_BANKEN:
    aktualisiere_banken()
elif not LIBRARY_ONLY:
    build_catalog()
