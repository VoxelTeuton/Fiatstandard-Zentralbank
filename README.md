# Fiatstandard

Das Repository enthält eine gemeinsame, ereignisbasierte Spiel-Engine für Android,
einen autoritativen JVM-Server und Headless-Simulationen. Die maßgeblichen
Fachtypen liegen in `core/domain`; Android-, HTTP- und Persistenzdetails liegen
außerhalb des Kerns.

Voraussetzungen sind JDK 17 und für den Android-Build ein eingerichtetes Android
SDK. Der Web-Client benötigt eine aktuelle Node.js-/npm-Installation.

## Eine Partie mit mk3 gründen

Im Hauptmenü **Partie gründen → Auf diesem Gerät** wählen. Drei Menschen sind
voreingestellt. Für ein Solospiel **Gegen Bots** wählen oder mit **Nur Bots**
zuschauen. Name und Bot-Profil lassen sich pro Platz anpassen.

Mit **Weiter** gelangst du zu **Karte und Start**. Hier kannst du die Partie
direkt starten. Die vorgeschlagene Globus-Größe passt zur Spielerzahl.
Unter **Karte ändern → Westeros** stehen die fünf Größen **Kompakt**, **Klein**,
**Mittel**, **Groß** und **Kontinental** zur Wahl. Wähle eine Größe und bestätige
sie mit **Übernehmen**.
Eine selbst ausgewählte Karte bleibt auch bei einer Änderung der Spielerzahl erhalten.
Unter **Startausstattung → Ändern** gibt es je eine Tabelle für Geld, Rohstoffe
und Gebäude. **Für alle** zeigt eine gemeinsame Zeile, **Je Spieler** eine Zeile
pro Platz. Tippe auf einen Wert, um ihn zu ändern. Unter **Wirtschaft → Ändern**
liegen der gemeinsame Inflationswarenkorb und die Einstellungen der Zentralbank.
**Übernehmen** bestätigt die Änderungen, **Abbrechen** verwirft sie.

Für **Partie gründen → Netzwerkpartie** gibst du im ersten Schritt deinen
Spielernamen und dein Passwort ein. Die Kartengröße richtet sich nach dem
Platzlimit. Die Startausstattung gilt für alle. Nach **Lobby öffnen** können
die Mitspieler beitreten. Sobald mindestens drei Spieler dabei und alle bereit
sind, kannst du die Partie in der Lobby starten.

In Runde null platziert jeder seinen Hauptbahnhof und den Startbestand. Ab der
ersten regulären Runde enthält der Zugplan die Fixkosten und alle freien Aktionen.
Du bestätigst den gesamten Zug, sobald alle Bestände gedeckt sind. Beim
lokalen Spielerwechsel wird das Tablet weitergegeben.

**Fortsetzen** öffnet die zuletzt angelegte, ladbare Partie. Unter **Spielstände**
kannst du eine andere Partie auswählen und deine Spielstände verwalten.
Auf dem Brett führt **Mehr → Regelbuch** zum durchsuchbaren Katalog und zur PDF.
Der **Zugplan** zeigt die Änderungen an Geld und Rohstoffen für jeden Schritt.
Unter **Regelbuch → Infrastruktur → Instandhaltung** findest du die Regeln
für die Versorgung. **Bahnhof und Großbahnhof** sowie **Hafen und Großhafen**
teilen sich jeweils eine Seite. Tippe auf das gewünschte Gebäude, um direkt
zum Abschnitt zu springen. Beim Scrollen ist das Gebäude markiert, dessen
Abschnitt gerade mehr Platz auf dem Bildschirm einnimmt.
**Zentralbank** und **Geschäftsbank** stehen direkt unter der Suche. Die
Zentralbank erklärt die Preisberechnung anhand von drei und fünf Runden.
Die Geschäftsbank zeigt, wie Anleihen funktionieren.
Mit **Aktionen → Verarbeitung** siehst du an jedem eigenen Betrieb die
verbleibenden Läufe. Ein Tipp auf die Zutaten plant einen Lauf ein. Beim
Metzger teilen sich Fleisch und Fisch das Kontingent. Für Stahl benötigst
du Eisen und Kohle zusammen. **Auto** plant zu Beginn jedes eigenen Zugs
so viele Läufe wie mit den verfügbaren Zutaten im jeweiligen Bereich möglich.
Jeder Lauf lässt sich im Zugplan einzeln ändern.

