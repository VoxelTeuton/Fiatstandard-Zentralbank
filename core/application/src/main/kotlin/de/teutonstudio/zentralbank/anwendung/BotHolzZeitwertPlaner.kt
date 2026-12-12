package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.*
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.modell.*

internal data class BotHolzZeitwert(val bau: SpielAktion.AnlageErrichten,val vorteil: Geld,val importPufferNachBau: Geld)

/** Ein fehlendes Holz: Kauf und sofortiger Abbaubau gegen Warten und denselben Bau.
 * Beide Vorschauen enden nach einem echten eigenen Prozug mit identischen Bauten. */
internal class BotHolzZeitwertPlaner(private val s: SpielZustand,private val id: SpielerId,
    private val naechsterEpizug: (SpielZustand) -> SpielZustand?,
    private val besterBau: (SpielZustand) -> SpielAktion.AnlageErrichten?) {
    private val engine=StandardSpielEngine(false)
    private val strategie=BotStrategie()
    private val cache=mutableMapOf<SpielAktion,BotHolzZeitwert?>()
    fun pruefen(kauf: SpielAktion): BotHolzZeitwert? {
        if(kauf in cache) return cache[kauf]
        val ergebnis=vergleichen(kauf)
        cache[kauf]=ergebnis
        return ergebnis
    }
    private fun vergleichen(kauf: SpielAktion): BotHolzZeitwert? {
        val p=s.spieler.single { it.id==id }
        if(s.aktiverSpieler!=id || s.zugStatus?.phase!=ZugPhase.Epizug ||
            p.rohstoffe.getOrDefault(Rohstoff.HOLZ,0)!=BauteilTyp.VIEHHOF.kosten.getValue(Rohstoff.HOLZ)-1) return null
        val holz=mapOf(Rohstoff.HOLZ to 1)
        val passend=when(kauf) {
            is SpielAktion.MitAuslandHandeln -> kauf.art==AussenhandelsArt.IMPORT && kauf.rohstoff==Rohstoff.HOLZ && kauf.menge==1
            is SpielAktion.HandelsangebotAnnehmen -> s.handelsAngebote.singleOrNull { it.id==kauf.angebot }?.let {
                it.angeboteneRohstoffe==holz && it.geforderteRohstoffe.isEmpty() && it.geforderterGeldbetrag>it.angebotenerGeldbetrag
            }==true
            is SpielAktion.HandelsangebotErstellen -> kauf.geforderteRohstoffe==holz && kauf.angeboteneRohstoffe.isEmpty() &&
                kauf.geforderterGeldbetrag==Geld.NULL && kauf.angebotenerGeldbetrag>Geld.NULL &&
                s.spieler.any { it.id==kauf.empfaenger && it.steuerung==SpielerSteuerung.BOT && it.id !in s.ausgeschiedeneSpieler }
            else -> false
        }
        if(!passend) return null
        val warten=naechsterEpizug(s) ?: return null
        var gekauft=engine.anwenden(s,kauf).getOrNull()?.zustand ?: return null
        if(kauf is SpielAktion.HandelsangebotErstellen) {
            val nr=HandelsAngebotId(s.naechsteAngebotsNummer)
            val partner=requireNotNull(kauf.empfaenger)
            val antwort=SpielAktion.HandelsangebotAnnehmen(partner,nr)
            if(strategie.entscheiden(gekauft,partner,listOf(antwort,SpielAktion.HandelsangebotAblehnen(partner,nr)))?.aktion!=antwort) return null
            gekauft=engine.anwenden(gekauft,antwort).getOrNull()?.zustand ?: return null
        }
        if(gekauft.spieler.single { it.id==id }.geldkonto<strategie.freiwilligeGeldReserve(s,id)) return null
        val bau=besterBau(gekauft) ?: return null
        val typ=(bau.anlage as? FeldAnlage.Wirtschaftsregion)?.bauteil ?: return null
        if(typ.produktionsArt!=ProduktionsArt.ABBAU) return null
        val sofort=engine.anwenden(gekauft,bau).getOrNull()?.zustand ?: return null
        var frueher=naechsterEpizug(sofort) ?: return null
        val spaeter=engine.anwenden(warten,bau).getOrNull()?.zustand ?: return null
        val basis=spaeter.spieler.single { it.id==id }
        val fruehBestand=frueher.spieler.single { it.id==id }.rohstoffe
        // Nur wirklich abwickelbare Ausgleichsgeschaefte, keine blossen Buchwerte.
        // Danach besitzt die fruehe Variante genau den Bestand der Wartevariante.
        for(r in Rohstoff.entries) {
            val differenz=fruehBestand.getOrDefault(r,0)-basis.rohstoffe.getOrDefault(r,0)
            if(differenz==0) continue
            // Der Zeitvorteil setzt wirklich ausführbare Ausgleichsgeschäfte voraus.
            // Ein lokaler Holzkauf allein schafft noch keinen Zugang zum Ausland.
            if(frueher.karte?.let { KartenAuswertung.kannAussenhandelBetreiben(it,id,frueher.konflikte) }!=true) return null
            if(frueher.marktpreise[r]?.let { it>Geld.NULL }!=true) return null
            val art=if(differenz>0) AussenhandelsArt.EXPORT else AussenhandelsArt.IMPORT
            val q=kotlin.math.abs(differenz)
            val preis=AussenhandelsAuswertung.gesamtpreis(frueher,id,r,q,art)
            frueher=engine.anwenden(frueher,SpielAktion.MitAuslandHandeln(id,r,q,preis,art)).getOrNull()?.zustand ?: return null
        }
        val vorteil=frueher.spieler.single { it.id==id }.geldkonto-basis.geldkonto
        return if(vorteil>Geld.NULL) BotHolzZeitwert(bau,vorteil,strategie.bauImportGeldPuffer(sofort,id)) else null
    }
}
