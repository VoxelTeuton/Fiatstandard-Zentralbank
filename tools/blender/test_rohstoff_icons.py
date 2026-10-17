"""Cache contract tests without Blender: python3 -m unittest discover -s tools/blender -p 'test_*.py'."""
import contextlib
import importlib.util
import io
import json
from pathlib import Path
import tempfile
from types import SimpleNamespace
import unittest
from unittest.mock import patch


class IconCacheTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        root = Path(self.directory.name)
        spec = importlib.util.spec_from_file_location('rohstoff_icons', Path(__file__).with_name('rohstoff_icons.py'))
        self.module = importlib.util.module_from_spec(spec)
        with patch.dict('sys.modules', bpy=SimpleNamespace(app=SimpleNamespace(version_string='test')),
                        mathutils=SimpleNamespace(Vector=None)):
            spec.loader.exec_module(self.module)
        self.module.ASSETS = root
        self.module.CACHE = root / 'cache'
        self.module.DRAWABLE = root / 'drawable'
        (root / 'manifest.json').write_text(json.dumps({'assets': [
            {'category': 'Rohstoff', 'file': name + '.glb'} for name in ('holz', 'ziegel')]}))
        for name in ('holz', 'ziegel'):
            (root / (name + '.glb')).write_bytes(name.encode())
        self.rendered = []

        def render(source, target):
            self.rendered.append(source.stem)
            target.write_bytes(source.read_bytes() + str(self.module.CONFIG).encode())

        def encode(args, **kwargs):
            Path(args[-1]).write_bytes(Path(args[-2]).read_bytes())

        self.module.render = render
        self.encoder = patch.object(self.module.subprocess, 'run', side_effect=encode)
        self.encoder.start()
        self.addCleanup(self.encoder.stop)

    def run_cache(self):
        with contextlib.redirect_stdout(io.StringIO()):
            self.module.main()

    def test_unchanged_inputs_skip_all_renders(self):
        self.run_cache()
        self.assertEqual(['holz', 'ziegel'], self.rendered)
        self.rendered.clear()
        self.run_cache()
        self.assertEqual([], self.rendered)

    def test_changed_model_renders_only_affected_icon(self):
        self.run_cache()
        self.rendered.clear()
        (self.module.ASSETS / 'holz.glb').write_bytes(b'changed geometry')
        self.run_cache()
        self.assertEqual(['holz'], self.rendered)

    def test_changed_configuration_invalidates_all_icons(self):
        self.run_cache()
        self.rendered.clear()
        self.module.CONFIG = dict(self.module.CONFIG, margin=1.3)
        self.run_cache()
        self.assertEqual(['holz', 'ziegel'], self.rendered)

    def test_corrupt_cache_is_rerendered_and_missing_drawable_is_restored(self):
        self.run_cache()
        self.rendered.clear()
        (self.module.CACHE / 'holz.png').write_bytes(b'corrupt')
        (self.module.DRAWABLE / 'ziegel.webp').unlink()
        self.run_cache()
        self.assertEqual(['holz'], self.rendered)
        self.assertTrue((self.module.DRAWABLE / 'ziegel.webp').is_file())


if __name__ == '__main__':
    unittest.main()
