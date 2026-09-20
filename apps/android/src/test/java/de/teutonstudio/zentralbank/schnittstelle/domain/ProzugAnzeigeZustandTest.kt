package de.teutonstudio.zentralbank.schnittstelle.domain

import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt
import de.teutonstudio.zentralbank.fachlogik.modell.Spieler
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import org.junit.Assert.assertNull
import org.junit.Test

class ProzugAnzeigeZustandTest {
    @Test
    fun rundeNullErzeugtKeinenProzugDialog() {
        val anna = SpielerId("anna")
        val zustand = SpielZustand(
            spieler = listOf(Spieler(anna, "Anna")),
            spielabschnitt = Spielabschnitt.RUNDE_NULL,
        )

        assertNull(zustand.zuProzugAnzeigeZustand())
    }
}
