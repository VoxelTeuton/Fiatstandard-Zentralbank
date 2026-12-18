package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.*
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import java.util.ArrayDeque

/** Ein Kauf, Holzverarbeitung, Brenner und höchstens zwei weitere Versorgungsbauten.
 * Nur der erste reale Schritt wird gewählt; Zwischenprozüge laufen auf Kopien. */
internal class BotIndustrieStartPlaner {
    private val engine=StandardSpielEngine(false)
    fun versorgungsReserve(s: SpielZustand,id: SpielerId): Map<Rohstoff,Int> {
        val k=s.karte ?: return emptyMap()
        if(s.spielabschnitt!=Spielabschnitt.REGULAER || id in s.ausgeschiedeneSpieler ||
            s.aktiverSpieler==id && s.zugStatus?.phase==ZugPhase.Prozug) return emptyMap()
        val bestand=s.spieler.single { it.id==id }.rohstoffe
        val ertrag=WirtschaftsAuswertung.versorgungsErtrag(s, id)
        val werkstaetten = KartenAuswertung.verarbeitungsStandorte(k,id,s.konflikte)
        val kapazitaet = werkstaetten.filter { it.typ == BauteilTyp.SCHREINER }.sumOf { it.maximaleLaeufe }
        if (kapazitaet == 0 || ertrag.getOrDefault(Rohstoff.STAMM,0) <= 0 && bestand.getOrDefault(Rohstoff.STAMM,0) <= 0) return emptyMap()
        val orte=KartenAuswertung.verwaltungsStandorte(k,id)
        val bedarf=orte.flatMap { it.bedarf.entries }.groupBy({it.key},{it.value}).mapValues { it.value.sum() }
        val fehlt=bedarf.filter { (r,q) -> ertrag.getOrDefault(r,0)<q }
        if(fehlt.isEmpty() || fehlt.keys.any { it!=Rohstoff.NAHRUNG && it!=Rohstoff.KOHLE }) return emptyMap()
        val lokal=KartenAuswertung.abbauErtragNachVerwaltungsstandort(k,id,s.konflikte)
        val netto=orte.flatMap { ort -> ort.bedarf.map { (r,q) -> r to (q-lokal[ort.ecke].orEmpty().getOrDefault(r,0)).coerceAtLeast(0) } }
            .groupBy({it.first},{it.second}).mapValues { it.value.sum() }
        if(netto.none { (r,q) -> q>0 && bestand.getOrDefault(r,0)>q }) return emptyMap()
        val brenner=werkstaetten.filter { it.typ==BauteilTyp.ZIEGELBRENNER }
        if(brenner.isEmpty()) return emptyMap()
        // Günstige Obergrenze vor der Engine-Suche: zwei Zyklen eigener Abbau
        // plus höchstens zwei Brennerzyklen können keine weiteren Mittel erzeugen.
        val bauten=fehlt.size.toLong()
        val staemme = bestand.getOrDefault(Rohstoff.STAMM,0).toLong() + 2L * ertrag.getOrDefault(Rohstoff.STAMM,0)
        val bretter = bestand.getOrDefault(Rohstoff.BRETTER,0) + minOf(staemme,2L*kapazitaet) * BauteilTyp.SCHREINER.ertrag.getValue(Rohstoff.BRETTER)
        val lehm=bestand.getOrDefault(Rohstoff.LEHM,0).toLong()+2L*ertrag.getOrDefault(Rohstoff.LEHM,0)
        val ziegel=bestand.getOrDefault(Rohstoff.ZIEGEL,0).toLong()+minOf(lehm,2L*brenner.sumOf { it.maximaleLaeufe })
        if(bretter<bauten*BauteilTyp.VIEHHOF.kosten.getValue(Rohstoff.BRETTER) ||
            ziegel<bauten*BauteilTyp.VIEHHOF.kosten.getValue(Rohstoff.ZIEGEL) ||
            !versorgungsFolge(s,id,2,0,bedarf,mindestProduktion=0)) return emptyMap()
        // Nur vorhandene Übergangsvorräte schützen, keinen zusätzlichen Kaufbedarf erzeugen.
        return netto.mapValues { (r,q) -> minOf(bestand.getOrDefault(r,0),q*2) }
    }
    fun planen(s: SpielZustand,id: SpielerId,aktionen: List<SpielAktion>): Pair<SpielAktion,Pair<Int,String>>? {
        if(s.spielabschnitt!=Spielabschnitt.REGULAER || s.aktiverSpieler!=id || s.zugStatus?.phase==ZugPhase.Prozug ||
            s.karte==null || aktionen.none { it is SpielAktion.AnlageErrichten }) return null
        val p=s.spieler.single { it.id==id }
        if(p.rohstoffe.getOrDefault(Rohstoff.LEHM,0)<2 || p.rohstoffe.getOrDefault(Rohstoff.BRETTER,0)<3 ||
            p.rohstoffe.getOrDefault(Rohstoff.ZIEGEL,0)<2) return null
        val k=requireNotNull(s.karte)
        val ertrag=WirtschaftsAuswertung.versorgungsErtrag(s, id)
        val bedarf=KartenAuswertung.verwaltungsStandorte(k,id).flatMap { it.bedarf.entries }
            .groupBy({it.key},{it.value}).mapValues { it.value.sum() }
        if(bedarf.isEmpty() || bedarf.all { (r,q) -> ertrag.getOrDefault(r,0)>=q } ||
            p.rohstoffe.getOrDefault(Rohstoff.LEHM,0)<2 ||
            KartenAuswertung.verarbeitungsStandorte(k,id,s.konflikte).any { it.typ==BauteilTyp.ZIEGELBRENNER }) return null
        val typen = buildList {
            // Gelagerte Stämme können die ersten beiden Versorgungsbauten finanzieren.
            val noetig = 2 * BauteilTyp.VIEHHOF.kosten.getValue(Rohstoff.BRETTER)
            val verfuegbar = p.rohstoffe.getOrDefault(Rohstoff.STAMM, 0).toLong() * BauteilTyp.SCHREINER.ertrag.getValue(Rohstoff.BRETTER)
            if (ertrag.getOrDefault(Rohstoff.STAMM,0) == 0 && verfuegbar < noetig) add(BauteilTyp.FOERSTER)
            if (KartenAuswertung.verarbeitungsStandorte(k,id,s.konflikte).none { it.typ == BauteilTyp.SCHREINER })
                add(BauteilTyp.SCHREINER)
            add(BauteilTyp.ZIEGELBRENNER)
        }
        if(typen.flatMap { it.kosten.entries }.groupBy({it.key},{it.value}).any { (r,q) -> p.rohstoffe.getOrDefault(r,0)<q.sum() }) return null
        val strategie=BotStrategie()
        val geldReserve=strategie.freiwilligeGeldReserve(s,id)
        if(p.geldkonto<geldReserve) return null
        fun beweis(stand: SpielZustand): SpielAktion? {
            var probe=stand
            var erste: SpielAktion?=null
            for(typ in typen) {
                val a=bauten(probe,id,typ).firstOrNull() ?: return null
                if(erste==null) erste=a
                probe=engine.anwenden(probe,a).getOrNull()?.zustand ?: return null
            }
            if (s.einzelzug) {
                val frei = probe.frei(id)
                return erste?.takeIf {
                    !frei.geld.istNegativ() && frei.rohstoffe.values.none { q -> q < 0 } &&
                        bedarf.all { (r, q) -> frei.rohstoffe.getOrDefault(r, 0) + ertrag.getOrDefault(r, 0) >= q }
                }
            }
            return erste?.takeIf { versorgungsFolge(probe,id,2,0,bedarf) }
        }
        fun ergebnis(a: SpielAktion)=a to (6600 to
            "Ziegelproduktion mit geprüften Baukosten und Versorgungsreserven aufbauen.")
        beweis(s)?.takeIf { it in aktionen }?.let { return ergebnis(it) }
        val kaeufe = aktionen.filter { a -> when(a) {
            is SpielAktion.HandelsangebotErstellen -> a.geforderteRohstoffe.keys==setOf(Rohstoff.KOHLE) &&
                a.angeboteneRohstoffe.isEmpty() && a.geforderterGeldbetrag==Geld.NULL && a.angebotenerGeldbetrag>Geld.NULL &&
                s.spieler.any { it.id==a.empfaenger && it.steuerung==SpielerSteuerung.BOT && it.id !in s.ausgeschiedeneSpieler }
            is SpielAktion.HandelsangebotAnnehmen -> s.handelsAngebote.single { it.id==a.angebot }.let {
                it.angeboteneRohstoffe.keys==setOf(Rohstoff.KOHLE) && it.geforderteRohstoffe.isEmpty() &&
                    it.angebotenerGeldbetrag==Geld.NULL && it.geforderterGeldbetrag>Geld.NULL }
            else -> false
        } }.sortedBy(AktionsAuswertung::aktionsSchluessel).take(12)
        for(a in kaeufe) {
            val (q,kosten)=when(a) {
                is SpielAktion.HandelsangebotErstellen -> a.geforderteRohstoffe.getValue(Rohstoff.KOHLE) to a.angebotenerGeldbetrag
                is SpielAktion.HandelsangebotAnnehmen -> s.handelsAngebote.single { it.id==a.angebot }.let {
                    it.angeboteneRohstoffe.getValue(Rohstoff.KOHLE) to it.geforderterGeldbetrag }
                else -> continue
            }
            if(q !in 1..6 || p.geldkonto-kosten<geldReserve ||
                BotPreisAuswertung.fairerGesamtpreis(s,id,Rohstoff.KOHLE,q)?.let { kosten<=it }!=true) continue
            var probe=engine.anwenden(s,a).getOrNull()?.zustand ?: continue
            if(a is SpielAktion.HandelsangebotErstellen) {
                val angebot=probe.handelsAngebote.singleOrNull { it.id !in s.handelsAngebote.map { alt -> alt.id } } ?: continue
                val partner=requireNotNull(a.empfaenger)
                val annahme=SpielAktion.HandelsangebotAnnehmen(partner,angebot.id)
                if(strategie.entscheiden(probe,partner,listOf(annahme,SpielAktion.HandelsangebotAblehnen(partner,angebot.id)))?.aktion!=annahme) continue
                probe=engine.anwenden(probe,annahme).getOrNull()?.zustand ?: continue
            }
            if(beweis(probe)!=null) return ergebnis(a)
        }
        return null
    }

