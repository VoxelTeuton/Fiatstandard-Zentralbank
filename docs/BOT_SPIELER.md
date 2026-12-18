# Lokale Bot-Mitspieler

Stand 18. Dezember 2026 für den Einzelzug ab Regelversion `5.3.0-mk3`.
Die älteren Versuchsberichte beziehen sich jeweils auf die damaligen Regeln.

Der Bot prüft vor freiwilligen Vorhaben, ob er seine Pflichten erfüllen kann.
Bei Fehlmengen prüft er Produktion, Kauf- und Tauschangebote, Außenhandel
und Finanzierung anhand des Zugplans. Er prüft auch, ob der Handelspartner
das Angebot annehmen würde. Bei einem militärischen Sieg bestätigt er das
Ergebnis. Über ein freiwilliges Friedensangebot entscheidet er selbst.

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
Unter **Fremdkapital → Angebote einholen** bieten Bots für neue eigene Anleihen
und für bereits erworbene Papiere anderer Emittenten. Der Kaufpreis beträgt
höchstens den Nennwert. Die Bots halten bereits gebundenes
Guthaben, fällige Zahlungen und eine Liquiditätsreserve von 10 ℳ zurück.
Die Vorschau prüft jeden Kauf einzeln. Beim Abschluss prüft die Spielsitzung
die Konditionen und die Bot-Zustimmung erneut am aktuellen Zugplan.

Bei einer Neuemission berechnet jeder Bot seinen Rundenzins aus dem
nichtnegativen Leitzins und drei Aufschlägen. Die folgenden Werte gelten für
wirtschaftsorientierte Bots. Vorsichtige Bots gewichten die Aufschläge mit
120 %, aggressive mit 80 %. Die Berechnung verwendet ganze Basispunkte.

| Aufschlag | Berechnung |
| --- | --- |
| Laufzeit | 200 × Zinsrunden / (Zinsrunden + 9) |
| Betrag | 200 × Nennwert / (Nennwert + Deckung) plus 50 × Nennwert / Kaufbudget des Bots |
| Bonität | 500 × Restschuld / (Restschuld + Deckung) sowie nach einem Schuldenstrich 200 Basispunkte, die je Runde um 20 bis auf null sinken |

Die Deckung setzt sich aus dem Marktwert der Bauwerke und positivem freiem
Guthaben zusammen. Die Restschuld umfasst ausgegebene Anleihen einschließlich
ausstehender Zinsen und einen etwaigen Fehlbetrag im Zugplan. Bereits im
Guthaben vorgemerkte Zahlungen werden abgezogen. Ohne Restschuld entfällt
der Verschuldungsaufschlag. Der Nennwert ist der tatsächlich finanzierbare
Betrag des jeweiligen Angebots. Der Rundenzins wird auf volle Cent aufgerundet
und bleibt nach der Zeichnung auch bei einem Weiterverkauf fest.

Im Einzelzug bewertet der Bot ein persönlich an ihn gerichtetes Angebot sofort
nach der Unterschrift. Er kann es annehmen, ablehnen oder für dieselbe Ware
einen anderen Gesamtpreis oder eine kleinere Menge vorschlagen. Erst die
Gegenzeichnung bindet das Geschäft im Zugplan. Der Entwurf für ein weiteres
Gegenangebot übernimmt die Leistungen aus Sicht des antwortenden Spielers.

Direkte Angebote eines aktiven Bots erscheinen sofort als Vertragsblatt.
Mit **Später** läuft der Bot weiter. Über **Bots** kann der Empfänger das
Blatt erneut aufrufen. Vor dem Zugende oder einer Insolvenz fragt das Spiel
ein letztes Mal nach. Diese Wartephase bleibt beim Speichern erhalten.
Mit dem Zugende verfallen offene Direktangebote auch an andere Bots.
Nach einer erfolglosen Anfrage kann der Bot einen eigenen öffentlichen
Eintrag unter **Handel → Inlandsbilanz** einstellen. Er steht bis zum
Rundenende allen berechtigten Partnern offen.

Bei einem Gegenangebot im selben Zug vergleicht der Bot beide Warenpakete
mit seinem eigenen Vorschlag. Bei identischen Mengen akzeptiert er mindestens
gleich gute Geldbeträge, sofern der Handel weiterhin ausführbar ist und die
Reserven gewahrt bleiben. So kann er für eine Ware, die er für 8 Cent angeboten
hat, auch 10 Cent annehmen.

## Ausbau im Einzelzug

Der Bot strebt zwei intakte Bahnhöfe einschließlich Hauptbahnhof und zwei
Seehäfen an. Ein Ausweichstandort hat auch ohne sofortigen Mehrertrag Wert.
Für jedes Ziel prüft der Bot bis zu zwölf Standorte mit höchstens sechs neuen
Schienen. Er plant Baustoffe und drei Runden des geschätzten zusätzlichen und
bestehenden Versorgungsdefizits ein. Nach jedem Schritt bestimmt er das Ziel
aus dem aktuellen Netz und dem Vorrat neu. So kann er über mehrere Züge
Material beschaffen und auf blockierte Wege reagieren.

Ab 5 % Preisinflation und mindestens zwei Prozentpunkten Abstand zum
Kreditzins prüft der Bot eine Bankanleihe für fehlende Ausbauimporte.
Dazu braucht er einen nutzbaren Hafen, bekannte Preise und freie Überschüsse
zur Deckung der Finanzierungslücke und Zinsen. Bei einer eigenen laufenden
Anleihe entfällt diese Finanzierung. Er prüft die kleinste passende angebotene
Anleihe und die Importe gemeinsam in der Vorschau.

## Preise und Reserven

Vor dem ersten Marktpreis schätzt der Bot den Stückpreis anhand von
`Geldbestand / geeignete Felder`. Für Getreide, Fleisch und Wolle zählen die Ebenen ohne Teich.
Der Bot bewertet Nahrung nach dem günstigsten verfügbaren Rezept aus Mehl,
Fleisch oder Fisch. In älteren Partien mit direkter Nahrungsproduktion zählen
Ebenen und Teichfelder. Für Stämme zählt Wald außerhalb der Teichfelder.
Der Schreiner liefert zwei Bretter je Stamm. Ohne Marktpreis kostet ein
Brett daher vor der Rundung die Hälfte des Stammwerts.
Bergbau und Rohöl berücksichtigen die
Standortbedingungen der Kartenversion. Die Zahl ist unabhängig von Belegung und
Besitz. Rezepte rechnen mit exakten Brüchen. Koppelprodukte teilen die
Einsatzkosten nach Ausgabemengen. Der Bot rundet den Preis der fertigen
Einheit auf volle Cent, mindestens einen Cent, und multipliziert ihn mit
der Menge. Zwei Stämme zu je 0,08 M kosten damit zusammen 0,16 M.
Ohne Preisgrundlage gibt der Bot keinen Vorschlag ab. Nur beim Außenhandel
hängt der Preis von der bisher im Zug geplanten Menge ab. Jede Ware hat
getrennte Zähler für Import und Export.

Fehlt ein Marktpreis, bieten Bots bevorzugt eine einzelne freie Einheit an.
Ein anderer Bot ohne Vorrat darf diese auch ohne akuten Bedarf kaufen.
Er gibt dafür höchstens 5 % seines nach Rücklagen freien Geldes aus und
akzeptiert bis zu 10 % über seiner eigenen Schätzung. Erst der vollzogene
Handel erzeugt den Marktpreis.

Nach Preisbildung vergleichen Bots Markt, ausführbare andere Angebote,
zugänglichen Import und im aktuellen Prozug ausführbare Verarbeitung. Eine
künftige Produktion erfüllt keine bereits fällige Pflicht. Bei getrennten
Phasen bewahren Verkäufe die Versorgung einer weiteren Runde.

Im Einzelzug sind die laufenden Fixkosten bereits in der Vorschau gebucht.
Der Bot zieht die automatische Eigenproduktion jedes angeschlossenen Standorts
von dessen Bedarf ab. Vom vorhandenen Vorrat schützt er bis zu drei Runden
dieses Fehlbetrags. Bei drei Kohle Bedarf und einer Kohle Ertrag je Runde
behält er also bis zu sechs Kohle. Ohne Ausbauziel zählt für den Kauf nur die nächste Lücke.

Pro Mensch und Zug legt der Bot eine eigene Direktanfrage für dieselben Waren
in derselben Handelsrichtung nur einmal vor. Für freiwillige Verkäufe wählt er
zuerst Waren ohne Marktpreis, danach den größten Überschuss. Weitere Waren
ohne Preis kann er einzeln am öffentlichen Markt anbieten. Neue direkte
Verkaufsanfragen kommen infrage, wenn Geld für fällige Zahlungen fehlt. Antworten und Gegenangebote bleiben möglich.

Reicht ein einzelner Export für einen Pflichtimport nicht aus, berechnet der
Bot die nötige Verkaufsmenge mit dem aktuellen Hafentarif. Er kann mehrere
Waren verkaufen und im Notfall Baumaterial oder einen Teil der Vorräte für
spätere Runden freigeben. Beim Räumen des Hauptlagers wählt er bevorzugt
große freie Bestände oberhalb der Reserve. Bleibt ein Nebenstandort
ohne Versorgung und gibt es keine ausführbare Aktion mehr, prüft er, ob dessen
Instandhaltung für diesen Zug ausgesetzt werden kann. Dabei berücksichtigt er
entfallende Erträge, geänderte Hafenpreise und bereits feste Verträge.

## Laufzeit und Speicherung

Bots planen auf ihrer eigenen Vorschau. Ein neues Handelsangebot reserviert
Geld und Waren sofort. Beide müssen daher im gebuchten Bestand und in der
Vorschau frei sein. Zugänge aus dem Zugplan stehen erst nach Zugabschluss für
neue Angebote zur Verfügung. Reaktionen außerhalb des eigenen Zugs verwenden
ausschließlich den verbindlichen Stand.

Ein Hintergrundjob führt die Schritte aus und synchronisiert dabei Revision und
Fortschritt. Die Entscheidungsberechnung läuft außerhalb der Sitzungssperre auf einem unveränderlichen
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

Für den Hauptbahnhof zählt auch der Abstand zum nächsten bereits gesetzten
Hauptbahnhof eines Menschen oder eines anderen Bots. Der Richtwert in Gitterkanten
beträgt `2 × √(Landfelder / (6 × Spielerzahl))`. So wächst der gewünschte
Abstand mit der Landfläche pro Spieler. Stark überlappende Einzugsgebiete
kosten Punkte. Oberhalb des Richtwerts bringt jeder weitere Schritt weniger
Punkte. Bei knappen Vorkommen darf ein Bot näher an einem Mitspieler gründen.
Die Bauabstände der Spielregeln bleiben unverändert.

Bis zu zehn Standorte gelangen nach Rohstoffangebot und Abstand in die engere
Wahl. Bei frei wählbaren Startanlagen berücksichtigt der Bot dabei verschiedene
Regionen und bevorzugt Nahrung, Kohle und Stämme im ersten Ring. In der fertigen
Aufstellung zählt die Deckung des Bedarfs stärker als ein Überschuss aus den
Anlagen eines Nachbarn. Bis zu sechs weitere Standorte mit Kohle im
Einzugsgebiet werden unabhängig von der ersten Auswahl geprüft.

Je Kandidat prüft der Bot bis zu sechs Verwaltungsrouten und behält bei jedem
Schritt bis zu sechs Wirtschaftsaufstellungen im Vergleich. Pro Anlagentyp
werden bis zu drei angeschlossene Flächen untersucht. Verbindungen dürfen bis
zu sechs neue Schienen umfassen; weitere vorgeschriebene Startschienen werden
in die vollständige Aufstellung aufgenommen. Alle Schritte einer ausgewählten
Kombination werden vorab mit der Engine auf Zustandskopien ausgeführt. Das ist
eine begrenzte Suche, kein Beweis eines global optimalen Aufbaus. Angeschlossene
Startanlagen werden bevorzugt. Fehlt danach direkt erschließbare Kohle, wird
zusätzlich eine vollständige Aufstellung mit neutralen Anlagen außerhalb des
eigenen Netzes verglichen. Sie ersetzt die angeschlossene Aufstellung nur bei
besserer Gesamtbewertung und tatsächlichem Kohlezugang. Ohne vollständig
angeschlossene Aufstellung bleibt der bisherige neutrale Fallback verfügbar.
Findet die begrenzte Suche überhaupt keine vollständige Aufstellung, pausiert
der Bot mit Diagnose.

Die gewählte Restfolge liegt in `BotFortschritt.bauPlan` und wird gespeichert.
Der Koordinator prüft jeden nächsten Schritt erneut. Ist er inzwischen ungültig,
wird die verbleibende Ausstattung neu geplant. Im normalen Zug werden
unverbundene Anlagen verworfen; ein Schienenprojekt benötigt ein konkretes
Ziel und eine mit dem aktuellen Bestand ausführbare wirtschaftliche Fortsetzung.
Neue Verwaltung berücksichtigt ihren zusätzlichen Verbrauch und bis zu drei
Folgeanlagen. Fehlende Versorgung erhält Vorrang vor Überschüssen; vorsichtige
und aggressive Bots verfolgen kleinere Produktionsreserven als Wirtschafts-Bots.
Für den nötigen Ausbau werden bei Versorgungsdefiziten Bretter und Ziegel
zurückgehalten. Der Bot zählt nur so viele neue Bretter als Nachschub, wie
ein angeschlossener Schreiner mit den verfügbaren Stämmen herstellen kann. Mehrere offene Angebote für dieselbe Ware werden vermieden.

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

## Tabletpartie vom 16. Dezember 2026

Auf der kontinentalen Karte mit zwei Förstern und zwei Lehmminen pro Spieler
schieden alle drei Bots wegen unversorgter Hauptbahnhöfe aus. Der erste fiel
in Runde 3 aus, die beiden übrigen in Runde 5. Der vorsichtige Bot verbrauchte
seine letzten beiden Ziegel in Runde 1 für einen weiteren Bahnhof. Damit fehlte
ihm der Baustoff für einen Ziegelbrenner und sein laufender Bedarf stieg.

Bei dieser Startausstattung vergleichen Bots mehrere Regionen und bevorzugen
Holz, Kohle und Weiden im ersten Ring. Beim Ausbau prüfen sie, ob ein Brenner
die knappen Ziegel sofort ersetzen kann. Sie beginnen die Viehzucht so früh,
dass beim Bau des Metzgers Fleisch zur Verfügung steht. Für einen weiteren
Bahnhof zählen nur Folgeanlagen, die mit den freien Baustoffen bezahlbar sind.

Für den Vergleich blieben die Aufstellung und der erste menschliche Zug gleich.
Ab dem ersten Bot-Zug spielte ein festes Skript den Menschen. Es nahm ausführbare
Verkäufe der Bots an, lehnte ihre Kaufanfragen ab und baute in den Runden 2 bis 4
eine Kohlemine, einen Metzger und einen Viehhof. Beide Strategien liefen mit
derselben Regelversion.

| Beobachtung im Vergleichslauf | Bisher | Geändert |
| --- | ---: | ---: |
| Vertragsfenster für den Menschen in Runde 1 bis 3 | 45 | 19 |
| Verbliebene Bots am Ende von Runde 5 | 0 von 3 | 3 von 3 |

Der Lauf mit der geänderten Strategie endete nach acht vollständigen Runden
mit allen drei Bots im Spiel. Das Ergebnis gilt für dieses Handelsszenario.

`BotEinzelzugVersorgungTest` prüft die Standortwahl, Vorräte, Direktangebote
und den Aufbau aller drei Profile auf künstlichen Karten. Die gespeicherte
Partie und die Unterschriften der Spieler sind kein Bestandteil der Tests.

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
wurden vollständig gesetzt; die ursprüngliche Strategie stellte für jeden Bot
angeschlossene Nahrung, Holz und Lehm her. Die Kohle-Vorausschau vom 13. November
ändert diese Standortentscheidung zugunsten späteren Kohleabbaus (siehe unten).
Eine weitere Prüfung verwendet sieben Bots mit der
gesamten Startausstattung. Ein technisch begrenzter Lauf über einzelne Folgezüge
ist dabei kein regulär beendetes Spiel und kein Nachweis langfristiger Spielstärke.


## Optimierungsschleife vom 13. November 2026: Baurohstoffe nachproduzieren

Ein längerer Lauf mit den drei Profilen auf der anonymisierten Tabletkarte
zeigte einen konkreten Entwicklungsengpass. In Runde 1 waren angeschlossene
Ziegelbrenner legal und mit Lehm betreibbar. Trotzdem wählten alle Bots einen
zusätzlichen Viehhof und verbrauchten ihre letzten zwei Ziegel. Ohne eigene
Ziegelproduktion stagnierte der weitere Ausbau. Die Partie endete regulär in
Runde 5 nach 164 Koordinatorschritten; ab Runde 4 fehlte Kohle für die Verwaltung.
Die Koordinatoren pausierten dabei nicht technisch.

`BotBauPlaner` bevorzugt nun den Aufbau einer fehlenden angeschlossenen
Verarbeitung von Ziegeln oder Stahl, wenn der Bestand höchstens für einen
Bahnhof reicht und die vorhandenen Verwaltungsstandorte für zwei Runden
versorgt sind. Diese Präferenz gilt nur für bewertbare Verarbeitungsläufe;
Einsatzstoffe beziehungsweise realer Abbaunachschub, Baukosten, Standort und
Engine-Prüfung bleiben Voraussetzung. Ein schon aktiver angeschlossener
Verarbeiter verhindert den zusätzlichen Vorrang für denselben Rohstoff.
Die Präferenz ist eine begrenzte Heuristik, keine vollständige Planung aller
Produktionsketten oder ein Nachweis höherer Spielstärke.

Im anschließenden Lauf mit unveränderter Karte und Profilreihenfolge bauten
alle drei Bots in Runde 1 Ziegelbrenner und produzierten ab Runde 2 eigene
Ziegel. Das behebt den beobachteten Verlust der Nachproduktionsmöglichkeit.
Die Partie endete dennoch in Runde 5 nach 183 Schritten durch denselben
Kohlemangel. Mehr Schritte oder mehr Produktion sind hier ausdrücklich kein
Nachweis längeren Überlebens. Die nächste Analyse muss die rechtzeitige
Kohleerschließung einschließlich Transport und benötigter Baurohstoffe prüfen.

Ein zusätzlicher Lauf verwendet die vorgegebene Ausstattung aus Hauptbahnhof,
Bahnhof, sechs Schienen, Viehhof, Lehmmine, Förster, Bohrturm, Kohlemine und
Eisenmine für jeden der drei Bots. Er endet regulär in Runde 8 nach 273
Schritten ohne technische Botpause. Für diese Ausstattung wurde in dieser
Iteration kein Vorher-Lauf erhoben; daraus folgt kein Verbesserungsvergleich.
Karte und Profile sind deterministisch; weitere Karten und vertauschte
Profilpositionen bleiben für eine breitere Stärkebewertung erforderlich.

`BotLangzeitPartieTest` enthält beide Partien sowie die gezielte Entscheidung
für alle Profile. Zusätzliche Prüfungen verhindern erneuten Sondervorrang
bei vorhandener aktiver Verarbeitung, bei akuter Versorgungslücke und ohne
Lehm beziehungsweise Lehmnachschub. Die Partien haben eine technische
Beobachtungsgrenze von 600 Schritten oder Runde 12; beide genannten Läufe
endeten vorher durch die Spielregeln.

Verifikation: Domain 260, Anwendung 58 und Simulation 27 Tests bestehen ohne
Fehler oder übersprungene Tests; die Architekturprüfung besteht ebenfalls
(`./gradlew :core:domain:test :core:application:test :tools:simulation:test architekturPruefen --offline`,
33 s). Analyseausgaben liegen in den Test-XMLs und für diesen Lauf unter
`/tmp/zentralbank-bot-schleife-baseline-analyse.txt`,
`/tmp/zentralbank-bot-schleife-diagnose-analyse.txt`,
`/tmp/zentralbank-bot-schleife-iteration1-analyse.txt` und
`/tmp/zentralbank-bot-schleife-gesamt-analyse.txt`.


## Optimierungsschleife vom 13. November 2026: Kohle bereits beim Start erschließen

Die nächste Auswertung der Drei-Anlagen-Partie zeigte: In Runde 1 bis 3 lag
kein freies Kohlevorkommen im angeschlossenen Netz eines Bots. Eine zusätzliche
Diagnosesuche über bis zu sechs neue Schienen prüfte vollständige Folgen aus
Schienen, Bahnhof und Kohlemine mit der Engine. Sie fand für zwei Bots keine
gültige Folge in ihren betrachteten kürzesten Wegen; beim dritten benötigte
die erste gültige Folge drei Schienen, acht Holz, vier Stahl und vier Ziegel.
Das überstieg den damaligen Bestand. Die Diagnose ist begrenzt und beweist
keine globale Unerreichbarkeit aller denkbaren Ausbauwege. Zusätzliche
Rohstoffe wurden ausschließlich in den Diagnosekopien verwendet.

Eine bloße Erweiterung der Hauptbahnhofkandidaten um kohlennahe Standorte
änderte die Partie noch nicht: Der vorherige strikte Vorrang vollständig
angeschlossener Startanlagen schloss diese Standorte mit abseits liegender
Lehmmine weiter aus. Die Strategie vergleicht deshalb bei fehlendem direkten
Kohlezugang auch vollständige neutrale Aufstellungen. Diese Alternative muss
höher bewertet sein und eigenen tatsächlichen Kohleertrag oder eine freie,
geeignete, per `transportWeg` bereits erreichbare Kohlefläche besitzen. Es
werden weiterhin alle vorgegebenen Startbauwerke platziert; jeder Schritt
läuft durch dieselbe Engine. Andere Spielregeln und Baukosten ändern sich nicht.

Der Wiederholungslauf auf derselben Karte mit derselben Profilreihenfolge
baut für zwei Bots in Runde 2 angeschlossene Kohleminen. Die neutrale Belegung
ermöglicht später auch dem dritten Bot Kohleertrag. Statt des bisherigen
regulären Endes in Runde 5 nach 183 Schritten erreicht die Partie nun die
technische Beobachtungsgrenze bei Beginn von Runde 12 nach 362 Schritten.
Alle drei Bots sind dort noch spielberechtigt, ohne technische Pause und
ohne Spielergebnis. Dieser Lauf ist daher **keine beendete Partie**. Zwei
Bots mussten bereits eine wirtschaftliche Sanierung durchführen. Drei Kohle
Ertrag reichen weiterhin nicht für vier Kohle Verwaltungsverbrauch; einige
Start-Lehmminen liefern nun keinen eigenen Ertrag. Kohledecksicherheit,
Lehmnachschub und weitere Profil-/Positionsvergleiche bleiben offen.

Die sechs vorgegebenen Anlagen enden im Kontrolllauf weiterhin regulär in
Runde 8 nach 273 Schritten. Hier wurde keine Verbesserung beobachtet. Der
Test für unmittelbaren Startertrag prüft nun Nahrung, Holz und direkten
Kohlezugang; die frühere pauschale Forderung nach sofort eigenem Lehmertrag
würde gerade die absichtlich geänderte Standortentscheidung festschreiben.
Die Vollständigkeitsprüfungen aller Startanlagen bleiben bestehen.

Die vollständige Drei-Anlagen-Baufolge hat nun den absichtlich aktualisierten
SHA-256-Fingerabdruck
`32da7546d10f0e6f2164d7a4bc997bc69435b7888ba3e0183648af9909ab8b99`.
Sechs Anlagen und das Gleichstandsszenario behalten ihre bisherigen
Fingerabdrücke. Alle drei Folgen bleiben über drei Wiederholungen gleich,
werden Schritt für Schritt mit der Engine nachgespielt und verändern ihren
Ausgangszustand nicht. Die beiden längeren Partien werden zusätzlich aus
ihrem gespeicherten Verlauf rekonstruiert und mit dem aktuellen Zustand
verglichen. Ein weiterer Diagnosetest untersucht alle 15 kohlenahen legalen
Startkandidaten der ersten Position; für alle findet die begrenzte Suche eine
vollständige Startaufstellung. Das ersetzt keinen Karten-/Seed-Massentest.

Verifikation: **346 Tests** ohne Fehler oder übersprungene Tests, davon
Domain 260, Anwendung 59 und Simulation 27, einschließlich der
Architekturprüfung (`/tmp/zentralbank-bot-kohle-gesamt-final.log`, 41 s).
Der vollständige Analyseauszug dieses Laufs liegt unter
`/tmp/zentralbank-bot-kohle-gesamt-final-analyse.txt`.


## Optimierungsschleife vom 13. November 2026: verbleibende Versorgungslücken nach Vorrat bewerten

Die anschließende Lehm-Diagnose bestätigt den nächsten Stillstand: Die
Ziegelbrenner verarbeiten zunächst den mitgebrachten Lehm, erhalten danach
aber keinen eigenen Nachschub. Die begrenzte Suche prüft jetzt sowohl freie
Abbauflächen als auch bereits vorhandene neutrale Minen. In den betrachteten
kürzesten Wegen über bis zu sechs neue Schienen findet sie für die ersten
beiden Positionen keine gültige Folge zu den Lehmminen; für die dritte ist
eine Folge aus drei Schienen und Bahnhof mit Lehm-Ertrag zwei legal. Dafür
fehlt jedoch unter anderem Stahl. Das beweist keine globale Unlösbarkeit.
Die Diagnose versieht nur ihre Kopien mit zusätzlichen Rohstoffen.

Ein Versuch mit zwölf statt sechs Verwaltungsrouten pro Startkandidat und
zusätzlicher Bewertung für gemeinsamen Kohle-/Lehmzugang änderte beide
Partien nicht. Diese Änderungen wurden vollständig zurückgenommen. Die
produktive Startsuche bleibt bei sechs Verwaltungsrouten.

Ein konkreter verbleibender Bewertungsfehler liegt bei den Vorräten: Bislang
zählte bei Versorgungslücken nur der Abstand von laufendem Ertrag zu
Verwaltungsverbrauch. Gleiche Lücken hatten trotz unterschiedlicher Bestände
gleichen Vorrang. `BotBauPlaner` berücksichtigt nun bei **bereits teilweise
gedeckter** Versorgung mit Nahrung, Kohle oder Schweröl zusätzlich den Abstand
zu einem Puffer von drei Verwaltungsrunden. Der zusätzliche Gewichtungswert
beträgt 25 je fehlender Puffereinheit und wirkt nur bei weiterhin bestehendem
Ertragsdefizit. Es handelt sich um eine Botpräferenz, nicht um eine neue
Pflicht oder einen vollständigen Horizontplan.

Die erste Versuchsvariante bezog auch noch gar nicht produzierte Rohstoffe
ein. Damit errichtete die mittlere Position sofort eine Kohlemine statt des
Ziegelbrenners und verletzte die vorhandene Aufbauprüfung. Die überarbeitete
Variante erhält den bisherigen Vorrang beim Aufbau der ersten Produktions-
und Baurohstoffketten. Alle drei Bots produzieren in der Referenzpartie
weiterhin zunächst selbst Ziegel; die entsprechenden Assertions wurden
beibehalten. Baukosten, Einsatzstoffprüfungen und Engine-Regeln bleiben gleich.

Im gepaarten Vergleich auf derselben Karte und Profilreihenfolge errichtet
nun auch die dritte Position in Runde 4 die zweite westliche Kohlemine.
Zu Beginn von Runde 12 haben die Positionen statt 3/3/3 jetzt 6/3/6 Kohle
Ertrag. Die erste Position behält ihren Geldbestand von 104,76 Mark statt
auf null zu fallen. Die dritte Position baut dafür zunächst keinen weiteren
Viehhof; ihr Nahrungsertrag bleibt drei statt sechs. Die mittlere Position
bleibt mit drei Kohle und drei Nahrung unterversorgt. Diese Veränderung löst
daher weder den Lehmengpass noch die Versorgung aller Positionen dauerhaft.
Das Spiel erreicht erneut die technische Beobachtungsgrenze bei Runde 12,
jetzt nach 390 statt 362 Schritten, ohne Ergebnis und ohne technische Pause.
Die Schrittzahl selbst ist kein Qualitätsmaß.

Zwei zusätzliche Läufe rotieren die drei Profile über die unveränderten
Startpositionen. Beide erreichen ebenfalls Runde 12 mit allen drei Bots und
Kohle-Erträgen 6/3/6, nach 390 beziehungsweise 380 Schritten. Der letzte
Durchlauf verschiebt die Geldbestände deutlich; weitere Liquiditätsanalyse
bleibt erforderlich. Die sechs vorgegebenen Anlagen enden im Kontrolllauf
weiterhin in Runde 8 nach 273 Schritten. Alle begrenzten Läufe sind getrennt
von regulär beendeten Spielen ausgewiesen.

Ein neuer Entscheidungstest erreicht die reale Entscheidung der dritten
Position in Runde 4. Er verändert dann ausschließlich die Vorräte und prüft
mit unveränderter Karte und legalen Baukandidaten beide Richtungen: knappe
Kohle bei reichlicher Nahrung priorisiert die Mine; knappe Nahrung bei
reichlicher Kohle priorisiert den Viehhof. Die tatsächlich ausgewählten
Aktionen werden zusätzlich mit der Engine angewendet. Die bisherigen
Aufbau-, vollständigen Baufolgen- und Replay-Prüfungen bleiben erhalten.

Verifikation: **348 Tests** ohne Fehler oder übersprungene Tests, davon
Domain 260, Anwendung 61 und Simulation 27. Architekturprüfung und
`git diff --check` bestehen ebenfalls
(`/tmp/zentralbank-bot-vorratsdruck-gesamt-final.log`, 56 s).
Der Analyseauszug liegt unter
`/tmp/zentralbank-bot-vorratsdruck-gesamt-final-analyse.txt`.
Die Optimierungsschleife bleibt aktiv; nächste Schwerpunkte sind Lehm-/Stahlnachschub,
die mittlere Startposition und Liquidität sowie längere und breiter gestreute
Vergleichspartien.


## Optimierungsschleife vom 13. November 2026: Kaufaufträge für Baurohstoffe

Die verlängerte Vergleichspartie mit Profilversatz zwei erreicht vor der
Änderung die Beobachtungsgrenze bei Beginn von Runde 24 nach 598 Schritten,
ohne Spielergebnis und ohne technische Pause. Die Handelsprotokolle erklären
die auffällige Geldverschiebung: Der vorsichtige Bot kauft in Runde 6, 7 und 8
je eine Kohle für 33,33 Mark, jeweils bei Kohlebestand drei und Reserve vier.
Der Preis stammt aus der bestehenden Preisbildung; es sind Versorgungskäufe.
Eine pauschale zusätzliche Geldreserve wurde deshalb nicht eingeführt: Sie
würde notwendige Käufe unterbinden, ohne eine wirtschaftliche Alternative
nachzuweisen. Der bestehende Vergleich mit ausführbaren Alternativangeboten
bleibt erhalten.

Eine konkrete Lücke betrifft dagegen den Aktionsraum. Die Botstrategie
berücksichtigt bereits Holz und Ziegel für den Ausbau, aber die allgemeine
Kandidatenerzeugung bot Käufe nur bis zum Verwaltungsfehlbedarf an. Ziegel
werden von der Verwaltung nicht verbraucht. Dadurch konnte der Bot eigene
Ziegel-Kaufaufträge nicht einmal auswählen, obwohl passende Lieferanten das
Material besitzen konnten.

`AktionsAuswertung` erzeugt nun zusätzlich bezahlbare Kaufangebote für jeweils
eine Einheit jedes Rohstoffs mit bekanntem positivem Preis. Die vorhandenen
Mengen für Verwaltungsfehlbedarf und Verkäufe bleiben erhalten. Das gilt im
allgemeinen Aktionsraum und damit auch für lokale Bots und die Headless-
Simulation. Die Strategie entscheidet weiterhin anhand ihrer Reserven, ob
sie einen solchen Auftrag sinnvoll findet. Geldgrenzen, Duplikaterkennung,
Zuständigkeit und sämtliche Handelsregeln prüft weiterhin die Engine.
Es werden weder fehlende Waren noch Geld erzeugt. Fehlt ein Anbieter, bleibt
das Angebot ohne erfundene Lieferung offen.

`BotBaurohstoffHandelTest` prüft alle Rohstoffe auf einer Karte mit bekannten
Preisen, Bezahlbarkeit, sehr kleinen Geldbestand und identische offene
Angebote. Ein weiterer Test führt für jedes Profil den echten Koordinator
über mehrere Phasen: Der Bot beginnt ohne Ziegel, stellt selbst Kaufaufträge
und bekommt sie von einem ausdrücklich simulierten menschlichen Lieferanten
beantwortet. Der Lieferant verkauft nur vorhandene Ziegel; seine Phasen
werden mit regulären Aktionen abgeschlossen. Anschließend errichtet der Bot
einen Ziegelbrenner und verarbeitet eigenen Lehm. Der verbindliche
Endbestand enthält wieder mindestens zwei Ziegel. Der gespeicherte Ereignisverlauf rekonstruiert
denselben Endzustand. Das ist ein kontrolliertes Handelsszenario, kein
Beleg für die Erreichbarkeit aller Rohstoffketten auf der Tabletkarte.

Die längeren Testspiele protokollieren jetzt angenommene Handelsangebote mit
Bestand, Reserve, Profil und Kontostand. Ihre Schrittgrenze beträgt
`50 × maximaleRunde + 100`; die bisherigen Runde-12-Referenzen bleiben
erhalten, und ein eigener Lauf betrachtet Runde 24. Die Aufzeichnung trennt
technische Beobachtungsgrenzen weiterhin von regulären Spielenden.

Der Koordinatortest besteht für alle drei Profile nach jeweils 38 Schritten
in Runde 4; insgesamt beantwortet der Lieferant drei Einzelmengen-Aufträge.
Die normalen Runde-12-Partien erreichen ihre Beobachtungsgrenzen nach
375, 431 und 375 Schritten, die Runde-24-Partie nach 712 statt zuvor 598
Schritten. Alle Bots bleiben dort spielberechtigt; es gibt kein Ergebnis
und keine technische Pause. Ihre Abbau-Erträge sind in Runde 24 weiterhin
unverändert. Die mittlere Position hält 0,36 Mark statt null; das ist kein
Nachweis dauerhaft gesicherter Versorgung. Die zusätzlichen Angebote erhöhen
den Handlungsumfang, lösen aber auf dieser Karte den fehlenden Lehmnachschub
nicht. Die sechs Startanlagen enden weiterhin regulär in Runde 8, jetzt
nach 285 statt 273 Schritten. Der Unterschied der Schrittzahlen wird nicht
als Spielstärkengewinn ausgelegt.

Verifikation: **351 Tests** ohne Fehler oder übersprungene Tests, davon
Domain 260, Anwendung 64 und Simulation 27. Architekturprüfung und
`git diff --check` bestehen ebenfalls
(`/tmp/zentralbank-bot-bauhandel-gesamt.log`, 86 s).
Analyseausgaben liegen unter
`/tmp/zentralbank-bot-liquiditaet-baseline-analyse.txt` und
`/tmp/zentralbank-bot-bauhandel-gesamt-analyse.txt`.
Die Schleife bleibt aktiv. Offene Punkte sind die Beschaffung von
Verarbeitungseinsätzen, der tatsächliche Lehm-/Stahlnachschub sowie
Kaufentscheidungen wirtschaftlicher und aggressiver Profile oberhalb ihres
unmittelbaren Rohstoffbedarfs.


## Optimierungsschleife vom 13. November 2026: freiwillige Käufe auf den Bedarf begrenzen

Die letzten Handelsprotokolle enthalten neben notwendiger Versorgung auch
freiwillige Vorratskäufe. Beispielsweise akzeptierte ein Wirtschafts-Bot
13 weitere Nahrung bei Bestand 21 und berechneter Reserve vier. Ein günstiger
Gesamtpreis allein belegte damit noch keinen vorgesehenen Einsatz.

