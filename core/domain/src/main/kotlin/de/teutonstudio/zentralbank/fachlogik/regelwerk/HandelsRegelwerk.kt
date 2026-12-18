package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.AussenhandelsBilanz
import de.teutonstudio.zentralbank.fachlogik.modell.Aussenhandelsbeleg
import de.teutonstudio.zentralbank.fachlogik.modell.KontoId
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.auswertung.AussenhandelsAuswertung

internal object HandelsRegelwerk {
    fun ressourcenUebertragen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.RessourcenUebertragen,
    ): SpielZustand {
        require(ereignis.von != ereignis.an) { "Absender und Empfänger müssen verschieden sein." }
        require(ereignis.rohstoffe.values.all { it >= 0 }) {
            "Übertragene Rohstoffmengen dürfen nicht negativ sein."
        }
        require(ereignis.geld >= Geld.NULL) { "Der übertragene Geldbetrag darf nicht negativ sein." }
        require(ereignis.rohstoffe.values.any { it > 0 } || ereignis.geld > Geld.NULL) {
            "Eine Ressourcenübertragung darf nicht leer sein."
        }
        require(zustand.konflikte.any { konflikt ->
            val seiteVon = konflikt.seiteVon(ereignis.von)
            seiteVon != null && seiteVon == konflikt.seiteVon(ereignis.an)
        }) {
            "Direkte Ressourcenübertragung ist nur innerhalb einer Kriegsallianz erlaubt."
        }
        var neu = zustand
        if (ereignis.rohstoffe.isNotEmpty()) {
            neu = RohstoffRegelwerk.rohstoffeBuchen(neu, ereignis.von, ereignis.rohstoffe, -1)
            neu = RohstoffRegelwerk.rohstoffeBuchen(neu, ereignis.an, ereignis.rohstoffe, 1)
        }
        if (ereignis.geld > Geld.NULL) {
            neu = FinanzRegelwerk.geldUebertragen(
                neu,
                KontoId.Spieler(ereignis.von),
                KontoId.Spieler(ereignis.an),
                ereignis.geld,
            )
        }
        return neu
    }

    fun rohstoffHandeln(
        zustand: SpielZustand,
        ereignis: SpielEreignis.RohstoffHandel,
    ): SpielZustand {
        require(ereignis.menge > 0) { "Rohstoffhandelsmenge muss positiv sein." }
        require(ereignis.preis > Geld.NULL) { "Rohstoffhandelspreis muss positiv sein." }

        val nachAbgabe = RohstoffRegelwerk.rohstoffeBuchen(
            zustand = zustand,
            spieler = ereignis.verkaeufer,
            mengen = mapOf(ereignis.rohstoff to ereignis.menge),
            faktor = -1,
        )
        val nachUebergabe = RohstoffRegelwerk.rohstoffeBuchen(
            zustand = nachAbgabe,
            spieler = ereignis.kaeufer,
            mengen = mapOf(ereignis.rohstoff to ereignis.menge),
            faktor = 1,
        )
        return FinanzRegelwerk.geldUebertragen(
            zustand = nachUebergabe,
            von = KontoId.Spieler(ereignis.kaeufer),
            an = KontoId.Spieler(ereignis.verkaeufer),
            betrag = ereignis.preis,
        ).marktpreisBeobachten(ereignis.rohstoff, ereignis.preis, ereignis.menge)
    }

    fun mitAuslandHandeln(
        zustand: SpielZustand,
        ereignis: SpielEreignis.AuslandsHandel,
    ): SpielZustand {
        require(ereignis.menge > 0) { "Außenhandelsmenge muss positiv sein." }
        require(ereignis.preis > Geld.NULL) { "Außenhandelspreis muss positiv sein." }
        requireNotNull(zustand.karte) { "Außenhandel benötigt eine Spielkarte." }
        val autoritativerPreis = AussenhandelsAuswertung.gesamtpreis(
            zustand,
            ereignis.spieler,
            ereignis.rohstoff,
            ereignis.menge,
            ereignis.art,
            ereignis.mengenpreis,
        )
        require(ereignis.preis == autoritativerPreis) {
            "Der Außenhandelspreis ist veraltet oder wurde nicht vom Host berechnet."
        }
        val mengen = mapOf(ereignis.rohstoff to ereignis.menge)
        return when (ereignis.art) {
            AussenhandelsArt.IMPORT -> {
                val nachZahlung = FinanzRegelwerk.geldUebertragen(
                    zustand,
                    KontoId.Spieler(ereignis.spieler),
                    KontoId.Ausland,
                    ereignis.preis,
                )
                RohstoffRegelwerk.rohstoffeBuchen(
                    nachZahlung,
                    ereignis.spieler,
                    mengen,
                    faktor = 1,
                )
            }
            AussenhandelsArt.EXPORT -> {
                val nachAbgabe = RohstoffRegelwerk.rohstoffeBuchen(
                    zustand,
                    ereignis.spieler,
                    mengen,
                    faktor = -1,
                )
                FinanzRegelwerk.geldUebertragen(
                    nachAbgabe,
                    KontoId.Ausland,
                    KontoId.Spieler(ereignis.spieler),
                    ereignis.preis,
                )
            }
        }.marktpreisBeobachten(ereignis.rohstoff, ereignis.preis, ereignis.menge)
            .aussenhandelBeobachten(ereignis)
    }

    internal fun SpielZustand.marktpreisBeobachten(
        rohstoff: Rohstoff,
        gesamtpreis: Geld,
        menge: Int,
    ): SpielZustand {
        handelsumsaetze?.let { bisher ->
            val alt = bisher[rohstoff]
            val umsatz = de.teutonstudio.zentralbank.fachlogik.modell.Handelsumsatz(
                (alt?.betrag ?: Geld.NULL) + gesamtpreis, Math.addExact(alt?.menge ?: 0L, menge.toLong()))
            return copy(
                marktpreise = if (marktpreise.getOrDefault(rohstoff, Geld.NULL) <= Geld.NULL && umsatz.stueckpreis > Geld.NULL)
                    marktpreise + (rohstoff to umsatz.stueckpreis) else marktpreise,
                handelsumsaetze = bisher + (rohstoff to umsatz),
            )
        }
        val einzelpreis = Geld.cent(gesamtpreis.centWert / menge.toBigInteger())
        if (einzelpreis <= Geld.NULL) return this
        return copy(
            marktpreise = if (marktpreise.getOrDefault(rohstoff, Geld.NULL) <= Geld.NULL) {
                marktpreise + (rohstoff to einzelpreis)
            } else marktpreise,
            marktpreisBeobachtungen = marktpreisBeobachtungen +
                (rohstoff to (marktpreisBeobachtungen[rohstoff].orEmpty() + einzelpreis)),
        )
    }

    private fun SpielZustand.aussenhandelBeobachten(handel: SpielEreignis.AuslandsHandel): SpielZustand {
        val (spieler, rohstoff, menge, preis, art) = handel
        val vorher = aussenhandelsHistorie.lastOrNull { it.runde == rundenzähler }
            ?: aussenhandelsHistorie.lastOrNull()?.let {
                it.copy(runde = rundenzähler)
            }
            ?: AussenhandelsBilanz(rundenzähler)
        val geldDifferenz = if (art == AussenhandelsArt.EXPORT) preis else -preis
        val mengenDifferenz = if (art == AussenhandelsArt.EXPORT) menge else -menge
        val importe = vorher.importausgaben ?: emptyMap<Rohstoff, Geld>().takeIf { vorher.geldNachRohstoff.isEmpty() }
        val aktualisiert = vorher.copy(
            importausgaben = if (importe == null || art != AussenhandelsArt.IMPORT) importe
                else importe + (rohstoff to (importe.getOrDefault(rohstoff, Geld.NULL) + preis)),
            geldNachRohstoff = vorher.geldNachRohstoff + (
                rohstoff to (vorher.geldNachRohstoff.getOrDefault(rohstoff, Geld.NULL) + geldDifferenz)
            ),
            mengeNachRohstoff = vorher.mengeNachRohstoff + (
                rohstoff to (vorher.mengeNachRohstoff.getOrDefault(rohstoff, 0) + mengenDifferenz)
            ),
        )
        return copy(
            zugHandel = if (!handel.mengenpreis) zugHandel else {
                val alt = AussenhandelsAuswertung.mengen(this, spieler)
                val n = Math.addExact(AussenhandelsAuswertung.bisher(alt, rohstoff, art), menge.toLong())
                val neu = when (art) {
                    AussenhandelsArt.IMPORT -> alt.copy(importe = alt.importe + (rohstoff to n))
                    AussenhandelsArt.EXPORT -> alt.copy(exporte = alt.exporte + (rohstoff to n))
                }
                zugHandel + (spieler to neu)
            },
            aussenhandelsbelege = aussenhandelsbelege + Aussenhandelsbeleg(
                rundenzähler, zugStatus?.zugId, spieler, art, rohstoff, menge, preis),
            aussenhandelsHistorie = aussenhandelsHistorie
                .filterNot { it.runde == rundenzähler } + aktualisiert,
        )
    }
}
