package de.teutonstudio.zentralbank.fachlogik.planung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*

/** Nur freie Bestände des jeweiligen Verkehrsnetzes nach Fixkosten verwenden.
 * Die erzeugten Zeilen werden wie manuelle Schritte geprüft und gebucht. */
fun PhasenPlan.automatischVerarbeiten(
    auswertung: PlanAuswertung, betriebe: Set<AutomatikBetrieb> = automatik,
): PhasenPlan {
    val verlauf = auswertung.verlauf ?: return this
    if (betriebe.isEmpty() || auswertung.konflikte.isNotEmpty()) return this
    val stand = auswertung.vorschau
    val reserviert = stand.reservierteWaren(spieler, Verkehrsnetz(stand, spieler))
    val neu = mutableListOf<PlanEintrag>()
    // Derselbe noch ungespeicherte Startplan muss beim nächsten WLAN-Aufruf
    // dieselben Zeilen-IDs haben. Manuell geänderte Läufe behalten ihre ID.
    val ids = eintraege.mapTo(mutableSetOf()) { it.id }
    var nummer = 0
    for (bereich in verlauf.bereiche) {
        val frei = bereich.ende.rohstoffe.plusMengen(reserviert[bereich.ort].orEmpty(), -1).toMutableMap()
        val grenzen = bereich.laufgrenzen.filter { AutomatikBetrieb(it.feld, it.typ) in betriebe }
        val rest = grenzen.associate { it.feld to it.maximum - it.benutzt }.toMutableMap()
        // Ein späterer Betrieb kann die Zutaten eines früheren liefern.
        // Jeder Durchgang verbraucht mindestens einen der begrenzten Läufe.
        do {
            val vorher = neu.size
            for (ort in grenzen) {
                for (rezept in ort.typ.rezepte) {
                    val moeglich = rezept.verbrauch.minOfOrNull { (ware, n) -> frei.getOrDefault(ware, 0) / n } ?: continue
                    val n = minOf(rest.getValue(ort.feld), moeglich)
                    if (n <= 0) continue
                    for ((ware, menge) in rezept.verbrauch) frei[ware] = frei.getValue(ware) - n * menge
                    for ((ware, menge) in rezept.ertrag) frei[ware] = frei.getOrDefault(ware, 0) + n * menge
                    rest[ort.feld] = rest.getValue(ort.feld) - n
                    repeat(n) {
                        var id: String
                        do { id = "auto-$zugId-${++nummer}" } while (!ids.add(id))
                        neu += PlanEintrag(id, SpielAktion.VerarbeitungAusfuehren(zugId, ort.feld, 1, rezept.zutat),
                            bereich = bereich.ort, automatisch = true)
                    }
                }
            }
        } while (neu.size > vorher)
    }
    return if (neu.isEmpty()) this else copy(eintraege = eintraege + neu)
}
