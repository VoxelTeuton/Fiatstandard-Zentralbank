package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.Handelsmengen
import java.math.BigInteger

object AussenhandelsAuswertung {
    fun hafenpunkte(zustand: SpielZustand, spieler: SpielerId): Int {
        zustand.entwurf?.takeIf { it.spieler == spieler }?.let { return it.hafenpunkte(zustand) }
        val karte = zustand.karteMitHandelswegen() ?: return 0
        return KartenAuswertung.aussenhandelsHafenpunkte(karte, spieler, zustand.konflikte)
    }

    fun mengen(zustand: SpielZustand, spieler: SpielerId) =
        zustand.zugHandel[spieler] ?: Handelsmengen()

    fun gesamtpreis(
        zustand: SpielZustand,
        spieler: SpielerId,
        rohstoff: Rohstoff,
        menge: Int,
        art: AussenhandelsArt,
        mengenpreis: Boolean = true,
    ): Geld {
        require(menge > 0) { "Außenhandelsmenge muss positiv sein." }
        val hafenpunkte = hafenpunkte(zustand, spieler)
        require(hafenpunkte > 0) {
            "Für den Außenhandel braucht dieser Bereich einen freien, versorgten Hafen mit Zugang zum offenen Meer."
        }
        val marktpreis = zustand.marktpreise[rohstoff]?.takeIf { it > Geld.NULL }
            ?: error("${rohstoff.name} wurde noch nicht gehandelt und besitzt keinen Marktpreis.")
        if (!mengenpreis) return gesamtpreis(marktpreis, menge, hafenpunkte, art, progressiv = false)
        return gesamtpreis(marktpreis, menge, hafenpunkte, art, bisher(mengen(zustand, spieler), rohstoff, art))
    }

    fun bisher(mengen: Handelsmengen, ware: Rohstoff, art: AussenhandelsArt): Long {
        val zaehler = if (art == AussenhandelsArt.IMPORT) mengen.importe else mengen.exporte
        return zaehler.getOrDefault(ware, 0L)
    }

    fun gesamtpreis(
        marktpreis: Geld,
        menge: Int,
        hafenpunkte: Int,
        art: AussenhandelsArt,
        bisher: Long = 0,
        progressiv: Boolean = true,
    ): Geld {
        require(marktpreis > Geld.NULL) { "Marktpreis muss positiv sein." }
        require(menge > 0) { "Außenhandelsmenge muss positiv sein." }
        require(hafenpunkte > 0) { "Außenhandel benötigt mindestens einen Hafenpunkt." }
        require(bisher >= 0)
        // Die erste Einheit behält den Hafentarif. Der durchschnittliche Auf-/Abschlag
        // steigt von 30 % auf höchstens 60 % je Hafenpunkt. Erst die kumulierten
        // Centbeträge runden und dann subtrahieren, damit Teilgeschäfte gleich viel kosten.
        fun kumuliert(n: BigInteger): BigInteger {
            val basis = marktpreis.centWert * n
            val faktor = if (progressiv) n + 9.toBigInteger() else BigInteger.ONE
            val zusatz = if (progressiv) n - BigInteger.ONE else BigInteger.ZERO
            val nenner = (100L * hafenpunkte).toBigInteger() * faktor
            val differenz = (basis * 30.toBigInteger() * (faktor + zusatz) + nenner - BigInteger.ONE) / nenner
            return if (art == AussenhandelsArt.IMPORT) basis + differenz else basis - differenz
        }
        val start = bisher.toBigInteger()
        return Geld.cent(kumuliert(start + menge.toBigInteger()) - kumuliert(start))
    }
}
