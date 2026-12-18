package de.teutonstudio.zentralbank.leistung

import android.os.SystemClock
import android.util.Log
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.datenbank.*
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
    fun zweitausendLanglaufendeAnleihenInSpieleruebersichtUndAblauf() {
        val spieler = List(7) { Spieler("Spieler $it", MutableList(3) { emptyMap<Bauteil, Int>() },
            MutableList(3) { emptyMap<Wirtschaftsregionen, Int>() }) }
        val schuldner = spieler.first()
        val emissionen = (0 until 2000).map { index ->
            val anleihe = Anleihe(schuldner, (1000 + index).toZahlungsmittel(), 10.toZahlungsmittel(), 10000)
            Anleihenhandel(schuldner, Geschäftsbank, anleihe, anleihe.sondervermögen)
        }.toSet()
        val spiel = Spiel(MutableList(3) { Runde(it, 2f) }, spieler,
            inflationsziel = Triple(2f, 1f, 3f),
            handel = Handelsregister(mutableListOf(emissionen, emptySet(), emptySet())),
            konflikt = Kriegsregister())
        val start = SystemClock.elapsedRealtimeNanos()
        compose.setContent { CZBOracleRechnerTheme(darkTheme = true) {
            zeigeSpieler(spiel, konfliktAktionenAktiv = false, onDeclareWar = {}, onDeclarePeace = {})
        } }
        compose.onAllNodesWithText("Spieler 0").onLast().performScrollTo().performClick()
        compose.onNodeWithText("Spielerablauf · Spieler 0").assertIsDisplayed()
        Log.i("UI_LASTTEST", "spielerablauf_2000_anleihen_10000_laufzeit_oeffnen_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
        val liste = compose.onNode(hasScrollToIndexAction() and hasAnyAncestor(isDialog()))
        UiBildzeiten(dialog = true).use { messung ->
            realeScrollGesten(compose)
            compose.waitForIdle()
            messung.protokolliere("spielerablauf_2000_anleihen_10000_laufzeit_scrollen")
        }
        // 2.000 Emissionen und 2.000 bezahlte Zinsen; Runde 2 ist noch fällig.
        liste.performScrollToIndex(4000)
        compose.onAllNodes(hasText("0") and hasAnyAncestor(isDialog())).onLast().assertIsDisplayed()
        liste.performScrollToIndex(0)
        compose.onAllNodes(hasText("2") and hasAnyAncestor(isDialog())).assertCountEquals(0)
        compose.onNode(hasText("Runde") and hasAnyAncestor(isDialog())).performClick()
        liste.performScrollToIndex(2)
        compose.onAllNodesWithText("2000 Zeilen").onLast().assertIsDisplayed()
        liste.performScrollToIndex(0)
        compose.onNode(hasText("Runde") and hasAnyAncestor(isDialog())).performClick()
        liste.performScrollToIndex(4000)
        compose.onAllNodes(hasText("0") and hasAnyAncestor(isDialog())).onLast().assertIsDisplayed()
        compose.onNodeWithText("×").performClick()
        compose.onAllNodesWithText("Spieler 6").onLast().performScrollTo().performClick()
        compose.onNodeWithText("Spielerablauf · Spieler 6").assertIsDisplayed()
        compose.onNodeWithText("Noch keine Abläufe").assertIsDisplayed()
        compose.onNodeWithText("×").performClick()
    }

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
        compose.onAllNodesWithText("bretter").onLast().performClick()
        val gefiltert = ablauf.filter { it.geschaeftspartner == "Ausland" && it.rohstoffOderVorgang == "bretter" }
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
