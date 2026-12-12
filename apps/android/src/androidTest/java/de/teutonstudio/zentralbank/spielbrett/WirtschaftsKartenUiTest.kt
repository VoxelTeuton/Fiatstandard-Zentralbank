package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.beobachtung.*
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class WirtschaftsKartenUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun ertragUndVerbrauchSchwebenAlsGetrennteKartenUeberDenBaukosten() {
        val ort = KartenOrt.Feld(KartenFeld(0, 0, DreieckHaelfte.OBEN))
        val bilanz = WirtschaftsSchwebekarte(ort, "Stahlfabrik", mapOf(Rohstoff.STAHL to 2), mapOf(Rohstoff.KOHLE to 1),
            ertragsart = WirtschaftsVorgang.OPTIONAL, verbrauchsart = WirtschaftsVorgang.OPTIONAL)
        var fluesse by mutableStateOf(bilanz)
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = true) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val punkt = Offset(constraints.maxWidth * 0.5f, constraints.maxHeight * 0.72f)
                    val positionen = remember(punkt) { mutableStateOf(mapOf<KartenOrt, Offset>(ort to punkt)) }
                    BauwerkWirtschaftsEbene(
                        mapOf(ort to mapOf(Rohstoff.HOLZ to 3)),
                        fluesse,
                        positionen, PaddingValues(8.dp), Modifier.fillMaxSize(),
                    )
                }
            }
        }
        val ertrag = compose.onNodeWithTag("wirtschaftsfluss:Ertrag").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val verbrauch = compose.onNodeWithTag("wirtschaftsfluss:Verbrauch").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val kosten = compose.onNodeWithTag("baukosten-schwebekarte").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        compose.onAllNodesWithText("Optional").assertCountEquals(2)
        assertTrue(ertrag.bottom < verbrauch.top)
        assertTrue(verbrauch.bottom < kosten.top)
        compose.runOnIdle { fluesse = bilanz.copy(minus = emptyMap()) }
        compose.onNodeWithTag("wirtschaftsfluss:Ertrag").assertIsDisplayed()
        compose.onNodeWithTag("wirtschaftsfluss:Verbrauch").assertDoesNotExist()
        compose.runOnIdle { fluesse = bilanz.copy(plus = emptyMap()) }
        compose.onNodeWithTag("wirtschaftsfluss:Ertrag").assertDoesNotExist()
        compose.onNodeWithTag("wirtschaftsfluss:Verbrauch").assertIsDisplayed()
        compose.onNodeWithText("Stahlfabrik").assertIsDisplayed()
    }

    @Test
    fun dichteAnkerBleibenBeimDrehenUndZoomenErreichbar() {
        val zonen = (0 until 10).map { index ->
            val ecke = KartenEcke(index * 2, 0)
            ZonenBeobachtung(
                ecke, EckGebaeudeTyp.BAHNHOF, ZonenVerbindung.ABGETRENNT, ZonenVersorgung.UNTERVERSORGT,
                "Frachter holt Rohöl", mapOf(Rohstoff.ROHOEL to 6), mapOf(Rohstoff.ROHOEL to 5),
                mapOf(Rohstoff.KOHLE to 1),
                listOf(GebaeudeWirtschaft(KartenOrt.Ecke(ecke), "Bahnhof", emptyMap(),
                    mapOf(Rohstoff.KOHLE to 1), WirtschaftsBuchung.RUHT)),
            )
        }
        val inhalt = WirtschaftsBeobachtung(WirtschaftsStand(zonen, emptyMap()))
        var drehung by mutableIntStateOf(0)
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = true) {
                val auswahl = remember { WirtschaftsKartenAuswahl() }
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val breite = constraints.maxWidth.toFloat()
                    val hoehe = constraints.maxHeight.toFloat()
                    val anker = remember {
                        derivedStateOf<Map<KartenOrt, Offset>> {
                            zonen.mapIndexed { index, zone ->
                                val punkt = when (drehung) {
                                    0 -> Offset(breite * .52f + index, hoehe * .36f)
                                    1 -> Offset(breite * .86f, hoehe * .72f + index)
                                    2 -> Offset(breite * .08f, hoehe * .13f + index)
                                    else -> Offset(breite * .45f + index, hoehe * .96f)
                                }
                                KartenOrt.Ecke(zone.standort) to punkt
                            }.toMap()
                        }
                    }
                    WirtschaftsKartenEbene(inhalt, auswahl, auswahl.karten(inhalt, emptyList()), anker,
                        PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
                        emptyList(), {}, Modifier.fillMaxSize())
                }
            }
        }
        compose.onNodeWithTag("wirtschafts-modus").performClick()
        compose.onNodeWithText("Reichskreise").performClick()
        repeat(4) { position ->
            compose.runOnIdle { drehung = position }
            compose.onNodeWithTag("wirtschafts-randliste").assertIsDisplayed()
            val karten = compose.onAllNodesWithTag("wirtschafts-kartenpaar")
            val elemente = karten.fetchSemanticsNodes().filterIndexed { index, _ -> karten[index].isDisplayed() }
            assertTrue(elemente.isNotEmpty())
            elemente.indices.forEach { index ->
                for (anderes in index + 1..<elemente.size) {
                    val a = elemente[index].boundsInRoot
                    val b = elemente[anderes].boundsInRoot
                    assertFalse("Ankerbild $position: $a überschneidet $b", a.overlaps(b))
                }
            }
        }
        compose.onAllNodesWithContentDescription("Ertrag · 6 Rohöl", useUnmergedTree = true)
            .onFirst().assertExists()
        val karten = compose.onAllNodesWithTag("wirtschafts-kartenpaar")
        val sichtbar = karten.fetchSemanticsNodes().indices.first { karten[it].isDisplayed() }
        karten[sichtbar].performClick()
        compose.onNodeWithText("Frachter holt Rohöl").assertIsDisplayed()
        compose.onNodeWithText("Alle Zonen").performClick()
        compose.onNodeWithTag("wirtschafts-modus").assertIsDisplayed()
    }

}
