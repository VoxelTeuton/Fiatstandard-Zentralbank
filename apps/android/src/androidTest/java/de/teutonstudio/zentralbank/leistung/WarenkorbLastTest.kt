package de.teutonstudio.zentralbank.leistung

import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.datenbank.*
import de.teutonstudio.zentralbank.fachlogik.modell.Basispunkte
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.schnittstelle.kategorien.WarenkorbStatus
import de.teutonstudio.zentralbank.schnittstelle.kategorien.MarktDiagrammKorbpreise
import de.teutonstudio.zentralbank.schnittstelle.kategorien.zeigeMarktplatz
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class WarenkorbLastTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun geldpolitikUndBeideKoerbeSindGetrenntBeschriftet() {
        compose.setContent {
            WarenkorbStatus(
                inflationsWarenkorb = mapOf(Rohstoff.DIESEL to 2),
                vergleichsWarenkorb = emptyMap(),
                leitzins = Basispunkte.prozent(4),
                preisinflation = Basispunkte(250),
            )
        }
        compose.onNodeWithText("Inflationswarenkorb (fest)", substring = true).assertExists()
        compose.onNodeWithText("Vergleichskorb · leer").assertExists()
        compose.onNodeWithText("Preisinflation · 2,50 %").assertExists()
        compose.onNodeWithText("Leitzins · 4,00 %").assertExists()
    }

    @Test
    fun aenderungBerechnetTausendChartwerteNeuUndAbbruchBehaeltGespeicherteMengen() {
        val spiel = GrosseWirtschaftPartie.erstellen()
        val uiSpiel = mutableStateOf(spiel, neverEqualPolicy())
        val referenzkorb = spiel.preisinflationswarenkorb.toMap()
        var speicherungen = 0
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            zeigeMarktplatz(uiSpiel.value, onWarenkorbAendern = { neu ->
                val start = SystemClock.elapsedRealtimeNanos()
                spiel.aktualisiereWarenkorb(neu)
                Log.i("UI_LASTTEST", "warenkorb_1000_modell_aendern_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
                speicherungen++
                uiSpiel.value = spiel
            })
        } }
        fun kurven(): List<List<Int>> = compose.onNodeWithTag("markt_diagramm", useUnmergedTree = true)
            .fetchSemanticsNode().config[MarktDiagrammKorbpreise]
        val vorher = kurven()
        assertEquals(2, vorher.size)
        assertEquals(1000, vorher.last().size)
        compose.onNodeWithText("Vergleichskorb bearbeiten").performScrollTo().performClick()
        compose.onNodeWithContentDescription("nahrung aus dem Warenkorb entnehmen").performScrollTo().performClick()
        repeat(2) { compose.onNodeWithContentDescription("bretter dem Warenkorb hinzufügen").performScrollTo().performClick() }
        val letzter = Rohstoffe.entries.last()
        val liste = compose.onNode(hasScrollToIndexAction() and hasAnyAncestor(isDialog()))
        liste.performScrollToIndex(letzter.ordinal)
        compose.onNodeWithContentDescription("${letzter.str} dem Warenkorb hinzufügen").performScrollTo().performClick()
        val erwartet = referenzkorb.toMutableMap().apply { remove(Rohstoffe.NAHRUNG); this[Rohstoffe.BRETTER] = 3; this[letzter] = 2 }
        val start = SystemClock.elapsedRealtimeNanos()
        compose.onNodeWithText("Speichern").performClick()
        compose.waitForIdle()
        Log.i("UI_LASTTEST", "warenkorb_1000_speichern_und_chart_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
        compose.runOnIdle {
            assertEquals(1, speicherungen)
            assertEquals(erwartet, spiel.warenkorb)
            assertEquals(referenzkorb, spiel.preisinflationswarenkorb)
        }
        val nachher = kurven()
        assertEquals(vorher.first(), nachher.first())
        assertNotEquals(vorher.last(), nachher.last())
        assertEquals(spiel.marktpreise.map { preise -> erwartet.entries.sumOf { (r, n) -> requireNotNull(preise[r]?.toIntOderNull()) * n } }, nachher.last())
        compose.onNodeWithText("Vergleichskorb bearbeiten").performScrollTo().performClick()
        compose.onNodeWithContentDescription("nahrung aus dem Warenkorb entnehmen").assertIsNotEnabled()
        compose.onNodeWithContentDescription("bretter aus dem Warenkorb entnehmen").performScrollTo().performClick()
        compose.onNodeWithText("Abbrechen").performClick()
        compose.runOnIdle { assertEquals(1, speicherungen); assertEquals(erwartet, spiel.warenkorb) }
        assertEquals(nachher, kurven())
    }
}
