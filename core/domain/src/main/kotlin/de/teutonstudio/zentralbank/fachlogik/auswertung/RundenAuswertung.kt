package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.Basispunkte
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.Rundenwerte
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import kotlin.math.abs

object RundenAuswertung {
    fun naechsteRundenwerte(zustand: SpielZustand): Rundenwerte {
        val neuePreise = Rohstoff.entries.mapNotNull { rohstoff ->
            val beobachtungen = zustand.marktpreisBeobachtungen[rohstoff].orEmpty().filter { it > Geld.NULL }
            val preis = if (beobachtungen.isEmpty()) {
                zustand.marktpreise[rohstoff]
            } else {
                Geld.cent(
                    beobachtungen.fold(java.math.BigInteger.ZERO) { summe, geld ->
                        summe + geld.centWert
                    } / beobachtungen.size.toBigInteger(),
                )
            }
            preis?.takeIf { it > Geld.NULL }?.let { rohstoff to it }
        }.toMap()
        val inflation = warenkorbInflation(zustand, neuePreise)
        val leitzinsAenderung = inflation?.let { preisinflation ->
            val abweichung = preisinflation.wert - zustand.geldpolitik.inflationsziel.wert
            val faktor = when {
                abs(abweichung) < zustand.geldpolitik.normaleAbweichung.wert -> 0
                abs(abweichung) < zustand.geldpolitik.starkeAbweichung.wert ->
                    if (abweichung < 0) -1 else 1
                else -> if (abweichung < 0) -2 else 2
            }
            zustand.geldpolitik.leitzinsSchritt.wert * faktor
        } ?: 0
        return Rundenwerte(
            runde = zustand.rundenzähler,
            marktpreise = neuePreise,
            leitzins = Basispunkte((zustand.leitzins.wert + leitzinsAenderung).coerceAtLeast(0)),
            preisinflation = inflation,
        )
    }

    private fun warenkorbInflation(
        zustand: SpielZustand,
        neuePreise: Map<Rohstoff, Geld>,
    ): Basispunkte? {
        if (zustand.rundenzähler <= 1) return null
        val korb = zustand.inflationsWarenkorb
        val bepreist = korb.keys.all { rohstoff ->
            zustand.rundenStartMarktpreise.getOrDefault(rohstoff, Geld.NULL) > Geld.NULL &&
                neuePreise.getOrDefault(rohstoff, Geld.NULL) > Geld.NULL
        }
        if (!bepreist) return null
        val vorher = warenkorbPreis(korb, zustand.rundenStartMarktpreise)
        if (vorher.istNull()) return null
        val nachher = warenkorbPreis(korb, neuePreise)
        val basispunkte = (nachher.centWert - vorher.centWert) * 10_000L.toBigInteger() /
            vorher.centWert
        return Basispunkte(
            basispunkte.coerceIn(
                Int.MIN_VALUE.toBigInteger(),
                Int.MAX_VALUE.toBigInteger(),
            ).toInt(),
        )
    }

    private fun warenkorbPreis(
        warenkorb: Map<Rohstoff, Int>,
        preise: Map<Rohstoff, Geld>,
    ): Geld = warenkorb.entries.fold(Geld.NULL) { summe, (rohstoff, menge) ->
        summe + (preise[rohstoff] ?: Geld.NULL) * menge
    }
}
