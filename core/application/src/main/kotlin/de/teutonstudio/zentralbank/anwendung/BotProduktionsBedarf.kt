package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.auswertung.ProzugAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.WirtschaftsAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*

/** Begrenzter Produktionsvorrat; konkrete Reserven und drei Verwaltungszyklen gehen vor. */
internal fun produktionsVorratsZiel(r: Rohstoff,verwaltung: Map<Rohstoff,Int>,reserve: Map<Rohstoff,Int> = emptyMap()): Int =
    maxOf(6,reserve.getOrDefault(r,0),(verwaltung.getOrDefault(r,0).toLong()*3).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())

/** Einsatzbedarf eines Produktionszyklus vorhandener, angeschlossener Anlagen.
 * Keine künftigen Gebäude oder fiktiven Abbauerträge zur aktuellen Versorgung. */
internal fun mitProduktionsBedarf(s: SpielZustand, id: SpielerId, grund: Map<Rohstoff, Int>): Map<Rohstoff, Int> {
    val k = s.karte ?: return grund
    if (s.spielabschnitt != Spielabschnitt.REGULAER) return grund
    val bestand = s.spieler.single { it.id == id }.rohstoffe
    if (grund.none { (r,q) -> bestand.getOrDefault(r,0) < q }) return grund
    val einsatz = mutableMapOf<Rohstoff,Int>()
    for (anlage in KartenAuswertung.verarbeitungsStandorte(k,id,s.konflikte)) {
        if (k.belegung.felderNachPosition[anlage.feld]?.zustand != AnlagenZustand.AKTIV) continue
        val benoetigteLaeufe = anlage.ertragJeLauf.maxOfOrNull { (r,q) ->
            val fehlend = (grund.getOrDefault(r,0) - bestand.getOrDefault(r,0)).coerceAtLeast(0)
            fehlend / q + if (fehlend % q == 0) 0 else 1
        } ?: 0
        val laeufe = minOf(benoetigteLaeufe, anlage.maximaleLaeufe)
        if (laeufe == 0) continue
        val rezept = anlage.typ.rezepte.minBy { rezept ->
            rezept.verbrauch.entries.sumOf { (r, q) -> (q * laeufe - bestand.getOrDefault(r, 0)).coerceAtLeast(0) }
        }
        for ((r,q) in rezept.verbrauch) einsatz[r] = maxOf(einsatz.getOrDefault(r,0),q*laeufe)
    }
    if (einsatz.isEmpty()) return grund
    return (grund.keys + einsatz.keys).associateWith { grund.getOrDefault(it,0) + einsatz.getOrDefault(it,0) }
}

/** Bereits vorhandene Einsätze höchstens einmal zuordnen; keine Produktionsketten.
 * Bei einer Bauentscheidung darf bestehender Abbau die nächste Verwaltung decken.
 * Zusätzliche Einsatzstoffe aus diesem Abbau werden nicht vorweggenommen. */
internal fun bevorrateterProduktionsErtrag(s: SpielZustand, id: SpielerId, grund: Map<Rohstoff,Int>,
    verwaltungDurchAbbauDecken: Boolean = false): Map<Rohstoff,Int> {
    val k = s.karte ?: return emptyMap()
    val bestand = s.spieler.single { it.id==id }.rohstoffe
    val verwaltung = KartenAuswertung.verwaltungsStandorte(k,id).flatMap { it.bedarf.entries }
        .groupBy({ it.key },{ it.value }).mapValues { it.value.sum() }
    val abbau=if(verwaltungDurchAbbauDecken) WirtschaftsAuswertung.versorgungsErtrag(s, id) else emptyMap()
    val gedeckt=verwaltung.mapValues { (r,q) -> minOf(q,abbau.getOrDefault(r,0)) }
    if (verwaltung.any { (r,q) -> bestand.getOrDefault(r,0)<q-gedeckt.getOrDefault(r,0) }) return emptyMap()
    val frei = Rohstoff.entries.associateWith {
        (bestand.getOrDefault(it,0)-(grund.getOrDefault(it,0)-gedeckt.getOrDefault(it,0)).coerceAtLeast(0)).coerceAtLeast(0)
    }.toMutableMap()
    val ertrag = mutableMapOf<Rohstoff,Int>()
    for (anlage in KartenAuswertung.verarbeitungsStandorte(k,id,s.konflikte)) {
        if (k.belegung.felderNachPosition[anlage.feld]?.zustand!=AnlagenZustand.AKTIV) continue
        val ziel = anlage.ertragJeLauf.maxOfOrNull { (r,q) ->
            val fehlt = (grund.getOrDefault(r,0)-bestand.getOrDefault(r,0)-ertrag.getOrDefault(r,0)).coerceAtLeast(0)
            fehlt/q + if (fehlt%q==0) 0 else 1
        } ?: 0
        var offen = minOf(ziel, anlage.maximaleLaeufe)
        for (rezept in anlage.typ.rezepte) {
            if (offen == 0) break
            val laeufe = minOf(offen, rezept.verbrauch.minOf { (r, q) -> frei.getOrDefault(r, 0) / q })
            if (laeufe == 0) continue
            rezept.verbrauch.forEach { (r, q) -> frei[r] = frei.getOrDefault(r, 0) - q * laeufe }
            rezept.ertrag.forEach { (r, q) -> ertrag[r] = ertrag.getOrDefault(r, 0) + q * laeufe }
            offen -= laeufe
        }
    }
    return ertrag
}

/** Prognose mit den echten Standortlimits und den im Prozug verfügbaren Stämmen. */
internal fun StandardSpielEngine.bretterVorschau(s: SpielZustand, staemme: Int = Int.MAX_VALUE): SpielZustand {
    val zugId = s.zugStatus?.zugId ?: return s
    val spieler = s.spieler.single { it.id == s.aktiverSpieler }
    var rest = minOf(staemme, spieler.rohstoffe.getOrDefault(Rohstoff.STAMM, 0))
    if (rest <= 0) return s
    var stand = s
    for (ort in ProzugAuswertung.plan(s, false)?.produktionsStandorte.orEmpty()) {
        if (Rohstoff.BRETTER !in ort.ertragJeLauf) continue
        val laeufe = minOf(rest, ort.mitBestandMoeglicheLaeufe, ort.verbleibendeLaeufe)
        if (laeufe <= 0) continue
        val aktion = SpielAktion.VerarbeitungAusfuehren(zugId, ort.standort.feld, laeufe)
        stand = anwenden(stand, aktion).getOrNull()?.zustand ?: continue
        rest -= laeufe
        if (rest == 0) break
    }
    return stand
}
