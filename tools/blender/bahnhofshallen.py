"""Erzeugt die 13 Gleishallen und zwei Dachaufbauten für die Android-Karte.

Bit 0 zeigt nach +X. Weitere Bits folgen in 60°-Schritten gegen den Uhrzeigersinn
in Blender (+Y entspricht -Z auf dem Brett). Die Schienen selbst erzeugt Kotlin.
"""
import json
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from gleismodell import Modell, OUT, STEP, vorbereiten

WALL = .405
EAVES = .346


class Bahnhof(Modell):
    def gleistor(self):
        # Lichtes Profil 0,32 m breit, bis zur Kämpferlinie 0,222 m hoch.
        # Der Torbogen ist vollständig offen, auch an der inneren Hallenwand.
        for seite in (-1, 1):
            self.quader(.473, seite*.188, .165, .234, .056, .33, "Sandstein")
            self.quader(.585, seite*.196, .113, .058, .068, .226, "Gesims")
            self.quader(.585, seite*.196, .032, .062, .072, .064, "Stahl")
            self.quader(.585, seite*.196, .217, .066, .072, .026, "Spielerfarbe")
        bogen = [(.16*math.cos(t), .222 + .098*math.sin(t))
                 for t in (j*math.pi/8 for j in range(9))]
        self.profil(.36, .596, bogen + [(-.16, .347), (.16, .347)], "Sandstein")
        rand = [(1.15*y, .222 + (z-.222)*1.24) for y, z in reversed(bogen)]
        self.profil(.592, .616, bogen + rand, "Gesims")
        self.profil(.215, .604, [(-.216, .328), (.216, .328), (0, .463)], "Spielerfarbe")
        self.profil(.172, .632, [(-.238, .332), (0, .455), (.238, .332),
                                  (.238, .362), (0, .485), (-.238, .362)], "Dach")
        self.quader(.609, 0, .378, .016, .13, .036, "Gold")

    def fassade(self):
        self.quader(WALL-.021, 0, .173, .042, .47, EAVES, "Sandstein")
        self.quader(WALL-.018, 0, .03, .052, .47, .06, "Spielerfarbe")
        for y in (-.116, 0, .116):
            self.quader(WALL+.005, y, .185, .015, .081, .144, "Stahl")
            self.quader(WALL+.014, y, .19, .008, .059, .117, "Glas")
            self.quader(WALL+.012, y, .109, .032, .101, .018, "Gesims")
        self.quader(WALL, 0, .319, .034, .475, .032, "Gesims")

    def halle(self, maske):
        self.dach(.34, .369, .505, .505, "Stahl")
        self.dach(.368, .465, .501, .206, "Dach")
        self.dach(.463, .486, .206, .206, "Spielerfarbe")
        for i in range(6):
            self.angle = i * STEP
            if maske & (1 << i):
                self.gleistor()
            else:
                self.fassade()
            # Die Eckpfeiler schließen die Fugen zwischen zwei verschiedenen Fassaden.
            self.angle += STEP/2
            self.quader(.435, 0, .17, .062, .061, .34, "Gesims")

    def aufbau(self, haupt):
        if not haupt:
            self.dach(0, .101, .175, .175, "Glas")
            self.dach(.096, .172, .207, .063, "Spielerfarbe")
            self.dach(.171, .19, .064, .064, "Gold")
            for i in range(6):
                self.angle = i * STEP
                self.quader(.17, 0, .05, .02, .02, .10, "Stahl")
            return
        self.quader(0, 0, .126, .237, .237, .252, "Spielerfarbe")
        self.quader(0, 0, .242, .27, .27, .034, "Gesims")
        self.dach(.259, .395, .212, .025, "Stahl", 4)
        self.dach(.395, .422, .025, .025, "Gold", 8)
        for i in range(4):
            self.angle = i * math.pi/2
            for r, x, farbe in [(.092, .124, "Stahl"), (.078, .132, "Gesims")]:
                self.profil(x-.006, x+.006, [(r*math.cos(t), .123+r*math.sin(t))
                            for t in (j*math.tau/12 for j in range(12))], farbe)
            # Zeiger setzt das Spiel relativ zur Zifferblattmitte bei z=.123.
            for j in range(12):
                t = j * math.tau / 12
                d = .010 if j % 3 == 0 else .006
                self.quader(.139, .069 * math.cos(t), .123 + .069 * math.sin(t), .002, d, d, "Stahl")



vorbereiten()
manifest = OUT / "bahnhofshallen_manifest.json"
nur_uhr = "--nur-uhrturm" in sys.argv
assets = [a for a in json.loads(manifest.read_text())["assets"] if a["id"] != "HALLE_UHRTURM"] if nur_uhr else []
for maske in ([] if nur_uhr else range(1, 64)):
    # Pro Drehklasse wird nur die numerisch kleinste Maske als GLB benötigt.
    if min(((maske >> i) | (maske << (6-i))) & 63 for i in range(6)) != maske:
        continue
    halle = Bahnhof()
    halle.halle(maske)
    assets.append(dict(halle.export(f"HALLE_{maske:02d}"), maske=maske))
for haupt in ([True] if nur_uhr else (False, True)):
    turm = Bahnhof()
    turm.aufbau(haupt)
    assets.append(turm.export("HALLE_UHRTURM" if haupt else "HALLE_KUPPEL"))
(OUT / "bahnhofshallen_manifest.json").write_text(json.dumps({"assets": assets}, indent=2) + "\n")
