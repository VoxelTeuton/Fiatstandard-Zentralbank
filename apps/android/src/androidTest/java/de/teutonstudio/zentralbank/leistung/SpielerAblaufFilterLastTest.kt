package de.teutonstudio.zentralbank.leistung

import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.datenbank.*
import de.teutonstudio.zentralbank.schnittstelle.AblaufDialog
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.SpielerAblauf
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SpielerAblaufFilterLastTest {
    @get:Rule val compose = createComposeRule()

    @Test fun zwanzigtausendVorgaengeBleibenImFiltermenueUndInDerAbrechnungErreichbar() {
        val ablauf = List(20000) { index -> SpielerAblaufEintrag(
            index / 10, SpielerAblaufArt.ZINSZAHLUNG, "Anna", "Geschäftsbank", null,
            "Vorgang ${index.toString().padStart(5, '0')}", 1.toZahlungsmittel(), 0,
        ) }
        var offen by mutableStateOf(true)
        compose.setContent { CZBOracleRechnerTheme(darkTheme = true) {
            if (offen) AblaufDialog("Spielerablauf · Anna", onDismiss = { offen = false }) {
                SpielerAblauf(ablauf, emptyList())
            }
        } }
        val start = SystemClock.elapsedRealtimeNanos()
        compose.onNodeWithText("Handelsgüter: Alle ▾").performClick()
        val menue = compose.onNodeWithContentDescription("Handelsgüter auswählen")
        menue.assertIsDisplayed()
        // Das Menü darf nicht alle Optionen als Semantikknoten erzeugen.
        assertTrue(compose.onAllNodes(hasText("Vorgang ", substring = true) and hasAnyAncestor(isPopup()))
            .fetchSemanticsNodes().size < 100)
        Log.i("UI_LASTTEST", "spielerablauf_filter_20000_oeffnen_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
        menue.performScrollToIndex(20000)
        compose.onNode(hasText("Vorgang 19999") and hasAnyAncestor(isPopup())).performClick()
        menue.assertDoesNotExist()
        compose.onNodeWithText("Handelsgüter: Vorgang 19999 ▾").assertExists()
        compose.onNode(hasText("1999") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        compose.onNodeWithText("Handelsgüter: Vorgang 19999 ▾").performClick()
        menue.performScrollToIndex(0)
        compose.onNode(hasText("Alle") and hasAnyAncestor(isPopup())).performClick()
        compose.onNodeWithText("Handelsgüter: Alle ▾").assertExists()
        UiBildzeiten(dialog = true).use { messung ->
            realeScrollGesten(compose)
            compose.waitForIdle()
            messung.protokolliere("spielerablauf_filter_20000_scrollen")
        }
        val liste = compose.onNode(hasScrollToIndexAction() and hasAnyAncestor(isDialog()))
        liste.performScrollToIndex(20000)
        compose.onAllNodes(hasText("0") and hasAnyAncestor(isDialog())).onLast().assertIsDisplayed()
        liste.performScrollToIndex(0)
        compose.onNodeWithText("minRunde").performTextReplacement("1998")
        liste.performScrollToIndex(11)
        compose.onNodeWithText("kumulativ").assertIsDisplayed()
        compose.onNodeWithText(19990.toZahlungsmittel().zuMark()).assertIsDisplayed()
        liste.performScrollToIndex(0)
        compose.onNode(hasText("Runde") and hasAnyAncestor(isDialog())).performClick()
        liste.performScrollToIndex(2)
        compose.onAllNodesWithText("eingeklappt").onLast().assertIsDisplayed()
        liste.performScrollToIndex(0)
        compose.onNode(hasText("Runde") and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText("minRunde").performTextReplacement("2001")
        compose.onNodeWithText("kumulativ").assertDoesNotExist()
        compose.onNodeWithText("×").performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
    }
}
