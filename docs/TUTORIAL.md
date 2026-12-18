# Die erste Überfahrt · Tutorial auf der Lotsenbucht

> „Versorge Mühlheim aus eigener Kraft und stelle deine Baustoffe selbst her. Verbinde dann Ölholm mit dem Festland und versorge beide Häfen drei Züge lang.“

Der Spieler führt Mühlheim. Die beiden Nachbarn Lehmau und Eisenfels haben vorbereitete Züge und Angebote. In den ersten drei Runden prüft der Spieler vor jedem Abschluss dieselbe Frage. **Kann ich morgen mein Reich versorgen und weiterbauen, auch wenn niemand liefert?** Ab Runde 4 entscheidet er, ob ihm ein Zeitgewinn das Geld und die Abhängigkeit von einem Vertrag wert ist.

Die [Karte](../core/domain/src/main/resources/karten/tutorial/lotsenbucht.json) und [acht Spielproben](../core/application/src/test/kotlin/de/teutonstudio/zentralbank/anwendung/LotsenbuchtTest.kt) liegen vor. Der Menüpunkt „Spiel lernen“, die Spielerführung und die weiteren Übungen sind für die Umsetzung in der App beschrieben. Die Karte bleibt außerhalb der Zufallsauswahl für normale Partien.

## So lernt der Spieler

Am Brettrand steht immer **ein Auftrag**. Ein Tipp auf „Ort zeigen“ markiert die passende Ecke, Kante, Fläche oder Zeile im Zugplan. „Warum?“ zeigt die Rechnung mit den eigenen Beständen. Das Brett bleibt bedienbar. Nach der Aktion ersetzt die sichtbare Wirkung den Hinweis.

> **Auftrag** · „Dein Hauptbahnhof braucht drei Brote pro Zug. Wo soll der Bäcker stehen?“
>
> **Vorschau am Außenring** · „Hier backt er ein Brot. Zwei Einheiten Nahrung müsstest du aus dem Lager holen.“
>
> **Nach dem Versetzen in den Innenring** · „Hier schafft er alle drei Brote. Im Lager bleiben sechs Einheiten Nahrung für die Küste.“

Ackerbau und Windmühle stehen für den Vergleich im ersten Ring. Ein Brot zählt als eine Einheit Nahrung. In Runde 0 sieht der Spieler die Vorschau für den nächsten Zug. Die erste Produktion folgt in Runde 1.

**Die Hilfe nimmt ab.** Zuerst zeigt das Spiel den Ort, dann nur noch den Bedarf, zum Schluss nur das Ziel. Fortschritt hängt am erreichten Spielzustand. Wer einen anderen legalen Weg findet, kommt ebenso weiter. Bei einem Fehler springt die Hilfe zur Ursache, etwa zu den fehlenden Ziegeln. Freie Schritte lassen sich bearbeiten. Vor einer verbindlichen Unterschrift zeigt die Vorschau die Folgen. „Abschnitt wiederholen“ öffnet eine Kopie vom letzten Zwischenstand.

## Die eigene Karte

Die Lotsenbucht hat feste Himmelsrichtungen, Radius 13, 499 Geländedreiecke und 515 Wasserdreiecke. Auf dem Festland bleibt eine Gleislücke zwischen zwei Reichen. Die Insel ist ausschließlich über See erreichbar. Ortsnamen und Markierungen legt das Tutorial über die unbelegte Karte.

| Ort · Gitterecke (x, y) | Was hier zu entdecken ist |
|---|---|
| Mühlheim (−10, 0) | Ebene, Wald und Kohle direkt am Hauptbahnhof. Lehm liegt im Westen, Eisenerz und eine zweite Kohlequelle im Norden, Rohöl im Osten. Der Teich im Nordwesten ermöglicht Fischfang. |
| Lehmau (0, −12) | Lehmgrube und Brennerei liefern Ziegel. Viehhof und Metzger zeigen, wie der Nachbar ohne Brot auskommt. |
| Eisenfels (10, 0) | Eisenmine und Stahlwerk liefern Baustahl. Förster und Schreiner liefern Bretter für ein befristetes Angebot. Seine Schiene endet bei (2, 0). |
| Pass (0, 0) | Fünf Schienen von Mühlheim. Die letzte Kante nach Osten öffnet beiden Seiten den Zugang zu einer neutralen Anlage. |
| Westkai (−6, 8) | Vier Schienen nach Südosten. Hier erreicht die Bahn eine zulässige Hafenecke am offenen Meer. |
| Ölholm (0, 16) | Zwei Ölfelder direkt am Inselhafen. Wasseröl in der Bucht bietet später eine Alternative mit zusätzlichem Frachter. |

