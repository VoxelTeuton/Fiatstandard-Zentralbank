# Baureserve: ein Herausforderer gegen eingefrorene Gegner

Dieser optionale Offlineversuch vergleicht die Baureserve-Aenderung vom
14. November 2026 mit dem unmittelbar vorherigen Stand. Er aendert keine
Spielstaende auf Android und gehoert nicht zum normalen Testquellensatz.

Im Repository-Stamm ausfuehren:

```sh
python3 tools/simulation/experimente/baureserve-vergleich/vorbereiten.py
./gradlew -I tools/simulation/experimente/baureserve-vergleich/referenz.gradle :tools:simulation:test --tests '*BotGegnerVergleichTest' --offline
```

`referenz-vor-baureserve.zip` enthaelt 19 eingefrorene **Kotlin-Quelldateien**,
keinen ausfuehrbaren Bytecode. Die Ausgangsquellen stammen aus dem Arbeitsstand
nach der Holzlieferweg-Verbesserung. Die letzte Baureserve-Aenderung wurde fuer
die Referenz gezielt zurueckgenommen: `BotStrategie.grundReserve` verwendet
wieder die pauschale Baureserve bei einer Rohversorgungsluecke;
`BotBauPlaner.hatBewertbarenAufbau` verlangt wieder `zukunftVersorgt`, und die
neue Bauplatz-Vorpruefung ist entfernt. Alle Anwendungsdateien wurden danach
in das separate Paket `de.teutonstudio.zentralbank.referenz` verschoben.
Es handelt sich um eine rekonstruierte lokale Referenz, nicht um einen
behaupteten Git-Release.

Das Archiv enthaelt die SHA-256-Pruefsummen der Ausgangsquellen vor dieser
Ruecknahme sowie der eingefrorenen Referenzquellen. Das Vorbereitungsskript
prueft zusaetzlich die feste Archivpruefsumme. Es benutzt das Archiv auch bei
spaeter geaendertem Produktionscode und verweigert das Ueberschreiben lokal
veraenderter Referenzdateien. Die extrahierten Quellen liegen ausschliesslich
unter `tools/simulation/build/bot-gegnervergleich/src`. Ein Build-Clean kann
sie entfernen; das versionierte Archiv stellt dieselbe Referenz wieder her.

Pro Start wird zuerst eine reine Referenzpartie gespielt. Ihre Schrittzahlen
muessen die vorher aufgezeichneten Kontrollen reproduzieren (sechs synthetische
Starts: 202/159/211/158/218/202; Europa klein: 293). Danach wird jeder der fuenf
Sitze einzeln durch die aktuelle Strategie ersetzt. Startmaterial, Profile,
Spielerreihenfolge, Engine und Koordinator bleiben gleich. Auch die
reserveabhaengigen Tausch- und Paketkandidaten stammen bei Referenzspielern
aus der Referenz. Reale fremde Handelsantworten laufen ueber den Koordinator.
Interne Vorhersagen eines Herausforderers erhalten keine Kenntnis der
Referenzimplementierung seiner Gegner.

Die sechs synthetischen Starts laufen bis Runde 12, Europa klein bis Runde 8
oder bis zum natuerlichen Ende. 800 Schritte sind eine technische Fehlergrenze,
kein gewerteter Partienausgang. Jede Partie muss ohne technische Pause enden
und ihren verbindlichen Stand durch Speichern/Laden erhalten. Ausfallrunden
werden beim ersten Sichtbarwerden im **verbindlichen Sitzungsstand** erfasst;
dies kann von der Rundennummer einer zuvor protokollierten Vorschauentscheidung
abweichen. `lebend` bedeutet nur: bis zur jeweiligen Beobachtungsgrenze nicht
ausgeschieden. Kontostaende bewerten weder Warenlager noch Schulden oder Anlagen.

Der Lauf vom 14. November umfasst sieben Kontrollen und 35 Herausfordererpartien.
`ergebnisse-2026-11-14.tsv` enthaelt alle 35 gepaarten Ergebnisse:

- Synthetische Starts: zweimal eine Runde spaeterer Ausfall, 28-mal unveraendert.
- Europa klein: alle fuenf Herausforderer mit gleicher eigener Ausfallrunde
  beziehungsweise weiterhin lebend; keine zusaetzlichen Herausforderersiege.
- Keine fruehere Herausfordererausscheidung in diesem beobachteten Satz.
- Die Kontostaende fallen gemischt aus: zweimal +10 Mark, zweimal -15 Mark
  und einmal -4,11 Mark; alle anderen unveraendert.
