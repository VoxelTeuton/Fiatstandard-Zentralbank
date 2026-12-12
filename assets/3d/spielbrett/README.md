# Prozedurale Spielbrett-Modelle mit Geometry Nodes

48 Modelle aus Quadern, Dreiecksprismen, Kegeln, Zylindern und
facettierten Icosphären: 38 Spielbrett-Objekte und zehn Rohstoff-Motive.
Alle Modelle entstehen vollständig in echten Geometry-Nodes-Bäumen aus leeren
Träger-Meshes. Flache Flächen, einfache Materialfarben, keine Texturen.
Erstellt mit Blender 5.2.2; die Dreieckszahlen stehen im Manifest.

## Dateien

- `spielbrett_geometry_nodes.blend`: alle Modelle als benannte Objekte in eigenen
  Collections, angeordnet als beschrifteter Katalog. Die Modifier sind nicht angewandt.
- `glb/`: jedes Modell einzeln als ausgewertete glTF-2.0-Binärdatei, ohne Kamera
  und Licht. Das glTF-Format enthält die fertige Geometrie; die Node-Bäume sind
  in der Blender-Datei gespeichert.
- `vorschau.png`: gerenderte Gesamtübersicht.
- `ansichten/`: die bisherigen 34 Spielbrett-Objekte aus vier Blickrichtungen.
- `rohstoffe_vorschau.png`: Detailübersicht der zehn Rohstoff-Modelle.
- `rohstoffe_ansichten/`: die Rohstoffe aus vier um jeweils 90° versetzten Blickrichtungen.
- `manifest.json`: Typzuordnung, Dateipfade, Maße und Geometrieumfang.

Die Sammlung deckt alle 19 `BauteilTyp`-Werte, beide `KriegsEinheitTyp`-Werte,
die fünf Geländearten, Wasser, Teich, vier Rohstoffvorkommen, die generische
Abbaueinheit, eine Markierung und alle zehn `Rohstoff`-Werte ab. `SpielObjektForm.SCHIENE` entspricht
`EISENBAHNLINIE`. Die Typen aus den Domänen-Enums werden beim Erzeugen abgeglichen.

## In Blender verwenden

`spielbrett_geometry_nodes.blend` öffnen. Im Outliner liegt jedes Modell unter
`SPIELBRETT_MODELLE` in seiner eigenen Collection. Die separate Collection
`PRAESENTATION_nicht_exportieren` enthält Beschriftung, Boden, Kamera und Licht.
Die zehn neuen Objekte liegen in `ROHSTOFF_MODELLE`, mit Namen wie
`ROHSTOFF_HOLZ` und zugehörigen Node-Bäumen wie `GN_ROHSTOFF_HOLZ`.
Die zweite Szene `ROHSTOFF_VORSCHAU` zeigt ausschließlich diese Modelle.

Die Motive folgen den tatsächlich verwendeten Icons unter
`apps/android/src/main/res/drawable/rohstoff_*.webp`: Nahrung im Korb, Lehm im Sack,
Ziegelstapel auf Palette, gebündelte Holzstämme, Rohöl-/Schweröl-/Dieselfässer,
Kohle in einer Kiste, Stahlbarren auf Palette und Eisenerz in einer Kiste.
Die Ölsorten unterscheiden sich durch Materialfarben und plastische Warnschilder
an Vorder- und Rückseite; das Holz hat helle Schnittflächen an beiden Enden.
Korb- und Sackränder entstehen aus Curve Circle und Curve to Mesh.
Die Icon-Quelldateien sind im Manifest und an den Objekten als `icon_vorlage` hinterlegt.

Ein Objekt auswählen und im Modifier `Prozedurales Spielbrett-Modell` die Faktoren
`Breite`, `Tiefe`, `Hoehe` und `Drehung` verändern. Die Material-Eingabe `Spielerfarbe` steuert
die entsprechend markierten Bauteile. Modelle ohne solche Bauteile verwenden
ihre festen Materialfarben.

Im Arbeitsbereich **Geometry Nodes** den zugehörigen Baum `GN_<SPIELTYP>` bearbeiten.
Jeder Grundkörper liegt in einem beschrifteten Frame; die Frames sind in drei
Spalten angeordnet. Würfel und Kegel entstehen durch Mesh-Primitive-Nodes.
Transform Geometry, Set Material und Join Geometry setzen die Einzelteile zusammen.
Der unterste Punkt wird über Bounding Box dynamisch auf Z=0 gesetzt. Die Bäume
enthalten keine Object-Info-Verweise auf fertige Meshes.