**Start je Platz.** 40 Mark, je 6 Nahrung, Kohle und Bretter sowie 8 Ziegel und 7 Schweröl, 1 Hauptbahnhof, 9 Schienen und 5 freie Wirtschaftseinheiten. Eisen und Stahl müssen erst erwirtschaftet werden. Das Schweröl ist die Reserve für die ersten Hafenfahrten. Diese Vorräte gelten nur für die Übung. Der kleine Warenkorb enthält 1 Brett, 1 Ziegel und 1 Stahl. Der Leitzins startet bei 2 %. Die knappe Kasse und der kleine Korb machen Finanzierung und Preisentwicklung schon in dieser Partie erlebbar.

## Gründung und drei Runden Subsistenz

**Runde 0 · Standort wählen.** Der Spieler setzt den Hauptbahnhof, zieht vier Schienen zum Westkai und fünf zum Pass. Er platziert die fünf freien Betriebe auf Dreiecken. Ackerbau, Windmühle, Bäcker, Kohlemine und Förster liegen im Beispiel im ersten Ring. Die vier Ringe liefern die Faktoren 3, 2, 2 und 1. Beim Bäckervergleich zeigt der Zugplan bereits die Folgen für Runde 1. Vor dem Bestätigen kann der Spieler noch umplanen.

In mk3 hat jeder nach der Gründung **einen Zugplan je Runde**. Die folgenden Aufgaben führen durch diesen Plan. Die Rundennummern beschreiben einen möglichen Lösungsweg. Freie Schritte lassen sich umstellen. „Abschluss prüfen“ kontrolliert Konto, Bestände je Bereich, Reservierungen, Lager und offene Vereinbarungen. „Zug beenden“ bucht den Plan gemeinsam. Nach dem letzten Spieler folgen die Rundenwerte.

### Runde 1 · Was verbrauchst du jeden Zug und was kostet ein Bau?

**Erst zuordnen, dann bauen.** Der Spieler tippt auf den Hauptbahnhof und auf eine geplante Lehmine. Er ordnet Nahrung, Kohle, Bretter und Ziegel den beiden Rechnungen zu. Beim Antippen eines Rohstoffs leuchtet die zugehörige Produktionskette auf. Danach zieht er eine Schiene zur Probe in den Plan und entdeckt den dritten Baustoff Stahl. Die Probeschiene lässt sich wieder entfernen.

| Rechnung | Was wird abgebucht? | Woher kommt es? |
|---|---|---|
| Hauptbahnhof · jeden Zug | 3 Nahrung + 3 Kohle | 3 Getreide → 3 Mehl → 3 Brote. Die erste Kohlemine liefert genau 3 Kohle. Beides fließt direkt in die Versorgung. |
| Wirtschaftsgebäude · einmal je Bau | 3 Bretter + 2 Ziegel | Der Förster im ersten Ring liefert 3 Stämme pro Zug. Der Schreiner verarbeitet jeden Stamm zu 2 Brettern. Ziegel entstehen aus Lehm in der Brennerei. |
| Schiene · einmal je Kante | 1 Brett + 1 Stahl | Die Stahlfabrik macht aus 1 Eisen und 1 Kohle 2 Stahl. Der Spieler markiert Kohle als Rohstoff mit zwei Verwendungen. |

> „Im Lager liegen noch sechs Kohle. Wie viel hat die Mine heute **zusätzlich** zum Verbrauch des Hauptbahnhofs geliefert?“

Die Antwort ist null. Die Hilfe zeigt jeweils **Vorrat vor dem Zug, Ertrag, Verbrauch und Rest**. Der Spieler erkennt, warum ein voller Vorrat noch keinen Überschuss bedeutet. Beim Antippen des Bahnhofs sieht er später dieselbe Trennung für weitere Standorte.

**Aus Stämmen werden Bretter.** Der Spieler baut auf dem letzten freien Feld im ersten Ring einen Schreiner für 3 Bretter und 2 Ziegel. Er verarbeitet die 3 Stämme vom Förster in drei Läufen zu 6 Brettern. Zusammen mit den 3 übrigen Brettern liegen jetzt 9 Bretter und 6 Ziegel bereit.

