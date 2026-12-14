package de.teutonstudio.zentralbank.leistung

import android.util.Log
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.daten.karten.KartenAblage
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.spielbrett.KartenEditorDialog
import de.teutonstudio.zentralbank.spielbrett.KartenEditorTransformation
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class KartenEditorLastTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun grosseDraufsichtBearbeitetTerrainMitUndoRedoUndGestenOhneDatenverlust() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName.endsWith(".uitest"))
        val ablage = KartenAblage(context)
        val hexagon = KartenHexagon(radius = 32)
        val ausgang = KartenVorlage(id = "eigene-ui-editor-gesten-lasttest", name = "Großer Gestentest",
            hexagon = hexagon, gelaendefelder = hexagon.felder().map { Landfeld(it, GelaendeTyp.EBENE) })
        var gespeichert: KartenVorlage? = null
        var offen by mutableStateOf(true)
        try {
            compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
                if (offen) KartenEditorDialog(ausgang, ablage, { offen = false }, { gespeichert = it; offen = false })
            } }
            val canvas = compose.onNode(hasContentDescription("Draufsicht der bearbeitbaren Karte", substring = true))
            compose.onNodeWithText("Werkzeuge ausblenden").performClick()
            canvas.assertIsDisplayed()
            compose.onNodeWithText("Wasser").assertDoesNotExist()
            compose.onNodeWithText("Werkzeuge ·", substring = true).performClick()
            compose.onNodeWithText("Wasser").performScrollTo().assertIsDisplayed().performClick().assertIsSelected()
            val start = SystemClock.elapsedRealtimeNanos()
            canvas.performTouchInput { click(center + Offset(13f, 17f)) }
            compose.waitForIdle()
            Log.i("UI_LASTTEST", "karteneditor_6144_feld_entfernen_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
            canvas.assertContentDescriptionContains("6143 Geländedreiecken", substring = true)
            compose.onNodeWithText("Rückgängig").performScrollTo().assertIsDisplayed().performClick()
            canvas.assertContentDescriptionContains("6144 Geländedreiecken", substring = true)
            compose.onNodeWithText("Wiederholen").performScrollTo().assertIsDisplayed().performClick()
            canvas.assertContentDescriptionContains("6143 Geländedreiecken", substring = true)
            compose.onNodeWithText("Wald").performScrollTo().assertIsDisplayed().performClick().assertIsSelected()
            canvas.performTouchInput { click(center + Offset(13f, 17f)) }
            canvas.assertContentDescriptionContains("6144 Geländedreiecken", substring = true)
            val vorher = canvas.fetchSemanticsNode().config[KartenEditorTransformation]
            canvas.performTouchInput { swipeLeft() }
            compose.waitForIdle()
            val verschoben = canvas.fetchSemanticsNode().config[KartenEditorTransformation]
            assertNotEquals(vorher.drop(1), verschoben.drop(1))
            canvas.performTouchInput {
                pinch(Offset(width * .4f, center.y), Offset(width * .6f, center.y),
                    Offset(width * .2f, center.y), Offset(width * .8f, center.y))
            }
            compose.waitForIdle()
            assertTrue(canvas.fetchSemanticsNode().config[KartenEditorTransformation].first() > vorher.first())
            UiBildzeiten(dialog = true).use { messung ->
                realeScrollGesten(compose)
                compose.waitForIdle()
                messung.protokolliere("karteneditor_6144_verschieben")
            }
            canvas.assertContentDescriptionContains("6144 Geländedreiecken", substring = true)
            compose.onNodeWithText("Zentrieren").performScrollTo().assertIsDisplayed().performClick()
            assertEquals(vorher, canvas.fetchSemanticsNode().config[KartenEditorTransformation])
            val pixel = canvas.captureToImage().toPixelMap()
            var waldSichtbar = false
            for (dx in -2..2) for (dy in -2..2) {
                val farbe = pixel[pixel.width / 2 + 13 + dx, pixel.height / 2 + 17 + dy]
                if (farbe.green > farbe.red * 2 && farbe.green < .65f) waldSichtbar = true
            }
            assertTrue("Der geänderte Wald muss nach Verschieben/Zoom/Zentrieren wieder gezeichnet werden", waldSichtbar)
            compose.waitUntil(30000) { compose.onAllNodes(hasText("Als eigene Karte speichern") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Als eigene Karte speichern").performClick()
            compose.waitUntil(30000) { gespeichert != null }
            val ergebnis = requireNotNull(gespeichert)
            val geladen = runBlocking { ablage.alleKartenLaden().single { it.vorlage.id == ausgang.id }.vorlage }
            assertEquals(ergebnis, geladen)
            assertEquals(hexagon, geladen.hexagon)
            assertEquals(6144, geladen.gelaendefelder.size)
            assertEquals(1, geladen.gelaendefelder.count { it.gelaende == GelaendeTyp.WALD })
            val wald = geladen.gelaendefelder.single { it.gelaende == GelaendeTyp.WALD }.position
            assertEquals(ausgang.gelaendefelder.map { if (it.position == wald) it.copy(gelaende = GelaendeTyp.WALD) else it }.toSet(), geladen.gelaendefelder.toSet())
        } finally {
            compose.runOnUiThread { offen = false }
            compose.mainClock.advanceTimeByFrame()
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()
            runBlocking { ablage.eigeneKarteLoeschen(ausgang.id) }
        }
    }
}
