package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion

/** Pro unveränderter Host-Aktionsliste. Teure Textschlüssel werden erst bei Bedarf aufgebaut. */
internal class WlanAktionsIndex(private val aktionen: List<SpielAktion>, private val hatTruppenAuswahl: Boolean = false) {
    private val nachText by lazy {
        buildMap {
            // Wie beim bisherigen firstOrNull gewinnt bei identischen Texten der erste Eintrag.
            aktionen.forEach { aktion -> putIfAbsent(aktion.toString(), aktion) }
        }
    }
    private val kartenWerkzeuge by lazy { aktionen.mapNotNull { it.kartenAuswahlSchluessel() }.toSet() +
        if (hatTruppenAuswahl) setOf("krieg:Einheit bewegen") else emptySet() }

    fun aktion(text: String?): SpielAktion? = if (text == null) null else nachText[text]

    fun enthaeltKartenWerkzeug(werkzeug: String): Boolean = werkzeug in kartenWerkzeuge

    fun validieren(arbeitsbereich: SpielEventArbeitsbereich, revision: Long): SpielEventArbeitsbereich =
        SpielEventReducer.neuValidieren(arbeitsbereich, revision) { event ->
            when (val inhalt = event.inhalt) {
                is SpielEventInhalt.Aktionsentwurf -> aktion(inhalt.felder["aktion"]) != null
                is SpielEventInhalt.Kartenentwurf -> enthaeltKartenWerkzeug(inhalt.werkzeug)
                else -> true
            }
        }
}
