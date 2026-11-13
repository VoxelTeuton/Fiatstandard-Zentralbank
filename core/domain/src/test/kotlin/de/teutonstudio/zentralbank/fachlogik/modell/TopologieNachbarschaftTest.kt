package de.teutonstudio.zentralbank.fachlogik.modell

import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class TopologieNachbarschaftTest {
    private val ordnung = compareBy<KartenFeld>({ it.zeile }, { it.spalte }, { it.haelfte.ordinal })
    private fun referenz(ecke: KartenEcke): List<KartenFeld> {
        val zeile = Math.floorDiv(ecke.y, 2)
        return buildList {
            for (z in zeile - 1..zeile + 1) {
                val spalte = Math.floorDiv(ecke.x - z, 2)
                for (s in spalte - 2..spalte + 2) for (haelfte in DreieckHaelfte.entries) {
                    val feld = KartenFeld(z, s, haelfte)
                    if (ecke in feld.ecken()) add(feld)
                }
            }
        }.distinct().sortedWith(ordnung)
    }

    @Test fun direkteFelderUndNachbareckenEntsprechenDerGeometrischenSuche() {
        val ecken = (-24..24).flatMap { y -> (-24..24).map { x -> KartenEcke(x, y) } }
        ecken.forEach { ecke ->
            val felder = referenz(ecke)
            assertEquals("Felder an $ecke", felder, angrenzendeFelder(ecke))
            val nachbarn = felder.flatMap { it.ecken() }.filterNot { it == ecke }
                .filter { ziel -> felder.any { KartenKante.zwischen(ecke, ziel) in it.kanten() } }.toSet()
            assertEquals("Nachbarreihenfolge an $ecke", nachbarn.toList(), benachbarteEcken(ecke).toList())
        }
    }

    @Test fun kantenBehaltenAuchBeiNichtBenachbartenEndpunktenIhreFelder() {
        val kanten = KartenHexagon(radius = 8).felder().flatMap { it.kanten() }.distinct() +
            listOf(KartenKante.zwischen(KartenEcke(0, 0), KartenEcke(100, 100)),
                KartenKante.zwischen(KartenEcke(0, 1), KartenEcke(2, 1)))
        kanten.forEach { kante ->
            val erwartet = referenz(kante.anfang).filter { kante in it.kanten() }.distinct().sortedWith(ordnung)
            assertEquals("Felder an $kante", erwartet, angrenzendeFelder(kante))
        }
    }

    @Test fun extremeKoordinatenBehaltenErgebnisOderUeberlaufDerReferenz() {
        val zahlen = listOf(Int.MIN_VALUE, Int.MIN_VALUE + 1, -1000000000, -1, 0, 1, 1000000000, Int.MAX_VALUE - 1, Int.MAX_VALUE)
        for (x in zahlen) for (y in zahlen) {
            val ecke = KartenEcke(x, y)
            val erwartet = runCatching { referenz(ecke) }
            val bekommen = runCatching { angrenzendeFelder(ecke) }
            assertEquals(erwartet.getOrNull(), bekommen.getOrNull())
            assertEquals(erwartet.exceptionOrNull()?.javaClass, bekommen.exceptionOrNull()?.javaClass)
            assertEquals(erwartet.exceptionOrNull()?.message, bekommen.exceptionOrNull()?.message)
        }
    }

    @Test fun wiederholteNachbarschaftsabfragenAufGrosserKarte() {
        val ecken = KartenHexagon(radius = 32).felder().flatMap { it.ecken() }.distinct()
        val erwartet = ecken.map(::referenz)
        val vorher = measureNanoTime { repeat(10) { ecken.forEachIndexed { i, e -> assertEquals(erwartet[i], referenz(e)) } } }
        val nachher = measureNanoTime { repeat(10) { ecken.forEachIndexed { i, e -> assertEquals(erwartet[i], angrenzendeFelder(e)) } } }
        println("TOPOLOGIE_NACHBARN ecken=${ecken.size} wiederholungen=10 referenz_ms=${vorher / 1e6} direkt_ms=${nachher / 1e6}")
    }
}
