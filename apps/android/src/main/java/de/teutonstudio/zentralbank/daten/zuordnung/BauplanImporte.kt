package de.teutonstudio.zentralbank.daten.zuordnung

import de.teutonstudio.zentralbank.fachlogik.auswertung.AussenhandelsAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand

/** Derselbe Importbeleg für die Preisanzeige und die atomare Übernahme in die Phase. */
internal fun bauimporte(stand: SpielZustand, fehlende: Map<Rohstoff, Int>): List<SpielEreignis.AuslandsHandel> {
    if (fehlende.isEmpty()) return emptyList()
    val spieler = requireNotNull(stand.aktiverSpieler)
    return fehlende.entries.sortedBy { it.key.ordinal }.map { (art, menge) ->
        val preis = AussenhandelsAuswertung.gesamtpreis(stand, spieler, art, menge, AussenhandelsArt.IMPORT)
        SpielEreignis.AuslandsHandel(spieler, art, menge, preis, AussenhandelsArt.IMPORT, mengenpreis = true)
    }
}