- Wenn nur Spieler 4 auf Europa klein die neue Strategie erhaelt, wechselt
  der spaetere Sieger von Spieler 1 zu Spieler 5, obwohl Spieler 4 weiterhin
  in Runde 2 ausscheidet. Ein anderer Gesamtsieger beweist daher keinen Vorteil
  fuer den geaenderten Bot.

Diese kleine, gezielte Auswahl liefert keine allgemeine Siegquote. Die
synthetischen Karten sind strukturell aehnlich; ihre Seeds sind keine Garantie
unabhaengiger Situationen. Fuer die naechsten Aenderungen dient dieselbe
Referenz als fester Gegner. Die aktuelle Ergebnisdatei wird beim Versuch unter
`tools/simulation/build/bot-gegnervergleich/ergebnisse.tsv` geschrieben.

## Kontostand mit Waren und Bewertungszeitpunkt vergleichen

Die erweiterte Tabelle `ergebnisse-mit-werten-2026-11-14.tsv` ergaenzt
Lagerwert, Sachwert und nominale Anleiheschuld. Der Lagerwert benutzt die
tatsaechlichen oeffentlichen Preise des jeweiligen Endstands; bei einem
fehlenden Preis steht `unbekannt` statt eines erfundenen Nullwerts. Der
Sachwert kommt unveraendert aus `MarktAuswertung.spielerBewertung` und ist
ebenfalls nur bei vollstaendig bekannten Preisen ausgewiesen. Die
Nominalschuld summiert emittierte, nicht selbst gehaltene Anleihen; sie ist
keine Prognose aller Zinsen oder kuenftigen Verpflichtungen. Die Werte sind
getrennte Beschreibungen, kein neuer Sieg- oder Belohnungsscore. Ein
Lagerbuchwert ist weder ein Verkaufserloes noch sofort verfuegbares Geld.

`kontostandMitVorratUndAnlagenVergleichen` spielt die beiden
synthetischen Auffaelligkeiten jeweils mit Referenz und Herausforderer:

| Start/Sitz | Konto alt/neu | Lagerwert alt/neu | Sachwert alt/neu |
| --- | --- | --- | --- |
| Seed 2, Spieler 2 | 150 / 135 Mark | 380 / 395 Mark | 125 / 125 Mark |
| Seed 4, Spieler 1 | 200 / 185 Mark | 470 / 485 Mark | 150 / 150 Mark |

Beide haben keine nominale Anleiheschuld. Der neue Bot besitzt jeweils
exakt drei Holz mehr und dieselben uebrigen Waren. Der Trace zeigt einen
entgangenen Verkauf von drei Holz fuer 15 Mark, keinen zusaetzlichen
Kauf. Konto plus Lagerwert sind damit gleich. Die Anlagenlisten stimmen
ebenfalls ueberein. Der Test prueft den Warenausgleich, den Kontounterschied
und die Gleichheit der ausgewiesenen Werte ausdruecklich. Die beiden
Faelle mit zehn Mark mehr Bargeld haben um zehn Mark geringere Lagerwerte.

`fruehenEuropaAusfallVorSpaeterenPreisveraenderungenPruefen` untersucht
Spieler 4 auf Europa klein. Beide Varianten scheiden in Runde 2 mit
denselben Warenmengen aus. Die Referenz hat 84,61 Mark, der neue Bot
80,50 Mark. Die Differenz stammt aus einem Holzrundlauf der Referenz:
Kauf von drei Holz fuer 15 Mark in Runde 0 und Verkauf fuer 19,11 Mark in
Runde 1. Der neue Bot kauft ohne Bauziel nicht zusaetzlich Holz. Beide
scheitern an fehlender Kohle. Am Ausfallzeitpunkt betragen die Lagerwerte
251,05 beziehungsweise 251,44 Mark; an den unterschiedlichen Partienenden
dagegen 234,70 beziehungsweise 152,01 Mark. Die Warenmengen veraendern sich
nach dem Ausscheiden nicht, die oeffentlichen Preise schon. Diese spaetere
Preisaenderung darf nicht als verlorene Warenmenge oder als alleinige
Wirkung auf den Bot gewertet werden.

Der vollstaendige optionale Aufruf spielt nun 48 Partien: sieben
Referenzkontrollen, 35 einzelne Herausforderer, vier synthetische
Tracepartien und zwei Europa-Tracepartien. Nur die Analyse von vier
synthetischen Partien laesst sich so starten:

```sh
./gradlew -I tools/simulation/experimente/baureserve-vergleich/referenz.gradle :tools:simulation:test --tests '*BotGegnerVergleichTest.kontostandMitVorratUndAnlagenVergleichen' --offline
```

## Hafenbeschaffung vor dem Kohleausfall

Die anschliessende Routenanalyse findet beim Start von Europa klein/Spieler 4
keinen unmittelbar erlaubten Kohlebau. Der naechste geeignete Hafen liegt
fuenf Landschienen entfernt. Fuenf Schienen und ein Hafen kosten zusammen
sechs Holz, sieben Stahl und zwei Ziegel. Mit sechs Stahl fehlt am Start
genau eine Stahleinheit.

`eineEchteStahllieferungKannDenEuropaImporthafenErschliessen` haelt den
unveraenderten Zustand beim ersten eigenen Epizug fest. Die aktuelle
Strategie muss selbst eine Anfrage ueber eine Stahleinheit fuer fuenf Mark
auswaehlen. Der tatsaechlich ausgewaehlte Lieferant muss sie annehmen;
es wird kein bestimmter gleichwertiger Lieferant vorgeschrieben. Danach
prueft der bestehende Hafenplaner die komplette Baufolge und zwei eigene
Folgezyklen. In der isolierten Probe werden fuenf Nahrung und drei Kohle
fuer insgesamt 52 Mark eingefuehrt; nach dem Stahlkauf und diesen Importen
bleiben 43 Mark. Fuer diese isolierte Probe ist der eingefrorene
Hafenplaner quellgleich zur Produktionsdatei (abgesehen vom Paketnamen).
Die Produktions-Anwendungstests pruefen zusaetzlich den normalen
Koordinatorablauf bis nach zwei weiteren eigenen Verwaltungsphasen.

Die automatische Einheitsbeschaffung beruecksichtigt nun auch solche
vollstaendig geprueften Hafenneubauten, wenn die bisherige Schienensuche
kein Projekt findet. Die Probe muss dabei dieselbe Kandidatensicht wie die
normale Botentscheidung verwenden: Ein direkt moeglicher Versorgungsabbau
darf darin nicht fehlen. Ein neuer Gegenfall sichert diese Grenze ab.
Fehlende Lieferung, menschlicher Lieferant, fehlender Importpreis,
unzureichendes Restmaterial oder unzureichendes Geld fuer die gesamte
Folge verhindern die Beschaffung weiterhin.

Der optionale Vollaufruf umfasst jetzt vier Pruefungen: die bisherigen
48 vollstaendigen Partien sowie eine zusaetzliche Startpraefix-Probe fuer
den Stahlkauf. Die Europa-Vergleichspruefung verlangt weiterhin Runde 2
fuer die Referenz; fuer die aktuelle Strategie verlangt sie nach dem
erfolgreichen Vergleichslauf ein Ueberleben bis mindestens Runde 5.
Das Quellarchiv der Gegner bleibt unveraendert.

`ergebnisse-hafenbeschaffung-2026-11-14.tsv` enthaelt den abschliessenden
Vergleich nach der Korrektur der Abbau-Kandidatensicht. Gegenueber
`ergebnisse-mit-werten-2026-11-14.tsv` aendert sich genau ein
Herausfordererfall: Spieler 4/Europa klein scheidet nun in Runde 5 statt
Runde 2 aus. Alle anderen 34 Faelle bleiben in saemtlichen ausgegebenen
Feldern unveraendert. Der gerettete Bot verbraucht seine Liquiditaet und
verkauft Bestaende fuer weitere Importe; in Runde 5 scheitert er erneut
an fehlender Kohle. Eine dauerhafte eigene Versorgung oder eine allgemein
hoehere Siegquote ist damit weiterhin nicht nachgewiesen.

## Importliquiditaet und vollstaendige Baustoffsaetze

Die naechste Ausgabenanalyse zeigt nach dem Hafenbau mehrere kleine
Viehhofbauten und weitere angefangene Baustoffkaeufe. Deshalb reserviert
die normale Kaufbewertung fuer reine bezahlte Baurohstoffpakete nun Geld
fuer die bei heutigen Preisen fehlenden Verwaltungsimporte zweier eigener
Folgezyklen, einschliesslich noch offener aktueller Ressourcenpflichten.
Vorhandene Bestaende und bestehender Abbau werden abgezogen. Bekannte
Geldzahlungen bleiben zusaetzlich geschuetzt. Der Puffer wird einmal je
Entscheidung berechnet; er bucht keine Ressourcen oder Verkaufserloese.

