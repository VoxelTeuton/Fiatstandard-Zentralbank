package de.teutonstudio.zentralbank.datenbank

import de.teutonstudio.zentralbank.fachlogik.auswertung.WirtschaftsAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp
import org.junit.Assert.*
import org.junit.Test

class TestSpielstandTest {
    @Test
    fun alleReicheSindSpielbarUndHabenEineEchteRundenhistorie() {
        val (tabelle, spielstand) = erstelleTestSpielstand()
        val sitzung = spielstand.sitzung()
        val stand = sitzung.zustand
        val karte = requireNotNull(stand.karte)
        assertEquals(TESTSPIEL_RUNDE, stand.rundenzähler)
        assertEquals(TESTSPIEL_RUNDE, tabelle.aktuelleRunde - 1)
        assertEquals((1..TESTSPIEL_RUNDE).toList(), sitzung.rundenZustaende().map { it.rundenzähler })
        assertTrue(stand.ausgeschiedeneSpieler.isEmpty())
        assertTrue(stand.preisHistorie.map { it.zeitpunkt.runde }.distinct().size > 3)
        assertTrue(stand.aussenhandelsHistorie.count { it.mengeNachRohstoff.isNotEmpty() } > 3)
        assertTrue(tabelle.anleihen.size >= 7)
        assertTrue(stand.bankUndOffshoreRegelnAktiv)
        assertTrue(stand.bankAnleihen.isNotEmpty())
        assertEquals(stand.bankAnleihen.toSet(), stand.anleiheBankstandorte.keys)
        assertEquals(stand.bankAnleihen.size, stand.anleiheBankstandorte.values.toSet().size)
        assertTrue(karte.belegung.kriegseinheiten.isNotEmpty())
        assertTrue(stand.konflikte.isNotEmpty())
        stand.spieler.forEach { spieler ->
            val eigeneBauten = karte.belegung.ecken.filter { it.besitzer == spieler.id }
            assertEquals(2, eigeneBauten.size)
            assertTrue(eigeneBauten.any { it.typ == EckGebaeudeTyp.HAUPTBAHNHOF })
            assertTrue(karte.belegung.kanten.count { it.erbautVon == spieler.id } >= 3)
            val wirtschaft = requireNotNull(WirtschaftsAuswertung.fuerSpieler(stand, spieler.id))
            assertEquals(2, wirtschaft.aktuell.zonen.size)
            assertTrue(wirtschaft.aktuell.zonen.any { it.gebaeude.isNotEmpty() })
        }
    }
}
