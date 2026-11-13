package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.netzwerk.WlanMehrspielerZustand
import de.teutonstudio.zentralbank.protokoll.SpielAktionDto
import de.teutonstudio.zentralbank.protokoll.zuDomain

/** Je UI-Sitzung sequenziell verwendet; hält nur die zuletzt sichtbare Aktionsliste. */
internal class WlanSpielUiProjektion {
    private var letzteDtos: List<SpielAktionDto>? = null
    private var letzteAktionen: List<SpielAktion> = emptyList()

    fun darstellen(wlan: WlanMehrspielerZustand): SpielUiZustand {
        val sitzung = wlan.sitzung
        val antwort = wlan.beobachtung?.takeIf {
            sitzung != null && it.spielId == sitzung.spielId && it.spieler == sitzung.spielerId &&
                it.beobachtung.betrachtenderSpieler.wert == sitzung.spielerId
        }
        val aktionsAntwort = wlan.erlaubteAktionen?.takeIf {
            antwort != null && it.spielId == antwort.spielId && it.spieler == antwort.spieler &&
                it.revision == antwort.revision
        }
        val dtos = aktionsAntwort?.aktionen
        if (dtos == null) {
            letzteDtos = null
            letzteAktionen = emptyList()
        } else if (dtos != letzteDtos) {
            letzteAktionen = dtos.map { it.zuDomain() }
            letzteDtos = dtos
        }
        return SpielUiZustand(
            beobachtung = antwort?.beobachtung,
            revision = antwort?.revision ?: sitzung?.revision ?: 0L,
            erlaubteAktionen = letzteAktionen,
            verbindung = when {
                wlan.fehler != null -> VerbindungsZustand.FEHLER
                antwort != null -> VerbindungsZustand.AKTUALISIERT
                sitzung != null -> VerbindungsZustand.VERBUNDEN
                else -> VerbindungsZustand.VERBINDEN
            },
            meldung = wlan.fehler ?: wlan.meldung,
        )
    }
}
