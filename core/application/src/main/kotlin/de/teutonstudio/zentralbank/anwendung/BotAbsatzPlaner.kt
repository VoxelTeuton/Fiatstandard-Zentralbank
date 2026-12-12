package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.*
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import java.math.BigInteger

internal data class BotAbsatzBewertung(val punkte: Int,val zusatzErloes: Geld,val baukosten: Geld,val lieferZyklen: Int,val kunde: SpielerId)

/** Zwei, bei noch fehlender Amortisation drei reale Lieferzyklen bei heutigen Preisen.
 * Keine Zusage kuenftiger Nachfrage.
 * Jede Partei durchlaeuft vor der Lieferung ihre eigene Verwaltung und Zahlungen. */
internal class BotAbsatzPlaner(private val s: SpielZustand,private val id: SpielerId,
    private val naechsterEpizug: (SpielZustand,SpielerId) -> SpielZustand?) {
    private val engine=StandardSpielEngine(false)
    private val strategie=BotStrategie()
    private val r=Rohstoff.NAHRUNG
    private val k=s.karte!!
    private val p=s.spieler.single { it.id==id }
    private fun bedarf(karte: Spielkarte,wer: SpielerId)=KartenAuswertung.verwaltungsStandorte(karte,wer).sumOf { it.bedarf.getOrDefault(r,0) }
    private val eigenerErtrag=KartenAuswertung.abbauErtrag(k,id,s.konflikte).getOrDefault(r,0)
    private val eigenBedarf=bedarf(k,id)
    private val eigenbau=mutableMapOf<SpielerId,Boolean>()
    /** Eine schon jetzt finanzierte direkte Eigenversorgung ist keine gesicherte
     * kuenftige Nachfrage. Keine Importe, neuen Schienen oder fremden Bauten buchen. */
    private fun kannSichSelbstVersorgen(wer: SpielerId): Boolean = eigenbau.getOrPut(wer) {
        val stand=naechsterEpizug(s,wer) ?: return@getOrPut false
        val karte=stand.karte ?: return@getOrPut false
        val spieler=stand.spieler.single { it.id==wer }
        val netto=bedarf(karte,wer)-KartenAuswertung.abbauErtrag(karte,wer,stand.konflikte).getOrDefault(r,0)
        if(netto<=0) return@getOrPut true
        val typen=listOf(BauteilTyp.VIEHHOF,BauteilTyp.ANGLER).filter { typ ->
            typ.kosten.all { (stoff,q) -> spieler.rohstoffe.getOrDefault(stoff,0)>=q }
        }
        if(typen.isEmpty()) return@getOrPut false
        val felder=karte.belegung.ecken.filter { it.besitzer==wer && it.zustand==BauwerkZustand.INTAKT }
            .flatMap { KartenAuswertung.felderImEinzugsgebiet(karte,it.position,3) }.distinct()
            .filter { it !in karte.belegung.felderNachPosition }
            .mapNotNull { feld -> KartenAuswertung.transportWeg(karte,feld,wer,stand.konflikte)?.let { feld to it.anschlussStaerke } }
            .filter { it.second>=netto }
            .sortedWith(compareByDescending<Pair<KartenFeld,Int>> { it.second }
                .thenBy { it.first.zeile }.thenBy { it.first.spalte }.thenBy { it.first.haelfte })
        val bewerter by lazy(LazyThreadSafetyMode.NONE) { BotBauPlaner(stand,spieler) }
        felder.flatMap { (feld,_) -> typen.filter { typ ->
            if(karte.istTeichfeld(feld)) typ==BauteilTyp.ANGLER
            else typ==BauteilTyp.VIEHHOF && karte.landNachPosition[feld]==GelaendeTyp.EBENE
        }.map { SpielAktion.AnlageErrichten(wer,feld,FeldAnlage.Wirtschaftsregion(it)) } }.take(12).any { a ->
            val neu=engine.anwenden(stand,a).getOrNull()?.zustand
            neu!=null && KartenAuswertung.abbauErtrag(neu.karte!!,wer,neu.konflikte).getOrDefault(r,0)>=bedarf(neu.karte!!,wer) &&
                bewerter.bewerten(a)!=null
        }
    }
    /** Erreichbare Flaechen erhalten, bevor ueber einen spaeteren Bau entschieden wird.
     * Maximal eine weitere Anschlussstaerke drei fuer einen zahlungsfaehigen Kunden. */
    val nahrungsFlaechenZiel: Int by lazy(LazyThreadSafetyMode.NONE) {
        var zusatz=0
        for(kunde in s.spieler.filter { it.id!=id && it.id !in s.ausgeschiedeneSpieler && it.steuerung==SpielerSteuerung.BOT }) {
            val netto=(bedarf(k,kunde.id)-KartenAuswertung.abbauErtrag(k,kunde.id,s.konflikte).getOrDefault(r,0)).coerceAtLeast(0)
            if(netto==0) continue
            if(kannSichSelbstVersorgen(kunde.id)) continue
            val folge=naechsterEpizug(s,kunde.id) ?: continue
            val ziel=folge.spieler.single { it.id==kunde.id }
            val q=minOf(3,netto,(netto.toLong()*2-ziel.rohstoffe.getOrDefault(r,0)).coerceIn(0,Int.MAX_VALUE.toLong()).toInt())
            val preis=BotPreisAuswertung.fairerGesamtpreis(folge,kunde.id,r,q) ?: continue
            if(ziel.geldkonto-strategie.freiwilligeGeldReserve(folge,kunde.id)>=preis*2) zusatz=maxOf(zusatz,q)
        }
        eigenBedarf+zusatz
    }
    private val kunden by lazy(LazyThreadSafetyMode.NONE) {
        s.spieler.filter { it.id!=id && it.id !in s.ausgeschiedeneSpieler && it.steuerung==SpielerSteuerung.BOT &&
            it.geldkonto>Geld.NULL && (bedarf(k,it.id)-KartenAuswertung.abbauErtrag(k,it.id,s.konflikte).getOrDefault(r,0)).let { netto ->
                netto>0 && it.rohstoffe.getOrDefault(r,0).toLong()<2L*netto
            } }.sortedBy { it.id.wert }.take(6).filterNot { kannSichSelbstVersorgen(it.id) }
    }
    // Nur Zahlen werden wiederverwendet. Die Anschlussurspruenge bestimmen
    // Staerke und Auszahlung an jeden Verwaltungsstandort, einschliesslich Fremdertrag.
    private data class Schluessel(val typ: BauteilTyp,val anschluesse: List<Triple<KartenEcke,KartenEcke,Int>?>)
    private val cache=mutableMapOf<Schluessel,BotAbsatzBewertung?>()
    fun bewerten(a: SpielAktion.AnlageErrichten): BotAbsatzBewertung? {
        val typ=(a.anlage as? FeldAnlage.Wirtschaftsregion)?.bauteil ?: return null
        if(s.aktiverSpieler!=id || s.zugStatus?.phase!=ZugPhase.Epizug || s.spielabschnitt!=Spielabschnitt.REGULAER ||
            typ !in setOf(BauteilTyp.VIEHHOF,BauteilTyp.ANGLER) || eigenerErtrag<eigenBedarf || kunden.isEmpty()) return null
        if(s.handelsAngebote.any { it.anbieter==id && it.status==HandelsAngebotStatus.OFFEN && it.angeboteneRohstoffe.getOrDefault(r,0)>0 }) return null
        if(typ.kosten.keys.any { s.marktpreise[it]?.let { preis -> preis>Geld.NULL }!=true }) return null
        val kosten=typ.kosten.entries.fold(Geld.NULL) { summe,(stoff,q) -> summe+s.marktpreise.getValue(stoff)*q }
        val schluessel=Schluessel(typ,s.spieler.map { wer -> KartenAuswertung.transportWeg(k,a.feld,wer.id,s.konflikte)
            ?.let { Triple(it.start,it.hauptbahnhof,it.anschlussStaerke) } })
        if(schluessel in cache) return cache[schluessel]
        // Die Vorschau braucht tatsaechlich vorhandenes Baumaterial.
        val gebaut=engine.anwenden(s,a).getOrNull()?.zustand ?: return null
        val mehr=(KartenAuswertung.abbauErtrag(gebaut.karte!!,id,gebaut.konflikte).getOrDefault(r,0)-eigenerErtrag).coerceAtLeast(0)
        var bester: BotAbsatzBewertung?=null
        for(kunde in kunden) {
            var probe=gebaut
            var altLieferbar=p.rohstoffe.getOrDefault(r,0).toLong()+2L*(eigenerErtrag-eigenBedarf).coerceAtLeast(0)
            var erloes=Geld.NULL
            var gueltig=true
            var zyklen=0
            repeat(3) { zyklus ->
                if(!gueltig) return@repeat
                if(zyklus==2) {
                    // Ein bereits nachgewiesener Zwei-Zyklen-Bau braucht keine
                    // weitere Prognose. Sonst auch den alten Nettoertrag dieses
                    // dritten Zyklus abziehen, bevor Mehrabsatz bewertet wird.
                    if(erloes>kosten) return@repeat
                    altLieferbar+=(eigenerErtrag-eigenBedarf).coerceAtLeast(0)
                }
                zyklen=zyklus+1
                // Jeder andere Spieler hat genau einen Zug vor dem naechsten
                // eigenen. Die Vorschau erhaelt diese relative Reihenfolge.
                probe=naechsterEpizug(probe,kunde.id) ?: run { gueltig=false; return@repeat }
                probe=naechsterEpizug(probe,id) ?: run { gueltig=false; return@repeat }
                val ziel=probe.spieler.single { it.id==kunde.id }
                val lieferant=probe.spieler.single { it.id==id }
                val netto=(bedarf(probe.karte!!,kunde.id)-KartenAuswertung.abbauErtrag(probe.karte!!,kunde.id,probe.konflikte).getOrDefault(r,0)).coerceAtLeast(0)
                val q=minOf(mehr,(netto-ziel.rohstoffe.getOrDefault(r,0)).coerceAtLeast(0),lieferant.rohstoffe.getOrDefault(r,0))
                if(q==0) return@repeat
                val preis=BotPreisAuswertung.fairerGesamtpreis(probe,id,r,q)
                    ?: BotPreisAuswertung.fairerGesamtpreis(probe,kunde.id,r,q) ?: run { gueltig=false; return@repeat }
                val limit=BotPreisAuswertung.fairerGesamtpreis(probe,kunde.id,r,q)
                if(limit==null || preis>limit || ziel.geldkonto-preis<strategie.freiwilligeGeldReserve(probe,kunde.id)) {
                    gueltig=false; return@repeat
                }
                if(probe.handelsAngebote.any { alt -> alt.status==HandelsAngebotStatus.OFFEN &&
                    (alt.empfaenger==null || alt.empfaenger==kunde.id) && alt.angeboteneRohstoffe==mapOf(r to q) &&
                    alt.geforderteRohstoffe.isEmpty() && alt.angebotenerGeldbetrag==Geld.NULL && alt.geforderterGeldbetrag<preis &&
                    engine.pruefe(probe,SpielAktion.HandelsangebotAnnehmen(kunde.id,alt.id)).isSuccess }) {
                    gueltig=false; return@repeat
                }
                val nr=probe.naechsteAngebotsNummer
                val angebot=SpielAktion.HandelsangebotErstellen(id,kunde.id,angeboteneRohstoffe=mapOf(r to q),geforderterGeldbetrag=preis)
                probe=engine.anwenden(probe,angebot).getOrNull()?.zustand ?: run { gueltig=false; return@repeat }
                probe=engine.anwenden(probe,SpielAktion.HandelsangebotAnnehmen(kunde.id,HandelsAngebotId(nr)))
                    .getOrNull()?.zustand ?: run { gueltig=false; return@repeat }
                val alt=minOf(altLieferbar,q.toLong()); altLieferbar-=alt
                erloes+=Geld.cent(preis.centWert*(q-alt).toBigInteger()/q.toBigInteger())
            }
            // Bereits vorhandener Vorrat und alter Nettoertrag tragen keine
            // neuen Baukosten. Nur nachweisbarer Mehrabsatz darf sie amortisieren.
            if(gueltig && erloes>kosten) {
                val punkte=(erloes.centWert/BigInteger.TEN).min(BigInteger.valueOf(2000)).toInt()
                if(punkte>0 && punkte>(bester?.punkte ?: 0)) bester=BotAbsatzBewertung(punkte,erloes,kosten,zyklen,kunde.id)
            }
        }
        cache[schluessel]=bester
        return bester
    }
}
