package de.teutonstudio.zentralbank.fachlogik.modell

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GeldTest {
    @Test
    fun markWirdInternAlsCentGespeichert() {
        assertEquals(100L, Geld.mark(1).cent)
        assertEquals(12345L, Geld.cent(12345).cent)
    }

    @Test
    fun rechnetCentbasiert() {
        val start = Geld.mark(10)
        val gebuehr = Geld.cent(25)

        assertEquals(Geld.cent(1025), start + gebuehr)
        assertEquals(Geld.cent(975), start - gebuehr)
        assertEquals(Geld.mark(30), start * 3)
    }

    @Test
    fun formatiertAlsMarkMitZweiCentstellen() {
        assertEquals("12,34 ℳ", Geld.cent(1234).zuMarkString())
        assertEquals("-12,34 ℳ", Geld.cent(-1234).zuMarkString())
    }

    @Test
    fun hyperinflationsbetraegeBleibenExaktUndWerdenAlsDezimalstringSerialisiert() {
        val riesig = Geld.cent("99999999999999999999999999999999999999")
        val verdoppelt = riesig * 2

        assertEquals(
            "199999999999999999999999999999999999998",
            verdoppelt.dezimalCent,
        )
        assertEquals(
            "\"199999999999999999999999999999999999998\"",
            Json.encodeToString(GeldDezimalstringSerializer, verdoppelt),
        )
        assertEquals(
            verdoppelt,
            Json.decodeFromString(
                GeldDezimalstringSerializer,
                "\"199999999999999999999999999999999999998\"",
            ),
        )
    }

    @Test
    fun longKompatibilitaetsansichtLehntUebergrosseBetraegeAusdruecklichAb() {
        assertThrows(ArithmeticException::class.java) {
            Geld.cent("99999999999999999999999999999999999999").cent
        }
    }
}
