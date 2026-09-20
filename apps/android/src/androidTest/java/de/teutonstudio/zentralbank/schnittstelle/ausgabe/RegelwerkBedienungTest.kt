package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.R
import kotlinx.serialization.json.Json
import org.junit.Rule
import org.junit.Test

class RegelwerkBedienungTest {
    @get:Rule val compose = createComposeRule()

    private fun wartenBisLesbar() {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Inhalt").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun oeffnenUndSchliessenErhaeltUnbestaetigteEingabe() {
        compose.setContent {
            MaterialTheme {
                Column {
                    var eingabe by remember { mutableStateOf("") }
                    OutlinedTextField(eingabe, { eingabe = it }, Modifier.testTag("eingabe"))
                    RegelwerkSchaltflaeche(RegelwerkAbschnitt.ANLEIHEN)
                }
            }
        }
        compose.onNodeWithTag("eingabe").performTextInput("Unbestätigtes Angebot")
        compose.onNodeWithText("Regelwerk").performClick()
        wartenBisLesbar()
        compose.onNodeWithText("Schließen").performClick()
        compose.onNodeWithTag("eingabe").assertTextContains("Unbestätigtes Angebot")
    }

    @Test fun abschnittInhaltsauswahlUndWiederherstellungBehaltenSeiteUndVergroesserung() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val index = context.resources.openRawResource(R.raw.handbuch_abschnitte).bufferedReader().use {
            Json.decodeFromString<RegelwerkVerzeichnis>(it.readText())
        }
        val start = index.abschnitte.single { it.kennung == "art:bankanleihe" }
        val ziel = index.abschnitte.single { it.kennung == "art:handel" }
        val wiederherstellung = StateRestorationTester(compose)
        wiederherstellung.setContent { MaterialTheme { zeigeHandbuch(abschnitt = RegelwerkAbschnitt.ANLEIHEN) } }
        wartenBisLesbar()
        compose.onNodeWithText("${start.seite + 1} / ${index.seiten.size}").assertIsDisplayed()
        compose.onNodeWithText("Inhalt").performClick()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(index.abschnitte.indexOf(ziel))
        compose.onNodeWithText(ziel.titel).performClick()
        compose.onNodeWithText("${ziel.seite + 1} / ${index.seiten.size}").assertIsDisplayed()
        compose.onNodeWithContentDescription("Vergrößern").performClick()
        compose.onNodeWithText("150 %").assertIsDisplayed()
        wiederherstellung.emulateSavedInstanceStateRestore()
        wartenBisLesbar()
        compose.onNodeWithText("${ziel.seite + 1} / ${index.seiten.size}").assertIsDisplayed()
        compose.onNodeWithText("150 %").assertIsDisplayed()
    }
}
