package de.teutonstudio.zentralbank.leistung

import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.domain.*
import de.teutonstudio.zentralbank.schnittstelle.eingabe.ProzugDialog
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ProzugLastTest {
    @get:Rule val compose: ComposeContentTestRule = createComposeRule()

    @Test
    fun vieleFaelligeZahlungenErlaubenVariantenwahlUndRettungsaktionen() {
        val gut = ProzugVariantenAnzeige("Alles versorgen", listOf(SpielAktion.ProzugVariantenSchritt.Versorgen(KartenEcke(0, 0))),
            "10 ℳ", "20 ℳ", "0 ℳ", "Bestand", 1, 1, emptyMap(), "1000 Zahlungen", true)
        val knapp = gut.copy(titel = "Sparen", schritte = emptyList(), fehlendeRohstoffe = mapOf(Rohstoff.BRETTER to 2), ausfuehrbar = false)
        val zustand = ProzugAnzeigeZustand("Spieler 0", 1_000, 1, "100000 ℳ", "Voller Bestand", "Bereit",
            List(500) { "Abbauertrag $it" }, emptyList(), emptyList(),
            List(1_000) { VerbindlichkeitAnzeige(VerbindlichkeitId(AnleiheId("A$it"), 1, VerbindlichkeitArt.UNVERMOEGEN), "Zahlung $it", false, true) },
            emptyList(), emptyList(), true, listOf(gut, knapp))
        var gewaehlt: List<SpielAktion.ProzugVariantenSchritt>? = null
        var kauf: Pair<Rohstoff, Int>? = null
        var handel = 0
        var ausland = 0
        var anleihe = 0
        val start = SystemClock.elapsedRealtimeNanos()
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            ProzugDialog(zustand, { handel++ }, { ausland++ }, { anleihe++ }, { gewaehlt = it }, { r, n -> kauf = r to n })
        } }
        compose.waitForIdle()
        Log.i("UI_LASTTEST", "prozug_500_ertraege_1000_zahlungen_oeffnen_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
        val liste = compose.onNode(hasScrollToIndexAction())
        liste.performScrollToNode(hasText("Auswahl in Planung übernehmen"))
        compose.onNodeWithText("Auswahl in Planung übernehmen").assertIsEnabled()
        compose.onNodeWithText("Zahlung 999").performScrollTo().assertIsDisplayed()
        liste.performScrollToIndex(zustand.abbauErtraege.size + 3)
        compose.onNodeWithText("○ Sparen").performClick()
        compose.onNodeWithText("2 bretter kaufen").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(Rohstoff.BRETTER to 2, kauf) }
        liste.performScrollToNode(hasText("Auswahl in Planung übernehmen"))
        compose.onNodeWithText("Auswahl in Planung übernehmen").assertIsNotEnabled()
        compose.onNodeWithText("Rohstoff / Anleihe handeln").performScrollTo().performClick()
        compose.onNodeWithText("Außenhandel").performScrollTo().performClick()
        compose.onNodeWithText("Anleihe emittieren").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, handel); assertEquals(1, ausland); assertEquals(1, anleihe) }
        liste.performScrollToIndex(zustand.abbauErtraege.size + 3)
        compose.onNodeWithText("○ Alles versorgen").performClick()
        liste.performScrollToNode(hasText("Auswahl in Planung übernehmen"))
        compose.onNodeWithText("Auswahl in Planung übernehmen").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(gut.schritte, gewaehlt) }
    }
}
