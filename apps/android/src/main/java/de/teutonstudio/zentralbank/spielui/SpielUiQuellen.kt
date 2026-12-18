package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.beobachtung.KartenBeobachtung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.MilitaerBeobachtung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielBeobachtung

/** Ein Hintergrund-Projektor je UI-Sitzung, sequenziell verwendet. Behält nur
 * die letzte Karte und Aktionsliste; gleiche Werte behalten ihre Referenz. */
internal class SpielUiQuellen {
    private var letzteKarte: KartenBeobachtung? = null
    private var letzteLage: MilitaerBeobachtung? = null
    private var letzteAktionen: List<SpielAktion> = emptyList()

    fun beobachtung(aktuell: SpielBeobachtung?): SpielBeobachtung? {
        val karte = aktuell?.karte
        if (karte != letzteKarte) letzteKarte = karte
        val lage = aktuell?.militaer
        if (lage != letzteLage) letzteLage = lage
        return if (karte === letzteKarte && lage === letzteLage) aktuell
        else aktuell?.copy(karte = letzteKarte, militaer = letzteLage)
    }

    fun aktionen(aktuell: List<SpielAktion>): List<SpielAktion> {
        if (aktuell != letzteAktionen) letzteAktionen = aktuell
        return letzteAktionen
    }
}

/** remember/LaunchedEffect sollen keine großen Listen auf dem UI-Thread
 * vergleichen. Inhaltsgleiche Quellen wurden bereits im Projektor vereinigt. */
internal class SpielUiReferenz(private val quelle: Any) {
    override fun equals(other: Any?): Boolean = other is SpielUiReferenz && quelle === other.quelle
    override fun hashCode(): Int = System.identityHashCode(quelle)
}