**Dann die erste Entscheidung.** Der Spieler plant die Eisenmine. Mit den übrigen Baustoffen vergleicht er zwei Vorschauen für Runde 2.

- **Lehm sichern.** Zusätzlich die Lehmine bauen. Es bleiben 3 Bretter und 2 Ziegel. Im nächsten Zug treffen 2 Lehm und 2 Eisen ein. Der Spieler merkt die letzten zwei Ziegel für die Brennerei vor.
- **Sofort auf Stahl setzen.** Zusätzlich die zweite Kohlemine und das Stahlwerk planen. Alle 6 Ziegel sind verbaut. In Runde 2 fehlen 2 Ziegel für die Lehmine. Ohne Lehm kann auch die Brennerei keine Ziegel herstellen. Der Hauptbahnhof läuft trotzdem weiter.

Die Vorschau fragt „Was passiert, wenn Lehmau ablehnt?“ Der Spieler kann den Plan vor dem Abschluss ändern oder die Folgen in einer Kopie ausprobieren. Dort verkauft Lehmau 2 Ziegel für 8 Mark. Nach Annahme bleiben 32 Mark und die Lehmine kann gebaut werden. Ohne Angebot fehlt der Nachschub. Ein Import wäre zu diesem Zeitpunkt mangels Hafen ausgeschlossen. Später braucht er zusätzlich einen Marktpreis und kostet einen Aufschlag.

### Runde 2 · Kannst du den nächsten Betrieb selbst bezahlen?

Der Spieler sieht nur noch den Bedarf. Der Schreiner macht aus 2 Stämmen 4 Bretter. Mit nun 7 Brettern und 2 Ziegeln baut der Spieler die Brennerei. Sie verarbeitet die 2 Lehm sofort zu 2 neuen Ziegeln. Die übrigen 4 Bretter und diese 2 Ziegel reichen für einen weiteren Betrieb. Der Spieler vergleicht zwei legale Züge.

- Die **zweite Kohlemine** liefert ab Runde 3 zwei zusätzliche Einheiten Kohle. Die Reserve von 6 Kohle bleibt erhalten.
- Das **Stahlwerk** liefert mit zwei Läufen sofort 4 Stahl. Dafür sinkt die Reserve von 6 auf 4 Kohle. Ohne weitere Förderung würde sie bei diesem Tempo nach zwei weiteren Zügen aufgebraucht sein.

„Warum?“ zeigt den Unterschied zwischen Förderung ab dem Folgezug und Verarbeitung im Bauzug. Ein vorübergehendes Minus ist im Plan zulässig. Wer schon eine Lehmine hat und die letzten Ziegel etwa für eine Bank ausgegeben hat, kann den Brenner mit −2 Ziegeln planen und diese aus vorhandenem Lehm bis zum Abschluss selbst herstellen. Dann fehlen die Ziegel für die zweite Mine. Entscheidend ist die gesamte Kette.

### Runde 3 · Hält die Versorgung auch morgen?

> „Stelle vier Stahl her. Behalte deine sechs Nahrung und sechs Kohle. Zeige, wie du im nächsten Zug ohne Lieferung wieder bauen kannst.“

Der Schreiner verarbeitet einen Stamm zu 2 Brettern. Ohne markierte Bauplätze brennt der Spieler 2 Ziegel, baut das Stahlwerk und verteilt die 5 geförderten Kohle. 3 gehen an den Hauptbahnhof, 2 zusammen mit 2 Eisen ins Stahlwerk. Die Auswertung trennt die Bestände am Zugende vom möglichen Ertrag im nächsten Zug.

| Nach Runde 3 | Nächster Zug ohne Handel |
|---|---|
| 6 Nahrung und 6 Kohle | 3 Nahrung und 3 Kohle decken wieder den Hauptbahnhof. 2 weitere Kohle sind für Stahl frei. |
| 0 Bretter, 0 Ziegel und 4 Stahl | 4 Bretter aus 2 Stämmen, 2 Ziegel aus frischem Lehm und bis zu 4 Stahl aus eigener Produktion. Das reicht wieder für einen Betrieb. |
| 40 Mark, keine Schulden | Der nächste Bau erfordert weder ein Angebot noch einen Import. |

**Lernziel.** Die Vorschau spielt den Folgezug ohne fremde Lieferungen durch. Der Spieler besteht, wenn er die laufenden Pflichten durch eigene Produktion deckt, seine Reserven erhält und erneut Baustoffe bereitstellen kann. Ein gleichwertiger anderer Aufbau zählt. Bei einem Defizit zeigt die Hilfe den ersten fehlenden Rohstoff und die betreffende Anlage. Es gibt keinen erzwungenen Kauf.