Ein reiner Importpuffer liess noch Teilkaeufe zu, obwohl der restliche
Baustoffsatz nicht mehr finanzierbar war. Bei bekanntem Importbedarf
beruecksichtigt die Kaufpruefung deshalb auch die restlichen fehlenden
Baurohstoffe der bewerteten Reserve. Wirklich bevorratete Produktion und
gepruefter Holz-Nachschub werden beruecksichtigt. Die verbleibenden
Materialkosten werden mit den heutigen Hafen-Einzelpreisen angesetzt.
Einzelpreise sind wegen der Cent-Aufrundung wichtig: sechs Einheiten zum
Marktpreis von einem Cent koennen bei Einzelkaeufen zwoelf Cent kosten,
obwohl ein Sammelgeschaeft nur acht Cent kosten wuerde. Der neue Test
fuehrt die sechs Einzelimporte mit der Engine tatsaechlich aus.

Die Regel betrifft reine bezahlte Baustoffkaeufe. Akute oder vorausschauende
Versorgungskaeufe, Geschenke und reiner Warentausch bleiben moeglich.
Ohne offene Hafenverbindung beziehungsweise ohne bewertbare Preise
entsteht kein erfundener Importbetrag. Vollstaendig gepruefte konkrete
Projektbeschaffungen werden weiterhin separat bewertet. Der Puffer ist
eine Budgetpruefung bei heutigen Preisen, keine Zusage kuenftiger Preise
oder einer physisch richtigen Versorgungsreihenfolge.

Eine weitere Regression sichert die bereits belegte Fruehbau-Ausnahme:
Ein positiv durchgespielter frueher Abbaubau darf seinen eigenen
Importbedarf senken. Hierfuer liefert der bestehende Holz-Zeitwertvergleich
auch den numerischen Importpuffer nach dem tatsaechlich simulierten Bau.
Ein solcher Kauf wird nur erlaubt, wenn das Geld nach Kauf fuer diese
reduzierte Reserve und bekannte Zahlungen reicht. Kuenftiger Gewinn wird
nicht als heutiges Geld behandelt. Der Gegenfall besitzt trotz positivem
Zeitwert zu wenig heutige Liquiditaet und wird abgelehnt.

Die Zwischenberichte `ergebnisse-importpuffer-2026-11-14.tsv` und
`ergebnisse-importbudget-bausatz-2026-11-14.tsv` halten die beiden
Entwicklungsstufen fest. Der erste reine Puffer verlaengerte das eigene
Ueberleben des untersuchten Europa-Bots noch nicht. Der vollstaendige
Baustoffsatz verschob seinen verbindlichen Ausfall gegen dieselben
Referenzgegner von Runde 5 auf Runde 7. Die Europa-Regression verlangt
deshalb jetzt mindestens Runde 7. Die Quelle der Referenzgegner bleibt
unveraendert.

Der abschliessende Bericht `ergebnisse-importbudget-final-2026-11-14.tsv`
enthaelt den centgenauen Puffer, den vollstaendigen Baustoffsatz und die
Fruehbau-Ausnahme. Gegenueber `ergebnisse-hafenbeschaffung-2026-11-14.tsv`
verschiebt sich der eigene Ausfall von Spieler 4/Europa klein von Runde 5
auf Runde 7. Kein Herausforderer scheidet frueher aus. Alle 30
synthetischen Faelle und der Europa-Fall von Spieler 5 bleiben in allen
ausgegebenen Feldern identisch; in den anderen Europa-Faellen aendern
sich vor allem Geld- und Sachwerte. Diese Werte sind weiterhin nicht
durchgehend besser, und eine allgemeine Siegquotensteigerung folgt daraus
nicht. Alle vier optionalen Pruefungen bestehen mit unveraendertem
Referenzarchiv; die Europa-Regression sichert mindestens Runde 7 ab.


## Kohleausbau: Gegenversuche vom 14. November 2026

Die naechste Schleife prueft Spieler 4 auf Europa klein gegen dieselben
Referenzgegner. Die Produktionsstrategie bleibt unveraendert. Drei isolierte
Eingriffe werden jeweils aus demselben Start neu gespielt; alle Handels- und
Bauaktionen laufen durch die echte Engine. Die acht Partien dieser Eingriffe
zaehlen zusaetzlich zu den bisherigen 48 Partien und dem Hafenpraefix.

