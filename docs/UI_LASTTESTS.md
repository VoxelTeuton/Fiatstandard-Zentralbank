# UI-Lasttests und verbleibende Abdeckung

Stand: 13. November 2026. Das Gesamtziel ist **noch nicht nachgewiesen**.
Ein erfolgreicher Funktionstest oder eine schnelle Datenberechnung belegt keine
flüssige Darstellung einer gesamten Ansicht.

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

- SM-X920, Android 16: 50 vorhandene und neue Instrumentierungstests erfolgreich (vollständiger Lauf einschließlich großer Kartenbibliothek, Geländeänderungen, 64 Events und tatsächlicher Übernahme von 1.001 Planschritten).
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
