package de.teutonstudio.zentralbank.spielbrett

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpielbrettTageszeitTest {
    @Test fun innenlichtGehtInDerDaemmerungAnUndWirdNachtsAmHellsten() {
        assertEquals(0f, HimmelsDarstellung.fuerUhrzeit(12f).fensterlicht(), .001f)
        val abend = HimmelsDarstellung.fuerUhrzeit(18f).fensterlicht()
        assertTrue(abend > 0f && abend < 1f)
        assertEquals(abend, HimmelsDarstellung.fuerNachtFortschritt(0f).fensterlicht(), .001f)
        assertEquals(1f, HimmelsDarstellung.fuerNachtFortschritt(.5f).fensterlicht(), .001f)
    }

    @Test fun zeigerUndSchattenFolgenDerAngezeigtenMinute() {
        assertEquals(Zeigerwinkel(0f, 0f), zeigerwinkel(24f))
        assertEquals(Zeigerwinkel(180f, 0f), zeigerwinkel(30f))
        assertEquals(Zeigerwinkel(231.5f, 258f), zeigerwinkel(spielzugZeitfenster(1, 7).beginnStunde))
        val morgens = HimmelsDarstellung.fuerUhrzeit(7f).lichtVektor()
        val mittags = HimmelsDarstellung.fuerUhrzeit(12f).lichtVektor()
        val abends = HimmelsDarstellung.fuerUhrzeit(17f).lichtVektor()
        assertTrue(morgens.x > 0f && abends.x < 0f)
        assertTrue(mittags.y > morgens.y && mittags.y > abends.y)
    }

    @Test
    fun siebenSpielerTeilenDenSpieltagLueckenlosVonSechsBisAchtzehnUhr() {
        val fenster = (0 until 7).map { index -> spielzugZeitfenster(index, 7) }

        assertEquals("06:00–07:43", fenster.first().text)
        assertEquals("16:17–18:00", fenster.last().text)
        assertEquals(6f, fenster.first().beginnStunde, 0.0001f)
        assertEquals(18f, fenster.last().endeStunde, 0.0001f)
        fenster.zipWithNext().forEach { (vorher, nachher) ->
            assertEquals(vorher.endeStunde, nachher.beginnStunde, 0.0001f)
        }
    }

    @Test
    fun nachtAnimationLaeuftVonAbendUeberMitternachtZumMorgen() {
        val abend = HimmelsDarstellung.fuerNachtFortschritt(0f)
        val mitternacht = HimmelsDarstellung.fuerNachtFortschritt(0.5f)
        val morgen = HimmelsDarstellung.fuerNachtFortschritt(1f)

        assertEquals("18:00", abend.uhrzeitText)
        assertEquals("00:00", mitternacht.uhrzeitText)
        assertEquals("06:00", morgen.uhrzeitText)
        assertEquals(0f, abend.sterneSichtbarkeit, 0f)
        assertEquals(1f, mitternacht.sterneSichtbarkeit, 0.0001f)
        assertEquals(0f, morgen.sterneSichtbarkeit, 0f)
        assertTrue(mitternacht.mondSichtbarkeit > 0.99f)
        assertTrue(mitternacht.lichtHoeheGrad > abend.lichtHoeheGrad)
    }

    @Test
    fun zugstartBestimmtSonnenwinkelUndUhrzeit() {
        val erstesFenster = spielzugZeitfenster(0, 7)
        val mittleresFenster = spielzugZeitfenster(3, 7)

        val morgens = HimmelsDarstellung.fuerSpielzug(erstesFenster)
        val mittags = HimmelsDarstellung.fuerSpielzug(mittleresFenster)

        assertEquals("06:00", morgens.uhrzeitText)
        assertTrue(mittags.lichtAzimutGrad > morgens.lichtAzimutGrad)
        assertTrue(mittags.lichtHoeheGrad > morgens.lichtHoeheGrad)
        assertEquals(0f, mittags.nachtAnteil, 0f)
    }
}