Gebäude nutzen die gemeinsame Gruppe `GN_Modul_Gebaeude_rundum`: Dieselben
Eingaben für Breite und Tiefe steuern den Baukörper und das Dach. Fenster liegen
auf allen vier Fassaden, Türen auf Vorder- und Rückseite. Beim Ändern des
Grundrisses in dieser Gruppe passen sich Dach und Fassadenpositionen gemeinsam an.

`GN_Form_Satteldach` und `GN_Form_Turmdach` verformen einen geschlossenen Würfel
mit Set Position und Merge by Distance zu einem Satteldach bzw. einer Pyramide.
Die Dachfläche ist mittig ausgerichtet und hat exakt die Maße
`Breite + 2 × Überstand` und `Tiefe + 2 × Überstand`; der Satteldachfirst läuft
entlang der X-Achse. Es gibt keine Extrusion mit einer festen Länge mehr.
Die zusätzlichen Modifier-Parameter `Dachhoehe` und `Dachueberstand` steuern
alle Dächer eines Objekts gemeinsam. Der Überstand ist vor der globalen Skalierung
in Metern angegeben; die Dachhöhe ist ein Faktor.

Auch die anderen Formen wurden für die Rundum-Ansicht angepasst: Schiffe haben
ein geschlossenes, nach unten verjüngtes Rumpfvolumen mit passendem Deck;
Aufbauten sitzen auf dem Deck. Häfen und Minen haben räumliche Konstruktionen,
der Bohrturm Querstreben und die Bank Säulen an Vorder- und Rückseite.

Die Modelle sind in der Katalogdatei räumlich verteilt und für die Vorschau um
35° gedreht. Für den Einsatz einzeln
das gewünschte GLB importieren: dort liegt der Ursprung bereits in der Bodenmitte.
Alternativ ein Objekt aus dem Katalog duplizieren und Position sowie Rotation auf null setzen.
Die Materialfarbe `Spielerfarbe` lässt sich nach Bedarf ändern.

Blender verwendet Z als Höhenachse; die GLBs verwenden gemäß glTF Y als Höhenachse.
Längliche Modelle zeigen in Blender entlang +X. Eine Blender-Einheit entspricht
einem Meter; die Objekte sind schematische Spielfiguren und müssen für die
Spielbrett-Geometrie passend skaliert werden. Geländefelder sind gleichseitige
Dreiecke, der Teich ist ein sechseckiges Sonderfeld. Rohstoffvorkommen werden
als eigenständige Auflagen auf das Gelände gesetzt.

## Erneut erzeugen

Vom Repository-Verzeichnis aus:

```bash
blender --factory-startup --background --threads 6 --python tools/blender/spielbrett_modelle.py -- --skip-render
blender --factory-startup --background --threads 6 --python tools/blender/rohstoff_modelle.py
```

Das erste Skript erzeugt die 34 ursprünglichen Modelle neu. Das zweite öffnet
die bestehende Blender-Datei und ergänzt die zehn Rohstoff-Modelle. Bei erneutem
Aufruf ersetzt das Rohstoff-Skript ausschließlich die generierten Rohstoffe
und ihre Vorschau; die bisherigen Spielbrett-Objekte und ihre Node-Bäume bleiben erhalten.
Manuelle Varianten der generierten Rohstoffe deshalb unter einem anderen Namen
außerhalb ihrer Collection speichern. Beim Erzeugen werden Typabdeckung,
Dreiecksbudget, geschlossene Grundkörper und Bodenausrichtung geprüft.

Mit `-- --skip-render` am Ende des Befehls lassen sich die Modelle ohne neue
Vorschaubilder erzeugen. Die gespeicherte Datei und GLBs separat prüfen:

```bash
blender --factory-startup --background --python tools/blender/pruefe_modelle.py
```

Die Prüfung kontrolliert die vollständige Abdeckung der zehn Rohstoffe und bei
allen 48 Modellen geschlossene Körper, nach außen
gerichtete Normalen, nicht entartete Dreiecke, Bodenausrichtung, Skalierung,
Drehung und GLB-Geometrie. Die beiden Dachgruppen werden zusätzlich mit
verschiedenen rechteckigen Grundrissen auf exakte Maße, Zentrierung und Volumen geprüft.