## Ab Runde 4 · Was ist dir ein Zeitgewinn wert?

Beide Wege beginnen mit demselben Spielstand. Der Spieler kann jedes Angebot ablehnen. „Anderen Weg ausprobieren“ öffnet eine Kopie vom Beginn der vierten Runde. Das Auslandsangebot ist erst nach dem Hafenbau Thema.

| Aufgabe | Aus eigener Kraft | Mit Handel und Anleihe |
|---|---|---|
| Nahrung für die Küste | Runde 4 Viehhof, Runde 5 Metzger. Ab jetzt liefern zwei Läufe die beiden zusätzlichen Einheiten Nahrung für die Häfen. | Runde 4 eine Einheit Stahl für 10 Mark verkaufen. 3 Bretter für 15 Mark und 2 Ziegel für 8 Mark kaufen. Beide Betriebe sofort bauen. 27 Mark bleiben. |
| Treibstoff vorbereiten | Runde 6 Bohrturm, Runde 7 Raffinerie. Je 2 Rohöl ergeben 1 Schweröl und 2 Diesel. | Runde 5 nochmals 3 Bretter und 2 Ziegel für zusammen 23 Mark kaufen. Bank und Bohrturm bauen. Runde 6 eine Anleihe über 10 Mark zu 2 % mit zwei Zinsrunden zeichnen. 1 Brett und 2 Ziegel für zusammen 14 Mark kaufen. Raffinerie bauen. |
| Westkai eröffnen | Runde 8 einmal Stahl herstellen. Hafen und Schiff bauen. | Runde 6 zweimal Stahl herstellen. Hafen und Schiff bauen. Das Konto steht bei 0 Mark. |
| Ölholm anschließen | Runde 9 den Frachter zuweisen und den Inselhafen über See bauen. Der Seeweg bindet Schiff und Liegeplätze. | Runde 7 zur Insel fahren. Bei 4 Mark Marktpreis kostet der erste importierte Ziegel mit einem Hafenpunkt 5,20 Mark, mit zwei Punkten 4,60 Mark. Eine Einheit Stahl exportieren, um den ersten Zins zu decken. |
| Beide Häfen drei Züge versorgen | Runden 10–12. Erst den Inselbohrturm bauen, dann das Lager erweitern und zwei Raffinerieläufe einplanen. Den letzten Zug ohne Hilfen abschließen. | Runden 8–10. Dieselben Bauten und Abläufe. Eine weitere Einheit Stahl exportieren, den zweiten Zins und danach die Tilgung decken. |
| Ergebnis | Ziel in Runde 12 mit **40 Mark** und ohne Handel oder Kredit. | Ziel in Runde 10 mit **5,32 Mark** nach vollständiger Tilgung. |

**Platz für die Vorräte.** In geraden Runden verarbeitet der Schreiner zwei Stämme, in ungeraden einen. Unverarbeitete Stämme belegen Lagerplätze. Bis zum Lagerausbau kann der Spieler überschüssige Stämme ohne Exportpreis entsorgen.

**Neue Standorte, dieselbe Rechnung.** Beim Westkai öffnet sich die vertraute Gegenüberstellung aus Runde 1. Ein Hafen kostet einmalig 1 Brett, 2 Ziegel und 2 Stahl, der Frachter 2 Stahl. Jeder Hafen braucht ab dem Folgezug 1 Nahrung, 1 Kohle und 1 Schweröl je Zug. Für die Überfahrt am Westkai **Küste oder Hafen** wählen und die freie Küstenecke auf Ölholm antippen. Ein Zug mit einem Hafen und drei Züge mit beiden Häfen benötigen zusammen 7 Schweröl. Die Übungsreserve deckt diesen Bedarf.

**Preise und Finanzierung.** In der Handelsvariante enthält der Warenkorb je ein Brett, einen Ziegel und einen Stahl. Er kostet zunächst zweimal 19 Mark. Bei unveränderten Preisen sinkt der Leitzins von 2 % auf 0 %. Dann steigt der Bretterpreis von 5 auf 6 Mark (+20 %). Nach der ersten Notierung folgen acht Zugwechsel mit je drei vergleichbaren Waren. Die Preisinflation beträgt 20 % ÷ 24 ≈ 0,83 %. Der Leitzins bleibt bei 0 %.

