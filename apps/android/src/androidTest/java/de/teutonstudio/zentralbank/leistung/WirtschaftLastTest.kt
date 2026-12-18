package de.teutonstudio.zentralbank.leistung

import android.os.SystemClock
import android.util.Log
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.datenbank.*
import de.teutonstudio.zentralbank.schnittstelle.kategorien.zeigeAussenhandel
import de.teutonstudio.zentralbank.schnittstelle.kategorien.zeigeMarktplatz
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import androidx.compose.ui.geometry.Offset
import de.teutonstudio.zentralbank.schnittstelle.kategorien.MarktDiagrammZoom
import de.teutonstudio.zentralbank.schnittstelle.kategorien.MarktDiagrammScroll
import de.teutonstudio.zentralbank.schnittstelle.kategorien.MarktDiagrammReihen
import org.junit.Rule
import org.junit.Test

/** Unveränderte Historie für vergleichbare Messungen mehrerer Ansichten. */
internal object GrosseWirtschaftPartie {
    val spiel: Spiel by lazy { erstellen() }

    fun erstellen(): Spiel {
        val start = SystemClock.elapsedRealtimeNanos()
        val runden = 1_000
        val spieler = List(7) { index -> Spieler("Spieler $index",
            MutableList(runden) { emptyMap<Bauteil, Int>() },
            MutableList(runden) { emptyMap<Wirtschaftsregionen, Int>() }) }
        val buchungen = MutableList<Set<Handel>>(runden) { runde ->
            Rohstoffe.entries.flatMap { rohstoff ->
                val preis = (20 + runde % 11 + rohstoff.ordinal).toZahlungsmittel()
                listOf(
                    RohstoffHandel(spieler[runde % 7], spieler[(runde + 1) % 7], preis, 2, rohstoff),
                    RohstoffHandel(Ausland, spieler[runde % 7], preis, 3, rohstoff),
                    RohstoffHandel(spieler[(runde + 2) % 7], Ausland, preis, 1, rohstoff),
                )
            }.toSet()
        }
        return Spiel(
            runden = MutableList(runden) { Runde(it, 2f) },
            spieler = spieler,
            warenkorb = Rohstoffe.entries.associateWith { 1 },
            inflationsziel = Triple(2f, 1f, 3f),
            handel = Handelsregister(buchungen),
            konflikt = Kriegsregister(MutableList(runden) { emptySet() }),
        ).also {
            Log.i("UI_LASTTEST", "wirtschaft_fixture_runden=$runden buchungen=${buchungen.sumOf { it.size }} ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
        }
    }
}

class WirtschaftLastTest {
    @get:Rule val compose: ComposeContentTestRule = createComposeRule()

    private fun bildSichern(name: String) {
        val bild = compose.onRoot().captureToImage().asAndroidBitmap()
        val datei = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "$name.png")
        datei.outputStream().use { bild.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun marktMitTausendRundenKategorienWarenkorbUndBaukatalog() {
        val spiel = GrosseWirtschaftPartie.spiel
        assertEquals(1_000, spiel.marktpreise.size)
        var warenkorb: Map<Rohstoffe, Int>? = null
        var bauteil: Bauteil? = null
        val start = SystemClock.elapsedRealtimeNanos()
        mitUiThreadProfil("markt-oeffnen") {
            compose.setContent {
                CZBOracleRechnerTheme(darkTheme = false) { zeigeMarktplatz(spiel, onWarenkorbAendern = { warenkorb = it }, beiBauteilKlick = { bauteil = it }) }
            }
            compose.waitForIdle()
        }
        Log.i("UI_LASTTEST", "markt_1000_oeffnen_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
        UiBildzeiten().use { messung ->
            realeScrollGesten(compose)
            compose.waitForIdle()
            messung.protokolliere("markt_1000_scrollen")
        }
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        bildSichern("markt-preise-1000")
        compose.onNodeWithText("Innenbilanz").performScrollTo().performClick()
        compose.onNodeWithText("Innenbilanz (kumuliert)").assertIsDisplayed()
        compose.onNodeWithText("ℳ").performClick()
        compose.onNodeWithText("Stk").performClick()
        bildSichern("markt-stueck-1000")
        UiBildzeiten().use { messung ->
            realeScrollGesten(compose)
            compose.waitForIdle()
            messung.protokolliere("markt_stueck_1000_scrollen")
        }
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        compose.onNodeWithText("Spieler 6").performScrollTo().performClick()
        compose.onNodeWithText("Preishistorie").performScrollTo().performClick()
        compose.onNodeWithText("Vergleichskorb bearbeiten").performScrollTo().performClick()
        compose.onNodeWithText("Speichern").assertIsDisplayed()
        compose.onNodeWithText("Speichern").performClick()
        compose.runOnIdle { assertEquals(spiel.warenkorb, warenkorb) }
        val hauptbahnhofIndex = Bauteil.entries.toList().indexOf(Verwaltungsstandort.HAUPTBAHNHOF) + 1
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(hauptbahnhofIndex)
        compose.onNodeWithText("Hauptbahnhof:", substring = true).performScrollTo().performClick()
        compose.runOnIdle { assertNotNull(bauteil) }
        val letztes = Bauteil.entries.last()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(Bauteil.entries.count())
        compose.onNodeWithText("${letztes.str.replaceFirstChar { it.uppercase() }}:", substring = true).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(letztes, bauteil) }
    }

    @Test
    fun preiskurvenBehaltenAlleWerteSowieZoomNachVollstaendigemWegscrollen() {
        val spiel = GrosseWirtschaftPartie.spiel
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) { zeigeMarktplatz(spiel) } }
        val chart = compose.onNodeWithTag("markt_diagramm", useUnmergedTree = true)
        val werte = chart.fetchSemanticsNode().config[de.teutonstudio.zentralbank.schnittstelle.kategorien.MarktDiagrammKorbpreise]
        val vorher = chart.fetchSemanticsNode().config[MarktDiagrammZoom]
        chart.performTouchInput {
            pinch(Offset(width * .4f, center.y), Offset(width * .6f, center.y),
                Offset(width * .15f, center.y), Offset(width * .85f, center.y))
        }
        compose.waitForIdle()
        val zoom = chart.fetchSemanticsNode().config[MarktDiagrammZoom]
        assertTrue(zoom > vorher)
        chart.performTouchInput { swipeLeft() }
        compose.waitForIdle()
        val scroll = chart.fetchSemanticsNode().config[MarktDiagrammScroll]
        assertTrue(scroll > 0f)
        val grid = compose.onNode(hasScrollToIndexAction())
        grid.performScrollToIndex(Bauteil.entries.count())
        compose.onAllNodesWithTag("markt_diagramm", useUnmergedTree = true).assertCountEquals(0)
        grid.performScrollToIndex(0)
        compose.waitForIdle()
        assertEquals(zoom, chart.fetchSemanticsNode().config[MarktDiagrammZoom], .0001f)
        assertEquals(scroll, chart.fetchSemanticsNode().config[MarktDiagrammScroll], 1f)
        assertEquals(werte, chart.fetchSemanticsNode().config[de.teutonstudio.zentralbank.schnittstelle.kategorien.MarktDiagrammKorbpreise])
        assertEquals(1000, werte.last().size)
        bildSichern("markt-preise-zoom-1000")
    }

