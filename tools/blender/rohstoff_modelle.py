"""Ergänzt die bestehende Blender-Sammlung um die Rohstoff-Icon-Motive.

blender --factory-startup --background --python tools/blender/rohstoff_modelle.py
Vorhandene Spielbrett-Objekte und ihre Node-Bäume werden aus der Datei übernommen.
"""

import json
import math
import runpy
import sys
from pathlib import Path

import bpy
from mathutils import Vector

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "assets/3d/spielbrett"
BLEND = OUT / "spielbrett_geometry_nodes.blend"
bpy.ops.wm.open_mainfile(filepath=str(BLEND))
main_scene = bpy.context.scene
manifest = json.loads((OUT / "manifest.json").read_text())
api = runpy.run_path(str(Path(__file__).with_name("spielbrett_modelle.py")),
                     init_globals={"LIBRARY_ONLY": True})
box, cone, cyl, beam = [api[name] for name in ["box", "cone", "cyl", "beam"]]
M = api["M"]
for name, color in {
    "Korb": (.48, .30, .13), "Holzschnitt": (.73, .53, .29),
    "Fleisch": (.58, .12, .085), "Fett": (.88, .73, .52),
    "Lachs": (.83, .30, .12), "Brot": (.67, .35, .10),
    "Rohstoff_Lehm": (.60, .29, .14), "Rohstoff_Stahl": (.47, .53, .57),
    "Schweroel": (.115, .078, .052), "Diesel": (.84, .52, .08),
    "Wollweiss": (.94, .85, .67), "Wollfaden": (.59, .46, .33),
    "Silber": (.55, .75, .79), "Fischblau": (.04, .29, .45),
    "Warnrot": (.72, .09, .055),
}.items():
    M[name] = bpy.data.materials.get(name) or api["material"](name, color)


def sphere(pos, scale, material):
    part = api["primitive"]("ICOSPHERE", pos, {"Radius": 1}, material)
    part.scale = scale
    return part


def ring(pos, radius, thickness, material):
    return api["primitive"]("TORUS", pos, {"Radius": radius, "Thickness": thickness}, material)


def food():
    cone((0, 0, .10), .36, .49, .20, "Korb", 8)
    ring((0, 0, .22), .47, .035, "Holz")
    # Vier einfache Lebensmittel wie im Icon: Steak, Schinken, Brot und Lachs.
    sphere((-.20, -.16, .285), (.23, .19, .095), "Fett")
    sphere((-.20, -.16, .335), (.19, .15, .065), "Fleisch")
    sphere((.16, .15, .32), (.23, .21, .18), "Brot")
    cut = cyl((.16, -.005, .34), .14, .025, "Fett", 8)
    cut.rotation_euler.x = math.pi/2
    meat = cyl((.16, -.025, .34), .115, .02, "Fleisch", 8)
    meat.rotation_euler.x = math.pi/2
    sphere((-.23, .16, .285), (.19, .15, .105), "Brot")
    sphere((.19, -.21, .285), (.23, .14, .08), "Lachs")
    for x in [.08, .18, .28]:
        beam((x-.035, -.27, .33), (x+.035, -.16, .33), .012, "Fett")


def meat():
    # Zwei übereinanderliegende Koteletts mit Fettrand und Knochen.
    for sign, z in [(-1, .075), (1, .24)]:
        x, y = -.035*sign, .05*sign
        for radius, level, color in [(.37, z, "Fett"), (.325, z+.032, "Fleisch")]:
            steak = cyl((x, y, level), radius, .15, color, 10)
            steak.scale = (1.22, .90, 1)
            steak.rotation_euler.z = sign*.42
        cyl((x-.19, y-.07*sign, z+.11), .084, .02, "Papier", 8)
        cyl((x-.19, y-.07*sign, z+.122), .045, .01, "Holzschnitt", 8)
        beam((x+.05, y-.17, z+.107), (x+.18, y+.14, z+.107), .022, "Fett")


def wool():
    # Wollknäuel mit zwei sich kreuzenden Fadenlagen und losem Ende.
    cyl((0, 0, .055), .23, .11, "Wollweiss")
    sphere((0, 0, .42), (.47, .47, .47), "Wollweiss")
    for i in range(-2, 3):
        hoop = ring((.073*i, .056*i, .43), .434-.011*i*i, .032, "Wollfaden" if i == 0 else "Wollweiss")
        hoop.rotation_euler.x = math.pi/2
        hoop.rotation_euler.z = -1.02
    for i in [-1, 0, 1]:
        hoop = ring((0, -.052*i, .43+.067*i), .44-.009*i*i, .037, "Papier")
        hoop.rotation_euler.x = .64
    beam((.16, -.25, .14), (.38, -.36, .035), .055, "Wollweiss")
    beam((.36, -.36, .035), (.57, -.31, .035), .055, "Wollweiss")


