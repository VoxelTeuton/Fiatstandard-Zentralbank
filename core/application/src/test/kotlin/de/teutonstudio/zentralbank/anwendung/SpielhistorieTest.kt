package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe
import org.junit.Assert.*
import org.junit.Test

class SpielhistorieTest {
    @Test fun vertragBleibtFestUndJournalFindetDoppelbuchung() = with(Kuestenprobe) {
        val sitzung = SpielSitzung(start())
        fun schritt(aktion: SpielAktion) = sitzung.planungsAktionAnwenden(aktion).getOrThrow()
        schritt(angebot)
        assertEquals(Geld.mark(71), sitzung.vorschauZustand.frei(bruno).geld)
        schritt(annahme)
        schritt(bau)
        sitzung.planZuruecksetzen(bruno).getOrThrow()
        val fest = sitzung.planFuer(bruno)!!.eintraege.single()
        assertTrue(fest.fest)
        assertTrue(sitzung.planEintragAendern(bruno, fest.id).isFailure)
        schritt(bau)
        schritt(SpielAktion.ZugBeenden)
        val original = sitzung.alsGespeichertesSpiel(17, 12, mapOf("Bruno" to SpielerArbeitsbereichDatensatz()))
        val verlauf = original.historie()
        assertEquals(sitzung.zustand, verlauf.schluss)
        val handel = verlauf.journal.filter { it.urkunde == "H-12-03" }
        assertEquals(2, handel.size)
        val gegenbuchung = handel.single { it.spieler == clara }
        assertEquals(Geld.mark(20), gegenbuchung.betrag)
        assertEquals(mapOf(Rohstoff.STAHL to -2), gegenbuchung.rohstoffe)
        assertEquals(listOf(gegenbuchung), verlauf.abgleichen(verlauf.journal + gegenbuchung))
        assertTrue(verlauf.abgleichen(verlauf.journal).isEmpty())
        val kopie = original.rundenkopie(18, 12, mapOf(bruno to "Zugang1", clara to "Zugang2"), setOf(SpielerId("Anna")))
        assertEquals(Herkunft(17, 12, 0), kopie.herkunft)
        assertTrue(kopie.arbeitsbereiche.isEmpty() && kopie.ereignisse.isEmpty() && kopie.planungen.isEmpty())
        assertTrue(kopie.startzustand.spieler.first().pruefePasswort("Zugang1"))
        assertEquals(SpielerSteuerung.BOT, kopie.startzustand.spieler.last().steuerung)
        assertTrue(kopie.startzustand.handelsbelege.isEmpty())
        assertEquals(1, original.aktuellerZustand().handelsbelege.size)
    }
}
