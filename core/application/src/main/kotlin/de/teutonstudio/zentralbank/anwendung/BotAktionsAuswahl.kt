package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.*
import de.teutonstudio.zentralbank.fachlogik.modell.*

/** Filtert fachfremde Kandidaten aus dem allgemeinen Aktionsraum für den Bot. */
internal object BotAktionsAuswahl {
    fun erlaubteAktionen(s: SpielZustand, id: SpielerId): List<SpielAktion> {
        val basis = auswahl(s, id, nurAufbau = false)
        return basis + (BotTauschAngebote.erzeugen(s, id) + BotHandelsPakete.erzeugen(s, id)).filter { it !in basis }
    }

    /** Dieselben Baukandidaten für Vorschauen; keine ungenutzten Handels- oder Militärprüfungen. */
    fun erlaubteAufbauAktionen(s: SpielZustand, id: SpielerId): List<SpielAktion> = auswahl(s, id, nurAufbau = true)

    private fun auswahl(s: SpielZustand, id: SpielerId, nurAufbau: Boolean): List<SpielAktion> {
        val k = s.karte
        val anschluss by lazy(LazyThreadSafetyMode.NONE) {
            k?.let { KartenAuswertung.anschlussStaerkenFuerSpieler(it, id, s.konflikte) }.orEmpty()
        }
        return AktionsAuswertung.erlaubteAktionen(s, id) { a ->
            if (nurAufbau && a !is SpielAktion.AnlageErrichten && a !is SpielAktion.EckGebaeudeBauen &&
                a !is SpielAktion.SchieneBauen) return@erlaubteAktionen false
            when (a) {
                is SpielAktion.AnlageErrichten -> s.spielabschnitt == Spielabschnitt.RUNDE_NULL || a.feld in anschluss
                is SpielAktion.BelegungAbreissen, is SpielAktion.SeewegEntfernen,
                is SpielAktion.SeewegEinrichten,
                is SpielAktion.SpielerStilSetzen, is SpielAktion.KriegsEinheitEinsetzen,
                is SpielAktion.ProzugVarianteAnwenden -> false
                else -> true
            }
        }.aktionen
    }
}