    @Test
    fun marktBehaeltZoomScrollUndLegendeNachVollstaendigemWegscrollen() {
        val spiel = GrosseWirtschaftPartie.spiel
        // Ohne Cachefenster muss der Diagrammknoten wirklich entfernt werden.
        val listenZustand = androidx.compose.foundation.lazy.grid.LazyGridState()
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) { zeigeMarktplatz(spiel, listenZustand = listenZustand) } }
        val grid = compose.onNode(hasScrollToIndexAction())
        compose.onNodeWithText("Innenbilanz").performClick()
        compose.onNodeWithText("bretter").performScrollTo().performClick()
        val chart = compose.onNodeWithTag("markt_diagramm", useUnmergedTree = true)
        chart.performScrollTo()
        val vorherZoom = chart.fetchSemanticsNode().config[MarktDiagrammZoom]
        chart.performTouchInput {
            pinch(Offset(width * .4f, center.y), Offset(width * .6f, center.y),
                Offset(width * .15f, center.y), Offset(width * .85f, center.y))
        }
        compose.waitForIdle()
        val zoom = chart.fetchSemanticsNode().config[MarktDiagrammZoom]
        assertTrue("Pinch muss tatsächlich vergrößern", zoom > vorherZoom)
        chart.performTouchInput { swipeLeft() }
        compose.waitForIdle()
        val scroll = chart.fetchSemanticsNode().config[MarktDiagrammScroll]
        val reihen = chart.fetchSemanticsNode().config[MarktDiagrammReihen]
        assertTrue("Horizontales Verschieben muss tatsächlich scrollen", scroll > 0f)
        assertTrue("Bretter muss ausgeblendet sein", "rohstoff:BRETTER" !in reihen)
        grid.performScrollToIndex(Bauteil.entries.count())
        compose.onAllNodesWithTag("markt_diagramm", useUnmergedTree = true).assertCountEquals(0)
        grid.performScrollToIndex(0)
        chart.performScrollTo()
        compose.waitForIdle()
        assertEquals(zoom, chart.fetchSemanticsNode().config[MarktDiagrammZoom], .0001f)
        assertEquals(scroll, chart.fetchSemanticsNode().config[MarktDiagrammScroll], 1f)
        assertEquals(reihen, chart.fetchSemanticsNode().config[MarktDiagrammReihen])
        compose.onNodeWithText("Innenbilanz (kumuliert)").assertExists()
    }

    @Test
    fun aussenhandelMitTausendRundenEinheitenTarifenUndPreiswahl() {
        val spiel = GrosseWirtschaftPartie.spiel
        var rohstoff: Rohstoffe? = null
        val start = SystemClock.elapsedRealtimeNanos()
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) { zeigeAussenhandel(spiel) { r, _ -> rohstoff = r } } }
        compose.waitForIdle()
        Log.i("UI_LASTTEST", "aussenhandel_1000_oeffnen_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
        UiBildzeiten().use { messung ->
            realeScrollGesten(compose)
            compose.waitForIdle()
            messung.protokolliere("aussenhandel_1000_scrollen")
        }
        compose.onNodeWithText("Stk").performScrollTo().performClick()
        compose.onNodeWithText("Außenmengenbilanz (kumuliert)").assertIsDisplayed()
        bildSichern("aussenhandel-stueck-1000")
        UiBildzeiten().use { messung ->
            realeScrollGesten(compose)
            compose.waitForIdle()
            messung.protokolliere("aussenhandel_stueck_1000_scrollen")
        }
        compose.onNodeWithText("Preis").performScrollTo().performClick()
        compose.onNodeWithText("3 : 1 Hafen").performScrollTo().performClick()
        compose.onNodeWithText("1 : 1 Hafen").performClick()
        compose.onAllNodesWithText("NAHRUNG").onLast().performScrollTo().performClick()
        compose.runOnIdle { assertEquals(Rohstoffe.NAHRUNG, rohstoff) }
    }
}
