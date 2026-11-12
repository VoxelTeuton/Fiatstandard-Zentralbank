# Lokale Bot-Mitspieler

Stand: 12. November 2026. Regelversion `4.0.0-mk2`.

In der lokalen Android-Spielanlage kann jeder Platz als Mensch oder Bot mit dem
Profil vorsichtig, wirtschaftsorientiert oder aggressiv eingerichtet werden.
Die Einstellung „Nur Bots (Zuschauen)“ erlaubt drei bis sieben Bots ohne
menschliche Spieler. Profile sind weiterhin je Platz wählbar; Pause/Fortsetzen
und Speichern bleiben verfügbar. Ohne Bot bleibt der
bisherige lokale Mehrmenschenmodus erhalten. Netzwerkbots sind nicht Teil dieser Version.

`BotStrategie` in `core/application` bewertet Engine-geprüfte Aktionen;
`BotKoordinator` führt sie seriell über `SpielSitzung` aus. Menschen behalten die
Kennwortbestätigung. Direkte Rohstoffgeschäfte mit Bots werden als Angebote
übermittelt, damit der Bot seinen Teil selbst bewertet. Direkte freiwillige
Finanzierungen zulasten eines Bots werden nicht stellvertretend bestätigt.
Bestehende Anleihenangebote können Bots selbst bewerten und annehmen.
Eine ständig verfügbare Bot-Leiste zeigt Angebote an Menschen mit ihrer Leistung
und Gegenleistung. Menschen bestätigen auch während eines Bot-Zugs selbst.
Bevor ein Bot Insolvenz feststellt, wartet er bei noch ausführbaren Angeboten
an Menschen auf deren Antwort. Diese Wartephase ist gespeichert und erzeugt
keine fiktive wirtschaftliche Rettung.

## Preise und Reserven

Vor dem ersten Marktpreis gilt als private Vorstellung `Geldbestand × Menge /
geeignete Felder`. Nahrung zählt die Vereinigung der Ebenen und Teichfelder,
Holz Wald außerhalb der Teichfelder; Bergbau und Rohöl berücksichtigen die
Standortbedingungen der Kartenversion. Die Zahl ist unabhängig von Belegung und
Besitz. Rezepte rechnen mit exakten Brüchen. Koppelprodukte teilen die
Einsatzkosten nach Ausgabemengen, und erst der Gesamtbetrag wird kaufmännisch
auf Cent gerundet. Ein fehlender oder auf null gerundeter Vorschlag entfällt.

Nach Preisbildung vergleichen Bots Markt, ausführbare andere Angebote,
zugänglichen Import und im aktuellen Prozug ausführbare Verarbeitung. Eine
künftige Produktion erfüllt keine bereits fällige Pflicht. Verkäufe bewahren
aktuelle Pflichten und die Versorgung einer weiteren Runde. Diese Reserven und
fällige Zahlungen haben Vorrang vor freiwilligen Ausgaben.

## Laufzeit und Speicherung

Bots planen auf ihrer eigenen Vorschau. Reaktionen außerhalb des eigenen Zugs
verwenden ausschließlich den verbindlichen Stand. Ein Hintergrundjob führt
Schritte aus; Revision und Fortschritt werden mit der Ausführung synchronisiert. Die aufwendige
Entscheidungsberechnung läuft außerhalb der Sitzungssperre auf einem unveränderlichen
Snapshot ohne Kennworthashes. Pause oder Zustandswechsel während der Berechnung
verwerfen die überholte Entscheidung; unerwartete Strategiefehler pausieren mit Diagnose.
Nach 64 Schritten in derselben Phase wird nur ein legaler Abschluss gewählt;
sonst pausiert der Bot mit Diagnose. Eine technische Pause erzeugt keine Niederlage.

Fortschritt, Pause, Begründung und bereits ausgewählte Aktionen liegen im
reservierten Arbeitsbereich `__bot_laufzeit_v1`; die vorhandenen JSON- und
Room-Adapter speichern ihn mit dem Spielstand. Die Spielersteuerung und das
Profil gehören zum Startzustand. Frühere kompatible Daten ohne diese Angaben
verwenden `MENSCH`. Frühere Engine-Regelversionen werden weiterhin abgewiesen,
damit ihre Ereignisfolge nicht unter geänderten Regeln neu ausgelegt wird.

Die Rettungssuche probiert ausführbare Versorgungs-, Zahlungs-, Produktions-,
Handels- und Bankfinanzierungsschritte. 256 untersuchte Zustände begrenzen den
Aufwand. Wird die Grenze erreicht, ist Insolvenz **nicht bewiesen** und wird
nicht festgestellt. Der Bot kann in einer solchen Lage mit Diagnose pausieren.
Das ist keine zusätzliche Spielregel und keine zugesicherte vollständige
mathematische Lösbarkeit jeder Wirtschaftslage.

## Simulation

`--spieler bot-vorsichtig`, `bot-wirtschaft` und `bot-aggressiv` verwenden dieselbe
Policy. Die bisherigen Baselines bleiben für Vergleich und Trainingsdaten verfügbar.
Läufe mit Entscheidungslimit sind als technisch begrenzt auszuweisen; die
Spielregeln garantieren weder eine Höchstdauer noch einen Sieger jeder Simulation.

