package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.beobachtung.PreisSnapshotBeobachtung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.RohstoffPreisBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime
import java.math.BigInteger

class WlanPreisHistorieTest {
    private fun referenz(historie: List<PreisSnapshotBeobachtung>, rohstoff: Rohstoff): Pair<List<Int>, List<Double>> {
        val werte = historie.mapNotNull { snapshot -> snapshot.preise.firstOrNull { it.rohstoff == rohstoff }?.let {
            snapshot.zeitpunkt.achsenPosition to (it.preis.centWert.toDouble() / 100.0).let { wert ->
                when (wert) { Double.POSITIVE_INFINITY -> Double.MAX_VALUE; Double.NEGATIVE_INFINITY -> -Double.MAX_VALUE; else -> wert }
            }
        } }
        return werte.map { it.first } to werte.map { it.second }
    }

    @Test fun zehntausendPreisSnapshotsBeiZwanzigLegendenwechseln() {
        val historie = List(10000) { index -> PreisSnapshotBeobachtung(PreisZeitpunkt(index, index % 7, 7, index + 1L),
            Rohstoff.entries.map { RohstoffPreisBeobachtung(it, Geld.mark(index + it.ordinal + 1L)) }) }
        var punkte = 0
        val dauer = measureNanoTime {
            repeat(20) { schritt ->
                Rohstoff.entries.filter { (it.ordinal + schritt) % 3 != 0 }.forEach { rohstoff ->
                    val reihe = referenz(historie, rohstoff)
                    assertEquals(10000, reihe.first.size)
                    assertEquals(10000, reihe.second.size)
                    punkte += reihe.first.size
                }
            }
        }
        assertEquals(2_130_000, punkte)
        var vorbereitet = emptyMap<Rohstoff, WlanDiagrammReihe>()
        val aufbau = measureNanoTime { vorbereitet = wlanPreisReihen(historie) }
        val auswahl = mutableListOf<List<WlanDiagrammReihe>>()
        val wechsel = measureNanoTime {
            repeat(20) { schritt -> auswahl += Rohstoff.entries.filter { (it.ordinal + schritt) % 3 != 0 }.map { vorbereitet.getValue(it) } }
        }
        val erwartet = Rohstoff.entries.associateWith { referenz(historie, it) }
        auswahl.forEachIndexed { schritt, reihen ->
            val rohstoffe = Rohstoff.entries.filter { (it.ordinal + schritt) % 3 != 0 }
            reihen.forEachIndexed { index, reihe ->
                assertEquals(erwartet.getValue(rohstoffe[index]), reihe.x to reihe.y)
                assertSame(vorbereitet.getValue(rohstoffe[index]), reihe)
            }
        }
        println("WLAN_PREIS_LASTTEST snapshots=10000 wechsel=20 punkte=$punkte referenz_ms=${dauer / 1e6} aufbau_ms=${aufbau / 1e6} auswahl_ms=${wechsel / 1e6}")
    }

    @Test fun lueckenDoppelteRohstoffeUndUnsortierteZeitpunkteBleibenWieUebermittelt() {
        val historie = listOf(
            PreisSnapshotBeobachtung(PreisZeitpunkt(3, 2, 7, 1), listOf(
                RohstoffPreisBeobachtung(Rohstoff.BRETTER, Geld.mark(10)),
                RohstoffPreisBeobachtung(Rohstoff.BRETTER, Geld.mark(999)),
                RohstoffPreisBeobachtung(Rohstoff.KOHLE, Geld.mark(20)))),
            PreisSnapshotBeobachtung(PreisZeitpunkt(1, 0, 7, 2), emptyList()),
            PreisSnapshotBeobachtung(PreisZeitpunkt(1, 0, 7, 3), listOf(RohstoffPreisBeobachtung(Rohstoff.KOHLE, Geld.mark(30)))),
        )
        val reihen = wlanPreisReihen(historie)
        Rohstoff.entries.forEach { assertEquals(referenz(historie, it), reihen.getValue(it).let { r -> r.x to r.y }) }
        assertEquals(listOf(24), reihen.getValue(Rohstoff.BRETTER).x)
        assertEquals(listOf(10.0), reihen.getValue(Rohstoff.BRETTER).y)
        assertEquals(listOf(24, 8), reihen.getValue(Rohstoff.KOHLE).x)
        assertTrue(reihen.getValue(Rohstoff.STAHL).x.isEmpty())
        assertTrue(wlanPreisReihen(emptyList()).values.all { it.x.isEmpty() && it.y.isEmpty() })
    }

    @Test fun geldwerteBleibenIdentischUndUnendlicheDarstellungWirdBegrenzt() {
        val gross = BigInteger.TEN.pow(400)
        val werte = listOf(Geld(gross), Geld(gross.negate()), Geld(BigInteger.valueOf(123)), Geld.NULL)
        val historie = werte.mapIndexed { index, geld -> PreisSnapshotBeobachtung(
            PreisZeitpunkt(index, 0, 7, index + 1L), listOf(RohstoffPreisBeobachtung(Rohstoff.BRETTER, geld))) }
        val reihe = wlanPreisReihen(historie).getValue(Rohstoff.BRETTER)
        assertEquals(listOf(Double.MAX_VALUE, -Double.MAX_VALUE, 1.23, 0.0), reihe.y)
        assertEquals(referenz(historie, Rohstoff.BRETTER), reihe.x to reihe.y)
    }

    @Test fun neueHistorieAendertKeineBereitsAusgegebenenReihen() {
        val erster = PreisSnapshotBeobachtung(PreisZeitpunkt(1, 0, 7, 1), listOf(RohstoffPreisBeobachtung(Rohstoff.BRETTER, Geld.mark(3))))
        val alt = wlanPreisReihen(listOf(erster))
        val neu = wlanPreisReihen(listOf(erster.copy(preise = listOf(RohstoffPreisBeobachtung(Rohstoff.BRETTER, Geld.mark(4)))),
            erster.copy(zeitpunkt = PreisZeitpunkt(2, 0, 7, 2))))
        assertEquals(listOf(3.0), alt.getValue(Rohstoff.BRETTER).y)
        assertEquals(listOf(4.0, 3.0), neu.getValue(Rohstoff.BRETTER).y)
        assertEquals(listOf(8, 15), neu.getValue(Rohstoff.BRETTER).x)
    }
}
