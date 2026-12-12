package de.teutonstudio.zentralbank.leistung

import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.teutonstudio.zentralbank.schnittstelle.AblaufDialog
import de.teutonstudio.zentralbank.schnittstelle.kategorien.AnleiheAblauf
import org.junit.Assert.assertTrue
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
    fun zehntausendBuchungenUndZinsrundenBleibenImDialogErreichbar() {
        // Komponentenlasttest mit vollständigem Verlauf, unabhängig vom Aufbau
        // tausender Finanzregister-Caches. Der Register-Aufruf bleibt unten separat geprüft.
        val anna = Spieler("Anna", emptyMap())
        val bernd = Spieler("Bernd", emptyMap())
        val anleihe = Anleihe(anna, 1000.toZahlungsmittel(), 10.toZahlungsmittel(), 10000)
        fun halter(runde: Int): JuristischePerson = when (runde % 3) {
            0 -> Geschäftsbank
            1 -> bernd
            else -> anna
        }
        val verlauf = (9999 downTo 0).associateWith { runde ->
            Anleihenhandel(if (runde == 0) anna else halter(runde - 1), halter(runde),
                anleihe, (1000 + runde).toZahlungsmittel())
        }
        val spiel = Spiel(MutableList(10001) { Runde(it, (2 + it % 5).toFloat()) }, listOf(anna, bernd),
            inflationsziel = Triple(2f, 1f, 3f),
            handel = Handelsregister(setOf(Anleihenhandel(anna, Geschäftsbank, anleihe, anleihe.sondervermögen))),
            konflikt = Kriegsregister())
        var offen by mutableStateOf(true)
        val start = SystemClock.elapsedRealtimeNanos()
        compose.setContent { CZBOracleRechnerTheme(darkTheme = true) {
            if (offen) AblaufDialog(titel = "Dichter Anleihenablauf", breitenAnteil = 0.72f,
                onDismiss = { offen = false }) {
                AnleiheAblauf(spiel, 0, AnleiheAnzeige(0, anna, halter(9999), anleihe, verlauf))
            }
        } }
        val liste = compose.onNode(hasScrollToIndexAction() and hasAnyAncestor(isDialog()))
        compose.onNode(hasText("10001") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        Log.i("UI_LASTTEST", "anleiheablauf_10000_buchungen_oeffnen_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
        // Es dürfen nur die sichtbaren Tabellenzeilen komponiert sein.
        assertTrue(compose.onAllNodes(hasText("Geschäftsbank") and hasAnyAncestor(isDialog()))
            .fetchSemanticsNodes().size < 100)
        UiBildzeiten(dialog = true).use { messung ->
            realeScrollGesten(compose)
            compose.waitForIdle()
            messung.protokolliere("anleiheablauf_10000_buchungen_scrollen")
        }
        // Kopf + 10.000 Buchungen + 10.000 Zinsen + eine Tilgung.
        liste.performScrollToIndex(20001)
        compose.onNode(hasText("0") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        liste.performScrollToIndex(3)
        compose.onAllNodes(hasText("9999") and hasAnyAncestor(isDialog())).onFirst().performClick()
        compose.onNodeWithText("2 Zahlungen").assertIsDisplayed()
        compose.onNode(hasText("9999") and hasAnyAncestor(isDialog())).performClick()
        compose.onAllNodesWithText("2 Zahlungen").assertCountEquals(0)
        liste.performScrollToIndex(0)
        val kopf = compose.onNode(hasText("Runde") and hasAnyAncestor(isDialog()))
        kopf.performClick()
        liste.performScrollToIndex(10002)
        compose.onNode(hasText("0") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        liste.performScrollToIndex(0)
        kopf.performClick()
        compose.onNode(isToggleable() and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText("Emittent an Halter").assertExists()
        compose.onAllNodesWithText("Anna an Geschäftsbank").onFirst().assertExists()
        liste.performScrollToIndex(20001)
        compose.onAllNodesWithText("Geschäftsbank an Anna").onFirst().assertIsDisplayed()
        liste.performScrollToIndex(0)
        compose.onNode(isToggleable() and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText("Zahlungsempfänger").assertExists()
        compose.onNodeWithText("×").performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
    }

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