| Eingriff | Eigene Ausfallrunde | Koordinatorschritte |
| --- | ---: | ---: |
| Aktuelle Strategie ohne Eingriff | 7 | 369 |
| Ein Foerster vor dem ersten Viehhof | 5 | 504 |
| Ein Foerster nach mindestens zwei Nahrungsertrag | 6 | 337 |
| Kohlevorrat fuer zwei Zyklen vorziehen | 7 | 374 |
| Kohlevorrat fuer drei Zyklen vorziehen | 6 | 432 |
| Freie Lagerware frueher fuer Importgeld verkaufen | 7 | 380 |

Der erste Foerster-Versuch laeuft insgesamt bis Runde 8, doch der geaenderte
Bot ist bereits in Runde 5 ausgeschieden. Die laengere Gesamtpartie ist kein
eigenes Ueberlebensplus. Der Drei-Zyklen-Kohlevorrat endet trotz fuenf
verbleibender Kohle und 9,72 Mark mit eigenem Ausfall in Runde 6. Nahrung und
Geld lassen sich deshalb nicht durch einen pauschalen Kohlevorrang ersetzen.
Der fruehe Geldverkauf schuetzt sowohl die normale Reserve als auch zwei
Zyklen des globalen Nettoverwaltungsbedarfs vor Abgabe. Auch diese korrigierte
Variante verlaengert das Ueberleben nicht. Diese Regeln werden nicht in die
Produktionsstrategie uebernommen.

Der nach echter Stahllieferung und fuenf echten Schienen gebaute Hafen bei
(-10,-4) erreicht selbst mit Radius 3 keine Kohle. Zu diesem Zeitpunkt erreicht
keiner der fuenf Spieler ein Kohlevorkommen. Ein blosses Uebertragen der
Nahrungsabsatzregel auf Kohle schafft deshalb noch keinen Lieferanten.

Die erweiterte Landgraph-Suche besitzt keine Sechs-Schienen-Grenze mehr.
Mit dem bestehenden Hafen findet sie einen zusaetzlichen Grosshafenstandort
bei (-15,-2), Radius 2 mit einem Kohlefeld. Dieser koennte nur zwei Kohle
abbauen; der Hauptbahnhof allein benoetigt drei. Nach einem echten Abriss des
alten Hafens auf einer Zustandskopie sind ausserdem (-12,-4) und (-11,-2)
abstandsseitig frei, jeweils mit zwei Kohlefeldern im Radius 2. Zwei Minen
unter einem Grosshafen koennten vier Kohle liefern.

Die rein geometrische Distanz von drei neuen Schienen nach (-12,-4) ist
allerdings kein legaler Bauplan: Die Engine verwirft eine dritte Gleisrichtung
an einem Durchgangsgleis ohne Bahnhof. Nach Ausschluss solcher bestehenden
Kreuzungspunkte ergibt die untersuchte Route sieben neue Schienen. Diese
Route, neuer Hafen, Aufwertung und zwei Minen benoetigen zusammen 16 Holz,
13 Stahl und neun Ziegel. Finanzierung erfolgt im Versuch mit echten
Hafenimporten und Einzelverkaeufen freier Lagerwaren vor dem Abriss. Schon
mit nur einer Verwaltungsreserve bleibt vor dem Kauf der fuenf fehlenden
Ziegel nur 4,50 Mark uebrig, der Kauf kostet 32,50 Mark. Nahrung waere dann
noch nicht vollstaendig beschafft. Die Zwei-Zyklen-Variante scheitert ebenfalls.

Das ist ein abgelehnter konkreter Ausbauversuch, kein Beweis, dass jeder
Kohleausbau unmoeglich waere. Andere fruehe Hafenstandorte, Schienenrueckbau,
Zwischenbahnhoefe, Inlandsfinanzierung oder ein gestufter Ausbau sind hier
nicht vollstaendig durchsucht. Der naechste Ansatz sollte die Versorgung und
Finanzierung bereits bei der ersten Hafenwahl gemeinsam pruefen. Ein
spaeter Abriss des bereits bezahlten Hafens vernichtet zu viel Kapital.

