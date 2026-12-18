package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.netzwerk.WlanMehrspielerZustand
import de.teutonstudio.zentralbank.protokoll.SpielAktionDto
import de.teutonstudio.zentralbank.protokoll.zuDomain

/** Je UI-Sitzung im Hintergrund sequenziell verwendet; hält nur die letzten Quellen. */
internal class WlanSpielUiProjektion {
    private val quellen = SpielUiQuellen()
    private var letzteDtos: List<SpielAktionDto>? = null
    private var letzteAktionen: List<SpielAktion> = emptyList()
    private var letzteStapelDtos: List<de.teutonstudio.zentralbank.protokoll.BewegungsStapelDto>? = null
    private var letzteStapel: List<TruppenStapelAuswahl>? = null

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
        val stapelDtos = aktionsAntwort?.bewegungsStapel
        if (stapelDtos != letzteStapelDtos) {
            letzteStapel = stapelDtos?.map { TruppenStapelAuswahl(it.titel, it.einheitenIds, it.position) }
            letzteStapelDtos = stapelDtos
        }
        return SpielUiZustand(
            beobachtung = quellen.beobachtung(antwort?.beobachtung),
            revision = antwort?.revision ?: sitzung?.revision ?: 0L,
            erlaubteAktionen = letzteAktionen,
            bewegungsStapel = letzteStapel,
            geplanteBewegungen = antwort?.planVerlauf?.bewegungen.orEmpty(),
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
