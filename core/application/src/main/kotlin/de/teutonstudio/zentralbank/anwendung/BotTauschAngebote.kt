package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.*
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*

/** Höchstens sechs reine Tauschangebote mit höchstens sechs Einheiten je Seite. */
internal object BotTauschAngebote {
    fun erzeugen(s: SpielZustand,id: SpielerId): List<SpielAktion.HandelsangebotErstellen> {
        if(s.spielabschnitt!=Spielabschnitt.REGULAER || s.aktiverSpieler!=id) return emptyList()
        val partner=s.spieler.filter { it.id!=id && it.steuerung==SpielerSteuerung.BOT && it.id !in s.ausgeschiedeneSpieler }
        if(partner.isEmpty()) return emptyList()
        val strategie=BotStrategie()
        fun bedarf(p: Spieler): Pair<Map<Rohstoff,Int>,Map<Rohstoff,Int>> {
            val grund=strategie.grundReserve(s,p.id)
            val reserve=mitProduktionsBedarf(s,p.id,grund)
            val deckung=bevorrateterProduktionsErtrag(s,p.id,grund)
            return reserve to reserve.mapValues { (r,q) -> (q-p.rohstoffe.getOrDefault(r,0)-deckung.getOrDefault(r,0)).coerceAtLeast(0) }.filterValues { it>0 }
        }
        val eigen=s.spieler.single { it.id==id }
        val (reserve,fehlt)=bedarf(eigen)
        if(fehlt.isEmpty()) return emptyList()
        val frei=eigen.rohstoffe.mapValues { (r,q) -> (q-reserve.getOrDefault(r,0)).coerceAtLeast(0) }.filterValues { it>0 }
        if(frei.isEmpty()) return emptyList()
        val werte=mutableMapOf<Pair<Rohstoff,Int>,Geld?>()
        fun wert(r: Rohstoff,q: Int): Geld? {
            val key=r to q
            if(key !in werte) werte[key]=BotPreisAuswertung.tauschGesamtwert(s,r,q)
            return werte[key]
        }
        val kandidaten=mutableListOf<SpielAktion.HandelsangebotErstellen>()
        for(ziel in partner.sortedBy { it.id.wert }) {
            val (zielReserve,zielFehlt)=bedarf(ziel)
            for((gesucht,bedarf) in fehlt) {
                val lieferbar=(ziel.rohstoffe.getOrDefault(gesucht,0)-zielReserve.getOrDefault(gesucht,0)).coerceAtLeast(0)
                for((angeboten,vorrat) in frei) {
                    if(angeboten==gesucht) continue
                    val abnehmbar=zielFehlt.getOrDefault(angeboten,0)
                    val paar=(minOf(6,bedarf,lieferbar) downTo 1).firstNotNullOfOrNull { nehmen ->
                        val nutzen=wert(gesucht,nehmen) ?: return@firstNotNullOfOrNull null
                        (1..minOf(6,vorrat,abnehmbar)).firstOrNull { geben -> wert(angeboten,geben)==nutzen }?.let { geben -> geben to nehmen }
                    } ?: continue
                    val a=SpielAktion.HandelsangebotErstellen(id,ziel.id,mapOf(angeboten to paar.first),mapOf(gesucht to paar.second))
                    if(s.handelsAngebote.none { it.anbieter==id && it.status==HandelsAngebotStatus.OFFEN &&
                        it.empfaenger==ziel.id && it.angeboteneRohstoffe==a.angeboteneRohstoffe && it.geforderteRohstoffe==a.geforderteRohstoffe &&
                        it.angebotenerGeldbetrag==Geld.NULL && it.geforderterGeldbetrag==Geld.NULL }) kandidaten+=a
                }
            }
        }
        val engine=StandardSpielEngine(false)
        return kandidaten.sortedWith(compareByDescending<SpielAktion.HandelsangebotErstellen> { it.geforderteRohstoffe.values.sum() }
            .thenBy(AktionsAuswertung::aktionsSchluessel)).filter { engine.pruefe(s,it).isSuccess }.take(6)
    }
}
