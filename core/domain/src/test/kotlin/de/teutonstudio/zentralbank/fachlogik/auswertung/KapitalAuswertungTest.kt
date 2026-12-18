package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.ablauf.SpielAblauf
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class KapitalAuswertungTest {
    private val a = SpielerId("a")
    private val b = SpielerId("b")
    private val bank = Anleihe(AnleiheId("bank"), a, Geld.mark(20), 500, 3, Geld.mark(1))
    private val privat = Anleihe(AnleiheId("privat"), a, Geld.mark(40), 500, 3, Geld.mark(2))
    private val faellig = Anleihe(AnleiheId("alt"), a, Geld.mark(10), 500, 1, Geld.cent(50))
    private val start = SpielZustand(
        spieler = listOf(Spieler(a, "Anna", geldkonto = Geld.mark(100)), Spieler(b, "Bert", anleihen = listOf(privat.id))),
        bankAnleihen = listOf(bank.id, faellig.id), bankkonto = Geld.mark(80),
        anleihen = listOf(bank, privat, faellig).associateBy { it.id }, rundenzähler = 2,
    )

    @Test fun nurNennwertNachAktuellemGlaeubigerUndEmittent() {
        val verkauft = start.copy(bankAnleihen = listOf(faellig.id),
            spieler = listOf(start.spieler.first(), start.spieler.last().copy(anleihen = listOf(privat.id, bank.id))))
        val reihen = KapitalAuswertung.verlauf(listOf(start.copy(rundenzähler = 1), start), verkauft, emptyMap())
        assertEquals(listOf(a, b), reihen.map { it.id })
        val punkte = reihen.first().punkte
        assertEquals(listOf(1, 2), punkte.map { it.runde })
        assertEquals(listOf(Geld.mark(30), Geld.mark(10)), punkte.map { it.geschaeftsbank })
        assertEquals(listOf(Geld.mark(40), Geld.mark(60)), punkte.map { it.mitspieler })
        assertTrue(punkte.all { it.anleihenwert == Geld.mark(70) })
        assertTrue(reihen.last().punkte.all { it.anleihenwert == Geld.NULL })
        assertEquals(MarktAuswertung.spielerMarktwert(verkauft, a), punkte.last().marktwert)
    }

    @Test fun nurGebuchteBankzinsenAuchNachRuecknahmeUndNeuladen() {
        val ablauf = SpielAblauf(start)
        ablauf.ereignisAnwenden(SpielEreignis.ProzugBegonnen(1L)).getOrThrow()
        assertTrue(ablauf.bankzinsen().isEmpty())
        val posten = ablauf.zustand.zugStatus!!.prozug.verbindlichkeiten
        assertEquals(3, posten.size)
        posten.sortedBy { it.id.anleihe == bank.id }.forEach {
            ablauf.ereignisAnwenden(SpielEreignis.VerbindlichkeitBeglichen(1L, it.id)).getOrThrow()
        }
        val erwartet = mapOf(2 to mapOf(a to Geld.mark(1)))
        assertEquals(erwartet, ablauf.bankzinsen())
        ablauf.rueckgaengig()
        assertTrue(ablauf.bankzinsen().isEmpty())
        ablauf.wiederholen().getOrThrow()
        val neu = SpielAblauf(start, ablauf.ereignisVerlauf.angewandteEreignisse)
        assertEquals(erwartet, neu.bankzinsen())
        val punkt = KapitalAuswertung.verlauf(neu.rundenZustaende(), neu.zustand, neu.bankzinsen()).first().punkte.single()
        assertEquals(Geld.mark(1), punkt.bankzinsen)
        assertEquals(Geld.mark(60), punkt.anleihenwert)
    }

    @Test fun einzelzugZaehltZinsenEinmalBeiAbschluss() {
        val ablauf = SpielAblauf(start)
        ablauf.ereignisAnwenden(SpielEreignis.ProzugBegonnen(1L)).getOrThrow()
        val einzelzug = SpielAblauf(de.teutonstudio.zentralbank.fachlogik.planung.Einzelzug.aktivieren(ablauf.zustand))
        einzelzug.ereignisAnwenden(SpielEreignis.ZugplanGebucht(1L, emptyList())).getOrThrow()
        assertEquals(mapOf(2 to mapOf(a to Geld.mark(1))), einzelzug.bankzinsen())
    }
}
