package de.teutonstudio.zentralbank.leistung

import kotlin.math.ceil

/** Klassenwerte des SurfaceFlinger-Histogramms, keine ungerundeten Einzelbildzeiten. */
internal data class NativeBildHistogramm(
    val intervalle: Long,
    val p50KlasseMs: Int,
    val p95KlasseMs: Int,
    val p99KlasseMs: Int,
    val maxKlasseMs: Int,
) {
    companion object {
        fun ausBericht(bericht: String): NativeBildHistogramm {
            val zeile = requireNotNull(bericht.lineSequence()
                .dropWhile { it.trim() != "present2present histogram is as below:" }
                .drop(1).firstOrNull()) { "Kein natives Present-to-Present-Histogramm" }
            val klassen = Regex("([0-9]+)ms=([0-9]+)").findAll(zeile).map {
                it.groupValues[1].toInt() to it.groupValues[2].toLong()
            }.filter { it.second > 0 }.sortedBy { it.first }.toList()
            val anzahl = klassen.sumOf { it.second }
            require(anzahl > 0) { "Natives Histogramm enthält keine Intervalle" }
            fun quantil(anteil: Double): Int {
                val rang = ceil(anzahl * anteil).toLong()
                var summe = 0L
                return klassen.first { (_, gewicht) -> summe += gewicht; summe >= rang }.first
            }
            return NativeBildHistogramm(anzahl, quantil(.5), quantil(.95), quantil(.99), klassen.last().first)
        }
    }
}