Die Instrumentierung bleibt ausschliesslich im optionalen Experiment. Die
Koordinaten definieren diesen konkreten Gegenversuch und werden nicht als
allgemeine Botregel verwendet. Technisch gescheiterte Verlegungsversuche
werden nicht als ausgetragene Vergleichspartien oder als Ueberlebensnachweis
gezaehlt.


Abschliessende Pruefung: sieben Tests, 56 vollstaendige Partien bis zur
jeweiligen Beobachtungsgrenze beziehungsweise bis zum natuerlichen Ende und
ein Hafenpraefix, keine Fehler, keine uebersprungenen Tests, keine technische
Botpause. Die 35 Standardvergleichszeilen stimmen in allen Feldern mit
`ergebnisse-importbudget-final-2026-11-14.tsv` ueberein. Die Endwerte der
Gegenversuche und die Finanzierungsschranken stehen in
`ergebnisse-kohle-gegenversuche-2026-11-14.txt`. Der normale Testquellensatz
kompiliert anschliessend ohne Referenz-Init-Skript; die Architekturpruefung und
`git diff --check` bestehen. Der Produktionscode wurde in dieser Schleife
nicht geaendert.


## Erste Hafenwahl und fruehe Schuldenstriche

Die Folgeschleife untersucht denselben Europa-Sitz vor seiner ersten
Hafenbeschaffung, mit unveraenderten Referenzgegnern. Ein eigener Test ersetzt
weder Vorrat noch Geld: Zwei Holz und drei Stahl werden einzeln fuer je fuenf
Mark angefragt. Jede Anfrage wird mit der Engine angelegt, vom echten
Referenzprofil angenommen und anschliessend mit der Engine gebucht. Die
Vorhersage liefert keine Waren an die laufende Partie. Im Vollspiel antworten
die Gegner selbst ueber den Koordinator; nur die eigenen Projektaktionen
werden vorgegeben.

Die sieben Schienen und der erste Hafen bei (-12,-4) sind tatsaechlich baubar.
Der Bot besitzt danach 75 Mark, vier Ziegel und keine uebrigen Holz- oder
Stahleinheiten. Grosshafen und zwei Minen lassen sich anschliessend ebenfalls
mit echten Hafenimporten und Verkaeufen freier Waren bezahlen. Danach bestehen
vier Kohle Ertrag pro Runde, zehn Nahrung, sechs Kohle, vier Schweroel, ein
Eisen und kein Geld. Die reine Material- und Versorgungsfinanzierung ist also
moeglich; daraus folgt noch keine wirtschaftlich gute Entscheidung.

| Variante fuer Spieler 4 | Verbindliche Schuldenstrichrunden | Ausscheiden | Schritte |
| --- | --- | ---: | ---: |
| Normale aktuelle Strategie | 5 | 7 | 369 |
| Nur frueher Hafen, danach normale Strategie | 4 | 6 | 340 |
| Frueher Grosshafen und zwei Kohleminen | 4, 5 | 7 | 402 |
| Frueher Grosshafen, eine Kohlemine und ein Viehhof | 4, 5 | 7 | 389 |

Der gemischte Ausbau besitzt nach dem Projekt zwei Kohle und zwei Nahrung
Ertrag pro Runde. Die realen Restvoraete sind sieben Nahrung, vier Kohle,
vier Schweroel, vier Diesel, sechs Eisen und eine Mark. Auch diese Variante
kann den frueheren Schuldenstrich nicht verhindern. Weder der Standort allein
noch die beiden voll finanzierten Ausbaupakete werden deshalb in die
Produktionsstrategie uebernommen. Diese Versuche testen konkrete Folgen,
keine vollstaendige Suche aller Bau- und Handelsstrategien.

Die Ausscheidensrunde allein verdeckt hier eine Verschlechterung: Der
Grosshafen bleibt nach dem ersten Schuldenstrich zunaechst als normaler Hafen
bestehen. So scheidet sein Besitzer trotz frueherer Krise erst in derselben
Runde wie der normale Vergleichsbot aus. Die Auswertung ergaenzt deshalb fuer
beide Seiten jeder der 35 Standardvergleichszeilen den ersten verbindlichen
Schuldenstrich und die Anzahl. Die Daten stammen aus
`SpielZustand.schuldenstriche` des gespeicherten verbindlichen Endstands,
nicht aus einer vorgeschlagenen Insolvenzaktion oder einer Vorschau.
`keiner` bedeutet: kein Schuldenstrich bis zur jeweiligen Beobachtungsgrenze.
Dies ist keine Aussage ueber die Zeit danach. Anzahl und Zeitpunkt werden
getrennt von Ausscheiden, Schulden, Geld und Anlagenwert ausgewiesen.

