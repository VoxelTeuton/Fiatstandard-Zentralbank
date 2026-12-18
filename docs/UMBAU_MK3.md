# Fiatstandard 3.2.0-mk3

## Lokaler Spielstand

Neue Partien verwenden das Regelprofil `fiatstandard-mk3` mit der Regelversion
`5.5.0-mk3`. In Runde 0 sind standardmäßig fünf Wirtschaftsregionen frei wählbar.
Auf einer Ebene liefert Ackerbau pro Standortfaktor eine Einheit Getreide.
Die Windmühle mahlt je Lauf eine Einheit Getreide zu einer Einheit Mehl. Der Bäcker backt
daraus ein Brot, das als eine Einheit Nahrung zählt. Für die Eigenversorgung
mahlt die Windmühle nur so viel Getreide, wie der Bäcker am selben Standort
für den offenen Bedarf verarbeiten kann. Beide Betriebe haben je einen
Grundlauf pro Zug, multipliziert mit ihrem jeweiligen Standortfaktor.

Der Viehhof liefert je Lauf ein Fleisch und eine Wolle. Der Fischer braucht
eine Wolle für seine Netze und liefert einen Fisch. Der Metzger verarbeitet
je Lauf ein Fleisch oder einen Fisch zu einer Nahrung. Beide Rezepte teilen
sich drei Läufe je Zug, multipliziert mit dem Standortfaktor. Bei der
Eigenversorgung nutzt der Metzger zuerst Fleisch. Bei weiterem Bedarf fängt
der Fischer mit örtlicher Wolle Fisch für den Metzger. Diese Läufe zählen
zum jeweiligen Kontingent. Weitere Läufe sind freiwillig.

Die Regelzuordnung steht im Startzustand. Ältere Partien bis `5.0.0-mk3`
behalten die direkte Nahrungsproduktion von Viehhof und Fischer. Beim Laden einer
mk2-Partie bleiben deren Bauabstände, Einzugsgebiete und Schiffsregeln erhalten.
Room-Format 6 und JSON-Format 5 halten zusätzlich Startwert, Herkunft und
die Belege ausgeführter Netzaufträge fest.

Ab `5.3.0-mk3` erhält jede gehandelte Einheit das gleiche Gewicht. Der
Rundenpreis ergibt sich aus dem Gesamtumsatz in Cent geteilt durch die
Gesamtmenge. Erst der Quotient wird auf ganze Cent abgerundet. Beim Laden
älterer Partien bleiben die bisherigen Belege und die Preisberechnung der
laufenden Runde erhalten. Die nächste Runde sammelt Umsatz und Menge.
Die progressiven Hafentarife bleiben bestehen. Importe erhöhen den Preis,
Exporte senken ihn. Die Differenz fließt bei einem Hin- und Rückgeschäft
auf das Auslandskonto.

Für den Leitzins zählt ab `5.4.0-mk3` der Mittelwert der letzten fünf
Rundenänderungen ohne die höchste und niedrigste Änderung. Die aktuelle
und mindestens zwei weitere Runden müssen vergleichbare Preise haben.
Beim Fortsetzen von Partien aus `5.2.0-mk3` oder `5.3.0-mk3` bleiben
festgestellte Werte erhalten. Die nächste Entscheidung verwendet die
vorhandenen Rundenpreise.

## Hafen und Vertrag

1. Einen eigenen intakten, ungesperrten Heimathafen mit freiem Liegeplatz
   antippen. Falls nötig **Frachter bauen** wählen. Das Schiff kostet zwei Stahl.
2. Am Heimathafen **Küste oder Hafen** wählen und eine erreichbare freie
   Küstenecke antippen. **Hafen über See** plant Hafen und Seeweg zusammen.
   Alternativ an der Küste ohne Gleis direkt **Hafen über See** wählen.
   Ein Hafen kostet ein Brett, zwei Ziegel und zwei Stahl. Ab dem Folgezug
   braucht er je Zug eine Nahrung und zwei Schweröl, ein Großhafen zwei
   Nahrung und fünf Schweröl.
3. Bei einer offenen Route bleiben Schiff und Liegeplätze belegt. Beim Entfernen einer
   entbehrlichen Route wird das Schiff frei. Eine Sperre gibt es nicht frei.
4. Ein örtlich freigegebener Kauf zwischen zwei Menschen wird als Angebot und
   verbindliche Gegenzeichnung geführt. Beide sehen ihre Urkunden im Marktplatz.
   Der Plan zeigt die wirtschaftliche Wirkung vor dem Zugabschluss.
   Freie Schritte lassen sich zurücknehmen. Eine fest gezeichnete Einigung bleibt.
5. Die Probe H-12-03 beginnt mit einem bereits bezahlten Frachter.
   Bruno zahlt Clara 20 von 91 Mark für zwei Stahl. Nach dem Hafenbau
   bleiben 71 Mark, ein Brett und zwei Ziegel. Clara erhält 20 Mark.

## Zwei Geräte

Im selben WLAN eröffnet ein Gerät die Lobby und das zweite tritt bei.
Für den direkten Bluetooth-Modus beide Geräte zuvor in Android koppeln,
in der Lobby **Lobby auch über Bluetooth öffnen** wählen und auf dem zweiten
Gerät **Über Bluetooth beitreten** verwenden. Bei der Nachfrage den Zugriff
auf Geräte in der Nähe erlauben. Die Bluetooth-Verbindung verwendet RFCOMM.
Eine Internetfreigabe wird dafür nicht benötigt.

## Prüfung und Grenzen

* Der Test `LokalerHafentest` prüft auch einen untauglichen Vertrag,
  die Vorschau, das Wiederladen des Plans in Room und den Spielerwechsel.
* `ZweiTabletTest` führt denselben Handel mit getrennten Prozessen aus.
  Er wiederholt Aufträge vor und nach Wiederanmeldung und prüft einen
  veralteten Auftrag. Der Bluetooth-Test startet keinen HTTP-Server.
* `SpielhistorieTest` kontrolliert die Gegenbuchungen, eine absichtlich doppelte
  Buchung und den getrennten Stand einer Kopie ab Rundenbeginn.
  Historie und Abzweigung sind Funktionen der Anwendungsschicht.
* Die Gegenrechnung für Clara prüft 87,15 und 87,16 Mark. Die vollständige
  historische Küstenland-Partie ist in den mitgelieferten Unterlagen nicht enthalten.
* Dies ist ein lokaler Entwicklungsstand. Die vollständige Bedienoberfläche
  für Historie und Abzweigung, die Bedienprobe mit einem physischen Stift,
  der externe Gruppentest und die Freigabe stehen noch aus.
