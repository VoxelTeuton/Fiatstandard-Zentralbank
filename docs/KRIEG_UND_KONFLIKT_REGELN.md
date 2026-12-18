# Krieg und Konflikt

## Formaler Zustand

Ein `Konflikt` besitzt eine stabile `KriegId`, Mengen von Aggressoren und
Verteidigern, paarweise Waffenstillstände, offene Angebote, Kapitulationen und
einen Status. Allianzen leben ausschließlich in diesem Krieg. Ein Spieler kann
gleichzeitig mehreren Kriegen angehören; Einheiten, Befehle, Ressourcen und
Schlachten bleiben immer spielerspezifisch.

Eine Kriegserklärung ist ausschließlich im Epizug des erklärenden Spielers
möglich. Der Aggressor ist immer der aktuell zugaktive Spieler und kann nicht
stellvertretend gewählt oder durch einen anderen Spieler gesetzt werden. Der
Verteidiger muss ein anderer, noch nicht ausgeschiedener Spieler sein. Die
Kriegserklärung ist kostenlos, unmittelbar wirksam und braucht keine Verbindung.
`KriegsAllianzBeitreten` ergänzt genau eine Seite. `RessourcenUebertragen`
überträgt Mark/Rohstoffe, niemals Einheiten oder Kontrolle.

Laufende Kriege sind aktueller Spielerstatus und werden deshalb im Spielerablauf
zusätzlich zu den historischen Finanzvorgängen angezeigt. Rohstoff- und
Mindest-Rundenfilter dürfen einen laufenden Krieg nicht ausblenden; ein
Geschäftspartnerfilter darf ihn nach der gegnerischen Kriegsseite einschränken.
Kriegsstatuszeilen sind keine Buchungen und verändern weder Runden- noch
kumulative Finanzsalden.

## Kampf und Bewegung

Panzer kosten 3 Stahl und 2 Diesel und entstehen an einer Landhandelslinie neben
eigenem Bahnhof, Großbahnhof oder Hauptbahnhof. Die Kantengrundkosten sind
Eisenbahn 1, Gelände 2 und Gebirge 5 Diesel. Für `n` gemeinsam bewegte Panzer gilt
`n × Grundkosten − (n − 1)`. Bewegung bleibt kantenweise und darf im Epizug nach
einem Kampf fortgesetzt werden.

Kriegsschiffe kosten 3 Stahl und 2 Schweröl, entstehen an einem eigenen Hafen und
zahlen je Schiff/Seekante 1 Schweröl. Frachtschiffe kämpfen nicht und bleiben bei
Blockade, Ruinenbildung oder vorübergehendem Verlust eines Endhafens als
Kartenobjekt bestehen. Die Route ist dabei inaktiv und wird nach Wiederherstellung
beider kontrollierter Endhäfen automatisch wieder aktiv.

Land- und Seekampf verwenden dieselbe symmetrische Funktion. Bei gleicher Stärke
sterben alle; Differenz 1 lässt eine, Differenz 2 lässt drei, Differenz mindestens
3 lässt alle Einheiten der stärkeren Seite bestehen. Es gibt keinen Zufallswurf.

## Blockade und Belagerung

Die zentrale Graphauswertung entfernt feindlich besetzte Landkanten und durch
Kriegsschiffe blockierte Hafenzugänge. Eine alternative Route erhält
Erreichbarkeit. Wirtschaftsstandorte werden unabhängig von allen erreichenden
Spielern kontrolliert; jeder erhält den vollen regulären Ertrag.

Für eine Belagerung zählen nur die anliegenden Gleise, die über intakte
Schienen zu einem anderen Bahnhof, Großbahnhof oder Hauptbahnhof führen.
Dessen Besitzer spielt keine Rolle. Auf allen diesen Zufahrten müssen direkt
an der Standortecke feindliche Panzer stehen. Unter diesen Panzern wird die
Führung ermittelt. Ein neues Stichgleis oder eine Schleife zum Ausgangspunkt
hebt die Belagerung nicht auf.

Fehlt jede Bahnhofsverbindung, reicht ein feindlicher Panzer auf einer
beliebigen anliegenden Kante, auch ohne Gleis. Entfällt die Einschließung,
werden Fortschritt und Belagerungsbestand sofort auf null gesetzt.
Erforderlich sind 3 Runden für Bahnhof/Hafen,
5 für Großbahnhof/Großhafen und 7 für den Hauptbahnhof.

