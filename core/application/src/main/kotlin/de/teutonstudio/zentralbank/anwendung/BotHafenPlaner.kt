package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.*
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.modell.*
import java.util.ArrayDeque

internal data class BotHafenProjekt(val schienen: List<SpielAktion.SchieneBauen>,
    val importe: List<SpielAktion.MitAuslandHandeln>, val ergebnis: SpielZustand,
    val hafenBau: SpielAktion.EckGebaeudeBauen? = null) {
    val ersteAktion: SpielAktion get() = schienen.firstOrNull() ?: requireNotNull(hafenBau)
}

/** Häfen über höchstens sechs neue Schienen erschließen.
 * Neubauten nur für fehlenden Verwaltungsabbau, mit zwei geprüften Folgezyklen. */
internal class BotHafenPlaner {
    private val engine=StandardSpielEngine(false)
    private val strategie=BotStrategie()
    private fun fehlendeImporte(s: SpielZustand,id: SpielerId): Map<Rohstoff,Int> {
        val grund=strategie.planReserve(s,id)
        val reserve=mitProduktionsBedarf(s,id,grund)
        val deckung=bevorrateterProduktionsErtrag(s,id,grund)
        val bestand=s.spieler.single { it.id==id }.rohstoffe
        return reserve.mapValues { (r,q) -> (q-bestand.getOrDefault(r,0)-deckung.getOrDefault(r,0)).coerceAtLeast(0) }
            .filterValues { it>0 }
    }
    fun planen(s: SpielZustand,id: SpielerId,erlaubt: List<SpielAktion>): BotHafenProjekt? {
        val k=s.karte ?: return null
        if(s.spielabschnitt!=Spielabschnitt.REGULAER || s.aktiverSpieler!=id || s.zugStatus?.phase==ZugPhase.Prozug) return null
        val haefen=k.belegung.ecken.filter { it.besitzer==id && it.zustand==BauwerkZustand.INTAKT &&
            it.typ.frachterLiegeplaetze > 0 && k.gewaesser.hatMeereszugang(it.position) }.map { it.position }.toSet()
        if(AussenhandelsAuswertung.hafenpunkte(s,id) > 0) return null
        val neubau=haefen.isEmpty()
        if(neubau) {
            val bestand=s.spieler.single { it.id==id }.rohstoffe
            val ertrag=WirtschaftsAuswertung.versorgungsErtrag(s, id)
            val bedarf=KartenAuswertung.verwaltungsStandorte(k,id).flatMap { it.bedarf.entries }
                .groupBy({it.key},{it.value}).mapValues { it.value.sum() }
            val abbau=erlaubt.filterIsInstance<SpielAktion.AnlageErrichten>().mapNotNull {
                (it.anlage as? FeldAnlage.Wirtschaftsregion)?.bauteil
            }.map(k::rezept).filter { it.produktionsArt==ProduktionsArt.ABBAU }.flatMap { it.ertrag.keys }.toSet()
            if(bedarf.none { (r,q) -> ertrag.getOrDefault(r,0)<q && r !in abbau &&
                bestand.getOrDefault(r,0).toLong()<2L*(q-ertrag.getOrDefault(r,0)) }) return null
        } else if(fehlendeImporte(s,id).isEmpty()) return null
        val hbf=k.belegung.ecken.firstOrNull { it.besitzer==id && it.typ==EckGebaeudeTyp.HAUPTBAHNHOF && it.zustand==BauwerkZustand.INTAKT } ?: return null
        val spieler=s.spieler.single { it.id==id }
        val kosten=if(neubau) BauteilTyp.HAFEN.kosten else emptyMap()
        if(kosten.any { (r,q) -> spieler.rohstoffe.getOrDefault(r,0)<q }) return null
        val budget=minOf(6,spieler.rohstoffe.getOrDefault(Rohstoff.BRETTER,0)-kosten.getOrDefault(Rohstoff.BRETTER,0),
            spieler.rohstoffe.getOrDefault(Rohstoff.STAHL,0)-kosten.getOrDefault(Rohstoff.STAHL,0))
        if(budget<0 || !neubau && budget==0) return null
        val routen = schienenWege(k, hbf.position, budget)
        val ziele=if(neubau) routen.keys.filter { ort -> KartenAuswertung.istHafenstandort(k,ort) &&
            k.freierVerwaltungsstandort(ort) && k.gewaesser.hatMeereszugang(ort) }.toSet() else haefen
        val kandidaten=ziele.mapNotNull { h -> routen[h]?.takeIf { neubau || it.isNotEmpty() }?.let { h to it } }
            .sortedWith(compareBy<Pair<KartenEcke,List<KartenKante>>> { it.second.size }.thenBy { it.first }).take(12)
        for((ort,weg) in kandidaten) {
            val schienen=weg.map { SpielAktion.SchieneBauen(id,it) }
            val hafenBau=if(neubau) SpielAktion.EckGebaeudeBauen(id,ort,EckGebaeudeTyp.HAFEN) else null
            if((schienen.firstOrNull() ?: hafenBau) !in erlaubt) continue
            var probe=s
            var gueltig=true
            for(a in schienen) {
                val neu=engine.anwenden(probe,a).getOrNull()?.zustand
                if(neu==null) { gueltig=false; break }; probe=neu
            }
            if(!gueltig) continue
            if(hafenBau!=null) probe=engine.anwenden(probe,hafenBau).getOrNull()?.zustand ?: continue
            if(AussenhandelsAuswertung.hafenpunkte(probe,id) == 0) continue
            val importe=mutableListOf<SpielAktion.MitAuslandHandeln>()
            val fehlend=if(neubau) zweizyklusImporte(probe,id) else fehlendeImporte(probe,id)
            // Auch die abschließende Einfuhr gehört zum endlichen Projektbudget.
            if (schienen.size.toLong()+(if(neubau) 1 else 0)+fehlend.values.sumOf { it.toLong() }>64) continue
            for((r,q) in fehlend) {
                if(probe.marktpreise[r]?.let { it>Geld.NULL }!=true) { gueltig=false; break }
                repeat(q) {
                    if(!gueltig) return@repeat
                    val preis=AussenhandelsAuswertung.gesamtpreis(probe,id,r,1,AussenhandelsArt.IMPORT)
                    val a=SpielAktion.MitAuslandHandeln(id,r,1,preis,AussenhandelsArt.IMPORT)
                    val neu=engine.anwenden(probe,a).getOrNull()?.zustand
                    if(neu==null) gueltig=false else { probe=neu; importe+=a }
                }
            }
            if(gueltig && probe.spieler.single { it.id==id }.geldkonto>=strategie.freiwilligeGeldReserve(s,id) &&
                (!neubau || zweiProzuegeVersorgt(probe,id)))
                return BotHafenProjekt(schienen,importe,probe,hafenBau)
        }
        return null
    }

