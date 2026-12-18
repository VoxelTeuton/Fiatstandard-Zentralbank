package de.teutonstudio.zentralbank.leistung

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.PreisSnapshotBeobachtung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.RohstoffPreisBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import de.teutonstudio.zentralbank.spielui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class WlanMarktplatzLastTest {
    @get:Rule val compose = createComposeRule()

    @Test fun zehntausendHandelsaktionenBehaltenDiagrammfilterZoomUndAuswahl() {
        val spieler = List(7) { Spieler(SpielerId("p$it"), "Spieler $it") }
        val basis = BeobachtungsAuswertung.fuerSpieler(SpielZustand(spieler = spieler), spieler.first().id)
        val preise = Rohstoff.entries.map { RohstoffPreisBeobachtung(it, Geld.mark(it.ordinal + 1L)) }
        val beobachtung = basis.copy(markt = basis.markt.copy(preise = preise),
            preisHistorie = List(1000) { runde -> PreisSnapshotBeobachtung(PreisZeitpunkt(runde, 0, 7, runde + 1L),
                preise.map { it.copy(preis = it.preis + Geld.mark(runde.toLong())) }) })
        val handel = List(10000) { nummer -> SpielAktion.HandelsangebotErstellen(spieler[0].id, spieler[1].id,
            angeboteneRohstoffe = mapOf(Rohstoff.BRETTER to nummer + 1), geforderterGeldbetrag = Geld.mark(nummer + 1L)) }
        val bau = KartenHexagon(radius = 32).felder().map { SpielAktion.AnlageErrichten(spieler[0].id, it, FeldAnlage.Geschaeftsbank) }
        var aktionen: List<SpielAktion> by mutableStateOf(handel + bau)
        val uebergeben = mutableListOf<SpielInteraktion>()
        val werkzeuge = mutableListOf<String>()
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            WlanMarktplatz(beobachtung, aktionen, uebergeben::add, werkzeuge::add)
        } }
        val liste = compose.onNodeWithContentDescription("WLAN-Marktplatz")
        liste.performScrollToIndex(1)
        compose.onNode(hasText("Bretter") and hasClickAction()).performScrollTo().performClick()
        val chart = compose.onNodeWithTag("wlan-preisdiagramm")
        assertFalse("wlan-preis:BRETTER" in chart.fetchSemanticsNode().config[WlanPreisReihen])
        compose.onNodeWithText("Wertetabelle ·", substring = true).performScrollTo().performClick()
        compose.onNodeWithText("Preisverlauf").assertIsDisplayed()
        compose.onNode(hasText("Bretter") and hasAnyAncestor(isDialog())).assertDoesNotExist()
        compose.onNodeWithText("Zum Diagramm").performClick()
        assertFalse("wlan-preis:BRETTER" in chart.fetchSemanticsNode().config[WlanPreisReihen])
        liste.performScrollToIndex(1)
        compose.waitUntil(timeoutMillis = 10000) { compose.onAllNodesWithTag("wlan-preisplot").fetchSemanticsNodes().isNotEmpty() }
        val plot = compose.onNodeWithTag("wlan-preisplot")
        val vorher = chart.fetchSemanticsNode().config[WlanPreisZoom]
        plot.performTouchInput {
            pinch(Offset(width * .4f, center.y), Offset(width * .6f, center.y),
                Offset(width * .15f, center.y), Offset(width * .85f, center.y))
        }
        compose.waitForIdle()
        val zoom = chart.fetchSemanticsNode().config[WlanPreisZoom]
        assertTrue(zoom > vorher)
        plot.performTouchInput { swipeLeft() }
        compose.waitForIdle()
        val scroll = chart.fetchSemanticsNode().config[WlanPreisScroll]
        assertTrue(scroll > 0f)
        val reihen = chart.fetchSemanticsNode().config[WlanPreisReihen]
        liste.performScrollToIndex(13)
        compose.onNodeWithText("Geschäftsbank").performClick()
        compose.runOnIdle { assertEquals(listOf("bau:Geschäftsbank"), werkzeuge) }
        assertTrue(compose.onAllNodesWithText("Handelsangebot erstellen").fetchSemanticsNodes().size < 100)
        liste.performScrollToIndex(10014)
        compose.onAllNodesWithTag("wlan-preisdiagramm").assertCountEquals(0)
        compose.onNodeWithTag("wlan-handel:9999").performClick()
        compose.runOnIdle { assertEquals(listOf(SpielInteraktionsKatalog.zuordnen(handel.last())), uebergeben) }
        val neuerHandel = handel.last().copy(geforderterGeldbetrag = Geld.mark(98765))
        compose.runOnIdle { aktionen = handel.dropLast(1) + neuerHandel + bau }
        compose.onNodeWithTag("wlan-handel:9999").performClick()
        compose.runOnIdle { assertEquals(SpielInteraktionsKatalog.zuordnen(neuerHandel), uebergeben.last()) }
        liste.performScrollToIndex(1)
        compose.waitForIdle()
        assertEquals(reihen, chart.fetchSemanticsNode().config[WlanPreisReihen])
        assertEquals(zoom, chart.fetchSemanticsNode().config[WlanPreisZoom], .0001f)
        assertEquals(scroll, chart.fetchSemanticsNode().config[WlanPreisScroll], 1f)
    }
}
