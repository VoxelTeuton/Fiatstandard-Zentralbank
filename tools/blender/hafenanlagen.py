"""Güterhallen und einzeln drehbare Kais für Hafen und Großhafen.

Die gemeinsame Hochachse liegt auf der Kartenecke. Der Boden der Halle
liegt auf Höhe 0, die Kaidecke knapp darüber. Die Wasserlinie ist -0,293.
"""
import json
import math
import sys
from pathlib import Path

from mathutils import Vector

sys.path.insert(0, str(Path(__file__).resolve().parent))
from gleismodell import Modell, OUT, STEP, vorbereiten


class Hafen(Modell):
    def pfahl(self, x, y, unten, oben, radius, farbe, seiten=8):
        def ring(z):
            return [(x+radius*math.cos(t), y+radius*math.sin(t), z)
                    for t in (j*math.tau/seiten for j in range(seiten))]
        self.ringe(ring(unten), ring(oben), farbe)

    def strebe(self, a, b, breite, farbe):
        achse = (Vector(b) - Vector(a)).normalized()
        quer = achse.orthogonal().normalized() * (breite/2)
        hoch = achse.cross(quer)
        ecken = [quer+hoch, quer-hoch, -quer-hoch, -quer+hoch]
        self.ringe([Vector(a)+p for p in ecken], [Vector(b)+p for p in ecken], farbe)

    def speicher(self, maske):
        self.dach(.319, .351, .491, .491, "Stahl")
        self.dach(.35, .423, .485, .189, "Blech")
        self.dach(.422, .444, .192, .192, "Spielerfarbe")
        self.dach(.442, .478, .153, .153, "Glas")
        self.dach(.478, .499, .178, .166, "Stahl")
        for i in range(6):
            self.angle = i * STEP
            # Lichtband und Profilblech über den Toren.
            self.quader(.133, 0, .46, .018, .023, .04, "Stahl")
            self.strebe((.165, 0, .424), (.418, 0, .351), .017, "Stahl")
            self.quader(.386, 0, .287, .046, .45, .068, "Spielerfarbe")
            self.quader(.384, 0, .323, .052, .45, .018, "Gesims")
            if maske & (1 << i):
                for seite in (-1, 1):
                    self.quader(.371, seite*.195, .128, .056, .057, .256, "Ziegel")
                    self.quader(.405, seite*.193, .13, .046, .052, .26, "Stahl")
                    for z in (.044, .111, .178):
                        self.quader(.43, seite*.193, z, .01, .052, .031, "Gold")
                self.quader(.401, 0, .262, .048, .36, .032, "Stahl")
                self.quader(.45, 0, .297, .092, .436, .028, "Gold")
                self.quader(.428, 0, .262, .01, .112, .02, "Gesims")
            else:
                self.quader(.372, 0, .13, .043, .445, .26, "Ziegel")
                self.quader(.38, 0, .028, .05, .445, .056, "Beton")
                self.quader(.393, 0, .164, .021, .346, .122, "Stahl")
                for j in (-1, 0, 1):
                    self.quader(.405, j*.108, .164, .012, .091, .09, "Glas")
                self.quader(.404, 0, .103, .031, .361, .016, "Gesims")
            self.angle += STEP/2
            self.quader(.423, 0, .161, .063, .054, .322, "Beton")

    def feuer(self):
        # Der Schaft hebt die Laterne über beide Kranausleger des Großhafens.
        schaft = .520
        farben = ("Gesims", "Rot", "Gesims", "Rot", "Gesims")
        for i, farbe in enumerate(farben):
            a, b = i/len(farben), (i+1)/len(farben)
            self.dach(a*schaft, b*schaft, .125-a*.036, .125-b*.036, farbe, 10)
        self.dach(schaft, schaft+.026, .144, .144, "Stahl", 10)
        self.dach(schaft+.026, schaft+.123, .083, .083, "Licht", 8)
        self.dach(schaft+.123, schaft+.196, .113, .018, "Rot", 8)
        self.pfahl(0, 0, schaft+.191, schaft+.239, .014, "Stahl")
        for j in range(8):
            self.angle = j*math.pi/4
            self.pfahl(.082, 0, schaft+.024, schaft+.127, .008, "Stahl")

    def kran(self, x, y, reichweite):
        self.pfahl(x, y, .0, .055, .097, "Stahl")
        self.pfahl(x, y, .052, .092, .082, "Gold")
        self.pfahl(x, y, .09, .264, .053, "Stahl")
        self.pfahl(x, y, .258, .296, .086, "Gold")
        self.quader(x, y, .311, .29, .146, .045, "Stahl")
        self.quader(x-.099, y, .38, .104, .14, .104, "Gold")
        self.quader(x+.066, y, .397, .126, .135, .134, "Gold")
        self.quader(x+.075, y, .413, .119, .139, .069, "Glas")
        self.quader(x+.068, y, .475, .152, .158, .026, "Stahl")
        # A-Bock, Abspannung und Fachwerk des Auslegers.
        ende = x + reichweite
        for sign in (-1, 1):
            self.strebe((x-.08, y+sign*.055, .4), (x, y, .647), .023, "Gold")
            self.strebe((x, y, .645), (ende, y+sign*.028, .55), .011, "Stahl")
            self.strebe((x+.05, y+sign*.043, .342), (ende, y+sign*.028, .518), .024, "Gold")
        self.strebe((x+.05, y, .415), (ende, y, .565), .025, "Gold")

        def knoten(j):
            t = j/5
            return (x+.05+(reichweite-.05)*t, y, .347+t*.17+(.063 if j%2 else 0))

        for i in range(5):
            self.strebe(knoten(i), knoten(i+1), .019, "Gold")
        self.quader(ende, y, .54, .046, .091, .061, "Gold")
        self.pfahl(ende, y, .181, .514, .007, "Stahl", 6)
        self.quader(ende, y, .166, .046, .053, .055, "Gold")
        self.quader(ende, y, .127, .029, .028, .04, "Stahl")

    def kai(self, kran, rechts):
        # Die X-Achse ist die befahrbare Kante. Die innere Fenderkante lässt
        # dem 0,225 breiten Frachter auch zwischen zwei Stegen etwas Spiel.
        ende = (.949 if rechts else .802) if kran else .66
        umriss = [(.413, .15), (ende, .15), (ende, .386), (.64, .386), (.413, .244)]

        def platte(unten, oben, farbe):
            self.ringe([(u, v, unten) for u, v in umriss], [(u, v, oben) for u, v in umriss], farbe)
        platte(-.324, -.056, "Beton")
        platte(-.056, -.02, "Spielerfarbe")
        platte(-.02, .003, "Sandstein")

        # Durchgehende Anlegekante in Deckhöhe mit Dalben und Gummifendern.
        self.quader(.798, .15, -.17, .644, .028, .05, "Holz")
        for u in (.55, .81, 1.073):
            self.quader(u, .141, -.224, .046, .032, .139, "Stahl")
            self.quader(u, .141, -.192, .048, .034, .019, "Gold")
        n = round((1.12-ende)/.048)
        schritt = (1.12-ende)/n
        for i in range(n):
            self.quader(ende+(i+.5)*schritt, .27, -.166, schritt-.003, .233, .043, "Holz")
        for i in range(4):
            self.quader(ende+.017+i*.034, .313, -.151, .034, .124, .229-i*.071, "Beton")
        for y in (.183, .355):
            self.pfahl(1.09, y, -.335, -.099, .022, "Stahl")
            self.pfahl(1.09, y, -.111, -.091, .027, "Gesims")
        for x in (.524, ende-.034):
            self.pfahl(x, .18, 0, .033, .018, "Stahl")
            self.pfahl(x, .18, .031, .048, .025, "Gold")

        if kran:
            # Gegenüberliegende Ausleger greifen versetzt über denselben Laderaum.
            self.angle = -math.pi/2
            self.kran(-.272, ende-.101, .276)
        else:
            for x, y, farbe in [(.555, .263, "Holz"), (.612, .326, "Spielerfarbe")]:
                self.quader(x, y, .041, .095, .08, .082, farbe)
                self.quader(x, y, .084, .013, .081, .006, "Sandstein")
        if rechts:
            self.vertices = [(x, -y, z) for x, y, z in self.vertices]


vorbereiten(Ziegel=(.58, .171, .091), Blech=(.074, .204, .284), Beton=(.52, .56, .55),
            Rot=(.82, .044, .026), Licht=(1, .77, .23), Holz=(.49, .26, .113))
assets = []
for maske in range(64):
    if min(((maske >> i) | (maske << (6-i))) & 63 for i in range(6)) != maske:
        continue
    speicher = Hafen()
    speicher.speicher(maske)
    assets.append(dict(speicher.export(f"SPEICHER_{maske:02d}"), maske=maske))
for anzahl, name in enumerate(("STEG", "KRANKAI")):
    for rechts in (False, True):
        anlage = Hafen()
        anlage.kai(anzahl, rechts)
        kennung = "HAFEN_" + name + ("_RECHTS" if rechts else "")
        assets.append(dict(anlage.export(kennung), kraene=anzahl))
feuer = Hafen()
feuer.feuer()
assets.append(feuer.export("HAFEN_FEUER"))
(OUT / "hafenanlagen_manifest.json").write_text(json.dumps({"assets": assets}, indent=2) + "\n")
