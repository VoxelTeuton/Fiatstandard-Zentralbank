"""Geometrische Prüfungen vor der Glättung auf dem Dreiecksraster."""

import json
import math
import unittest

from generiere_erdkarten import COAST_FILE, POLAR_RADIUS, haversine
from globusprojektion import BOARD_FACTOR, SOUTH, polar_projection


class GlobusprojektionTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        coast = json.loads(COAST_FILE.read_text(encoding='utf-8'))
        cls.projection = polar_projection(coast, POLAR_RADIUS)

    def test_massstab_laengs_und_quer_zum_kontinent(self):
        forward, _ = self.projection

        def scale(a, b):
            return math.dist(forward(*a), forward(*b)) / haversine(a, b)

        # Je eine Ost-West- und Nord-Süd-Strecke zwischen den Küsten vergleichen.
        for continent, west, east, north, south in [
            ('Südamerika', (-81, -5), (-35, -5), (-70, 11), (-70, -54)),
            ('Afrika', (-17, 14), (51, 11), (18, 37), (20, -34)),
            ('Australien', (114, -26), (153, -26), (142, -11), (146, -39)),
        ]:
            with self.subTest(continent=continent):
                self.assertAlmostEqual(scale(north, south) / scale(west, east), 1, delta=.07)

        # Auf derselben Breite bekommt der Südpazifik die zusätzliche Breite.
        self.assertGreater(scale((-150, -26), (-111, -26)), 1.5 * scale((114, -26), (153, -26)))

    def test_rueckprojektion_fuer_gelaende_und_vorkommen(self):
        forward, inverse = self.projection
        for lon in range(-180, 181, 7):
            for lat in range(SOUTH, 90, 3):
                xy = forward(lon, lat)
                self.assertLess(haversine((lon, lat), inverse(*xy)), 1e-6, (lon, lat))
                self.assertLessEqual(math.hypot(*xy), BOARD_FACTOR * POLAR_RADIUS + 1e-12)

        for lat in range(SOUTH, 91):
            self.assertLess(math.dist(forward(-180, lat), forward(180, lat)), 1e-12)
        self.assertEqual(forward(0, 90), (0, 0))


if __name__ == '__main__':
    unittest.main()
