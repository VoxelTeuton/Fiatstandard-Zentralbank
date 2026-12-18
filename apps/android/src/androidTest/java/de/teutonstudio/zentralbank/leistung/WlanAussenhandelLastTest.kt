package de.teutonstudio.zentralbank.leistung

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.fachlogik.beobachtung.*
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import de.teutonstudio.zentralbank.spielui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class WlanAussenhandelLastTest {
    @get:Rule val compose = createComposeRule()

    @Test fun zehntausendBilanzrundenMitEinheitenwechselZoomUndVollstaendigAusgeblendetenKurven() {
        var historie by mutableStateOf(List(10000) { index -> AussenhandelsBilanzBeobachtung(index + 1,
            Rohstoff.entries.map { RohstoffBilanzBeobachtung(it, Geld.mark((index + 1L) * (it.ordinal + 1)), index - it.ordinal) }) })
        compose.setContent { CZBOracleRechnerTheme(darkTheme = true) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { WlanAussenhandelsBilanz(historie) }
        } }
        val diagramm = compose.onNodeWithTag("wlan-bilanzdiagramm")
        val plot = compose.onNodeWithTag("wlan-bilanzplot")
        fun warten() = compose.waitUntil(timeoutMillis = 10000) {
            compose.onAllNodesWithTag("wlan-bilanzplot").fetchSemanticsNodes().isNotEmpty()
        }
        warten()
        plot.performScrollTo()
        assertEquals(List(10) { 10000 }, diagramm.fetchSemanticsNode().config[WlanBilanzPunkte])
        val vorher = diagramm.fetchSemanticsNode().config[WlanBilanzZoom]
        plot.performTouchInput {
            pinch(Offset(width * .4f, center.y), Offset(width * .6f, center.y),
                Offset(width * .15f, center.y), Offset(width * .85f, center.y))
        }
        compose.waitForIdle()
        val zoom = diagramm.fetchSemanticsNode().config[WlanBilanzZoom]
        assertTrue(zoom > vorher)
        plot.performTouchInput { swipeLeft() }
        compose.waitForIdle()
        val scroll = diagramm.fetchSemanticsNode().config[WlanBilanzScroll]
        assertTrue(scroll > 0f)
        compose.onNodeWithText("Stk").performScrollTo().performClick().assertIsSelected()
        warten()
        assertEquals(List(10) { 10000 }, diagramm.fetchSemanticsNode().config[WlanBilanzPunkte])
        assertEquals(zoom, diagramm.fetchSemanticsNode().config[WlanBilanzZoom], .0001f)
        assertEquals(scroll, diagramm.fetchSemanticsNode().config[WlanBilanzScroll], 1f)
        Rohstoff.entries.forEach { rohstoff ->
            val name = rohstoff.name.lowercase().replaceFirstChar { it.uppercase() }
            compose.onNode(hasText(name) and hasClickAction()).performScrollTo().performClick()
        }
        compose.onNodeWithText("Keine Rohstoffreihen ausgewählt.").assertIsDisplayed()
        compose.onAllNodesWithTag("wlan-bilanzplot").assertCountEquals(0)
        assertTrue(diagramm.fetchSemanticsNode().config[WlanBilanzReihenSichtbar].isEmpty())
        compose.onNode(hasText("Bretter") and hasClickAction()).performScrollTo().performClick()
        warten()
        assertEquals(listOf("wlan-aussen:BRETTER"), diagramm.fetchSemanticsNode().config[WlanBilanzReihenSichtbar])
        compose.runOnIdle { historie = historie.take(2) }
        compose.waitUntil(timeoutMillis = 10000) {
            diagramm.fetchSemanticsNode().config[WlanBilanzPunkte] == listOf(2) &&
                compose.onAllNodesWithTag("wlan-bilanzplot").fetchSemanticsNodes().isNotEmpty()
        }
        compose.runOnIdle { historie = emptyList() }
        compose.onNodeWithText("Noch kein Außenhandel verbucht.").assertIsDisplayed()
        compose.onAllNodesWithTag("wlan-bilanzdiagramm").assertCountEquals(0)
    }
}
