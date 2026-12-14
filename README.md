# Fiatstandard Zentralbank

Das Repository enthält eine gemeinsame, ereignisbasierte Spiel-Engine für Android,
einen autoritativen JVM-Server und Headless-Simulationen. Die maßgeblichen
Fachtypen liegen in `core/domain`; Android-, HTTP- und Persistenzdetails liegen
außerhalb des Kerns.

Voraussetzungen sind JDK 17 und für den Android-Build ein eingerichtetes Android
SDK. Der Web-Client benötigt eine aktuelle Node.js-/npm-Installation.

## Lokal spielen mit mk3

Im Hauptmenü **Partie gründen → Auf diesem Gerät** wählen und die Spielplätze als Menschen
einrichten. Anschließend die Ausstattung, den Warenkorb und die Karte festlegen.
In Runde null platziert jeder seinen Hauptbahnhof und den Startbestand. Ab der
ersten regulären Runde werden die Versorgung und die freien Aktionen getrennt
bestätigt. Beim Spielerwechsel wird das Tablet weitergegeben.

**Fortsetzen** öffnet die zuletzt angelegte, ladbare Partie. Unter **Spielstände**
kannst du eine andere Partie auswählen und deine Spielstände verwalten.
Auf dem Brett führt **Mehr → Regelbuch** zum durchsuchbaren Katalog und zur PDF.
Der **Zugplan** zeigt die Änderungen an Geld und Rohstoffen für jeden Schritt.
Über **Handel → Handelsurkunden** kannst du abgeschlossene Verträge nachlesen.

Die Debug-Variante für Tabletproben wird mit
`./gradlew :apps:android:assembleDebug -Pgeraetetest=true` gebaut. Sie heißt
**Fiatreich mk3**, hat die eigene Paketkennung `de.teutonstudio.zentralbank.mk3test`
und speichert ihre Partien getrennt von der regulären App. Hinweise zu
[Spielregeln und Tests](docs/UMBAU_MK3.md).

## Bauen und testen

```bash
# alle JVM- und Android-Unit-Tests
./gradlew test

# Android-Debug-APK
./gradlew :apps:android:assembleDebug

# einzelne Server- und Simulationstests
./gradlew :apps:server:test
./gradlew :tools:simulation:test

# Modulgrenzen ohne vollständigen Build prüfen
./gradlew architekturPruefen
```

Quellpfade und JVM-Klassennamen verwenden ASCII (`ae`, `oe`, `ue`, `ss`), damit
Android Studio und Gradle auch unter einer C-Locale dieselben Dateien finden.
Deutsche Texte bleiben UTF-8. `buildDateinamenPruefen` kontrolliert die Quellpfade
vor der Kompilierung. `-Dfile.encoding=UTF-8` allein korrigiert unter Linux nicht
die vom Betriebssystem übernommene Dateinamenkodierung.

Falls ein älterer Build noch Dateien wie `Geschäftsbank.class` enthält, einmal
mit UTF-8-Locale bereinigen. Der anschließende Build muss auch unter `LC_ALL=C`
funktionieren:

```bash
LC_ALL=C.UTF-8 ./gradlew :apps:android:clean
LC_ALL=C ./gradlew :apps:android:assembleDebug :apps:android:testDebugUnitTest --no-daemon
```

## Server starten

Der Server speichert standardmäßig versionierte JSON-Dateien unter
`.data/games`. Für kurzlebige Entwicklungsläufe kann `--memory` verwendet werden.

```bash
./gradlew :apps:server:run --args="--port 8080 --data .data/games"
```

Anschließend antwortet `GET http://127.0.0.1:8080/health`. Die Spiel-API liegt
unter `/api/v1/games`.

## Web-Client starten

```bash
cd apps/web
npm ci
npm run build
npm start
```

Die API-Basis-URL kann im Browserformular geändert werden und wird lokal im
Browser gespeichert.

## Lokale Bot-Mitspieler

„Schnellspiel“ im Android-Hauptmenü startet direkt eine lokale Partie mit
einem Menschen und zwei bis sechs Bots. Karte und Kartengröße, Bot-Profile,
Startgeld und Versorgungsvorräte werden automatisch gewählt. Alle Spieler
erhalten dieselben Ressourcen, einen Hauptbahnhof, neun Schienen und drei
frei wählbare Wirtschaftsregionen für Runde 0. Der Seed wird mit dem Spielstand
gespeichert. Die manuelle Einrichtung öffnet sich über „Partie gründen“.

