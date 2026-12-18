package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import org.junit.Assert.assertEquals
import org.junit.Test

class AussenhandelsAuswertungTest {
    @Test
    fun aufteilenAendertDenPreisNichtUndJedeWeitereEinheitHatUnguenstigereKonditionen() {
        for (art in AussenhandelsArt.entries) {
            fun preis(n: Int, bisher: Long = 0) =
                AussenhandelsAuswertung.gesamtpreis(Geld.cent(10001), n, 2, art, bisher)
            assertEquals(preis(10), preis(3) + preis(2, 3) + preis(5, 5))
            assertEquals(art == AussenhandelsArt.IMPORT, preis(1, 1) > preis(1))
            assertEquals(art == AussenhandelsArt.EXPORT, preis(1, 9) < preis(1, 1))
        }
    }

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