`BotStrategie` bewertet freiwillige Zukäufe nun für alle Profile nur bis zur
positiven Differenz aus bestehender Rohstoffreserve und aktuellem Bestand.
Unbenötigte Ware in einem Paket erhält keinen zusätzlichen Wert. Dadurch
können kostenlose Zugaben und Geschenke angenommen werden, während ein
überdimensioniertes Paket keinen höheren Preis allein durch seine Menge
rechtfertigt. Die Berechnung benutzt die bisher explizit geplante Reserve
für Verwaltung und Aufbau; sie ersetzt noch keine vollständige Planung aller
Verarbeitungs- oder Militäreinsätze.

Ist eine Verwaltungspflicht bereits im aktuellen Prozug ungedeckt, bleibt
für den betroffenen Rohstoff die bisherige Bewertung des ganzen Pakets
verfügbar. Eine bezahlbare Rettung soll nicht allein an der Paketgröße
scheitern. Engine-Prüfung, fällige Geldpflichten und Vergleich mit vorhandenen
Alternativen gelten dabei weiterhin. Die Änderung führt weder eine pauschale
Geldreserve noch neue Handelsverbote für Menschen ein.

Der Prozugplan wird innerhalb einer Entscheidung bedarfsgesteuert einmal
berechnet und für Verarbeitung, Preisvergleich, Import und Finanzierung
wiederverwendet. Alle Kandidaten dieser Entscheidung beziehen sich auf
denselben unveränderten Snapshot. Die vorhandenen Reserve-Lasttests bleiben
Teil der Prüfung; aus dieser Wiederverwendung wird keine ungemessene
Laufzeitverbesserung abgeleitet.

`BotHandelsBedarfTest` enthält vier Prüfungen über alle Profile: Ablehnung
bezahlter Nahrung bei voller Reserve und von Rohöl ohne geplanten Bedarf;
notwendige Einzelkäufe und Paketbewertung einschließlich kostenloser Zugaben;
weiterhin mögliche gedeckte Verkäufe und Schutz verkaufter Reserven; sowie
ein größeres Paket zur Deckung einer bereits fälligen Verwaltungspflicht.
Die Tests prüfen Kauf und Alternative mit der Engine. Beim akuten Fall ist
die Versorgung vor dem Kauf ungültig und danach ausführbar. Derselbe Vorrat
mit bereits gedecktem aktuellem Bedarf rechtfertigt den höheren Paketpreis
nicht. Die Koordinatorfolge Kauf → Bau → eigene Ziegelproduktion bleibt
unverändert als separate Regression bestehen.

Die drei Runde-12-Läufe erreichen weiterhin mit allen drei Bots die
Beobachtungsgrenze, jetzt jeweils nach 431 Schritten. Die Runde-24-Partie
benötigt 675 statt 712 Schritte; der reguläre Sechs-Anlagen-Lauf endet wie
zuvor in Runde 8, jetzt nach 291 statt 285 Schritten. Alle Läufe bleiben ohne
technische Pause. Die Handelsannahmen über dieselben fünf Vergleichsläufe
gehen von 37 auf 26 zurück; darin sind auch Reaktionen auf Kaufaufträge,
also Verkäufe, enthalten. Die Kennzahl ist kein Sieg- oder Renditemaß.

Die konkreten unnötigen Vorratskäufe entfallen. Ein globaler Liquiditäts-
oder Versorgungsvorteil ist dennoch nicht nachgewiesen: In der langen Partie
bleiben die Abbau-Erträge unverändert und die mittlere Position hat in
Runde 24 null statt zuvor 0,36 Mark. Im Sechs-Anlagen-Kontrolllauf hält der
Sieger am Ende 100,72 statt 107,95 Mark; veränderte Gegenangebote verändern
auch seine Verkaufserlöse. Die Regel wird deshalb als Korrektur der
belegten Bedarfsbewertung ausgewiesen, nicht als allgemeiner Spielstärken-
nachweis. Produktionsketten und ihre benötigten Einsätze müssen als eigener
geplanter Bedarf ergänzt werden, damit sinnvolle Investitionen nicht von
bloßer Vorratsspekulation abhängen.

Verifikation: **355 Tests** ohne Fehler oder übersprungene Tests, davon
Domain 260, Anwendung 68 und Simulation 27. Architekturprüfung und
`git diff --check` bestehen ebenfalls
(`/tmp/zentralbank-bot-bedarf-gesamt-final.log`, 87 s).
Der Analyseauszug liegt unter
`/tmp/zentralbank-bot-bedarf-gesamt-final-analyse.txt`.
Die Optimierungsschleife bleibt aktiv.


## Optimierungsschleife vom 13. November 2026: Einsatzstoffe vorhandener Verarbeiter beschaffen

Die bisherige Bedarfsbewertung kannte Verwaltung und Aufbaurohstoffe, aber
nicht den dafür nötigen Einsatz vorhandener Verarbeiter. Ein angeschlossener
Ziegelbrenner mit fehlenden Ziegeln und leerem Lehmlager hatte deshalb keinen
bewerteten Lehm-Kaufbedarf. Die allgemeine Aktionsliste enthielt solche
Einzelmengen-Aufträge bereits; die Strategie verwarf sie jedoch.

`mitProduktionsBedarf` ergänzt die bisherige Grundreserve nun um Einsatzstoffe
vorhandener aktiver, tatsächlich angeschlossener Verarbeiter. Die fehlende
Ausgabemenge bestimmt die nötigen Läufe; die aktuelle Anschlusskapazität
begrenzt den betrachteten Produktionszyklus. Bei mehreren Standorten werden
gleiche Einsatzmengen nicht einfach addiert, sondern je Rohstoff höchstens
die größte betrachtete Menge eingeplant. Bereits ausreichend vorhandene
Ausgaben, zerstörte oder unangeschlossene Anlagen und Rezepte ohne benötigte
Ausgabe erzeugen keinen zusätzlichen Bedarf. Grundbedarf und Einsatzbedarf
werden addiert: Verwaltungskohle wird nicht als gleichzeitig verfügbarer
Stahlofeneinsatz verrechnet.

Kaufbewertung, Kaufaufträge und Verkaufsschutz verwenden diese ergänzte
Reserve. Verarbeitung selbst schützt weiterhin die ursprüngliche Verwaltungs-
und Aufbaureserve; die dafür geplanten Einsatzstoffe dürfen verbraucht werden.
Damit wird gekaufter Lehm nicht durch seine eigene Einsatzreserve blockiert.
Beim Tausch von Einsatzstoffen gegen fertige benötigte Ware wird der
Einsatzbedarf auf der Engine-geprüften Vorschau neu berechnet. Erhaltene
Ziegel können den Lehmzweck bereits erfüllen; ein reiner Geldverkauf von
noch benötigtem Lehm bleibt dagegen gesperrt. Der zusätzliche Vorschau-
Bedarfsabgleich wird nur beim Rohstofftausch durchgeführt, nicht bei jedem
gewöhnlichen Geldkauf.

Vier neue Bedarfstests prüfen Fehlmengen, vorhandene Ausgaben, Anschluss-
kapazität und mehrere Standorte; Ausschluss zerstörter, getrennter oder
fachfremder Anlagen; zusätzlichen Einsatz bei gleichzeitiger Versorgung und
geschützten Lehmverkauf; sowie die Freigabe erledigten Einsatzbedarfs beim
Tausch gegen fertige Ziegel. Der positive Tausch wird mit der Engine angewandt.
Die bisherigen Reserve-Lasttests mit 600 Anlagen und 1.000 Kandidaten bestehen
weiterhin; die Ausgangsreserve wird pro Entscheidung nur einmal aufbereitet.

Der Koordinatortest beginnt zusätzlich für alle drei Profile mit vorhandenem
Ziegelbrenner, ohne Lehm und ohne Ziegel. Ein simulierter menschlicher Anbieter
besitzt Lehm und beantwortet regulär die Bot-Kaufaufträge. Nach zwei gelieferten
Lehm erreicht jeder Bot in Runde 3 nach 24 Schritten verbindlich wieder
mindestens zwei Ziegel. Die Ereignisfolge enthält mindestens zwei tatsächliche
Verarbeitungsläufe; Speichern und Rekonstruktion ergeben denselben Zustand.
Die bisherige Folge Kauf fertiger Ziegel → Bau → Verarbeitung bleibt mit allen
Profilen erhalten. Diese kontrollierten Lieferungen ersetzen keinen Anbieter-
nachweis auf der Tabletkarte.

Der neue Bedarf ist einstufig und auf vorhandene Verarbeitung begrenzt. Er
plant keine Gebäude aus dem Nichts, keine rekursiven Produktionsketten und
keine garantiert verfügbare Gegenpartei. Eine kommende Verarbeitung wird
weiterhin nicht als bereits erfüllte aktuelle Verwaltungspflicht gewertet.

Im Sechs-Anlagen-Kontrolllauf kauft die wirtschaftsorientierte mittlere
Position nun in Runde 2 und 3 jeweils einen Lehm mit ausgewiesener Einsatz-
reserve. Die Bewertung sinkt nach der ersten produzierten Ziegel bereits
von zwei auf einen benötigten Lehm. Das Spiel endet weiterhin regulär in
Runde 8, nach 295 statt zuvor 291 Schritten. Auf der Drei-Anlagen-Karte ohne
erreichbaren Lehmproduzenten verändern zusätzliche Bedarfsaufträge den
Rohstoffzufluss nicht: Die drei Profilreihenfolgen erreichen Runde 12 nach
je 449 statt 431 Schritten; die lange Partie erreicht Runde 24 nach 698
statt 675 Schritten. Alle dortigen Bots bleiben spielberechtigt, ohne
Ergebnis und ohne technische Pause. Die Abbau-Erträge und Geldbestände
in Runde 24 bleiben gegenüber der vorherigen Iteration gleich. Mehr
Aufträge und Verarbeitungseinsätze werden nicht als allgemeiner
Spielstärkengewinn gewertet.

Verifikation: **360 Tests** ohne Fehler oder übersprungene Tests, davon
Domain 260, Anwendung 73 und Simulation 27. Architekturprüfung und
`git diff --check` bestehen ebenfalls
(`/tmp/zentralbank-bot-einsatz-gesamt-final.log`, 96 s).
Die Analyse liegt unter
`/tmp/zentralbank-bot-einsatz-gesamt-final-analyse.txt`.
Die Schleife bleibt aktiv. Für weiteren Ausbau fehlen unter anderem
konkrete Projektmengen oberhalb der bisherigen Grundreserve, tatsächliche
Bezugsquellen und breiter gestreute Karten-/Seed-Vergleiche.


## Optimierungsschleife vom 13. November 2026: breitere Szenarien und nächste Standortversorgung

`BotSzenarioPartienTest` ergänzt acht Koordinatorpartien: Wirtschaft, Handel,
Schuldenkrise und vollständiges Kriegsszenario mit jeweils Seed 42 und 43.
Die Profile rotieren nach Seed. Die Beobachtungsgrenze liegt bei Runde 8
oder 500 Schritten; aktuelle Zustände und private Vorschauen werden aus dem
Speicherformat rekonstruiert und verglichen. Die Testauswertung trennt
reguläre Spielenden, technische Beobachtungsgrenzen und Botpausen.

Die erste Matrix endete in allen acht Fällen bereits in Runde 2. Dabei zeigte
sich ein Fehler der Trainingskartendefinition: Die kompakten Karten verwenden
das aktuelle Format 4, enthielten aber keine Vorkommensmetadaten. Ohne diese
ist dort Bergbau unmöglich. `KleineWirtschaftsBaseline` weist deshalb nun den
vorhandenen Gebirgsfeldern deterministisch Kohle, Lehm oder Eisenerz zu und
Wüstenfeldern Rohöl. Das erste vorhandene Gebirgsfeld direkt an jedem geplanten
Hauptbahnhof erhält Kohle. Gelände, Startpositionen, Geld und Rohstoffbestände
werden dabei nicht verändert. Fehlt im Umfeld Gebirge, wird weder eines
hinzuerfunden noch anderswo eine Versorgung garantiert. Reale Kartenvorlagen
behalten ihre eigenen Vorkommen.

Ein neuer Test prüft zehn kompakte Karten mit drei bis sieben Spielern und
zwei Seeds auf Reproduzierbarkeit, unveränderte Geländefolge und Startmittel,
Vorkommen an den passenden Terrainfeldern und legalen Kohleminenbau mit der
Engine. Die geänderten generierten Startzustände sind nicht direkt mit alten
Statistiken ohne diese Metadaten vergleichbar. Gespeicherte Episoden enthalten
ihren vollständigen damaligen Startzustand; die Korrektur ersetzt ihn nicht.

Nach alleiniger Korrektur der Kartendaten erreichen sieben der acht Partien
die Beobachtungsgrenze in Runde 8 ohne technische Pause. Das vollständige
Szenario mit Seed 43 endet weiterhin regulär in Runde 2. Diese Änderung ist
eine Reparatur der Testbasis und ausdrücklich kein Nachweis einer stärkeren
Botstrategie.

Eine separate Botprüfung zeigt eine zu grobe Zukunftsbewertung: `BotBauPlaner`
verlangte bisher je Rohstoff, dass entweder der Restbestand oder der gesamte
Abbau allein den nächsten Verwaltungsverbrauch deckt. Ein Versuch, einfach
beides zu addieren, reicht als Beweis nicht aus. Die ausgespielte Gegenprobe
zeigte, dass der Abbau beim Prozugbeginn zunächst in die Eigenversorgung des
zuständigen Standorts eingeht; erst dessen Überschuss wird nach Versorgung
ausgezahlt. Eine erwartete sofortige Gutschrift war daher falsch.

Für reguläre Bauprojekte prüft der Planer jetzt bei knappen Beständen einen
konkreten nächsten eigenen Prozug auf einer unveränderten Zustandskopie mit
fortgeschriebener Runde und Zug-ID. Die Engine bestimmt Eigenversorgung und
Pflichten. Danach werden ausführbare Standortversorgungen in bis zu 256
unterschiedlichen Mengen bereits versorgter Standorte untersucht. Gleiche
Mengen benötigen keinen erneuten Besuch, da die hier untersuchten Versorgungen
nur ihre festen Ressourcenbilanzen und den Versorgungsstatus verändern. Sind
alle Standortpflichten versorgt, ist diese Ressourcen-Vorschau gelungen.
Ein bereits ausreichender Vorrat für alle Brutto-Pflichten bleibt der schnelle
positive Fall. Runde-null-Bewertungen behalten ihre bisherige Behandlung.
Eine ausgeschöpfte Suche lehnt dieses Bauprojekt ab und beweist keine Insolvenz.
Verarbeitung, Handel und Finanzierung werden in dieser Zukunftssuche nicht
hinzuerfunden; sie ist kein vollständiger Plan für die gesamte nächste Phase.

Der neue Regressionstest baut einen Viehhof bei Hauptbahnhof und Hafen.
Zwei vorhandene Nahrung plus drei am Hauptbahnhof eigenversorgte Nahrung
tragen die nächste Verwaltung. Der Test beendet beide Spielerzüge, beginnt
den nächsten eigenen Prozug mit der Engine, versorgt beide Standorte und
schließt ihn erfolgreich ab. Nach Versorgung bleibt genau eine Nahrung.
Ohne vorhandene Nahrung wird dasselbe Bauprojekt abgelehnt. Damit prüft die
Regression die tatsächliche Abwicklung statt nur einer algebraischen Summe.
Die acht generierten Vergleichsläufe behalten nach dieser Botänderung die
Ergebnisse der zuvor reparierten Kartendaten; dort wurde kein zusätzlicher
Spielstärkengewinn beobachtet.

Die endgültige Matrix bestätigt 225 Schritte bis Runde 8 für beide
Wirtschaftsseeds, 229 für beide Handelsseeds, 164 für beide Schuldenseeds
und 172 für das vollständige Szenario mit Seed 42. Seed 43 endet im
vollständigen Szenario nach 69 Schritten regulär in Runde 2. Kein Lauf
pausiert technisch. Der Vorkommenstest prüft 44 legale Kohleminen auf
zehn Karten; bei sechs der untersuchten Hauptbahnhofumfelder gibt es kein
vorhandenes Gebirge, sodass dort auch keine künstliche Kohlefläche entsteht.
Die bestehenden Tablet-Vergleiche erreichen weiterhin Runde 12 beziehungsweise
24 nach 449 beziehungsweise 698 Schritten. Der Sechs-Anlagen-Lauf endet
unverändert in Runde 8, nach 299 statt 295 Schritten.

Verifikation: **363 Tests** ohne Fehler oder übersprungene Tests, davon
Domain 260, Anwendung 74 und Simulation 29. Architekturprüfung und
`git diff --check` bestehen ebenfalls
(`/tmp/zentralbank-bot-szenarien-gesamt.log`, 92 s).
Analyseausgaben liegen unter
`/tmp/zentralbank-bot-szenarien-baseline-analyse.txt`,
`/tmp/zentralbank-bot-szenarien-vorkommen-analyse.txt` und
`/tmp/zentralbank-bot-szenarien-final-BotSzenarioPartienTest.txt`.
Die Schleife bleibt aktiv; insbesondere das frühe Ende im vollständigen
Kriegsszenario mit Seed 43 und größere konkrete Ausbauprojekte bleiben
zu untersuchen.


## Optimierungsschleife vom 13. November 2026: Versorgung durch zwei bezahlbare Abbauanlagen

Die schrittweise Auswertung des vollständigen Kriegsszenarios mit Seed 43
zeigt zwei verschiedene Ursachen. Die zweite Position hat in ihrem
angeschlossenen Gebiet keinen legalen Viehhofkandidaten und wählt zunächst
Kohle und Holz. Die erste Position betreibt einen Hauptbahnhof und zwei Häfen;
nach deren erster Versorgung bleibt nur eine Nahrung für fünf Nahrung
Verwaltungsbedarf. Es gibt legale Viehhöfe und genug Material für zwei Anlagen.
Eine Anlage allein reicht jedoch nicht für die nächste Verwaltung, weshalb
der bisherige Planer den ersten Schritt verwarf. Stattdessen entstanden nur
Angebote und ein Waffenstillstandsangebot, bis die Versorgung scheiterte.

Für reguläre Abbauanlagen prüft `BotBauPlaner` jetzt bei fehlgeschlagener
Einzelschritt-Versorgung eine begrenzte zweite Anlage. Betrachtet werden
höchstens zwölf bereits angeschlossene, geeignete Abbaukandidaten, die eine
noch fehlende Versorgungsware liefern. Ihre Prioritäten werden einmal vor
der Sortierung berechnet. Der erste Bau ist bereits auf der Vorschau
angewendet; die Engine muss nun auch den zweiten Bau mit dem verbleibenden
realen Bestand erlauben. Erst danach muss die konkrete nächste Standort-
versorgung gelingen. Es werden keine Rohstoffe ergänzt, keine zukünftigen
Abbauerträge als Baukosten verwendet und keine Verarbeiter ohne Einsatzstoffe
angenommen. Die Suche ist auf zwei Anlagen begrenzt und kein Optimalitäts-
oder dauerhafter Tragfähigkeitsbeweis.

Die normale Strategie führt zunächst nur den ausgewählten ersten Schritt
aus. Auf dem nächsten aktuellen Snapshot wird wieder entschieden. Die
Bau-Begründung weist die geprüfte zweite Abbauanlage aus. Die Baufolge ist
keine atomare Transaktion gegenüber späteren gegnerischen oder menschlichen
Änderungen; alle tatsächlichen Aktionen werden weiterhin erneut geprüft.

Ein neuer Regressionstest verwendet Hauptbahnhof und zwei Häfen, eine Nahrung,
sechs Holz und vier Ziegel. Die Strategie beginnt mit einem Viehhof und wählt
anschließend einen zweiten. Beide Bauten werden mit der Engine angewandt;
Holz und Ziegel sind danach vollständig verbraucht. Der Test spielt den
Gegenspielerzug und den nächsten eigenen Prozug vollständig aus, versorgt
alle drei Standorte und schließt erfolgreich ab. Mit nur fünf Holz oder nur
drei Ziegeln wird die Folge abgelehnt. Die ältere Null-Nahrung-Gegenprobe
wurde auf Material für nur eine Anlage präzisiert: Mit Material für zwei
Anlagen ist diese Lage jetzt absichtlich lösbar und darf nicht pauschal
als ungültig festgeschrieben werden.

Im gepaarten Kriegsszenario mit Seed 43 führt der echte Koordinator nun die
Baufolge aus. Die Partie endet nach 95 statt 69 Schritten regulär in Runde 3
statt Runde 2. Die anderen sieben Szenario-/Seed-Kombinationen behalten ihre
vorherigen Ergebnisse. Das behebt den konkret nachgewiesenen Zweischritt-
Stillstand, garantiert aber noch keine langfristige Wirtschaft oder höhere
Siegquote: Danach fehlen weitere Produktions- und Handelsfortsetzungen.
Die vorhandenen detaillierten Traces dieses Szenarios erfassen dafür jetzt
Bestände, Phasen, gewählte Aktionen und verfügbare Bauarten.

Die abschließende Aufzeichnung bestätigt zwei Viehhöfe mit Anschlussstärke
drei beim ersten Bot. Der erste Schritt enthält die geprüfte Folgeanlage
in seiner Begründung; der zweite wird auf dem veränderten Snapshot normal
gewählt. Die alten langen Tabletpartien bleiben bei 449 Schritten bis
Runde 12 beziehungsweise 698 bis Runde 24 ohne Ergebnis. Der bisherige
Sechs-Anlagen-Kontrolllauf endet weiterhin regulär in Runde 8 nach 299
Schritten. Keine dieser Regressionen pausiert technisch.

Verifikation: **364 Tests** ohne Fehler oder übersprungene Tests, davon
Domain 260, Anwendung 75 und Simulation 29. Architekturprüfung und
`git diff --check` bestehen ebenfalls
(`/tmp/zentralbank-bot-zweierbau-gesamt.log`, 94 s).
Die ausführliche neue Szenarioauswertung liegt unter
`/tmp/zentralbank-bot-zweierbau-final-BotSzenarioPartienTest.txt`;
der Vorher-Lauf unter `/tmp/zentralbank-bot-krieg43-diagnose.txt`.
Die Schleife bleibt aktiv. Weiter offen sind wirtschaftlich ausführbare
Fortsetzungen nach dem ersten Versorgungsprojekt, dafür geeignete
Handelsquellen und Materialreserven über mehrere Bauschritte hinweg.


## Optimierungsschleife vom 13. November 2026: bedarfsgebundene Importe an angeschlossenen Häfen

Die Hafen-Diagnose des vollständigen Kriegsszenarios mit Seed 43 zeigt für
alle drei Spieler zu Beginn ihres Epizugs null Außenhandelspunkte und keine
legalen Importkandidaten. Die beiden Häfen des ersten Spielers sind nicht
mit dem Hauptbahnhof verbunden. Ein vorhandener Hafen allein ist keine
nutzbare Bezugsquelle. Die Szenariokarte wurde für diese Prüfung nicht
verändert und ihr Anschlussproblem nicht durch fiktive Importe umgangen.

Unabhängig davon fehlte der bisherigen Policy bei tatsächlich freiem Anschluss
eine Option: Sie importierte nur Ware für akute Prozugpflichten. Die bereits
berechnete Reserve für Baustoffe, Verarbeitungseinsätze und künftige Versorgung
konnte keinen optionalen Import begründen. `BotStrategie` erlaubt nun auch
solche Importe bis zur positiven Fehlmenge. Die gewählte Aktion wird vollständig
mit der Engine geprüft, einschließlich Verbindung, Preis und verfügbarem Geld.
Fällige Geldpflichten bleiben gedeckt. Akute Versorgung bleibt höher priorisiert;
ein ausführbares günstigeres Gegenangebot wird weiterhin vor einem Import
gewählt. Der allgemeine Aktionsraum erzeugt unverändert Einheitsmengen; nach
jeder tatsächlichen Einfuhr wird Bedarf und Bestand neu bewertet.

Für freiwillige Importe berücksichtigt die Policy zusätzlich einen bereits
bevorrateten Verarbeitungszyklus vorhandener aktiver, angeschlossener Anlagen.
Dafür muss die Brutto-Verwaltung im aktuellen Bestand gedeckt sein; Einsätze
werden erst nach Schutz der Grundreserve verteilt. Derselbe Input wird nicht
mehreren Anlagen gleichzeitig zugerechnet. Die Kapazität und noch benötigte
Ausgabemenge begrenzen die betrachteten Läufe. Ausgaben werden nicht gleich
wieder als Input einer weiteren gedachten Kette verwendet. Eine bereits
fällige Pflicht darf weiterhin sofort importiert werden, statt auf diesen
künftigen Verarbeitungsertrag zu warten. Diese Deckung vermeidet insbesondere
Lehmimporte mit anschließendem zusätzlichem Import derselben herstellbaren
Ziegel. Sie ist noch kein Preisoptimierer über alle Produktionsalternativen.

Fünf neue Importprüfungen decken Bedarf und Mengenobergrenze, fehlenden oder
zerstörten Anschluss, Budget, ein günstigeres ausführbares Gegenangebot,
fällige Zahlungen und zwei Koordinatorabläufe ab. Der Zahlungstest beginnt
einen echten Prozug mit zehn Mark fälliger Anleihezahlung: Ein ansonsten
legaler Import für 1,30 Mark wird bei 10,50 Mark Guthaben abgelehnt und bei
11,30 Mark erlaubt. Kein fälliger Betrag wird dafür als bereits bezahlt
angenommen.

Der erste Koordinatorablauf bietet einen einzigen freien angeschlossenen
Bauplatz, damit der ganze Ablauf bis zum Zugende beobachtet werden kann.
Alle drei Profile importieren Baustoffe, bebauen den Platz und ergänzen die
verbleibende Reserve. Ein bereits aus vorhandenen Einsätzen herstellbarer
Ziegelbestand wird danach nicht noch einmal eingeführt. Der zweite Ablauf
beginnt mit vorhandenem Ziegelbrenner und ohne Lehm; er importiert genau zwei
Lehm, keine fertigen Ziegel, und erreicht später einen verbindlichen Bestand
von mindestens zwei produzierten Ziegeln. Der Ereignisverlauf wird jeweils
rekonstruiert. Ein zusätzlicher Produktionsdeckungstest verhindert doppelte
Inputzuordnung bei zwei Anlagen und verwirft Ertragsannahmen ohne Inputs oder
ohne gedeckte Standortversorgung. Die bestehenden Reserve-Lasttests bleiben
unverändert Teil der Prüfung.

Im begrenzten Bauplatz-Test beenden alle drei Profile ihren Zug nach
15 Schritten mit acht Einheitsimporten und genau einer neu errichteten
Anlage. Die Kontrollbestände zeigen drei Holz und keinen erneut importierten
Ziegelvorrat, da dessen Herstellung bereits aus vorhandenem Lehm gedeckt ist.
Im Einsatztest werden genau zwei Lehm und keine fertigen Ziegel importiert;
die anschließende Produktion wird verbindlich gebucht.

Alle bisherigen Vergleichsergebnisse bleiben gleich: sieben neue Szenarien
bis zur Runde-8-Grenze, vollständiger Krieg mit Seed 43 regulär bis Runde 3
nach 95 Schritten, Tabletpartien bis Runde 12 beziehungsweise 24 nach
449 beziehungsweise 698 Schritten und Sechs-Anlagen-Kontrolle regulär in
Runde 8 nach 299 Schritten. Kein Vergleichslauf pausiert technisch. Für
Karten ohne nutzbaren Hafen ist damit keine Verbesserung belegt; insbesondere
bleiben die Hafenpunkte im untersuchten Kriegsszenario null. Die nächste
Planung muss einen real bezahlbaren Netzanschluss betrachten, bevor sie
Importe als Bezugsquelle verwenden kann.

Verifikation: **370 Tests** ohne Fehler oder übersprungene Tests, davon
Domain 260, Anwendung 81 und Simulation 29. Architekturprüfung und
`git diff --check` bestehen ebenfalls (`/tmp/zentralbank-bot-import-gesamt.log`,
96 s). Die danach ausschließlich sprachlich präzisierte Importbegründung
kompiliert ebenfalls (`/tmp/zentralbank-bot-import-begruendung.log`).
Die Vergleichsausgaben liegen unter
`/tmp/zentralbank-bot-import-final-BotSzenarioPartienTest.txt`,
`/tmp/zentralbank-bot-import-final-BotLangzeitPartieTest.txt` und
`/tmp/zentralbank-bot-import-final-BotImportBedarfTest.txt`.
Die Optimierungsschleife bleibt aktiv.


## Optimierungsschleife vom 13. November 2026: bestehende Häfen über Schienen erschließen

Die bisherige Schienenprojektsuche zielte vor allem auf neue Bahnhöfe. Ihre
Zielauswahl schloss bereits belegte Verwaltungsecken aus und reservierte
Baustoffe für einen neuen Standort. Ein bestehender, unverbundener Hafen
konnte deshalb keinen mehrschrittigen Anschluss begründen, wenn eine einzelne
Schiene noch keinen sofortigen Abbauertrag erschloss.

`BotHafenPlaner` ergänzt nun eine gezielte Suche für bestehende eigene intakte
Häfen im regulären Epizug. Voraussetzung sind fehlender Außenhandelszugang
und tatsächlich noch ungedeckter berechneter Importbedarf. Eine vorhandene
bevorratete Produktion wird wie bei der Importentscheidung berücksichtigt.
Bereits erfüllte Reserven rechtfertigen keinen Hafenanschluss allein aus
Selbstzweck.

Die Suche betrachtet höchstens sechs neue Landschienen. Bestehende intakte
Schienen werden in der geometrischen Wegsuche ohne neue Baukosten benutzt;
auch gemeinsam nutzbare fremde Schienen bleiben erhalten. Bis zu zwölf
kürzeste Hafenrouten werden nach Zahl neuer Schienen und Zielkoordinate
geordnet vollständig mit der Engine nachgespielt. Danach muss die tatsächliche
Außenhandelsauswertung mindestens einen freien angeschlossenen Hafen ergeben.
Ein bloß geometrischer Weg genügt nicht. Insbesondere kann eine Blockade den
Projektstart trotz vorhandenem Schienenweg verhindern.

Zum Projekt gehört auch die Wiederauffüllung des nach dem Bau noch benötigten
Rohstoffbestands. Alle geplanten Einfuhren werden mit den echten Preisen in
Einheitsmengen auf derselben Zustandskopie angewandt. Fehlende Marktpreise,
unzureichendes Importgeld oder zu wenig Holz beziehungsweise Stahl für die
ganze Verbindung verwerfen die Route. Bereits fällige Geldzahlungen bleiben
deckbar. Neue Schienen und Einfuhraktionen zusammen sind auf 64 begrenzt,
damit die anschließende Einfuhr keine unbeschränkte Prüfsequenz erzeugt.
Die Vorschau erzeugt keine Baustoffe und setzt keine späteren Importe vor
Fertigstellung des Hafenzugangs voraus.

Die Strategie vergleicht dieses Projekt mit dem bisherigen wirtschaftlichen
Schienenprojekt. Ausgewählt und tatsächlich ausgeführt wird jeweils nur der
erste Schritt. Die nächste Entscheidung berechnet auf dem aktuellen Snapshot
neu. Die Route ist daher keine atomare oder gegen gegnerische Änderungen
garantierte Transaktion und modelliert nicht alle bereits verbrauchten
Schritte der laufenden Koordinatorphase. Die Wegsuche berücksichtigt nur
kurze Schienenanschlüsse bestehender Häfen, keine neuen Hafenbauten oder
neuen Seewege. Sie beweist weder globale Unerreichbarkeit bei erfolgloser
Suche noch den preisoptimalen Netzanschluss.

Vier neue Prüfungen verwenden einen bestehenden Küstenhafen ohne Schienen:
Eine Verbindung über drei neue Schienen plus fünf Einheitsimporte wird
vollständig nachgespielt. Danach ist der Hafen wirklich außenhandelsfähig,
drei Holz und zwei Ziegel stehen bereit und von 100 Mark verbleiben exakt
93,50 Mark. 6,49 Mark reichen für die abschließende Einfuhr nicht; 6,50 Mark
reichen genau. Fehlendes Baumaterial, ein fehlender nötiger Marktpreis und
bereits gedeckter Ausgangsbedarf verhindern den Projektstart. Eine bestehende
gemeinsame Schiene reduziert den Neubau auf zwei Schienen. Eine gegnerische
Seeblockade bleibt trotz der möglichen Landverbindung ein Hindernis.

Der Koordinatortest bietet anschließend nur einen freien angeschlossenen
Bauplatz. Alle drei Profile stellen den Hafenanschluss her, führen Bedarf ein,
bebauen diesen Platz und beenden ihren Zug. Verbindlicher Zustand und aus dem
Speicherformat rekonstruierter Zustand stimmen überein. Die Prüfungen zeigen
die ausführbare Folge Anschluss → Import → Bau, nicht die langfristige
Tragfähigkeit einer beliebigen Hafeninvestition.

Die abschließende Prüfung bestand mit 374 Tests (260 Domäne, 85 Anwendung,
29 Simulation), ohne Fehler oder übersprungene Tests; die Architekturprüfung
war ebenfalls erfolgreich. Der Gesamtlauf dauerte 95 Sekunden; das Protokoll
liegt unter `/tmp/zentralbank-bot-hafen-gesamt.log`. Im Hafentest benötigen
alle drei Profile jeweils 18 Koordinatorschritte bis zum Zugwechsel.

Die bisherigen Vergleichspartien bleiben gegenüber der vorherigen Iteration
unverändert: Wirtschaft 225, Handel 229 und Schulden 164 Schritte jeweils bis
Runde 8 für beide Seeds; vollständig 42 erreicht Runde 8 nach 172 Schritten,
vollständig 43 endet regulär in Runde 3 nach 95 Schritten. Die drei langen
Kontrollen erreichen Runde 12 nach jeweils 449 Schritten, die verlängerte
Kontrolle Runde 24 nach 698 Schritten. Die Kontrolle mit sechs Startanlagen
endet regulär in Runde 8 nach 299 Schritten. Keine dieser Partien pausiert
technisch. Der nachgewiesene neue Hafenanschluss verbessert damit den gezielt
geprüften Engpass, liefert in diesen Vergleichspartien aber noch keinen
messbaren Fortschritt. Als nächster Analysepunkt bleibt die Sicherung von
Material für mehrstufige Produktionsprojekte nach dem ersten Nahrungsausbau.

## Optimierungsschleife vom 13. November 2026: Material für Versorgungsbaufolgen schützen

Der Bauplaner akzeptiert bereits zwei unmittelbar bezahlbare Abbauanlagen,
wenn erst beide zusammen die nächste Verwaltung versorgen. Die bisherige
Handelsreserve enthielt jedoch nur drei Holz und zwei Ziegel für eine Anlage.
Ein Verkauf konnte damit die zuvor mögliche zweite Anlage verhindern.

Die Grundreserve ergänzt nun im eigenen Epizug die zusammengezählten echten
Baukosten einer bestätigten Zweibaufolge. Im eigenen Prozug wird zunächst
mit der Engine versucht, den Prozug abzuschließen; nur bei tatsächlich
ausführbarem Abschluss wird auf dieser Zustandskopie dieselbe Baufolge geprüft. Die Suche prüft höchstens zwölf
erste Anlagen und je zwölf Folgeanlagen auf angeschlossenen, geeigneten
Flächen. Beide Bauten werden mit der Engine angewandt; anschließend muss die
bestehende begrenzte Versorgungssuche die nächste Verwaltung bestätigen.
Ist schon der Ausgangszustand versorgt, entsteht keine zusätzliche
Zweibaureserve. Eine erste Anlage, die allein die Versorgung sichert, wird
für die Zweibausuche übersprungen; eine andere gefundene Zweibaufolge kann
weiterhin eine Reserve begründen. Die Suche minimiert die Baukosten nicht. Fehlendes Material wird
nicht für die Suche ergänzt. Die Reserve bleibt auf eine gefundene Folge
beschränkt und beweist keine global günstigste Lösung. Bei noch nicht abschließbarem Prozug und außerhalb des eigenen Zugs
bleibt das bisherige Reserveverhalten bestehen.

