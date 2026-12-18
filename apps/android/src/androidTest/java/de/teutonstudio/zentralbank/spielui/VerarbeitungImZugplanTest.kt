package de.teutonstudio.zentralbank.spielui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.runtime.mutableStateOf
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class VerarbeitungImZugplanTest {
    @get:Rule val compose = createComposeRule()

    private val feld = KartenFeld(2, 4, DreieckHaelfte.OBEN)
    private val fisch = SpielAktion.VerarbeitungAusfuehren(1, feld, 2, Rohstoff.FISCH)
    private val fleisch = fisch.copy(laeufe = 1, zutat = Rohstoff.FLEISCH)
    private val plan = PhasenPlan(SpielerId("Anna"), 1, ZugPhase.Zug, 0,
        listOf(PlanEintrag("a", fisch), PlanEintrag("b", fleisch)))
    private val anfang = PlanBestand(Geld.NULL, mapOf(Rohstoff.FISCH to 2, Rohstoff.FLEISCH to 1))
    private val bereich = Bereichsplan(null, emptySet(), 0, anfang.rohstoffe, emptyList(), emptyList(), emptyMap(),
        schritte = mapOf(
            "a" to PlanBestand(Geld.NULL, mapOf(Rohstoff.FISCH to -2, Rohstoff.NAHRUNG to 2)),
            "b" to PlanBestand(Geld.NULL, mapOf(Rohstoff.FLEISCH to -1, Rohstoff.NAHRUNG to 1)),
        ), ende = PlanBestand(Geld.NULL, mapOf(Rohstoff.NAHRUNG to 3)),
        laufgrenzen = listOf(Laufgrenze(feld, KartenEcke(0, 0), BauteilTyp.METZGER, 3, 3)))
    private val verlauf = PlanVerlauf(anfang, emptyMap(), bereiche = listOf(bereich))
    private val aenderungen = mutableListOf<Pair<String, SpielAktion?>>()

    @Test fun standortSchaltetVerarbeitungMitUndBleibtUnterUngeplantErreichbar() {
        val ort = KartenEcke(0, 0)
        val v = VerwaltungsVerpflichtung(VerwaltungsVerpflichtungId(1, ort),
            EckGebaeudeTyp.BAHNHOF, mapOf(Rohstoff.KOHLE to 1))
        val b = bereich.copy(standorte = setOf(ort), pflichten = listOf(v), zonen = mapOf("a" to ort, "b" to ort))
        val aktuell = mutableStateOf(plan)
        compose.setContent {
            CZBTheme {
                PhasenPlanUebersicht(aktuell.value, emptyList(), { _, _ -> }, {}, {},
                    { _, antwort -> antwort(emptyList()) }, verlauf = verlauf.copy(bereiche = listOf(b)),
                    beiBereichsauftrag = { auftrag ->
                        assertEquals(ort, auftrag.ort)
                        aktuell.value = plan.copy(unversorgt = if (auftrag.art == Bereichsauftrag.Art.AUSPLANEN)
                            setOf(ort) else emptySet())
                    })
            }
        }
        compose.onNodeWithText("Zugplan (2)", substring = true).performClick()
        compose.onNodeWithTag("plan_fixkosten").performClick()
        val haken = compose.onNodeWithTag("plan_schalter:ort:0:0")
        haken.assertIsOn().performClick()
        compose.onNodeWithText("Geplant").performClick()
        compose.onNodeWithTag("plan_schritt:a").assertDoesNotExist()
        compose.onNodeWithText("Ungeplant").performClick()
        compose.onNodeWithTag("plan_gruppieren").performClick()
        compose.onNodeWithText("Aktivität").performClick()
        compose.onNodeWithText("Instandhaltung").assertIsDisplayed()
        compose.onNodeWithTag("plan_schritt:a").assert(hasText("Ungeplant · Standort nicht versorgt"))
        haken.assertIsOff().performClick()
        compose.onNodeWithText("Keine ungeplanten Schritte.").assertIsDisplayed()
    }

    private fun oeffnen(vorschau: PlanVerlauf?, konflikte: List<PlanKonflikt> = emptyList()) {
        compose.setContent {
            CZBTheme {
                PhasenPlanUebersicht(plan, konflikte, { id, neu -> aenderungen += id to neu }, {}, {},
                    { _, antwort -> antwort(emptyList()) }, verlauf = vorschau)
            }
        }
        compose.onNodeWithText("Zugplan (2)", substring = true).performClick()
    }

    @Test fun eineZeileMitBeidenZutatenUndGetrenntBearbeitbarenSchritten() {
        oeffnen(verlauf)
        compose.onNodeWithText("Wirtschaftlich · 1").performClick()
        compose.onNodeWithTag("plan_schritt:a").assertIsDisplayed()
            .assert(hasText("1. Metzger · 3 Durchläufe") and hasText("Feld 2/4 oben"))
            .assert(hasContentDescription("Nahrung, plus 3") and hasContentDescription("Fisch, minus 2")
                and hasContentDescription("Fleisch, minus 1")).performClick()
        compose.onNodeWithTag("plan_schritt:b").assertDoesNotExist()
        compose.onNodeWithText("Schritt 2 · 1× Fleisch").performClick()
        compose.onNodeWithText("Bearbeiten").performScrollTo().performClick()
        compose.onNodeWithText("Durchläufe").performTextReplacement("2")
        compose.onNodeWithText("Änderung übernehmen").performClick()
        compose.onNodeWithText("Schritt 1 · 2× Fisch").performClick()
        compose.onNodeWithText("Verwerfen").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("b" to fleisch.copy(laeufe = 2), "a" to null), aenderungen) }
    }

    @Test fun konfliktImZweitenSchrittMarkiertDieGesamteZeile() {
        oeffnen(verlauf, listOf(PlanKonflikt("b", "Keine Läufe übrig")))
        compose.onNodeWithTag("plan_schritt:a").assert(hasText("Gesperrt · Details ansehen")).performClick()
        compose.onNodeWithTag("plan_aktionen:b").assertIsDisplayed()
        compose.onNodeWithText("Abschluss prüfen").assertIsNotEnabled()
    }

    @Test fun ohneZwischenstaendeKannAuchDerZweiteSchrittVerworfenWerden() {
        oeffnen(null)
        compose.onNodeWithText("1. Verarbeitung · Feld 2/4 oben · 3 Durchläufe").assertIsDisplayed()
        compose.onNodeWithText("Schritt 2 · 1× Fleisch").performClick()
        compose.onNodeWithText("Verwerfen").performClick()
        compose.runOnIdle { assertEquals(listOf("b" to null), aenderungen) }
    }
}