    private fun bauten(s: SpielZustand,id: SpielerId,typ: BauteilTyp): List<SpielAktion.AnlageErrichten> {
        val k=s.karte!!
        val felder=k.baufelder(id, s.konflikte)
        val planer=BotBauPlaner(s,s.spieler.single { it.id==id })
        return felder.asSequence().filter { it in k.landNachPosition && it !in k.belegung.felderNachPosition }
            .map { SpielAktion.AnlageErrichten(id,it,FeldAnlage.Wirtschaftsregion(typ)) }
            .mapNotNull { a -> planer.bewerten(a)?.let { a to it.first } }.take(12)
            .sortedWith(compareByDescending<Pair<SpielAktion.AnlageErrichten,Int>> { it.second }
                .thenBy { AktionsAuswertung.aktionsSchluessel(it.first) }).take(2).map { it.first }.toList()
    }

    private fun versorgungsFolge(s: SpielZustand,id: SpielerId,rest: Int,produziert: Int,bedarf: Map<Rohstoff,Int>,mindestProduktion: Int=2): Boolean {
        val folge=naechsterProzug(s,id) ?: return false
        val stand=folge.first
        val menge=produziert+folge.second
        val ertrag=WirtschaftsAuswertung.versorgungsErtrag(stand, id)
        if(bedarf.all { (r,q) -> ertrag.getOrDefault(r,0)>=q }) return menge>=mindestProduktion
        if(rest==0) return false
        for(typ in listOf(BauteilTyp.VIEHHOF,BauteilTyp.ANGLER,BauteilTyp.KOHLEMINE)) {
            if(stand.karte!!.rezept(typ).ertrag.none { (r,_) -> ertrag.getOrDefault(r,0)<bedarf.getOrDefault(r,0) }) continue
            for(a in bauten(stand,id,typ)) {
                val neu=engine.anwenden(stand,a).getOrNull()?.zustand ?: continue
                if(versorgungsFolge(neu,id,rest-1,menge,bedarf,mindestProduktion)) return true
            }
        }
        return false
    }

