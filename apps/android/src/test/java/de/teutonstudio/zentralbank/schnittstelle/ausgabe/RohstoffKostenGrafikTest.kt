package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import de.teutonstudio.zentralbank.datenbank.Rohstoffe
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RohstoffKostenGrafikTest {
    @Test
    fun jedeKosteneinheitErhaeltEinModellInStabilerReihenfolge() {
        val kosten = linkedMapOf(Rohstoff.BRETTER to 3, Rohstoff.ZIEGEL to 2)
        val modelle = rohstoffKostenModelle(kosten)
        assertEquals(5, modelle.size)
        assertEquals(3, modelle.count { it == Rohstoff.BRETTER })
        assertEquals(2, modelle.count { it == Rohstoff.ZIEGEL })
        assertEquals(modelle, rohstoffKostenModelle(kosten.entries.reversed().associate { it.toPair() }))
    }

    @Test
    fun leereUndNichtPositiveKostenErzeugenKeineModelle() {
        assertTrue(rohstoffKostenModelle(emptyMap()).isEmpty())
        assertTrue(rohstoffKostenModelle(mapOf(Rohstoff.BRETTER to 0, Rohstoff.KOHLE to -2)).isEmpty())
    }

    @Test
    fun grosseMengenWerdenNichtGekuerzt() {
        assertEquals(120, rohstoffKostenModelle(mapOf(Rohstoff.BRETTER to 120)).size)
    }

    @Test
    fun legacyKostenVerwendenDieGemeinsameDomainZuordnung() {
        val kosten = Rohstoffe.entries.associateWith { it.ordinal + 1 }.alsDomainRohstoffKosten()
        assertEquals(Rohstoff.entries.toSet(), kosten.keys)
        assertEquals(Rohstoffe.ROHÖL.ordinal + 1, kosten[Rohstoff.ROHOEL])
        assertEquals(Rohstoffe.SCHWERÖL.ordinal + 1, kosten[Rohstoff.SCHWEROEL])
    }
}
