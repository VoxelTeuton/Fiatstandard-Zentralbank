package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class TruppenBewegungsStartLastTest {
    private val anna = SpielerId("Anna")
    private val bernd = SpielerId("Bernd")
    private val start = KartenKante.zwischen(KartenEcke(0, 0), KartenEcke(1, 1))
    private val anders = KartenKante.zwischen(KartenEcke(1, 1), KartenEcke(2, 2))

    @Test fun zehntausendGewaehlteIdsUnterZwanzigtausendEinheitenBehaltenDenStart() {
        val einheiten = List(20000) { index -> KriegsEinheitBelegung("t$index", KriegsEinheitTyp.PANZER,
            if (index < 10000) anna else bernd, ort = KartenOrt.Kante(if (index < 10000) start else anders)) }
        val roh = (9999 downTo 0).map { "t$it" }
        var vergleiche = 0L
        val ids = object : AbstractList<String>() {
            override val size get() = roh.size
            override fun get(index: Int) = roh[index]
            override fun contains(element: String): Boolean {
                for (id in roh) { vergleiche++; if (id == element) return true }
                return false
            }
        }
        var erhalten: KartenKante? = null
        val dauer = measureNanoTime { erhalten = truppenBewegungsStart(einheiten, ids, anna) }
        assertEquals(start, erhalten)
        println("TRUPPEN_START einheiten=20000 auswahl=10000 listenvergleiche=$vergleiche dauer_ms=${dauer / 1e6}")
        assertEquals(0L, vergleiche)
        assertEquals("t9999", ids.first())
        assertEquals("t0", ids.last())
    }

    private fun referenz(einheiten: List<KriegsEinheitBelegung>, ids: List<String>, spieler: SpielerId?): KartenKante? {
        val gewaehlt = einheiten.filter { it.id in ids }
        val start = gewaehlt.map { it.position }.distinct().singleOrNull() ?: return null
        return start.takeIf { gewaehlt.size == ids.size && gewaehlt.none { it.besitzer != spieler } }
    }
    @Test fun ungueltigeAuswahlenBesitzerPositionenUndDoppelteIdsBleibenWieBisher() {
        val a = KriegsEinheitBelegung("a", KriegsEinheitTyp.PANZER, anna, ort = KartenOrt.Kante(start))
        val einheiten = listOf(a, a.copy(id = "b"), a.copy(id = "c", besitzer = bernd), a.copy(id = "d", ort = KartenOrt.Kante(anders)))
        val auswahl = listOf(emptyList(), listOf("a"), listOf("b", "a"), listOf("a", "c"), listOf("a", "d"),
            listOf("a", "fehlt"), listOf("a", "a"), listOf("fehlt"), listOf("c"))
        for (daten in listOf(einheiten, einheiten.reversed(), listOf(a, a), emptyList())) {
            for (ids in auswahl) for (spieler in listOf(anna, bernd, null)) {
                assertEquals("$ids / $spieler", referenz(daten, ids, spieler), truppenBewegungsStart(daten, ids, spieler))
            }
        }
        assertEquals(start, truppenBewegungsStart(listOf(a), listOf("a"), anna))
        assertNull(truppenBewegungsStart(listOf(a.copy(besitzer = bernd)), listOf("a"), anna))
        assertNull(truppenBewegungsStart(listOf(a.copy(ort = KartenOrt.Kante(anders)), a.copy(id = "b")), listOf("a", "b"), anna))
    }

}