Ein neuer Handelstest prüft alle drei Profile bei Hauptbahnhof und zwei
angeschlossenen Häfen: Zwei Viehhöfe sind nötig und mit sieben Holz und vier
Ziegeln möglich. Ein Holz darf verkauft werden, zwei Holz oder ein Ziegel
werden geschützt. Das wird sowohl im Epizug als auch nach wirklichem
Prozug-Beginn und Versorgung aller drei Standorte vor dem Abschluss geprüft. Bei nur fünf Holz wird keine unbezahlbare Zweibaufolge
reserviert. Nach dem ersten echten Bau sinkt die Reserve auf drei Holz und
zwei Ziegel. Die bestehende Bauprüfung spielt beide Anlagen und die folgende
Verwaltung vollständig nach.

Die abschließenden 375 Tests (260 Domäne, 86 Anwendung, 29 Simulation)
bestanden ohne Fehler oder übersprungene Tests; die Architekturprüfung war
erfolgreich. Protokoll: `/tmp/zentralbank-bot-baureserve-final.log`, Laufzeit
105 Sekunden. Die acht Szenariopartien und fünf langen Kontrollen erreichen
dieselben Runden, Schrittzahlen und Ergebnisse wie vor dieser Änderung;
keine pausiert technisch. Ein allgemeiner Spielstärkezuwachs ist damit nicht
belegt.

Die untersuchte Spur von vollständig 43 zeigt weiterhin einen Holzverkauf
des zweiten Bots im Prozug und danach nur eine Kohlemine. Seine unmittelbar
angebotenen Bauplätze enthalten keinen Viehhof; die zusätzliche Reserve
erzwingt deshalb zu Recht keine ungeprüfte Nahrungsbaufolge. Der Schutz vor
dem Prozug-Abschluss schließt die im gezielten Test belegte Phasenlücke,
löst aber keine fehlenden Standorte. Für die nächste Iteration bleibt zu
untersuchen, wie der Bot nach dem ersten Versorgungsausbau mit seinen
verbleibenden Baustoffen echte weitere Produktionsketten aufbauen kann.

## Optimierungsschleife vom 13. November 2026: lokale Eigenversorgung in der Reserve

Die weitere Analyse der stagnierenden Wirtschaft führte zur Handelsreserve:
Sie addierte für den nächsten Prozug den Bruttobedarf aller Standorte, obwohl
die Engine den örtlichen Abbauertrag bereits als Eigenversorgung abzieht.
Dadurch konnten eigenversorgte Bots vorhandene Ware unnötig zurückhalten
oder erneut einkaufen. Die nächste Verwaltungsreserve enthält jetzt nur den
Restbedarf je Standort. Verwendet wird dieselbe Zuordnung der Abbauerträge
zu Verwaltungsstandorten wie im echten Prozug. Ein Überschuss an einem
anderen Standort wird nicht pauschal gegengerechnet, weil dessen Auszahlung
erst nach seiner Versorgung erfolgt. Aktuell offene Verpflichtungen bleiben
zusätzlich geschützt. Die bisherige Aufbaureserve und die nachgespielte
Zweibaureserve bleiben bestehen.

Ein negativer Test deckte außerdem einen Fehler der gemeinsamen
Ertragsauswertung auf: Angeschlossene zerstörte Abbauanlagen wurden weiter
als Ertragsquellen gezählt. Die Auswertung ignoriert jetzt zerstörte
Abbauanlagen und zerstörte Verarbeitungsstandorte. Damit erhalten weder die
Engine noch die Bot-Reserve fiktive Eigenversorgung oder Verarbeitung aus
solchen Anlagen. Eine als verlassen markierte Anlage kann bei vorhandenem
Anschluss weiterhin nach den bestehenden Anschlussregeln aktiv sein.

Vier neue Prüfungen spielen die Engine mit einem Hauptbahnhof und örtlichem
Viehhof und Kohlemine: Alle drei Profile können den vollständigen vorhandenen
Nahrungs- und Kohlevorrat verkaufen und anschließend den nächsten Prozug
mit tatsächlicher Eigenversorgung abschließen. Fehlende und zerstörte Minen
schützen dagegen drei Kohle im Lager. Ein ferner Bahnhof behält seinen
örtlichen Restbedarf, obwohl der Hauptbahnhof einen Nahrungsüberschuss hat.
Ein zerstörter Ziegelbrenner liefert weder einen Verarbeitungsstandort noch
eine ausführbare Verarbeitungsaktion. Die Tests prüfen jeweils tatsächliche
Engine-Schritte und keine bloß globale Ertragssumme.

Der erste Gesamtlauf bestand mit 379 Tests und Architekturprüfung in
102 Sekunden. Er zeigte zugleich unnötigen Mehraufwand: Im Wirtschaftsszenario
42 entstanden 216 statt 168 Angebote, ohne zusätzliche Annahme und ohne
veränderte Endvorräte. Die Freigabe vorhandener Überschüsse allein ist deshalb
kein Beleg für bessere Wirtschaft.

Die Strategie prüft nun bei neuen Verkaufsangeboten an Bots, ob wenigstens
eine angebotene Ware beim Empfänger tatsächlich unter seiner Reserve liegt.
Bereits vorhandene, einsetzbare Verarbeitung wird wie bei der eigenen
Einfuhr berücksichtigt. Der Bedarf jedes Empfängers wird je Entscheidung
höchstens einmal berechnet. Ein Mensch als adressierter oder möglicher
Empfänger bleibt ein zulässiger Abnehmer. Auch Rundangebote unter ausschließlich
Bots benötigen wenigstens einen interessierten Bot. Das ist ein Bedarfsfilter,
keine Preis-, Geld- oder Annahmegarantie. Eingehende konkrete Angebote werden
weiterhin mit den vorhandenen Sicherheits- und Preisregeln bewertet.
Eine fünfte Prüfung unterscheidet gerichtete und Rundangebote, menschliche
Empfänger, Bots ohne Bedarf und einen Bot mit unversorgtem Hauptbahnhof.

Die bestehende Prüfung des Vorratsdrucks erwartete in einer vollständig
gespielten Partie in Runde vier zugleich freie Viehhof- und Kohleminen-
Bauoptionen. Mit verändertem Handelsverhalten war diese Voraussetzung nicht
mehr erfüllt. Die Einzelbewertung wird deshalb jetzt auf einem festen Netz
mit Hauptbahnhof, verbundenem Bahnhof und je drei Nahrung und Kohle aus
bestehender Produktion geprüft. Beide weiteren Bauoptionen bleiben vorhanden;
bei Kohlevorrat vier und Nahrung 100 muss Kohle Vorrang erhalten, bei Kohle
100 und Nahrung acht dagegen Nahrung. Sowohl Bewertungsreihenfolge als auch
ausgewählte und tatsächlich ausführbare Bauaktion werden weiter geprüft.
Die vollständigen Partien mit allen Profilrotationen bleiben zusätzlich Teil
des Gesamtlaufs.

Die abschließenden 380 Tests bestanden (260 Domäne, 91 Anwendung,
29 Simulation), ohne Fehler oder übersprungene Tests; die Architekturprüfung
war erfolgreich. Protokoll: `/tmp/zentralbank-bot-eigenreserve-final.log`,
Laufzeit 51 Sekunden. Der vollständige Testlauf allein ist kein isolierter
Laufzeitbenchmark.

Gegenüber dem Stand vor dieser Iteration sinken die Koordinatorschritte bis
Runde acht für beide Seeds von Wirtschaft 225 auf 57, Handel 229 auf 61 und
Schulden 164 auf 45. Das Wirtschaftsszenario errichtet weiterhin sechs Anlagen
und schließt alle 24 Prozüge ab; die 168 erfolglosen Verkaufsangebote entfallen.
Vollständig 42 benötigt 58 statt 172 Schritte bis Runde acht und enthält
jetzt einen tatsächlich angenommenen Handel. Vollständig 43 endet weiterhin
regulär in Runde drei, nach 54 statt 95 Schritten, mit zwei angenommenen
Handeln statt einem. Keine Partie pausiert technisch.

Die drei Profilrotationen der langen Kontrolle erreichen Runde zwölf nach
jeweils 205 statt 449 Schritten. Die verlängerte Kontrolle erreicht Runde 24
nach 348 statt 698 Schritten; alle drei Spieler bleiben aktiv. Die Kontrolle
mit sechs Startanlagen endet mit demselben Sieger regulär in Runde sieben
nach 179 Schritten statt zuvor Runde acht nach 299 Schritten. Das frühere
Ende ist kein Beleg für eine allgemein stärkere Strategie. Die erreichten
Produktionsketten bleiben in den Standardkontrollen weitgehend gleich;
der nachgewiesene Fortschritt besteht im korrekten Reservebedarf, dem
Ausschluss zerstörter Produktion und deutlich weniger erfolglosen Angeboten.
Als weiterer Analysepunkt bleibt die Erschließung fehlender Rohstoffquellen
und die Finanzierung zusammenhängender Bau- und Verarbeitungsketten.

## Optimierungsschleife vom 13. November 2026: bestehende Bahnhöfe anschließen

Die Untersuchung weiterer Rohstoffzugänge zeigte eine Lücke im
Wirtschaftsplaner: Er konnte eine einzelne Schienenlücke zu vorhandenem
Ertrag schließen. Bei längeren Strecken reservierte er jedoch Material für
einen neuen Bahnhof und schloss vorhandene Verwaltungsstandorte aus seinen
Zielen aus. Ein vorhandener Bahnhof mit Mine und zwei fehlenden Schienen
blieb deshalb selbst mit genau zwei Holz und zwei Stahl unerschlossen.

Vor der bisherigen Neubausuche prüft der Planer jetzt mehrschrittige
Landanschlüsse an vorhandene eigene intakte Verwaltungsstandorte. Eine
Null-/Eins-Wegsuche zählt bereits vorhandene gemeinsame intakte Schienen ohne
Baukosten und höchstens sechs neue Schienen. Bis zu zwölf Ziele werden nach
Streckenlänge und Position ausgewählt. Jede vollständige Schienenfolge wird
mit der Engine ausgeführt. Nur positiver zusätzlicher eigener Abbauertrag
und eine ausführbare nächste Verwaltung erlauben den Projektstart. Der
heuristische Nutzentest bewertet drei Runden zusätzlichen gewichteten Ertrags
gegen 180 Punkte je neuer Schiene. Das ist keine Geldrenditeberechnung oder
Garantie einer global optimalen Investition.

Wie bei der vorhandenen Wirtschaftsplanung wird jeweils nur die erste
Schiene tatsächlich ausgeführt und anschließend neu geplant. Es werden keine
zusätzlichen Baustoffe, Bahnhöfe oder zukünftigen Anlagen vorausgesetzt.
Die Suche behält nur kürzeste geometrische Wege; eine abgelehnte Strecke
beweist deshalb weder Unwirtschaftlichkeit aller Umwege noch globale
Unerreichbarkeit. Konflikte und Blockaden werden bei der vollständigen
Engine-Prüfung und der Ertragsauswertung berücksichtigt.

Drei neue Prüfungen verwenden einen bestehenden Hauptbahnhof, zwei bereits
vorhandene gemeinsame Schienen, einen abgetrennten Bahnhof und dessen
Kohlemine. Zwei neue Schienen stellen den Anschluss her, ohne neue
Bahnhofkosten; Eingangszustand und Zahl der Verwaltungsgebäude bleiben
unverändert. Zu wenig Holz oder Stahl, fehlender beziehungsweise zerstörter
Ertrag und fehlende Nahrung für die nächste Verwaltung verwerfen den Start.
Alle drei Profile führen den Anschluss im echten Koordinator aus. Der
anschließend vollständig ausgeführte Prozug verbraucht nur drei statt vier
Kohle aus dem Lager, weil die Mine den Bahnhof selbst versorgt. Der gespeicherte
und rekonstruierte Zustand stimmt mit dem tatsächlichen Zustand überein.

Die abschließenden 383 Tests (260 Domäne, 94 Anwendung, 29 Simulation)
bestanden ohne Fehler oder übersprungene Tests; die Architekturprüfung war
erfolgreich. Gesamtlauf: 54 Sekunden,
`/tmp/zentralbank-bot-bahnhof-gesamt.log`. Im gezielten Koordinatortest
benötigen alle drei Profile zwei Schienenaktionen und den Zugabschluss,
also drei Schritte. Anschließend bleiben nach echter Verwaltung 17 Kohle
statt 16 ohne Anschluss.

Die acht bisherigen Szenariopartien und fünf langen Kontrollen zeigen die
gleichen Schrittzahlen, Runden und Ergebnisse wie vor dieser Iteration;
keine pausiert technisch. Der gezielt nachgewiesene Anschlussfall wird damit
beherrscht, verbessert diese konkreten Startvorlagen aber nicht messbar.
Insbesondere bleibt die Lehmerschließung der langen Kontrolle ein anderes
Problem: Der diagnostizierte Weg benötigt drei neue Schienen und einen neuen
Bahnhof, damit mindestens vier Stahl statt der vorhandenen drei. Die neue
Planung verzichtet nur bei tatsächlich schon vorhandenen Bahnhöfen auf deren
Neubaukosten; sie ersetzt keine fehlenden Baustoffe für einen neuen Standort.

## Optimierungsschleife vom 13. November 2026: projektgebundene Baustoffbeschaffung

Der nächste Materialengpass zeigte eine weitere Planungslücke: Die allgemeine
Reserve erzeugte keinen Stahlbedarf für ein noch nicht ausführbares
Schienenprojekt. Lieferfähige andere Bots wurden deshalb nicht angesprochen.
Die Strategie kann nun genau eine Einheit Holz, Ziegel oder Stahl beschaffen,
wenn danach ein von der bestehenden Wirtschaftsplanung vollständig geprüftes
Schienenprojekt ausführbar wird. Eine schon mit vorhandenen Mitteln bewertete
Schienenfolge hat Vorrang vor dieser zusätzlichen Beschaffung.

Geprüft werden höchstens zwölf stabil sortierte Handelsaktionen: ein
vorhandenes reines Einheits-Verkaufsangebot, ein echter Einheitsimport oder
eine gerichtete Kaufanfrage an einen anderen Bot. Kaufpreise im Inland dürfen
den bisherigen berechneten fairen Preis nicht überschreiten. Bei Anfragen
werden Erstellung und anschließende Annahme auf derselben Zustandskopie mit
der Engine ausgeführt. Vor der Annahme muss die tatsächliche Strategie des
Lieferanten zwischen Annahme und Ablehnung die Annahme auswählen. Der
Lieferant muss also die Ware wirklich besitzen und seine eigene Reserve und
Preisbedingungen einhalten. Das beschafft keine erfundenen Baustoffe und
setzt keine bereits vorhandene Lieferzusage voraus.

Nach wirklicher Lieferung auf der Kopie muss das Geld des Käufers seine
bestehenden fälligen Geldpflichten weiterhin decken. Vorhandene Rohstoffe
dürfen nicht vermindert werden; Warentausch ist in dieser Erweiterung nicht
enthalten. Der Bauplaner prüft danach mit den tatsächlichen Restbeständen die
Schienenfolge einschließlich etwaigem Bahnhof und Mehrertrag. Nur die erste
Handelsaktion wird verbindlich ausgeführt, danach neu geplant. Eine auf der
Kopie getestete Annahme ist keine Garantie für eine spätere Partnerentscheidung
bei geändertem Spielstand. Eine vorhandene offene Anfrage derselben Ware
verhindert weitere projektgebundene Anfragen. Die Suche deckt weder mehrere
fehlende Einheiten noch mehrstufige Beschaffung oder neue Verarbeiter ab.
Höher bewertete normale Versorgungs- und Handelsaktionen behalten ihren Vorrang.

Vier neue Tests verwenden einen Hauptbahnhof, eine vorhandene Schiene, zwei
abgetrennte Kohleminen und genau fünf Holz, zwei Ziegel und drei Stahl. Ein
wirklich lieferfähiger Bot verkauft die fehlende vierte Stahleinheit. Erst
danach sind drei neue Schienen und ein neuer Bahnhof vollständig bezahlbar.
Der Koordinator führt diese gesamte Folge bei allen drei Profilen aus und
erschließt zwei Kohleertrag. Speicherrekonstruktion und tatsächlicher Zustand
stimmen überein. Ohne Lieferbestand, Geld, ausreichendes weiteres Baumaterial
oder intakten zusätzlichen Ertrag entsteht keine Anfrage. Ein vorhandenes
preiswertes Einheitsangebot kann direkt angenommen werden; ein überteuertes
Angebot wird abgelehnt. Bereits offene Anfragen werden nicht verdoppelt.

Der erste Gesamtlauf bestand mit 387 Tests und Architekturprüfung in
95 Sekunden. Die bisherigen Vergleichspartien blieben dabei unverändert.
Die mitprotokollierten fünf langen Partien zeigten jedoch zusätzlichen
Planungsaufwand: zusammen rund 63,5 Sekunden Koordinatorschrittzeit statt
24,9 Sekunden im vorherigen Lauf. Das ist eine Beobachtung dieser Läufe,
kein kontrollierter Benchmark. Als vermeidbare Arbeit erzeugte die
Beschaffungsprüfung nach simuliertem Handel den vollständigen Aktionsraum,
obwohl der Schienenplaner ausschließlich Schienenaktionen aus der Liste liest.
Die abschließende Fassung verwendet dafür die vorhandene typisierte
Engine-geprüfte Schienenabfrage. Bau-, Finanz- und Militärkandidaten werden
an dieser Stelle nicht mehr erzeugt; der geprüfte Schienenaktionsraum bleibt
erhalten.

Die abschließenden 387 Tests bestanden (260 Domäne, 98 Anwendung,
29 Simulation), ohne Fehler oder übersprungene Tests. Die Architekturprüfung
war erfolgreich; Gesamtlauf 77 Sekunden,
`/tmp/zentralbank-bot-beschaffung-final.log`. Alle drei Profile führen im
Beschaffungsfall Kaufanfrage, echte Lieferung, drei Schienen und neuen Bahnhof
in jeweils 14 Koordinatorschritten aus. Der erschlossene Kohleertrag beträgt
zwei; aktueller und rekonstruierter Zustand stimmen überein.

Alle acht bisherigen Szenariopartien und fünf langen Kontrollen behalten
ihre bisherigen Schrittzahlen, Runden und Ergebnisse; keine pausiert
technisch. Der konkrete Beschaffungsengpass wird damit beherrscht, ein
allgemeiner Spielstärkezuwachs ist nicht belegt. Die typisierte Abfrage
reduzierte die summierten protokollierten Schrittzeiten der langen Kontrollen
in diesem Lauf auf rund 47,9 Sekunden gegenüber zuvor 63,5 Sekunden mit
vollständiger Aktionsabfrage. Gegenüber rund 24,9 Sekunden vor Einführung der
Beschaffung bleibt zusätzliche Planungsarbeit sichtbar. Für eine weitere
Iteration sind insbesondere doppelte Projektprüfungen bei gleichwertigen
Handelsmöglichkeiten und der weiterhin stockende mehrstufige Materialaufbau
zu untersuchen.

## Optimierungsschleife vom 13. November 2026: doppelte Beschaffungsprüfungen sparen

Die zusätzliche Planungszeit der Beschaffung entstand auch durch wiederholte
Bauprüfungen nach gleichwertigen Einheitskäufen. Innerhalb einer einzelnen
Beschaffungssuche ändern die betrachteten reinen Käufe weder Karte noch
Konflikte, Zug oder die Standorte der Mitspieler. Der Bauplaner verwendet
andere Spieler für Standortkonkurrenz, nicht deren nach dem Handel veränderte
Konten oder Angebotslisten. Ein bereits erfolglos geprüfter, vollständig
gleicher Käuferdatensatz nach einer Lieferung benötigt deshalb innerhalb
dieser Suche keine zweite Bauprüfung. Der Schlüssel enthält auch Rohstoffe
und Geldkonto. Geänderte Käuferbestände oder Restkonten werden getrennt
geprüft; eine neue Suche besitzt keinen übernommenen Ergebnisspeicher.
Lieferfähigkeit und gegebenenfalls die tatsächliche Partnerentscheidung
werden weiterhin für jede Handelsaktion einzeln geprüft. Nur negative
Bauergebnisse werden wiederverwendet; die erste erfolgreiche Handelsaktion
bleibt maßgeblich.

Zusätzlich werden offensichtlich unbezahlbare reine Käufe vor ihrer
Simulation abgelehnt: Preis und fällige Geldpflichten müssen bereits im
Ausgangskonto gedeckt sein. Bei gezielten Anfragen muss der Lieferant die
eine geforderte Einheit tatsächlich besitzen. Die nachfolgende Engine-
Prüfung, die Strategie des Lieferanten und die Kontrolle nach Lieferung
bleiben bestehen. Diese Vorprüfungen finden nach der unveränderten Auswahl
von höchstens zwölf Kandidaten statt und verändern deren Reihenfolge nicht.

Zwei neue Prüfungen führen weiterhin echte legale Handels- und Bauprüfungen
aus und zählen nur deren Aufrufe. Zwei gleichwertige Lieferungen ohne
nutzbaren Ertrag erzeugen eine statt zwei Bauprüfungen. Nach Wiederherstellung
der Mine wird bei derselben Planerinstanz erneut geprüft und das mögliche
Projekt erkannt. Unterschiedliche Kaufpreise und damit Restkonten erzeugen
getrennte Prüfungen; ein unbezahlbarer Kauf benötigt keine Bauprüfung.

Die abschließenden 389 Tests bestanden (260 Domäne, 100 Anwendung,
29 Simulation), ohne Fehler oder übersprungene Tests. Die Architekturprüfung
war erfolgreich. Gesamtlauf 67 Sekunden,
`/tmp/zentralbank-bot-beschaffung-cache-gesamt.log`.

Der direkte Protokollvergleich zum vorherigen Lauf findet identische
wirtschaftliche und strategische Ergebnisse: 257 Zeilen der langen Partien
(Bestände, angenommene Handelsangebote und Endergebnisse), 93 Zeilen der
Szenariopartien (einschließlich der protokollierten Entscheidungen von
vollständig 43) und drei Beschaffungsergebnisse stimmen exakt überein.
Die acht Szenariopartien und fünf langen Kontrollen behalten ihre Runden,
Schrittzahlen und Ergebnisse; keine pausiert technisch. Alle drei Profile
führen Beschaffung und Bahnbau weiterhin in jeweils 14 Schritten aus.

Die summierten protokollierten Koordinatorschrittzeiten der fünf langen
Kontrollen sinken in diesem Vergleich von rund 47,9 auf 37,8 Sekunden,
das 95-Prozent-Quantil von 128,4 auf 83,7 Millisekunden. Diese Laufmessungen
sind kein kontrollierter Benchmark und beweisen keine allgemeine
Spielstärkeverbesserung. Die gezielten Aufrufzählungen belegen unabhängig
davon, dass gleichwertige erfolglose Projekte nicht doppelt berechnet werden.
Gegenüber der Fassung vor projektgebundener Beschaffung verbleibt weiterhin
zusätzliche Planungsarbeit; die mehrstufige Erschließung von Rohstoffen bleibt
ein weiterer strategischer Analysepunkt.

## Optimierungsschleife vom 13. November 2026: Nutzen vorhandener Verarbeitungsketten

Die weitere Untersuchung trennte eine verlockende Startänderung von einem
regulären Bewertungsfehler. Auf der Kontrollkarte konnten für jeden der drei
Spieler acht lehmnahe Hauptbahnhofpositionen vollständig mit der Engine
aufgestellt werden. Sie lieferten jeweils drei Holz, drei Nahrung und drei
Lehm. Eine ausdrücklich erzwungene lehmnahe Startvariante des ersten Bots
wurde anschließend bis Runde zwölf weitergespielt. Sie erhöhte die
Verarbeitung, der erste Bot schied aber aus. Diese Startauswahl wurde deshalb
nicht in die Strategie übernommen; die reguläre Startbewertung und deren
Determinismusreferenzen bleiben bestehen. Die zusätzliche Variante ist im
Test ausdrücklich als Eingriff in die Startauswahl gekennzeichnet und wird
nicht mit einer unveränderten normalen Partie gleichgesetzt.

Im regulären Bauplaner erhielten Lehm und Eisen bisher immer denselben
Grundnutzen von 90 Punkten, unabhängig von einer bereits angeschlossenen,
auf diese Einsätze wartenden Anlage. Die Bewertung ergänzt jetzt für diese
beiden Rohstoffe den nutzbaren Rezeptwert vorhandener Verarbeiter. Ein
zusätzlicher Wert entsteht nur, wenn ein angeschlossener nicht zerstörter
Verarbeiter vorhanden ist, dessen Ausgabevorrat unter dem Ziel liegt, der
betrachtete Einsatz nicht bereits einen vollständigen Zyklus deckt und die
übrigen Rezeptzutaten nach Abzug der Verwaltung aus Bestand oder vorhandenem
Abbau verfügbar sind. Die Ausgabe wird mit den bisherigen Grundgewichten
bewertet, die übrigen Einsätze werden abgezogen und der Rest auf eine Einheit
des betrachteten Inputs verteilt. Über mehrere Anlagen gilt das Maximum,
keine Addition derselben Einsatzchance.

Dieser Wert ersetzt gegebenenfalls das bisherige niedrigere Rohstoffgewicht;
er wird nicht zusätzlich zu einer nochmals bewerteten Verarbeitungsausgabe
gezählt. Der bisherige Ertragsdeckel und die unmittelbare Versorgungsbewertung
bleiben bestehen. Für Runde null wird der Zusatz nicht verwendet. Der Wert
ist eine begrenzte Bauheuristik, keine Zusicherung, dass alle Verarbeiter
später gemeinsam oder preisoptimal betrieben werden können. Tatsächliche
Bauten, nächste Verwaltung und Verarbeitung bleiben Engine-geprüft.

Drei neue Prüfungen verwenden versorgte Verwaltung, einen vorhandenen
Verarbeiter und einen einzigen freien angeschlossenen Bauplatz. Fehlender
Lehm für einen vorhandenen Brenner erhält Vorrang vor Eisen ohne Abnehmer.
Ein zerstörter Brenner, vorhandener vollständiger Lehmbestand oder bereits
ausreichender Ziegelvorrat erzeugt diesen Vorrang nicht. Für die Stahlfabrik
erhält Eisen nur bei zusätzlicher nutzbarer Kohle einen Rezeptwert; Kohle für
die Verwaltung wird nicht als Verarbeitungseinsatz vorausgesetzt. Alle drei
Profile bauen im echten Koordinator eine Lehmine, erhalten im folgenden
Prozug echten Lehm und verarbeiten ihn zu drei verbindlichen Ziegeln. Der
rekonstruierte Speicherzustand entspricht dem tatsächlichen Zustand.

Die abschließenden 394 Tests bestanden (260 Domäne, 105 Anwendung,
29 Simulation), ohne Fehler oder übersprungene Tests; die Architekturprüfung
war erfolgreich. Gesamtlauf 76 Sekunden,
`/tmp/zentralbank-bot-rohstoffkette-gesamt.log`. Im gezielten Kettentest
benötigen alle drei Profile sechs Koordinatorschritte bis zu drei
verbindlichen Ziegeln aus dem neu erschlossenen Lehm.

Die 257 protokollierten Wirtschafts-, Handels- und Ergebniszeilen der fünf
normalen langen Kontrollen und die 93 entsprechenden Szenariozeilen stimmen
mit der vorherigen Iteration überein. Die acht bisherigen Szenariopartien
behalten ebenfalls Schrittzahlen und Ergebnisse. Ein allgemeiner
Spielstärkezuwachs in diesen Vorlagen ist damit weiterhin nicht belegt.
Die gesonderte Startvariante erreicht Runde zwölf nach 202 Schritten, wobei
der lehmnah gestartete erste Bot ausgeschieden ist; sie ist ein negatives
Experiment und keine neue Strategie-Voreinstellung. Sie zeigt, dass reine
Baustofferschließung ohne tragfähige Kohleversorgung und Finanzierung die
Stagnation nicht löst. Weitere Planung muss diese Voraussetzungen gemeinsam
berücksichtigen, statt nur den Startstandort auf Lehm umzulenken.

## Optimierungsschleife vom 13. November 2026: Warentausch und rechtzeitige Antworten

Die lehmnahe Vergleichspartie zeigte weiterhin Produktion bei erschöpften
Geldkonten. Der normale Aktionsgenerator erzeugte bislang nur Geldkäufe und
Geldverkäufe, obwohl reine Warenpakete von der Engine bereits unterstützt
wurden. Der Bot ergänzt nun höchstens sechs gerichtete reine Tauschangebote
mit höchstens sechs Einheiten je Seite. Beide Partner müssen einen konkreten
ungedeckten Bedarf haben und die jeweilige Gegenseite einen vorhandenen,
nicht reservierten Überschuss. Vorhandene einsetzbare Verarbeitung wird beim
Bedarf berücksichtigt. Unter den kleinen ganzzahligen Mengen werden
wertgleiche Paare gesucht. Das ist kein vollständiger Tauschmarkt und löst
nicht jedes Verhältnis zwischen unteilbaren Rohstoffen.

Für reinen Warentausch gibt es einen gemeinsamen Wertvergleich ohne
Geldbuchung. Bekannte öffentliche Preise gelten weiterhin. Fehlende Preise
werden mit der bestehenden Gelände- und Rezeptbewertung auf einer festen
Recheneinheit von 100 Mark verglichen, unabhängig von den leeren oder
unterschiedlich gefüllten Konten der Partner. Dieser reine Zahlenmaßstab
erscheint niemals als Guthaben, Finanzierung oder Zahlungsaktion. Die bisherige
Preisberechnung für wirkliche Geldangebote behält ihr Verhalten. Gemischte
Geld-/Warenpakete verwenden ebenfalls weiterhin die bisherigen Preisregeln.

Die Strategie schützt eigene Reserven, begrenzt die verlangte Menge auf den
Bedarf und akzeptiert keine höher bewertete Abgabe für einen geringeren
Tauschnutzen. Reine Tauschanfragen können trotz einer noch offenen Geldanfrage
für dieselbe benötigte Ware entstehen. Ein Tausch für eine bereits akut
fehlende Versorgungsware wird vor der Insolvenzentscheidung angeboten.

Der Koordinatortest deckte außerdem eine Reihenfolgelücke auf: Der aktive Bot
konnte vor einer Antwort der anderen Bots zur Insolvenzentscheidung gelangen.
Bots mit einer noch unbeantworteten Offerte des aktiven Spielers reagieren
jetzt vor dessen nächstem eigenen Schritt. Bestehende Revisionsprüfungen,
Reserveschutz und die getrennte Behandlung menschlicher Antworten bleiben
bestehen. Die vorhandene Reaktionsliste verhindert wiederholte Antworten auf
dieselbe Angebots-ID.

Der erste Gesamtlauf bestand mit 398 Tests, zeigte aber viele Ablehnungen
und zusätzliche Schritte. Als zusätzlichen Schutz vor erneuter Vorlage einer
bereits abgelehnten Offerte schließt die Kandidatenauswahl jetzt ein in
demselben Zug ausdrücklich abgelehntes identisches Angebot aus:
Anbieter, Empfänger, Warenmengen und Geldbeträge müssen genau übereinstimmen.
Das gilt zentral auch vor der projektgebundenen Beschaffung. Geänderte Mengen
oder Preise sowie ein späterer Zug bleiben neu prüfbar.

Fünf neue Prüfungen führen zwei Lehm gegen zwei Kohle bei leeren Konten und
fehlenden öffentlichen Preisen aus. Geld und Rohstoffsummen bleiben korrekt.
Ohne gegenseitigen Bedarf, ohne lieferbaren Überschuss oder bei bereits
offenem identischem Tausch entsteht kein weiteres Angebot. Eine Geldanfrage
verhindert keinen reinen Tausch; ein überhöhter Warentausch wird abgelehnt.
Ein ausdrücklich abgelehntes unverändertes Angebot wird erst in einem neuen
Zug wieder berücksichtigt. Alle drei Profile führen im echten Koordinator
Angebot, Antwort und erfolgreiche akute Verwaltung durch, ohne Geld zu
erzeugen oder einen Spieler ausscheiden zu lassen. Speicherung und
Rekonstruktion ergeben denselben Zustand.

Die abschließenden 399 Tests bestanden (260 Domäne, 110 Anwendung,
29 Simulation), ohne Fehler oder übersprungene Tests. Die Architekturprüfung
war erfolgreich. Gesamtlauf 99 Sekunden,
`/tmp/zentralbank-bot-warentausch-final.log`. Im gezielten Rettungsfall
schließen alle drei Profile den Prozug in vier Koordinatorschritten ab;
beide Konten bleiben null. Keine Vergleichspartie pausiert technisch.

Die sechs Wirtschafts-, Handels- und Schulden-Szenarien behalten ihre
bisherigen Schrittzahlen bis Runde acht (57, 61 und 45 jeweils für beide
Seeds). Vollständig 42 benötigt jetzt 174 statt 58 Schritte, enthält jedoch
19 statt einer Handelsannahme, sechs statt vier Neubauten und drei
Verarbeitungen statt keiner. Vollständig 43 endet regulär in Runde vier statt
Runde drei, nach 162 statt 54 Schritten; 18 statt zwei Handelsannahmen werden
verbindlich ausgeführt. Diese Änderungen umfassen sowohl die neue
Tauschmöglichkeit als auch die rechtzeitigen Reaktionen und sind kein
isolierter Nachweis einer allgemeinen Spielstärkeverbesserung.

Die normalen langen Kontrollen erreichen Runde zwölf nach jeweils 395 statt
205 Schritten, die verlängerte Kontrolle Runde 24 nach 536 statt 348 Schritten.
Die Sechs-Anlagen-Kontrolle endet mit demselben Sieger in Runde sieben nach
297 statt 179 Schritten. Die gesonderte lehmnahe Startvariante errichtet 21
statt 17 Anlagen und enthält 21 statt 15 Verarbeitungen, der erste Bot
scheidet aber weiterhin aus. In den 49 protokollierten Handelsannahmen der
normalen langen Kontrollen ist kein reiner Warentausch enthalten. Der im
gezielten Test bewiesene Warentausch darf deshalb nicht als Ursache eines
allgemeinen Fortschritts dieser Kontrollen ausgegeben werden.

Der Wiederholungsschutz verändert die Vergleichswerte gegenüber dem ersten
Warentausch-Gesamtlauf nicht. Er sichert den gezielt geprüften Fall ab,
belegt aber keine Verringerung der vielen Ablehnungen in diesen Partien.
Vollständig 42 enthält 33 und vollständig 43 38 ausdrückliche Ablehnungen;
die lehmnahe Variante enthält 79. Die zusätzliche Reaktionsarbeit und die
Entstehung solcher aktuell nicht akzeptierten Angebote sind damit ein
konkreter nächster Analysepunkt. Die lehmnahe Startänderung bleibt weiterhin
ein ausdrücklich gekennzeichnetes Experiment.

## Optimierungsschleife vom 13. November 2026: erwartete Handelsannahme vorab prüfen

Die rechtzeitigen Antworten machten viele vormals nur auslaufende Offerten
zu ausdrücklichen Ablehnungen. Die Anbieterseite prüfte den eigenen Bedarf,
den Überschuss und teilweise den Bedarf des Empfängers, aber nicht dessen
vollständige Preis-, Paket-, Liquiditäts- und Reserveentscheidung.

