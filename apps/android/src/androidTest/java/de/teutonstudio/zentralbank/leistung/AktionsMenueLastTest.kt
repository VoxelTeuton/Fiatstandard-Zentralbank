package de.teutonstudio.zentralbank.leistung

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerStil
import de.teutonstudio.zentralbank.schnittstelle.kategorien.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class AktionsMenueLastTest {
    @get:Rule val compose = createComposeRule()

    @Test fun zehntausendEintraegeBleibenAuswaehlbarUndSchliessenErreichbar() {
        val eintraege = List(10000) { AngezeigteAktion("stapel-$it", "Truppenstapel $it") }
        var zustand by mutableStateOf(AktionsMenueZustand("Anna", emptyList(), AktionsBereich.TRUPPEN, eintraege))
        val gewaehlt = mutableListOf<String>()
        var geschlossen = 0
        var bestaetigt = 0
        compose.setContent { CZBOracleRechnerTheme(darkTheme = true) {
            Box(Modifier.size(320.dp, 400.dp)) {
                AktionsMenue(zustand, {}, { id ->
                    gewaehlt += id
                    zustand = zustand.copy(bestaetigung = AktionsBestaetigung("Bewegung bestätigen", id))
                }, { bestaetigt++; zustand = zustand.copy(bestaetigung = null) },
                    { zustand = zustand.copy(bestaetigung = null) }, {}, {}, { geschlossen++ }, false, {})
            }
        } }
        compose.onNodeWithText("Schließen").assertIsDisplayed().performClick()
        assertTrue(compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().size < 100)
        UiBildzeiten().use { messung ->
            val liste = compose.onNode(hasScrollToIndexAction())
            repeat(3) {
                liste.performTouchInput { swipeUp() }
                liste.performScrollToIndex(9999)
                compose.onNodeWithText("Truppenstapel 9999").assertIsDisplayed()
                compose.onNodeWithText("Schließen").assertIsDisplayed()
                liste.performScrollToIndex(0)
                compose.onNodeWithText("Truppenstapel 0").assertIsDisplayed()
            }
            liste.performScrollToIndex(9999)
            compose.onNodeWithText("Truppenstapel 9999").performClick()
            compose.onNodeWithText("Bewegung bestätigen").assertIsDisplayed()
            compose.onNodeWithText("Abbrechen").performClick()
            compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
            compose.onNodeWithText("Truppenstapel 0").performClick()
            compose.onNodeWithText("Bestätigen").performClick()
            compose.onNodeWithText("Schließen").assertIsDisplayed().performClick()
            messung.protokolliere("aktionsmenue_10000_eintraege_scroll_auswahl_bestaetigung")
        }
        compose.runOnIdle {
            assertEquals(listOf("stapel-9999", "stapel-0"), gewaehlt)
            assertEquals(1, bestaetigt)
            assertEquals(2, geschlossen)
        }
    }

    @Test fun ladenFehlerLeereListeUndKiStilLassenSichWeiterBedienen() {
        var zustand by mutableStateOf(AktionsMenueZustand("Anna", emptyList(), AktionsBereich.TRUPPEN, wirdGeladen = true))
        var erneut = 0
        var stil: SpielerStil? = null
        var geschlossen = 0
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            Box(Modifier.size(320.dp, 400.dp)) {
                AktionsMenue(zustand, {}, {}, {}, {}, { erneut++ }, { stil = it }, { geschlossen++ }, false, {})
            }
        } }
        compose.onNodeWithText("Bereich wird geladen …").assertIsDisplayed()
        compose.onNodeWithText("Schließen").assertIsDisplayed()
        compose.runOnIdle { zustand = zustand.copy(wirdGeladen = false, fehler = "Testfehler") }
        compose.onNodeWithText("Testfehler").assertIsDisplayed()
        compose.onNodeWithText("Erneut versuchen").performClick()
        compose.runOnIdle { zustand = zustand.copy(fehler = null) }
        compose.onNodeWithText("Für diesen Bereich sind aktuell keine Aktionen verfügbar.").assertIsDisplayed()
        compose.runOnIdle { zustand = zustand.copy(ausgewaehlterBereich = AktionsBereich.KI) }
        val ziel = SpielerStil.entries.last()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(SpielerStil.entries.lastIndex)
        compose.onNodeWithText(ziel.name).assertIsDisplayed().performClick()
        compose.onNodeWithText("Schließen").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, erneut); assertEquals(ziel, stil); assertEquals(1, geschlossen) }
    }
}
