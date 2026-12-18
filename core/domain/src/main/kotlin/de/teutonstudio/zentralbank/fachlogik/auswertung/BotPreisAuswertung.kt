package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.*
import java.math.BigInteger

/** Private Preisvorstellungen verändern niemals die öffentlichen Marktpreise. */
object BotPreisAuswertung {
    private data class Bruch(val zaehler: BigInteger, val nenner: BigInteger) : Comparable<Bruch> {
        operator fun plus(b: Bruch) = Bruch(zaehler * b.nenner + b.zaehler * nenner, nenner * b.nenner)
        fun mal(n: Int) = Bruch(zaehler * n.toBigInteger(), nenner)
        fun durch(n: Int) = Bruch(zaehler, nenner * n.toBigInteger())
        override fun compareTo(other: Bruch) = (zaehler * other.nenner).compareTo(other.zaehler * nenner)
        fun geld(): Geld = Geld.cent((zaehler * BigInteger.TWO + nenner) / (nenner * BigInteger.TWO))
    }

    fun geeigneteFelder(karte: Spielkarte, rohstoff: Rohstoff): Int = karte.gelaendefelder.count { feld ->
        val teich = karte.istTeichfeld(feld.position)
        when (rohstoff) {
            Rohstoff.NAHRUNG -> !karte.nahrungskette && (teich || feld.gelaende == GelaendeTyp.EBENE)
            Rohstoff.FLEISCH, Rohstoff.WOLLE, Rohstoff.GETREIDE -> karte.nahrungskette && !teich && feld.gelaende == GelaendeTyp.EBENE
            Rohstoff.STAMM -> !teich && feld.gelaende == GelaendeTyp.WALD
            Rohstoff.ROHOEL -> !teich && karte.hatVorkommenFuerAbbau(feld.position, VorkommensArt.ROHOEL)
            Rohstoff.EISEN -> !teich && karte.hatVorkommenFuerAbbau(feld.position, VorkommensArt.EISENERZ)
            Rohstoff.KOHLE -> !teich && karte.hatVorkommenFuerAbbau(feld.position, VorkommensArt.KOHLE)
            Rohstoff.LEHM -> !teich && karte.hatVorkommenFuerAbbau(feld.position, VorkommensArt.LEHM)
            else -> false
        }
    }

    fun fairerGesamtpreis(zustand: SpielZustand, spieler: SpielerId, rohstoff: Rohstoff, menge: Int): Geld? {
        if(menge<=0) return null
        return gesamtwert(zustand,zustand.spieler.single { it.id==spieler }.geldkonto,rohstoff,menge)
    }

    /** Gemeinsame Recheneinheit für reinen Warentausch; bucht und erzeugt kein Geld. */
    fun tauschGesamtwert(zustand: SpielZustand, rohstoff: Rohstoff, menge: Int): Geld? =
        gesamtwert(zustand,Geld.mark(100),rohstoff,menge)

    private fun gesamtwert(zustand: SpielZustand, geld: Geld, rohstoff: Rohstoff, menge: Int): Geld? {
        if (menge <= 0) return null
        fun preis(r: Rohstoff): Bruch? {
            zustand.marktpreise[r]?.takeIf { it > Geld.NULL }?.let { return Bruch(it.centWert, BigInteger.ONE) }
            if (geld <= Geld.NULL) return null
            val anzahl = zustand.karte?.let { geeigneteFelder(it, r) } ?: 0
            if (anzahl > 0) return Bruch(geld.centWert, anzahl.toBigInteger())
            return BauteilTyp.entries.filter { it.produktionsArt == ProduktionsArt.VERARBEITUNG && r in it.ertrag }
                .flatMap { it.rezepte }
                .mapNotNull { rezept ->
                    val kosten = rezept.verbrauch.map { (input, q) -> preis(input)?.mal(q) ?: return@mapNotNull null }
                        .fold(Bruch(BigInteger.ZERO, BigInteger.ONE)) { a, b -> a + b }
                    kosten.durch(rezept.ertrag.values.sum())
                }.minOrNull()
        }
        // Im Inland gilt derselbe Centpreis für jede Einheit, auch bei Teilgeschäften.
        // Die Einsatzstoffe eines Rezepts bleiben bis zum fertigen Stück ungerundet.
        val stueckpreis = preis(rohstoff)?.geld() ?: return null
        return maxOf(Geld.cent(1), stueckpreis) * menge
    }
}