Der erste Stahlexport bringt 8,50 statt 10 Mark (−15 %). Zu Beginn der achten Runde liegen 33 Vergleiche aus elf Zugwechseln vor. Die Preisinflation beträgt (20 % − 15 %) ÷ 33 ≈ 0,15 %. Der Leitzins bleibt bei 0 %. Der zweite Export bringt 7,22 Mark. Für die bestehende Anleihe bleibt der vereinbarte Zins bei zweimal 0,20 Mark. In Runde 9 werden 10 Mark fällig. Die Auswertung fragt, was bei einer ausgebliebenen Lieferung oder einem niedrigeren Verkaufspreis gefährdet gewesen wäre.

## Kurze Übungen für besondere Situationen

Alle Übungen gehören zum vollständigen Lernprogramm. Sie öffnen sich beim passenden Anlass in einer eigenen Kopie und lassen sich später einzeln nachholen. Der Hauptspielstand bleibt erhalten. Jede Übung endet mit einer sichtbaren Veränderung am Brett oder im Zugplan.

| Anlass | Entscheidung und Erfolgskriterium |
|---|---|
| Nach der Subsistenz | Am Teich einen Viehhof mit Faktor zwei, Fischer und Metzger vergleichen. Aus zwei Fleisch und einem Fisch entstehen drei Nahrung, eine Wolle bleibt. Beide Rezepte teilen sich das Laufkontingent. |
| Erste Unterschrift | Ein eigenes Angebot aus gebuchtem Vorrat einstellen, Reservierung prüfen, Gegenangebot ändern oder zurückziehen. Einen öffentlichen Teilverkauf mit Mindestabnahme durchführen. Direkte Bot-Angebote laufen zum Zugende des Bots aus, öffentliche zum Rundenende. Zwei Geschäfte zu unterschiedlichen Stückpreisen zeigen deren ungewichtetes Mittel. |
| Erste volle Lageranzeige | Bei 81 von 80 Einheiten zwischen Verkauf, Export, zusätzlichem Lager mit 40 Plätzen und zulässiger Entsorgung entscheiden. Ware verlagern und die Gebühr für Schienen und Seestrecke vergleichen. Erfolg bei gedeckten Lagern in jedem Bereich. |
| Bahn am Pass | Die Lücke schließen. Außerhalb der Einzugsgebiete bietet eine Bank direkt am eigenen Gleis einen Platz für höchstens zwei Runden. Prüfen, wer darauf zugreifen kann. Anschließend Bahnhof und Aufwertung vergleichen. Größerer Einzug, mehr Abzweigungen und höhere Fixkosten beeinflussen den Nutzen. Bei Abriss werden Baukosten nicht erstattet. |
| Erste Auslandsnotierung | Eine Ware ohne Marktpreis zuerst im Inland handeln. Für eine bepreiste Ware Einfuhr und Ausfuhr mit einem und zwei Hafenpunkten vergleichen. Menge ändern und sehen, wie sich der Auf- oder Abschlag im selben Zug verändert. |
| Zweite Ölquelle | Den belegten Liegeplatz erkennen. Großhafen und weiteren Frachter für eine Bohrinsel gegen Bohrturm oder Kohlesynthese abwägen. Bei verbundenen Bohrinseln den gemeinsamen Ölauftrag und die Abholung prüfen. Erfolg bei tatsächlicher Lieferung. |
| Finanzierung | Marktwert der angeschlossenen Sachwerte vom Geldkonto unterscheiden. Bankplatz, Laufzeit, Leitzins und Grenze von einem Zehntel des Marktwerts je Emission prüfen. Spieleranleihe mit abweichendem Erlös vergleichen. Durch Weiterverkauf, Rückkauf und Neuverschuldung verfolgen, wer Zinsen erhält, wann Geld entsteht und wann es den Spielerumlauf verlässt. |
| Konflikt am Pass | Eisenfels erklärt den Krieg. In der Spielkopie zeigen sich ein gesperrter Weg und getrennte Warenbestände bei gemeinsamem Geldkonto. Alternative Verbindung oder Diplomatie wählen. Ein offenes Waffenstillstandsangebot sperrt den Abschluss. Im Zweierkonflikt beendet die Annahme den Krieg ohne Schuldübertragung. |
| Längerer Konflikt | In vorbereiteten Situationen Bündnis und Unterstützung, Bewegungskosten, Kampfvorschau auf Land und See, Blockade und Belagerungsfortschritt vergleichen. Einen Anschluss wiederherstellen und zwischen Reparatur und Abriss einer Ruine wählen. Paarweisen Waffenstillstand, Teilfrieden, Gesamtfrieden und Kapitulation anhand der verbleibenden Beteiligten und übertragenen Kriegsschulden unterscheiden. |
| Zahlungsunfähigkeit | Zwei Stände vergleichen. Im ersten lässt sich eine fällige Pflicht noch durch Handel oder Finanzierung decken. Im zweiten alle tatsächlich ausführbaren Rettungen prüfen. Nach etwaiger Kriegsabwicklung die Folgen des Schuldenstrichs auf Konto, Forderungen, Gläubiger, Gebäude, Strecken und Vorräte ansehen. Ohne weitere Sanierungsreserve droht das Ausscheiden. |

