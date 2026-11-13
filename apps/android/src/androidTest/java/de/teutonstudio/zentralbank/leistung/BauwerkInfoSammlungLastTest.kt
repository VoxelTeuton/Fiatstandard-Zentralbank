package de.teutonstudio.zentralbank.leistung

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import de.teutonstudio.zentralbank.spielbrett.*
import io.github.sceneview.math.Position
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class BauwerkInfoSammlungLastTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun tausendDetailsBewahrenTruppenwahlBeimRecyclingUndAnsichtswechsel() {
        val truppen = List(10) { "Truppe $it" }
        val ecke = KartenEcke(0, 0)
        val alle = List(1000) { index ->
            BauwerkHoverZiel("ziel-$index", SpielObjektTyp("Objekt $index", Color.Blue,
                SpielObjektForm.HAUPTBAHNHOF), Position(), Position(), .1f, 0, Position(),
                ecke = if (index == 999) ecke else null,
                objektId = if (index == 999) "Route 999" else null,
                objektIds = if (index == 0) truppen else emptyList())
        }
        var ziele by mutableStateOf(alle)
        var beweglich by mutableStateOf(truppen.toSet())
        var bewegt: List<String>? = null
        var aufgewertet: KartenEcke? = null
        var route: String? = null
        var geschlossen = 0
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                BauwerkInfoEbene(ziele, remember { mutableStateOf(mapOf("ziel-0" to Offset(350f, 350f))) },
                    IntSize(constraints.maxWidth, constraints.maxHeight), PaddingValues(0.dp),
                    setOf(ecke), setOf("Route 999"), beweglich,
                    { aufgewertet = it }, { route = it }, { bewegt = it }, { geschlossen++ },
                    Modifier.fillMaxSize())
            }
        } }
        compose.onNodeWithText("1000 Objektdetails").assertIsDisplayed()
        compose.onNodeWithText("−").performClick()
        compose.onNodeWithText("9 von 10").assertIsDisplayed()
        val liste = compose.onNodeWithContentDescription("Angeheftete Objektdetails")
        liste.performScrollToNode(hasText("Objekt 999"))
        compose.onNodeWithText("Objekt 0").assertDoesNotExist()
        compose.onNodeWithText("Aufwerten").performClick()
        compose.onNodeWithText("Route ändern").performClick()
        compose.runOnIdle { assertEquals(ecke, aufgewertet); assertEquals("Route 999", route) }
        liste.performScrollToNode(hasText("Objekt 0"))
        compose.onNodeWithText("9 von 10").assertIsDisplayed()
        compose.onNodeWithText("9 Truppen bewegen").performClick()
        compose.runOnIdle { assertEquals(truppen.take(9), bewegt); ziele = listOf(alle.first()) }
        compose.onNodeWithContentDescription("Angeheftete Objektdetails").assertDoesNotExist()
        compose.onNodeWithText("9 von 10").assertIsDisplayed()
        compose.runOnIdle { ziele = alle }
        compose.onNodeWithText("9 von 10").assertIsDisplayed()
        compose.runOnIdle { beweglich = truppen.take(4).toSet() }
        compose.onNodeWithText("4 von 4").assertIsDisplayed()
        compose.onNodeWithText("4 Truppen bewegen").performClick()
        compose.runOnIdle { assertEquals(truppen.take(4), bewegt) }
        compose.onNodeWithText("−").performClick()
        compose.onNodeWithText("3 von 4").assertIsDisplayed()
        compose.runOnIdle { ziele = alle.drop(1) }
        compose.onNodeWithText("Objekt 0").assertDoesNotExist()
        compose.runOnIdle { ziele = alle }
        compose.onNodeWithText("4 von 4").assertIsDisplayed()
        compose.onNodeWithText("Schließen").performClick()
        compose.runOnIdle { assertEquals(1, geschlossen) }
    }
}
