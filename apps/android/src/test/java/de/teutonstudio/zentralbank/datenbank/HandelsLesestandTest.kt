package de.teutonstudio.zentralbank.datenbank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class HandelsLesestandTest {
    @Test
    fun spielerOhneBuchungHatNullSaldoUndNullSchuldenAuchNebenAktivemEmittenten() {
        val anna = Spieler("Anna", emptyMap())
        val bernd = Spieler("Bernd", emptyMap())
        val anleihe = Anleihe(anna, 100.toZahlungsmittel(), 2.toZahlungsmittel(), 4)
        val register = Handelsregister(mutableListOf(
            setOf<Handel>(Anleihenhandel(anna, Geschäftsbank, anleihe, 100.toZahlungsmittel())),
            emptySet(),
        ))
        for (runde in 0..1) {
            assertEquals(Zahlungsmittel(), register.erhalteSpielerSaldoZurRunde(runde, bernd))
            assertEquals(Zahlungsmittel(), register.erhalteSpielerSchuldenZurRunde(runde, bernd))
            assertEquals(Zahlungsmittel(), register.erhalteSpielerZinsschuldenZurRunde(runde, bernd))
            assertEquals(Zahlungsmittel(), register.erhalteSpielerKombinierteSchuldenZurRunde(runde, bernd))
        }
        assertEquals(100.toZahlungsmittel(), register.erhalteSpielerSaldoZurRunde(0, anna))
        assertEquals(98.toZahlungsmittel(), register.erhalteSpielerSaldoZurRunde(1, anna))
        assertEquals(100.toZahlungsmittel(), register.erhalteSpielerSchuldenZurRunde(1, anna))
        assertEquals(6.toZahlungsmittel(), register.erhalteSpielerZinsschuldenZurRunde(1, anna))
        val leer = Handelsregister()
        assertEquals(Zahlungsmittel(), leer.erhalteSpielerSaldoZurRunde(0, anna))
        assertEquals(Zahlungsmittel(), leer.erhalteSpielerKombinierteSchuldenZurRunde(0, anna))
    }

    @Test
    fun indexEntsprichtDirektsucheAuchNachBuchungenUndRundenwechsel() {
        val anna = Spieler("Anna", emptyMap())
        val bernd = Spieler("Bernd", emptyMap())
        val emittent = Spieler("Emittent", emptyMap())
        val anleihe = Anleihe(emittent, 100.toZahlungsmittel(), 2.toZahlungsmittel(), 4)
        val runden = mutableListOf<Set<Handel>>(
            linkedSetOf(
                RohstoffHandel(anna, bernd, 12.toZahlungsmittel(), 2, Rohstoffe.BRETTER),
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
