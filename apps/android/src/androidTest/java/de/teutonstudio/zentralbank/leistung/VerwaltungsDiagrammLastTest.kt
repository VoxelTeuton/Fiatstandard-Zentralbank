package de.teutonstudio.zentralbank.leistung

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import de.teutonstudio.zentralbank.datenbank.*
import de.teutonstudio.zentralbank.schnittstelle.kategorien.AnleihenRegister
import de.teutonstudio.zentralbank.schnittstelle.kategorien.ManagementChart
import de.teutonstudio.zentralbank.schnittstelle.kategorien.VerwaltungsDiagrammWerte
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class VerwaltungsDiagrammLastTest {
    @get:Rule val compose = createComposeRule()
    @Test fun vollstaendigesRegisterWechseltMitZwanzigtausendAnleihenInDieVerwaltungUndZurueck() {
        val spieler = List(7) { Spieler("Spieler $it", emptyMap()) }
        val kredite = List(20000) { index -> Anleihe(spieler[index % 7], (100 + index).toZahlungsmittel(),
            2.toZahlungsmittel(), 1 + index % 9) }
        val spiel = Spiel(mutableListOf(Runde(0, 2f)), spieler, inflationsziel = Triple(2f, 1f, 3f),
            handel = Handelsregister(kredite.map { Anleihenhandel(it.schuldiger, Geschäftsbank, it, it.sondervermögen) }.toSet()),
            konflikt = Kriegsregister())
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            AnleihenRegister(spiel, spielerBauSaldo = emptyMap(), runden = spiel.rundenListe)
        } }
        compose.onNodeWithText("Global").performClick()
        compose.onNode(hasText("Spieler 0") and hasAnyAncestor(isPopup())).performClick()
        compose.onNodeWithText("Kreditwürdigkeit").performClick()
        compose.waitUntil(30000) { compose.onAllNodesWithTag("verwaltungs-plot").fetchSemanticsNodes().isNotEmpty() }
        val diagramm = compose.onNodeWithTag("verwaltungs-diagramm")
        fun bestand(name: String): List<Double> {
            val eigene = kredite.filter { it.schuldiger.name == name }
            return listOf(eigene.count { it.laufzeit in 1..2 }.toDouble(), eigene.count { it.laufzeit in 3..6 }.toDouble(),
                eigene.count { it.laufzeit >= 7 }.toDouble())
        }
        assertEquals(listOf(bestand("Spieler 0"), listOf(0.0, 0.0, 0.0)), diagramm.fetchSemanticsNode().config[VerwaltungsDiagrammWerte])
        compose.onNodeWithText("Spieler 0").performClick()
        compose.onNode(hasText("Spieler 6") and hasAnyAncestor(isPopup())).performClick()
        assertEquals(listOf(bestand("Spieler 6"), listOf(0.0, 0.0, 0.0)), diagramm.fetchSemanticsNode().config[VerwaltungsDiagrammWerte])
        compose.onNodeWithText("Verwaltung").performClick()
        val letztePosition = kredite.count { it.schuldiger.name == "Spieler 6" } + 1
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(letztePosition)
        compose.onAllNodesWithText("Ablauf anzeigen").onFirst().assertIsDisplayed().performClick()
        compose.onNodeWithText("Anleihenablauf ·", substring = true).assertIsDisplayed()
        compose.onNodeWithText("×").performClick()
    }

    @Test fun zwanzigtausendAnleihenBleibenBeiRundenSpielerUndDatenwechselKorrekt() {
        val spieler = List(7) { Spieler("Spieler $it", emptyMap()) }
        val ursprung = List(20000) { index ->
            val anleihe = Anleihe(spieler[index % 7], (100 + index).toZahlungsmittel(), 2.toZahlungsmittel(),
                when (index % 3) { 0 -> 1; 1 -> 3; else -> 7 })
            AnleiheAnzeige(index % 10000, anleihe.schuldiger, Geschäftsbank, anleihe)
        }.toSet()
        var anleihen by mutableStateOf(ursprung)
        var name by mutableStateOf("Spieler 0")
        var runde by mutableStateOf(5000)
        val limits = mapOf("Spieler 0" to mapOf<Bauteil, Int>(
            Verwaltungsstandort.BAHNHOF to 3, Verwaltungsstandort.HAFEN to 2,
            Verwaltungsstandort.GROSSBAHNHOF to 5, Verwaltungsstandort.GROSSHAFEN to 4,
            Wirtschaftsregionen.GESCHÄFTSBANK to 7))
        compose.setContent { CZBOracleRechnerTheme(darkTheme = true) {
            ManagementChart(name, runde, 10000, limits, anleihen)
        } }
        val diagramm = compose.onNodeWithTag("verwaltungs-diagramm")
        fun warten() = compose.waitUntil(30000) { compose.onAllNodesWithTag("verwaltungs-plot").fetchSemanticsNodes().isNotEmpty() }
        fun referenz(): List<Double> {
            val aktiv = anleihen.filter { it.schuldiger.name == name && it.faelligkeit >= runde }
            return listOf(aktiv.count { it.laufzeit in 1..2 }.toDouble(), aktiv.count { it.laufzeit in 3..6 }.toDouble(),
                aktiv.count { it.laufzeit >= 7 }.toDouble())
        }
        warten()
        assertEquals(listOf(referenz(), listOf(5.0, 9.0, 7.0)), diagramm.fetchSemanticsNode().config[VerwaltungsDiagrammWerte])
        UiBildzeiten().use { messung ->
            repeat(20) { index ->
                compose.runOnIdle { runde = index * 500 }
                compose.waitForIdle()
                assertEquals(referenz(), diagramm.fetchSemanticsNode().config[VerwaltungsDiagrammWerte].first())
            }
            compose.runOnIdle { name = "Spieler 6" }
            compose.waitForIdle()
            assertEquals(listOf(referenz(), listOf(0.0, 0.0, 0.0)), diagramm.fetchSemanticsNode().config[VerwaltungsDiagrammWerte])
            compose.onNodeWithText("Anleihen").performClick()
            assertEquals(listOf(listOf(0.0, 0.0, 0.0)), diagramm.fetchSemanticsNode().config[VerwaltungsDiagrammWerte])
            compose.onNodeWithText("Standorte / Banken").performClick()
            assertEquals(listOf(listOf(0.0, 0.0, 0.0)), diagramm.fetchSemanticsNode().config[VerwaltungsDiagrammWerte])
            compose.onNodeWithText("Anleihen").performClick()
            assertEquals(listOf(referenz()), diagramm.fetchSemanticsNode().config[VerwaltungsDiagrammWerte])
            compose.runOnIdle {
                val neu = Anleihe(spieler[6], 99999.toZahlungsmittel(), 1.toZahlungsmittel(), 20000)
                anleihen = ursprung + AnleiheAnzeige(0, spieler[6], Geschäftsbank, neu)
            }
            compose.waitForIdle(); warten()
            assertEquals(listOf(referenz()), diagramm.fetchSemanticsNode().config[VerwaltungsDiagrammWerte])
            compose.runOnIdle { anleihen = emptySet() }
            compose.waitForIdle(); warten()
            assertEquals(listOf(listOf(0.0, 0.0, 0.0)), diagramm.fetchSemanticsNode().config[VerwaltungsDiagrammWerte])
            compose.runOnIdle { name = "Global" }
            compose.waitForIdle()
            assertEquals(listOf(listOf(0.0, 0.0, 0.0)), diagramm.fetchSemanticsNode().config[VerwaltungsDiagrammWerte])
            messung.protokolliere("verwaltung_20000_anleihen_runden_spieler_wechsel")
        }
    }
}