Beispiel:

```sh
./gradlew :tools:simulation:run --args="--spiele 2 --seed 42 --max-entscheidungen 100 --spieler bot-wirtschaft --ausgabe build/bot-smoke"
```

## Gesamtplanung für Runde 0 und wirtschaftlicher Ausbau

Der Startplaner bewertet **vollständige Kombinationen** aus dem gesamten noch
zu platzierenden Bestand: Hauptbahnhof, weitere Verwaltungsstandorte, alle
Schienen und alle Wirtschaftsregionen. Auch frei wählbare Wirtschaftsregionen
werden als Kombination betrachtet. Verglichen werden eigener tatsächlicher
Ertrag, Versorgung der gesamten Verwaltung, Aufbauressourcen, verfügbare
Verarbeitungseinsätze und die Erreichbarkeit späterer Kohleproduktion.
Eine einzelne, isoliert günstig wirkende Platzierung genügt nicht.

Die Suche verwendet bis zu zehn Hauptbahnhofkandidaten, sechs Verwaltungsrouten
je Kandidat und einen Strahl aus sechs Wirtschaftsaufstellungen. Pro Anlagentyp
werden bis zu drei angeschlossene Flächen untersucht. Verbindungen dürfen bis
zu sechs neue Schienen umfassen; weitere vorgeschriebene Startschienen werden
in die vollständige Aufstellung aufgenommen. Alle Schritte einer ausgewählten
Kombination werden vorab mit der Engine auf Zustandskopien ausgeführt. Das ist
eine begrenzte Suche, kein Beweis eines global optimalen Aufbaus. Findet sie
keine vollständige, angeschlossene Aufstellung, pausiert der Bot mit Diagnose.

Die gewählte Restfolge liegt in `BotFortschritt.bauPlan` und wird gespeichert.
Der Koordinator prüft jeden nächsten Schritt erneut. Ist er inzwischen ungültig,
wird die verbleibende Ausstattung neu geplant. Im normalen Zug werden
unverbundene Anlagen verworfen; ein Schienenprojekt benötigt ein konkretes
Ziel und eine mit dem aktuellen Bestand ausführbare wirtschaftliche Fortsetzung.
Neue Verwaltung berücksichtigt ihren zusätzlichen Verbrauch und bis zu drei
Folgeanlagen. Fehlende Versorgung erhält Vorrang vor Überschüssen; vorsichtige
und aggressive Bots verfolgen kleinere Produktionsreserven als Wirtschafts-Bots.
Für den nötigen Ausbau werden bei Versorgungsdefiziten Holz und Ziegel
zurückgehalten. Mehrere offene Angebote für dieselbe Ware werden vermieden.

Militärische Ziele werden über Engine-geprüfte, mit vorhandenem Treibstoff
bezahlbare Wege untersucht. Die Suche ist auf sechs Bewegungsschritte und
96 untersuchte Zustände je Einheit begrenzt. Kriegserklärungen verlangen
Versorgungsreserven, zahlenmäßige Überlegenheit und ein erreichbares Ziel.
Bereits geschlossene Waffenstillstände werden durch die Bot-Policy respektiert.
Diese Grenzen und Präferenzen schränken keine menschlichen Spielrechte ein.

Der allgemeine Aktionsraum bleibt vollständig. Für den Android-Koordinator
werden offensichtlich unverbundene Anlagen vor der teuren Einzelprüfung
ausgespart. Verbleibende Kandidaten durchlaufen weiterhin die Engine. Die
unveränderlichen Kartenobjekte halten ihre Positionsindizes im Speicher,
um wiederholte Auswertungen derselben Karte zu beschleunigen. Geometrische
Wasserwege werden in einem auf 128 Einträge begrenzten Cache anhand von
Kartenausschnitt, Landgeometrie und Endpunkten gehalten. Taktische Blockaden
werden weiterhin gesondert geprüft. Truppenbewegungen teilen sich innerhalb
einer Entscheidung die Suche nach einem bezahlbaren Zielweg.

## Tablet-Regression vom 12. November 2026

Der untersuchte letzte reine Bot-Spielstand hatte drei Bots, 127 verbindliche
Ereignisse und stand in Runde 4. Alle neun Startanlagen waren für die drei Bots
ohne Abbauertrag. Außerdem enthielt der Verlauf sechs Kriegserklärungen und
vier geschlossene Waffenstillstände. Eine bereits in der Vorschau abgewickelte
Insolvenz wurde vom Koordinator nicht verbindlich abgeschlossen. Der
Koordinator erkennt jetzt einen Spieler-/Phasenwechsel in der Vorschau und
bucht die ursprüngliche Phase atomar, bevor er weitere Entscheidungen trifft.

Die anonymisierte Startkarte mit ihrer vorgegebenen Ausstattung dient als
Regression: drei Hauptbahnhöfe, drei Bahnhöfe, 18 Schienen und neun Anlagen
werden vollständig gesetzt; jeder Bot erhält Nahrung, Holz und Lehm aus
angeschlossenen Anlagen. Eine weitere Prüfung verwendet sieben Bots mit der
gesamten Startausstattung. Ein technisch begrenzter Lauf über einzelne Folgezüge
ist dabei kein regulär beendetes Spiel und kein Nachweis langfristiger Spielstärke.