Nach der bisherigen Bewertung und stabilen Sortierung werden neue Angebote
an Bots jetzt auf einer Zustandskopie mit der Engine erstellt. Der jeweilige
Empfänger erhält auf dieser Kopie ausschließlich die beiden Aktionen Annahme
und Ablehnung. Nur wenn die echte Strategie eine tatsächlich ausführbare
Annahme auswählt, bleibt die Offerte als nächste eigene Handlung geeignet.
Andernfalls wird der nächste bereits bewertete Kandidat geprüft. Bestehende
Angebote und die eigentliche Reaktionslogik bleiben erhalten. Die Prüfung
findet nur für die nach Rangfolge gerade betrachteten neuen Offerten statt,
nicht pauschal vorab für alle Kandidaten. Der Empfänger wird weder zu einer
Annahme gezwungen noch erhält er dadurch eine weitere eigene Angebotsplanung.

Bei einem adressierten oder möglichen menschlichen Empfänger wird keine
private Bot-Entscheidung vorweggenommen. Bei ausschließlich Bots muss
wenigstens einer aktuell annehmen können und wollen. Die Zustandskopie
veröffentlicht nichts, verbucht kein tatsächliches Geld und reserviert keine
Ware. Eine später veränderte Liquidität, andere Angebote oder eine neue
Karte werden bei einer neuen Entscheidung neu betrachtet. Die momentane
Vorschau ist deshalb keine zukünftige Liefer- oder Annahmegarantie.

Drei neue Prüfungen verwenden einen Verkäufer mit Überschuss und einen Bot,
dem genau eine Nahrung fehlt. Ein zu teures Einzelangebot und ein zu großes
Paket werden übersprungen; das passende Einzelangebot bleibt erhalten.
Ein geändertes Empfängerkonto wird neu geprüft. Menschen und Rundangebote mit
möglichem menschlichem Empfänger behalten ihre eigene Entscheidung. Alle
drei Profile veröffentlichen im echten Koordinator genau ein Angebot, wickeln
dieses ab und wechseln den Zug ohne eine Ablehnung. Bestände, Konten und
Speicherrekonstruktion stimmen mit dem tatsächlichen Handel überein.
Die vorhandenen Warentausch- und Baustoffbeschaffungstests bestehen weiterhin.

Die abschließenden 402 Tests bestanden (260 Domäne, 113 Anwendung,
29 Simulation), ohne Fehler oder übersprungene Tests. Die Architekturprüfung
war erfolgreich. Gesamtlauf 61 Sekunden,
`/tmp/zentralbank-bot-handelsvorschau-gesamt.log`. Alle drei Profile erstellen
im gezielten Koordinatortest genau ein angenommenes Angebot und wechseln
nach drei Schritten den Zug; es gibt keine Ablehnung.

In vollständig 42 bleiben alle 19 Handelsannahmen, sechs Neubauten und drei
Verarbeitungen erhalten. Die 33 Ablehnungen entfallen, die Schrittzahl bis
Runde acht sinkt von 174 auf 108. Vollständig 43 behält alle 18 Annahmen und
das reguläre Ende in Runde vier; die 38 Ablehnungen entfallen und die
Schrittzahl sinkt von 162 auf 86. Die übrigen sechs Szenarien behalten ihre
Schrittzahlen. Alle acht Szenarien besitzen exakt dieselben protokollierten
wirtschaftlichen Endzustände wie vor der Vorschauprüfung.

Die drei normalen langen Kontrollen erreichen Runde zwölf nach jeweils 165
statt 395 Schritten. Die verlängerte Kontrolle erreicht Runde 24 nach 254
statt 536 Schritten. Die Sechs-Anlagen-Kontrolle endet unverändert mit
demselben Sieger in Runde sieben nach 183 statt 297 Schritten. Die
lehmnahe Variante erreicht Runde zwölf nach 179 statt 337 Schritten und
behält alle 14 Handelsabschlüsse, 21 Anlagen und 21 Verarbeitungen; ihre
79 Ablehnungen entfallen. Der lehmnahe erste Bot scheidet weiterhin aus.

Ein direkter Protokollvergleich bestätigt 222 identische Wirtschaftszeilen
der langen und lehmnahen Kontrollen. Alle 49 protokollierten Handelsannahmen
der normalen langen Kontrollen stimmen nach Entfernen der neu nummerierten
Angebots-ID ebenfalls exakt überein. Keine Partie pausiert technisch.
Damit ist die Einsparung unnötiger Offerten bei erhaltenen Geschäften in
diesen Vergleichen belegt; sie löst weiterhin nicht die strategische
Stagnation oder das Finanzierungsproblem der lehmnahen Startvariante.

## Optimierungsschleife vom 13. November 2026: bedarfsgerechte Geld-Handelspakete

Die zusätzliche Spur der lehmnahen Variante zeigte unmittelbar vor dem
Ausscheiden keinen frei lieferbaren Kohleüberschuss mehr: Beide anderen Bots
besaßen jeweils nur die für ihre eigene Verwaltung reservierte Kohle. Ein
neues Tauschformat allein kann in diesem Zustand keine Kohle erzeugen.
Die nächste Untersuchung setzt deshalb früher bei der Materiallieferung an.
Der allgemeine Geldangebotsgenerator enthielt bisher meist nur eine Einheit,
den eigenen Fehlbestand oder den gesamten eigenen Überschuss. Beispielsweise
waren bei drei Lehm und einem fremden Zweierbedarf nur Einser- und
Dreier-Verkaufspakete vorhanden. Das zu große Paket scheiterte an der
Bedarfsbewertung, während die Einzellieferung die nötige Verarbeitung erst
über mehrere eigene Züge ermöglichte.

Die Bot-Auswahl ergänzt nun höchstens zwölf reine gerichtete Geldangebote
mit zwei bis sechs Einheiten. Berücksichtigt werden nur der tatsächliche
Bedarf eines Bot-Partners und vorhandene nicht reservierte Ware. Verkauf und
Kauf sind möglich. Eigene und fremde bestehende Verarbeitung wird wie beim
sonstigen Handel in die Bedarfsrechnung einbezogen. Die Menge wird durch
Lieferbestand, Bedarf und tatsächlich verfügbares Zahlerkonto nach Abzug
der aktuell erfassten Geldpflichten begrenzt. Bei zu wenig Geld wird nur eine kleinere
bezahlbare Paketmenge betrachtet. Vorhandene identische offene Offerten
werden nicht erneut erzeugt. Die bisherigen Einzelangebote bleiben verfügbar.

Passende gerichtete Mehrfachpakete an Bots erhalten einen kleinen
Bewertungsvorrang gegenüber Einzellieferungen. Dieser Mengenvorrang gilt
nur innerhalb des berechneten Bedarfs; Angebote an Menschen behalten die
bisherige Reihenfolge. Alle Kandidaten bleiben durch die Engine und die
bestehende Annahmevorschau geprüft. Der zusätzliche Mengenraum ist begrenzt,
keine globale Optimierung aller Paketgrößen oder Finanzierungsketten.

Drei neue Prüfungen zeigen die zuvor fehlende Zweiermenge bei einem
Dreierbestand, die entsprechende Kaufanfrage und die Grenzen bei zu wenig
Geld, zu wenig Ware oder eigenem reserviertem Verarbeitungseinsatz. Alle drei
Profile liefern im echten Koordinator zwei Lehm in einem angenommenen
Geschäft; der Empfänger verarbeitet die tatsächliche Lieferung im folgenden
Prozug zu zwei Ziegeln. Verbindliche Konten, Bestände und rekonstruierter
Speicherzustand stimmen überein. Annahmevorschau und die vorhandenen
Reservelasttests bestehen ebenfalls weiter.

Die abschließenden 405 Tests bestanden (260 Domäne, 116 Anwendung,
29 Simulation), ohne Fehler oder übersprungene Tests. Die Architekturprüfung
war erfolgreich. Gesamtlauf 61 Sekunden,
`/tmp/zentralbank-bot-handelspaket-gesamt.log`. Im gezielten Lieferungs- und
Produktionstest benötigen alle drei Profile sieben Koordinatorschritte bis
zu zwei tatsächlichen Ziegeln aus dem gelieferten Zweierpaket.

Die sechs Wirtschafts-, Handels- und Schulden-Szenarien behalten ihre
Schrittzahlen bis Runde acht. Vollständig 43 endet regulär in Runde fünf
statt vier nach 96 statt 86 Schritten; sechs statt fünf Anlagen und vier
statt keiner Verarbeitung werden errichtet beziehungsweise ausgeführt.
Vollständig 42 endet dagegen bereits regulär in Runde vier nach 76 Schritten,
statt nach 108 Schritten mit zwei aktiven Spielern Runde acht zu erreichen.
Alle 13 beziehungsweise 17 neuen Angebote dieser beiden Partien werden
angenommen; es entstehen keine ausdrücklichen Ablehnungen. Das veränderte
Ende ist kein isolierter Beleg einer stärkeren oder schwächeren Gesamtstrategie.

Die drei normalen langen Kontrollen erreichen Runde zwölf nach jeweils 161
statt 165 Schritten, die verlängerte Kontrolle Runde 24 nach 250 statt 254
Schritten. Die Sechs-Anlagen-Kontrolle endet mit demselben Sieger in Runde
acht statt sieben, weiterhin nach 183 Schritten. Die lehmnahe Variante
benötigt zehn statt 14 Handelsabschlüsse und 170 statt 179 Schritte bis Runde
zwölf; sie enthält 20 statt 21 Anlagen und unverändert 21 Verarbeitungen.
Der erste lehmnahe Bot scheidet weiterhin aus. Keine Partie pausiert technisch,
und die Speicherprüfungen bestehen. Die Paketlieferung schließt den gezielt
geprüften Mengenengpass, behebt aber nicht den globalen Kohlemangel dieser
Startvariante. Die gemeinsame Planung von Versorgungsausbau, Baustoffabgabe
und anstehenden Zahlungen bleibt ein nächster strategischer Analysepunkt.

## Optimierungsschleife vom 13. November 2026: bekannte nächste Geldzahlungen schützen

Die bisherige Geldreserve enthielt nur bereits festgestellte und noch nicht
beglichene Verbindlichkeiten des eigenen laufenden Prozugs. Freiwillige
Käufe konnten deshalb im Epizug oder außerhalb des eigenen Zugs Geld
verbrauchen, das für die nächste bekannte Zinszahlung oder Rückzahlung
benötigt wird. Größere Pakete machten diesen Unterschied besonders relevant.

Eine zusätzliche Reserve für freiwillige Ausgaben addiert jetzt die
bekannte Fälligkeit beim nächsten eigenen Zug. Für noch nicht handelnde
Spieler hinter dem aktiven Spieler gilt die laufende Runde; nach bereits
erfolgtem eigenen Zug gilt die nächste Runde. Das entspricht der bestehenden
Spielerreihenfolge und ihrem Rundenwechsel. Die Beträge stammen aus der
vorhandenen Fälligkeitsauswertung, einschließlich der tatsächlich aktuellen
Anleihebesitzer. Eine selbst gehaltene eigene Anleihe erzeugt keine Zahlung
an sich selbst. Laufende noch offene und nächste Zahlungen bleiben getrennt;
eine beglichene aktuelle Zahlung wird nicht nochmals als offen addiert.

Die Reserve gilt für freiwillige zahlungspflichtige Handelsannahmen und
Anfragen, freiwillige Einfuhren, Forderungskäufe sowie die geprüfte Hafen-
und Baustoffbeschaffung. Die Paketmenge wird entsprechend begrenzt.
Tatsächlich kostenlose Verarbeitung und Warenlieferungen werden dadurch
nicht wegen einer noch unterfinanzierten zukünftigen Zahlung blockiert.
Akute Käufe für aktuell fehlende Versorgungsrohstoffe schützen weiterhin nur
die laufenden Geldpflichten: Eine bereits ausführbare aktuelle Rettung soll
nicht allein an einer späteren, noch ungedeckten Zahlung scheitern. Es werden
keine erwarteten Verkaufserlöse, zukünftigen Kredite oder Zinsgewinne als
vorhandenes Geld angenommen. Die Vorschau betrachtet einen nächsten eigenen
Zug und ist keine vollständige Finanzplanung bis zu allen Fälligkeiten.

Vier neue Prüfungen verwenden eine bekannte nächste Rückzahlung von 100 Mark
bei einem Konto von 101 Mark. Ein freiwilliger Zweierkauf wird abgelehnt,
der Einserkauf bleibt möglich. Anschließend spielt die Engine den Zugwechsel,
den nächsten Prozug und die tatsächliche Rückzahlung vollständig durch.
Alle drei Profile behalten dafür die nötigen 100 Mark und bleiben aktiv.
Weitere Prüfungen unterscheiden aktuelle und nächste Zinsen, schützen eine
akute Nahrungsbeschaffung und führen die laufende Zahlung danach wirklich
aus. Spieler vor und nach ihrem aktuellen Zug sowie eine selbst gehaltene
Anleihe erhalten die jeweils passende Reserve. Pakete von zwei Einheiten
werden bei nur einer frei verfügbaren Mark nicht erzeugt; mit drei freien
Mark ist das passende Dreierpaket weiterhin möglich.

Der vorhandene Importtest prüft weiterhin die aktuellen zehn Mark Zinsen,
zusätzlich aber auch die nächsten zehn Mark: 11,30 Mark reichen deshalb
nicht für einen freiwilligen Import von 1,30 Mark, 21,30 Mark dagegen schon.
Die gesonderte akute Rettungsprüfung belegt, dass aktuelle Versorgung und
laufende Zinszahlung mit elf Mark weiterhin ausgeführt werden können.

Die abschließenden 409 Tests bestanden (260 Domäne, 120 Anwendung,
29 Simulation), ohne Fehler oder übersprungene Tests. Die Architekturprüfung
war erfolgreich. Gesamtlauf 61 Sekunden,
`/tmp/zentralbank-bot-geldreserve-gesamt.log`. Die gezielten Finanzprüfungen
führen die geschützte nächste Rückzahlung und die akute laufende Zahlung
jeweils tatsächlich mit der Engine aus.

Die sechs Wirtschafts-, Handels- und Schulden-Szenarien behalten ihre
bisherigen Schrittzahlen und Runden. Vollständig 43 bleibt bei 96 Schritten
und regulärem Ende in Runde fünf. Vollständig 42 endet weiterhin regulär in
Runde vier, nach 72 statt 76 Schritten; elf statt 13 Handelsabschlüsse werden
angenommen, bei unverändert sechs Anlagen und drei Verarbeitungen. Es gibt
keine ausdrücklichen Handelsablehnungen in diesen Vergleichen. Die fünf
normalen langen Kontrollen und die lehmnahe Variante behalten ihre bisherigen
Schrittzahlen, Runden und Ergebnisse; keine Partie pausiert technisch.

Ein allgemeiner Spielstärkezuwachs ist damit nicht nachgewiesen. Belegt ist
der konkrete Schutz bekannter nächster Zahlungen vor freiwilligen Ausgaben,
ohne eine ausführbare aktuelle Versorgungsrettung zu verhindern. Der
Kohlemangel der lehmnahen Variante bleibt bestehen. Eine gemeinsame Planung
von zusätzlicher realer Kohleproduktion und den dafür benötigten Baustoffen
bleibt ein weiterer strategischer Arbeitspunkt.

## Optimierungsschleife vom 13. November 2026: zusätzliche Verarbeitungskapazität bewerten

Die erweiterte Spur der lehmnahen Partie zeigte im regulären Spiel mehrere
weitere Ziegelbrenner desselben Bots. Der erste vorhandene Brenner konnte den
laufenden Lehmnachschub bereits verarbeiten. Während zusätzliche
Verarbeitungskapazität entstand, wurden Holz und Ziegel verbaut, die für
andere Gebäude oder Lieferungen nicht mehr zur Verfügung standen.

Bei einem Neubau desselben Verarbeitungstyps werden jetzt die tatsächlich
angeschlossenen, nicht zerstörten vorhandenen Standorte einbezogen. Die
zusätzlich bewertbaren Läufe werden durch den Mehrdurchsatz oberhalb ihrer
Kapazität und durch den noch ungedeckten Ausgabevorrat begrenzt. Für den
Ausgabebedarf wird auch berücksichtigt, dass der Neubau selbst Baustoffe aus
dem aktuellen Vorrat verbraucht. Bereits vorhandene Kapazität darf nicht
nochmals als vollständiger Nutzen des Neubaus zählen.

Die Einsatzrechnung verteilt vorhandene Vorräte auf drei Bewertungszyklen
und berücksichtigt den realen bestehenden Abbauertrag abzüglich des
Verwaltungsbedarfs aller drei Zyklen. Es werden weder spätere Käufe noch neue
Minen oder Kredite als vorhanden angenommen. Große endliche Vorräte können
weiterhin einen zweiten Betrieb rechtfertigen; bloß ein kurzfristiger Rest
über der schon vorhandenen Verarbeitungskapazität genügt nicht. Die
Rechnung ist eine begrenzte Investitionsheuristik, keine vollständige
Simulation sämtlicher Produktions- und Versorgungsreihenfolgen über drei
Runden. Der tatsächliche Bau und die bestehende nächste Versorgungsprüfung
bleiben zusätzlich Engine-geprüft.

Die Änderung betrifft nur zusätzliche Anlagen desselben Typs in regulären
Zügen. Der erste funktionsfähige Betrieb und die Startaufstellung behalten
ihre bisherige Behandlung. Zerstörte oder nicht nutzbar angeschlossene
Verarbeiter blockieren keinen Ersatz. Die vorhandenen Verarbeitungsstandorte
werden innerhalb eines Bauplaners einmal ermittelt und für Eingangs- und
Kapazitätsbewertung gemeinsam verwendet.

Vier neue Prüfungen verwerfen einen zweiten Brenner bei bereits ausreichender
Kapazität und nur drei laufenden Lehmeinheiten. Sechs laufende Lehmeinheiten
oder ein ausreichender endlicher Vorrat ermöglichen zusätzliche Kapazität;
ein zu kleiner endlicher Vorrat nicht. Ein zerstörter Brenner lässt einen
Ersatz weiterhin zu. Im echten Koordinator baut das wirtschaftsorientierte
Profil bei sechs laufenden Lehmeinheiten einen zweiten Brenner und produziert
im folgenden Prozug mit beiden Anlagen tatsächlich sechs Ziegel. Gespeicherter
und rekonstruierter Zustand stimmen mit dem ausgeführten Zustand überein.

Die abschließenden 413 Tests bestanden (260 Domäne, 124 Anwendung,
29 Simulation), ohne Fehler oder übersprungene Tests. Die Architekturprüfung
war erfolgreich. Gesamtlauf 60 Sekunden,
`/tmp/zentralbank-bot-kapazitaet-final.log`. Der gezielte Kapazitätstest baut
einen wirklich nutzbaren zweiten Betrieb und erzeugt nach neun
Koordinatorschritten sechs verbindliche Ziegel aus beiden Brennern.

Die sechs Wirtschafts-, Handels- und Schulden-Szenarien behalten ihre
Schrittzahlen bis Runde acht. Vollständig 43 bleibt bei 96 Schritten und
regulärem Ende in Runde fünf. Vollständig 42 endet weiterhin regulär in
Runde vier, jetzt nach 83 statt 72 Schritten, und enthält sieben statt sechs
Neubauten sowie neun statt drei Verarbeitungsaktionen. Die zusätzlichen
Schritte sind damit nicht bloß verworfene Handelsangebote; alle 13 Angebote
werden angenommen.

Die drei normalen langen Kontrollen erreichen Runde zwölf unverändert nach
161 Schritten, die verlängerte Kontrolle Runde 24 nach 250 Schritten. Die
Sechs-Anlagen-Kontrolle endet mit demselben Sieger regulär in Runde sieben
statt acht, nach 152 statt 183 Schritten. Die lehmnahe Variante erreicht
Runde zwölf nach 194 statt 170 Schritten, mit 21 statt 20 Anlagen und
34 statt 21 Verarbeitungsaktionen. Alle 15 Angebote werden angenommen.
Der lehmnahe erste Bot scheidet weiterhin aus; die beiden anderen Bots
behalten weiterhin nur drei Kohleertrag. Keine Partie pausiert technisch.
Ein allgemeiner Spielstärkezuwachs ist nicht bewiesen. Die Untersuchung
trennt jetzt aber unnötige zusätzliche Verarbeitungskapazität vom weiterhin
offenen Ausbau realer Kohlequellen und der gemeinsamen Baustoffversorgung.

## Optimierungsschleife vom 13. November 2026: akute Versorgung gegen Geld anfragen

Nach der bisherigen Handelsbewertung konnten reine Geld-Kaufanfragen mit
5800 Punkten unter einer bereits erlaubten Insolvenzentscheidung mit 9000
Punkten liegen. Die Engine berücksichtigt ausführbare vorhandene Angebote
bei der Rettungssuche, aber keine erst noch zu erstellende Offerte an einen
anderen Spieler. Ein Bot mit ausreichend Geld und einem tatsächlich
lieferfähigen Mitspieler konnte deshalb aufgeben, bevor er fragte.

Eine reine bezahlte Kaufanfrage für aktuell fehlende Versorgungsrohstoffe
wird jetzt vor der Insolvenzentscheidung bewertet. Der Vorrang gilt nur im
eigenen Prozug und nur für Mengen innerhalb des tatsächlichen aktuellen
Fehlbestands; frei gewählte zusätzliche Vorratskäufe erhalten diesen Vorrang
nicht. Vorhandene offene Verpflichtungen bleiben beim Geldbetrag geschützt.
Die bestehende Annahmevorschau verwirft Angebote, die kein adressierter Bot
aktuell ausführen und annehmen würde. Die rechtzeitige Reaktionsreihenfolge
lässt den Lieferanten vor der nächsten eigenen Insolvenzentscheidung antworten.

Ein bereits vorhandenes, preislich geeignetes Angebot für aktuelle Versorgung
hat Vorrang vor einer neuen Anfrage. So wird eine billigere tatsächliche
Lieferung nicht durch eine zusätzliche eigene Anfrage verdrängt. Die
bisherigen Preis-, Mengen- und Reserveschutzregeln für Annahmen bleiben
bestehen. Der Vorrang schafft weder Geld noch Rohstoffe und garantiert keine
Rettung, wenn zwischen Vorschau und Antwort die Voraussetzungen wechseln.

Vier neue Prüfungen verwenden einen Bot mit einer Kohle, zwei Mark und
aktuell drei Kohlebedarf. Ein anderer Bot kann zwei Kohle liefern und behält
seine drei reservierten Kohle. Alle drei Profile stellen das Zweierangebot,
der Partner nimmt es tatsächlich an, und die Verwaltung sowie der Prozug
werden verbindlich abgeschlossen. Beide Geld- und Warenkonten entsprechen
dem ausgeführten Kauf; der Speicherzustand wird identisch rekonstruiert.
Ohne Geld oder ohne lieferbaren Überschuss bleibt die Insolvenzentscheidung
möglich, statt eine Scheinrettung anzufragen. Ein vorhandenes günstigeres
Angebot wird zuerst genommen. Zwei Mark werden bei elf Mark Kontostand nicht
für eine Anfrage ausgegeben, wenn bereits zehn Mark fällige Zinsen bestehen.

Die abschließenden 417 Tests bestanden (260 Domäne, 128 Anwendung,
29 Simulation), ohne Fehler oder übersprungene Tests. Die Architekturprüfung
war erfolgreich. Gesamtlauf 61 Sekunden,
`/tmp/zentralbank-bot-akutkauf-gesamt.log`. Alle drei Profile führen im
gezielten Fall die bezahlte Kohleanfrage und die erfolgreiche Verwaltung in
vier Koordinatorschritten aus; der Lieferant behält seine drei geschützten
Kohle und das Käuferkonto enthält nach Zahlung korrekt null Mark.

Die acht bisherigen Szenariopartien, die fünf normalen langen Kontrollen
und die lehmnahe Variante behalten gegenüber der vorherigen Iteration ihre
Schrittzahlen, Runden und Ergebnisse. Keine Partie pausiert technisch.
Die Änderung schließt damit die im gezielten Test nachgewiesene vorzeitige
Aufgabe trotz lieferfähigem Partner, belegt aber keinen allgemeinen
Spielstärkezuwachs dieser Vergleichsvorlagen. Der fehlende reale
Kohleüberschuss der lehmnahen Variante kann durch eine anders priorisierte
Anfrage weiterhin nicht erzeugt werden. Für den weiteren Ausbau bleibt
insbesondere die Auswahl und Erschließung genügend ergiebiger Kohleflächen
zu untersuchen.

## Optimierungsschleife vom 13. November 2026: Kohledeckung der Startstandorte vergleichen

Die bisherige Startbewertung vergab einen festen Zusatzwert, sobald im
Hauptbahnhofgebiet irgendeine freie Kohlefläche vorhanden war. Eine einzige
Mine mit Anschlussstärke drei konnte aber einen Hauptbahnhof und Bahnhof
mit zusammen vier Kohlebedarf nicht vollständig decken. Zwei mögliche
Minen wurden bei der zusätzlichen Kandidatenauswahl kaum von einer
unterschieden.

Die begrenzte zusätzliche Auswahl von sechs kohlenahen Hauptbahnhofpositionen
ordnet nun Standorte mit bis zu zwei geeigneten freien oder vorhandenen
intakten Kohleminenflächen zuerst ein. Die bisherigen zehn allgemein
bestbewerteten Kandidaten bleiben im Vergleich. Die Bewertung einer
vollständigen Aufstellung berücksichtigt anschließend den bereits realen
Kohleertrag und die Anschlussstärken weiterer tatsächlich erreichbarer,
geeigneter freier Kohleflächen im vorhandenen Netz. Nur die bis zum eigenen
Verwaltungsbedarf nutzbare Menge erzeugt diesen Zusatzwert. Sobald diese
Deckung erreicht ist, werden keine weiteren Transportwege dafür berechnet.

Das ist eine Standortperspektive: Noch nicht errichtete Minen erzeugen keine
Rohstoffe und zählen nicht als tatsächliche Eigenversorgung. Der spätere
Bau muss weiterhin mit vorhandenen Baustoffen und gültigen Engine-Schritten
erfolgen. Die Bewertung ist weder eine Finanzierungsgarantie für alle
vorgesehenen Minen noch eine globale Optimierung aller Startpositionen.
Die vollständigen Startaufstellungen werden weiterhin mit der Engine geprüft.

Eine neue Kontrollpartie vergleicht zwei zulässige Hauptbahnhofpositionen
bei identischer Startausstattung. Links ist eine Kohlefläche erreichbar,
rechts sind es zwei. Die Bewertung wählt rechts. Beide Spieler stellen
ihre gesamte Startausstattung mit der Engine auf. Vor dem tatsächlichen
Minenbau bleibt der Kohleertrag null und der ursprüngliche Vorrat unverändert.
Nach dem regulären Prozug baut der Bot die beiden Minen mit den von Anfang an
vorhandenen sechs Holz und vier Ziegeln. Sechs tatsächlicher Kohleertrag
stehen vier Verwaltungsbedarf gegenüber. Nach einem weiteren vollständig
abgewickelten Umlauf wächst sein Kohlevorrat tatsächlich um zwei; kein
Spieler scheidet aus. Die drei bisherigen Referenzaufstellungen werden
weiterhin dreimal geordnet gehasht und vollständig nachgespielt; ihre
Referenzwerte bleiben unverändert.

Die abschließenden 418 Tests bestanden (260 Domäne, 129 Anwendung,
29 Simulation), ohne Fehler oder übersprungene Tests. Die Architekturprüfung
war erfolgreich. Gesamtlauf 72 Sekunden,
`/tmp/zentralbank-bot-startkohle-gesamt.log`. Der neue Kontrollfall führt den
späteren Minenbau und den nachfolgenden Verwaltungsumlauf tatsächlich aus;
der Kohlevorrat steigt dabei netto um zwei. Alle neun Referenzprüfungen der
drei bisherigen Startfälle behalten ihre bisherigen Hashwerte.

Die acht Szenariopartien und fünf normalen langen Kontrollen behalten ihre
Schrittzahlen, Runden und Ergebnisse. Die gesonderte lehmnahe Variante
verändert dagegen ihre weiteren Standorte: Die beiden anderen Bots erzeugen
am Ende jeweils sechs statt bisher drei Kohle pro Prozug. In Runde zwölf
halten sie 20 beziehungsweise 28 Kohle, ihre Konten sind wieder positiv.
Die Variante benötigt 153 statt 194 Schritte und enthält 16 statt 21 Anlagen.
Der lehmnahe erste Bot scheidet weiterhin aus; keine Partie pausiert technisch.

Die neue Spur präzisiert den nächsten Engpass: Bereits bei seiner ersten
Insolvenzentscheidung in Runde fünf besitzen die Partner sechs beziehungsweise
14 Kohle, bei jeweils nur einer reservierten Kohle. Er selbst hält 55,55 Mark,
sieben Ziegel, drei Lehm und acht Holz. Den Partnerreserven fehlen nur
Versorgungsvorräte, keine Baustoffe oder Verarbeitungseinsätze. Eine bloße
Erhöhung der Kohleproduktion erklärt diesen verbleibenden Ausfall damit
nicht mehr. Weitere Analyse muss die Zahlungsfähigkeit und die fehlende
Nachfrage der Handelspartner nach seinen vorhandenen Waren berücksichtigen.
Ein allgemeiner Spielstärkezuwachs ist nicht bewiesen; der in dieser Variante
zuvor fehlende zusätzliche Kohleabbau ist jedoch tatsächlich aufgebaut.

## Optimierungsschleife vom 14. November 2026: Weiterbauen nach erreichter Eigenversorgung

Die vorherige lehmnahe Kontrollpartie zeigte einen Nachfrageengpass: Nach
gedeckter Eigenversorgung entfiel bei den Handelspartnern der Baustoffbedarf,
obwohl noch wirtschaftlich bewertbare freie Felder im vorhandenen Netz lagen.
Die Grundreserve hält deshalb nun auch dann drei Holz und zwei Ziegel vor,
wenn der Bauplaner einen solchen Ausbau findet. Der bestehende
Verarbeitungsbedarf kann daraus beispielsweise zwei Lehm für einen bereits
vorhandenen Ziegelbrenner ableiten.

Die zusätzliche Suche prüft höchstens zwölf freie angeschlossene Felder,
geeignetes Gelände und die bestehende wirtschaftliche Anlagenbewertung.
Der nächste Verwaltungsumlauf muss vorher mit der Engine versorgbar sein.
Für diese Bedarfsabschätzung dürfen Baustoffe noch fehlen; sie werden weder
dem Bestand hinzugefügt noch als ausgeführter Bau gebucht. Bei der Berechnung
weiteren Verarbeitungsausstoßes wird ein hypothetischer Bestand nach Bau
bei null begrenzt: Fehlende Baustoffe dürfen keinen negativen Bestand und
damit künstlich höheren Ausgabebedarf erzeugen. Tatsächliche Beschaffung,
Verarbeitung und Bau bleiben jeweils reguläre Engine-Aktionen. Die Suche
umfasst hier freie Anlagenfelder im vorhandenen Netz, keine Finanzierung
neuer Bahnhöfe oder Schienenprojekte.

Drei neue Tests prüfen den Bedarf bei gedeckter Versorgung, seinen Wegfall
ohne freien angeschlossenen Bauplatz und die vollständige Beschaffungskette.
Im letzten Test kauft der Koordinator für jedes der drei Botprofile Lehm,
verarbeitet ihn zu Ziegeln, errichtet eine Stahlfabrik und erzeugt tatsächlich
sechs Stahl aus vorhandenen Einsatzstoffen. Alle Profile benötigen jeweils
19 Schritte; niemand scheidet aus, keine technische Pause tritt auf, und der
gespeicherte Zustand lässt sich unverändert wiederherstellen.

Der abschließende Gesamtlauf besteht mit 421 Tests (260 Domäne, 132 Anwendung,
29 Simulation), ohne Fehler oder übersprungene Tests. Die Architekturprüfung
besteht ebenfalls. Laufzeit 74 Sekunden;
`/tmp/zentralbank-bot-aufbaureserve-final.log`.

Die fünf normalen langen Kontrollen behalten ihre bisherigen Ergebnisse:
dreimal Runde zwölf nach 161 Schritten, einmal Runde 24 nach 250 Schritten
und das reguläre Ende der Sechs-Anlagen-Startkontrolle in Runde sieben nach
152 Schritten. Die gesonderte lehmnahe Variante läuft jetzt 187 statt 153
Schritte bis Runde zwölf. Sie enthält 19 statt 16 Anlagen, 26 statt 15
Verarbeitungsaktionen und zwölf statt vier angenommene Handelsangebote.
Beide verbleibenden Handelspartner bauen Stahlproduktion auf und halten
jeweils neun Stahl, davon sechs neu erzeugt. Der erste Bot scheidet weiterhin
aus. Sein wirtschaftlicher Ausfall ist mit dieser Änderung nicht gelöst.

Die acht generierten Szenarien laufen ohne technische Pause. Wirtschaft
benötigt für die Seeds 42/43 nun 103/93 Schritte bis Runde acht, Handel
107/97 Schritte und Schulden bei Seed 42 insgesamt 91 Schritte. Schulden
bei Seed 43 endet bereits in Runde vier nach 50 Schritten mit zwei
Ausscheidenden; zuvor lief diese Partie bis Runde acht. Die vollständigen
Szenarien behalten ihre natürlichen Enden in Runde vier/fünf nach 83/96
Schritten. Zusätzlicher Aufbau führt somit zu anderen Ausgaben und teilweise
früherem Ausscheiden; eine allgemeine Verbesserung der Spielstärke ist
nicht nachgewiesen. Als nächste Analyse bieten sich die Ausgaben vor dem
frühen Ende der Schuldenpartie und der verbleibende Versorgungsengpass des
lehmnahen ersten Bots an.

## Optimierungsschleife vom 14. November 2026: Holzaufbau vor dem Verbrauch der letzten Bausätze

Die vollständige Aktionsspur der Schuldenpartie mit Seed 43 erklärt deren
früheres Ende: Der dritte Bot verkaufte bereits vor seinem ersten eigenen
Zug drei seiner sechs Holz an den zweiten Bot. Seine verbleibenden Baustoffe
flossen in eine Kohlemine. Ohne eigenen Holz- oder Nahrungsertrag konnte er
anschließend keinen Viehhof bauen. Eine einmalige Nahrungslieferung half
nur vorübergehend; trotz 95 Mark scheiterte seine Verwaltung später an
fehlender Nahrung. Der zweite Bot war inzwischen selbst ohne Nahrungsüberschuss.

Der Bauplaner sucht deshalb einen begrenzten Aufbau aus Förster und einer
benötigten Abbauanlage. Besteht danach noch eine Ertragslücke der Verwaltung,
muss zusätzlich ein eigener nachfolgender Prozug mit vorhandenen Vorräten,
tatsächlichem Ertrag und fälligen Zahlungen ausführbar sein. Anschließend
muss eine bezahlbare dritte Abbauanlage die verbleibende Ertragslücke decken.
Die bestehenden Prüfungen von Transport, Gelände, Baukosten und der nächsten
Verwaltung gelten weiterhin. Jeweils höchstens zwölf Försterfelder und zwölf
zweite Zielfelder werden untersucht; die bestehende begrenzte Folgesuche
prüft den dritten Bau. Das ist keine vollständige Suche aller Ausbaufolgen.

Bei höchstens zwei vorhandenen Holzbausätzen erhält der erste Förster dieses
bewiesenen Plans Vorrang vor anderen Anlagen. Die Baustoffreserve schützt
den Plan auch bei Angeboten während fremder Züge. Dafür wird der bevorstehende
eigene Prozug ausschließlich auf einer Kopie mit korrekter Runde nachgespielt.
Fehlende Vorräte, neue Kredite oder erwartete Handelslieferungen werden nicht
eingesetzt. Für den dritten Bau wird nur der tatsächlich erzeugte Nachschub
abgezogen. Im Kontrollfall werden daher sechs Holz und sechs Ziegel geschützt:
Die drei zusätzlichen Holz für den Viehhof entstehen erst im Folgezug.
Weiterer Holzvorrat bleibt handelbar. Nach jedem echten Schritt wird neu
geplant; eine Veränderung durch Mitspieler kann die Vorschau weiterhin überholen.

