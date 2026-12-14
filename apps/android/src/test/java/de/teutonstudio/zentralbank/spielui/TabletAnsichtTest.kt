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

class TabletAnsichtTest {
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
