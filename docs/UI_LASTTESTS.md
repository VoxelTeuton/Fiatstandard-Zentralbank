# UI-Lasttests und verbleibende Abdeckung

Stand: 13. November 2026. Das Gesamtziel ist **noch nicht nachgewiesen**.
Ein erfolgreicher Funktionstest oder eine schnelle Datenberechnung belegt keine
flüssige Darstellung einer gesamten Ansicht.
Die unten beschriebenen neuen Speicheränderungen haben noch keinen abschließenden
59er-Gesamtlauf: Nach dem erfolgreichen neuen Navigationslasttest ist das
physische Tablet nicht mehr über adb erreichbar. Die letzten vollständigen
58er-Nachweise stammen vor diesen Speicheränderungen.
Zusätzlich ist ein neuer WLAN-Schuldenlasttest gebaut, aber noch nicht auf
Android ausgeführt. Er erweitert den zuletzt dokumentierten App-Testumfang
um einen weiteren Test.
Auch die zwei ergänzten WLAN-HUD-Lasttests sind bislang nur gebaut.
Der zusätzliche WLAN-Marktplatztest ist ebenfalls gebaut, aber noch nicht ausgeführt.
Dasselbe gilt für den neuen Außenhandelsbilanz-Gestentest.
Auch die überarbeitete Planungsansicht einschließlich 20.000-Konflikte-Test
hat noch keinen aktuellen Gerätelauf.
Der neue Regelwerk-Blätter-/Zoom-Lasttest ist ebenfalls gebaut, aber noch nicht ausgeführt.
Der ergänzte Bildzeittest für wiederholte Anleihendialog-Eingaben ist ebenfalls noch nicht auf dem Gerät ausgeführt.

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
| WLAN erstellen / beitreten / HUD | Netzwerk-Fachtests; JVM: echter HTTP-Host mit zwei Clients, 50.000 Ereignissen, je 64 privaten UI-Events und privater Planvorschau | Zwei reale Geräte, große Kartenbeobachtungen und Pläne, alle HUD-Dialoge und Bildzeiten |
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