Vier neue Anwendungstests decken den Schutz vor vorzeitigem Verkauf für alle
drei Profile, den Verkauf ausschließlich überschüssigen Holzes sowie negative
Fälle ohne Wald, Baumaterial, Folgeziegel oder versorgbaren Prozug ab. Die echte
Kontrollpartie läuft für jedes Profil 19 Schritte bis Runde vier. Der Bot
errichtet den Förster, ergänzt Kohle- und Nahrungsproduktion und erreicht
jeweils drei tatsächlichen Ertrag dieser drei Rohstoffe. Niemand scheidet aus;
Speichern und Wiederherstellen ergeben denselben Zustand. Die Szenarioprüfung
sichert außerdem ausdrücklich die beiden schuldenfreien Bots des Seeds 43
bis Runde acht samt eigener Holz-, Nahrungs- und Kohleproduktion ab.

Der endgültige Gesamtlauf besteht mit 425 Tests (260 Domäne, 136 Anwendung,
29 Simulation), ohne Fehler oder übersprungene Tests. Die Architekturprüfung
besteht ebenfalls. Laufzeit 74 Sekunden;
`/tmp/zentralbank-bot-holzaufbau-final.log`. Die neue Aktionsspur und die
Partienauszüge liegen unter `/tmp/zentralbank-bot-holzaufbau-final-*.txt`.

Alle acht generierten Szenarien erreichen diesmal Runde acht ohne technische
Pause. Die Schrittzahlen für Seeds 42/43 sind Wirtschaft 69/63, Handel 73/67,
Schulden 53/49 und vollständig 101/108. Die Schuldenpartie mit Seed 43 endet
somit nicht mehr in Runde vier. Ihre beiden schuldenfreien Bots halten jeweils
100 Mark und 18 Holz; beide sind aus eigener Produktion versorgt. Der erste,
anfangs mittellose Schuldner scheidet weiterhin aus. Die fünf normalen langen
Kontrollen und die gesonderte lehmnahe Variante behalten gegenüber der
vorherigen Schleife ihre Schrittzahlen, Runden und Ergebnisse unverändert.
Insbesondere bleibt auch der dortige Ausfall des ersten Bots bestehen.

Die längere Lebensdauer ist ein konkret belegter Versorgungserfolg, aber kein
Beleg für allgemein höhere Spielstärke oder nachhaltiges Industriewachstum.
In der untersuchten Schuldenpartie verbrauchen die überlebenden Bots ihre
sechs Anfangsziegel vollständig für Förster, Kohlemine und Viehhof. Trotz
wachsendem Holzvorrat fehlt danach Material für den ersten Ziegelbrenner.
Dort findet keine Verarbeitung statt. Der nächste Analysepunkt ist deshalb
der Ziegelaufbau beziehungsweise Handel vor diesem gemeinsamen Engpass,
zusammen mit der weiterhin fehlenden Liquidität des ersten Schuldners.

## Optimierungsschleife vom 14. November 2026: Warenverkauf vor Zahlungsunfähigkeit

Die weitere Untersuchung des mittellosen Schuldners ergab drei zusätzliche
Hindernisse. Baustoffe blieben für späteren Ausbau reserviert, obwohl Geld
für bereits bekannte Zahlungen fehlte. Eine Handelsannahme verlangte auch
bei einem positiven Erlös sofort den gesamten aktuell fälligen Geldbetrag;
mehrere kleine Verkäufe waren dadurch ausgeschlossen. Außerdem standen
Verkaufsangebote und ihre Annahme in der Bewertung hinter der Insolvenz.

Wenn das Konto laufende offene und die bekannte nächste Zahlung nicht deckt,
entfällt deshalb vorübergehend der zusätzliche Baustoffbedarf. Die lokalen
Nettoanforderungen der nächsten Verwaltung und die aktuell noch offenen
Versorgungspflichten bleiben geschützt. Bestehende Verarbeiter behalten die
für diese Versorgung nötigen Einsätze. Bei gedeckten Zahlungen gelten die
normalen Aufbaureserven einschließlich des Försterplans weiter.

Die Sicherheitsprüfung erlaubt nun schrittweise Einnahmen und kostenlose
Verarbeitung, ohne dafür bereits den gesamten aktuellen Fehlbetrag zu
verlangen. Ausgaben behalten die bisherigen Geldgrenzen. Sinnvolle reine
Warenverkäufe für bekannte Zahlungen erhalten Vorrang vor der Insolvenzaktion;
Kaufpreise, reale Bestände, die Engine-Prüfung und die Vorschau der Botantwort
bleiben maßgeblich. Die neue Priorität gilt für erstellte und angenommene
Handelsangebote. Sie erweitert nicht die bisherige Export- oder Kreditstrategie.

Ohne öffentlichen Preis konnte ein Bot mit null Geld bisher überhaupt keine
Geldpreisvorstellung bilden: Die bestehende private Berechnung skaliert mit
seinem Kontostand. Für reine Verkäufe darf die Anwendung bei fehlendem eigenen
Preis nun die berechenbare Preisvorstellung des konkreten zahlenden Partners
verwenden. Das gilt auch für die Bewertung einer eingehenden Kaufanfrage.
Der allgemeine Preisrechner und öffentliche Marktpreise werden nicht verändert.
Die zusätzlichen gerichteten Verkaufsangebote umfassen in diesem Fall auch
einzelne Einheiten; insgesamt bleiben es höchstens zwölf Vorschläge und sechs
Einheiten je Vorschlag. Zwei mittellose Partner erhalten dadurch weder einen
Preis noch Geld. Ein tatsächlicher Erlös wird ausschließlich vom Käuferkonto
auf das Verkäuferkonto übertragen.

Fünf neue Tests prüfen die Freigabe von Baustoffen bei unterdeckten Zahlungen,
ihren Schutz bei ausreichendem Konto, den Schutz tatsächlich benötigter
Nahrung, die Preisbewertung ohne eigenes Geld und den vollständigen
Koordinatorablauf. Zwei angenommene Einzelverkäufe zu je drei Mark finanzieren
in einem Kontrollfall einen echten Zins von fünf Mark. Der Schuldner behält
eine Mark, das Käuferkonto sinkt von 100 auf 94 Mark. Das funktioniert für
alle drei Profile, obwohl der erste Verkauf allein die fälligen fünf Mark
noch nicht deckt. Ohne öffentliche Preise werden Angebot und Gegenanfrage
zum berechneten Partnerpreis geprüft; Geldbestände bleiben erhalten.

Die gesonderte Produktionskontrolle verwendet ausdrücklich einen öffentlichen
Ziegelpreis von sechs Mark. Zwei verkaufte Ziegel liefern zwölf Mark und
überbrücken zwei tatsächlich gezahlte Zinsen von jeweils fünf Mark. Der
Käufer errichtet mit den gelieferten Ziegeln einen Brenner und erzeugt aus
vorhandenem Lehm tatsächlich drei neue Ziegel. Alle drei Profile erreichen
das nach 15 Schritten in Runde zwei, ohne Ausscheiden oder technische Pause;
der Schuldner hält dann zwei Mark. Speichern und Wiederherstellen ergeben
denselben Zustand. Ein Verkaufserlös von nur sechs Mark hätte zwar die erste
Zahlung gedeckt, aber ohne weitere Nachfrage nicht die zweite. Auch diese
Grenze zeigte die erste Fassung der Kontrollpartie tatsächlich.

Der Gesamtlauf besteht mit 430 Tests (260 Domäne, 141 Anwendung,
29 Simulation), ohne Fehler oder übersprungene Tests. Die Architekturprüfung
besteht. Laufzeit 78 Sekunden;
`/tmp/zentralbank-bot-zahlungsverkauf-gesamt.log`. Die abschließenden Auszüge
liegen unter `/tmp/zentralbank-bot-zahlungsverkauf-final-*.txt`.

Die acht kurzen Szenarien behalten ihre bisherigen Schrittzahlen und Ergebnisse
bei; alle erreichen Runde acht ohne technische Pause. Auch die lehmnahe
Variante bleibt bei 187 Schritten bis Runde zwölf mit 19 Anlagen und dem
Ausfall des ersten Bots. Drei normale lange Kontrollen bleiben bei 161
Schritten bis Runde zwölf. Die 24-Runden-Kontrolle benötigt jetzt 276 statt
250 Schritte. Dort nimmt ein zuvor mittelloser Bot in Runde 15 einen echten
Nahrungsverkauf für 48 Cent an. Die Sechs-Anlagen-Startpartie endet mit dem
bisherigen Gewinner bot1 und derselben Platzierungsfolge in Runde neun nach
193 statt in Runde sieben nach 152 Schritten. In ihrer Spur nimmt bot1 mit
null Geld in Runde drei einen Kohleverkauf für 33,45 Mark an und kauft danach
wieder Holz. Der dortige zusätzliche Anlagenbau bleibt gegenüber der
vorherigen Spur unverändert. Die längere Partie belegt damit andere
Liquiditäts- und Versorgungsabläufe, keinen allgemeinen Spielstärkezuwachs.

Der ursprüngliche Schuldner des kurzen Schuldenfalls bleibt hingegen bei
seiner ersten Fälligkeit ohne passenden Absatz: Die anderen Bots halten zu
diesem Zeitpunkt noch die beiden Ziegel für ihren anstehenden Viehhof und
brauchen die angebotenen übrigen Waren nicht. Ihre Nachfrage nach weiteren
Ziegeln entsteht erst nach dem Ausbau im eigenen folgenden Zug, den der
Schuldner nicht mehr erreicht. Eine Freigabe seiner Baustoffe und eine
funktionierende Preisberechnung allein lösen diese zeitliche Lücke nicht.
Die nächste Analyse muss frühere reale Nachfrage, einen anderen Aufbauweg
oder eine regelkonforme Zwischenfinanzierung untersuchen; vorhandene
Käuferbedürfnisse und Geldbestände dürfen dafür nicht erfunden werden.

## Optimierungsschleife vom 14. November 2026: Ziegelbedarf vor dem gemeinsamen Baustoffengpass erkennen

Die Suche nach einer Zwischenfinanzierung bestätigte zunächst eine reale
Grenze der kurzen Schuldenpartie: Ohne öffentliche Preise fehlt der beleihbare
Sachwert. Ein neuer Bankkredit kann diese Lücke nicht durch private
Preisvorstellungen schließen. Die Bank- und Insolvenzregeln wurden daher
nicht verändert.

Stattdessen erweitert der Bauplaner den bereits geprüften Försteraufbau um
den Bedarf für einen ersten späteren Ziegelbrenner. Nach den real ausführbaren
Versorgungsbauten wird ein weiterer eigener Prozug auf einer Kopie mit
wirklichen Vorräten, Abbauerträgen und fälligen Zahlungen abgewickelt. Gibt
es danach einen geeigneten freien angeschlossenen Platz und eine positive
wirtschaftliche Brennerbewertung, dürfen die noch fehlenden Bauziegel schon
vorher nachgefragt werden. Die anderen Baumaterialien müssen zu diesem
Zeitpunkt bereits vorhanden sein. Vorhandene Ziegelbrenner verhindern diesen
zusätzlichen Bedarf für den ersten Brenner.

Das ist ein Beschaffungsziel: Fehlende Ziegel werden nicht in die Vorschau
eingesetzt. Kauf, Bau und Verarbeitung müssen später weiterhin tatsächlich
mit der Engine ausgeführt werden. Im Kontrollfall sind für Förster, Kohlemine,
Viehhof und Brenner insgesamt acht Ziegel erforderlich. Die sechs anfänglichen
Holz reichen nur zusammen mit dem nachgespielten Holzabbau der folgenden
Prozüge. Der neue Bedarf hält deshalb sechs vorhandene Holz, acht Zielziegel
und drei vorhandene Lehm für den ersten Verarbeitungseinsatz fest. Ohne
Lehm oder ohne vierten Bauplatz bleibt es beim bisherigen Versorgungsplan;
die zusätzliche Ziegelnachfrage entfällt.

Die erste Testfassung offenbarte einen Folgefehler: Nach dem Försterbau
verwarf die bisherige Holzaufbausuche ihren Zweck, weil nun schon Holzabbau
vorhanden war. Der Käufer gab einen Teil der gerade beschafften Ziegel wieder
zum Verkauf frei. Die Reserve verfolgt deshalb bei begonnenem Holzaufbau nun
auch bis zu zwei noch benötigte Versorgungsanlagen weiter. Sie untersucht
höchstens zwölf Kandidaten je Schritt und insgesamt 144 Bauversuche. Ein
Zwischenprozug ist nur mit tatsächlich vorhandenen Mitteln möglich. Nach
jedem echten Schritt werden Bedarf und verbleibender Brennerbedarf neu
ermittelt. Ohne nächsten sicheren Ausbau entsteht daraus keine zusätzliche
Bauzusage.

Drei neue Anwendungstests prüfen den frühen Bedarf bei vorhandenen Einsätzen,
den Erhalt der beschafften Brennerziegel nach echten Förster- und
Kohleminenbauten sowie den Wegfall des zusätzlichen Bedarfs ohne vierten
Bauplatz. Die bereits vorhandene Null-Lehm-Kontrolle behält sechs statt acht
Zielziegel. Die Schuldenpartie mit Seed 43 prüft nun zusätzlich mindestens
eine tatsächlich gebuchte Zinszahlung des ursprünglichen Schuldners und
wirkliche Verarbeitungsereignisse an den Brennern beider verbleibenden Bots.

Der erste Gesamtlauf bestand mit 433 Tests, benötigte aber 100 Sekunden.
Die langen Kontrollen zeigten im Mittel 51,51 statt zuvor 33,03 Millisekunden
je protokolliertem Schritt. Ursache war die zusätzliche Folgesuche auch bei
bereits vorhandenen angeschlossenen Ziegelbrennern. Diese Suche endet nun
sofort, wenn ein solcher Brenner schon vorhanden ist. Der abschließende
Gesamtlauf besteht ebenfalls mit 433 Tests (260 Domäne, 144 Anwendung,
29 Simulation), ohne Fehler oder übersprungene Tests; Architekturprüfung
erfolgreich, Laufzeit 83 Sekunden.
`/tmp/zentralbank-bot-ziegelanlauf-final.log` enthält den Lauf, die Auszüge
liegen unter `/tmp/zentralbank-bot-ziegelanlauf-final-*.txt`. Bei unveränderten
952 protokollierten Schritten der langen Kontrollen beträgt die mittlere Zeit
nun 35,92 Millisekunden, das 95. Perzentil 100,02 statt zuvor 95,74 Millisekunden.
Das sind orientierende Messungen einzelner lokaler Läufe, keine allgemeine
Leistungsgarantie.

Der kurze Schuldenfall mit Seed 43 verändert sich deutlich: Bereits in Runde
null verkauft der mittellose erste Bot zwei vorhandene Ziegel für zehn Mark
an einen Partner mit dem nun erkannten späteren Bedarf. Er bezahlt tatsächlich
drei Zinsen und scheidet erst bei der Rückzahlung in Runde vier aus, statt
schon bei der ersten Zinsfälligkeit in Runde eins. Beide verbleibenden Bots
errichten und betreiben Brenner. Bis Runde acht entstehen 13 statt acht
Anlagen, sechs statt null angenommene Handelsangebote und 21 statt null
Verarbeitungsaktionen. Die beiden verbleibenden Konten halten 105 und
70 Mark. Der Schuldner besitzt vor seinem Ausfall noch 14,20 Mark; die
fälligen 120 Mark kann er damit weiterhin nicht zurückzahlen. Diese
Verbesserung der anfänglichen Zahlungs- und Produktionskette ist keine
vollständige Sanierung seiner Schulden.

Die Schrittzahlen bis Runde acht betragen für Seeds 42/43 nun Wirtschaft
69/63, Handel 73/67, Schulden 91/96 und vollständig 101/127. Die vier
Wirtschafts- und Handelspartien bleiben damit gegenüber der vorherigen
Schleife unverändert. Die fünf langen Kontrollen behalten ebenfalls ihre
Schrittzahlen und Ergebnisse: dreimal 161 Schritte bis Runde zwölf,
276 Schritte bis Runde 24 und das natürliche Ende der Sechs-Anlagen-Partie
in Runde neun nach 193 Schritten. Die lehmnahe Variante bleibt bei 187
Schritten bis Runde zwölf, einschließlich des weiterhin ausgeschiedenen
ersten Bots. Keine dieser Partien pausiert technisch; die Prüfungen des
gespeicherten und wiederhergestellten Zustands bestehen.

Als nächster Engpass bleibt in der Schuldenpartie die große endfällige
Rückzahlung. Die unveränderten Wirtschafts- und Handelsszenarien zeigen
außerdem: Ein früher erkannter Bedarf erzeugt noch keinen Anbieter, wenn
alle Spieler dieselben knappen Anfangsziegel für ihren eigenen Aufbau
schützen. Für deren weiteren Ziegelaufbau müssen andere tatsächlich
finanzierbare Bau- und Handelsfolgen untersucht werden. Ein allgemeiner
Spielstärkezuwachs ist mit dieser Schleife nicht nachgewiesen.

## Optimierungsschleife vom 14. November 2026: Letzte Versorgungsflächen und früher Industriestart

Die unveränderten Wirtschafts- und Handelspartien bleiben nach drei
Versorgungsanlagen ohne Ziegel für den ersten Brenner. Ein kontrollierter
Gegenversuch prüft deshalb eine andere Reihenfolge mit denselben
Anfangsbeständen: Der erste Bot kauft beim zweiten drei Kohle zum berechneten
Preis, errichtet einen Förster und einen Ziegelbrenner und übergibt danach
an den normalen Koordinator. Der Lieferant muss der tatsächlichen Kaufanfrage
mit der bestehenden Strategie zustimmen. Alle Schritte laufen über die Engine;
Geld und Rohstoffe werden nicht ergänzt. Die drei anfänglichen Entscheidungen
sind im Versuch ausdrücklich vorgegeben. Das ist noch keine automatisch
gewählte Industrieplanung.

Der erste Versuch zeigte einen Fehler der Platzwahl: Der Brenner belegte die
einzige erreichbare Ebene für einen späteren Viehhof. Die Verarbeitung begann,
aber der erste Bot verlor später seine Nahrungsversorgung und schied aus.
Ein großer aktueller Nahrungsvorrat macht den Verlust dieser eigenen Quelle
nicht dauerhaft wett.

Der Bauplaner schützt nun während regulärer Züge die letzte freie,
geeignete, angeschlossene Abbaufläche eines noch ungedeckten
Verwaltungsrohstoffs. Eine dort errichtete Anlage muss mindestens einen der
auf diesem Platz knappen Versorgungsrohstoffe erzeugen. Teilen sich Nahrung
und Kohle denselben letzten Platz, darf also weiterhin eine der beiden
benötigten Quellen entstehen. Andere passende Bauplätze bleiben nutzbar;
bereits ausreichender Abbauertrag hebt diesen Schutz auf. Die Suche bricht
je Rohstoff nach zwei passenden freien Flächen ab und wird innerhalb eines
Planers nur einmal ausgewertet. Runde-null-Aufstellungen bleiben unverändert.

Eine bereits offene Außenhandelsverbindung darf als Alternative zählen,
wenn alle Preise der Versorgungslücken bekannt sind und das tatsächliche
Konto neben laufenden und bekannten nächsten Zahlungen die berechneten
Importkosten für zwei Versorgungszyklen deckt. Das ist eine begrenzte
Budgetbewertung, keine Garantie dauerhafter Importfähigkeit. Ohne Verbindung,
Preis oder Geld gilt der Flächenschutz. Die vorhandenen Import- und
Hafenkontrollen führen weiterhin echte Importe und einen anschließenden Bau
aus. Eine bestehende Einsatzkettenprüfung besitzt nun einen unabhängigen
freien Kohleplatz, damit sie den Eisennutzen bei fehlender Kohle prüft,
ohne zugleich die neue Platzknappheit auszulösen.

Sechs neue Anwendungstests prüfen die letzten Nahrungs- und Kohleflächen für
alle Profile, alternative freie Flächen, vorhandenen Versorgungsertrag,
den zulässigen eigenen Versorgungsbau, gemeinsam knappe Plätze und die
Importalternative einschließlich fehlendem Preis, Geld und Anschluss.
Der neue Simulationstest spielt die andere Startfolge mit Seeds 42 und 43
bis Runde sechs. Die Bauplätze für die vorgegebenen Anlagentypen wählt dabei
die normale Strategie. Danach arbeitet der unveränderte Koordinator ohne
zusätzliche Reaktionsfilter oder besonderen Kohlerückhalt.

Beide Varianten bestehen: Nach dem vorgegebenen Start benötigen sie 103
beziehungsweise 99 Koordinatorschritte bis Runde sechs. Der erste Bot erzeugt
jeweils mindestens drei Holz, Nahrung und Kohle. Niemand scheidet aus.
Die Partien enthalten insgesamt 16/15 errichtete Anlagen, 13/10 tatsächlich
angenommene Handelsangebote und 24/27 Verarbeitungsaktionen. Speichern und
Wiederherstellen ergeben denselben Zustand. Der Versuch belegt damit die
Ausführbarkeit dieser konkreten Bau- und Handelsfolge mit den gegebenen
Mitteln. Er belegt nicht, dass die normale Strategie sie bereits auswählt
oder dass sie auf jeder Karte tragfähig wäre.

Der abschließende Gesamtlauf besteht mit 440 Tests (260 Domäne,
150 Anwendung, 30 Simulation), ohne Fehler oder übersprungene Tests.
Die Architekturprüfung besteht, Laufzeit 83 Sekunden;
`/tmp/zentralbank-bot-versorgungsplatz-final.log`. Die Auszüge liegen unter
`/tmp/zentralbank-bot-versorgungsplatz-final-*.txt`. Die bisherigen acht
Szenarien, fünf langen Kontrollen und die lehmnahe Variante behalten ihre
Schrittzahlen und Ergebnisse gegenüber der vorherigen Schleife. Es treten
keine technischen Pausen auf. Bei denselben 952 protokollierten langen
Kontrollschritten liegen die mittleren lokalen Zeiten bei 35,84 statt
35,92 Millisekunden; daraus folgt keine allgemeine Leistungsverbesserung.

Der nächste Umsetzungsschritt ist eine begrenzte automatische Planung dieser
frühen Industriefolge: Sie muss Kohlekauf, echte Lieferantenentscheidung,
freie spätere Versorgungsflächen, Baukosten, Verarbeitung und die folgenden
eigenen Verwaltungsphasen auf Kopien prüfen, bevor sie die übliche Reihenfolge
überstimmt. Der kontrollierte erfolgreiche Start darf nicht allein als
Freigabe für einen ungeprüften frühen Brennerbau verwendet werden.

## Optimierungsschleife vom 14. November 2026: Frühen Ziegelaufbau automatisch prüfen und wählen

Der bisher kontrollierte frühe Brennerstart wird nun von der normalen
Strategie selbst erwogen. Ein neuer begrenzter Industrieplaner prüft im
eigenen Epizug einen sofort bezahlbaren Förster und ersten Ziegelbrenner,
bei schon vorhandenem Holzabbau nur den Brenner. Bei Bedarf darf genau ein
reiner Kohlekauf vorausgehen. Höchstens zwölf angebotene Kaufaktionen
werden untersucht. Eine neue gerichtete Anfrage braucht einen Botlieferanten,
einen berechenbaren angemessenen Preis und dessen tatsächliche Annahme in
der Strategie-Vorschau. Ein vorhandenes passendes Verkaufsangebot kann
unmittelbar angenommen werden. Bekannte Zahlungen bleiben finanziell geschützt.

Die Bauplätze stammen aus dem bestehenden Netz und durchlaufen die normale
Bau- und Platzbewertung. Je Typ werden höchstens zwölf positiv bewertete
Kandidaten betrachtet und zwei für die Folgesuche behalten. Die anfängliche
Förster-/Brennerfolge muss mit den nach einem eventuellen echten Kauf
vorhandenen Baustoffen sofort ausführbar sein. Fehlende Materialien,
Kredite oder erhoffte spätere Handelslieferungen werden nicht ergänzt.

Danach wickelt die Vorschau eigene kommende Prozüge mit der Engine ab:
lokale Versorgung, fällige Zahlungen und tatsächlich mögliche
Ziegelverarbeitung. Zwischen diesen Prozügen dürfen höchstens zwei weitere
benötigte Nahrungs- oder Kohlequellen entstehen. Ein weiterer Prozug nach
dem letzten Bau muss ebenfalls erfolgreich sein; der dann bestehende
Abbauertrag muss den Verwaltungsbedarf decken. Für einen neuen Start sind
mindestens zwei wirklich erzeugte Vorschauziegel erforderlich. Das ist eine
begrenzte Planung unter dem aktuellen Karten- und Konfliktstand, keine
Vorhersage der künftigen Entscheidungen anderer Spieler. Nicht abgedeckte
Versorgungsarten und unzureichende Mittel führen zur bisherigen Strategie
zurück. Nur der erste reale Schritt der gefundenen Folge erhält Vorrang;
nach jeder Änderung wird neu geprüft.

Die ersten automatischen Partien zeigten einen zusätzlichen Fehler:
Frühe Brennerbesitzer verkauften ihre gerade gekaufte Übergangskohle weiter,
obwohl sie vor dem eigenen Minenbau noch benötigt wurde. Für eine weiterhin
mit der Engine ausführbare Restfolge schützt die Reserve deshalb bis zu
zwei Netto-Versorgungszyklen. Dieser Zusatz ist auf den tatsächlichen
Vorrat begrenzt und erzeugt keinen weiteren Kaufbedarf. Nach erreichter
Eigenversorgung entfällt er. Die Vorschau ist auch bei fremden Zügen aktiv
und verwendet die korrekte Runde des bevorstehenden eigenen Prozuges.

Die erweiterte Kriegskontrolle zeigte anschließend einen Lieferanten, der
vor seinem ersten Zug erst Kohle und dann Holz verkaufte. Nach der aktuellen
Verwaltung konnte er nur noch eine der zwei benötigten Quellen bauen.
Die bereits bestehende Zweibaureserve wird deshalb bei fremden
Handelsantworten nun ebenfalls aus einer tatsächlich abgewickelten Vorschau
des bevorstehenden eigenen Prozuges abgeleitet. Nur vollständig bezahlbare
Zweibaufolgen schützen zusätzliches Material. Schon durch diesen Prozug
real erzeugtes Holz wird vom Bedarf an anfänglichem Holz abgezogen. Der
Lieferant erhält keine erfundenen Mittel, behält aber die nötigen sechs
Holz für seine beiden real möglichen Versorgungsbauten.

Vier neue Anwendungstests prüfen für alle Profile den tatsächlichen
Kohlekauf, Annahme, Kontotransfer von 15 Mark, anschließend automatisch
gewählten Förster und Brenner sowie den Erhalt der sechs Übergangskohle
auch während fremder Züge. Negative Fälle umfassen fehlenden Lehm, Geld,
Lieferung und späteren Nahrungsplatz sowie eine bekannte ungedeckte
Rückzahlung im Vorschauzeitraum. Ein eigener Lieferantenfall prüft den
Schutz seiner zwei Versorgungsbauten vor einem vorzeitigen Holzverkauf.
Die normalen Wirtschafts- und Handelsszenarien verlangen nun ausdrücklich
Verarbeitung ohne vorgegebene Startaktionen und keinen ausgeschiedenen
Spieler. Die vollständige Partie mit Seed 42 sichert den zuvor beobachteten
zusätzlichen Lieferantenausfall ab. Beide vollständigen Szenarien besitzen
nun eine nach Seed bezeichnete Aktionsspur.

Die zusätzlichen Vorschauen wurden zunächst auch bei offensichtlich fehlenden
Mitteln vollständig gesucht. Eine günstige Obergrenze aus vorhandenen
Baustoffen, zwei Zyklen tatsächlich bestehendem Holz-/Lehmabbau und höchstens
zwei Brennerzyklen verwirft solche Fälle nun vorher. Ohne benötigte zusätzliche
Versorgungsreserve wird ebenfalls nicht gesucht. Das ersetzt keine Engine-
Prüfung für akzeptierte Pläne. Die mittlere lokale Schrittzeit der langen
Kontrollen sank dadurch von zunächst 49,03 auf zuletzt 39,44 Millisekunden;
vor dieser Schleife waren es 35,84 Millisekunden. Das 95. Perzentil liegt
nun bei 109,17 statt 99,74 Millisekunden, bei denselben 952 protokollierten
Kontrollschritten. Die neue Planung hat somit weiterhin einen messbaren
Mehraufwand; diese Einzelmessungen sind keine allgemeine Leistungsgarantie.

Der abschließende Gesamtlauf besteht mit 444 Tests (260 Domäne,
154 Anwendung, 30 Simulation), ohne Fehler oder übersprungene Tests.
Die Architekturprüfung besteht. Laufzeit 90 Sekunden;
`/tmp/zentralbank-bot-industriestart-abschluss.log`. Die abschließenden
Partienauszüge liegen unter `/tmp/zentralbank-bot-industriestart-abschluss-*.txt`.

In den normalen, unverändert gestarteten Wirtschafts- und Handelspartien
entsteht nun tatsächlich Industrie. Für Seeds 42/43 werden bis Runde acht
16/15 Anlagen errichtet und 34/30 Verarbeitungsaktionen gebucht; zuvor waren
es neun Anlagen und keine Verarbeitung. Es gibt 11/10 angenommene
Handelsangebote. In allen vier Partien bleiben alle drei Bots spielbereit.
Die Konten der Wirtschaftspartien halten am Ende 80/135/85 beziehungsweise
105/110/85 Mark. Das belegt eine ausgeführte zusätzliche Bau-, Handels- und
Produktionskette, noch keinen allgemeinen Spielstärkezuwachs.

Die Schrittzahlen bis Runde acht betragen nun Wirtschaft 128/120,
Handel 132/124, Schulden 103/104 und vollständig 104/132. Im vollständigen
Fall mit Seed 42 tritt der zwischenzeitlich beobachtete zusätzliche
Lieferantenausfall nicht mehr auf; kein Spieler ist am Ende ausgeschieden.
Der Schuldenfall mit der Rückzahlung von 120 Mark bleibt dagegen ungelöst:
Der ursprüngliche Schuldner bezahlt weiterhin drei Zinsen und scheidet
später aus. Auch im vollständigen Fall mit Seed 43 bleibt ein Ausfall.
Keine der Szenariopartien pausiert technisch.

Die fünf langen Kontrollen behalten ihre bisherigen Ergebnisse:
dreimal 161 Schritte bis Runde zwölf, 276 Schritte bis Runde 24 und das
natürliche Ende der Sechs-Anlagen-Partie in Runde neun nach 193 Schritten.
Die lehmnahe Variante bleibt bei 187 Schritten bis Runde zwölf und dem
weiterhin ausgeschiedenen ersten Bot. Die beiden kontrollierten frühen
Startversuche bestehen ebenfalls weiter: 101/99 Koordinatorschritte nach den
Startvorgaben bis Runde sechs, ohne ausgeschiedene Spieler. Speichern,
Wiederherstellen und die bisherigen Referenzaufstellungen bestehen.

Für den nächsten Durchlauf sollten die nun automatisch industrialisierten
generierten Partien über Runde acht hinaus gespielt werden. Zu untersuchen
sind dauerhafter Einsatznachschub, die spätere Standortwahl und die langfristige
Finanzierung. Die bestehenden 24-Runden-Kontrollen verwenden andere
Startausstattungen und beweisen diese längere Tragfähigkeit der neuen
Industriefolge noch nicht.

## Optimierungsschleife vom 14. November 2026: Industrielle Langzeitpartien und begrenzte Verarbeitung

Vier neue Langzeitkontrollen spielen die unverändert gestarteten Wirtschafts-
und Handelsszenarien mit Seeds 42/43 bis Runde 24. Die erste Messung bestätigte
zwar die Versorgung aller Spieler, zeigte aber nach Runde acht praktisch
keinen weiteren Bau oder Handel. Stattdessen verarbeiteten Raffinerien
fortlaufend Rohöl zu ungenutzten Vorräten. In der Wirtschaftspartie mit Seed 42
hielt ein Bot in Runde 24 bereits 72 Diesel und 39 Schweröl. Die bisherige
Policy bewertete jede mit geschützten Vorräten ausführbare Verarbeitung positiv,
unabhängig vom vorhandenen Produktbestand.

Für freiwillige Verarbeitung gilt nun ein begrenztes Vorratsziel je Produkt:
sechs Einheiten als Grundpuffer, mindestens die konkrete Rohstoffreserve und
mindestens drei Brutto-Verwaltungszyklen. Ist bei allen Kuppelprodukten dieses
Ziel erreicht, wird keine weitere Verarbeitung gewählt. Fehlt eines davon,
bleibt die gemeinsame Produktion möglich; ein dabei unvermeidbarer Überschuss
des anderen Produkts wird weder gelöscht noch verboten. Verarbeitung für
aktuell offene Versorgung bleibt zusätzlich möglich. Geld- und
Einsatzstoffprüfungen gelten unverändert.

Auch der Bau eines Verarbeiters braucht einen noch nicht erreichten
Produktpuffer oder Verwaltungsbedarf. Bei dieser Bauprüfung werden die
Produktbestände nach Abzug der tatsächlichen Baukosten betrachtet. Ein
Ziegelbrenner wird damit beispielsweise nicht allein deshalb ausgeschlossen,
weil die vorhandenen Ziegel erst durch seinen Bau unter das Ziel sinken.
Die vorhandene Kapazitäts-, Wirtschaftlichkeits- und Zukunftsprüfung gilt
weiter. Der Puffer ist eine begrenzte Heuristik, keine vollständige Vorhersage
aller späteren Projekte oder Handelschancen.

Vier neue Anwendungstests prüfen den Stopp bei gefüllten Produkten für alle
Profile und den Erhalt von 20 vorhandenen Rohöl. Ein weiterer Fall produziert
benötigtes Schweröl trotz schon gefülltem Dieselvorrat tatsächlich weiter:
Nach zwei eigenen Produktionszyklen stehen sechs Schweröl und 18 Diesel im
Bestand, acht Rohöl bleiben von ursprünglich 20 übrig. Ein dritter Prozug
verbraucht kein weiteres Rohöl. Der Bautest unterscheidet eine unbenötigte
erste Raffinerie von einem fehlenden Produkt. Der Mehrbedarfsfall errichtet
mit echten Schienen- und Bauaktionen vier ausreichend entfernte Küstenhäfen.
Nach deren tatsächlicher Versorgung rechtfertigen vier Schwerölbedarf zwölf
Schweröl als Vorratsziel. Die Raffinerie verarbeitet deshalb trotz eines
Bestands von zehn Schweröl noch weiter bis zwölf; der Zielwert sechs ist
keine absolute Produktionsgrenze.

Die neue Langzeitspur protokolliert außerdem die tatsächlichen Vorkommen.
Beide kleinen Karten haben kein Lehmvorkommen. Seed 42 besitzt drei
Kohle-, ein Eisenerz- und vier Rohölvorkommen; Seed 43 besitzt drei Kohle-
und vier Rohölvorkommen. Die anfänglichen sechs Lehm je Spieler können dort
verarbeitet werden, aber eine dauerhafte eigene Lehmlieferung lässt sich
auf diesen Karten nicht durch bessere Bauentscheidungen herstellen. Gelände,
Vorkommen und Anfangsbestände wurden für diese Untersuchung nicht ergänzt.

Nach der Anpassung erreichen alle vier Partien weiterhin Runde 24 ohne
Ausscheiden oder technische Pause. Die Schrittzahlen Wirtschaft 42/43
betragen jetzt 202/200 statt 272/240, Handel 206/204 statt 276/244.
In allen Fällen bleiben die 18 tatsächlichen Verarbeitungsaktionen aus dem
Anfangsaufbau nach Runde acht konstant. Die ungenutzten Schweröl- und
Dieselbestände bleiben jeweils bei sechs. Zwei zuvor nicht benötigte
Raffinerien entfallen: Seed 42 enthält 14 statt 16 gebaute Anlagen,
Seed 43 enthält 13 statt 15. Speichern und Wiederherstellen einschließlich
Vorschau bleiben identisch.

