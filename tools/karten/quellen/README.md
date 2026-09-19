# Kartenquellen und Reproduktion

`python tools/karten/generiere_vorlagen.py` erzeugt alle zehn Vorlagen offline aus
den hier gespeicherten Geometrien. Benötigt Python 3, Shapely 2 und Pillow.
Ausgabe: `core/domain/src/main/resources/karten/vorlagen/`. Prüfabbildungen und
Regionsanker: `tools/karten/build/` (nicht versionierte Bauartefakte).

## Europa / Eurasien

Quelle: [Natural Earth 5.1.2, Länderpolygone 1:10m](https://github.com/nvkelso/natural-earth-vector/blob/v5.1.2/geojson/ne_10m_admin_0_countries.geojson).
Die Daten sind [Public Domain](https://www.naturalearthdata.com/about/terms-of-use/).
Die Länderpolygone dienen ausschließlich der Auswahl des geografischen Raums;
politische Grenzen werden nicht dargestellt.

Auswahl: Europa und Asien, zusätzlich Afrika nördlich 18° N für den historischen
byzantinischen Mittelmeerraum (einschließlich Nordafrika und Levante).
Ausschnitt: 26° W bis 191° O, 11° S bis 84° N. Russische Polygone westlich des
Datumswechsels werden um 360° verschoben: Tschukotka bleibt neben Sibirien.
Der Ausschnitt umfasst das gesamte heutige Russland einschließlich seiner
arktischen Inseln; kleine Inseln können im groben Raster entfallen.
Ausgangspolygone werden mit 0,035° Toleranz topologieerhaltend vereinfacht.

Darstellung: equirektangulär, horizontaler Faktor cos(40°), gleichmäßiger Maßstab
für beide Brettachsen, 10 % Randreserve. **Norden liegt bei negativen Zeilen bzw.
negativem Brett-Z**; Osten bei positivem Brett-X. Der Kartenausschnitt passt
vollständig ins Hexagon. Es werden keine Landesgebiete am Hexagonrand abgeschnitten.
Gelände ist eine dokumentierte spielerische Annäherung (Gebirgszüge, Waldgürtel,
Wüsten und Sümpfe in `europa.json`), keine vollständige Vegetationskarte.

## Westeros

Quelle: [mapbox/GOT-Inspired-Map, GoTRelease](https://github.com/mapbox/GOT-Inspired-Map/tree/master/GoTRelease),
Layer `got_continents`, `got_islands` und `got_regions`; abgerufen am 19.09.2026.
Küstenautoren: **Tear**, **theMountainGoat**, GIS-Aufbereitung **cadaei**.
Welt und Orte © **George R. R. Martin**.
[Quellen- und Lizenzbeschreibung](https://github.com/triestpa/Atlas-Of-Thrones/blob/master/attribution.md).

Die Quelldaten sowie die daraus abgeleiteten Westeros-Kartendaten in diesem
Repository stehen unter **[CC BY-NC-SA 3.0](https://creativecommons.org/licenses/by-nc-sa/3.0/)**:
Namensnennung, nichtkommerziell, Weitergabe unter gleichen Bedingungen.
Diese Lizenz betrifft die Westeros-Kartendaten, nicht den übrigen Programmcode.
Die Quellenangabe erscheint auch im Auflösungsdialog.

Änderungen: auf Westeros und zugehörige Inseln beschränkt (ohne Sommerinseln),
Polygone mit 0,025 Einheiten Toleranz vereinfacht, auf fünf Dreiecksraster
übertragen, Berge/Wüsten/Sümpfe spielerisch ergänzt. Der äußerste Norden ist in
der Fan-Geometrie spekulativ und keine Behauptung einer vollständig bekannten
offiziellen Weltkarte. Enthalten sind u. a. Bäreninsel, Skagos, Eiseninseln,
Arbor, Drachenstein und Tarth. Kleine Inselgruppen können in kompakten Größen
zusammengefasst erscheinen.

## Rastertopologie und Auflösungen

Alle Größen derselben Familie nutzen dieselbe Geometrie und Projektion.
Rasterzentren bestimmen zunächst Land/Wasser. Benannte Regionsanker verhindern,
dass wichtige kleine Regionen zwischen Rasterzentren verschwinden. Inselanker
dürfen bei geringer Auflösung um höchstens 1,6 Kantenlängen versetzt werden.
Zwischen unterschiedlichen Inseln und dem Festland bleiben Wasserfelder.
Schmale Festlandverbindungen werden über einen gewichteten, küstennahen Pfad
erhalten (höchstens 1,5 Kantenlängen Abstand von der Originalkontur).
Dadurch verändert sich die Küste lokal um einzelne Dreiecke; es werden keine
symmetrischen Fantasiekontinente oder zufälligen Landbrücken erzeugt.

| Auflösung | Eurasien-Radius | Westeros-Radius | Spielerempfehlung |
|---|---:|---:|---|
| Kompakt | 22 | 13 | 3–4 |
| Klein | 28 | 17 | 3–5 |
| Mittel | 34 | 21 | 4–6 |
| Groß | 40 | 25 | 5–7 |
| Kontinental | 46 | 29 | 6–7 |

Alle Größen erlauben weiterhin 3–7 Spieler. Empfehlungen beziehen sich auf
Raum und Weglängen, nicht auf eine gemessene Balancegarantie. Historische
Europa-Ressourcen-IDs bleiben stabil. Bereits gespeicherte Partien behalten
ihre eingebettete Karte. Android und Simulation nutzen denselben Katalog;
die veralteten Android-Assetkopien wurden entfernt.
