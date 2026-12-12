# UI-Lasttests und verbleibende Abdeckung

Stand: 13. November 2026. Das Gesamtziel ist **noch nicht nachgewiesen**.
Der letzte vollständige Gerätelauf auf dem SM-X920 besteht mit **94 von 94
Instrumentierungstests**, ohne Fehler oder übersprungene Tests (266,6 s).
Verwendet wurde die isolierte, nicht debuggable `lasttest`-App mit
Release-Einstellungen. Zum damaligen Stand bestanden 600 JVM-/Server-Tests und die
Architekturprüfung. Die folgende Runde-0-Korrektur ist im letzten Abschnitt
gesondert dokumentiert. Die früher nur gebauten Erweiterungen sind nun im
aktuellen Gesamtumfang ausgeführt; die historischen Abschnitte unten bleiben
als Verlauf erhalten.

Ein auf 64 Umrisse begrenzter Formcache reduziert die isolierte Zeichenzeit
von 20.000 hohen, gepunkteten Säulen im direkten Vergleich um ungefähr den
Faktor neun. Raster und Marker bleiben identisch. Der vollständige
Emissions-UI-Fall mit 20.000 positiv verzinsten Anleihen erreicht p95 17,8 ms.
Mehrere Ansichten überschreiten weiterhin das 120-Hz-Budget von 8,33 ms;
ein allgemeiner Flüssigkeitsnachweis bleibt offen. Die aktuellen Einzelwerte,
verworfenen Versuche und Vergleichsgrenzen stehen in den letzten Abschnitten.

## Reproduzieren

```sh
./gradlew :apps:android:testDebugUnitTest :apps:android:connectedDebugAndroidTest -PuiLasttest=true -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true --offline
# Nur Spielstand-Lasttests einschließlich FrameMetrics:
./gradlew :apps:android:connectedDebugAndroidTest -PuiLasttest=true -Pandroid.testInstrumentationRunnerArguments.class=de.teutonstudio.zentralbank.leistung.SpielstandLastTest --offline
```

`uiLasttest=true` installiert die App unter `de.teutonstudio.zentralbank.uitest`.
Damit wird eine bereits installierte, anders signierte App nicht ersetzt.
Die Testdaten werden im Test erzeugt. Die Löschprüfung bricht den Dialog ab.

`UI_LASTTEST` in Logcat enthält Öffnungs-/Interaktionszeiten sowie Bildanzahl,
p95, Maximum, Anzahl der Bilder über dem Budget der aktuellen Displayfrequenz
und verlorene FrameMetrics-Berichte. Scrollmessungen verwenden in Echtzeit
ausgeführte Android-Systemgesten; gebündelte Compose-Testgesten sind für diese
Messung ungeeignet. Die Öffnungs-/Interaktionszeiten enthalten
Teststeuerung und Synchronisation. Bildzeiten stammen aus der Activity.
Die ersten Vergleichsläufe verwendeten ein vereinfachtes Material-Theme. Die
Lasttestklassen verwenden inzwischen das tatsächliche `CZBOracleRechnerTheme`
im hellen Modus einschließlich Vico-Farben. Zahlen unterschiedlicher Themes
sind keine belastbare Beschleunigungsquote.
Die Debug-Variante ist zur Fehlersuche geeignet; abschließende Performancewerte
brauchen zusätzlich einen Build ohne Debug-Overhead und wiederholte Messungen.

Die Scrollmessmethode wurde am 13. November nochmals korrigiert. Frühere
Scrollwerte in diesem Dokument, einschließlich der Läufe mit 31, 35 und 39
Tests, stammen aus einer während der Systemgesten nicht fortgeschriebenen
Compose-Testuhr. Sie bleiben als Diagnosehistorie erhalten, sind aber kein
belastbarer Nachweis für Produkt-Ruckler und nicht direkt mit den neuen
Scrollwerten vergleichbar. Öffnungszeiten sind davon getrennte Messungen.

## Bisherige Nachweise

- SM-X920, Android 16: 58 vorhandene und neue Instrumentierungstests erfolgreich (vollständiger Lauf einschließlich großer nativer 3D-Interaktion, Materialrevisionen, Objektdetails, Display-Lebenszyklus, Kartenbibliothek, Geländeänderungen, 64 Events und tatsächlicher Übernahme von 1.001 Planschritten).
  Der aktuelle vollständige Lauf verwendet den nicht debuggable Buildtyp `lasttest` mit Release-Einstellungen; der vorherige Debug-Gesamtlauf umfasste 52 Tests.
  Darunter Spielanlage, Kartenwahl, Regelwerk, Rohstoffgrafik, Kartenablage,
  3D-Smoke-/Modelltests und die zwei neuen Spielstand-Lasttests.
- Spiel laden/verwalten: 10.000 Spielstände mit je sieben Spielern.
  Letzten Eintrag erreichen, auswählen, Laden-Callback, Löschdialog abbrechen,
  Rücksprung zum ersten Eintrag geprüft. Keine Kürzung der Liste.
- Erster gemessener Lauf: Öffnen 100,5 ms; Sprung zum letzten Eintrag einschließlich
  Auswahl/Weiter 217,5 ms. Einzelmessung mit Teststeuerung, kein FPS-Nachweis.
- Scrollmessung mit Echtzeit-Systemgesten: 56 Bilder, p95 20,0 ms,
  Maximum 260,3 ms, sechs Bilder über dem bei 120 Hz gemeldeten Budget von
  8,33 ms, keine verlorenen Berichte. Damit ist flüssiges Scrollen noch nicht
  nachgewiesen. Warm-up, wiederholte Läufe und ein Build ohne Debug-Overhead
  müssen die Ausreißer eingrenzen. Zugehöriges Öffnen: 93,0 ms.
- Finanzverlauf: sieben Spieler, 10.000 Anleihen, 100 Runden. Jede Schulden- und
  Bankschuldensumme gegen die frühere Berechnung geprüft. JVM-Einzelmessung:
  Referenz für eine Runde 114,8 ms; neue Berechnung für 100 Runden 238,6 ms.
  Keine belastbare Beschleunigungsquote wegen unterschiedlicher Aufwärmung.
- Android-Unit-Tests erfolgreich; die obigen Finanzwerte stehen im XML-Bericht
  von `SpielerFinanzverlaufTest` unter `apps/android/build/test-results/`.

## Abdeckungsmatrix für die Fortsetzung

| Bereich | Vorhandener Nachweis | Noch erforderlich |
|---|---|---|
| Startmenü / neue lokale Partie / Bots | Funktionstests Spielanlage | Navigation, Eingaben, Profilwechsel und Seitenwechsel mit Bildzeiten |
| Spielstände laden/verwalten | 10.000 Einträge, Gerätefunktionstest | Wiederholte Öffnungs- und Scrollmessungen, Regression gegen Ausgangsstand |
| Lebensräume / Kartenvorlagen / Editor | 10.000 Einträge, 1.000 Dateien, Karte mit 6.144 Landfeldern: Auswahl, Vorschau, Editor, Umbenennen und Geländeänderung, Undo/Redo, Verschieben/Zoom/Zentrieren, Speichern, exaktes Neuladen, Löschabbruch und Draufsicht-Bildzeiten | Größte Vorlagen mit voller Objektbelegung, Referenzbilder/Vorkommen unter Last, native 3D-Bildzeiten und Release-Messungen |
| Spielerübersicht / Saldo / Ablauf | 1.000 Runden / 30.000 Buchungen, Spielerwechsel, 5.700 Ablaufzeilen, letzter Eintrag, Rundenein-/ausklappen, Partner-/Rohstofffilter und gefilterter kumulativer Saldo auf Gerät | Öffnungs-/Bildzeitspitzen, lange Konflikt-/Anleihenverläufe, weitere Schrift-/Displaygrößen und Diagrammgesten |
| Anleihenregister / Ablauf / Emission | 2.000 Anleihen auf Gerät: letzte Karte, Ablaufdialog, Emissionscallback, Laufzeitfilter; 2.000 Zinsrunden im Ablauf einschließlich Emission, Tilgung, Klappzustand und Buchungssatz; Handelsverläufe mit 6.000 Buchungen im Unit-Test | Öffnungs-/Bildzeitspitzen, reale Emission in der Engine, Relevanz-/Spielerfilter, Chart-Tabs |
| Markt / Preisindex / Warenkorb | 1.000 Runden/30.000 Buchungen auf Gerät; Preis-/Innenbilanz, Mark/Stück, Spielerwahl, tatsächliche Warenkorbänderung mit allen 1.000 neu berechneten Kurvenwerten, Abbruch und Baukatalog-Callback | Öffnen weiter beschleunigen, echte Spiellast/Release-Messungen, weitere Diagrammgesten und wiederholte Bildmessungen |
| Außenhandel / Hafenpreise | 1.000 Runden/30.000 Buchungen auf Gerät; Preis-/Stückwechsel, Hafenwechsel und Preiswahl-Callback | Alle Hafentarife, Handelsausführung, Diagrammzoom und wiederholte Bildmessungen |
| Aktionen / Handel / Finanzierung / Prozug | Gerät: 2.000 Anleihen für Emission, Verkauf und Rückkauf mit exakten Vertragscallbacks; Rohstoffhandel mit 30.000 Buchungen; sieben Passwortfelder; Prozug mit 500 Erträgen/1.000 Zahlungen und Varianten-/Rettungsaktionen | Große Aktionsräume, übrige Dialogpfade, echte Ausführung/Planübernahme statt nur Callbacks, Bildzeiten während Eingaben und Bestätigungen |
| Event-Arbeitsbereich / Phasenplanung | Gerät: 64 Events, Handels-/Finanzierungseingaben über Editorwechsel hinweg; Verwerfen/Behalten, Minimieren und geschützte Phase; 1.000 Planschritte/Konflikte, 2.000 Alternativen; tatsächliche Übernahme von 1.001 Schritten über Host und Anwendung mit exakten Beständen | Einigungen, übrige Auswahl-/Karteneditoren, komplette Navigation/ViewModel-/WLAN-Strecke, Bildzeiten und Release-Messungen |
| Laufende Bot-Partie / Pause / Fortsetzen | Bot-Fachtests; 6.000 Angebotsantworten mit echten Engine-Transaktionen und Bot-Reaktionen, Pause/Fortsetzen, JSON-Wiederaufnahme, dunklem Theme und 200 % Schrift | Vollständige Navigation/ViewModel-/Speicherstrecke mit großer Historie und 3D, Bot-Phasenwechsel und längere Bildzeitmessungen |
| Spielbrett / Bau / Krieg / Kartenplanung | 3D-Smoke-/Modelltests; 6.144 Geländefelder plus 1.024 Objekte mit Echtzeit-Kameragesten, Zoom/Neigung, Zentrieren, erneutem Feldtreffer und nativer SurfaceFlinger-Messung; sichtbare Besitzerdetails bei 31 Metadatenrevisionen, letzter Eintrag; 1.000 Detailkarten mit Truppenwahl und Aktionscallbacks | Flüssige native Bildrate, größte tatsächlich mögliche Spielbelegung, echte Ausführung der Bauwerkaktionen und alle Bau-/Konfliktdialoge |
| WLAN erstellen / beitreten / HUD | Netzwerk-Fachtests; JVM: echter HTTP-Host mit zwei Clients, 50.000 Ereignissen, je 64 privaten UI-Events und privater Planvorschau; vollständige Beobachtung mit 600 Anlagen/1.000 Schienen einschließlich Erreichbarkeit, Kontrolle und JSON-Rundlauf; großer Kartenstand über zwei echte HTTP-Clients und WLAN-Laufzeit mit Revisionswechsel | Zwei reale Geräte, große Kartenbeobachtungen und Pläne, alle HUD-Dialoge und Bildzeiten |
| Regelwerk / PDF | Gerätefunktionstests für Navigation und Zustandserhalt | Öffnen, Blättern, Zoom und Querverweise unter paralleler Spiellast |
| Persistenz / Wiederaufnahme | Adapter-Unit-Tests; Bot-Sitzung mit 1.030 Angeboten als JSON; neuer vollständiger Navigationslauf mit 50.000 Ereignissen, 30 Bot-Reaktionen, 1.000 Wirtschaftsrunden/30.000 Buchungen, Room, Beenden und Wiederladen | Abschließender Gesamtlauf nach Sicherungs-Snapshot-Änderung, große Unicode-Cursor-Regression auf Android und weitere Speicher-/Passwort-/WLAN-Pfade |

## Konkrete weitere Engpässe aus der Quellprüfung

1. Behoben: `SpielAblauf` schreibt je Runde den letzten autoritativen Stand fort.
   `SpielSitzung.rundenZustaende()` spielt die Historie nicht mehr erneut ab.
   50.000 Ereignisse und 10.000 wiederholte Abfragen im JVM-Test: 0,58 ms für
   die Abfragen. Alte Snapshots bleiben unverändert. Laden, Undo/Redo, neue
   Verläufe nach Undo und abgelehnte atomare Aktionen werden gegen die frühere
   Rekonstruktion geprüft. Reale Bot-Partien unter UI-Last noch messen.
2. Behoben: `AnleihenRegister` verwendet ein `LazyVerticalGrid` einschließlich
   Header und Emissionskarte. Handelsverläufe werden gemeinsam gruppiert,
   statt für jede Anleihe die gesamte Historie zu kopieren und zu gruppieren.
   2.000 Anleihen mit 6.000 Handelsbuchungen: Darstellung im JVM-Test 4,9 ms;
   voller Bildschirm auf Gerät im kalten Debug-Einzellauf 793 ms. Letzte Karte,
   Ablaufdialog, Emissionscallback und Laufzeitfilter erfolgreich bedient.
   Die Öffnungszeit ist weiterhin zu hoch und kein FPS-Nachweis.
   Die Phasenplanung verwendet ebenfalls Lazy-Listen und gruppiert Konflikte
   einmal statt pro Planschritt. 1.000 Schritte/Konflikte und 2.000 Alternativen
   wurden auf dem Gerät erfolgreich bedient. Ein zusätzlicher Gerätetest bestätigt,
   dass eine geänderte Eingabe nach dem Scrollen zu Alternative 2.000 und zurück
   erhalten bleibt. Der Editor speichert diese Eingaben über Lazy-Recycling hinweg.
3. Finanzverläufe werden in Composables berechnet. Auch nach der algorithmischen
   Verbesserung müssen große Kartenhistorien und Main-Thread-Zeiten geprüft werden.

4. Behoben: Der Handelsregister-Aufbau filterte und gruppierte dieselben Buchungen
   für jede Runde erneut. Ein gemeinsamer Lesestand hält Personen, Rohstoffhandel,
   Emissionen und Anleihenverläufe vor. Beide Änderungswege (Buchung in laufender
   Runde und neue Runde) verwerfen ihn. Ein unabhängiger Unit-Test vergleicht
   den Index mit Direktsuchen und prüft unveränderte frühere Snapshots.
   Gleicher Geräte-Lastfall: 1.000 Runden, sieben Spieler, 30.000 Buchungen;
   Datenaufbau vor Änderung 103.927 ms, danach 969–970 ms (Debug-Einzelmessungen).
5. Behoben: Der Markt fragte die vollständige Bauwerk-Preishistorie pro Bauwerk
   erneut ab. Die Ansicht berechnet einen gemeinsamen Snapshot und verwendet ihn
   bei unveränderten Preisen weiter. Öffnen des vollständigen Markts sank im
   Lastfall von 2.384 ms auf 1.058–1.059 ms. Diese Öffnungszeit bleibt zu hoch;
   weitere Darstellungskosten und ein Build ohne Debug-Overhead sind offen.
6. Unveränderte, normalisierte Warenkörbe lösen keinen Neuaufbau der historischen
   Indexwerte mehr aus. Das ist für die wiederholten Koordinator-UI-Updates
   relevant. Bei tatsächlicher Änderung und ungültigen Mengen bleibt das bisherige
   Verhalten erhalten; Unit-Test prüft Wiederholung, Änderung und Ablehnung.
7. Die Stückdiagrammachse beschriftete jede sichtbare Runde, auch wenn tausend
   Beschriftungen auf den Bildschirm passten. Der Vico-Placer berücksichtigt jetzt
   Textbreite und Zoom; die zugrunde liegenden Runden-/Handelswerte bleiben vollständig.
   Vorherige Scrollmessung im Preis-Modus: Außenhandel p95 24,8 ms, Markt p95
   60,9 ms. Das belegt weiterhin Ruckler; Messungen im Stück-Modus ergänzen den
   Nachweis für die geänderte Achse. Im vollständigen Lauf nach Änderung:
   Außenhandel Stück p95 8,45 ms (58 Bilder, vier über Budget), Markt Stück
   p95 52,45 ms (58 Bilder, zehn über Budget). Außenhandel Preis p95 14,33 ms,
   Markt Preis p95 56,40 ms. Weiterhin Ausreißer; das Gesamtziel ist nicht erfüllt.
   Datenaufbau in diesem bereits aufgewärmten Prozess 631 ms; Außenhandel öffnen
   412 ms, Markt öffnen 856 ms. Vergleichbare kalte Einzelmessungen stehen oben.
   Testbilder werden in der separaten Test-App
   unter `files/markt-stueck-1000.png` und `files/aussenhandel-stueck-1000.png` abgelegt.
   Zum Auslesen den Testlauf mit
   `-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true` starten;
   sonst deinstalliert Gradle die Test-App samt Bildern am Ende.

## Vergleichslauf vor der Markt-Umstellung mit App-Theme

27/27 Geräte-UI-Tests erfolgreich, Android-Unit-Tests und Architekturprüfung
ebenfalls erfolgreich. Die beiden Stückdiagramm-Testbilder wurden ausgelesen
und visuell geprüft: Achsentexte übernehmen die App-Farben und bleiben lesbar.
Hellmodus geprüft; Dunkelmodus und andere Displaygrößen sind weiterhin offen.

| Messung | Ergebnis im vollständigen Lauf |
|---|---:|
| Aufbau 1.000 Runden / 30.000 Handelsbuchungen | 622,7 ms |
| Außenhandel öffnen | 421,2 ms |
| Außenhandel Preis scrollen, p95 | 15,45 ms |
| Außenhandel Stück scrollen, p95 | 8,21 ms |
| Markt öffnen | 859,7 ms |
| Markt Preis scrollen, p95 | 55,25 ms |
| Markt Stück scrollen, p95 | 43,77 ms |

Die Bildmessungen enthalten 58–60 Bilder bei gemeldeten 120 Hz. Auch im
Außenhandel gibt es einzelne Ausreißer; der Markt überschreitet das Bildbudget
deutlich. Nächster Ansatz: Baukatalog und teure Diagramm-/Historiendaten weiter
entkoppeln. Bei einer Lazy-Umstellung müssen Legendenwahl, Diagrammzoom,
Scrollposition und unbestätigte Eingaben erhalten bleiben.

## Markt: Lazy-Raster, Zeichenebene und geteilte Icons

Der Baukatalog verwendet jetzt ein `LazyVerticalGrid`; Kopf und Handelsformular
belegen die volle Breite. Diagrammdaten, Legendenstatus sowie getrennte Zoom-
und Scrollzustände für Linien/Stück liegen außerhalb der wiederverwendeten
Rasterkarten. Ein Gerätetest vergrößert und verschiebt das Diagramm, blendet Holz
aus, scrollt bis zur letzten Karte (Diagrammknoten vollständig entfernt) und
prüft nach Rückkehr dieselben Werte. Dieser Test verwendet bewusst einen
Listenstatus ohne Cachefenster.

Im normalen Markt ist das Vorlade-/Rückhaltefenster auf je eine halbe
Bildschirmhöhe begrenzt. Es reduziert erneuten Aufbau bei kurzen Richtungswechseln.
Die Diagrammfläche besitzt eine eigene Zeichenebene, damit reine vertikale
Bewegung die Grafik wiederverwenden kann. Die Baupreiskarten verwenden einfache
Zeilen statt eines experimentellen Rasters; Mengen, Einzelpreise, Gesamtsumme,
Rohstoffsymbole und Klickaktionen bleiben vorhanden.

Rohstoff- und Bauicons werden in passenden Zweiergrößen geladen und zwischen
Karten geteilt. Der Bitmap-Cache ist auf 16 MiB begrenzt und berücksichtigt
Ressourcen, Konfiguration und Zielgröße. Keine Bitmaps werden beim Verdrängen
recycelt, solange eine Darstellung sie noch verwenden könnte. Gerätetest:
50/60-Pixel-Anfragen teilen dasselbe 64×64-Bild; 100 Pixel liefern 128×128;
Transparenz und 1.000 Wiederholungsabrufe geprüft. Das beseitigt wiederholtes
Laden der 512×512-Quellicons je Rohstoffeinheit.

Die Lazy-Umstellung allein verschlechterte erste Scrollmessungen (Preis-p95
204 ms). Die Zeichenebene senkte p95 auf etwa 13–17 ms; verbleibende Aufbau-
spitzen waren weiterhin groß. Letzter gezielter Lauf mit begrenztem Cachefenster:
Preis-p95 20,64 ms / Maximum 147,14 ms; Stück-p95 8,33 ms / Maximum 126,63 ms.
Alle drei Wirtschafts-Gerätetests bestanden. Diese Werte sind einzelne
Debug-Läufe und **kein Nachweis**, dass der Markt bereits durchgehend flüssig ist.
Weitere Kalt-/Warmläufe, Öffnungszeit und verbleibende Aufbaukosten bleiben offen.

## Vergleichslauf nach der Markt-Umstellung

30/30 Geräte-UI-Tests erfolgreich. Android-Unit-Tests und Architekturprüfung
sind ebenfalls erfolgreich. Das neue Preis-Kartenlayout wurde bei 320 dp Breite,
1,6-facher Schrift und fünfstelligen Einzelpreisen in beiden Themes geprüft;
alle sechs Einzelpreiszeilen und beide Gesamtsummen sind sichtbar. Das
Layoutbild und das Markt-Stückdiagramm wurden visuell kontrolliert.

| Messung im vollständigen Lauf | Ergebnis |
|---|---:|
| Markt öffnen, 1.000 Runden | 799,7 ms |
| Markt Preis scrollen, p95 / Maximum | 9,23 / 113,16 ms |
| Markt Stück scrollen, p95 / Maximum | 10,34 / 119,06 ms |
| Außenhandel Preis scrollen, p95 | 6,90 ms |
| Außenhandel Stück scrollen, p95 | 7,80 ms |

Die Messungen enthalten 60–64 Bilder pro Modus bei gemeldeten 120 Hz. Gegenüber
dem früheren vollständigen Lauf sind die Markt-p95-Werte deutlich niedriger,
aber Öffnungszeit und einzelne Spitzen bleiben zu hoch. Kein Abschluss des
Gesamtziels. Für die Fortsetzung sind außerdem die übrigen Matrixbereiche
weiterhin offen; insbesondere Spieler-/Anleihenabläufe, große Karten,
Aktionsdialoge und reale Bot-/WLAN-Partien unter Last.

## Spielerübersicht und langer Ablauf

Die gemeinsame große Testpartie enthält jetzt auch vollständige Bau- und
Kontrollhistorien aller sieben Spieler über 1.000 Runden. Für Spieler 6 werden
5.700 echte Handelszeilen aus dem Register abgeleitet, keine gekürzte Vorschau.

Ausgangsmessung auf dem Tablet: Spielerübersicht öffnen 1.369 ms, Ablaufdialog
öffnen 11.919 ms. Der Dialog verwendet jetzt eine LazyColumn mit einzelnen
Buchungs-/Zusammenfassungszeilen und einer gemeinsamen horizontalen Scrollfläche.
Das Mindest-Rundenfeld bleibt erreichbar. Identische Texte werden bei der
Spaltenbreitenbestimmung nur einmal gemessen; die Messung übernimmt den
aktuell wirksamen Textstil einschließlich Schriftfamilie und Zeichenabstand.
Eine Geräteprüfung mit TextLayoutResult kontrolliert, dass die Filtertitel
nicht per Ellipsis abgeschnitten werden. Rohstoffsymbole verwenden den
bestehenden kleinen, geteilten Icon-Cache.

Die Geldkurve der Spielerübersicht berechnet nur Geldwerte. Die bisher dabei
zusätzlich ausgeführten Sachwertsuchen und Schuldprojektionen entfallen.
Ein Unit-Test vergleicht Fachwerte und den Legacy-Fallback einschließlich
fortgeschriebener Runden mit der bisherigen vollständigen Finanzberechnung.
Zwischenmessung nach dieser Änderung: Übersicht 756 ms, Dialog 658 ms.

Geräteprüfung: letzte historische Zeile erreichbar; alle Runden ein-/ausklappen;
Filter auf Ausland und Holz; Mindest-Runde 995; exakter kumulativer Saldo gegen
die gefilterten Quelldaten; leeres Ergebnis oberhalb Runde 1.000; Schließen und
Wechsel zu Spieler 0. Das Dialog-Testbild `files/spielerablauf-5700.png` wird
in der beibehaltenen Testinstallation gespeichert und visuell geprüft.
Der Bildzeitmesser kann jetzt gezielt das Compose-Dialogfenster statt der
Activity messen. Erste Dialogmessung: 55 Bilder, p95 6,72 ms, Maximum 647,63 ms,
ein verlorener Bericht. Deshalb ist durchgehend flüssige Darstellung trotz
der wesentlich kürzeren Öffnungszeit weiterhin nicht belegt.

## Aktueller vollständiger Lauf nach Spieler-Optimierung

31/31 Geräte-UI-Tests erfolgreich, einschließlich sämtlicher Filter-/Saldo-
prüfungen im Spielerablauf. Android-Unit-Tests und Architekturprüfung ebenfalls
erfolgreich. Der Dialog wurde nach der korrigierten Schriftmessung erneut
visuell geprüft; beide Filtertitel sind vollständig lesbar.

| Messung, 1.000 Runden / 30.000 Buchungen | Ergebnis |
|---|---:|
| Spielerübersicht öffnen | 592,6 ms |
| Spielerablauf mit 5.700 Zeilen öffnen | 465,6 ms |
| Spielerablauf scrollen, p95 / Maximum | 9,73 / 400,93 ms |
| Dialogbilder / verlorene Berichte | 48 / 0 |

Öffnungszeiten enthalten Teststeuerung und Synchronisation. Einzelne sehr
lange Bilder bleiben offen; die Gesamtzielerfüllung ist nicht bewiesen.
Die übrigen Bereiche der Matrix müssen weiterhin vollständig unter Last
bedient und gemessen werden. Der neue Bildzeitmesser berücksichtigt beim
Dialogtest das tatsächliche Dialogfenster, nicht die verdeckte Activity.

Abschluss erst, wenn alle Zeilen der Matrix mit Lastdaten und realen
Interaktionen geprüft sind und die verbleibenden Engpässe messbar behoben wurden.

## Handels-, Finanzierungs- und Prozugdialoge

Neue Geräteprüfungen verwenden 2.000 Anleihen, sieben Passwortfelder sowie
500 Abbauerträge und 1.000 fällige Zahlungen. Geprüft werden die letzte
Rückkaufoption, Rohstoff- und Anleihehandel mit erhaltenem Preis, falsches und
korrigiertes Passwort sowie Prozugvarianten und Rettungsaktionen mit exakten
Callbacks. Handelsgut- und Finanzierungsauswahl sowie die langen Prozuglisten
verwenden jetzt LazyColumn. Die Menüs haben feste Viewportgrenzen, damit die
intrinsische Größenmessung von DropdownMenu mit der Lazy-Darstellung funktioniert.

Ausgangsmessungen einschließlich Teststeuerung: Finanzierungsauswahl 2.267 ms,
Handelsgutauswahl 1.059 ms, Prozugdialog 1.211 ms. Diese Einzelwerte belegen noch
keine flüssige Darstellung. Die Geräteprüfung scrollt gezielt zu tatsächlichen
Einträgen; ein außerhalb der Liste liegender Index ist kein gültiger Sprung
zum Listenende.

Commit-Prüfung: 34 Geräte-UI-Tests im Gesamtlauf erfolgreich; der zunächst
am ungültigen Scrollindex gescheiterte Prozugtest ist nach der Korrektur im
gezielten Wiederholungslauf ebenfalls erfolgreich. Android-Unit-Tests und
Architekturprüfung erfolgreich. Damit sind alle 35 Tests geprüft, jedoch
nicht in einem einzigen erfolgreichen Gesamtlauf nach der Testkorrektur.

## Erweiterte Aktionsprüfungen und langer Anleiheablauf

Vollständiger Lauf am 13. November: **39/39 Geräte-UI-Tests erfolgreich**,
Android-Unit-Tests und Architekturprüfung ebenfalls erfolgreich. Zusätzliche
Prüfungen decken Emission mit 2.000 bestehenden Anleihen, Nennwertüberlauf,
Nullwerte, den letzten von sieben möglichen Erwerbern und den Verkauf des
letzten Besitzes ab. Für Rohstoffhandel werden 30.000 bestehende Buchungen
verwendet; Menge, Preis, Ausland als Verkäufer und Spieler 6 als Erwerber werden
bis zum exakten Vertragscallback geprüft. Dabei wurde ein Fehler behoben:
Ein Wechsel des Verkäufers setzte zuvor Holz ungewollt auf Nahrung zurück.

Ein weiterer Gerätetest öffnet eine Anleihe mit 2.000 Zinsrunden. Die Tabelle
erzeugt jetzt nur sichtbare Zahlungs-/Zusammenfassungszeilen. Die horizontale
Scrollfläche und die Spaltenbreiten bleiben gemeinsam; identische Zinswerte
werden für die Breitenbestimmung nur einmal formatiert. Geprüft werden
Tilgungsrunde 2001, Emissionsrunde 0, individuelles und globales Ein-/Ausklappen,
Erhalt des Klappzustands nach vollständigem Wegscrollen sowie der
Buchungssatzschalter und die umgekehrte Zahlungsrichtung bei der Emission.
Das gespeicherte Testbild `files/anleiheablauf-2000.png` wurde visuell geprüft.

| Messung auf SM-X920, Debug | Ergebnis |
|---|---:|
| Anleiheablauf mit 2.000 Zinsrunden öffnen, vorher | 5.645,7 ms |
| Öffnen nach Virtualisierung, gezielter Lauf / vollständiger Lauf | 598,7 / 754,2 ms |
| Scrollen im vollständigen Lauf, p95 / Maximum | 7,45 / 631,73 ms |
| Dialogbilder / verlorene Berichte | 50 / 0 |
| Finanzierungsauswahl mit 2.000 Anleihen öffnen | 125,0 ms |
| Handelsgutauswahl mit 2.000 Anleihen öffnen | 124,3 ms |
| Rohstoffhandelsdialog mit 30.000 Buchungen öffnen | 195,1 ms |
| Prozug mit 500 Erträgen / 1.000 Zahlungen öffnen | 120,6 ms |

Öffnungszeiten enthalten Teststeuerung und Synchronisation und sind
Einzelmessungen. Trotz deutlich kürzerer Öffnung sind die langen Einzelbilder
weiterhin offen. Der Bildzeitmesser protokolliert deshalb zusätzlich die
Phasen des langsamsten Bilds (Warten, Eingabe, Animation, Layout, Zeichnen,
Synchronisation, Renderbefehle und Swap) sowie das Android-Flag für das erste
Bild. Es werden keine langsamen Bilder aus der Auswertung entfernt.

Gezielter Wiederholungslauf mit der erweiterten Messung ebenfalls erfolgreich:
Öffnen 778,5 ms; 47 Bilder, p95 7,31 ms, Maximum 630,76 ms und ein verlorener
Bericht. Das langsamste Bild ist laut Android kein erstes Bild. Davon entfallen
619,74 ms auf `UNKNOWN_DELAY_DURATION`, 0,07 ms auf Layout und 4,24 ms auf
Zeichnen. Diese Aufschlüsselung beweist die Ursache der Verzögerung noch nicht;
als nächster Schritt sind Main-Thread-/Scheduling-Traces für Öffnen und erste
Scrollgeste sinnvoll. Eine weitere Reduktion der sichtbaren Tabellenzeilen
wäre durch diese Messung nicht begründet.

## Korrigierte Gestenzeit und gebündelte Textmessung

Die optionale Diagnose `-Pandroid.testInstrumentationRunnerArguments.uiThreadProfil=true`
schreibt bei `AnleiheAblaufLastTest` Stichproben des UI-Thread-Stacks in
`files/ui-profil-anleihe-oeffnen.txt` und `files/ui-profil-anleihe-scrollen.txt`.
Die Profilierung beeinflusst Laufzeiten und wird für normale Messungen nicht
aktiviert. Beim Öffnen lagen 59 von 150 Stichproben in der Textmessung. Der
gemeinsame Spaltenbreitenhelfer misst jetzt bis zu 128 verschiedene Texte pro
Absatzlayout ohne Zeilenumbruch innerhalb eines Texts. Es wird weiterhin die
breiteste Zeile verwendet; keine historische Zeile wird entfernt.
Der Gerätetest vergleicht Zahlen 0–2001 und gemischte Empfänger-/Betragstexte
mit Einzelmessungen in drei Schriftfamilien, Schriftfaktor 1,6 und zusätzlichem
Zeichenabstand. Abweichung höchstens ein Pixel; leere Spalten behalten ihren
Innenabstand.

Die bisherigen Systemgesten liefen auf dem Instrumentierungsthread, während
die kontrollierte Compose-Testuhr nicht weiterlief. Nachfolgendes
`waitForIdle` arbeitete UI-Änderungen gesammelt ab. Der neue Treiber führt die
Systemgesten auf einem separaten Thread aus und treibt die Testuhr währenddessen
pro echtem 16-ms-Intervall um ein Bild weiter. Ein eigener Gerätetest kontrolliert
mindestens vier unterschiedliche Listenpositionen noch während der Eingaben.
Vor dem Testabbau werden auslaufende Animationen abgeschlossen. Im Debug-Lauf
ist damit keine Aussage über native 120-Hz-Animationen oder Release-FPS möglich.

Bildberichte werden auf einem eigenen HandlerThread statt dem UI-Thread
verarbeitet. Auf dem SM-X920 kamen je Vsync zwei Berichte an. Die Auswertung
behält je `INTENDED_VSYNC_TIMESTAMP` die längste gemeldete Dauer und nennt sowohl
die Zahl der Zeitpunkte (`bilder`) als auch der Berichte (`berichte`). Dadurch
bleibt jedes Maximum erhalten, ohne einzelne Zeitpunkte mehrfach zu gewichten.
Der Zeitbezug des langsamsten Bilds zum Messbeginn und seine Vsync-Verspätung
werden ebenfalls protokolliert. Alte und neue Scrollwerte sind wegen der
geänderten Testuhr und Berichtsauswertung nicht direkt vergleichbar.

Vollständiger Abschlusslauf dieser Änderungen: **41/41 Geräte-UI-Tests**,
Android-Unit-Tests und Architekturprüfung erfolgreich. Die Tabellenansicht
wurde nach der geänderten Spaltenmessung erneut visuell geprüft.

| Scrollbereich im korrigierten Debug-Lauf | Bildzeitpunkte / Berichte | p95 / Maximum | verlorene Berichte |
|---|---:|---:|---:|
| Anleiheablauf, 2.000 Zinsrunden | 269 / 538 | 11,50 / 21,19 ms | 0 |
| Spielerablauf, 5.700 Buchungen | 277 / 554 | 9,50 / 16,58 ms | 0 |
| Spiel laden, 10.000 Spielstände | 221 / 442 | 9,22 / 13,03 ms | 0 |
| Außenhandel Preis, 1.000 Runden | 327 / 654 | 7,94 / 42,68 ms | 0 |
| Außenhandel Stück, 1.000 Runden | 330 / 660 | 8,39 / 11,48 ms | 0 |
| Markt Preis, 1.000 Runden | 214 / 428 | 13,37 / 26,07 ms | 0 |
| Markt Stück, 1.000 Runden | 206 / 412 | 11,66 / 21,31 ms | 0 |

Öffnen im selben Lauf: Anleiheablauf 479,3 ms, Spielerablauf 360,2 ms,
Spielerübersicht 502,7 ms, Markt 760,7 ms und Spiel laden 50,2 ms.
Die früheren 600-ms-Spitzen der Ablauf-Scrollmessung treten im korrigierten
Lauf nicht auf. Damit ist keine entsprechende Produktbeschleunigung um
600 ms belegt: Hier wurde der Testablauf korrigiert. Die gebündelte Textmessung
ist eine davon unabhängige Optimierung der tatsächlichen Öffnungsarbeit.

Weiter offen sind insbesondere die Marktöffnung, das 42,68-ms-Einzelbild im
Außenhandel (35,25 ms davon Zeichnen), Messungen ohne kontrollierte Testuhr
in einem Build ohne Debug-Overhead sowie die übrigen Bereiche der Matrix.
Das Gesamtziel ist weiterhin nicht nachgewiesen.

## Tatsächliche Warenkorbänderung und dichte Preiskurven

`WarenkorbLastTest` erzeugt eine eigene Partie mit 1.000 Runden und 30.000
Buchungen. Über den echten Dialog werden Nahrung entfernt, Holz auf drei
Einheiten erhöht und der letzte Rohstoff geändert. Der Speichercallback
aktualisiert das Spielmodell und die Marktansicht. Alle 1.000 neuen Werte der
Warenkorbkurve werden gegen die Einzelpreise verglichen. Die Kurve des festen
Preisinflationskorbs bleibt unverändert. Erneutes Öffnen, die deaktivierte
Entnahme bei Menge null sowie Ändern/Abbrechen werden ebenfalls geprüft.
Der gemeinsame große Markt-Testdatensatz bleibt unverändert.

Die bisher beim Ändern erneut aufgebaute private Inflationspreisliste wurde
nirgends gelesen. Sie wurde deshalb einschließlich ihrer Konstruktion und
Aktualisierung bei neuen Handels-/Rundendaten entfernt. Die tatsächlich
verwendete Inflationsberechnung greift weiterhin auf den festen Referenzkorb
und die Marktpreise zu. Ein zusätzlicher Unit-Test ändert den Vergleichskorb,
fügt einen neuen Holzhandel hinzu und prüft danach den unveränderten korrekten
Leitzinsanstieg beim Rundenwechsel. Im gezielten Gerätevergleich sank die
Warenkorb-Modelländerung von 39,74 auf 0,03 ms; Speichern einschließlich
Diagrammaktualisierung von 543,7 auf 423,0 ms. Einzelwerte mit Teststeuerung.

Das optionale Profil der Marktöffnung zeigte 84 von 253 Stichproben im Zeichnen
der Linien, davon 36 direkt im nativen `drawPath`. Der gemeinsame
Linieninterpolator verbindet deshalb sehr dicht liegende Punkte (höchstens
2 dp Abstand in der tatsächlich gezeichneten Ansicht) geradlinig. Alle Punkte
bleiben im Pfad. Sobald durch Zoom größere Abstände entstehen, verwendet er
wieder die bisherige kubische Kurve. Ein nativer Pfadtest prüft alle 2.000
wechselnden Eckpunkte, beide horizontalen Richtungen, einen leeren Ausschnitt
und die exakte Übereinstimmung mit der bisherigen Kurve im gezoomten Ausschnitt.
Eine Kürzung der Daten oder Beschränkung auf die letzten Runden findet nicht statt.

Die zusätzliche Prüfung der Preiskurven vergrößert und verschiebt das Diagramm,
scrollt es vollständig aus der Lazy-Liste und kontrolliert nach Rückkehr Zoom,
Scrollposition und alle 1.000 Korbwerte. Testbilder vor und nach dem Zoom werden
als `files/markt-preise-1000.png` und `files/markt-preise-zoom-1000.png` gespeichert.
Bei der Sichtprüfung fiel eine bisher falsche Rundenskala auf: Vollrunden wurden
weiter durch die Spielerzahl geteilt. Bei sieben Spielern erschien das Ende
der 1.000-Runden-Historie deshalb bei etwa 142. Die gemeinsame Rundenskala
beschriftet jetzt Vollrunden direkt und verwendet weiterhin den adaptiven
Vico-Placer. Ein Unit-Test prüft den tatsächlich verwendeten Formatter für
Runden 0, 7, 999 und 2001. Die getrennten Datenmodelle echter Subrunden bleiben
unverändert.

Vollständiger Lauf nach der Achsenkorrektur: **44/44 Geräte-UI-Tests**,
Android-Unit-Tests und Architekturprüfung erfolgreich. Die Marktansicht wurde
vor/nach Zoom und nach der Rundenskalenkorrektur visuell geprüft; die
1.000-Runden-Historie zeigt nun die Skala bis etwa 999 statt etwa 142.

| Letzter vollständiger Debug-Lauf auf SM-X920 | Ergebnis |
|---|---:|
| Markt öffnen, 1.000 Runden / 30.000 Buchungen | 458,2 ms |
| Warenkorb-Modelländerung | 0,08 ms |
| Warenkorb speichern einschließlich Chartaktualisierung | 379,7 ms |
| Markt Preis scrollen, p95 / Maximum | 12,82 / 37,26 ms |
| Markt Stück scrollen, p95 / Maximum | 13,13 / 25,96 ms |
| Außenhandel Preis scrollen, p95 / Maximum | 7,90 / 36,45 ms |
| Verlorene Bildberichte in diesen Messungen | 0 |

Der vorherige vollständige Lauf ohne diese Marktänderungen maß 760,7 ms für die
Marktöffnung. Weitere neue Läufe lagen bei 439,5 und 584,7 ms; das sind
Einzelmessungen mit Debug- und Teststeuerungsaufwand. Eine durchgehend flüssige
Darstellung ist weiterhin nicht belegt, insbesondere bleiben einzelne Bilder
über dem Displaybudget und die Messung in einem Build ohne Debug-Overhead offen.
Die übrigen Bereiche der Abdeckungsmatrix bleiben Teil des unveränderten Ziels.

## Event-Arbeitsbereich und tatsächlicher Phasenabschluss

Die Event-Leiste wird jetzt als LazyRow mit stabilen Event-IDs aufgebaut.
24-dp-Icons verwenden den bestehenden geteilten, passend verkleinerten
Rastercache. Die volle Grenze von 64 Events bleibt erreichbar. Der Gerätetest
wechselt vom ersten zum letzten Handelsentwurf und zurück, prüft getrennte
Feldinhalte, Verwerfen/Behalten, Minimieren und die nicht schließbare Phase.

Dabei wurden zwei Zustandsfehler behoben: Eine gelöschte Menge wurde beim
Editorwechsel aus dem letzten gültigen Modellwert restauriert; nicht als Int
auswertbare Finanzierungswerte wurden schon während der Eingabe geleert.
Die Zahlenfelder verwenden jetzt Saveable-State je Event und initialisieren
sich nur beim Anlegen des Felds. Modellrückmeldungen überschreiben die noch
unvollständigen Texte nicht. Ein zweiter 64-Event-Test prüft getrennte
Finanzierungseditoren mit leerem Zins, Nennwertüberlauf und geänderter Laufzeit.
Der erhaltene ungültige Entwurf bleibt nicht speicherbar.

`PlanUebernahmeLastTest` verbindet den tatsächlichen Event-Host, Handelseditor,
die Phasenübersicht und `SpielSitzung`. Nach 1.000 gültigen, paarweise
gegenläufigen Handelsplänen wird ein weiterer Handel über den Editor ergänzt.
Vor dem Phasenabschluss bleiben verbindliche Bestände und Ereignisverlauf
unverändert. Der Abschluss übernimmt exakt 1.001 Schritte: Spieler 0 erhält
zusätzlich drei Holz und zahlt 25 Mark; Spieler 1 erhält die Gegenbuchungen.
Der nächste Spieler wird aktiv. Ein erneuter Abschluss scheitert ohne weitere
Ereignisse. Dies ersetzt noch keinen Test der kompletten Navigation über
ViewModel, Passwortprüfung, Speicherung und WLAN.

Identische Planungsvorschauen werden in der Anwendung anhand des unveränderten
verbindlichen Zustandssnapshots und des vollständigen Plans wiederverwendet.
Auch Prüfung und Veröffentlichung eines neuen Plans teilen sich die Auswertung.
Ein Engine-Zähler belegt: 10.000 UI-Abfragen eines Plans mit 1.000 Schritten
führen insgesamt nur zu den ersten 1.000 Engine-Anwendungen. JVM-Abfragezeit
im Test: 1,48 ms. Bearbeiten, Ablehnung eines neuen Schritts, neue verbindliche
Ereignisse, Undo/Redo, Laden und Zurücksetzen werden gegen eine frische
Referenzauswertung geprüft; frühere Snapshots bleiben unverändert.

| Messung | Ergebnis |
|---|---:|
| 64 Events öffnen, vorheriger gezielter Lauf | 516,5 ms |
| Öffnen nach LazyRow/Icon-Cache, gezielter Lauf | 367,0 ms |
| Öffnen im vollständigen Lauf | 117,2 ms |
| Letzten Editor erreichen, vollständiger Lauf | 279,3 ms |
| Weiteren Handel nach 1.000 Schritten planen | 70,85 ms |
| 1.001 Schritte beim Phasenabschluss übernehmen | 69,95 ms |

Einzelwerte einschließlich Teststeuerung bzw. gemessener synchroner Anwendung;
gezielte und vollständige Läufe haben unterschiedliche Aufwärmung. Daraus
folgt kein FPS-Nachweis. Vollständiger Lauf: **47/47 Geräte-UI-Tests** sowie
Application- und Android-Unit-Tests und Architekturprüfung erfolgreich.
Die beiden Editorwechseltests wurden anschließend mit Testbild erneut
erfolgreich ausgeführt. `files/eventleiste-64.png` wurde visuell geprüft:
leere Menge, erhaltener Preis, deaktiviertes Speichern und die scrollbare
Event-Leiste sind vollständig sichtbar.
Weitere Auswahl-/Karteneditoren, Einigungen, Bildzeiten während der
Event-Wechsel, große Bot-/WLAN-Partien und die übrige Matrix bleiben offen.

## Große Kartenbibliothek und Editor

`KartenBibliothekLastTest` prüft eine Liste mit 10.000 eigenen Karten bis zur
letzten Auswahl und wieder zurück. Ein zweiter Test legt in der isolierten
`.uitest`-Installation 1.000 eigene JSON-Dateien an. Die letzte Karte enthält
bei Radius 32 sämtliche 6.144 Dreiecke als Land. Der Test öffnet die tatsächliche
Verwaltung, wählt diese Karte aus, öffnet/schließt die interaktive 3D-Vorschau,
ändert im echten Editor den Namen, speichert und lädt die Datei erneut.
Die gesamte Vorlage muss bis auf den Namen exakt gleich bleiben. Der
Löschdialog wird abgebrochen und die Datei bleibt erhalten. Aufräumen entfernt
gezielt nur die vom Test erzeugten Dateien.

Karten-JSON wurde bisher zweimal als Baum und zusätzlich als Vorlage geparst.
Jetzt wird derselbe einmal gelesene JSON-Baum für Versionsprüfung und Decode
verwendet. Die Formatgrenzen und Migration bleiben unverändert. In der
Verwaltung werden identische 3D-Präsentationsmodelle je Vorlage erinnert.

Ein Profil der großen Vorschau enthielt viele `ModelNode.onFrame`-Aufrufe für
statische Geländeinstanzen; 610 der 4.842 UI-Thread-Stichproben lagen an der
Bone-Matrix-Aktualisierung. Die internen Modellknoten aktualisieren solche
GLBs nun während des asynchronen Ladens und ein letztes Mal nach Fertigstellung.
Modelle mit Animationen behalten die laufenden Updates. Position, Skalierung
und Materialänderungen werden weiterhin direkt gesetzt. Der bestehende
34-GLB-/Drei-Szenen-Test prüft zusätzlich native Weltposition und Skalierung
nach dem statischen Warm-up. Die vollständigen Modelle bleiben erhalten.

Der laufend rendernde SceneView erreicht unter automatisch vorgespulter
Compose-Testuhr keinen Animationsleerlauf. Für den interaktiven Vorschauabschnitt
führt der Test deshalb 60 Bildschritte mit realen Warteintervallen aus und
schließt die Vorschau vor der Rückkehr zur automatischen Testuhr. Das ist eine
Teststeuerungskorrektur; der zuvor beobachtete Idling-Timeout ist kein Beleg
für einen entsprechenden Produktstillstand.

| Vollständiger Debug-Lauf auf SM-X920 | Ergebnis |
|---|---:|
| Kartenliste mit 10.000 Einträgen öffnen | 114,1 ms |
| 1.000 Dateien einschließlich großer Karte laden | 677,8 ms |
| Tatsächliche Kartenverwaltung öffnen | 958,6 ms |
| Editor mit 6.144 Landfeldern öffnen | 940,9 ms |
| Speichern und gesamte Bibliothek neu laden | 2.519,4 ms |

Der erste gezielte Ladelauf maß 1.134,9 ms, ein späterer gezielter Lauf
1.159,4 ms. Unterschiedliche Aufwärmung und Dateicache verhindern daraus
eine belastbare Beschleunigungsquote. Große Vorschau und Editor sind weiterhin
zu teuer; native Bildzeiten und eine Messung ohne Debug-Overhead fehlen.
Vollständiger Lauf: **49/49 Geräte-UI-Tests**, Android-Unit-Tests und
Architekturprüfung erfolgreich. Das Gesamtziel bleibt offen.

Die nachträgliche Sichtprüfung der nativen Testbilder deckte einen weiteren
Fehler auf: Das Gelände der großen Karte wurde außerhalb der Editor-Zeichenfläche
gezeichnet und überdeckte Überschrift und Werkzeuge. `clipToBounds` begrenzt
jetzt die Draufsicht auf ihren vorgesehenen Bereich. Nach dieser Änderung
bestanden beide Karten-Lasttests, Android-Unit-Tests und Architekturprüfung
erneut; ein weiterer kompletter 49er-Lauf wurde danach nicht wiederholt.
`files/kartenbibliothek-6144-vorschau.png` und
`files/kartenbibliothek-6144-editor.png` wurden visuell kontrolliert. In der
korrigierten Draufsicht bleiben Überschrift, Name, Gelände-/Vorkommenswerkzeuge
und Speichern außerhalb des großen Geländepfads sichtbar.

## Geländeänderung, Undo/Redo und Bildzeiten der Draufsicht

`KartenEditorLastTest` bearbeitet über den tatsächlichen Editor eine vollständig
belegte Karte mit Radius 32 und 6.144 Feldern. Ein Feld wird zu Wasser, per Undo
wiederhergestellt, per Redo entfernt und anschließend als Wald neu gesetzt.
Verschieben, Pinch-Zoom und Zentrieren müssen die tatsächliche Transformation
ändern bzw. zurücksetzen. Reale Systemgesten werden während der Bildmessung
ausgeführt. Nach dem Zurückkehren prüft ein Pixeltest die sichtbare Waldfarbe.
Speichern und erneutes Laden müssen genau ein Waldfeld und ansonsten sämtliche
ursprünglichen Felder unverändert liefern. Gesten dürfen keine weiteren Felder
hinzufügen oder löschen.

Der erste Lauf ergab beim Verschieben p95 63,76 ms und maximal 70,77 ms,
ohne verlorene Berichte. Geländepfade und Umrisse werden nun in räumlichen
Gruppen von acht Zeilen/Spalten gecacht und nur bei Überschneidung mit dem
sichtbaren Weltbereich gezeichnet. Ein Puffer berücksichtigt Strichbreite und
Kanten am Viewportrand. Alle Felder bleiben im Modell und im Zeichencache.
Diese Änderung allein erreichte im gezielten Lauf erst p95 62,16 ms.

Der wesentliche weitere Engpass war das Hintergrundraster: Es enthielt zuvor
einzeln geschlossene Dreiecke mit wiederholten gemeinsamen Kanten und wurde
für den größten sichtbaren Bereich bei kleinstem Zoom vorgehalten. Dasselbe
Raster wird jetzt aus drei Familien zusammenhängender Geraden aufgebaut.
Ein Unit-Test zerlegt diese Geraden wieder in elementare Kanten und vergleicht
sie mit sämtlichen Kanten der ursprünglichen Dreiecke, einschließlich negativer
Koordinaten und unterschiedlicher Seitenverhältnisse. Für Radien 25/60 bleiben
weniger als 1.000 Linien statt zehntausender Pfadsegmente; die Kantengeometrie
ist exakt gleich.

Im gezielten Vergleich nach beiden Änderungen: p95 14,36 ms, Maximum 18,44 ms,
283 Bildzeitpunkte / 568 Berichte, keine verlorenen Berichte. Die Editorprüfung
einschließlich Pixeltest und vollständigem Neuladen besteht. Diese Werte stammen
aus dem korrigierten Debug-Testverfahren mit kontrollierter Testuhr; sie belegen
keine native 120-Hz-Darstellung und keinen Release-Performanceabschluss.

Abschließender vollständiger Lauf vor dem Commit: 50 Gerätetests ohne Fehler;
Android- und Application-Unit-Tests sowie `architekturPruefen` erfolgreich.
Im großen Editor: p95 12,80 ms, Maximum 19,07 ms, 281 Bildzeitpunkte /
566 Berichte, keine verlorenen Berichte. Das Raster und die sichtbaren
Bedienelemente wurden zusätzlich anhand des nativen Screenshots geprüft.
Ein vorheriger Gesamtlauf war beim 3D-Szenenwechsel mit einer
`NullPointerException` in Filaments `DisplayHelper.updateDisplayInfo`
abgebrochen. Der unveränderte Wiederholungslauf besteht; die Ursache dieses
sporadischen Display-/Renderer-Lebenszyklusfehlers ist weiterhin ungeklärt.

## Display-Ereignisse nach dem Abbau einer 3D-Szene

Der oben dokumentierte Filament-Absturz wurde anschließend gezielt untersucht.
In 1.71.5 setzt `DisplayHelper.detach()` den Renderer auf `null`, während ein
bereits eingereihtes Display-Update noch `getDisplayInfo()` darauf aufrufen kann.
Der offizielle [Filament-Fix](https://github.com/google/filament/commit/180e91f55116)
sichert diese Zustandsübergänge und überspringt Updates abgetrennter Renderer.
Bereits der direkte Patchnachfolger 1.71.6 enthält diese Korrektur.

`DisplayLebenszyklusTest` erzwingt den Ablauf auf dem SM-X920 mit echten nativen
Renderern: 32-mal Attach und sofortiges doppeltes Detach im selben UI-Aufruf,
anschließend Zerstörung der Renderer und der Engine. Erst danach werden die
eingereihten Attach-Updates auf dem UI-Handler ausgeführt. Der Test zählt die
ausgeführten Callbacks und erfasst deren Fehler, ohne den Testprozess abstürzen
zu lassen. Mit 1.71.5 scheitert er reproduzierbar an derselben
`NullPointerException` in `DisplayHelper.updateDisplayInfo`; mit 1.71.6 besteht er.

Die Anwendung verwendet jetzt Filament 1.71.6. Gradle-Constraints heben auch
die von SceneView transitiv eingebundenen Module `gltfio-android` und
`filament-utils-android` auf denselben Patchstand. `dependencyInsight` bestätigt
für alle drei Laufzeitmodule 1.71.6. Der gezielte Lauf mit Regressionstest,
3D-Smoke-Test, allen 34 GLB-Modellen über drei Szenenwechsel und großer
Spielbrettszene besteht mit vier Tests. Diese Prüfung belegt die konkrete
Lebenszykluskorrektur, aber noch keine flüssige native 3D-Bildrate.

Anschließend besteht der vollständige Lauf mit 51 Gerätetests unter 1.71.6,
ebenso Android-/Application-Unit-Tests und `architekturPruefen`. Der native
Screenshot `cache/spielbrett-modelle.png` zeigt alle 34 Modelle weiterhin korrekt
und wurde visuell kontrolliert. Das übergreifende UI-/Performanceziel bleibt
wegen der offenen Bereiche in der Abdeckungsmatrix weiterhin unbewiesen.


## Native 3D-Interaktion mit 6.144 Feldern und 1.024 Objekten

`SpielbrettInteraktionLastTest` öffnet eine echte `MainActivity` im Spiel-Theme,
mit einer vollständig belegten Radius-32-Karte und 1.024 zusätzlichen Gebäuden
bzw. Vorkommen. Er verwendet keine Compose-Testuhr. In Echtzeit injizierte
Ein-Finger-Gesten müssen die tatsächliche Kameratransformation bereits während
der Bewegung mindestens viermal ändern. Eine Zwei-Finger-Geste muss Zoom und
Neigung verändern; nach dem Zentrieren trifft ein weiterer Tap dasselbe Feld
wie zu Beginn. Das Modell behält sämtliche Felder und Objekte.

Activity-FrameMetrics lieferten während dieser Bewegung keine Berichte: Die
3D-SurfaceView präsentiert ihre Bilder unabhängig vom unveränderten Activity-
Fenster. Diese Messung wird deshalb nicht als schnelle Bildzeit interpretiert.
Stattdessen aktiviert der Test zeitlich begrenzt SurfaceFlinger-TimeStats,
beendet die Erfassung im `finally` und verlangt einen auswertbaren Bericht für
die SurfaceView der isolierten Test-App mit tatsächlich präsentierten Bildern.
Das Verfahren folgt der [Android-Dokumentation zur nativen Bildratenmessung](https://developer.android.com/games/optimize/framerate).
Die Rohdaten enthalten insbesondere `averageFPS` und das `present2present`-
Histogramm. Aktuell liegen sie im externen, app-eigenen Verzeichnis
`/sdcard/Android/data/de.teutonstudio.zentralbank.uitest/files/ui-lasttest/`
als `spielbrett-6144-1024-native-bildzeiten-ruhe.txt` bzw.
`spielbrett-6144-1024-native-bildzeiten-verschieben.txt`; dort liegt auch
`spielbrett-6144-1024.png`. Damit lassen sich die Ergebnisse auch aus einer
nicht debuggable Test-App auslesen.

Vor der Optimierung: 65 präsentierte Bilder, durchschnittlich 14,121 FPS beim
Verschieben. Das optionale Hauptthread-Profil mit 1.016 Proben zeigte erhebliche
Arbeit sowohl in SceneViews zusätzlichem Kollisions-Hit-Test als auch beim
erneuten Durchlaufen und Aktualisieren der Geländeknoten. Profil-Läufe werden
nicht als unverfälschte FPS-Messungen gewertet.

Die GLB-Knoten registrieren jetzt keine eigenen Kollisionsboxen mehr: Das Brett
verwendet für Feld- und Bauwerktreffer bereits seine eigene Kamerastrahlprüfung,
und das Ergebnis des zusätzlichen SceneView-Hit-Tests wurde nicht verwendet.
Gelände und Objekte liegen außerdem jeweils in einer eigenen Compose-Funktion,
sodass unveränderte große Mengen bei Kameragesten übersprungen werden können.
Modell-/Objektänderungen und asynchron verfügbare Assets invalidieren ihre
jeweiligen Kompositionen weiterhin; Animationen bleiben im SceneView-Frame-Loop.

Nach der ersten Änderung (noch vor der zusätzlichen Trennung der Objektliste):
102 präsentierte Bilder, durchschnittlich 27,945 FPS. Der erste tatsächliche
Feldtreffer kam nach 7.347 ms einschließlich Activity-Start, Komposition und
Teststeuerung. Das ist kein Nachweis, dass alle asynchronen GPU-Uploads zu
diesem Zeitpunkt abgeschlossen waren. Der native Screenshot wurde visuell
kontrolliert; die große Karte und ihre Objektbelegung sind sichtbar.
Auch nach dieser Verbesserung ist flüssige native Darstellung noch nicht
nachgewiesen. Wiederholte Kalt-/Warmläufe und ein Build ohne Debug-Overhead,
weitere Objektaktionen und die noch offenen Bau-/Konfliktdialoge bleiben nötig.

Abschließender vollständiger Lauf nach beiden Kompositionstrennungen: alle 52
Gerätetests ohne Fehler; Android-/Application-Unit-Tests und Architekturprüfung
bestehen ebenfalls. Im großen 3D-Lastfall: 106 präsentierte Bilder, 30,592 FPS;
erster Feldtreffer nach 4.891 ms. Der abschließende native Screenshot wurde
visuell geprüft. Die Zahlen sind einzelne Debug-Läufe bei unterschiedlichem
Warmzustand und erlauben keine belastbare allgemeine Beschleunigungsquote.
Insbesondere bleibt auch die gemessene Bildrate von rund 31 FPS unter dem
angestrebten flüssigen Verhalten; der Gesamtauftrag bleibt offen.


## Messvariante ohne Debugging und kleiner Kontrollfall

Mit `-PuiPerformanceTest=true` wird optional der Buildtyp `lasttest` angelegt.
Er übernimmt die aktuellen Release-Einstellungen, einschließlich deaktivierter
R8-Minimierung, ist aber mit dem lokalen Testschlüssel signiert und verwendet
immer die isolierte App-ID `de.teutonstudio.zentralbank.uitest`. Java-/JNI-
Debugging ist deaktiviert, das zusätzliche Manifest erlaubt Shell-Profiling.
Die Instrumentierung richtet sich durch `testBuildType` an diese Variante.
Die kleine Compose-Test-Activity steht auch dort für die vorhandenen Tests zur
Verfügung. Ohne die Property bleibt der bisherige Debug-Testablauf aktiv.

```sh
./gradlew :apps:android:connectedLasttestAndroidTest -PuiPerformanceTest=true -PuiLasttest=true -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true --offline
# Nur der große native 3D-Lastfall:
./gradlew :apps:android:connectedLasttestAndroidTest -PuiPerformanceTest=true -PuiLasttest=true -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true -Pandroid.testInstrumentationRunnerArguments.class=de.teutonstudio.zentralbank.leistung.SpielbrettInteraktionLastTest --offline
# Kontrollfall: identischer Ablauf mit 54 Feldern und neun Objekten:
# obigen Klassenaufruf um -Pandroid.testInstrumentationRunnerArguments.kartenRadius=3 ergänzen
```

Beim ersten Build können Release-Artefakte fehlen; dann einmal ohne `--offline`
aufrufen. Der Test prüft sowohl `BuildConfig.DEBUG` als auch das tatsächliche
Application-Flag `FLAG_DEBUGGABLE` und verlangt für `lasttest` jeweils `false`.
Im Log stehen außerdem Buildtyp, thermischer Status, Energiesparmodus und
Akkustand. Vor den Bewegungen wird die ruhende native SurfaceView separat
vermessen. Der Standardradius bleibt 32; ein expliziter Instrumentierungs-
parameter verändert nur den Testdatensatz, nicht die Spielregeln oder das UI.

Erster Lauf ohne Debugging, noch ohne weitere Renderänderung: 102 Bilder,
30,530 FPS bei großer Karte; erster Feldtreffer nach 2.545 ms einschließlich
Teststeuerung. Die rund 31 FPS der großen Karte verschwinden somit nicht durch
Deaktivieren des Debuggings. Ein anschließender Versuch mit Filaments
automatischem Instancing erreichte 30,729 FPS, ohne belastbaren Vorteil; diese
Produktänderung wurde deshalb wieder entfernt. In einem weiteren Diagnose-
lauf lagen die große ruhende Szene bei 29,943 FPS und die bewegte bei 31,070 FPS.
Android meldete thermischen Status 0 und ausgeschaltetes Energiesparen.
Der Akkustand lag bei 17 Prozent; wiederholte Messungen unter weiteren
Betriebsbedingungen bleiben erforderlich.

Der kleine Kontrollfall mit gleichem Szenenaufbau, aber Radius 3, ergab in Ruhe
240 Bilder / gemeldete 125,000 FPS, während der Bewegung 382 Bilder /
123,385 FPS. SurfaceFlingers FPS-Wert beruht gemäß der
[AOSP-Berechnung](https://android.googlesource.com/platform/frameworks/native/+/refs/heads/main/services/surfaceflinger/TimeStats/timestatsproto/TimeStatsHelper.cpp)
auf Millisekunden-Histogrammen und kann bei einem 120-Hz-Display wegen Rundung
über 120 liegen; dies ist kein
Nachweis für ein Display mit höherer Frequenz. Die Szene läuft damit ungefähr
bei der verfügbaren Displayfrequenz. Die Begrenzung der großen Szene ist durch
diesen Vergleich lastabhängig und nicht bloß eine allgemeine 30-FPS-Grenze
des Testablaufs. Welche native Renderarbeit dafür maßgeblich ist, bleibt zu
profilieren; ein flüssiges großes Spielbrett ist weiterhin nicht nachgewiesen.

Vollständiger Lauf der Messvariante: alle 52 Gerätetests und
`architekturPruefen` erfolgreich. Die große Szene erreichte dabei in Ruhe
56 Bilder / 29,427 FPS und während der Bewegung 103 Bilder / 30,312 FPS;
erster Feldtreffer nach 2.518 ms. Der native Screenshot dieses Laufs wurde
visuell geprüft. Dies erweitert die funktionale Abdeckung auf die aktuelle
Release-Konfiguration; es beweist ausdrücklich keine flüssige Darstellung
aller UI-Aufrufe oder eine ausreichende Bildrate der großen Karte.

Der bisherige Debug-Testweg besteht mit dem aktualisierten großen nativen
Lasttest ebenfalls; Android-/Application-Unit-Tests und Architekturprüfung
sind erfolgreich. Beide Testkonfigurationen sind damit weiterhin ausführbar.


## Geteilte feste GLB-Materialien und natives Instancing

Die optionale Diagnose `-Pandroid.testInstrumentationRunnerArguments.nativeProfil=true`
zeichnet vor den normalen Bildmessungen drei Sekunden CPU-Aufrufe der
profilierbaren Test-App mit dem vorinstallierten Simpleperf auf. Sie erfasst
Standardausgabe und Fehlerkanal getrennt und verlangt eine nichtleere Datei
`/data/local/tmp/zentralbank-ui-native.data`. Nur diese eigene frühere
Profildatei wird vor einer neuen Aufnahme entfernt. Die unveränderte
Testkonfiguration führt keine Profilaufnahme aus.

```sh
adb shell simpleperf report -i /data/local/tmp/zentralbank-ui-native.data --sort comm,dso --percent-limit 2
```

Die erste gültige Aufnahme enthält 5.533 CPU-Proben über alle Threads. Davon
liegen 31,19 Prozent im Mali-Grafiktreiber des Filament-Renderthreads. Dieser
Thread hat insgesamt 53,33 Prozent der CPU-Proben; der App-Hauptthread 30,36
Prozent. Dies sind CPU-Anteile, keine GPU-Zeiten und keine direkt addierbaren
Bildlatenzen. Die Ergebnisse lenken die Optimierung auf native Renderbefehle.
Das Profiling erfolgt gemäß der
[Simpleperf-Dokumentation für profilierbare Apps](https://android.googlesource.com/platform/system/extras/+/android16-release/simpleperf/doc/android_application_profiling.md).

Ein zusätzlicher nativer Identitätstest belegt, warum allein das Aktivieren
von Instancing zuvor nicht half: `gltfio` erzeugte je GLB-Instanz verschiedene
feste Materialobjekte. Der Test scheitert vor der Korrektur an `assertSame`
für Materialien zweier Hauptbahnhöfe. Gleiche Meshes mit unterschiedlichen
MaterialInstance-Objekten erfüllen Filaments Instancing-Bedingung nicht.

`SpielbrettModelle` hält nun je Asset eine gemeinsame Matrix der unveränderten
Materialien vor. Ihre besitzenden Modelle und Instanzen bleiben bis zum Abbau
des SceneView-Loaders am Leben. Spielerfarben und veränderliche Bodenfarben
verwenden weiterhin eigene Materialinstanzen. Der Szenen-Engine wird zugleich
automatisches Instancing erlaubt. Alle Felder, Modelle, Geometrien, Schatten
und Farbparameter bleiben erhalten; es wird keine Belegung gekürzt.

Der Render-Test verwendet dieselbe Engine-Erzeugung wie das tatsächliche Brett.
Er prüft geteilte feste Materialien, getrennte Spielerfarben, echte native
Transformationen und Pool-Rückgabe über drei vollständige Szenenwechsel.
Zusätzlich erscheinen rote und blaue Hauptbahnhöfe gleichzeitig im nativen
Screenshot `ui-lasttest/spielbrett-modelle.png`; ihre Farben wurden visuell
geprüft. Separate Bodenfarben und das Zurückschalten auf das feste Material
werden ebenfalls geprüft, damit eine Instanz die andere nicht umfärbt.

Erster Vergleichslauf ohne Debugging nach der kombinierten Änderung: große
Karte in Ruhe 106 Bilder / 54,951 FPS, beim Verschieben 249 Bilder / 80,792 FPS.
Vorher lag derselbe Lastfall bei etwa 30 FPS. Das ist ein deutlicher gemessener
Fortschritt; die Zahlen bleiben einzelne Läufe. In Ruhe wird die angestrebte
Bildrate noch nicht durchgehend erreicht, und Verteilungen, wiederholte
Kalt-/Warmläufe sowie weitere UI-Aktionen bleiben zu prüfen.

Die ergänzte Materialprüfung vergleicht bei vom Renderer gelesenen Bindungen
native Material-IDs: Filaments Getter kann neue Java-Wrapper für dasselbe
native Material liefern. Zwei verschieden gefärbte Böden müssen verschiedene
native IDs haben; nach dem Zurückschalten muss ein Boden wieder die ID des
geteilten festen Materials binden, während der andere seine eigene behält.
Das Logging der ursprünglichen `gltfio`-Materialien meldet in allen drei Szenen
auch beim Vergleich der nativen IDs `gltfio_originalmaterialien_geteilt=false`.
Die Optimierung teilt somit tatsächliche native Materialien, nicht nur
Java-Wrapper. Die gezielten Renderprüfungen bestehen nach dieser Präzisierung.

Abschließender vollständiger Lauf nach Materialteilung und korrigierten
Farbprüfungen: 52 Gerätetests ohne Fehler, Unit-Tests der Messvariante sowie
Application-Unit-Tests und `architekturPruefen` erfolgreich. Große Karte in Ruhe:
105 Bilder / 55,060 FPS; beim Verschieben: 243 Bilder / 77,537 FPS. Erster
Feldtreffer nach 2.400 ms. Auch der abschließende Screenshot der vollständigen
Karte wurde visuell kontrolliert. Android meldete thermischen Status 0,
Energiesparen aus und 14 Prozent Akku. Damit liegt ein zweiter schneller
Bewegungslauf vor, aber weiterhin kein vollständiger Nachweis für flüssige
Darstellung aller Spielansichten und Betriebszustände.


## Unveränderliche Bodenfarbpalette und Bildzeit-Verteilungen

Die Rohdaten des vorherigen vollständigen Laufs zeigen trotz durchschnittlich
77,537 FPS noch langsamere Intervalle: Beim Verschieben liegen p50/p95/p99 in
den Klassen 16/24/25 ms, in Ruhe bei 16/33/33 ms. Die hohe mittlere FPS-Zahl
allein reicht somit nicht als Nachweis für flüssige Darstellung.

Auch gleich eingefärbte Bodenflächen hatten bisher je Instanz ein eigenes
Material. Die Bodenpalette hält jetzt je exaktem Compose-`Color` eine gemeinsam
verwendete Materialmatrix vor. Die Shaderparameter bleiben gleich: weißes
Ausgangsmaterial, metallisch 0,05, Rauheit 0,7 und anschließend dieselbe
Farbumwandlung wie zuvor. Das Material wird nur beim Anlegen eines neuen
Paletteneintrags eingefärbt und danach nicht mehr verändert. Ein Farbwechsel
bindet eine andere Matrix; `null` bindet wieder die gemeinsamen Original-
materialien. Die Palette gehört zum jeweiligen Loader und wird nicht zwischen
Szenen oder Engines geteilt. Spielerfarben behalten ihre bisherigen eigenen
veränderlichen Materialien.

Der native Render-Test prüft nun zusätzlich: Verschiedene Bodenfarben haben
verschiedene native IDs; gleiche Bodenfarben verwenden dieselbe ID. Beim
Wechsel eines Bodens von Blau zurück nach Grün bleibt das blaue Material des
anderen Bodens unverändert gebunden. Das Zurücksetzen auf das Originalmaterial
und drei vollständige Szenenwechsel bestehen ebenfalls. Der erste gezielte
Vergleichslauf mit 6.144 Feldern und 1.024 Objekten erreicht in Ruhe 111 Bilder /
57,513 FPS und während des Verschiebens 267 Bilder / 85,331 FPS. Einzelne
vergleichende Läufe belegen keine allgemeingültige Beschleunigungsquote.

`NativeBildHistogramm` wertet ausschließlich die `present2present`-Zeile der
nativen SurfaceView aus, nicht globale oder Latch-Histogramme. Die Auswertung
verwendet gewichtete nächste Ränge, ohne die Zähler in Einzelbildlisten zu
expandieren. Im Log stehen Intervallanzahl sowie `p50_klasse_ms`,
`p95_klasse_ms`, `p99_klasse_ms` und `max_klasse_ms`. Diese Angaben sind die
Klassenbezeichnungen von SurfaceFlinger, keine ungerundeten Bildzeitwerte oder
exakten Obergrenzen; insbesondere kann die letzte Klasse gesättigt sein.

`NativeBildHistogrammTest` prüft ein bekanntes gewichtetes Histogramm mit
anderen vor-/nachgestellten Histogrammtypen, unsortierte Klassen, CRLF-Zeilen,
vier Milliarden gewichtete Intervalle sowie fehlende, leere und unlesbare
Daten. Ein nicht auswertbarer nativer Bericht darf nicht als erfolgreiche
Performance-Messung durchgehen. Der Gesamtumfang steigt damit auf 53
Gerätetests. Flüssigkeit bei jeder Spielansicht bleibt weiterhin offen.

Abschließender vollständiger Lauf mit Bodenpalette und Histogramm-Auswertung:
53 Gerätetests ohne Fehler, Unit-Tests der Messvariante, Application-Unit-Tests
und Architekturprüfung erfolgreich. In Ruhe: 109 Intervalle, 56,682 FPS,
p50/p95/p99/Maximum in den Klassen 16/25/33/33 ms. Beim Verschieben: 257
Intervalle, 82,109 FPS, Klassen 16/16/24/25 ms. Damit verbessert sich im
Vergleichslauf insbesondere die p95-Klasse der Bewegung von 24 auf 16 ms.
Der erste Feldtreffer kam nach 2.411 ms einschließlich Teststeuerung. Der
native Screenshot wurde visuell geprüft. Android meldete thermischen Status
0, Energiesparen aus und 13 Prozent Akku. Es bleiben Einzelmessungen; die
ruhende Szene und die übrigen offenen Bereiche der Matrix sind weiterhin zu
optimieren und nachzuweisen.

Zusätzlich bestehen die vier betroffenen Render-/Histogrammtests im Debug-
Build sowie dessen Android-Unit-Tests, die Application-Unit-Tests und die
Architekturprüfung. Die neue Palette ist damit in beiden Buildwegen geprüft.


## Unveränderliche Spielerfarbpaletten und eindeutiger Kameratestpunkt

Der Render-Test vergleicht nun auch zwei gleichzeitig rote Hauptbahnhöfe über
ihre tatsächlich gebundenen nativen Material-IDs. Vor der nächsten Änderung
scheitert die neue Gleichheitsprüfung: Trotz gleicher Spielerfarbe erhalten
sie verschiedene Materialien. Damit bleibt Instancing für diese Teilflächen
verhindert, obwohl die festen Materialien bereits geteilt werden.

`SpielbrettModelle` hält deshalb zusätzlich eine unveränderliche Materialmatrix
je Asset und exaktem Compose-`Color` vor. Nur die ursprünglich `Spielerfarbe`
genannten Teilflächen werden durch das entsprechend eingefärbte Material
ersetzt; alle anderen Flächen behalten ihre gemeinsamen Originalmaterialien.
Die Shaderparameter entsprechen der bisherigen Darstellung. Farbwechsel
binden eine andere Matrix, statt ein bereits verwendetes Material umzufärben.
Modelle ohne Spielerfarbflächen verwenden weiter ihre Originalmatrix. Die
Palette bleibt an den jeweiligen Loader gebunden.

Die Prüfung erzwingt Rot/Rot → Rot/Blau → Rot/Grün → Rot/Rot. Gleiche Farben
müssen gleiche native IDs verwenden, verschiedene Farben verschiedene IDs;
die Bindung des unveränderten roten Modells muss erhalten bleiben. Nach
Rückgabe und erneutem Entnehmen desselben Pool-Knotens wird wieder dieselbe
rote Palette gebunden. Drei Szenenwechsel, die getrennten Bodenfarben und
native Transformationen bleiben Teil derselben Prüfung.

Beim ersten kombinierten Lauf fiel unabhängig davon eine instabile Annahme
im Kameratest auf: Der Tap auf die Bildschirmmitte bei Fokus 0/0 lag genau auf
einer gemeinsamen Dreiecksecke. Die beiden beobachteten Treffer
`(-1, 0, UNTEN)` und `(0, -1, OBEN)` teilen diesen Punkt. Kleine Unterschiede
in der nativen Projektion können dort verschiedene angrenzende Felder liefern.
Die Prüfung wird deshalb stärker und eindeutig: Sie richtet den Fokus auf die
Mitte eines bekannten, nicht mit einem Objekt belegten Feldes und injiziert den
Tap in der Mitte der tatsächlich angezeigten SurfaceView, einschließlich ihrer
Bildschirmposition. Schon der allererste zurückgemeldete Treffer muss genau dieses
Feld sein. Nach Pinch und Zentrieren müssen sowohl die vollständige
Transformation als auch der erneute Feldtreffer exakt übereinstimmen. Es
werden keine Nachbarfelder als Ersatz akzeptiert; sämtliche Lastdaten bleiben
im Modell. Frühere Öffnungs-/Trefferzeiten und einzelne FPS-Vergleiche sind
wegen dieses präzisierten Testpunkts nicht streng identisch vergleichbar.

Der gezielte Lauf besteht mit drei Tests. Große Karte: 112 Intervalle /
58,762 FPS in Ruhe, Klassen p50/p95/p99/Maximum = 16/33/33/33 ms; während
der Bewegung 275 Intervalle / 87,025 FPS und Klassen 8/16/16/24 ms. Der erste
korrekte Fokusfeld-Treffer kam nach 2.639 ms einschließlich Teststeuerung.
Die weiterhin langsamen Intervalle der ruhenden großen Szene und die übrigen
UI-Aufrufe der Matrix bleiben offen.

Vollständiger Lauf nach der Spielerfarbpalette: alle 53 Gerätetests ohne Fehler,
Unit-Tests der Messvariante, Application-Unit-Tests und Architekturprüfung
bestehen. In Ruhe: 111 Intervalle / 57,662 FPS, Klassen p50/p95/p99/Maximum =
16/33/33/33 ms. Beim Verschieben: 248 Intervalle / 80,233 FPS und Klassen
16/16/25/33 ms. Der erste korrekte Fokusfeld-Treffer kam nach 2.475 ms.
Rote und blaue Modellflächen wurden im nativen Screenshot erneut visuell
kontrolliert. Vier gezielte Debug-Tests und dessen Unit-/Architekturprüfungen
bestehen ebenfalls. Eine zusätzliche FPS-Steigerung durch diese einzelne
Änderung ist aus den schwankenden Einzelwerten nicht belastbar ableitbar;
die Wiederverwendung gleicher nativer Farbmaterialien ist direkt nachgewiesen.
Die zusätzlich vom MaterialLoader angelegten Farbmaterialien entstehen jetzt
je Asset/Farbkombination, während die von gltfio besessenen Originalmaterialien
weiterhin zum jeweiligen Modell gehören.

Bei der abschließenden Prüfung wurde außerdem die zusätzliche Zwischenbindung
der Originalmaterialmatrix beim Erzeugen eines Knotens entfernt. Die erste
`aktualisieren()`-Ausführung bindet direkt die benötigte endgültige Matrix,
bevor der nächste Render-Frame ausgeführt wird. Dadurch werden nicht zunächst
Originale und unmittelbar danach erneut Spieler-/Bodenpalette bzw. dieselben
Originale gesetzt. Geometrie, Farben und Modellpool-Verhalten bleiben gleich.

Auch der vollständige Lauf nach Entfernen der Zwischenbindung besteht mit
53 Gerätetests, Unit-Tests der Messvariante, Application-Unit-Tests und
Architekturprüfung. Aktuelle große Szene: 112 Intervalle / 57,613 FPS in Ruhe
mit Klassen 16/33/33/33 ms; 256 Intervalle / 81,999 FPS während der Bewegung
mit Klassen 16/16/24/25 ms. Erster Fokusfeld-Treffer nach 2.457 ms. Die vier
gezielten Debug-Tests und dessen Unit-/Architekturprüfungen bestehen ebenfalls.

Abschließend wurde ausschließlich die Startbedingung des Kameratests noch
verschärft: Die Wiederholung endet jetzt beim ersten überhaupt zurückgemeldeten
Feldtreffer, nicht erst bei einem späteren passenden Treffer. Die anschließende
Gleichheitsprüfung verlangt weiterhin exakt das bekannte Fokusfeld. Diese
strengere Prüfung besteht im gezielten großen Lastfall ohne Debugging.
Der Produktcode blieb nach dem vollständigen 53er-Lauf unverändert.


### Zwischenstand: Materialrevisionen und große Objektdetailsammlungen

Farbmaterialien der Auflagen, Objekte und Verwaltungslichter werden innerhalb
ihres MaterialLoaders nach Darstellungsparametern wiederverwendet. Änderungen
an Namen, Spielern und Infotexten erzeugen dadurch keine neuen nativen
Materialien bei unverändertem Aussehen. Ein gezielter nativer Gerätetest mit
20 Revisionen und jeweils 1.000 Metadatenänderungen besteht; Kern und Halo
bleiben getrennt, und ein erst nachts angelegter Halo übernimmt den Nachtwert.

Beim Öffnen eines Hauptbahnhofs mit rund 146 zugehörigen Besitzereinträgen
überlagerten sich zuvor alle angehefteten Karten. Mehr als sechs Einträge
werden jetzt in einer LazyColumn angezeigt, mit dem angeklickten Ziel zuerst
und einer Schließen-Aktion. Kleinere Gruppen behalten ihre verankerten Karten.
Für große Sammlungen entfällt die Projektion jedes einzelnen Kartenankers pro
Render-Frame. Der Screenshot zeigt die neue Sammlung mit sichtbaren Details.

Die automatisierte End-to-End-Prüfung dieser Sammlung ist noch offen:
`SpielbrettRevisionLastTest` scheitert derzeit bei der Erkennung der sichtbaren
Objektdetails über UiAutomation. Die ausgelesene Accessibility-Hierarchie
enthält keine Compose-Texte, obwohl der Screenshot die Karten zeigt. Deshalb
sind weder die zehn sichtbaren Metadatenrevisionen noch Scrollen bis zum
letzten Eintrag und Zustandserhalt durch diesen Test bestätigt. Diesen
Zwischenstand nicht als bestandenen vollständigen 55er-Lauf behandeln.
Die erneut ausgeführten Android-Unit-Tests der Messvariante,
Application-Unit-Tests und die Architekturprüfung bestehen.


### Fortsetzung: sichtbare Detailkarten und Auswahl beim Layoutwechsel

Der vorherige offene Revisionslasttest ist jetzt erfolgreich. Seine Prüfung
liest auf dem UI-Thread die Semantik der tatsächlichen Activity über das
öffentliche `ViewRootForTest`-Interface. Eine ComposeTestRule versetzt die
kontinuierliche native Szene nicht zuverlässig in den Idle-Zustand; die normale
Activity-/Render-Uhr bleibt deshalb für diesen Test erhalten. Lazy-Vorabknoten
werden ausdrücklich anhand von `layoutInfo.isPlaced` und `isDeactivated`
ausgeschlossen. Zusätzlich müssen positive Textgrenzen innerhalb sämtlicher
Semantikvorfahren liegen. Das verhindert, dass ein vorab vorbereiteter,
noch nicht gezeichneter letzter Eintrag als sichtbar gilt. Dieser Fall wurde
beim Vergleich mit dem Screenshot entdeckt und die Prüfung entsprechend
verschärft.

Die unverkleinerte Karte enthält weiterhin 6.144 GLB-Geländefelder und 1.024
Objekte. Der Test öffnet per echtem Tap den anvisierten Hauptbahnhof und seine
146 Besitzerdetails, prüft zehn sichtbare Informationsrevisionen aller 1.024
Objekte, scrollt über die Listenaktion bis zum tatsächlich platzierten letzten
Eintrag (`Bauwerk 1019`) und prüft dort Revision elf ohne Rücksprung zum Anfang.
Danach folgen Nachtumstellung, ein erst später aktivierter Verwaltungs-Halo
und echtes Antippen von Schließen. Der letzte Eintrag bleibt nach der
Nachtumstellung sichtbar und wurde im Screenshot kontrolliert. Exportierte
Artefakte liegen unter `files/ui-lasttest/spielbrett-revisionen-*.png` sowie
`spielbrett-revisionen-semantik.txt` in der isolierten Test-App.

Im gezielten letzten Messlauf: Öffnen einschließlich nativer Initialisierung
und Teststeuerung 3.736 ms; zehn Metadatenrevisionen Median 74,0 ms,
Maximum 94,8 ms. Ein vorheriger Lauf lag bei Median 58,7 ms und Maximum
90,7 ms. Das sind Antwortzeiten einschließlich Synchronisation und
20-ms-Abfrageintervall, keine reinen Renderzeiten oder FPS-Nachweise.
Weitere Optimierung und Bildmessungen während laufender Änderungen bleiben
Teil des Gesamtziels.

Der zusätzliche `BauwerkInfoSammlungLastTest` mit 1.000 Karten fand einen echten
Fehler: Eine auf neun von zehn Truppen reduzierte Auswahl ging beim Wechsel
von der Lazy-Liste zur verankerten Einzelkarte verloren. Die Auswahl liegt
jetzt pro Objektschlüssel in der gemeinsamen Info-Ebene. Sie überlebt
Lazy-Recycling und beide Layoutwechsel, wird bei geänderter Menge beweglicher
Truppen invalidiert und beim Entfernen des Objekts verworfen. Ihre Daten
bleiben damit auf die aktive Auswahl begrenzt. Der Test prüft die sichtbare
Anzahl, die exakten Truppen-IDs im Bewegungsauftrag, Aufwertungs-/Routen-
Callbacks des letzten Eintrags und Schließen. Die tatsächliche Engine-Ausführung
dieser Bauwerkaktionen ist damit weiterhin nicht nachgewiesen.

Nach der Produktkorrektur bestehen alle 56 Gerätetests im nicht debuggable
Messbuild, Android-Unit-Tests dieser Variante, Application-Unit-Tests und
Architekturprüfung. Drei gezielte Debug-Gerätetests (Detailkarten, native
Revisionsszene, native Materialien) und Debug-Unit-Tests bestehen ebenfalls.
Die anschließend verschärfte Sichtbarkeitsprüfung einschließlich Platzierung
und Nachtzustand besteht im gezielten Messbuild-Lauf; dabei blieb der
Produktcode nach dem vollständigen Lauf unverändert.


### Bildzeiten bei laufenden Metadatenrevisionen

`SpielbrettRevisionLastTest` führt inzwischen 30 aufeinanderfolgende
Informationsrevisionen aller 1.024 Objekte mit offenen Besitzerdetails aus.
Nach jeder Revision müssen die neuen Texte sichtbar und die vorherigen
verschwunden sein. Danach folgen Revision 31 am tatsächlich platzierten letzten
Eintrag, Nachtumstellung, späterer Verwaltungs-Halo und Schließen. Ein eigener
FrameMetrics-Abschnitt misst ausschließlich die 30 ersten Revisionen nach zwei
Sekunden Aufwärmung. Das vollständige Gelände und alle Objekte bleiben erhalten.

Der Ausgangslauf im nicht debuggable Messbuild zeigt 30 Activity-Bilder,
p95 61,06 ms, Maximum 87,93 ms, alle 30 Bilder über dem gemeldeten 120-Hz-
Budget von 8,33 ms und keine verlorenen Berichte. Sichtbare Antwortzeiten:
Median 61,06 ms, Maximum 108,85 ms, einschließlich Datenaufbau, Teststeuerung
und 20-ms-Abfrageintervall. FrameMetrics beschreibt hier Activity und Compose;
die native Surface hat eine eigene Bildausgabe. Diese Werte belegen keine
native FPS-Zahl.

Die Quellprüfung fand eine wiederholte lineare Suche nach jedem der rund 146
angehefteten Ziele in allen 1.024 Objekten. Ein gemeinsamer Schlüsselindex
ersetzt diese Suchen; bei gleichen Schlüsseln gewinnt weiterhin der erste
Eintrag. Der isolierte Vergleich nach dieser Änderung liegt bei p95 70,85 ms,
Maximum 89,21 ms und Medianantwortzeit 56,70 ms. Damit ist allein durch den
Index keine Beschleunigung nachgewiesen.

Der deutlichere Engpass war die Kopplung der nativen Objektkomposition an
Infotexte. `SpielbrettObjektDarstellung` liefert jetzt eine unveränderliche
Darstellung ohne diese Texte an die Objektknoten, Materialtabellen und
Belegungsmengen. Das ursprüngliche Modell mit allen Infotexten bleibt Quelle
für Treffer, Besitzerdetails und Aktionen. Namen, Farben, Formen, Zustände,
Besitzer, Verwaltungsstatus, Modellassets, Positionen und sämtliche Routen-/
Objektdaten bleiben in der Darstellung enthalten. Gleichbleibende visuelle
Eingaben erlauben Compose, die vorhandenen Objektknoten auch bei geänderten
Infotexten zu überspringen. Es werden keine Spielobjekte ausgeblendet.

Gezielte Gerätevergleiche und der anschließende vollständige Lauf nach dieser Trennung:

| Lauf | Activity-Bilder | p95 | Maximum | Über 8,33 ms | Medianantwortzeit |
|---|---:|---:|---:|---:|---:|
| Darstellung getrennt | 30 | 28,49 ms | 33,54 ms | 30 | 43,22 ms |
| Wiederholung | 29 | 28,56 ms | 30,01 ms | 29 | 45,39 ms |
| Vollständiger 56er-Lauf | 29 | 21,54 ms | 25,46 ms | 29 | 35,73 ms |

Diese Läufe haben keine verlorenen FrameMetrics-Berichte; bei 30
Modellrevisionen können mehrere Änderungen in denselben Vsync fallen.
Die niedrigeren Bildzeiten wurden wiederholt beobachtet, das 120-Hz-Budget
wird weiterhin überschritten. Die Tests behaupten deshalb keine vollständig
flüssige Darstellung. Neue Unit-Tests prüfen unveränderte Originalinformationen
und Rohstoffmengen, gleiche Darstellungen bei Textänderungen sowie weiterhin
wirksame visuelle Änderungen und Bewegungsdaten.

Eine optionale Java-Main-Thread-Diagnose über `uiThreadProfil=true` erfasst
279 Stackproben während dieser Änderungen. Darunter sind 61 Proben direkt in
`Renderer.nRender`, 29 in `nBeginFrame` und sieben in `nEndFrame`; weitere
Projektproben liegen unter anderem im Modellaufbau, der Trefferzielerstellung
und den Detailkarten. Das sind zeitliche Stackproben einschließlich nativer
Wartezeiten und Diagnose-Overhead, keine belastbaren CPU-Prozentwerte. Die
Bildzeiten dieses Profillaufs werden nicht für die obigen Vergleiche verwendet.
Profil-Dateien werden jetzt bei allen optionalen Java-Profiltests nach
`files/ui-lasttest/ui-profil-<name>.txt` exportiert, damit sie auch aus dem nicht
debuggable Messbuild ausgelesen werden können; ältere Pfade in der Historie
beziehen sich auf damalige Läufe.


Die vollständige Prüfung nach Darstellungstrennung und erweitertem
30-Revisionen-Test besteht mit 56/56 Gerätetests ohne Fehler oder übersprungene
Tests im nicht debuggable Messbuild. Android-Unit-Tests einschließlich der
neuen Darstellungsinvarianten, Application-Unit-Tests und Architekturprüfung
bestehen. Das Gesamtziel bleibt offen: Auch die verbesserten Activity-Bildzeiten
liegen über dem 120-Hz-Budget; außerdem fehlen weiterhin die in der Matrix
benannten vollständigen Engine-/Navigationsabläufe, Bot-Dauerlast, WLAN- und
weiteren Dialog-/Displayprüfungen.

Auch Debug-Unit-Tests und die drei gezielten Debug-Gerätetests für
Detailkarten, Revisionsszene und native Materialien bestehen nach der Trennung.


### Bot-Leiste mit vielen Angeboten und echten Bot-Reaktionen

Die Bot-Leiste komponierte bislang jedes offene Bot-Angebot für jeden
berechtigten Menschen innerhalb einer normalen Column. Bei 1.000 öffentlichen
Angeboten und sechs Menschen entstehen 6.000 Antwortzeilen mit jeweils zwei
Buttons. Pause/Fortsetzen lag im selben scrollenden Inhalt und war am
Listenende nicht mehr erreichbar.

Die Leiste verwendet jetzt eine LazyColumn mit stabilen Schlüsseln pro
Angebot/Empfänger. Die vollständige Antwortmenge wird bei Änderungen von
Spielern, ausgeschiedenen Spielern oder Angeboten vorbereitet; reine
Bot-Statusänderungen verwenden diese Menge weiter. Waren-/Geldtexte werden
nur für tatsächlich komponierte Zeilen formatiert. Pause/Fortsetzen bleibt
oberhalb der Liste; auch lange Statusmeldungen liegen im scrollbar bleibenden
Inhalt. Es wird keine Meldung oder Angebotsmenge gekürzt. Jede Annahme und
Ablehnung verwendet weiterhin denselben menschlichen Spieler und dieselbe
Angebots-ID im bestehenden Antwortcallback.

`BotSpielLastTest` prüft auf dem Gerät eine echte Spielsitzung mit sieben
Spielern, 1.000 öffentlichen Bot-Angeboten und 30 weiteren an den Bot
adressierten Menschenangeboten. Die Oberfläche beobachtet deren tatsächlichen
`zustandsFluss`. Der Test erreicht die letzte der 6.000 Antwortzeilen,
pausiert dort und nimmt das letzte Angebot für Mensch 6 über die Engine an.
Angebotsstatus, Holzbestand und Geldbestand werden exakt geprüft. Danach
wird das vorletzte Angebot abgelehnt und die Sitzung als vollständiges
`GespeichertesSpiel` nach JSON geschrieben, erneut gelesen und im UI gebunden.
Pause, Zustände und bereits gebuchte Ereignisse müssen unverändert sein.

Nach Fortsetzen führt ein kontrollierter Hintergrundthread den unveränderten
`BotKoordinator` mit seiner Standardstrategie aus. Nach mindestens zehn
verbindlichen Antworten auf die Menschenangebote wird über die weiterhin
sichtbare UI pausiert, während noch weitere Arbeit möglich wäre. Die Zahl
der tatsächlich geänderten Angebotsstatus muss der Zahl verbindlicher
Bot-Schritte entsprechen; im pausierten Zustand dürfen keine weiteren
Ereignisse entstehen. Dieser Fortschritt wird erneut gespeichert und geladen.
Nach erneutem Fortsetzen muss genau eine weitere Bot-Reaktion hinzukommen,
ohne eine frühere Buchung zu wiederholen. Die Testdatei liegt isoliert unter
`files/ui-lasttest/bot-angebote-1000.json` der `.uitest`-App.

Ein zweiter Gerätetest verwendet dieselben 6.000 Antwortzeilen in einer
300 dp breiten Karte, dunklem Theme, Schriftfaktor 2,0 und einer über 1.600
Zeichen langen Statusmeldung. Letztes Angebot, Pause/Fortsetzen und der
Ablehnen-Callback bleiben erreichbar. Die Screenshots
`bot-angebote-1000.png` und `bot-angebote-schrift-200-dunkel.png` wurden
visuell kontrolliert.

Erste gezielte Messungen im nicht debuggable Build: Öffnen der neuen Leiste
78,3 bzw. 83,4 ms einschließlich Teststeuerung. Während zehn echter
Bot-Reaktionen: 40 Activity-Bilder, p95 6,55 ms, Maximum 8,65 ms und zwei
Bilder über 8,33 ms; im weiteren Lauf 65 Bilder, p95 9,65 ms, Maximum
10,86 ms und sechs Bilder über Budget. Keine verlorenen Berichte. Gemessene
Pauseantwort im weiteren Lauf einschließlich Compose-Testeingabe und
Sichtbarkeitssynchronisation: 212,7 ms. Diese Werte beschreiben die Leiste
mit realer Spielsitzung; die vollständige Navigation mit 3D-Karte,
Passwortprüfung, Legacy-Koordinator und Room-Wirtschaftsdaten ist hier nicht
Teil des Testaufbaus. Ein Vorhervergleich der alten eager-Darstellung wurde
nicht gemessen, deshalb wird keine Beschleunigungsquote daraus abgeleitet.


Der vollständige Lauf nach der Bot-Leisten-Umstellung besteht mit 58/58
Gerätetests ohne Fehler oder übersprungene Tests im nicht debuggable Messbuild.
Android-Unit-Tests, Application-Unit-Tests und Architekturprüfung bestehen.
Im Gesamtlauf: Bot-Leiste öffnen 31,4 ms; während zehn verbindlicher
Bot-Reaktionen 40 Activity-Bilder, p95 8,88 ms, Maximum 10,24 ms, drei Bilder
über 8,33 ms und keine verlorenen Berichte. Pauseantwort einschließlich
Teststeuerung 196,2 ms. Diese Werte liegen teilweise weiter über dem
120-Hz-Budget und sind kein Nachweis für die vollständige Spieloberfläche.
Debug-Unit-Tests und beide neuen Bot-Gerätetests bestehen ebenfalls.


### Große Spielstände über MainActivity, ViewModel und Room

`KoordinatorSpeicherLastTest` verwendet erstmals für diesen Lastfall die
unveränderte MainActivity-Navigation und das tatsächliche GameViewModel samt
Legacy-Spielkoordinator und Bot-Job. Der Test legt ausschließlich in der
`.uitest`-App einen eigenen Room-Spielstand an und entfernt am Ende genau
diesen neu vergebenen Datensatz. Die Testpartie enthält sieben Spieler,
1.000 Wirtschaftsrunden mit 30.000 Buchungen, 50.000 fachliche Ereignisse,
30 an den Bot adressierte Angebote und eine Karte mit 6.144 Geländefeldern.
Sie wird über Hauptmenü, Spiel laden, tatsächliche Auswahl und Weiter geöffnet.
Nach Fortsetzen werden alle 30 Angebote vom normalen Bot-Koordinator
verbindlich beantwortet. Pause, persistierter Zustand, Beenden und erneutes
Laden über die Navigation werden geprüft. Der gespeicherte Verlauf muss genau
50.030 Ereignisse enthalten und nach Wiederaufnahme unverändert bleiben.
Zusätzliche Prüfungen verlangen auch die exakten ersten 50.000 Ereignisse und
die vollständigen 30.000 Legacy-Buchungen nach dem Laden.

Der erste Lauf deckte einen realen Ladefehler auf: `SELECT * FROM FachSpielstand`
lieferte eine einzelne Zeile, die nicht mehr in Androids CursorWindow passte
(`Row too big to fit into CursorWindow`). Dadurch brach die Beobachtung der
Spielstandliste ab. Der Spielstand war gespeichert, konnte aber nicht über
die Oberfläche ausgewählt werden. Die Lastdaten wurden beibehalten.

Der DAO beobachtet jetzt zunächst nur die kleinen Spielstand-IDs. Jeder
Spielstand wird anschließend in einer zusammenhängenden Lese-Transaktion
über Kopf/Längen und SQL-`substr`-Stücke rekonstruiert. Pro Feld enthält eine
Cursorzeile höchstens 65.536 Unicode-Codepunkte; selbst vier vollständig
vierbytebreite Felder bleiben gemeinsam bei höchstens 1 MiB Nutzdaten.
SQLite-Längen und Stückpositionen verwenden dieselbe Codepunktzählung.
Vorhandene Datenbankspalten und gespeicherte Formate bleiben unverändert;
eine Schemamigration ist nicht erforderlich. JSON-Lesen/-Schreiben und die
Übersichtsbeobachtung werden im Adapter ausdrücklich auf IO ausgeführt.
Die vorhandene Behandlung nicht rekonstruierbarer Spielstände bleibt erhalten.

Ein weiterer Lauf erreichte die 3D-Ansicht, aber der sichtbare Fortsetzen-Knopf
reagierte nicht. Der Screenshot und die Semantikgrenzen zeigten die Ursache:
Die darüber liegende horizontale Rohstoffleiste beanspruchte mit
`fillMaxWidth` auch ihre transparente Restfläche und fing dort Eingaben ab.
Sie wird jetzt links verankert und auf ihre tatsächliche Inhaltsbreite
begrenzt; ihre sichtbaren Elemente behalten auf dem getesteten Tablet ihre
Position. Nach dieser Korrektur besteht der vollständige neue Navigationslauf
mit allen 30 Bot-Reaktionen, anschließendem Speichern, Beenden und Wiederladen.
Andere Fenster-/Schriftgrößen der vollständigen Navigation bleiben separat zu
prüfen; der frühere 300-dp-/Schriftfaktor-2-Test bezog sich auf die Bot-Leiste.

Vergleichsbasis nach Cursor-/HUD-Korrektur, vor der letzten Snapshot-Optimierung:
135 Activity-Bilder, p95 45,79 ms, Maximum 167,63 ms, 77 Bilder über dem
120-Hz-Budget und ein verlorener FrameMetrics-Bericht. Die im Abstand von
16 ms angeforderte Main-Looper-Probe meldete p95 43,87 ms und Maximum
176,04 ms; dies sind Callback-Abstände, keine Renderzeiten. Pause bis sichtbar
bestätigt einschließlich echter Testeingabe: 115,3 ms. Der Messabschnitt
umfasst außerdem das Warten auf die abschließende Persistenz und Testabfragen;
er belegt deutlich verbleibende Verzögerungen, keine flüssige Gesamtansicht.
Die Übersichtsrekonstruktion und wiederholten Speicheraufträge benötigen
weitere getrennte Messungen.

Im Speicherkoordinator wurde zusätzlich ein unnötiges vollständiges Replay
entfernt: Nach jedem IO-Speichern berechnete `GespeichertesSpiel.zuUebersicht()`
die gesamte Historie erneut im aufrufenden UI-Kontext. Der Sicherungsauftrag
enthält jetzt bereits die Übersicht aus dem vorhandenen autoritativen
Sitzungszustand. `sicherungsSnapshot` erfasst Nutzdaten und Übersicht unter
derselben Sitzungssperre; spätere Änderungen der UI-Arbeitsbereiche oder
Bot-Pause können frühere Aufträge nicht verändern. Zwei neue JVM-Tests prüfen
50.000 vollständige Ereignisse, den gegen unabhängiges Replay verglichenen
Zustand/die Übersicht und den Erhalt früherer Arbeitsbereiche/Botpausen.

Die Android-Room-Regressionsprüfungen wurden ergänzt: eine einzelne Spalte
über 2 MiB plus weitere große Unicode-Spalten müssen vollständig geladen
werden; die laufende Übersicht muss auch bei Änderung einer vorhandenen ID
aktualisiert werden. Diese Tests sind erfolgreich gebaut, nach dem
Verbindungsverlust des Tablets aber noch nicht auf Android ausgeführt.
Eine ergänzende lokale SQLite-Prüfung mit 6.420.008 UTF-8-Bytes erhält alle
Unicode-Felder und bleibt während einer konkurrierenden Schreibrevision
innerhalb der Lesetransaktion konsistent. Die größte gelesene Stückzeile
enthält dabei 463.669 Bytes. Room erzeugt für den DAO tatsächlich
`performInTransactionSuspending`. Diese lokalen Nachweise ersetzen die
Android-Cursor-/Room-Regression nicht.

Der abschließende Tablet-Vergleich nach der Snapshot-Optimierung konnte nicht
starten: adb meldet kein verbundenes Gerät. Ein ausschließlich unter `/tmp`
vorbereiteter Android-16-Emulator konnte trotz nutzbarem KVM weder mit
SwiftShader noch ohne GPU/Vulkan starten; beide Prozesse endeten mit einem
nativen Segmentation Fault. Es gibt daher keinen neuen Android-Gesamtlauf und
keinen belastbaren Nachher-Leistungswert für die letzte Optimierung.
Android-JVM-Unit-Tests, Application-Unit-Tests, Architekturprüfung und der
Build beider Android-Testpakete bestehen nach den letzten Änderungen.


### Automatische Speicherzwischenstände ohne wachsenden Schreibstau

Die Speicherprüfung zeigte außerdem, dass jeder automatische Auftrag die
Warteschlange bis zur Datenbank durchlief, selbst wenn längst ein neuerer
vollständiger Snapshot desselben Spiels wartete. Die bisherige
Änderungsnummer verhinderte nur ein Zurückschreiben hinter eine bereits
persistierte Revision; sie übersprang keine überholten wartenden Zwischenstände.

`SpielstandAblageReihenfolge` merkt deshalb pro Spiel die höchste vorbereitete
Auftragsnummer vor. Innerhalb der bestehenden seriellen Schreibsperre werden
überholte automatische Zwischenstände vor Serialisierung und Datenbankzugriff
übersprungen. Ein bereits laufender Schreibvorgang wird vollständig beendet.
Die letzte vorbereitete Vollsicherung bleibt in der Warteschlange; es werden
keine Ereignislisten zusammengekürzt oder inkrementelle Teilzustände verworfen.
Die Nummern gehören zu Speicheraufträgen, nicht zur Anzahl fachlicher Ereignisse:
Ein neuerer Auftrag nach Rückgängig darf deshalb auch eine kürzere Historie
sichern.

Verbindliche Aufträge für Spielanlage, Beenden und Löschen werden von dieser
Zusammenfassung ausgenommen. Insbesondere darf Beenden nicht bereits deshalb
als erfolgreich zurückkehren, weil ein neuerer Auftrag erst vorgemerkt ist.
Entweder ist der angeforderte Stand tatsächlich geschrieben oder eine neuere
Änderung desselben Spiels wurde schon erfolgreich persistiert. Löschaufträge
werden ebenfalls vorgemerkt; verspätete ältere Sicherungen können sie nicht
rückgängig machen. Fehlgeschlagene Schreibvorgänge werden nicht als erfolgreich
geführt, und die Schreibsperre wird für Wiederholungen freigegeben.

Sechs JVM-Regressionsprüfungen testen die tatsächlich im Koordinator verwendete
Reihenfolge mit konkurrierenden Coroutines und kontrolliert angehaltenem
Schreibvorgang:

- 100 vorbereitete Vollsnapshots eines Spiels, davon einer bereits in Arbeit:
  Genau die laufende und die letzte Sicherung werden geschrieben; die letzte
  enthält den vollständigen Verlauf. Ein anderer Spielstand wird unabhängig
  von dessen höherer globaler Auftragsnummer ebenfalls gespeichert.
- Ein verbindlicher Abschluss wartet auf die tatsächliche Schreibfreigabe,
  auch wenn eine neuere Sicherung nur vorgemerkt ist.
- Eine verspätete alte Vorbereitung oder Sicherung kann keine neuere
  Vorbereitung bzw. bereits geschriebene Revision verdrängen.
- Löschen schützt vor Wiederherstellung durch ältere noch eintreffende Aufträge.
- Schreibfehler erreichen den Aufrufer, ohne erfolgreiche Speicherung
  vorzutäuschen oder die Wiederholung zu blockieren.
- Echte SpielSitzung-Snapshots vor und nach Rückgängig sichern den neueren,
  kürzeren Verlauf korrekt; eine alte längere Historie wird nicht bevorzugt.

Die sechs Prüfungen und die übrigen Unit-Tests der Messvariante sowie
Application-Unit-Tests und Architekturprüfung bestehen. Der normale
Debug-Unit-Lauf einschließlich aller sechs neuen Fälle und die vollständigen
App-/Android-Testpakete bestehen ebenfalls. Die Aussage über zwei Schreibvorgänge bezieht sich auf den
kontrollierten JVM-Staufall; daraus wird keine Android-Beschleunigungsquote
oder Bildrate abgeleitet. Im großen echten Navigationsablauf müssen noch
Schreibanzahl, Persistenzabschluss und Bildzeiten nachgemessen werden.
Das Tablet ist weiterhin weder über USB-adb noch über einen vorhandenen
mDNS-Debugdienst erreichbar. Der neue 59er-Android-Gesamtlauf und die
Room-Regressionstests bleiben offen.

Ein weiterer zu messender Speicherengpass bleibt sichtbar: Die Room-
Übersichtsbeobachtung lädt bei einer Tabellenänderung weiterhin alle gespeicherten
Spielstände erneut. Die bisherige
10.000-Einträge-Prüfung testete die UI-Liste mit vorbereiteten Übersichten,
keinen entsprechend großen realen Room-Bestand. Dieser Datenbank-/UI-Pfad
muss zusätzlich mit vielen tatsächlichen Archiven gemessen und optimiert werden.

### Archivübersichten sequenziell auswerten und wiederverwenden

Die Übersichtsbeobachtung verarbeitet jetzt jeden geladenen Datensatz sofort,
statt zunächst sämtliche JSON-Nutzdaten im Speicher zu sammeln. Pro Flow-Sammler
werden nur SHA-256-Prüfsummen und fertige Übersichten gehalten. Die Prüfsumme
berücksichtigt ID, Formatversion und alle vier JSON-Felder mit eindeutigen
Feldgrenzen. Unveränderte Archive benötigen dadurch kein erneutes Dekodieren
und Replay. Gelöschte Einträge werden aus dem Cache entfernt. Bei höchstens
einem Archiv wird direkt ausgewertet, ohne zusätzliche Prüfsummenarbeit.
Datenbankschema und Speicherformat bleiben unverändert.

Sechs neue JVM-Tests bestehen, darunter 10.000 serialisierte Archive mit je
50 Ereignissen und sieben Spielern. Zwei Abfragen mit einer einzelnen Änderung
führen zu 10.001 Auswertungen; sämtliche Ergebnisse entsprechen einer unabhängig
dekodierten und rekonstruierten Referenzliste. Weitere Fälle prüfen sequenzielle
Verarbeitung, Löschung, defekte und korrigierte Inhalte, alle gespeicherten
Felder, Feldgrenzen, Unicode sowie ein einzelnes Archiv mit 50.000 Ereignissen.

Im JVM-Lauf dauerte die erste Abfrage rund 860 ms, die Wiederholungsabfrage mit
einer Änderung rund 187 ms und die direkte Rekonstruktion aller Archive rund
464 ms. Diese Messung enthält weder SQL-Zugriffe noch Android-Darstellung.
Beide Abfragen laden zusammen weiterhin 20.000 Datensätze; Datenbanklesen und
Prüfsummen bleiben Arbeit pro Tabellenänderung. Ein realer Room-Bestand mit
10.000 Archiven muss weiterhin auf Android gemessen werden.

Die zusätzliche Android-Regression prüft bei zwei Archiven eine direkte
DAO-Änderung durch einen externen Schreiber bei unveränderten IDs und gleicher
JSON-Länge. Sie ist zusammen mit den App- und Android-Testpaketen erfolgreich
gebaut, aber noch nicht auf dem Gerät ausgeführt. Die App-Unit-Tests der
Messvariante und die Architekturprüfung bestehen ebenfalls.

### WLAN-Schuldenansicht mit großem Anleihenbestand

Die WLAN-Schuldenansicht verwendete eine scrollbare Column, die alle öffentlichen
Anleihen und sämtliche Finanzierungsschaltflächen gleichzeitig komponierte.
Sie verwendet jetzt eine gemeinsame LazyColumn mit stabilen Anleihe-IDs.
Die öffentliche Spielerliste wird weiterhin vollständig in Sitzreihenfolge
angezeigt; anschließend folgen alle vom Host gelieferten Finanzierungsaktionen.
Die Zuordnung einer Aktion zur Schaltfläche erfolgt erst für komponierte Zeilen.

`WlanSchuldenLastTest` erzeugt sieben Spieler mit insgesamt 7.000 Anleihen,
darunter 2.000 eigene Anleihen, 2.000 zugehörige Rückkaufaktionen und eine
Emissionsaktion. Er prüft den letzten Anleiheeintrag, die exakte Aktionsübergabe
für letzten Rückkauf und Emission, geänderte Beträge bei unveränderter Anleihe-ID,
den neuen Rückkaufpreis nach einer Host-Aktualisierung und den vollständigen
Wechsel auf eine leere Beobachtung. Zusätzlich wird geprüft, dass anfangs nur
ein kleiner Teil der Karten Semantikknoten besitzt. Das Testlayout verwendet
höchstens 360 dp Breite, dunkles Theme und 200 % Schrift.

Android-Testpaket, App-Unit-Tests der Messvariante und Architekturprüfung sind
erfolgreich gebaut bzw. ausgeführt. Die neue Geräteprüfung ist noch nicht
ausgeführt, da adb weiterhin kein verbundenes Gerät meldet. Der Test protokolliert
die Öffnungszeit mit Teststeuerung; Bildzeiten, echte Engine-Ausführung dieser
Aktionen und die vollständige Strecke mit zwei WLAN-Clients bleiben erforderlich.

### WLAN-Entwürfe gegen große Aktionslisten prüfen

Die Entwurfsvalidierung suchte pro Aktionsentwurf erneut linear in allen erlaubten
Aktionen und erzeugte deren Textdarstellung wiederholt. Der gemeinsame
Event-Reducer rief zudem dasselbe Gültigkeitsprädikat zweimal pro Entwurf auf.
`WlanAktionsIndex` erstellt jetzt pro unveränderter Aktionsliste bei Bedarf
eine Zuordnung der Textschlüssel und eine Menge der Kartenwerkzeuge. Auch die
aktive Kartenauswahl und die Auflösung eines geöffneten Aktionsentwurfs verwenden
diesen Index. Bei identischen Textschlüsseln bleibt wie bisher der erste Eintrag
maßgeblich; ohne entsprechende Entwürfe werden die Textschlüssel nicht aufgebaut.
Das Gültigkeitsprädikat wird nur einmal pro zu prüfendem Event ausgeführt.

Ein zusätzlicher Effect prüft den aktuellen lokalen Arbeitsbereich bei einer
neuen Spielrevision oder erlaubten Aktionsliste. Die bisherige Prüfung hing nur
an Host-Arbeitsbereich, Spieler, Zug und Phase und konnte Änderungen innerhalb
derselben Phase übersehen. Die neue Prüfung lädt dabei keinen älteren
Host-Arbeitsbereich über lokale Eingaben. Synchronisation und Phasenabgleich
bleiben im bisherigen Effect.

Drei neue JVM-Tests bestehen. Der große Fall umfasst 10.000 Rückkaufaktionen,
6.144 Bauaktionen und alle 64 möglichen Events mit gültigen und ungültigen
Aktions-/Kartenentwürfen sowie Daten-, Handels-, Finanzierungs- und Phasenevents.
Die gesamte Ergebnisstruktur stimmt mit einer linearen Referenzsuche überein.
Weitere Fälle prüfen Entzug und erneute Erteilung einer Erlaubnis, geänderte
Rückkaufpreise, Erhalt lokaler Eingaben und ursprünglicher Basisrevisionen,
fehlende Schlüssel und doppelte Aktionen.

JVM-Einzelmessung: lineare Referenzsuche rund 232 ms, erster Indexaufbau samt
Validierung rund 9,5 ms, erneute Validierung mit bestehendem Index rund 0,04 ms.
Die Läufe haben unterschiedliche Aufwärmung; daraus folgt keine belastbare
Beschleunigungsquote. Dies sind keine Android-Bildzeiten. Die vollständigen
App-Unit-Tests der Messvariante und Architekturprüfung bestehen. App und
Android-Testpaket sind mit der neuen Prüfung erfolgreich gebaut. Die Ausführung des
WLAN-HUDs bei laufenden Host-Aktualisierungen auf zwei Geräten bleibt offen.

### Allgemeine WLAN-Aktionen und echte HUD-Aktualisierung

Auch die allgemeine WLAN-Aktionsansicht verwendete eine scrollbare Column mit
sämtlichen direkten Aktionen. Sie verwendet jetzt eine LazyColumn mit den
allgemeinen Aktionen, Überschriften, dem Zughinweis und den gruppierten
Kriegswerkzeugen. Die Aktionsbeschriftung wird nur für komponierte Zeilen
ermittelt. Die vollständige Aktionsliste und die Gruppierung ortsgebundener
Kriegsaktionen bleiben erhalten.

Zwei neue Android-Tests in `WlanArbeitsbereichLastTest` verwenden den echten
`WlanPartieHud`, dessen Compose-Effects, Event-Host und Aktionsentwürfe:

- 10.000 erlaubte Aktionen und 64 Events: Den aktiven Vertrag über „Übernehmen“
  exakt weiterreichen, seinen Entwurf lokal schließen, dann bei unverändertem
  Host-Arbeitsbereich und gleicher Phase alle Aktionen entziehen und wieder
  erlauben. Die restlichen 63 Events, lokale Schließung, Handelsmenge und
  ursprünglichen Basisrevisionen müssen erhalten bleiben; 62 Aktionsentwürfe
  werden ungültig und anschließend wieder gültig.
- 10.000 direkte Vertragsaktionen und 6.144 ortsgebundene Panzerbauaktionen:
  Den letzten Vertrag über die allgemeine Aktionsliste erreichen, als Entwurf
  öffnen und exakt weiterreichen; danach über Minimieren und die Seitenleiste
  zur Phase zurückkehren und das gruppierte Panzerwerkzeug öffnen. Anfangs
  dürfen nur wenige der 10.000 Vertragszeilen als Semantikknoten vorhanden sein.

Beide Tests sind erfolgreich im Android-Testpaket gebaut. App-Paket,
App-Unit-Tests der Messvariante und Architekturprüfung bestehen ebenfalls.
Die Tests verwenden eine Beobachtung ohne Karte, um die tatsächliche HUD-
Aktualisierung isoliert vom nativen Renderer zu prüfen; Netzwerktransport,
Engine-Ausführung und 3D sind damit nicht nachgewiesen. Da adb weiterhin kein
verbundenes Gerät meldet, sind beide Geräteprüfungen noch nicht ausgeführt.
Öffnungs-/Scrollbildzeiten, UI-Aktualisierung während nativer Darstellung und
die Strecke mit zwei realen WLAN-Clients bleiben zu messen.

### Kartenaufbereitung bei HUD-Änderungen wiederverwenden

`SpielUiBildschirm` bereitete das vollständige 3D-Modell bislang bei jeder
Rekomposition erneut aus der Kartenbeobachtung auf. Außerdem wurden der
Aktionskatalog wiederholt nach Karten-/Globalaktionen und dem ausgewählten Ort
gefiltert; die Trefferauswahl durchsuchte für bis zu drei Kandidaten alle
Kartenaktionen. Der vom WLAN-HUD übergebene Filter entstand ebenfalls als neue
Lambda bei jeder Rekomposition.

Der vollständige Interaktionskatalog wird jetzt getrennt vom Sichtbarkeitsfilter
wiederverwendet. Der WLAN-Filter bleibt bei unverändertem Kartenwerkzeug gleich.
Ein `SpielKartenAktionsIndex` gruppiert den sichtbaren Katalog nach Kartenort und
hält globale Aktionen separat. Die Reihenfolge der Alternativen und doppelte
Einträge bleiben erhalten. Interne Aktionen bleiben ausgeblendet; bei einem
Treffer gewinnt weiterhin der erste bedienbare Kandidat in Feld-/Eck-/Kanten-
Reihenfolge, ersatzweise der erste getroffene Ort. Entfernte Aktionsorte löschen
die lokale Auswahl wie bisher.

Das 3D-Modell wird bei gleicher Kartenbeobachtung, Spieler-ID-Reihenfolge und
Hervorhebung mit Compose `remember` wiederverwendet. Änderungen dieser Eingaben
bereiten es erneut auf. Statusmeldungen, ausstehende Aktionen und das Öffnen
anderer HUD-Events benötigen dadurch kein neues vollständiges Kartenmodell.

Drei neue JVM-Tests bestehen: 6.144 Feldaktionen und 10.000 Bewegungsalternativen
plus zwei globale Aktionen; sämtliche Feldaktionen, die vollständige Menge
aller Kartenaktionen, Reihenfolge der Alternativen an 100 Kanten und globale
Aktionen werden geprüft. Weitere Fälle prüfen Trefferpriorität, Entzug eines
Orts bei unverändertem altem Index, leere Treffer, interne Aktionen und doppelte
Alternativen. Für 1.000 wiederholte Trefferauswahlen stimmten die Ergebnisse mit
der bisherigen linearen Referenz überein. JVM-Einzelmessung: rund 134 ms für die
Referenz und 0,26 ms mit vorhandenem Index; keine Android-Bildzeit und kein
Nachweis für native Bildraten.

Alle App-Unit-Tests der Messvariante, Architekturprüfung sowie App- und Android-
Testpaket-Build bestehen. Das Tablet ist weiterhin nicht verbunden. Native
Messungen bei großen Karten, schnellen HUD-Wechseln und neuen Beobachtungen
einschließlich Farb-/Besitz-/Auswahländerungen bleiben erforderlich. Insbesondere
ist die tatsächliche Compose-/Renderer-Wiederverwendung noch auf Android zu prüfen.

### Große Spielstände über den tatsächlichen HTTP-Transport

Der Endpunkt für erlaubte Aktionen lud denselben vollständigen Spielstand zweimal:
einmal für die Revision und erneut über `SpielDienst.erlaubteAktionen`. Er
verwendet jetzt die bereits geladene und auf Kompatibilität geprüfte Sicherung
auch zur Sitzungsrekonstruktion und Aktionsauswertung. Damit entfällt ein
vollständiger Ablagezugriff einschließlich möglicher Room-/JSON-Arbeit pro
Aktionsabfrage. Revision und Aktionsliste stammen aus demselben Snapshot.

`AktionsAntwortSnapshotTest` prüft dies mit sieben Spielern und 50.000 Ereignissen.
Die Ablage wird unmittelbar nach Rückgabe des ersten gelesenen Snapshots auf
einen anderen aktiven Spieler und eine neuere Revision umgestellt. Die Antwort
muss dennoch alte Revision und alte Aktionen enthalten; erst die nächste
Abfrage liefert die neue Kombination. Beide Abfragen laden genau einmal.
Die beiden erwarteten Aktionslisten werden unabhängig über die echte Engine
ermittelt und unterscheiden sich nachweislich.

`WlanTransportLastTest` verwendet den echten `WlanSpielHost`, zwei getrennte
`WlanSpielClient`-Instanzen, TCP-Loopback, HTTP-Router und Netzwerkdienst.
Die Testablage kodiert und dekodiert bei jedem Zugriff vollständige JSON-
Spielstände; sie ist weder Room noch ein Dateisystemtest. Geprüft werden:

- Sieben Spieler und ein vollständig erhaltener Verlauf mit 50.000 Ereignissen.
- Zwei private Arbeitsbereiche mit je 64 echten UI-Kartenentwürfen und je
  100 ausgewählten Truppen-IDs pro Entwurf; jeder Bereich umfasst 136.605 Byte.
  Die Antworten werden vollständig mit dem tatsächlichen UI-Codec dekodiert
  und mit dem ursprünglichen Arbeitsbereich verglichen.
- Drei parallele Abfragebündel je Client für Beobachtung, erlaubte Aktionen und
  Arbeitsbereich. Aktionen werden gegen die echte Engine geprüft; Sitzungs-
  spieler, Revision und private Inhalte müssen korrekt bleiben. Ein gezielter
  HTTP-Zugriff auf den fremden Arbeitsbereich wird abgelehnt.
- Eine tatsächlich über HTTP geplante Spielstiländerung, ihre private Vorschau,
  die unveränderte öffentliche Sicht des zweiten Clients und die idempotente
  Wiederholung derselben Kommando-ID. Der gespeicherte Verlauf bleibt exakt
  erhalten, ebenso beide Arbeitsbereiche.

Beide neuen Tests bestehen. Die sechs Abfragebündel dauerten im JVM-Einzellauf
zusammen rund 550 ms einschließlich Testvergleichen und Referenzauswertung;
dies ist keine reine HTTP-Latenz und kein Android-Flüssigkeitsnachweis.
Alle Netzwerkmodul-Tests, App-Unit-Tests der Messvariante und Architekturprüfung
bestehen. App- und Android-Testpaket sind mit der geänderten Netzwerkantwort
erfolgreich gebaut. Physische WLAN-Verbindung, Room unter parallelen Schreib-
zugriffen, große Kartenbeobachtungen und Android-Bildzeiten bleiben offen.

### WLAN-UI-Projektion ohne wiederholte DTO-Dekodierung

Der `WlanSpielUiSitzung`-Collector wandelte bei jeder Änderung des WLAN-Zustands
sämtliche Aktions-DTOs in Domainaktionen um, auch bei unveränderter Liste und
reinen Arbeitsbereichs-/Statusänderungen. Die neue sitzungsgebundene
`WlanSpielUiProjektion` hält nur die letzte passende DTO-/Domainliste und
verwendet sie bei gleichem Inhalt erneut. Eine geänderte Aktion erzeugt eine
neue vollständige Liste; zuvor ausgegebene Listen bleiben unverändert.
Der Collector läuft ausdrücklich auf `Dispatchers.Default`, sodass diese
Aufbereitung nicht im geerbten Compose-Main-Scope erfolgt.

Beobachtung und Aktionen werden außerdem nach Spiel, betrachtendem Spieler und
Spielrevision abgeglichen. Die angezeigte Revision stammt aus der passenden
Beobachtung. Aktionen mit abweichender Revision oder Spieler-/Spiel-ID werden
vorübergehend nicht angeboten, bis wieder passende Daten vorliegen. Eine
Beobachtung ohne Sitzung oder mit abweichender Spiel-/Spielerkennung wird nicht angezeigt.
Der vorhandene regelmäßige Netzwerkabruf bleibt erhalten. Dies ersetzt keinen
atomaren kombinierten Server-Endpunkt und verhindert nicht jede mögliche
Reihenfolgevertauschung zwischen gleichzeitig laufenden Netzwerkabrufen.

Drei neue JVM-Tests bestehen:

- 16.144 Aktionen, 100 Arbeitsbereichsänderungen und eine vollständig aus JSON
  neu dekodierte, aber inhaltlich gleiche DTO-Liste: dieselbe Domainliste wird
  wiederverwendet. Ein geänderter Rückkaufpreis erscheint anschließend exakt,
  ohne den alten Snapshot zu verändern.
- Ältere und neuere Aktionsrevisionen, falsche Spiel-/Spieler-IDs, Sitzungswechsel,
  fehlende Sitzung sowie Fehler-/Trennzustände: unpassende Aktionen bleiben leer,
  die Beobachtungsrevision wird nicht durch eine fremde Aktionsrevision ersetzt.
  Nach passenden Daten werden die erlaubten Aktionen wieder angeboten.
- Der tatsächliche `WlanSpielUiSitzung`-Adapter verarbeitet einen injizierten
  StateFlow mit 10.000 Aktionen und 20 nacheinander abgewarteten Aktualisierungen.
  Die Liste bleibt identisch; bei gemischten Revisionen wird sie geleert und nach
  passender Beobachtung wiederhergestellt. Der Test verwendet den echten
  Collector, ohne Android-Runtime oder den globalen Netzwerkzustand zu verändern.

Die vollständigen App-Unit-Tests der Messvariante und Architekturprüfung bestehen.
App und Android-Testpaket sind mit dem geänderten Adapter erfolgreich gebaut. Die Prüfungen
belegen Wiederverwendung und Datenzuordnung, keine Android-Bildzeiten. Gerätelauf,
parallele tatsächliche Poll-/Aktionsaufrufe, Wechsel während laufender Requests
und native Darstellung unter Last bleiben erforderlich.

### Verspätete WLAN-Antworten ohne Rücksprung der Oberfläche

Die Laufzeit übernahm bisher jedes abgeschlossene Abfragebündel ungeprüft in
den gerade aktuellen Zustand. Ein langsamer Abruf konnte dadurch eine neuere
Beobachtung oder einen inzwischen gespeicherten Arbeitsbereich zurücksetzen.
Nach Verlassen oder Spielerwechsel konnten alte Antworten erneut sichtbare
Daten setzen. Auch Fehler alter Abrufe wurden der aktuellen Verbindung zugeordnet.

Die Übernahme verwendet jetzt ein atomares StateFlow-Update. Clientinstanz,
Sitzungstoken, Spiel und betrachteter Spieler müssen noch zum ursprünglichen
Aufruf passen. Beobachtungs-, Aktions- und Arbeitsbereichsrevision werden
unabhängig nur vorwärts übernommen; gleiche Revisionen behalten die bereits
vorhandenen Objekte. Ein älterer Spielabruf darf weiterhin einen tatsächlich
neueren Arbeitsbereich liefern, ohne Spiel-/Aktionsdaten zurückzusetzen.
Speicherantworten des Arbeitsbereichs erhalten dieselbe Sitzungs- und
Revisionsprüfung. Erfolgreiche aktuelle Abfragen können einen vorübergehenden
Fehler auch bei unverändertem Spielstand zurücknehmen. Alte Verbindungsfehler
werden nach Client-/Sitzungswechsel ignoriert. Coroutine-Abbruch wird bei
Aktualisierung und Arbeitsbereichsspeicherung weitergereicht.

Vier neue JVM-Tests prüfen Rücksprünge der drei unabhängigen Revisionen,
Speichern während eines älteren Abrufs, Trennung, Neuanmeldung, Spieler-/Spiel-
wechsel, falsche Antwortkennungen und Fehlererholung. Der Konkurrenzfall lässt
100 angehaltene Abfrageergebnisse über mehrere Coroutines konkurrieren und
verwendet je 64 synthetische JSON-Eventobjekte. Eine separat gespeicherte
Arbeitsbereichsrevision 2000 muss unverändert erhalten bleiben; Spiel- und
Aktionsrevision enden jeweils bei 100. Bei jeder Übernahme wird geprüft, dass
keine der drei Revisionen sinkt.

Zusätzlich prüft `WlanTransportLastTest` die tatsächliche globale WLAN-Laufzeit
über echten HTTP-Host und Client mit 50.000 gespeicherten Ereignissen: Nach
erfolgreichem Beitritt wird ein weiterer Ablagezugriff kontrolliert angehalten,
die Verbindung verlassen und die alte Antwort erst danach freigegeben.
Sitzung, Beobachtung, Aktionen und Arbeitsbereich müssen leer bleiben, ohne
neuen Verbindungsfehler. Damit ist die Laufzeitverdrahtung dieses Trennfalls
ausgeführt, nicht nur die isolierte Übernahmefunktion.

Alle fünf ergänzten Tests, die übrigen App-Unit-Tests der Messvariante und
Architekturprüfung bestehen. App und Android-Testpaket sind erfolgreich gebaut.
Die Tests belegen Zustandsreihenfolge und Inhaltserhalt im JVM-/HTTP-Lauf,
keine flüssigen Android-Bildzeiten. Funkverbindung, echte Gerätewechsel,
weitere überlappende Aktions-/Planaufrufe und große native Darstellung bleiben
zu prüfen; das Tablet ist weiterhin nicht verbunden.

### WLAN-Marktplatz mit vielen Handelsaktionen

Der WLAN-Marktplatz komponierte bislang alle Handelsangebot-Schaltflächen in
einer scrollbaren Column. Er verwendet jetzt eine gemeinsame LazyColumn für
Preishistorie, Rohstoffpreise, Bauwerkzeuge und Handelsaktionen. Alle Aktionen
bleiben erreichbar; ihre Beschriftung wird erst für komponierte Zeilen erzeugt.
Die Bauwerkzeuge werden in einem Durchlauf mit ihrer jeweils ersten Aktion
zusammengefasst, statt je Werkzeug erneut die gesamte Aktionsliste zu durchsuchen.
Der Bauhinweis bezieht sich nun auf tatsächliche Bauwerkzeuge, auch wenn nur
Kriegswerkzeuge in der erlaubten Liste vorkommen.

Diagrammmodell, Legendenauswahl, Vico-Zoom und horizontale Diagrammposition
werden oberhalb des Lazy-Eintrags gehalten. Beim vollständigen Wegscrollen
wird dadurch nicht allein wegen des Eintragsrecyclings eine neue Filter- oder
Zoomauswahl angelegt. Die visuelle Diagrammkomposition bleibt im Listeneintrag.
Änderungen der Historie oder der sichtbaren Reihen erzeugen weiterhin ein
passendes Modell mit den vollständigen Daten.

Der neue `WlanMarktplatzLastTest` verwendet sieben Spieler, zehn Rohstoffe,
1.000 Preisrunden, 6.144 Bauaktionen für ein gruppiertes Geschäftsbank-Werkzeug
und 10.000 konkrete Handelsaktionen. Er prüft das Ausblenden der Holzkurve,
Zoom und horizontales Verschieben per Touch, die Werkzeugübergabe, den letzten
Handelscallback, einen geänderten Preis bei gleicher Zeilenposition und den
Erhalt der Diagrammzustände nach vollständigem Wegscrollen zum letzten Eintrag.
Die Diagrammkomposition muss am Listenende fehlen; anfangs dürfen nur wenige
der 10.000 Handelsschaltflächen als Semantikknoten vorhanden sein.

App-Unit-Tests der Messvariante, Architekturprüfung, App-Paket und Android-
Testpaket-Build bestehen. Der neue Gerätetest ist nur kompiliert und paketiert;
seine Laufzeitbehauptungen sind noch nicht nachgewiesen. Das Tablet ist weiterhin
nicht verbunden. Diagrammgesten, Zustandserhalt beim Recycling, exakte Callbacks
und Öffnungs-/Scrollbildzeiten müssen noch auf Android ausgeführt werden.

### Vollständige Preisreihen bei Legendenauswahl wiederverwenden

Die WLAN-Preishistorie suchte bei jeder Legendenauswahl erneut für jeden sichtbaren
Rohstoff in sämtlichen Snapshots, rechnete die Geldwerte um und erzeugte zuerst
Paarlisten und anschließend separate X-/Y-Listen. Der Referenzlauf mit 10.000
Snapshots und 20 wechselnden Auswahlen verarbeitete 1.330.000 Punkte in rund
118 ms auf der JVM. Er enthielt die Datenaufbereitung, keinen Vico-/Android-Renderlauf.

`wlanPreisReihen` bereitet jetzt alle vollständigen Rohstoffreihen einmal pro
inhaltlich geänderter Historie auf. Die Legendenauswahl verwendet diese X-/Y-
Listen direkt. Reihenfolge und Zeitachsenpositionen bleiben unverändert;
fehlende Rohstoffwerte werden weiterhin ausgelassen, bei doppelten Werten
innerhalb eines Snapshots gewinnt wie zuvor der erste. Das Diagrammmodell
wird bei geänderter Auswahl weiterhin neu erstellt. Es wird weder eine Kurve
ausgedünnt noch der Zeitraum begrenzt. Die aktuellen numerischen Reihen werden
zusätzlich gehalten; bei einer neuen Historie erfolgt ein vollständiger Neuaufbau.

Vier neue JVM-Tests bestehen: 10.000 Snapshots mit zehn Rohstoffen und 20
wechselnden Auswahlen werden vollständig gegen die bisherige Berechnung
verglichen. Weitere Fälle prüfen Lücken, doppelte Rohstoffe, unsortierte und
gleiche Zeitpunkte, leere Historien, sehr große positive/negative Geldwerte
einschließlich der bisherigen Begrenzung auf endliche Diagrammwerte sowie
unveränderte ältere Reihen nach einer Historienänderung.

Im Vergleichslauf benötigte die wiederholte Referenzaufbereitung rund 116 ms,
die einmalige Vorbereitung rund 19,5 ms und die anschließenden 20 Auswahlen
vorhandener Reihen rund 0,07 ms. Aufwärmung und Arbeitsumfang unterscheiden sich;
daraus folgt keine belastbare Beschleunigungsquote. Bei diesem Messstand war der erste Aufbau
weiterhin synchroner Öffnungsaufwand und musste insbesondere auf Android
gemessen werden; auch Vico-Modellaufbau und native Darstellung sind darin
nicht enthalten. App-Unit-Tests der Messvariante, Architekturprüfung sowie
App- und Android-Testpaket-Build bestehen. Das Gesamtziel bleibt unbewiesen.

### Ersten Preis- und Diagrammaufbau im Hintergrund ausführen

Die numerischen Preisreihen und der vollständige Vico-Modellaufbau werden jetzt
über zwei Compose-Producer auf `Dispatchers.Default` berechnet. Während des
Aufbaus zeigt der Marktplatz „Preisentwicklung wird geladen …“. Preis-/Bau-/
Handelszeilen und die Legendenauswahl bleiben im normalen UI-Aufbau. Die bisher
gemessene CPU-Arbeit entfällt dadurch nicht; sie wird vom Kompositionsthread
verlagert. Vico-Zeichnen, Layout und Darstellung bleiben davon getrennt.

Jede inhaltlich neue Historie erhält einen eigenen Producer-Zustand mit zunächst
leerem Ergebnis. Auch eine neue Auswahl von Datenreihen beginnt mit leerem
Modell. Die alten Producer verlassen beim Schlüsselwechsel die Komposition;
ihre Ergebnisse können deshalb kein Modell für andere Eingaben veröffentlichen.
Legendenauswahl, Zoom und Diagrammposition liegen weiterhin außerhalb dieser
Producer-Schlüssel und des recycelten Listeneintrags. Der Android-Marktplatztest
wartet nun ausdrücklich auf das fertige Diagramm vor den Touch-Gesten.

Ein neuer JVM-Test verwendet einen echten Compose-Recomposer, echte Snapshots,
einen gesteuerten FrameClock und die tatsächlichen Producer sowie Vico-Modelle.
Er prüft 10.000 Snapshots, einen Rohstofffilterwechsel, eine neue Historie und
zehn rasch folgende Historienwechsel. Erste Ergebnisse neuer Eingaben dürfen
kein altes Modell enthalten. Jede veröffentlichte Zahlenreihe und jedes Modell
muss zur zugehörigen Historie und Rohstoffauswahl passen; historische und
gepunktete Teilreihe behalten zusammen die erwarteten 10.001 Einträge.
Beim reinen Filterwechsel wird die vorbereitete Historie wiederverwendet.

Der Recomposer-Test benötigt im JVM-Testquellensatz eine No-op-Brücke für
`android.os.Trace.beginSection/endSection`, da der Android-Trace-Dienst dort
nicht existiert. Nur diese Tracing-Aufrufe sind ersetzt; Compose-Zustände,
Snapshots, Coroutine-Dispatcher und Vico-Datenmodelle werden tatsächlich
ausgeführt. Die Brücke gehört ausschließlich zu Unit-Tests und wird nicht in
App oder Android-Testpaket aufgenommen. Dieser Lauf ist kein Android-Rendering-
oder Tracing-Nachweis. Er besteht; die vier numerischen Preisreihentests bleiben
ebenfalls Teil der vollständigen App-Unit-Suite.
Die vollständige Suite der Messvariante, Architekturprüfung sowie App- und
Android-Testpaket-Build bestehen nach dieser Änderung.

Physische Geräteöffnung, Ladeanzeige unter Touch-Eingaben, Diagrammgesten nach
asynchronem Aufbau, Zustandserhalt beim Listenscrollen und Bildzeiten bleiben
zu prüfen. Das Tablet ist weiterhin nicht verbunden.

### Außenhandelsbilanz: Einheitenwechsel und leere Auswahl

Die WLAN-Außenhandelsbilanz durchsuchte den gesamten Verlauf für jede sichtbare
Reihe und bei jedem Wechsel zwischen Geld- und Stückdarstellung erneut. Die
Aufbereitung erstellt jetzt einmal pro Historie Geld- und Mengenreihen gemeinsam
im Hintergrund. Beide Einheiten teilen dieselbe vollständige X-Achse; die bereits
kumulierten Hostwerte werden unverändert übernommen und nicht nochmals addiert.
Fehlende Rohstoffwerte werden weiterhin als 0 dargestellt, bei Duplikaten gilt der erste
Eintrag. Reihenfolge, Vorzeichen und Rundenzahlen bleiben erhalten.

Preis- und Bilanzdiagramme verwenden nun dieselbe numerische Reihenstruktur und
denselben asynchronen Modellaufbau. Einheiten- und Legendenauswahl wählen daraus
die benötigten Reihen. Zoom und Diagrammposition liegen außerhalb des kurzzeitig
leeren Modellzustands. Sind alle Reihen ausgeblendet, wird statt eines ungültigen
Vico-Modells „Keine Rohstoffreihen ausgewählt.“ angezeigt. Der bisherige Aufruf
`LineCartesianLayerModel.build {}` ohne Reihen wirft nachweislich eine
`IllegalArgumentException`; der neue Modellaufbau liefert für diesen Fall null.

Vier neue JVM-Tests bestehen: sämtliche Geld-/Mengenwerte von 10.000 Runden und
zehn Rohstoffen gegen die bisherige Berechnung; Lücken, doppelte und unsortierte
Runden, doppelte Rohstoffwerte, unveränderte ältere Ergebnisse, leere Historie
und Legendenauswahl sowie sehr große Geldwerte und Int-Grenzwerte für Mengen.
Auch die bestehenden numerischen Preis- und Compose-Producer-Tests bestehen
nach der gemeinsamen Verwendung des Modellaufbaus.

`WlanAussenhandelLastTest` ist mit 10.000 Bilanzrunden im dunklen Theme gebaut.
Er prüft vollständige Punktzahlen, Pinch-Zoom und horizontales Verschieben,
Erhalt von Zoom und Position beim Stückwechsel, Ausblenden aller zehn Kurven,
erneutes Einblenden der Holzkurve, verkürzte Hosthistorie und den Wechsel auf
eine leere Historie. Er ist noch nicht auf Android ausgeführt. App-Unit-Suite
der Messvariante, Architekturprüfung sowie App- und Android-Testpaket-Build
bestehen. Tatsächliche Gestenwirkung, Zustandserhalt und Bildzeiten bleiben
offen, da das Tablet weiterhin nicht verbunden ist.

### Konflikte innerhalb großer Phasenpläne virtualisieren

Die Planungsliste war bereits lazy, komponierte aber globale Konflikte gemeinsam
im Kopfbereich und sämtliche Konflikte eines Planschritts innerhalb dessen
einziger Zeile. Damit konnten auch bei wenigen sichtbaren Listeneinträgen
tausende Textknoten gleichzeitig entstehen. Die Liste verwendet jetzt getrennte
Einträge für Schrittüberschrift, einzelne Konfliktmeldungen und Schrittaktionen.
Alle Meldungen bleiben in ihrer Reihenfolge sichtbar; Bearbeiten, Verwerfen
und Einigung-Aufheben behalten die ursprüngliche Eintrags-ID.

Die vorbereitete Zeilenliste verwendet stabile, nach Zeilenart und Eintrags-ID
getrennte Schlüssel. Konflikte ohne aktuelle Eintragszuordnung werden zusammen
mit den globalen Meldungen angezeigt, statt still wegzufallen. Die Vorbereitung
ist weiterhin synchron und muss beim Öffnen auf Android profiliert werden;
die Änderung begrenzt zunächst die tatsächlich komponierten Textblöcke.

Drei neue JVM-Tests bestehen. Der große Fall umfasst 1.000 Planschritte,
10.000 globale Konflikte und 10.000 Konflikte des letzten Schritts: Alle
22.000 Datenzeilen, vollständige Konfliktfolge, Schrittnummern, Aktionsbezüge
und eindeutige Schlüssel werden geprüft. Weitere Fälle prüfen umgeordnete
Schritte, gleichlautende Meldungen, ungewöhnliche Eintrags-IDs, leere Planung
und Konflikte zu entfernten Einträgen.

Der bestehende Android-Test für 1.000 Schritte und 2.000 Bearbeitungsalternativen
ist auf die getrennten Zeilen aktualisiert. Ein zusätzlicher Gerätetest im
dunklen Theme öffnet 20.000 Konflikte, verlangt eine begrenzte Zahl anfänglich
komponierter Meldungen, erreicht die letzte globale und letzte eintragsbezogene
Meldung und prüft Verwerfen-/Bearbeiten-Callbacks für exakt `p999`. Der Abschluss
muss wegen der Konflikte gesperrt bleiben. Beide Gerätetests sind gebaut,
aber nach der Änderung noch nicht ausgeführt. App-Unit-Suite der Messvariante,
Architekturprüfung und App-/Android-Testpaket-Build bestehen. Öffnungs-/Scroll-
bildzeiten und Gerätebedienung bleiben offen, da das Tablet nicht verbunden ist.

### Verzögerte Alternativen an den richtigen Planeditor binden

Der Planeditor übernahm jede Alternativenantwort unmittelbar in gemeinsame
Dialogvariablen. Eine verspätete Antwort zu einem inzwischen geschlossenen
Eintrag konnte dadurch die Auswahl eines neu geöffneten Editors ersetzen.
`rememberPlanAlternativen` bindet die Abnahme jetzt an den vollständigen
Plansnapshot und die Eintrags-ID. Neue Eingaben beginnen mit leerem Ergebnis;
der bisherige Producer wird beendet. Änderungen anderer Planschritte lösen
bei weiterhin geöffnetem Editor eine neue Prüfung aus. Entfernte Einträge
schließen den Editor, statt einen verwaisten Dialog weiter anzuzeigen.

Die Callback-Abnahme ist abbrechbar, verarbeitet höchstens eine Antwort und
kopiert die übergebene Alternativenliste. Spätere Änderungen der ursprünglichen
Liste beeinflussen die angezeigten Alternativen deshalb nicht. Ein kompakter,
mit den Eingaben gemerkter Token dient als Compose-Gruppenschlüssel, damit
nicht sämtliche Planschritte bei jedem Gruppeneintritt gehasht werden müssen.
Der Callback-Vertrag selbst liefert keinen Abbruchgriff für die zugrunde
liegende Netzwerk-/Engine-Arbeit; beendet wird deren Ergebnisabnahme.

Zwei neue JVM-Tests bestehen. Sie prüfen 2.000 Alternativen, doppelte Antworten,
Abbruch und den abgekoppelten Listensnapshot. Ein tatsächlicher Compose-
Recomposer prüft zusätzlich 1.000 Planschritte mit gezielt verspäteten Antworten
nach Eintrags-, Plan- und Phasenwechsel, Schließen/Wiederöffnen und einer
fehlenden Eintrags-ID. Nur die passende Antwort darf die 2.000 Alternativen
veröffentlichen; der reine Planwechsel muss auch denselben Eintrag neu laden.

Ein ergänzter Android-Test öffnet zuerst `p0`, danach `p999`, liefert die alte
Antwort erst im zweiten Editor und verlangt weiterhin den Ladezustand. Erst
die passende Antwort darf erscheinen; die letzte von 2.000 Alternativen muss
exakt für `p999` übernommen werden. Er ist erfolgreich gebaut, aber noch nicht
auf dem Gerät ausgeführt. App-Unit-Suite der Messvariante, Architekturprüfung
und App-/Android-Testpaket-Build bestehen. Gerätebedienung und Bildzeiten
bleiben offen; das Tablet ist weiterhin nicht verbunden.

### Alternativenberechnung lokal auslagern und wiederverwenden

Die lokale Navigation rief die Planalternativen bislang synchron im UI-Aufruf
ab. Der Koordinator stellt dafür jetzt eine suspendierende API bereit und führt
die Berechnung auf `Dispatchers.Default` aus. Navigation und ViewModel reichen
das Ergebnis über den bestehenden Callback weiter. Der erste Aufbau verbleibt
als CPU-Arbeit, blockiert aber nicht mehr durch diesen direkten Aufruf den
Kompositionsthread.

`SpielSitzung` hält außerdem höchstens eine fertige Alternativenliste samt
Grundzustand, Plan und Eintrags-ID. Beim erneuten Öffnen desselben unveränderten
Eintrags werden weder der Planpräfix noch der erlaubte Aktionsraum erneut
ausgewertet. Ein anderer Grundzustand, Plan oder Eintrag erfordert eine neue
Berechnung. Grundzustand und Plan werden kurz unter der Sitzungssperre erfasst;
die teure Präfix- und Aktionsauswertung läuft außerhalb der Sperre. Nur wenn
Grundzustand und Plan anschließend weiterhin passen, wird das Ergebnis als
aktueller Cache übernommen. Ein älterer Hintergrundauftrag darf keine neuere
Cache-Liste ersetzen. Die UI-Abnahme bleibt zusätzlich an ihren Plansnapshot
gebunden.

Drei neue Application-Tests bestehen. Der große Fall verwendet 1.000 tatsächlich
mit der Standard-Engine ausgewertete Handelsschritte und einen kontrollierten
Aktionsraum mit 2.000 Kandidaten. Nach dem Sitzungsaufbau erfordern die erste
Abfrage für `p999` und 100 Wiederholungen zusammen genau 999 zusätzliche
Präfixaktionen und eine Aktionsraumberechnung. Sämtliche Alternativen stimmen
mit der unabhängig berechneten Präfixreferenz überein. Ein weiterer Fall prüft
die tatsächlichen Standard-Engine-Rückkaufalternativen nach früher Planänderung,
Grundzustandsänderung, Undo, Redo, fremdem Spieler, fehlendem Eintrag und Reset.

Der Konkurrenztest hält die alte Aktionsraumberechnung an, verändert währenddessen
den Plan und berechnet frische Alternativen. Die Änderung muss vor Freigabe der
alten Anfrage fertig werden. Nach deren verspätetem Abschluss muss weiterhin
dieselbe frische Cache-Liste ohne zusätzliche Auswertung geliefert werden.
Der erste Testlauf deckte die noch vorhandene Synchronisationsannotation über
der gesamten Berechnung auf; sie ist entfernt, die beiden kurzen geschützten
Abschnitte bleiben bestehen.

Der Cache gilt für eine lebende Sitzung. Der Netzwerkdienst rekonstruiert für
HTTP-Abfragen weiterhin jeweils eine Sitzung und erhält dadurch keinen
sitzungsübergreifenden Cache. Die vollständigen Application-, Netzwerk- und
App-Unit-Tests der Messvariante, Architekturprüfung sowie App- und Android-
Testpaket-Build bestehen nach der Änderung. Physische Öffnungszeiten, Eingaben während der
Berechnung und native Bildzeiten bleiben zu prüfen; das Tablet ist weiterhin
nicht verbunden.

### Regelwerk-Renderaufträge begrenzen und Seitenzustände trennen

Das Regelwerk rendert schon auf einem IO-Dispatcher. Die bisherigen Producer
konnten bei schnellem Seiten-/Zoomwechsel jedoch mehrere blockierende native
Renderaufrufe gleichzeitig starten. Außerdem behielt `produceState` beim
Schlüsselwechsel zunächst sein vorheriges Bildresultat, bis der neue Producer
es leerte. In dieser Komposition konnten bereits neue Seitenmetadaten und
Verweise verwendet werden.

Die Renderpipeline führt jetzt höchstens einen Renderaufruf gleichzeitig aus.
Wartende Aufträge sind über eine Coroutine-Mutex abbrechbar und prüfen ihren
Abbruchstatus vor Beginn der Renderarbeit. Jeder Datei-, Seiten- oder
Rasterbreitenwechsel erhält einen eigenen, zunächst leeren Ergebniszustand.
Bild und Verweise werden damit erst nach dem passenden Ergebnis gemeinsam
angezeigt. Die eigentliche PdfRenderer-Arbeit läuft weiterhin auf IO; ein
bereits laufender nativer Aufruf wird beendet, bevor der nächste beginnt.

Zwei neue JVM-Tests bestehen. Der Konkurrenzfall hält einen Renderauftrag an,
stellt 100 weitere an und bricht alle bis auf den letzten ab. Ausgeführt werden
genau der laufende und der letzte gültige Auftrag, mit maximal einer aktiven
Renderfunktion und außerhalb des aufrufenden Threads. Ein Renderfehler darf die
Sperre nicht blockieren. Der tatsächliche Compose-Recomposer prüft zusätzlich
Datei-, Seiten- und Breitenwechsel mit einer angehaltenen alten Antwort: Neue
Eingaben beginnen ohne altes Bild, abgebrochene wartende Renderfunktionen werden
übersprungen, veröffentlichte Ergebnisse müssen zu allen drei Eingaben passen.
Auch ein Fehlerzustand wird geprüft. Die Renderfunktionen liefern dabei
kontrollierte Testdaten; Android-Bitmaps und PdfRenderer werden in diesen
JVM-Tests nicht ausgeführt.

Das gebündelte Regelwerk umfasst aktuell 37 Seiten und 53 Inhaltsziele, mit
höchstens 40 Verweisen auf einer Seite. Der neue `RegelwerkLastTest` wartet auf
das tatsächlich verfügbare erste Bild, blättert bis zu 20 Seiten vor und fünf
zurück, vergrößert auf 300 % und wartet auf das Bild zur zuletzt gewählten Seite.
Er zeichnet Activity-FrameMetrics für diesen Ablauf auf. Er ist kompiliert und
paketiert, aber mangels verbundenem Tablet noch nicht ausgeführt. Die vorhandenen
Regelwerk-Navigations-/Wiederherstellungstests bleiben im Testpaket enthalten.

App-Unit-Suite der Messvariante, Architekturprüfung sowie App- und Android-
Testpaket-Build bestehen. Native Pixelinhalte, Bildzeiten, Bitmap-Speicher und
Regelwerkbedienung unter paralleler Spiellast müssen weiterhin auf Android
gemessen werden. Die Serialisierung begrenzt gleichzeitige Renderarbeit;
eine Messung des gesamten Bitmap-Speichers ersetzt sie nicht.

### Anleihenanzeige bei wiederholten Dialogeingaben wiederverwenden

Die Handels- und Finanzierungsdialoge lesen bei jeder Rekomposition
`spiel.anleihen`. Dieser Getter erstellte die gesamte Anleihenanzeige erneut,
obwohl das Handelsregister bereits einen gemeinsamen Lesestand besitzt.
Zusätzlich suchte die Gläubigerermittlung rückwärts durch jede Rundennummer,
bis sie eine Buchung fand. Große zeitliche Abstände zwischen wenigen Buchungen
verursachten dadurch sehr viele erfolglose Map-Zugriffe.

Das Handelsregister hält jetzt höchstens eine Anleihenanzeige für seinen
aktuellen Lesestand und die angefragte Runde. Wiederholte Eingaben verwenden
dasselbe Set; neue Buchungen und neue Runden leeren den Cache. Die Anzeige
verwendet Emissionen und Verläufe aus demselben Lesestand. Spielerwechsel und
Warenkorbänderung benötigen keine neue Besitzer-/Verlaufsprojektion; ihr
zugabhängiger Anleihestatus wird weiterhin separat bestimmt. Startguthaben-
Anleihen mit Sondervermögen 0 bleiben aus der Anzeige ausgeschlossen.

Die Gläubigersuche betrachtet jetzt nur vorhandene Buchungen und bestimmt
deren größte Rundennummer bis zur angefragten Runde. Unsortierte Verläufe und
große Lücken bleiben korrekt. Vor der ersten Buchung und bei leerem Verlauf
liefert die nullable Schnittstelle null.

Vier neue JVM-Tests bestehen. Der große Fall prüft 2.000 Anleihen, 1.000 Runden,
6.000 Buchungen und 100 wiederholte UI-Leseabfragen gegen eine unabhängig aus
den Buchungen aufgebaute Referenz. Weitere Fälle prüfen Verkäufe, Rundenwechsel,
unveränderte ältere Snapshots, Spieler-/Warenkorbwechsel, historische
Anzeigeanfragen, Startguthaben und Int-Grenzrunden. Bei zwei Buchungen und einer
Abfrage für Runde 1.000.000 sank die gezählte Zahl einzelner Map-Abfragen von
999.999 auf zunächst 0. Mit dem anschließend ergänzten Direktzugriff für
dichte Verläufe ist es jetzt eine Abfrage; bei einem Fehlschlag werden die zwei
vorhandenen Einträge betrachtet. Natürlich sortierte Register verwenden
stattdessen ihren Rundenindex.

Im JVM-Einzelvergleich benötigte der erste Anzeigeaufbau zuvor rund 23 ms und
die 100 Wiederholungen rund 501 ms. Nach der Änderung waren es rund 2,3 ms und
0,024 ms. Die Abfragen enthalten Testvergleiche, Aufwärmung unterscheidet sich;
daraus wird keine Android-Beschleunigungsquote abgeleitet.

Ein neuer Android-Test verwendet den tatsächlichen Anleihendialog mit 2.000
Anleihen und sieben Spielern. Er ersetzt den Nennwert 20-mal, zeichnet
FrameMetrics des Dialogfensters auf und prüft Lesestand-Wiederverwendung sowie
den exakt erzeugten Vertrag mit dem letzten Eingabewert. Er ist erfolgreich
gebaut, aber noch nicht ausgeführt. App-Unit-Suite der Messvariante,
Architekturprüfung und App-/Android-Testpaket-Build bestehen. Gerätebildzeiten,
Tastatureingaben und vollständige Engine-Ausführung bleiben offen, da das Tablet
weiterhin nicht verbunden ist.

### Große Diagrammdaten nicht als Compose-Gruppenschlüssel hashen

Die asynchronen Preis-, Bilanz- und Modell-Producer verwendeten bislang ihre
vollständigen Datenlisten direkt in `key(...)`. Compose berechnet dabei den
Hash des Gruppenschlüssels; bei Listen durchläuft dieser die enthaltenen
Snapshots bzw. numerischen Reihen. Diese Arbeit blieb somit trotz ausgelagerter
Datenberechnung in der Komposition.

Die Producer verwenden jetzt einen kleinen Token aus `remember(eingabe)` als
Gruppenschlüssel. Die bisherige inhaltliche Eingabeprüfung bleibt erhalten;
geänderte Eingaben erhalten weiterhin einen neuen, zunächst leeren Producer-
Zustand. Unveränderte Eingaben behalten ihren Token. Die vollständige Historie
oder Punkteliste muss beim Gruppenein-/austritt nicht mehr gehasht werden.
Inhaltliche Gleichheitsprüfungen bei geänderten Eingaben sind davon getrennt
und können weiterhin Aufwand verursachen.

Der tatsächliche Recomposer-Test verwendet zählende Listen mit unverändertem
Listeninhalt und normalem Hash-Ergebnis. Im Referenzlauf mit 10.000 Snapshots
wurden 13 Preis-Historienhashes, 6 Bilanz-Historienhashes und 81 Hash-Aufrufe der
Diagrammreihenliste beobachtet. Die Anzahl hängt vom konkreten Recompose-Ablauf
ab. Nach der Änderung prüfen beide Testfälle für dieselben drei Datenstrukturen
jeweils exakt null Hash-Aufrufe. Filter-, Historien- und Modellwechsel behalten
die bisherigen vollständigen Daten und Schutzprüfungen gegen veraltete Ergebnisse.

Beide Recomposer-Tests, die vollständige App-Unit-Suite der Messvariante,
Architekturprüfung sowie App- und Android-Testpaket-Build bestehen. Die Zählung
belegt entfallene Hash-Durchläufe, keine Android-Beschleunigungsquote oder
Bildrate. Geräteöffnung, Eingaben während des Aufbaus und Bildzeiten bleiben
offen; das Tablet ist weiterhin nicht verbunden.


### Dichte Anleihenabläufe mit einem sortierten Durchlauf berechnen

Der Anleihenablauf suchte für jeden Zinstermin erneut den Gläubiger im gesamten
Verlauf. Bei 10.000 Zinsrunden und 10.000 Buchungen wurden dadurch im JVM-
Referenzlauf 100.020.000 Verlaufseinträge gelesen; der Aufbau von 20.001
Ablaufzeilen benötigte rund 530 ms. Jetzt wird der Verlauf einmal sortiert und
ein Cursor über die Buchungen bewegt. Im Vergleichslauf waren es 10.000 gelesene
Verlaufseinträge und rund 12,4 ms. Das sind lokale JVM-Messungen, keine Aussage
über Android-Bildzeiten.

Drei neue Tests vergleichen sämtliche Ereignisse mit einer unabhängigen
Referenz. Sie prüfen zusätzlich unsortierte und lückenhafte Verläufe, Handel am
Zinstag und Fälligkeitstag, zukünftige Buchungen, fehlende frühe Gläubiger,
leere Verläufe und Laufzeit null. Alle Zahlungszeilen bleiben erhalten.
Die Registerverläufe verwenden jetzt einen natürlich sortierten Rundenindex;
historische Gläubigerabfragen nutzen dessen floorEntry. Andere Maps behalten
eine numerisch korrekte Suche, auch bei umgekehrtem Comparator. Ein zusätzlicher
Cache-Test prüft beide Varianten. Alle acht Ablauf-/Anzeige-Tests sowie die
vollständige App-Unit-Suite der Messvariante und Architekturprüfung bestehen.
Die aktualisierten nativen UI-Tests sind weiterhin noch nicht auf einem Gerät
ausgeführt.

### Leitzinszugriffe in langen Anleihenhistorien indexieren

Beim Aufbau des Anleihenablaufs wurde für jeden Zinstermin die komplette
Rundenliste mit `find` durchsucht. Dasselbe Muster stand im Emissionszinsdiagramm.
Viele historische Runden erzeugten dadurch quadratischen Suchaufwand, unabhängig
von der bereits optimierten Gläubigerermittlung.

Beide Oberflächen verwenden jetzt einen nach Runden-ID aufgebauten Leitzinsindex.
Der Ablaufdialog nutzt ihn auch für sichtbare Zahlungszeilen. Das Diagramm merkt
sich zusätzlich die fortgeschriebene Werteliste, solange Historie, aktueller Zins
und Projektionsende gleich bleiben. Fehlende und zukünftige Runden erhalten wie
bisher den aktuellen Leitzins; bei doppelten IDs gewinnt weiterhin der erste
Eintrag. Runden müssen weder lückenlos noch sortiert sein. Das Kopieren und
Vergleichen der Rundensnapshots durch Compose ist damit nicht beseitigt.

Zwei neue JVM-Tests bestehen. Der große Fall prüft 20.001 historische und
zukünftige Abfragen bei 10.000 Runden und zählt insgesamt genau 10.000 gelesene
Historieneinträge. Der zweite vergleicht mit der bisherigen `find`-Referenz bei
unsortierten, doppelten, negativen, fehlenden und Int-Grenzrunden sowie leerem
Verlauf. Außerdem bleibt ein alter Index nach Änderung der Quelldaten stabil.

Der zusätzliche Android-Test `AnleiheAblaufLastTest.
zehntausendBuchungenUndZinsrundenBleibenImDialogErreichbar` verwendet den echten
Ablaufdialog im dunklen Theme mit 10.000 Buchungen, 10.000 Zinsterminen, einer
Tilgung und 10.001 historischen Runden. Er prüft die letzte Zahlungszeile, eine
Runde mit zwei Zahlungen, vollständiges Ein-/Ausklappen, Buchungssatzanzeige,
Rückwechsel und Schließen. Echtzeit-Scrollgesten zeichnen Dialog-FrameMetrics
auf. Dies ist ein Komponentenlasttest mit eingespeister Anzeige; der bestehende
2.000-Runden-Test öffnet den Dialog weiterhin über das Anleihenregister.

Die vollständige App-Unit-Suite der Messvariante, Architekturprüfung sowie App-
und Android-Testpaket-Build bestehen (`/tmp/zentralbank-anleihe-leitzins-index.log`).
Der neue Gerätetest ist nur gebaut. `adb devices -l` meldet weiterhin kein
verbundenes Gerät. Öffnungszeit, native Bildzeiten und Bedienbarkeit mit diesen
Datenmengen sind deshalb noch nicht nachgewiesen; das Gesamtziel bleibt offen.

### Zukünftige Anleihenzahlungen nicht für die Spielerabrechnung erzeugen

`zeigeSpieler` berechnet für jede Spielerkarte den Spielerablauf. Dieser baute
bislang für jede Anleihe den vollständigen Verlauf bis zur Tilgung auf, bevor
er alle noch nicht gezahlten Vorgänge entfernte. Lange Restlaufzeiten belasteten
somit bereits die Spielerübersicht, obwohl diese Zahlungen dort nicht vorkommen.

Die Ablaufberechnung akzeptiert jetzt eine inklusive Rundengrenze. Nur die
Spielerabrechnung übergibt die laufende Runde; ihre bisherige zugabhängige
GEZAHLT-Prüfung bleibt bestehen. Dadurch erscheinen Zahlungen in der laufenden
Runde weiterhin erst nach dem Zug des Schuldners. Andere Aufrufer erhalten
standardmäßig wie bisher den vollständigen Verlauf bis zur Tilgung. Es gibt
keine pauschale Begrenzung der angezeigten Zeilen oder Anleihenlaufzeiten.

Ein JVM-Lasttest verwendet sieben Spieler, 2.000 verschiedene Anleihen mit je
10.000 Zinsrunden und drei historische Runden. Er vergleicht die vollständigen
4.000 angezeigten Vorgänge einschließlich Beträgen, Partnern, Beschreibung,
Reihenfolge und Zugposition mit einer unabhängig aufgebauten Referenz.
Vor der Änderung benötigte diese Abfrage lokal rund 441 ms, danach rund 9,7 ms.
Die Zahlen stammen aus verschiedenen JVM-Läufen und belegen keine native
Bildrate. Zusätzlich prüft der Test alle sechs unbeteiligten Spieler, den
Spielerwechsel mit 2.000 nun bezahlten Vorgängen der laufenden Runde und die
Unverändertheit des älteren Ergebnisses.

Zwei weitere Tests prüfen den begrenzten Anleihenablauf. Die Ergebnisse stimmen
für Grenzen vor Emission, am Handels-/Zinstag, vor und am Fälligkeitstag sowie
bei Int-Grenzwerten mit der vollständig erzeugten unabhängigen Referenz nach
Rundenfilter überein. Eine Anleihe mit einer Milliarde zukünftiger Zinsrunden
liefert bei Grenze 2 genau Emission und zwei Zinsen, ohne den zukünftigen Ablauf
zu erzeugen. Leere Verläufe bleiben leer. Die bestehenden Finanzdaten-Tests
prüfen weiterhin Handel, Renditen, Rückkauf und Zugreihenfolge.

Der zusätzliche native Test `SpielerLastTest.
zweitausendLanglaufendeAnleihenInSpieleruebersichtUndAblauf` öffnet die tatsächliche
Spielerübersicht und den Ablauf im dunklen Theme. Er verwendet denselben großen
Anleihenbestand, erreicht die letzte der 4.000 Datenzeilen, klappt die beiden
historischen Runden ein und wieder aus und öffnet anschließend einen Spieler
ohne Vorgänge. Echtzeit-Scrollgesten erfassen die Dialog-FrameMetrics.

Die vollständige App-Unit-Suite der Messvariante, Architekturprüfung und beide
Android-Paket-Builds bestehen (`/tmp/zentralbank-spielerablauf-final.log`). Der
neue Gerätetest ist nur gebaut. Die aktuelle ADB-Geräteliste ist leer; Öffnen,
Scrollen und native Bildzeiten dieser Konstellation bleiben unbewiesen.

### Spielerablauf bei Menü- und Klappzustandsänderungen wiederverwenden

Die Spielerabrechnung filterte, summierte und gruppierte ihre vollständigen
Vorgänge bei jeder Rekomposition erneut. Auch die für Spaltenbreiten benötigten
Runden-, Partner-, Vorgangs- und Preistexte wurden erneut erzeugt. Das betraf
beispielsweise Menüöffnen und Ein-/Ausklappen ohne Änderung der Filter.

Sachfilter und Rundenfilter werden jetzt getrennt wiederverwendet. Eine neue
Rundeneingabe verwendet die bereits nach Partner und Handelsgut gefilterten
Einträge. Unveränderte Eingaben behalten dieselbe Projektion. Gruppen werden
zunächst per Map gesammelt und danach nach Rundennummer absteigend sortiert;
die Reihenfolge der Vorgänge innerhalb einer Runde bleibt unverändert. Die
Breitentexte sowie die nach Partner gefilterten Kriege werden ebenfalls nur
bei geänderten Eingaben neu vorbereitet. Neue Historien und Filter erzeugen
weiterhin neue Ergebnisse; ein alter Snapshot bleibt unverändert.

Zwei JVM-Tests prüfen 20.000 unsortierte Vorgänge mit positiven und negativen
Beträgen, drei Partnern und unterschiedlichen Vorgangsarten. Eine unabhängige
Referenz prüft 128 Kombinationen aus Partner-, Handelsgut- und Rundengrenzen:
sämtliche Einträge, Gruppenreihenfolge und kumulative Salden stimmen überein.
Die Grenzfälle enthalten negative Runden, Runde null, fehlende Filterwerte,
leere Daten und Int-Grenzen. Der tatsächliche Compose-Recomposer-Test erzwingt
60 zusätzliche Kompositionen bei unveränderten Eingaben und prüft dieselbe
Ergebnisinstanz. Insgesamt werden dafür genau 20.000 Quelleinträge gelesen;
auch eine neue Rundengrenze liest die ursprüngliche Quelle nicht erneut.
Filter-, Historien- und Leerwechsel werden korrekt übernommen. Der gezählte
Listenhash wird nie aufgerufen. Es handelt sich um Compose-Runtime-Evidenz
mit der bestehenden JVM-Trace-Brücke, nicht um native Layout- oder Bildmessungen.

Die Menüs für Partner und Handelsgüter erzeugten bisher außerdem sämtliche
Optionen gleichzeitig. Sie verwenden jetzt eine LazyColumn mit festen
Breiten-/Höhengrenzen für die intrinsische Dropdown-Messung. Alle Optionen
bleiben scrollbar vorhanden; die Option Alle setzt den Filter weiterhin zurück.
Ein neuer nativer Komponentenlasttest `SpielerAblaufFilterLastTest` verwendet den
tatsächlichen Dialog mit 20.000 Vorgängen und 20.000 unterschiedlichen Optionen.
Er prüft begrenzte komponierte Menüknoten, die Auswahl der letzten Option,
Zurücksetzen, die letzte Datenzeile, kumulativen Saldo, Ein-/Ausklappen sowie
eine Rundengrenze hinter dem Verlauf. Echtzeitgesten zeichnen Dialog-FrameMetrics
auf. Der bestehende Spielerlasttest öffnet den Ablauf weiterhin über die volle
Spielerübersicht.

Die vollständige App-Unit-Suite, Architekturprüfung sowie App- und Android-
Testpaket-Build bestehen (`/tmp/zentralbank-spielerfilter-final.log`). Der neue
native Test ist nur gebaut. Die ADB-Geräteliste ist weiterhin leer. Besonders
kalte Textmessung, Popup-Größen auf kleinen Geräten, tatsächliche Menüauswahl
und Bildzeiten müssen auf dem Gerät noch geprüft werden; sie werden nicht
durch die JVM-Zählungen als flüssig eingestuft.

### Lange Schuldenprojektionen und Bankzinsverläufe ohne wiederholte Vollsuche

Die Finanzdiagramme projizierten Kapital und Restzinsen, indem sie für jede
zukünftige Runde sämtliche Anleihen erneut filterten und aufsummierten. Die
kombinierte Reihe berechnete die Projektion zudem getrennt für Kapital und
Zinsen. Bei 2.000 Anleihen und 2.000 Projektionsrunden benötigte diese kombinierte
Abfrage im lokalen JVM-Referenzlauf rund 1.505 ms.

Die Projektion sammelt jetzt Änderungen je Anleihe an ihrem Projektionsbeginn
und ihrer Fälligkeit. Dazwischen wird je Schuldner mit der exakten Beziehung
`Restzins(r) = Kupon * (Fälligkeit - 1) - Kupon * r` gerechnet. Kapital und
Zinsfaktoren werden an den beiden Terminen hinzugefügt bzw. entfernt. Jede Runde
und jeder Spieler bleiben im Ergebnis enthalten. Die kombinierte Reihe nutzt
eine gemeinsame Projektion. Die historische Berechnung bleibt separat erhalten.
Gläubigergefilterte Zukunftswerte verwenden wie bisher den aktuellen Halter;
historische Werte richten sich weiterhin nach den damaligen Buchungen.

Ein zweiter Engpass lag beim Bankkonto: Alle Anleihenabläufe wurden vollständig
erzeugt und anschließend für jede Runde erneut nach bereits angefallenen Zinsen
durchsucht. Jetzt bestimmen die sortierten Handelsbuchungen die Intervalle, in
denen die Geschäftsbank den Kupon erhält. Änderungen der jährlichen Kuponsumme
werden am Anfang und Ende jedes Intervalls gesammelt und der Kontoverlauf in
einem Durchlauf aufsummiert. Ein Halterwechsel am Zinstag verwendet weiterhin
den neuen Halter; die Fälligkeit selbst erzeugt keinen weiteren Kupon.

Drei neue JVM-Tests bestehen. Der große Fall mit sieben Spielern, 2.000 Anleihen
und 2.000 Projektionsrunden vergleicht jede Kapital-, Zins-, kombinierte und
Bank-Schuldensumme mit einer unabhängig pro Anleihe und Runde berechneten
Referenz. Auch globale Summen, historische Werte und der kumulierte Bankzins
werden vollständig verglichen. Weitere Fälle prüfen spätere Emissionen,
verschiedene Fälligkeiten, Bank-/Spielerwechsel einschließlich nachträglichem
Handel, unveränderte alte Ergebnisse, aktive Spielerwechsel, Nullkupons,
negative Kupons, große mehrstellige Zahlungsmittel und einen Verlauf ohne
Anleihen. Alle Beträge werden weiterhin mit Zahlungsmittel exakt gerechnet.

In den Vergleichsläufen lag die kombinierte Projektion nach der Änderung bei
rund 22 bis 46 ms. Aufwärmung und Testreihenfolge unterscheiden sich; daraus
wird keine Android-Beschleunigungsquote abgeleitet. Zusätzlich prüft der Test
den tatsächlichen Finanzverlauf-Fallback des Registers: Alle 2.002 Datenpunkte,
sämtliche Schulden-/Bankschuldenwerte und das Bankkonto stimmen auch nach der
Umwandlung in die Diagrammdaten überein. Dieser vollständige Datenaufbau benötigte
im letzten JVM-Lauf rund 55 ms. Das ist keine native Öffnungs- oder Bildzeit.

Ein zusätzlicher Android-Test in `AnleihenLastTest` öffnet das tatsächliche
Register im dunklen Theme mit diesem Bestand und zwei Legacy-Runden, sodass der
Finanzverlauf-Fallback tatsächlich verwendet wird. Er wechselt mehrfach zwischen
Bilanz und Leitzins/Emissionen, zeichnet FrameMetrics bei Wechseln und echten
Scrollgesten auf, erreicht die letzte Anleihe und öffnet ihren Ablaufdialog.
Der Test ist erfolgreich gebaut, aber noch nicht auf dem Gerät ausgeführt.

Die vollständige App-Unit-Suite und Architekturprüfung bestehen
(`/tmp/zentralbank-schulden-projektion-daten.log`); App- und Android-Testpaket-
Build bestehen (`/tmp/zentralbank-schulden-projektion-final.log`). ADB meldet
weiterhin keine verbundenen Geräte. Die Berechnung ist weiterhin synchron im
Legacy-Diagrammaufruf, und Text-/Diagrammlayout sowie reale Eingabe- und
Bildzeiten sind damit noch nicht als flüssig nachgewiesen. Das Gesamtziel bleibt
offen.

### Fach-Finanzverlauf außerhalb der Komposition vorbereiten

Das Anleihenregister bereitete den vollständigen Finanzverlauf bisher in einem
synchronen `remember` auf. Bei regulären Partien mit umfangreichen Fachhistorien
liefen damit Schulden-, Bank- und Marktwertberechnungen auf dem UI-Thread.

Unveränderliche Fachhistorien werden jetzt über einen Compose-Producer auf
`Dispatchers.Default` aufbereitet. Ein neuer Historieninhalt erhält einen neuen,
zunächst leeren Ergebniszustand. Die Bilanz zeigt währenddessen ausdrücklich
„Finanzverlauf wird aufbereitet …“, statt alte Zahlen oder ein Nulldiagramm zu
zeigen. Filter, andere Registerbereiche und der Leitzins-/Emissions-Tab bleiben
bedienbar. Ein kompakter Gruppenschlüssel vermeidet den Hash-Durchlauf durch die
Historie. Unveränderte Historien verwenden das vorhandene Ergebnis weiter.

Die Standardberechnung prüft zwischen den historischen Runden auf Abbruch.
Eine einzelne laufende Rundenauswertung wird damit nicht mitten in ihren
Anleihen-/Marktwertschleifen unterbrochen. Ein abgebrochener Producer darf nach
Historienwechsel kein altes Ergebnis veröffentlichen. Der veränderliche
Legacy-Spielzustand wird nicht auf einen fremden Thread verschoben: Der bisherige
Fallback bleibt separat synchron. Auch die anschließenden Vico-Modell- und
Layoutarbeiten sind durch diese Änderung nicht vollständig ausgelagert.

Zwei neue JVM-Tests bestehen. Ein tatsächlicher Compose-Recomposer verarbeitet
100 synthetische Fach-Snapshots mit je 10.000 Anleihen und sieben Spielern. Er
prüft den Hintergrundthread, weitere Kompositionen bei blockierter Berechnung,
sofort leeren Zustand bei Historienwechsel, verspätetes nicht kooperatives altes
Ergebnis, 60 Wiederholungen ohne Neuberechnung, Wechsel zu leerer Historie und
erneutes Öffnen des großen Verlaufs. Alle Runden, Geld-/Marktwertkarten,
Schulden, Bankschulden sowie Ausland und Bankkonto werden mit unabhängigen
Referenzsummen verglichen; kein Historienhash wird aufgerufen. Ein zweiter Test
bricht die Standardberechnung während der 20. Runde ab und weist genau 20
Quellzugriffe statt der möglichen 20.000 nach. Wie bei den anderen Runtime-Tests
wird die bestehende JVM-Trace-Brücke verwendet; Android-Rendering wird nicht
simuliert.

Ein zusätzlicher nativer Komponentenlasttest in `AnleihenLastTest` verwendet das
tatsächliche Register mit 100 synthetischen Fach-Snapshots zu je 2.000 Anleihen.
Er wartet auf die fertige Bilanz, wechselt zum Leitzins-Tab und zurück, ersetzt
die Historie, wartet erneut, zeichnet echte Scroll-Bildzeiten auf und erreicht
die letzte Anleihe mit ihrem Ablaufdialog. Diese synthetische UI-Last ist keine
vollständige durchgespielte Engine-Partie. Der Test ist gebaut, nicht ausgeführt.

Die vollständige App-Unit-Suite, Architekturprüfung sowie App- und Android-
Testpaket-Build bestehen (`/tmp/zentralbank-finanzverlauf-async-final.log`). ADB
meldet weiterhin kein verbundenes Gerät. Native Ladeanzeige, Eingabereaktion,
Bildzeiten und der weiterhin synchrone Legacy-Fallback bleiben im Gesamtziel
noch zu prüfen bzw. weiter zu optimieren.

### Bilanzreihen und Vico-Linienmodelle im Hintergrund aufbauen

Nach der asynchronen Fach-Finanzaufbereitung liefen die nächste Zahlenumwandlung,
die globale Summierung, Maximalsuche, exponentielle Skalierung und der Vico-
Modellaufbau noch in den beiden Bilanz-Composables. Global- und Spieleransicht
verwendeten dafür weitgehend dieselben Schleifen. Auch kleine Zustandsänderungen
konnten diese Vorbereitung erneut anstoßen.

Beide Ansichten nutzen jetzt einen gemeinsamen Hintergrundauftrag. Er bereitet
nur die ausgewählten Reihen vor, ermittelt deren gemeinsamen Maximalbetrag,
skaliert die Werte und erstellt die tatsächlichen Vico-Modelle einschließlich
Subrunden und gepunkteter Prognose. Die Finanzstände werden einmal durchlaufen.
Ohne ausgewählte Reihen entsteht wie bisher ein transparentes Nullmodell mit
zwei Punkten; die Historie muss dafür nicht gelesen werden. Unveränderte Eingaben
verwenden dasselbe fertige Modell weiter. Kompakte Compose-Gruppenschlüssel
verhindern einen vollständigen Listenhash.

Bei neuen Daten, Spieler-, Reihen-, Zeitpunkts- oder Skalenwechseln beginnt der
Producer mit leerem Ergebnis. Solange wird „Diagramm wird aufbereitet …“ gezeigt;
Legende, Slider und Tab-Auswahl bleiben vorhanden. Damit werden alte Modellwerte
nicht mit einer neuen Skala angezeigt. Die Scroll- und Zoomzustände liegen
außerhalb dieses Ladezweigs und werden bei Modellwechseln weiterverwendet.
Abbruchprüfungen zwischen Finanzständen und Reihen begrenzen überholte Arbeit.
Eine bereits laufende einzelne Vico-/Skalierungsoperation wird dadurch nicht
mitten in ihrer Schleife unterbrochen.

Zwei neue JVM-Tests bestehen. Der tatsächliche Recomposer-Test verwendet 10.000
Finanzstände mit sieben Spielern, wechselnden Vorzeichen und fehlenden
Spielerwerten. Er vergleicht sämtliche X-/Y-Punkte aller tatsächlichen Vico-
Serien und den Maximalbetrag mit einer Referenz der bisherigen Darstellung.
Geprüft werden globale und individuelle Ansichten, unbekannter Spieler,
Reihenauswahl, lineare/exponentielle Skala, Subrundenzeitpunkt, kurze und leere
Verläufe sowie zehn schnelle Auswahlwechsel. 20 weitere Kompositionen behalten
dasselbe Modell und insgesamt genau 10.000 Quellzugriffe. Quellzugriffe erfolgen
außerhalb des Kompositionsthreads, kein Historienhash wird aufgerufen. Ein alter
Modell-Snapshot bleibt unverändert. Der zweite Test bricht nach 20 von möglichen
20.000 Finanzständen ab, bevor ein Modell geliefert wird. Die Tests verwenden
die bestehende JVM-Trace-Brücke und echte Compose-/Vico-Klassen; sie simulieren
keine Android-Bildzeiten.

Ein neuer nativer `BilanzDiagrammLastTest` verwendet das tatsächliche Register
mit einer synthetischen Fachhistorie von 10.000 Runden. Er prüft die vollständige
Punktmenge über Modellsemantik, Pinch-Zoom, horizontales Scrollen, Zustandsbehalt
nach Legenden-/Skalenwechsel, Ausblenden aller Reihen, Wiederherstellen einer
Reihe und Wechsel zur individuellen Bilanz. Echte Scrollgesten erfassen
FrameMetrics. Vorhandene Registertests warten nun auch auf die Modellaufbereitung.
Der neue Gerätetest ist gebaut, aber noch nicht ausgeführt; insbesondere die
Zoom-/Scroll-Zusagen müssen mit dem realen Vico-Layout noch bestätigt werden.

Die vollständige App-Unit-Suite und Architekturprüfung bestehen
(`/tmp/zentralbank-bilanz-modell-unit-final.log`); App- und Android-Testpaket-
Build bestehen (`/tmp/zentralbank-bilanz-modell-final.log`). ADB meldet weiterhin
kein verbundenes Gerät. Native Canvas-/Achsenlayouts, kleine Displays und
Bildzeiten bleiben offen. Der Legacy-Finanzdaten-Fallback selbst sowie die
separaten Emissions- und Verwaltungsdiagramme sind durch diesen Schritt nicht
vollständig asynchron geworden. Das Gesamtziel bleibt offen.

### Säulenkomponenten nach Farbe teilen und große Rundenauswahl virtualisieren

Der gemeinsame Säulenprovider für Emissions-, Außenhandels- und Marktplatz-
diagramme legte normale und gepunktete LineComponents je Serienposition an.
Bei 20.000 Emissionsserien mit sieben wiederkehrenden Spielerfarben durchliefen
beide Komponentenlisten jeweils 20.000 Positionen. Die Komponenten enthalten
echte Android-Paints und Pfade; die sieben Farb-/Stilkombinationen genügen für
die Darstellung.

Der Provider erstellt jetzt einen Farbindex mit einer kompakten Zuordnung für
jede Serie. Normale und gepunktete Komponenten werden nur für die unterschiedlichen
Farben angelegt. Jede einzelne Serie bleibt vorhanden und erhält über ihre
ursprüngliche Position die richtige Farbe. Prognoseentscheidung und gestrichelter
Stil bleiben vom X-Wert abhängig; die breiteste Säule verwendet weiterhin den
normalen Stil. Die Optimierung betrifft den gemeinsamen Provider aller drei
Diagrammbereiche, nicht nur die Anleihenansicht.

Zwei JVM-Tests prüfen den Farbindex mit 20.000 Serien, sieben Farben, umgekehrter
Reihenfolge, einer zusätzlichen Farbe, leeren Daten, Transparenz und wiederholten
Farben. Die vollständige Farbfolge nach Rückabbildung ist identisch. Ein neu
vorbereiteter Index verändert den alten nicht. Die eigentliche Android-
Komponentenzählung ließ sich nicht als JVM-Test ausführen: Vico konstruiert native
Paints. Der Versuch wurde durch einen nativen Test ersetzt; zusätzliche Paint-
oder Log-Mocks wurden nicht eingeführt. Der gebaute Gerätetest
`SaeulenKomponentenLastTest` prüft 20.000 Serien, sieben normale und sieben
gepunktete Objektidentitäten, alle Farben und den Stil vor/nach der Prognosegrenze.
Diese native Objektzählung ist noch nicht ausgeführt und kein gemessener
Speicher- oder Bildzeitgewinn wird behauptet.

Der Emissions-Tab merkt sich außerdem seine sortierten Balken und deren
Legendenzuordnung. Unveränderte Eingaben sortieren und formatieren diese nicht
erneut. Die Spielerpositionen werden über einen Namenindex bestimmt, die
bisherige Sortierreihenfolge und alle Emissionsbalken bleiben erhalten. Der kalte
Emissions-Modellaufbau ist dadurch noch nicht vollständig asynchron.

Die Header-Dropdowns verwenden jetzt begrenzte LazyColumns. Das ist besonders
für die Rundenauswahl der Verwaltungsansicht relevant, die zuvor sämtliche
Rundeneinträge gleichzeitig komponierte. Auch die Liste der Rundenbezeichnungen
wird bei unveränderter Rundenzahl wiederverwendet. Ein neuer nativer
`AnleihenRundenAuswahlLastTest` prüft den tatsächlichen Header-Auswahlbaustein mit
10.000 Runden: begrenzte komponierte Menüknoten, Erreichen von Runde 0, Auswahl,
Schließen sowie erneutes Öffnen und Rückkehr zu Runde 9.999 mit den exakten
Callbackwerten. Es handelt sich um einen Komponentenlasttest; die vollständige
Verwaltungsansicht mit 10.000 Engine-Runden wird damit nicht als geprüft erklärt.

Die vollständige App-Unit-Suite, Architekturprüfung sowie App- und Android-
Testpaket-Build bestehen (`/tmp/zentralbank-emissionen-stile-runden-final.log`).
ADB meldet weiterhin keine verbundenen Geräte. Beide neuen nativen Tests sind
nur gebaut. Komponentenidentitäten auf Android, vollständige Popup-Messung auf
kleinen Displays und Bildzeiten aller drei betroffenen Diagramme bleiben offen;
das Gesamtziel bleibt aktiv.

### Emissionsmodell aus unveränderlichen Werten im Hintergrund aufbauen

Der Leitzins-/Emissions-Tab sortierte und berechnete beim ersten Öffnen noch auf
dem UI-Thread. Auch Fortschreibung und Vico-Aufbau liefen dort, obwohl die
wiederholten Aufrufe inzwischen gepuffert waren.

Die Ansicht erfasst jetzt einen kleinen Wert-Snapshot je Anleihe: Emissionsrunde,
Schuldnername, Nennwert und Kupon. Hintergrundaufträge erhalten diese Werte,
immutable Rundenobjekte, die Namenreihenfolge und den Zeitpunkt. Sie greifen
nicht auf veränderliche Spieler-/Handelsregister-Caches zu. Sortierschlüssel
werden pro Anleihe einmal bestimmt; anschließend werden alle Balken, Leitzinsen
und die tatsächlichen Column-/Line-Modelle auf Dispatchers.Default aufgebaut.
Ein neuer Datensatz oder Zeitpunkt beginnt mit leerem Modell und zeigt explizit
„Emissionsdiagramm wird aufbereitet …“. Scroll- und Zoomzustand liegen außerhalb
dieses Ladezweigs. Tab-Auswahl bleibt bedienbar.

Sortierung nach Runde, Spielerposition und Nennwert, ganzzahliger Emissionszins,
Subrunden-X-Positionen und gepunktete Prognose entsprechen der bisherigen
Darstellung. Unbekannte Emittenten werden wie bisher ausgelassen. Fehlende
historische Zinsrunden verwenden den aktuellen Leitzins; bei doppelter Runden-ID
gewinnt der erste Eintrag. Jeder gültige Emissionsbalken bleibt als eigene Serie
vorhanden. Kompakte Gruppenschlüssel vermeiden vollständige Eingabehashes.
Abbruchprüfungen erfolgen während der Anleihenvorbereitung, Balkenberechnung,
Fortschreibung und zwischen den Vico-Serien; Sortierung und einzelne Builder-
Operationen werden nicht mitten im Aufruf unterbrochen.

Zwei neue JVM-Tests bestehen. Der tatsächliche Recomposer verarbeitet 20.000
Emissionen und 10.000 historische Zinsrunden. Gegen eine Referenz der bisherigen
Pipeline werden alle Balken, Reihenfolgen, X-/Y-Koordinaten, Emittentennamen und
sämtliche Leitzins-/Prognosepunkte des echten Vico-Modells verglichen. Weitere
Fälle prüfen kurze/leere Historien, unbekannte Emittenten, doppelte Runden-IDs,
andere Spielerreihenfolge, andere Spieleranzahl, zukünftige Zinsen, 20 unveränderte
Kompositionen und zehn schnelle Zeitpunkt-/Zinswechsel. Die erste Berechnung
liest genau 20.000 Anleihesnapshots außerhalb des Kompositionsthreads; die 20
Wiederholungen verwenden dasselbe Ergebnis. Kein Anleihenlistenhash wird
aufgerufen, und das alte Ergebnis bleibt unverändert. Ein zweiter Test bricht
nach 20 von möglichen 20.000 Anleihen ab, bevor Sortierung und Modell geliefert
werden. Die bestehende JVM-Trace-Brücke wird verwendet; Android-Paints werden
hier nicht simuliert.

Ein neuer nativer `EmissionsDiagrammLastTest` lädt den tatsächlichen Chart-
Baustein mit 20.000 Anleihen und mehr als 10.000 fortgeschriebenen Zinsrunden.
Er prüft die Modellmengen über Semantik, Pinch-Zoom, horizontales Scrollen,
Zeitpunktwechsel und Zustandsbehalt und zeichnet echte FrameMetrics auf. Dies
ist ein Komponentenlasttest mit einer großen synthetischen Partie, kein
vollständiger Engine-Dauerlauf. Die vorhandenen Registertests warten nach einem
Tabwechsel zusätzlich auf das tatsächliche Emissionsmodell. Der neue Gerätetest
ist gebaut, aber noch nicht ausgeführt.

Die vollständige App-Unit-Suite, Architekturprüfung und beide Android-Paket-
Builds bestehen (`/tmp/zentralbank-emissionen-async-final.log`). ADB meldet weiterhin
keine verbundenen Geräte. Snapshot-Erfassung und einzelne Register-Getter bleiben
auf dem UI-Thread. Native Darstellung vieler überlappender Säulen, Zoom-/Scroll-
Beibehalt, Speicherverbrauch und Bildzeiten sind noch nicht nachgewiesen; das
Gesamtziel bleibt offen.

### Verwaltungsbestände über einen Fälligkeitsindex abfragen

Das Verwaltungsdiagramm filterte bei jeder Komposition alle Anleihen nach
Spieler und Rundengrenze und zählte die aktiven Einträge anschließend dreimal
nach Laufzeit. Bei langen Historien und wiederholter Rundenauswahl entstand so
immer wieder derselbe Aufwand.

Die Ansicht erfasst jetzt einen unveränderlichen Snapshot aus Schuldnername,
Laufzeit und Fälligkeit. Ein Hintergrundauftrag gruppiert und sortiert die
Fälligkeiten pro Spieler und Laufzeitklasse. Jede Rundenauswahl bestimmt die
Anzahl mit drei binären Suchen. Die Grenze bleibt inklusiv: Fälligkeit gleich
gewählter Runde zählt weiterhin mit. Laufzeitklassen sind unverändert 1–2, 3–6
und mindestens 7. Andere Laufzeiten werden wie zuvor in keiner Klasse gezählt.
Es wird keine zusätzliche Emissionsgrenze eingeführt.

Unveränderte Anleihendaten behalten denselben Index bei Spieler- und
Rundenwechseln. Neue Daten beginnen mit leerem Index und einer ausdrücklichen
Ladeanzeige. Der globale Leerzustand benötigt keine fertigen Bestände. Die bis
zu sechs Werte des Säulendiagramms werden danach synchron als kleines direktes
Vico-Modell übernommen, sodass ein Rundenwechsel nicht erst später eine alte
Producer-Transaktion ersetzen muss. Standort-/Banklimits sowie Legendenverhalten
bleiben erhalten. Scroll- und Zoomzustand liegen außerhalb des Ladezweigs.

Drei neue JVM-Tests bestehen. Bei 20.000 Anleihen werden alle 10.000 Abfragen
gegen die bisherige Filter-/Zählreferenz verglichen, einschließlich Spieler- und
Rundenwechseln. Grenzfälle prüfen gleiche Fälligkeiten, negative und Int-
Grenzrunden, unbekannte Spieler und ungültige Laufzeitklassen. Die Referenz
benötigte lokal etwa 0,94–1,05 s, der Indexaufbau etwa 9–11 ms und die 10.000
Indexabfragen zusammen etwa 4 ms. Das sind kontrollierte JVM-Vergleiche, keine
Messung der gesamten Android-Ansicht und keine Bildratenzusage.

Der tatsächliche Recomposer-Test prüft Hintergrundaufbau, anfänglich leeren
Zustand, 60 Spieler-/Rundenwechsel mit derselben Indexinstanz, neue und leere
Anleihendaten sowie unveränderte ältere Ergebnisse. Die ursprünglichen 20.000
Snapshot-Einträge werden insgesamt nur einmal gelesen und nie als Listenhash
verwendet. Ein Abbruchtest beendet den Aufbau nach 20 von möglichen 20.000
Einträgen. Sortierung einzelner Klassen wird nicht mitten im Aufruf unterbrochen.
Die bestehende JVM-Trace-Brücke wird verwendet.

Der neue native `VerwaltungsDiagrammLastTest` enthält zwei Fälle. Ein
Komponentenlasttest prüft die tatsächlichen gerenderten Modellwerte bei 20.000
Anleihen, 20 Rundengrenzen, Spieler-, Legenden-, Daten- und Leerwechseln sowie
Standortlimits und Globalansicht; FrameMetrics werden aufgezeichnet. Der zweite
öffnet das vollständige Register einer großen synthetischen Partie, wählt einen
Spieler, wechselt in die Verwaltung, prüft die Bestände, wechselt den Spieler
und kehrt zur letzten gefilterten Anleihenkarte mit Ablaufdialog zurück. Diese
Fälle ersetzen keinen vollständigen Engine-Dauerlauf.

Die vollständige App-Unit-Suite, Architekturprüfung sowie App- und Android-
Testpaket-Build bestehen (`/tmp/zentralbank-verwaltung-index-final.log`). Der
zusätzliche vollständige Registertest ist ebenfalls gebaut
(`/tmp/zentralbank-verwaltung-register-testpaket.log`). ADB meldet weiterhin kein
verbundenes Gerät; beide neuen nativen Fälle sind unausgeführt. Eingabereaktion,
kleine Displays und tatsächliche Bildzeiten bleiben damit im Gesamtziel offen.

### Große Truppenauswahlen ohne quadratische ID-Suche prüfen

Der Callback der Detailkarten filterte alle Kriegseinheiten mit `id in ids`,
wobei `ids` eine Liste ist. Erst danach wurden Startposition, Vollständigkeit
und Besitzer geprüft. Bei 20.000 Einheiten und 10.000 gewählten IDs zählte der
JVM-Referenzlauf exakt 150.005.000 String-Listenvergleiche und etwa 230 ms für
diese Auswahlprüfung.

Die Prüfung erstellt jetzt einmal eine ID-Menge und durchläuft die Einheiten
in einem Zug. Sie bestimmt die gemeinsame Startkante und prüft dabei Besitzer
und Trefferanzahl. Fehlende IDs, gemischte Positionen/Besitzer und Duplikat-
konstellationen liefern dieselben Ergebnisse wie die bisherige Prüfung. Die
ursprüngliche Auswahl-ID-Liste wird nicht sortiert oder geändert und weiterhin
unverändert als Bewegungsentwurf übernommen. Im Vergleichslauf wurden keine
linearen Listenmitgliedschaften mehr aufgerufen; die Prüfung benötigte etwa
3,5 ms. Das ist ein lokaler JVM-Einzelvergleich, keine native Eingabe- oder
Bildzeitmessung.

Zusätzlich filtern Detailkarten die beweglichen IDs jetzt gemeinsam einmal je
Ziel-/Berechtigungsstand. Dieselben Listen werden zur Mengenanzeige und zur
Validierung gespeicherter Auswahlen verwendet. Unveränderte Mengen- oder andere
Kompositionsänderungen erzeugen keine neuen Filterlisten. Bei geänderten
Ziel-IDs oder Bewegungsberechtigungen bleibt die bisherige Regel zur Übernahme
bzw. Rücksetzung der Auswahl erhalten. Wenn keine Einheit beweglich ist, müssen
die Ziel-ID-Listen überhaupt nicht gelesen werden. Die Zuordnung bleibt nach
Zielschlüssel und ursprünglicher ID-Reihenfolge erhalten.

Drei neue JVM-Tests bestehen. Die große Auswahlprüfung verwendet 20.000 Einheiten
und 10.000 IDs in umgekehrter Reihenfolge; die gezählte Listenvergleichszahl ist
null und die Startkante korrekt. Weitere Fälle vergleichen die vollständige
bisherige Prüfung bei leeren, unbekannten, fehlenden und doppelten IDs,
Duplikaten in den Einheiten, anderen Besitzern, fehlendem aktivem Spieler und
verschiedenen Positionen. Ein tatsächlicher Recomposer-Test prüft 1.000 Ziele
mit zusammen 20.000 IDs: 60 weitere Kompositionen verwenden dieselbe Map und
lesen die Quelle nicht erneut. Neue Berechtigungen, entfernte Ziele, leere
Bewegungsmenge und andere IDs werden korrekt übernommen; alte Ergebnisse bleiben
stabil. Reihenfolge und doppelte Ziel-IDs bleiben wie zuvor erhalten, kein
ID-Listenhash wird aufgerufen. Die bestehende JVM-Trace-Brücke wird verwendet.

Ein zusätzlicher nativer Fall in `BauwerkInfoSammlungLastTest` verwendet den
tatsächlichen Detailkarten-Layer mit 1.000 Karten, 20.000 eigenen und 10.000
fremden Einheiten. Er verändert die Menge 20-mal, prüft die vollständige Auswahl
und Startkante des gemeinsamen Callbacks, scrollt bis zur letzten Karte und
zurück, wechselt zwischen verankerter Einzelkarte und Liste, verändert die
Berechtigungen und prüft die Abweisung einer inzwischen fremden Einheit.
FrameMetrics werden während der Bedienung aufgezeichnet. Dies ist ein
Komponenten-/Callback-Lasttest ohne native 3D-Welt und ohne Ausführung der
Bewegungsaktion durch die Engine. Diese Gesamtabläufe bleiben separat offen.

Die vollständige App-Unit-Suite, Architekturprüfung und beide Android-Paket-
Builds bestehen (`/tmp/zentralbank-truppen-auswahl-final.log`). ADB meldet weiterhin
kein verbundenes Gerät. Der neue native Test ist nur gebaut; reale Bildzeiten,
Bedienung im vollständigen Spiel und die übrigen Konfliktdialoge sind dadurch
noch nicht als flüssig nachgewiesen. Das Gesamtziel bleibt aktiv.

### Kartenberechtigungen und markierte Wasserwege bei unveränderten Eingaben behalten

Die Kartenansicht ermittelte aufwertbare Ecken, eigene Seewege und bewegliche
Truppen in jeder Brettkomposition neu. Bei vielen Bestandsobjekten entstanden
ständig neue Mengen; nachgelagerte Detailkarten mussten zusätzlich deren
Inhaltsgleichheit prüfen. Die ausgewählte Schiffsroute wurde ebenfalls erneut
gesucht und ihr Wasserweg nachgefragt. Selbst ein Treffer im fachlichen
Wasserwegcache benötigt den Hash der gesamten Geländeliste.

Die drei Berechtigungsmengen werden jetzt getrennt nach ihrer tatsächlichen
Bestandsliste, Spieler und Freigabezustand wiederverwendet. Eine Truppenauswahl
ändert beispielsweise weder Aufwertungs- noch Seewegmenge. Planung und Epizug
behalten ihre bisherigen unterschiedlichen Regeln. Ohne aktiven Spieler bzw.
bei gesperrter Aktion wird die entsprechende Liste nicht durchlaufen. Die Sets
enthalten weiterhin sämtliche passenden Positionen bzw. IDs und dienen derselben
Detailkarten- und Aktionsanbindung wie zuvor.

Die Routenmarkierung merkt sich zuerst den ausgewählten Seeweg und anschließend
den geometrischen Weg nach Hexagon, Geländedaten und Endpunkten. Namen,
Besitzer, Fahrtrichtung und andere Metadaten benötigen keinen neuen rein
geometrischen Weg; neue Endpunkte oder Geometrie werden berücksichtigt. Die
vorhandene fachliche Wasserwegfunktion bleibt die Referenz. Neue/fehlende oder
abgewählte Seewege liefern weiterhin die passende Route bzw. eine leere Menge.

Zwei neue tatsächliche Recomposer-Tests bestehen. Der Berechtigungstest verwendet
10.000 Ecken, 10.000 Seewege und 20.000 Kriegseinheiten. Alle Spieler-/Planungs-/
Epizug-/Auswahlkombinationen stimmen mit den bisherigen Filtern überein,
einschließlich Bauwerktypen, intaktem/belagertem/zerstörtem Zustand und fehlendem
Spieler. Die erste Abfrage liest insgesamt 40.000 Bestandsdatensätze; 60 weitere
Kompositionen lesen sie nicht erneut und behalten dieselbe Ergebnisinstanz.
Einheitenänderungen und leere Bestände werden korrekt übernommen, alte Ergebnisse
bleiben stabil, und kein Bestandslistenhash wird aufgerufen.

Der Routentest verwendet über 6.000 Geländefelder und 1.000 Seewege. Nach Aufbau
der Testkarte liest die erste Auswahl 1.000 Routeinträge; 60 weitere Kompositionen
verursachen weder weitere Eintragssuchen noch Geometriehashes und behalten
dieselbe Routenmenge. Metadaten-, Besitzer- und Richtungsänderungen benötigen
keine neue geometrische Abfrage. Andere Endpunkte, unbekannte/abgewählte Route
und geänderte Geländedaten werden korrekt übernommen. Kosten der jeweiligen
Testkarten-Konstruktion sind von diesen UI-Zählungen getrennt; sie werden damit
nicht als beseitigt erklärt. Die bestehende JVM-Trace-Brücke wird verwendet,
kein Android-Renderer simuliert.

Ein neuer nativer `KartenDetailBerechtigungenLastTest` verbindet die abgeleiteten
Mengen mit dem tatsächlichen Detailkarten-Layer. Bei 40.000 synthetischen
Bestandsobjekten prüft er sichtbare Aufwertungs-, Routen- und Truppenaktionen,
exakte Callbackdaten sowie Auswahl-, Planungs-, Epizug-, Spieler-, Besitzer- und
Leerwechsel. FrameMetrics werden während der Bedienung erfasst. Dies ist ein
Komponenten-Integrationstest ohne komplette 3D-Szene und ohne Engine-Ausführung
der angeforderten Aktionen. Der Test ist gebaut, noch nicht ausgeführt.

Die vollständige App-Unit-Suite, Architekturprüfung sowie App- und Android-
Testpaket-Build bestehen (`/tmp/zentralbank-karten-vorbereitung-final.log`). ADB
meldet weiterhin kein verbundenes Gerät. Einmaliger Berechtigungsaufbau und
kalte Wasserwegsuche bleiben synchron; native Kameraflüssigkeit, tatsächliche
Aktionsausführung und Bildzeiten des vollständigen Spiels sind weiterhin offen.

### Gemeinsame Wasserwegabfragen ohne wiederholte Geländelistenhashes

Beim Prüfen der kalten Routenmarkierung zeigte sich ein vorgelagerter Aufwand:
Auch die 3D-Modellprojektion fragt den Wasserweg für jedes Frachtschiff ab. Der
fachliche Routencache verwendete Hexagon und komplette Geländeliste direkt im
Schlüssel. Jeder Cachetreffer berechnete den Listenhash erneut, bei containsKey
und get sogar zweimal. Eine Hintergrundverlagerung nur der ausgewählten
Markierung würde diese Arbeit beim gesamten Modellaufbau nicht beseitigen.

Spielkarten halten jetzt einen lazy aufgebauten Geometrieschlüssel mit einmal
berechnetem Listenhash. Der Routencache kombiniert ihn mit den beiden Endpunkten.
Ein synchronisierter, auf acht Einträge begrenzter Pool teilt die zuletzt
verwendeten inhaltlich gleichen Geometrien auch zwischen Kartenkopien bzw.
JSON-Neuladungen. Die Gleichheitsprüfung verwendet weiterhin vollständige Werte,
so dass Hashkollisionen keine unterschiedlichen Geometrien vermischen. Der
bestehende Routencache bleibt auf 128 Wege einschließlich nachgewiesener
Nicht-Erreichbarkeit begrenzt. Neue bzw. verdrängte Geometrien können weiterhin
Wertvergleiche benötigen. Wie bei den bestehenden Modellindizes wird eine
unveränderliche Geländeliste vorausgesetzt; Änderungen erfolgen als Kartensnapshot.

Im JVM-Referenzlauf mit 6.142 Geländefeldern und 2.000 gleichen Wasserwegabfragen
wurden 4.000 vollständige Listenhashes und etwa 149 ms beobachtet. Nach der
Änderung waren es nach dem Kartenaufbau null weitere Listenhashes und rund 2 ms.
Aufwärmung und Testreihenfolge unterscheiden sich; das ist keine native
Bildzeit- oder Beschleunigungsquote für das gesamte Spiel.

Vier neue Domain-Tests bestehen. Neben dem großen Zählfall prüfen sie
Kartenkopien, inhaltlich gleiche neue Listen, JSON-Rundlauf ohne Speicherung des
internen Caches, tatsächlich gleiche Listenhashes bei verschiedenen Geometrien,
Cache-Verdrängung durch 16 andere Geometrien sowie parallele Anfragen von vier
Threads an 32 Kartenkopien. Ergebnisse werden gegen eine unabhängige, stabil
sortierte Breitensuche verglichen, einschließlich nicht erreichbarer Ziele und
gleicher Start-/Zielpunkte. Die fachliche Wegberechnung selbst bleibt unverändert.

Ein zusätzlicher App-Integrationstest baut fünfmal das tatsächliche
`Spielbrett3DModell` einer großen Karte mit 1.000 Schiffsobjekten auf und wechselt
dabei die Routenmarkierung. Alle Geländefelder, Schiffs-IDs, Reihenfolgen und
Bewegungsrouten bleiben vollständig enthalten; es entstehen keine erneuten
Geländelistenhashes. Die zusätzliche Markierungsauflage wird dabei von den
Schiffsobjekten unterschieden. Der bestehende Recomposer-Routentest wurde an
diesen stärkeren Domain-Cache angepasst und besteht weiterhin. Dies sind
Daten-/Modelltests ohne native SceneView-/Filament-Darstellung.

Domain (194), Anwendung (43), Netzwerkadapter (12) und Android-App (256) sind mit
insgesamt 505 Unit-Tests grün. Architekturprüfung sowie App- und Android-
Testpaket-Build bestehen (`/tmp/zentralbank-wasser-geometrie-final.log`). ADB meldet
weiterhin kein verbundenes Gerät. Es wird kein nativer Frame- oder Speichergewinn
behauptet. Eine tatsächlich noch nicht berechnete Wasserwegsuche und Teile der
3D-Modellprojektion laufen weiterhin synchron; ihre erste Öffnung sowie die
Bildzeiten des vollständigen Spiels bleiben im Gesamtziel offen.

### Gemeinsames Wassernetz für unterschiedliche Routen (2026-11-13)

Bei mehr als 128 unterschiedlichen Endpunktpaaren verdrängt der bestehende
Wegcache laufend seine Ergebnisse. Jede erneute Suche baute bisher sämtliche
Wasser-Wasser-Kanten und die Zuordnung zu ihren Endpunkten neu auf. Außerdem
wurden die Nachbarkanten an jedem besuchten Punkt erneut sortiert. Dieser Aufwand
fällt beispielsweise bei vielen unterschiedlichen Schiffsverbindungen während
Kartenvalidierung und 3D-Modellaufbau an.

Ein eigener synchronisierter LRU-Cache hält jetzt die bereits sortierten
Nachbarkanten für höchstens acht Geometrien. Er ist vom Cache der 128 einzelnen
Wege getrennt, damit dort zurückgehaltene Geometrieschlüssel nicht zusätzlich
128 vollständige Wassernetze festhalten. Der Aufbau erfolgt außerhalb des
Monitors; parallele Erstaufrufe dürfen dasselbe Netz vorübergehend mehrfach
berechnen, anschließend verwenden sie den bereits eingesetzten Wert. Besitzer,
Blockaden und Einheiten beeinflussen diese rein geometrische Suche weiterhin
nicht. Änderungen der Landgeometrie erzeugen einen anderen Schlüssel; echte
Hashkollisionen werden anhand der vollständigen Geometrie unterschieden.

Der neue JVM-Lasttest fragt auf einer Wasserkarte mit Radius 32 zweimal 256
unterschiedliche benachbarte Endpunktpaare ab. Damit reichen die 128 Plätze des
Wegcaches nicht für den nächsten Durchlauf. Alle 512 erwarteten Wege bestehen
aus exakt der jeweiligen direkten Kante. Im Ausgangslauf dauerte dieser Teil
rund 6.421 ms, nach der Änderung rund 19 ms. Das erste Wassernetz ist im
Zeitabschnitt enthalten; die Testvorbereitung ermittelt die erwarteten Kanten
separat und füllt den Netzcache nicht. Dies ist ein JVM-Vergleich, keine native
Bildzeitmessung; Aufwärmung und Testreihenfolge können die Zeiten beeinflussen.

Ein weiterer Test vergleicht zweimal 160 unterschiedliche längere Wege auf einer
verzweigten Karte mit Landhindernissen gegen eine unabhängige, stabil sortierte
Breitensuche. Er prüft die vollständigen Kantenfolgen einschließlich ihrer
Reihenfolge nach Verdrängung aus dem Wegcache. Die bestehenden Tests decken
zusätzlich JSON/Kopien, parallele Anfragen, gleiche Start-/Zielpunkte und
nicht erreichbare Ziele ab. Beim Kollisions-/Verdrängungstest werden nach 16
anderen Geometrien auch bisher unbenutzte umgekehrte Endpunktpaare abgefragt,
damit das wieder aufgebaute Wassernetz geprüft wird.

Die erste Netzberechnung und jede eigentliche Breitensuche laufen weiterhin
synchron. Die Speicherbelegung des zusätzlichen begrenzten Caches und die
Bildzeiten im nativen vollständigen Spiel sind noch zu messen. ADB meldet in
diesem Durchlauf kein verbundenes Android-Gerät.

Der ergänzte App-Integrationstest erzeugt drei vollständige `Spielbrett3DModell`-
Snapshots mit 1.000 unterschiedlichen Schiffsverbindungen und wechselnder
Routenmarkierung. Alle 1.000 IDs, ihre Reihenfolge und sämtliche direkten
Bewegungsrouten bleiben erhalten. Beide Frachtrichtungen kommen vor. Rund 13 ms
wurden für die drei Modellaufbauten zusammen gemessen, ohne Kartenkonstruktion
und ohne native Darstellung. Die synthetische Belegung enthält keine aktiven
Hafenobjekte und belegt deshalb keine im vollständigen Spiel legal erreichbare
Maximalbelegung.

Die vollständige Prüfung einschließlich Architekturprüfung, App-APK und
Android-Test-APK besteht (`/tmp/zentralbank-wassernetz-final.log`). Nach Ergänzung
der Verdrängungsprüfung und des Modelllasttests wurden Domain und Android-App
erneut vollständig getestet (`/tmp/zentralbank-wassernetz-ergaenzung.log`).
Insgesamt bestehen jetzt 508 Unit-Tests: Domain 196, Anwendung 43,
Netzwerkadapter 12 und Android-App 257. Native UI-, Frame- und Speicherprüfungen
bleiben weiterhin offen; die Änderung ist kein Abschluss der gesamten UI-Matrix.

### Handelslinien-Kontrolle gemeinsam für den 3D-Modellaufbau (2026-11-13)

Der direkte `Spielkarte.zu3DModell`-Pfad fragte pro Handelslinie getrennt nach
Gewalthaber und verbundenen Spielern. Jede dieser Einzelabfragen baute die
Zuordnung aller Schienen zu ihren Ecken erneut auf und lief anschließend die
Route bis zu ihren Bauwerk-Endpunkten ab. Ein Lastfall mit 1.500 gültigen inneren
Schienen und 80 Bahnhöfen auf 6.144 Landfeldern las dadurch beim Modellaufbau
4.501.500 Schieneneinträge. Der gemessene JVM-Modellaufbau dauerte rund 170 ms.

`KartenAuswertung.handelslinienKontrolle` stellt jetzt eine gemeinsame fachliche
Auswertung für alle Linien bereit. Das Netz wird einmal aufgebaut. Endpunkte
werden je gerichteter Schienenhälfte innerhalb dieses Aufrufs gespeichert und
für weitere Linien derselben unverzweigten Route verwendet. Die Suche bleibt
iterativ; lange Strecken benötigen keinen tiefen Aufrufstapel. Offene Enden,
Abzweige und besitzerlose Ringe ergeben weiterhin keinen Endpunkt. Ein vorhandenes
nicht zerstörtes Bauwerk beendet die Suche vor der Prüfung der Verzweigung.
Zerstörte Schienen bleiben wie bisher Teil dieser geometrischen Routenbewertung;
zerstörte Bauwerke sind keine Besitzer-Endpunkte. Es wurde keine neue
Befahrbarkeitsregel eingeführt.

Der 3D-Modellaufbau verwendet diese gemeinsame Auswertung für Farben und
Besitzerdetails. Die bisherigen Einzelabfragen verwenden dieselbe Suchlogik.
Es gibt keinen globalen oder zwischen Spielständen weiterverwendeten Cache;
Besitzerwechsel, Bau, Abriss und Zustandsänderungen werden mit dem übergebenen
Snapshot neu ausgewertet. Der getrennte Kartenbeobachtungs-Pfad bleibt eine
reine Zuordnung bereits autoritativ gelieferter Daten.

Im Modelllasttest sank die Zahl der Schienenlistenzugriffe auf 4.500, also drei
Durchläufe für Netzaufbau, gemeinsame Ergebniszuordnung und Darstellung. Ein
JVM-Lauf ergab rund 33 ms. Der Test prüft alle 1.500 Positionen in ihrer
ursprünglichen Reihenfolge sowie sämtliche Spielermengen und den angezeigten
kontrollierenden Spieler gegen die fachlichen Einzelabfragen. Die Schranke von
höchstens drei Durchläufen wird explizit geprüft. Die Testkarte verwendet gültige
Geometrie und Belegungen, belegt aber keine durch eine vollständige Partie mit
regulären Bauteilbeständen erreichbare Maximalbelegung.

Drei zusätzliche Domain-Tests vergleichen die Auswertung mit einer unabhängigen
Direktsuche ohne gemeinsamen Index. Abgedeckt sind Ringe mit/ohne Bauwerk, offene
Strecken, Abzweige, Belagerung/Zerstörung, Besitzerwechsel, unveränderte frühere
Snapshots, fehlende Kanten und leere Netze sowie 24 deterministische gemischte
Netze mit unterschiedlichen Belegungsdichten. Eine zusätzliche unverzweigte
Route mit 2.039 Kanten prüft alle beiden Besitzer-Endpunkte und fehlende exklusive
Kontrolle, ohne rekursive Suche. Die bestehende fachliche Testsammlung bleibt
Teil der Gesamtprüfung.

Diese Messungen betreffen Datenaufbereitung auf der JVM. Sie belegen keine
native Bildrate, Speichergrenze oder flüssige Interaktion des gesamten Spiels.
Auch die verbleibende Transport-/Anschlussauswertung von Feldanlagen im selben
Modellpfad ist separat zu prüfen. ADB meldet weiterhin kein verbundenes Gerät.

Die Gesamtprüfung ist erfolgreich: Domain 199, Anwendung 43, Netzwerkadapter 12
und Android-App 258, zusammen 512 Unit-Tests ohne Fehler oder übersprungene Tests.
Architekturprüfung und Builds von App- und Android-Test-APK bestehen ebenfalls
(`/tmp/zentralbank-schienen-final.log`). Die native UI-Matrix bleibt offen.

### Anschluss und Betriebszustand vieler Feldanlagen gemeinsam (2026-11-13)

Im direkten 3D-Modellpfad wurden für jede Feldanlage zuerst der effektive Zustand
und danach erneut die Anschlussstärken abgefragt. Die Zustandsberechnung
berechnet bei nicht zerstörten Anlagen ihrerseits die Anschlussstärken. Für
jeden dieser Aufrufe baute `transportWeg` pro Hauptbahnhof das Transportnetz neu
auf und berechnete die Einzugsgebiete aller möglichen Verwaltungsgebäude erneut.
Der neue Modelllasttest verwendet 600 Anlagen aller drei gespeicherten Zustände,
1.000 gültige innere Schienen, zwei Hauptbahnhöfe und 38 Großbahnhöfe auf einer
Karte mit 1.536 Landfeldern. Vor der Änderung wurden im Modellaufbau 2.003.000
Schieneneinträge gelesen; der gemessene JVM-Zeitabschnitt dauerte rund 959 ms.

`KartenAuswertung.feldAnlagenAuswertung` berechnet jetzt die Anschlussstärken und
den effektiven Zustand aller vorhandenen Anlagen gemeinsam. Pro Spieler mit
intaktem Hauptbahnhof werden Blockaden und Transportnetz einmal aufbereitet.
Eine rückwärts gerichtete Suche ab dem Hauptbahnhof bestimmt, welche Gebäude ihn
in tatsächlicher Transportrichtung erreichen können. Dies ist bei Frachtschiffen
entscheidend: die Kanten dürfen nicht ungerichtet behandelt werden. Die
Einzugsgebiete der erreichbaren eigenen intakten, nicht blockierten Gebäude
werden einmal je Gebäude berechnet. Pro Feld und Spieler zählt wie bei der
bisherigen stärksten Transportverbindung der höchste Produktionsfaktor.

Der ursprüngliche `transportWeg` bleibt für vollständige, stabil ausgewählte
Transportfolgen unverändert. Die neue Sammelauswertung entscheidet nur über
Anschlussstärke und Zustand und verwendet die bestehenden Fachfunktionen für
Schiffs-/Schienennetz, Blockaden und Einzugsgebiete. Die Darstellung übernimmt
beide Werte daraus. Zerstörte Anlagen bleiben zerstört und erhalten dennoch
weiterhin ihre Anschluss-/Spielerdetails; gespeicherte aktive oder verlassene
Anlagen werden wie zuvor nach tatsächlichem Anschluss eingestuft. Es wird kein
Cache zwischen Karten- oder Konfliktsnapshots behalten.

Nach der Änderung liest der gleiche Modelllasttest 5.000 Schieneneinträge; ein
JVM-Lauf ergab rund 33 ms. Die Grenze von höchstens sechs vollständigen
Schienendurchläufen wird geprüft. Alle 600 Positionen in ihrer Reihenfolge,
Spielermengen und Darstellungszustände werden gegen die bisherigen
Einzelauswertungen verglichen. Die synthetische Karte hat gültige Belegungen,
ist jedoch kein Nachweis einer durch eine vollständige Partie mit regulären
Bauteilbeständen erreichbaren Maximalbelegung. Der Messabschnitt umfasst den
Modellaufbau, nicht die vorbereitende Referenzberechnung oder native Darstellung.
Aufwärmung und Testreihenfolge beeinflussen die Zeitwerte.

Zwei neue Domain-Tests vergleichen sämtliche Anschlussstärken und Zustände mit
`anschlussStaerke`/`effektiverZustand` auf Basis der bisherigen Transportwegsuche.
16 deterministische Netze mit unterschiedlichen Schienen-/Gebäudezuständen,
Gebäudetypen, zwei Spielern und Panzern werden jeweils im Frieden und im Konflikt
geprüft. Weitere Fälle prüfen direkten Hauptbahnhofanschluss ohne Schiene,
fehlenden oder belagerten Hauptbahnhof, Besitzerwechsel, zerstörte Anlagen bei
weiterhin bestehendem Anschluss, leere Belegung und unveränderte alte Snapshots.
Der bestehende Frachtschiff-Test prüft die neue Sammelauswertung zusätzlich in
beiden Fahrtrichtungen sowie im Fall einer aktiven Hafenblockade gegen die
bisherigen Einzelabfragen.

Die erste Aufbereitung läuft weiterhin synchron. Die JVM-Messung belegt keine
native Bildrate oder flüssige Interaktion des vollständigen Spiels. ADB meldet
weiterhin kein verbundenes Android-Gerät; Geräte- und Speichermessungen bleiben
Teil der offenen UI-Matrix.

Die Gesamtprüfung besteht mit 515 Unit-Tests ohne Fehler oder übersprungene
Tests: Domain 201, Anwendung 43, Netzwerkadapter 12 und Android-App 259.
Architekturprüfung sowie App- und Android-Test-APK-Build sind erfolgreich
(`/tmp/zentralbank-anlagen-final.log`). Das Gesamtziel einschließlich sämtlicher
nativer UI-Aufrufe ist damit weiterhin nicht abgeschlossen.

### Erreichbarkeit innerhalb einer vollständigen WLAN-Beobachtung teilen (2026-11-13)

`BeobachtungsAuswertung.fuerSpieler` ermittelte die Erreichbarkeit mehrfach:
für die Spielerübersichten, pro Feldanlage und aktivem Spieler bei der Kontrolle
sowie erneut für die Ecken- und Feldlisten der Kartenbeobachtung. Jede Abfrage
baute das Netz einschließlich Blockaden und Hafenverbindungen neu auf. Außerdem
wurden Marktwert und vollständige Sachwertbewertung getrennt abgefragt, obwohl
die Sachwertbewertung denselben Marktwert bereits enthält.

Eine auf genau einen Beobachtungsaufbau begrenzte Datenstruktur berechnet jetzt
die erreichbaren Ecken einmal je Spieler mit der bestehenden
`ErreichbarkeitsAuswertung.erreichbareEcken`. Die erreichbaren belegten Felder
werden daraus nach derselben bisherigen Eckberührungsregel abgeleitet. Diese
Mengen versorgen Spielerübersicht, Feldkontrollen und Karten-Erreichbarkeitslisten.
Ausgeschiedene Spieler behalten ihre öffentliche Spielerübersicht; nur die
Kontroll- und Erreichbarkeitslisten der Karte schließen sie weiterhin aus.
Marktwert und fehlende Preise stammen aus derselben Sachwertbewertung.

Die Erreichbarkeit wurde bewusst nicht durch die kürzlich optimierte
Transportstärke ersetzt: sie behandelt Schiffsverbindungen ungerichtet,
berücksichtigt Waffenstillstände und erlaubt einen belagerten Hauptbahnhof als
Startpunkt. Die Produktions-/Transportauswertung hat andere Anforderungen.
Die bestehende Erreichbarkeitsfunktion und ihre Regeln bleiben unverändert.
Es gibt keinen Cache über Spielstands- oder Konfliktwechsel hinweg.

Ein neuer Lasttest baut eine vollständige Beobachtung mit 600 Anlagen, 1.000
Schienen, zwei Spielern und 20 Verwaltungsgebäuden auf einer Karte mit 1.536
Landfeldern auf. Alle erreichbaren Ecken und Felder, Kontrollen der 600 Anlagen,
Marktwerte und fehlenden Preise werden gegen die bisherigen Einzelabfragen
geprüft. Alle Topologiefelder, Handelslinien und Anlagen bleiben vollständig
enthalten. JSON-Rundlauf und der vollständige Beobachtungsvergleich nach
Betrachterwechsel sind ebenfalls abgedeckt. Die gemessenen Schienenlesungen
sanken von 4.017.000 auf 2.011.000. Ein JVM-Lauf lag vor der Änderung bei rund
1.308 ms, danach bei rund 726 ms. Der Test begrenzt die Zugriffe für diesen
konkreten Fall auf 2.420.000; er behauptet keine lineare Gesamtaufbereitung.

Ein weiterer Beobachtungstest prüft Frieden, Krieg, wirksamen Waffenstillstand,
belagerten bzw. zerstörten Hauptbahnhof, ausgeschiedene Spieler, unveränderte
frühere Snapshots und fehlende Karte. Bei der linearen Teststrecke erreicht Anna
im Frieden vier Ecken, bei der Panzerblockade zwei und nach Waffenstillstand
wieder dieselben vier. Gleichzeitig bleibt Annas Produktionsanschluss bei ihrem
belagerten Hauptbahnhof leer, was die unterschiedliche Regelauswertung absichert.

Die verbleibenden rund 726 ms sind weiterhin zu viel für eine unmittelbare
UI-Aufbereitung. Ertrags- und Marktwertberechnung enthalten noch viele einzelne
Transportabfragen; sie bleiben als nächster Engpass offen. Diese JVM-Messung ist
kein Nachweis flüssiger WLAN-Navigation oder nativer Bildzeiten. Die synthetische
Karte ist geometrisch gültig, belegt aber keine durch eine reguläre vollständige
Partie erreichte Maximalbelegung. ADB meldet weiterhin kein verbundenes Gerät.

Die Gesamtprüfung besteht mit 517 Unit-Tests ohne Fehler oder übersprungene
Tests: Domain 203, Anwendung 43, Netzwerkadapter 12 und Android-App 259.
Architekturprüfung sowie App- und Android-Test-APK-Build sind erfolgreich
(`/tmp/zentralbank-beobachtung-erreichbar-final.log`). Die vollständige native
UI-Matrix und der verbleibende hohe Beobachtungsaufwand bleiben offen.

### Ertrag und Sachwert derselben Beobachtung ohne erneute Transportsuchen (2026-11-13)

Nach dem gemeinsamen Erreichbarkeitsaufbau blieben bei der großen Beobachtung
2.011.000 Schienenlesungen und rund 726 ms JVM-Aufbereitung übrig. Die
Spieler-Ertragsübersicht und die Marktwertberechnung fragten weiterhin für viele
Felder und Spieler vollständige Transportwege ab, obwohl sie nur Anschlussstärke
bzw. die Menge angeschlossener Spieler benötigten.

Der Beobachtungsaufbau erzeugt jetzt einmal die fachliche
`feldAnlagenAuswertung` für seinen unveränderlichen Karten-/Konfliktsnapshot.
Die darin enthaltenen Produktionsanschlüsse werden getrennt von der anderen
WLAN-Erreichbarkeitsregel behandelt und gemeinsam an Ertrag und Sachwertbewertung
weitergegeben. Eine interne Ertragssicht summiert Abbau und Verarbeitung aus
den Anschlussstärken. Den Abbau-Ertrag je Lauf teilt sie mit der bisherigen
quellenbezogenen Auswertung. Vollständige Transportwege und die Zuordnung zum
verantwortlichen Verwaltungsstandort für Versorgung und Ausführung bleiben
unverändert verfügbar und werden nicht durch bloße Summen ersetzt.

Die interne Variante der Sachwertbewertung verwendet die bereits bestimmten
angeschlossenen Spieler. Die Berechnung der Bauteilwerte, exakte Centteilung,
Preisvalidierung, gespeicherter Anlagenzustand und Ermittlung fehlender Preise
bleiben dieselben Funktionen wie bei der bisherigen öffentlichen Einzelabfrage.
Die Beobachtung übergibt ausschließlich die Auswertung ihres eigenen Snapshots;
es gibt keinen Cache über Zustands- oder Konfliktwechsel hinweg.

Im unveränderten Lastfall mit 600 Anlagen, 1.000 Schienen und zwei Spielern
sanken die Schienenlesungen von 2.011.000 auf 9.000. Ein JVM-Lauf benötigte rund
36 ms statt zuvor rund 726 ms; in der vollständigen Testsuite wurden rund
58 ms beobachtet. Der bestehende Test begrenzt die Lesungen jetzt
auf zehn Schienendurchläufe und vergleicht zusätzlich sämtliche ausgegebenen
Produktions- und Gesamterträge mit den bisherigen Einzelauswertungen. Die
Kontrollen, Marktwerte, fehlenden Preise, vollständigen Topologielisten,
Betrachterwechsel und der JSON-Rundlauf bleiben ebenfalls geprüft. Zeitwerte
hängen von Aufwärmung und Testreihenfolge ab und sind keine native Bildzeit.

Die 16 deterministischen Netzfälle wurden um gemischte Anlagen ergänzt:
Geschäftsbank, Abbaueinheit, Viehhof und sämtliche verarbeitenden Betriebstypen.
Alle drei gespeicherten Anlagenzustände bleiben enthalten. Im Frieden und im
Konflikt werden für beide Spieler Abbau- und Produktionssummen gegen die
bisherigen Transportwege und Verarbeitungsstandorte verglichen. Die interne
Sachwertbewertung wird mit der bisherigen öffentlichen Bewertung bei positiven
ungeraden Centpreisen sowie fehlenden, nullwertigen und negativen Preisen
verglichen. Zusätzlich prüfen diese Fälle die tatsächliche Spielerbeobachtung
mit ihren Rohstofflisten und Marktwerten. Schienenbesitzer und Panzer sind in den
Netzfällen enthalten. Die bereits vorhandenen separaten Tests für Frachtrichtung,
Hafenblockade, Besitzerwechsel und fehlenden Hauptbahnhof bleiben Teil der
Gesamtprüfung.

Die Beobachtung ist damit in diesem JVM-Lastfall wesentlich günstiger, aber
weiterhin synchron und kein Nachweis flüssiger nativer WLAN-Navigation. Reale
Übertragung, größere Karten, Speicherverbrauch und Bildzeiten des vollständigen
Spiels sind weiterhin zu prüfen. ADB meldet auch hier kein verbundenes Gerät.

Die Gesamtprüfung bleibt grün: 517 Unit-Tests ohne Fehler oder übersprungene
Tests (Domain 203, Anwendung 43, Netzwerkadapter 12, Android-App 259),
Architekturprüfung sowie App- und Android-Test-APK-Build erfolgreich
(`/tmp/zentralbank-beobachtung-anlagen-final.log`). Die Testzahl ist unverändert;
die bestehenden Referenzfälle wurden inhaltlich erweitert. Die vollständige
native UI-Matrix bleibt offen.

### Viele Schiffe: Hafenprüfung je Besitzer und indizierte Blockaden (2026-11-13)

Die Kartenbeobachtung suchte für jedes Frachtschiff erneut alle eigenen intakten
Häfen und alle blockierten Hafenecken seines Besitzers. Die Blockadeprüfung
scannte zusätzlich für jede Kriegsschiff-Endecke die gesamte Gebäudeliste. Bei
1.000 Schiffsverbindungen, 2.000 Hafenobjekten und 16 Kriegsschiffen wurden im
vollständigen Beobachtungsaufbau 33.774.000 Hafenlisteneinträge gelesen; der
JVM-Messabschnitt dauerte rund 354 ms.

Die Beobachtung ermittelt eigene intakte und blockierte Häfen jetzt einmal je
Seewegbesitzer. Die Besitzer stammen aus sämtlichen Seewegen, damit auch
zurückgebliebene Schiffe ehemaliger bzw. ausgeschiedener Besitzer vollständig
enthalten bleiben. `ErreichbarkeitsAuswertung.blockierteHaefen` prüft den
Gebäudetyp über den bestehenden Positionsindex. Da gültige Kartensnapshots eine
Position nur einmal belegen, entspricht dies der bisherigen Listensuche. Die
Regeln für fremde Kriegsschiffe, Konfliktparteien, Waffenstillstände und
Hafentypen bleiben gleich. Die gemeinsame Sicht gilt nur innerhalb dieses
Beobachtungsaufbaus und wird bei jedem neuen Snapshot neu erzeugt.

Im gleichen Lastfall sank die Zahl der Hafenlistenzugriffe auf 26.000; ein
gezielter JVM-Lauf lag bei rund 99 ms, der vollständige Testsuitenlauf bei rund
28 ms. Die Aufwärmung beeinflusst diese Zeitwerte. Der Test begrenzt die Zugriffe auf höchstens
25 Listendurchläufe. Alle 1.000 IDs in der bisherigen Sortierung, beide
Frachtrichtungen, vollständige Wasserwege sowie aktive und blockierte Schiffe
werden geprüft. Eine unabhängige Referenz bildet die frühere lineare
Hafenblockadeprüfung nach. Die Kartenkonstruktion wärmt bereits Wasserwege und
Positionsindizes auf; dieser Messabschnitt ist deshalb keine kalte Erstöffnung
und keine native Bildzeitmessung.

Ein weiterer Test prüft Frieden, Krieg und Waffenstillstand sowie zerstörte,
belagerte, übernommene und entfernte Häfen. Schiffe ausgeschiedener und nicht mehr
in der Spielerliste enthaltener Besitzer bleiben in der Beobachtung. Frühere
Snapshots bleiben unverändert; leere Seeweglisten werden ebenfalls geprüft.
Die Blockademengen werden ausdrücklich gegen die unabhängige lineare Referenz
verglichen, nicht nur gegen die optimierte Funktion selbst.

Der bestehende App-Modelllasttest mit 1.000 verschiedenen Verbindungen wurde um
die tatsächliche `SpielZustand`-zu-`SpielBeobachtung`-zu-`Spielbrett3DModell`-
Zuordnung erweitert. Er prüft sämtliche IDs, Bewegungsrouten einschließlich
Richtung, Routenstart und Darstellung inaktiver Schiffe bei zusätzlicher
Routenmarkierung. Dies prüft die Datenübergabe des WLAN-Darstellungspfads auf der
JVM, ohne HTTP-Übertragung oder native SceneView-/Filament-Oberfläche.

Beide großen Schiffsbelegungen sind synthetische Wasser-Karten. Die 2.000
Hafenobjekte im Domain-Test erfüllen die geprüften Snapshot-/Kapazitätsbedingungen,
sind aber keine durch die regulären Küsten-Bauregeln oder eine vollständige
Partie erreichte Maximalbelegung. Der App-Test enthält bewusst keine aktiven
Hafenobjekte. Reale maximale Spielbelegung, Übertragung zwischen Geräten,
Speicherverbrauch und native Bildzeiten bleiben offen. ADB meldet weiterhin kein
verbundenes Gerät.

Die vollständige Prüfung besteht mit 519 Unit-Tests ohne Fehler oder
übersprungene Tests (Domain 205, Anwendung 43, Netzwerkadapter 12, Android-App
259). Der erweiterte WLAN-zu-3D-App-Test ist grün. Architekturprüfung sowie App-
und Android-Test-APK-Build bestehen (`/tmp/zentralbank-seeweg-beobachtung-final.log`).
Die native UI-Matrix bleibt weiterhin offen.

### Große Karten über HTTP und tatsächliche WLAN-Laufzeit; Timeout im Aktionsabruf (2026-11-13)

Ein neuer Test nutzt den echten `WlanSpielHost`, zwei `WlanSpielClient`-Instanzen,
HTTP/TCP über Loopback und eine bei jedem Ladevorgang neu aus JSON dekodierte
Ablage. Die Karte enthält 6.144 Landfelder, 1.000 Schienen, 600 Anlagen, 140
Verwaltungsgebäude einschließlich sieben Hauptbahnhöfen sowie 64 Panzer. Alle
öffentlichen Beobachtungsdaten beider Clients werden dreimal vollständig gegen
die jeweilige autoritative Beobachtung verglichen. Bei Standard-JSON-Kodierung
enthält eine Beobachtung 2.767.826 UTF-8-Bytes; dies ist keine Messung der
HTTP-Header oder eines physischen WLAN-Datenstroms.

Der Test ersetzt anschließend den autoritativen Ablage-Snapshot: ein Hauptbahnhof
ist zerstört, eine Anlage entfernt, ein Konflikt vorhanden und die Revision
steigt von 0 auf 1. Beide Clients erhalten exakt den neuen vollständigen Stand;
die alten Snapshots bleiben unverändert. Dieser Austausch ist ein Test der
Übertragung und Aktualisierung, keine behauptete Ausführung der Änderungen durch
eine reguläre Spielaktion.

Die reine Beobachtungsübertragung bestand zunächst mit rund 396–411 ms für
insgesamt sechs Abfragen beider Clients. Die zusätzliche tatsächliche
`WlanMehrspielerLaufzeit.beitreten`-Strecke schlug dagegen mit `Read timed out`
fehl. Sie lädt Beobachtung, erlaubte Aktionen und Arbeitsbereich gemeinsam. Der
produktive Lese-Timeout von acht Sekunden blieb unverändert. Vorübergehende
JVM-Stackstichproben (`/tmp/zentralbank-http-karte-profil.xml`, `-profil2.xml`,
`-profil3.xml`) zeigten wiederholten Serializeraufbau, Mindestabstandssuchen,
Ausgangsinvarianten und teure Kartenkopien bei unfinanzierbaren Baukandidaten.
Der Diagnosecode wurde danach aus dem Test entfernt.

Vier zusammengehörige Änderungen verbessern den vollständigen Aktionsabruf:

- Der Aktions-Sortierschlüssel verwendet einen gemeinsamen `SpielAktion`-
  Serializer statt erneuter Erstellung des großen Sealed-Serializers pro Kandidat.
- Die Engine kann einen Prüfer an genau einen unveränderlichen Ausgangssnapshot
  binden. Seine Eingangs-Invarianten werden einmal geprüft; jede Aktion durchläuft
  weiterhin dieselben Ereignis-/Regelfunktionen und die Prüfung ihres resultierenden
  Zustands. Es gibt keinen Prüf-Cache zwischen Snapshots.
- Der Mindestabstand prüft einmal die Ecken bis Entfernung zwei um den neuen
  Standort über den bestehenden Positionsindex, statt dieselbe begrenzte Suche
  für jedes Bestandsgebäude neu auszuführen. Das unbegrenzte Gitter und der
  erforderliche Abstand von mindestens drei Kanten bleiben gleich, auch neben
  zerstörten oder belagerten Gebäuden.
- Reguläre Baukandidaten ohne ausreichende Rohstoffe werden vor Sortierung und
  Simulation ausgeschlossen. Maßgeblich sind die bestehenden Bauteilkosten;
  Kriegseinheiten teilen ihre Baukosten nun mit dem Regelwerk. Runde 0 bleibt bei
  ihrer abweichenden Startbauteilregel. Es gibt keine Obergrenze oder Stichprobe
  für verbleibende Aktionen.

Die vollständige WLAN-Laufzeit besteht damit im gezielten Test: Beitritt rund
3.412 ms, Aktualisierung rund 4.414 ms. Beobachtung und Aktionen tragen jeweils
die erwartete Revision, der Arbeitsbereich ist geladen und kein Fehler gesetzt.
Diese Sekundenwerte bleiben ein deutlicher Engpass und kein Nachweis eines
flüssigen Beitritts. Die erzeugten Aktionsräume und die dabei verbleibenden
Kartenkopien sind weiter zu optimieren.

Drei neue Domain-Referenztests vergleichen reguläre Bauaktionen auf Land- und
Küstenkarten bei sechs Rohstoffständen mit ungefilterten Einzelprüfungen der
Engine. Enthalten sind Gebäude, Aufwertungen, Schienen, Wirtschaftsregionen und
beide Einheitstypen. Ein gebundener Prüfer wird bei gültigen, ungültigen und
nachfolgenden Snapshots auf Erfolg, Ausnahmetyp und Meldung mit der öffentlichen
Engineprüfung verglichen. Die Mindestabstandsprüfung wird für die inneren Ecken
einer Karte und alle drei Bestandsgebäudezustände gegen die bisherige begrenzte
Breitensuche geprüft. Die bisherigen Karten-/Aktionsraumtests bleiben ebenfalls
grün.

Der Test belegt große tatsächliche HTTP-Antworten und die gemeinsame
WLAN-Laufzeit auf der JVM. Er ersetzt keine zwei physischen Geräte, native
Navigation, Bildzeiten oder echte Ausführung aller Bauaktionen. Die große
Belegung ist synthetisch und kein durchgespielter Maximalstand. ADB meldet kein
verbundenes Android-Gerät.

Die Gesamtprüfung besteht mit 523 Unit-Tests ohne Fehler oder übersprungene
Tests: Domain 208, Anwendung 43, Netzwerkadapter 12 und Android-App 260.
Architekturprüfung sowie App- und Android-Test-APK-Build sind erfolgreich
(`/tmp/zentralbank-http-karte-final.log`). Im Gesamtlauf benötigte der große
WLAN-Beitritt rund 3.763 ms und die Aktualisierung rund 4.969 ms; die sechs reinen
Beobachtungsabfragen rund 362 ms. Dies bestätigt den verbleibenden Engpass beim
vollständigen Aktionsabruf. Native UI-, Geräte-WLAN- und Bildzeitnachweise bleiben
offen; das Gesamtziel ist nicht abgeschlossen.

### Direkte Dreiecksnachbarschaft statt wiederholter Kandidatensuche (2026-11-13)

Die verbleibenden Kartenkopien bei Aktionsprüfungen führen viele geometrische
Nachbarschaftsabfragen aus. `angrenzendeFelder(KartenEcke)` suchte bisher in drei
Zeilen, fünf Spalten und beiden Dreieckshälften, also 30 Kandidatenfeldern pro
Aufruf. Für jedes Kandidatenfeld wurden seine drei Ecken erzeugt und verglichen.
Die wiederholte Erzeugung dieser 90 Eckkandidaten fiel bereits in den
Stackstichproben der Kartenvalidierung und Mindestabstandsprüfung auf.

Die sechs tatsächlich an einer gültigen Gitterecke anliegenden Dreiecke werden
jetzt direkt aus Zeile und Spalte abgeleitet und in der bisherigen stabilen
Reihenfolge geliefert. Punkte mit ungerader y-Koordinate oder falscher
Gitterparität liefern weiterhin keine Felder. Außerhalb eines konservativen
sicheren Koordinatenbereichs wird die bisherige Suche verwendet, um deren
geprüftes Überlauf-/Ergebnisverhalten beizubehalten.

Die Kanten-Nachbarschaft prüft anschließend nur noch, ob der zweite Endpunkt
zum Dreieck gehört. Jedes Paar verschiedener Ecken desselben Dreiecks bildet
eine Kante. Aus demselben Grund benötigt `benachbarteEcken` keinen erneuten
Nachbarschaftsaufbau für jeden Kandidaten: die anderen Ecken der anliegenden
Dreiecke bilden bereits genau die Nachbarmenge. Ihre Reihenfolge bleibt erhalten.
Die öffentlichen Geometrie- und Bewegungsregeln ändern sich dadurch nicht.

Vier neue Domain-Tests prüfen die Ergebnisse gegen die bisherige geometrische
Suchfunktion. Ein Raster mit 2.401 gültigen und ungültigen Koordinaten vergleicht
vollständige Feldlisten und die Reihenfolge der Nachbarecken. Alle Kanten eines
Radius-8-Hexagons sowie nicht benachbarte/ungültige Endpunkte werden verglichen.
81 Kombinationen extremer Koordinaten prüfen Ergebnis bzw. Ausnahmetyp und
Meldung gegen die Referenz. Ein Lasttest vergleicht zehn Durchläufe über alle
3.169 Ecken eines Radius-32-Hexagons, also 31.690 Abfragen: im gezielten JVM-Lauf
rund 86 ms mit der Referenzsuche und rund 7 ms mit direkter Berechnung. Diese
Zeitwerte hängen von Aufwärmung und Testreihenfolge ab.

Der unveränderte große HTTP-/WLAN-Laufzeittest besteht ebenfalls. Im gezielten
Lauf sank der vollständige Beitritt auf rund 1.598 ms und die Aktualisierung auf
rund 2.090 ms; vorherige Läufe lagen bei rund 3.4–3.8 bzw. 4.4–5.0 Sekunden.
Alle vollständigen Beobachtungen, Aktionen-/Beobachtungsrevisionen und
Arbeitsbereiche bleiben korrekt. Dieser Verbesserungsschritt beseitigt nicht
die verbleibenden Kosten der Aktionssimulation und Kartenkopien. Ein flüssiger
vollständiger Beitritt oder eine native Bildrate ist damit weiterhin nicht
nachgewiesen. ADB meldet weiterhin kein verbundenes Gerät.

Die vollständige Prüfung besteht mit 527 Unit-Tests ohne Fehler oder
übersprungene Tests (Domain 212, Anwendung 43, Netzwerkadapter 12, Android-App
260). Architekturprüfung sowie App- und Android-Test-APK-Build sind erfolgreich
(`/tmp/zentralbank-topologie-direkt-final.log`). Im Gesamtlauf lagen Beitritt und
Aktualisierung bei rund 1.642 bzw. 2.261 ms. Der Aktionsabruf und die native
UI-Matrix bleiben offen.

### Aktionsschlüssel einmal je Sortierkandidat kodieren (2026-11-13)

Nach der notwendigen Baukosten-Vorauswahl verwendete der Aktionsabruf weiterhin
`sortedBy(::aktionsSchluessel)`. Der Comparator berechnet diesen JSON-Schlüssel
bei jedem Vergleich erneut, auch wenn der Serializer selbst bereits gemeinsam
verwendet wird. Bei vielen finanzierbaren Bau-/Bewegungskandidaten bleibt damit
unnötige Serialisierungsarbeit bestehen.

Die Sortierung erzeugt jetzt zunächst genau ein Schlüssel-/Aktionspaar je
verbleibendem Eintrag, sortiert stabil nach dem fertigen Schlüssel und gibt die
Aktionen in dieser Reihenfolge zurück. Kosten-Vorauswahl, vorherige
Duplikatentfernung und nachfolgende Engineprüfung bleiben an denselben Stellen.
Keine Aktion wird wegen einer Obergrenze oder einer Schlüsselgleichheit entfernt.
Die zwischengespeicherten Schlüssel gehören nur zu diesem Sortieraufruf.

Zwei neue Domain-Tests prüfen 20.000 gemischte, deterministisch durchmischte
Kandidaten mit Gebäuden, Schienen, Anlagen, Einheiten, Abriss und Bewegung sowie
Unicode-/Anführungszeichen in IDs. Die vollständige Reihenfolge wird mit der
bisherigen JSON-Comparator-Sortierung verglichen. Die Referenz kodierte 521.548
Schlüssel, die neue Sortierung genau 20.000. Der gezielte JVM-Lauf benötigte rund
317 ms für die Referenz und rund 32 ms für die gemeinsame Schlüsselberechnung.
Ein weiterer Fall prüft stabile Reihenfolge bei gleichen Schlüsseln, doppelte
Aktionen, leere und einelementige Listen. Dies sind synthetische
Sortierkandidaten, kein Nachweis eines vollständig legalen Aktionsraums mit
20.000 gleichzeitig ausführbaren Aktionen.

Der unveränderte große HTTP-/WLAN-Test bleibt korrekt; im gezielten Lauf lagen
Beitritt und Aktualisierung bei rund 1.608 bzw. 2.135 ms. Eine weitere deutliche
Verbesserung dieses konkreten Falls ist damit nicht nachgewiesen. Nach seiner
Baukosten-Vorauswahl sind viel weniger Schlüssel übrig; die Aktionssimulation
und Kartenkopien dominieren weiterhin. Die zusätzliche Schlüssel-/Paarliste
benötigt Speicher proportional zur Kandidatenzahl. Native Bildzeiten,
Speicherspitzen und große finanzierbare Aktionsräume bleiben separat zu prüfen.
ADB meldet weiterhin kein verbundenes Gerät.

Die Gesamtprüfung besteht mit 529 Unit-Tests ohne Fehler oder übersprungene
Tests (Domain 214, Anwendung 43, Netzwerkadapter 12, Android-App 260),
Architekturprüfung sowie App- und Android-Test-APK-Build
(`/tmp/zentralbank-aktionssortierung-final.log`). Im Gesamtlauf benötigte die
Sortierreferenz rund 386 ms, die neue Sortierung rund 55 ms; die Zahl der
Kodierungen blieb unverändert. WLAN-Beitritt und Aktualisierung lagen bei rund
1.670 bzw. 2.225 ms. Die verbleibenden Aktions- und nativen UI-Prüfungen bleiben
offen.

### Geprüfte Kartengrundlagen und Indizes zwischen Belegungskopien teilen (2026-11-13)

Jede `Spielkarte.copy` prüfte bisher die vollständige unveränderte Grundlage
erneut und baute bei Bedarf eigene Gelände-/Vorkommensindizes auf. Bei
Aktionssimulationen ändern sich häufig nur Belegungen. Ein Ausgangstest mit
6.144 Landfeldern und 600 Anlagen erzeugt 300 unabhängige Kopien, in denen jeweils
eine andere Anlage fehlt. Dieser JVM-Abschnitt dauerte vor der Änderung rund
252 ms.

`Spielkarte` und `KartenVorlage` teilen jetzt bereits geprüfte Grundlagen über
einen synchronisierten LRU-Cache mit höchstens acht Einträgen. Der Schlüssel
enthält Hexagon, sämtliche Gelände, Spezialfelder und Vorkommen. Er vergleicht
bei gleichen Hashes die vollständigen Werte. Nur eingefrorene Listenkopien
werden im Cache gespeichert; eine spätere Änderung einer übergebenen Liste kann
keinen alten gültigen Schlüssel verändern. Kandidaten werden inhaltlich über
Iteratoren verglichen, damit auch verkettete Eingabelisten linear bearbeitet
werden. Ein Listenvergleich oder Hash bleibt bei jedem Aufruf erforderlich;
dies ist kein allgemeiner O(1)-Konstruktor.

Die geprüften Gelände-/Vorkommensindizes werden wie bisher erst bei Bedarf
aufgebaut, dann gemeinsam verwendet, und sind gegen Änderungen geschützte Maps.
Ungeöffnete Vorlagen benötigen damit keinen vorzeitig angelegten Index.
Das verhindert, dass ein Aufrufer einen gemeinsam genutzten Index verändert.
Formatversion, ID und Name werden vor jedem Cachezugriff erneut geprüft.
Belegungsvalidierung, Schiffs-/Einheitenbedingungen und mineralbezogene
Anlagenbedingungen laufen weiterhin für jede einzelne Spielkarte. Nur die
unveränderte Grundlage wird wiederverwendet. Der Cache wird nicht serialisiert;
das JSON-Format der Karten und Vorlagen bleibt gleich. Der Aufbau neuer
Grundlagen findet außerhalb des Cache-Monitors statt; parallele Erstaufrufe
können vorübergehend dieselbe Grundlage mehrfach aufbereiten und verwenden danach
denselben bereits eingesetzten Wert.

Im gezielten JVM-Lauf dauerten die 300 Belegungskopien nach der Änderung rund
99 ms. Alle 599 verbleibenden Anlagen und alle 6.144 Geländeeinträge bleiben
korrekt; die Originalkarte behält ihre 600 Anlagen. Der Test prüft zusätzlich
die gemeinsame Indexidentität und eine große verkettete Geländeliste ohne
indexbasierte Listenzugriffe. Der große HTTP-/WLAN-Laufzeittest besteht mit rund
1.335 ms Beitritt und 1.846 ms Aktualisierung. Zeitwerte schwanken mit Aufwärmung
und Last; native Bildzeiten oder eine flüssige Gesamtinteraktion sind damit
weiterhin nicht nachgewiesen.

Sechs neue Domain-Tests prüfen neben dem Lastfall Karten-/Vorlagenkopien,
JSON-Rundlauf ohne Cachefelder, unveränderliche gemeinsame Maps, geänderte
Metadaten/Formatversionen, nachträglich geänderte Gelände-/Spezial-/Vorkommenslisten,
Belegungen außerhalb von Gelände, falsche Bergbauvorkommen, Spezialfeldüberlappung,
Vorkommen auf Spezialfeldern oder außerhalb von Land sowie Cache-Verdrängung durch
16 andere Grundlagen. Zwei echte Hashkollisionen prüfen getrennte gültige
Grundlagen und eine ungültige doppelte Feldbelegung mit demselben Listenhash wie
eine gültige Grundlage. Vier Threads mit 32 Kartenkopien prüfen die gemeinsamen
Indizes. Fehlgeschlagene Validierungen werden nicht im Cache gespeichert.

Die zusätzlichen bis zu acht Grundlagen halten Indizes und eingefrorene
Schlüssel vor. Native Speicherspitzen, größte regulär erreichbare Spielstände
und weitere Aktionssimulationskosten bleiben zu messen. ADB meldet weiterhin
kein verbundenes Gerät; das vollständige UI-Ziel bleibt offen.

Die abschließende Gesamtprüfung mit beibehaltenem verzögerten Indexaufbau besteht:
535 Unit-Tests ohne Fehler oder übersprungene Tests (Domain 220, Anwendung 43,
Netzwerkadapter 12, Android-App 260), Architekturprüfung sowie App- und
Android-Test-APK-Build erfolgreich (`/tmp/zentralbank-grundlage-lazy-final.log`).
Im Gesamtlauf lagen die 300 Belegungskopien bei rund 92 ms, der WLAN-Beitritt bei
rund 1.407 ms und die Aktualisierung bei rund 2.050 ms. Die verbleibende
Aktionssimulation und native UI-Matrix sind weiterhin offen.

### Gemeinsamer Landkantenindex für wiederholte Belegungsvalidierung (2026-11-13)

Auch nach dem Teilen der Kartengrundlage prüfte jede Belegungskopie pro Schiene
beide Endpunkte über deren Nachbarfelder und berechnete anschließend erneut die
beiden angrenzenden Felder. Ein neuer JVM-Lastfall erzeugt 300 Kopien einer
Radius-32-Karte mit 6.144 Landfeldern und 1.000 Schienen; jeweils eine andere
Schiene wird entfernt. Dieser Abschnitt dauerte vorher rund 233 ms.

Die bereits geprüfte Grundlage baut jetzt bei Bedarf einmal die Menge der
Kanten zwischen genau zwei Landdreiecken auf. Jede Landdreieckskante wird gezählt;
bei zwei Vorkommen gehört sie zu zwei unterschiedlichen, zuvor validierten
Landfeldern innerhalb des Hexagons. Damit liegen auch ihre Endpunkte im bisherigen
Bearbeitungsumfeld. Solche Schienen benötigen bei weiteren Belegungskopien keine
erneute Nachbarschaftssuche. Die zusätzliche Prüfung auf gesperrte Spezialfeld-
Innenkanten bleibt bestehen.

Für nicht indizierte Kanten werden die bisherigen Umfeld- und Landbedingungen
mit unveränderter Fehlerreihenfolge geprüft. Bei Grundlagen mit extremen
Feldkoordinaten wird gar kein vollständiger Kantenindex aufgebaut. So löst ein
unbenutztes Feld, dessen Eckenerzeugung überlaufen würde, keinen neuen Fehler
bei einer normalen belegten Kante aus. Die alte Abfrageprüfung bleibt in diesem
Fall vollständig erhalten. Es werden keine Gelände oder Belegungen abgeschnitten.

Der Index wird verzögert erstellt, ist gegen Änderungen geschützt und gehört zur
bestehenden auf acht Einträge begrenzten Grundlagenwiederverwendung. Geänderte
Geländelisten bekommen ihren eigenen Index. Belegungsspezifische Regeln und
Fehlerprüfungen laufen weiterhin für jede Karte.

Vier neue Domain-Tests prüfen den großen Kopierfall, gemeinsame Indexidentität
und unveränderte Originalbelegung. Ein Vergleich auf vollständigen, lückenhaften,
reinen Wasser- und Teichkarten prüft alle Kanten eines größeren umgebenden
Hexagons sowie nicht benachbarte/ungültige Endpunkte gegen die bisherige
Prüffolge. Erfolg, Ausnahmetyp und Meldung müssen exakt übereinstimmen. Weitere
Fälle prüfen einen Geländewechsel, den unveränderlichen Index und extreme
unbenutzte Feldkoordinaten einschließlich des bisherigen Überlaufverhaltens.

Im gezielten JVM-Lauf dauerten die 300 Kopien nach der Änderung rund 76 ms statt
233 ms. Alle 999 verbleibenden Schienen je Kopie bleiben vorhanden; die
Originalkarte behält ihre 1.000 Schienen. Der große HTTP-/WLAN-Laufzeittest bleibt
korrekt, mit rund 1.191 ms Beitritt und 1.746 ms Aktualisierung. Diese Zeiten
hängen von Aufwärmung und Last ab und beweisen keine native flüssige Bedienung.
Der zusätzliche Index benötigt Speicher proportional zur Grundlagengröße;
native Speicherspitzen, Aktionssimulation und die vollständige UI-Matrix bleiben
offen. ADB meldet weiterhin kein verbundenes Android-Gerät.

Die Gesamtprüfung besteht mit 539 Unit-Tests ohne Fehler oder übersprungene
Tests (Domain 224, Anwendung 43, Netzwerkadapter 12, Android-App 260),
Architekturprüfung sowie App- und Android-Test-APK-Build
(`/tmp/zentralbank-belegung-schienen-final.log`). Im Gesamtlauf benötigten die
300 Schienenkopien rund 112 ms, WLAN-Beitritt und Aktualisierung rund 1.309 bzw.
1.873 ms. Die verbleibenden Aktions- und nativen UI-Prüfungen bleiben offen.

### Anleihenkandidaten: Marktwert und Prozugbedarf nur bei Bedarf berechnen (2026-11-13)

Der große WLAN-Test misst jetzt auch die einzelnen HTTP-Endpunkte getrennt.
Vor dieser Änderung benötigten Beobachtungen rund 53–69 ms und Arbeitsbereiche
rund 5–9 ms; der erlaubte Aktionsraum lag bei rund 912–1.139 ms. Damit blieb die
Aktionsberechnung der dominante Anteil des gemeinsamen Laufzeitabrufs.

In `anleihenAktionen` wurden Marktwert, Kreditgrenze und Prozugfehlbetrag bisher
immer berechnet, selbst wenn keine Emission möglich war und keine eigene Anleihe
zur Aufstockung vorhanden war. Zusätzlich wurde für jede Aufstockung derselbe
Marktwert erneut berechnet. Beim großen Kartenstand ohne Geschäftsbank und ohne
Anleihen entstanden dadurch viele unnötige vollständige Transportabfragen.

Die Kreditgrenze und die Liste der Emissionsnennwerte werden jetzt verzögert und
nur innerhalb dieses einen Kandidatenaufbaus berechnet. Ohne freien Bankplatz
bleibt die Emissionsliste unbenutzt; ohne Aufstockung wird auch dafür keine
Kreditgrenze benötigt. Benötigen Emission und mehrere Aufstockungen denselben
Wert, teilen sie die einmalige Berechnung. Prozugfehlbetrag und dessen
Aufrundung werden nur beim tatsächlich benötigten Emissionskandidatenaufbau
ermittelt. Die Regelprüfung der erzeugten Aktionen bleibt unverändert. Es gibt
keinen Cache zwischen Zuständen, Spielern oder Anfragen und keine Begrenzung des
Aktionsumfangs.

Im gezielten HTTP-Lauf lagen die Aktionsabfragen danach bei rund 651 bzw. 440 ms;
Beobachtung und Arbeitsbereich bei rund 55–63 bzw. 6–9 ms. Der vollständige
WLAN-Beitritt lag nach diesen zusätzlichen Messabfragen bei rund 462 ms, die
Aktualisierung des geänderten Konfliktstands bei rund 1.324 ms. Aufwärmung und
zusätzliche Abfragen beeinflussen diese Zahlen; der Vergleich der Beitrittszeit
mit älteren Läufen ist deshalb keine isolierte Beschleunigungsquote. Die
Konfliktaktualisierung und übrige Aktionssimulation bleiben weiterhin zu langsam.

Zwei neue Domain-Tests vergleichen die vollständigen Anleiheaktionen des
öffentlichen Aktionsraums mit der bisherigen eager Kandidatenbildung und
ungefilterten Einzel-Engineprüfungen. 48 Kombinationen aus vorhandener/fehlender
Geschäftsbank, null/einer/fünf Anleihen, Bank-/Privatbesitz und vorhandenen/fehlenden
Preisen werden geprüft. Die Matrix enthält nachweislich zulässige Emissionen,
Aufstockungen und Rückkäufe. Ein Prozugfall mit 12,34 Mark Fehlbetrag prüft
insbesondere den auf 13 Mark gerundeten Emissionskandidaten und vergleicht den
Folgestand mit gedecktem Geldbedarf sowie den unveränderten früheren Snapshot.
Die bisherigen Zahlungsfähigkeits- und Aktionsraumtests bestehen ebenfalls.

Diese Nachweise betreffen echte HTTP-Aufrufe und Fachlogik auf der JVM. Die
synthetische große Karte ersetzt keine vollständig ausgespielte Maximalpartie,
und Loopback ersetzt keine zwei physischen Geräte. Native Navigation,
Bildzeiten und Speicher bleiben offen; ADB meldet kein verbundenes Gerät.

Die Gesamtprüfung besteht mit 541 Unit-Tests ohne Fehler oder übersprungene
Tests (Domain 226, Anwendung 43, Netzwerkadapter 12, Android-App 260),
Architekturprüfung sowie App- und Android-Test-APK-Build
(`/tmp/zentralbank-anleihen-bedarf-final.log`). Im Gesamtlauf lagen die beiden
Aktionsabfragen bei rund 657 und 478 ms, der vollständige WLAN-Beitritt bei rund
498 ms und die Konfliktaktualisierung bei rund 1.404 ms. Die verbleibende
Aktionssimulation und native UI-Matrix bleiben offen.

### Konflikt-Aktionsabruf: gemeinsame Schienenbereinigung und öffentliche Sachwertauswertung (2026-11-13)

Die Schienenbereinigung nach Gebäudezerstörung oder Abriss fragte bisher pro
intakter Schiene einzeln nach verbundenen Spielern. Jede Einzelabfrage baute
das Netz erneut auf. Ein neuer Regelwerk-Lasttest zerstört einen Hauptbahnhof
bei 1.000 Schienen, davon 900 intakt und 100 bereits zerstört. Der Ausgangslauf
las die Schienenliste 905.000-mal und benötigte rund 61 ms.

Die Bereinigung verwendet jetzt einmal die bereits referenzgeprüfte
`handelslinienKontrolle` für denselben Zwischenstand. Entfernt werden weiterhin
nur intakte Schienen ohne verbundenen Spieler. Zerstörte Schienen bleiben wie
bisher erhalten und Teil der zugrunde liegenden Routenkontrolle. Wenn keine
intakte Schiene existiert, entfällt die Netzauswertung. Der Test erhält exakt
dieselben 100 verbleibenden Schienen in derselben Reihenfolge, bei unverändertem
Originalzustand. Nach der Änderung waren es 6.002 Listenzugriffe und rund 8 ms.
Ein weiterer Test vergleicht Abriss und Zerstörung auf Ketten, Abzweigen und Ringen
mit intakten/zerstörten Schienen und allen Zuständen des zweiten Endbauwerks gegen
die bisherigen Einzelabfragen.

Diese Verbesserung allein beschleunigte die große Konfliktaktualisierung nicht
wesentlich: rund 1.329 ms, einzelner Konflikt-Aktionsabruf rund 1.243 ms. Ein
vorübergehendes Stackprofil (`/tmp/zentralbank-konflikt-aktionsprofil.xml`) zeigte
als dominierenden weiteren Aufwand die öffentliche Sachwertberechnung bei
Friedens-/Schuldenübertragungskandidaten. Der Diagnosecode wurde anschließend
wieder entfernt.

Auch die öffentlichen `MarktAuswertung.spielerMarktwert` und `spielerBewertung`
verwenden jetzt innerhalb eines Aufrufs eine gemeinsame, verzögert berechnete
Produktions-/Transportanschlusssicht. Es ist dieselbe Fachauswertung wie bei der
bereits optimierten Beobachtung, einschließlich gerichteter Schiffe, intaktem
Hauptbahnhof und ihrer bisherigen Blockaderegeln. Sie wird nicht durch die
abweichende WLAN-Erreichbarkeitsregel ersetzt. Geldarithmetik, Preise,
Bauteilkosten und anteilige Wertteilung bleiben in derselben Berechnungsfunktion.
Ohne aktive Feldanlagen wird keine Anschlussauswertung ausgelöst. Es gibt keinen
Cache über Zustands-/Preis-/Konfliktwechsel hinweg.

Die bestehende Referenzmatrix wurde so angepasst, dass die Erwartung ausdrücklich
weiterhin die ursprünglichen Einzel-Transportabfragen verwendet. Dadurch wird
nicht nur die neue Auswertung mit sich selbst verglichen. Ein zusätzlicher
Lasttest mit 600 Anlagen, 1.000 Schienen, sieben Spielern, einem zerstörten
Hauptbahnhof und zwei Bewertungen vergleicht die exakten Geldbeträge. Die
Schienenlesungen sanken von 2.402.000 auf 14.000; der gezielte JVM-Lauf von rund
881 auf 9 ms. Die Matrix mit gemischten Anlagen, Preisen und Konflikten prüft
zusätzlich vollständige Sachwertbewertungen einschließlich fehlender Preise
sowie die tatsächliche Spielerbeobachtung.

Der unveränderte große HTTP-/WLAN-Test besteht danach mit rund 430 ms Beitritt,
437 ms Konfliktaktualisierung und 426 ms für den getrennten Konflikt-Aktionsabruf.
Alle Beobachtungen, Revisionen und Arbeitsbereiche bleiben korrekt. Die Messung
erfolgt über Loopback auf der JVM und hängt von Aufwärmung und Last ab. Die großen
Belegungen sind synthetisch; sie beweisen keine regulär ausgespielte
Maximalpartie. Native Navigation, Bildzeiten, Speicher und physisches WLAN bleiben
offen. ADB meldet weiterhin kein verbundenes Gerät.

Die Gesamtprüfung besteht mit 544 Unit-Tests ohne Fehler oder übersprungene
Tests (Domain 229, Anwendung 43, Netzwerkadapter 12, Android-App 260),
Architekturprüfung sowie App- und Android-Test-APK-Build
(`/tmp/zentralbank-konflikt-auswertung-final.log`). Im Gesamtlauf lagen Beitritt,
Konfliktaktualisierung und getrennter Konflikt-Aktionsabruf bei rund 482, 451 und
424 ms. Die übrige Aktionssimulation und vollständige native UI-Matrix bleiben
offen.

### Baukandidaten nur für bezahlbare Bautypen erzeugen (2026-11-13)

Der Aktionsabruf erstellte bislang auch bei völlig fehlenden Baumitteln alle
Gebäude-, Schienen-, Wirtschaftsregions- und Einheitenkandidaten der Karte. Erst
nach vollständigem Listenaufbau verwarf die notwendige Kostenprüfung diese
Kandidaten wieder. Auf einer Radius-32-Karte mit 6.144 Landfeldern ohne Baumittel
erhielt die vorausgeschaltete Auswahl 108.005 Kandidaten, obwohl nach der
Regelprüfung nur drei zulässige Aktionen übrig blieben. Der gezielte
JVM-Abschnitt dauerte rund 117 ms.

Der reguläre Kartenaktionsaufbau bestimmt jetzt einmal die bezahlbaren Bauteil-
und Einheitstypen anhand derselben Rohstoffkosten. Nur für diese Typen werden
Baukandidaten angelegt. Auch Aufwertungen und neue Frachtschiffverbindungen
verwenden ihre jeweiligen vorhandenen Kosten. Die nachgelagerte Kostenprüfung
bleibt bestehen und berücksichtigt nun ausdrücklich ebenfalls neu eingerichtete
Seewege. Für beide Stellen ist der Rohstoffvergleich gemeinsam definiert.
Runde 0 behält ihre abweichende Startbauteilregel.

Feld-, Eck- und Kantenlisten werden innerhalb dieses Kandidatenaufbaus verzögert
berechnet. Wenn weder bezahlbarer Bau noch eigene Truppenbewegungen diese
Topologie benötigen, wird sie gar nicht aufgebaut. Abriss, bestehende Seewege,
Bewegung, Ruinen und sonstige Aktionen bleiben weiterhin enthalten. Verbleibende
Kandidaten werden unverändert sortiert und mit der Engine geprüft; es gibt kein
Limit für ihre Anzahl und keine Verkürzung einer zulässigen Auswahl.

Im großen Fall ohne Baumittel entstehen jetzt nur die drei tatsächlich nötigen
Kandidaten. Die vollständige erlaubte Liste entspricht unabhängig geprüften
Einzelaktionen. Der gezielte JVM-Lauf lag bei rund 52 ms. Die bisherige
Referenzmatrix mit verschiedenen Rohstoffständen und ungefilterten
Einzel-Engineprüfungen für reguläre Bauaktionen bleibt grün.

Zwei neue Domain-Tests prüfen zusätzlich den großen Kandidatenzähler und
Frachtschiffverbindungen. Bei vier Stahlbeständen mit und ohne belegte
Hafenkapazität wird die neue Seewegauswahl gegen ungefilterte Engineprüfungen
beider Richtungen verglichen. Mit ausreichenden Mitteln und freier Kapazität
bleiben nachweislich beide Richtungen erhalten; belegte Kapazität wird wie bisher
abgelehnt. Die hierfür benutzte Wasserkarte mit Hafenobjekten ist synthetisch
und kein Beweis einer durch reguläre Küstenbauregeln erreichten Belegung.

Der große tatsächliche HTTP-/WLAN-Test bleibt korrekt. Im gezielten Lauf lagen
Beitritt und Konfliktaktualisierung bei rund 408 bzw. 439 ms, der getrennte
Konflikt-Aktionsabruf bei rund 418 ms. Eine deutliche zusätzliche Beschleunigung
dieses speziellen Belegungsfalls ist damit nicht nachgewiesen. Die übrige
Aktionssimulation, echte große finanzierbare Aktionsräume, native Navigation,
Bildzeiten und Speicher bleiben offen. ADB meldet weiterhin kein verbundenes
Android-Gerät.

Die vollständige Prüfung besteht mit 546 Unit-Tests ohne Fehler oder übersprungene
Tests (Domain 231, Anwendung 43, Netzwerkadapter 12, Android-App 260),
Architekturprüfung sowie App- und Android-Test-APK-Build
(`/tmp/zentralbank-baukandidaten-final.log`). Im aufgewärmten Gesamtlauf dauerte der
Kandidatenfall ohne Baumittel rund 0,5 ms bei weiterhin exakt drei Kandidaten;
das unterscheidet sich stark vom gezielten Lauf und unterstreicht die Bedeutung
der Aufwärmung. Beitritt, Konfliktaktualisierung und Konflikt-Aktionsabruf lagen
bei rund 475, 434 und 417 ms. Das vollständige native UI-Ziel bleibt offen.

### Schienenabrisskandidaten anhand gemeinsamer Routenkontrolle vorauswählen (2026-11-13)

Der reguläre Kartenaktionsaufbau bot jede belegte Schiene zunächst als
Abrisskandidat an. Erst die vollständige Engineprüfung ermittelte erneut deren
Routenendpunkte und wies Kandidaten ohne Abrissrecht ab. Im neuen Lastfall mit
6.144 Landfeldern und 1.000 Schienen entstanden so 1.000 Schienenabrisskandidaten,
obwohl für den betrachtenden Spieler genau eine Aktion zulässig war. Der gezielte
JVM-Aktionsabruf dauerte rund 111 ms.

Der Kandidatenaufbau verwendet jetzt einmal die gemeinsame
`handelslinienKontrolle` desselben Snapshots. Eine Schiene wird nur als
Abrisskandidat erzeugt, wenn der betrachtende Spieler an einem ihrer
Routenendpunkte beteiligt ist. Dies entspricht derselben Bedingung, die das
Regelwerk über `abrissberechtigteSpieler` prüft. Gemeinsame Routen dürfen weiterhin
von beiden Endpunktbesitzern abgebaut werden. Zerstörte Schienen werden nicht
pauschal ausgeschlossen, sofern ihr Abrissrecht besteht. Jeder verbleibende
Kandidat durchläuft weiterhin die vollständige Engineprüfung.

Zwei neue Domain-Tests vergleichen die vollständige sortierte Abrissauswahl mit
ungefilterten Engineprüfungen jeder Schiene. Im großen Fall entsteht genau ein
Kandidat bei derselben einen erlaubten Aktion und unveränderter Originalkarte.
Der gezielte JVM-Lauf lag danach bei rund 38 ms. Die weitere Referenzmatrix
enthält Ketten, Abzweige und Ringe, beide Spieler, alle Kombinationen intakter,
belagerter und zerstörter Endbauwerke sowie intakte/zerstörte Schienen. Sie prüft
auch ausdrücklich, dass ein Abriss zerstörter Schienen weiterhin vorkommt. Die
bereits unabhängig geprüfte gemeinsame Routenkontrolle bleibt zusätzlich getestet.

Der unveränderte große HTTP-/WLAN-Lauf bleibt korrekt; im gezielten Lauf lagen
Beitritt, Konfliktaktualisierung und Konflikt-Aktionsabruf bei rund 385, 390 und
387 ms. Aufwärmung und Last beeinflussen diese Zeiten. Viele tatsächlich berechtigte Schienen durchlaufen weiterhin ihre vollständige
Einzelsimulation; dieser Aufwand bleibt weiter zu optimieren. Die synthetischen Belegungen sind kein Nachweis einer
regulär ausgespielten Maximalpartie. Native Navigation, Bildzeiten, Speicher und
physisches WLAN bleiben offen; ADB meldet kein verbundenes Gerät.

Die Gesamtprüfung besteht mit 548 Unit-Tests ohne Fehler oder übersprungene
Tests (Domain 233, Anwendung 43, Netzwerkadapter 12, Android-App 260),
Architekturprüfung sowie App- und Android-Test-APK-Build
(`/tmp/zentralbank-abrisskandidaten-final.log`). Im Gesamtlauf lag der
Abriss-Kandidatenfall bei rund 44 ms, Beitritt und Konfliktaktualisierung bei rund
399 und 422 ms. Der übrige Simulationsaufwand und die native UI-Matrix bleiben
offen.

### Ausgehandelte Gzip-Kompression großer WLAN-Antworten (13.11.2026)

Der Android-WLAN-Host übertrug die vollständige große Kartenbeobachtung bisher
unkomprimiert. Er komprimiert Antworten ab 4.096 UTF-8-Bytes jetzt mit Gzip,
wenn der Client ausdrücklich `gzip` mit positiver Qualität anbietet und das
Ergebnis kleiner ist. `Content-Length` bezeichnet die tatsächlich übertragenen
Bytes; `Content-Encoding: gzip` kennzeichnet komprimierte Antworten,
`Vary: Accept-Encoding` die Aushandlung. Kleine Antworten, ältere Clients ohne
Angebot und `gzip;q=0` behalten ihre unkomprimierte Antwort.

Spiel- und Lobbyclient fordern Gzip explizit an und entpacken Erfolgs- und
Fehlerantworten anhand des Antwort-Headers. Antworten älterer Hosts ohne
Kompression bleiben lesbar. Das explizite Entpacken ist nötig, weil das eigene
`Accept-Encoding` Androids automatische Dekompression deaktiviert (siehe
[Android-API-Dokumentation](https://developer.android.com/reference/java/net/HttpURLConnection)).

Der bestehende echte TCP-/HTTP-Lasttest mit Radius 32, 6.144 Landfeldern,
1.000 Schienen, 600 Anlagen, sieben Spielern und 64 Panzern vergleicht jetzt
zusätzlich rohe HTTP-Antworten. Ohne Aushandlung entstehen 2.767.684 Body-Bytes,
mit Gzip 118.779 Bytes, rund 95,7 % weniger. Der entpackte Body ist bytegleich
zur unkomprimierten Antwort und ergibt dieselbe vollständige Beobachtung.
Der Test prüft außerdem die tatsächliche Content-Length, Groß-/Kleinschreibung
und Qualität des Angebots, ein Gzip-Verbot trotz Wildcard sowie kleine
Authentifizierungsfehler. Beide Clients und die Laufzeit bleiben über wiederholte
Abrufe und den Revisionswechsel geprüft. Ein gezielter Lauf ergab etwa
72–76 ms für einzelne Beobachtungen sowie 366 ms für Beitritt und 402 ms für
Konfliktaktualisierung. Das sind JVM-/Loopback-Messungen mit Aufwärmeinflüssen,
kein Nachweis schnellerer nativer Bildzeiten oder physischen WLANs.

Zwei zusätzliche Tests prüfen Angebotsqualitäten einschließlich null,
ungültiger Zahlen und nicht unterstützter Verfahren sowie komprimierte und
unkomprimierte UTF-8-Fehlermeldungen über echte HTTP-Verbindungen für Spiel-
und Lobbyclient. Die gezielten fünf WLAN-Tests bestehen. Für native Navigation,
Rendering, Speicherlast und echtes WLAN ist weiterhin kein Android-Gerät
verbunden (`adb devices -l`: leere Geräteliste).

Die Gesamtprüfung besteht mit 550 Unit-Tests ohne Fehler oder übersprungene
Tests (Domain 233, Anwendung 43, Netzwerkadapter 12, Android-App 262),
Architekturprüfung sowie App- und Android-Test-APK-Build
(`/tmp/zentralbank-gzip-final.log`, 34 s). Der Gesamtlauf bestätigt dieselben
Bytegrößen; Beitritt und Konfliktaktualisierung lagen bei rund 384 und 421 ms.

### Lokaler Aufbau der Truppenbewegungskandidaten (13.11.2026)

Der globale Aktionsabruf durchsuchte bislang für jede eigene Einheit und jeden
Stapel erneut sämtliche aus Gelände abgeleiteten Kartenkanten. Im neuen
Radius-32-Lastfall mit 6.144 Landfeldern und 256 verteilten Panzern dauerte der
Kandidatenaufbau rund 300 ms. Der Test sammelt Kandidaten über die Vorauswahl
und verwirft sie anschließend; diese Zeit enthält ausdrücklich keine
Einzelsimulation aller Bewegungen.

Der Aufbau untersucht nun nur die Gelände-Dreiecke an den beiden Endpunkten
der jeweiligen Truppenposition. Ein lokaler Cache desselben Aufrufs verwendet
die sortierten Nachbarkanten für weitere Einheiten und Gruppen an derselben
Position erneut. Die Suche bleibt auf dieselben Gelände-Kanten wie bisher
beschränkt. Einzelbewegungen und alle Gruppenteilmengen bleiben vorhanden;
die anschließende Engineprüfung wird unverändert ausgeführt. Gibt es keine
Zielkante, wird die Gruppenenumeration vollständig übersprungen. Dies vermeidet
auch den exponentiellen Aufbau nutzloser Teilmengen eines großen Schiffsstapels
auf einer reinen Wasserkarte, für den der bisherige Kandidatenraum keine
Bewegungen enthielt. Das erweitert dessen bisherige Zielauswahl nicht.

Drei neue Tests prüfen den großen Fall gegen die bisherige globale Kantensuche,
die vollständige Kandidatenliste für jeden befahrbaren Truppenstandort auf
vollen, lückenhaften und reinen Wasserkarten sowie kleine Gruppen gegen
ungefilterte vollständige Engineprüfungen. Die Matrix enthält beide
Einheitentypen, fremde Truppen, Frieden/Krieg, fehlenden und ausreichenden
Treibstoff sowie wechselnde Karten-Snapshots. Ein reiner Wasserstapel mit
256 Schiffen erzeugt keine nutzlosen Gruppenkandidaten. Der große Fall behält
exakt 2.510 Einzelbewegungskandidaten; im gezielten Nachherlauf dauerte der
Aufbau rund 35 ms, im aufgewärmten Gesamtlauf rund 4 ms. Das sind synthetische
JVM-Messungen, keine nativen Bildzeitmessungen und kein Beleg einer regulär
entstandenen Maximalpartie.

Große Stapel mit tatsächlichen Zielkanten erzeugen weiterhin sämtliche
Teilmengen und können deshalb exponentiell viele globale Aktionen besitzen.
Die bereichsweise native Truppenauswahl verwendet bereits eine konkrete
Auswahl von Einheiten; der globale Bot-/WLAN-Aktionsraum benötigt hierfür
weiterhin eine gesonderte Lösung. Vollständige Navigation, Rendering,
Speicherlast und physisches WLAN bleiben ebenfalls offen.

Die Gesamtprüfung besteht mit 553 Unit-Tests ohne Fehler oder übersprungene
Tests (Domain 236, Anwendung 43, Netzwerkadapter 12, Android-App 262),
Architekturprüfung sowie App- und Android-Test-APK-Build
(`/tmp/zentralbank-bewegung-final.log`, 47 s).

### Direkte Truppenauswahl und begrenzte Aktionsmenüliste (13.11.2026)

Der bereichsweise Menüpfad materialisiert bereits keine Gruppenteilmengen.
Seine Zielabfrage suchte aber jede ausgewählte ID durch erneutes Filtern aller
Kriegseinheiten. Im neuen Lasttest mit 20.000 Einheiten an 1.000 Positionen
gehören je zehn Einheiten eines Stapels dem aktiven Spieler und zehn einem
anderen Spieler. Die vollständige Stapelliste enthält genau 1.000 Einträge und
alle 10.000 eigenen IDs. Der Test ruft für jeden Stapel und eine echte
Dreier-Teilgruppe dessen Ziele ab. Diese 2.000 Aufrufe lasen vorher insgesamt
40.000.000 Einheiten-Listeneinträge.

KartenBelegung stellt nun wie ihre bestehenden Positionsindizes einen erst bei
Bedarf erzeugten ID-Index der Kriegseinheiten bereit. Die Zielabfrage schlägt
nur die ausgewählten IDs nach. Fehlende IDs, fremde Besitzer, verschiedene
Positionen oder Einheitentypen bleiben ausgeschlossen. Der Index gehört zur
jeweiligen Belegung; es gibt keinen Zustand über mehrere Karten-Snapshots
hinweg. Der große Test bestätigt alle Ziele anhand der vollständigen
Hexagon-Kanten und zählt nachher exakt 20.000 Listenzugriffe für den einmaligen
Indexaufbau. Die gesamte Testschleife einschließlich unabhängiger Referenz- und
Assertionarbeit lag im gezielten Vorherlauf bei rund 414 ms und im Gesamtlauf
nachher bei rund 155 ms; dies ist ausdrücklich keine isolierte UI-Latenz.
Ein zweiter Test prüft fehlende, fremde und versetzte Einheiten, leere Auswahlen,
neue Belegungen sowie die Prozug-Sperre.

Das Aktionsmenü reserviert nun die verfügbare Höhe für seinen mittleren
Inhaltsbereich. Die bisher ungewichtete LazyColumn konnte die verfügbare Höhe
vollständig beanspruchen, bevor die nachfolgende Schließen-Schaltfläche
vermessen wurde. Der gewichtete Inhaltsbereich lässt Platz für Kopf und
Schließen und hält auch die KI-Liste innerhalb dieser Grenzen.

Zwei neue native Tests verwenden einen begrenzten Bereich von 320 × 400 dp.
Der erste prüft 10.000 Einträge mit wenigen gleichzeitig materialisierten
Schaltflächen, Scrollgesten, Erreichen des ersten/letzten Eintrags,
Auswahl der korrekten IDs, Bestätigung/Abbruch und weiterhin sichtbares
Schließen. Er erfasst dabei echte FrameMetrics über UiBildzeiten. Der zweite
prüft Laden, Fehler mit erneutem Versuch, leere Liste und KI-Stilauswahl mit
Schließen. Diese Tests sind für die native Ausführung vorbereitet; ADB liefert
weiterhin eine leere Geräteliste. Die tatsächliche Bedienbarkeit, Bildzeiten und
Speicherlast sind damit noch nicht auf einem Gerät nachgewiesen. Globale
Bot-/WLAN-Gruppenteilmengen mit vorhandenen Bewegungszielen bleiben separat
offen.

Die Gesamtprüfung besteht mit 555 Unit-Tests ohne Fehler oder übersprungene
Tests (Domain 238, Anwendung 43, Netzwerkadapter 12, Android-App 262),
Architekturprüfung sowie App- und Android-Test-APK-Build
(`/tmp/zentralbank-truppenmenue-final.log`, 47 s). Die zwei neuen nativen Tests
sind damit erfolgreich kompiliert, aber nicht ausgeführt.

### Bewegungsergebnis ohne doppelte Ereignisanwendung (13.11.2026)

Die vollständige Engineausführung einer bestätigten Truppenbewegung berechnete
bereits bei der Ereigniserzeugung den Folgezustand: Bewegung, aufeinanderfolgende
Kämpfe und anschließende Belagerungsaktualisierungen. Anschließend wandte der
allgemeine Enginepfad alle erzeugten Ereignisse ein zweites Mal auf den
Ausgangszustand an. Damit wurden unter anderem die Einheitenlisten erneut
kopiert und die neuen Kartenbelegungen erneut aufgebaut und validiert.

Der Bewegungszweig liefert jetzt Ereignisliste und den bereits berechneten
Folgezustand gemeinsam zurück. Die Engine verwendet dieses Ergebnis direkt
und prüft weiterhin die abschließenden Zustandsinvarianten. Die öffentliche
Ausführung prüft weiterhin auch den Eingangszustand. Für andere Aktionen bleibt
die allgemeine Ereignisanwendung bestehen. Das Bewegungsregelwerk verwendet
zusätzlich den bereits eingeführten ID-Index der jeweiligen KartenBelegung.
Kosten-, Besitzer-, Nachbarschafts-, Kampf- und Belagerungsprüfungen bleiben
aktiv; das Format und die Reihenfolge der gespeicherten Ereignisse ändern sich
nicht.

Vier neue Engine-Tests prüfen die Bewegung von 10.000 unter insgesamt 20.000
Schiffen einschließlich unveränderter fremder Einheiten, Gruppenkosten,
Originalzustand und Replay. Im gezielten Vorherlauf benötigte die gesamte
Engineausführung rund 76 ms und 140.000 Zugriffe auf die Ausgangsliste; nachher
rund 47 ms und 80.000 Zugriffe. Der aufgewärmte Gesamtlauf lag bei rund 14 ms
mit denselben 80.000 Zugriffen. Diese JVM-Messungen hängen von Aufwärmung und
Last ab und belegen keine native Bildzeit. Die Tests decken Einzelbewegungen,
Kämpfe mit beiden möglichen Siegern und vollständiger Vernichtung,
Belagerungsereignisse, zwei aufeinanderfolgende Gegner in stabiler Reihenfolge
und beide Endstandorte ab. Sie vergleichen konkrete Ereignisfolgen und den
vollständigen Ergebniszustand mit separat abgespielten Ereignissen. Fehler
leerer/doppelter/fehlender IDs, fremder Besitzer und ungültiger Zielkanten werden
auch über den gebundenen Aktionsprüfer geprüft. Der ursprüngliche Zustand und
sein Treibstoff bleiben nach Ablehnung unverändert.

Das Gesamtziel bleibt offen. Globale Gruppenteilmengen mit Bewegungszielen,
native Navigation, Rendering, Speicherlast und physisches WLAN sind durch
diese Engineprüfungen nicht erledigt.

Die Gesamtprüfung besteht mit 559 Unit-Tests ohne Fehler oder übersprungene
Tests (Domain 242, Anwendung 43, Netzwerkadapter 12, Android-App 262),
Architekturprüfung sowie App- und Android-Test-APK-Build
(`/tmp/zentralbank-truppenengine-final.log`, 48 s).

### Typbezogene Planalternativen trotz großer Truppenstapel (13.11.2026)

Der Planeditor fordert für Alternativen eines ausgewählten Planschritts nur
Aktionen derselben konkreten Klasse an. Bisher berechnete SpielSitzung hierfür
zuerst den gesamten globalen Aktionsraum und filterte ihn erst danach. Bei
Finanzaktionen wurden damit unnötig alle Gruppenbewegungen erzeugt. Für einen
Stapel mit tausenden Einheiten und vorhandenen Zielkanten ist die vollständige
Enumeration sämtlicher Teilmengen praktisch nicht möglich.

Die Standard-Engine unterstützt jetzt über die optionale Fähigkeit
TypisierteAktionsAuswahl einen gezielten Abruf derselben Aktionsklasse. Die
Domainauswertung prüft und sortiert die passenden Kandidaten wie bisher;
bei anderen Klassen überspringt sie Truppenbewegungen und bei nicht
kartenbezogenen Klassen den gesamten Kartenkandidatenaufbau. Bei ausdrücklich
angeforderten Einzelbewegungen werden keine Gruppenteilmengen erzeugt.
Explizit angeforderte Gruppenbewegungen und der vollständige globale Abruf
behalten ihre komplette bisherige Auswahl. Es gibt keine Mengenobergrenze und
keinen stillen Austausch von Gruppenaktionen. SpielSitzung nutzt die Fähigkeit
nur, wenn ihre konkrete Engine sie implementiert; sonst verwendet sie deren
bisherige vollständige Auswahl und filtert anschließend. So bleiben angepasste
Engines und ihre eigenen Alternativlisten wirksam.

Ein neuer Domain-Test vergleicht den typbezogenen Abruf mit der vollständig
berechneten und danach gefilterten Liste. Die Matrix enthält aktiven und
inaktiven Spieler, Epizug, noch nicht begonnenen Prozug und Runde null sowie
Kartenbau- und Bewegungsarten einschließlich echter Gruppenaktionen. Auch
leere Klassen und ausgeschiedene Spieler werden geprüft. Die vorhandenen
Planalternativen-Cachetests mit angepasster Engine, Planänderung,
Basiswechsel, Undo/Redo und veralteten Hintergrundaufträgen bestehen weiterhin.

Ein neuer Anwendungstest führt den tatsächlichen SpielSitzung-Abruf bei
20.000 Schiffen einschließlich eines eigenen 10.000er-Stapels an einer Küste
mit vorhandenen globalen Bewegungskandidaten aus. Der Rückkaufplan erhält genau
seine unveränderte Rückkaufalternative; hundert weitere Abfragen verwenden
denselben Cache. Plan und ursprüngliche Einheiten bleiben unverändert. Im
gezielten JVM-Lauf dauerte der erste Alternativenabruf rund 9 ms. Für diesen
großen Fall wurde keine vollständige Vorherenumeration gestartet; die Messung
ist kein Vorher/Nachher-Latenzvergleich und keine native Bildzeitmessung.

Globale Bot-, Debug- und WLAN-Aktionsabrufe mit großen Gruppen bleiben weiterhin
offen. Der typbezogene Abruf beseitigt deren vollständige Enumeration gezielt
aus dem Finanz-Planeditor, ersetzt aber noch keine allgemeine komprimierte
Darstellung sämtlicher Gruppenentscheidungen. Native Navigation, Rendering,
Speicherlast und physisches WLAN bleiben ebenfalls zu verifizieren.

Die Gesamtprüfung besteht mit 561 Unit-Tests ohne Fehler oder übersprungene
Tests (Domain 243, Anwendung 44, Netzwerkadapter 12, Android-App 262),
Architekturprüfung sowie App- und Android-Test-APK-Build
(`/tmp/zentralbank-typisierte-aktionen-final.log`, 49 s). Der erste
Alternativenabruf lag im Gesamtlauf bei rund 8 ms.

### KI-Debug ohne synchrone globale Gruppenenumeration (13.11.2026)

Die KI-Debugoberfläche berechnete beim Aufbau der Komposition synchron sowohl
die vollständige Beobachtung als auch alle legalen Aktionen. Bei großen
Truppenstapeln mit Bewegungszielen wurde dabei eine exponentielle Anzahl von
Gruppenteilmengen materialisiert. Das betraf schon das Öffnen der Ansicht.

Die Ansicht lädt Beobachtung und normale Aktionen nun über einen Worker auf
Dispatchers.Default. Ein eigener Domainabruf erhält alle bisherigen Aktionen
außer Truppenbewegungen, ohne deren Kandidaten überhaupt aufzubauen.
Aktionsschlüssel werden im Worker einmal erzeugt und für Listenschlüssel und
Darstellung wiederverwendet. Beim Wechsel des Zustands werden Daten, Auswahl
und Zielprüfung mit neuem Compose-State zurückgesetzt; abgebrochene Coroutines
liefern kein Ergebnis in den neuen Snapshot. Lade- und Fehlerzustände werden
sichtbar dargestellt.

Bewegungen sind vollständig über die konkrete Auswahl zugänglich: Stapel
öffnen, alle/keine oder beliebige einzelne IDs wählen und Ziele prüfen. Die
ID-Liste ist lazy. Für die konkrete Auswahl werden nur lokale Zielkanten
gesucht und jede Aktion mit der autoritativen Standard-Engine geprüft. Eine
ID erzeugt die Einzelbewegung; mehrere IDs erzeugen die Gruppenbewegung mit
stabil sortierten IDs. Es gibt kein Limit für die ausgewählte Gruppengröße und
keine Beschränkung auf ein Listenpräfix. Anzahl und Zielkante stehen kompakt
am Aktionsknopf; sämtliche IDs bleiben in der Auswahlliste erreichbar. So muss
kein langer JSON-Text mit zehntausenden IDs pro Ziel vermessen werden.
Die konkrete Auswahl prüft auch Wasserziele, die die lokale Truppenauswahl
bereits anbietet; die bisherige globale Enumerationssuche war auf Gelände-Kanten
begrenzt. Die Engine bleibt in beiden Fällen autoritativ.

Zwei neue JVM-Tests prüfen die tatsächlichen Debug-Worker mit 20.000 Einheiten,
einem eigenen 10.000er-Stapel an einer Küste und vorhandenen Bewegungskandidaten.
Die Beobachtung behält sämtliche Einheiten und die Stapelliste alle eigenen
IDs. Der Test weist über gezählte Lesethreads nach, dass die Datenauswertung
den Aufruferthread verlässt. Es werden sechs konkrete Ziele für die gesamte
Gruppe geprüft; eine beliebige nicht zusammenhängende Dreiergruppe behält ihre
exakten IDs und Ziele. Fehlende/fremde/leere Auswahlen bleiben ausgeschlossen.
Für kleine Panzer- und Schiffsstapel werden alle Teilmengen mit unabhängigen
vollständigen Engineprüfungen sämtlicher Kartenkanten verglichen, einschließlich
fehlenden Treibstoffs, Prozug und ausgeschiedenen Spielers. Alle bisherigen
Nichtbewegungsaktionen sind identisch, und sämtliche vorherigen globalen
Bewegungskandidaten bleiben über die konkrete Auswahl erreichbar.

Im gezielten JVM-Lauf lagen Laden und vollständige Bewegungsprüfung bei rund
135 und 170 ms; im aufgewärmten Gesamtlauf bei rund 21 und 127 ms. Diese Zeiten
hängen von Aufwärmung und Last ab und sind keine nativen Bildzeiten. Eine
vollständige Vorherenumeration des 10.000er-Stapels wurde nicht gestartet.
Der neue native Test öffnet die Ansicht mit 20.000 Einheiten, erreicht die
letzte der 10.000 auswählbaren IDs, wählt die nicht zusammenhängenden IDs e-0
und e-9999, prüft die korrekte Callback-Aktion und wechselt während einer
weiteren Zielprüfung auf einen leeren Snapshot. Er erfasst FrameMetrics und
prüft, dass keine alte Auswahl oder Bewegung im neuen Snapshot erscheint.
Die native Ausführung bleibt offen: ADB liefert weiterhin keine Geräte.

Der globale Bot-/WLAN-Aktionsraum kann bei vorhandenen Gruppenzielen weiterhin
exponentiell groß sein. Die neue Debugbedienung vermeidet ihn vollständig,
ändert aber dessen separate Verträge nicht. Native Navigation, Rendering,
Speicherlast und physisches WLAN bleiben weiter zu verifizieren.

Die Gesamtprüfung besteht mit 563 Unit-Tests ohne Fehler oder übersprungene
Tests (Domain 243, Anwendung 44, Netzwerkadapter 12, Android-App 264),
Architekturprüfung sowie App- und Android-Test-APK-Build
(`/tmp/zentralbank-kidebug-final.log`, 43 s). Der neue native KI-Debug-Test
ist erfolgreich kompiliert, aber nicht auf einem Gerät ausgeführt.

### Begrenzte Kartenaktionsliste und Auswahl ohne komplette Neuzuordnung (13.11.2026)

Die gemeinsame lokale/WLAN-Kartendarstellung baute sämtliche Aktionsknöpfe
für einen gewählten Ort über forEach in einer Column auf. Viele Alternativen
am selben Ort erzeugten damit sofort entsprechend viele Compose-Knoten. Eine
separat sichtbare globale Aktionsliste wurde ebenso vollständig aufgebaut.
Beide Bereiche verwenden nun eine gemeinsame LazyColumn mit getrennten
Überschriften. Ihre Höhe ist auf höchstens die halbe verfügbare Bretthöhe
begrenzt. Alle Einträge einschließlich doppelter Alternativen bleiben in
Host-Reihenfolge über Scrollen erreichbar. Positionsbezogene Listenschlüssel
vermeiden zusätzliche Serialisierung großer Gruppenaktionen. Kartenkamera und
Auswahlcallbacks bleiben unverändert.

Bei jeder neuen Feld-/Eck-/Kantenauswahl erzeugte SpielUiBildschirm bislang auch
das vollständige 3D-Modell erneut aus der unveränderten Beobachtung. Er behält
jetzt ein Grundmodell je Karte und Spielerreihenfolge und ergänzt nur die
jeweilige Auswahlmarkierung. Unveränderte Listen und Objektdaten werden
wiederverwendet. Das Abwählen verwendet unmittelbar dasselbe Grundmodell.
Die Modellkopie führt weiterhin ihre bestehenden Auflagenprüfungen durch;
es wird kein konstanter Gesamtaufwand der Modellkopie behauptet.

Ein neuer JVM-Test verwendet 6.144 Landfelder, 1.000 Schienen, 100 Gebäude,
600 Anlagen und 20.000 Truppen an 1.000 Positionen. Er vergleicht 31 wechselnde
Feld-, Eck-, Kanten- und Nullauswahlen mit der bisherigen vollständigen
Zuordnung. Sämtliche Modellwerte sind gleich; Grundauflagen und jeweils
unveränderte Objektlisten bleiben dieselben Instanzen. Vorher wurden bei diesen
Wechseln 190.464 Beobachtungsfelder gelesen, nachher keine. Im gezielten Lauf
lag die gesamte Zuordnungszeit bei rund 160 ms vorher und 26 ms nachher.
Diese JVM-Zeiten hängen von Last und Aufwärmung ab; sie belegen keine nativen
Filament-Bildzeiten oder Speicherlast.

Der neue native Aktionslistentest enthält 10.000 unterschiedliche Alternativen
am selben Kartenort, eine bewusst doppelte Alternative und 1.000 globale
Aktionen. Er prüft wenige gleichzeitig materialisierte Knöpfe, Scrollgesten,
Erreichen des letzten Kontext- und Globaleintrags, korrekte Callbacks und einen
Wechsel auf eine kurze Liste ohne alte Globaleinträge. Eine Schaltfläche
außerhalb der begrenzten Liste bleibt sichtbar und bedienbar. FrameMetrics
werden über UiBildzeiten erfasst. Der Test ist erfolgreich gebaut, aber seine
native Ausführung bleibt mangels verbundenem Android-Gerät offen.

Globale Gruppenenumeration in Bot-/WLAN-Aktionsabrufen und die umfassende native
Navigation, Rendering-, Speicher- und WLAN-Matrix bleiben weiter offen.

Die Gesamtprüfung besteht mit 564 Unit-Tests ohne Fehler oder übersprungene
Tests (Domain 243, Anwendung 44, Netzwerkadapter 12, Android-App 265),
Architekturprüfung sowie App- und Android-Test-APK-Build
(`/tmp/zentralbank-kartenwahl-final.log`, 28 s). Im aufgewärmten Gesamtlauf
lag die Auswahlzuordnung bei rund 119 ms vorher und 13 ms nachher.
ADB liefert weiterhin eine leere Geräteliste.

### Spielbrettmodell und Kartenaktionsindex auf Hintergrund-Threads (13.11.2026)

SpielUiBildschirm erzeugte das Grundmodell der Kartenbeobachtung und den
vollständigen Interaktionskatalog einschließlich Filter und Ortsindex bislang
synchron in remember-Blöcken. Auch nach der Wiederverwendung des Grundmodells
für Auswahlwechsel fiel dieser Aufwand bei der ersten Darstellung und bei
geänderten Karten-/Aktionsdaten weiterhin im Compose-Aufbau an.

Beide Vorbereitungen laufen jetzt getrennt auf Dispatchers.Default. Ein
Filterwechsel oder eine reine Aktionsänderung berechnet deshalb nicht das
3D-Grundmodell erneut. Gleichwertige neue Netzwerk-DTOs behalten ihren
Auftragsschlüssel. Bereits gezeichnete Modelle bleiben während einer neuen
Berechnung angezeigt; die Kamera wird nicht eigens zurückgesetzt. Bis Modell
und Aktionsindex zum aktuellen Stand bereit sind, werden weder Kontext-/
Globalaktionen noch neue Kartenaktionsauswahlen angeboten. Ein Lade- oder
Fehlerhinweis macht diesen Zustand sichtbar. Auswahlmarkierungen werden nur
auf einem freigegebenen Stand gezeigt; ein Geometriewechsel setzt die bisherige
Auswahl unmittelbar zurück.

LaunchedEffect bindet beide Aufträge an den jeweils aktuellen Schlüssel und
bricht alte Aufträge ab. Die Worker prüfen ihre Coroutine auf Abbruch und
reichen Ergebnisse über withContext zurück. Ein laufender synchroner Teil der
Modellzuordnung kann dabei zunächst zu Ende rechnen; sein abgebrochenes
Ergebnis wird aber nicht mehr übernommen. Es gibt keinen globalen Cache und
keine gemeinsame mutable Datenquelle für mehrere Bildschirme.

Drei neue JVM-Tests prüfen die tatsächlichen Worker mit 6.144 Landfeldern und
30.002 Aktionen, darunter Kartenbewegungen, globale und absichtlich intern
gehaltene Aktionen. Modell und gefilterter Orts-/Globalindex stimmen mit der
bisherigen synchronen Zuordnung überein. Gezählt erfasste Lesethreads der
Kartenfelder und Filteraufrufe verlassen den Aufruferthread. Die vorbereitete
Auswahl erhält sämtliche 27.000 sichtbaren Kartenaktionen und die globale
Aktion in ihrer bisherigen Reihenfolge. Im gezielten Lauf dauerte die
Teststrecke einschließlich Vergleichsarbeit rund 33 ms; das ist keine native
Bildzeitmessung oder ein Vorher/Nachher-Latenzvergleich.

Zwei getrennte Verzögerungstore halten eine alte Modellvorbereitung bzw. einen
alten Aktionsfilter tatsächlich im Worker an. Nach Abbruch wird ein neuer
Auftrag fertiggestellt, erst dann der alte freigegeben und dessen Ende
abgewartet. In beiden Fällen bleibt das frische Ergebnis erhalten. Doppelte
Aktionsalternativen bleiben ebenfalls erhalten.

Der neue native Test verwendet SpielUiBildschirm mit tatsächlichem Spielbrett
und 10.000 absichtlich verzögerten alten Aktionen. Er prüft sichtbaren
Ladestatus ohne alte Aktionsknöpfe, Wechsel auf einen neuen Stand während der
Blockade, Ausführung des neuen Knopfs und das Ausbleiben alter Knöpfe nach
Freigabe des alten Auftrags. UiBildzeiten erfasst FrameMetrics. Der Test ist
für die native Ausführung vorbereitet; ADB meldet weiterhin kein verbundenes
Gerät. Filament-Bildzeiten, Eingabeflüssigkeit und Speicherverhalten bleiben
damit ungeprüft. Auch die globale Bot-/WLAN-Gruppenenumeration bleibt offen.

Die Gesamtprüfung besteht mit 567 Unit-Tests ohne Fehler oder übersprungene
Tests (Domain 243, Anwendung 44, Netzwerkadapter 12, Android-App 268),
Architekturprüfung sowie App- und Android-Test-APK-Build
(`/tmp/zentralbank-brettvorbereitung-final.log`, 29 s). Der neue native
Vorbereitungstest ist erfolgreich kompiliert, aber nicht auf einem Gerät
ausgeführt.

### WLAN-Truppenbewegungen als ausgehandelte konkrete Auswahl (13.11.2026)

Der normale Android-WLAN-Beitritt und jedes Polling forderten bisher den
vollständigen globalen Aktionsraum an. Ein eigener großer Stapel mit
Bewegungszielen erzeugte dabei exponentiell viele Gruppenteilmengen, bevor die
Oberfläche überhaupt bedienbar wurde. Die Android-Laufzeit fordert nun mit
`GET /api/v1/games/{id}/actions?bewegungen=auswahl` eine kompakte Darstellung an.
Sie enthält sämtliche bisherigen Nichtbewegungsaktionen und alle eigenen
Truppenstapel des aktiven Spielers mit Titel, Startkante und vollständigen IDs.
Die Liste ist eine Auswahlmöglichkeit, keine pauschale Bewegungserlaubnis.

Konkrete Ziele werden über `POST /api/v1/games/{id}/movement-options` für genau
die ausgewählten IDs und eine verpflichtende expectedRevision angefragt. Die
Sitzung bestimmt den berechtigten Spieler. Der Dienst lädt einen vollständigen
Snapshot, prüft die Revision und wertet dessen private Planungsvorschau für den
aktiven Spieler aus. Für jeden lokalen Zielkandidaten prüft die autoritative
Engine sämtliche bisherigen Regeln; nur legale Aktionen werden zurückgegeben.
Andere Spieler, fremde/fehlende IDs und ungültige Teilgruppen liefern keine
Bewegungsaktionen. Veraltete Revisionen werden abgelehnt. Es werden weder
andere Teilmengen aufgebaut noch Gruppengrößen künstlich begrenzt.

Der neue Ablauf im WLAN-Aktionsmenü lautet: Stapel mit erkennbarem Standort
öffnen, alle/keine oder beliebige einzelne IDs auswählen, Hostziele anfordern,
Ziel wählen und Bewegung ausdrücklich übernehmen. Die ID-Liste ist lazy und
der Schließen-Knopf bleibt außerhalb der Liste. Eine ID verwendet die bisherige
Einzelaktion, mehrere IDs die Gruppenaktion mit sortierten IDs. Die Ausführung
läuft weiterhin durch die bestehenden Passwort-, Revisions- und Planungswege.
Bei Revision, Sitzung oder Auswahlwechsel werden alte Prüfungen verworfen.
Eine verspätete Antwort nach Verlassen der Verbindung stellt keine Sitzung
wieder her und liefert keine verwendbaren Aktionen.

Bestehende gespeicherte Kartenentwürfe für Truppenbewegungen bleiben als
Werkzeug gültig, solange eigene Stapel verfügbar sind. Ihre konkreten IDs
werden in die passende Auswahl übernommen; sie werden nicht durch den gesamten
Stapel ersetzt. Abbrechen minimiert den Entwurf und erhält seine Daten.
Bestätigte IDs werden zusammen mit dem Minimieren in genau einem
Arbeitsbereich-Update gespeichert. Dadurch entsteht kein verspäteter aktiver
Zwischenstand, der einen bereits geschlossenen Dialog erneut öffnen könnte.

Die Erweiterung ist ausgehandelt: Ohne den neuen Queryparameter bleibt der
vollständige alte Aktionsabruf erhalten. Das neue optionale Antwortfeld
bewegungsStapel wird in dieser Antwort vollständig weggelassen, auch bei
encodeDefaults=true. Alte strikte Decoder erhalten damit keine unbekannten
Felder. Fehlt das Feld bei einem älteren Host, behält der Client den bisherigen
Ablauf. Die API-Version bleibt 3. Der gemeinsame Router wird sowohl vom
Android-Spielhost als auch vom freigegebenen Lobbyhost und dem separaten
HTTP-Server verwendet. Angepasste Engines behalten ihren eigenen Aktionsraum;
nur Engines mit der optionalen Auswahlfähigkeit überspringen die globale
Bewegungserzeugung direkt.

Zwei zusätzliche echte TCP-/HTTP-Tests prüfen 20.000 Schiffe, einen eigenen
10.000er-Stapel an einer Küste mit vorhandenen globalen Bewegungskandidaten,
alle IDs und Startpositionen, vollständige und nicht zusammenhängende
Teilgruppen, Fremdzugriff, ungültige Sitzung und veraltete Revisionen. Der echte
UI-Laufzeitbeitritt verwendet den neuen Abruf. Eine echte Planungsaktion enthält
genau die gewählten drei IDs; die private Vorschau teilt den eigenen Stapel in
3 und 9.997 Einheiten, während die fremde Beobachtung weiterhin den tatsächlichen
Ausgangsstand ohne diese private Planung sieht. Es wird damit keine sofortige
Ausführung eines noch geplanten Phasenbefehls behauptet. Ein tatsächlich
verzögerter Zielabruf wird erst nach Verlassen der Laufzeit freigegeben und
korrekt verworfen.

Der kleinere HTTP-Test vergleicht die Nichtbewegungsaktionen mit dem alten
vollständigen Abruf und prüft jede nichtleere Teilmenge eines Dreierstapels
gegen unabhängige Engineprüfungen aller Kartenkanten. Er prüft auch die rohe
Legacy-JSON-Antwort ohne neues Feld. Zwei weitere UI-Projektionstests prüfen
Wiederverwendung gleichwertiger Stapelmetadaten, Sitzungs-/Revisionszuordnung
und Erhalt gespeicherter Werkzeugdaten. Die KI-Debugauswertung verwendet nun
dieselbe Domainfunktion für konkrete legale Bewegungen.

Im gezielten großen HTTP-Lauf dauerten kompakter Abruf, Prüfung des gesamten
10.000er-Stapels und UI-Beitritt rund 35, 102 und 252 ms. Im Gesamtlauf lagen
sie bei rund 37, 109 und 200 ms; es entstanden sechs konkrete Ziele.
Jede Testabfrage lädt einen neu JSON-dekodierten Datensatz. Eine vollständige
Vorherenumeration des 10.000er-Stapels wurde nicht gestartet. Diese Werte sind
JVM-/Loopback-Messungen und keine nativen Bildzeit- oder physischen WLAN-Werte.

Drei neue native Tests prüfen die lazy Auswahl unter 10.000 IDs, beliebige
Teilgruppen, veraltete Hostantworten nach Revisionswechsel, Bestätigung und
Abbruch, Wiederherstellung gespeicherter IDs und den tatsächlichen HUD-Weg mit
genau einem Arbeitsbereich-Update. FrameMetrics werden im Auswahltest erfasst.
Die Tests sind gebaut, aber nicht ausgeführt: ADB meldet weiterhin keine Geräte.
Die native Navigation, Bildzeiten und Speicherlast bleiben damit offen.

Der vollständige globale Abruf bleibt für ältere Clients, Bots und andere
Aufrufer unverändert und kann weiterhin exponentiell groß sein. Die normale
aktuelle Android-WLAN-Laufzeit benötigt ihn für Bewegungen nicht mehr. Andere
teure, tatsächlich finanzierbare Aktionsfamilien und die umfassende native
UI-/WLAN-Matrix bleiben weiter zu prüfen; das Gesamtziel ist nicht abgeschlossen.

Die Gesamtprüfung besteht mit 578 Unit-/Server-Tests ohne Fehler oder
übersprungene Tests (Domain 243, Anwendung 44, Netzwerkadapter 12,
JSON-Protokoll 2, Server 5, Android-App 272), Architekturprüfung sowie App- und
Android-Test-APK-Build (`/tmp/zentralbank-wlan-truppenauswahl-final.log`, 24 s).
Nach dem Bündeln des Arbeitsbereich-Updates bestehen die vollständigen
App-Tests und beide APK-Builds erneut
(`/tmp/zentralbank-wlan-truppenauswahl-ui-final.log`, 27 s).
Die ergänzten nativen HUD-Tests sind ebenfalls erfolgreich kompiliert
(`/tmp/zentralbank-wlan-truppenauswahl-native.log`, 3 s).

### Gemeinsame Einzelwegprüfung innerhalb einer Bot-Entscheidung (13.11.2026)

Die militärische Bot-Bewertung speicherte bisher nur das gesamte Suchergebnis
je Gegner-/Auswahlmenge. Überlappende Gruppenkandidaten suchten dadurch die
Wege derselben einzelnen Einheiten immer wieder. BotMilitaerPlaner prüft
innerhalb einer Auswahl jede Einheit unabhängig am identischen
Ausgangssnapshot und wählt danach den günstigsten Einzelweg. Diese unabhängigen
Einzelprüfungen lassen sich für weitere Auswahlen wiederverwenden.

Eine entscheidungslokale Suche hält nun erreichbare und erfolglose Wege je
konkreter Einheiten-ID. BotStrategie verwendet je Gegnergruppe dieselbe Suche
für den festen Zustand und Spieler dieser Entscheidung. Es gibt keinen Cache
über mehrere Entscheidungen oder Zustände hinweg. Die Quellenreihenfolge bei
gleich teuren Wegen, Wegkosten, erste Zielkante, Engineprüfungen und bestehenden
Suchgrenzen bleiben erhalten. Ohne gegnerisches Ziel wird weiterhin keine
Einheitenliste für die Wegsuche benötigt. Die bisherige Kandidatenauswahl und
Bewertungsformel ändern sich nicht. Angepasste Entscheidungsfunktionen erhalten
weiterhin ihren bisherigen Aktionsraum.

Drei neue Anwendungstests vergleichen 66 Auswahlen aus sechs Einheiten mit
jeweils vollständig frischen Suchläufen. Sie enthalten sämtliche nichtleeren
Teilmengen, leere/fehlende Auswahlen, die Gesamtauswahl, unerreichbare Wege und
wiederholte Abfragen in umgekehrter Reihenfolge. Die echten Engine-Simulationen
sinken im erreichbaren Fall von 19.800 auf 600, im vollständig abgewiesenen
Referenzfall von 1.980 auf 60. Weitere Wiederholungen lösen keine Simulationen
aus. Die Ergebnisse sind gleich. Im gezielten JVM-Lauf lagen frische und
geteilte Suchserie bei rund 339 und 3 ms, im Gesamtlauf bei rund 320 und 7 ms.
Aufwärmung und Last beeinflussen die Zeiten; die Simulationszahlen sind die
belastbarere Arbeitsmengenmessung.

Weitere Referenzfälle prüfen Gleichstände mit unterschiedlicher
Quellenreihenfolge, neue Kraftstoffbestände und entfernte Gegnerziele.
Ein zusätzlicher tatsächlicher Kampfpfad belegt, warum keine pauschale
Zusammenfassung nach Startposition erfolgt: Zwei Einheiten an derselben Kante
haben wegen der deterministischen ID-Verlustregel unterschiedliche Ergebnisse.
Eine erreicht das Ziel nach zwei Schritten, die andere stirbt am Zwischenhalt
und erreicht es nicht. Die gemeinsame Suche erhält beide Ergebnisse korrekt,
auch nach Abfrage beider IDs zusammen. Die künstliche Belegung dieses
Referenzfalls ist kein Nachweis einer regulär ausgespielten Maximalpartie.

Die vollständigen bestehenden Bot-/Partie-Tests bestehen weiterhin. Es wird
hierdurch keine native Bildzeit- oder Speicherverbesserung behauptet; ADB
meldet weiterhin kein verbundenes Gerät. Die globale exponentielle Erzeugung
sehr großer Bot-Gruppen ist unverändert und bleibt offen. Auch wiederholte
Reserveberechnungen je Kandidatenbewertung und die umfassende native
UI-/WLAN-Matrix bleiben weiter zu prüfen.

Die Gesamtprüfung besteht mit 581 Unit-/Server-Tests ohne Fehler oder
übersprungene Tests (Domain 243, Anwendung 47, Netzwerkadapter 12,
JSON-Protokoll 2, Server 5, Android-App 272), Architekturprüfung sowie App- und
Android-Test-APK-Build (`/tmp/zentralbank-botwege-final.log`, 44 s).


## Bot-Reserve nur bei Bedarf und einmal je Entscheidung (13. November)

`BotStrategie` berechnet die Rohstoffreserve jetzt innerhalb einer Entscheidung
verzögert und höchstens einmal. Auch Bauplaner und Schienenprojekt werden nur
angefordert, wenn die Kandidaten sie benötigen. Kandidatenraum, Bewertungen,
Gleichstandsreihenfolge und öffentliche Reserveberechnung bleiben erhalten;
zwischen unterschiedlichen Zuständen wird keine Reserve geteilt.

Zwei neue Anwendungstests verwenden 6.144 Landfelder und 600 Anlagen. Bei
1.000 Angebotsablehnungen sinken die Anlagenlesungen von 600.600 auf null
(gezielter JVM-Lauf ungefähr 17,6 auf 2,1 ms). Bei 1.000 rohstoffabhängigen
Angeboten werden die 600 Anlagen einmal statt für jeden Kandidaten gelesen.
Die Referenz prüft die Entscheidung unabhängig mit einer frisch berechneten
Reserve, mit und ohne ausgeschlossenen Spitzenkandidaten sowie nach Änderungen
von Baubedarf und Vorrat. Die ursprünglichen Zustände bleiben unverändert.
Diese Arbeitsmengenmessung belegt keine native Bildzeitverbesserung.

Die vollständige Prüfung besteht mit 583 Tests ohne Fehler oder übersprungene
Tests: Domain 243, Anwendung 49, Netzwerkadapter 12, JSON-Protokoll 2,
Server 5, Android-App 272. Architekturprüfung, App- und Test-APK-Build sind
erfolgreich (`/tmp/zentralbank-botreserve-final.log`, 33 s).

## Wieder verfügbare native Testumgebung (13. November)

Das physische SM-X920 wurde erneut verbunden; der Nutzer hat USB-Debugging
bestätigt. Installiert wurden ausschließlich die Pakete
`de.teutonstudio.zentralbank.uitest` und `.uitest.test` des nicht debuggbaren
Buildtyps `lasttest`. Die reguläre Spielinstallation wird nicht verändert.

Der erste gezielte Lauf umfasst acht neue Tests und liefert sechs erfolgreiche
Prüfungen. Zwei Testbedingungen mussten korrigiert werden: Der gespeicherte
WLAN-Arbeitsbereich benötigt das vorhandene Phasenereignis, damit beim Laden
keine neue Phase den Entwurf verdrängt. Seine Prüfung sucht danach ausdrücklich
das Bewegungsereignis. Der Test der asynchronen Spielbrettvorbereitung treibt
die Compose-Uhr selbst, weil die echte 3D-Szene kontinuierlich Frames anfordert.
Mit dieser Uhrsteuerung besteht der Vorbereitungsfall im Wiederholungslauf.
Ein vollständiger Lauf aller 89 Instrumentierungstests wurde anschließend
gestartet; Ergebnis und Bildzeiten werden nach Abschluss ausgewertet.


### Erster vollständiger aktueller Gerätelauf

Der Lauf `/tmp/zentralbank-native-gesamt-20261113.log` führte alle 89
Instrumentierungstests aus: 85 erfolgreich, vier fehlgeschlagen. Die acht
neu hinzugekommenen Tests zu WLAN-Truppenwahl, Aktionsmenü, Kartenaktionsliste,
KI-Debug und Spielbrettvorbereitung bestehen in diesem Gesamtlauf vollständig.
Die große 3D-Interaktion besteht ebenfalls: erster tatsächlicher Feldtreffer
nach rund 2.010 ms, native Bildrate 99,3/s in Ruhe und 91,1/s beim Verschieben.
Die Bildintervalle stammen aus der natürlichen Renderuhr, nicht FrameMetrics.
Das Gerät meldete Thermalstatus 0, keinen Energiesparmodus und 100 % Akku.

Die vier Fehler wurden getrennt untersucht:

- Ein echter Absturz der Spielerübersicht entsteht bei einem Spieler ohne
  Handelsbuchungen. Die Legacy-Saldoabfrage verlangt mit `!!` einen Eintrag,
  obwohl das Handelsregister nur beteiligte Personen kennt. Saldo-, Kapital-
  und Zinsschuldenabfragen liefern für diese fehlenden Personen jetzt null
  Zahlungsmittel. Ungültige Rundenindizes bleiben Fehler. Ein neuer JVM-Test
  prüft unbeteiligte Spieler neben einem aktiven Emittenten über zwei Runden,
  dessen unveränderte Emissions-/Zinswerte sowie ein vollständig leeres Register.
- Der Anleihenablauftest verlangt einen einzelnen Textknoten, obwohl derselbe
  Zahlungspartner bei mehreren Buchungen erscheint. Er prüft jetzt den ersten
  vorhandenen sichtbaren Treffer nach dem Sprung zum Listenende.
- Die Messung des eigenständigen Emissionsdiagramms wischte im unteren
  Bildschirmbereich statt im oben liegenden Diagramm und erfasste kein Bild.
  Die Echtzeit-Gestenhilfe kann jetzt ausdrücklich horizontal innerhalb der
  Semantikgrenzen des Diagramms wischen. Die bisherigen vertikalen Gesten
  behalten ihre bisherigen Koordinaten.
- Der WLAN-Arbeitsbereichstest erwartete einen kleingeschriebenen Werkzeugnamen;
  der tatsächliche Katalog verwendet `krieg:Panzer bauen`. Die Erwartung folgt
  jetzt dem bestehenden Katalogschlüssel.

Nach diesen Änderungen bestehen alle 273 Android-Unit-Tests und die
Architekturprüfung. Beide APKs wurden erfolgreich neu gebaut
(`/tmp/zentralbank-native-regression-build.log`, 25 s). Zusammen mit den
unveränderten übrigen Modulsuiten sind das 584 JVM-/Server-Tests. Die vier
korrigierten nativen Klassen werden vor dem nächsten Gesamtlauf erneut geprüft.


### Emissionsdiagramm: tatsächliche Messgeste deckt quadratische Zeichenarbeit auf

Alle sieben Tests aus den vier zunächst fehlgeschlagenen Klassen bestehen nach
den Korrekturen (`/tmp/zentralbank-native-regression.log`, 62,6 s). Die nun
wirklich auf dem Diagramm ausgeführte horizontale Systemgeste zeigt allerdings
einen erheblichen Produktengpass: Bei 20.000 Emissionen und 10.002
Leitzinswerten erreicht FrameMetrics p95 3.980,3 ms und maximal 4.036,1 ms.
Das längste Bild enthält rund 2.038 ms Zeichenarbeit; alle elf beobachteten
Bilder überschreiten das 8,33-ms-Budget. Ein erfolgreicher Funktionstest war
hier ausdrücklich kein Flüssigkeitsnachweis.

Die lokal vorhandenen Vico-3.1.0-Quellen zeigen die Ursache:
`ColumnCartesianLayer.getDrawingStart` summiert für jede Serie erneut die
vorhergehenden Säulenbreiten und die Breite der gesamten Säulengruppe. Bei
20.000 Einzelserien entsteht quadratische Arbeit. Der neue, ausschließlich
für den bestehenden Anbieter gleichbreiter Emissionssäulen verwendete
`GleichbreiteSaeulenLayer` überschreibt die geschützte Breitenberechnung durch
`dicke * count`. Die übrige Zeichenlogik der Bibliothek bleibt erhalten.
Alle 20.000 Einzelserien, X-/Y-Werte, Farben, Gruppierungsabstände und
gepunkteten Prognosesäulen bleiben bestehen; keine Daten werden verdichtet.

Dieselbe native Prüfung besteht danach in 4,2 s Gesamtzeit. Die horizontale
Messgeste erfasst 153 Bilder mit p95 19,9 ms und maximal 24,2 ms statt der
sekundenlangen Hänger. Zoom und Scrollposition bleiben beim Zeitpunktwechsel
erhalten. Alle Bilder liegen weiterhin über dem 120-Hz-Budget; die lineare
Zeichenarbeit bei 20.000 Einzelserien bleibt eine offene Optimierung.
Vorher-/Nachher-Bildberichte werden fortlaufend in
`/tmp/zentralbank-native-final-bildzeiten.log` gesichert; dadurch verdrängt
der Android-Ringpuffer keine frühen Messwerte mehr. Der Testbericht liegt in
`/tmp/zentralbank-emissionen-render-nachher.log`.

Die 273 Android-Unit-Tests, Architekturprüfung und beide APK-Builds bestehen
auch mit dieser Optimierung (`/tmp/zentralbank-emissionen-render-build.log`,
33 s). Ein erneuter vollständiger 89er-Gerätelauf wurde gestartet.


### Abschließender vollständiger Gerätelauf: 89/89 erfolgreich

`/tmp/zentralbank-native-final-gesamt.log` endet mit `OK (89 tests)` nach
253,687 s. Keine Prüfung wurde übersprungen. Damit sind auch die zuvor nur
gebauten Lasttests zu Speicher/Navigation, WLAN-Schulden, HUD, Marktplatz,
Außenhandel, Planung, Regelwerk, Dialogeingaben und die acht neuen
Truppen-/Aktions-/Worker-Tests im aktuellen Release-Testbuild ausgeführt.
Die reguläre Installation wurde nicht ersetzt. Alle bestehenden und neuen
JVM-Tests bleiben erfolgreich: Domain 243, Anwendung 49, Netzwerkadapter 12,
JSON-Protokoll 2, Server 5, Android 273; insgesamt 584.

Der Vergleichslauf der großen 3D-Karte liefert 63,6 Bilder/s in Ruhe und
88,9 beim Verschieben, gegenüber 99,3 bzw. 91,1 im ersten aktuellen Lauf.
Diese Streuung wird nicht als Effekt der ausschließlich das Emissionsdiagramm
betreffenden Änderung interpretiert. Der natürliche Renderintervall-Test und
FrameMetrics messen unterschiedliche Dinge und sind nicht gegeneinander
umzurechnen.

Die folgenden FrameMetrics-Werte stammen ausschließlich aus dem abschließenden
Prozess 7246, gesichert durch den laufenden Logcat-Mitschnitt. p95 und Maximum
sind Millisekunden; das Displaybudget betrug 8,33 ms. Kurze Interaktionsfälle
und asynchrone Worker-Wechsel haben wenige Bilder und sind keine langen
Scrollmessungen. Funktionsprüfungen können daher bestehen, obwohl ihre
Bildzeiten noch optimierbar sind.

| Messfall | Bilder | p95 ms | Max ms | Über Budget |
| --- | ---: | ---: | ---: | ---: |
| `aktionsmenue_10000_eintraege_scroll_auswahl_bestaetigung` | 57 | 13.04 | 21.26 | 10 |
| `anleiheablauf_2000_scrollen` | 264 | 9.28 | 18.24 | 26 |
| `anleiheablauf_10000_buchungen_scrollen` | 273 | 8.77 | 13.09 | 21 |
| `anleihen_2000_projektionsrunden_diagrammwechsel_scrollen` | 224 | 16.10 | 39.50 | 63 |
| `anleihen_fachhistorie_100_runden_2000_anleihen_wechsel` | 210 | 8.49 | 15.90 | 12 |
| `truppen_20000_details_menge_bewegung_recycling` | 98 | 6.10 | 12.98 | 2 |
| `bilanz_10000_reihen_skala_scrollen` | 78 | 22.11 | 36.30 | 11 |
| `bot_1000_angebote_aktionen` | 43 | 5.36 | 11.21 | 2 |
| `anleihe_2000_wiederholte_eingaben` | 24 | 4.97 | 11.32 | 1 |
| `emissionen_20000_zinsrunden_10002_zeitpunktwechsel` | 149 | 16.77 | 20.03 | 149 |
| `kartenaktionen_10000_kontext_1000_global_scroll_revision` | 27 | 6.02 | 7.11 | 0 |
| `karten_berechtigungen_40000_bestand_phase_spieler_wechsel` | 16 | 7.42 | 10.15 | 1 |
| `karteneditor_6144_verschieben` | 289 | 9.78 | 12.05 | 67 |
| `ki_debug_20000_einheiten_teilgruppe_scroll_snapshotwechsel` | 81 | 13.07 | 18.85 | 7 |
| `koordinator_50000_bot_pause_speichern` | 130 | 15.22 | 20.31 | 69 |
| `regelwerk_blaettern_zoom_300` | 198 | 8.97 | 17.65 | 15 |
| `spielui_10000_aktionen_worker_abbruch_snapshotwechsel` | 8 | 5.51 | 7.63 | 0 |
| `spielbrett_1024_metadaten` | 30 | 20.41 | 21.67 | 30 |
| `spielerablauf_filter_20000_scrollen` | 255 | 9.09 | 11.11 | 21 |
| `spielerablauf_2000_anleihen_10000_laufzeit_scrollen` | 203 | 8.33 | 13.61 | 11 |
| `spielerablauf_5700_scrollen` | 267 | 8.69 | 12.17 | 22 |
| `laden_10000_scrollen` | 208 | 5.91 | 7.01 | 0 |
| `verwaltung_20000_anleihen_runden_spieler_wechsel` | 62 | 16.85 | 18.52 | 13 |
| `aussenhandel_1000_scrollen` | 321 | 6.85 | 13.36 | 4 |
| `aussenhandel_stueck_1000_scrollen` | 335 | 7.61 | 10.24 | 3 |
| `markt_1000_scrollen` | 204 | 9.45 | 11.45 | 26 |
| `markt_stueck_1000_scrollen` | 196 | 7.87 | 9.78 | 3 |
| `wlan_truppen_10000_ids_teilgruppe_hostpruefung_revision_bestaetigung` | 91 | 6.81 | 13.35 | 3 |

Offen bleiben insbesondere die lineare Zeichenarbeit des Emissionsdiagramms
mit 20.000 Einzelserien, teure Einzelbilder bei Diagramm-/Metadatenwechseln,
Bildzeitstreuung unter wiederholter Last, der reale Zwei-Geräte-WLAN-Test und
die globale exponentielle Gruppen-Kandidatenerzeugung mit erreichbaren Zielen.
Die kompakte Android-WLAN-Auswahl und KI-Debug umgehen diese globale Erzeugung;
Bot-/Legacy-Aufrufer sind damit nicht allgemein gelöst. Das Gesamtziel bleibt
aktiv und wird durch diesen erfolgreichen 89er-Funktionslauf nicht als
abgeschlossen erklärt.


## Emissionsdiagramm: Profil und Rasterprüfung des verbleibenden Aufwands

Der vorherige vollständige 89er-Lauf war nachweislicher Fortschritt:
Funktionstests und aktuelle Bildmessungen sind vorhanden, und der nächste
Engpass ist anhand dieser Messungen eingegrenzt. Das physische SM-X920 bleibt
verbunden und autorisiert. Die aktuellen Arbeiten verwenden weiter nur die
isolierte, nicht debuggable `.uitest`-Installation.

Die zunächst zusätzlich geprüfte Sichtbereichsprüfung der Säulen bewahrt zwar
das Raster, verbessert diesen Lastfall aber nicht: p95 bleibt bei rund
16,7 ms. Sie wurde wieder entfernt. Auch die versuchsweise Zusammenfassung
waagerechter Teilstücke des dichten Linienpfads wurde entfernt: Ein echter
Rastervergleich deckt bei rückwärts laufenden gepunkteten Linien eine
veränderte Punktverteilung auf. Die Linienzeichnung bleibt unverändert.
Die entsprechenden Tests prüfen nun gerade diese Darstellungsdetails.

Das optionale bestehende `mitUiThreadProfil` sammelt während der tatsächlichen
horizontalen Geste 619 Stichproben. Darunter finden sich 27 Proben mit
Unterlistenverwaltung sowie erhebliche Arbeit in `LineCartesianLayer.Line.draw`
und dessen nativem `drawPath`. Solche Profilaufnahmen verändern die Laufzeit;
ihre Bildzeiten dienen nicht als unverfälschte Performancewerte.
Die Profile liegen in `/tmp/zentralbank-emissionen-ui-profil.txt` und
`/tmp/zentralbank-einzelsaeulen-ui-profil.txt`.

Der frühere gleichbreite Layer heißt nun `EmissionsSaeulenLayer` und ist
explizit auf das bestehende Modell mit einer Säule je Emissionsserie begrenzt.
Diese Eigenschaft prüft er einmal je Modellinstanz. Er behält die direkte
Breitenberechnung und zeichnet die Einzelserien ohne die sonst wiederholte
Teilbereichssuche, Triple-Ergebnisse, Unterlisten und deren Iteratoren. Die
Höhen-/Positionsberechnung, negative Werte, Farbzuordnung, Markerziele und
Deckkraft bleiben erhalten. Es gibt weiterhin 20.000 einzelne Datenbalken.
In 620 Vergleichsproben findet sich keine Unterlistenverwaltung mehr;
Linienzeichnung und Achsenbeschriftung bleiben messbare Aufwandsschwerpunkte.
Stichprobenzahlen sind keine exakten CPU-Zeitanteile oder Allokationszähler.

Der neue `GleichbreiteSaeulenRenderTest` vergleicht den vollständigen Rasterinhalt
pixelgenau mit dem unveränderten Vico-Layer: acht Kombinationen aus LTR/RTL,
Zoom und Anfang/Ende des Scrollbereichs, 96 Einzelserien, drei Farben, normale
und gepunktete Säulen, positive/negative Werte und 7,5-dp-Breite. Zusätzlich
vergleicht er die tatsächlich erzeugten Marker mit Werten, Positionen und
Farben. Ein weiterer Interpolationstest vergleicht bei 20.000 Punkten normale
und gepunktete waagerechte Abschnitte in beiden Richtungen und drei
Ausschnitten gegen den bisherigen Sharp-Pfad. Der bestehende Test erhält
weiterhin alle alternierenden Stützpunkte und die gezoomte Kurve.

Neun gezielte native Prüfungen bestehen einschließlich dieser Raster-/Marker-
Referenzen, Emissionsdiagramm, Bilanzdiagramm mit 10.000 Runden und der großen
Wirtschaftsansichten (`/tmp/zentralbank-einzelsaeulen-native.log`, 29,57 s).
Die erste normale Emissionsmessung ergibt p95 15,74 ms und maximal 21,71 ms
bei 154 Bildern, alle oberhalb des 8,33-ms-Budgets. Gegenüber den früheren
16,8–19,9 ms ist das nur eine kleine Verbesserung mit weiterhin offenen
Streuungsfragen, kein Nachweis gleichmäßiger 120 Hz.

273 Android-Unit-Tests, Architekturprüfung und beide APK-Builds bestehen
(`/tmp/zentralbank-einzelsaeulen-build2.log`, 28 s). Die übrigen unveränderten
Modulsuiten ergeben zusammen weiter 584 erfolgreiche JVM-/Server-Tests.
Die vollständige native Matrix umfasst jetzt 91 Tests; ihr Kontrolllauf wurde
in `/tmp/zentralbank-einzelsaeulen-gesamt.log` gestartet.


### Direkter Layervergleich verwirft die Einzelsäulen-Sonderbehandlung

Der 91er-Gesamtlauf mit der versuchten Sonderbehandlung besteht zwar vollständig
(`/tmp/zentralbank-einzelsaeulen-gesamt.log`, 254,442 s). Die reale
Emissionsmessung schwankt jedoch auf p95 21,40 ms und maximal 36,20 ms.
Der anschließend ergänzte direkte Vergleich ohne Achsen und Linien widerlegt
einen relevanten Geschwindigkeitsvorteil dieser Sonderbehandlung: Bei 20.000
hohen, gepunkteten Säulen liegen beide Varianten in zwei alternierenden
Messpaaren bei etwa 135–145 ms reiner Layer-Zeichenzeit. Die Sonderbehandlung
wurde deshalb wieder entfernt. Der endgültige Layer überschreibt weiterhin
nur die bewährte konstante Säulenbreitensumme; sämtliche Zeichen- und
Markerlogik stammt wieder unverändert aus Vico.

Die Messhülle muss von `ColumnCartesianLayer` erben, weil Vico generische
`CartesianLayer`-Delegaten trotz des Interfaces ablehnt. Der korrigierte Test
reicht Dimensionen, Wertebereiche und Marker an den jeweiligen tatsächlichen
Layer durch und misst ausschließlich dessen `draw`-Aufruf. Die Referenz
enthält bereits die direkte Breitenberechnung und vergleicht dadurch nicht
nochmals mit dem zuvor beseitigten quadratischen Engpass.

### Begrenzter Cache für unveränderte gepunktete Säulenformen

Bei den hohen Säulen erzeugt Vicos `DashedShape` bei jedem Aufruf einen neuen
Umriss und sämtliche einzelnen Kreise. Die Emissionsdarstellung verwendet
jetzt `DiagrammFormCache`, einen gemeinsamen LRU-Cache mit höchstens 64
Umrissen für alle Farben. Schlüssel sind Größe, Schreibrichtung, Pixeldichte
und Schriftmaßstab. Der bestehende Vico-Code kopiert den unveränderten Umriss
in seinen Zeichenpfad; Farben, Datenwerte, Marker und Punktabstände bleiben
unverändert. Andere Aufrufer des allgemeinen Säulenanbieters verwenden den
bisherigen Anbieter ohne Cache. Keine globale oder spielübergreifende
Speicherung entsteht.

Der direkte reale Zeichenvergleich im selben Prozess liefert nach dieser
Änderung:

| Durchlauf | Referenz/Cache | Zeichenaufrufe | Median ms | p95 ms |
| --- | --- | ---: | ---: | ---: |
| 0 | Referenz | 15 | 135,30 | 140,84 |
| 1 | Cache | 66 | 14,21 | 16,12 |
| 2 | Referenz | 13 | 137,59 | 140,33 |
| 3 | Cache | 69 | 14,40 | 19,36 |

Das ist eine ungefähr neunfache Beschleunigung des isolierten Layer-Aufrufs
in diesem Lastfall, keine neunfache Beschleunigung einer gesamten Ansicht.
Beide Varianten bekommen identische 20.000 Säulen, dieselben positiven und
negativen Höhen, Farben, Zoom-/Scrollzustände und Echtzeitgesten. Die geringe
Bildzahl der Referenz entsteht durch deren lange Zeichenaufrufe; es werden
keine künstlichen Bilder hinzugezählt. Die vollständige Emissionsansicht mit
Leitzinslinie erreicht im selben Lauf weiterhin p95 22,90 ms; die lange
gepunktete Linie bleibt ein Aufwandsschwerpunkt.

Der neue native Cachetest prüft 1.000 Wiederverwendungen mit nur einer
Berechnung, die LRU-Verdrängung bei einem Testlimit von drei Umrissen,
verschiedene Größen und Ausrichtungen, Dichten und Schriftmaßstäbe sowie die
unveränderten vollständigen Pfade nach Verdrängung. Raster- und Markerreferenz
bestehen ebenfalls vollständig. Insgesamt bestehen neun gezielte native Tests
(`/tmp/zentralbank-formcache-native.log`, 26,364 s), 273 Android-Unit-Tests,
Architekturprüfung und beide APK-Builds (`/tmp/zentralbank-formcache-build.log`,
62 s). Alle übrigen unveränderten Modulsuiten ergeben weiterhin insgesamt
584 erfolgreiche JVM-/Server-Tests.

Ein zweiter tatsächlicher Emissions-UI-Fall verwendet nun 20.000 durchgehend
positiv verzinste Anleihen. Der alte Fall mit konstantem Kupon von zwei Mark
hat für die meisten großen Nennwerte gerundet null Prozent und fordert damit
nur wenige hohe Punkt-Säulen. Beide Fälle prüfen alle 20.000 Datenbalken,
10.002 Leitzinswerte, tatsächlichen Zoom und Scrollen sowie den Erhalt der
Ansicht beim Zeitpunktwechsel. Der neue Gesamtlauf umfasst 94 Tests und liegt
in `/tmp/zentralbank-formcache-gesamt.log`.


### Abschließender Formcache-Gesamtlauf: 94/94 erfolgreich

`/tmp/zentralbank-formcache-gesamt.log` endet mit `OK (94 tests)` nach
266,477 s. Alle 94 Prüfungen melden einen erfolgreichen Abschluss; keine
Prüfung ist fehlgeschlagen oder übersprungen. Der Formcache, seine
Schlüssel-/Verdrängungsprüfung, der Vergleich der Raster und Marker, die
zusätzliche Prüfung gepunkteter Linien und beide realen 20.000-Emissionen-
Ansichten sind damit im vollständigen aktuellen Gerätelauf enthalten.
Die 584 JVM-/Server-Tests und die Architekturprüfung bleiben erfolgreich.

Im vollständigen Prozess 28926 bestätigt sich der direkte CPU-Vergleich:

| Durchlauf | Referenz/Cache | Zeichenaufrufe | Median ms | p95 ms |
| --- | --- | ---: | ---: | ---: |
| 0 | Referenz | 13 | 142,13 | 143,90 |
| 1 | Cache | 65 | 15,49 | 18,69 |
| 2 | Referenz | 11 | 171,62 | 174,72 |
| 3 | Cache | 64 | 18,23 | 20,90 |

Für die tatsächliche Emissionsansicht ergeben sich unabhängig davon:

| Datenfall | Bilder | p95 ms | Max ms |
| --- | ---: | ---: | ---: |
| 20.000 Emissionen mit konstant zwei Mark Kupon | 152 | 17,16 | 23,98 |
| 20.000 positiv verzinste Emissionen | 152 | 17,82 | 24,47 |

Alle diese Bilder liegen weiterhin oberhalb des 8,33-ms-Budgets. Die
gepunktete Leitzinslinie mit 10.002 Werten bleibt ein gemessener
Aufwandsschwerpunkt. Der Cache ist deshalb eine belegte Verbesserung des
schweren Säulenfalls, keine abschließende Lösung der gesamten Darstellung.
Das native 3D-Szenario besteht ebenfalls, mit 59,8 Bildern/s in Ruhe und
80,9 beim Verschieben in diesem Lauf. Die bekannten Schwankungen werden nicht
der ausschließlich die Emissionssäulen betreffenden Änderung zugeschrieben.

Der fortlaufende Mitschnitt liegt in
`/tmp/zentralbank-einzelsaeulen-bildzeiten.log`; diese Datei enthält mehrere
Prozesse und auch ausdrücklich markierte Profilaufnahmen. Für die obigen
abschließenden Zahlen wurde ausschließlich Prozess 28926 ohne aktivierten
Stichprobenprofiler ausgewertet.

Der endgültige Produktstand enthält weder die verworfene Sichtbereichsprüfung
noch die waagerechte Pfadvereinfachung noch die Einzelsäulen-Sonderzeichnung.
Er enthält die ursprüngliche konstante Breitenberechnung und den begrenzten
Umrisscache. Das Gesamtziel bleibt aktiv: lange gepunktete Linien,
Diagrammwechsel, der Zwei-Geräte-WLAN-Nachweis und die globale exponentielle
Gruppen-Kandidatenerzeugung sind weiterhin offen.


## Treibstoffgrenzen vor der globalen Bewegungs-Teilmengenbildung

Der vorherige 94er-Gerätelauf mit dem Formcache ist nachweislicher Fortschritt.
Die anschließende Quellenprüfung bestätigt für gepunktete Linien, dass Vico
auch den nicht sichtbaren Linienanfang verarbeitet, um die Punktphase beim
Scrollen zu erhalten. An der Linienzeichnung wurde in diesem Abschnitt nichts
geändert. Daneben bleibt der globale Truppen-Kandidatenaufbau ein erheblicher
Engpass, insbesondere für den tatsächlichen Bot-Koordinator.

Ein begrenzter Vorher-Test mit zwölf Schiffen und null Schweröl erzeugt
8.166 Gruppenkandidaten und 24 Einzelkandidaten, obwohl keine Bewegung
bezahlbar ist (`/tmp/zentralbank-treibstoff-vorher.log`, 46,26 ms im gezielten
JVM-Lauf). Bei sehr großen Stapeln wächst dieser unnötige Raum exponentiell.
Der neue Aufbau überspringt eigene Einheiten ohne ihren Bewegungsrohstoff.
Für Gruppen werden außerdem nicht befahrbare Ziele entfernt und die exakt
bezahlbare Größe aus der bestehenden Kostenformel abgeleitet:

`gruppenKosten = n * grundkosten - (n - 1) = n * (grundkosten - 1) + 1`.

Für Grundkosten größer als eins ist daher höchstens
`(vorrat - 1) / (grundkosten - 1)` bezahlbar. Grundkosten eins erlauben bei
einem Rohstoff weiterhin jede Gruppengröße. Die Grundkosten kommen aus
derselben nun domain-intern zugänglichen Funktion des Kartenregelwerks;
Schienen, zerstörte Schienen und Gebirge werden nicht durch eine zweite
Kostenformel nachgebildet. Die übrigen Regeln prüft weiterhin die Engine.

Die Teilmengen werden nur bis zur größten bezahlbaren Größe eines Zieles
gebildet. Eine iterative Kombinationserzeugung ersetzt den rekursiven
Durchlauf aller Ein-/Ausschlusskombinationen; die abschließende Sortierung
nach Größe und IDs bleibt erhalten. Pro Ziel werden zu große Gruppen bereits
vor der Engine-Prüfung ausgespart. Es gibt keine künstliche Obergrenze und
keine Änderung der Bot-Bewertung oder Entscheidungsfunktion. Die öffentliche
Vorfilterfunktion sieht dadurch weniger ohnehin unbezahlbare Kandidaten; die
erlaubten Aktionen bleiben gleich.

Vier neue Domain-Prüfungen belegen:

- Zwölf Schiffe ohne Treibstoff erzeugen nun null Bewegungs-Kandidaten.
- Der vollständige globale Aktionsaufruf mit 20.000 treibstofflosen Schiffen
  erhält exakt dieselben übrigen erlaubten Aktionen wie der Zustand ohne
  diese unbeweglichen Einheiten. Beide typisierten Bewegungsauswahlen sind
  leer; Ursprungszustand und Vorrat bleiben unverändert.
- Eine unabhängige vollständige Bitmasken-Referenz prüft alle Teilgruppen
  von fünf Einheiten durch die echte Engine: beide Typen, Ebene/Gebirge,
  Küsten/Wasserlücken, keine/intakte/zerstörte Schiene und neun Vorräte
  einschließlich null, eins, Grenzwerten und `Int.MAX_VALUE`. Alle 108
  Kombinationen liefern dieselben erlaubten Aktionen. Große Gruppen für
  nur einen Rohstoff bleiben ausdrücklich enthalten.
- 4.096 Panzer im Gebirge mit acht Diesel erzeugen keine Gruppenteilmenge;
  eine einzelne Bewegung ist mit fünf Diesel weiterhin tatsächlich erlaubt.

Die bisherigen Geometrie-Kandidatentests verwenden nun genügend Treibstoff,
um unabhängig von der neuen Vorprüfung weiter sämtliche lokalen Ziele zu
prüfen. Der reine Wasserstapel hat ebenfalls einen Rohstoff, damit sein
leerer Kandidatenraum weiterhin die fehlenden Geländeziele prüft.

Ein Anwendungstest führt den tatsächlichen Bot-Koordinator mit 20.000
Schiffen ohne Schweröl bis zur Übergabe an den Menschen aus, jeweils mit der
Standardstrategie und einer angepassten Entscheidungsfunktion. Beide erhalten
keine Bewegungsaktion und beenden die Phase korrekt, ohne zu pausieren;
Truppen und Ursprungszustand bleiben erhalten. Die kalte Standardvariante
benötigt im Gesamtlauf rund 87,3 ms, die nachfolgende angepasste Variante
6,6 ms. Dieser Unterschied ist kein Geschwindigkeitsvergleich der Strategien.

Im vollständigen JVM-Lauf liegen der zwölf-Schiffe-Kandidatenaufbau bei
0,27 ms, der gesamte Aktionsaufruf mit 20.000 Schiffen bei 1,37 ms und die
4.096-Panzer-Gruppenabfrage bei 0,51 ms. Aufwärmung beeinflusst diese Zahlen;
die erhaltenen Aktionen und entfallenen Kandidaten sind die belastbareren
Arbeitsmengennachweise. Die Gesamtprüfung besteht mit **589** Tests ohne
Fehler oder übersprungene Tests: Domain 247, Anwendung 50, Netzwerkadapter 12,
JSON-Protokoll 2, Server 5, Android-App 273. Architekturprüfung, App- und
Test-APK-Build bestehen (`/tmp/zentralbank-treibstoff-gesamt-build.log`, 59 s).

Ein aktueller vollständiger 94er-Gerätelauf mit dieser Domain-Version wurde
in `/tmp/zentralbank-treibstoff-native-gesamt.log` gestartet. Bildberichte
werden fortlaufend in `/tmp/zentralbank-treibstoff-native-bildzeiten.log`
gesichert. Die reguläre Spielinstallation bleibt unberührt.

Die globale exponentielle Erzeugung ist ausdrücklich noch nicht allgemein
gelöst: Wenn große Gruppen tatsächlich bezahlbar sind, insbesondere Konvois
bei Grundkosten eins, bleibt ihr vollständiger Aktionsraum exponentiell.
Die konkrete Android-/WLAN-Truppenauswahl vermeidet diesen Raum bereits;
Bot-/Legacy-Aufrufer bleiben im bezahlbaren Fall weiter zu optimieren.
Lange gepunktete Linien, Diagrammwechsel und der Zwei-Geräte-WLAN-Nachweis
bleiben ebenfalls offen. Das Gesamtziel bleibt aktiv.


### Abschließender Treibstoff-Gerätelauf: 94/94 erfolgreich

`/tmp/zentralbank-treibstoff-native-gesamt.log` endet mit `OK (94 tests)` nach
257,271 s. Alle 94 Prüfungen melden einen erfolgreichen Abschluss; keine
Prüfung ist fehlgeschlagen oder übersprungen. Dieser vollständige Lauf enthält
die neue Domain-Version in der isolierten, nicht debuggbaren Test-App.
Die reguläre Installation wurde nicht ersetzt. Der fortlaufende Bildbericht
liegt in `/tmp/zentralbank-treibstoff-native-bildzeiten.log`.

Damit bestehen im aktuellen Stand 94 native Prüfungen, 589 JVM-/Server-Tests,
Architekturprüfung und beide APK-Builds. Es wird keine native Bildzeitquote aus
den JVM-Kandidatenzeiten abgeleitet. Die Änderung beseitigt nachgewiesene
unmögliche Kandidaten und lässt den tatsächlichen Bot mit 20.000 unbeweglichen
Schiffen korrekt fortfahren; sie ist kein allgemeiner Nachweis für große
bezahlbare Gruppensuchen oder sämtliche Bildzeiten. Das Gesamtziel bleibt
weiter aktiv.


## Blockierte Ziele vor der globalen Bewegungs-Teilmengenbildung

Der vorherige Treibstoff-Abschnitt ist nachgewiesener Fortschritt: 94 native
und 589 JVM-/Server-Tests bestehen. Der nächste begrenzte Vorher-Fall enthält
zwölf Schiffe mit einem Schweröl. Der einzige befahrbare Nachbar im bisherigen
globalen Kandidatenraum ist durch eine fremde Einheit ohne Krieg blockiert.
Trotzdem erzeugt der bisherige Aufbau 4.083 Gruppenkandidaten und 24
Einzelkandidaten (`/tmp/zentralbank-blockierte-ziele-vorher.log`, 35,54 ms im
gezielten JVM-Lauf). Bei großen solchen Stapeln bleibt dieser unnötige Aufbau
exponentiell, obwohl keine der Bewegungen zulässig ist.

Das Kartenregelwerk stellt seine bestehenden drei Zielprüfungen jetzt in einer
gemeinsamen domain-internen Funktion bereit: Befahrbarkeit, fremde
Handelslinien, gegnerische Einheiten. Die tatsächliche Bewegungsanwendung ruft
dieselben Prüfungen in derselben Reihenfolge auf. Der Kandidatenaufbau nutzt
diese Funktion ebenfalls, einmal je Typ/Startkante innerhalb desselben
Zustands und Spielers. Er verwirft blockierte Einzelziele und Gruppenziele vor
der Teilmengenbildung. Die endgültige Engine-Prüfung, Treibstoffgrenzen und
alle übrigen erlaubten Aktionen bleiben erhalten. Keine pauschale Gruppen-
Obergrenze und keine Änderung der Bot-Entscheidungsfunktion wird eingeführt.

`KartenBelegung.kriegseinheitenNachPosition` ist ein verzögert aufgebauter
Positionsindex. Die Zielprüfung sucht dadurch nur die Einheiten der konkreten
Kante, statt für jedes Ziel die gesamte Truppenliste zu durchsuchen. Die Listen
innerhalb des Index erhalten die bisherige Quellenreihenfolge, damit mehrere
Gegner weiterhin in derselben Reihenfolge geprüft werden. Wie die vorhandenen
Positions-/ID-Indizes gehört er zur unveränderlichen Belegung und wird bei
einer neuen Belegung neu aufgebaut. Zielergebnisse hängen dagegen zusätzlich
von Spieler und Konflikten ab und werden nur lokal pro Aktionsabfrage geteilt.

Die Invariantenprüfung eines leeren Kandidatenraums entfällt ebenfalls: Wenn
keine Kandidaten vorhanden sind, ist das Ergebnis wie bisher eine leere Liste.
Abbruchausnahmen werden in der vorgezogenen Zielprüfung ausdrücklich
weitergereicht und nicht als blockiertes Ziel behandelt.

Fünf neue Domain-Prüfungen belegen:

- Die zwölf blockierten Schiffe erzeugen nun keine Einzel- oder Gruppenziele.
- 20.000 vollständig blockierte Schiffe mit Treibstoff behalten exakt die
  übrigen erlaubten Aktionen. Die Gruppenabfrage bleibt leer; Truppen und
  Originalzustand bleiben erhalten.
- Eine unabhängige Bitmaskenerzeugung prüft sämtliche nichtleeren Teilgruppen
  von fünf Einheiten durch die echte Engine. Sie enthält Frieden, Krieg,
  Waffenstillstand, gegnerische Einheiten eines anderen Typs, eine tatsächlich
  fremdkontrollierte Handelslinie und neue Belegungen ohne Blockierer.
  Zusätzliche konkrete Erwartungen prüfen, wann Bewegungen fehlen und wann
  sie zurückkehren. Wiederholte alte Zustände prüfen die Cache-Grenzen.
- 3.000 verteilte Panzer ergeben dieselben 6.914 Einzelziele wie eine direkte
  geometrische und besitzerbezogene Referenz. Der erste Aufruf liest die
  instrumentierte Truppenquelle 9.000-mal, der wiederholte 6.000-mal. Die
  Zugriffe bleiben damit linear und werden nicht pro Ziel vollständig
  wiederholt.
- Eine gezielt erst während des Zielindex-Aufbaus ausgelöste
  `CancellationException` erreicht den Aufrufer unverändert.

Die vorhandene Standorte-/Wasser-Geometriereferenz prüft jetzt die tatsächlich
zulässigen Bewegungen ihrer kleinen Referenzzustände gegen die Engine, da
nicht befahrbare Rohkandidaten nicht mehr vor die Vorfilterfunktion gelangen.
Das erhält die Prüfung aller Standorte, Küsten, Wasserlücken und Typen.

Der tatsächliche Bot-Koordinator ist nun zusätzlich mit 20.000 bezahlbaren,
aber blockierten Schiffen geprüft. Standardstrategie und angepasste
Entscheidungsfunktion erhalten keine illegale Bewegung, beenden die Phase
und übergeben korrekt an den Menschen, ohne zu pausieren. Der Gesamtlauf
misst dafür rund 14,5 und 7,9 ms. Unterschiedliche Aufwärmung macht daraus
keinen Vergleich der beiden Strategievarianten. Der gesamte Domain-Aktions-
aufruf mit 20.000 blockierten Schiffen benötigt rund 18,4 ms, der kleine
Kandidatenfall rund 0,35 ms; entfallene Kandidaten und gleiche Ergebnisse
sind belastbarere Nachweise als eine Quote aus diesen JVM-Zeiten.

Die Gesamtprüfung besteht mit **595** Tests ohne Fehler oder übersprungene
Tests: Domain 252, Anwendung 51, Netzwerkadapter 12, JSON-Protokoll 2,
Server 5, Android-App 273. Architekturprüfung und beide APK-Builds bestehen
(`/tmp/zentralbank-blockierte-ziele-gesamt-build.log`, 54 s).
Ein aktueller vollständiger 94er-Gerätelauf wurde in
`/tmp/zentralbank-blockierte-ziele-native-gesamt.log` gestartet; der
fortlaufende Bildbericht liegt in
`/tmp/zentralbank-blockierte-ziele-native-bildzeiten.log`.

Tatsächlich befahrbare und bezahlbare große Gruppenauswahlen bleiben im
globalen Bot-/Legacy-Aktionsraum exponentiell. Die konkrete Android-/WLAN-
Auswahl umgeht diesen Raum bereits. Lange gepunktete Linien,
Diagrammwechsel und der Zwei-Geräte-WLAN-Nachweis bleiben ebenfalls offen;
das Gesamtziel bleibt aktiv.


### Abschließender Zielprüfungs-Gerätelauf: 94/94 erfolgreich

`/tmp/zentralbank-blockierte-ziele-native-gesamt.log` endet mit `OK (94 tests)`
nach 255,306 s. Alle 94 Prüfungen melden erfolgreiche Abschlüsse; keine ist
fehlgeschlagen oder übersprungen. Der Lauf prüft die aktuelle gemeinsame
Zielregel und den Positionsindex in der isolierten, nicht debuggbaren
`.uitest`-App. Die reguläre Installation bleibt unverändert.

Damit bestehen im aktuellen Stand 94 native Prüfungen, 595 JVM-/Server-Tests,
Architekturprüfung sowie App- und Test-APK-Build. Der fortlaufende Bildbericht
liegt in `/tmp/zentralbank-blockierte-ziele-native-bildzeiten.log`.
Der WLAN-Auswahlfall mit 10.000 IDs erfasst in diesem Lauf 91 Bilder bei
p95 6,59 ms und maximal 10,90 ms; das ist eine aktuelle Bildmessung, kein
Beweis einer durch diese Domain-Änderung verursachten Bildzeitverbesserung.

Die neue Prüfung beseitigt nachweislich den unnötigen Aufbau blockierter
Gruppen. Sie löst nicht den exponentiellen Raum tatsächlich zulässiger großer
Gruppen und nicht sämtliche verbleibenden Zeichenzeiten. Das Gesamtziel
bleibt aktiv.


## Friedliche Bewegungen prüfen, ohne jede Zielkarte zu kopieren

Der vorherige Zielprüfungs-Abschnitt ist verifizierter Fortschritt: 94 native
und 595 JVM-/Server-Tests bestehen. Ein weiterer tatsächlicher Engpass liegt
in der Prüfung konkreter Ziele, die Android und WLAN bereits statt des
globalen Gruppenraums verwenden. `StandardSpielEngine.pruefe` führte bisher
für jedes Ziel eine vollständige Anwendung aus und verwarf anschließend den
berechneten Zustand. Im begrenzten Vorher-Test einer Auswahl von 10.000 aus
20.000 Schiffen entstehen sechs identische legale Ziele, aber 240.000 Zugriffe
auf den ursprünglichen Truppenbestand (`/tmp/zentralbank-bewegungspruefung-vorher.log`,
137,91 ms im gezielten JVM-Lauf bei bereits aufgebauten Indizes).

Das Kartenregelwerk trennt jetzt die vorhandene Vorbereitung einer Bewegung
vom Umbau der Truppenliste. Dieselbe Vorbereitung prüft weiterhin Karte und
Spielabschnitt, nichtleere/eindeutige IDs, Existenz und Besitzer, gemeinsamen
Start und Typ, Wegnachbarschaft, die bestehenden Zielregeln sowie exakte
Treibstoffkosten und Rohstoffbuchung. Die tatsächliche Anwendung benutzt
diese Vorbereitung ebenfalls und erstellt anschließend unverändert die neue
Truppenbelegung. Die Rohstoffbuchung arbeitet weiterhin auf einer kleinen
Spieler-/Zustandskopie; der Originalzustand wird nicht verändert.

Eine reine Zulässigkeitsprüfung darf nach vollständig geprüfter,
unveränderlicher Ausgangslage die große Karten-/Truppenlisten-Kopie auslassen,
wenn am Ziel keine fremde Einheit und an keinem seiner Endpunkte ein
Eckgebäude steht. Dann entstehen weder Kampf- noch Belagerungsereignisse.
Es ändern sich nur ein bereits geprüfter nichtnegativer Vorrat und die
bereits geprüften legalen Positionen bekannter, eindeutiger Einheiten.
Alle unveränderten Karten-/Spielerreferenzen behalten ihre Invarianten.
Die Zug-/Phasenfreigabe kommt unverändert aus dem bisherigen Zugregelwerk.

Bei einer fremden Einheit beliebigen Typs oder irgendeinem Eckgebäude bleibt
die vollständige Simulation einschließlich der Ergebnisinvarianten aktiv.
Bestätigte Aktionen verwenden weiterhin immer die vollständige Anwendung;
die Optimierung betrifft ausschließlich die Zulässigkeitsabfrage.
`AktionsMenueAuswertung.legaleBewegungen` verwendet für eine tatsächliche
Standard-Engine außerdem einen gemeinsamen Ausgangsprüfer über alle Ziele.
Angepasste Engine-Implementierungen werden weiterhin für jedes Ziel selbst
befragt. Ein leerer Zielraum erzeugt keinen unnötigen Prüfer.

Vier neue Domain-Tests prüfen unabhängig:

- Die sechs Ergebnisse der großen konkreten Auswahl entsprechen jeweils der
  tatsächlichen vollständigen Anwendung. Bei bereits aufgebauten Indizes
  bleiben 20.000 statt 240.000 Quellzugriffe. Mit frischen ID-/Positionsindizes
  bleiben es 60.000, ebenfalls ohne Gesamtkopie je Ziel. In der aufgewärmten
  vollständigen Domain-Suite liegen die Fälle bei rund 7,29 bzw. 7,82 ms.
  Frische Indizes sind nicht mit einem kalten JVM-Prozess gleichzusetzen;
  der gezielte Nachher-Lauf lag zuvor bei rund 57–63 ms. Die Arbeitsmengen
  sind belastbarere Nachweise als eine Zeitquote über unterschiedliche Läufe.
- Einzel-/Gruppenaktionen erhalten dieselben Erfolge sowie Fehlerklassen und
  Meldungen wie die tatsächliche Anwendung: fehlende/doppelte/leere IDs,
  falscher Besitzer, gemischte Typen, unterschiedliche Startpositionen,
  unbekannte Spielerverweise, fehlende Karte, Runde null, Prozug und fehlender
  Treibstoff. Alle geometrischen Nachbarziele werden geprüft.
- Echte Kampf- und Eckgebäude-Fälle erzeugen weiterhin ihre zusätzlichen
  Ereignisse. Die Zulässigkeitsprüfung hat nach vorbereiteten Indizes exakt
  dieselben Truppenquellenzugriffe wie die vollständige Anwendung; die
  Simulation wird dort nicht übersprungen.
- Eine angepasste Engine, die alle Ziele ablehnt, wird für sämtliche konkreten
  Ziele befragt und bleibt vollständig maßgeblich.

Ursprungszustand, Truppen und Vorräte bleiben nach den Abfragen unverändert.
Die bestehenden Bewegungs-/Kampf- und Replay-Referenzen bestehen weiterhin.
Die Gesamtprüfung besteht mit **599** Tests ohne Fehler oder übersprungene
Tests: Domain 256, Anwendung 51, Netzwerkadapter 12, JSON-Protokoll 2,
Server 5, Android-App 273. Architekturprüfung und beide APK-Builds bestehen
(`/tmp/zentralbank-bewegungspruefung-gesamt-build.log`, 51 s).
Nach Ergänzung der frischen Indizes besteht die gesamte Domain-Suite erneut
(`/tmp/zentralbank-bewegungspruefung-kalt-warm.log`, 8 s); die Produktquellen
sind dadurch nicht nochmals geändert worden.

Der aktuelle native 94er-Kontrolllauf liegt in
`/tmp/zentralbank-bewegungspruefung-native-gesamt.log`, die fortlaufenden
Bildberichte in `/tmp/zentralbank-bewegungspruefung-native-bildzeiten.log`.
Diese JVM-Berechnungszeiten sind kein Nachweis einer nativen Bildzeit oder
eines vollständigen kalten Öffnungsablaufs. Der globale Raum tatsächlich
zulässiger großer Gruppen bleibt exponentiell; lange gepunktete Linien,
Diagrammwechsel und Zwei-Geräte-WLAN bleiben ebenfalls offen. Das Gesamtziel
bleibt aktiv.


### Abschließender Bewegungsprüfungs-Gerätelauf: 94/94 erfolgreich

`/tmp/zentralbank-bewegungspruefung-native-gesamt.log` endet mit `OK (94 tests)`
nach 252,239 s. Alle 94 Prüfungen melden erfolgreiche Abschlüsse; keine ist
fehlgeschlagen oder übersprungen. Der aktuelle Produktstand ist damit auch
vollständig in der isolierten, nicht debuggbaren `.uitest`-App geprüft.
Die reguläre Installation wurde nicht ersetzt.

Im aktuellen Stand bestehen 94 native Prüfungen, 599 JVM-/Server-Tests,
Architekturprüfung sowie App- und Test-APK-Build. Die detaillierten
Berechnungs- und Invariantenreferenzen stehen im vorigen Abschnitt.
Der fortlaufende native Bildbericht liegt in
`/tmp/zentralbank-bewegungspruefung-native-bildzeiten.log`.
Die Verbesserung der Zulässigkeitsabfrage ist durch gleiche Ziele,
Fehlerergebnisse und weniger Quellzugriffe belegt; daraus wird keine
allgemeine native Bildzeitquote abgeleitet. Das Gesamtziel bleibt aktiv.


## Dieselbe konkrete Truppenauswahl einmal je Anfrage vorbereiten

Der vorherige Bewegungsprüfungs-Abschnitt ist verifizierter Fortschritt:
94 native und 599 JVM-/Server-Tests bestehen. Danach wurde die verbleibende
wiederholte Auswahlprüfung untersucht. Für sechs Ziele derselben großen
Auswahl wurden bisher jeweils erneut IDs sortiert, Eindeutigkeit geprüft,
Einheiten nachgeschlagen und gemeinsamer Besitzer, Start und Typ ermittelt.

Das Kartenregelwerk trennt diese bestehende Auswahlprüfung jetzt von der
zielabhängigen Weg-/Treibstoffprüfung. Die tatsächliche Anwendung verwendet
weiterhin beide Teile. Die einmal erstellte eindeutige ID-Menge wird dabei
wiederverwendet, statt sie nach der Prüfung ein weiteres Mal aufzubauen.

Eine konkrete Standard-Engine-Anfrage kopiert und sortiert ihre IDs und bindet
sie an genau ihren unveränderlichen Spielzustand und Spieler. Die Auswahl
wird innerhalb dieser Anfrage verzögert einmal geprüft; auch ein Fehler
gehört nur zu dieser Anfrage. Je Ziel bleiben Phasenfreigabe, Wegnachbarschaft,
Zielregeln und Treibstoffbuchung aktiv. Kampf-/Eckgebäudeziele verwenden
weiterhin die vollständige Anwendung. Angepasste Engine-Implementierungen
werden weiterhin für jedes Ziel selbst befragt. Der allgemeine Prüfer für
beliebige wechselnde Aktionen erhält ausdrücklich keinen Identitätscache
für vom Aufrufer möglicherweise veränderte Aktionslisten.

Der große Referenztest enthält weiterhin 20.000 Schiffe, eine Auswahl von
10.000 IDs und dieselben sechs durch tatsächliche Anwendung bestätigten
Ziele. Er erfasst zusätzlich, wenn die laufende JVM dies unterstützt, die im
aufrufenden Thread allokierten Bytes. Die Messung ist optional und verändert
keine JVM-Einstellung. Im begrenzten Vorher-/Nachher-Vergleich mit frischen
Indizes ergeben sich rund 10.324.496 gegenüber 3.083.248 Bytes. Das misst
kurzlebige Allokationen dieser synchronen JVM-Abfrage, weder behaltenen RAM
noch eine native Android-Speicherspitze. Der erste Fall eines gezielten Laufs
enthält zusätzlich Klassen-/Serialisierungsinitialisierung und eignet sich
nicht als alleiniger Vergleich.

Im vollständigen aufgewärmten Nachher-Lauf ergeben sich:

| Indexzustand | Ziele | Truppenquellenzugriffe | Allokierte Bytes | Zeit ms |
| --- | ---: | ---: | ---: | ---: |
| Bereits aufgebaut | 6 | 20.000 | 2.305.368 | 4,89 |
| Frische Indizes | 6 | 60.000 | 3.401.184 | 5,20 |

Die Werte stammen aus der JVM und belegen keine native Bildzeitquote.
Die Quellzugriffe sind unverändert linear; eingespart werden zusätzlich die
wiederholten Auswahlmengen, ID-Listen, Nachschläge und Sortierungen je Ziel.

Die erweiterte Fehlerreferenz teilt den konkreten Prüfer ebenfalls über
mehrere Ziele und vergleicht alle Erfolge, Fehlerklassen und Meldungen mit
der vollständigen Anwendung. Sie behält falsche Besitzer, doppelte/leere/
fehlende IDs, gemischte Typen und Positionen, unbekannte Spielerverweise,
Phase/Karte/Treibstofffehler sowie die vollständigen Kampf-/Eck-Fälle.
Ein neuer Test verändert die ursprüngliche veränderliche ID-Liste nach dem
Anlegen der Anfrage. Die feste Anfrage prüft weiterhin ihre kopierten IDs.
Eine neue Anfrage mit denselben IDs, aber neuem Ressourcenstand wird dagegen
neu geprüft und lehnt die Bewegung ab. Die alte Anfrage bleibt an ihren
alten unveränderlichen Zustand gebunden. Originalzustand und Eingabeliste
werden durch die Abfragen nicht verändert.

Die Gesamtprüfung besteht mit **600** Tests ohne Fehler oder übersprungene
Tests: Domain 257, Anwendung 51, Netzwerkadapter 12, JSON-Protokoll 2,
Server 5, Android-App 273. Architekturprüfung und beide APK-Builds bestehen
(`/tmp/zentralbank-auswahlvorbereitung-gesamt-build.log`, 51 s).
Der aktuelle native Kontrolllauf endet nach 266,570 s mit `OK (94 tests)`.
Alle 94 Prüfungen melden erfolgreiche Abschlüsse; keine ist fehlgeschlagen
oder übersprungen. Der aktuelle Produktstand ist damit vollständig in der
isolierten, nicht debuggbaren `.uitest`-App geprüft. Die reguläre Installation
wurde nicht ersetzt. Das Ergebnis liegt in
`/tmp/zentralbank-auswahlvorbereitung-native-gesamt.log`; der zugehörige
Bildbericht in `/tmp/zentralbank-auswahlvorbereitung-native-bildzeiten.log`.

Der globale Raum tatsächlich zulässiger großer Gruppen wird hierdurch nicht
kleiner und bleibt exponentiell. Lange gepunktete Linien, Diagrammwechsel und
der Zwei-Geräte-WLAN-Nachweis bleiben ebenfalls offen. Das Gesamtziel bleibt
aktiv.

## Bot pausiert in Runde 0 bei sechs vorgegebenen Wirtschaftsanlagen

Die gemeldete Ausstattung aus Hauptbahnhof, Bahnhof, sechs Schienen sowie
je einem Viehhof, einer Lehmmine, einem Förster, einem Bohrturm, einer
Kohlemine und einer Eisenmine reproduzierte auf der Ressourcen-Regressionskarte
die Meldung „Kein sicherer Fortschritt möglich; Bot pausiert“ bereits vor
dem ersten Bauwerk. Die Startsuche verlangte, dass alle neutralen Anlagen
am eigenen Netz angeschlossen sind. Diese zusätzliche Suchvorgabe ist keine
Runde-0-Spielregel: Neutrale Anlagen dürfen auf anderen gültigen Feldern
platziert werden. Bei weit auseinanderliegenden Vorkommen verwarf der Bot
dadurch auch regelgültige vollständige Aufstellungen.

Der Planer vergleicht weiterhin zuerst sämtliche bisher betrachteten
Aufstellungen mit ausschließlich angeschlossenen Anlagen. Erst wenn dabei
kein vollständiger Aufbau gelingt, untersucht er weitere neutrale Standorte.
Anschlussstärke bleibt das erste Kriterium für die Standortauswahl. Jede
Baufolge wird unverändert mit der vollständigen Engine simuliert;
Standort-, Vorkommens-, Bestands-, Schienen- und Abstandsregeln bleiben aktiv.
Die Bot-Aktionsvorauswahl erlaubt solche Anlagen ebenfalls nur in Runde 0.
Im regulären Spiel bleibt ihre bisherige Anschlussprüfung erhalten.

Der neue Regressionstest führt drei Bots mit genau dieser Ausstattung über
alle 42 Bauaktionen bis zum regulären Spiel. Er prüft jeweils drei Anlagen
aller sechs Typen, sechs Verwaltungsgebäude und 18 Schienen. Eine zweite
Variante pausiert nach sieben Aktionen, speichert und lädt den Zustand,
entfernt den Restbauplan wie bei einem älteren Speicherstand und setzt die
Berechnung fort. Beide Varianten schließen ohne Bot-Pause ab. Die bisherigen
Regressionsfälle mit drei und sieben Bots behalten ihre angeschlossenen
Erträge für Nahrung, Holz und Lehm. Zusätzlich baut der erste Bot auf allen
elf mitgelieferten Kartenvorlagen seine freie Standardausstattung vollständig
und übergibt an den Menschen. Das ist kein Nachweis für beliebig viele
Spieler und Startbauwerke auf jeder kleinen Karte.

Die gezielte Aufbau-/Planungsprüfung besteht in 35 s
(`/tmp/bot-runde-null-kontrolle.log`). Abschließend bestehen alle **603**
JVM-/Server-Tests ohne Fehler oder übersprungene Tests: Domain 257,
Anwendung 54, Netzwerkadapter 12, JSON-Protokoll 2, Server 5 und Android 273.
Architekturprüfung sowie App- und Test-APK-Build bestehen ebenfalls
(`/tmp/bot-runde-null-gesamt-final.log`, 69 s). Der vorherige native 94er-Lauf liegt
vor dieser Korrektur; ein neuer nativer Gesamt- oder Zwei-Geräte-WLAN-Lauf
wurde hierfür nicht ausgeführt.

## Startplanung: dieselbe Bewertung einmal je Sortierkandidat berechnen

Der vorherige Abschnitt dokumentiert verifizierten Fortschritt: Die gemeldete
Runde-0-Pause ist mit der konkreten Ausstattung reproduziert und behoben;
603 JVM-/Server-Tests und die Android-Testbuilds bestanden. Danach wurde
die Rechenlast der tatsächlichen Startsuche mit Java Flight Recorder
untersucht (`/tmp/zentralbank-bot-start-vorher.jfr`). Das Profil zeigt
unter anderem wiederholte Geometrie- und Ertragsberechnung aus den
Sortiervergleichsfunktionen. Die Stichprobenanteile sind kein exakter
Zeitanteil, da tiefe Aufrufstapel teilweise abgeschnitten werden.

Der Startplaner berechnet jetzt die Bewertung jedes Verwaltungsstandorts,
jeder Wirtschaftsaufstellung und jeder verbleibenden Schienenkante einmal
vor dem Sortieren. Das Hauptbahnhof-Einzugsgebiet wird bei der Bewertung
der Verwaltungsrouten ebenfalls einmal bestimmt. Bewertungsformeln,
Kandidaten, Reihenfolge bei Gleichstand, Auswahlgrenzen und vollständige
Engine-Prüfung jeder simulierten Bauaktion bleiben erhalten. Es gibt keinen
neuen Cache über Anfragen oder Spielzustände hinweg.

Vor der Änderung wurden die vollständigen, geordneten Baufolgen für drei
vorgegebene Anlagen, die sechs gemeldeten Anlagen und viele gleichwertige
Standorte als SHA-256-Referenzen erfasst. Der neue Anwendungstest prüft
jede Variante dreimal gegen diese Referenz, führt danach sämtliche
Bauaktionen mit der vollständigen Engine aus, prüft den Spielerwechsel
und unveränderte Eingabezustände. Damit wird nicht nur die erste Aktion
oder die Anzahl der ausgeführten Aktionen verglichen.

Für den kontrollierten Vergleich wurden die ursprünglichen
Vergleichsfunktionen vorübergehend wiederhergestellt und anschließend
derselbe Test mit der optimierten Fassung ausgeführt. Die folgenden Werte
stammen jeweils aus der dritten Wiederholung beider JVM-Läufe:

| Variante | Schritte | Vorher ms | Nachher ms | Vorher allokierte Bytes | Nachher allokierte Bytes |
| --- | ---: | ---: | ---: | ---: | ---: |
| Drei feste Anlagen | 11 | 210,90 | 118,54 | 1.212.708.160 | 542.868.504 |
| Sechs feste Anlagen | 14 | 193,88 | 103,67 | 1.006.540.552 | 415.046.240 |
| Gleichwertige Standorte | 11 | 264,46 | 144,65 | 1.678.339.368 | 796.194.216 |

Das entspricht in diesen Fällen rund 53–59 % weniger im aufrufenden Thread
allokierten Bytes. Erfasst werden kurzlebige JVM-Allokationen, kein
behaltener Speicher und keine native Android-Speicherspitze. Die erste
Wiederholung enthält zusätzliche Initialisierung und wird nicht als
aufgewärmter Vergleich verwendet. Die Messungen stehen in
`/tmp/zentralbank-startplan-sortierung-gepaart-vorher-messung.txt` und
`/tmp/zentralbank-startplan-sortierung-gepaart-nachher-messung.txt`.

Die abschließende Gesamtprüfung besteht mit **604** JVM-/Server-Tests ohne
Fehler oder übersprungene Tests: Domain 257, Anwendung 55, Netzwerkadapter 12,
JSON-Protokoll 2, Server 5 und Android 273. Architekturprüfung sowie App- und
Test-APK-Build bestehen ebenfalls
(`/tmp/zentralbank-startplan-sortierung-gesamt.log`, 51 s).

ADB meldete bei Beginn und am Ende dieser Fortsetzung kein angeschlossenes Gerät.
Ein nativer Bildzeiten- oder Bedienbarkeitsnachweis für diese Änderung
steht daher noch aus. Das Gesamtziel bleibt aktiv; insbesondere sind
der globale Raum tatsächlich legaler Truppengruppen, lange gepunktete
Diagrammlinien und der Zwei-Geräte-WLAN-Nachweis weiterhin offen.

## Einzugsgebiete ohne Kanten-Zwischenobjekte und Rücksuche bestimmen

Die gemeinsame Einzugsgebietsberechnung erzeugte für jedes Randfeld dessen
drei Kanten und bestimmte darüber erneut die jeweils angrenzenden Felder.
Das Ausgangsfeld wurde dabei mehrfach erzeugt und anschließend wieder
ausgefiltert. Diese Arbeit fällt unter anderem bei Anschlussstärken,
Transportwegen, Ertragsauswertung und Bot-Bauplanung an. Das zuvor erfasste
Startplan-Profil zeigt entsprechend Geometrie- und Einzugsgebietsaufrufe.

Die Erweiterung des Einzugsgebiets verwendet jetzt die drei direkten
Kantennachbarn eines Dreiecksfelds. Ihre Reihenfolge entspricht weiterhin
der bisherigen Kantenfolge; das Ergebnis bleibt eine Einfügereihenfolge
erhaltende Menge. Land-/Wasserprüfung, Reichweite und die bisherigen
Ergebnisse für Radius null oder negative Radien bleiben erhalten. Für
extreme Koordinaten wird die ursprüngliche Topologie verwendet, um deren
geprüfte Überlaufbehandlung beizubehalten. Es gibt keinen neuen Zustandscache.

Der neue Domain-Test vergleicht 1.190 Abfragen auf vollständigen und
gelochten Karten, getrennten Dreiecken, einem einzelnen Feld und einer
leeren Karte mit der ursprünglichen Kantensuche. Geprüft wird jeweils die
vollständige geordnete Feldliste, einschließlich Wasserpositionen und
mehrerer Reichweiten. Weitere Referenzen decken stark verschobene Karten,
den Übergang an den Grenzen des direkten Rechenwegs und identische
Fehlerklassen/-meldungen an den Ganzzahlgrenzen ab. Die neun vollständigen
Startplan-Referenzen aus dem vorherigen Abschnitt bleiben ebenfalls exakt
gleich; sämtliche Bauaktionen werden anschließend mit der Engine ausgeführt.

Ein Lasttest verwendet 20.184 Felder und 256 über die Karte verteilte
Eckpositionen mit Radius drei. In jedem Durchlauf werden Referenz und neue
Fassung auf derselben Karte ausgeführt; die Reihenfolge wechselt. Bei den
gezielten, aufgewärmten Messungen ergeben sich:

| Messung | Kantensuche ms | Direkt ms | Kantensuche Bytes | Direkt Bytes |
| --- | ---: | ---: | ---: | ---: |
| Gezielter Lauf, dritte Wiederholung | 7,74 | 1,00 | 16.713.792 | 1.225.512 |
| Erster Gesamtprüflauf, dritte Wiederholung | 4,28 | 0,78 | 17.162.464 | 1.163.240 |

Erfasst werden die Abfragen mit aufgebautem Kartenindex und optional die
im aufrufenden JVM-Thread allokierten Bytes. Dies belegt rund 93 % weniger
kurzlebige Allokationen in diesem Abfrageszenario. Es misst weder den Aufbau
des Kartenindex noch behaltenen Speicher oder native Android-Bildzeiten.
Die Unterschiede zwischen den Läufen zeigen den Einfluss des JVM-Zustands;
es wird daraus keine allgemeine UI-Beschleunigungsquote abgeleitet.

Der gezielte Lauf einschließlich Aufbau- und Planungsregressionen besteht
(`/tmp/zentralbank-einzug-nachher.log`, 15 s). Der erste Gesamtprüflauf
einschließlich Android-Builds besteht ebenfalls
(`/tmp/zentralbank-einzug-gesamt.log`, 55 s).
Mit der endgültigen Grenzkoordinaten-Testfassung bestehen **607**
JVM-/Server-Tests ohne Fehler oder übersprungene Tests: Domain 260,
Anwendung 55, Netzwerkadapter 12, JSON-Protokoll 2, Server 5 und Android 273.
Architekturprüfung und beide Android-APK-Builds bestehen ebenfalls
(`/tmp/zentralbank-einzug-gesamt-final.log`, 9 s).
Die native Nachprüfung bleibt mangels verbundenem Tablet offen. Das
Gesamtziel bleibt aktiv.

## Bot-Handelsantworten im Hintergrund und ohne vollständige Zeilenexpansion

`BotSpielLeiste` erzeugte bisher innerhalb von `remember` auf dem UI-Thread
alle Kombinationen aus offenen Bot-Angeboten und zulässigen menschlichen
Empfängern. Bei 100.000 Sammelangeboten für sechs Menschen entstanden so
600.000 konkrete Antwortobjekte, bevor die Lazy-Liste ihre erste Zeile
darstellen konnte. Änderungen der Spieler oder Angebote lösten diese
Aufbereitung erneut aus.

Die Aufbereitung läuft jetzt auf `Dispatchers.Default`. Ein kompakter
Index speichert einen Block je relevantem Angebot und die kleine gemeinsame
Empfängerliste. Eine konkrete Antwortzeile entsteht erst beim Zugriff auf
ihren Listenplatz; eine binäre Suche ordnet den Platz seinem Angebot zu.
Alle 600.000 logischen Plätze bleiben verfügbar. Reihenfolge, Empfänger,
Filter für abgeschlossene Angebote, Namen und die bestätigten Annahme- und
Ablehnungsaktionen bleiben erhalten.

Der Auftragsschlüssel vergleicht die Referenzen der unveränderlichen
Eingabelisten und -mengen. Das Bestimmen des Schlüssels durchläuft daher
keine große Angebotshistorie. Bei einer neuen Quelle verschwinden die
bisherigen Antworten sofort aus der aktuellen Darstellung; der alte Auftrag
wird abgebrochen. Die neue Darstellung übernimmt ausschließlich ihr eigenes
Ergebnis. Währenddessen bleiben Pause/Fortsetzen und die Statusmeldung
unabhängig von der Angebotsaufbereitung bedienbar. Der tatsächliche native
Bedienbarkeitsnachweis dafür steht noch aus.

Vier neue JVM-Tests prüfen die Übereinstimmung mit der bisherigen
vollständigen Expansion für offene und gezielte Angebote, sämtliche Status,
unbekannte Empfänger, ausgeschiedene Spieler, umgekehrte Spielerreihenfolge,
geänderte Namen und Quellen ohne Bots. 277 gemischte Angebote erzeugen
unterschiedlich große Antwortblöcke; verglichen wird die vollständige
geordnete Ergebnisliste. Der große Fall stellt 600.000 Antwortplätze bereit,
liest die 100.000 Quelldatensätze genau einmal außerhalb des Aufruferthreads
und prüft auch die letzten Listenplätze ohne erneutes Lesen der Quelle.
Ein weiterer Test belegt, dass Schlüsselvergleich und Hashbildung keinen
Angebotsdatensatz lesen. Eine absichtlich blockierte alte Quelle verhindert
keinen neuen Auftrag; nach Abbruch und Freigabe endet die alte Berechnung
mit genau einem Quellzugriff.

Im abschließenden JVM-Lauf benötigt die bisherige Expansion **28.346.032**
allokierte Bytes, der neue Index **5.282.048** Bytes für dieselben 600.000
logischen Zeilen (`/tmp/zentralbank-bot-antworten-messung.txt`). Das sind rund
81 % weniger kurzlebige Allokationen bei der Aufbereitung. Es handelt sich
um optional erfasste Bytes im ausführenden JVM-Thread, nicht um behaltenen
RAM, eine Android-Speicherspitze oder native Bildzeiten.

Ein zusätzlicher nativer Komponententest hält die alte 100.000er-Aufbereitung
gezielt fest, prüft den Pause-Knopf und eine neue, bedienbare Antwort vor
Freigabe der alten Quelle. Anschließend darf das verspätete alte Ergebnis
nicht erscheinen. Die bisherigen nativen Bot-Listenprüfungen warten jetzt
auf das asynchrone Ergebnis, bevor sie bestimmte Listenplätze ansteuern.
Diese Tests sind kompiliert; ADB erkennt weiterhin kein verbundenes Gerät,
deshalb sind sie im aktuellen Stand noch nicht nativ ausgeführt.

Abschließend bestehen **611** JVM-/Server-Tests ohne Fehler oder übersprungene
Tests: Domain 260, Anwendung 55, Netzwerkadapter 12, JSON-Protokoll 2,
Server 5 und Android 277. Architekturprüfung sowie App- und Test-APK-Build
bestehen ebenfalls (`/tmp/zentralbank-bot-antworten-gesamt-final.log`, 18 s).
Die frühere vollständige native Prüfung ist dadurch kein Nachweis für diese
neue UI-Fassung. Das Gesamtziel bleibt aktiv.

## Große Quellen vor der Compose-Schlüsselprüfung im Hintergrund vereinigen

Der gemeinsame Spielbildschirm verwendete die gesamte Kartenbeobachtung,
die erlaubte Aktionsliste und die öffentlichen Spielerdaten als
`remember`-Schlüssel. Strukturelle Gleichheitsvergleiche dieser Werte können
lange gleiche Präfixe einschließlich Kartenfeldern, Einheiten, Aktionen und
Spielerhistorien im Hauptthread durchlaufen. Die asynchrone Modell- und
Aktionsaufbereitung allein vermied diese vorausgehende Arbeit nicht.

Ein Projektor je UI-Sitzung vergleicht nun die letzte Karte und, im lokalen
Adapter, die letzte Aktionsliste bereits im Hintergrund. Inhaltlich gleiche
Werte behalten ihre Referenz. Die WLAN-Projektion behielt gleiche
Aktionslisten bereits bei und vereinigt jetzt zusätzlich gleiche Karten.
Alle übrigen Beobachtungsdaten, einschließlich Namen und Runde, bleiben
aus dem aktuellen Snapshot erhalten. Es werden nur die letzten Quellen
gehalten, keine Historie von Karten oder Aktionen.

Die Compose-Schlüssel vergleichen anschließend diese Referenzen. Für die
Spielerreihenfolge werden lediglich die wenigen Spieler-IDs ausgelesen;
die öffentlichen Spielerhistorien sind kein `remember`-Schlüssel mehr.
Damit bleiben inhaltlich identische Netzwerk-Karten beim vorhandenen
Modell, während eine tatsächlich geänderte Quelle einen neuen Auftrag
auslöst. Reihenfolge und doppelte Aktionsalternativen bleiben erhalten.

Ein neuer JVM-Test verwendet 6.144 Kartenfelder und 10.000 Aktionen. Die
16.144 verfolgten Quellzugriffe beim Inhaltsvergleich erfolgen auf dem
Hintergrundthread. 6.000 anschließende Schlüsselvergleiche/-hashprüfungen
lesen keinen einzigen Listeneintrag
(`/tmp/zentralbank-ui-quellen-messung.txt`). Geprüft werden auch Änderungen
am Listenende, aktuelle Spielerdaten und Runde sowie leere und erneut
geladene Quellen. Ein zusätzlicher Test durchläuft den tatsächlichen
`WlanSpielUiSitzung`-Adapter: Eine neue, inhaltlich gleiche große Karte
behält ihre Referenz über den Zustandsfluss; eine geänderte Kartenbezeichnung
wird hingegen übernommen. Die bestehenden Sitzungs-, Spieler- und
Revisionsprüfungen der WLAN-Projektion bestehen weiterhin.

Der native Vorbereitungs-Test wurde verschärft: Alte und neue Quelle haben
nun jeweils 10.000 Aktionen und einen gleichen Präfix von 9.999 Aktionen.
Die alte Aufbereitung wird festgehalten, während die neue letzte Aktion
bedient wird. Zusätzlich darf kein Zugriff auf die alte Aktionsliste im
Android-Hauptthread stattfinden. Der Test ist kompiliert; seine Ausführung
bleibt ohne angeschlossenes Tablet offen.

Die Gesamtprüfung besteht mit **614** JVM-/Server-Tests ohne Fehler oder
übersprungene Tests: Domain 260, Anwendung 55, Netzwerkadapter 12,
JSON-Protokoll 2, Server 5 und Android 280. Architekturprüfung sowie App-
und Test-APK-Build bestehen ebenfalls
(`/tmp/zentralbank-ui-quellen-gesamt.log`, 31 s). Daraus folgt kein nativer
Bildzeiten-Nachweis. Weitere große Modelllisten als Renderer-Schlüssel,
lange gepunktete Diagrammlinien, tatsächlich legale Truppengruppen und
der Zwei-Geräte-WLAN-Nachweis bleiben zu prüfen. Das Gesamtziel bleibt aktiv.

## StateFlow-Snapshots ohne große Inhaltsvergleiche auf dem Compose-Thread abnehmen

Die Spielnavigation und die WLAN-Ansicht übernahmen große Zustände mit
`collectAsState`. Dabei findet neben der Gleichheitsprüfung des Herausgebers
eine Inhaltskonflation im `StateFlow`-Collector und ein weiterer Vergleich
beim Schreiben des Compose-State statt. Lange gleiche Listenpräfixe können
deshalb trotz vollständig vorbereiteter Daten den Hauptthread beschäftigen.

Die neue Abnahme sammelt den `StateFlow` auf `Dispatchers.Default` und
übergibt unveränderliche Snapshots an einen Compose-State mit
`referentialEqualityPolicy`. Die Gleichheitskonflation des `StateFlow`
bleibt erhalten; sie läuft im Collector jedoch im Hintergrund. Compose
vergleicht beim Übernehmen nur Referenzen. Der Auftragsschlüssel selbst
vergleicht ebenfalls ausschließlich die Quellenreferenz. Beim Wechsel der
Quelle wird der State sofort mit deren aktuellem Wert initialisiert, und
der bisherige Collector wird abgemeldet. Beim Entfernen aus der Composition
endet auch die Abnahme. Es gibt keine zusätzliche Verzögerung, Begrenzung
oder Kopie der Nutzdaten.

Die Abnahme ist an 17 Stellen der Spielnavigation und zwei Stellen der
WLAN-Mehrspieleransicht eingebunden, einschließlich großer Spielzustände,
Rundenhistorien, Arbeitsbereiche und Aktionsmenüs. Gewöhnliche Datenbank-
Flows mit explizitem Anfangswert bleiben bei ihrer bisherigen Abnahme;
die neue Funktion nimmt ausschließlich `StateFlow` entgegen. Der native
Bot-Komponententest verwendet dieselbe Produktions-Abnahme.

Drei neue JVM-Tests verwenden eine tatsächliche Compose-Composition mit
Recomposer, FrameClock, Snapshot-Anwendung und SideEffects. Bei zwanzig
einzeln sichtbaren Updates von Listen mit jeweils 20.000 Einträgen ergibt
sich folgender Zugriffszähler:

| Fassung | Zugriffe auf dem Test-Kompositionsthread | Zugriffe im Hintergrund |
| --- | ---: | ---: |
| Bisherige `collectAsState`-Abnahme | 1.560.000 | 800.000 |
| Neue Abnahme | 0 | 1.560.000 |

Die Eingaben unterscheiden sich jeweils erst am letzten Listeneintrag.
Jeder sichtbare Snapshot muss exakt die veröffentlichte Instanz sein.
Die Messungen stehen in `/tmp/zentralbank-state-abnahme-vorher-messung.txt`
und `/tmp/zentralbank-state-abnahme-nachher-messung.txt`. Es handelt sich um
Zugriffszähler einer JVM-Composition, keine Android-Bildzeiten. Ein lediglich
referenzbasierter Compose-State genügte in der Zwischenprüfung nicht,
weil die Collector-eigene Gleichheitsprüfung weiter im Aufrufer lief.

Der Quellenwechseltest belegte vor der Korrektur außerdem eine erste
Composition mit dem bisherigen Wert der alten Quelle. Nun muss schon die
erste Composition der neuen Quelle deren aktuellen Snapshot zeigen;
verspätete Änderungen der abgemeldeten Quelle dürfen nicht erscheinen.
Ein weiterer Test prüft null als Anfangs- und Endwert sowie einen Burst
von 200 Updates bis zum neuesten Snapshot. Alle Collector-Abmeldungen werden
über die tatsächlichen `subscriptionCount`-Werte kontrolliert.

Die Gesamtprüfung besteht mit **617** JVM-/Server-Tests ohne Fehler oder
übersprungene Tests: Domain 260, Anwendung 55, Netzwerkadapter 12,
JSON-Protokoll 2, Server 5 und Android 283. Architekturprüfung und beide
Android-APK-Builds bestehen (`/tmp/zentralbank-state-abnahme-gesamt.log`, 34 s).
Die abschließende Prüfung einschließlich des angepassten nativen
Bot-Komponententests besteht ebenfalls
(`/tmp/zentralbank-state-abnahme-gesamt-final.log`, 4 s).
ADB erkennt weiterhin kein Gerät; native Bildzeiten und Bedienbarkeit der
geänderten Navigation sind damit noch nicht nachgewiesen. Andere große
Renderer-Vergleiche und gegebenenfalls auf dem Hauptthread veröffentlichte
StateFlow-Inhaltsvergleiche sind hierdurch nicht generell beseitigt.
Das Gesamtziel bleibt aktiv.

## Unveränderte Teile asynchron vorbereiteter 3D-Modelle wiederverwenden

Die Zuordnung einer Kartenbeobachtung erzeugte bei jeder Änderung auch neue
Listen für unverändertes Gelände sowie unveränderte Eck-, Kanten- und
Feldobjekte. Der Renderer konnte deren Werte zwar als gleich erkennen,
musste dafür aber große gleiche Präfixe in seinen Compose-Schlüsseln erneut
vergleichen. Gleichheit nur über Referenzen zu prüfen, ohne vorher die
gleichen Listen zu vereinigen, würde dagegen unnötige Mesh-Neuaufbauten
riskieren.

Die asynchrone Spielbrett-Aufbereitung erhält nun das zuvor angezeigte
Grundmodell. Die Zuordnung berechnet weiterhin alle aktuellen Modellwerte
und vergleicht jede der vier vollständigen Ergebnislisten mit ihrem
Vorgänger. Nur exakt wertgleiche Listen behalten dessen Referenz. Diese
Vergleiche laufen in der bestehenden Worker-Aufbereitung. Der neue
Modellkonstruktor wird unverändert ausgeführt; Feldgrenzen und doppelte
Auflagen werden weiterhin geprüft. Ist danach das vollständige Modell
wertgleich, wird ebenfalls dessen bisherige Referenz zurückgegeben.
Es gibt keine neue globale Cache-Historie und keine ausgelassene
Modellvalidierung.

Drei neue Regressionstests prüfen die Wiederverwendung. Ein Fall mit
6.144 Feldern und 20.000 Truppen bewegt die letzte Einheit auf eine neue
Kante und vergleicht das vollständige Ergebnis mit der bisherigen
Zuordnung ohne Wiederverwendung. Gelände, Eckobjekte und Feldobjekte
behalten ihre Listenreferenz; die Truppen-/Kantendarstellung wird ersetzt.
Alle 20.000 IDs bleiben enthalten, die bewegte ID steht am neuen Ort.
Eine reine Änderung der nicht im Modell dargestellten Kartenmetadaten
liefert anschließend dasselbe Modellobjekt.

Ein Zugriffszähler auf der vorherigen Geländeliste erfasst 18.432 Zugriffe
beim Vergleichen und Validieren auf dem Worker. 4.000 anschließende
Vergleiche der vom Renderer verwendeten Listen lesen keinen einzigen
Geländeeintrag (`/tmp/zentralbank-modell-teilen-messung.txt`). Das ist ein
JVM-Nachweis der Schlüsselgleichheit, kein gemessener GPU-Mesh-Aufbau oder
nativer Bildzeiten-Nachweis. Weitere Varianten vergleichen vollständige
Modelle bei wechselnder Spieler-Farbreihenfolge, Rasteranzeige,
Feld-/Eck-/Kantenmarkern und Routenhervorhebung. Geändertes Gelände darf
seine alte Liste nicht behalten; doppelte Auflagen müssen weiterhin eine
Ausnahme auslösen. Die bisherigen 31 Auswahlmodell-Referenzen bestehen.

Die Gesamtprüfung besteht mit **620** JVM-/Server-Tests ohne Fehler oder
übersprungene Tests: Domain 260, Anwendung 55, Netzwerkadapter 12,
JSON-Protokoll 2, Server 5 und Android 286. Architekturprüfung und beide
Android-APK-Builds bestehen ebenfalls
(`/tmp/zentralbank-modell-teilen-gesamt.log`, 23 s).

ADB erkennt weiterhin kein angeschlossenes Gerät. Die native Kontrolle
bleibt offen. Diese Änderung betrifft die asynchrone Zuordnung der
Kartenbeobachtung im gemeinsamen Spielbildschirm. Der separate Legacy-
Kartenbildschirm erzeugt sein `Spielkarte`-Modell weiterhin im `remember`-
Block, und Auswahlkopien validieren weiterhin ihr vollständiges Modell.
Diese verbleibenden Aufrufe sowie große tatsächlich legale Truppengruppen,
Diagrammlinien und der Zwei-Geräte-WLAN-Nachweis bleiben zu bearbeiten.
Das Gesamtziel bleibt aktiv.

## Lokale Legacy-Karte außerhalb der Komposition vorbereiten

Die lokale Kartenansicht führte ihre vollständige `Spielkarte.zu3DModell`-
Zuordnung bisher im `remember`-Block aus. Damit lagen unter anderem
Handelslinienkontrolle, Anlagen-/Konfliktauswertung, Geländelisten und
Truppenaggregation trotz vorheriger Optimierungen noch im Kompositionsthread.

Diese Ansicht verwendet nun einen abbrechbaren Compose-Producer mit
`Dispatchers.Default`. Sein Schlüssel vergleicht Karten-, Routen- und
Konfliktquellen nach Referenz sowie die wenigen Spieler-IDs und den
ausgewählten Ort. Große Quellvergleiche und die vollständige Zuordnung
finden im Hintergrund statt. Gleiche Eingabeinhalte behalten das vorhandene
Modell ohne erneute Zuordnung. Auch ein neu berechnetes, vollständig
wertgleiches Modell behält seine bisherige Referenz. Es gibt keinen
neuen Cache über mehrere frühere Spielstände.

Während ein tatsächlich neuer Karten-/Konfliktsnapshot vorbereitet wird,
bleibt das bisherige Brett sichtbar. Kameraeingaben bleiben möglich;
Karten-Treffer, Hover-Aufwertungen, Seeweg- und Truppenaktionen sowie
Bau-Bestätigungen und Warenkorb-Buchungen werden bis zum passenden Modell
gesperrt. Reine Änderungen von Auswahlmarkern und Routenhervorhebung
verändern hingegen keine fachlichen Karten-Ziele: Weitere Klicks auf
dieselbe aktuelle Karte bleiben möglich, während die neue Markierung
vorbereitet wird. Damit werden schnelle Folgeauswahlen nicht unnötig
unterdrückt. Initial erscheint eine Vorbereitungsanzeige, bei Fehlern
bleibt das letzte Brett mit gesperrten Kartenaktionen erhalten.

Drei neue JVM-Tests prüfen die vollständige lokale Zuordnung. Auf einer
Karte mit 6.144 Feldern und 20.000 Truppen entsprechen die Daten exakt der
bisherigen synchronen Funktion. Die 6.144 verfolgten Feldzugriffe erfolgen
im Worker; 1.000 zusätzliche Quellen-/Hash-/Aktualitätsprüfungen lesen keine
Felder im Aufrufer (`/tmp/zentralbank-lokale-modellvorbereitung-messung.txt`).
Weitere Varianten prüfen Spieler-Farbreihenfolgen, Feld-/Eck-/Kantenauswahl,
Routen, gleiche neue Snapshots und Metadatenänderungen gegen vollständige
Referenzmodelle. Markierungsänderungen lassen die Kartenaktionen frei,
ein neuer Kartensnapshot oder Modellfehler dagegen nicht.

Ein Test mit tatsächlicher Compose-Composition hält die alte Zuordnung
gezielt im Worker fest. Währenddessen kann die Composition ihren Marker
ändern und zeigt weiterhin das zuvor fertige Modell, dessen Kartenaktionen
für den neuen Snapshot gesperrt sind. Ein frischer Auftrag wird noch vor
Freigabe der alten Quelle fertig. Der Test wartet danach auf die tatsächlich
beendeten und abgebrochenen alten Effect-Jobs des Recomposers; eine feste
Wartezeit allein dient nicht als Abbruchnachweis. Das verspätete alte
Ergebnis darf den frischen Stand nicht ersetzen.

Die Gesamtprüfung besteht mit **623** JVM-/Server-Tests ohne Fehler oder
übersprungene Tests: Domain 260, Anwendung 55, Netzwerkadapter 12,
JSON-Protokoll 2, Server 5 und Android 289. Architekturprüfung sowie App-
und Test-APK-Build bestehen ebenfalls
(`/tmp/zentralbank-lokale-modellvorbereitung-gesamt.log`, 27 s).
ADB meldet weiterhin kein angeschlossenes Gerät. Native Bedienbarkeit,
Bildzeiten, Bau-Dialoge und Gesten der geänderten lokalen Ansicht müssen
deshalb noch auf dem Tablet kontrolliert werden.

Die tatsächlich geänderten lokalen Modelle erzeugen weiterhin neue
Teillisten; deren Renderer-Vergleiche sind damit nicht pauschal beseitigt.
Auch weitere Bauplan-/Kostenprüfungen in der Komposition, Auswahlkopien
anderer Ansichten, lange Diagrammlinien und der Zwei-Geräte-WLAN-Nachweis
bleiben offen. Das Gesamtziel bleibt aktiv.

## Unveränderte Modellteile auch bei lokalen Truppenbewegungen beibehalten

Die lokale Zuordnung kann jetzt wie die Beobachtungszuordnung ein vorheriges
3D-Modell berücksichtigen. Sie berechnet weiterhin alle aktuellen Werte,
einschließlich Handelslinienkontrolle, Anlagen-/Konfliktauswertung und
Truppenaggregation. Erst danach wird jede vollständige Ergebnisliste mit
der entsprechenden bisherigen Liste verglichen. Nur bei vollständiger
Wertgleichheit wird deren Referenz übernommen. Der Modellkonstruktor mit
seinen Grenz- und Doppelbelegungsprüfungen wird weiterhin ausgeführt.

Die lokale Hintergrund-Aufbereitung übergibt dazu ihr bisheriges Modell.
Bei einer Änderung der Kantendarstellung können Gelände, Eckobjekte und
Feldobjekte somit ihre Referenzen behalten. Die bestehenden Renderer-
Schlüssel erkennen solche unveränderten Listen ohne erneuten Durchlauf.
Tatsächlich geänderte Objektinformationen werden weiterhin übernommen;
es wird nicht aus der Aktionsart abgeleitet, welche Modellteile angeblich
unverändert sein müssten. Die Modell-Wiederverwendung bleibt auf das letzte
bereitgestellte Modell begrenzt.

Ein neuer Test verwendet 6.144 Felder und 20.000 Truppen. Die letzte Einheit
wird im neuen Snapshot auf eine andere Kante gesetzt. Das vollständige
Ergebnis entspricht der Zuordnung ohne Wiederverwendung; alle 20.000 IDs
bleiben erhalten und die geänderte ID steht am neuen Ort. Die drei
unveränderten Modelllisten behalten ihre Referenz, die Kantenliste nicht.
Die bisherigen Farb-, Auswahl-, Routen- und Abbruchreferenzen bestehen
weiterhin. Zusätzliche direkte Referenzen decken Rasteranzeige und
Farbreihenfolge mit einem vorherigen Modell ab.

Eine Vergleichsprobe stellt die alte vollständige Geländeliste der
geteilten Fassung gegenüber. Bei jeweils 1.000 Listenvergleichen entstehen
ohne Wiederverwendung **6.144.000** verfolgte Feldzugriffe, mit den
geteilten Listen **0**. Zusammen mit den beiden weiteren unveränderten
Listen werden 3.000 Vergleiche geprüft. Der tatsächliche Vergleich und die
Validierung des neuen Modells verursachen zuvor 18.432 Feldzugriffe im
Worker (`/tmp/zentralbank-lokale-modellteile-messung.txt`). Die Probe misst
Listenvergleiche auf der JVM, keine 1.000 nativen Frames, keine GPU-Neuaufbauten
und keine allgemeine Beschleunigungsquote.

Die Gesamtprüfung besteht mit **624** JVM-/Server-Tests ohne Fehler oder
übersprungene Tests: Domain 260, Anwendung 55, Netzwerkadapter 12,
JSON-Protokoll 2, Server 5 und Android 290. Architekturprüfung und beide
Android-APK-Builds bestehen ebenfalls
(`/tmp/zentralbank-lokale-modellteile-gesamt.log`, 32 s;
`/tmp/zentralbank-lokale-modellteile-gesamt-final.log`, 19 s).
ADB erkennt weiterhin kein angeschlossenes Gerät. Die native Kontrolle
der zuletzt geänderten Navigation, lokalen Kartenansicht und Bot-Leiste
bleibt erforderlich. Insbesondere Auswahlmodell-Kopien, weitere
Bauplan-/Kostenprüfungen, lange Diagrammlinien und der Zwei-Geräte-WLAN-
Nachweis bleiben offen. Das Gesamtziel bleibt aktiv.

## Auswahlmodell-Kopien außerhalb des Kompositionsthreads vorbereiten

Der gemeinsame Spielbildschirm erzeugte seine Auswahlmarkierung bisher
mit `grundmodell.mitKartenAuswahl` innerhalb von `remember`. Obwohl dabei
keine neue Karten-/Regelauswertung stattfindet, führt die Modellkopie ihren
vollständigen Konstruktor aus. Auf 6.144 Feldern verursacht bereits eine
Feldmarkierung 12.288 verfolgte Geländezugriffe für die vorhandene
Grenz- und Doppelbelegungsprüfung im aufrufenden Thread.

Diese Kopie wird jetzt durch einen abbrechbaren Compose-Producer auf
`Dispatchers.Default` vorbereitet. Der Schlüssel prüft die Referenz des
Grundmodells und den ausgewählten Ort, ohne das große Modell zu vergleichen
oder zu hashen. Die Konstruktorvalidierung bleibt vollständig erhalten.
Solange das aktuelle Auswahlmodell noch nicht bereitsteht, wird sofort
das aktuelle unmarkierte Grundmodell angezeigt. Ein Ergebnis wird nur für
genau dieselbe Basisreferenz und denselben Ort übernommen. Beim Löschen
der Auswahl erscheint die aktuelle Basis sofort; ein vorheriges
Auswahlmodell kann keine alte Markierung oder alte Karte einblenden.
Die Aktionsauswahl bleibt unabhängig von dieser kosmetischen Aufbereitung.

Zwei neue JVM-Tests prüfen alle drei Markierungstypen sowie null als Ort
oder Basis. Ihre Daten entsprechen exakt der bisherigen Kopierfunktion;
unveränderte Listen behalten ihre Referenzen. In der großen Zugriffsprobe
fallen gegenüber 12.288 Zugriffen im bisherigen Feldmarkierungs-Aufruf
keine Geländezugriffe im Test-UI-Thread an. Die Worker-Zähler im Bericht
enthalten zusätzlich die vollständigen Referenzvergleiche und sind daher
keine Produktionskosten pro Markierung
(`/tmp/zentralbank-auswahl-vorbereitung-messung.txt`).

Ein Test mit echter Compose-Composition blockiert eine alte Auswahlkopie
gezielt während ihrer Validierung. Eine normale Zustandsänderung der
Composition und eine neue Auswahl bleiben möglich. Der neue Ort wird
bereits vor Freigabe der alten Quelle sichtbar. Danach wartet der Test
auf die tatsächlich abgeschlossenen und abgebrochenen alten Effect-Jobs;
deren Ergebnis darf die neue Auswahl weder ersetzen noch entfernen.
Ein Wechsel des Grundmodells zeigt schon in der ersten Composition die
neue Basis, und das Löschen der Auswahl blendet die Markierung sofort aus.
Während dieses Ablaufs werden keine verfolgten Gelände-Einträge auf dem
Kompositionsthread gelesen. Die bisherigen 31 Auswahlmodell-Referenzen
mit 20.000 Truppen bestehen weiterhin.

Die Gesamtprüfung besteht mit **626** JVM-/Server-Tests ohne Fehler oder
übersprungene Tests: Domain 260, Anwendung 55, Netzwerkadapter 12,
JSON-Protokoll 2, Server 5 und Android 292. Architekturprüfung und beide
Android-APK-Builds bestehen ebenfalls
(`/tmp/zentralbank-auswahl-vorbereitung-gesamt.log`, 35 s).
ADB erkennt weiterhin kein Gerät. Die Zugriffs- und Compositionstests
belegen deshalb noch keine nativen Bildzeiten oder tatsächlichen
Touch-Gesten. Bauplan-/Kostenprüfungen, weitere Renderer-Arbeit, lange
Diagrammlinien und der Zwei-Geräte-WLAN-Nachweis bleiben offen.
Das Gesamtziel bleibt aktiv.


### Bauplan-Vorschau, Lager- und Finanzierungsprüfung im Hintergrund

Die drei dauerhaften Bauplanprüfungen im lokalen `KartenSpielBildschirm`
laufen für nichtleere Pläne gemeinsam auf `Dispatchers.Default`. Die
Vorschau ergänzt fehlende Rohstoffe weiterhin pro Bauschritt; Lager- und
Finanzierungsprüfung wenden unverändert dieselben Regelereignisse in
Auftragsreihenfolge an. Kosten und Fehlmengen gehören zum selben geprüften
Quellzustand. Leere Pläne stehen ohne Regelschritte sofort bereit.

Während einer neuen Prüfung bleibt die bisherige Vorschau sichtbar.
Karteneingaben und Buchungsaktionen werden erst für die passende aktuelle
Quelle freigegeben. Der Warenkorb zeigt währenddessen „Bauplan wird
geprüft …“ statt überholter Gesamtkosten. Die Compose-Schlüssel vergleichen
Spielzustand und Auftragsliste ausschließlich nach Referenz, ohne große
Karten- oder Truppenlisten auf dem Kompositionsthread zu durchlaufen.
Ein Quellenwechsel bricht die alte Prüfung zwischen den Regelschritten ab;
ein bereits laufender einzelner Regelschritt wird dabei nicht unterbrochen.

Drei neue Tests vergleichen alle drei Ergebnisse mit unabhängigen
Referenzen des bisherigen Ablaufs, einschließlich leerer Pläne,
Rohstoffmangel, gedeckter Kosten und doppelter ungültiger Bauten. Der große
Fall enthält 100 Bauaufträge und 20.000 Truppen. Die Vorbereitung liest
8.000.000 verfolgte Truppeneinträge ausschließlich auf Worker-Threads;
1.000 anschließende Schlüsselvergleiche verursachen keine weiteren
Listenzugriffe. Das ist eine Thread-/Zugriffsprobe, keine native
Bildzeitmessung.

Ein Test mit echter Compose-Composition hält eine alte Prüfung gezielt
fest. Die Composition reagiert weiter auf Zustandsänderungen; ein neuer
Plan wird vor Freigabe des alten fertig. Anschließend werden die tatsächlich
abgebrochenen Effect-Jobs abgewartet und ein verspätetes Überschreiben
ausgeschlossen. Auch Spielerwechsel und die sofortige Rückkehr zum leeren
Plan sind geprüft. Abbruchausnahmen werden nicht als fachlicher Baufehler
verschluckt.

Noch synchron sind einzelne Regelschritte beim Hinzufügen und Aufwerten,
die Abhängigkeitsprüfung beim Entfernen eines Auftrags und Prüfungen in
einzelnen Bestätigungsdialogen. Diese Änderung deckt die drei dauerhaften
Plan-Auswertungen ab, nicht sämtliche Bauinteraktionen.

Die Gesamtprüfung besteht mit **629** JVM-/Server-Tests ohne Fehler oder
übersprungene Tests: Domain 260, Anwendung 55, Netzwerkadapter 12,
JSON-Protokoll 2, Server 5 und Android 295. Architekturprüfung und beide
Android-APK-Builds bestehen ebenfalls
(`/tmp/zentralbank-bauplan-async-gesamt.log`, 37 s).
ADB erkennt weiterhin kein Gerät. Die nativen Lasttests und der Nachweis
flüssiger Bildzeiten stehen deshalb aus. Weitere Bauinteraktionen,
Renderer-Arbeit, lange Diagrammlinien und der Zwei-Geräte-WLAN-Nachweis
bleiben offen. Das Gesamtziel bleibt aktiv.


### Karten-Bestätigungsdialoge ohne Regelprüfung im Kompositionsthread

Im lokalen `KartenSpielBildschirm` werden Ereigniserstellung, Regelprüfung,
Fehlmengen und Finanzierungsprüfung des ausgewählten Kartenwerkzeugs jetzt
auf `Dispatchers.Default` vorbereitet. Auch die Suche nach dem Truppentyp
für den Treibstoffhinweis läuft dort. Die eigentliche Buchung verwendet
weiterhin die bisherigen Callbacks und Regeln.

Die Quelle enthält Spielzustand, Werkzeug, Ziel, Rohstoff, Seeweg-Start,
Seeweg-ID, Truppenstart und gewählte Truppen-IDs. Zustands- und
Truppenlistenvergleiche in Compose verwenden Referenzen. Bei einer
geänderten Quelle liefert der Producer sofort keinen alten Prüfstand
mehr. Der Dialog zeigt „Aktion wird geprüft …“; Bestätigung und Bauknöpfe
bleiben bis zum passenden Ergebnis gesperrt. Abbrechen bleibt verfügbar.
Quellenwechsel und Schließen des Dialogs brechen dessen Effect ab;
Abbruch wird zwischen Ereigniserstellung, Lagerprüfung, Finanzierung und
Hinweisermittlung geprüft. Ein laufender einzelner Regelschritt wird
weiterhin erst an seinem Ende verlassen.

Vier neue JVM-Tests decken Folgendes ab:

- 264 Referenzfälle für sämtliche 33 Kartenwerkzeuge, Runde null und
  reguläres Spiel, leeres und gedecktes Lager sowie vorhandenen Bahnhof
  für Aufwertungen. Ereignisse, Fehlerklasse/-text, Bauteilzuordnung,
  Fehlmengen und Finanzierungsresultat entsprechen dem alten Ablauf.
  Diese Fälle enthalten erlaubte und abgelehnte Aktionen; sie sind kein
  vollständiger Nachweis aller spielbaren Kartenkonstellationen.
- Eine Karte mit 20.000 Truppen: Die Dialogvorbereitung liest 40.000
  verfolgte Truppeneinträge ausschließlich im Worker. 1.000 Schlüssel-
  und Hashvergleiche lesen keine weiteren Einträge. Die unveränderte
  synchrone Referenz liefert dieselben Ereignisse und Fehler.
- Eine Bewegung von 10.000 ausgewählten Schiffen unter 20.000 Einheiten:
  Reihenfolge der IDs, Ziel und Treibstoffhinweis bleiben erhalten.
  Der Ausgangsspielstand wird nicht verändert; die großen gewählten
  ID-Listen werden bei Schlüsselvergleichen nicht durchlaufen.
- Eine echte Compose-Composition mit absichtlich blockierter alter
  Regelprüfung: Andere Zustandsänderungen und ein neuer Prüfstand bleiben
  möglich. Spieler- und Zielwechsel blenden alte Resultate bereits in der
  ersten Composition aus. Nach Freigabe werden die tatsächlichen alten
  Effect-Jobs abgewartet; ein verspätetes Überschreiben ist ausgeschlossen.

Die Testzähler belegen Threadzuordnung und Ergebnisgleichheit; sie messen
keine nativen Bildzeiten. Einzelprüfungen beim Hinzufügen, Aufwerten und
Entfernen von Bauplanaufträgen bleiben noch zu bearbeiten.

Die Gesamtprüfung besteht mit **633** JVM-/Server-Tests ohne Fehler oder
übersprungene Tests: Domain 260, Anwendung 55, Netzwerkadapter 12,
JSON-Protokoll 2, Server 5 und Android 299. Architekturprüfung und beide
Android-APK-Builds bestehen ebenfalls
(`/tmp/zentralbank-dialog-async-gesamt.log`, 30 s).
ADB meldet weiterhin kein angeschlossenes Gerät. Native Dialoggesten und
Bildzeiten sowie der vollständige UI-Abdeckungsnachweis, weitere
Renderer-Arbeit, lange Diagrammlinien und Zwei-Geräte-WLAN bleiben offen.
Das Gesamtziel bleibt aktiv.