Der Gesamtlauf besteht mit 449 Tests (260 Domäne, 158 Anwendung,
31 Simulation), ohne Fehler oder übersprungene Tests. Architekturprüfung
erfolgreich, Laufzeit 89 Sekunden;
`/tmp/zentralbank-bot-produktionsvorrat-gesamt.log`. Die abschließenden
Auszüge liegen unter `/tmp/zentralbank-bot-produktionsvorrat-final-*.txt`.
Die acht kurzen Szenarien erreichen weiterhin Runde acht ohne technische
Pause. Ihre Schrittzahlen für Seeds 42/43 sind Wirtschaft 106/104,
Handel 110/108, Schulden 93/90 und vollständig 104/127. Die bisherigen
Versorgungs-, Zinszahlungs- und Brennerprüfungen bestehen.

Drei lange Kontrollen bleiben bei 161 Schritten bis Runde zwölf, die längere
Kontrolle bei 276 Schritten bis Runde 24. Die Sechs-Anlagen-Partie behält
Gewinner und Platzierungen sowie ihr Ende in Runde neun, benötigt aber
169 statt 193 Schritte. Die lehmnahe Variante bleibt bei 19 Anlagen und dem
weiterhin ausgeschiedenen ersten Bot, nun nach 185 statt 187 Schritten bis
Runde zwölf. Eine vollständige Sanierung der großen Rückzahlung ist weiterhin
nicht erreicht.

Offen bleibt unnötiger Abbau ohne passenden Verbraucher: Auf den kleinen
Karten wachsen nun beispielsweise Rohölvorräte bis 66 Einheiten. Die Änderung
verhindert dessen zusätzliche Umwandlung in ungenutzte Endprodukte, bewertet
aber den ursprünglichen Bohrturmbau noch nicht nach einem dauerhaften
Absatzbedarf. Dieser Unterschied sowie Nachschub und längere industrielle
Partien auf Karten mit tatsächlich vorhandenen Lehmquellen sind die nächsten
Analysepunkte. Weniger Verarbeitung allein ist kein Beleg höherer Spielstärke.

## Optimierungsschleife vom 14. November 2026: Zusätzlichen Abbau nach tatsächlichem Verbraucherbedarf bewerten

Nach der begrenzten Verarbeitung blieb ein weiterer unnötiger Aufbau übrig:
Bots errichteten Bohrtürme, obwohl sechs Rohöl vorhanden waren und keine
benötigte Raffinerieproduktion folgte. In den 24-Runden-Kontrollen wuchsen
dadurch Rohölbestände bis 66 Einheiten. Die Förderanlage band Holz und Ziegel,
ohne dass ihr Ertrag einen erkennbaren aktuellen Einsatz erhielt.

Die reguläre Bewertung von Abbauanlagen prüft jetzt den vorhandenen
Produktvorrat nach Baukosten. Bei bereits erreichtem Vorratsziel rechtfertigt
nur ein nutzbarer angeschlossener Verarbeiter zusätzlichen Abbau: Mindestens
eines seiner Produkte muss unter dem Produktionsziel liegen, und seine
anderen Einsatzstoffe müssen nach Abzug des Verwaltungsbedarfs aus realem
Bestand oder bestehendem Nettoabbau verfügbar sein. Ein zerstörter oder
nicht nutzbarer Verarbeiter begründet diesen Bedarf nicht. Sind seine
Produkte schon ausreichend vorhanden, genügt seine bloße Existenz ebenfalls
nicht. Diese Prüfung bewertet einen wirtschaftlichen Bedarf; sie ersetzt
nicht die Engine-Prüfung des tatsächlichen Baus oder einer späteren Verarbeitung.

Verwaltungsrohstoffe und Bauholz sind ausgenommen. Ein voller Kohlevorrat
darf keine notwendige eigene Versorgung verhindern, und erneuerbare
Holzproduktion bleibt für die Baufolgen bewertbar. Bei noch kleinem
Rohstoffvorrat bleiben die bisherigen Aufbauwerte erhalten, damit eine
mögliche Einsatzkette nicht schon vor ihrem ersten Verarbeiter abgeschnitten
wird. Runde null wird nicht verändert. Die Änderung betrifft zusätzliche
reguläre Abbauanlagen; bestehende Förderung wird weder stillgelegt noch ihr
bereits erzeugter Vorrat entfernt. Spätere Handelschancen und fremde Nachfrage
werden damit noch nicht vollständig geplant.

Vier zusätzliche Anwendungstests ergänzen die Produktionsvorratskontrolle.
Sie prüfen für alle Profile, dass ein voller Rohölbestand ohne Verbraucher
keinen Bohrturmbau rechtfertigt, während ein kleiner Bestand weiterhin
bewertbar ist. Eine nutzbare Raffinerie mit fehlendem Produkt erlaubt die
Quelle; ausreichend gefüllte Produkte und ein zerstörter Verarbeiter tun das
nicht. Eine Stahlkette benötigt auch den zusätzlichen Kohleeinsatz.
Ein unabhängiger freier Kohleplatz trennt diese Prüfung von der bereits
bestehenden Regel zum Schutz der letzten Versorgungsfläche. Hohe Bestände
blockieren weder den bewertbaren Kohleversorgungsbau noch die Holzproduktion.
Die vorhandenen Engine-, Import-, Industrie- und Verarbeitungskontrollen
bestehen weiterhin.

Alle vier generierten Langzeitpartien bleiben bis Runde 24 ohne Ausfall und
ohne technische Pause spielbar. Die Rohölbestände bleiben bei sechs statt
bis zu 66 Einheiten. Seed 42 enthält nun zwölf statt 14 errichtete Anlagen,
Seed 43 ebenfalls zwölf statt 13. Die unnötigen Bohrtürme entfallen; vorhandene
Brenner und die 18 tatsächlichen Verarbeitungsaktionen des Anfangsaufbaus
bleiben erhalten. Die Schrittzahlen Wirtschaft 42/43 sinken von 202/200 auf
196/195, Handel von 206/204 auf 200/199. Es gibt jeweils sieben angenommene
Handelsangebote. Die weniger benötigten Baukäufe verändern dabei auch die
Verteilung der Kontostände; sie erzeugen kein zusätzliches Geld.

Der Gesamtlauf besteht mit 453 Tests (260 Domäne, 162 Anwendung,
31 Simulation), ohne Fehler oder übersprungene Tests. Architekturprüfung
erfolgreich, Laufzeit 90 Sekunden;
`/tmp/zentralbank-bot-rohstoffbedarf-gesamt.log`. Die abschließenden Auszüge
liegen unter `/tmp/zentralbank-bot-rohstoffbedarf-final-*.txt`.

Die acht kurzen Szenarien erreichen weiterhin Runde acht ohne technische
Pause. Ihre Schrittzahlen für Seeds 42/43 betragen Wirtschaft 100/99,
Handel 104/103, Schulden 90/85 und vollständig 106/129. Die bestehenden
Prüfungen der Versorgung, tatsächlichen Verarbeitung und Zinszahlung bestehen.
Die fünf bisherigen langen Kontrollen behalten ihre Schrittzahlen, Runden
und Ergebnisse: dreimal 161 Schritte bis Runde zwölf, 276 Schritte bis
Runde 24 und das natürliche Ende der Sechs-Anlagen-Partie in Runde neun
nach 169 Schritten. Auch die lehmnahe Variante bleibt unverändert bei
185 Schritten bis Runde zwölf und 19 Anlagen, einschließlich des weiterhin
ausgeschiedenen ersten Bots. Speichern und Wiederherstellen bleiben identisch.

Damit ist die beobachtete nutzlose zusätzliche Ölförderung bei bereits vollem
Vorrat vermieden, nicht jede mögliche Überinvestition allgemein gelöst.
Holzbestände wachsen beispielsweise weiterhin, und auf den beiden kleinen
Karten fehlt unverändert Lehm. Weitere Nachschubanalyse muss auch Karten mit
echten Lehmquellen und längere durchgehende Einsatzketten betrachten.
Die große endfällige Schuld bleibt ebenfalls offen. Weniger Anlagen oder
Aktionen allein beweisen keine allgemein höhere Spielstärke.

## Optimierungsschleife vom 14. November 2026: Verarbeiter neben ihrer letzten Einsatzquelle errichten

Die nächste Untersuchung verwendet unveränderte Originalkarten, die tatsächlich
Lehm enthalten. Die Auswahl durchsucht die vorhandenen kompakten Wirtschafts-
szenarien mit drei bis fünf Spielern und unterschiedlichen Geländephasen.
Gefunden und bis Runde 24 gespielt werden `generiert-wirtschaft-3` und
`generiert-wirtschaft-4`, jeweils mit Seed 1. Beide besitzen genau ein
Lehmvorkommen. Es werden keine Felder, Rohstoffe oder Konten ergänzt.

Die erste Spur erklärt den fehlenden Nachschub trotz vorhandenen Vorkommens:
Der zweite Spieler errichtete seinen Ziegelbrenner direkt auf der einzigen
Lehmfläche. Der Anfangslehm reichte für erste Verarbeitung, aber später konnte
dort keine Lehmine mehr entstehen. Nach Runde acht blieben Bau und Verarbeitung
weitgehend stehen. Vor der Anpassung enthielten die Partien in Runde 24
13/17 gebaute Anlagen und 18/24 Verarbeitungsaktionen.

Der Bauplaner bevorzugt nun bei Verarbeitern einen anderen Standort, wenn
der aktuelle Platz die letzte erreichbare freie Quelle eines eigenen
Einsatzstoffs wäre. Bereits bestehender Nettoabbau, der Verwaltung und einen
vollen Zyklus des neuen Verarbeiters deckt, hebt diesen zusätzlichen Schutz
auf. Ein Ausweichplatz muss mindestens dieselbe Anschlussstärke haben,
geeignet und quellenschonend sein sowie die normale positive Bau- und
Wirtschaftlichkeitsbewertung bestehen. Bei tatsächlichem Bau gelten weiterhin
Engine- und Zukunftsprüfung. Eine bloß theoretisch verbundene, aber wirtschaftlich
unbrauchbare Alternative reicht nicht.

Fehlt ein solcher Ausweichplatz, wird der ursprüngliche Bau nicht pauschal
verboten. Die Regel erhält eine nachgewiesene bessere Standortmöglichkeit;
sie entscheidet nicht grundsätzlich gegen Import, spätere Erschließung oder
einen endlichen Produktionszyklus. Der Schutz bezieht sich auf die Eingänge
des gerade bewerteten Verarbeiters und ist keine vollständige Planung aller
künftigen Produktionsketten. Die aktuelle Standort- und Rohstoffsuche wird
innerhalb des Bauplaners wiederverwendet. Nur Alternativen ohne dieselbe
Quellengefährdung werden erneut bewertet; dadurch entsteht keine wechselseitige
rekursive Platzsuche.

Vier neue Anwendungstests prüfen die bevorzugte gleich starke Alternative
für alle Profile, einen weiterhin zulässigen Bau ohne Alternative und eine
bereits ausreichend produzierende Lehmquelle. Die vollständige Kontrollpartie
startet mit drei Lehm und gedeckten anderen Produktvorräten. Der Koordinator
baut den Brenner neben der Quelle, verarbeitet den Anfangslehm und errichtet
danach eine echte Lehmine auf dem freigehaltenen Vorkommen. Ein weiterer
regulärer Prozug baut neuen Lehm ab und verarbeitet ihn. Nach den beiden
bezahlten Bauten bleiben vier Ziegel; insgesamt wurden damit sechs Ziegel
produziert, mehr als der Anfangslehm ermöglichen konnte. Niemand scheidet aus,
und Speichern/Wiederherstellen bleibt identisch.

Die beiden unveränderten Originalpartien bestätigen die Standortwirkung:
Die Lehmvorkommen werden zu Lehmminen statt zu Brennerstandorten. Beide
Partien erreichen Runde 24 ohne Ausscheiden oder technische Pause. Die
Drei-Spieler-Partie benötigt 197 statt 193 Schritte und enthält 14 statt
13 Anlagen sowie 19 statt 18 Verarbeitungsaktionen. Die Vier-Spieler-Partie
benötigt 264 statt 257 Schritte und enthält 18 statt 17 Anlagen sowie
30 statt 24 Verarbeitungsaktionen. Eine neue Regressionsprüfung verlangt,
dass das Lehmvorkommen frei bleibt oder eine Lehmine trägt.

Der zusätzliche Abbau bedeutet jedoch keine fortlaufende Nachfrage: Der
Minenbetreiber hält am Ende sechs Ziegel und 59 beziehungsweise 54 Lehm.
Die anderen Spieler brauchen in diesen kleinen Karten nach ihrem Aufbau nur
wenig zusätzliches Material. Die Änderung erhält die Quelle und ermöglicht
echten Nachschub; sie beweist keine dauerhaft ausgelastete Industrie oder
allgemein höhere Spielstärke.

Der abschließende Gesamtlauf besteht mit 458 Tests (260 Domäne,
166 Anwendung, 32 Simulation), ohne Fehler oder übersprungene Tests.
Architekturprüfung erfolgreich, Laufzeit 92 Sekunden;
`/tmp/zentralbank-bot-lehmnachschub-final.log`. Die abschließenden Auszüge
liegen unter `/tmp/zentralbank-bot-lehmnachschub-final-*.txt`.

Die vier bisherigen generierten 24-Runden-Partien behalten ihre Schrittzahlen
196/195 beziehungsweise 200/199 und ihre Ergebnisse unverändert. Die acht
kurzen Szenarien behalten bis auf das vollständige Szenario mit Seed 43
ihre Schrittzahlen; dieses benötigt nun 138 statt 129 Schritte bis Runde acht
und weiterhin einen ausgeschiedenen Spieler. Keine dieser Partien pausiert
technisch. Die fünf bisherigen langen Kontrollen und die lehmnahe Variante
behalten ihre Schrittzahlen, Runden und Ergebnisse. Die große endfällige
Rückzahlung ist weiterhin ungelöst.

Weitere Analyse sollte die tatsächliche Nachfrage und längerfristig benötigte
Standortkapazität berücksichtigen. Ein freigehaltenes Vorkommen allein
rechtfertigt noch keinen dauerhaft übervollen Abbauvorrat. Ebenso offen sind
Ketten mit mehreren konkurrierenden Einsatzstoffen und die Standortfolgen
anderer später gebauter Verarbeiter.

## 14. November: vorhandene Einsätze vor zusätzlichem Minenbau nutzen

Eine zusätzliche Diagnose protokolliert den tatsächlichen Zustand vor dem
Minenbau. In `generiert-wirtschaft-3`, Seed 1, besitzt Spieler 2 zu diesem
Zeitpunkt drei Lehm und vier Ziegel. Der bestehende Brenner kann daraus den
Produktvorrat von sechs Ziegeln erreichen. Der Bau der Lehmine verbrauchte
zunächst selbst zwei Ziegel und erzeugte damit einen zusätzlichen Bedarf.
In `generiert-wirtschaft-4`, Seed 1, fehlen dagegen die Lehmeinsätze bereits
vor dem Minenbau; zwei Ziegel allein können die Produktion nicht fortsetzen.

Der Bauplaner verschiebt nun zusätzliche Lehm- und Eisenminen, wenn vorhandene
Einsätze der angeschlossenen Verarbeiter deren Produktziele bereits decken,
oder die Produktziele schon erreicht sind. Ausgangspunkt sind die Vorräte vor
dem Bau. Die gemeinsame Einsatzzuordnung zählt jeden vorhandenen Rohstoff
höchstens einmal und berücksichtigt Kapazität sowie sämtliche weiteren
Einsätze. Sie nimmt nur einen Verarbeitungszyklus vorweg. Bereits bestehender
Abbau darf dabei die nächste Verwaltung decken; zusätzlichen Einsatzabbau,
geplante Anlagen oder Käufe rechnet die Prüfung nicht hinzu. Die bisherige
Beschaffungsbewertung behält ihre strengere Vorgabe bereits bevorrateter
Verwaltungsversorgung. Runde null, Bauholz und Rohstoffe mit eigenem
Verwaltungsbedarf erhalten diese neue Minensperre nicht. Ohne vorhandenen
Verarbeiter bleibt die bisherige Aufbauentscheidung bestehen.

In der Drei-Spieler-Kontrolle bleibt das Lehmvorkommen frei. Nach 194 statt
197 Schritten erreicht die Partie weiterhin Runde 24 ohne Ausscheiden oder
technische Pause. Es gibt 13 statt 14 Anlagen und 17 statt 19
Verarbeitungsaktionen. Spieler 2 hält sechs Ziegel, einen statt 59 Lehm und
63 statt 60 Holz. Der bereits bezahlte Lehm wird genutzt und eine derzeit
unnötige Anlage entfällt. Weniger Aktionen sind hier durch denselben
Produktvorrat bei geringerem Ressourcenaufwand begründet, kein allgemeiner
Nachweis höherer Spielstärke.

Die Vier-Spieler-Kontrolle baut weiterhin die tatsächlich benötigte Lehmine
und erreicht Runde 24 nach unverändert 264 Schritten. Ihre späteren 54 Lehm
bleiben ein offenes Problem des automatischen fortlaufenden Abbaus. Die neue
Entscheidung schaltet bestehende Minen nicht ab und ersetzt keine langfristige
Nachfrageplanung. Die vier bisherigen Industrie-Kontrollen bleiben bei
196/195 beziehungsweise 200/199 Schritten unverändert.

Die genaue gemeldete Startausstattung wurde separat erneut geprüft:
Hauptbahnhof, Bahnhof, sechs Schienen, Viehhof, Lehmine, Förster, Bohrturm,
Kohlemine und Eisenmine. Alle drei Bots platzieren ihre gesamten Bestände;
auch Speichern, Laden ohne gespeicherten Folgeplan und Fortsetzen führt ohne
Botpause in den regulären Spielabschnitt. Dies ist ein JVM-Nachweis auf der
vorhandenen Reproduktionskarte, kein erneuter Tablet-Test.

Zwei neue Anwendungstests prüfen die Produktdeckung für alle drei Profile,
den weiterhin zulässigen Aufbau bei fehlendem Lehm, die einmalige Zuordnung
geteilter Einsätze und die Grenzen des Verwaltungsabbaus. Der vorhandene
Eisen-Kontrolltest verlangt nun ebenfalls Verzicht bei bereits ausreichenden
Stahleinsätzen und weiterhin eine bewertbare Quelle bei tatsächlich fehlendem
Eisen. Im Gesamtlauf bestehen 460 Tests (260 Domäne, 168 Anwendung,
32 Simulation) ohne Fehler oder übersprungene Tests. Die Architekturprüfung
besteht ebenfalls; Laufzeit 77 Sekunden, Protokoll
`/tmp/zentralbank-bot-minenbedarf-final.log`. Die Partienauszüge liegen unter
`/tmp/zentralbank-bot-minenbedarf-final-*.txt`.

## 14. November: den ersten eigenen Versorgungsaufbau vor Verkäufen schützen

Die nächste Schleife begann mit der noch offenen Rückzahlung in den
Schuldenkontrollen. Beide unveränderten Seeds bestätigen in Runde vier:
kein freier Bankplatz, keine Hafenpunkte und keine zulässige Emissions-,
Aufstockungs- oder Außenhandelsaktion am tatsächlichen Insolvenzpunkt.
Die bestehende Zinsfinanzierung reicht nicht für die endfälligen 120 Mark.
Diese Diagnose erklärt die dort fehlende akute Finanzierungsmöglichkeit;
sie beweist nicht, dass jede andere frühere Gesamtstrategie scheitern müsste.
Das Rückzahlungsproblem bleibt offen.

Zusätzlich wurden 18 unveränderte Wirtschaftsstarts bis Runde zwölf geprüft:
drei, vier und fünf Spieler, jeweils Seeds null bis fünf, mit der bisherigen
zyklischen Zuordnung der Botprofile. Bei drei und vier Spielern scheidet
niemand aus. In den sechs Fünf-Spieler-Partien scheiden dagegen insgesamt
13 Bots aus. Unterschiedliche Seeds garantieren keine vollständig
unabhängigen Geländeformen; die Prüfung erweitert Spielerzahl und
Profilzuordnung, ist keine statistische Stärkebewertung.

Ein konkreter vermeidbarer Fall betrifft Spieler 4 bei fünf Spielern,
Seed 3. Er beginnt mit sechs Holz und genug Ziegeln für Nahrung und Kohle.
Beide passenden Felder sind frei und mit Stärke drei angeschlossen. Vor
seinem ersten Zug verkauft er jedoch drei Holz an einen anderen Bot.
Danach baut er nur einen Viehhof; späteres Material und Geld ersetzen den
verlorenen frühen Aufbau nicht rechtzeitig. In Runde drei scheidet er bei
fehlenden drei Kohle aus, obwohl sein Kohlevorkommen weiterhin frei ist.

Die bisherige Zweibaureserve schützte nur eine unmittelbar gefährdete
nächste Verwaltungsphase. Sechs Anfangseinheiten verdeckten diesen Bedarf.
Nun schützt sie auch eine bereits vollständig bezahlbare Zweibaufolge,
wenn diese den gesamten bestehenden Verwaltungsbedarf durch tatsächlichen
Abbau deckt. Jeder Bau und die folgende Versorgung werden mit der Engine
geprüft. Die Suche bleibt auf zwölf erste und zwölf zweite Kandidaten
begrenzt. Bei fremden Handelsantworten wird zuvor der eigene bevorstehende
Prozug einschließlich bekannter Zahlungen abgewickelt. Vorhandene
Verwaltungsvorräte ersetzen den Nachweis der eigenen Produktion nicht.
Ohne vollständige bezahlbare Folge bleibt die bisherige Einzelreserve;
fehlende Standorte, Materialien, Käufe oder Einnahmen werden nicht erfunden.
Die bestehende Freigabe von Baustoffen für bekannte offene Geldzahlungen
hat weiterhin Vorrang.

Der neue Regressionstest schlug vor der Änderung mit drei statt sechs
reservierten Holz fehl. Drei Anwendungstests prüfen jetzt die Reserve für
alle Profile, fehlende Kohleflächen beziehungsweise fehlendes Material,
eine unbezahlte Zinsverpflichtung sowie ein echtes Holz-Kaufangebot. Der
Koordinator lehnt den Verkauf ab, baut beide Versorgungsanlagen und durchläuft
drei echte Verwaltungszyklen ohne Ausscheiden oder technische Pause.
Speichern und Wiederherstellen erhalten den Zustand.

Im unveränderten Originalfall überlebt Spieler 4 nun bis Runde zwölf mit
je drei Nahrung und Kohle als eigenem Ertrag. In diesem Lauf sinkt die Zahl
ausgeschiedener Spieler von drei auf zwei; über die sechs Fünf-Spieler-Partien
von 13 auf zwölf. Das ist eine nachgewiesene Verbesserung dieses Aufbaus,
keine Lösung sämtlicher Fünf-Spieler-Versorgungsprobleme. Bei drei und vier
Spielern bleiben die bisherigen Schrittzahlen und das Überleben unverändert.
Andere Ausfälle betreffen unter anderem fehlende freie eigene Nahrungs- oder
Kohlevorkommen und benötigen eine gesonderte Erschließungs- oder Handelsanalyse.

Die Baseline liegt unter `/tmp/zentralbank-bot-streuung-baseline-*.txt`, die
Aktionen vor der Änderung unter `/tmp/zentralbank-bot-streuung-diagnose2.txt`.
Der rote Regressionstest ist in `/tmp/zentralbank-bot-fruehe-reserve-rot.log`
und die gezielte Prüfung in `/tmp/zentralbank-bot-fruehe-reserve-kontrolle.log`
dokumentiert.

Der abschließende Gesamtlauf besteht mit 464 Tests (260 Domäne,
171 Anwendung, 33 Simulation), ohne Fehler oder übersprungene Tests.
Architekturprüfung und `git diff --check` bestehen. Laufzeit 102 Sekunden,
Protokoll `/tmp/zentralbank-bot-fruehe-reserve-final.log`; abschließende
Partienauszüge `/tmp/zentralbank-bot-fruehe-reserve-final-*.txt`.
Die acht bisherigen kurzen Szenarien, sechs Industrie-Langzeitpartien und
die bisherigen langen Startkontrollen behalten ihre Schrittzahlen, Runden
und Ergebnisse. Die endfällige Rückzahlung und die übrigen zwölf
Versorgungsausfälle der neuen Fünf-Spieler-Kontrollen bleiben offen.

## 14. November: neue Importhäfen und Finanzierung akuter Einfuhren

Die nächste Schleife erweitert die bisherigen Tests um drei unveränderte
Europa-Vorlagen: kompakt, klein und mittel, jeweils fünf Bots mit den
vorhandenen 100 Mark und sechs Einheiten jedes Rohstoffs. Die kompakte
Auflösung empfiehlt drei bis vier Spieler; ihr Fünf-Spieler-Lauf ist ein
zusätzlicher Belastungsfall. Die beiden anderen Auflösungen unterstützen
fünf Spieler innerhalb ihrer Empfehlung. Vor der Änderung enden alle drei
Partien in Runde zwei mit vier ausgeschiedenen Spielern, nach 77, 79 und
82 Koordinatorschritten. Die mittlere Vorlage besitzt beim ersten Spieler
freie eigene Nahrungs- und Holzstandorte, aber kein direkt angeschlossenes
Kohlevorkommen. Der vorhandene Hafenplaner konnte ausschließlich bereits
gebaute Häfen anschließen.

Der Hafenplaner kann nun auch einen neuen Hafen erschließen. Das gilt im
eigenen regulären Epizug, wenn kein intakter eigener Hafen vorhanden ist,
kein Außenhandel möglich ist und eine Verwaltungslücke nicht durch einen
aktuell zulässigen Abbaubau geschlossen werden kann. Der tatsächliche Abbau
deckt diese Lücke nicht, und der Bestand reicht dafür nicht für zwei weitere
Zyklen. Damit entsteht kein allgemeiner Vorrang für Häfen vor zulässigem
eigenem Rohstoffabbau.

Die begrenzte Suche prüft höchstens sechs neue Landschienen und zwölf
Küstenziele. Schienen, Mindestabstand, Hafenstandort, Materialkosten, Blockaden
und anschließende Importe werden mit der Engine geprüft. Vorhandene intakte
Schienen bleiben kostenlos. Bei bereits fertigem Schienenweg wird die
Hafenbauaktion direkt bewertet; eine leere Schienenliste ist zulässig.
Der abschließende Importbedarf deckt zwei Netto-Verwaltungszyklen einschließlich
des zusätzlichen Hafens. Nur bestehender Abbau wird angerechnet. Fehlende
Importpreise oder Geld führen zum Verzicht. Ein Projekt darf einschließlich
Importen höchstens 64 Aktionen umfassen. Zwei folgende eigene Prozüge werden
zusätzlich mit tatsächlichen Vorräten, Versorgungsreihenfolgen und bekannten
Zahlungen bis zum erfolgreichen Abschluss simuliert, ohne spätere Käufe,
Verkäufe, neue Anlagen oder Kredite vorauszusetzen. Jeder tatsächlich
ausgeführte erste Schritt wird danach erneut bewertet; der Vorschauimport
ist kein vorab gebuchter Bestand und keine Zusage über spätere Marktänderungen.

Die erste Partienprüfung mit Hafenbau fand einen weiteren Fehler: Auf der
kompakten Karte pausierte Spieler 2 in Runde drei nach 36 Prozugaktionen.
Er hielt 2,77 Mark und eine Nahrung, brauchte noch zwei Nahrung, behielt aber
drei Holz, zwei Ziegel und sechs Kohle für spätere Reserven. Der aktuelle
Nahrungsmarktpreis betrug 10,99 Mark; ein tatsächlicher Hafen war verfügbar.
Die laufende Hauptbahnhofpflicht benötigte nur drei seiner sechs Kohle.
Die für den nächsten Zug und Ausbau zurückgehaltenen Bestände verhinderten
weitere Exporte, obwohl die Engine noch wirtschaftliche Rettung erlaubte.
Das war eine technische Pause und kein reguläres Ausscheiden.

Bei aktuell fehlender Versorgung mit realem Hafenzugang und bekannten Preisen
vergleicht die Reserve nun den Kontostand mit den tatsächlichen Importkosten
zuzüglich offener laufender Geldpflichten. Reicht das Geld nicht, werden
Zukunfts- und Baureserven für Verkäufe freigegeben. Sämtliche noch offenen
aktuellen Rohstoffpflichten bleiben geschützt. Ohne Hafenzugang, ohne
vollständige bekannte Importpreise oder bei ausreichendem Geld bleibt die
bisherige Reserve erhalten. Diese Änderung ermöglicht echte Exporte und
Einfuhren anstelle eines Reservierungsstillstands; sie erzeugt keine Ware
oder Liquidität und verspricht keine Finanzierung aller späteren Züge.

Die gezielten Hafentests prüfen für alle Profile die vollständige Wiedergabe
von Schienen, Neubau und sechs Kohleimporten sowie zwei echte Verwaltungszyklen
ohne weitere Einfuhren. Gegenfälle prüfen Material, Preise, exaktes Geldbudget,
bekannte Rückzahlung und einen bereits fertigen Schienenweg. Der vorher rote
Neubautest ist unter `/tmp/zentralbank-bot-hafenneubau-rot.log` dokumentiert.
Zwei weitere Anwendungstests prüfen echte Export-/Importfinanzierung bis zum
Prozugabschluss, den Schutz der aktuellen Pflichten und die drei Gegenfälle
Geld, Preis und Hafenzugang.

Die drei Originalpartien laufen nach beiden Änderungen ohne technische Pause.
Kompakt endet in Runde sieben nach 543 Schritten mit demselben Sieger,
klein in Runde sechs nach 332 Schritten mit Spieler 1 als Sieger. Mittel
erreicht die Beobachtungsgrenze Runde acht nach 529 Schritten mit zwei
verbleibenden Spielern statt eines Endes in Runde zwei. Die ersten beiden
Spieler haben dort je sechs Nahrung und drei Holz als eigenen Ertrag und
decken weitere Bedürfnisse durch tatsächlich ausgeführten Handel. Diese
Verläufe belegen nutzbaren Hafenzugang und den behobenen Stillstand; längere
Partien allein beweisen keine allgemein höhere Spielstärke. Drei Spieler
scheiden auf der mittleren Karte weiterhin aus. Die begrenzten Vorräte und
die längerfristige Finanzierung der Einfuhren bleiben eine offene Schwäche.

Vorher-Ausgaben liegen unter `/tmp/zentralbank-bot-vorlagen-streuung-baseline.txt`,
die erste Pause unter `/tmp/zentralbank-bot-hafenneubau-pause.txt`, der gezielte
Nachher-Lauf unter `/tmp/zentralbank-bot-hafenneubau-finanzierung.txt`.

Eine zusätzliche Geometrieauswertung ordnet die verbleibenden zwölf Ausfälle
der synthetischen Fünf-Spieler-Karten genauer ein: In allen sechs Seeds
umfasst jedes vom Hauptbahnhof aus über zulässige Landkanten erreichbare
Netz sieben Ecken und besitzt wegen des Mindestabstands kein neues
Stationsziel. Die direkte maximale Kohleproduktion beträgt über alle fünf
Spieler zwölf bei einem Verwaltungsbedarf von 15. Die direkte mögliche
Nahrungsproduktion beträgt dagegen 18. Ein reines Schienenprojekt kann die
fehlende Kohle dort nicht erschließen. Die Rechnung beweist keine optimale
Gesamtstrategie: Zusätzliche Nahrungsproduktion für Handel kann weiterhin
andere Ausfälle verhindern. Die Kartengeometrie wurde nicht geändert, und
keine Ausgabe wird als fiktiver laufender Abbauertrag verbucht.

Der abschließende Gesamtlauf besteht mit 470 Tests (260 Domäne,
176 Anwendung, 34 Simulation), ohne Fehler oder übersprungene Tests.
Architekturprüfung und `git diff --check` bestehen. Laufzeit 153 Sekunden,
Protokoll `/tmp/zentralbank-bot-hafenneubau-final.log`; abschließende
Partienauszüge `/tmp/zentralbank-bot-hafenneubau-final-*.txt`.
Die Zusammenfassungen aller sechs bisherigen Industrie-Langzeitpartien,
acht kurzen Szenarien und sechs langen Startkontrollen sind gegenüber der
vorigen Schleife identisch. Auch die 18 synthetischen Streuungsstarts
behalten ihre Schrittzahlen und Ergebnisse. Die neue Verbesserung betrifft
die drei zusätzlich geprüften Originalvorlagen und die nachgewiesene
Importfinanzierungs-Pause. Weitere Schleifen sollten tragfähige wiederholte
Importfinanzierung und tatsächliche Absatzmöglichkeiten zusätzlicher
Versorgungsproduktion untersuchen.

## 14. November: Nahrungsproduktion für tatsächlich finanzierbaren Absatz

Die nächste Schleife untersucht die verbleibenden Nahrungsengpässe der
Fünf-Spieler-Kompaktkarten. Eine zusätzliche Bewertung allein verändert
zunächst keine der 18 Partien. Der frühere Verlauf zeigt den vorgelagerten
Engpass: Ein Ziegelbrenner belegt beim möglichen Lieferanten eines der beiden
Ebenenfelder. Danach reicht die verbleibende Nahrungsfläche nur für seine
eigene Verwaltung. Ein später erkannter Käufer kann die verlorene Fläche
nicht zurückgeben.

Der Platzschutz für Verarbeiter berücksichtigt nun begrenzt finanzierte
Nahrungsnachfrage. Ein anderer lebender Bot muss seinen bevorstehenden
regulären Prozug mit echten Vorräten und Zahlungen abschließen können.
Danach benötigt er zusätzliche Nahrung und besitzt nach seinen bekannten
Geldreserven genug Geld für zwei Lieferungen zum gegenwärtigen Preis.
Für einen solchen Kunden wird höchstens ein zusätzlicher Ertrag von drei
berücksichtigt. Würde ein Verarbeiter die aktuell insgesamt erreichbare
Nahrungsproduktion unter Eigenbedarf plus diese Menge drücken, wird eine
gleich stark angeschlossene geeignete Alternative bevorzugt. Sie muss
weiterhin positive Wirtschaftlichkeit, den bestehenden Einsatzquellenschutz
und die normalen Bauprüfungen bestehen und darf weder Wald noch ein
ausgewiesenes Rohstoffvorkommen tragen. Dabei werden auch weitere solche
Rohstoffplätze als Ausweichkandidaten verworfen, solange eine wirklich
quellenschonende Alternative vorhanden ist. Ohne solche Alternative bleibt der
ursprüngliche Bau zulässig. Der Platzschutz erhält eine Möglichkeit; er ist
noch kein vollständiger Nachweis des späteren Produktions- und Absatzaufbaus.
Runde null verwendet diese Erweiterung nicht.

Für die eigentliche Investitionsentscheidung gibt es einen strengeren
Nachweis. Ein zusätzlicher Viehhof oder Angler erhält nur dann einen
Absatzbonus, wenn die vorhandene eigene Nahrungsproduktion den eigenen
Bedarf bereits deckt. Die Anlage wird mit tatsächlich vorhandenen
Baustoffen gebaut. Für höchstens sechs Botkunden werden anschließend jeweils
zwei Lieferzyklen geprüft: zuerst dessen nächster Prozug, dann der nächste
eigene Prozug, anschließend ein echtes Geldangebot und dessen Annahme mit
der Engine. Die relativen Zugreihenfolgen und Fälligkeitsrunden bleiben
erhalten. Jeder dieser Prozüge erfüllt seine aktuellen Verwaltungs- und
Geldpflichten ohne zusätzliche Käufe oder Bauten. Die Liefermenge ist auf
den neuen Ertrag, den wirklichen Bestand und den folgenden Nettobedarf des
Kunden begrenzt. Dessen Geld muss nach jeder Lieferung die bekannte nächste
Zahlung weiter decken. Ein tatsächlich ausführbares günstigeres gleiches
Angebot verhindert die Absatzannahme; ein noch offenes eigenes Nahrungsangebot
verhindert zusätzliche Offerten in dieser Vorschau.

