package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.beobachtung.PreisSnapshotBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff

internal data class WlanDiagrammReihe(val x: List<Int>, val y: List<Double>)

/** Vollständige Reihen; Legendenauswahl braucht weder erneute Suche noch Geldumrechnung. */
internal fun wlanPreisReihen(historie: List<PreisSnapshotBeobachtung>): Map<Rohstoff, WlanDiagrammReihe> {
    val x = Array(Rohstoff.entries.size) { ArrayList<Int>() }
    val y = Array(Rohstoff.entries.size) { ArrayList<Double>() }
    historie.forEach { snapshot ->
        val vorhanden = BooleanArray(Rohstoff.entries.size)
        val position = snapshot.zeitpunkt.achsenPosition
        snapshot.preise.forEach { preis ->
            val index = preis.rohstoff.ordinal
            // Wie bei firstOrNull gilt bei mehrfach übermitteltem Rohstoff der erste Wert.
            if (!vorhanden[index]) {
                vorhanden[index] = true
                x[index].add(position)
                y[index].add(preis.preis.zuDiagrammMark())
            }
        }
    }
    return Rohstoff.entries.associateWith { WlanDiagrammReihe(x[it.ordinal], y[it.ordinal]) }
}

internal fun Geld.zuDiagrammMark(): Double {
    val wert = centWert.toDouble() / 100.0
    return when (wert) {
        Double.POSITIVE_INFINITY -> Double.MAX_VALUE
        Double.NEGATIVE_INFINITY -> -Double.MAX_VALUE
        else -> wert
    }
}
