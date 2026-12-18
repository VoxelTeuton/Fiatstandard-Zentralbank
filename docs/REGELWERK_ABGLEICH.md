# Regelwerk und gemeinsame Engine

Stand 17. Dezember 2026. Für neue Partien gilt mk3. Maßgeblich ist `verfassung-artikel.tex` mit den dort
vereinbarten Bot-Ergänzungen. Regelversion `4.2.0-mk2` wendet die Zugendsperre
auf die Fortsetzung an und rekonstruiert abgeschlossene Züge aus ihren Ereignissen. Bot-Policy, Technik und Grenzen beschreibt
[BOT_SPIELER.md](BOT_SPIELER.md).

## Aufgelöste Abweichungen

| Gegenstand | Verbindlicher Stand und Umsetzung |
|---|---|
| Verarbeitung | Ein/zwei/drei vollständige Läufe je Anlage; einzelne Buchungen teilen dasselbe Kontingent. Auch Phasenvorschauen zählen Läufe. |
| Versorgung | Alle intakten eigenen Verwaltungsstandorte sind Pflicht; Auswertung, Abschluss und Rettungsprüfung berücksichtigen sie. |
| Abbaugutschrift | Eigenversorgung wird einmal abgezogen; Überschuss wird erst nach erfüllter Standortversorgung frei. Das bisherige Verhalten wird ausdrücklich beibehalten. |
| Großgebäude | Marktwert enthält Grundbau und Aufwertung. Baukosten der Aufwertung selbst bleiben unverändert. |
| Unbekannte Preise | `aktuellerPreis` liefert `null`; ein unvollständig bewertbarer Gegenstand trägt nichts zur beleihbaren Summe bei. `spielerBewertung` nennt fehlende Preise ausdrücklich. |
| Bauzustand | Belagerte/zerstörte Verwaltungsgebäude und nicht intakte Schienen werden nicht als intakte Sachwerte bewertet. |
| Außenhandelsrettung | Engine-geprüfte Preise einschließlich Hafenberechtigung und Rundung ersetzen hypothetische Marktpreiserlöse. |
| Finanzierung | Einzelgrenze, Bankplatz und Zins werden durch dieselbe Engine geprüft. Das Bankkonto begrenzt Geldschöpfung nicht. |
| Erster Marktpreis | Direkter Spielerhandel und angenommene eindeutige Einzelrohstoffangebote setzen sofort den ersten Preis und eine Rundenbeobachtung. |
| Kriegsschuld | Übernommene Schulden dürfen Grenzen überschreiten; Bankkapazitätsverlust allein löst keine Sanierung aus. Dieser Engine-Stand war bereits korrekt. |

## Artikelprüfung: Voraussetzungen, Wirkung, Zeitpunkt und Prüffall

Die Tabelle ist der fachliche Abgleich, kein Anspruch auf einen gesonderten
automatischen Test jedes einzelnen Absatzes. Die vorhandenen Domain-Suites für
Karten, Regeln, Angebote, Konflikt V2, Insolvenz, Anleihen und Runden sowie die
neuen Preis-, Rettungs- und Bot-Integrationstests prüfen die jeweiligen Mechanismen.
Ein Prüffall bezeichnet das erwartete Verhalten und ist auch für manuelle
Abnahmen verwendbar.

