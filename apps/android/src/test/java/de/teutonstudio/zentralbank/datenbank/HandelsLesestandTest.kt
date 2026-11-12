package de.teutonstudio.zentralbank.datenbank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class HandelsLesestandTest {
    @Test
    fun indexEntsprichtDirektsucheAuchNachBuchungenUndRundenwechsel() {
        val anna = Spieler("Anna", emptyMap())
        val bernd = Spieler("Bernd", emptyMap())
        val emittent = Spieler("Emittent", emptyMap())
        val anleihe = Anleihe(emittent, 100.toZahlungsmittel(), 2.toZahlungsmittel(), 4)
        val runden = mutableListOf<Set<Handel>>(
            linkedSetOf(
                RohstoffHandel(anna, bernd, 12.toZahlungsmittel(), 2, Rohstoffe.HOLZ),
                Anleihenhandel(emittent, Geschäftsbank, anleihe, 100.toZahlungsmittel()),
            ),
            linkedSetOf(
                Anleihenhandel(Geschäftsbank, anna, anleihe, 101.toZahlungsmittel()),
                Anleihenhandel(anna, bernd, anleihe, 102.toZahlungsmittel()),
                RohstoffHandel(Ausland, anna, 8.toZahlungsmittel(), 1, Rohstoffe.LEHM),
            ),
        )
        val register = Handelsregister(runden)
        fun pruefen() {
            val erwartet = runden.flatMapIndexed { r, h -> h.filterIsInstance<Anleihenhandel>().map { r to it } }
                .groupBy { it.second.anleihe }.mapValues { it.value.toMap() }
            assertEquals(erwartet, register.erhalteAnleihenHandelsverlaeufe())
            assertEquals(runden.map { it.filterIsInstance<RohstoffHandel>().toSet() }, register.erhalteMarktpreisRelevante())
            assertEquals(runden.flatMap { h -> h.flatMap { listOf(it.besitzer, it.erwerber) +
                if (it is Anleihenhandel) listOf(it.anleihe.schuldiger) else emptyList() } }.toSet(), register.bekannteSpieler())
            val gesehen = mutableSetOf<Anleihe>()
            val emissionen = runden.map { h -> h.filterIsInstance<Anleihenhandel>().map { it.anleihe }.filter { gesehen.add(it) }.toSet() }
            assertEquals(emissionen, register.erhalteEmittierteAnleihen())
            assertSame(register.erhalteMarktpreisRelevante(), register.erhalteMarktpreisRelevante())
        }
        pruefen()
        val vorher = register.erhalteAnleihenHandelsverlaeufe()
        val alteRohstoffe = register.erhalteMarktpreisRelevante()
        register.fuegeHandelZurAktuellenRundeHinzu(Anleihenhandel(bernd, anna, anleihe, 103.toZahlungsmittel()))
        pruefen()
        assertEquals(bernd, vorher.getValue(anleihe).getValue(1).erwerber)
        val clara = Spieler("Clara", emptyMap())
        register.neueRundenDatenDefinieren(setOf(RohstoffHandel(clara, Ausland, 20.toZahlungsmittel(), 2, Rohstoffe.KOHLE)))
        pruefen()
        assertEquals(2, alteRohstoffe.size)
        assertEquals(3, register.erhalteMarktpreisRelevante().size)
    }
}