Für einen Verarbeitungsbetrieb im Einzugsgebiet eines fremden Bahnhofs oder
Hafens brauchst du einen eigenen Standort im passenden Radius. Bei Überlappung
könnt ihr den Betrieb gemeinsam nutzen. Eine Schiene zum fremden Hauptbahnhof
allein reicht dafür nicht. Eroberte Standorte musst du erst wiederaufbauen.
Eine Geschäftsbank am eigenen, erreichbaren Gleis bietet auch außerhalb der
Radien einen Platz für eine Anleihe mit bis zu zwei Runden Laufzeit.

Im **Baumodus** tippst du auf den Bauort und wählst das Gebäude aus. Es steht
sofort im Bauplan. Aufeinanderfolgende Schienen bilden eine Strecke.
Auf einer Strecke dürfen höchstens zwei Wasser-Land-Kanten direkt aufeinander
folgen. Eine Land-Land-Kante oder eine zulässige Eisenbahnbrücke erlaubt
danach wieder zwei Küstenschienen. Die Seewege bleiben davon unabhängig.

Bei einer **Belagerung** zählen nur Gleise, die zu einem anderen eigenen
oder fremden Bahnhof führen. Ein frei endendes Gleis hilft dem belagerten
Standort nicht. Hat er keine Bahnhofsverbindung, genügt ein feindlicher
Panzer auf einer Kante direkt an der Ecke, auch ohne Gleis.

Wer in Runde 1 einen Bahnhof einschließt, erhält ohne Unterbrechung oder
Plünderung zu Beginn von Runde 5 die Siegesmeldung mit Beute und Friedensangebot.
Große Standorte brauchen fünf volle Runden. Der **Hauptbahnhof** bleibt auch
nach sieben vollen Runden erhalten. Der militärische Sieg über eine Hauptpartei
beendet den Krieg. Sie übernimmt die Anleiheschulden der ganzen Siegerseite.
Ein besiegter oder kapitulierender Alliierter verlässt den Krieg ohne
Reparationen und kann derselben Seite nach 15 Runden erneut beitreten.

Bei einer Materiallücke zeigt **Angebote einholen** auch Teilmengen und passende
Tauschangebote. Nach der Gegenzeichnung siehst du den verbleibenden Bedarf.
Mit **Zukauf** kannst du fehlende Waren über den Außenhandel beschaffen.
Im Zugplan klappt ein Tipp auf den Bauplan seine Vorhaben und Zukäufe auf
oder zu. Du kannst einzelne Schritte entfernen, solange die restlichen
Schritte gültig bleiben. Ein Zukauf bleibt als eigene Zeile erhalten.

In der Ansicht **Wirtschaftlich** siehst du die Einzugsgebiete der Bahnhöfe
und Häfen in Spielerfarbe. Die Tönung wird von ×1 über ×2 bis ×3 kräftiger.
Bei mehreren eigenen Anschlüssen gilt der höchste Faktor. Bei mehreren
Spielern zeigt das Feld die Farben nebeneinander. In der Ansicht **Strategisch**
erkennst du Eisen an blauen Spitzen und Lehm an orangefarbenen Schichten.

In **Militärisch** zeigen durchgezogene Linien die Frachtrouten zwischen
Häfen. **Wirtschaftlich** zeigt zusätzlich die Wege zu Bohrinseln. Ein Tipp
auf einen Hafen hebt alle ein- und ausgehenden Frachtrouten hervor.
Gemeinsame Abschnitte und Gegenverkehr teilen sich eine Linie.

Für einen Panzertransport wählst du eine Landkante am Zielhafen oder dahinter.
Die Gruppe nutzt offene eigene Frachtrouten in der erlaubten Richtung und
verbraucht zusammen **1 Schweröl je Seekante**. Auf Land einschließlich
der ersten Kante am Zielhafen gelten die üblichen Dieselkosten.

