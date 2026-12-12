package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*

/** Testet nur neue eigene Offerten; die Empfänger erhalten ausschließlich Antwortaktionen.
 * Die Vorschau ist keine Zusage bei später verändertem Spielstand. */
internal object BotHandelsVorschau {
    fun wirdAngenommen(s: SpielZustand,a: SpielAktion.HandelsangebotErstellen,strategie: BotStrategie): Boolean {
        val empfaenger=s.spieler.filter { it.id!=a.spieler && it.id !in s.ausgeschiedeneSpieler &&
            (a.empfaenger==null || it.id==a.empfaenger) }
        if(empfaenger.any { it.steuerung!=SpielerSteuerung.BOT }) return true
        if(empfaenger.isEmpty()) return false
        val engine=StandardSpielEngine(false)
        val probe=engine.anwenden(s,a).getOrNull()?.zustand ?: return false
        val alteIds=s.handelsAngebote.map { it.id }.toSet()
        val angebot=probe.handelsAngebote.singleOrNull { it.id !in alteIds } ?: return false
        return empfaenger.any { ziel ->
            val annahme=SpielAktion.HandelsangebotAnnehmen(ziel.id,angebot.id)
            engine.pruefe(probe,annahme).isSuccess && strategie.entscheiden(probe,ziel.id,listOf(
                annahme,SpielAktion.HandelsangebotAblehnen(ziel.id,angebot.id)))?.aktion==annahme
        }
    }
}
