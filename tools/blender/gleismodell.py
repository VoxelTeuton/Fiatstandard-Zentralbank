"""Gemeinsame Körper, Materialien und GLB-Ausgabe der beiden Hallengeneratoren."""
import math
from pathlib import Path

import bmesh
import bpy

OUT = Path(__file__).resolve().parents[2] / "assets/3d/spielbrett"
MATERIALS = {}
STEP = math.tau / 6


def vorbereiten(**zusatzfarben):
    (OUT / "glb").mkdir(parents=True, exist_ok=True)
    bpy.ops.wm.read_factory_settings(use_empty=True)
    MATERIALS.clear()
    farben = {
        "Sandstein": (.86, .73, .51), "Gesims": (.98, .93, .77),
        "Dach": (.56, .125, .055), "Stahl": (.055, .105, .135),
        "Glas": (.085, .27, .33), "Gold": (.99, .56, .08), "Spielerfarbe": (.03, .37, .40),
    }
    farben.update(zusatzfarben)
    for name, rgb in farben.items():
        mat = bpy.data.materials.new(name)
        mat.diffuse_color = (*rgb, 1)
        mat.use_nodes = True
        shader = mat.node_tree.nodes["Principled BSDF"]
        shader.inputs["Base Color"].default_value = (*rgb, 1)
        shader.inputs["Roughness"].default_value = .73
        MATERIALS[name] = mat


class Modell:
    def __init__(self):
        self.vertices, self.faces, self.colors = [], [], []
        self.angle = 0

    def ringe(self, a, b, farbe):
        """Zwei gleich aufgebaute Polygone zu einem geschlossenen Körper verbinden."""
        i = len(self.vertices)
        n = len(a)
        c, s = math.cos(self.angle), math.sin(self.angle)
        self.vertices.extend((c*x - s*y, s*x + c*y, z) for x, y, z in a + b)
        self.faces += [list(range(i, i+n)), list(range(i+n, i+2*n))]
        for j in range(n):
            k = (j+1) % n
            self.faces.append((i+j, i+k, i+k+n, i+j+n))
        self.colors.extend([farbe] * (n+2))

    def profil(self, start, ende, yz, farbe):
        self.ringe([(start, y, z) for y, z in yz], [(ende, y, z) for y, z in yz], farbe)

    def quader(self, x, y, z, lang, breit, hoch, farbe):
        a, b = y-breit/2, y+breit/2
        u, v = z-hoch/2, z+hoch/2
        self.profil(x-lang/2, x+lang/2, [(a, u), (b, u), (b, v), (a, v)], farbe)

    def dach(self, unten, oben, r1, r2, farbe, seiten=6):
        def ring(r, z):
            return [(r*math.cos(t), r*math.sin(t), z)
                    for t in ((j+.5)*math.tau/seiten for j in range(seiten))]
        self.ringe(ring(r1, unten), ring(r2, oben), farbe)

    def export(self, kennung):
        mesh = bpy.data.meshes.new(kennung)
        mesh.from_pydata(self.vertices, [], self.faces)
        for name in dict.fromkeys(self.colors):
            mesh.materials.append(MATERIALS[name])
        for face, color in zip(mesh.polygons, self.colors):
            face.material_index = mesh.materials.find(color)
        bm = bmesh.new()
        bm.from_mesh(mesh)
        assert all(e.is_manifold for e in bm.edges)
        bmesh.ops.recalc_face_normals(bm, faces=list(bm.faces))
        bm.to_mesh(mesh)
        bm.free()
        mesh.calc_loop_triangles()
        assert all(t.area > 1e-8 for t in mesh.loop_triangles)
        obj = bpy.data.objects.new(kennung, mesh)
        bpy.context.scene.collection.objects.link(obj)
        obj.select_set(True)
        bpy.context.view_layer.objects.active = obj
        bpy.context.view_layer.update()
        datei = "glb/" + kennung.lower() + ".glb"
        bpy.ops.export_scene.gltf(filepath=str(OUT / datei), use_selection=True,
                                  export_format="GLB", export_yup=True, export_cameras=False)
        obj.select_set(False)
        return dict(id=kennung, file=datei, dimensions_blender=list(obj.dimensions),
                    triangles=len(mesh.loop_triangles))
