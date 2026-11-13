package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.modell.KriegsEinheitBelegung
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId

internal fun truppenBewegungsStart(einheiten: List<KriegsEinheitBelegung>, ids: List<String>, spieler: SpielerId?): KartenKante? {
    val auswahl = ids.toHashSet()
    var start: KartenKante? = null
    var anzahl = 0
    for (einheit in einheiten) {
        if (einheit.id !in auswahl) continue
        if (einheit.besitzer != spieler) return null
        if (start != null && start != einheit.position) return null
        start = einheit.position
        anzahl++
    }
    return start.takeIf { anzahl == ids.size }
}