def fish():
    # Silbriger Bauch, blauer Rücken und gegabelte Schwanzflosse.
    cyl((-.08, 0, .045), .13, .09, "Silber")
    sphere((-.09, 0, .275), (.58, .19, .27), "Silber")
    sphere((-.06, 0, .37), (.55, .18, .21), "Fischblau")
    for sign in (-1, 1):
        tail = sphere((.47, 0, .31+sign*.085), (.21, .075, .10), "Fischblau")
        tail.rotation_euler.y = -sign*.54
        sphere((-.405, sign*.128, .36), (.065, .04, .065), "Papier")
        sphere((-.42, sign*.158, .36), (.036, .02, .036), "Dunkel")
        sphere((-.08, sign*.145, .25), (.14, .035, .069), "Wasser").rotation_euler.y = .37
    sphere((.015, 0, .55), (.14, .054, .095), "Fischblau").rotation_euler.y = .37


def wheat():
    # Drei gebundene Ähren mit paarweise nach außen geneigten Körnern.
    for i in (-1, 0, 1):
        x = i * .285
        z = .54 - abs(i) * .115
        beam((-i * .12, 0, .02), (x, 0, z + .37), .042, "Signal")
        for row in range(3):
            for side in (-1, 1):
                grain = sphere((x * (.8 + .1 * row) + side * .06, 0, z + row * .112),
                               (.064, .084, .116), "Signal" if row != 1 else "Sand")
                grain.rotation_euler.y = .55 * side
        sphere((x, 0, z + .345), (.063, .075, .12), "Signal")
    for z in [.26, .32]:
        cyl((0, 0, z), .12, .055, "Holz")


def flour():
    # Offener Mehlsack mit heller Füllung und einer Ähre auf dem Stoff.
    cone((0, 0, .13), .32, .405, .26, "Sand", 10)
    cone((0, 0, .46), .405, .325, .40, "Sand", 10)
    ring((0, 0, .67), .33, .042, "Holz")
    cone((0, 0, .725), .32, .07, .16, "Papier", 10)
    beam((0, -.39, .16), (0, -.34, .57), .024, "Holz")
    for row in range(3):
        for side in (-1, 1):
            grain = sphere((side * .055, -.395 + .02 * row, .315 + row * .09),
                           (.032, .027, .075), "Holz")
            grain.rotation_euler.y = side * .68
    sphere((.305, -.26, .06), (.23, .16, .076), "Papier")


def clay():
    # Bauchige Sackform mit schmaler Öffnung, statt eines geraden Eimers.
    cone((0, 0, .08), .34, .40, .16, "Korb", 8)
    cone((0, 0, .30), .40, .39, .28, "Korb", 8)
    cone((0, 0, .52), .39, .30, .16, "Korb", 8)
    ring((0, 0, .61), .30, .035, "Holzschnitt")
    for x, y, z, size in [(-.19, -.12, .62, .10), (0, -.17, .64, .11),
                           (.19, -.10, .62, .10), (-.16, .09, .64, .11),
                           (.02, .04, .69, .12), (.18, .12, .63, .10),
                           (0, .21, .62, .085)]:
        sphere((x, y, z), (size, size*.85, size*.70), "Rohstoff_Lehm")
    for sign in [-1, 1]:
        beam((.24, sign*.24, .18), (.31, sign*.25, .51), .025, "Holzschnitt")
    box((.30, -.16, .55), (.08, .065, .06), "Holzschnitt")
    beam((.30, -.16, .55), (.36, -.20, .37), .018, "Holzschnitt")
    beam((.32, -.18, .53), (.37, -.23, .43), .018, "Holzschnitt")


def pallet():
    for y in [-.27, 0, .27]:
        box((0, y, .035), (.92, .13, .07), "Holz")
    for x in [-.33, 0, .33]:
        box((x, 0, .095), (.28, .78, .05), "Holzschnitt")


def straps(length, depth, bottom, top):
    # Vollständige Bänder mit Vorder-/Rückseite und Ober-/Unterseite.
    for x in [-length*.27, length*.27]:
        for y in [-depth/2, depth/2]:
            box((x, y, (bottom+top)/2), (.035, .025, top-bottom), "Dunkel")
        for z in [bottom, top]:
            box((x, 0, z), (.035, depth+.025, .018), "Dunkel")


