package de.teutonstudio.zentralbank.leistung

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.R
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RegelwerkPdf
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RegelwerkVerzeichnis
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import kotlinx.serialization.json.Json
import org.junit.Rule
import org.junit.Test

class RegelwerkLastTest {
    @get:Rule val compose = createComposeRule()

    @Test fun raschesBlaetternUndVergroessernZeigenDieLetzteTatsaechlichGerenderteSeite() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName.endsWith(".uitest"))
        val index = context.resources.openRawResource(R.raw.handbuch_abschnitte).bufferedReader().use {
            Json.decodeFromString<RegelwerkVerzeichnis>(it.readText())
        }
        val start = index.abschnitte.first()
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) { RegelwerkPdf(start.kennung) } }
        fun bildAbwarten(seite: Int) = compose.waitUntil(timeoutMillis = 20000) {
            compose.onAllNodesWithContentDescription("Regelwerk, Seite ${seite + 1}").fetchSemanticsNodes().isNotEmpty()
        }
        bildAbwarten(start.seite)
        var seite = start.seite
        UiBildzeiten().use { bilder ->
            val vorwaerts = minOf(20, index.seiten.lastIndex - seite)
            repeat(vorwaerts) {
                compose.onNodeWithText("Nächste").assertIsEnabled().performClick()
                seite++
            }
            repeat(minOf(5, vorwaerts)) {
                compose.onNodeWithText("Vorherige").assertIsEnabled().performClick()
                seite--
            }
            repeat(4) { compose.onNodeWithContentDescription("Vergrößern").assertIsEnabled().performClick() }
            compose.onNodeWithText("300 %").assertIsDisplayed()
            compose.onNodeWithText("${seite + 1} / ${index.seiten.size}").assertIsDisplayed()
            bildAbwarten(seite)
            compose.onNodeWithContentDescription("Regelwerk, Seite ${seite + 1}").assertIsDisplayed()
            bilder.protokolliere("regelwerk_blaettern_zoom_300")
        }
    }
}
