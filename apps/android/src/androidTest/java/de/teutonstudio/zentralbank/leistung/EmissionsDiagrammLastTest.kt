package de.teutonstudio.zentralbank.leistung

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.datenbank.*
import de.teutonstudio.zentralbank.schnittstelle.kategorien.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class EmissionsDiagrammLastTest {
    @get:Rule val compose = createComposeRule()
    @Test fun zwanzigtausendEmissionenUndZehntausendZinsrundenBehaltenZoomBeimZeitpunktwechsel() = pruefen(false)

    @Test fun zwanzigtausendPositivVerzinsteEmissionenBleibenMitDichtenPunktSaeulenBedienbar() = pruefen(true)

    private fun pruefen(positiveZinsen: Boolean) {
        val spieler = List(7) { Spieler("Spieler $it", emptyMap()) }
        val kredite = List(20000) { index -> Anleihe(spieler[index % 7], (100 + index).toZahlungsmittel(),
            (if (positiveZinsen) (100 + index) / 10 else 2).toZahlungsmittel(), 10000) }
        val spiel = Spiel(mutableListOf(Runde(0, 2f)), spieler, inflationsziel = Triple(2f, 1f, 3f),
            handel = Handelsregister(kredite.map { Anleihenhandel(it.schuldiger, Geschäftsbank, it, it.sondervermögen) }.toSet()),
            konflikt = Kriegsregister())
        var marker by mutableStateOf(0)
        compose.setContent { CZBOracleRechnerTheme(darkTheme = true) {
            if (marker >= 0) LeitzinsEmissionenChart(spiel, null)
        } }
        val diagramm = compose.onNodeWithTag("emissions-diagramm")
        val plot = compose.onNodeWithTag("emissions-plot")
        fun warten() = compose.waitUntil(30000) { compose.onAllNodesWithTag("emissions-plot").fetchSemanticsNodes().isNotEmpty() }
        warten()
        assertEquals(20000, diagramm.fetchSemanticsNode().config[EmissionsDiagrammBalken])
        assertTrue(diagramm.fetchSemanticsNode().config[EmissionsDiagrammLinienpunkte].sum() >= 10002)
        val vorher = diagramm.fetchSemanticsNode().config[EmissionsDiagrammZoom]
        plot.performTouchInput {
            pinch(Offset(width * .4f, center.y), Offset(width * .6f, center.y),
                Offset(width * .15f, center.y), Offset(width * .85f, center.y))
        }
        compose.waitForIdle()
        val zoom = diagramm.fetchSemanticsNode().config[EmissionsDiagrammZoom]
        assertTrue(zoom > vorher)
        plot.performTouchInput { swipeLeft() }
        compose.waitForIdle()
        val scroll = diagramm.fetchSemanticsNode().config[EmissionsDiagrammScroll]
        assertTrue(scroll > 0f)
        UiBildzeiten().use { messung ->
            compose.runOnIdle { spiel.aktualisiereAktivenSpieler(spieler[1].name); marker++ }
            compose.waitForIdle()
            warten()
            assertEquals(20000, diagramm.fetchSemanticsNode().config[EmissionsDiagrammBalken])
            assertEquals(zoom, diagramm.fetchSemanticsNode().config[EmissionsDiagrammZoom], .0001f)
            assertEquals(scroll, diagramm.fetchSemanticsNode().config[EmissionsDiagrammScroll], 1f)
            mitUiThreadProfil("emissionen-20000${if (positiveZinsen) "-positive-zinsen" else ""}") {
                realeScrollGesten(compose, zielBereich = plot.fetchSemanticsNode().boundsInRoot, horizontal = true)
            }
            compose.waitForIdle()
            messung.protokolliere("emissionen_20000_zinsrunden_10002_zeitpunktwechsel${if (positiveZinsen) "_positive_zinsen" else ""}")
        }
    }
}
