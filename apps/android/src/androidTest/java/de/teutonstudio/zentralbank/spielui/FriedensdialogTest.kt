package de.teutonstudio.zentralbank.spielui

import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class FriedensdialogTest {
    @get:Rule val compose = createComposeRule()
    private val a = SpielerId("a")
    private val b = SpielerId("b")
    private val krieg = Konflikt(a, b)
    private val vertrag = Friedensvertrag(FriedensvertragId("frieden-1"), krieg.id, krieg.teilnehmer,
        gewinner = setOf(a), verlierer = setOf(b), ausscheidendeTeilnehmer = krieg.teilnehmer)

    private fun anzeigen(art: Friedensart, antwort: (SpielAktion.KriegsurkundeBeantworten) -> Unit) {
        val angebot = art == Friedensart.ANGEBOT
        val typ = if (angebot) EckGebaeudeTyp.BAHNHOF else EckGebaeudeTyp.HAUPTBAHNHOF
        val sieg = Belagerungssieg(krieg.id, KartenEcke(0, 0), typ, a, b, typ.belagerungsRunden,
            mapOf(Rohstoff.KOHLE to 3))
        val u = Kriegsurkunde(if (angebot) 5 else 9, art, listOf(sieg),
            if (angebot) vertrag else vertrag.copy(abgeschlossenInRunde = 9),
            stand = if (angebot) Friedensstand.ANGEBOTEN else Friedensstand.VOLLZOGEN)
        compose.setContent {
            var stand by remember { mutableStateOf(SpielEventArbeitsbereich()) }
            CZBOracleRechnerTheme(darkTheme = false) {
                SpielEventHost(stand, { stand = it }, zeichner = b, beiUrkunde = antwort,
                    anleihenArchiv = AnleihenArchiv(namen = mapOf(a to "Anna", b to "Bert"), frieden = listOf(u)),
                    spielbrett = { Text("Spielbrett") }) { _, _ -> }
            }
        }
        compose.onNodeWithTag("friedensurkunde").assertIsDisplayed()
        compose.onNodeWithText("Kriegsbeute", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Reparationen", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test fun freiwilligerVertragHatZweiEntscheidungen() {
        var antwort: SpielAktion.KriegsurkundeBeantworten? = null
        anzeigen(Friedensart.ANGEBOT) { antwort = it }
        compose.onNodeWithText("Frieden annehmen").assertIsNotEnabled()
        compose.onNodeWithText("Ablehnen").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(SpielAktion.KriegsurkundeBeantworten(b, vertrag.id, 1, ablehnen = true), antwort)
        }
    }

    @Test fun militaersiegIstVerbindlichUndKannGelesenWerden() {
        anzeigen(Friedensart.MILITAERSIEG) { fail("Schließen darf keine Unterschrift auslösen") }
        compose.onNodeWithText("Ablehnen").assertDoesNotExist()
        compose.onNodeWithText("Zurück zum Spiel").performScrollTo().performClick()
        compose.onNodeWithTag("friedensurkunde").assertDoesNotExist()
        compose.onNodeWithText("Spielbrett").assertIsDisplayed()
    }
}
