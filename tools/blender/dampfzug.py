"""Kleine Güterzüge. +X ist vorwärts, z=0 liegt auf den Schienenköpfen.
Erzeugen mit blender -b -t 2 -P tools/blender/dampfzug.py
"""
import json
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from gleismodell import Modell, OUT, vorbereiten


class Fahrzeug(Modell):
    def rohr(self, x, y, z, laenge, radius, farbe, achse="x", seiten=10):
        def ring(d):
            punkte = []
            for i in range(seiten):
                t = i * math.tau / seiten
                a, b = radius * math.cos(t), radius * math.sin(t)
                dx, dy, dz = {"x": (d, a, b), "y": (a, d, b), "z": (a, b, d)}[achse]
                punkte.append((x + dx, y + dy, z + dz))
            return punkte
        self.ringe(ring(-laenge/2), ring(laenge/2), farbe)

    def fahrwerk(self, lok=False):
        laenge = .44 if lok else .32
        self.quader(0, 0, .057, laenge, .158, .026, "Rot" if lok else "Eisen")
        self.quader(0, 0, .046, laenge+.064, .034, .016, "Eisen")
        for s in (-1, 1):
            for x in ([-.16, -.066, .028, .15] if lok else [-.105, .105]):
                r = .044 if lok and x < .1 else .03
                self.rohr(x, s*.067, r, .024, r, "Eisen", "y", 12)
                if lok:
                    self.rohr(x, s*.08, r, .008, r*.76, "Rot", "y", 12)
            if lok:
                self.quader(-.066, s*.086, .033, .215, .008, .012, "Messing")
                self.quader(.184, s*.068, .045, .052, .042, .046, "Eisen")

    def lok(self):
        self.fahrwerk(True)
        self.rohr(.048, 0, .114, .304, .061, "Kessel", seiten=16)
        for x in (-.058, .042, .133):
            self.rohr(x, 0, .114, .011, .063, "Messing", seiten=16)
        self.rohr(.206, 0, .114, .018, .055, "Eisen", seiten=16)
        self.rohr(.22, 0, .128, .014, .02, "Licht")
        self.rohr(-.012, 0, .178, .035, .028, "Messing", "z")
        # Schlot mit ausgestelltem Rand und dunkler Mündung.
        self.rohr(.12, 0, .18, .056, .024, "Eisen", "z")
        self.rohr(.12, 0, .201, .012, .032, "Messing", "z")
        self.rohr(.12, 0, .208, .004, .023, "Eisen", "z")
        self.quader(-.151, 0, .117, .132, .154, .11, "Rot")
        self.quader(-.151, 0, .145, .135, .157, .044, "Glas")
        for s in (-1, 1):
            for x in (-.21, -.151, -.092):
                self.quader(x, s*.079, .145, .012, .009, .048, "Rot")
            self.quader(-.151, s*.079, .11, .13, .008, .009, "Messing")
        self.profil(-.23, -.072, [(-.09,.169), (.09,.169), (.09,.18),
                                    (0,.195), (-.09,.18)], "Kessel")

    def kohle(self):
        self.fahrwerk()
        self.quader(0, 0, .101, .31, .155, .072, "Stahl")
        for s in (-1, 1):
            self.quader(0, s*.077, .14, .32, .012, .012, "Stahl")
            for x in (-.15, -.05, .05, .15):
                self.quader(x, s*.079, .103, .014, .009, .076, "Eisen")
        for i in range(5):
            for j in range(3):
                self.rohr((i-2)*.054, (j-1)*.043, .135, .012+.007*((i+2*j)%3),
                          .029, "Eisen", "z", 5)

    def holz(self):
        self.fahrwerk()
        for i, z in enumerate((.093, .134)):
            for j in range(3-i):
                y = (j-1+i*.5)*.047
                self.rohr(0, y, z, .308, .023, "Rinde", seiten=8)
                for s in (-1, 1):
                    self.rohr(s*.155, y, z, .004, .019, "Sandstein", seiten=8)
        for x in (-.102, .102):
            self.quader(x, 0, .113, .015, .16, .092, "Eisen")

    def gedeckt(self):
        self.fahrwerk()
        self.quader(0, 0, .11, .305, .153, .095, "Dach")
        self.profil(-.16, .16, [(-.084,.156), (.084,.156), (.084,.164),
                                (0,.178), (-.084,.164)], "Sandstein")
        for s in (-1, 1):
            self.quader(0, s*.077, .115, .101, .008, .083, "Rinde")
            for x in (-.143, -.052, .052, .143):
                self.quader(x, s*.081, .114, .01, .008, .088, "Eisen")


vorbereiten(Eisen=(.022, .027, .036), Kessel=(.033, .072, .077), Rot=(.69, .034, .017),
            Messing=(.99, .53, .082), Licht=(1, .9, .51), Rinde=(.42, .16, .045))
assets = []
for name, bauen in [("DAMPFLOK", Fahrzeug.lok), ("KOHLEWAGEN", Fahrzeug.kohle),
                    ("HOLZWAGEN", Fahrzeug.holz), ("GUETERWAGEN", Fahrzeug.gedeckt)]:
    wagen = Fahrzeug()
    bauen(wagen)
    assets.append(wagen.export(name))
(OUT / "dampfzug_manifest.json").write_text(json.dumps({"assets": assets}, indent=2) + "\n")