def bricks(steel=False):
    pallet()
    columns, layers = (2, 4) if steel else (3, 3)
    width = .82/columns
    step = .12 if steel else .16
    for layer in range(layers):
        for column in range(columns):
            for row in range(2):
                x = (column-(columns-1)/2)*width
                y = (row-.5)*.35
                box((x, y, .12+(layer+.5)*step),
                    (width-.018, .33, step-.014), "Rohstoff_Stahl" if steel else "Dach")
    straps(.82, .72, .125, .12+layers*step)


def planks():
    # Lange, flache Bretter mit versetzten Stirnseiten und zwei Stapelleisten.
    for x in [-.34, .34]:
        box((x, 0, .04), (.095, .65, .08), "Holz")
    for layer in range(5):
        for row in [-1, 0, 1]:
            offset = ((layer + row) % 3 - 1) * .036
            box((offset, row * .215, .12 + layer * .094), (1.13, .20, .077),
                "Holzschnitt" if (layer + row) % 2 else "Sand")


def logs():
    for y in [-.19, 0, .19]:
        for z in [.095, .285, .475]:
            log = cyl((0, y, z), .092, .90, "Holz", 6)
            log.rotation_euler.y = math.pi/2
            log.parameters["Cap Material"] = "Holzschnitt"
    # Die Bänder laufen quer um den vollständigen Stapel.
    for x in [-.29, .29]:
        for y in [-.29, .29]:
            box((x, y, .285), (.04, .024, .57), "Dunkel")
        for z in [.008, .567]:
            box((x, 0, z), (.04, .60, .016), "Dunkel")


def barrels(kind):
    color = {"ROHOEL": "Dunkel", "SCHWEROEL": "Schweroel", "DIESEL": "Diesel"}[kind]
    band = "Signal" if kind == "DIESEL" else "Metall"
    for x, y, base in [(-.23, .13, 0), (.23, .13, 0), (0, -.26, 0), (0, 0, .42)]:
        cyl((x, y, base+.21), .21, .42, color, 6)
        for z in [.025, .205, .395]:
            cyl((x, y, base+z), .222, .025, band, 6)
        cyl((x+.07, y+.035, base+.427), .035, .024, "Metall", 4)
    # Das Warnschild ist echte Geometrie und von beiden Seiten sichtbar.
    for sign in [-1, 1]:
        for y, size, depth, mat in [(sign*.184, .22, .02, "Warnrot"),
                                     (sign*.202, .17, .022, "Papier")]:
            plaque = box((0, y, .63), (size, depth, size), mat)
            plaque.rotation_euler.y = math.pi/4
        sphere((0, sign*.222, .60), (.057, .022, .06), color)
        drop = cone((0, sign*.222, .675), .057, 0, .11, color, 5)
        drop.scale = (1, .38, 1)
        if kind == "SCHWEROEL":
            for x in [-.028, .028]:
                box((x, sign*.223, .54), (.018, .018, .065), color)


def ore_crate(iron=False):
    box((0, 0, .07), (.86, .76, .14), "Holz")
    for y in [-.34, .34]:
        box((0, y, .34), (.86, .07, .40), "Holz")
    for x in [-.395, .395]:
        box((x, 0, .34), (.07, .64, .40), "Holz")
    for x in [-.395, .395]:
        for y in [-.34, .34]:
            box((x, y, .34), (.085, .085, .43), "Metall")
    for y in [-.38, .38]:
        box((0, y, .34), (.84, .025, .045), "Metall")
    for x in [-.435, .435]:
        box((x, 0, .34), (.025, .72, .045), "Metall")
    box((0, 0, .30), (.70, .58, .32), "Erz" if iron else "Dunkel")
    for i, (x, y) in enumerate([(x, y) for x in [-.22, 0, .22] for y in [-.18, 0, .18]]):
        z = .52 if i != 4 else .57
        color = ("Erz" if i % 2 else "Metall") if iron else "Dunkel"
        sphere((x, y, z), (.145, .13, .11 if i != 4 else .13), color)


MODELS = [
    ("FLEISCH", "Fleisch", meat), ("WOLLE", "Wolle", wool), ("FISCH", "Fisch", fish),
    ("WEIZEN", "Getreide", wheat), ("MEHL", "Mehl", flour),
    ("NAHRUNG", "Nahrung", food), ("LEHM", "Lehm", clay),
    ("ZIEGEL", "Ziegel", bricks), ("STAMM", "Stamm", logs), ("BRETTER", "Bretter", planks),
    ("ROHOEL", "Rohöl", lambda: barrels("ROHOEL")),
    ("SCHWEROEL", "Schweröl", lambda: barrels("SCHWEROEL")),
    ("DIESEL", "Diesel", lambda: barrels("DIESEL")),
    ("KOHLE", "Kohle", ore_crate),
    ("STAHL", "Stahl", lambda: bricks(True)),
    ("EISEN", "Eisen", lambda: ore_crate(True)),
]

