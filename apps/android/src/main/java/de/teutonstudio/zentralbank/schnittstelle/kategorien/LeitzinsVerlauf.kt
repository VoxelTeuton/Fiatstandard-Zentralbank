package de.teutonstudio.zentralbank.schnittstelle.kategorien

import de.teutonstudio.zentralbank.datenbank.Runde

/** Historische Werte nach Runden-ID; fehlende Runden verwenden den aktuellen Zins. */
internal class LeitzinsVerlauf(runden: List<Runde>, private val aktuellerZins: Float) {
    private val zinsen = buildMap {
        // Wie List.find gewinnt bei mehrfach vorhandener ID der erste Eintrag.
        runden.forEach { runde -> if (runde.index !in this) put(runde.index, runde.leitzinssatz) }
    }

    operator fun get(runde: Int): Float = zinsen[runde] ?: aktuellerZins
}
