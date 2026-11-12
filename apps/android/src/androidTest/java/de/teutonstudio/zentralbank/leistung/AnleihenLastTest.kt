package de.teutonstudio.zentralbank.leistung

import android.os.SystemClock
import android.util.Log
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import de.teutonstudio.zentralbank.datenbank.*
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.schnittstelle.kategorien.AnleihenRegister
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AnleihenLastTest {
    @get:Rule val compose: ComposeContentTestRule = createComposeRule()

    @Test
    fun zweitausendAnleihenBleibenBisZurLetztenKarteBedienbar() {
        val spieler = List(7) { Spieler("Spieler $it", emptyMap()) }
        val anleihen = List(2_000) { i -> Anleihe(spieler[i % 7], (100 + i).toZahlungsmittel(), 2.toZahlungsmittel(), 4) }
        val handel = Handelsregister(anleihen.map { Anleihenhandel(it.schuldiger, Geschäftsbank, it, it.sondervermögen) }.toSet())
        val spiel = Spiel(mutableListOf(Runde(0, 2f)), spieler,
            inflationsziel = Triple(2f, 1f, 3f), handel = handel, konflikt = Kriegsregister())
        val fachAnleihen = anleihen.mapIndexed { i, a ->
            val id = de.teutonstudio.zentralbank.fachlogik.modell.AnleiheId("A$i")
            id to de.teutonstudio.zentralbank.fachlogik.modell.Anleihe(id, SpielerId(a.schuldiger.name), Geld.mark((100 + i).toLong()), 200, 4)
        }.toMap()
        val zustand = SpielZustand(
            spieler = spieler.map { de.teutonstudio.zentralbank.fachlogik.modell.Spieler(SpielerId(it.name), it.name) },
            anleihen = fachAnleihen, bankAnleihen = fachAnleihen.keys.toList(),
        )
        var emissionen = 0
        val start = SystemClock.elapsedRealtimeNanos()
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = false) {
                AnleihenRegister(spiel, listOf(zustand), emptyMap(), spiel.rundenListe,
                    beiEmission = { emissionen++ })
            }
        }
        compose.waitForIdle()
        Log.i("UI_LASTTEST", "anleihen_2000_oeffnen_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
        val grid = compose.onNode(hasScrollToIndexAction())
        grid.performScrollToIndex(2_001)
        compose.onAllNodesWithText("Ablauf anzeigen").onFirst().assertIsDisplayed().performClick()
        compose.onNodeWithText("Anleihenablauf ·", substring = true).assertIsDisplayed()
        compose.onNodeWithText("×").performClick()
        grid.performScrollToIndex(1)
        compose.onNodeWithText("Neue Anleihe emittieren").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, emissionen) }
        grid.performScrollToIndex(0)
        compose.onAllNodesWithText("alle").onFirst().performClick()
        compose.onNodeWithText("kurzfristig").performClick()
        compose.onAllNodesWithText("Ablauf anzeigen").assertCountEquals(0)
        compose.onNodeWithText("Neue Anleihe emittieren").assertIsDisplayed()
        compose.onNodeWithText("kurzfristig").performClick()
        compose.onNodeWithText("mittelfristig").performClick()
        grid.performScrollToIndex(2_001)
        compose.onAllNodesWithText("Ablauf anzeigen").onFirst().assertIsDisplayed()
    }
}
