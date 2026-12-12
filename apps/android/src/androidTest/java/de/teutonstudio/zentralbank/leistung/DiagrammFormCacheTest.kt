package de.teutonstudio.zentralbank.leistung

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.patrykandpatrick.vico.compose.common.DashedShape
import de.teutonstudio.zentralbank.schnittstelle.DiagrammFormCache
import org.junit.Assert.*
import org.junit.Test

class DiagrammFormCacheTest {
    @Test fun umrisseBleibenBeiDichteRichtungGroesseUndVerdrängungExakt() {
        val basis = DashedShape(CircleShape, 2.dp, 4.dp)
        var berechnungen = 0
        val gezaehlt = object : Shape {
            override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
                berechnungen++
                return basis.createOutline(size, layoutDirection, density)
            }
        }
        val cache = DiagrammFormCache(gezaehlt, maximum = 3)
        val groesse = Size(3f, 240f)
        val ltr = LayoutDirection.Ltr
        val dichte = Density(1f)
        val erste = cache.createOutline(groesse, ltr, dichte)
        fun punkte(outline: Outline) = (outline as Outline.Generic).path.asAndroidPath().approximate(.001f)
        val erstePunkte = punkte(erste)
        repeat(1000) { assertSame(erste, cache.createOutline(groesse, ltr, dichte)) }
        assertEquals(1, berechnungen)
        val zweite = cache.createOutline(Size(240f, 3f), ltr, dichte)
        cache.createOutline(groesse, LayoutDirection.Rtl, dichte)
        assertSame(erste, cache.createOutline(groesse, ltr, dichte))
        cache.createOutline(groesse, ltr, Density(2f))
        assertEquals(4, berechnungen)
        assertNotSame(zweite, cache.createOutline(Size(240f, 3f), ltr, dichte))
        assertEquals(5, berechnungen)
        assertSame(erste, cache.createOutline(groesse, ltr, dichte))
        for (richtung in LayoutDirection.entries) for (density in listOf(Density(1f), Density(2f), Density(2f, 1.5f))) {
            for (size in listOf(Size(3f, 240f), Size(240f, 3f), Size(7.5f, 91.25f), Size(1f, 1f))) {
                assertArrayEquals(punkte(basis.createOutline(size, richtung, density)),
                    punkte(cache.createOutline(size, richtung, density)), 0f)
            }
        }
        assertArrayEquals("Ein bereits herausgegebener Umriss bleibt nach Verdrängung unverändert", erstePunkte, punkte(erste), 0f)
    }
}