    private fun naechsterProzug(s: SpielZustand,id: SpielerId): Pair<SpielZustand,Int>? {
        val zug=s.zugStatus ?: return null
        if(zug.zugId==Long.MAX_VALUE || s.rundenzähler==Int.MAX_VALUE) return null
        val nr=zug.zugId+1
        val runde=if(s.spieler.indexOfFirst { it.id==id }>s.spieler.indexOfFirst { it.id==s.aktiverSpieler }) s.rundenzähler else s.rundenzähler+1
        var stand=s.copy(rundenzähler=runde,aktiverSpieler=id,zugHandel=emptyMap(),zugStatus=ZugStatus(nr,id,ZugPhase.Prozug))
        stand=engine.anwenden(stand,SpielAktion.ProzugBeginnen(nr)).getOrNull()?.zustand ?: return null
        val offen=ArrayDeque<SpielZustand>(); offen.add(stand)
        val besucht=mutableSetOf(stand.zugStatus!!.prozug.versorgteStandorte)
        var versorgt: SpielZustand?=null
        repeat(256) {
            if(versorgt!=null || offen.isEmpty()) return@repeat
            val kandidat=offen.removeFirst()
            val status=kandidat.zugStatus!!.prozug
            val rest=status.verwaltungsVerpflichtungen.filter { it.id !in status.versorgteStandorte }
            if(rest.isEmpty()) versorgt=kandidat else for(pflicht in rest) {
                val neu=engine.anwenden(kandidat,SpielAktion.VerwaltungsstandortVersorgen(nr,pflicht.id.ecke)).getOrNull()?.zustand ?: continue
                if(besucht.add(neu.zugStatus!!.prozug.versorgteStandorte)) offen.add(neu)
            }
        }
        stand=versorgt ?: return null
        val prozug=stand.zugStatus!!.prozug
        for(pflicht in prozug.verbindlichkeiten.filter { it.id !in prozug.beglicheneVerbindlichkeiten })
            stand=engine.anwenden(stand,SpielAktion.VerbindlichkeitBegleichen(nr,pflicht.id)).getOrNull()?.zustand ?: return null
        stand = engine.bretterVorschau(stand)
        var produziert=0
        for(ort in ProzugAuswertung.plan(stand,false)?.produktionsStandorte.orEmpty().filter { it.ertragJeLauf.keys==setOf(Rohstoff.ZIEGEL) }) {
            val laeufe=minOf(ort.mitBestandMoeglicheLaeufe,ort.verbleibendeLaeufe)
            if(laeufe<=0) continue
            val neu=engine.anwenden(stand,SpielAktion.VerarbeitungAusfuehren(nr,ort.standort.feld,laeufe)).getOrNull() ?: return null
            stand=neu.zustand; produziert+=laeufe*ort.ertragJeLauf.getValue(Rohstoff.ZIEGEL)
        }
        return engine.anwenden(stand,SpielAktion.ProzugAbschliessen(nr)).getOrNull()?.zustand?.let { it to produziert }
    }
}
