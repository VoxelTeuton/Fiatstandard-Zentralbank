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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PhasenPlanLastTest {
    @get:Rule val compose: ComposeContentTestRule = createComposeRule()

    @Test
    fun spaeteAlternativenDesErstenEintragsErsetzenNichtDenLetztenEditor() {
        val plan = PhasenPlan(SpielerId("Anna"), 1, ZugPhase.Epizug, 0,
            List(1000) { PlanEintrag("p$it", SpielAktion.WarenkorbAendern(mapOf(Rohstoff.HOLZ to 1))) })
        val antworten = mutableMapOf<String, (List<SpielAktion>) -> Unit>()
        val uebernommen = mutableListOf<Pair<String, SpielAktion?>>()
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            PhasenPlanUebersicht(plan, emptyList(), beiAendern = { id, aktion -> uebernommen += id to aktion },
                beiZuruecksetzen = {}, beiAbschluss = {}, beiAlternativen = { id, antwort -> antworten[id] = antwort })
        } }
        compose.onNodeWithText("Planung ansehen (1000)").performClick()
        val liste = compose.onNodeWithTag("phasenplanung_liste")
        liste.performScrollToIndex(2)
        compose.onNode(hasText("Bearbeiten") and hasAnyAncestor(hasTestTag("plan_aktionen:p0"))).performClick()
        compose.onNodeWithText("Möglichkeiten werden geprüft …").assertIsDisplayed()
        compose.runOnIdle { assertTrue("p0" in antworten) }
        compose.onNodeWithText("Zurück").performClick()
        liste.performScrollToIndex(2000)
        compose.onNode(hasText("Bearbeiten") and hasAnyAncestor(hasTestTag("plan_aktionen:p999"))).performClick()
        compose.runOnIdle {
            assertTrue("p999" in antworten)
            antworten.getValue("p0")(listOf(SpielAktion.ZugBeenden))
        }
        compose.onNodeWithText("Möglichkeiten werden geprüft …").assertIsDisplayed()
        compose.onAllNodesWithText("Zug beenden").assertCountEquals(0)
        val passende = List(2000) { SpielAktion.WarenkorbAendern(mapOf(Rohstoff.HOLZ to it + 1)) }
        compose.runOnIdle { antworten.getValue("p999")(passende) }
        compose.onAllNodes(hasScrollToIndexAction()).onLast().performScrollToIndex(2000)
        compose.onAllNodes(hasClickAction() and hasText("Vergleichskorb", substring = true)).onLast().performClick()
        compose.runOnIdle { assertEquals(listOf("p999" to passende.last()), uebernommen) }
        compose.onNodeWithText("Weiterplanen").performClick()
    }

    @Test
    fun zwanzigtausendGlobaleUndEinzelkonflikteBleibenVollstaendigErreichbar() {
        val plan = PhasenPlan(SpielerId("Anna"), 1, ZugPhase.Epizug, 0,
            List(1000) { PlanEintrag("p$it", SpielAktion.WarenkorbAendern(mapOf(Rohstoff.HOLZ to 1))) })
        val konflikte = List(10000) { PlanKonflikt("", "Global $it") } + List(10000) { PlanKonflikt("p999", "Lokal $it") }
        val verworfen = mutableListOf<String>()
        val bearbeitet = mutableListOf<String>()
        compose.setContent { CZBOracleRechnerTheme(darkTheme = true) {
            PhasenPlanUebersicht(plan, konflikte,
                beiAendern = { id, _ -> verworfen += id }, beiZuruecksetzen = {}, beiAbschluss = {},
                beiAlternativen = { id, antwort -> bearbeitet += id; antwort(emptyList()) })
        } }
        val start = SystemClock.elapsedRealtimeNanos()
        compose.onNodeWithText("Planung ansehen (1000) · Konflikte").performClick()
        compose.onNodeWithText("Global 0").assertIsDisplayed()
        assertTrue(compose.onAllNodes(hasText("Global ", substring = true)).fetchSemanticsNodes().size < 100)
        Log.i("UI_LASTTEST", "plan_konflikte_20000_oeffnen_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
        val liste = compose.onNodeWithTag("phasenplanung_liste")
        liste.performScrollToIndex(10000)
        compose.onNodeWithText("Global 9999").assertIsDisplayed()
        liste.performScrollToIndex(21999)
        compose.onNodeWithText("Lokal 9999").assertIsDisplayed()
        compose.onNode(hasText("Verwerfen") and hasAnyAncestor(hasTestTag("plan_aktionen:p999"))).performClick()
        compose.runOnIdle { assertEquals(listOf("p999"), verworfen) }
        compose.onNode(hasText("Bearbeiten") and hasAnyAncestor(hasTestTag("plan_aktionen:p999"))).performClick()
        compose.runOnIdle { assertEquals(listOf("p999"), bearbeitet) }
        compose.onNodeWithText("Keine Alternative verfügbar.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Zurück").performClick()
        compose.onNodeWithText("Abschluss prüfen").assertIsNotEnabled()
        compose.onNodeWithText("Weiterplanen").performClick()
    }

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
        compose.onNodeWithText("Abschluss prüfen").assertIsNotEnabled()
        Log.i("UI_LASTTEST", "plan_1000_oeffnen_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(2_999)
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
        compose.onAllNodes(hasClickAction() and hasText("Vergleichskorb", substring = true)).onLast().performClick()
        compose.runOnIdle { assertEquals("p999", geaendert) }
        compose.onNodeWithText("Weiterplanen").performClick()
        compose.onNodeWithText("Planung ansehen (1000) · Konflikte").assertIsDisplayed()
    }
}
