package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.anwendung.SpielstandUebersicht
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.*
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.KatalogEintrag
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.passtZu
import de.teutonstudio.zentralbank.schnittstelle.eingabe.*
import de.teutonstudio.zentralbank.schnittstelle.kategorien.letztePartie
import org.junit.Assert.*
import org.junit.Test
import androidx.compose.ui.unit.dp

class TabletAnsichtTest {
    @Test fun zweiSpaltenBrauchenGenugPlatzFuerBlattUndAktionen() {
        for (breite in 320..1400) {
            val mass = blattMass(breite.dp, 700.dp, 1f)
            if (mass.spalten) {
                assertTrue(breite.dp - mass.seite - mass.rand * 3 >= 440.dp)
                assertTrue(mass.seite >= 260.dp)
            }
            if (breite >= 1000) assertTrue(mass.spalten && mass.seite in 300.dp..360.dp)
            if (breite < 720) assertFalse(mass.spalten)
        }
        assertFalse(blattMass(1024.dp, 240.dp, 1f).spalten)
        assertFalse(blattMass(800.dp, 960.dp, 2f).spalten)
    }

    @Test fun keinStueckpreisBeiTauschOderRundungsrest() {
        val ware = VertragsLeistung("A", "B", Geld.NULL, mapOf(Rohstoff.STAHL to 3))
        val geld = VertragsLeistung("B", "A", Geld.mark(30), emptyMap())
        assertEquals(Geld.mark(10), ware.stueckpreis(geld))
        assertNull(ware.stueckpreis(geld.copy(geld = Geld.mark(20))))
        assertNull(ware.stueckpreis(geld.copy(waren = mapOf(Rohstoff.BRETTER to 1))))
    }

    @Test fun fortsetzenIgnoriertTestspielUndDefekteEintraege() {
        val test = SpielstandUebersicht(-1, listOf("Test"), 1)
        val defekt = test.copy(id = 9, ladeFehler = "Inkompatibel")
        assertNull(letztePartie(listOf(test, defekt)))
        val neu = test.copy(id = 7, runde = 0)
        assertEquals(neu, letztePartie(listOf(neu, test.copy(id = 2, runde = 25), test, defekt)))
    }

    @Test fun katalogFindetAuchBeschreibung() {
        val eintrag = KatalogEintrag("bank", "Geschäftsbank", "Kauft eine Anleihe")
        assertTrue(eintrag.passtZu("  BANK "))
        assertTrue(eintrag.passtZu("anleihe"))
        assertFalse(eintrag.passtZu("Ziegeleien"))
    }

    @Test fun zwischenzeitlicherStahlBleibtTrotzUnveraendertemEndwertSichtbar() {
        val spieler = SpielerId("B")
        val schritte = listOf(
            PlanEintrag("kauf", SpielAktion.HandelsangebotAnnehmen(spieler, HandelsAngebotId(3))),
            PlanEintrag("bau", SpielAktion.FrachtschiffBauen(spieler, KartenEcke(0, 0))),
        )
        val plan = PhasenPlan(spieler, 3, ZugPhase.Epizug, 0, schritte)
        val anfang = PlanBestand(Geld.mark(91), emptyMap())
        val kauf = PlanBestand(Geld.mark(71), mapOf(Rohstoff.STAHL to 2))
        val bau = kauf.copy(rohstoffe = emptyMap())
        val zeilen = planZeilen(plan, PlanVerlauf(anfang, mapOf("kauf" to kauf, "bau" to bau)))
        assertEquals(listOf(Rohstoff.STAHL), betroffeneRohstoffe(zeilen))
        assertEquals(Geld.mark(-20), zeilen.first().aenderung?.geld)
        assertEquals(listOf(2, -2), zeilen.map { it.aenderung?.rohstoffe?.get(Rohstoff.STAHL) })
        val luecke = planZeilen(plan, PlanVerlauf(anfang, mapOf("bau" to bau)))
        assertTrue(luecke.all { it.aenderung == null })
    }

    @Test fun handschriftBleibtImSpeicherformatUndBehaeltStrichenden() {
        val linie = StiftStrich(List(4000) { StiftPunkt(it / 3999f, .5f) })
        val original = StiftZeichnung(listOf(linie, linie))
        val text = requireNotNull(original.kodieren())
        assertTrue(text.length <= 2048)
        val gelesen = requireNotNull(stiftZeichnung(text))
        assertEquals(2, gelesen.striche.size)
        gelesen.striche.forEach {
            assertEquals(linie.punkte.first(), it.punkte.first())
            assertEquals(linie.punkte.last(), it.punkte.last())
        }
        val gemischt = StiftZeichnung(List(79) { StiftStrich(linie.punkte.take(2)) } + linie)
        val komprimiert = requireNotNull(gemischt.kodieren())
        assertTrue(komprimiert.length <= 2048)
        assertEquals(80, requireNotNull(stiftZeichnung(komprimiert)).striche.size)
        assertNull(stiftZeichnung("Br"))
        assertNull(stiftZeichnung("stift1:!!!"))
        assertNull(StiftZeichnung().kodieren())
    }
}
