"""Rendert den Spielbrett-Ausschnitt aus :apps:android:kuestenlandSzene fürs Hauptmenü."""

import json
import math
import random
import sys
from pathlib import Path

import bpy
from mathutils import Matrix, Vector

ROOT = Path(__file__).resolve().parents[2]
ANDROID = ROOT / "apps/android"
GLB = ROOT / "assets/3d/spielbrett/glb"


def material(name, farbe, metallisch=0, rauheit=.7):
    def linear(c):
        return c / 12.92 if c <= .04045 else ((c + .055) / 1.055) ** 2.4
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    shader = mat.node_tree.nodes["Principled BSDF"]
    shader.inputs["Base Color"].default_value = (*map(linear, farbe), 1)
    shader.inputs["Metallic"].default_value = metallisch
    shader.inputs["Roughness"].default_value = rauheit
    return mat


def mesh(name, punkte, flaechen, mat):
    daten = bpy.data.meshes.new(name)
    daten.from_pydata(punkte, [], flaechen)
    daten.materials.append(mat)
    bpy.context.scene.collection.objects.link(bpy.data.objects.new(name, daten))


def modelle(instanzen):
    # Jede GLB einmal laden und die lokalen Transformationen aller Teilmeshes behalten.
    vorlagen = {}
    szene = bpy.context.scene
    for instanz in instanzen:
        datei = instanz["datei"]
        if datei not in vorlagen:
            vorher = set(szene.objects)
            bpy.ops.import_scene.gltf(filepath=str(GLB / datei))
            neu = set(szene.objects) - vorher
            vorlagen[datei] = [(obj.data, obj.matrix_world.copy()) for obj in neu if obj.type == "MESH"]
            if not vorlagen[datei]:
                raise ValueError(f"{datei} enthält kein Mesh")
            for obj in neu:
                bpy.data.objects.remove(obj, do_unlink=True)
        matrix = (Matrix.Translation(instanz["ort"]) @
                  Matrix.Rotation(math.radians(instanz["winkel"]), 4, 'Z') @
                  Matrix.Scale(instanz["faktor"], 4))
        for daten, lokal in vorlagen[datei]:
            obj = bpy.data.objects.new(datei, daten)
            szene.collection.objects.link(obj)
            obj.matrix_world = matrix @ lokal


def landschaft(plan):
    modelle(plan["modelle"])
    for teil in plan["meshes"]:
        indizes = teil["indizes"]
        mesh("Brett", teil["punkte"], [indizes[i:i+3] for i in range(0, len(indizes), 3)],
             material("Brett", teil["farbe"], teil["metallisch"], teil["rauheit"]))
    wasser = plan["wasserhoehe"]
    beton = material("Sockel", (.82, .79, .70))
    for x, y, z, radius in plan["sockel"]:
        bpy.ops.mesh.primitive_cylinder_add(vertices=24, radius=radius, depth=z-wasser,
                                           location=(x, y, (z+wasser)/2))
        bpy.context.object.data.materials.append(beton)

    # Kurze Lichtreflexe auf der Wasseroberfläche.
    zufall = random.Random(74)
    punkte = []
    for _ in range(150):
        x, y = zufall.uniform(-7, 7), zufall.uniform(-6, -2.05)
        l = zufall.uniform(.06, .34)
        punkte.extend([(x, y, wasser+.002), (x+l, y, wasser+.002), (x+.4*l, y+.014, wasser+.002)])
    mesh("Wellen", punkte, [(i, i+1, i+2) for i in range(0, len(punkte), 3)],
         material("Schaum", (.62, .91, .94)))


def render():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    szene = bpy.context.scene
    landschaft(json.loads((ANDROID / "build/kuestenland.json").read_text()))
    # Den Hafen und die Kurve rechts der Menüspalte scharf abbilden.
    ziel = Vector((-2.79, -.81, .45))
    blick = Vector((-4.1, -13, 9.3)).normalized() * 14
    bpy.ops.object.camera_add(location=ziel + blick)
    szene.camera = bpy.context.object
    szene.camera.rotation_euler = (-blick).to_track_quat('-Z', 'Y').to_euler()
    kamera = szene.camera.data
    kamera.lens = 50
    kamera.dof.use_dof = True
    kamera.dof.focus_distance = blick.length
    kamera.dof.aperture_fstop = .61

    bpy.ops.object.light_add(type='SUN')
    sonne = bpy.context.object
    sonne.rotation_euler = Vector((.78, -.18, -1)).to_track_quat('-Z', 'Y').to_euler()
    sonne.data.energy = 4.1
    sonne.data.angle = .16
    sonne.data.color = (1, .84, .64)
    szene.world = bpy.data.worlds.new("Himmel")
    szene.world.color = (.81, 1.05, 1.35)
    szene.view_settings.look = 'AgX - Medium High Contrast'
    szene.view_settings.exposure = .5

    vorschau = "--vorschau" in sys.argv
    szene.render.engine = 'CYCLES'
    szene.cycles.samples = 4 if vorschau else 32
    szene.cycles.use_denoising = True
    szene.render.resolution_x = 1920
    szene.render.resolution_y = 1000
    szene.render.resolution_percentage = 60 if vorschau else 100
    szene.render.image_settings.file_format = 'PNG' if vorschau else 'WEBP'
    szene.render.image_settings.quality = 94
    szene.render.filepath = str(ANDROID / ("build/kuestenland.png" if vorschau else
                                         "src/main/res/drawable-nodpi/kuestenland.webp"))
    bpy.ops.render.render(write_still=True)


if __name__ == "__main__":
    render()
