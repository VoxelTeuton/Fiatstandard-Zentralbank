package de.teutonstudio.zentralbank.leistung

import android.os.SystemClock
import android.util.Log
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.datenbank.*
import de.teutonstudio.zentralbank.schnittstelle.kategorien.AnleihenRegister
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import org.junit.Rule
import org.junit.Test

class AnleiheAblaufLastTest {
    @get:Rule val compose: ComposeContentTestRule = createComposeRule()

    @Test
    fun zweitausendZinsrundenBleibenVollstaendigUndUmschaltbar() {
        val spieler = List(7) { Spieler("Spieler $it", MutableList(2) { emptyMap<Bauteil, Int>() },
            MutableList(2) { emptyMap<Wirtschaftsregionen, Int>() }) }
        val anleihe = Anleihe(spieler.first(), 5000.toZahlungsmittel(), 100.toZahlungsmittel(), 2000)
        val spiel = Spiel(mutableListOf(Runde(0, 2f)), spieler, inflationsziel = Triple(2f, 1f, 3f),
            handel = Handelsregister(setOf(Anleihenhandel(spieler.first(), Geschäftsbank, anleihe, anleihe.sondervermögen))),
            konflikt = Kriegsregister())
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            AnleihenRegister(spiel, spielerBauSaldo = emptyMap(), runden = spiel.rundenListe)
        } }
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(2)
        val start = SystemClock.elapsedRealtimeNanos()
        mitUiThreadProfil("anleihe-oeffnen") {
            compose.onNodeWithText("Ablauf anzeigen").performClick()
            compose.waitForIdle()
        }
        Log.i("UI_LASTTEST", "anleiheablauf_2000_zinsrunden_oeffnen_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
        compose.onNode(hasText("2001") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        UiBildzeiten(dialog = true).use { messung ->
            mitUiThreadProfil("anleihe-scrollen") {
                realeScrollGesten(compose)
                compose.waitForIdle()
            }
            messung.protokolliere("anleiheablauf_2000_scrollen")
        }
        val liste = compose.onNode(hasScrollToIndexAction() and hasAnyAncestor(isDialog()))
        liste.performScrollToIndex(0)
        compose.onNode(hasText("2001") and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText("1 Zahlungen").assertExists()
        liste.performScrollToIndex(2002)
        compose.onNode(hasText("0") and hasAnyAncestor(isDialog())).performScrollTo().assertIsDisplayed()
        liste.performScrollToIndex(0)
        compose.onNodeWithText("1 Zahlungen").assertExists()
        compose.onNode(hasText("2001") and hasAnyAncestor(isDialog())).performClick()
        compose.onAllNodesWithText("eingeklappt").assertCountEquals(0)
        compose.onNode(hasText("Runde") and hasAnyAncestor(isDialog())).performScrollTo().performClick()
        compose.onAllNodesWithText("eingeklappt").onFirst().assertExists()
        compose.onNode(hasText("Runde") and hasAnyAncestor(isDialog())).performClick()
        compose.onNode(isToggleable() and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText("Emittent an Halter").assertExists()
        compose.onAllNodesWithText("Spieler 0 an Geschäftsbank").onFirst().assertExists()
        liste.performScrollToIndex(2002)
        compose.onNodeWithText("Geschäftsbank an Spieler 0").assertIsDisplayed()
        liste.performScrollToIndex(0)
        val bild = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "anleiheablauf-2000.png")
        bild.outputStream().use { compose.onNode(isDialog()).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
        compose.onNodeWithText("×").performClick()
        compose.onNodeWithText("Ablauf anzeigen").assertIsDisplayed()
    }
}
