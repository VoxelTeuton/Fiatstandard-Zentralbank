package de.teutonstudio.zentralbank.schnittstelle.domain

import de.teutonstudio.zentralbank.fachlogik.modell.Anleihe
import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheId
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spieler
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import org.junit.Assert.assertEquals
import org.junit.Test

class SpielerFinanzverlaufTest {
    @Test
    fun verwendetDomainGeldUndOffeneBankschuldStattLegacyTabellen() {
        val anna = SpielerId("Anna")
        val anleiheId = AnleiheId("A-1")
        val zustand = SpielZustand(
            spieler = listOf(Spieler(anna, "Anna", geldkonto = Geld.mark(275))),
            anleihen = mapOf(
                anleiheId to Anleihe(
                    id = anleiheId,
                    emittent = anna,
                    nennwert = Geld.mark(100),
                    zinsBasispunkte = 500,
                    laufzeitRunden = 3,
                    geleisteteZinszahlungen = 1,
                ),
            ),
            bankAnleihen = listOf(anleiheId),
            rundenzähler = 2,
        )

        val stand = listOf(zustand).zuSpielerFinanzverlauf().single()

        assertEquals(275.0, stand.geld.getValue(anna).zuDiagrammMark(), 0.0)
        assertEquals(110.0, stand.schulden.getValue(anna).zuDiagrammMark(), 0.0)
        assertEquals(110.0, stand.bankschulden.getValue(anna).zuDiagrammMark(), 0.0)
    }
}
