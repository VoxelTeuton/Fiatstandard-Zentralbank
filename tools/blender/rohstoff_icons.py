"""Render cached Android icons from the exported resource GLBs.

blender --factory-startup --background --threads 6 --python tools/blender/rohstoff_icons.py
Only changed models/configuration or missing/corrupted outputs are rendered.
"""
import hashlib
import json
import subprocess
from pathlib import Path

import bpy
from mathutils import Vector

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / 'assets/3d/spielbrett'
CACHE = ASSETS / 'rohstoff_icons'
DRAWABLE = ROOT / 'apps/android/src/main/res/drawable'
CONFIG = dict(size=512, samples=32, camera=(3, -5, 4), margin=1.18,
              engine='CYCLES', transparent=True, view_transform='Standard')


def digest(data):
    return hashlib.sha256(data).hexdigest()


def main():
    CACHE.mkdir(exist_ok=True)
    DRAWABLE.mkdir(exist_ok=True)
    manifest_path = CACHE / 'manifest.json'
    old = json.loads(manifest_path.read_text()) if manifest_path.exists() else {}
    config_hash = digest(json.dumps(CONFIG, sort_keys=True).encode() + Path(__file__).read_bytes()
                         + bpy.app.version_string.encode())
    records = {}
    assets = json.loads((ASSETS / 'manifest.json').read_text())['assets']
    for asset in (a for a in assets if a['category'] == 'Rohstoff'):
        source = ASSETS / asset['file']
        name = source.stem
        target = CACHE / (name + '.png')
        key = digest(source.read_bytes() + config_hash.encode())
        previous = old.get('icons', {}).get(name, {})
        if (previous.get('key') == key and target.exists()
                and previous.get('image_sha256') == digest(target.read_bytes())):
            print('CACHE HIT:', name, flush=True)
        else:
            render(source, target)
            print('RENDERED:', name, flush=True)
        destination = DRAWABLE / (name + '.webp')
        # Encode losslessly with system Python/Pillow, keeping existing resource IDs.
        if (previous.get('image_sha256') != digest(target.read_bytes())
                or not destination.exists()
                or previous.get('drawable_sha256') != digest(destination.read_bytes())):
            subprocess.run(['python3', '-c',
                            'from PIL import Image; import sys; '
                            'Image.open(sys.argv[1]).save(sys.argv[2], lossless=True)',
                            str(target), str(destination)], check=True)
        records[name] = dict(key=key, model_sha256=digest(source.read_bytes()),
                             image_sha256=digest(target.read_bytes()),
                             drawable_sha256=digest(destination.read_bytes()), file=target.name)
    manifest_path.write_text(json.dumps(dict(config=CONFIG, config_sha256=config_hash,
                                            icons=records), indent=2) + '\n')


def render(source, target):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    bpy.ops.import_scene.gltf(filepath=str(source))
    objects = [o for o in scene.objects if o.type == 'MESH']
    points = [o.matrix_world @ Vector(c) for o in objects for c in o.bound_box]
    center = (Vector(tuple(min(p[i] for p in points) for i in range(3)))
              + Vector(tuple(max(p[i] for p in points) for i in range(3)))) / 2
    bpy.ops.object.camera_add(location=center + Vector(CONFIG['camera']))
    camera = bpy.context.object
    camera.rotation_euler = (center - camera.location).to_track_quat('-Z', 'Y').to_euler()
    camera.data.type = 'ORTHO'
    rotation = camera.rotation_euler.to_matrix().transposed()
    projected = [rotation @ (p - center) for p in points]
    camera.data.ortho_scale = max(max(p[i] for p in projected) - min(p[i] for p in projected)
                                  for i in (0, 1)) * CONFIG['margin']
    scene.camera = camera
    for offset, power, size in [((3, -4, 6), 650, 4), ((-4, -2, 3), 400, 5), ((1, 4, 5), 550, 3)]:
        bpy.ops.object.light_add(type='AREA', location=center + Vector(offset))
        light = bpy.context.object
        light.data.energy, light.data.shape, light.data.size = power, 'DISK', size
        light.rotation_euler = (center - light.location).to_track_quat('-Z', 'Y').to_euler()
    scene.world = bpy.data.worlds.new('Icon World')
    scene.world.use_nodes = True
    scene.world.node_tree.nodes['Background'].inputs[0].default_value = (.35, .35, .35, 1)
    scene.world.node_tree.nodes['Background'].inputs[1].default_value = .5
    scene.render.engine = CONFIG['engine']
    scene.cycles.samples = CONFIG['samples']
    scene.cycles.use_denoising = True
    scene.render.resolution_x = scene.render.resolution_y = CONFIG['size']
    scene.render.resolution_percentage = 100
    scene.render.film_transparent = True
    scene.render.image_settings.file_format = 'PNG'
    scene.render.image_settings.color_mode = 'RGBA'
    scene.view_settings.view_transform = CONFIG['view_transform']
    scene.render.filepath = str(target)
    bpy.ops.render.render(write_still=True)


if __name__ == '__main__':
    main()
