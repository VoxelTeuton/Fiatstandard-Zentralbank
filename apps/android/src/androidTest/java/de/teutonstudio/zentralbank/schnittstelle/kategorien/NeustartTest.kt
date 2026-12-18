package de.teutonstudio.zentralbank.schnittstelle.kategorien

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.anwendung.SpielstandUebersicht
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NeustartTest {
    @get:Rule val compose = createComposeRule()

    @Test fun defekterVerlaufErlaubtNurDenNeustartMitVorhandenerRundeNull() {
        val alt = SpielstandUebersicht(24L, listOf("Anna"), 0, "Verlauf unlesbar", hatRundeNull = true)
        var id = -1L
        compose.setContent {
            CZBTheme {
                SpielLaden({}, { _, _ -> error("Fortsetzen gesperrt") }, {},
                    listOf(alt, alt.copy(id = 25L, hatRundeNull = false)), beiNeustart = { id = it })
            }
        }
        compose.onNodeWithText("Spielnummer: 24").performClick()
        compose.onNodeWithText("Weiter").assertIsNotEnabled()
        compose.onNodeWithText("Im WLAN fortsetzen").assertDoesNotExist()
        compose.onNodeWithText("Neu starten").performClick()
        compose.runOnIdle { assertEquals(24L, id) }
        compose.onNodeWithText("Spielnummer: 25").performClick()
        compose.onNodeWithText("Neu starten").assertDoesNotExist()
    }
}
