package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.*
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*

/** Bedarfsgerechte Geldangebote bis sechs Einheiten; bei fehlendem Verkäuferpreis auch einzeln. */
internal object BotHandelsPakete {
    fun erzeugen(s: SpielZustand,id: SpielerId): List<SpielAktion.HandelsangebotErstellen> {
        if(s.spielabschnitt!=Spielabschnitt.REGULAER || s.aktiverSpieler!=id) return emptyList()
        val partner=s.spieler.filter { it.id!=id && it.steuerung==SpielerSteuerung.BOT && it.id !in s.ausgeschiedeneSpieler }
        if(partner.isEmpty()) return emptyList()
        val strategie=BotStrategie()
        fun bedarf(p: Spieler): Pair<Map<Rohstoff,Int>,Map<Rohstoff,Int>> {
            val grund=strategie.grundReserve(s,p.id)
            val reserve=mitProduktionsBedarf(s,p.id,grund)
            val deckung=bevorrateterProduktionsErtrag(s,p.id,grund)
            val fehlt=reserve.mapValues { (r,q) -> (q-p.rohstoffe.getOrDefault(r,0)-deckung.getOrDefault(r,0)).coerceAtLeast(0) }.filterValues { it>0 }
            val frei=p.rohstoffe.mapValues { (r,q) -> (q-reserve.getOrDefault(r,0)).coerceAtLeast(0) }.filterValues { it>0 }
            return frei to fehlt
        }
        val eigen=s.spieler.single { it.id==id }
        val (frei,fehlt)=bedarf(eigen)
        val kandidaten=mutableListOf<SpielAktion.HandelsangebotErstellen>()
        for(ziel in partner.sortedBy { it.id.wert }) {
            val (zielFrei,zielFehlt)=bedarf(ziel)
            for(kauf in listOf(false,true)) {
                val angebot=if(kauf) zielFrei else frei
                val nachfrage=if(kauf) fehlt else zielFehlt
                val zahler=if(kauf) eigen else ziel
                for((r,q) in angebot) {
                    // Ein mittelloser Verkäufer kann die vorhandene Preisvorstellung
                    // des zahlenden Partners nutzen; es wird kein Geld erzeugt.
                    fun preis(n: Int) = BotPreisAuswertung.fairerGesamtpreis(s,id,r,n)
                        ?: if(!kauf) BotPreisAuswertung.fairerGesamtpreis(s,ziel.id,r,n) else null
                    val akut=kauf && s.zugStatus?.phase==ZugPhase.Prozug && ProzugAuswertung.plan(s,false)
                        ?.fehlendeRohstoffe?.getOrDefault(r,0)?.let { it>0 }==true
                    val reserve=if(akut) strategie.pflichtGeld(s,zahler.id) else strategie.freiwilligeGeldReserve(s,zahler.id)
                    val geld=maxOf(Geld.NULL,zahler.geldkonto-reserve)
                    val mindest=if(!kauf && BotPreisAuswertung.fairerGesamtpreis(s,id,r,1)==null) 1 else 2
                    val menge=(minOf(6,q,nachfrage.getOrDefault(r,0)) downTo mindest).firstOrNull { n ->
                        preis(n)?.let { it<=geld }==true
                    } ?: continue
                    val preis=preis(menge) ?: continue
                    val ware=mapOf(r to menge)
                    val a=SpielAktion.HandelsangebotErstellen(id,ziel.id,
                        if(kauf) emptyMap() else ware,if(kauf) ware else emptyMap(),
                        if(kauf) preis else Geld.NULL,if(kauf) Geld.NULL else preis)
                    if(s.handelsAngebote.none { it.anbieter==id && it.status==HandelsAngebotStatus.OFFEN &&
                        it.empfaenger==ziel.id && it.angeboteneRohstoffe==a.angeboteneRohstoffe && it.geforderteRohstoffe==a.geforderteRohstoffe &&
                        it.angebotenerGeldbetrag==a.angebotenerGeldbetrag && it.geforderterGeldbetrag==a.geforderterGeldbetrag }) kandidaten+=a
                }
            }
        }
        val engine=StandardSpielEngine(false)
        return kandidaten.sortedBy(AktionsAuswertung::aktionsSchluessel).filter { engine.pruefe(s,it).isSuccess }.take(12)
    }
}
