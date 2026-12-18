package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NeuverschuldungTest {
    @get:Rule val compose = createComposeRule()

    @Test fun gesunkeneKreditgrenzeErlaubtTeiltilgung() {
        val id = AnleiheId("anleihe-7")
        val aktion = SpielAktion.AnleiheAufstocken(SpielerId("anna"), id, Geld.mark(80), 500, 3)
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = true) {
                Neuverschuldung(listOf(aktion), mapOf(id to Geld.mark(100)), 100, { _, _ -> },
                    freiesGeld = Geld.mark(20), laufzeitJeAnleihe = mapOf(id to 5))
            }
        }
        compose.onNodeWithText("Neuverschuldung").performClick()
        compose.onNodeWithText("Teiltilgung aus Eigenkapital · 20,00 ℳ").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Ablösen").assertIsEnabled()
        de.teutonstudio.zentralbank.bankTestbild("teiltilgung")
    }

    @Test fun teiltilgungUndAuszahlungWerdenVorDemAbloesenAngezeigt() {
        val id = AnleiheId("anleihe-7")
        val aktion = SpielAktion.AnleiheAufstocken(SpielerId("anna"), id, Geld.mark(130), 500, 3)
        var gewaehlt: SpielAktion.AnleiheAufstocken? = null
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = true) {
                Neuverschuldung(listOf(aktion), mapOf(id to Geld.mark(100)), 100,
                    { neu, fertig -> gewaehlt = neu; fertig(true) },
                    freiesGeld = Geld.mark(20), laufzeitJeAnleihe = mapOf(id to 5))
            }
        }
        compose.onNodeWithText("Neuverschuldung").performClick()
        compose.onNodeWithText("Überschuss zum Eigenkapital · 30,00 ℳ").performScrollTo().assertIsDisplayed()
        val feld = compose.onAllNodes(hasSetTextAction())[0]
        feld.performTextReplacement("100")
        compose.onNodeWithText("Eigenkapital bleibt unverändert").assertExists()
        feld.performTextReplacement("79,99")
        compose.onNodeWithText("Für die Teiltilgung fehlen 0,01 ℳ.").assertExists()
        compose.onNodeWithText("Ablösen").assertIsNotEnabled()
        feld.performTextReplacement("80")
        compose.onNodeWithText("Teiltilgung aus Eigenkapital · 20,00 ℳ").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Ablösen").assertIsEnabled().performClick()
        for (titel in listOf("Zum Handelsvertrag", "Vertrag abschließen")) {
            compose.runOnIdle { assertEquals(null, gewaehlt) }
            compose.onNodeWithTag("vertrag-zeichnung").performScrollTo().performTouchInput { swipeRight() }
            compose.onNodeWithText(titel).performScrollTo().performClick()
        }
        compose.runOnIdle {
            assertEquals("Geschäftsbank", gewaehlt?.zeichnung?.vertrag?.kaeufer)
            assertEquals(aktion.copy(neuerNennwert = Geld.mark(80)), gewaehlt?.copy(zeichnung = null))
        }
    }
}
