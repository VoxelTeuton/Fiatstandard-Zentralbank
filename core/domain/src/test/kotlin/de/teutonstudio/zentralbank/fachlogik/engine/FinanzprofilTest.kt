package de.teutonstudio.zentralbank.fachlogik.engine

import de.teutonstudio.zentralbank.fachlogik.auswertung.*
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe
import org.junit.Assert.*
import org.junit.Test

class FinanzprofilTest {
    @Test fun exakterSchwellenvergleichUndEigeneStufen() {
        val profil = Kuestenprobe.start().geldpolitik
        fun schritt(cent: Long, politik: Geldpolitik = profil) =
            RundenAuswertung.zinsaenderung(politik, Geld.cent(100000L), Geld.cent(cent))
        assertEquals(0, schritt(102499))
        assertEquals(100, schritt(102500))
        assertEquals(100, schritt(103999))
        assertEquals(200, schritt(104000))
        assertEquals(0, schritt(101501))
        assertEquals(-100, schritt(101500))
        assertEquals(-200, schritt(100000))
        assertEquals(0, schritt(0))
        val eigen = profil.copy(stufen = listOf(Zinsstufe(25, 5), Zinsstufe(75, 20), Zinsstufe(150, 40)))
        assertEquals(20, schritt(102750, eigen))
        assertEquals(-40, schritt(100500, eigen))
        assertThrows(IllegalArgumentException::class.java) { profil.copy(stufen = eigen.stufen.reversed()) }
        assertThrows(IllegalArgumentException::class.java) { profil.copy(stufen = eigen.stufen + eigen.stufen.last()) }
    }

    @Test fun strengerAnkaufRestschuldUndTilgung() {
        val papier = Anleihe(AnleiheId("S-14-01"), Kuestenprobe.bruno, Geld.mark(100), 500, 3,
            emissionsRunde = 14, geleisteteZinszahlungen = 1)
        assertFalse(AnleihenAuswertung.bankAnkaufZulaessig(papier, 500, Geld.mark(1001)))
        assertFalse(AnleihenAuswertung.bankAnkaufZulaessig(papier, 499, Geld.mark(1000)))
        assertTrue(AnleihenAuswertung.bankAnkaufZulaessig(papier, 499, Geld.cent(100001L)))
        assertEquals(Geld.mark(110), AnleihenAuswertung.offeneForderung(papier))
        assertEquals(18, papier.faelligkeitsRunde)
        assertEquals(Geld.NULL, AnleihenAuswertung.zinszahlungInRunde(18, 14, 18, Geld.mark(5)))
    }

    @Test fun kuestenlandClara() {
        fun rest(preis: Long): Geld {
            val nennwert = Geld.cent(preis)
            return Geld.cent(14280L) - nennwert + AnleihenAuswertung.zinszahlung(nennwert, 500) - Geld.mark(60)
        }
        assertEquals(Geld.cent(-1220L), rest(10000))
        assertEquals(Geld.NULL, rest(8715))
        assertEquals(Geld.cent(-1L), rest(8716))
    }
}
