package de.teutonstudio.zentralbank.daten

import de.teutonstudio.zentralbank.anwendung.SpielSitzung
import de.teutonstudio.zentralbank.daten.zuordnung.zuEntitaet
import de.teutonstudio.zentralbank.daten.zuordnung.zuGespeichertemSpiel
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class PlanungsPersistenzTest {
    @Test
    fun roomZuordnungErhaeltPhasenplanUndAlteZeilenStartenOhneEntwurf() {
        val anna = SpielerId("Anna")
        val sitzung = SpielSitzung(SpielZustand(spieler = listOf(Spieler(anna, "Anna"))))
        sitzung.planungsAktionAnwenden(SpielAktion.SpielerStilSetzen(anna, SpielerStil.AGGRESSIV)).getOrThrow()
        val gespeichert = sitzung.alsGespeichertesSpiel(7)
        val entitaet = gespeichert.zuEntitaet()
        assertEquals(gespeichert, entitaet.zuGespeichertemSpiel())
        assertTrue(entitaet.copy(planungJson = "{}").zuGespeichertemSpiel().planungen.isEmpty())
    }
}