Bereits vorhandene Nahrung und der Ertrag der alten Anlagen werden von den
zusätzlich zurechenbaren Verkäufen abgezogen. Nur wenn der so berechnete
Mehrerlös die gesamten heutigen Marktwerte der Baustoffe übersteigt, gibt
es zusätzliche Baupunkte. Unbekannte Baustoffpreise erlauben keinen solchen
Bonus. Der Bonus ist begrenzt und ersetzt keine aktuelle Versorgung oder
Engineprüfung. Die Vorschau verwendet heutige Preise und unveränderte
Anlagen; sie ist keine Garantie späterer Nachfrage, freier Seewege oder
unveränderter Preise. Es wird nichts in den tatsächlichen Spielstand
vorweg gebucht. Gleiche numerische Ergebnisse werden innerhalb eines
Bauplaners nach Anlagentyp und den Anschlussursprüngen/-stärken aller Spieler
wiederverwendet; diese bestimmen auch die Verwaltungszuordnung des Abbauertrags.

Ist die eigene Nahrung bereits durch vorhandenen Abbau und eine tatsächliche
erfolgreiche Vorschau des nächsten Verwaltungszyklus gedeckt, wird ohne den
belegten Mehrabsatz keine weitere Farm gebaut. Der erhaltene Bauplatz ist
kein Auftrag, den Vorrat unabhängig von Nachfrage weiter zu erhöhen.

Vier neue Anwendungstests prüfen den wirtschaftlich orientierten Anbieter
mit und ohne Botkunden, Gegenfälle für Geld, Ausgangsbestand, alte Kapazität,
vorzeitigen Versorgungsausfall des Kunden, Fälligkeit, fehlenden Baustoffpreis
und ein günstigeres Konkurrenzangebot. Weitere Gegenfälle verlangen einen
weiterhin zulässigen Verarbeiter ohne zahlungsfähige Nachfrage oder ohne
Ausweichplatz. In der echten Koordinatorpartie bauen alle drei Profile die
zusätzliche Nahrungsanlage und verkaufen sechs neu erzeugte Nahrung für
insgesamt 30 Mark. Die fünf bezahlten Baustoffeinheiten besitzen zusammen
einen Marktwert von 25 Mark. Beide Parteien bleiben während dieser beiden
Lieferzyklen versorgt; Speichern und Wiederherstellen einschließlich
Vorschau bleiben identisch. Dafür benötigen alle Profile 17 Schritte.

Im ursprünglichen Fünf-Spieler-Lauf mit Seed null errichtet Spieler 4 nun
einen zusätzlichen Viehhof, dessen Bewertung zwei Lieferungen mit 30 Mark
Mehrerlös bei 25 Mark Baumaterialwert nachweist. Der Kunde ohne Nahrungsfeld
erreicht im abschließend eingegrenzten Lauf Runde sieben statt Runde vier
und besitzt inzwischen eigenen Holzabbau. Er scheidet anschließend mit
leerem Konto und drei fehlenden Nahrung aus. Die Zahl ausgeschiedener Spieler bis Runde zwölf bleibt dort
zwei. Auch insgesamt bleiben es zwölf über die sechs Fünf-Spieler-Partien.
Der zusätzliche reale Absatz und seine Amortisation sind der Fortschritt;
mehr Schritte oder späteres Ausscheiden allein beweisen keine höhere
Spielstärke. Der laufende Handelsbedarf benötigt weiterhin eine tragfähige
Einkommensquelle beim Käufer.

Die zwölf Drei-/Vier-Spieler-Kontrollen erreichen weiterhin Runde zwölf ohne
Ausscheiden. Auszüge der isolierten Absatzbewertung liegen unter
`/tmp/zentralbank-bot-absatz-streuung.txt`, der kombinierten Standortprüfung
unter `/tmp/zentralbank-bot-absatz-flaechen-streuung.txt`; gezielte Kontrollen
unter `/tmp/zentralbank-bot-absatz-kontrolle.log`.

Eine breite Zwischenkontrolle zeigte eine reale Nebenwirkung: Im vollständigen
Szenario mit Seed 43 stieg die Zahl der Schuldenstriche von null auf eins.
Zunächst verdrängte der Brenner einen Ölstandort; ein weiterer Versuch erhielt
den Ölplatz, investierte aber weiterhin ohne belegten Absatz in eine zusätzliche
Farm. Dadurch fehlten später Fläche und Material für den fortlaufenden
Treibstoffnachschub. Die genannten Einschränkungen der Standortalternativen
und des zusätzlichen Farmbaus beheben diese konkrete Verschlechterung.
Eine Regressionsprüfung verlangt im vollständigen Szenario 43 weiterhin
keinen Schuldenstrich. Der ursprüngliche ausgeschiedene Spieler bleibt
unverändert. Die Zwischenprüfungen sind unter
`/tmp/zentralbank-bot-absatz-quellenschutz*.log` und die gezielte Korrektur
unter `/tmp/zentralbank-bot-absatz-bedarf.log` dokumentiert.

Der abschließende Gesamtlauf besteht mit 474 Tests (260 Domäne,
180 Anwendung, 34 Simulation), ohne Fehler oder übersprungene Tests.
Architekturprüfung und `git diff --check` bestehen. Laufzeit 152 Sekunden,
Protokoll `/tmp/zentralbank-bot-absatz-final.log`; abschließende Auszüge
`/tmp/zentralbank-bot-absatz-final-*.txt`. Die Zusammenfassungen aller acht
bisherigen kurzen Szenarien, sechs Industrie-Langzeitpartien und sechs
langen Startkontrollen sind gegenüber der vorigen Schleife wieder identisch.
Auch die drei Europa-Kontrollen behalten Schrittzahlen und Ergebnisse.
In sieben der zwölf kleineren Streuungsläufe ändern sich die Schrittzahlen
um minus fünf bis plus drei; das Erreichen von Runde zwölf ohne Ausscheiden
bleibt in allen erhalten. Diese Abweichungen sind kein eigenständiger
Stärkenachweis.

Die abschließenden Fünf-Spieler-Kontrollen benötigen für Seeds null bis fünf
202/159/211/158/218/202 Schritte; weiterhin scheiden je zwei Spieler aus.
Die fehlende dauerhafte Einnahmequelle der Nahrungskunden bleibt offen.
Die Absatzvorschau betrachtet je Anlage einen Kunden über zwei Zyklen und
verteilt die Kapazität noch nicht gemeinsam auf mehrere Kunden. Für eine
breitere Stärkebewertung fehlen weiterhin zusätzliche Karten sowie ein
Vergleich wechselnder Strategien unter denselben Startbedingungen.

## 14. November: sicher nachrückendes Bauholz vor bezahlter Beschaffung nutzen

Die nächste Schleife untersucht die Ausgaben importabhängiger Bots.
Die bestehende Aufzeichnung des ersten Spielers auf der mittleren
Europa-Karte enthält elf importierte Holz für 71,50 Mark und später
18 exportierte Holz. Das ist zunächst eine auffällige Zahlungsfolge,
kein Beweis, dass jeder frühere Kauf unnötig war. Frühe Bauten und deren
Produktionsbeginn können einen Preisaufschlag rechtfertigen.

Der Bauplaner stellt nun den tatsächlichen Holzzuwachs des nächsten
eigenen Prozuges bereit. Das gilt ausschließlich für den aktiven Bot im
regulären Epizug und bestehenden Holzabbau. Versorgung und bekannte Zahlungen
werden mit der Engine vollständig bis zum Epizug abgeschlossen. Ohne diesen
Erfolg wird kein Holz angerechnet. Die Differenz zwischen anschließendem
und aktuellem Bestand muss den gesamten noch offenen Holzbedarf der
berechneten Baureserve decken. Es werden weder Importe noch weitere Bauten
oder Kreditaufnahme für diesen Nachweis angenommen und keine künftigen
Rohstoffe in den laufenden Spielstand gebucht.

In dieser Situation verzichtet die normale Handelsbewertung auf einen
vorgezogenen Außenimport für die Baureserve. Die gleiche Prüfung betrifft
reine, bezahlte Inlandskäufe von Holz, wenn tatsächlich ein freier
Außenhandelszugang und ein öffentlicher Holzpreis bestehen. Ein Kauf bleibt
zulässig, wenn sein Nettopreis höchstens dem gegenwärtigen kalkulierten
Exportpreis derselben Holzmenge entspricht. Geschenke, Warentausch und
gemischte Pakete erhalten diese neue Ablehnung nicht. Ohne sicheren oder
ausreichenden Nachschub bleibt das bisherige Kaufverhalten bestehen.
Die anderweitige höhere Bewertung eines vollständig geprüften konkreten
Beschaffungsprojekts bleibt ebenfalls erhalten. Das Ergebnis der
Holzvorschau wird innerhalb einer Entscheidung wiederverwendet.

Die erste Fassung behandelte nur Außenimporte. Sie sparte direkte Einfuhren,
lenkte aber unter anderem Geld in alternative Inlandskäufe um. Die mittlere
Europa-Partie endete dadurch bereits in Runde sieben statt die bisherige
Beobachtungsgrenze mit zwei Spielern zu erreichen. Diese Fassung wurde nicht
als fertige Verbesserung übernommen. Erst die gemeinsame Betrachtung beider
Beschaffungswege erhält in den Kontrollen wieder die beiden verbleibenden
Spieler bis Runde acht. Das erklärt die Einschränkung auch für teure
Inlandsofferten; bloß weniger Außenhandelsaktionen genügen nicht.

Vier neue Anwendungstests prüfen die Entscheidung, eine echte geringe
Anschlussstärke von eins, Ruinen, fehlende Versorgung und eine unbezahlbare
bekannte Rückzahlung. Ein Holznachschub von eins deckt einen Restbedarf von
eins, aber nicht die volle Reserve von drei. Preiswerte Inlandsangebote
bleiben annehmbar; teurere Anfragen und Annahmen werden nicht zum Ersatz eines
aufgeschobenen Imports. In der tatsächlichen Baukontrolle warten alle drei
Profile einen regulären Zyklus einschließlich fremdem Zug ab, versorgen
Hauptbahnhof und Hafen, erhalten drei Holz aus dem Förster und wählen danach
den echten Ziegelbrennerbau. Dabei bleibt das Konto bis einschließlich Bau
bei 100 Mark. Der heutige Importpreis für diese drei Holz wäre 3,90 Mark.
Speichern und Wiederherstellen erhalten den resultierenden Zustand.

Die abschließenden Originalpartien ergeben:

| Europa-Vorlage, fünf Bots | Vorher | Nachher |
| --- | --- | --- |
| Kompakt | Ende Runde 7, 543 Schritte, Sieger Spieler 5 | Runde 8, 513 Schritte, zwei Spieler verbleiben |
| Klein | Ende Runde 6, 332 Schritte, Sieger Spieler 1 | Ende Runde 6, 293 Schritte, derselbe Sieger |
| Mittel | Runde 8, 529 Schritte, zwei Spieler verbleiben | Runde 8, 494 Schritte, dieselben zwei Spieler verbleiben |

Der protokollierte erste Spieler der mittleren Vorlage importiert nun acht
statt elf Holz für 52 statt 71,50 Mark. Gleichzeitig kauft er eine zusätzliche
Ziegeleinheit, exportiert sechs Holz weniger und handelt andere Waren zu
veränderten Preisen. Die 19,50 Mark geringeren Holzausgaben sind daher kein
gleich großer Gesamtkontogewinn. Er hält am Ende weiterhin kein Geld und hat
noch keine dauerhaft finanzierte Einfuhrwirtschaft. Die Platzierungs- und
Preisänderungen betreffen alle Bots, nicht einen isolierten Herausforderer.
Weder die geringere Schrittzahl noch das längere Überleben beweist für sich
allgemein höhere Spielstärke.

Die neue Regel ist eine begrenzte Entscheidung zum Beschaffungszeitpunkt.
Sie bewertet den früheren Ertrag einer durch einen Kauf vorgezogenen Anlage
und Konkurrenz um Bauplätze noch nicht vollständig. Ein Verzicht auf jede
vorgezogene Beschaffung ist kein allgemeines Optimum. Weitere Vergleiche
sollten einzelne Strategien unter unveränderten Gegnern sowie den Zeitwert
zusätzlicher Produktion prüfen.

Die vor der Änderung fehlschlagende Reproduktion liegt unter
`/tmp/zentralbank-bot-holzaufschub-rot.log`, die verworfene reine
Außenhandelsfassung unter `/tmp/zentralbank-bot-holzaufschub-vorlagen.txt`
und die gezielten Grenztests unter
`/tmp/zentralbank-bot-holzaufschub-kontrolle.log`.

Der Gesamtlauf besteht mit 478 Tests (260 Domäne, 184 Anwendung,
34 Simulation) ohne Fehler oder übersprungene Tests. Architekturprüfung und
`git diff --check` bestehen. Laufzeit 151 Sekunden, Protokoll
`/tmp/zentralbank-bot-holzaufschub-final.log`; abschließende Auszüge
`/tmp/zentralbank-bot-holzaufschub-final-*.txt`. Alle 18 synthetischen
Wirtschaftskontrollen behalten Schrittzahlen und Ergebnisse. Die
Zusammenfassungen der acht kurzen Szenarien, sechs Industrie-Langzeitpartien
und sechs langen Startkontrollen sind gegenüber der vorigen Schleife
ebenfalls identisch, einschließlich der Prüfung gegen einen zusätzlichen
Schuldenstrich im vollständigen Szenario 43.

## 14. November: Zeitwert eines einzelnen fehlenden Bauholzes prüfen

Die nächste Schleife untersucht eine Grenze des zuvor eingeführten
Holzaufschubs. Ein sicherer eigener Holzzyklus allein beweist nicht, dass
Abwarten wirtschaftlich besser ist. Wenn genau ein Holz eine neue Anlage
sofort ermöglicht, kann deren früherer Ertrag den Kaufpreis übersteigen.
Die gezielte Reproduktion wurde vor der Änderung tatsächlich abgelehnt
(`/tmp/zentralbank-bot-holzzeitwert-rot.log`).

Für diesen Fall gibt es nun eine begrenzte Ausnahme. Sie gilt im eigenen
Epizug bei zwei vorhandenen Holz und einem tatsächlich ausführbaren
Einheitskauf. Außenimporte und bestehende reine Geldangebote werden mit der
Engine gebucht. Eine eigene Anfrage wird nur bei einem lebenden Botlieferanten
mit tatsächlich geprüfter Annahme angerechnet; eine mögliche Menschenantwort
wird nicht als Lieferung vorweggenommen. Nach dem Kauf muss das Geld die
bisherige freiwillige Zahlungsreserve weiterhin decken.

Die lokale Bauprüfung vergleicht Wirtschaftsregionen auf höchstens zwölf
angeschlossenen freien Feldern nach der normalen Bewertung. Nur wenn der
höchstbewertete Bau eine Abbauanlage ist, wird diese mit echten Baustoffen
errichtet und der nächste eigene Prozug einschließlich Versorgung und
bekannter Geldpflichten vollständig abgewickelt. Parallel wird derselbe
Prozug aus dem ursprünglichen Zustand ohne Kauf abgewickelt und danach
dieselbe Anlage am selben Ort gebaut. Kann einer dieser Wege nicht vollständig
ausgeführt werden, gibt es keine Ausnahme. Es werden keine künftigen Importe,
Kredite oder weiteren Bauten für die Verwaltung vorausgesetzt.

Anschließend werden die Bestandsunterschiede in der frühen Variante durch
tatsächlich erlaubte Außenhandelsaktionen ausgeglichen: Überschüsse werden
verkauft, Defizite gekauft. Dafür müssen die öffentlichen Preise bekannt sein
und jede Buchung muss ausführbar bleiben. Nach dem Ausgleich besitzt die
frühe Variante dieselben Rohstoffmengen wie die Wartevariante und denselben
Anlagentyp am selben Ort, bei unterschiedlichem Bauzeitpunkt. Nur ein strikt
größeres verbleibendes Geldkonto rechtfertigt die Ausnahme vom Aufschub.
Es handelt sich damit um einen ausführbaren Portfolioversuch, nicht um eine
unbelegte Bewertung eines theoretischen Bruttoertrags. Gleichstand reicht
nicht. Zahlen werden je Kaufaktion innerhalb derselben Entscheidung
wiederverwendet. Die Entscheidungsbegründung kennzeichnet den Geldvorsprung
ausdrücklich als Vorschau.

Die unabhängige Vergleichspartie beginnt mit zwei Holz, drei Ziegeln,
einem bestehenden Förster und einem freien Farmfeld. Nahrung kostet fünf
Mark, Holz eine Mark. Alle drei Profile wählen unter den vollständigen
erlaubten Aktionen zunächst den Holzimport für 1,30 Mark und danach die
tatsächliche Farm. Nach regulärem fremdem und eigenem Zug besitzt dieser
Weg drei Nahrung und ein Holz mehr als das Abwarten mit anschließendem
Farmbau. Nach wirklichen Ausgleichsverkäufen sind die Bestände gleich und
der Geldvorsprung beträgt für alle Profile 10,11 Mark. Die auf heutigen
Preisen beruhende Vorschau ergibt 9,90 Mark; die Differenz entsteht durch
die zwischenzeitliche reguläre Holzpreisfortschreibung. Diese Verkäufe
werden in den beiden Vergleichswegen ausdrücklich mit der Engine ausgeführt;
der Test behauptet keine automatische spätere Verkaufsentscheidung des Bots.

Vier zusätzliche Anwendungstests prüfen die neue Kaufentscheidung,
unrentablen oder exakt gleich teuren Absatz, unbekannte Preise, eine echte
Hafenblockade, bekannte Rückzahlung und fehlenden Bauplatz. Ebenso geprüft
werden ein echtes Inlandsangebot, bestätigte beziehungsweise fehlende
Botlieferungen und die unabhängigen vollständigen Vergleichswege für alle
Profile. Ein erster Gegenversuch mit leerem Auslandskonto war keine gültige
Ablehnungsbedingung: Laut bestehender Fachregel darf dieses Konto negativ
werden. Diese Regel wurde nicht geändert. Der Test prüft stattdessen die
tatsächliche Handelssperre und erhält ausdrücklich die Zulässigkeit bei
leerem Auslandskonto. Die bisherigen Aufschubtests bleiben bestehen.

Die Ausnahme löst keine allgemeine Bauzeitoptimierung. Sie erfasst nur
einen fehlenden Holzbaustoff, lokalen Abbaubau und einen eigenen Folgezyklus.
Verarbeitungsanlagen, größere Pakete, mehrere Baufolgen sowie vollständige
gegnerische Zwischenzüge und Preisänderungen werden nicht vorausgesagt.
Eine veränderte Lage führt zur Neubewertung nach jedem tatsächlichen Schritt.
Die heutige Außenhandelsmöglichkeit ist keine Zusage späterer Marktbedingungen.
Für allgemeine Spielstärke fehlen weiterhin Vergleiche einzelner neuer
Strategien mit unveränderten Gegnern.

Der abschließende Gesamtlauf besteht mit 482 Tests (260 Domäne,
188 Anwendung, 34 Simulation), ohne Fehler oder übersprungene Tests.
Architekturprüfung und `git diff --check` bestehen. Laufzeit 151 Sekunden,
Protokoll `/tmp/zentralbank-bot-holzzeitwert-final.log`; abschließende Auszüge
`/tmp/zentralbank-bot-holzzeitwert-final-*.txt`. Die 18 synthetischen
Streuungspartien, drei Europa-Kontrollen, acht kurzen Szenarien, sechs
Industrie-Langzeitpartien und sechs langen Startkontrollen behalten ihre
Partienzusammenfassungen gegenüber der vorigen Schleife unverändert.
Die neue Verbesserung ist in der gezielten Bau- und Vergleichspartie
nachgewiesen, keine zusätzliche Überlebenssteigerung dieser Kontrollen.

### 14. November: Gleichwertige frühe Holzbeschaffung vergleichen

Ein neuer Vergleichstest zeigt eine Preisumkehr durch die bisherigen
Aktionsprioritäten: Für denselben frühen Farmbau bevorzugte der Bot ein
vorhandenes Holzangebot für 1,20 Mark gegenüber einer vom Botlieferanten
tatsächlich akzeptierten Anfrage für eine Mark. Auch der Import für 1,30
Mark konnte diese günstigere Anfrage verdrängen.

Wenn die reguläre Bewertung jetzt eine Beschaffung mit positivem
Holzzeitwert auswählt, vergleicht sie deshalb die übrigen regulär bewerteten
Kandidaten für exakt denselben nachgewiesenen Bau. Eine Alternative ersetzt
die Auswahl nur bei strikt höherem prognostiziertem Geldvorsprung. Die
Priorität der Beschaffungsentscheidung gegenüber anderen Tätigkeiten bleibt
erhalten. Die Prüfung übernimmt die bisherigen Grenzen des Zeitwertmodells;
sie vergleicht weder unterschiedliche Bauprojekte noch bloße Lieferzusagen.
Ausgeschlossene oder regulär verworfene Aktionen werden nicht reaktiviert.

Der neue Test prüft alle drei Profile, Import gegen bestätigte Anfrage,
eine teurere und eine günstigere vorhandene Offerte sowie die unbestätigte
Anfrage an einen Menschen. Er führt den gewählten Kauf, gegebenenfalls die
wirkliche Lieferantenannahme und anschließend den normalen Bau mit der
Engine aus. Die Anfrage spart 0,30 Mark gegenüber dem Import beziehungsweise
0,20 Mark gegenüber der teureren Offerte. Die günstigere Offerte für 0,80
Mark gewinnt ihrerseits gegen die Anfrage für eine Mark.

Der erste Gesamtlauf deckte eine zusätzliche Kartenlesung bei gewöhnlichen
Verkaufsentscheidungen auf. Eine vorgeschaltete Prüfung von eigenem Epizug
und genau einem fehlenden Bauholz verhindert diese unnötige Planerzeugung.
Die bestehende Reserve-Lastprüfung und alle neun Holzaufschubtests bestehen
anschließend gemeinsam; die Lastgrenze wurde nicht gelockert.

Der abschließende Gesamtlauf besteht mit 483 Tests (260 Domäne,
189 Anwendung, 34 Simulation), ohne Fehler oder übersprungene Tests.
Architekturprüfung und `git diff --check` bestehen. Laufzeit 151 Sekunden,
Protokoll `/tmp/zentralbank-bot-holzlieferung-final.log`; Auszüge unter
`/tmp/zentralbank-bot-holzlieferung-final-*.txt`. Gegenüber dem vorigen
Zeitwertlauf sind alle 21 Streuungs- und Vorlagenzusammenfassungen, acht
kurzen Szenarien, 18 Industrie-Zwischenstände und fünf ausgegebenen
Langzeit-Abschlusszeilen identisch. Der nachgewiesene Fortschritt betrifft
die gezielte günstigere Beschaffung, keine zusätzliche Überlebenssteigerung
dieser Kontrollpartien.

### 14. November: Baustoffreserve an erreichbare Versorgungsvorhaben binden

Die Ausfallanalyse der unveraenderten Streuungspartien zeigt zwei getrennte
Probleme: fehlende eigene Nahrung beziehungsweise Kohle und Geldverbrauch
fuer Baustoffe ohne passenden Ausbauplatz. Im Fuenfspielerstart mit Seed 0
kauft Spieler 3 nach seinem Ziegelbrenner erneut Baustoffe, obwohl seine
Nahrungsluecke auf den erreichbaren Feldern nicht durch weiteren Abbau zu
schliessen ist. Eine Versorgungsluecke allein erzeugte bisher pauschal eine
Reserve von drei Holz und zwei Ziegeln.

Ein neuer Zukauf fuer die einfache Baureserve verlangt jetzt entweder
weiterhin einen positiv bewerteten Ausbau oder einen freien, tatsaechlich
angeschlossenen und fuer eine fehlende Versorgungsware geeigneten Bauplatz.
Dafuer werden die echten
Gelaende- und Vorkommensregeln sowie die Anschlussstaerke benutzt. Material
und kuenftige Versorgung werden bei dieser geometrischen Vorpruefung nicht
vorausgesetzt: Ein noch nicht bezahlbarer, aber passender Versorgungsbau
darf weiterhin zur Beschaffung fuehren. Die gesondert nachgewiesenen
Zweibau-, Holzaufbau- und Industriestartreserven bleiben erhalten. Ein
geometrisch geeigneter Platz ist weiterhin keine vollstaendige Bauzusage.
Bestehende Baustoffe bleiben bei offener Netto-Versorgungsluecke bis zur
bisherigen Einzelbaugrenze geschuetzt. Ohne konkreten Bauplatz wird die
Reserve dafuer auf den schon vorhandenen Bestand begrenzt; sie erzeugt
keine weitere Beschaffung.

Der neue Regressionstest weist die bisherige Reserve trotz voll belegter
Karte und fehlender Nahrungserzeugung nach. Drei vorhandene Importpruefungen
enthielten ebenfalls Baustoffziele auf voll belegten Karten. Der Test fuer
den Einsatzimport statt Fertigware hat deshalb jetzt einen echten freien
Bauplatz. Nach Bebauung des letzten Platzes werden exakt drei Holz fuer den
tatsaechlichen Bau importiert; der bisherige erneute Kauf von drei Holz
entfaellt. Die Finanzierungspruefung verlangt weiterhin die naechste
Versorgung und erhaelt den schon vorhandenen Materialpuffer. Der Reserve-Lasttest benutzt
nun einen Hauptbahnhof mit erreichbarem Ausbauplatz statt eines isolierten
Bahnhofs; seine 600 entfernten Anlagen und die Grenze von einmaliger
Reserveberechnung bleiben bestehen.

Im ersten, spaeter verworfenen Vergleich bleiben alle zwoelf Drei- und Vier-Spielerstarts bis
Runde 12 ohne Ausfall. Die sechs Fuenf-Spielerstarts behalten jeweils zwei
Ausfaelle; bei Seed 4 verschiebt sich der Nahrungsmangelausfall von Runde 7
auf Runde 8. Europa klein endet nun in Runde 8 statt Runde 6, weiterhin mit
Spieler 1 als Sieger und vier Ausfaellen. Europa kompakt und mittel behalten
ihre Zusammenfassungen. Dies ist ein Vergleich aller Bots mit derselben
neuen Policy, kein Nachweis einer hoeheren Siegquote gegen unveraenderte
Gegner. Der anschliessende Gesamtlauf zeigte jedoch im kombinierten
Kriegs-/Schuldenszenario mit Seed 43 einen zusaetzlichen Schuldenstrich.
Das pauschale Freigeben vorhandener Baustoffe wurde deshalb verworfen;
die anschliessende Variante begrenzt nur den Zukauf und behaelt den
vorhandenen Puffer bei einer Netto-Versorgungsluecke. Die bestehende
Schuldenstrich-Regression wurde nicht abgeschwaecht.

Die Puffervariante allein beseitigte die Regression noch nicht. Die erste
abweichende Aktion war ein Kohlekauf statt des bisherigen Tauschs von zwei
Ziegeln gegen zwei Kohle: Der Handelspartner meldete keinen Ziegelbedarf
mehr an, weil seine noch offene Versorgung den spaeteren Ausbau schon aus
der Materialreserve entfernte. Die reine Bedarfspruefung fuer einen
bewertbaren Ausbau verlangt deshalb nicht mehr vorab die kuenftige
Versorgung. Sie erfindet weder Material noch einen Bau; nur die Beschaffung
wird vorbereitet. Die tatsaechliche Bauentscheidung behaelt ihre bisherigen
Engine- und Zukunftspruefungen. Damit bestehen alle acht kurzen Szenarien
wieder mit unveraenderten Zusammenfassungen einschliesslich der
Schuldenstrich-Regression.

Mit dieser korrigierten Variante verschiebt sich der Nahrungsmangelausfall
in Seed 2 von Runde 8 auf Runde 9 und in Seed 4 von Runde 7 auf Runde 8.
Die anderen zehn Ausfaelle dieser sechs Fuenf-Spielerpartien behalten ihre
Runde. Die zwoelf Drei- und Vier-Spielerpartien bleiben unveraendert versorgt.
Europa klein endet jetzt in Runde 7 statt Runde 6 mit Spieler 5 als Sieger
statt Spieler 1. Kompakt und mittel bleiben unveraendert. Der andere Sieger
ist fuer sich kein Staerkenachweis; der konkrete Fortschritt ist der
nachgewiesene Importstopp ohne Bauziel und die laengere Versorgung zweier
Bots in den synthetischen Vergleichspartien.

Der abschliessende Gesamtlauf besteht mit 484 Tests (260 Domaene,
190 Anwendung, 34 Simulation), ohne Fehler oder uebersprungene Tests.
Architekturpruefung und `git diff --check` bestehen. Laufzeit 156 Sekunden;
Protokoll `/tmp/zentralbank-bot-bauplatzreserve-final.log`, Auszuege unter
`/tmp/zentralbank-bot-bauplatzreserve-final-*.txt`. Alle acht kurzen
Szenarien und 18 Industrie-Zwischenstaende bleiben unveraendert. Vier der
fuenf ausgegebenen langen Abschlusszeilen bleiben ebenfalls unveraendert.
Die Partie mit sechs Wirtschaftsanlagen je Startspieler endet jetzt in
Runde 8 statt 9, bei gleichem Sieger und gleicher Rangfolge. Der spaetere
Verlierer mit nur einem Kohleertrag scheidet eine Runde frueher aus;
der Sieger behaelt am Ende 267,48 Mark statt zuvor null. Diese gemischte
Wirkung wird nicht als allgemeine Verbesserung aller Ueberlebenszeiten
gewertet. Fuer die naechste Schleife bleibt der Vergleich einzelner
Strategieaenderungen gegen unveraenderte Gegner besonders relevant.

### 14. November: Ein neuer Bot gegen eingefrorene Referenzgegner

Der folgende Versuch trennt erstmals die Wirkung auf den geaenderten Sitz
von der Wirkung einer gleichzeitig geaenderten Gegnerschaft. Unter
`tools/simulation/experimente/baureserve-vergleich` liegen ein optionaler
Vergleichstest, die vollstaendige eingefrorene Anwendungsreferenz als
Kotlin-Quellarchiv, Pruefsummen, Vorbereitungsskript, Gradle-Initialisierung,
eine Anleitung und die 35 gepaarten Ergebnisse als TSV. Die Referenz wurde
aus den aktuellen Anwendungsquellen durch gezielte Ruecknahme der letzten
Baureserve-Aenderung rekonstruiert. Pakettrennung haelt ihre internen
Planer, Reserveberechnungen und Tauschkandidaten von der aktuellen Policy
getrennt. Engine, Regeln, Koordinator und Startzustaende sind gemeinsam.
Das Quellarchiv verhindert, dass spaetere Produktionsaenderungen die
Referenz stillschweigend mitveraendern.

Sieben reine Referenzkontrollen reproduzieren die vorherigen Schrittzahlen:
sechs synthetische Fuenf-Spielerstarts mit Seeds 0 bis 5 sowie Europa klein.
Danach wird jeder der fuenf Sitze einzeln durch die aktuelle Strategie
ersetzt. Insgesamt sind das 42 ausgefuehrte Partien, davon 35 gepaarte
Herausfordererfaelle. Alle erreichen ohne technische Pause ihre Grenze
oder ein natuerliches Ende und bestehen den Speichern-/Laden-Vergleich.

In den 30 synthetischen Herausfordererfaellen tritt zweimal ein um eine
Runde spaeterer eigener Ausfall ein, 28-mal bleibt die beobachtete eigene
Ausfallrunde beziehungsweise das Ueberleben bis Runde 12 gleich. Bei den
fuenf Europa-Faellen bleibt die eigene Ausfallrunde beziehungsweise das
Ueberleben ebenfalls gleich. Keine fruehere Herausfordererausscheidung,
aber auch keine zusaetzlichen Herausforderersiege wurden beobachtet.
Die Kontostaende fallen gemischt aus: zweimal +10 Mark, zweimal -15 Mark,
einmal -4,11 Mark, sonst unveraendert. Waren, Anlagen und Schulden sind
darin nicht bewertet. Die kleine Auswahl strukturell aehnlicher Starts
belegt keine allgemeine Siegquotensteigerung.

Ein besonders deutlicher Kontrollfall ist Europa klein: Wenn nur Spieler 4
geaendert wird, wechselt der spaetere Sieger von Spieler 1 zu Spieler 5,
obwohl der geaenderte Spieler 4 weiterhin in Runde 2 ausscheidet. Ein
anderer Gesamtsieger bei gleichzeitig geaenderten Bots waere daher kein
Beleg fuer einen Vorteil des jeweils betrachteten Bots. Fuer die naechste
Optimierung sind die beiden Faelle mit 15 Mark geringerem Kontostand
gezielt auf ihre Ausgaben und erworbenen Bestaende zu untersuchen.

Der optionale Vergleich besteht in 122 Sekunden; Protokoll
`/tmp/zentralbank-bot-gegnervergleich/lauf.log`. Die versionierte
Ergebnistabelle liegt in
`tools/simulation/experimente/baureserve-vergleich/ergebnisse-2026-11-14.tsv`.
Eine vollstaendige Wiederherstellung aller 19 Referenzquelldateien aus dem
Archiv wurde auf Bytegleichheit geprueft. Normaler und optionaler
Testquellensatz kompilieren, die Architekturpruefung und
`git diff --check` bestehen. Die Produktionsstrategie wurde in dieser
Schleife nicht weiter geaendert; der Fortschritt ist der isolierte
Wirksamkeitsvergleich und eine fuer die naechsten Versuche feste Referenz.

### 14. November: Kontodifferenzen gegen Warenbestand und Zeitpunkt pruefen

Die beiden vermeintlichen 15-Mark-Verschlechterungen sind keine
zusaetzlichen Ausgaben. Vier gezielt protokollierte Partien zeigen einen
entgangenen Verkauf von drei Holz fuer 15 Mark. Der aktuelle Bot besitzt
am Ende jeweils drei Holz mehr, dieselben uebrigen Waren und dieselben
angeschlossenen Anlagen. Im Start mit Seed 2/Spieler 2 stehen 150 Mark
plus 380 Mark Lagerwert nun 135 Mark plus 395 Mark Lagerwert gegenueber;
der Sachwert bleibt 125 Mark. Bei Seed 4/Spieler 1 sind es 200 plus 470
gegenueber 185 plus 485 Mark; Sachwert unveraendert 150 Mark. Nominale
Anleiheschulden bestehen in beiden Faellen nicht. Der Vergleichstest
prueft die Bestandsdifferenz und den Ausgleich von Konto und Lagerwert
ausdruecklich. Ein Lagerbuchwert ist weiterhin kein liquidierter Erloes.
Auch die beiden Zehn-Mark-Kontovorteile entsprechen einem jeweils zehn
Mark niedrigeren Lagerwert.

Eine weitere gezielte Vergleichspartie je Strategie klaert Europa
klein/Spieler 4: Die Referenz kauft in Runde 0 drei Holz fuer 15 Mark und
verkauft diese in Runde 1 fuer 19,11 Mark. Der aktuelle Bot laesst den
Kauf ohne Bauziel aus. Das erklaert die 4,11 Mark Kontodifferenz. Beide
scheiden in Runde 2 wegen fehlender Kohle mit denselben Warenmengen aus.
Ihre Lagerwerte am Ausfallzeitpunkt liegen bei 251,05 beziehungsweise
251,44 Mark. Die viel groessere Differenz der spaeteren Endwerte (234,70
gegen 152,01 Mark) entsteht nach dem Ausscheiden durch andere oeffentliche
Preise an den unterschiedlichen Partienenden. Sie ist keine entsprechende
Vernichtung eigener Waren. Der Test haelt nun den verbindlichen Zustand
beim ersten Sichtbarwerden eines Ausfalls fuer die Analyse fest.

