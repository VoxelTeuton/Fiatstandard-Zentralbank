package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.beobachtung.*
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.regelwerk.KonfliktRegelwerk

data class Truppenbilanz(val vorher: Int, val uebrig: Int) {
    val verluste: Int get() = vorher - uebrig
}

data class Kampfvorschau(val angreifer: Truppenbilanz, val verteidiger: Truppenbilanz)

object MilitaerAuswertung {
    /** Zwei Gruppen desselben Typs auf derselben Kante, unabhängig vom Spielstand. */
    fun kampfvorschau(angreifer: Int, verteidiger: Int): Kampfvorschau {
        require(angreifer > 0 && verteidiger > 0) { "Beide Gruppen brauchen mindestens eine Einheit." }
        val (nachAngriff, nachVerteidigung) = KonfliktRegelwerk.ueberlebendeTruppen(angreifer, verteidiger)
        return Kampfvorschau(Truppenbilanz(angreifer, nachAngriff), Truppenbilanz(verteidiger, nachVerteidigung))
    }

    fun fuerKarte(
        zustand: SpielZustand,
        karte: Spielkarte,
        anlagen: Map<KartenFeld, FeldAnlagenAuswertung> = KartenAuswertung.feldAnlagenAuswertung(
            if (karte === zustand.karte) zustand.karteMitHandelswegen() ?: karte else karte, zustand.konflikte,
        ),
    ): MilitaerBeobachtung {
        val konflikte = zustand.konflikte
        val anschluesse = KartenAuswertung.handelslinienKontrolle(karte)
        val land = mutableMapOf<SpielerId, Set<KartenKante>>()
        val see = mutableMapOf<SpielerId, Set<KartenEcke>>()
        val schienen = karte.belegung.kanten.sortedWith(compareBy({ it.position.anfang }, { it.position.ende })).map { linie ->
            // Die Endpunktfolge hält die beiden Farben auch in Kurven auf derselben Gleisseite.
            val spieler = anschluesse.getValue(linie.position).verbundeneSpieler
                .ifEmpty { setOfNotNull(linie.erbautVon) }.toList()
            SchienenAnbindung(linie.position, spieler, spieler.filter { id ->
                linie.position in land.getOrPut(id) {
                    ErreichbarkeitsAuswertung.blockierteLandkanten(karte, id, konflikte)
                }
            })
        }
        val inaktiv = karte.belegung.seewege.filter { weg ->
            val blockiert = see.getOrPut(weg.besitzer) {
                ErreichbarkeitsAuswertung.blockierteHaefen(karte, weg.besitzer, konflikte)
            }
            fun offen(ecke: KartenEcke): Boolean {
                val hafen = karte.belegung.eckenNachPosition[ecke] ?: return false
                return hafen.besitzer == weg.besitzer && hafen.zustand == BauwerkZustand.INTAKT &&
                    hafen.typ.frachterLiegeplaetze > 0 && ecke !in blockiert
            }
            !offen(weg.hafenA) || !offen(weg.hafenB)
        }.mapTo(sortedSetOf()) { it.id }
        return MilitaerBeobachtung(
            farben = zustand.spieler.mapNotNull { s -> s.farbe?.let { s.id to it } }.toMap(),
            schienen = schienen,
            anlagen = anlagen.filterValues { it.zustand == AnlagenZustand.AKTIV }
                .map { (feld, daten) -> AnlagenKontrolle(feld, daten.anschlussStaerken.keys.sortedBy { it.wert }) }
                .sortedWith(compareBy({ it.feld.zeile }, { it.feld.spalte }, { it.feld.haelfte })),
            inaktiveSeewege = inaktiv,
            landschlachten = zustand.letzteLandschlachten,
        )
    }
}
