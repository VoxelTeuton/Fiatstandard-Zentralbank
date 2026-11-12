# UI-Lasttests und verbleibende Abdeckung

Stand: 12. November 2026. Das Gesamtziel ist **noch nicht nachgewiesen**.
Ein erfolgreicher Funktionstest oder eine schnelle Datenberechnung belegt keine
flüssige Darstellung einer gesamten Ansicht.

## Reproduzieren

```sh
./gradlew :apps:android:testDebugUnitTest :apps:android:connectedDebugAndroidTest -PuiLasttest=true --offline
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

## Bisherige Nachweise

- SM-X920, Android 16: 31 vorhandene und neue Instrumentierungstests erfolgreich (vollständiger Lauf einschließlich Spielerübersicht, langem Ablaufdialog, Lazy-Markt und Icon-Cache).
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
| Lebensräume / Kartenvorlagen / Editor | Auswahl-/Ablagefunktionstests, 3D-Smoke | Große eigene Bibliothek, größte Karten, Vorschau/Editor und Speichern |
| Spielerübersicht / Saldo / Ablauf | 1.000 Runden / 30.000 Buchungen, Spielerwechsel, 5.700 Ablaufzeilen, letzter Eintrag, Rundenein-/ausklappen, Partner-/Rohstofffilter und gefilterter kumulativer Saldo auf Gerät | Öffnungs-/Bildzeitspitzen, lange Konflikt-/Anleihenverläufe, weitere Schrift-/Displaygrößen und Diagrammgesten |
| Anleihenregister / Ablauf / Emission | 2.000 Anleihen auf Gerät: letzte Karte, Ablaufdialog, Emissionscallback, Laufzeitfilter; Handelsverläufe mit 6.000 Buchungen im Unit-Test | Öffnungszeit weiter reduzieren, reale Emission, Relevanz-/Spielerfilter, Chart-Tabs und Bildzeiten |
| Markt / Preisindex / Warenkorb | 1.000 Runden/30.000 Buchungen auf Gerät; Preis-/Innenbilanz, Mark/Stück, Spielerwahl, Warenkorbdialog und Baukatalog-Callback | Öffnen weiter beschleunigen, tatsächliche Warenkorbänderung/Neuberechnung im UI, Diagrammzoom und wiederholte Bildmessungen |
| Außenhandel / Hafenpreise | 1.000 Runden/30.000 Buchungen auf Gerät; Preis-/Stückwechsel, Hafenwechsel und Preiswahl-Callback | Alle Hafentarife, Handelsausführung, Diagrammzoom und wiederholte Bildmessungen |
| Aktionen / Handel / Finanzierung / Prozug | Fachtests | Große Aktionsräume, alle Dialogpfade, Passwörter, Bestätigen/Abbrechen |
| Event-Arbeitsbereich / Phasenplanung | Gerät: 1.000 Planschritte und Konflikte, 2.000 Alternativen, letzter Schritt bearbeiten/verwerfen; Phasenabschluss bei Konflikten gesperrt | Event-Leiste mit 64 Entwürfen, Einigungen, echte Planübernahme, Bildzeiten und Zustandserhalt bei allen Editoren |
| Laufende Bot-Partie / Pause / Fortsetzen | Bot-Fachtests | Main-Thread-/Bildzeiten während vieler Botaktionen, Speichern/Laden |
| Spielbrett / Bau / Krieg / Kartenplanung | 3D-Smoke- und Modelltests | Maximale Belegung, Kamera-/Auswahlgesten und alle Bau-/Konfliktdialoge |
| WLAN erstellen / beitreten / HUD | Netzwerk-Fachtests | Zwei Geräte/Clients, große Beobachtungen und Pläne, alle HUD-Dialoge |
| Regelwerk / PDF | Gerätefunktionstests für Navigation und Zustandserhalt | Öffnen, Blättern, Zoom und Querverweise unter paralleler Spiellast |
| Persistenz / Wiederaufnahme | Adapter-Unit-Tests | Große gespeicherte Partien über reale UI laden, fortsetzen und speichern |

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
