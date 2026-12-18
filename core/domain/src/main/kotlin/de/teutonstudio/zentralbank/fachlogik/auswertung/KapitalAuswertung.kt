package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.serialization.Serializable

@Serializable
data class Kapitalpunkt(
    val runde: Int,
    val marktwert: Geld,
    val geschaeftsbank: Geld,
    val mitspieler: Geld,
    val bankzinsen: Geld,
) {
    val anleihenwert: Geld get() = geschaeftsbank + mitspieler
}

@Serializable
data class Kapitalreihe(
    val id: SpielerId,
    val name: String,
    val farbe: SpielerFarbe?,
    val punkte: List<Kapitalpunkt>,
)

object KapitalAuswertung {
    /** Ein Stand je Runde. Die Vorschau ersetzt nur die offene Runde, Zinsen stammen immer aus dem Journal. */
    fun verlauf(
        runden: List<SpielZustand>, aktuell: SpielZustand, zinsen: Map<Int, Map<SpielerId, Geld>>,
    ): List<Kapitalreihe> {
        val reihen = aktuell.spieler.associate { it.id to mutableListOf<Kapitalpunkt>() }
        for (stand in runden.takeWhile { it.rundenzähler < aktuell.rundenzähler } + aktuell) {
            val anschluesse = MarktAuswertung.gemeinsameAnschluesse(stand)
            val bank = stand.bankAnleihen.toSet()
            val papiere = stand.anleihen.values.groupBy { it.emittent }
            for (spieler in stand.spieler) {
                val punkte = reihen[spieler.id] ?: continue
                var bankwert = Geld.NULL
                var privatwert = Geld.NULL
                for (papier in papiere[spieler.id].orEmpty()) {
                    if (papier.id in bank) bankwert += papier.nennwert else privatwert += papier.nennwert
                }
                punkte += Kapitalpunkt(stand.rundenzähler,
                    MarktAuswertung.spielerMarktwert(stand, spieler.id, anschluesse),
                    bankwert, privatwert, zinsen[stand.rundenzähler]?.get(spieler.id) ?: Geld.NULL)
            }
        }
        return aktuell.spieler.map { Kapitalreihe(it.id, it.name, it.farbe, reihen.getValue(it.id)) }
    }
}
