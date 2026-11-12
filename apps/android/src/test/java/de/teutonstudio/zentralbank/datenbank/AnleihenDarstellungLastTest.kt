package de.teutonstudio.zentralbank.datenbank

import org.junit.Assert.assertEquals
import org.junit.Test

class AnleihenDarstellungLastTest {
    @Test
    fun vieleAnleihenBehaltenEmissionBesitzerUndVollstaendigenHandelsverlauf() {
        val anna = Spieler("Anna", emptyMap())
        val bernd = Spieler("Bernd", emptyMap())
        val anleihen = List(2_000) { Anleihe(anna, (it + 1).toZahlungsmittel(), 2.toZahlungsmittel(), 4) }
        val emissionen = anleihen.map { Anleihenhandel(anna, Geschäftsbank, it, it.sondervermögen) }.toSet()
        val erstverkaeufe = anleihen.map { Anleihenhandel(Geschäftsbank, bernd, it, it.sondervermögen) }.toSet()
        val zweitverkaeufe = anleihen.map { Anleihenhandel(bernd, anna, it, it.sondervermögen) }.toSet()
        val handel = Handelsregister(mutableListOf(emissionen, erstverkaeufe + zweitverkaeufe))
        val spiel = Spiel(
            runden = mutableListOf(Runde(0, 2f), Runde(1, 2f)),
            spieler = listOf(anna, bernd),
            inflationsziel = Triple(2f, 1f, 3f),
            handel = handel,
            konflikt = Kriegsregister(),
        )
        val start = System.nanoTime()
        val anzeigen = spiel.anleihen
        println("ANLEIHEN_LASTTEST: 2000 Anleihen, 6000 Handelsbuchungen, Darstellung ms=${(System.nanoTime() - start) / 1e6}")
        assertEquals(2_000, anzeigen.size)
        anzeigen.forEach { anzeige ->
            assertEquals(0, anzeige.emittiert)
            assertEquals(anna, anzeige.aktuellerBesitzer)
            assertEquals(setOf(0, 1), anzeige.handelsverlauf.keys)
            assertEquals(bernd, anzeige.handelsverlauf.getValue(1).besitzer)
        }
        val vorher = handel.erhalteAnleihenHandelsverlaeufe()
        val verkauf = Anleihenhandel(anna, bernd, anleihen.last(), 7.toZahlungsmittel())
        handel.fuegeHandelZurAktuellenRundeHinzu(verkauf)
        assertEquals(verkauf, handel.erhalteRelevanteAnleihenhandel(anleihen.last()).getValue(1))
        assertEquals(anna, vorher.getValue(anleihen.last()).getValue(1).erwerber)
        handel.neueRundenDatenDefinieren(setOf(Anleihenhandel(bernd, Geschäftsbank, anleihen.last(), 8.toZahlungsmittel())))
        assertEquals(setOf(0, 1, 2), handel.erhalteRelevanteAnleihenhandel(anleihen.last()).keys)
    }
}