Die Gegenversuche verwenden feste Koordinaten ausschliesslich als
kontrollierte Versuchseingriffe. Der bestehende Bot bleibt allgemein und
unveraendert. Der naechste wirtschaftliche Ansatz muss neben Kohle den
zusaetzlichen Nahrungs- und Schweroelverbrauch sowie den Verlust freier
Verkaufsware tragen; eine erreichbare Rohstofflagerstaette allein reicht
fuer einen grossen Verwaltungsbau nicht.


Die erweiterte 35-Zeilen-Auswertung bestaetigt alle bisherigen Felder des
akzeptierten Importbudget-Stands unveraendert. Gegen die eingefrorene
Vor-Baureserve-Referenz aendern sich erster Schuldenstrich oder Anzahl nur
fuer Spieler 4 auf Europa klein: Die Referenz scheidet ohne vorherigen
Schuldenstrich in Runde 2 aus; der aktuelle Bot hat seinen Schuldenstrich in
Runde 5 und scheidet in Runde 7 aus. Fuer 32 der 35 aktuellen
Herausforderer ist kein eigener Schuldenstrich protokolliert. Das sind
Beobachtungen dieses begrenzten Szenariensatzes, keine allgemeine Siegquote.
Ein fehlender Schuldenstrich darf nicht losgeloest vom Ausscheiden als besser
gewertet werden. Insbesondere ist fruehes unmittelbares Ausscheiden kein
Erfolg gegenueber spaeterer Herabstufung und laengerem Ueberleben.


Der abschliessende Lauf dieser Folgeschleife umfasst die Standardmatrix,
das bisherige Hafenpraefix, das neue fruehe Hafenpraefix, den Drei-Varianten-
Vergleich und den gemischten Ausbau: fuenf Tests, 46 Partien und zwei
Praefixe, ohne Fehler, uebersprungene Tests oder technische Botpause. Die
Verifikation prueft weiterhin Speichern/Laden jedes verbindlichen Endstands.
Die erweiterte Matrix liegt in
`ergebnisse-mit-schuldenstrichen-2026-11-14.tsv`, die eingegrenzten
Versuchsprotokolle in `ergebnisse-fruehhafen-gegenversuche-2026-11-14.txt`.
Alle 35 Zeilen stimmen in den historischen Spalten mit
`ergebnisse-importbudget-final-2026-11-14.tsv` ueberein. Architekturpruefung,
normaler Testquellensatz ohne Init-Skript und `git diff --check` bestehen.
Der normale Produktionscode bleibt in dieser Folgeschleife unveraendert.


## Raffinerie und fruehe synthetische Versorgungsausfaelle

Ein weiterer isolierter Baueingriff ersetzt genau einen in Runde 0 gewaehlten
Viehhof von Spieler 4/Europa klein durch eine wirklich legale Raffinerie.
Die beste reale Anschlussstaerke ist drei. Vor dem ersten Viehhof endet
dieser Versuch mit Schuldenstrich in Runde 4 und eigenem Ausscheiden in
Runde 5; nach zwei Nahrungsertrag mit Schuldenstrich in Runde 4 und
Ausscheiden in Runde 6. Der unveraenderte Vergleich besitzt den Schuldenstrich
in Runde 5 und scheidet in Runde 7 aus. Tatsaechliche Verarbeitung findet
statt, rettet aber den frueheren Nahrungsausfall nicht. Die Raffinerie wird
nicht vorgezogen. Endwerte: `ergebnisse-raffinerie-vorrang-2026-11-14.txt`.

Die anschliessende Untersuchung der Seeds 1 und 3 von
`generiert-wirtschaft-5` betrifft jeweils Spieler 1 vor dem neuen
Absatzprototyp. Beide scheiden gegen unveraenderte Referenzgegner in Runde 3
mit 100 Mark aus, ohne faellige Verbindlichkeit oder vorherigen
Schuldenstrich. Seed 1 produziert Holz und Kohle, besitzt aber weder Ebene
noch Teich fuer Nahrungsabbau im Hauptbahnhofsgebiet. Seed 3 produziert
Nahrung und Holz, besitzt dort aber kein Kohlevorkommen. Die Diagnose liest
Gelaende, Vorkommen, wirkliche Anlagen und Verwaltungsverpflichtungen aus
der Engine. Der Ziegelbrenner steht jeweils auf einer Flaeche, die den
fehlenden Rohstoff nicht selbst abbauen koennte. Ein durch diesen Bau
zerstoerter letzter Nahrungs- oder Kohlestandort ist damit hier nicht die
Ursache. Protokoll: `ergebnisse-fruehe-versorgungsdiagnose-2026-11-14.txt`.