Die Android-Karte verwendet die Spielbrett-GLBs über SceneView/Filament in Spiel,
Editor und interaktiven Vorschauen. Gradle übernimmt die Laufzeitmodelle als
`spielbrett/*.glb` in die App. Der typisierte Katalog `SpielbrettModellAsset` enthält
Exportmaße und Typzuordnungen; seine Tests gleichen ihn mit diesem Manifest ab.
Nach einem geänderten Export gegebenenfalls die Katalogmaße aktualisieren.

Die Zentralbank hat auf dem 3D-Spielbrett einen eigenen Sockel am Südrand.
Geschäftsbanken wachsen über vier visuelle Stufen. Die Stufen entsprechen
0, 1, 2 und ab 3 gehaltenen Anleihen. Pro Emittent wird der gemeinsame
Bankbestand für die Darstellung gleichmäßig auf seine aktiven Geschäftsbanken
verteilt. Der folgende Befehl erneuert die Bankmodelle im bestehenden Katalog
und die zugehörigen GLBs.

```bash
blender --factory-startup --background --python tools/blender/spielbrett_modelle.py -- --nur-banken
```

Gelände ersetzt die früheren Oberflächen und Bergpyramiden. Ein Sockel schließt die
Landseiten unterhalb der dünnen GLB-Böden. Bebaute Felder erhalten einen ebenen
GLB-Boden in ihrer Geländefarbe, damit Motive die Anlagen nicht verdecken.
Vorkommen werden neben gleichzeitig vorhandenen Anlagen dargestellt.
Modellgeometrie und Instanz-Pools gelten je Szene; nur `Spielerfarbe` wird bei
Spielobjekten individuell eingefärbt. Feste Materialfarben bleiben erhalten;
Bodenmarkierungen zeigen Besitzer und Zustand auch bei Modellen ohne Spielerfarbflächen.
Frachtschiffe folgen ihren Routen. Bei nicht ladbaren Assets bleibt die bisherige
Ersatzgeometrie sichtbar. Statische Compose-Vorschauen bleiben vereinfacht.
Web-Integration und Schadensanimationen sind nicht enthalten.
Die Rohstoffmodelle werden für die folgenden Android-Icon-Renders verwendet.

## Android-Icons und Render-Cache

Die Android-App verwendet transparente 512×512-Renders der zehn Rohstoff-GLBs.
Die PNGs liegen dauerhaft unter `rohstoff_icons/`; verlustfrei codierte WebPs
ersetzen die bisherigen Android-Drawables unter denselben Ressourcennamen.
Für die Codierung wird `python3` mit Pillow benötigt.

```bash
ALSOFT_DRIVERS=null SDL_AUDIODRIVER=dummy blender -noaudio --factory-startup --background --threads 6 --python tools/blender/rohstoff_icons.py
python3 -m unittest discover -s tools/blender -p 'test_*.py'
```

Der Renderlauf importiert die exportierten GLBs und verwendet eine gemeinsame
orthografische Kamera, weiche Beleuchtung und einen transparenten Hintergrund.
`rohstoff_icons/manifest.json` enthält Hashes der GLBs, der Renderkonfiguration,
des Render-Skripts, der Blender-Version und der erzeugten Bilder. Unveränderte
Bilder werden wiederverwendet; fehlende oder beschädigte Cache-Bilder werden
neu gerendert. Fehlende oder veränderte Android-Drawables werden aus dem Cache
wiederhergestellt. Nach Änderungen an den Geometry Nodes zuerst die GLBs mit
den oben beschriebenen Modellskripten exportieren, anschließend die Icons erzeugen.

Kosten-Cards verwenden dieselben Bilder: Jede positive Kosteneinheit wird durch
ein 28-dp-Modellbild dargestellt. Die Reihen umbrechen; die Textangaben bleiben erhalten.

## Gelände im Spiel

Die fünf `spiel_gelaende_*.glb` werden mit
`blender --background --factory-startup --python tools/blender/spiel_gelaende_modelle.py`
aus den vorhandenen Gelände-GLBs erzeugt. Nach einem neuen Modellkatalog diesen
Schritt erneut ausführen. Die Spielvarianten behalten Dekoration, Farben und Höhe;
ihr Boden erhält dieselbe Abschrägung wie das Ersatz-Mesh (0,24 Weltmeter breit, 0,10 tief).
`spiel_gelaende_manifest.json` beschreibt diese zusätzlichen Laufzeitmodelle.
Der Editor verwendet die ursprünglichen GLBs und den Geometry-Nodes-Katalog.
