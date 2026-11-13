package de.teutonstudio.zentralbank.leistung

import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.AnleiheBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import de.teutonstudio.zentralbank.spielui.SpielInteraktion
import de.teutonstudio.zentralbank.spielui.SpielInteraktionsKatalog
import de.teutonstudio.zentralbank.spielui.WlanSchulden
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class WlanSchuldenLastTest {
    @get:Rule val compose = createComposeRule()

    @Test fun siebentausendAnleihenUndZweitausendAktionenMitBeobachtungswechsel() {
        val spieler = List(7) { Spieler(SpielerId("p$it"), "Spieler $it") }
        val basis = BeobachtungsAuswertung.fuerSpieler(SpielZustand(spieler = spieler), spieler.first().id)
        var beobachtung by mutableStateOf(basis.copy(spieler = basis.spieler.mapIndexed { sitz, mensch ->
            val anzahl = when (sitz) { 0 -> 2000; 6 -> 1000; else -> 800 }
            mensch.copy(offeneEigeneAnleihen = List(anzahl) { index ->
                AnleiheBeobachtung(AnleiheId("$sitz:$index"), mensch.id, KontoId.Bank,
                    Geld.mark((sitz * 1000 + index + 1).toLong()), Geld.mark(1), 300, 20, 1, 21, 0)
            })
        }))
        val emission = SpielAktion.AnleiheEmittieren(spieler.first().id, Geld.mark(123), 300, 20)
        val rueckkaeufe = List(2000) { index -> SpielAktion.AnleiheFreiwilligZurueckkaufen(
            spieler.first().id, AnleiheId("0:$index"), Geld.mark(index + 1L)) }
        var aktionen: List<SpielAktion> by mutableStateOf(rueckkaeufe + emission)
        val uebergeben = mutableListOf<SpielInteraktion>()
        val start = SystemClock.elapsedRealtimeNanos()
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = true) {
                val dichte = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(dichte.density, 2f)) {
                    Box(Modifier.widthIn(max = 360.dp).fillMaxSize()) {
                        WlanSchulden(beobachtung, aktionen, uebergeben::add)
                    }
                }
            }
        }
        val liste = compose.onNodeWithContentDescription("WLAN-Anleihen und Finanzierung")
        compose.onNodeWithText("p0: 1,00 ℳ").assertIsDisplayed()
        // Der Aufbau darf nicht sämtliche Karten als Semantikknoten erzeugen.
        assertTrue(compose.onAllNodes(hasText("Zins ", substring = true)).fetchSemanticsNodes().size < 100)
        Log.i("UI_LASTTEST", "wlan_schulden_7000_oeffnen_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
        liste.performScrollToIndex(6999)
        compose.onNodeWithText("p6: 7000,00 ℳ").assertIsDisplayed()
        liste.performScrollToIndex(8999)
        compose.onNodeWithTag("wlan-finanzierung:1999").performClick()
        compose.runOnIdle { assertEquals(listOf(SpielInteraktionsKatalog.zuordnen(rueckkaeufe.last())), uebergeben) }
        liste.performScrollToIndex(9000)
        compose.onNodeWithText("Anleihe emittieren").performClick()
        compose.runOnIdle { assertEquals(SpielInteraktionsKatalog.zuordnen(emission), uebergeben.last()) }

        // Neue Host-Beobachtung bei gleicher ID: Betrag und Rückkaufpreis ändern sich.
        val neu = rueckkaeufe.last().copy(preis = Geld.mark(9876))
        compose.runOnIdle {
            beobachtung = beobachtung.copy(spieler = beobachtung.spieler.mapIndexed { index, mensch ->
                if (index != 6) mensch else mensch.copy(offeneEigeneAnleihen = mensch.offeneEigeneAnleihen.mapIndexed { i, anleihe ->
                    if (i == 999) anleihe.copy(nennwert = Geld.mark(7777)) else anleihe
                })
            })
            aktionen = rueckkaeufe.dropLast(1) + neu + emission
        }
        liste.performScrollToIndex(6999)
        compose.onNodeWithText("p6: 7777,00 ℳ").assertIsDisplayed()
        liste.performScrollToIndex(8999)
        compose.onNodeWithTag("wlan-finanzierung:1999").performClick()
        compose.runOnIdle { assertEquals(SpielInteraktionsKatalog.zuordnen(neu), uebergeben.last()) }

        compose.runOnIdle { beobachtung = basis; aktionen = emptyList() }
        compose.onNodeWithText("Keine offenen Anleihen.").assertIsDisplayed()
        compose.onAllNodesWithText("Anleihe zurückkaufen").assertCountEquals(0)
        compose.onAllNodesWithText("Anleihe emittieren").assertCountEquals(0)
        liste.performScrollToIndex(0)
    }
}
