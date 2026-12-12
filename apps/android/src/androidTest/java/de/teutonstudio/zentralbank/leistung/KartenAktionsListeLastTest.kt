package de.teutonstudio.zentralbank.leistung

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.spielui.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class KartenAktionsListeLastTest {
    @get:Rule val compose = createComposeRule()

    @Test fun zehntausendAlternativenAmSelbenOrtUndGlobaleAktionenBleibenErreichbar() {
        val spieler = SpielerId("anna")
        val kante = KartenHexagon(radius = 1).felder().first().kanten().first()
        val roh = List(10000) { i -> SpielInteraktionsKatalog.zuordnen(
            SpielAktion.KriegsEinheitBewegen(spieler, "e-$i", kante)).copy(beschriftung = "Kontext $i") }
        var kontext by mutableStateOf(roh + roh.last()) // Doppelte Alternativen bleiben erlaubt.
        var global by mutableStateOf(List(1000) { i -> SpielInteraktionsKatalog.zuordnen(
            SpielAktion.AnleiheEmittieren(spieler, Geld.mark(i.toLong() + 1), 100, 3)).copy(beschriftung = "Global $i") })
        val globaleReferenz = global
        val ausgewaehlt = mutableListOf<SpielInteraktion>()
        var ausserhalb = 0
        compose.setContent { CZBOracleRechnerTheme(darkTheme = true) {
            Column(Modifier.fillMaxSize()) {
                KartenAktionsListe(kontext, global, { ausgewaehlt += it }, Modifier.heightIn(max = 200.dp))
                Button(onClick = { ausserhalb++ }) { Text("Außerhalb der Liste") }
            }
        } }
        compose.onNodeWithText("Außerhalb der Liste").assertIsDisplayed().performClick()
        assertTrue(compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().size < 100)
        UiBildzeiten().use { messung ->
            val liste = compose.onNode(hasScrollToIndexAction())
            compose.onNodeWithText("Kontext 0").assertIsDisplayed().performClick()
            liste.performTouchInput { swipeUp() }
            liste.performScrollToIndex(10001)
            compose.onAllNodesWithText("Kontext 9999").onLast().assertIsDisplayed().performClick()
            liste.performScrollToIndex(11002)
            compose.onNodeWithText("Global 999").assertIsDisplayed().performClick()
            compose.onNodeWithText("Außerhalb der Liste").assertIsDisplayed()
            compose.runOnIdle { kontext = listOf(roh.first()); global = emptyList() }
            liste.performScrollToIndex(0)
            compose.onNodeWithText("Kontext 0").assertIsDisplayed().performClick()
            compose.onAllNodesWithText("Global 999").assertCountEquals(0)
            messung.protokolliere("kartenaktionen_10000_kontext_1000_global_scroll_revision")
        }
        compose.runOnIdle {
            assertEquals(listOf(roh.first(), roh.last(), globaleReferenz.last(), roh.first()), ausgewaehlt)
            assertEquals(1, ausserhalb)
        }
    }
}
