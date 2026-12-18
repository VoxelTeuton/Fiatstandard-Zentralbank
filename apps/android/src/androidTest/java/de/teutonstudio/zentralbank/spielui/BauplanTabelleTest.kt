package de.teutonstudio.zentralbank.spielui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class BauplanTabelleTest {
    @get:Rule val compose = createComposeRule()

    @Test fun getrenntAufklappenUndNurEineSchieneEntfernen() {
        val ich = SpielerId("A")
        fun schiene(i: Int, plan: String) = PlanEintrag("s$i",
            SpielAktion.SchieneBauen(ich, KartenKante.zwischen(KartenEcke(2*i, 0), KartenEcke(2*i+2, 0))),
            bauplan = BauplanZeile(plan, 1, i + 1))
        val eintraege = mutableStateOf(listOf(schiene(0, "a"), schiene(1, "a"), schiene(2, "b")))
        val lager = PlanBestand(Geld.NULL, mapOf(Rohstoff.BRETTER to 3))
        compose.setContent {
            CZBTheme {
                val plan = PhasenPlan(ich, 1, ZugPhase.Zug, 0, eintraege.value)
                PlanTabelle(plan, PlanVerlauf(lager, plan.eintraege.associate { it.id to lager }), emptyList(),
                    emptyList(), null, {}, { id -> eintraege.value = eintraege.value.filterNot { it.id == id } }, {}, {}, {})
            }
        }
        fun gruppe(id: String) = compose.onNodeWithTag("plan_bauplan:$id")
        fun zeile(id: String) = compose.onNodeWithTag("plan_schritt:$id")
        zeile("s0").assertDoesNotExist()
        gruppe("a").performClick()
        zeile("s1").assertIsDisplayed()
        zeile("s2").assertDoesNotExist()
        compose.onNode(hasText("Entfernen") and hasAnyAncestor(hasTestTag("plan_schritt:s0"))).performClick()
        compose.runOnIdle { assertEquals(listOf("s1", "s2"), eintraege.value.map { it.id }) }
        zeile("s1").assertIsDisplayed()
        gruppe("a").performClick()
        zeile("s1").assertDoesNotExist()
        gruppe("b").performClick()
        zeile("s2").assertIsDisplayed()
    }
}