Der **Förster** liefert im Wald Stämme. Der **Schreiner** verarbeitet pro
Lauf einen Stamm zu zwei Brettern. Für Gebäude, Aufwertungen und Schienen
brauchst du Bretter. Beim Laden älterer Spielstände zählt jede Einheit
Holz als ein Brett.

Unter **Landwirtschaft** kannst du auf einer Ebene **Ackerbau** betreiben.
Er liefert je Standortfaktor eine Einheit Getreide.
Die **Windmühle** mahlt je Lauf eine Einheit Getreide zu einer Einheit Mehl.
Der **Bäcker** backt daraus ein Brot, das als eine Einheit Nahrung zählt.
Für die Eigenversorgung arbeiten Mühle und Bäcker im selben Einzugsgebiet
automatisch zusammen. Überschüsse kannst du lagern, handeln oder selbst
weiterverarbeiten.

Unter **Bauen → Frachter & Öl** findest du deine Häfen, freie Frachter und
Liegeplätze. Wähle den Heimathafen in der Liste oder direkt auf der Karte.
Mit **Frachter bauen** planst du für zwei Stahl ein Schiff. Du kannst es
noch im selben Bauplan einsetzen.

- **Seeweg** – Wähle am Heimathafen **Frachter einsetzen** und dann einen
  zweiten eigenen Hafen über **Ziele** oder auf der Karte.
- **Hafen über See** – Tippe nach **Frachter einsetzen** auf eine erreichbare
  freie Küstenecke. Du bezahlst den Hafenbau und brauchst dort keine Schiene.
- **Bohrinsel** – Wähle unter **Frachter & Öl → Bohrinseln** ein freies
  Wasserölvorkommen. Die Karte springt zum Bauplatz. Tippe auf **Bohrinsel**.
  Der Bau kostet drei Bretter und zwei Ziegel. Globus und Amerika haben in
  neuen Partien ebenfalls Wasseröl. Bestehende Spielstände behalten ihre Vorkommen.
- **Ölabholung** – Wähle am Heimathafen **Frachter einsetzen → Ziele →
  Bohrinseln** und die eigene Bohrinsel. Alternativ kannst du direkt an der Bohrinsel einen Hafen
  für den **Ölauftrag** wählen. Die Abholung beginnt im nächsten eigenen Zug.

Übernimm den Bauplan in den Zugplan. Seewege und Ölaufträge teilen sich die
Liegeplätze. Ein Hafen bietet einen Platz, ein Großhafen zwei. Ab dem
Folgezug braucht ein Hafen je **1 Nahrung, Kohle und Schweröl**, ein Großhafen je **2**.
Bahnhof, Großbahnhof und Hauptbahnhof brauchen je **1, 2 bzw. 3 Nahrung und Kohle**.
Unter **Vorräte** siehst du die voraussichtlichen Fehlmengen je Rohstoff für den nächsten Zug.

Tippe im Baumodus eine bestehende Schiene an und wähle **Abriss**. Für eine intakte
Schiene erhältst du 60 % des aktuellen Marktwerts von Brett und Stahl in Mark.
Fehlt ein Marktpreis, zeigt die Vorschau eine Erstattung von null an.

Im WLAN-Spiel findest du **Bohrinsel**, **Ölauftrag einrichten** und
**Seeweg einrichten** unter **Marktplatz → Gebäude wählen**, sobald der
Host die jeweilige Aktion anbietet. Einen Seeweg kannst du an beiden Häfen
auswählen.

Für **Import und Export** brauchst du im gewählten Bereich mindestens einen
freien, versorgten Seehafen. Setzt du unter **Fixkosten** die Instandhaltung
aus, entfallen seine Hafenpunkte. Ein Hafen zählt einen Punkt, ein Großhafen
zwei. Je mehr Punkte du hast, desto geringer sind der Aufschlag beim Import
und der Abschlag beim Export.