## Acht Spielstile im Vergleich

Ab Runde 4 bietet das Spiel „Anderen Weg ausprobieren“ an. Zwei Versuche beginnen am selben Zwischenstand mit denselben Angeboten. Erst nach dem zweiten Versuch benennt die Auswertung die [Spielstile](../core/domain/src/main/kotlin/de/teutonstudio/zentralbank/fachlogik/modell/Spielstil.kt) und zeigt die tatsächlich entstandenen Unterschiede.

| Ausgangslage | Erster Versuch | Zweiter Versuch | Vergleich nach dem Zug |
|---|---|---|---|
| Am Westkai reicht der Vorrat noch für einen Zug. | **Vorsichtig** zuerst eine weitere Versorgung zurücklegen. | **Expansionistisch** sofort einen Bahnhof am Pass planen und dessen nächste Versorgung einrechnen. | Wie viele Standorte bleiben bei ausbleibender Lieferung versorgt? |
| Die Insel braucht Schweröl. | **Produktionsorientiert** Bohrturm und Raffinerie bauen. | **Handelsorientiert** Bretter exportieren und Schweröl einführen. | Welche Baukosten, laufenden Ausgaben und Überschüsse entstehen über drei Züge? |
| Für den Ausbau fehlt Geld. | **Schuldenfinanziert** eine Anleihe aufnehmen und die Linie früh eröffnen. | **Opportunistisch** den Ausbau verschieben und ein befristetes Kaufangebot für Bretter nutzen. | Wie viel Geld bleibt am Fälligkeitstag und wie viele Züge früher fuhr das erste Schiff? |
| Im Konflikt ist der Pass umkämpft. | **Aggressiv** in der Übung den Zugang zur gemeinsamen Anlage streitig machen. | **Defensive Dominanz** durch eine zweite Verbindung die eigene Versorgung erhalten. | Wer kann die Anlage weiter nutzen, was kostete der Zug und welche Verpflichtungen bleiben nach dem Frieden? |

**Abschluss.** Drei aufeinanderfolgende eigene Zugabschlüsse mit offener Inselroute und gedeckten Pflichten ab dem ersten Unterhaltszug erfüllen den Auftrag. Eine Unterbrechung startet nur diese Zählung neu. Danach stehen offene Übungen, der Strategievergleich und freies Weiterspielen zur Wahl. Den regulären Sieg erringt der letzte verbliebene Spieler.

**Prüfstand.** Die Tests vergleichen Bäckerstandorte, fehlenden Lehm und vorgezogene Bauten, prüfen die Versorgung im Folgezug, spielen beide Wirtschaftswege ab Runde 0 durch und prüfen den gemeinsamen Bankplatz und den diplomatischen Weg in einer getrennten Kopie. Weitere Übungsstände, Blockaden und die Lernhinweise sind Entwurf.

```bash
./gradlew :core:application:test --tests '*LotsenbuchtTest'
```

### Belagerung und Vertragsabschluss üben

Einen Bahnhof während Runde 1 einschließen und ohne Plünderung die Runden
2 bis 4 abwarten. Zu Beginn von Runde 5 Beute und Reparationen getrennt
prüfen. Das Friedensangebot unterzeichnen und einmal ablehnen. Der Krieg
läuft weiter. Beim zweiten Versuch alle Beteiligten unterschreiben lassen.
Am Hauptbahnhof nach sieben vollen Runden prüfen, dass Eigentümer und Lager
erhalten bleiben. Beim Sieg über eine Hauptpartei ist der Krieg schon vor
der Unterschrift entschieden. Beim Sieg über einen Alliierten den frühesten
Wiederbeitritt auf der Urkunde ablesen.
