package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.*

/** Eine Routen-ID bezeichnet im neuen Profil den dafür eingesetzten Frachter. */
object FlottenAuswertung {
    /** Ein unbeschäftigter Frachter belegt noch keinen Liegeplatz. */
    fun freieLiegeplaetze(zustand: SpielZustand, hafen: EckBelegung): Int {
        val seewege = zustand.karte?.belegung?.seewege.orEmpty().count {
            it.besitzer == hafen.besitzer && (it.hafenA == hafen.position || it.hafenB == hafen.position)
        }
        val oel = zustand.oelauftraege.count {
            it.eigenerFrachter && it.spieler == hafen.besitzer && it.hafen == hafen.position
        }
        return hafen.typ.frachterLiegeplaetze - seewege - oel
    }

    fun angeschlosseneHaefen(zustand: SpielZustand, spieler: SpielerId): Set<KartenEcke> {
        val karte = zustand.karteMitHandelswegen() ?: return emptySet()
        if (zustand.einzelzug) {
            val gesperrt = KartenAuswertung.blockierteHaefen(karte, spieler, zustand.konflikte)
            return karte.belegung.ecken.filter { it.besitzer == spieler && it.zustand == BauwerkZustand.INTAKT &&
                it.typ.frachterLiegeplaetze > 0 && it.position !in gesperrt }.mapTo(linkedSetOf()) { it.position }
        }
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