Über **Handel → Inlandsbilanz** erreichst du den Marktplatz. **Angebote einholen**
zeigt offene Angebote für den Rohstoff und die von jedem Bot akzeptierten Mengen
für Kauf oder Verkauf. Zur Auswahl stehen die Wunschmenge, ein Stück und die
größte handelbare Menge, soweit möglich. Die Auswahl übernimmt Menge und Gesamtpreis
in den Entwurf. Ein Bot antwortet direkt auf deine Anfrage.
Du kannst einen Gegenvorschlag
prüfen und unterschreiben, ändern oder ablehnen. Mit **Später** lässt du einen
Bot weiterspielen und kannst den Vertrag über **Bots** erneut öffnen. Vor
Zugende wirst du einmal erinnert. Direkte Bot-Angebote verfallen mit dem
Zug des Bots, öffentliche Angebote erst am Rundenende.

Unter **Handel → Handelsurkunden** kannst du nach Art, Rohstoff und Runde
filtern. Beim Tausch zählen beide Warenkörbe. Jeder Import und Export hat
einen eigenen Beleg zum tatsächlichen Gesamtpreis. Änderbare Geschäfte sind
mit **Im Zugplan** gekennzeichnet. Bei älteren Spielständen werden die
Einzelbelege aus den vorhandenen Handelsereignissen rekonstruiert.

Bei Bot-Angeboten zählt der auf Cent gerundete Stückpreis. Im Außenhandel
zählt die Gesamtmenge je Rohstoff im Zugplan, getrennt nach Import und Export.
Die **Anzahlbilanz** zeigt die Mengen je Runde, die **Preisbilanz** die bisher
geflossenen Mark je Rohstoff.

Die Diagramme vergleichen alle Spieler. Unter **Eigenkapital** siehst du den
Marktwert und den aktuellen Gebäudebestand. Unter **Fremdkapital** kannst du
die Sondervermögen aller Anleihen oder nur die bei Banken bzw. Mitspielern
anzeigen. Die an die Zentralbank geflossenen Zinsen findest du unter
**Währungspolitik**.

Die **Preisinflation** bestimmt den Leitzins. Die Zentralbank
gewichtet die prozentuale Preisänderung jedes Rohstoffs
in jeder Runde mit dessen Menge im festen Warenkorb. Sie teilt die Summe
der Produkte durch die Summe der Gewichte aller verfügbaren Vergleiche.
Unter **Wirtschaft → Zentralbank** stellst du bei der Gründung die Zahl
der Runden ein. Voreingestellt sind fünf. Nach drei Runden zählen alle
Vergleiche aus diesen drei Runden. Fehlt ein Preis, entfällt nur der
betroffene Vergleich. Unter **Währungspolitik**
kannst du mit **Warenkorb · Rundenänderung** auch einzelne Preissprünge
und die Zwischenstände der laufenden Runde sehen.

Unter **Fremdkapital → Angebote einholen** siehst du die Kaufpreise und
Rundenzinsen aller interessierten Bots für deine neue Anleihe und für jedes
weiterverkäufliche Papier in deinem Besitz. Für eine neue Ausgabe kannst
du Wunschbetrag und Laufzeit ändern. Ein leeres Betragsfeld zeigt das
Höchstgebot jedes Bots. Bei neuen Anleihen bestimmt jeder Bot seinen Zins
aus Leitzins, Laufzeit, tatsächlichem Kaufbetrag und deiner Bonität. Im
Angebot siehst du die einzelnen Aufschläge in Prozentpunkten. Mehr freies
Geld und ein höherer Marktwert verbessern die Konditionen. Offene Schulden
und ein kürzlicher Schuldenstrich erhöhen den Zins. Beim Weiterverkauf
bleibt der vereinbarte Zins erhalten.
Die Angebote sind Alternativen. Erst deine Unterschrift übernimmt einen
Vertrag in den Zugplan und verringert das verfügbare Geld des Käufers.

