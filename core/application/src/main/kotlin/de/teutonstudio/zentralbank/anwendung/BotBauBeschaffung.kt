package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.*
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.modell.*

/** Höchstens eine fehlende Baustoffeinheit; nur echte ausführbare Handelsfolgen.
 * Eine getestete Partnerentscheidung ist eine Momentaufnahme, keine Liefergarantie. */
internal class BotBauBeschaffung(
    private val pruefeProjekt: (SpielZustand,SpielerId) -> Pair<SpielAktion,Pair<Int,String>>? = { stand,id ->
        val schienen=AktionsAuswertung.erlaubteAktionenVomTyp(stand,id,SpielAktion.SchieneBauen::class).aktionen
        BotBauPlaner(stand,stand.spieler.single { it.id==id }).schienenProjekt(schienen) ?: run {
            // Der Hafenneubauplan prueft bereits die gesamte Strecke, den Bau,
            // echte Importe und zwei eigene Verwaltungszyklen samt Zahlungen.
            // Dieselbe Kandidatensicht wie nach dem echten Kauf: erreichbarer
            // Versorgungsabbau darf in der Hafenprobe nicht verschwinden.
            BotHafenPlaner().planen(stand,id,BotAktionsAuswahl.erlaubteAufbauAktionen(stand,id))?.takeIf { it.hafenBau!=null }?.let { hafen ->
                hafen.ersteAktion to (6800-hafen.schienen.size*50 to
                    "Importhafen samt Strecke und zwei bezahlbaren Versorgungszyklen erschliessen.")
            }
        }
    },
) {
    private val engine=StandardSpielEngine(false)
    fun planen(s: SpielZustand,id: SpielerId,aktionen: List<SpielAktion>): Pair<SpielAktion,Pair<Int,String>>? {
        if(s.karte==null || s.spielabschnitt!=Spielabschnitt.REGULAER || s.aktiverSpieler!=id || s.zugStatus?.phase!=ZugPhase.Epizug) return null
        val p=s.spieler.single { it.id==id }
        val stoffe=setOf(Rohstoff.HOLZ,Rohstoff.ZIEGEL,Rohstoff.STAHL)
        fun einzel(ware: Map<Rohstoff,Int>)=ware.size==1 && ware.values.single()==1 && ware.keys.single() in stoffe
        fun fair(r: Rohstoff,preis: Geld)=BotPreisAuswertung.fairerGesamtpreis(s,id,r,1)?.let { preis<=it }==true
        val kandidaten=aktionen.filter { a -> when(a) {
            is SpielAktion.HandelsangebotAnnehmen -> s.handelsAngebote.single { it.id==a.angebot }.let {
                einzel(it.angeboteneRohstoffe) && it.geforderteRohstoffe.isEmpty() && it.angebotenerGeldbetrag==Geld.NULL &&
                    fair(it.angeboteneRohstoffe.keys.single(),it.geforderterGeldbetrag)
            }
            is SpielAktion.HandelsangebotErstellen -> einzel(a.geforderteRohstoffe) && a.angeboteneRohstoffe.isEmpty() &&
                a.geforderterGeldbetrag==Geld.NULL && a.angebotenerGeldbetrag>Geld.NULL && a.empfaenger!=null &&
                s.spieler.any { it.id==a.empfaenger && it.steuerung==SpielerSteuerung.BOT && it.id !in s.ausgeschiedeneSpieler } &&
                fair(a.geforderteRohstoffe.keys.single(),a.angebotenerGeldbetrag) &&
                s.handelsAngebote.none { it.anbieter==id && it.status==HandelsAngebotStatus.OFFEN &&
                    it.geforderteRohstoffe.keys.intersect(a.geforderteRohstoffe.keys).isNotEmpty() }
            is SpielAktion.MitAuslandHandeln -> a.art==AussenhandelsArt.IMPORT && a.menge==1 && a.rohstoff in stoffe
            else -> false
        } }.sortedBy(AktionsAuswertung::aktionsSchluessel).take(12)
        val strategie=BotStrategie()
        val pflicht=strategie.freiwilligeGeldReserve(s,id)
        // Innerhalb dieser Suche ändern reine Einheitskäufe weder Karte noch
        // Konflikte oder Zug. Die Bauprüfung liest andere Spieler nur als
        // Standortkonkurrenten; ihre Konten/Handelsangebote erzeugen keinen Bauplatz.
        val ohneProjekt=mutableSetOf<Spieler>()
        for(a in kandidaten) {
            val kosten=when(a) {
                is SpielAktion.HandelsangebotErstellen -> a.angebotenerGeldbetrag
                is SpielAktion.HandelsangebotAnnehmen -> s.handelsAngebote.single { it.id==a.angebot }.geforderterGeldbetrag
                is SpielAktion.MitAuslandHandeln -> a.preis
                else -> continue
            }
            if(p.geldkonto-kosten<pflicht) continue
            if(a is SpielAktion.HandelsangebotErstellen) {
                val lieferant=s.spieler.single { it.id==a.empfaenger }
                if(a.geforderteRohstoffe.any { (r,q) -> lieferant.rohstoffe.getOrDefault(r,0)<q }) continue
            }
            var probe=engine.anwenden(s,a).getOrNull()?.zustand ?: continue
            if(a is SpielAktion.HandelsangebotErstellen) {
                val angebot=probe.handelsAngebote.singleOrNull { it.id !in s.handelsAngebote.map { alt -> alt.id } } ?: continue
                val partner=requireNotNull(a.empfaenger)
                val annahme=SpielAktion.HandelsangebotAnnehmen(partner,angebot.id)
                val ablehnen=SpielAktion.HandelsangebotAblehnen(partner,angebot.id)
                if(engine.pruefe(probe,annahme).isFailure ||
                    strategie.entscheiden(probe,partner,listOf(annahme,ablehnen))?.aktion!=annahme) continue
                probe=engine.anwenden(probe,annahme).getOrNull()?.zustand ?: continue
            }
            val nachher=probe.spieler.single { it.id==id }
            if(nachher.geldkonto<pflicht || nachher.rohstoffe.any { (r,q) -> q<p.rohstoffe.getOrDefault(r,0) }) continue
            if(nachher in ohneProjekt) continue
            val projekt=pruefeProjekt(probe,id)
            if(projekt==null) { ohneProjekt+=nachher; continue }
            return a to (6200+minOf(500,projekt.second.first/10) to
                "Eine Baustoffeinheit fuer ein vollstaendig geprueftes Aufbauprojekt beschaffen; Handel, Partnerentscheidung und Restgeld geprueft. ${projekt.second.second}")
        }
        return null
    }
}