Bei der Android-Spielanlage können Plätze als Mensch oder Bot eingerichtet werden.
Drei bis sieben Spieler; auch ausschließlich Bots mit der Einstellung
„Nur Bots (Zuschauen)“. Bot-Profile: vorsichtig,
wirtschaftsorientiert und aggressiv. Im Spiel zeigt die Bot-Leiste den Fortschritt
und bietet Pause/Fortsetzen sowie Antworten auf Bot-Handelsangebote an.

Regeln und technische Details: [Bot-Mitspieler](docs/BOT_SPIELER.md),
[Artikelabgleich](docs/REGELWERK_ABGLEICH.md). Mit Regelversion `4.2.0-mk2`
sperren offene Waffenstillstandsangebote den laufenden Zug bis zur Annahme,
Ablehnung oder Rücknahme. Partien aus `4.1.0-mk2` können fortgesetzt werden.
Ältere, inkompatible Spielstände bleiben in der Übersicht mit Versionshinweis sichtbar.

## Lagerwirtschaft und Kartenorientierung

Neue Partien mit Regelversion `4.3.0-mk2` beginnen mit 80 Lagerplätzen am
Hauptbahnhof. Ein gebautes Lager fasst 40 weitere Einheiten beliebiger
Rohstoffe. Nach der Versorgung können Spieler im Prozug Lager bauen oder
Überschüsse exportieren. Fehlt für einen Überschuss eine Exportmöglichkeit,
können sie ihn entsorgen. Im Epizug zeigt der Verlagerungsbericht die Route
und die Gebühr von 0,1 % je Schienenkante und 1 % je Frachtroute.

Der Karteneditor speichert feste Himmelsrichtungen oder einen Nord- bzw.
Südpol. Die Karte „Globus“ verwendet den Nordpol in der Brettmitte. Der
eurasisch-afrikanische Doppelkontinent verwendet feste Himmelsrichtungen.
Ältere Partien laufen mit ihren bisherigen Lagerregeln weiter.

## Simulation und Trainingsdatenexport

```bash
./gradlew :tools:simulation:run --args="--spiele 2 --seed 42 --max-entscheidungen 500 --spieler sicherheit --karte kleine-wirtschaft-v1 --ausgabe build/simulation"

# separater Massentest mit 1.000 deterministischen Partien
./gradlew :tools:simulation:massentest

# vollständige Zielkonfigurationen (je 10.000 Partien)
./gradlew :tools:simulation:massentestFriedlich10000
./gradlew :tools:simulation:massentestKrieg10000

# Agentenliga und Kotlin-ONNX-Smoke-Test
./gradlew :tools:simulation:liga
./gradlew :tools:simulation:onnxSmoke
```

Die CLI schreibt `episoden.jsonl` und `statistik.json` in den Ausgabeordner.
`--episodes`, `--max-steps` und `--output` bleiben als kompatible englische
Aliase verfügbar.

Die Ausgabe ist Episodenformat 2 als JSONL und kann ohne duplizierte Kotlin-Regeln
mit der Python-Brücke gelesen und trainiert werden. Für einen dauerhaft laufenden
Mehrumgebungsworker steht `./gradlew :tools:simulation:worker` bereit.

```bash
cd tools/ai-python
python -m venv .venv
.venv/bin/pip install -r requirements.txt
.venv/bin/python -m fiat_ai.train build/data/episoden.jsonl \
  --checkpoint build/model/model.pt --epochs 1 --seed 42
.venv/bin/python -m fiat_ai.export_onnx build/model/model.pt \
  --output build/model/spieler-ki-v1.onnx \
  --manifest build/model/manifest.json
```

Die v1-Architektur ist in [`docs/SPIELER_KI_MODELL_V1.md`](docs/SPIELER_KI_MODELL_V1.md)
zusammengefasst. Beobachtung, Aktionsraum, Episoden, Worker und Krieg besitzen
eigene Dokumente unter `docs/`.
