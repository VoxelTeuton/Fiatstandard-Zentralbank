package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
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
        for ((r,q) in anlage.einsatzJeLauf) einsatz[r] = maxOf(einsatz.getOrDefault(r,0),q*laeufe)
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
    val abbau=if(verwaltungDurchAbbauDecken) KartenAuswertung.abbauErtrag(k,id,s.konflikte) else emptyMap()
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
        val verfuegbar = anlage.einsatzJeLauf.minOfOrNull { (r,q) -> frei.getOrDefault(r,0)/q } ?: 0
        val laeufe = minOf(ziel,anlage.maximaleLaeufe,verfuegbar)
        if (laeufe==0) continue
        anlage.einsatzJeLauf.forEach { (r,q) -> frei[r]=frei.getOrDefault(r,0)-q*laeufe }
        anlage.ertragJeLauf.forEach { (r,q) -> ertrag[r]=ertrag.getOrDefault(r,0)+q*laeufe }
    }
    return ertrag
}
