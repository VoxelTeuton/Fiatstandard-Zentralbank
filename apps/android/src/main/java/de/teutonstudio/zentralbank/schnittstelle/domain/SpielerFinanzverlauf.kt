package de.teutonstudio.zentralbank.schnittstelle.domain

import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.MarktAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.KontoId
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId

/** Ein aus dem autoritativen Ereignisverlauf abgeleiteter Punkt der Finanzdiagramme. */
data class SpielerFinanzstand(
    val runde: Int,
    val geld: Map<SpielerId, Geld>,
    val marktwert: Map<SpielerId, Geld>,
    val schulden: Map<SpielerId, Geld>,
    val bankschulden: Map<SpielerId, Geld>,
    val auslandskonto: Geld,
    val bankkonto: Geld,
)

fun List<SpielZustand>.zuSpielerFinanzverlauf(): List<SpielerFinanzstand> = map { zustand ->
    val schuldenJeSpieler = zustand.spieler.associate { spieler ->
        spieler.id to zustand.offeneGesamtschuld(spieler.id)
    }
    val bankschuldenJeSpieler = zustand.spieler.associate { spieler ->
        spieler.id to zustand.offeneGesamtschuld(spieler.id, nurBank = true)
    }
    SpielerFinanzstand(
        runde = zustand.rundenzähler,
        geld = zustand.spieler.associate { it.id to it.geldkonto },
        marktwert = zustand.spieler.associate {
            it.id to MarktAuswertung.spielerMarktwert(zustand, it.id)
        },
        schulden = schuldenJeSpieler,
        bankschulden = bankschuldenJeSpieler,
        auslandskonto = zustand.auslandskonto,
        bankkonto = zustand.bankkonto,
    )
}

private fun SpielZustand.offeneGesamtschuld(
    spieler: SpielerId,
    nurBank: Boolean = false,
): Geld = anleihen.values
    .asSequence()
    .filter { it.emittent == spieler }
    .filter { anleihe ->
        !nurBank || AnleihenAuswertung.besitzer(this, anleihe.id) == KontoId.Bank
    }
    .fold(Geld.NULL) { summe, anleihe ->
        val offeneZinszahlungen =
            (anleihe.laufzeitRunden - anleihe.geleisteteZinszahlungen).coerceAtLeast(0)
        summe + anleihe.nennwert + AnleihenAuswertung.zinszahlung(anleihe) * offeneZinszahlungen
    }

/** Diagramme arbeiten in Mark und verwenden Double nur als Darstellungsformat. */
fun Geld.zuDiagrammMark(): Double = centWert.toDouble() / Geld.CENT_PRO_MARK.toDouble()
