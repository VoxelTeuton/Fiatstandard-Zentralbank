package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.modell.*

/**
 * Alte Spielstände speichern die Endpunkte. Ein Umweg erhält die Verbindung samt ID und Richtung.
 * Nur nicht mehr erreichbare Verbindungen werden gelöst. Die Flotte bleibt am Heimathafen erhalten.
 */
fun SpielZustand.mitAktuellenSeewegen(): SpielZustand =
    LagerRegelwerk.netzAbgleichen(this, aktualisiereFrachtrouten())

// Bei einem Ereignis gleicht das SpielRegelwerk das Lagernetz selbst ab.
internal fun SpielZustand.aktualisiereFrachtrouten(): SpielZustand {
    val alt = karte ?: return this
    if (!alt.historischeWasserwege) return pruefeOelfahrten(alt, emptySet())
    val geloest = alt.belegung.seewege.filter { alt.wasserweg(it.hafenA, it.hafenB, historisch = false) == null }
    val neu = alt.copy(historischeWasserwege = false,
        belegung = alt.belegung.copy(seewege = alt.belegung.seewege - geloest.toSet()))
    val ids = geloest.mapTo(hashSetOf()) { it.id }
    // Vor mk3 wurden Schiff und Verbindung als ein gemeinsames Bauteil gezählt.
    val besetzung = if (mk3 || geloest.isEmpty()) spieler else spieler.map { konto ->
        val anzahl = geloest.count { it.besitzer == konto.id }
        val typ = BauteilTyp.FRACHTSCHIFF
        val rest = konto.bauteile.getOrDefault(typ, 0) - anzahl
        if (anzahl == 0) konto else konto.copy(bauteile =
            if (rest <= 0) konto.bauteile - typ else konto.bauteile + (typ to rest))
    }
    return copy(karte = neu, spieler = besetzung).pruefeOelfahrten(neu, ids)
}

private fun SpielZustand.pruefeOelfahrten(karte: Spielkarte, geloest: Set<String>): SpielZustand {
    val zug = zugStatus
    val unterwegs = zug?.prozug?.oelabholungen.orEmpty()
    if (oelauftraege.isEmpty() && unterwegs.isEmpty()) return this
    val gruppen = if (bankUndOffshoreRegelnAktiv) bohrinseln.bohrinselgruppen() else emptyMap()
    val auftraege = oelauftraege.filter { auftrag ->
        val gruppe = gruppen[auftrag.insel] ?: listOf(auftrag.insel)
        auftrag.schiff !in geloest && gruppe.any { OffshoreRegelwerk.wasserweg(karte, auftrag.hafen, it) != null }
    }
    // Der Prozug hat die Ladung bereits gutgeschrieben. Nur Fahrt und Reservierung ändern.
    val abholungen = unterwegs.mapNotNull { fahrt ->
        val auftrag = fahrt.auftrag
        if (auftrag.schiff in geloest) return@mapNotNull null
        val weg = OffshoreRegelwerk.wasserweg(karte, auftrag.hafen, auftrag.insel) ?: return@mapNotNull null
        if (weg == fahrt.wasserweg) fahrt else fahrt.copy(wasserweg = weg)
    }
    val status = if (zug == null || abholungen == unterwegs) zug
        else zug.copy(prozug = zug.prozug.copy(oelabholungen = abholungen))
    if (status === zug && auftraege.size == oelauftraege.size) return this
    return copy(oelauftraege = auftraege, zugStatus = status)
}
