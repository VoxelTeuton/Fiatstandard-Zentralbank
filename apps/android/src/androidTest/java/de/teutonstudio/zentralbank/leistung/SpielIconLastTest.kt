package de.teutonstudio.zentralbank.leistung

import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.R
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.SpielIconCache
import org.junit.Assert.*
import org.junit.Test

class SpielIconLastTest {
    @Test
    fun kleineSymboleTeilenBitmapUndBehaltenTransparenz() {
        val res = InstrumentationRegistry.getInstrumentation().targetContext.resources
        val klein = SpielIconCache.laden(res, R.drawable.rohstoff_bretter, 50)
        val gleichGross = SpielIconCache.laden(res, R.drawable.rohstoff_bretter, 60)
        assertSame(klein, gleichGross)
        assertEquals(64, klein.width)
        assertEquals(64, klein.height)
        assertTrue(klein.hasAlpha())
        val groesser = SpielIconCache.laden(res, R.drawable.rohstoff_bretter, 100)
        assertEquals(128, groesser.width)
        assertNotSame(klein, groesser)
        repeat(1_000) { assertSame(klein, SpielIconCache.laden(res, R.drawable.rohstoff_bretter, 50)) }
        assertFalse(klein.isRecycled)
    }
}