Die Debug-Variante für Tabletproben wird mit
`./gradlew :apps:android:assembleDebug -Pgeraetetest=true` gebaut. Sie heißt wie die reguläre App
**Fiatstandard**, hat die eigene Paketkennung `de.teutonstudio.zentralbank.mk3test`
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
erhalten dieselben Ressourcen, einen Hauptbahnhof, neun Schienen und fünf
frei wählbare Wirtschaftsregionen für Runde 0. Der Seed wird mit dem Spielstand
gespeichert. Die manuelle Einrichtung öffnet sich über „Partie gründen“.

Bei der Android-Spielanlage können Plätze als Mensch oder Bot eingerichtet werden.
Drei bis sieben Spieler; auch ausschließlich Bots mit der Einstellung
„Nur Bots (Zuschauen)“. Bot-Profile: vorsichtig,
wirtschaftsorientiert und aggressiv. Im Spiel zeigt die Bot-Leiste den Fortschritt
und bietet Pause/Fortsetzen sowie Antworten auf Bot-Handelsangebote an.

Pausiert ein Bot im regulären Einzelzug, kannst du über **Bots → Zugplan öffnen**
freie Schritte bearbeiten und mit **Abschluss prüfen → Zug beenden** den Zug
selbst abschließen. Verträge im Zugplan lassen sich mit einem von beiden
Parteien unterschriebenen Rückabwicklungsvertrag aufheben. Danach spielen
die Bots automatisch weiter. Mit **Bots → Fortsetzen** überlässt du dem Bot
auch den laufenden Zug.

Regeln und technische Details: [Bot-Mitspieler](docs/BOT_SPIELER.md),
[Artikelabgleich](docs/REGELWERK_ABGLEICH.md). Mit Regelversion `4.2.0-mk2`
sperren offene Waffenstillstandsangebote den laufenden Zug bis zur Annahme,
Ablehnung oder Rücknahme. Partien aus `4.1.0-mk2` können fortgesetzt werden.
Ältere, inkompatible Spielstände bleiben in der Übersicht mit Versionshinweis sichtbar.

## Zugplanung

Ab Regelversion `5.2.0-mk3` gibt es nach Runde 0 einen Zug pro Spieler.
Unter **Fixkosten** ist jeder Bahnhof und Hafen automatisch eingeplant.
Entfernst du den Haken einer Standortzeile, entfallen für diesen Zug der
Bedarf, die Abbauerträge und die Verarbeitung am Standort. Die Einträge
bleiben ausgegraut und zählen weder in der Vorschau noch beim Abschluss.
Eigenversorgung und freie Produktion teilen sich das Kontingent eines
Felds. Mehrere automatische Läufe sind möglich, soweit das Kontingent reicht.

Auch freie Schritte kannst du einzeln abwählen. Die Filter **Alles**,
**Geplant** und **Ungeplant** zeigen alle Einträge, die aktiven oder nur
die ausgegrauten. **Gruppieren** ordnet die Anzeige nach Zone, Aktivität
oder Rohstoffen. Die Ausführungsreihenfolge bleibt erhalten. Setzt du den Bau
einer Verbindung aus, rechnet der Zugplan die getrennten Bereiche wieder
einzeln ab. Fällige Zahlungen bleiben verbindlich.

Getrennte Bereiche planen mit eigenen Rohstoffen und einem gemeinsamen
Geldkonto. Geplante Verbindungen führen ihre Bestände sofort zusammen.
Der Abschluss prüft alle Bereiche, Reservierungen und Lagerplätze und bucht
den Zug in einem Schritt. Zwischenzeitliche Fehlbeträge sind erlaubt.

## Lagerwirtschaft und Kartenorientierung

Neue Partien mit Regelversion `4.3.0-mk2` beginnen mit 80 Lagerplätzen am
Hauptbahnhof. Ein gebautes Lager fasst 40 weitere Einheiten beliebiger
Rohstoffe. Im Zugplan können Spieler Lager bauen oder
Überschüsse exportieren. Fehlt für einen Überschuss eine Exportmöglichkeit,
können sie ihn entsorgen. Im Zugplan zeigt der Verlagerungsbericht die Route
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
