package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.*
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.modell.*

/** Der kürzeste verbleibende Weg wird nach jedem Kauf und jeder Schiene neu bestimmt.
 * Bereits gebaute Kanten und zurückgelegte Waren bleiben über Zuggrenzen erhalten. */
internal data class BotExpansion(
    val bau: SpielAktion.EckGebaeudeBauen,
    val weg: List<KartenKante>,
    val reserve: Map<Rohstoff, Int>,
) {
    val ersteAktion = weg.firstOrNull()?.let { SpielAktion.SchieneBauen(bau.spieler, it) } ?: bau

    fun kredit(s: SpielZustand, p: Spieler, aktionen: List<SpielAktion>, puffer: Geld,
        geschuetzt: Map<Rohstoff, Int>): SpielAktion.AnleiheEmittieren? {
        val inflation = RundenAuswertung.aktuellePreisinflation(s)?.wert ?: return null
        if (inflation < 500 || s.anleihen.values.any { it.emittent == p.id } ||
            AussenhandelsAuswertung.hafenpunkte(s, p.id) == 0) return null
        val frei = s.frei(p.id)
        var kosten = Geld.NULL
        val importe = mutableListOf<SpielAktion.MitAuslandHandeln>()
        for ((r, q) in reserve) {
            val fehlt = q - frei.rohstoffe.getOrDefault(r, 0)
            if (fehlt <= 0) continue
            if (MarktAuswertung.aktuellerPreis(s, r) == null) return null
            val preis = AussenhandelsAuswertung.gesamtpreis(s, p.id, r, fehlt, AussenhandelsArt.IMPORT)
            importe += SpielAktion.MitAuslandHandeln(p.id, r, fehlt, preis, AussenhandelsArt.IMPORT)
            kosten += preis
        }
        val luecke = kosten + puffer - frei.geld
        if (kosten <= Geld.NULL || luecke <= Geld.NULL || frei.geld < puffer) return null
        // Nur vorhandene, frei exportierbare Überschüsse als Rückzahlungsquelle zählen.
        val deckung = frei.rohstoffe.entries.fold(Geld.NULL) { summe, (r, q) ->
            val rest = q - geschuetzt.getOrDefault(r, 0)
            if (rest <= 0 || MarktAuswertung.aktuellerPreis(s, r) == null) summe
            else summe + AussenhandelsAuswertung.gesamtpreis(s, p.id, r, rest, AussenhandelsArt.EXPORT)
        }
        val kredit = aktionen.filterIsInstance<SpielAktion.AnleiheEmittieren>().filter { a ->
            val zins = AnleihenAuswertung.zinszahlung(a.nennwert, a.zinsBasispunkte)
            a.erwerber == KontoId.Bank && inflation.toLong() >= a.zinsBasispunkte + 200L &&
                a.erloes >= luecke + zins && deckung >= luecke + zins * (a.laufzeitRunden - 1)
        }.minByOrNull { it.nennwert } ?: return null
        // Vor der Auszahlung kann die Aktionsauswahl noch keine bezahlbaren Importe enthalten.
        val engine = StandardSpielEngine(false)
        var probe = engine.anwenden(s, kredit.copy(zeichnung = p.bankZeichnung())).getOrNull()?.zustand ?: return null
        for (import in importe) probe = engine.anwenden(probe, import).getOrNull()?.zustand ?: return null
        return kredit.takeIf { probe.frei(p.id).geld >= puffer }
    }
}

internal fun expansionsziel(s: SpielZustand, p: Spieler): BotExpansion? {
    val k = s.karte ?: return null
    if (!s.mk3 || s.spielabschnitt != Spielabschnitt.REGULAER || p.steuerung != SpielerSteuerung.BOT) return null
    val orte = KartenAuswertung.verwaltungsStandorte(k, p.id)
    val start = orte.firstOrNull { it.typ == EckGebaeudeTyp.HAUPTBAHNHOF } ?: orte.firstOrNull() ?: return null
    val haefen = orte.count { it.typ.frachterLiegeplaetze > 0 }
    val bahn = orte.size - haefen
    if (bahn >= 2 && haefen >= 2) return null
    val ertrag = WirtschaftsAuswertung.versorgungsErtrag(s, p.id)
    val frei = s.frei(p.id).rohstoffe
    val bedarf = orte.flatMap { it.bedarf.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }
    // Erst die bestehende Versorgung stabilisieren.
    if (bedarf.any { (r, q) ->
            val luecke = q - ertrag.getOrDefault(r, 0)
            luecke > 0 && frei.getOrDefault(r, 0) < 3 * (luecke + 1)
        }) return null
    val routen = schienenWege(k, start.ecke, 6)
    val ziele = routen.keys.sortedWith(compareBy({ routen.getValue(it).size }, { it }))
    val typen = listOf(BauteilTyp.BAHNHOF, BauteilTyp.HAFEN).filter {
        if (it == BauteilTyp.BAHNHOF) bahn < 2 else haefen < 2
    }
    for (typ in typen) {
        val hafen = typ == BauteilTyp.HAFEN
        val kandidaten = ziele.asSequence().filter { e ->
            (!hafen || KartenAuswertung.istHafenstandort(k, e) && k.gewaesser.hatMeereszugang(e)) &&
                k.freierVerwaltungsstandort(e)
        }.take(12)
        for (ziel in kandidaten) {
            val weg = routen.getValue(ziel)
            val bau = SpielAktion.EckGebaeudeBauen(p.id, ziel, if (hafen) EckGebaeudeTyp.HAFEN else EckGebaeudeTyp.BAHNHOF)
            val kosten = typ.kosten.toMutableMap()
            for ((r, q) in BauteilTyp.EISENBAHNLINIE.kosten) kosten[r] = kosten.getOrDefault(r, 0) + q * weg.size
            for (r in bedarf.keys + typ.verbrauch.keys) {
                val fehlt = bedarf.getOrDefault(r, 0) + typ.verbrauch.getOrDefault(r, 0) - ertrag.getOrDefault(r, 0)
                if (fehlt > 0) kosten[r] = 3 * fehlt
            }
            // Im freien Zugentwurf kann die Engine die Strecke bereits vor dem Materialkauf prüfen.
            if (s.entwurf?.spieler == p.id) {
                val engine = StandardSpielEngine(false)
                var probe: SpielZustand? = s
                for (kante in weg) probe = probe?.let {
                    engine.anwenden(it, SpielAktion.SchieneBauen(p.id, kante)).getOrNull()?.zustand
                }
                if (probe == null || engine.pruefe(probe, bau).isFailure) continue
            }
            return BotExpansion(bau, weg, kosten)
        }
    }
    return null
}
