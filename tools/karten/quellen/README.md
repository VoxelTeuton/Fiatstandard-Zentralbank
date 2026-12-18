# Kartenquellen und Reproduktion

## Aktuelle Erdvorlagen

`python3 tools/karten/generiere_erdkarten.py` erzeugt die 15 Spielvorlagen
offline aus `erdkarten-land.json` und `erdkarten-regionen.json`. Das Skript
benötigt Shapely 2.1 oder neuer, NumPy und Pillow. Mit `--vorschau tools/karten/build` erzeugt es
zusätzlich Kontrollbilder. Die Vorlagen werden gemeinsam von Android und der
Simulation geladen.

Die Küsten stammen aus den [Natural-Earth-Länderpolygonen 1:10m](https://github.com/nvkelso/natural-earth-vector/blob/v5.1.2/geojson/ne_10m_admin_0_countries.geojson)
([Public Domain](https://www.naturalearthdata.com/about/terms-of-use/)).
`--natural-earth /pfad/zu/ne_10m_admin_0_countries.geojson` baut die lokale
Küstenquelle neu auf. Staatsgrenzen sind aufgelöst. Die Kontur wurde mit 0,11°
Toleranz vereinfacht und ausgewählte große Binnenseen wurden angenähert.
Kleine Inseln und Meerengen werden im Dreiecksraster vereinfacht.
Jedes Landdreieck teilt mindestens eine Kante mit einem anderen
Landdreieck. Bei Einzeldreiecken wird die Küste um ein benachbartes
Dreieck ergänzt, wenn es zu mindestens einem Viertel von derselben
Landmasse bedeckt ist. Bei wichtigen Inselankern reicht die Nähe zur
Quellküste. Blockiert eine Meerenge die Ergänzung direkt am Anker, kann
die Insel als Dreieckspaar leicht versetzt werden. Fehlt eine passende
Lage, wird das Einzeldreieck entfernt.

Anschließend wird die Küstenlinie an den Gitterecken geglättet. An einer
Küstenecke bilden die sechs Dreiecke genau einen Land- und einen
Wassersektor mit je zwei bis vier Feldern. Damit erfüllt jede Küstenecke
die Geländevoraussetzung für einen Hafen. Im Landesinneren liegen sechs
Landfelder an einer Ecke. Die Glättung erhält die Landwege über Panama, den Sinai und
die Pyrenäen. Auf Globus, Eurasien-Afrika und den historischen Europakarten
bleibt eine durchgehende Kette von Wasserfeldern mit gemeinsamen Kanten
vom Atlantik durch die Straße von Gibraltar und die Straße von Sizilien
bis ins östliche Mittelmeer frei. Kleine benannte Inseln erhalten bei genügend
Platz mindestens ein Hexagon. Für Feuerland bleibt dabei ein Wasserrand
zum Festland frei.

- **Globus** zeigt die Erde vom Nordpol in der Brettmitte bis 60° Süd.
  Das Gradnetz lässt in den Ozeanen mehr Verzerrung zu, damit die
  Kontinente ihre Proportionen weitgehend behalten. Antarktis und Südpol
  entfallen. Am äußeren Rand des Hexagons liegt Wasser.
- **Amerikanischer Doppelkontinent** reicht von Alaska und Grönland über
  Mittelamerika und die Karibik bis nach Feuerland. Norden liegt oben.
- **Eurasisch-afrikanischer Doppelkontinent** umfasst Europa, Asien und ganz
  Afrika sowie Madagaskar und südostasiatische Inseln bis Neuguinea. Norden
  liegt oben.

| Auflösung | Globus-Radius | Amerika-Radius | Eurasien-Afrika-Radius |
|---|---:|---:|---:|
| Kompakt | 46 | 25 | 28 |
| Klein | 56 | 31 | 34 |
| Mittel | 65 | 37 | 40 |
| Groß | 75 | 43 | 46 |
| Kontinental | 84 | 49 | 52 |

### Projektion des Globus

Für den Globus wächst der Brettradius gegenüber dem bisherigen Maßstab
um 35 %, auf ganze Kanten aufgerundet. Das Ausgangsnetz verwendet im
Norden die Lambert-Azimutalprojektion. Ab 30° Nord haben die Breitenkreise
bis zum südlichen Rand gleichmäßige Abstände. So bleibt von innen nach
außen Platz für Patagonien und das südliche Afrika.

`globusprojektion.py` passt dieses Netz in 5°-Zellen an. Je größer der
Landanteil einer Zelle, desto stärker zählen die lokalen Längenverhältnisse
und rechten Winkel auf der Kugel. Die Polarkappe ab 50° Nord, die
Mittelmeerpassagen und der äußere Ring bleiben fest. Die Karte ist damit
weder überall flächentreu noch überall winkeltreu. Die Abbildung und ihre
Umkehrung verwenden dieselben Dreiecke, damit Küsten, Gelände und
Rohstoffregionen zusammenpassen.

`python3 tools/karten/test_globusprojektion.py` prüft die Rückrechnung,
den Übergang an der Datumsgrenze und das Verhältnis der Maßstäbe entlang
und quer zu Südamerika, Afrika und Australien vor der Rasterung.

### Rohstoffregionen

Die Liste der Rohstoffregionen verwendet geografische Mittelpunkte und
angenäherte Ausdehnungen. Pro Region wird ein geeignetes Rasterfeld in der
Nähe reserviert. Größere Regionen belegen in feineren Auflösungen mehrere
Felder. Die jeweilige Ressource ist auf Land abbaubar, auch im Tiefland
(Kartenformat 5).

- Eisenerz orientiert sich an bekannten Lagerstätten wie dem Labrador Trough,
  Carajás und dem Pilbara. [Geological Survey of Canada](https://publications.gc.ca/collections/collection_2016/rncan-nrcan/M40-49-8-8-eng.pdf)
- Kohle folgt Förderregionen wie den Appalachen und dem Powder River Basin.
  [U.S. Energy Information Administration](https://www.eia.gov/energyexplained/coal/where-our-coal-comes-from.php),
  [USGS World Coal Quality Inventory](https://www.usgs.gov/centers/geology-energy-and-minerals-science-center/science/world-coal-quality-inventory)
- Rohöl liegt in ausgewählten Förderbecken an Land, unter anderem im
  Orinoco-Gürtel und in Westsibirien. [EIA Venezuela](https://www.eia.gov/international/analysis/country/VEN),
  [EIA Russland](https://www.eia.gov/international/content/analysis/countries_long/russia/)
- Lehm liegt vor allem in Flussauen, Lössregionen und glazialen Tiefländern.
  [USGS zu Lehm und Ziegelton](https://pubs.usgs.gov/bul/0624/report.pdf)

Für Bohrinseln setzt der Generator in jeder Größe sechs Wasserölvorkommen
auf Amerika und acht auf Eurasien-Afrika. Der Globus vereint diese Orte mit
zwei weiteren vor Australien. Der Generator wählt jeweils ein küstennahes
Wasserfeld mit Verbindung zum offenen Meer.

Gelände und Rohstoffmengen sind für das Spiel abstrahiert. Die Gebiete
sind keine vollständigen Vegetations-, Förder- oder Reservenkarten.

## Westeros und historische Kartenvorlagen

Westeros ist mit fünf Größen im Kartenkatalog verfügbar. Die bisherigen
Ressourcen-IDs bleiben erhalten. Europa / Eurasien und Inselreich sind
weiterhin über ältere Verweise ladbar. Gespeicherte Spielstände enthalten
ihre eigene Karte.

`python3 tools/karten/generiere_vorlagen.py` erzeugt die fünf Westeros- und
fünf Europa-Vorlagen offline aus den hier gespeicherten Geometrien.
Benötigt Python 3, Shapely 2 und Pillow.
Ausgabe: `core/domain/src/main/resources/karten/vorlagen/`. Prüfabbildungen und
Regionsanker: `tools/karten/build/` (nicht versionierte Bauartefakte).

### Europa / Eurasien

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

### Westeros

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
Arbor, Drachenstein und Tarth. Die Küstenglättung erhält den Landweg von
Norden bis Dorne und den Seeweg aus der Bucht nördlich von Dorne ins
offene Meer. Jede der sechs Inselgruppen erhält mindestens ein
Hexagon mit freiem Wasserrand. Great Wyk und Pyke teilen sich ein Hexagon.

Die Westeros-Vorlagen enthalten feste Rohstoffvorkommen im Kartenformat 5.
Die Abbaugebiete sind für das Spiel gesetzt. Die Mittelpunkte bleiben in
allen Größen gleich, größere Raster bilden jedes Gebiet mit mehr Feldern
ab. Die Eiseninseln enthalten Eisenerz. Bohrinseln sind an fünf Stellen
im küstennahen Meer möglich.

### Rastertopologie und Auflösungen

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
