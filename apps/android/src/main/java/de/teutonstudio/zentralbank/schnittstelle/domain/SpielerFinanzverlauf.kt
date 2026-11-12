package de.teutonstudio.zentralbank.schnittstelle.domain

import de.teutonstudio.zentralbank.daten.zuordnung.zuGeld
import de.teutonstudio.zentralbank.datenbank.Spiel
import de.teutonstudio.zentralbank.datenbank.Zahlungsmittel
import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.MarktAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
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
    val schuldenJeSpieler = zustand.spieler.associate { it.id to Geld.NULL }.toMutableMap()
    val bankschuldenJeSpieler = schuldenJeSpieler.toMutableMap()
    // Ein Durchlauf statt einer Besitzersuche in allen Anleihenlisten je Anleihe.
    val bankAnleihen = zustand.bankAnleihen.toHashSet()
    for (anleihe in zustand.anleihen.values) {
        if (anleihe.emittent !in schuldenJeSpieler) continue
        val offeneZinszahlungen =
            (anleihe.laufzeitRunden - anleihe.geleisteteZinszahlungen).coerceAtLeast(0)
        val schuld = anleihe.nennwert + AnleihenAuswertung.zinszahlung(anleihe) * offeneZinszahlungen
        schuldenJeSpieler[anleihe.emittent] = schuldenJeSpieler.getValue(anleihe.emittent) + schuld
        if (anleihe.id in bankAnleihen) {
            bankschuldenJeSpieler[anleihe.emittent] = bankschuldenJeSpieler.getValue(anleihe.emittent) + schuld
        }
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

/**
 * Test- und alte Tabellenspiele besitzen keinen fachlichen Ereignisverlauf, obwohl ihre
 * Wirtschaftstabellen mehrere Runden enthalten. Nur in diesem Fall werden die bereits
 * geladenen Darstellungsdaten verwendet; reguläre mk2-Partien bleiben ereignisbasiert.
 */
fun List<SpielZustand>.zuSpielerFinanzverlaufMitLegacyFallback(
    spiel: Spiel,
): List<SpielerFinanzstand> {
    val fachverlauf = zuSpielerFinanzverlauf()
    if (fachverlauf.size > 1 || spiel.aktuelleRunde <= 1) return fachverlauf

    val saldo = spiel.spielerSaldo
    val marktwerte = spiel.spielerMarktwert
    val schulden = spiel.spielerKombinierteSchuldenMitProjektion
    val bankschulden = spiel.spielerKombinierteBankschuldenMitProjektion
    val spielerBarvermoegenJeRunde = spiel.spielerBarvermögen
    val globalesBarvermoegenJeRunde = spiel.globalesBarvermögen
    val bankkontoJeRunde = spiel.bankZinsgewinneMitProjektion
    val rundenAnzahl = maxOf(spiel.aktuelleRunde, schulden.size)
    val spielerIds = spiel.spielerListe.associateWith { SpielerId(it.name) }

    fun <T> List<T>.wertOderLetzter(index: Int): T? =
        getOrNull(index) ?: lastOrNull()

    fun Map<de.teutonstudio.zentralbank.datenbank.Spieler, Zahlungsmittel>?.zuGeldMap() =
        spielerIds.mapValues { (spieler, _) ->
            this?.get(spieler)?.zuGeld() ?: Geld.NULL
        }.mapKeys { (spieler, _) -> spielerIds.getValue(spieler) }

    return List(rundenAnzahl) { runde ->
        val spielerBarvermoegen = spielerBarvermoegenJeRunde.wertOderLetzter(runde)
            ?: Zahlungsmittel()
        val globalesBarvermoegen = globalesBarvermoegenJeRunde.wertOderLetzter(runde)
            ?: spielerBarvermoegen
        SpielerFinanzstand(
            runde = runde,
            geld = saldo.wertOderLetzter(runde).zuGeldMap(),
            marktwert = marktwerte.wertOderLetzter(runde).zuGeldMap(),
            schulden = schulden.wertOderLetzter(runde).zuGeldMap(),
            bankschulden = bankschulden.wertOderLetzter(runde).zuGeldMap(),
            auslandskonto = (globalesBarvermoegen - spielerBarvermoegen).zuGeld(),
            bankkonto = (bankkontoJeRunde.wertOderLetzter(runde)
                ?: Zahlungsmittel()).zuGeld(),
        )
    }
}

/** Das Geld-Diagramm benötigt weder Sachwertsuche auf der Karte noch Schuldprojektionen. */
fun List<SpielZustand>.zuSpielerGeldverlaufMitLegacyFallback(spiel: Spiel): List<Map<SpielerId, Geld>> {
    if (size > 1 || spiel.aktuelleRunde <= 1) {
        return map { zustand -> zustand.spieler.associate { it.id to it.geldkonto } }
    }
    val saldo = spiel.spielerSaldo
    val anzahl = maxOf(spiel.aktuelleRunde, spiel.letzteSchuldenProjektionsrunde + 1)
    val ids = spiel.spielerListe.associateWith { SpielerId(it.name) }
    return List(anzahl) { runde ->
        val werte = saldo.getOrNull(runde) ?: saldo.lastOrNull()
        ids.entries.associate { (spieler, id) -> id to (werte?.get(spieler)?.zuGeld() ?: Geld.NULL) }
    }
}

/** Diagramme arbeiten in Mark und verwenden Double nur als Darstellungsformat. */
fun Geld.zuDiagrammMark(): Double = centWert.toDouble() / Geld.CENT_PRO_MARK.toDouble()
