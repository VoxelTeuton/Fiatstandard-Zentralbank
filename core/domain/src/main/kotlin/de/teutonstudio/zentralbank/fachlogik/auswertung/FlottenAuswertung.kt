package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.*

/** Eine Routen-ID bezeichnet im neuen Profil den dafür eingesetzten Frachter. */
object FlottenAuswertung {
    fun angeschlosseneHaefen(zustand: SpielZustand, spieler: SpielerId): Set<KartenEcke> {
        val karte = zustand.karteMitHandelswegen() ?: return emptySet()
        val wege = KartenAuswertung.verwaltungswege(karte, spieler, zustand.konflikte)
        return wege.keys.filterTo(linkedSetOf()) {
            karte.belegung.eckenNachPosition.getValue(it).typ.frachterLiegeplaetze > 0
        }
    }

    fun freieFrachter(zustand: SpielZustand, spieler: SpielerId): List<Frachter> {
        if (zustand.flotte.isEmpty()) return emptyList()
        val erreichbar = angeschlosseneHaefen(zustand, spieler)
        val belegt = zustand.karte?.belegung?.seewege.orEmpty().mapTo(hashSetOf()) { it.id }
        zustand.oelauftraege.mapTo(belegt) { it.schiff }
        zustand.zugStatus?.prozug?.oelabholungen.orEmpty().mapTo(belegt) { it.auftrag.schiff }
        return zustand.flotte.filter { it.besitzer == spieler && it.id !in belegt && it.heimathafen in erreichbar }
    }
}
