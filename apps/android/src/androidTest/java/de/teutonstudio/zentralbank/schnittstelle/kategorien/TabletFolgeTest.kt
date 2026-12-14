package de.teutonstudio.zentralbank.schnittstelle.kategorien

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.anwendung.SpielSitzung
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.LagerBeobachtung
import de.teutonstudio.zentralbank.fachlogik.auswertung.LagerOrtBestand
import de.teutonstudio.zentralbank.fachlogik.auswertung.LagerVerlagerungsbericht
import de.teutonstudio.zentralbank.fachlogik.auswertung.OffenesWaffenstillstandsangebot
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBTheme
import de.teutonstudio.zentralbank.spielui.*
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class TabletFolgeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun pruefungUndWiederherstellungBuchenNieSelbstaendig(): Unit = with(Kuestenprobe) {
        val sitzung = SpielSitzung(start())
        val plan = requireNotNull(sitzung.planFuer(bruno))
        val verlauf = requireNotNull(sitzung.planAuswertung(bruno)?.verlauf)
        val test = StateRestorationTester(compose)
        var buchungen = 0
        test.setContent {
            CZBTheme { PhasenPlanUebersicht(plan, emptyList(), { _, _ -> }, {}, { buchungen++ }, { _, _ -> }, verlauf = verlauf) }
        }
        compose.onNodeWithText("Zugplan (0)").performClick()
        compose.onNodeWithText("Abschluss prüfen").performClick()
        test.emulateSavedInstanceStateRestore()
        compose.runOnIdle { assertEquals(0, buchungen) }
        compose.onNodeWithText("Abschluss prüfen").performClick()
        compose.onNodeWithText("Epizug beenden").performClick()
        test.emulateSavedInstanceStateRestore()
        compose.runOnIdle { assertEquals(1, buchungen) }
        compose.onNodeWithText("Zugplan (0)").assertIsDisplayed()
    }

    @Test fun entscheidungImPlanZeigtNurDieFreigegebenenAntworten(): Unit = with(Kuestenprobe) {
        val sitzung = SpielSitzung(start())
        val plan = requireNotNull(sitzung.planFuer(bruno))
        val verlauf = requireNotNull(sitzung.planAuswertung(bruno)?.verlauf)
        val angebot = OffenesWaffenstillstandsangebot(KriegId("probe"), clara, bruno)
        val offen = mutableStateOf(true)
        var antwort: SpielAktion? = null
        compose.setContent {
            CZBTheme {
                PhasenPlanUebersicht(plan, emptyList(), { _, _ -> }, {}, {}, { _, _ -> }, verlauf = verlauf,
                    abschlussSperre = if (offen.value) "Antwort erforderlich" else null,
                    angebote = {
                        WaffenstillstandsAnzeige(listOf(angebot), mapOf(bruno to "Bruno", clara to "Clara"),
                            darfHandeln = { id, _ -> id == bruno },
                            beiEntscheidung = { _, aktion -> antwort = aktion; offen.value = false })
                    })
            }
        }
        compose.onNodeWithText("Zugplan (0)").performClick()
        compose.onNodeWithText("Abschluss prüfen").assertIsNotEnabled()
        compose.onNodeWithText("Zurückziehen").assertDoesNotExist()
        compose.onNodeWithText("Annehmen").assertIsDisplayed()
        compose.onNodeWithText("Ablehnen").performClick()
        compose.runOnIdle { assertEquals(angebot.ablehnen(), antwort) }
        compose.onNodeWithText("Abschluss prüfen").assertIsEnabled()
        compose.onNodeWithText("Annehmen").assertDoesNotExist()
    }

    @Test fun lagerVorschauMitTastatureingabeUndUnterbrochenerVerbindung(): Unit = with(Kuestenprobe) {
        val quelle = LagerOrtBestand(KartenOrt.Ecke(ost), ost, 10, mapOf(Rohstoff.HOLZ to 4), true)
        val ziel = LagerOrtBestand(KartenOrt.Ecke(west), west, 9, emptyMap(), true)
        val lager = LagerBeobachtung(listOf(quelle, ziel), emptyList(), emptyMap(), setOf(Rohstoff.HOLZ),
            emptyList(), emptyList(), emptyList())
        val verbunden = mutableStateOf(true)
        var aufrufe = 0
        compose.setContent {
            CZBTheme(darkTheme = true) {
                val revision = verbunden.value
                LagerDialog(lager, bruno, ZugPhase.Epizug, Geld.mark(91), revision, beiBericht = { aktion ->
                    check(revision) { "Die Verbindung ist unterbrochen." }
                    LagerVerlagerungsbericht(emptyList(), mapOf(Rohstoff.HOLZ to Geld.mark(10)), aktion.mengen,
                        Geld.mark(20), 1, 0, Geld.mark(20).geteiltDurch(1000), ziel.frei)
                }, beiAktion = { aufrufe++; true }, beiSchliessen = {})
            }
        }
        compose.onNodeWithText("Von hier verlagern").performClick()
        compose.onNodeWithText("9 frei", substring = true).performClick()
        compose.onNodeWithText("Holz · 4 verfügbar").performClick().performTextInput("2")
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithText("4 → 2").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("0 → 2").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Verlagerung vormerken").performScrollTo().assertIsEnabled()
        compose.runOnIdle { verbunden.value = false }
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithText("Die Verbindung ist unterbrochen.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Verlagerung vormerken").assertIsNotEnabled()
        compose.runOnIdle { assertEquals(0, aufrufe) }
    }

    @Test fun schmaleWirtschaftsseiteMerktLeitzinsBeimWechsel() {
        val entwurf = SpielanlageEntwurf(startseite = SpielanlageSeite.WIRTSCHAFT)
        compose.setContent {
            CZBTheme { Box(Modifier.width(520.dp)) { SpielErstellen(entwurf, {}, { _, _ -> }, {}) } }
        }
        compose.onNodeWithText("Inflationswarenkorb").assertIsDisplayed()
        compose.onNodeWithText("Leitzins ·", substring = true).performClick()
        compose.onNodeWithText("Leitzinssatz").performTextReplacement("17.5")
        compose.onNodeWithText("Warenkorb ·", substring = true).performClick()
        compose.onNodeWithText("Leitzins ·", substring = true).performClick()
        compose.onNodeWithText("Leitzinssatz").assertTextContains("17.5")
    }
}