# Wiederholtes Ausführen ersetzt ausschließlich die von diesem Skript erzeugten Rohstoffe.
old_preview = bpy.data.scenes.get("ROHSTOFF_VORSCHAU")
if old_preview:
    for obj in list(old_preview.objects):
        bpy.data.objects.remove(obj, do_unlink=True)
    bpy.data.scenes.remove(old_preview)
old = bpy.data.collections.get("ROHSTOFF_MODELLE")
if old:
    for obj in list(old.all_objects):
        bpy.data.objects.remove(obj, do_unlink=True)
    for child in list(old.children):
        bpy.data.collections.remove(child)
    bpy.data.collections.remove(old)
for kind, _, _ in MODELS:
    group = bpy.data.node_groups.get("GN_ROHSTOFF_"+kind)
    if group and group.users == 0:
        bpy.data.node_groups.remove(group)
for obj in list(bpy.data.objects):
    if obj.name.startswith(("Label_ROHSTOFF_", "Stat_ROHSTOFF_")):
        bpy.data.objects.remove(obj, do_unlink=True)

resource_collection = bpy.data.collections.new("ROHSTOFF_MODELLE")
main_scene.collection.children.link(resource_collection)
existing = [a for a in manifest["assets"] if a["category"] != "Rohstoff"]
# Bestehende Katalogdateien enthalten nachträglich platzierte Bankvarianten.
occupied = {tuple(round(v, 2) for v in bpy.data.objects[a["id"]].location) for a in existing}


