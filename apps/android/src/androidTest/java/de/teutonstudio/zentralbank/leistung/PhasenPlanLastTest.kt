package de.teutonstudio.zentralbank.leistung

import android.util.Log
import android.os.SystemClock
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.*
import de.teutonstudio.zentralbank.spielui.PhasenPlanUebersicht
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PhasenPlanLastTest {
    @get:Rule val compose: ComposeContentTestRule = createComposeRule()

    @Test
    fun tausendPlanschritteMitKonfliktenLassenSichOeffnenUndBearbeiten() {
        val aktion = SpielAktion.WarenkorbAendern(mapOf(Rohstoff.HOLZ to 1))
        val plan = PhasenPlan(SpielerId("Anna"), 1, ZugPhase.Epizug, 0,
            List(1_000) { PlanEintrag("p$it", aktion) })
        val konflikte = plan.eintraege.map { PlanKonflikt(it.id, "Konflikt ${it.id}") }
        var verworfen: String? = null
        var geaendert: String? = null
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = false) {
                PhasenPlanUebersicht(plan, konflikte,
                    beiAendern = { id, ersatz -> if (ersatz == null) verworfen = id else geaendert = id },
                    beiZuruecksetzen = {}, beiAbschluss = {},
                    beiAlternativen = { _, antwort -> antwort(List(2_000) { SpielAktion.WarenkorbAendern(mapOf(Rohstoff.HOLZ to it + 1)) }) })
            }
        }
        val start = SystemClock.elapsedRealtimeNanos()
        compose.onNodeWithText("Planung ansehen (1000) · Konflikte").performClick()
        compose.onNodeWithText("Epizug planen").assertIsDisplayed()
        compose.onNodeWithText("Epizug beenden").assertIsNotEnabled()
        Log.i("UI_LASTTEST", "plan_1000_oeffnen_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(1_000)
        compose.onNodeWithText("Konflikt p999").assertIsDisplayed()
        compose.onAllNodesWithText("Verwerfen").onLast().performClick()
        compose.runOnIdle { assertEquals("p999", verworfen) }
        compose.onAllNodesWithText("Bearbeiten").onLast().performClick()
        compose.onNodeWithText("Geplante Aktion ändern").assertIsDisplayed()
        compose.onNodeWithText("holz").performTextReplacement("123")
        // Der Änderungsdialog liegt über der weiterhin vorhandenen Planungsliste.
        compose.onAllNodes(hasScrollToIndexAction()).onLast().performScrollToIndex(2_000)
        compose.onAllNodes(hasScrollToIndexAction()).onLast().performScrollToIndex(0)
        compose.onNode(hasSetTextAction()).assertTextContains("123")
        compose.onAllNodes(hasScrollToIndexAction()).onLast().performScrollToIndex(2_000)
        compose.onAllNodes(hasClickAction() and hasText("Warenkorb", substring = true)).onLast().performClick()
        compose.runOnIdle { assertEquals("p999", geaendert) }
        compose.onNodeWithText("Weiterplanen").performClick()
        compose.onNodeWithText("Planung ansehen (1000) · Konflikte").assertIsDisplayed()
    }
}