    private fun zweizyklusImporte(s: SpielZustand,id: SpielerId): Map<Rohstoff,Int> {
        val k=s.karte!!
        val eigen=KartenAuswertung.abbauErtragNachVerwaltungsstandort(k,id,s.konflikte)
        val netto=KartenAuswertung.verwaltungsStandorte(k,id).flatMap { ort -> ort.bedarf.map { (r,q) ->
            r to (q-eigen[ort.ecke].orEmpty().getOrDefault(r,0)).coerceAtLeast(0)
        } }.groupBy({it.first},{it.second}).mapValues { it.value.sum() }
        val bestand=s.spieler.single { it.id==id }.rohstoffe
        return netto.mapValues { (r,q) -> (q.toLong()*2-bestand.getOrDefault(r,0)).coerceIn(0,Int.MAX_VALUE.toLong()).toInt() }.filterValues { it>0 }
    }

    /** Zwei eigene Verwaltungsphasen mit echten Vorräten und bekannten Zahlungen.
     * Keine späteren Verkäufe, Importe oder weiteren Bauten voraussetzen. */
    private fun zweiProzuegeVersorgt(s: SpielZustand,id: SpielerId): Boolean {
        var probe=s
        repeat(2) {
            val zug=probe.zugStatus ?: return false
            if(zug.zugId==Long.MAX_VALUE || probe.rundenzähler==Int.MAX_VALUE) return false
            val nr=zug.zugId+1
            val start=probe.copy(rundenzähler=probe.rundenzähler+1,aktiverSpieler=id,zugHandel=emptyMap(),zugStatus=ZugStatus(nr,id,ZugPhase.Prozug))
            val begonnen=engine.anwenden(start,SpielAktion.ProzugBeginnen(nr)).getOrNull()?.zustand ?: return false
            val offen=ArrayDeque<SpielZustand>(); offen.add(begonnen)
            val besucht=mutableSetOf(begonnen.zugStatus!!.prozug.versorgteStandorte)
            var fertig: SpielZustand?=null
            var versuche=0
            while(offen.isNotEmpty() && fertig==null && versuche++<256) {
                var stand=offen.removeFirst()
                val pflichten=stand.zugStatus!!.prozug
                val rest=pflichten.verwaltungsVerpflichtungen.filter { it.id !in pflichten.versorgteStandorte }
                if(rest.isEmpty()) {
                    for(v in pflichten.verbindlichkeiten.filter { it.id !in pflichten.beglicheneVerbindlichkeiten }) {
                        stand=engine.anwenden(stand,SpielAktion.VerbindlichkeitBegleichen(nr,v.id)).getOrNull()?.zustand ?: return false
                    }
                    fertig=engine.anwenden(stand,SpielAktion.ProzugAbschliessen(nr)).getOrNull()?.zustand ?: return false
                } else for(v in rest) {
                    val neu=engine.anwenden(stand,SpielAktion.VerwaltungsstandortVersorgen(nr,v.id.ecke)).getOrNull()?.zustand ?: continue
                    if(besucht.add(neu.zugStatus!!.prozug.versorgteStandorte)) offen.add(neu)
                }
            }
            probe=fertig ?: return false
        }
        return true
    }
}

