package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class DraufsichtRasterLastTest {
    @Test
    fun zusammengefassteLinienEnthaltenExaktAlleDreieckskantenAuchBeiNegativenKoordinaten() {
        for ((zeilen, spalten) in listOf(0 to 0, 1 to 1, 2 to 5, 10 to 8, 25 to 60)) {
            val erwartet = buildSet {
                for (z in -zeilen..zeilen) for (s in -spalten..spalten) for (haelfte in DreieckHaelfte.entries) {
                    addAll(KartenFeld(z, s, haelfte).kanten())
                }
            }
            val linien = rasterLinien(zeilen, spalten)
            val tatsaechlich = buildSet {
                linien.forEach { (a, b) ->
                    val schritte = if (a.y == b.y) abs(b.x - a.x) / 2 else abs(b.y - a.y) / 2
                    assertTrue(schritte > 0)
                    val dx = (b.x - a.x) / schritte
                    val dy = (b.y - a.y) / schritte
                    repeat(schritte) { i -> add(KartenKante.zwischen(
                        KartenEcke(a.x + i * dx, a.y + i * dy), KartenEcke(a.x + (i + 1) * dx, a.y + (i + 1) * dy))) }
                }
            }
            assertEquals("Raster $zeilen/$spalten", erwartet, tatsaechlich)
            if (zeilen == 25) assertTrue(linien.size < 1000)
        }
    }
}
