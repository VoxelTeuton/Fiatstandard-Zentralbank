package de.teutonstudio.zentralbank.leistung

import android.os.SystemClock
import android.util.Log
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import de.teutonstudio.zentralbank.anwendung.SpielstandUebersicht
import de.teutonstudio.zentralbank.schnittstelle.kategorien.SpielLaden
import de.teutonstudio.zentralbank.schnittstelle.kategorien.SpielstaendeVerwalten
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Navigation bis zum letzten Eintrag prüft auch, dass keine Daten abgeschnitten werden. */
class SpielstandLastTest {
    @get:Rule
    val compose: ComposeContentTestRule = createComposeRule()
    private val daten = List(10_000) { index ->
        SpielstandUebersicht(index.toLong(), List(7) { "Spieler $it" }, index)
    }

    @Test
    fun ladenMitZehntausendSpielstaenden() {
        var geladen: Long? = null
        val start = SystemClock.elapsedRealtimeNanos()
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = false) { SpielLaden({}, { id, _ -> geladen = id }, {}, daten) }
        }
        compose.waitForIdle()
        Log.i("UI_LASTTEST", "laden_10000_oeffnen_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
        UiBildzeiten().use { messung ->
            realeScrollGesten(compose)
            compose.waitForIdle()
            messung.protokolliere("laden_10000_scrollen")
        }
        val scrollStart = SystemClock.elapsedRealtimeNanos()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(9_999)
        compose.onNodeWithText("Spielnummer: 9999").assertIsDisplayed().performClick()
        compose.onNodeWithText("Weiter").performClick()
        compose.runOnIdle { assertEquals(9_999L, geladen) }
        Log.i("UI_LASTTEST", "laden_10000_sprung_auswahl_ms=${(SystemClock.elapsedRealtimeNanos() - scrollStart) / 1e6}")
    }

    @Test
    fun verwaltenMitZehntausendSpielstaenden() {
        var geloescht: Long? = null
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = false) { SpielstaendeVerwalten({}, { geloescht = it }, daten) }
        }
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(9_999)
        compose.onNodeWithText("Spielnummer: 9999").assertIsDisplayed().performClick()
        compose.onNodeWithText("Löschen").performClick()
        compose.onNodeWithText("Spielstand löschen?").assertIsDisplayed()
        compose.onNodeWithText("Abbrechen").performClick()
        compose.runOnIdle { assertEquals(null, geloescht) }
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        compose.onNodeWithText("Spielnummer: 0").assertIsDisplayed()
    }
}
