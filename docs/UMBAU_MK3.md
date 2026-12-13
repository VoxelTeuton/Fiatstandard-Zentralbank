# Fiatstandard 3.2.0-mk3

## Lokaler Spielstand

Neue Partien verwenden das Regelprofil `fiatstandard-mk3` mit der Regelversion
`5.0.0-mk3`. Die Regelzuordnung steht im Startzustand. Beim Laden einer
mk2-Partie bleiben deren Bauabstände, Einzugsgebiete und Schiffsregeln erhalten.
Room-Format 6 und JSON-Format 5 halten zusätzlich Startwert, Herkunft und
die Belege ausgeführter Netzaufträge fest.

## Hafen und Vertrag

1. Einen eigenen angeschlossenen Hafen mit freiem Liegeplatz wählen. In der
   Bauplanung **Frachter bauen** wählen. Das Schiff kostet zwei Stahl.
2. Einen geeigneten Küstenort wählen. Ein Hafen kostet ein Holz, zwei Ziegel
   und zwei Stahl. An einer intakten Schiene genügt der Landanschluss.
   Fehlt das Gleis, sucht die Bauprüfung einen erreichbaren Gegenhafen.
   Um den Gegenhafen vorzugeben, dort **Freien Frachter zuweisen** wählen
   und danach die freie Küstenecke antippen.
3. Bei einer offenen Route bleiben Schiff und Liegeplätze belegt. Mit dem
   Entfernen der Route wird das Schiff frei. Eine Sperre gibt es nicht frei.
4. Ein örtlich freigegebener Kauf zwischen zwei Menschen wird als Angebot und
   verbindliche Gegenzeichnung geführt. Beide sehen ihre Urkunden im Marktplatz.
   Der Plan zeigt die wirtschaftliche Wirkung vor dem Phasenabschluss.
   Freie Schritte lassen sich zurücknehmen. Eine fest gezeichnete Einigung bleibt.
5. Die Probe H-12-03 beginnt mit einem bereits bezahlten Frachter.
   Bruno zahlt Clara 20 von 91 Mark für zwei Stahl. Nach dem Hafenbau
   bleiben 71 Mark, ein Holz und zwei Ziegel. Clara erhält 20 Mark.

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
