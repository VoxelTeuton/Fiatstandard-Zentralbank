package de.teutonstudio.zentralbank.leistung

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.kategorien.KiDebugOberflaeche
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class KiDebugLastTest {
    @get:Rule val compose = createComposeRule()

    @Test fun grosserStapelErlaubtNichtZusammenhaengendeIdsUndVergisstAlteSnapshotErgebnisse() {
        val anna = SpielerId("anna")
        val bert = SpielerId("bert")
        val grund = Spielkarte(id = "debug-ui", name = "Debug", hexagon = KartenHexagon(radius = 3))
        val start = grund.wasserKanten().first()
        val einheiten = List(20000) { KriegsEinheitBelegung("e-$it", KriegsEinheitTyp.KRIEGSSCHIFF,
            if (it < 10000) anna else bert, ort = KartenOrt.Kante(start)) }
        val basis = SpielZustand(spieler = listOf(Spieler(anna, "Anna", rohstoffe = mapOf(Rohstoff.SCHWEROEL to 20)), Spieler(bert, "Bert")),
            karte = grund.copy(gelaendefelder = listOf(GelaendeFeld(angrenzendeFelder(start).first(), GelaendeTyp.EBENE)),
                belegung = KartenBelegung(kriegseinheiten = einheiten)), rundenzähler = 1,
            zugStatus = ZugStatus(1, anna, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
        var zustand by mutableStateOf(basis)
        var gewaehlt: SpielAktion? = null
        compose.setContent { CZBOracleRechnerTheme(darkTheme = true) {
            KiDebugOberflaeche(zustand, { gewaehlt = it })
        } }
        compose.waitUntil(30000) { compose.onAllNodesWithText("KI-Daten werden geladen …").fetchSemanticsNodes().isEmpty() }
        val liste = compose.onNode(hasScrollToIndexAction())
        liste.performScrollToIndex(3)
        compose.onNodeWithText("KRIEGSSCHIFF: 10000 Einheit(en)").assertIsDisplayed().performClick()
        UiBildzeiten().use { messung ->
            liste.performScrollToIndex(2)
            compose.onNodeWithText("10000 von 10000 Einheiten ausgewählt").assertIsDisplayed()
            compose.onNodeWithText("Keine").performClick()
            liste.performScrollToIndex(10002)
            compose.onNodeWithText("e-9999").assertIsDisplayed().performClick()
            liste.performScrollToIndex(3)
            compose.onNodeWithText("e-0").assertIsDisplayed().performClick()
            liste.performScrollToIndex(2)
            compose.onNodeWithText("2 von 10000 Einheiten ausgewählt").assertIsDisplayed()
            compose.onNodeWithText("Bewegungsziele prüfen").performClick()
            compose.waitUntil(30000) { compose.onAllNodesWithText("KriegsEinheitenBewegen").fetchSemanticsNodes().isNotEmpty() }
            liste.performScrollToIndex(3)
            compose.onAllNodesWithText("KriegsEinheitenBewegen").onFirst().assertIsDisplayed().performClick()
            compose.runOnIdle { assertEquals(listOf("e-0", "e-9999"), (gewaehlt as SpielAktion.KriegsEinheitenBewegen).ids) }
            liste.performScrollToIndex(2)
            compose.onNodeWithText("Alle").performClick()
            compose.onNodeWithText("Bewegungsziele prüfen").performClick()
            // Ein neuer Snapshot verwirft Auswahl und laufende Zielprüfung.
            compose.runOnIdle { zustand = basis.copy(karte = basis.karte!!.copy(belegung = KartenBelegung())) }
            compose.waitUntil(30000) { compose.onAllNodesWithText("KI-Daten werden geladen …").fetchSemanticsNodes().isEmpty() }
            liste.performScrollToIndex(2)
            compose.onNodeWithText("Truppenbewegung: Stapel auswählen").assertIsDisplayed()
            compose.onAllNodesWithText("KriegsEinheitenBewegen").assertCountEquals(0)
            compose.onAllNodesWithText("KRIEGSSCHIFF: 10000 Einheit(en)").assertCountEquals(0)
            messung.protokolliere("ki_debug_20000_einheiten_teilgruppe_scroll_snapshotwechsel")
        }
    }
}