Der optionale Vergleich weist jetzt getrennt Konto, Lagerwert, den
bestehenden Domaenen-Sachwert und nominale Fremdschulden aus; fehlende
Bewertungspreise werden als unbekannt behandelt. Die erweiterte Tabelle
liegt in `tools/simulation/experimente/baureserve-vergleich/ergebnisse-mit-werten-2026-11-14.tsv`.
Der urspruengliche Bericht bleibt erhalten. Die 35 gepaarten
Kontostaende, Ausfallrunden und Sieger sind im abschliessenden Lauf
unveraendert reproduziert. Alle drei optionalen Vergleichstests bestehen,
zusammen 48 Partien, ohne Fehler oder uebersprungene Tests. Laufzeit
158 Sekunden; Protokoll `/tmp/zentralbank-bot-gegnervergleich/wertanalyse-final.log`,
Auszug `/tmp/zentralbank-bot-gegnervergleich/wertanalyse-final.txt`.
Architekturpruefung und `git diff --check` bestehen. Die Produktionspolicy
bleibt auf Grundlage dieser Analyse unveraendert; als naechster Ansatz
bleibt die tatsaechlich fehlende Kohle des fruehen Europa-Ausfalls.

### 14. November: Eine fehlende Stahleinheit vor dem Importhafen beschaffen

Die Routenanalyse von Europa klein/Spieler 4 findet keinen direkt
erlaubten Kohlebau. Der naechste freie Hafenstandort liegt fuenf
Landschienen entfernt. Schienen und Hafen kosten zusammen sechs Holz,
sieben Stahl und zwei Ziegel; am Start fehlt damit genau eine Stahleinheit.
Eine echte angenommene Anfrage fuer fuenf Mark ermoeglicht die gesamte
Hafenfolge. Der bestehende Hafenplaner prueft danach fuenf Nahrung und
drei Kohle als wirkliche Importe sowie zwei eigene Folgezyklen. Nach Kauf
und diesen Vorsorgeimporten bleiben in der isolierten Probe 43 Mark.

`BotBauBeschaffung` prueft nach einer erfolglosen Schienensuche jetzt
zusaetzlich diesen vollstaendig geprueften Hafenneubau. Die bisherigen
Grenzen bleiben bestehen: hoechstens eine fehlende Baustoffeinheit,
begrenzte Kandidatenzahl, faire Zahlung, tatsaechlicher Lieferbestand,
ausgefuehrte Partnerentscheidung und ausreichendes Restgeld. Der
Beschaffungsschritt erzeugt keinen Bauplan im echten Zustand; nach jeder
tatsaechlichen Aktion entscheidet die normale Policy erneut.

Ein Gegencheck der ersten Erweiterung zeigte zusaetzliche Stahlkaeufe
ohne anschliessenden Hafenbau. Ursache war eine unvollstaendige
Kandidatensicht der Beschaffungsprobe: Direkt moeglicher Versorgungsabbau
war darin unsichtbar, waehrend die normale Hafenentscheidung ihn korrekt
beruecksichtigte. Die Probe benutzt deshalb nun dieselbe Aktionsauswahl
wie nach dem echten Kauf. Ein neuer negativer Fall weist diese falsche
Beschaffung vor der Korrektur nach und verhindert sie anschliessend.
Die erste Erweiterung wurde nicht beibehalten.

Zwei neue Anwendungstests pruefen die echte Einheitsbeschaffung fuer
alle drei Profile mit normalem Koordinator bis nach zwei eigenen
Verwaltungsphasen. Gegenfaelle pruefen unzureichende Finanzierung der
Gesamtfolge, fehlenden Kohlepreis, fehlende oder menschliche Lieferung,
fehlendes Restmaterial und direkt moeglichen eigenen Kohleabbau. Die
bisherigen Schienenbeschaffungspruefungen bleiben erhalten.

Der korrigierte Gesamtlauf besteht mit 486 Tests (260 Domaene,
192 Anwendung, 34 Simulation), ohne Fehler oder uebersprungene Tests.
Architekturpruefung und `git diff --check` bestehen. Laufzeit 199 Sekunden;
Protokoll `/tmp/zentralbank-bot-hafenbeschaffung-final.log`, Auszuege
`/tmp/zentralbank-bot-hafenbeschaffung-final-*.txt`. Alle 18 synthetischen
Streuungspartien, acht kurzen Szenarien, 18 Industrie-Zwischenstaende und
fuenf langen Abschlusszeilen bleiben gegenueber der vorigen Produktionspolicy
unveraendert. Auch Europa kompakt und mittel bleiben gleich. Auf Europa
klein erreicht Spieler 4 nun Rang 3 statt Rang 5; der Sieger bleibt
Spieler 5, das Ende bleibt Runde 7.

Im isolierten Vergleich gegen dieselben eingefrorenen Gegner verschiebt
sich der verbindlich sichtbare Ausfall von Spieler 4/Europa klein von
Runde 2 auf Runde 5. Alle anderen 34 Herausfordererfaelle bleiben in
saemtlichen ausgegebenen Feldern unveraendert. Die aktualisierte Tabelle
liegt in `tools/simulation/experimente/baureserve-vergleich/ergebnisse-hafenbeschaffung-2026-11-14.tsv`.
Alle vier optionalen Vergleichspruefungen bestehen: 48 vollstaendige
Partien und eine zusaetzliche Startpraefix-Probe. Laufzeit 181 Sekunden;
Protokoll `/tmp/zentralbank-bot-gegnervergleich/hafenbeschaffung-final.log`,
Auszug `/tmp/zentralbank-bot-gegnervergleich/hafenbeschaffung-final.txt`.
Die tatsaechlich beobachtete Verlaengerung bis mindestens Runde 5 ist
anschliessend als strengere Europa-Regression in 38 Sekunden bestaetigt
(`/tmp/zentralbank-bot-gegnervergleich/hafenbeschaffung-runde5.log`).

Die Importverbindung schafft noch keine dauerhafte Eigenversorgung.
Der Bot verbraucht Geld und verkauft Bestaende fuer weitere Importe;
spaeter scheitert er weiterhin an fehlender Kohle. Der naechste Ansatz
bleibt die Finanzierung beziehungsweise eigene Produktion vor diesem
spaeteren Ausfall.

### 14. November: Importgeld und den vollstaendigen Baustoffsatz schuetzen

Die Ausgabenanalyse des durch den Hafen geretteten Europa-Bots zeigt
unmittelbar nach dem Hafenbau mehrere kleine Viehhoefe und weitere
angefangene Baustoffkaeufe. Damit wird die vorhandene Liquiditaet frueh
gebunden, waehrend die laufende Kohleversorgung weiter Importgeld braucht.
Die normale Bewertung reiner bezahlter Baustoffkaeufe schuetzt deshalb
jetzt einen Puffer fuer die bei heutigen Preisen fehlenden Verwaltungsimporte
zweier eigener Folgezyklen. Bestehender Abbau, vorhandene Rohstoffe und
noch offene aktuelle Ressourcenpflichten gehen in die Rechnung ein;
bekannte Geldzahlungen bleiben zusaetzlich geschuetzt. Die Rechnung wird
einmal pro Entscheidung berechnet und setzt weder kuenftige Bauten noch
Verkaufserloese als schon vorhanden voraus.

Der erste reine Puffer bestand die regulären Tests und erhoehte in
einigen Europa-Kontrollen die Zahl der Ueberlebenden. Gegen unveraenderte
Gegner verlaengerte er das eigene Ueberleben des untersuchten Bots jedoch
noch nicht. Er erlaubte weiterhin Teilkaeufe, obwohl das Geld fuer den
restlichen Baustoffsatz nicht mehr reichte. Bei Importabhaengigkeit
beruecksichtigt die endgueltige Kaufpruefung deshalb auch die restlichen
fehlenden Baurohstoffe der vorgesehenen Reserve. Wirklich bevorratete
Produktion und gepruefter Holz-Nachschub mindern diese Restkosten.
Unbekannte Preise werden nicht erfunden. Die bisherigen vollstaendig
geprueften Projektbeschaffungen bleiben separat bewertbar.

Ein weiterer Gegenfall deckte auf, dass der pauschale Puffer einen schon
positiv durchgespielten fruehen Versorgungsbau bremsen konnte. Der
bestehende Holz-Zeitwertnachweis liefert deshalb jetzt auch den
numerischen Importpuffer nach dem simulierten Bau. Die normale Budgetpruefung
darf diese nachgewiesene Entlastung beruecksichtigen, wenn nach dem Kauf
genug echtes Geld fuer die reduzierte Importreserve und bekannte Zahlungen
bleibt. Der Gegenfall mit positivem Zeitwert, aber nur zwei Mark heutiger
Liquiditaet wird weiterhin abgelehnt. Eine Gewinnvorschau erzeugt kein Geld.

Die Import- und Materialkosten beruecksichtigen die Cent-Aufrundung der
tatsaechlichen Einzelimporte. Bei einem Cent Marktpreis kosten sechs
Einzelimporte zwoelf Cent; ein Sammelpreis von acht Cent waere als Puffer
zu niedrig. Ein neuer Regressionstest fuehrt die sechs Importe mit der
Engine wirklich aus. Insgesamt pruefen fuenf neue Budgettests Grenzbeträge,
bezahlte Inlandsware, vorhandene Deckung, Geschenke, aktuelle und kommende
Versorgungsimporte, den vollstaendigen Baustoffsatz und die Cent-Rundung.
Ein neuer Zeitwerttest sichert die echte Fruehbau-Entlastung und die
weiterhin notwendige heutige Liquiditaet ab.

Der abschliessende Gesamtlauf besteht mit 492 Tests (260 Domaene,
198 Anwendung, 34 Simulation), ohne Fehler oder uebersprungene Tests.
Architekturpruefung und `git diff --check` bestehen. Laufzeit 197 Sekunden;
Protokoll `/tmp/zentralbank-bot-importbudget-final.log`, Auszuege
`/tmp/zentralbank-bot-importbudget-final-*.txt`. Die 18 synthetischen
Streuungspartien, acht kurzen Szenarien, 18 Industrie-Zwischenstaende und
fuenf langen Abschlusszeilen bleiben gegenueber der Hafenbeschaffung
unveraendert. Europa kompakt erreicht Runde 8 mit drei statt zwei aktiven
Spielern. Europa klein endet weiterhin in Runde 7, nun mit Spieler 1 als
Sieger und Spieler 4 auf Rang 2 statt Rang 3. Europa mittel erreicht
weiterhin Runde 8 mit denselben beiden aktiven Spielern; die Aktionszahl
aendert sich von 494 auf 492. Ein anderer Gesamtsieger ist kein eigener
Staerkenachweis fuer jeden geaenderten Bot.

Der feste Gegnervergleich bestaetigt fuer Spieler 4/Europa klein einen
verbindlich sichtbaren Ausfall in Runde 7 statt Runde 5. Kein
Herausforderer scheidet frueher aus. 31 der 35 Ergebniszeilen bleiben
vollstaendig identisch; in drei weiteren Europa-Faellen aendern sich
Geld- beziehungsweise Sachwerte bei unveraenderter eigener Ausfallrunde.
Diese Werte sind gemischt. Alle vier optionalen Pruefungen bestehen,
zusammen 48 vollstaendige Partien und eine Startpraefix-Probe. Laufzeit
173 Sekunden; Protokoll `/tmp/zentralbank-bot-gegnervergleich/importbudget-final.log`,
Auszug `/tmp/zentralbank-bot-gegnervergleich/importbudget-final.txt`.
Die Europa-Regression verlangt jetzt mindestens Runde 7. Die aktuelle
Tabelle liegt in `tools/simulation/experimente/baureserve-vergleich/ergebnisse-importbudget-final-2026-11-14.tsv`;
die beiden Entwicklungsstufen bleiben als getrennte Zwischenberichte
erhalten. Normale und optionale Testkompilierung sind getrennt geprueft.

Der Puffer bewertet heutige Preise und bestehende Produktion; er sagt
weder kuenftige Preise noch eine richtige physische Versorgungsreihenfolge
zu. Versorgungskäufe und Geschenke bleiben moeglich. Der spaetere
Kohlemangel ist weiterhin offen: Der Bot verbraucht im Vergleich seine
verbleibenden Bestaende und besitzt beim Ausfall nur noch Nahrung.
Die naechste Schleife muss deshalb den produktiven Ausbau beziehungsweise
einen tragfaehigen wiederkehrenden Absatz vor diesem spaeteren Ausfall
untersuchen.


### Kohleausbau: verworfene lokale Gegenversuche

Im optionalen Vergleich gegen eingefrorene Gegner wurden der fruehe Foerster,
vorgezogene Kohleimporte und fruehere Verkaeufe fuer Importgeld isoliert
getestet. Spieler 4 auf Europa klein bleibt ohne Eingriff bis zum verbindlichen
Ausfall in Runde 7 im Spiel. Der Foerster vor dem ersten beziehungsweise nach
zwei Nahrungsertrag verschlechtert dies auf Runde 5 beziehungsweise 6.
Zwei Zyklen Kohlevorrat und frueheres Importgeld bleiben bei Runde 7, drei
Zyklen Kohle verschlechtern den Ausfall auf Runde 6. Keine dieser Regeln wird
als Verbesserung uebernommen.

Der erste Hafen erschliesst auch nach Aufwertung kein Kohlevorkommen. Eine
geometrisch attraktive Verlegung wird durch den Mindestabstand zum bestehenden
Hafen und die Kreuzungsregel fuer Schienen eingeschraenkt. Die echte Engine
verwirft die zuerst betrachtete Drei-Schienen-Strecke als illegale Verzweigung.
Die anschliessend untersuchte Sieben-Schienen-Strecke mit Hafen, Grosshafen
und zwei Minen ist bereits vor vollstaendiger Beschaffung von Baumaterial und
nur einer Verwaltungsreserve nicht finanzierbar. Dies beweist keine allgemeine
Unmoeglichkeit anderer Bau- oder Finanzierungsfolgen. Als naechster Ansatz
bleibt die erste Hafenwahl mit gemeinsamer Material- und Versorgungsplanung.

Quellen, genaue Eingriffe und Grenzen stehen im Abschnitt
[Kohleausbau des optionalen Vergleichs](../tools/simulation/experimente/baureserve-vergleich/README.md#kohleausbau-gegenversuche-vom-14-november-2026).
Die Verlegungskoordinaten bleiben reine Versuchsparameter.


### Erste Hafenwahl: Finanzierung ist noch kein wirtschaftlicher Vorteil

Der optionale Europa-Gegenversuch kann einen frueheren Hafen mit spaeterem
Kohlezugang tatsaechlich bauen: Zwei Holz und drei Stahl werden fuer zusammen
25 Mark von selbst entscheidenden Referenzgegnern gekauft. Sieben echte
Schienen und der Hafen lassen 75 Mark uebrig. Auch Grosshafen und zwei
Kohleminen sind mit Warenverkaeufen und wirklichen Importen finanzierbar.
Das beseitigt die Kohleluecke, bindet aber die uebrigen Mittel und erhoeht
den Verbrauch von Nahrung und Schweroel.

Der normale Bot erhaelt seinen ersten verbindlichen Schuldenstrich in Runde 5
und scheidet in Runde 7 aus. Der vorgezogene Hafen allein verschlechtert dies
auf Runde 4 und 6. Zwei Kohleminen oder ein gemischter Ausbau aus Kohlemine
und Viehhof fuehren jeweils zu Schuldenstrichen in Runde 4 und 5 und zum
Ausscheiden in Runde 7. Die gleiche Ausscheidensrunde des Grosshafens ist
somit kein gleichwertiges Ergebnis. Keines dieser Projekte wird als
Produktionsverbesserung uebernommen.

Die Standardvergleichstabelle erfasst deshalb jetzt zusaetzlich den ersten
verbindlichen Schuldenstrich und dessen Anzahl aus dem gespeicherten Endstand.
Erst eine vorgeschlagene Insolvenzaktion wird nicht als gebuchtes Ergebnis
gezaehlt. Die historische Vergleichstabelle bleibt erhalten; die neue
Auswertung erweitert ihre bisherigen Geld-, Waren-, Schulden- und
Ausscheidenswerte um diese wirtschaftlichen Krisenmerkmale.


### Dritter Lieferzyklus bei noch fehlender Amortisation

Der Nahrungsabsatzplan prueft nach zwei noch nicht rentablen Lieferzyklen
jetzt hoechstens einen dritten. Bereits nach zwei Lieferzyklen belegte
Bauentscheidungen brauchen weiterhin keinen dritten Nachweis. Auch der
zusaetzliche Zyklus simuliert die eigene und fremde Verwaltung, bekannte
Faelligkeiten und bezahlte Handelsaktionen mit wirklichen Vorräten bei
heutigen Preisen. Der bisherige Nettoertrag wird fuer den dritten Zyklus
zusaetzlich abgezogen. Alte Lagerware rechtfertigt weiterhin keine neuen
Baukosten. Die Begrenzung auf sechs Botkunden bleibt bestehen.

Ein neuer Fall besitzt drei Nahrung Altvorrat. Erst drei Dreierlieferungen
tragen sechs neu erzeugte Nahrung fuer 30 Mark bei 25 Mark Bauwert.
45 Mark beim Kunden reichen fuer diese Lieferungen; ein Cent weniger
verhindert den Nachweis. Ein schon nach zwei Lieferungen rentabler Bau mit
nur 30 Mark Kundengeld bleibt dagegen moeglich. Der Koordinator baut und
bucht fuer alle drei Botprofile die tatsaechlichen neun Nahrung gegen
45 Mark; die zwei bisherigen Lieferzyklen bleiben ebenfalls abgedeckt.
Kundenanfragen und Anbieterangebote werden im Test als dieselbe
Warenrichtung normalisiert und nur verbindlich angenommene Geschaefte
gezaehlt. Der zusaetzliche Zyklus ist keine Garantie kuenftiger Nachfrage.

Im Vergleich gegen unveraenderte Gegner bleiben 34 von 35 Zeilen vollstaendig
gleich. Seed 4/Spieler 1 erhaelt 15 Mark mehr Endgeld bei gleichem Waren-,
Anlagen- und Schuldenstand. Ausfallrunden, Schuldenstriche und Sieger aendern
sich nicht. Die neue Tabelle und Grenzen des Versuchs stehen unter
`tools/simulation/experimente/baureserve-vergleich/ergebnisse-dritter-absatzzyklus-2026-11-14.tsv`.
Dies ist ein begrenzter Liquiditaetsgewinn, keine nachgewiesene
Ueberlebens- oder Siegquotensteigerung.


Abschliessende Pruefung der Absatz-Erweiterung: 495 normale Tests bestanden
(260 Domaene, 201 Anwendung, 34 Simulation), keine Fehler oder
uebersprungenen Tests; Architekturpruefung und `git diff --check` bestehen.
Der optionale Vergleich umfasst 42 Partien mit festen Referenzgegnern,
der gesonderte Konto-/Warenabgleich vier weitere Partien. Die normale
Kompilierung schliesst die optionalen Referenzquellen weiterhin aus.
Die 18 synthetischen Streuungen behalten ihre bisherigen Ausgeschiedenen;
alle Drei- und Vier-Spielerstarts bleiben bis Runde 12 erhalten. In
Seed 4/Fuenfspieler sinkt die Schrittzahl von 221 auf 212; Spieler 1 behaelt
zwei Ziegel mehr und Spieler 3 drei Nahrung mehr bei gleichem Ertrag.
Die ausgegebenen Europa-Zusammenfassungen, acht kurzen Szenarien,
Industrie-Langzeitsnapshots und bisherigen Langzeit-Endzusammenfassungen
bleiben unveraendert. Die neuen Absatznachweise und Bestandsabgleiche stehen
in `ergebnisse-dritter-absatzzyklus-pruefung-2026-11-14.txt` im
optionalen Versuchsverzeichnis. Ein allgemeiner Ueberlebensgewinn ist damit
weiterhin nicht belegt.


### Absatzkunden mit unmittelbar finanzierter Eigenversorgung

Die Untersuchung des Fuenfspielerstarts Seed 1 zeigt einen unzutreffenden
Absatzanreiz. Spieler 2 baut in Runde 2 einen zweiten Viehhof fuer Spieler 4.
Spieler 4 besitzt in seinem unmittelbar naechsten Epizug aber schon das
wirkliche Material und einen angeschlossenen Bauplatz fuer eigene Nahrung.
Im realen Spiel baut er selbst. Der zusaetzliche Lieferantenertrag entsteht
zudem erst nach dem kritischen Zug von Spieler 1. Dieser fruehe Ausfall wird
also nicht durch eine zu spaete Anfrage von Spieler 1 verursacht.

Der Absatzplan prueft jetzt fuer jeden betrachteten Kunden dessen naechsten
wirklich versorgten Epizug. Ein direkt aus vorhandenem Holz und Ziegeln
baubarer Viehhof oder Angler, der die volle noch offene eigene
Nahrungsproduktion deckt und auch von der normalen Bau-/Versorgungspruefung
akzeptiert wird, gilt nicht als gesicherte Nachfrage fuer einen weiteren
Anbieterbau. Es werden hoechstens zwoelf angeschlossene Kandidaten betrachtet.
Neue Schienen, kuenftige Importe oder erfundene Rohstoffbestaende gehoeren
nicht zu dieser Pruefung. Die Ergebnisse werden nur innerhalb desselben
Snapshots je Kunde wiederverwendet.

Der Pruefwert entfernt sowohl den betreffenden Absatzkunden als auch dessen
spekulative Nachfrage beim Freihalten von Nahrungsflaechen. Er bucht keinen
Kundenbau in der Partie. Die Entscheidung des Kunden bleibt unabhaengig.
Ohne vollstaendig finanzierbaren direkten Eigenbau bleibt der bestehende
Absatznachweis moeglich. Die Baubegruendung nennt zusaetzlich den Kunden,
auf dessen Lieferzyklen die Bewertung beruht.

Ein neuer Test war vor der Aenderung rot: Die Engine fuehrt den Kundenbau
nach seinem echten Verwaltungszug aus, waehrend die alte Absatzplanung
trotzdem einen zusaetzlichen Lieferantenbau rechtfertigt. Mit der neuen
Pruefung baut der reale Koordinator den Kunden-Viehhof, der Anbieter behaelt
seinen freien Bauplatz. Speichern/Laden bleibt erhalten. Schon eine fehlende
Holzeinheit verhindert den behaupteten Eigenbau und laesst den wirklichen
Absatzkunden bestehen. Die beiden und drei bisherigen bezahlten Lieferzyklen
bleiben abgedeckt.

Der feste Gegnervergleich in
`ergebnisse-kundeneigenbau-2026-11-14.tsv` bleibt in 34 von 35 Zeilen in allen
Feldern identisch zum zuvor akzeptierten Drei-Zyklen-Stand. Fuer Seed 1,
Spieler 2 entfaellt ein Viehhof: Endgeld steigt von 85 auf 100 Mark,
Lagerbuchwert sinkt von 415 auf 290 Mark und Anlagenwert von 125 auf 100 Mark.
Das ist kein durchgehend gestiegener Buchvermoegenswert. Weniger
ueberschuessige Nahrung und ein nicht gebauter Standort stehen hoeherer
Liquiditaet gegenueber; Lagerbuchwerte sind keine belegten Verkaufserloese.
Ausfallrunden, Schuldenstriche, Sieger und Beobachtungsrunden aendern sich
nicht. Auch der konkrete Lauf mit allen aktuellen Bots bis Runde 6 behaelt
die beiden Ausfaelle. Ein Ueberlebensgewinn folgt aus dieser Korrektur nicht.

Die Rohdiagnosen vor und nach der Korrektur liegen als
`ergebnisse-kundeneigenbau-vorher-2026-11-14.txt` und
`ergebnisse-kundeneigenbau-diagnose-2026-11-14.txt` im optionalen
Versuchsverzeichnis. Der Test fuer den Nahrungshandel bleibt eine Diagnose
mit festen Szenarioparametern; der Produktionsfilter verwendet keine
Szenariokoordinaten oder Spielernummern.


Abschliessende Pruefung der Kundeneigenbau-Korrektur: 496 normale Tests
bestanden (260 Domaene, 202 Anwendung, 34 Simulation), keine Fehler oder
uebersprungenen Tests. Architekturpruefung und `git diff --check` bestehen.
Der optionale Vergleich besteht aus sieben festen Kontrollpartien, 35
einzelnen Herausfordererpartien und einer Diagnosepartie mit allen aktuellen
Bots. Die normalen Testquellen kompilieren ohne die optionalen Referenzquellen.
Die 18 synthetischen Streuungen behalten dieselben ausgeschiedenen Spieler;
alle Drei- und Vier-Spielerstarts bleiben bis Runde 12 erhalten. Im
Fuenfspieler-Seed 1 sinkt die Schrittzahl von 157 auf 156. Spieler 2 hat
am Ende vier statt zwei Ziegel und keine 27 ueberschuessige Nahrung mehr;
sein Nahrungsertrag deckt weiterhin den eigenen Bedarf. Spieler 4 behaelt
sechs Holz mehr bei gleichem Ertrag. Alle anderen ausgegebenen
Streuungs-Endwerte, die Europa-Kontrollen, acht kurzen Szenarien,
Industrie-Langzeitsnapshots und bisherigen Langzeit-Endzusammenfassungen
bleiben unveraendert. Der Buchwertverlust der entfallenden Nahrungsproduktion
wird damit ausdruecklich nicht als allgemeiner Vermoegensgewinn ausgegeben.
Pruefprotokoll: `ergebnisse-kundeneigenbau-pruefung-2026-11-14.txt` im
optionalen Versuchsverzeichnis.


### Verworfener Eigenbau vor Vorratskauf mit Kauf-Gegenprobe

Die naechste Schleife prueft zuerst eine Freigabe von altem Holzpuffer, der
vor dem naechsten eigenen Epizug aus schon vorhandener Produktion erneuert
wird. Der isolierte Koordinatorfall funktioniert und schuetzt unversorgte
oder zerstoerte Quellen. Die 35 Vergleichszeilen bleiben jedoch gleich;
im realen Fuenfspielerfall geht das Holz in einen Zwischenhandel statt in
den erwarteten Versorgungsbau. Dieser Prototyp wird nicht uebernommen.
Patch, Testvorlage und Diagnose bleiben unter `holzpuffer-versuch` erhalten.

Der anschliessend untersuchte Engpass liegt bei einem bereits finanzierten
Eigenbau: Ein Bot fragt Nahrung an, obwohl der eigene Viehhof mit vorhandenen
Baustoffen direkt gebaut werden kann. Eine pauschale Vorziehung ist ebenfalls
falsch. Sie kann eine anschliessend wichtigere Kohlemine verdraengen und
damit einen fremden Kohleabnehmer frueher ausfallen lassen. Der verworfene
Vergleich liegt unter `eigenbau-kauf-versuch/ohne-gegenprobe.tsv`; seine
Diagnose protokolliert Insolvenzaktionen ausdruecklich als Vorschau.

Die eingegrenzte Versuchsvariante stellte deshalb nur normale bezahlte Botanfragen
und freiwillige Hafenimporte im eigenen Epizug zurueck. Der Eigenbau muss
bereits in der jetzigen Kandidatenliste positiv, mit wirklichen Baustoffen
und ueber die normale Bau-/Versorgungspruefung ausfuehrbar sein und einen
nachgefragten eigenen Verwaltungsrohstoff abbauen. Verarbeitung und geplante
Materiallieferungen zaehlen nicht als schon vorhandene Eigenproduktion.
Echte Beschaffungs- und Industrieprojekte sowie aktuelle Prozugpflichten
behielten ihre bestehende Prioritaet.

Zusaetzlich wurde der beabsichtigte Kauf mit der Engine auf einer Kopie
vollstaendig angewandt. Bei einer gezielten Botanfrage gehoert die bereits
vorher gepruefte Annahme des Partners dazu. Ohne angenommenen Botkauf gibt
es keine vorgezogene Bauentscheidung. Menschenantworten werden nicht
vorweggenommen. Aus der realistischen Nachkauf-Kopie wird die beste
Bauentscheidung unter den vorhandenen Baukandidaten erneut gewaehlt.
Nur wenn es exakt derselbe Bau ist, darf er vor dem Kauf stattfinden.
Die Gegenprobe erhaelt ausschliesslich Bauaktionen und erzeugt deshalb
keine weitere Kauf-Gegenprobe. Prognoseangebote und -zahlungen werden nicht
in der Spielsitzung gebucht. Nach dem tatsaechlichen Bau wird der verbleibende
Vorratsbedarf neu bestimmt.

Drei Gegenfaelle sichern die Grenze ab: Ohne Baumaterial bleibt der
Nahrungskauf moeglich; wenn der Kauf erst eine wichtigere Kohlemine
ermoeglicht, bleibt auch dieser Kauf vorrangig; akute Versorgung und
Industriebruecken bleiben bestehen. Der reale Koordinator baut den
vorfinanzierten Viehhof ohne unnoetige angenommene Nahrungsanfrage. Ein
Hafenfall zeigt nach realem Bau keinen Bedarf mehr fuer den geplanten
Nahrungsimport und behaelt sein Geld. Speichern/Laden bleibt erhalten.

Die korrigierte Matrix `eigenbau-kauf-versuch/mit-gegenprobe.tsv`
bleibt in 31 von 35 Zeilen identisch zum Kundeneigenbau-Stand. Fuer Seed 0
und 5/Spieler 4 steigen die Konten jeweils von 105 auf 110 Mark und der
Lagerbuchwert sinkt jeweils von 380 auf 375 Mark. Das ist eine andere
Liquiditaetsverteilung, kein dadurch neu erzeugter Gesamtwert. Europa klein,
Spieler 1 hat 5,84 statt 4,87 Mark, einen Lagerbuchwert von 135,85 statt
161,55 Mark und einen Anlagenwert von 190,15 statt 159,90 Mark. Bei dem
weiterhin ausgeschiedenen Spieler 4 sinkt der Lagerrest von 21,98 Mark auf
null. Alle Ausfallrunden, Schuldenstriche, Sieger und Beobachtungsrunden
bleiben gleich. Die gemischten Buchwerte werden nicht als allgemeiner
Vermoegens- oder Ueberlebensgewinn ausgegeben.

In der gesonderten Partie mit allen aktuellen Bots werden die beiden
Ausfaelle verbindlich in Runde 3/Spieler 1 und Runde 4/Spieler 5 erfasst.
Die urspruengliche Verschlechterung der pauschalen Bauvorziehung tritt mit
der Kauf-Gegenprobe nicht mehr auf. Die Diagnose erreicht Runde 6 nach
118 statt bisher 120 Schritten. Technische Grenzen gelten nicht als Ende;
der Test verlangt die Beobachtungsgrenze oder ein regulaeres Spielende.


### Endspielaudit der verworfenen Kaufreihenfolge

Die korrigierte Kauf-Gegenprobe besteht zwar 500 normale Tests. Im Lauf
mit allen aktuellen Bots auf Europa kompakt ist Spieler 5 jedoch bereits
bis zur Beobachtungsgrenze ausgeschieden, waehrend er im bisherigen Stand
noch spielt. Diese Beobachtung allein ist noch keine Siegquotenaussage.
Deshalb werden fuer beide Strategien zusaetzlich alle fuenf einzelnen Sitze
auf genau dieser Karte gegen dieselben eingefrorenen Gegner gespielt, bis
zum natuerlichen Ende oder hoechstens Runde 24. Die uebrigen vier Gegner
bleiben pro Partie dieselben Referenzbots. Der Referenzkontrolllauf ist in
allen ausgegebenen Feldern identisch: 515 Schritte, Sieger Spieler 4,
Endrunde 8.

Der bisherige Bot gewinnt als Herausforderer die Sitze 4 und 5. Die
Kauf-Gegenprobe behaelt nur den Sieg von Sitz 4. Sitz 5 verliert seine
bisher in Runde 7 gewonnene Partie; Sieger wird nun Spieler 4 in Runde 8.
Ausserdem scheidet Herausforderer 1 bereits in Runde 7 statt 8 aus. Damit
liegt eine eigene Verschlechterung gegen feste Gegner vor, die in den
bisherigen 35 Vergleichszeilen nicht enthalten war. Zwei gegenueber einem
Sieg meint hier ausschliesslich diese fuenf Sitze einer einzigen Karte,
keine geschaetzte allgemeine Gewinnwahrscheinlichkeit.

Auch die gesonderten Partien mit allen aktuellen Bots enden natuerlich:
Mit dem bisherigen Stand gewinnt Spieler 5 in Runde 8, mit dem Prototyp
Spieler 4 in Runde 8. Der andere Gesamtsieger allein entscheidet die
Bewertung nicht; die verlorene eigene Kontrollpartie von Sitz 5 ist der
konkrete Ablehnungsgrund. Die gegengepruefte Kaufvorziehung wird vollstaendig
zurueckgenommen. Die beiden bearbeiteten Testvorlagen bleiben als Text im
Versuchsverzeichnis, damit sie keinen verworfenen Algorithmus als normalen
Sollzustand festschreiben.

`eigenbau-kauf-versuch/kompakt-lang-basis.tsv` und
`eigenbau-kauf-versuch/kompakt-lang-gegenprobe.tsv` halten die sechs Laeufe
je Variante fest. Zusaetzlich lief je eine Partie mit allen aktuellen Bots.
Alle 14 Partien erreichen ein natuerliches Ende. Der neue optionale
Endspieltest verankert den unveraenderten Referenzlauf und schuetzt die
beiden bisher gewonnenen Herausforderersitze 4 und 5. Gewinnerfolge werden
an den verbindlichen Endstaenden geprueft, nicht an einem Rundenlimit.
Die Produktionsstrategie bleibt auf dem zuvor akzeptierten Stand.

Die Analyse zeigt damit eine konkrete Luecke der bisherigen Testauswahl:
Die kompakte Europa-Karte fehlte im festen Gegnervergleich. Weitere
Kaufoptimierungen muessen auch ihre Wirkung auf Handelsbestaende und
Endspielergebnisse pruefen. Weniger Kaeufe oder eine lokal unveraenderte
Bauwahl belegen fuer sich keinen besseren Bot.


Abschluss dieser Versuchsschleife: Die Produktionsdateien sind bytegleich
zum zuvor akzeptierten Stand wiederhergestellt. Der neue Endspieltest
besteht; seine sechs Ergebniszeilen stimmen exakt mit der Kontrollmessung
des bisherigen Bots ueberein. Die abschliessende Normalpruefung besteht
mit 496 Tests (260 Domaene, 202 Anwendung, 34 Simulation), ohne Fehler oder
uebersprungene Tests. Architektur und `git diff --check` bestehen. Die
108 ausgegebenen Streuungs-/Europa-, 16 kurzen Szenario-, 75 Industrie-
und 10 Langzeit-Zusammenfassungszeilen sind wieder identisch zum zuvor
akzeptierten Kundeneigenbau-Stand. Die optionalen Referenzquellen bleiben
vom normalen Quellensatz getrennt.

Die neue dauerhafte Verbesserung dieser Schleife ist der feste
Endspielvergleich fuer die zuvor nicht enthaltene kompakte Vorlage. Die
Holzpufferfreigabe und beide Kaufreihenfolge-Prototypen bleiben verworfene
Versuche. Die 500 gruennen Tests des Kaufprototyps werden ausdruecklich
nicht als Nachweis besserer Spielstaerke verwendet. Endspieltabellen und
Abschlusspruefung liegen unter `eigenbau-kauf-versuch` im optionalen
Versuchsverzeichnis. Als naechste Untersuchung bietet sich der verlorene
Herausforderersitz 5 mit seinen tatsaechlichen Lager-, Handels- und
Finanzierungsaktionen vor dem Ausfall an.