def free_positions():
    index = 0
    while True:
        pos = ((index % 6 - 2.5) * 2.5, round(-(index // 6) * 3.6, 2), 0)
        index += 1
        if pos not in occupied:
            yield pos


positions = free_positions()
new_buildings = []
for kind, label, build in [("METZGER", "Metzger", api["butcher"]), *api["BROT_KETTE"],
                           ("SCHREINER", "Schreiner", api["carpenter"])]:
    if not any(asset["id"] == kind for asset in existing):
        new_buildings.append(api["add"](kind, label, "BauteilTyp", build, position=next(positions)))
        bpy.data.objects[kind].rotation_euler.z = math.radians(35)
existing.extend(new_buildings)
resources = []
for kind, label, build in MODELS:
    position = next(positions)
    record = api["add"]("ROHSTOFF_"+kind, label+" · Rohstoff", "Rohstoff", build,
                        parent=resource_collection, position=position)
    source_icon = "apps/android/src/main/res/drawable/rohstoff_"+kind.lower()+".webp"
    record["source_icon"] = source_icon
    obj = bpy.data.objects[record["id"]]
    obj["rohstoff"] = kind
    obj["icon_vorlage"] = source_icon
    obj.rotation_euler.z = math.radians(35)
    resources.append(record)

manifest.update(format=4, revision="Rohstoff-Icon-Motive als prozedurale Modelle", assets=existing+resources)
(OUT/"manifest.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2)+"\n")


def text_object(scene, name, body, position, size, material):
    curve = bpy.data.curves.new(name, "FONT")
    curve.body, curve.align_x, curve.size = body, "CENTER", size
    curve.materials.append(material)
    obj = bpy.data.objects.new(name, curve)
    scene.collection.objects.link(obj)
    obj.location = position
    return obj


presentation = bpy.data.collections["PRAESENTATION_nicht_exportieren"]
for asset in new_buildings + resources:
    obj = bpy.data.objects[asset["id"]]
    x, y, _ = obj.location
    for prefix, body, offset, size in [("Label_", asset["name"], 1.20, .15),
                                        ("Stat_", str(asset["triangles"])+" Dreiecke", 1.43, .105)]:
        label = text_object(main_scene, prefix+asset["id"], body, (x, y-offset, .015), size, bpy.data.materials["Beschriftung"])
        main_scene.collection.objects.unlink(label)
        presentation.objects.link(label)
for obj in presentation.objects:
    if obj.type == "FONT" and "Geometry-Nodes-Modelle" in obj.data.body:
        obj.data.body = f"{len(manifest['assets'])} Geometry-Nodes-Modelle  /  prozedural  /  keine Texturen"
        obj.location.y = 2.25
    if obj.type == "FONT" and obj.data.body == "FIATSTANDARD / SPIELBRETT":
        obj.location.y = 2.75
main_scene.camera.location = (0, -43.6, 28)
main_scene.camera.rotation_euler = (Vector((0, -14, 0))-main_scene.camera.location).to_track_quat("-Z", "Y").to_euler()
main_scene.camera.data.ortho_scale = 32
main_scene.render.resolution_x, main_scene.render.resolution_y = 2400, 2700
main_scene.render.filepath = str(OUT/"vorschau.png")

# Eigene Szene für eine gut lesbare Detailübersicht nur der neuen Rohstoffe.
old_preview = bpy.data.scenes.get("ROHSTOFF_VORSCHAU")
if old_preview:
    for obj in list(old_preview.objects):
        bpy.data.objects.remove(obj, do_unlink=True)
    bpy.data.scenes.remove(old_preview)
preview = bpy.data.scenes.new("ROHSTOFF_VORSCHAU")
preview.world = main_scene.world
preview.render.engine = "CYCLES"
preview.cycles.samples = 20
preview.cycles.use_denoising = True
preview.render.resolution_x, preview.render.resolution_y = 2000, 2000
preview.render.resolution_percentage = 100
preview.render.image_settings.file_format = "PNG"
preview.view_settings.view_transform = "Standard"
preview_objects = []
for index, asset in enumerate(resources):
    obj = bpy.data.objects[asset["id"]].copy()
    obj.name = "VORSCHAU_"+asset["id"]
    preview.collection.objects.link(obj)
    obj.location = ((index % 4-1.5)*2.6, -(index//4)*3.4, 0)
    preview_objects.append(obj)
    x, y, _ = obj.location
    text_object(preview, "Rohstoff_Label_"+asset["id"], asset["name"].split(" ·")[0],
                (x, y-1.10, .015), .22, bpy.data.materials["Beschriftung"])
text_object(preview, "Rohstoff_Titel", "ROHSTOFFE / GEOMETRY NODES", (0, 2.7, .015), .42, bpy.data.materials["Beschriftung"])
text_object(preview, "Rohstoff_Untertitel", f"{len(resources)} Icon-Motive als primitive 3D-Modelle", (0, 2.15, .015), .20, bpy.data.materials["Beschriftung"])
floor_mesh = bpy.data.meshes.new("Rohstoff_Studio_Boden")
floor_mesh.from_pydata([(-100, -100, -.025), (100, -100, -.025), (100, 100, -.025), (-100, 100, -.025)], [], [(0, 1, 2, 3)])
floor_mesh.materials.append(bpy.data.materials["Hintergrund"])
floor = bpy.data.objects.new("Rohstoff_Studio_Boden", floor_mesh)
preview.collection.objects.link(floor)
camera = bpy.data.objects.new("Rohstoff_Kamera", bpy.data.cameras.new("Rohstoff_Kamera"))
preview.collection.objects.link(camera)
camera.location = (0, -16, 14)
camera.rotation_euler = (Vector((0, -4.4, 0))-camera.location).to_track_quat("-Z", "Y").to_euler()
camera.data.type, camera.data.ortho_scale = "ORTHO", 13.5
preview.camera = camera
for source in [o for o in presentation.objects if o.type == "LIGHT"]:
    light = source.copy()
    preview.collection.objects.link(light)
    light.location.y = -1
bpy.context.window.scene = main_scene
bpy.ops.object.select_all(action="DESELECT")
selected = bpy.data.objects["ROHSTOFF_NAHRUNG"]
selected.select_set(True)
bpy.context.view_layer.objects.active = selected
bpy.ops.wm.save_as_mainfile(filepath=str(BLEND))

if "--skip-render" not in sys.argv:
    directory = OUT/"rohstoffe_ansichten"
    directory.mkdir(exist_ok=True)
    for name, angle in [("vorne_links", 35), ("hinten_links", 125),
                         ("hinten_rechts", 215), ("vorne_rechts", 305)]:
        for obj in preview_objects:
            obj.rotation_euler.z = math.radians(angle)
        preview.render.filepath = str(directory/(name+".png"))
        bpy.ops.render.render(write_still=True, scene=preview.name)
        if angle == 35:
            (OUT/"rohstoffe_vorschau.png").write_bytes((directory/(name+".png")).read_bytes())
    bpy.ops.render.render(write_still=True, scene=main_scene.name)
print("ERGÄNZT:", len(resources), "Rohstoffe /", len(manifest["assets"]), "Modelle insgesamt.")
