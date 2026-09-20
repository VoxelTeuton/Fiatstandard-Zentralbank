# Abgleich der Verfassung mit der Anwendung

Stand: 19. September 2026. Die Neufassung bewahrt die verbindlichen Regeln des
bisherigen `MK2_REGELHANDBUCH.md` und arbeitet die dort verwiesenen Kampf- und
Vertragsregeln aus. Sie ändert keine wirtschaftliche oder militärische Berechnung.
Die folgenden bereits vorhandenen Abweichungen sind daher ausdrücklich **nicht
durch den neuen Wortlaut behoben**.

| Gegenstand | Verbindliche Bestimmung | Gegenwärtige Umsetzung |
|---|---|---|
| Verarbeitung | Artikel 18: höchstens ein, zwei oder drei vollständige Läufe je nach Standort | `ProzugRegelwerk.verarbeiten` verlangt `laeufe == 1` und `bisher == 0`, obwohl `ProzugAuswertung` weitere Läufe ausweist. |
| Versorgung | Artikel 19 und 21: sämtliche festgestellten Standortpflichten vor Abschluss erfüllen | `ProzugAuswertung.plan` berücksichtigt für die Abschlusssperre nur den Hauptbahnhof. |
| Zeitpunkt der Abbaugutschrift | Bisheriges Handbuch: automatische Gutschrift; Artikel 19 unterscheidet Eigenverbrauch und verbleibenden Ertrag | `ProzugRegelwerk.beginnen` und `verwaltungsstandortVersorgen` koppeln die Freigabe des Überschusses an die Versorgung des jeweiligen Standorts. Bei Restbedarf verzögert sich die Freigabe. |
| Wert großer Verwaltungsgebäude | Artikel 27: Grundbau zuzüglich Aufwertung | `MarktAuswertung.spielerMarktwert` verwendet für die Großform nur deren eigene Kostentabelle. |
| Fehlende Preise und Bauzustand | Artikel 27: vollständige Bewertung intakter Gegenstände | `MarktAuswertung.aktuellerPreis` ersetzt fehlende Preise durch null; die Bewertung schließt zerstörte, aber nicht sämtliche anderen nicht intakten Zustände aus. |
| Rettung durch Außenhandel | Artikel 35: tatsächlich ausführbare Geschäfte mit ihren vollständigen Bedingungen | `ZahlungsfaehigkeitsAuswertung.plan` verwendet Marktpreise ohne Einfuhrzuschlag oder Ausfuhrabschlag und ersetzt fehlende Preise durch null. |
| Rettung durch Finanzierung | Artikel 30, 33 bis 35: Einzelgrenze, Zins und tatsächliche Ausführbarkeit; keine Bankkontogrenze | Dieselbe Auswertung prüft Bankguthaben und eine pauschale Aufstockung um zehn Mark, ohne sämtliche Bedingungen der konkreten Ausgabe oder Aufstockung nachzuvollziehen. |
| Erstmaliger Marktpreis | Artikel 24: der erste abgeschlossene Spielerhandel begründet den Preis | `HandelsRegelwerk.marktpreisBeobachten` ergänzt zunächst nur Beobachtungen; die Preisfortschreibung erfolgt erst beim Rundenabschluss. |

Die Fundstellen liegen unter
`core/domain/src/main/kotlin/de/teutonstudio/zentralbank/fachlogik/`, jeweils in
`regelwerk/` oder `auswertung/`. Eine spätere Behebung muss die Fachlogik und ihre
Prüfungen gemeinsam ändern. Insbesondere dürfen unzutreffende Rettungsprognosen
nicht allein durch Änderungen an den angezeigten Erklärungen verdeckt werden.

Die ursprüngliche Vorlage der Dreiecksgitter liegt unter
`/home/alex/Dokumente/LaTeX/FiatstandardModul0.tex`. Übernommen wurden ihre
Gitterkonstruktion und geometrischen Grundelemente. Historische Ereigniskarten,
abweichende Schienenrichtungszahlen und überholte Abwicklungen wurden nicht als
geltende Regeln übernommen.
