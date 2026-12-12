package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import java.math.BigInteger

/** Autoritative mk2-Preisbildung für das Ausland. */
object AussenhandelsAuswertung {
    fun gesamtpreis(
        zustand: SpielZustand,
        spieler: SpielerId,
        rohstoff: Rohstoff,
        menge: Int,
        art: AussenhandelsArt,
    ): Geld {
        require(menge > 0) { "Außenhandelsmenge muss positiv sein." }
        val karte = requireNotNull(zustand.karteMitHandelswegen()) { "Außenhandel benötigt eine Spielkarte." }
        val hafenpunkte = KartenAuswertung.aussenhandelsHafenpunkte(
            karte,
            spieler,
            zustand.konflikte,
        )
        require(hafenpunkte > 0) {
            "Außenhandel benötigt einen intakten Hafen mit freiem Weg zum Hauptbahnhof."
        }
        val marktpreis = zustand.marktpreise[rohstoff]?.takeIf { it > Geld.NULL }
            ?: error("${rohstoff.name} wurde noch nicht gehandelt und besitzt keinen Marktpreis.")
        return gesamtpreis(marktpreis, menge, hafenpunkte, art)
    }

    fun gesamtpreis(
        marktpreis: Geld,
        menge: Int,
        hafenpunkte: Int,
        art: AussenhandelsArt,
    ): Geld {
        require(marktpreis > Geld.NULL) { "Marktpreis muss positiv sein." }
        require(menge > 0) { "Außenhandelsmenge muss positiv sein." }
        require(hafenpunkte > 0) { "Außenhandel benötigt mindestens einen Hafenpunkt." }
        val basis = marktpreis.centWert.multiply(BigInteger.valueOf(menge.toLong()))
        val nenner = BigInteger.valueOf(100L * hafenpunkte)
        val zaehler = when (art) {
            AussenhandelsArt.IMPORT -> BigInteger.valueOf(100L * hafenpunkte + 30L)
            AussenhandelsArt.EXPORT -> BigInteger.valueOf(100L * hafenpunkte - 30L)
        }
        val produkt = basis.multiply(zaehler)
        val (quotient, rest) = produkt.divideAndRemainder(nenner)
        val gerundet = if (art == AussenhandelsArt.IMPORT && rest.signum() != 0) {
            quotient + BigInteger.ONE
        } else {
            quotient
        }
        return Geld.cent(gerundet)
    }
}
