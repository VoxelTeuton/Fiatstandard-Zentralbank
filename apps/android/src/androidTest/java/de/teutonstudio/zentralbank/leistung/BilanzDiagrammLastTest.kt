package de.teutonstudio.zentralbank.leistung

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.datenbank.*
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.schnittstelle.kategorien.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class BilanzDiagrammLastTest {
    @get:Rule val compose = createComposeRule()

    @Test fun zehntausendRundenBehaltenZoomScrollUndBedienungBeiReihenUndSkalenwechsel() {
        val spieler = List(7) { Spieler("Spieler $it", emptyMap()) }
        val spiel = Spiel(mutableListOf(Runde(0, 2f)), spieler,
            inflationsziel = Triple(2f, 1f, 3f), handel = Handelsregister(), konflikt = Kriegsregister())
        // Synthetische Finanzhistorie für das tatsächliche Register, ohne Engine-Lauf.
        val historie = List(10000) { runde -> SpielZustand(
            spieler = spieler.mapIndexed { index, mensch -> de.teutonstudio.zentralbank.fachlogik.modell.Spieler(
                SpielerId(mensch.name), mensch.name, geldkonto = Geld.mark((runde + 1L) * (index + 1))) },
            rundenzähler = runde, auslandskonto = Geld.mark(-runde * 3L), bankkonto = Geld.mark(runde * 17L)) }
        compose.setContent { CZBOracleRechnerTheme(darkTheme = true) {
            AnleihenRegister(spiel, historie, emptyMap(), spiel.rundenListe)
        } }
        val diagramm = compose.onNodeWithTag("bilanz-diagramm")
        val plot = compose.onNodeWithTag("bilanz-plot")
        fun warten() {
            compose.waitUntil(30000) { compose.onAllNodesWithTag("bilanz-plot").fetchSemanticsNodes().isNotEmpty() }
        }
        warten()
        assertTrue(diagramm.fetchSemanticsNode().config[BilanzDiagrammPunkte].sum() >= 40000)
        val vorher = diagramm.fetchSemanticsNode().config[BilanzDiagrammZoom]
        plot.performTouchInput {
            pinch(Offset(width * .4f, center.y), Offset(width * .6f, center.y),
                Offset(width * .15f, center.y), Offset(width * .85f, center.y))
        }
        compose.waitForIdle()
        val zoom = diagramm.fetchSemanticsNode().config[BilanzDiagrammZoom]
        assertTrue(zoom > vorher)
        plot.performTouchInput { swipeLeft() }
        compose.waitForIdle()
        val scroll = diagramm.fetchSemanticsNode().config[BilanzDiagrammScroll]
        assertTrue(scroll > 0f)
        compose.onNodeWithText("Spieler-Barvermögen").performClick()
        warten()
        assertEquals(listOf(1, 2, 3), diagramm.fetchSemanticsNode().config[BilanzDiagrammSichtbareReihen])
        assertEquals(zoom, diagramm.fetchSemanticsNode().config[BilanzDiagrammZoom], .0001f)
        assertEquals(scroll, diagramm.fetchSemanticsNode().config[BilanzDiagrammScroll], 1f)
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)).performSemanticsAction(SemanticsActions.SetProgress) { it(3f) }
        warten()
        compose.onNodeWithText("Y-Exponent: 3,0").assertExists()
        assertEquals(zoom, diagramm.fetchSemanticsNode().config[BilanzDiagrammZoom], .0001f)
        UiBildzeiten().use { messung ->
            for (name in listOf("Globales Barvermögen", "Globale Schulden", "Bankkonto")) {
                compose.onNodeWithText(name).performClick()
            }
            warten()
            assertTrue(diagramm.fetchSemanticsNode().config[BilanzDiagrammSichtbareReihen].isEmpty())
            assertEquals(listOf(2), diagramm.fetchSemanticsNode().config[BilanzDiagrammPunkte])
            compose.onNodeWithText("Globale Schulden").performClick()
            warten()
            assertEquals(listOf(2), diagramm.fetchSemanticsNode().config[BilanzDiagrammSichtbareReihen])
            assertTrue(diagramm.fetchSemanticsNode().config[BilanzDiagrammPunkte].sum() >= 10000)
            realeScrollGesten(compose)
            compose.waitForIdle()
            messung.protokolliere("bilanz_10000_reihen_skala_scrollen")
        }
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        compose.onNodeWithText("Global").performClick()
        compose.onNode(hasText("Spieler 6") and hasAnyAncestor(isPopup())).performClick()
        warten()
        compose.onNodeWithText("Bankschulden").assertExists()
        assertTrue(diagramm.fetchSemanticsNode().config[BilanzDiagrammPunkte].sum() >= 40000)
    }
}
