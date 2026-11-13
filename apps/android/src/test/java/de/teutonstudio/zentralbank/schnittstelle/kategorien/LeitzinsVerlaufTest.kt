package de.teutonstudio.zentralbank.schnittstelle.kategorien

import de.teutonstudio.zentralbank.datenbank.Runde
import org.junit.Assert.*
import org.junit.Test

class LeitzinsVerlaufTest {
    @Test fun zehntausendHistorischeUndZukuenftigeAbfragenLesenDieHistorieNurEinmal() {
        val roh = List(10000) { Runde(it, (it % 17 - 3).toFloat()) }
        var gelesen = 0
        val gezaehlt = object : AbstractList<Runde>() {
            override val size get() = roh.size
            override fun get(index: Int): Runde { gelesen++; return roh[index] }
        }
        val index = LeitzinsVerlauf(gezaehlt, 7f)
        for (runde in 0..20000) {
            assertEquals(if (runde < 10000) (runde % 17 - 3).toFloat() else 7f, index[runde])
        }
        assertEquals(10000, gelesen)
        println("LEITZINS_VERLAUF runden=10000 abfragen=20001 historische_eintraege_gelesen=$gelesen")
    }

    @Test fun unsortierteDoppelteUndFehlendeRundenEntsprechenDerBisherigenSuche() {
        val runden = listOf(Runde(500, -2f), Runde(1, 0f), Runde(500, 8f), Runde(-3, 4f), Runde(2, 3f))
        val index = LeitzinsVerlauf(runden, 9f)
        for (runde in listOf(Int.MIN_VALUE, -3, -1, 0, 1, 2, 499, 500, 501, Int.MAX_VALUE)) {
            assertEquals(runden.find { it.index == runde }?.leitzinssatz ?: 9f, index[runde])
        }
        assertEquals(6f, LeitzinsVerlauf(emptyList(), 6f)[0])
        // Der Index bleibt ein Snapshot, wenn die externe Liste neue Daten erhält.
        val veraenderlich = runden.toMutableList()
        val vorher = LeitzinsVerlauf(veraenderlich, 9f)
        veraenderlich[0] = Runde(500, 12f)
        assertEquals(-2f, vorher[500])
        assertEquals(12f, LeitzinsVerlauf(veraenderlich, 9f)[500])
    }
}
