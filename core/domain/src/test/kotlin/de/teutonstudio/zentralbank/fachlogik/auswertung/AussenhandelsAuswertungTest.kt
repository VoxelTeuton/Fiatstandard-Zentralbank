package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import org.junit.Assert.assertEquals
import org.junit.Test

class AussenhandelsAuswertungTest {
    @Test
    fun einHafenErzeugtDreissigProzentAufschlagUndAbschlag() {
        assertEquals(
            Geld.cent(130),
            AussenhandelsAuswertung.gesamtpreis(Geld.mark(1), 1, 1, AussenhandelsArt.IMPORT),
        )
        assertEquals(
            Geld.cent(70),
            AussenhandelsAuswertung.gesamtpreis(Geld.mark(1), 1, 1, AussenhandelsArt.EXPORT),
        )
    }

    @Test
    fun grosshafenpunkteVerringernSpreadUndRundenCentgenau() {
        assertEquals(
            Geld.cent(117),
            AussenhandelsAuswertung.gesamtpreis(Geld.cent(101), 1, 2, AussenhandelsArt.IMPORT),
        )
        assertEquals(
            Geld.cent(85),
            AussenhandelsAuswertung.gesamtpreis(Geld.cent(101), 1, 2, AussenhandelsArt.EXPORT),
        )
    }

    @Test
    fun hyperinflationspreisBleibtAusserhalbDesLongBereichsExakt() {
        val marktpreis = Geld.cent("100000000000000000000000000000000000000")
        assertEquals(
            "130000000000000000000000000000000000000",
            AussenhandelsAuswertung.gesamtpreis(
                marktpreis,
                1,
                1,
                AussenhandelsArt.IMPORT,
            ).dezimalCent,
        )
    }
}