## Begrenzter dritter Absatzzyklus

Die Versorgungsdiagnose fuehrt zu einer allgemeinen Aenderung im
`BotAbsatzPlaner`: Ein nach zwei echten Lieferzyklen noch nicht amortisierter
Nahrungsbau darf genau einen dritten Lieferzyklus pruefen. Schon nach zwei
Zyklen profitable Bauten werden weiterhin nach diesen zwei Zyklen bewertet;
eine danach fehlende Kundenzahlung macht den bestehenden Nachweis nicht
ungueltig. Die Auswahl bleibt auf sechs Botkunden beschraenkt.

Der dritte Zyklus durchlaeuft wie die beiden ersten die tatsaechliche
Verwaltung und die bekannten Zahlungen von Kunde und Anbieter in ihrer
relativen Reihenfolge. Erst danach werden Menge, heutiger fairer Preis,
Restgeld und wirklich ausfuehrbare Handelsaktionen geprueft. Der alte
Nettoertrag des dritten Zyklus wird ebenfalls abgezogen. Weder vorhandene
Lagerware noch die bisherige Produktion amortisieren einen neuen Bau.
Ein fehlender Preis, eine nicht bezahlbare Lieferung oder eine billigere
bereits angebotene Alternative verhindert weiterhin den Nachweis. Die
Entscheidungsbegruendung gibt die tatsaechlich geprueften zwei oder drei
Lieferzyklen aus. Das bleibt eine begrenzte Vorschau bei heutigen Preisen,
keine Zusage kuenftiger Nachfrage oder unveraenderter Konkurrenz.

Der neue Regressionstest war vor der Aenderung rot: Mit drei Nahrung im
Anbieterlager tragen zwei verkaufte Dreierpakete nur 15 Mark neuen Umsatz.
Drei bezahlte Dreierpakete erzeugen dagegen 30 Mark Mehrumsatz nach Abzug
des alten Pakets und rechtfertigen den Bauwert von 25 Mark. 45 Mark
Kundengeld reichen, 44,99 Mark nicht. Ein anderer Gegenfall besitzt genau
30 Mark fuer zwei bereits rentable Lieferungen und bleibt zulaessig.
Der reale Koordinator baut fuer jedes der drei Botprofile und bucht neun
Nahrung gegen 45 Mark. Sechs Einheiten sind zusaetzlich erzeugt. Die alten
Zwei-Lieferungen-Faelle mit sechs Nahrung gegen 30 Mark bestehen ebenfalls.
Speichern/Laden bleibt Teil dieser Tests.

Die Lieferungszaehlung des Tests normalisiert Kaufanfragen des Kunden und
Verkaufsangebote des Anbieters. Beide Richtungen bewegen dieselbe Nahrung
und Zahlung. Der erste Testfilter hatte Kundenanfragen uebersehen; das war
kein fehlender Handel in der Engine. Der korrigierte Test prueft angenommene
Geschaefte im verbindlichen Sitzungsstand.

`ergebnisse-dritter-absatzzyklus-2026-11-14.tsv` enthaelt den unveraenderten
Referenzgegnervergleich mit sieben Kontroll- und 35 Herausfordererpartien.
Gegenueber `ergebnisse-mit-schuldenstrichen-2026-11-14.tsv` bleiben 34 Zeilen
in allen Feldern identisch. Fuer Seed 4/Spieler 1 steigt das eigene Endgeld
von 185 auf 200 Mark. Warenbestand, Lagerwert, Anlagenwert, nominale Schuld,
Schuldenstriche, Ausscheiden und Beobachtungsrunde bleiben auch in dieser
Zeile gleich. Der Vorteil ist damit zusaetzliche Liquiditaet bei sonst
gleichen ausgegebenen Bestandswerten. Er beweist keine verbesserte Siegquote
oder ein laengeres Ueberleben. Der getrennte Konto-/Warenabgleich sichert die
beiden bekannten Seeds 2 und 4 weiterhin mit echten angenommenen
Handelsgeschaeften ab; die bisherige 15-Mark-Kapitalbindung in Seed 4 entfällt.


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
