package de.teutonstudio.zentralbank.protokoll

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spieler
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld
import de.teutonstudio.zentralbank.fachlogik.modell.DreieckHaelfte
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ProtokollMapperTest {
    @Test
    fun metzgerRezeptBleibtInAktionUndVarianteErhalten() {
        val feld = KartenFeld(0, 1, DreieckHaelfte.OBEN)
        val aktion = SpielAktion.VerarbeitungAusfuehren(1, feld, 2, Rohstoff.FISCH)
        val variante = SpielAktion.ProzugVarianteAnwenden(1, listOf(
            SpielAktion.ProzugVariantenSchritt.Verarbeiten(feld, Rohstoff.FLEISCH),
        ))
        for (schritt in listOf(aktion, variante)) assertEquals(schritt, schritt.zuDto().zuDomain())
    }

    @Test
    fun zustandsDtoEnthaeltKeinenPasswortHash() {
        val zustand = SpielZustand(
            spieler = listOf(Spieler(SpielerId("Anna"), "Anna", passwortHash = "geheim")),
        )

        val json = Json.encodeToString(zustand.zuDto())

        assertFalse(json.contains("geheim"))
        assertFalse(json.contains("passwort", ignoreCase = true))
    }

    @Test
    fun freigegebeneAktionHatEinenVerlustfreienDtoRoundtrip() {
        val aktion: SpielAktion = SpielAktion.ProzugVarianteAnwenden(
            7L,
            listOf(SpielAktion.ProzugVariantenSchritt.Versorgen(KartenEcke(2, 3))),
        )

        assertEquals(aktion, aktion.zuDto().zuDomain())
    }
}
