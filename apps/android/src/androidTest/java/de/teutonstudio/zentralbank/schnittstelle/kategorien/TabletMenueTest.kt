package de.teutonstudio.zentralbank.schnittstelle.kategorien

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.anwendung.SpielSitzung
import de.teutonstudio.zentralbank.anwendung.SpielstandUebersicht
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBTheme
import de.teutonstudio.zentralbank.spielui.PhasenPlanUebersicht
import de.teutonstudio.zentralbank.spielui.VertragsZeichen
import de.teutonstudio.zentralbank.spielui.stiftZeichnung
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class TabletMenueTest {
    @get:Rule val compose = createComposeRule()

    private fun bild(name: String) {
        if (InstrumentationRegistry.getArguments().getString("bilder") != "true") return
        compose.waitForIdle()
        val test = InstrumentationRegistry.getInstrumentation()
        test.uiAutomation.waitForIdle(400, 4000)
        val bild = test.uiAutomation.takeScreenshot()
        java.io.File(test.targetContext.getExternalFilesDir(null), "$name.png").outputStream().use {
            bild.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        bild.recycle()
    }

    @Test fun hauptmenueSchmalUndDunkel() {
        var geladen = -1L
        compose.setContent {
            CZBTheme(darkTheme = true) {
                Box(Modifier.size(360.dp, 640.dp)) {
                    Hauptmenü({}, {}, {}, {}, letzte = SpielstandUebersicht(7, listOf("Ada", "Bruno"), 12),
                        beiFortsetzen = { geladen = it })
                }
            }
        }
        bild("schmal")
        compose.onNodeWithText("Fortsetzen").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(7L, geladen) }
        listOf("Vorlagen", "Lebensräume", "Regelbuch", "Spielstände").forEach {
            compose.onNodeWithText(it).assertIsDisplayed()
        }
        compose.onNodeWithText("Partie gründen").performScrollTo().performClick()
        compose.onNodeWithText("Auf diesem Gerät").assertIsDisplayed()
        compose.onNodeWithText("Netzwerkpartie").assertIsDisplayed()
    }

    @Test fun zeichnungUebernehmenUndDurchKuerzelErsetzen() {
        val zeichen = mutableStateOf("")
        compose.setContent {
            CZBTheme(darkTheme = true) {
                androidx.compose.foundation.layout.Column {
                    VertragsZeichen("Clara", zeichen.value) { zeichen.value = it }
                }
            }
        }
        compose.onNodeWithText("Mit Stift oder Finger zeichnen").performClick()
        compose.onNodeWithText("Übernehmen").assertIsNotEnabled()
        compose.onNodeWithTag("vertrag-zeichnung").performTouchInput { swipeRight() }
        compose.onNodeWithText("Übernehmen").performClick()
        compose.onNodeWithContentDescription("Handschriftlich bestätigt").assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, stiftZeichnung(zeichen.value)?.striche?.size) }
        compose.onNodeWithText("Zeichnung entfernen").performClick()
        compose.onNodeWithText("Kürzel · Clara").performTextReplacement("Cl")
        compose.runOnIdle { assertEquals("Cl", zeichen.value) }
    }

    @Test fun vomZugplanZumBelegUndZurueck(): Unit = with(Kuestenprobe) {
        val sitzung = SpielSitzung(start())
        sitzung.lokalerVertrag(angebot.copy(kuerzel = "Br"), "Cl").getOrThrow()
        sitzung.planungsAktionAnwenden(bau).getOrThrow()
        val plan = requireNotNull(sitzung.planFuer(bruno))
        val auswertung = requireNotNull(sitzung.planAuswertung(bruno))
        compose.setContent {
            CZBTheme(darkTheme = false) {
                PhasenPlanUebersicht(plan, auswertung.konflikte, { _, _ -> }, {}, {}, { _, _ -> },
                    verlauf = auswertung.verlauf, belege = auswertung.vorschau.handelsbelege)
            }
        }
        compose.onNodeWithText("Zugplan (2)").performClick()
        compose.onNodeWithText("-20").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("+2").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("71").performScrollTo().assertIsDisplayed()
        bild("plan")
        compose.onNodeWithText("Urkunde öffnen").performScrollTo().performClick()
        compose.onNodeWithText("Handelsvertrag · H-12-03").assertIsDisplayed()
        compose.onNodeWithText("Kürzel · Br").assertIsDisplayed()
        compose.onNodeWithText("Kürzel · Cl").performScrollTo().assertIsDisplayed()
        bild("urkunde")
        compose.onAllNodesWithText("Schließen").onLast().performClick()
        compose.onNodeWithText("Militärisch · 0").performClick()
        compose.onNodeWithText("Keine Schritte in dieser Kategorie.").assertIsDisplayed()
        compose.onNodeWithText("71").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Weiterplanen").performScrollTo().performClick()
        compose.onNodeWithText("Zugplan (2)").assertIsDisplayed()
    }
}
