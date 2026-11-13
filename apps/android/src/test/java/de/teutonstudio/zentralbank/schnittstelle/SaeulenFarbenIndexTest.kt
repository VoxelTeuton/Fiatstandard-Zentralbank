package de.teutonstudio.zentralbank.schnittstelle

import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test

class SaeulenFarbenIndexTest {
    @Test fun zwanzigtausendEmissionenBehaltenAlleFarbenUndSerienpositionen() {
        val farben = List(20000) { Color(0xFF000000 + (it % 7) * 0x00112233) }
        val index = saeulenFarbenIndex(farben)
        assertEquals(7, index.farben.size)
        assertEquals(20000, index.serieZuFarbe.size)
        assertEquals(farben, index.serieZuFarbe.map { index.farben[it] })
        assertEquals(farben.take(7), index.farben)
        val neu = saeulenFarbenIndex(farben.reversed() + Color.Transparent)
        assertEquals(farben.reversed() + Color.Transparent, neu.serieZuFarbe.map { neu.farben[it] })
        assertEquals(8, neu.farben.size)
        assertEquals(farben, index.serieZuFarbe.map { index.farben[it] })
    }
    @Test fun leereEinzelneUndTransparenteStileBleibenUnveraendert() {
        assertTrue(saeulenFarbenIndex(emptyList()).farben.isEmpty())
        assertTrue(saeulenFarbenIndex(emptyList()).serieZuFarbe.isEmpty())
        val farben = listOf(Color.Transparent, Color.Red, Color.Red, Color.Transparent, Color.Blue)
        val index = saeulenFarbenIndex(farben)
        assertEquals(listOf(Color.Transparent, Color.Red, Color.Blue), index.farben)
        assertArrayEquals(intArrayOf(0, 1, 1, 0, 2), index.serieZuFarbe)
    }
}