internal fun schienenWege(k: Spielkarte, start: KartenEcke, budget: Int): Map<KartenEcke, List<KartenKante>> {
    val bestand = k.belegung.kanten.filter { it.zustand == BauwerkZustand.INTAKT }.map { it.position }.toSet()
    val moeglich = k.moeglicheSchienenkanten()
    data class Route(val ort: KartenEcke, val neu: List<KartenKante>)
    val offen = ArrayDeque<Route>()
    offen.add(Route(start, emptyList()))
    val routen = mutableMapOf(start to emptyList<KartenKante>())
    while (offen.isNotEmpty()) {
        val route = offen.removeFirst()
        if (routen.getValue(route.ort).size != route.neu.size) continue
        // Nur die Nachbarn der erreichten Ecken untersuchen, auch auf Weltkarten.
        for (ziel in benachbarteEcken(route.ort).sorted()) {
            val kante = KartenKante.zwischen(route.ort, ziel)
            if (kante !in moeglich) continue
            val vorhanden = kante in bestand
            val anzahl = route.neu.size + if (vorhanden) 0 else 1
            if (anzahl > budget || anzahl >= (routen[ziel]?.size ?: Int.MAX_VALUE)) continue
            if (!vorhanden && !k.kuestenfolgeErlaubt(kante, route.neu)) continue
            val neu = if (vorhanden) route.neu else route.neu + kante
            routen[ziel] = neu
            if (vorhanden) offen.addFirst(Route(ziel, neu)) else offen.addLast(Route(ziel, neu))
        }
    }
    return routen
}