Bei Beginn in Runde 1 zählt der Wechsel zu Runde 2 noch nicht. Ohne
Plünderung endet die Belagerung zu Beginn von Runde 5, 7 oder 9. Jede
Plünderungsrunde verlängert sie um eine Runde. Der theoretische Ertrag
jeder vollen Runde fließt bis dahin in den Belagerungsbestand. Die größte
beteiligte Einheitengruppe führt, bei Gleichstand bleibt der frühere Führer.

Der führende Belagerer erhält den gesammelten Ertrag. Bei einem normalen
oder großen Bahnhof oder Hafen kommen die örtlichen Lagerbestände hinzu.
Der Standort wird zur neutralen Ruine. Die Siegesmeldung enthält einen
unterschriftsreifen Friedensentwurf. Der führende Sieger kann ihn anbieten.
Nur die Zustimmung aller Beteiligten beendet den Krieg. Bei Ablehnung
geht er weiter. Ändern sich die Leistungen, verfallen alte Unterschriften.

Der Hauptbahnhof bleibt mit Eigentümer und Vorräten erhalten. Nur die
gesammelten Erträge gehen an den Belagerer. Der Sieg über den ursprünglichen
Angreifer oder Verteidiger beendet den Krieg sofort. Die unterlegene
Hauptpartei übernimmt allein die offenen Anleiheschulden der gesamten
verbliebenen Siegerseite. Beim gleichzeitigen Fall beider Hauptparteien
endet der Krieg unentschieden. Unterschriften bestätigen das Ergebnis.
Die Partie geht weiter.

Später beigetretene Alliierte scheiden bei militärischer Niederlage oder
Kapitulation ohne Reparationen aus. Die Sperre gilt für 15 Runden nur auf
derselben Seite desselben Kriegs, auch bei automatischem Beitritt. Nach
Austritt in Runde 10 ist ein erneuter Beitritt ab Runde 25 möglich.

Eine erreichbare, nicht voll blockierte Ruine kostet bei Reparatur 3 Ziegel und
2 Kohle und gehört danach dem Zahler. Abriss entfernt sie ohne Ertrag.

## Waffenstillstand, Frieden und Kapitulation

Waffenstillstand entsteht durch Angebot und Annahme und gilt paarweise. Sind alle
Aggressor-Verteidiger-Paare im Waffenstillstand, endet der Krieg unentschieden und
ohne Schuldtransfer.

Ein Friedensvertrag führt Beteiligte, Gewinner, Verlierer, Unentschiedene,
Ausscheidende, Kapitulationen, Schuldanteile, neue Anleihen und erforderliche
Nachfolgestriche. Jede beteiligte Person erhält genau eine Ergebnisrolle. Ein
Gesamtvertrag umfasst alle verbleibenden Kriegsteilnehmer, beginnt ausschließlich
mit der Zustimmung des vorschlagenden Spielers und braucht danach alle Annahmen.
Ein unabhängiger Frieden entfernt nur den ausdrücklich ausscheidenden Teilnehmer.
`KriegKapitulieren` ist ausschließlich im Krieg legal, markiert den Spieler als
Verlierer und beendet seine Beteiligung, nicht die Partie.

## Schuldübertragung

Unmittelbar vor nicht unentschiedenem Frieden werden mit derselben
`MarktAuswertung` die Marktwerte aller Verlierer und alle offenen Nennwerte der
Sieger ermittelt. Anteile sind proportional; Cent-Reste werden nach Spieler-ID
verteilt und im Vertrag markiert. Siegeranleihen werden vollständig ausgelöst und
beim selben Gläubiger durch gleich hohe, mindestens zum Leitzins verzinste
Verliereranleihen ersetzt. Übernommene Kriegsschulden dürfen die regulären Emissionsgrenzen überschreiten.
Ein Verlust regulärer Bankkapazität allein löst weder Schuldenstrich noch
Ausscheiden aus. Dafür ist eine fällige unerfüllbare Pflicht nach Artikel 35
maßgeblich; im Krieg hat dessen Abwicklung Vorrang.

## Zustandsautomat

```text
AKTIV ──Friedensangebot──> FRIEDEN_ANGEBOTEN
  │                            │
  ├──Kapitulation──────────────┤
  ├──unabhängiger Frieden──────┤──> Teilnehmer entfernt
  └──alle Paar-Waffenstillstände──> unentschieden beendet

FRIEDEN_ANGEBOTEN ──alle Annahmen──> Vertrag vollzogen / Krieg reduziert oder beendet
```
