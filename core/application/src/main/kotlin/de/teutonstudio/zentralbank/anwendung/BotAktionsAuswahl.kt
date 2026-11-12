package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.*
import de.teutonstudio.zentralbank.fachlogik.modell.*

/** Spart nur offensichtlich nutzlose Kandidaten vor deren teurer Engine-Prüfung aus.
 * Der allgemeine Aktionsraum und sämtliche Regeln bleiben vollständig erhalten. */
internal object BotAktionsAuswahl {
    fun erlaubteAktionen(s: SpielZustand, id: SpielerId): List<SpielAktion> {
        val anschluss = mutableMapOf<KartenFeld, Boolean>()
        val k = s.karte
        return AktionsAuswertung.erlaubteAktionen(s, id) { a ->
            when (a) {
                is SpielAktion.AnlageErrichten -> (k != null && anschluss.getOrPut(a.feld) {
                    KartenAuswertung.transportWeg(k, a.feld, id, s.konflikte) != null
                })
                is SpielAktion.BelegungAbreissen, is SpielAktion.SeewegEntfernen,
                is SpielAktion.SeewegEinrichten,
                is SpielAktion.SpielerStilSetzen, is SpielAktion.KriegsEinheitEinsetzen,
                is SpielAktion.ProzugVarianteAnwenden -> false
                else -> true
            }
        }.aktionen
    }
}
