package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.MarktAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*

/** Nur die Aufschlüsselung des Gebots. In den Vertrag kommt der feste Gesamtzins. */
data class BotAnleihezins(
    val leitzins: Basispunkte,
    val laufzeit: Basispunkte,
    val betrag: Basispunkte,
    val bonitaet: Basispunkte,
) {
    val gesamt: Long get() = leitzins.wert.toLong() + laufzeit.wert + betrag.wert + bonitaet.wert
}

internal class EmittentenBonitaet(stand: SpielZustand, emittent: SpielerId) {
    private val frei = stand.frei(emittent).geld
    private val deckung = MarktAuswertung.spielerMarktwert(stand, emittent) + maxOf(frei, Geld.NULL)
    // Vorgemerkte Zahlungen fehlen im verfügbaren Geld bereits. Nur die Restschuld
    // und eine eventuell noch zu finanzierende Deckungslücke berücksichtigen.
    private val schulden = run {
        val offen = stand.anleihen.values.filter { it.emittent == emittent }
            .fold(Geld.NULL) { summe, a -> summe + AnleihenAuswertung.offeneForderung(a) }
        val vorgemerkt = stand.entwurf?.takeIf { it.spieler == emittent }?.vorgemerkt ?: Geld.NULL
        maxOf(Geld.NULL, offen - vorgemerkt) + maxOf(Geld.NULL, -frei)
    }
    private val seitSchuldenstrich = stand.schuldenstriche.asSequence()
        .filter { it.spieler == emittent && it.runde <= stand.rundenzähler }
        .maxOfOrNull { it.runde }?.let { stand.rundenzähler - it } ?: 10

    /** Die Brüche bleiben auch bei sehr hohen Centbeträgen exakt. Erst die
     * Aufschläge werden auf ganze Basispunkte gerundet. */
    private fun anteil(betrag: Geld, gesamt: Geld, maximum: Int): Int {
        if (betrag.istNull()) return 0
        return ((betrag * maximum + gesamt.geteiltDurch(2)).centWert / gesamt.centWert).intValueExact()
    }

    fun zins(leitzins: Basispunkte, profil: BotProfil, nominal: Geld, budget: Geld, runden: Int): BotAnleihezins {
        // Basispunkte pro Prozentpunkt Risiko. Vorsichtige Käufer verlangen
        // für dieselbe Bindung ihrer Mittel eine höhere Verzinsung.
        val faktor = when (profil) {
            BotProfil.VORSICHTIG -> 120
            BotProfil.WIRTSCHAFTSORIENTIERT -> 100
            BotProfil.AGGRESSIV -> 80
        }
        // Die Laufzeitprämie erreicht bei neun Zinsrunden die Hälfte ihres Maximums.
        val dauer = runden.toLong() + 9
        val laufzeit = ((2L * faktor * runden + dauer / 2) / dauer).toInt()
        val betrag = anteil(nominal, deckung + nominal, 2 * faktor) + anteil(nominal, budget, faktor / 2)
        val verschuldung = anteil(schulden, deckung + schulden, 5 * faktor)
        val ausfall = (10 - seitSchuldenstrich).coerceAtLeast(0) * faktor / 5
        return BotAnleihezins(Basispunkte(leitzins.wert.coerceAtLeast(0)), Basispunkte(laufzeit),
            Basispunkte(betrag), Basispunkte(verschuldung + ausfall))
    }
}
