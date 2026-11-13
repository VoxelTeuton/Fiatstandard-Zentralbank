package de.teutonstudio.zentralbank.leistung

import android.os.SystemClock
import android.util.Log
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.datenbank.Zahlungsmittel
import de.teutonstudio.zentralbank.datenbank.zuMark
import java.io.File
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.zeigeSpieler
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.semantics.SemanticsActions
import org.junit.Rule
import org.junit.Test

class SpielerLastTest {
    @get:Rule val compose: ComposeContentTestRule = createComposeRule()

    @Test
    fun tausendRundenSpielerUebersichtUndLangerAblaufBleibenBedienbar() {
        val spiel = GrosseWirtschaftPartie.spiel
        val anzahl = spiel.erhalteSpielerAblauf(spiel.spielerListe.last()).size
        assertTrue(anzahl >= 5_000)
        val start = SystemClock.elapsedRealtimeNanos()
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = false) {
                zeigeSpieler(spiel, konfliktAktionenAktiv = false, onDeclareWar = {}, onDeclarePeace = {})
            }
        }
        compose.waitForIdle()
        Log.i("UI_LASTTEST", "spieler_1000_oeffnen_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
        val dialogStart = SystemClock.elapsedRealtimeNanos()
        compose.onAllNodesWithText("Spieler 6").onLast().performScrollTo().performClick()
        compose.onNodeWithText("Spielerablauf · Spieler 6").assertIsDisplayed()
        Log.i("UI_LASTTEST", "spielerablauf_zeilen=$anzahl oeffnen_ms=${(SystemClock.elapsedRealtimeNanos() - dialogStart) / 1e6}")
        val ablauf = spiel.erhalteSpielerAblauf(spiel.spielerListe.last())
        UiBildzeiten(dialog = true).use { messung ->
            realeScrollGesten(compose)
            compose.waitForIdle()
            messung.protokolliere("spielerablauf_5700_scrollen")
        }
        val liste = compose.onNode(hasScrollToIndexAction())
        liste.performScrollToIndex(0)
        for (titel in listOf("Geschäftspartner: Alle ▾", "Handelsgüter: Alle ▾")) {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(titel).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertTrue("Textlayout für $titel muss vorhanden sein", layouts.isNotEmpty())
            assertFalse("Filtertitel darf nicht abgeschnitten sein: $titel", layouts.single().hasVisualOverflow)
        }
        liste.performScrollToIndex(anzahl)
        compose.onAllNodesWithText(ablauf.minOf { it.runde }.toString()).onLast().assertIsDisplayed()
        liste.performScrollToIndex(0)
        val bild = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "spielerablauf-5700.png")
        bild.outputStream().use { compose.onNode(isDialog()).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
        compose.onNodeWithText("Runde").performClick()
        liste.performScrollToIndex(ablauf.map { it.runde }.distinct().size)
        compose.onAllNodesWithText("eingeklappt").onLast().assertIsDisplayed()
        liste.performScrollToIndex(0)
        compose.onNodeWithText("Runde").performClick()
        liste.performScrollToIndex(anzahl)
        compose.onAllNodesWithText(ablauf.minOf { it.runde }.toString()).onLast().assertIsDisplayed()
        liste.performScrollToIndex(0)
        compose.onNodeWithText("Geschäftspartner: Alle ▾").performClick()
        compose.onAllNodesWithText("Ausland").onLast().performClick()
        compose.onNodeWithText("Geschäftspartner: Ausland ▾").assertIsDisplayed()
        compose.onNodeWithText("Handelsgüter: Alle ▾").performClick()
        compose.onAllNodesWithText("holz").onLast().performClick()
        val gefiltert = ablauf.filter { it.geschaeftspartner == "Ausland" && it.rohstoffOderVorgang == "holz" }
        compose.onNodeWithText("minRunde").performTextReplacement("995")
        liste.performScrollToIndex(gefiltert.count { it.runde > 995 } + 1)
        compose.onNodeWithText("kumulativ").assertIsDisplayed()
        val saldo = gefiltert.filter { it.runde <= 995 }.fold(Zahlungsmittel()) { summe, e -> summe + e.preis }
        compose.onNodeWithText(saldo.zuMark()).assertIsDisplayed()
        compose.onNodeWithText("minRunde").performTextReplacement("1001")
        compose.onNodeWithText("kumulativ").assertDoesNotExist()
        compose.onNodeWithText("×").performClick()
        compose.onAllNodesWithText("Spieler 0").onLast().performScrollTo().performClick()
        compose.onNodeWithText("Spielerablauf · Spieler 0").assertIsDisplayed()
        compose.onNodeWithText("×").performClick()
    }
}
