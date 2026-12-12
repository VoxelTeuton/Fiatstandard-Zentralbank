package de.teutonstudio.zentralbank.simulation

import de.teutonstudio.zentralbank.anwendung.*
import de.teutonstudio.zentralbank.referenz.BotStrategie as ReferenzStrategie
import de.teutonstudio.zentralbank.referenz.BotAktionsAuswahl as ReferenzAuswahl
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.MarktAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.BotPreisAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.AussenhandelsAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import org.junit.Assert.*
import org.junit.Test

/** Nur eine Strategie pro Paar austauschen; Start, Gegner und Regeln einfrieren. */
class BotGegnerVergleichTest {
    private data class Ausgang(val runde: Int,val schritte: Int,val tote: Map<SpielerId,Int>,
        val konten: Map<SpielerId,Geld>,val gewinner: SpielerId?,val stand: SpielZustand,val ausfallStaende: Map<SpielerId,SpielZustand>,val holzVorgezogen: Boolean)
    private fun lagerWert(s: SpielZustand,id: SpielerId): Geld? {
        var wert=Geld.NULL
        for((r,q) in s.spieler.single { it.id==id }.rohstoffe) if(q>0) {
            val preis=MarktAuswertung.aktuellerPreis(s,r) ?: return null
            wert+=preis*q
        }
        return wert
    }
    private fun sachWert(s: SpielZustand,id: SpielerId): Geld? =
        MarktAuswertung.spielerBewertung(s,id).takeIf { it.vollstaendig }?.bekannterWert
    private fun nominalSchuld(s: SpielZustand,id: SpielerId): Geld {
        val selbst=s.spieler.single { it.id==id }.anleihen
        return s.anleihen.values.filter { it.emittent==id && it.id !in selbst }
            .fold(Geld.NULL) { summe,a -> summe+a.nennwert }
    }
    private fun frueherKohleHafen(s: SpielZustand,id: SpielerId): Pair<SpielZustand,List<SpielAktion>>? {
        val engine=de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine(false)
        val k=requireNotNull(s.karte);val ziel=KartenEcke(-12,-4)
        val hbf=k.belegung.ecken.single { it.besitzer==id && it.typ==EckGebaeudeTyp.HAUPTBAHNHOF }.position
        val land=k.landNachPosition.keys
        val graph=land.flatMap { it.kanten() }.distinct().filter { e ->
            angrenzendeFelder(e).all { it in land } && !k.istSpezialfeldInnenkante(e) }
            .sortedWith(compareBy({it.anfang},{it.ende}))
            .flatMap { listOf(it.anfang to it,it.ende to it) }.groupBy({it.first},{it.second})
        val vorher=mutableMapOf<KartenEcke,Pair<KartenEcke,KartenKante>>()
        val besucht=mutableSetOf(hbf);val offen=java.util.ArrayDeque<KartenEcke>();offen.add(hbf)
        while(offen.isNotEmpty()) {
            val e=offen.removeFirst()
            for(kante in graph[e].orEmpty()) {
                val n=if(kante.anfang==e) kante.ende else kante.anfang
                if(besucht.add(n)) { vorher[n]=e to kante;offen.add(n) }
            }
        }
        if(ziel !in besucht) return null
        val weg=mutableListOf<KartenKante>();var e=ziel
        while(e!=hbf) { val (v,kante)=vorher.getValue(e);weg.add(0,kante);e=v }
        println("BOT_FRUEHHAFEN_ROUTE schienen=${weg.size} weg=$weg")
        var probe=s;val aktionen=mutableListOf<SpielAktion>();val referenz=ReferenzStrategie()
        val bedarf=mapOf(Rohstoff.HOLZ to weg.size+1,Rohstoff.STAHL to weg.size+2,Rohstoff.ZIEGEL to 2)
        for((r,q) in bedarf) while(probe.spieler.single { it.id==id }.rohstoffe.getOrDefault(r,0)<q) {
            var gekauft=false
            for(partner in probe.spieler.filter { it.id!=id && it.steuerung==SpielerSteuerung.BOT && it.id !in probe.ausgeschiedeneSpieler }.sortedBy { it.id.wert }) {
                if(partner.rohstoffe.getOrDefault(r,0)<1) continue
                val preis=BotPreisAuswertung.fairerGesamtpreis(probe,id,r,1) ?: continue
                val anfrage=SpielAktion.HandelsangebotErstellen(id,partner.id,geforderteRohstoffe=mapOf(r to 1),angebotenerGeldbetrag=preis)
                val angebot=engine.anwenden(probe,anfrage).getOrNull()?.zustand ?: continue
                val angebotId=HandelsAngebotId(probe.naechsteAngebotsNummer)
                val ja=SpielAktion.HandelsangebotAnnehmen(partner.id,angebotId)
                val nein=SpielAktion.HandelsangebotAblehnen(partner.id,angebotId)
                val antwort=referenz.entscheiden(angebot,partner.id,listOf(ja,nein))?.aktion
                println("BOT_FRUEHHAFEN_LIEFERANT ware=$r partner=${partner.id} preis=$preis bestand=${partner.rohstoffe.getOrDefault(r,0)} antwort=$antwort")
                if(antwort!=ja) continue
                val danach=engine.anwenden(angebot,ja).getOrNull()?.zustand ?: continue
                probe=danach;aktionen+=anfrage;aktionen+=ja;gekauft=true;break
            }
            if(!gekauft) {
                println("BOT_FRUEHHAFEN_FEHLT ware=$r ziel=$q bestand=${probe.spieler.single { it.id==id }.rohstoffe.getOrDefault(r,0)} konto=${probe.spieler.single { it.id==id }.geldkonto}")
                return null
            }
        }
        for(a in weg.map { SpielAktion.SchieneBauen(id,it) }+SpielAktion.EckGebaeudeBauen(id,ziel,EckGebaeudeTyp.HAFEN)) {
            val ergebnis=engine.anwenden(probe,a)
            probe=ergebnis.getOrNull()?.zustand ?: run {
                println("BOT_FRUEHHAFEN_ILLEGAL aktion=$a fehler=${ergebnis.exceptionOrNull()?.message}");return null
            }
            aktionen+=a
        }
        println("BOT_FRUEHHAFEN_GEBAUT schritte=${aktionen.size} konto=${probe.spieler.single { it.id==id }.geldkonto} bestand=${probe.spieler.single { it.id==id }.rohstoffe}")
        return probe to aktionen
    }
    private fun kohleHafenAusbauen(s: SpielZustand,id: SpielerId,minen: Int=2,nahrungBauen: Boolean=false): Pair<SpielZustand,List<SpielAktion>>? {
        val engine=de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine(false)
        var probe=s;val aktionen=mutableListOf<SpielAktion>();val ziel=KartenEcke(-12,-4)
        fun anwenden(a: SpielAktion): Boolean {
            val ergebnis=engine.anwenden(probe,a)
            probe=ergebnis.getOrNull()?.zustand ?: run {
                println("BOT_FRUEHHAFEN_AUSBAU_ILLEGAL aktion=$a fehler=${ergebnis.exceptionOrNull()?.message}");return false
            }
            aktionen+=a;return true
        }
        val benoetigt=mapOf(Rohstoff.HOLZ to 2+3*minen+(if(nahrungBauen) 3 else 0),Rohstoff.STAHL to 4,
            Rohstoff.ZIEGEL to 3+2*minen+(if(nahrungBauen) 2 else 0),
            Rohstoff.NAHRUNG to (if(nahrungBauen) 7 else 10),Rohstoff.KOHLE to (if(minen==1) 4 else 6),Rohstoff.SCHWEROEL to 4)
        for((r,q) in benoetigt) {
            val fehlt=(q-probe.spieler.single { it.id==id }.rohstoffe.getOrDefault(r,0)).coerceAtLeast(0)
            if(fehlt==0) continue
            val preis=AussenhandelsAuswertung.gesamtpreis(probe,id,r,fehlt,AussenhandelsArt.IMPORT)
            while(probe.spieler.single { it.id==id }.geldkonto<preis) {
                val p=probe.spieler.single { it.id==id }
                val verkauf=p.rohstoffe.filter { (ware,n) -> n>benoetigt.getOrDefault(ware,0) && probe.marktpreise[ware]?.let { it>Geld.NULL }==true }
                    .map { (ware,_) -> SpielAktion.MitAuslandHandeln(id,ware,1,AussenhandelsAuswertung.gesamtpreis(probe,id,ware,1,AussenhandelsArt.EXPORT),AussenhandelsArt.EXPORT) }
                    .filter { it.preis>Geld.NULL }.maxByOrNull { it.preis } ?: run {
                        println("BOT_FRUEHHAFEN_AUSBAU_GELD ware=$r preis=$preis konto=${p.geldkonto}");return null
                    }
                if(!anwenden(verkauf)) return null
            }
            if(!anwenden(SpielAktion.MitAuslandHandeln(id,r,fehlt,preis,AussenhandelsArt.IMPORT))) return null
        }
        if(!anwenden(SpielAktion.EckGebaeudeAufwerten(id,ziel,EckGebaeudeTyp.GROSSHAFEN))) return null
        val k=probe.karte!!
        val felder=KartenAuswertung.felderImEinzugsgebiet(k,ziel,2).filter {
            k.vorkommenAn(it)==VorkommensArt.KOHLE && it !in k.belegung.felderNachPosition }
            .sortedWith(compareBy({it.zeile},{it.spalte},{it.haelfte})).take(minen)
        if(felder.size!=minen) return null
        for(f in felder) if(!anwenden(SpielAktion.AnlageErrichten(id,f,FeldAnlage.Wirtschaftsregion(BauteilTyp.KOHLEMINE)))) return null
        if(nahrungBauen) {
            val farm=AktionsAuswertung.erlaubteAktionenVomTyp(probe,id,SpielAktion.AnlageErrichten::class).aktionen.filterIsInstance<SpielAktion.AnlageErrichten>()
                .filter { it.anlage==FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF) }
                .maxByOrNull { KartenAuswertung.transportWeg(probe.karte!!,it.feld,id,probe.konflikte)?.anschlussStaerke ?: 0 } ?: return null
            if(!anwenden(farm)) return null
        }
        println("BOT_FRUEHHAFEN_AUSBAU schritte=${aktionen.size} konto=${probe.spieler.single { it.id==id }.geldkonto} bestand=${probe.spieler.single { it.id==id }.rohstoffe} ertrag=${KartenAuswertung.abbauErtrag(probe.karte!!,id,probe.konflikte)}")
        return probe to aktionen
    }
    /** Isolierter Gegenversuch; alle Finanzierungsschritte werden mit der Engine
     * ausgefuehrt, bevor die vorhandene Handelsverbindung abgerissen wird. */
    private fun hafenVerlegung(s: SpielZustand,id: SpielerId,zyklen: Int=2): Pair<SpielZustand,List<SpielAktion>>? {
        val engine=de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine(false)
        var probe=s
        val aktionen=mutableListOf<SpielAktion>()
        fun anwenden(a: SpielAktion): Boolean {
            val ergebnis=engine.anwenden(probe,a)
            val neu=ergebnis.getOrNull()?.zustand ?: run {
                println("BOT_HAFENVERLEGUNG_ABBRUCH aktion=$a fehler=${ergebnis.exceptionOrNull()?.message}")
                return false
            }
            probe=neu;aktionen+=a;return true
        }
        val k=s.karte ?: return null
        val alt=KartenEcke(-10,-4);val ziel=KartenEcke(-12,-4)
        if(k.belegung.ecken.none { it.besitzer==id && it.position==alt && it.typ==EckGebaeudeTyp.HAFEN }) return null
        val land=k.landNachPosition.keys
        val gleise=k.belegung.kanten.filter { it.zustand==BauwerkZustand.INTAKT }.map { it.position }.toSet()
        val grad=gleise.flatMap { listOf(it.anfang,it.ende) }.groupingBy { it }.eachCount()
        val bahnhoefe=k.belegung.ecken.filter { it.besitzer==id && it.zustand==BauwerkZustand.INTAKT }.map { it.position }.toSet()
        val graph=land.flatMap { it.kanten() }.distinct().filter { e -> angrenzendeFelder(e).all { it in land } && !k.istSpezialfeldInnenkante(e) }
            .flatMap { listOf(it.anfang to it,it.ende to it) }.groupBy({it.first},{it.second})
        val hbf=k.belegung.ecken.single { it.besitzer==id && it.typ==EckGebaeudeTyp.HAUPTBAHNHOF }.position
        val kosten=mutableMapOf(hbf to 0);val vorher=mutableMapOf<KartenEcke,Pair<KartenEcke,KartenKante>>()
        val offen=java.util.ArrayDeque<KartenEcke>();offen.add(hbf)
        while(offen.isNotEmpty()) {
            val e=offen.removeFirst()
            for(kante in graph[e].orEmpty()) {
                // Vorhandene Durchgangsgleise erlauben ohne Bahnhof keine
                // dritte Richtung. Die reine Geometriediagnose ignoriert dies.
                if(kante !in gleise && listOf(kante.anfang,kante.ende).any { grad.getOrDefault(it,0)>=2 && it !in bahnhoefe }) continue
                val n=if(kante.anfang==e) kante.ende else kante.anfang
                val preis=kosten.getValue(e)+if(kante in gleise) 0 else 1
                if(preis<(kosten[n] ?: Int.MAX_VALUE)) {
                    kosten[n]=preis;vorher[n]=e to kante
                    if(kante in gleise) offen.addFirst(n) else offen.addLast(n)
                }
            }
        }
        if(ziel !in kosten) return null
        val weg=mutableListOf<KartenKante>();var e=ziel
        while(e!=hbf) { val (v,kante)=vorher.getValue(e);if(kante !in gleise) weg.add(0,kante);e=v }
        println("BOT_HAFENVERLEGUNG_ROUTE schienen=${weg.size} weg=$weg")
        val kohle=KartenAuswertung.felderImEinzugsgebiet(k,ziel,2).filter {
            k.vorkommenAn(it)==VorkommensArt.KOHLE && it !in k.belegung.felderNachPosition }.sortedWith(
                compareBy({it.zeile},{it.spalte},{it.haelfte})).take(2)
        if(kohle.size!=2) return null
        // Hafen + Aufwertung + zwei Minen + fehlende Schienen; zusätzlich
        // Verwaltungszyklen ohne vorweggenommenen Abbauertrag.
        val benoetigt=mapOf(Rohstoff.HOLZ to weg.size+9,Rohstoff.STAHL to weg.size+6,
            Rohstoff.ZIEGEL to 9,Rohstoff.NAHRUNG to 5*zyklen,Rohstoff.KOHLE to 3*zyklen,Rohstoff.SCHWEROEL to 2*zyklen)
        for((r,q) in benoetigt) {
            val fehlt=(q-probe.spieler.single { it.id==id }.rohstoffe.getOrDefault(r,0)).coerceAtLeast(0)
            if(fehlt==0) continue
            val preis=AussenhandelsAuswertung.gesamtpreis(probe,id,r,fehlt,AussenhandelsArt.IMPORT)
            while(probe.spieler.single { it.id==id }.geldkonto<preis) {
                val p=probe.spieler.single { it.id==id }
                val verkauf=p.rohstoffe.filter { (ware,n) -> n>benoetigt.getOrDefault(ware,0) && probe.marktpreise[ware]?.let { it>Geld.NULL }==true }
                    .map { (ware,_) -> SpielAktion.MitAuslandHandeln(id,ware,1,AussenhandelsAuswertung.gesamtpreis(probe,id,ware,1,AussenhandelsArt.EXPORT),AussenhandelsArt.EXPORT) }
                    .filter { it.preis>Geld.NULL }.maxByOrNull { it.preis } ?: run {
                        println("BOT_HAFENVERLEGUNG_GELD fehlt=$r menge=$fehlt preis=$preis konto=${p.geldkonto} bestand=${p.rohstoffe} schritte=${aktionen.size}")
                        return null
                    }
                if(!anwenden(verkauf)) return null
            }
            if(!anwenden(SpielAktion.MitAuslandHandeln(id,r,fehlt,preis,AussenhandelsArt.IMPORT))) return null
        }
        for(kante in weg) if(!anwenden(SpielAktion.SchieneBauen(id,kante))) return null
        if(!anwenden(SpielAktion.BelegungAbreissen(id,KartenOrt.Ecke(alt)))) return null
        if(!anwenden(SpielAktion.EckGebaeudeBauen(id,ziel,EckGebaeudeTyp.HAFEN))) return null
        if(!anwenden(SpielAktion.EckGebaeudeAufwerten(id,ziel,EckGebaeudeTyp.GROSSHAFEN))) return null
        for(feld in kohle) if(!anwenden(SpielAktion.AnlageErrichten(id,feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.KOHLEMINE)))) return null
        println("BOT_HAFENVERLEGUNG schritte=${aktionen.size} konto=${probe.spieler.single { it.id==id }.geldkonto} bestand=${probe.spieler.single { it.id==id }.rohstoffe} ertrag=${KartenAuswertung.abbauErtrag(probe.karte!!,id,probe.konflikte)}")
        return probe to aktionen
    }
    private fun spielen(start: SpielZustand,neuerSitz: SpielerId?,grenze: Int,trace: SpielerId?=null,holzAbNahrung: Int?=null,kohleZyklen: Int?=null,importgeldFrueh: Boolean=false,fruehHafen: Boolean=false,ausbauFrueh: Boolean=true,gemischterAusbau: Boolean=false,raffinerieAbNahrung: Int?=null): Ausgang {
        val sitzung=SpielSitzung(start)
        val alt=ReferenzStrategie(); val neu=BotStrategie();var holzVorgezogen=false
        val fruehPlan=java.util.ArrayDeque<SpielAktion>();var fruehBegonnen=false
        var raffinerieVorgezogen=false
        val bots=BotKoordinator(sitzung,entscheide={ s,id,aktionen,ausgeschlossen ->
            var auswahl=aktionen
            var kohleZiel=0
            if(kohleZyklen!=null && id==neuerSitz && s.karte!=null &&
                KartenAuswertung.kannAussenhandelBetreiben(s.karte!!,id,s.konflikte) &&
                KartenAuswertung.abbauErtrag(s.karte!!,id,s.konflikte).getOrDefault(Rohstoff.KOHLE,0)==0) {
                val akut=s.zugStatus?.takeIf { it.spieler==id && it.phase==ZugPhase.Prozug }?.prozug?.let { z -> z.verwaltungsVerpflichtungen.any { it.id !in z.versorgteStandorte } }==true
                if(!akut) {
                    kohleZiel=kohleZyklen*KartenAuswertung.verwaltungsStandorte(s.karte!!,id).sumOf { it.bedarf.getOrDefault(Rohstoff.KOHLE,0) }
                    val frei=s.spieler.single { it.id==id }.rohstoffe.getOrDefault(Rohstoff.KOHLE,0)-kohleZiel
                    auswahl=aktionen.filter { a ->
                        val abgabe=when(a) {
                            is SpielAktion.MitAuslandHandeln -> if(a.art==de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt.EXPORT && a.rohstoff==Rohstoff.KOHLE) a.menge else 0
                            is SpielAktion.HandelsangebotErstellen -> a.angeboteneRohstoffe.getOrDefault(Rohstoff.KOHLE,0)
                            is SpielAktion.HandelsangebotAnnehmen -> s.handelsAngebote.single { it.id==a.angebot }.geforderteRohstoffe.getOrDefault(Rohstoff.KOHLE,0)
                            else -> 0
                        }
                        abgabe==0 || abgabe<=frei
                    }
                }
            }
            var entscheidung=if(id==neuerSitz) neu.entscheiden(s,id,auswahl,ausgeschlossen)
            else {
                // Auch die vom Reservebedarf abhaengigen Tausch- und Paketangebote
                // stammen bei Referenzspielern aus ihrer eingefrorenen Strategie.
                val eigene=if(s.aktiverSpieler==id) ReferenzAuswahl.erlaubteAktionen(s,id) else aktionen
                alt.entscheiden(s,id,eigene,ausgeschlossen)?.let { BotEntscheidung(it.aktion,it.begruendung,it.folgePlan) }
            }
            if(kohleZiel>0 && id==neuerSitz && (entscheidung?.aktion==SpielAktion.ZugBeenden || entscheidung?.aktion is SpielAktion.ProzugAbschliessen)) {
                val p=s.spieler.single { it.id==id }
                if(p.rohstoffe.getOrDefault(Rohstoff.KOHLE,0)<kohleZiel) {
                    val pflicht=s.zugStatus!!.prozug.let { z -> z.verbindlichkeiten.filter { it.id !in z.beglicheneVerbindlichkeiten }.fold(Geld.NULL) { summe,v -> summe+v.betrag } }
                    val importe=auswahl.filterIsInstance<SpielAktion.MitAuslandHandeln>().filter { it.art==de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt.IMPORT && it.rohstoff==Rohstoff.KOHLE && it.menge==1 && AktionsAuswertung.aktionsSchluessel(it) !in ausgeschlossen && p.geldkonto-it.preis>=pflicht }
                    val reserve=neu.reserve(s,id)
                    val exporte=auswahl.filterIsInstance<SpielAktion.MitAuslandHandeln>().filter { it.art==de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt.EXPORT && it.rohstoff!=Rohstoff.KOHLE && it.menge==1 && AktionsAuswertung.aktionsSchluessel(it) !in ausgeschlossen &&
                        p.rohstoffe.getOrDefault(it.rohstoff,0)-1>=reserve.getOrDefault(it.rohstoff,0) }
                    val a=importe.sortedBy(AktionsAuswertung::aktionsSchluessel).firstOrNull() ?: exporte.sortedBy(AktionsAuswertung::aktionsSchluessel).firstOrNull()
                    if(a!=null) entscheidung=BotEntscheidung(a,"Experiment: begrenzten Kohlevorrat rechtzeitig mit echten Importen und freien Exportwaren finanzieren.")
                }
            }
            if(importgeldFrueh && id==neuerSitz && entscheidung?.aktion==SpielAktion.ZugBeenden && s.karte!=null &&
                KartenAuswertung.kannAussenhandelBetreiben(s.karte!!,id,s.konflikte)) {
                val p=s.spieler.single { it.id==id }
                require(s.anleihen.values.none { it.emittent==id })
                val bedarf=KartenAuswertung.verwaltungsStandorte(s.karte!!,id).flatMap { it.bedarf.entries }.groupBy({it.key},{it.value}).mapValues { it.value.sum() }
                val ertrag=KartenAuswertung.abbauErtrag(s.karte!!,id,s.konflikte)
                var geld=Geld.NULL
                for((r,q) in bedarf) {
                    val fehlt=(2*(q-ertrag.getOrDefault(r,0)).coerceAtLeast(0)-p.rohstoffe.getOrDefault(r,0)).coerceAtLeast(0)
                    if(fehlt>0 && MarktAuswertung.aktuellerPreis(s,r)!=null) geld+=AussenhandelsAuswertung.gesamtpreis(s,id,r,1,AussenhandelsArt.IMPORT)*fehlt
                }
                if(p.geldkonto<geld) {
                    val reserve=neu.reserve(s,id)
                    val export=aktionen.filterIsInstance<SpielAktion.MitAuslandHandeln>().filter { it.art==AussenhandelsArt.EXPORT && it.menge==1 && it.preis>Geld.NULL &&
                        AktionsAuswertung.aktionsSchluessel(it) !in ausgeschlossen && p.rohstoffe.getOrDefault(it.rohstoff,0)-1>=maxOf(reserve.getOrDefault(it.rohstoff,0),2*(bedarf.getOrDefault(it.rohstoff,0)-ertrag.getOrDefault(it.rohstoff,0)).coerceAtLeast(0)) }
                        .minByOrNull(AktionsAuswertung::aktionsSchluessel)
                    if(export!=null) entscheidung=BotEntscheidung(export,"Experiment: nur freie Lagerware fuer absehbare Importkosten frueher zu Geld machen.")
                }
            }
            if(holzAbNahrung!=null && id==neuerSitz && !holzVorgezogen && s.rundenzähler==0 &&
                (entscheidung?.aktion as? SpielAktion.AnlageErrichten)?.anlage==FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF) &&
                KartenAuswertung.abbauErtrag(s.karte!!,id,s.konflikte).getOrDefault(Rohstoff.NAHRUNG,0)>=holzAbNahrung) {
                val foerster=aktionen.filterIsInstance<SpielAktion.AnlageErrichten>()
                    .filter { it.anlage==FeldAnlage.Wirtschaftsregion(BauteilTyp.FOERSTER) }
                    .maxByOrNull { KartenAuswertung.transportWeg(s.karte!!,it.feld,id,s.konflikte)?.anschlussStaerke ?: 0 }
                if(foerster!=null) {
                    holzVorgezogen=true
                    entscheidung=BotEntscheidung(foerster,"Experiment: einen legalen Foerster vor genau diesen Farmbau ziehen.")
                    println("BOT_HOLZVERSUCH_EINGRIFF nahrung=$holzAbNahrung aktion=$foerster")
                }
            }
            if(raffinerieAbNahrung!=null && id==neuerSitz && !raffinerieVorgezogen && s.rundenzähler==0 &&
                (entscheidung?.aktion as? SpielAktion.AnlageErrichten)?.anlage==FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF) &&
                KartenAuswertung.abbauErtrag(s.karte!!,id,s.konflikte).getOrDefault(Rohstoff.NAHRUNG,0)>=raffinerieAbNahrung) {
                val raffinerie=aktionen.filterIsInstance<SpielAktion.AnlageErrichten>()
                    .filter { it.anlage==FeldAnlage.Wirtschaftsregion(BauteilTyp.RAFFINERIE) }
                    .maxByOrNull { KartenAuswertung.transportWeg(s.karte!!,it.feld,id,s.konflikte)?.anschlussStaerke ?: 0 }
                if(raffinerie!=null) {
                    raffinerieVorgezogen=true
                    entscheidung=BotEntscheidung(raffinerie,"Experiment: eine legale Raffinerie vor genau diesen Viehhof ziehen.")
                    println("BOT_RAFFINERIE_EINGRIFF nahrung=$raffinerieAbNahrung aktion=$raffinerie staerke=${KartenAuswertung.transportWeg(s.karte!!,raffinerie.feld,id,s.konflikte)?.anschlussStaerke}")
                }
            }
            if(fruehHafen && id==neuerSitz && s.aktiverSpieler==id && s.rundenzähler==0 && s.zugStatus?.phase==ZugPhase.Epizug) {
                if(!fruehBegonnen) {
                    val anfang=requireNotNull(frueherKohleHafen(s,id))
                    val ausbau=if(ausbauFrueh) requireNotNull(kohleHafenAusbauen(anfang.first,id,if(gemischterAusbau) 1 else 2,gemischterAusbau)).second else emptyList()
                    // Partner antworten weiterhin selbst durch den Koordinator.
                    // Die Vorhersage bucht diese Antworten nicht in der Partie.
                    fruehPlan.addAll((anfang.second+ausbau).filterNot { it is SpielAktion.HandelsangebotAnnehmen })
                    fruehBegonnen=true
                }
                if(fruehPlan.isNotEmpty()) entscheidung=BotEntscheidung(fruehPlan.removeFirst(),"Experiment: fruehen Kohlehafen mit echten Lieferungen und finanzierter Aufwertung bauen.")
            }
            if(id==trace && s.zugStatus?.phase==ZugPhase.Epizug && s.rundenzähler==0 && s.spieler.single { it.id==id }.rohstoffe.getOrDefault(Rohstoff.HOLZ,0)==6 && s.spieler.single { it.id==id }.rohstoffe.getOrDefault(Rohstoff.STAHL,0)==6 && s.karte!!.id.contains("europa")) {
                val k=s.karte!!;val land=k.landNachPosition.keys
                val graph=land.flatMap { it.kanten() }.distinct().filter { e -> angrenzendeFelder(e).all { it in land } && !k.istSpezialfeldInnenkante(e) }
                    .flatMap { listOf(it.anfang to it.ende,it.ende to it.anfang) }.groupBy({it.first},{it.second})
                val hbf=k.belegung.ecken.single { it.besitzer==id && it.typ==EckGebaeudeTyp.HAUPTBAHNHOF }.position
                val dist=mutableMapOf(hbf to 0);val queue=java.util.ArrayDeque<KartenEcke>();queue.add(hbf)
                while(queue.isNotEmpty()) { val e=queue.removeFirst();for(n in graph[e].orEmpty()) if(n !in dist) { dist[n]=dist.getValue(e)+1;queue.add(n) } }
                val haefen=dist.filterKeys { e -> KartenAuswertung.istHafenstandort(k,e) && k.belegung.ecken.none { kantenAbstand(it.position,e,2)!=null } }
                val kohle=k.vorkommen.filter { it.art==VorkommensArt.KOHLE }.map { v -> v.position to v.position.ecken().mapNotNull { dist[it] }.minOrNull() }
                println("BOT_KOHLE_DIAG runde=${s.rundenzähler} id=$id hbf=$hbf bestand=${s.spieler.single { it.id==id }.rohstoffe} kuerzesteHaefen=${haefen.entries.sortedBy { it.value }.take(5)} kohle=$kohle legaleKohle=${aktionen.filterIsInstance<SpielAktion.AnlageErrichten>().filter { it.anlage==FeldAnlage.Wirtschaftsregion(BauteilTyp.KOHLEMINE) }}")
            }
            if(id==trace) println("BOT_KONTO_TRACE variante=${if(neuerSitz==null) "referenz" else "neu"} runde=${s.rundenzähler} id=$id konto=${s.spieler.single { it.id==id }.geldkonto} bestand=${s.spieler.single { it.id==id }.rohstoffe} aktion=${entscheidung?.aktion} grund=${entscheidung?.begruendung}")
            if(id==trace && entscheidung?.aktion is SpielAktion.ZahlungsunfaehigkeitFeststellen) {
                val k=s.karte!!
                println("BOT_AUSFALL_DIAG runde=${s.rundenzähler} id=$id ertrag=${KartenAuswertung.abbauErtrag(k,id,s.konflikte)} verwaltung=${KartenAuswertung.verwaltungsStandorte(k,id)} prozug=${s.zugStatus?.prozug} reserve=${neu.reserve(s,id)} gebaeude=${k.belegung.ecken.filter { it.besitzer==id }} verarbeiter=${KartenAuswertung.verarbeitungsStandorte(k,id,s.konflikte)}")
                for(ort in k.belegung.ecken.filter { it.besitzer==id }) println("BOT_AUSFALL_FLAECHEN ort=${ort.position} felder=${KartenAuswertung.felderImEinzugsgebiet(k,ort.position,3).map { f -> listOf(f,k.landNachPosition[f],k.vorkommenAn(f),k.belegung.felderNachPosition[f]?.anlage) }}")
            }
            entscheidung
        })
        val tote=mutableMapOf<SpielerId,Int>(); val ausfallStaende=mutableMapOf<SpielerId,SpielZustand>(); var schritte=0
        while(sitzung.zustand.rundenzähler<grenze && sitzung.zustand.ergebnis==null && schritte<800) {
            assertTrue("Sitz=$neuerSitz Schritt=$schritte: ${sitzung.botFortschritt}",bots.schritt());schritte++
            for(id in sitzung.zustand.ausgeschiedeneSpieler) {
                tote.putIfAbsent(id,sitzung.zustand.rundenzähler)
                ausfallStaende.putIfAbsent(id,sitzung.zustand)
            }
        }
        val s=sitzung.zustand
        assertTrue("Technische Grenze bei $neuerSitz",s.rundenzähler==grenze || s.ergebnis!=null)
        assertFalse(sitzung.botFortschritt.pausiert)
        assertEquals(fruehHafen,fruehBegonnen)
        assertTrue(fruehPlan.isEmpty())
        assertEquals(raffinerieAbNahrung!=null,raffinerieVorgezogen)
        assertEquals(s,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
        return Ausgang(s.rundenzähler,schritte,tote,s.spieler.associate { it.id to it.geldkonto },s.ergebnis?.gewinner,s,ausfallStaende,holzVorgezogen)
    }
    @Test fun kontostandMitVorratUndAnlagenVergleichen() {
        for((seed,sitz) in listOf(2L to "spieler-2",4L to "spieler-1")) {
            val roh=SzenarioKatalog.szenario("generiert-wirtschaft-5").startzustand(seed)
            val start=roh.copy(spieler=roh.spieler.mapIndexed { i,p -> p.copy(steuerung=SpielerSteuerung.BOT,
                botProfil=BotProfil.entries[(i+(seed%3).toInt())%3]) })
            val id=SpielerId(sitz)
            val ausgaenge=mutableListOf<Ausgang>()
            for(neuerSitz in listOf(null,id)) {
                val ergebnis=spielen(start,neuerSitz,12,id)
                ausgaenge+=ergebnis
                assertFalse(id in ergebnis.tote)
                val stand=ergebnis.stand;val k=stand.karte!!
                println("BOT_KONTO_ENDE seed=$seed sitz=$sitz variante=${if(neuerSitz==null) "referenz" else "neu"} konto=${stand.spieler.single { it.id==id }.geldkonto} bestand=${stand.spieler.single { it.id==id }.rohstoffe} abbau=${KartenAuswertung.abbauErtrag(k,id,stand.konflikte)} anlagen=${k.belegung.felder.filter { KartenAuswertung.transportWeg(k,it.position,id,stand.konflikte)!=null }}")
            }
            val alt=ausgaenge[0].stand;val neu=ausgaenge[1].stand
            val vorher=alt.spieler.single { it.id==id };val nachher=neu.spieler.single { it.id==id }
            assertEquals(vorher.rohstoffe+(Rohstoff.HOLZ to (vorher.rohstoffe.getOrDefault(Rohstoff.HOLZ,0)+3)),nachher.rohstoffe)
            val mehrGeld=if(seed==4L) Geld.mark(15) else Geld.NULL
            assertEquals(vorher.geldkonto-Geld.mark(15)+mehrGeld,nachher.geldkonto)
            assertEquals(vorher.geldkonto+requireNotNull(lagerWert(alt,id))+mehrGeld,nachher.geldkonto+requireNotNull(lagerWert(neu,id)))
            assertEquals(sachWert(alt,id),sachWert(neu,id))
            assertEquals(nominalSchuld(alt,id),nominalSchuld(neu,id))
            println("BOT_KONTO_BILANZ seed=$seed sitz=$sitz lagerAlt=${lagerWert(alt,id)} lagerNeu=${lagerWert(neu,id)} sachwert=${sachWert(neu,id)} nominalschuld=${nominalSchuld(neu,id)}")
            for((name,stand) in listOf("referenz" to alt,"neu" to neu)) println("BOT_KONTO_HANDEL seed=$seed sitz=$sitz variante=$name angenommen=${stand.handelsAngebote.filter { it.status==HandelsAngebotStatus.ANGENOMMEN && (it.anbieter==id || it.empfaenger==id) }}")
        }
    }
    @Test fun fruehenEuropaAusfallVorSpaeterenPreisveraenderungenPruefen() {
        val roh=VorlagenSzenario("europa-2-klein.json",SzenarioOptionen(spielerAnzahl=5)).startzustand(0)
        val start=roh.copy(spieler=roh.spieler.mapIndexed { i,p -> p.copy(steuerung=SpielerSteuerung.BOT,botProfil=BotProfil.entries[i%3]) })
        val id=SpielerId("spieler-4")
        for(neu in listOf(null,id)) {
            val ausgang=spielen(start,neu,8,id)
            val tot=ausgang.ausfallStaende[id] ?: ausgang.stand
            for((zeit,s) in listOf("ausfall" to tot,"ende" to ausgang.stand))
                println("BOT_EUROPA_KONTO variante=${if(neu==null) "referenz" else "neu"} zeit=$zeit runde=${s.rundenzähler} konto=${s.spieler.single { it.id==id }.geldkonto} bestand=${s.spieler.single { it.id==id }.rohstoffe} preise=${s.marktpreise} lagerwert=${lagerWert(s,id)}")
            if(neu==null) assertEquals(2,ausgang.tote.getValue(id))
            else assertTrue("Das vollstaendige Importbudget muss den Europa-Ausfall mindestens bis Runde 7 verschieben",(ausgang.tote[id] ?: Int.MAX_VALUE)>=7)
        }
    }
    @Test fun eineEchteStahllieferungKannDenEuropaImporthafenErschliessen() {
        val roh=VorlagenSzenario("europa-2-klein.json",SzenarioOptionen(spielerAnzahl=5)).startzustand(0)
        val start=roh.copy(spieler=roh.spieler.mapIndexed { i,p -> p.copy(steuerung=SpielerSteuerung.BOT,botProfil=BotProfil.entries[i%3]) })
        val id=SpielerId("spieler-4")
        var checkpoint: SpielZustand?=null
        val sitzung=SpielSitzung(start);val strategie=BotStrategie()
        val bots=BotKoordinator(sitzung,entscheide={ stand,wer,aktionen,ausgeschlossen ->
            if(wer==id && stand.zugStatus?.phase==ZugPhase.Epizug) checkpoint=stand
            strategie.entscheiden(stand,wer,aktionen,ausgeschlossen)
        })
        var schritte=0
        while(checkpoint==null && schritte++<100) assertTrue(bots.schritt())
        val stand=requireNotNull(checkpoint)
        val engine=de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine(false)
        val anfrage=strategie.entscheiden(stand,id,ReferenzAuswahl.erlaubteAktionen(stand,id))!!.aktion as SpielAktion.HandelsangebotErstellen
        assertEquals(mapOf(Rohstoff.STAHL to 1),anfrage.geforderteRohstoffe)
        assertEquals(Geld.mark(5),anfrage.angebotenerGeldbetrag)
        val partner=requireNotNull(anfrage.empfaenger)
        var probe=engine.anwenden(stand,anfrage).getOrThrow().zustand
        val annahme=SpielAktion.HandelsangebotAnnehmen(partner,HandelsAngebotId(stand.naechsteAngebotsNummer))
        assertEquals(annahme,strategie.entscheiden(probe,partner,listOf(annahme,SpielAktion.HandelsangebotAblehnen(partner,annahme.angebot)))!!.aktion)
        probe=engine.anwenden(probe,annahme).getOrThrow().zustand
        val plan=de.teutonstudio.zentralbank.referenz.BotHafenPlaner().planen(probe,id,ReferenzAuswahl.erlaubteAktionen(probe,id))
        assertNotNull("Eine echte Stahllieferung soll einen geprueften Importhafen ermoeglichen",plan)
        println("BOT_KOHLE_STAHL hafen=${plan?.hafenBau} schienen=${plan?.schienen} importe=${plan?.importe} rest=${plan?.ergebnis?.spieler?.single { it.id==id }?.geldkonto}")
        val projekt=requireNotNull(plan)
        for(a in projekt.schienen+listOf(requireNotNull(projekt.hafenBau))) probe=engine.anwenden(probe,a).getOrThrow().zustand
        val k=probe.karte!!;val ort=projekt.hafenBau!!.ecke
        for(zyklen in 1..2) {
            val verlegung=hafenVerlegung(probe,id,zyklen)
            println("BOT_HAFENVERLEGUNG_FINANZIERBAR zyklen=$zyklen finanzierbar=${verlegung!=null}")
            assertNull("Das konkrete Projekt darf ohne Finanzierung nicht als ausfuehrbar gelten",verlegung)
        }
        for(p in probe.spieler) {
            val kohle=k.vorkommen.filter { it.art==VorkommensArt.KOHLE }.mapNotNull { v ->
                KartenAuswertung.transportWeg(k,v.position,p.id,probe.konflikte)?.let { w -> Triple(v.position,w.anschlussStaerke,k.belegung.felderNachPosition[v.position]?.anlage) }
            }
            println("BOT_KOHLE_LIEFERANT id=${p.id} kohle=$kohle ertrag=${KartenAuswertung.abbauErtrag(k,p.id,probe.konflikte)} bestand=${p.rohstoffe} konto=${p.geldkonto}")
        }

        for(radius in 1..3) {
            val gebiet=KartenAuswertung.felderImEinzugsgebiet(k,ort,radius)
            val kohle=k.vorkommen.filter { it.art==VorkommensArt.KOHLE && it.position in gebiet }
            println("BOT_KOHLE_UPGRADE radius=$radius hafen=$ort kohle=$kohle freieFelder=${gebiet.filter { it !in k.belegung.felderNachPosition }.groupingBy { k.landNachPosition[it] }.eachCount()}")
        }

        val gleise=k.belegung.kanten.filter { it.zustand==BauwerkZustand.INTAKT }.map { it.position }.toSet()
        val land=k.landNachPosition.keys
        val kanten=land.flatMap { it.kanten() }.distinct().filter { e -> angrenzendeFelder(e).all { it in land } && !k.istSpezialfeldInnenkante(e) }
        val graph=kanten.flatMap { listOf(it.anfang to it,it.ende to it) }.groupBy({it.first},{it.second})
        val hbf=k.belegung.ecken.single { it.besitzer==id && it.typ==EckGebaeudeTyp.HAUPTBAHNHOF }.position
        val kosten=mutableMapOf(hbf to 0);val queue=java.util.ArrayDeque<KartenEcke>();queue.add(hbf)
        while(queue.isNotEmpty()) {
            val e=queue.removeFirst()
            for(kante in graph[e].orEmpty()) {
                val n=if(kante.anfang==e) kante.ende else kante.anfang
                val preis=kosten.getValue(e)+(if(kante in gleise) 0 else 1)
                if(preis<(kosten[n] ?: Int.MAX_VALUE)) { kosten[n]=preis;if(kante in gleise) queue.addFirst(n) else queue.addLast(n) }
            }
        }
        // Nur Geometrie: Abriss erfolgt regelgerecht auf einer Kopie. Die Rechnung
        // belegt weder finanzierbaren Neubau noch bezahlbare Folgeverwaltung.
        val abriss=engine.anwenden(probe,SpielAktion.BelegungAbreissen(id,KartenOrt.Ecke(ort))).getOrThrow().zustand
        for((name,karte) in listOf("bestehend" to k,"nachAbriss" to requireNotNull(abriss.karte))) {
            val ziele=kosten.filter { (e,_) -> KartenAuswertung.istHafenstandort(karte,e) &&
                karte.belegung.ecken.none { kantenAbstand(it.position,e,2)!=null } }.entries.sortedWith(
                    compareBy<Map.Entry<KartenEcke,Int>> { it.value }.thenBy { it.key })
            for(z in ziele) {
                val gebiet=KartenAuswertung.felderImEinzugsgebiet(karte,z.key,2)
                val kohle=karte.vorkommen.filter { it.art==VorkommensArt.KOHLE && it.position in gebiet }
                if(kohle.isEmpty()) continue
                println("BOT_KOHLE_NEUHAFEN variante=$name ort=${z.key} neueSchienen=${z.value} kohle=${kohle.map { it.position to karte.belegung.felderNachPosition[it.position]?.anlage }} ebenen=${gebiet.count { karte.landNachPosition[it]==GelaendeTyp.EBENE }} wald=${gebiet.count { karte.landNachPosition[it]==GelaendeTyp.WALD }}")
            }
        }
    }
    @Test fun ersterHafenKannKohlezugangVorDemImporthafenPruefen() {
        val roh=VorlagenSzenario("europa-2-klein.json",SzenarioOptionen(spielerAnzahl=5)).startzustand(0)
        val start=roh.copy(spieler=roh.spieler.mapIndexed { i,p -> p.copy(steuerung=SpielerSteuerung.BOT,botProfil=BotProfil.entries[i%3]) })
        val id=SpielerId("spieler-4");val neu=BotStrategie();val alt=ReferenzStrategie()
        var checkpoint: SpielZustand?=null
        val sitzung=SpielSitzung(start)
        val bots=BotKoordinator(sitzung,entscheide={ s,wer,aktionen,ausgeschlossen ->
            if(wer==id && s.zugStatus?.phase==ZugPhase.Epizug) checkpoint=s
            if(wer==id) neu.entscheiden(s,wer,aktionen,ausgeschlossen)
            else alt.entscheiden(s,wer,if(s.aktiverSpieler==wer) ReferenzAuswahl.erlaubteAktionen(s,wer) else aktionen,ausgeschlossen)
                ?.let { BotEntscheidung(it.aktion,it.begruendung,it.folgePlan) }
        })
        var schritte=0
        while(checkpoint==null && schritte++<100) assertTrue(bots.schritt())
        val stand=requireNotNull(checkpoint)
        val projekt=frueherKohleHafen(stand,id)
        println("BOT_FRUEHHAFEN_MOEGLICH ${projekt!=null}")
        assertNotNull(projekt)
        assertTrue(KartenAuswertung.kannAussenhandelBetreiben(projekt!!.first.karte!!,id,projekt.first.konflikte))
        val ausbau=kohleHafenAusbauen(projekt.first,id)
        assertNotNull("Fruehe Standortwahl soll den tatsaechlich finanzierten Kohleausbau erlauben",ausbau)
        assertEquals(4,KartenAuswertung.abbauErtrag(ausbau!!.first.karte!!,id,ausbau.first.konflikte)[Rohstoff.KOHLE])
    }
    @Test fun fruehenKohlehafenInVollstaendigerPartieVergleichen() {
        val roh=VorlagenSzenario("europa-2-klein.json",SzenarioOptionen(spielerAnzahl=5)).startzustand(0)
        val start=roh.copy(spieler=roh.spieler.mapIndexed { i,p -> p.copy(steuerung=SpielerSteuerung.BOT,botProfil=BotProfil.entries[i%3]) })
        val id=SpielerId("spieler-4")
        for(variante in listOf("normal","nurHafen","vollausbau")) {
            val ausgang=spielen(start,id,8,id,fruehHafen=variante!="normal",ausbauFrueh=variante=="vollausbau")
            val schuldenstriche=ausgang.stand.schuldenstriche.filter { it.spieler==id }.map { it.runde }
            println("BOT_FRUEHHAFEN_ENDE variante=$variante schuldenstriche=$schuldenstriche ausfall=${ausgang.tote[id]} runde=${ausgang.runde} schritte=${ausgang.schritte} konto=${ausgang.konten[id]} bestand=${ausgang.stand.spieler.single { it.id==id }.rohstoffe} sieger=${ausgang.gewinner}")
        }
    }
    @Test fun kohleUndNahrungBeimFruehenHafenausbauGemeinsamPruefen() {
        val roh=VorlagenSzenario("europa-2-klein.json",SzenarioOptionen(spielerAnzahl=5)).startzustand(0)
        val start=roh.copy(spieler=roh.spieler.mapIndexed { i,p -> p.copy(steuerung=SpielerSteuerung.BOT,botProfil=BotProfil.entries[i%3]) })
        val id=SpielerId("spieler-4")
        val ausgang=spielen(start,id,8,id,fruehHafen=true,gemischterAusbau=true)
        println("BOT_FRUEHHAFEN_GEMISCHT schuldenstriche=${ausgang.stand.schuldenstriche.filter { it.spieler==id }.map { it.runde }} ausfall=${ausgang.tote[id]} runde=${ausgang.runde} schritte=${ausgang.schritte} konto=${ausgang.konten[id]} bestand=${ausgang.stand.spieler.single { it.id==id }.rohstoffe} sieger=${ausgang.gewinner}")
    }
    @Test fun foersterVorFarmAlsIsoliertenEingriffVergleichen() {
        val roh=VorlagenSzenario("europa-2-klein.json",SzenarioOptionen(spielerAnzahl=5)).startzustand(0)
        val start=roh.copy(spieler=roh.spieler.mapIndexed { i,p -> p.copy(steuerung=SpielerSteuerung.BOT,botProfil=BotProfil.entries[i%3]) })
        val id=SpielerId("spieler-4")
        for(grenze in listOf(null,0,2)) {
            val ausgang=spielen(start,id,8,id,grenze)
            assertEquals(grenze!=null,ausgang.holzVorgezogen)
            println("BOT_HOLZVERSUCH_ENDE nahrung=$grenze ausfall=${ausgang.tote[id]} runde=${ausgang.runde} schritte=${ausgang.schritte} konto=${ausgang.konten[id]} bestand=${ausgang.stand.spieler.single { it.id==id }.rohstoffe} sieger=${ausgang.gewinner}")
        }
    }
    @Test fun raffinerieVorFarmAlsIsoliertenEingriffVergleichen() {
        val roh=VorlagenSzenario("europa-2-klein.json",SzenarioOptionen(spielerAnzahl=5)).startzustand(0)
        val start=roh.copy(spieler=roh.spieler.mapIndexed { i,p -> p.copy(steuerung=SpielerSteuerung.BOT,botProfil=BotProfil.entries[i%3]) })
        val id=SpielerId("spieler-4")
        for(grenze in listOf(null,0,2)) {
            val ausgang=spielen(start,id,8,id,raffinerieAbNahrung=grenze)
            println("BOT_RAFFINERIE_ENDE nahrung=$grenze schuldenstriche=${ausgang.stand.schuldenstriche.filter { it.spieler==id }.map { it.runde }} ausfall=${ausgang.tote[id]} runde=${ausgang.runde} schritte=${ausgang.schritte} konto=${ausgang.konten[id]} bestand=${ausgang.stand.spieler.single { it.id==id }.rohstoffe} sieger=${ausgang.gewinner}")
        }
    }
    @Test fun fruehenSynthetischenAusfallMitVerbindlichemEndstandAnalysieren() {
        for(seed in listOf(1L,3L)) {
            val roh=SzenarioKatalog.szenario("generiert-wirtschaft-5").startzustand(seed)
            val start=roh.copy(spieler=roh.spieler.mapIndexed { i,p -> p.copy(steuerung=SpielerSteuerung.BOT,botProfil=BotProfil.entries[(i+(seed%3).toInt())%3]) })
            val id=SpielerId("spieler-1")
            val ausgang=spielen(start,id,12,id)
            println("BOT_SYNTHESE_ENDE seed=$seed ausfall=${ausgang.tote[id]} konto=${ausgang.konten[id]} schuldenstriche=${ausgang.stand.schuldenstriche.filter { it.spieler==id }.map { it.runde }} schritte=${ausgang.schritte} sieger=${ausgang.gewinner}")
        }
    }
    @Test fun nahrungshandelVorDemFruehenAusfallMitAllenAktuellenBotsAnalysieren() {
        val seed=1L
        val roh=SzenarioKatalog.szenario("generiert-wirtschaft-5").startzustand(seed)
        val start=roh.copy(spieler=roh.spieler.mapIndexed { i,p -> p.copy(steuerung=SpielerSteuerung.BOT,botProfil=BotProfil.entries[(i+1)%3]) })
        val sitzung=SpielSitzung(start);val strategie=BotStrategie()
        val bots=BotKoordinator(sitzung,entscheide={ s,id,aktionen,ausgeschlossen ->
            strategie.entscheiden(s,id,aktionen,ausgeschlossen)?.also { e ->
                if(s.rundenzähler<=4) println("BOT_NAHRUNG_TRACE runde=${s.rundenzähler} id=$id phase=${s.zugStatus?.phase} bestand=${s.spieler.single { it.id==id }.rohstoffe} konto=${s.spieler.single { it.id==id }.geldkonto} ertrag=${KartenAuswertung.abbauErtrag(s.karte!!,id,s.konflikte)} aktion=${e.aktion} grund=${e.begruendung}")
            }
        })
        var schritte=0;val tote=mutableMapOf<SpielerId,Int>()
        while(sitzung.zustand.rundenzähler<6 && sitzung.zustand.ergebnis==null && schritte++<500) {
            assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
            for(wer in sitzung.zustand.ausgeschiedeneSpieler) tote.putIfAbsent(wer,sitzung.zustand.rundenzähler)
        }
        assertTrue("Diagnose muss die Beobachtungsgrenze erreichen",sitzung.zustand.rundenzähler==6 || sitzung.zustand.ergebnis!=null)
        assertFalse(sitzung.botFortschritt.pausiert)
        assertEquals(sitzung.zustand,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
        println("BOT_NAHRUNG_ENDE runde=${sitzung.zustand.rundenzähler} schritte=$schritte ausgeschieden=${sitzung.zustand.ausgeschiedeneSpieler} ausfallRunden=$tote")
    }
    @Test fun kompakteEuropaVorlageMitJedemSitzBisZumEndeVergleichen() {
        val roh=VorlagenSzenario("europa-1-kompakt.json",SzenarioOptionen(spielerAnzahl=5)).startzustand(0)
        val start=roh.copy(spieler=roh.spieler.mapIndexed { i,p -> p.copy(steuerung=SpielerSteuerung.BOT,botProfil=BotProfil.entries[i%3]) })
        val zeilen=mutableListOf("sitz\trunde\tschritte\tsieger\tausfaelle\tschuldenstriche\tgeldCent\tlagerwertCent\tsachwertCent\tnominalschuldCent")
        val siege=mutableSetOf<SpielerId>()
        for(id in listOf(null)+start.spieler.map { it.id }) {
            val ausgang=spielen(start,id,24)
            if(id==null) {
                assertEquals("Kompakte Referenz muss unveraendert bleiben",515,ausgang.schritte)
                assertEquals(SpielerId("spieler-4"),ausgang.gewinner)
            } else if(ausgang.gewinner==id) siege+=id
            val zeile=listOf(id?.wert ?: "referenz",ausgang.runde,ausgang.schritte,ausgang.gewinner?.wert ?: "offen",
                ausgang.tote,ausgang.stand.schuldenstriche.map { it.spieler to it.runde },
                id?.let { ausgang.konten.getValue(it).centWert } ?: "-",id?.let { lagerWert(ausgang.stand,it)?.centWert } ?: "-",
                id?.let { sachWert(ausgang.stand,it)?.centWert } ?: "-",id?.let { nominalSchuld(ausgang.stand,it).centWert } ?: "-").joinToString("\t")
            zeilen+=zeile;println("BOT_KOMPAKT_LANG $zeile")
        }
        val ziel=java.nio.file.Path.of("build/bot-gegnervergleich/kompakt-lang.tsv")
        java.nio.file.Files.createDirectories(ziel.parent)
        java.nio.file.Files.writeString(ziel,zeilen.joinToString("\n")+"\n")
        assertTrue("Die bisher gewonnenen kompakten Kontrollsitze muessen erhalten bleiben: $siege",
            setOf(SpielerId("spieler-4"),SpielerId("spieler-5")).all { it in siege })
    }
    @Test fun kompakteEuropaVorlageMitAllenAktuellenBotsBisZumEndeSpielen() {
        val roh=VorlagenSzenario("europa-1-kompakt.json",SzenarioOptionen(spielerAnzahl=5)).startzustand(0)
        val start=roh.copy(spieler=roh.spieler.mapIndexed { i,p -> p.copy(steuerung=SpielerSteuerung.BOT,botProfil=BotProfil.entries[i%3]) })
        val sitzung=SpielSitzung(start);val bots=BotKoordinator(sitzung)
        var schritte=0;val tote=mutableMapOf<SpielerId,Int>()
        while(sitzung.zustand.rundenzähler<24 && sitzung.zustand.ergebnis==null && schritte++<1600) {
            assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
            for(id in sitzung.zustand.ausgeschiedeneSpieler) tote.putIfAbsent(id,sitzung.zustand.rundenzähler)
        }
        val s=sitzung.zustand
        assertTrue("Technische Grenze darf kein Ergebnis vortaeuschen",s.rundenzähler==24 || s.ergebnis!=null)
        assertFalse(sitzung.botFortschritt.pausiert)
        assertEquals(s,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
        println("BOT_KOMPAKT_ALLE runde=${s.rundenzähler} schritte=$schritte sieger=${s.ergebnis?.gewinner} ausfaelle=$tote schuldenstriche=${s.schuldenstriche.map { it.spieler to it.runde }}")
    }
    @Test fun kohleVorratMitFrueherFinanzierungAlsEchteHandelsfolgePruefen() {
        val roh=VorlagenSzenario("europa-2-klein.json",SzenarioOptionen(spielerAnzahl=5)).startzustand(0)
        val start=roh.copy(spieler=roh.spieler.mapIndexed { i,p -> p.copy(steuerung=SpielerSteuerung.BOT,botProfil=BotProfil.entries[i%3]) })
        val id=SpielerId("spieler-4")
        for(zyklen in listOf(null,2,3)) {
            val ausgang=spielen(start,id,8,id,kohleZyklen=zyklen)
            println("BOT_KOHLEVORRAT_ENDE zyklen=$zyklen ausfall=${ausgang.tote[id]} runde=${ausgang.runde} schritte=${ausgang.schritte} konto=${ausgang.konten[id]} bestand=${ausgang.stand.spieler.single { it.id==id }.rohstoffe} sieger=${ausgang.gewinner}")
        }
    }
    @Test fun importgeldFrueherFinanzierenOhneZusaetzlichenKohlevorrat() {
        val roh=VorlagenSzenario("europa-2-klein.json",SzenarioOptionen(spielerAnzahl=5)).startzustand(0)
        val start=roh.copy(spieler=roh.spieler.mapIndexed { i,p -> p.copy(steuerung=SpielerSteuerung.BOT,botProfil=BotProfil.entries[i%3]) })
        val id=SpielerId("spieler-4")
        for(frueh in listOf(false,true)) {
            val ausgang=spielen(start,id,8,id,importgeldFrueh=frueh)
            println("BOT_IMPORTGELD_ENDE frueh=$frueh ausfall=${ausgang.tote[id]} runde=${ausgang.runde} schritte=${ausgang.schritte} konto=${ausgang.konten[id]} bestand=${ausgang.stand.spieler.single { it.id==id }.rohstoffe} sieger=${ausgang.gewinner}")
        }
    }
    @Test fun eingefroreneGegnerUndJedenHerausforderersitzVergleichen() {
        val zeilen=mutableListOf("karte\tseed\tsitz\taltAusfall\tneuAusfall\taltKontoCent\tneuKontoCent\taltSieger\tneuSieger\taltEndrunde\tneuEndrunde\taltLagerwertCent\tneuLagerwertCent\taltSachwertCent\tneuSachwertCent\taltNominalschuldCent\tneuNominalschuldCent\taltErsterSchuldenstrich\tneuErsterSchuldenstrich\taltSchuldenstrichAnzahl\tneuSchuldenstrichAnzahl")
        val kontrollSchritte=listOf(202,159,211,158,218,202)
        for(karte in listOf("generiert-wirtschaft-5","europa-2-klein.json")) {
            val seeds=if(karte.endsWith("json")) listOf(0L) else (0L..5L).toList()
            for(seed in seeds) {
                val roh=if(karte.endsWith("json")) VorlagenSzenario(karte,SzenarioOptionen(spielerAnzahl=5)).startzustand(seed)
                    else SzenarioKatalog.szenario(karte).startzustand(seed)
                val start=roh.copy(spieler=roh.spieler.mapIndexed { i,p -> p.copy(steuerung=SpielerSteuerung.BOT,
                    botProfil=BotProfil.entries[(i+(seed%3).toInt())%3]) })
                val grenze=if(karte.endsWith("json")) 8 else 12
                val basis=spielen(start,null,grenze)
                assertEquals("Referenz muss den Stand vor der Aenderung reproduzieren: $karte/$seed",
                    if(karte.endsWith("json")) 293 else kontrollSchritte[seed.toInt()],basis.schritte)
                println("BOT_GEGENVERGLEICH_KONTROLLE karte=$karte seed=$seed schritte=${basis.schritte} tote=${basis.tote} sieger=${basis.gewinner}")
                for(p in start.spieler) {
                    val neu=spielen(start,p.id,grenze)
                    val zeile=listOf(karte,seed,p.id.wert,basis.tote[p.id] ?: "lebend",neu.tote[p.id] ?: "lebend",
                        basis.konten.getValue(p.id).centWert,neu.konten.getValue(p.id).centWert,
                        basis.gewinner?.wert ?: "offen",neu.gewinner?.wert ?: "offen",basis.runde,neu.runde,
                        lagerWert(basis.stand,p.id)?.centWert ?: "unbekannt",lagerWert(neu.stand,p.id)?.centWert ?: "unbekannt",
                        sachWert(basis.stand,p.id)?.centWert ?: "unbekannt",sachWert(neu.stand,p.id)?.centWert ?: "unbekannt",
                        nominalSchuld(basis.stand,p.id).centWert,nominalSchuld(neu.stand,p.id).centWert,
                        basis.stand.schuldenstriche.filter { it.spieler==p.id }.minOfOrNull { it.runde } ?: "keiner",
                        neu.stand.schuldenstriche.filter { it.spieler==p.id }.minOfOrNull { it.runde } ?: "keiner",
                        basis.stand.schuldenstriche.count { it.spieler==p.id },neu.stand.schuldenstriche.count { it.spieler==p.id }).joinToString("\t")
                    zeilen+=zeile;println("BOT_GEGENVERGLEICH $zeile")
                }
            }
        }
        val ziel=java.nio.file.Path.of("build/bot-gegnervergleich/ergebnisse.tsv")
        java.nio.file.Files.createDirectories(ziel.parent)
        java.nio.file.Files.writeString(ziel,zeilen.joinToString("\n")+"\n")
        assertEquals(36,zeilen.size)
    }
}