| Artikel | Voraussetzung | Wirkung und Zeitpunkt | Prüffall |
|---|---|---|---|
| 1 Geltung | Versioniertes Profil, konkrete Handlungsbefugnis | Besondere Voraussetzungen werden bei Ausführung geprüft | Kostenloses Startbauen erlaubt keinen ungültigen Standort. |
| 2 Teilnehmer | 3–7 Plätze, getrennte Identitäten | Eigentum und Zustimmung bleiben spielerbezogen; Bots bestätigen nur selbst | Zwei Menschen und ein Bot besitzen getrennte Konten; drei bis sieben Bots sind auch ohne Menschen erlaubt. |
| 3 Ziel | Geregeltes Ausscheiden | Letzter aktiver Spieler gewinnt; keine Vermögenswertung | Zwei aktive Spieler und hohe Inflation beenden die Partie nicht. |
| 4 Geld | Konten und Centbeträge | Spielerzahlung verteilt Geld, Bankzahlung entzieht es | 5 Mark zwischen Spielern ändern die Umlaufsumme nicht. |
| 5 Sachen | Bauwerk, Anlage oder Verkehrsverbindung | Eigentum ist nicht gleich ausschließliche Nutzungsberechtigung | Eine gebaute neutrale Anlage kann zwei Nutzern Ertrag liefern. |
| 6 Schuldbegriffe | Emittent, Gläubiger, Vertrag | Nennwert, Zinsbetrag und Kaufpreis sind getrennt | Erwerb unter Nennwert ändert die Tilgung nicht. |
| 7 Überschuldung | Marktwert/Schulden bzw. Bankplätze | Kennzahlen beenden nicht automatisch die Teilnahme | Anschlussverlust ohne fällige Pflicht löst keinen Schuldenstrich aus. |
| 8 Gründung | Angezeigte Startkonfiguration | Startbestand einmal vor regulären Zügen | Standardstart: 100 Mark, 6 Nahrung und 6 Kohle. |
| 9 Runde null | Offener zugelassener Startbestand | Kostenlose legale Platzierung, keine Produktion | Bot platziert seinen Hauptbahnhof; nächster Spieler folgt. |
| 10 Spielfeld | Dreiecksraster | Größter Gitterabstand der drei Feldecken | Eckberührung allein erweitert das Einzugsgebiet nicht. |
| 11 Bauabstand | Freier zulässiger Bauplatz | Vier Kanten Abstand zum Hauptbahnhof, sonst drei | Zwei Gebäude mit nur zwei Kanten Abstand werden abgelehnt. |
| 12 Schienen | Freie Landkante oder Wasserkante mit Landkanten an beiden Enden, jeweils mit Netzanschluss | Richtungsgrenzen gelten auch nach Abriss | Abriss darf keine unzulässige Dreifachverzweigung hinterlassen. |
| 13 Baukosten | Vollständige Rohstoffe | Einsatz atomar beim Bau; Aufwertung zusätzlich | Fehlender Stahl verhindert den ganzen Bau. |
| 14 Seewege | Eigene geeignete Endhäfen | Verbindung ruht bei Unterbrechung, bleibt grundsätzlich bestehen | Blockade aufheben aktiviert eine erhaltene Route erneut. |
| 15 Einzug | Verwaltungsstandort und Landfelder | 24, 54 oder 96 Dreiecke bei voller Eignung, stärkster wirksamer Faktor | Überlappende Standorte verdoppeln den Anlagenanspruch nicht. |
| 16 Transport | Durchgehender freier Anschluss | Erreichbare Schienennachbarn haben mindestens Faktor eins | Eine freie Ausweichstrecke erhält den Anschluss. |
| 17 Neutrale Anlagen | Eigener zulässiger Anschluss | Voller eigener Ertrag, Sachwert anteilig | Zwei Nutzer teilen Sachwert, nicht ihren Ertrag. |
| 18 Produktion | Nutzbare Anlage; vollständiger Einsatz | Ein Kontingent je Feld und Zug einschließlich Eigenversorgung | Zwei Raffinerieläufe im Zug ergeben 4 Diesel und 2 Schweröl. |
| 19 Versorgung | Eigener intakter Standort | Eigenversorgung und Restbedarf einmal je Zug | 4 Nahrung Ertrag minus 3 Eigenbedarf geben 1 frei. |
| 20 Zug | Reguläre Runde und Spielerfolge | Alle Bereiche gemeinsam abschließen | Bauhandlungen ersetzen keine offene Versorgung. |
| 21 Fixkosten | Automatische Planung je Standort, ausgegraute Zeilen ruhen | Nur aktive Schritte zählen. Aufhebung geplanter Verträge mit zwei Unterschriften | Ein abgewählter Nebenbahnhof kostet nichts und liefert weder Ertrag noch Verarbeitung. |
| 22 Freie Handlungen | Zugberechtigung und zulässige Aktion | Bau, Handel, Militär und verbleibende Läufe je Anlage | Erst der letzte abgeschlossene Spielerzug beendet die Runde. |
| 23 Handel | Leistung, Gegenleistung und Zustimmung | Angebot reserviert, Annahme bindet den Plan | Ein freier Planschritt kann die reservierte Ware nicht verbrauchen. |
| 24 Preise | Vollzogenes eindeutiges Geschäft | Erster Preis sofort, später Umsatz geteilt durch Menge | Zwei Bretter zu je 5 Mark und zehn zu je 7 Mark ergeben 6,66 Mark pro Brett. |
| 25 Außenhandel | Bepreiste Ware, freier und versorgter eigener Seehafen im handelnden Bereich | Der Wasserweg muss über gemeinsame Feldkanten bis zum Brettrand führen. | Binnenhäfen und Häfen mit ausgesetzter Instandhaltung liefern keine Hafenpunkte. Ohne Punkte sind Import und Export gesperrt. |
| 26 Außenpreis | Ein Punkt je nutzbarem Hafen, zwei je nutzbarem Großhafen | Gesamtbetrag mit Auf-/Abschlag und Cent-Rundung | Bei einem Marktpreis von 10 Mark kostet die erste Einheit über einen versorgten Hafen 13 Mark. Ein zusätzlicher unversorgter Großhafen ändert den Preis nicht. |
| 27 Marktwert | Gebaute intakte bewertbare Sachwerte | Grundbau plus Aufwertung, neutrale Werte anteilig | Fehlender Stahlpreis erlaubt keine Teilbeleihung eines Bahnhofs. |
| 28 Zentralbank | Letzte N Runden einschließlich der abgeschlossenen Runde, voreingestellt sind fünf | Prozentänderungen je Rohstoff und Runde mit der Warenkorbmenge gewichten und durch die Summe der vorhandenen Gewichte teilen | Zwei Bretter und ein Stahl ergeben im Dreirundenbeispiel 9 / 9 = 1 %. Ohne ersten Stahlvergleich bleiben 6 / 8 = 0,75 %. |
| 29 Leitzins | Berechenbare Preisinflation und Zielband | Höchste vor Rundung erreichte Schwelle, Untergrenze null | Ohne Rate bleibt der Leitzins unverändert. Bestehende Vertragszinsen bleiben erhalten. |
| 30 Bankanleihe | Freier Platz, positive Einzelgrenze, Mindestzins | Emission inklusive Grenzwerte, späterer Ankauf mit strengen Grenzen | Leeres Bankkonto verhindert zulässige Emission nicht. |
| 31 Spieleranleihe | Vereinbarung und Mittel des Erwerbers | Bestehendes Geld geht an den Emittenten | Niemand kann einen Bot als Geldgeber stellvertretend bestätigen. |
| 32 Fälligkeit | Emissionsrunde und Laufzeit | Zins ab Folgerunde, Tilgung nach Laufzeit ohne Extrazins | Runde 4/Laufzeit 3: Zins 5–7, Tilgung 8. |
| 33 Neuverschuldung | Zulässige neue Anleihe beim bisherigen Gläubiger | Die Bank verrechnet die Restschuld, bei einem Spielergläubiger bleibt es bei der Aufstockung | Von 10 auf 15 Mark fließen 5 Mark ins Eigenkapital, von 10 auf 7 zahlt der Spieler 3 Mark. |
| 34 Geldschöpfung | Bankemission/-aufstockung bzw. Rettung | Schöpfung/Entzug getrennt protokolliert | Banktilgung entzieht die gezahlte Summe. |
| 35 Zahlungsunfähigkeit | Fällige Pflicht ohne ausführbare Rettung | Explizite Feststellung vor Sanierung/Ausscheiden | Fehlender Preis ist kein kostenloser Rettungsimport. |
| 36 Sanierungsfolge | Zahlungsunfähigkeit, ggf. Krieg | Erst Kriegsabwicklung, dann Sanierungsreserve prüfen | Ein Hauptbahnhof allein ermöglicht keinen Schuldenstrich. |
| 37 Schuldenstrich | Zulässige Sanierung | Einheitlicher Forderungs-, Gebäude-, Einheiten- und Geldschnitt | Vorräte bleiben; fremde Gläubiger erhalten protokollierte Rettung. |
| 38 Krieg | Aktiver Spieler im Zug, anderer aktiver Gegner | Kostenfreie sofortige Erklärung | Kriegserklärung im fremden Zug wird abgewiesen. |
| 39 Allianz | Bestimmte Seite desselben Kriegs | Unterstützung überträgt Güter, keine Einheitenkontrolle | Übertragung zwischen Nichtalliierten wird abgewiesen. |
| 40 Streitkräfte | Zulässiger Bau/Bewegung und Treibstoff | Kosten je Kante; gemeinsame Panzerbewegung rabattiert | Zwei Panzer auf Gelände benötigen 3 Diesel. |
| 41 Kampf | Gegeneinander kämpfende Einheiten | Deterministische symmetrische Verluste | 4 gegen 2 lässt 3 Einheiten der stärkeren Seite bestehen. |
| 42 Blockade | Feindlich besetzte Verbindung | Sofortige Wegunterbrechung | Freie Alternative erhält Versorgung und Außenhandel. |
| 43 Belagerung | Alle Zufahrten zu anderen Bahnhöfen besetzt, ohne Bahnhofsverbindung genügt eine besetzte Kante | Bestand über volle Runden; später Ruine | Eine freie Zufahrt zu einem anderen Bahnhof löscht Fortschritt und Bestand sofort. Der erste Wechsel nach Beginn zählt noch keine volle Runde. |
| 44 Ruinen | Erreichbare nicht voll blockierte Ruine | Reparatur gegen 3 Ziegel/2 Kohle überträgt Gebäude | Ungedeckte Reparatur verändert nichts. |
| 45 Waffenstillstand | Angebot im Zug mit Beteiligung des aktiven Spielers | Offene Angebote sperren das Zugende bis zur Annahme, Ablehnung oder Rücknahme | Eine Gegenpartei kann sofort antworten. Waffenstillstand zwischen allen gegnerischen Paaren beendet den Krieg unentschieden. |
| 46 Frieden | Eindeutige Rollen und erforderliche Zustimmungen | Vertrag vollzogen erst nach Annahmen | Kapitulation beendet Kriegsbeteiligung, nicht automatisch Partie. |
| 47 Kriegsschuld | Nicht unentschiedener Frieden | Anteil nach Marktwert, Restcent stabil; gleiche Gläubiger | 100,01 Mark bleiben nach Verteilung insgesamt 100,01. |
| 48 Nachweis | Berechtigter konkreter Vorgang | Replays reproduzieren; doppelte Vorgänge übertragen nicht erneut | Wiederaufnahme führt eine Handelsannahme nicht nochmals aus. |
| 49 Fortsetzung | Passende Regelversion, getrennte Zuständigkeiten | Anmeldung/Bestätigung für Menschen, Bot-Fortschritt erhalten | Speichern mitten im Bot-Zug liefert denselben Folgestand. |

## Verbleibende fachliche Entscheidungen

Die Engine erlaubt bereits Pakete und Tauschgeschäfte. Die Verfassung definiert
keine Aufteilung ihres Gesamtpreises auf einzelne Rohstoffe. Bis zur ausdrücklichen
Entscheidung wird für diese Bestandsfunktion keine neue Preisaufteilung erfunden.
Nur eindeutige Einzelrohstoffgeschäfte erzeugen hier Preisbeobachtungen.

Ein weiterer offener Grenzfall sind Einzelpreise unter einem Cent (zwei Einheiten
gegen einen Cent). Der vorhandene Ganzcent-Marktpreis kann diesen Wert nicht
exakt darstellen. Die bisherige Darstellung wird bis zur Entscheidung über
Mindestpreis, Bruchcentpreise oder zulässige Handelsbeträge nicht neu definiert.
