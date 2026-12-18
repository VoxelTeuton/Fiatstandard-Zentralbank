package de.teutonstudio.zentralbank.spielui

import com.patrykandpatrick.vico.compose.cartesian.data.LineCartesianLayerModel
import de.teutonstudio.zentralbank.fachlogik.beobachtung.*
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import java.math.BigInteger

class WlanBilanzHistorieTest {
    @Test fun zehntausendRundenStimmenFuerAlleGeldUndMengenreihenMitDerReferenzUeberein() {
        val historie = List(10000) { index -> AussenhandelsBilanzBeobachtung(index,
            Rohstoff.entries.map { rohstoff ->
                val menge = (index + 1) * (rohstoff.ordinal + 1) * if (index % 2 == 0) 1 else -1
                RohstoffBilanzBeobachtung(rohstoff, Geld.mark(menge.toLong()), menge * 2)
            }) }
        val neu = wlanBilanzReihen(historie)
        Rohstoff.entries.forEach { rohstoff ->
            val vorher = historie.map { bilanz -> bilanz.runde to bilanz.werte.first { it.rohstoff == rohstoff } }
            assertEquals(vorher.map { it.first }, neu.geld.getValue(rohstoff).x)
            assertEquals(vorher.map { it.second.geld.centWert.toDouble() / 100.0 }, neu.geld.getValue(rohstoff).y)
            assertEquals(vorher.mapIndexed { i, punkt ->
                punkt.second.menge.toDouble() - (vorher.getOrNull(i - 1)?.second?.menge ?: 0)
            }, neu.mengen.getValue(rohstoff).y)
            assertSame(neu.geld.getValue(Rohstoff.BRETTER).x, neu.mengen.getValue(rohstoff).x)
        }
        assertEquals(10000, neu.geld.getValue(Rohstoff.BRETTER).y.size)
    }

    @Test fun lueckenSindNullDoppelteWerteNehmenDenErstenUndRundenBleibenUnsortiert() {
        val historie = listOf(
            AussenhandelsBilanzBeobachtung(9, listOf(RohstoffBilanzBeobachtung(Rohstoff.BRETTER, Geld.mark(-7), -3),
                RohstoffBilanzBeobachtung(Rohstoff.BRETTER, Geld.mark(999), 999))),
            AussenhandelsBilanzBeobachtung(2, emptyList()),
            AussenhandelsBilanzBeobachtung(2, listOf(RohstoffBilanzBeobachtung(Rohstoff.BRETTER, Geld.mark(5), 8))),
        )
        val neu = wlanBilanzReihen(historie)
        assertEquals(listOf(9, 2, 2), neu.geld.getValue(Rohstoff.BRETTER).x)
        assertEquals(listOf(-7.0, 0.0, 5.0), neu.geld.getValue(Rohstoff.BRETTER).y)
        assertEquals(listOf(-3.0, 3.0, 8.0), neu.mengen.getValue(Rohstoff.BRETTER).y)
        assertEquals(listOf(0.0, 0.0, 0.0), neu.geld.getValue(Rohstoff.KOHLE).y)
        val aktualisiert = wlanBilanzReihen(historie.drop(1))
        assertEquals(listOf(0.0, 5.0), aktualisiert.geld.getValue(Rohstoff.BRETTER).y)
        assertEquals(listOf(-7.0, 0.0, 5.0), neu.geld.getValue(Rohstoff.BRETTER).y)
    }

    @Test fun leereLegendenauswahlErzeugtKeinUngueltigesVicoModell() {
        assertThrows(IllegalArgumentException::class.java) { LineCartesianLayerModel.build {} }
        assertNull(wlanDiagrammModell(emptyList()))
        val leer = wlanBilanzReihen(emptyList())
        assertTrue(leer.geld.values.all { it.x.isEmpty() && it.y.isEmpty() })
        assertTrue(leer.mengen.values.all { it.x.isEmpty() && it.y.isEmpty() })
    }

    @Test fun grosseGeldUndMengenwerteBehaltenVorzeichenUndBisherigeBegrenzung() {
        val gross = BigInteger.TEN.pow(400)
        val neu = wlanBilanzReihen(listOf(AussenhandelsBilanzBeobachtung(1, listOf(
            RohstoffBilanzBeobachtung(Rohstoff.BRETTER, Geld(gross), Int.MAX_VALUE),
            RohstoffBilanzBeobachtung(Rohstoff.KOHLE, Geld(gross.negate()), Int.MIN_VALUE),
        ))))
        assertEquals(listOf(Double.MAX_VALUE), neu.geld.getValue(Rohstoff.BRETTER).y)
        assertEquals(listOf(-Double.MAX_VALUE), neu.geld.getValue(Rohstoff.KOHLE).y)
        assertEquals(listOf(Int.MAX_VALUE.toDouble()), neu.mengen.getValue(Rohstoff.BRETTER).y)
        assertEquals(listOf(Int.MIN_VALUE.toDouble()), neu.mengen.getValue(Rohstoff.KOHLE).y)
    }
}
