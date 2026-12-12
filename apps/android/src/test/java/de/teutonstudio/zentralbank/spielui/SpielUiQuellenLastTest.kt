package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

class SpielUiQuellenLastTest {
    private val anna = SpielerId("anna")
    private fun beobachtung(radius: Int): SpielBeobachtung {
        val hex = KartenHexagon(radius = radius)
        return BeobachtungsAuswertung.fuerSpieler(SpielZustand(spieler = listOf(Spieler(anna, "Anna")),
            karte = Spielkarte(id = "quellen", name = "Quellen", hexagon = hex,
                gelaendefelder = hex.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) })), anna)
    }

    @Test fun gleicheGrosseQuellenWerdenAufDemWorkerVereinigtUndUiSchluesselLesenKeineEintraege() = runBlocking {
        val basis = beobachtung(32)
        val karte = requireNotNull(basis.karte)
        val aktionen = List(10000) { SpielAktion.AnleiheEmittieren(anna, Geld.mark(it + 1L), 100, 3) }
        val gelesen = AtomicInteger()
        val threads = ConcurrentHashMap.newKeySet<String>()
        fun <T> verfolgt(werte: List<T>): List<T> = object : AbstractList<T>() {
            override val size get() = werte.size
            override fun get(index: Int): T {
                gelesen.incrementAndGet(); threads += Thread.currentThread().name
                return werte[index]
            }
        }
        val gleicheKarte = karte.copy(felder = verfolgt(karte.felder), kriegseinheiten = verfolgt(karte.kriegseinheiten))
        val gleicheAktionen = verfolgt(aktionen)
        val quellen = SpielUiQuellen()
        val aufrufer = Thread.currentThread().name
        val (neu, neuAktionen) = withContext(Dispatchers.Default) {
            quellen.beobachtung(basis)
            quellen.aktionen(aktionen)
            quellen.beobachtung(basis.copy(karte = gleicheKarte)) to quellen.aktionen(gleicheAktionen)
        }
        assertSame(karte, neu!!.karte)
        assertSame(aktionen, neuAktionen)
        assertTrue(gelesen.get() >= 16144)
        assertTrue(threads.isNotEmpty())
        assertFalse("Inhaltsvergleich auf dem Aufrufer: $threads", aufrufer in threads)
        val vorSchluesseln = gelesen.get()
        repeat(1000) {
            assertEquals(SpielUiReferenz(karte), SpielUiReferenz(neu.karte!!))
            assertEquals(SpielUiReferenz(aktionen), SpielUiReferenz(neuAktionen))
            assertNotEquals(SpielUiReferenz(karte), SpielUiReferenz(gleicheKarte))
            assertNotEquals(SpielUiReferenz(aktionen), SpielUiReferenz(gleicheAktionen))
            assertEquals(SpielUiReferenz(gleicheKarte).hashCode(), SpielUiReferenz(gleicheKarte).hashCode())
            assertEquals(SpielUiReferenz(gleicheAktionen).hashCode(), SpielUiReferenz(gleicheAktionen).hashCode())
        }
        assertEquals(vorSchluesseln, gelesen.get())
        println("SPIELUI_QUELLEN felder=6144 aktionen=10000 worker_lesezugriffe=$vorSchluesseln schluesselvergleiche=6000 ui_lesezugriffe=0")
    }

    @Test fun spaeteAenderungenNeueSpielerdatenUndLeereSnapshotsWerdenNichtUebersehen() {
        val basis = beobachtung(3)
        val alt = requireNotNull(basis.karte)
        val aktion = SpielAktion.AnleiheEmittieren(anna, Geld.mark(10), 100, 3)
        val aktionen = List(10000) { aktion }
        val quellen = SpielUiQuellen()
        assertSame(basis, quellen.beobachtung(basis))
        assertSame(aktionen, quellen.aktionen(aktionen))
        val andereSpielerdaten = basis.copy(spieler = basis.spieler.map { it.copy(name = "Anna neu") }, runde = 99)
        assertSame(andereSpielerdaten, quellen.beobachtung(andereSpielerdaten))
        val geaendert = alt.copy(
            felder = alt.felder.dropLast(1) + alt.felder.last().copy(gelaende = GelaendeTyp.WALD),
            gelaendefelder = alt.gelaendefelder.dropLast(1) + alt.gelaendefelder.last().copy(gelaende = GelaendeTyp.WALD))
        val neuerStand = requireNotNull(quellen.beobachtung(andereSpielerdaten.copy(karte = geaendert)))
        assertSame(geaendert, neuerStand.karte)
        assertNotEquals(SpielUiReferenz(alt), SpielUiReferenz(neuerStand.karte!!))
        assertEquals("Anna neu", neuerStand.spieler.single().name)
        assertEquals(99, neuerStand.runde)
        val neueAktionen = aktionen.dropLast(1) + SpielAktion.ZugBeenden
        assertSame(neueAktionen, quellen.aktionen(neueAktionen))
        assertEquals(9999, quellen.aktionen(neueAktionen).count { it == aktion })
        assertEquals(10000, aktionen.size)
        assertEquals(aktion, aktionen.last())
        assertNull(quellen.beobachtung(null))
        assertTrue(quellen.aktionen(emptyList()).isEmpty())
        assertSame(basis, quellen.beobachtung(basis))
        assertSame(aktionen, quellen.aktionen(aktionen))
    }
}
