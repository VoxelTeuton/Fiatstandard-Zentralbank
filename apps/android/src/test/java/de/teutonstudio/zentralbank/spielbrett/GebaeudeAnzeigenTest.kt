package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.*
import org.junit.Test

class GebaeudeAnzeigenTest {
    private val raum = Rect(4f, 60f, 700f, 550f)
    private val groesse = Size(118f, 38f)

    @Test fun anzeigenBleibenInnerhalbDesBrettsUndWeichenNachbarkartenAus() {
        val mitte = GebaeudeAnker(Offset(300f, 300f), 30f)
        val belegt = mutableListOf<Rect>()
        for (anker in List(8) { mitte } + GebaeudeAnker(Offset(10f, 63f), 30f)) {
            val r = anzeigeRechteck(anker, raum, groesse, 6f, belegt)
            if (belegt.isEmpty()) assertEquals(264f, r.bottom, 0f)
            assertFalse(r.contains(anker.mitte))
            assertTrue(r.left >= raum.left && r.top >= raum.top && r.right <= raum.right && r.bottom <= raum.bottom)
            assertFalse(belegt.any { it.overlaps(r) })
            belegt += r
        }
    }
}
